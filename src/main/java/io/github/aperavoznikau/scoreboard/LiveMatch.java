package io.github.aperavoznikau.scoreboard;

/**
 * Mutable state of a match in progress. Owned and mutated only by {@link InMemoryScoreboard}.
 */
final class LiveMatch {

    private final String homeTeam;
    private final String awayTeam;
    private final String homeKey;
    private final String awayKey;
    private int homeScore;
    private int awayScore;

    LiveMatch(String homeTeam, String awayTeam, String homeKey, String awayKey) {
        this.homeTeam = homeTeam;
        this.awayTeam = awayTeam;
        this.homeKey = homeKey;
        this.awayKey = awayKey;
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

    Match toMatch() {
        return new Match(homeTeam, awayTeam, homeScore, awayScore);
    }
}
