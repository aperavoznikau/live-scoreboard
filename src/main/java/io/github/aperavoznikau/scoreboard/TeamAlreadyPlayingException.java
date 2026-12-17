package io.github.aperavoznikau.scoreboard;

/**
 * Thrown when a match is started for a team that is already in a match in progress.
 */
public class TeamAlreadyPlayingException extends IllegalStateException {

    public TeamAlreadyPlayingException(String team) {
        super("Team is already in a match in progress: " + team);
    }
}
