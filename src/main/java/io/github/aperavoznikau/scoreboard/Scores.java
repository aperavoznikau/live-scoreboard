package io.github.aperavoznikau.scoreboard;

/**
 * Validation rules for scores.
 */
final class Scores {

    private static final int MAX_SCORE = 999;

    private Scores() {
    }

    /**
     * Checks that a score is from 0 to {@value #MAX_SCORE}.
     *
     * @throws NegativeScoreException if the score is negative
     * @throws ScoreTooHighException  if the score is above {@value #MAX_SCORE}
     */
    static void requireValid(int score, String parameterName) {
        if (score < 0) {
            throw new NegativeScoreException(parameterName, score);
        }
        if (score > MAX_SCORE) {
            throw new ScoreTooHighException(parameterName, score, MAX_SCORE);
        }
    }
}
