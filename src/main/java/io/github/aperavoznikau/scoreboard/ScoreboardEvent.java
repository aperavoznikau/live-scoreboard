package io.github.aperavoznikau.scoreboard;

/**
 * A change on the scoreboard.
 *
 * @param type  what happened
 * @param match snapshot of the match after the change; for {@link EventType#MATCH_FINISHED}
 *              it holds the final score
 */
public record ScoreboardEvent(EventType type, Match match) {
}
