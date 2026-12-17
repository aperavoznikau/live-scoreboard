package io.github.aperavoznikau.scoreboard;

/**
 * Handle returned by {@link Scoreboard#subscribe}. Closing it stops event delivery
 * to the listener. Works with try-with-resources.
 */
public interface Subscription extends AutoCloseable {

    /**
     * Unsubscribes the listener. Calling it again does nothing.
     */
    @Override
    void close();
}
