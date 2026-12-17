# How AI was used

## Summary

The whole project was built in one conversation with Claude Opus 5.5
(Anthropic), working in the Claude app with a cloud workspace where it could
edit files, run Maven and push to this repository.

- **Claude** analysed the task, proposed design options, wrote the code, tests
  and documentation, ran `mvn verify` before every review, and committed and
  pushed only on my explicit command.
- **A second model, Claude Fable 5.2**, ran as a separate reviewer with fresh
  context. It reviewed every code change and nearly every document change
  before it reached me, checking the diff against the design. For most code changes it also ran
  mutation checks: it temporarily broke the code in a scratch copy (for example,
  removed the lock or the tie-breaker) to confirm that a test fails. Its findings
  were fixed before I saw the change.
- **I** set the rules, made every architectural decision, reviewed every change
  and gave the command for each commit. Smaller choices the AI made on its own
  were flagged to me. Several decisions were changed after I reviewed
  the result (see "Decisions that changed").

The workflow for every step was: prepare the change → `mvn verify` → review by
Claude Fable → fix the findings → report to me with the changed files → my review →
my command to commit → push → check CI.

## Ground rules given to the AI

From the first prompt, translated from Russian:

> This is a take-home assignment for an interview. Project rules:
> - Priority: simplicity and readability for the reviewer over extensibility. No over-engineering.
> - Java 21, Maven, JUnit 5, no frameworks and no extra dependencies.
> - One commit = one small step.
> - You propose 2–3 options with trade-offs; I decide. Do not make architectural decisions yourself.
> - Do not add anything I did not ask for: CI, events, validation beyond the task — only on my request.

Because of the last two rules, every design question was presented as 2–3
options with trade-offs, and anything the AI decided on its own (for example,
an exception name) was flagged to me explicitly.

## Prompt history

My prompts in order, translated from Russian. Text in quotes is a full
translation; text in square brackets inside quotes is added context. Items
without quotes are summaries. Short confirmations such as "yes" or "push" are
summarised, not listed one by one.

**Requirements**

1. *(ground rules above)*
2. "Here is the assignment (PDF). Don't design anything yet. Write out:
   1) the explicit requirements, 2) ambiguities and questions I would ask the
   client, 3) for each ambiguity, a reasonable default assumption."
3. "Assumptions: normalize team names ('spain' = 'Spain'). For validation, use
   specific exceptions for each case, not generic ones."
4. Chose the options for name handling (compare case-insensitively, display as
   given on start) and for exceptions (extend `IllegalArgumentException` /
   `IllegalStateException`); `null` name → `InvalidTeamNameException`.

**API and design**

5. "Let's look at the API design."
6. "Take the first option (a match is identified by its two teams). Make
   `Scoreboard` an interface with an implementation."
7. "Let's return a concrete `Match` instead of `void`, so it is convenient to test."
8. "Implementation name: `InMemoryScoreboard`. The project will be at
   github.com/aperavoznikau/live-scoreboard. For storage, give options for
   multithreading."
9. "Take `ReentrantReadWriteLock`. Add race tests. Return type: `record Match`
   with an internal `LiveMatch` class. You prepare the changes, check them with a
   code review by Fable and notify me. I also check and give the command to commit."
10. "Let's also make a design document for the implementation." → `docs/DESIGN.md`

**The additional operation**

11. "Let's look at implementing the additional feature: subscribing to score
    changes, `subscribe(listener)`, with the events `MATCH_STARTED`,
    `SCORE_UPDATED`, `MATCH_FINISHED`. What are the implementation options?"
12. Chose: one event record with an enum; synchronous delivery under the lock,
    with asynchronous delivery described in the README; `subscribe` returns a
    `Subscription`. "For listener errors, propose options where the scoreboard
    does not break."
13. "For errors, option 2 [log through `System.Logger`]. For the related risk,
    a listener that changes the board from inside, give the trade-offs."
14. "Let's look deeper at the deadlock. How can it be resolved?"
15. "OK, let's do the first option [document the contract] with a note in a
    comment."
16. "Add one more exception [for a `null` listener]. Yes, include
    `ListenerReentrancyException`. README becomes the single source of
    assumptions. Keep the commit plan in DESIGN.md. The package name is fine.
    Set up CI on GitHub. Push the first two commits."

**Implementation, step by step**

