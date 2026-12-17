# Design: Live Football World Cup Scoreboard

Status: draft for implementation. Decisions below were agreed before coding;
alternatives that were considered are listed with the reason they were rejected.

## 1. Scope

A small, thread-safe, in-memory Java library that keeps the matches currently
in progress and supports:

1. Start a new match
2. Update the score
3. Finish a match
4. Get a summary of matches in progress, ordered by total score (descending);
   ties go to the most recently started match first
5. Additional operation: subscribe to match events (`MATCH_STARTED`,
   `SCORE_UPDATED`, `MATCH_FINISHED`); delivered in its own commit, see section 6

Out of scope: persistence, match history, CLI / `main`, team-list validation.

## 2. Assumptions

README.md is the single source of assumptions. This table moves there in the
README commit, and this section will then link to it.

| # | Topic | Assumption |
|---|---|---|
| 1 | Start | A match starts 0–0. First team is home, second is away. |
| 2 | Team uniqueness | A team can be in at most one match in progress. |
| 3 | Match identity | A match in progress is identified by its (home, away) pair. Swapped order does not match. |
| 4 | Team names | Normalized: surrounding whitespace removed (`strip()`), compared case-insensitively (`Locale.ROOT`). Whitespace inside a name is kept as given, so `Costa  Rica` and `Costa Rica` are different teams. Displayed as given on start, without surrounding whitespace. No check against a list of national teams. |
| 5 | Invalid names | `null`, empty or blank names are rejected. A team cannot play itself (after normalization). |
| 6 | Score update | Absolute values (home, away), not increments. Decreasing is allowed (corrections). Negative values are rejected; there is no upper limit. |
| 7 | Unknown match | Updating or finishing a match that is not in progress is an error, not a no-op. |
| 8 | Finish | A finished match is removed; no history is kept. The same teams may start a new match afterwards. |
| 9 | Summary | Immutable snapshot. Tie-break uses the order of `startMatch` calls, not wall-clock time. |
| 10 | Concurrency | All operations are safe to call from multiple threads. |
| 11 | Storage | In memory only. |

## 3. Public API

Package: `io.github.aperavoznikau.scoreboard`

```java
public interface Scoreboard {
    Match startMatch(String homeTeam, String awayTeam);
    Match updateScore(String homeTeam, String awayTeam, int homeScore, int awayScore);
    Match finishMatch(String homeTeam, String awayTeam);   // returns the final score
    List<Match> getSummary();
    Subscription subscribe(ScoreboardListener listener);  // additional operation, section 6
}

public record Match(String homeTeam, String awayTeam, int homeScore, int awayScore) {}
```

- Every match operation returns an immutable `Match` snapshot. Changing the board is
  only possible through `Scoreboard` methods, so validation cannot be bypassed.
- `getSummary()` returns an unmodifiable list.
- `Scoreboard` is an interface with a single implementation, `InMemoryScoreboard`.

### Errors

All exceptions are unchecked and specific to the case. Argument errors extend
`IllegalArgumentException`, state errors extend `IllegalStateException`.

| Case | Exception | Parent | Thrown by |
|---|---|---|---|
| `null`, empty or blank team name | `InvalidTeamNameException` | `IllegalArgumentException` | all operations taking team names |
| Home and away are the same team | `SameTeamException` | `IllegalArgumentException` | `startMatch` |
| Negative score | `NegativeScoreException` | `IllegalArgumentException` | `updateScore` |
| Team already in a match in progress | `TeamAlreadyPlayingException` | `IllegalStateException` | `startMatch` |
| No match in progress for (home, away) | `MatchNotFoundException` | `IllegalStateException` | `updateScore`, `finishMatch` |
| `null` listener | `InvalidListenerException` | `IllegalArgumentException` | `subscribe` (section 6) |
| A listener calls a mutating method while an event is being delivered | `ListenerReentrancyException` | `IllegalStateException` | `startMatch`, `updateScore`, `finishMatch` (section 6) |

