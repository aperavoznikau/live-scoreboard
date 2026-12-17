package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when a score is above the maximum allowed score.
 */
public class ScoreTooHighException extends IllegalArgumentException {

    public ScoreTooHighException(String parameterName, int score, int maxScore) {
        super(parameterName + " must not exceed " + maxScore + ": " + score);
    }
}
