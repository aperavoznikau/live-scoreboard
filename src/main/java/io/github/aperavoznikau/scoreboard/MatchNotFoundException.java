package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when there is no match in progress between the given home and away teams.
 */
public class MatchNotFoundException extends IllegalStateException {

    public MatchNotFoundException(String homeTeam, String awayTeam) {
        super("No match in progress: " + homeTeam + " vs " + awayTeam);
    }
}
