package io.github.aperavoznikau.scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * In-memory implementation of {@link Scoreboard}. Not thread-safe.
 */
public final class InMemoryScoreboard implements Scoreboard {

    private static final Comparator<LiveMatch> SUMMARY_ORDER =
            Comparator.comparingInt(LiveMatch::totalScore).reversed()
                    .thenComparing(Comparator.comparingLong(LiveMatch::startSequence).reversed());

    private final List<LiveMatch> matches = new ArrayList<>();
    private long nextStartSequence;

    @Override
    public Match startMatch(String homeTeam, String awayTeam) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");
        String homeKey = TeamNames.key(home);
        String awayKey = TeamNames.key(away);
        if (homeKey.equals(awayKey)) {
            throw new SameTeamException(home);
        }
        requireNotPlaying(home, homeKey);
        requireNotPlaying(away, awayKey);

        LiveMatch match = new LiveMatch(home, away, homeKey, awayKey, nextStartSequence++);
        matches.add(match);
        return match.toMatch();
    }

    @Override
    public Match updateScore(String homeTeam, String awayTeam, int homeScore, int awayScore) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");
        Scores.requireValid(homeScore, "homeScore");
        Scores.requireValid(awayScore, "awayScore");

        LiveMatch match = findMatch(home, away);
        match.updateScore(homeScore, awayScore);
        return match.toMatch();
    }

    @Override
    public Match finishMatch(String homeTeam, String awayTeam) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");

        LiveMatch match = findMatch(home, away);
        matches.remove(match);
        return match.toMatch();
    }

    @Override
    public List<Match> getSummary() {
        return matches.stream()
                .sorted(SUMMARY_ORDER)
                .map(LiveMatch::toMatch)
                .toList();
    }

    private LiveMatch findMatch(String home, String away) {
        String homeKey = TeamNames.key(home);
        String awayKey = TeamNames.key(away);
        return matches.stream()
                .filter(match -> match.isBetween(homeKey, awayKey))
                .findFirst()
                .orElseThrow(() -> new MatchNotFoundException(home, away));
    }

    private void requireNotPlaying(String team, String teamKey) {
        if (matches.stream().anyMatch(match -> match.involves(teamKey))) {
            throw new TeamAlreadyPlayingException(team);
        }
    }
}
