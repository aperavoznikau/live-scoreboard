package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when the home and away team names refer to the same team.
 */
public class SameTeamException extends IllegalArgumentException {

    public SameTeamException(String team) {
        super("A team cannot play against itself: " + team);
    }
}
