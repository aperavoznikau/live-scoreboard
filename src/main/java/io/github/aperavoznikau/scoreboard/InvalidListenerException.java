package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when a {@code null} listener is passed to {@link Scoreboard#subscribe}.
 */
public class InvalidListenerException extends IllegalArgumentException {

    public InvalidListenerException() {
        super("listener must not be null");
    }
}
