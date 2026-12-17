# Live Football World Cup Scoreboard

A small, thread-safe, in-memory Java library that keeps the football matches
currently in progress and shows them as an ordered summary.

- Java 21, Maven, no runtime dependencies (JUnit 5 for tests only)
- Package: `io.github.aperavoznikau.scoreboard`
- Design document: [docs/DESIGN.md](docs/DESIGN.md)
- How AI was used: [AI.md](AI.md)

## Build and test

```bash
mvn verify
```

CI runs the same command on every push to `main` and on pull requests
(GitHub Actions, JDK 21).

## Usage

```java
Scoreboard scoreboard = new InMemoryScoreboard();

scoreboard.startMatch("Mexico", "Canada");
scoreboard.updateScore("Mexico", "Canada", 0, 5);

List<Match> summary = scoreboard.getSummary();
// [Match[homeTeam=Mexico, awayTeam=Canada, homeScore=0, awayScore=5]]

Match finalScore = scoreboard.finishMatch("Mexico", "Canada");

try (Subscription subscription = scoreboard.subscribe(event ->
        System.out.println(event.type() + " " + event.match()))) {
    scoreboard.startMatch("Spain", "Brazil");   // prints MATCH_STARTED Match[...]
}
```

## API

| Operation | Returns | Notes |
|---|---|---|
| `startMatch(home, away)` | `Match` | Starts at 0–0. |
| `updateScore(home, away, homeScore, awayScore)` | `Match` | Absolute scores, not increments. |
| `finishMatch(home, away)` | `Match` | Final score; the match is removed. |
| `getSummary()` | `List<Match>` | Ordered by total score, then most recently started first. |
| `subscribe(listener)` | `Subscription` | The additional operation, see below. |

`Match` is an immutable record. Every operation returns a snapshot, so callers
can never change the board except through `Scoreboard` methods.

## Assumptions

The task leaves these points open. Each one is a deliberate choice; this
section is the single source for them (DESIGN.md links here).

| # | Topic | Assumption |
|---|---|---|
| 1 | Start | A match starts 0–0. The first team is home, the second is away. |
| 2 | Team uniqueness | A team can be in at most one match in progress. |
| 3 | Match identity | A match in progress is identified by its (home, away) pair. The swapped pair (away, home) does not match. |
| 4 | Team names | Surrounding whitespace is removed (`strip()`), and names are compared case-insensitively (`Locale.ROOT`). Whitespace inside a name is kept as given. Names are displayed as given on start, without surrounding whitespace. There is no check against a list of national teams. |
| 5 | Invalid names | `null`, empty or blank names are rejected. A team cannot play itself. |
| 6 | Score update | Scores are absolute values. A lower score than before is allowed, as a correction. Negative scores are rejected; there is no upper limit. |
| 7 | Unknown match | Updating or finishing a match that is not in progress is an error, not a no-op. |
| 8 | Finish | A finished match is removed and no history is kept. The same teams may start a new match afterwards. |
| 9 | Summary order | Ties are broken by the order of `startMatch` calls, not by wall-clock time, so two matches started in the same millisecond still have a defined order. |
| 10 | Summary | An unmodifiable snapshot; later changes are not reflected in it. |
| 11 | Concurrency | All operations are safe to call from multiple threads. |
| 12 | Storage | In memory only. |
| 13 | Check order | Arguments first (team names, then the same-team check or the scores), then whether the call comes from a listener, then the state of the board. An invalid call never changes the board. |

## Design decisions and trade-offs

**API by team names.** Operations identify a match by its home and away team,
exactly as the task describes them. With assumption 2, the pair is unique.
I rejected returning a match ID from `startMatch`: it is more robust, but it
adds a type and forces clients to keep the ID, which is more than a simple
library needs. I also rejected a live, mutable `Match` handle with its own
`updateScore()` / `finish()`: it leaks internal state and couples the match to
the board.

**Specific exceptions.** Every rejected case has its own unchecked exception,
so callers and tests can tell the cases apart. Argument errors extend
`IllegalArgumentException`, and errors about the board's state extend
`IllegalStateException`:

| Case | Exception |
|---|---|
| `null` or blank team name | `InvalidTeamNameException` |
| Home and away are the same team | `SameTeamException` |
| Negative score | `NegativeScoreException` |
| Team already in a match in progress | `TeamAlreadyPlayingException` |
| No match in progress for (home, away) | `MatchNotFoundException` |
| `null` listener | `InvalidListenerException` |
| Listener tries to change the board | `ListenerReentrancyException` |

**Ordering.** The rule from the task is written directly in the comparator:
total score descending, then a start sequence number descending. It does not
rely on list order or sort stability. `totalScore()` is a `long`, because two
large `int` scores could overflow `int` and put a high-scoring match last.

