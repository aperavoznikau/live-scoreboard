package io.github.aperavoznikau.scoreboard;

/**
 * Receives scoreboard changes. See {@link Scoreboard#subscribe} for the delivery contract.
 *
 * <p>Contract for implementations:
 * <ul>
 *   <li>Keep it fast: it runs in the thread that changed the board, while the board is locked,
 *       so a slow listener delays every other caller.</li>
 *   <li>Do not change the board from {@code onEvent}: {@code startMatch}, {@code updateScore}
 *       and {@code finishMatch} throw {@link ListenerReentrancyException} there. If the
 *       listener does not catch it, it is logged like any other listener failure.
 *       Reading with {@code getSummary()} is allowed.</li>
 *   <li>Do not wait for another thread that uses the board, and do not take a lock that such
 *       a thread may hold. The board is locked while {@code onEvent} runs, so that thread
 *       would wait for the listener and the listener for it: a deadlock that the library
 *       cannot detect.</li>
 * </ul>
 */
@FunctionalInterface
public interface ScoreboardListener {

    void onEvent(ScoreboardEvent event);
}
