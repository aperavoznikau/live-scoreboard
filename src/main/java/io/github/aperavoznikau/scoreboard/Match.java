package io.github.aperavoznikau.scoreboard;

/**
 * Immutable snapshot of a match at the moment it was returned.
 * Later scoreboard changes are not reflected in it.
 */
public record Match(String homeTeam, String awayTeam, int homeScore, int awayScore) {
}