Argument checks run before any state is read, so an invalid call never
changes the board. Check order is fixed: team names first, then scores.

## 4. Implementation

### Classes

| Class | Visibility | Role |
|---|---|---|
| `Scoreboard` | public | API |
| `Match` | public | Immutable snapshot returned to callers |
| `InMemoryScoreboard` | public | The only implementation; also checks that scores are not negative |
| `LiveMatch` | package-private | Mutable internal state of one match in progress |
| `TeamNames` | package-private | Team name validation, normalization and comparison key |
| 7 exceptions | public | See table above |
| `ScoreboardListener`, `ScoreboardEvent`, `EventType`, `Subscription` | public | Events, section 6 |

### Team name normalization

Lives in `TeamNames`:

```java
String display = name.strip();                     // shown to callers
String key     = display.toLowerCase(Locale.ROOT);  // used for comparison
```

Display names are fixed at `startMatch`. `updateScore`, `finishMatch` and
`getSummary` always return the display names given at start, whatever
spelling the caller used to find the match.

### `LiveMatch`

Holds display names, normalized keys, current score and `startSequence`
(a number assigned on start, increasing with each `startMatch` call).
Only `InMemoryScoreboard` creates and mutates it, always under the board's lock.
`toMatch()` produces the public snapshot.

### Storage

- `List<LiveMatch>` (`ArrayList`) plus a `long` counter for `startSequence`.
- Lookup by teams is a linear scan. A World Cup board holds tens of matches,
  so an index would add code without a measurable benefit.

### Ordering

```java
Comparator.comparingLong(LiveMatch::totalScore).reversed()
          .thenComparing(Comparator.comparingLong(LiveMatch::startSequence).reversed())
```

The rule from the task is readable directly in the comparator; it does not
depend on list order or sort stability. `totalScore()` returns `long`:
scores have no upper limit, and the sum of two large `int` scores would
overflow `int` and sort a high-scoring match last.

### Operations

- `startMatch`: validate names, normalize, reject same team; under the lock
  reject if either team is in a match in progress, then add a `LiveMatch` with 0–0
  and the next `startSequence`.
- `updateScore`: validate names and scores; under the lock find the match
  by (home, away) keys and set both scores.
- `finishMatch`: validate names; under the lock find and remove the match;
  return its final snapshot.
- `getSummary`: under the lock sort a copy and map it to `Match` snapshots.

## 5. Concurrency

The risk is compound operations, not the collection itself:

- `startMatch` checks a rule that spans all matches ("team is not playing")
  and then inserts. Without a lock, `Spain–Brazil` and `Spain–Italy` started
  at the same moment could both pass the check.
- `getSummary` must not mix scores from before and after a concurrent update.

Chosen: one `synchronized (lock)` block per method, on a private
`final Object lock`. Argument validation runs before entering the block, so
invalid calls never wait for the lock. Every method that reads or changes the
board, `getSummary` included, holds the lock for its whole body, so every
check-then-act sequence is atomic. The monitor is released automatically on return and on any
exception, so no `finally` is needed.

Why a private lock object rather than `synchronized` methods: no outside code
can synchronize on it and block or deadlock the board by accident.

Trade-off, stated honestly: summary readers now serialize with each other and
with writers. With tens of matches the critical sections take microseconds, so
this is not measurable at this scale, and the code is shorter and harder to
get wrong than an explicit lock.

Considered and rejected:

| Option | Why not |
|---|---|
| `ConcurrentHashMap` alone | Protects single map operations, not the cross-match "one team, one match" invariant. A lock would still be needed. |
| `ReentrantReadWriteLock` (used before, in step 9) | Lets summary readers run in parallel, but needs `lock()`/`unlock()` in `try/finally` in every method, and a non-fair lock can delay writers under a constant stream of reads. The gain is not measurable with tens of matches. Worth revisiting only if contention on `getSummary` is measured. |
| Immutable state in `AtomicReference` (copy-on-write + CAS) | Lock-free reads, but the update function may re-run under contention and must be side-effect free; harder to read for a small library. |

