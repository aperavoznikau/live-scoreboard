package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when a score is negative.
 */
public class NegativeScoreException extends IllegalArgumentException {

    public NegativeScoreException(String parameterName, int score) {
        super(parameterName + " must not be negative: " + score);
    }
}
