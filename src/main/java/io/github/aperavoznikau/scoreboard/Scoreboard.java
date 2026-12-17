package io.github.aperavoznikau.scoreboard;

import java.util.List;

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

    /**
     * Sets the score of a match in progress. Scores are absolute values, not increments,
     * so a lower score than before is allowed (a correction).
     * Team names are checked first, then scores, then whether the match is in progress.
     *
     * @param homeTeam  home team name, as in {@link #startMatch}
     * @param awayTeam  away team name, as in {@link #startMatch}
     * @param homeScore new home score, from 0 to 999
     * @param awayScore new away score, from 0 to 999
     * @return snapshot of the updated match, with team names as given on start
     * @throws InvalidTeamNameException if a name is {@code null}, empty or blank
     * @throws NegativeScoreException   if a score is negative
     * @throws ScoreTooHighException    if a score is above 999
     * @throws MatchNotFoundException   if there is no match in progress between these teams
     *                                  in this home/away order
     */
    Match updateScore(String homeTeam, String awayTeam, int homeScore, int awayScore);

    /**
     * Finishes a match in progress and removes it from the scoreboard. No history is kept,
     * so the same teams may start a new match afterwards.
     *
     * @param homeTeam home team name, as in {@link #startMatch}
     * @param awayTeam away team name, as in {@link #startMatch}
     * @return snapshot of the match with its final score, with team names as given on start
     * @throws InvalidTeamNameException if a name is {@code null}, empty or blank
     * @throws MatchNotFoundException   if there is no match in progress between these teams
     *                                  in this home/away order
     */
    Match finishMatch(String homeTeam, String awayTeam);

    /**
     * Returns the matches in progress ordered by total score, highest first.
     * Matches with the same total score are ordered by start, most recently started first.
     *
     * @return unmodifiable snapshot; later scoreboard changes are not reflected in it
     */
    List<Match> getSummary();
}
