package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when a team name is {@code null}, empty or blank.
 */
public class InvalidTeamNameException extends IllegalArgumentException {

    public InvalidTeamNameException(String message) {
        super(message);
    }
}