## 6. Additional operation: match events

Why this feature: a live scoreboard is read by screens and feeds that need to
react to changes. Without events they would have to poll `getSummary()`.

### API

```java
@FunctionalInterface
public interface ScoreboardListener {
    void onEvent(ScoreboardEvent event);
}

public record ScoreboardEvent(EventType type, Match match) {}

public enum EventType { MATCH_STARTED, SCORE_UPDATED, MATCH_FINISHED }

public interface Subscription extends AutoCloseable {
    @Override
    void close();   // unsubscribes; calling it again does nothing
}
```

- `match` is the snapshot after the operation; for `MATCH_FINISHED` it holds
  the final score.
- An event is sent only after a successful change. A rejected call sends nothing.
- `SCORE_UPDATED` is sent on every successful `updateScore`, even when the
  score did not change: the call was explicit, and no special case is needed.
- Unsubscribing is done through the returned `Subscription`, so `Scoreboard`
  gains exactly one operation.
- `subscribe(null)` throws `InvalidListenerException`.

### Delivery

- Synchronous, in the calling thread, while the lock is held. Listeners
  are called in subscription order.
- Guarantee: events reach every listener in exactly the order the changes were
  applied, and before the mutating method returns.
- Listeners are kept in a `CopyOnWriteArrayList`: subscribing or closing a
  subscription during delivery is safe and takes effect from the next event.
  A `close()` from another thread may still see one event that is already
  being delivered.
- Each `Subscription` closes at most once (`AtomicBoolean` guard), so a second
  `close()` cannot remove another registration of the same listener object.

### Listener errors

Each listener call is wrapped in its own `try/catch (RuntimeException)`.
The exception is logged through `System.Logger` at `WARNING` with the event,
and delivery continues with the next listener. The operation still succeeds:
the change was already applied, and one faulty listener must not break the
board or the other listeners. `Error`s are not caught: an `Error` propagates
to the caller after the change is applied and skips the remaining listeners;
the lock is still released, because a `synchronized` block always exits its
monitor.

### Listener calling the board

- Reading (`getSummary()`) from a listener is allowed: `synchronized` is
  reentrant, so the thread that already holds the lock may enter it again.
- Mutating (`startMatch`, `updateScore`, `finishMatch`) from a listener throws
  `ListenerReentrancyException`. Otherwise a listener that updates the score
  on `SCORE_UPDATED` would recurse until `StackOverflowError`.
- Implementation: every mutating method validates its arguments, then checks
  `Thread.holdsLock(lock)` before entering `synchronized (lock)`. Outside
  delivery a thread never holds the lock when it enters a public method,
  so this is true only for a call from a listener. No extra flag is needed,
  and nothing can be left in a wrong state if a listener throws an `Error`.
- Argument errors win: a listener passing invalid arguments gets the argument
  exception, not `ListenerReentrancyException`.
- Note: the exception is thrown inside the listener. If the listener does not
  catch it, the per-listener `catch` above logs it. The Javadoc says so.

### Known limitation: deadlock

A listener runs while the board holds its lock. If a listener waits for
another thread that calls a locking board method (any method except
`subscribe` and `Subscription.close`, even `getSummary()`), or takes an
external lock held by such a thread, the two threads deadlock. This is the
price of the strict ordering guarantee above. The library does not detect it;
the contract is stated in the Javadoc of `ScoreboardListener` and
`Scoreboard.subscribe`, and in the README.

Ways to remove it, documented in the README as future work:

| Option | Idea | Cost |
|---|---|---|
| Drain pattern | Enqueue events under the lock, deliver after unlocking; one thread at a time drains the queue (`AtomicBoolean` + outer re-check loop). | Delivery may happen in another caller's thread and after the method returns; subtle code. |
| Asynchronous delivery | A single-thread executor delivers events in order. | Thread lifecycle needs `close()`, a second operation; tests must wait for delivery. |

