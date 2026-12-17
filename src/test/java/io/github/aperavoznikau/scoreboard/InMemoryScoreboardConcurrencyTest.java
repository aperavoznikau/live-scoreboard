package io.github.aperavoznikau.scoreboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Race tests. Races are not deterministic, so each test repeats the scenario many times
 * and releases all threads at once to maximize overlap. A real deadlock would block while
 * entering a {@code synchronized} block, which ignores interrupts, so the timeout runs the
 * test in a separate thread and workers are daemon threads joined with a timeout.
 */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class InMemoryScoreboardConcurrencyTest {

    private static final int THREADS = 8;
    private static final long JOIN_TIMEOUT_MILLIS = 10_000;

    @Test
    void onlyOneOfConcurrentStartsWithTheSameTeamSucceeds() throws InterruptedException {
        for (int round = 0; round < 200; round++) {
            Scoreboard scoreboard = new InMemoryScoreboard();
            AtomicInteger started = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();

            runConcurrently(threadIndex -> {
                try {
                    scoreboard.startMatch("Spain", "Opponent " + threadIndex);
                    started.incrementAndGet();
                } catch (TeamAlreadyPlayingException e) {
                    rejected.incrementAndGet();
                }
            });

            assertEquals(1, started.get());
            assertEquals(THREADS - 1, rejected.get());
            assertEquals(1, scoreboard.getSummary().size());
        }
    }

    // Probabilistic: without the lock this detects a torn read in most runs, not all.
    // A pass does not prove that tearing is impossible.
    @Test
    void summaryNeverShowsHalfAppliedScoreUpdate() throws InterruptedException {
        Scoreboard scoreboard = new InMemoryScoreboard();
        scoreboard.startMatch("Mexico", "Canada");

        runConcurrently(threadIndex -> {
            for (int i = 0; i < 50_000; i++) {
                if (threadIndex % 2 == 0) {
                    int score = i % 1000;
                    scoreboard.updateScore("Mexico", "Canada", score, score);
                } else {
                    Match match = scoreboard.getSummary().get(0);
                    assertEquals(match.homeScore(), match.awayScore(), "torn read: " + match);
                }
            }
        });
    }

    @Test
    void summaryStaysOrderedWhileMatchesStartAndFinish() throws InterruptedException {
        Scoreboard scoreboard = new InMemoryScoreboard();

        runConcurrently(threadIndex -> {
            for (int i = 0; i < 2_000; i++) {
                if (threadIndex % 2 == 0) {
                    String home = "Home " + threadIndex;
                    String away = "Away " + threadIndex;
                    scoreboard.startMatch(home, away);
                    scoreboard.updateScore(home, away, i % 1000, 0);
                    scoreboard.finishMatch(home, away);
                } else {
                    assertOrderedByTotalScore(scoreboard.getSummary());
                }
            }
        });

        assertTrue(scoreboard.getSummary().isEmpty());
    }

    // Probabilistic: if events were delivered outside the lock, this detects it in most runs, not all.
    @Test
    void eventsAreDeliveredOneAtATimeAndInOrderOfChanges() throws InterruptedException {
        Scoreboard scoreboard = new InMemoryScoreboard();
        scoreboard.startMatch("Mexico", "Canada");
        AtomicInteger listenersInFlight = new AtomicInteger();
        AtomicInteger overlaps = new AtomicInteger();
        AtomicReference<ScoreboardEvent> lastEvent = new AtomicReference<>();
        scoreboard.subscribe(event -> {
            if (listenersInFlight.incrementAndGet() > 1) {
                overlaps.incrementAndGet();
            }
            lastEvent.set(event);
            listenersInFlight.decrementAndGet();
        });

        runConcurrently(threadIndex -> {
            for (int i = 0; i < 2_000; i++) {
                scoreboard.updateScore("Mexico", "Canada", threadIndex, i % 1000);
            }
        });

        assertEquals(0, overlaps.get());
        assertEquals(scoreboard.getSummary().get(0), lastEvent.get().match());
    }

    private static void assertOrderedByTotalScore(List<Match> summary) {
        for (int i = 1; i < summary.size(); i++) {
            Match previous = summary.get(i - 1);
            Match current = summary.get(i);
            assertTrue(previous.homeScore() + previous.awayScore() >= current.homeScore() + current.awayScore(),
                    "not ordered: " + summary);
        }
    }

    /**
     * Runs the task in {@link #THREADS} daemon threads released at the same moment,
     * waits for all of them and rethrows any failure from a worker.
     */
    private static void runConcurrently(ThreadTask task) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        Queue<Throwable> failures = new ConcurrentLinkedQueue<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            int threadIndex = i;
            Thread thread = new Thread(() -> {
                try {
                    ready.countDown();
                    start.await();
                    task.run(threadIndex);
                } catch (Throwable e) {
                    failures.add(e);
                }
            });
            thread.setDaemon(true);
            thread.start();
            threads.add(thread);
        }

        ready.await();
        start.countDown();
        boolean allFinished = true;
        for (Thread thread : threads) {
            thread.join(JOIN_TIMEOUT_MILLIS);
            allFinished &= !thread.isAlive();
        }
        if (!failures.isEmpty()) {
            AssertionError error = new AssertionError("worker thread failed", failures.peek());
            failures.stream().skip(1).forEach(error::addSuppressed);
            throw error;
        }
        assertTrue(allFinished, "worker thread did not finish, possible deadlock");
    }

    @FunctionalInterface
    private interface ThreadTask {
        void run(int threadIndex) throws Exception;
    }
}