17. "What happens if `int` overflows, in the model?"
18. "Add a check that the score is under 999, and do step 5." [Implemented
    as 0–999 inclusive; the AI flagged this reading to me.]
19. "Write a minimal list of test cases for each operation (start, update,
    finish, summary) in an order that is convenient for TDD, from simple to
    complex. Only test names, no code."
20. "Let's move the validation methods into separate utility classes; propose
    options." → `TeamNames` and `Scores`
21. "Why is `requireNotPlaying` not in the utility classes?" (Answer: it depends
    on the board's state and must stay next to the insert under the lock.)
22. "Let's reorder the steps and do the new feature first."
23. Started each planned step ("yes", "implement", "add it to the plan and
    implement step 7") and approved each prepared commit after my review
    ("commit", "push", "checked, push").

**Changes after reviewing the result**

24. "Replace `ReentrantReadWriteLock` in `InMemoryScoreboard` with
    `synchronized (lock)` on a private final `Object lock`. Keep argument
    validation before entering the lock. In `requireNotCalledFromListener`, use
    `Thread.holdsLock(lock)`. Update the Javadoc and DESIGN.md."
25. "Remove the 999 score limit: delete `ScoreTooHighException` and `Scores.java`,
    keep only the non-negative check. To avoid `int` overflow, make
    `LiveMatch.totalScore()` return `long`."
26. "Simplify `TeamNames.normalize`: a null/blank check plus `strip()`; remove the
    regex that collapses whitespace inside a name. Keep the case-insensitive
    comparison. Fix the tests with `" costa  RICA"` and `\u2003`, the Javadoc in
    `Scoreboard`, and DESIGN.md."
27. "Do the next steps; AI.md must be in English." → README.md and this file

## Decisions that changed

| First decision | Final decision | Effect |
|---|---|---|
| `ReentrantReadWriteLock` | `synchronized` on a private lock object | Shorter code with no explicit `lock`/`unlock` or `finally`. Summary readers now wait for each other, which is not measurable with tens of matches. |
| Scores limited to 0–999 (`ScoreTooHighException`) | Only negative scores rejected; `totalScore()` is `long` | Any non-negative `int` score is accepted, and the summary order stays correct even when the total exceeds the `int` range. |
| Whitespace inside names collapsed with a regex | Only `strip()` | Only surrounding whitespace is removed; whitespace inside a name is kept as given. |
| Validation helpers in `TeamNames` and `Scores` | `TeamNames` kept; the score check moved back into `InMemoryScoreboard` | `Scores` was deleted together with the limit. |
| README before the additional operation | The operation first, then README | The README was written after the feature was finished. |

## Issues found by AI review

Examples of problems Claude Fable found before a change reached me:

- **Design:** a planned "dispatching" flag for listener reentrancy would stay
  set forever if a listener threw an `Error`. It was replaced by checking
  whether the current thread already holds the lock.
- **Design:** closing the same `Subscription` twice would remove a second
  registration of the same listener object. Fixed with an `AtomicBoolean` guard.
- **Tests:** JUnit's default `@Timeout` cannot interrupt a thread blocked on a
  lock, so a real deadlock would hang the build. Race tests now run with
  `threadMode = SEPARATE_THREAD` and daemon worker threads.
- **Tests:** a "finish leaves other matches" test still passed if the code
  removed the wrong match (`remove(0)`). It now finishes the middle of three
  matches.
- **Tests:** five mutants of the event delivery survived (for example, no
  reentrancy check in `startMatch`, catching `Throwable`, publishing before
  removing the match). A test was added for each, and each now fails.
- **Race tests:** threads could miss the common start; a "ready" latch was
  added. The torn-read test is probabilistic, which is stated in its comment.

## Artifacts that guided the implementation

- **Requirements and ambiguity analysis** (prompt 2): explicit requirements,
  open questions for the client and a default for each. After my decisions it
  became the "Assumptions" section of the README.
- **[docs/DESIGN.md](docs/DESIGN.md)**: API, error model, concurrency design,
  the additional operation and a commit plan. Each implementation step followed
  it, and the plan records where decisions changed.
- **Minimal TDD test list** (prompt 19): test names per operation, ordered from
  simple to complex; the tests were implemented in that order.
- **CI** (`.github/workflows/build.yml`): runs `mvn verify` on JDK 21 for every
  push to `main` and every pull request.
