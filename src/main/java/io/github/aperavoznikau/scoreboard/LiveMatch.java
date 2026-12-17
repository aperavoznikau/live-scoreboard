package io.github.aperavoznikau.scoreboard;

/**
 * Mutable state of a match in progress. Owned by {@link InMemoryScoreboard} and accessed
 * only under its lock, so the fields need no synchronization of their own.
 */
final class LiveMatch {

    private final String homeTeam;
    private final String awayTeam;
    private final String homeKey;
    private final String awayKey;
    private final long startSequence;
    private int homeScore;
    private int awayScore;

    LiveMatch(String homeTeam, String awayTeam, String homeKey, String awayKey, long startSequence) {
        this.homeTeam = homeTeam;
        this.awayTeam = awayTeam;
        this.homeKey = homeKey;
        this.awayKey = awayKey;
        this.startSequence = startSequence;
    }

    boolean involves(String teamKey) {
        return homeKey.equals(teamKey) || awayKey.equals(teamKey);
    }

    boolean isBetween(String homeTeamKey, String awayTeamKey) {
        return homeKey.equals(homeTeamKey) && awayKey.equals(awayTeamKey);
    }

    void updateScore(int homeScore, int awayScore) {
        this.homeScore = homeScore;
        this.awayScore = awayScore;
    }

    // long, because the sum of two large int scores would overflow int.
    long totalScore() {
        return (long) homeScore + awayScore;
    }

    /** Increases with each started match; a higher value means started more recently. */
    long startSequence() {
        return startSequence;
    }

    Match toMatch() {
        return new Match(homeTeam, awayTeam, homeScore, awayScore);
    }
}
