package io.github.aperavoznikau.scoreboard;

import java.util.Locale;

/**
 * Validation and normalization rules for team names.
 */
final class TeamNames {

    private TeamNames() {
    }

    /**
     * Returns the display form of a team name: surrounding whitespace removed;
     * case and whitespace inside the name are kept.
     *
     * @throws InvalidTeamNameException if the name is {@code null}, empty or blank
     */
    static String normalize(String teamName, String parameterName) {
        if (teamName == null || teamName.isBlank()) {
            throw new InvalidTeamNameException(parameterName + " must not be null or blank");
        }
        return teamName.strip();
    }

    /**
     * Returns the key used to compare normalized team names, ignoring case.
     */
    static String key(String normalizedTeamName) {
        return normalizedTeamName.toLowerCase(Locale.ROOT);
    }
}
