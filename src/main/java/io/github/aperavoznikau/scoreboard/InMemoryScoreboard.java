package io.github.aperavoznikau.scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * In-memory implementation of {@link Scoreboard}. Not thread-safe.
 */
public final class InMemoryScoreboard implements Scoreboard {

    // Same whitespace definition as String.strip() and String.isBlank().
    private static final Pattern WHITESPACE = Pattern.compile("\\p{javaWhitespace}+");

    private final List<LiveMatch> matches = new ArrayList<>();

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

        LiveMatch match = new LiveMatch(home, away, homeKey, awayKey);
        matches.add(match);
        return match.toMatch();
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

    private static String key(String normalizedTeamName) {
        return normalizedTeamName.toLowerCase(Locale.ROOT);
    }
}
