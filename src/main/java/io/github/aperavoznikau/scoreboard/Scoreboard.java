package io.github.aperavoznikau.scoreboard;

/**
 * Live Football World Cup scoreboard: keeps the matches currently in progress.
 *
 * <p>Team names are normalized: surrounding whitespace is removed, inner whitespace
 * is collapsed to a single space, and names are compared case-insensitively.
 */
public interface Scoreboard {

    /**
     * Starts a new match with a 0–0 score.
     *
     * @param homeTeam home team name
     * @param awayTeam away team name
     * @return snapshot of the started match
     * @throws InvalidTeamNameException     if a name is {@code null}, empty or blank
     * @throws SameTeamException            if both names refer to the same team
     * @throws TeamAlreadyPlayingException  if either team is already in a match in progress
     */
    Match startMatch(String homeTeam, String awayTeam);
}
