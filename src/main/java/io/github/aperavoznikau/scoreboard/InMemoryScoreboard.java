package io.github.aperavoznikau.scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * In-memory implementation of {@link Scoreboard}. Not thread-safe.
 */
public final class InMemoryScoreboard implements Scoreboard {

    // Same whitespace definition as String.strip() and String.isBlank().
    private static final Pattern WHITESPACE = Pattern.compile("\\p{javaWhitespace}+");
    private static final int MAX_SCORE = 999;
    private static final Comparator<LiveMatch> SUMMARY_ORDER =
            Comparator.comparingInt(LiveMatch::totalScore).reversed()
                    .thenComparing(Comparator.comparingLong(LiveMatch::startSequence).reversed());

    private final List<LiveMatch> matches = new ArrayList<>();
    private long nextStartSequence;

    @Override
    public Match startMatch(String homeTeam, String awayTeam) {
        String home = normalize(homeTeam, "homeTeam");
        String away = normalize(awayTeam, "awayTeam");
        String homeKey = key(home);
        String awayKey = key(away);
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
        String home = normalize(homeTeam, "homeTeam");
        String away = normalize(awayTeam, "awayTeam");
        requireValidScore(homeScore, "homeScore");
        requireValidScore(awayScore, "awayScore");

        LiveMatch match = findMatch(home, away);
        match.updateScore(homeScore, awayScore);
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
        String homeKey = key(home);
        String awayKey = key(away);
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

    private static String normalize(String teamName, String parameterName) {
        if (teamName == null || teamName.isBlank()) {
            throw new InvalidTeamNameException(parameterName + " must not be null or blank");
        }
        return WHITESPACE.matcher(teamName.strip()).replaceAll(" ");
    }

    private static void requireValidScore(int score, String parameterName) {
        if (score < 0) {
            throw new NegativeScoreException(parameterName, score);
        }
        if (score > MAX_SCORE) {
            throw new ScoreTooHighException(parameterName, score, MAX_SCORE);
        }
    }

    private static String key(String normalizedTeamName) {
        return normalizedTeamName.toLowerCase(Locale.ROOT);
    }
}