**Storage.** A plain `ArrayList` with a linear scan. A World Cup board holds
tens of matches, so an index (for example a map by team) would add code that
has to be kept in sync without any measurable benefit.

**Thread safety.** The hard part is compound steps, not the collection.
`startMatch` checks a rule that spans all matches ("this team is not playing")
and then inserts, and `getSummary` must not mix scores from before and after a
concurrent update. So every method runs in a `synchronized` block on one
private lock object, and arguments are validated before the block. Rejected
alternatives:

| Option | Why not |
|---|---|
| `ConcurrentHashMap` alone | Protects single map operations, not the "one team, one match" rule across matches. A lock would still be needed. |
| `ReentrantReadWriteLock` | Lets summary readers run in parallel. The project used it first and then replaced it: it needs `lock`/`unlock` in `try/finally` in every method, and with tens of matches the gain is not measurable. Worth revisiting only if contention on `getSummary` is measured. |
| Immutable state in an `AtomicReference` | Lock-free reads, but the update function can run more than once under contention and must have no side effects. Harder to read for a small library. |

**What is deliberately not here:** persistence, match history, a CLI or
`main`, and validation of team names against a list of national teams.

## Additional operation: match events

```java
Subscription subscribe(ScoreboardListener listener);
```

A listener receives `ScoreboardEvent(EventType type, Match match)`, where the
type is `MATCH_STARTED`, `SCORE_UPDATED` or `MATCH_FINISHED` and `match` is the
snapshot after the change. Closing the returned `Subscription` unsubscribes,
so `Scoreboard` gains exactly one operation. The feature was added in its own
commit, `feat: subscribe to match events`.

**Why this feature.** A live scoreboard is read by screens and feeds that need
to react to changes. Without events, every consumer has to poll `getSummary()`
and compare results to find out what changed.

**Delivery contract.**

- An event is sent only after a successful change. A rejected call sends
  nothing. `SCORE_UPDATED` is sent on every successful `updateScore`, even if
  the score did not change.
- Delivery is synchronous, in the thread that made the change, while the lock
  is held. Events therefore reach every listener in exactly the order of the
  changes, and before the changing method returns. Listeners are called in
  subscription order.
- If a listener throws a `RuntimeException`, it is logged through
  `System.Logger` at `WARNING`. The other listeners still get the event, and
  the operation still succeeds: the change was already applied. An `Error` is
  not caught.
- A listener may read the board (`getSummary()`), but a call to `startMatch`,
  `updateScore` or `finishMatch` from a listener throws
  `ListenerReentrancyException`. Without this check, a listener that updates
  the score on `SCORE_UPDATED` would recurse until `StackOverflowError`.

**Known limitation: deadlock.** A listener runs while the board is locked. If
a listener waits for another thread that uses the board, or takes a lock that
such a thread holds, the two threads deadlock, and the library cannot detect
it. This is the price of the strict ordering guarantee. The contract is stated
in the Javadoc of `ScoreboardListener` and `Scoreboard.subscribe`.

**Future work.** Two ways to remove the deadlock risk, not implemented to keep
the library simple:

| Option | Idea | Cost |
|---|---|---|
| Asynchronous delivery | A single-thread executor delivers events in order, outside the board's lock. | The executor's thread needs a lifecycle, so `close()` would become a second new operation. Tests must wait for delivery. |
| Drain pattern | Events are queued under the lock and delivered after it is released; one thread at a time drains the queue. | Events may be delivered by another caller's thread and after the changing method returns. Subtle code that is easy to get wrong. |

Rejected: taking the lock with a timeout (`tryLock`). It reports a deadlock
instead of removing it, and makes operations fail under normal load.

## Tests

| Test class | What it covers |
|---|---|
| `InMemoryScoreboardTest` | Every operation and every rejected case, name normalization, check order, summary ordering, overflow of the total score, and the example from the task as an acceptance test. |
| `InMemoryScoreboardEventsTest` | Event types and snapshots, no events on rejected calls, listener order, failing listeners, subscribe and close during delivery, reentrancy, and `Error` handling. |
| `InMemoryScoreboardConcurrencyTest` | Race tests: concurrent starts with the same team, torn score reads, summary order while matches start and finish, and one-at-a-time event delivery. |

Race tests release all threads at once and repeat many times, but a race is
not deterministic: a pass shows that no race was observed, not that none
exists. Without the lock, the start and summary tests failed in every run,
and the torn-read and event-order tests in most runs. They use
`@Timeout(threadMode = SEPARATE_THREAD)` and daemon worker threads, so a
deadlock fails the build instead of hanging it.
