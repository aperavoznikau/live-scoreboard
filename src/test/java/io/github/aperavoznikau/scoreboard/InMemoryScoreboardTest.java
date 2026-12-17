package io.github.aperavoznikau.scoreboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryScoreboardTest {

    private final Scoreboard scoreboard = new InMemoryScoreboard();

    @Test
    void startMatchReturnsMatchWithZeroScore() {
        Match match = scoreboard.startMatch("Mexico", "Canada");

        assertEquals(new Match("Mexico", "Canada", 0, 0), match);
    }

    @Test
    void startMatchNormalizesWhitespaceAndKeepsCase() {
        Match match = scoreboard.startMatch("  Costa \t\u2003Rica ", "USA");

        assertEquals(new Match("Costa Rica", "USA", 0, 0), match);
    }

    @Test
    void startMatchAllowsSeveralMatchesInProgress() {
        scoreboard.startMatch("Mexico", "Canada");

        assertDoesNotThrow(() -> scoreboard.startMatch("Spain", "Brazil"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void startMatchRejectsInvalidHomeTeamName(String invalidName) {
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.startMatch(invalidName, "Canada"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void startMatchRejectsInvalidAwayTeamName(String invalidName) {
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.startMatch("Mexico", invalidName));
    }

    @Test
    void startMatchRejectsSameTeamIgnoringCaseAndWhitespace() {
        assertThrows(SameTeamException.class, () -> scoreboard.startMatch("Spain", "  SPAIN "));
    }

    @Test
    void startMatchRejectsHomeTeamAlreadyPlaying() {
        scoreboard.startMatch("Spain", "Brazil");

        TeamAlreadyPlayingException exception = assertThrows(TeamAlreadyPlayingException.class,
                () -> scoreboard.startMatch("brazil", "Italy"));
        assertTrue(exception.getMessage().contains("brazil"));
    }

    @Test
    void startMatchRejectsAwayTeamAlreadyPlaying() {
        scoreboard.startMatch("Spain", "Brazil");

        TeamAlreadyPlayingException exception = assertThrows(TeamAlreadyPlayingException.class,
                () -> scoreboard.startMatch("Italy", "SPAIN"));
        assertTrue(exception.getMessage().contains("SPAIN"));
    }

    @Test
    void startMatchChecksNamesBeforeSameTeam() {
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.startMatch(" ", " "));
    }

    @Test
    void startMatchChecksSameTeamBeforeAlreadyPlaying() {
        scoreboard.startMatch("Spain", "Brazil");

        assertThrows(SameTeamException.class, () -> scoreboard.startMatch("Spain", "spain"));
    }

    @Test
    void startMatchRejectedLeavesBoardUnchanged() {
        scoreboard.startMatch("Spain", "Brazil");
        assertThrows(TeamAlreadyPlayingException.class, () -> scoreboard.startMatch("Italy", "Spain"));

        assertDoesNotThrow(() -> scoreboard.startMatch("Italy", "Germany"));
    }
}