Rejected: `tryLock` with a timeout. It reports a deadlock instead of
removing it and makes operations fail under normal load.

## 7. Testing

JUnit 5, no other test libraries.

- Unit tests per operation, including every error case and the "invalid call
  does not change the board" rule.
- Name normalization: case-insensitive match, surrounding whitespace stripped,
  inner whitespace kept.
- Acceptance test: the example scenario from the task, asserting the exact
  summary order.
- Race tests:
  - N threads start matches that share one team at the same time:
    exactly one succeeds, the others get `TeamAlreadyPlayingException`.
  - Torn reads: writer threads always set equal scores `(n, n)`; reader threads
    call `getSummary` and assert `homeScore == awayScore` in every snapshot.
  - Structural changes during reads: threads start and finish matches while
    other threads call `getSummary`; no exception (e.g.
    `ConcurrentModificationException`) is thrown and every result is ordered.

Threads are released together with a `CountDownLatch` to maximize overlap.
Waiting to enter a `synchronized` block cannot be interrupted, so the default
`@Timeout` would not stop a real deadlock. Race tests use
`@Timeout(threadMode = SEPARATE_THREAD)`, daemon worker threads and joins with
a timeout, so a deadlock fails the build instead of hanging it.

Events:

- Each operation sends the right event type with the right snapshot.
- A rejected call sends nothing.
- Several listeners receive events in subscription order.
- A throwing listener: the operation returns the correct `Match`,
  `getSummary()` reflects the change, and later listeners still receive the event.
- After `Subscription.close()` the listener receives nothing; a second
  `close()` is a no-op and does not remove another subscription of the same
  listener object.
- A listener calling `updateScore` gets `ListenerReentrancyException`: the test
  catches it inside the listener, records it and then asserts it and that the
  board is unchanged by the nested call. A listener calling `getSummary` works.
- Concurrency: N threads update scores; the listener asserts it is never
  entered by two threads at once (in-flight counter never above 1), and the
  last event received equals the final summary.

## 8. Commit plan

Each commit compiles, passes its tests and adds one step.

1. `build`: Maven project skeleton
2. `docs`: design document
3. `ci`: GitHub Actions build (`mvn verify` on push and pull request)
4. `feat`: start a match (`Scoreboard`, `Match`, `InMemoryScoreboard`, `LiveMatch`,
   name validation and normalization, `InvalidTeamNameException`,
   `SameTeamException`, `TeamAlreadyPlayingException`)
5. `feat`: update score (`NegativeScoreException`, `ScoreTooHighException`,
   `MatchNotFoundException`; the upper limit is removed in step 12)
6. `feat`: summary ordering, plus the acceptance test from the task and
   "rejected update leaves the score unchanged" tests
7. `refactor`: extract team name and score validation into `TeamNames` and
   `Scores` (no behaviour change; `Scores` removed in step 12)
8. `feat`: finish a match
9. `feat`: thread safety with `ReentrantReadWriteLock`, plus race tests
   (replaced by `synchronized` in step 11)
10. `feat`: subscribe to match events (section 6: `ScoreboardListener`,
    `ScoreboardEvent`, `EventType`, `Subscription`, `InvalidListenerException`,
    `ListenerReentrancyException`)
11. `refactor`: replace `ReentrantReadWriteLock` with `synchronized` on a
    private lock object (section 5)
12. `feat`: remove the 999 score limit; only negative scores are rejected,
    and `totalScore()` returns `long` to avoid overflow (`ScoreTooHighException`
    and `Scores` removed)
13. `feat`: simplify team name normalization to `strip()`; whitespace inside a
    name is no longer collapsed (case-insensitive comparison is kept)
14. `docs`: README (assumptions, reasoning, trade-offs, and the additional
    operation: why it was chosen, asynchronous delivery and the deadlock
    limitation as future work); assumptions move from section 2 here, and
    section 2 links to README
15. `docs`: AI.md
