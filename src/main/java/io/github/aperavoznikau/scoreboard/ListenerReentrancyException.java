package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when a {@link ScoreboardListener} tries to change the board while an event
 * is being delivered. Without this check, a listener that updates the score on
 * {@code SCORE_UPDATED} would recurse until {@link StackOverflowError}.
 *
 * <p>It is thrown inside the listener. If the listener does not catch it, the scoreboard
 * logs it like any other listener failure, and the original change still succeeds.
 */
public class ListenerReentrancyException extends IllegalStateException {

    public ListenerReentrancyException() {
        super("A listener must not change the scoreboard while an event is being delivered");
    }
}
