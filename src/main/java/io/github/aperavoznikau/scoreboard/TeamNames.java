package io.github.aperavoznikau.scoreboard;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validation and normalization rules for team names.
 */
final class TeamNames {

    // Same whitespace definition as String.strip() and String.isBlank().
    private static final Pattern WHITESPACE = Pattern.compile("\\p{javaWhitespace}+");

    private TeamNames() {
    }

    /**
     * Returns the display form of a team name: surrounding whitespace removed,
     * inner whitespace collapsed to a single space, case kept.
     *
     * @throws InvalidTeamNameException if the name is {@code null}, empty or blank
     */
    static String normalize(String teamName, String parameterName) {
        if (teamName == null || teamName.isBlank()) {
            throw new InvalidTeamNameException(parameterName + " must not be null or blank");
        }
        return WHITESPACE.matcher(teamName.strip()).replaceAll(" ");
    }

    /**
     * Returns the key used to compare normalized team names, ignoring case.
     */
    static String key(String normalizedTeamName) {
        return normalizedTeamName.toLowerCase(Locale.ROOT);
    }
}
