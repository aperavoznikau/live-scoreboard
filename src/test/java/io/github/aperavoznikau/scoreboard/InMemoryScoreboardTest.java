package io.github.aperavoznikau.scoreboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

    @Test
    void updateScoreSetsBothScores() {
        scoreboard.startMatch("Mexico", "Canada");

        Match match = scoreboard.updateScore("Mexico", "Canada", 0, 5);

        assertEquals(new Match("Mexico", "Canada", 0, 5), match);
    }

    @Test
    void updateScoreAllowsLowerScoreAsCorrection() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 2, 1);

        Match match = scoreboard.updateScore("Mexico", "Canada", 1, 1);

        assertEquals(new Match("Mexico", "Canada", 1, 1), match);
    }

    @Test
    void updateScoreFindsMatchByNormalizedNamesAndKeepsNamesFromStart() {
        scoreboard.startMatch("Costa Rica", "USA");

        Match match = scoreboard.updateScore(" costa  RICA", "usa", 1, 0);

        assertEquals(new Match("Costa Rica", "USA", 1, 0), match);
    }

    @Test
    void updateScoreAcceptsScoreBoundaries() {
        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(new Match("Mexico", "Canada", 0, 999), scoreboard.updateScore("Mexico", "Canada", 0, 999));
        assertEquals(new Match("Mexico", "Canada", 999, 0), scoreboard.updateScore("Mexico", "Canada", 999, 0));
    }

    @ParameterizedTest
    @CsvSource({"-1, 0", "0, -1", "-2147483648, 0"})
    void updateScoreRejectsNegativeScore(int homeScore, int awayScore) {
        scoreboard.startMatch("Mexico", "Canada");

        assertThrows(NegativeScoreException.class,
                () -> scoreboard.updateScore("Mexico", "Canada", homeScore, awayScore));
    }

    @ParameterizedTest
    @CsvSource({"1000, 0", "0, 1000", "2147483647, 0"})
    void updateScoreRejectsScoreAboveMaximum(int homeScore, int awayScore) {
        scoreboard.startMatch("Mexico", "Canada");

        assertThrows(ScoreTooHighException.class,
                () -> scoreboard.updateScore("Mexico", "Canada", homeScore, awayScore));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void updateScoreRejectsInvalidTeamName(String invalidName) {
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.updateScore(invalidName, "Canada", 1, 0));
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.updateScore("Mexico", invalidName, 1, 0));
    }

    @Test
    void updateScoreRejectsMatchNotInProgress() {
        assertThrows(MatchNotFoundException.class, () -> scoreboard.updateScore("Mexico", "Canada", 1, 0));
    }

    @Test
    void updateScoreRejectsSwappedHomeAndAwayTeams() {
        scoreboard.startMatch("Mexico", "Canada");

        assertThrows(MatchNotFoundException.class, () -> scoreboard.updateScore("Canada", "Mexico", 1, 0));
    }

    @Test
    void updateScoreChecksNamesBeforeScores() {
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.updateScore(" ", "Canada", -1, 0));
    }

    @Test
    void updateScoreChecksScoresBeforeLookingUpMatch() {
        assertThrows(NegativeScoreException.class, () -> scoreboard.updateScore("Mexico", "Canada", -1, 0));
        assertThrows(ScoreTooHighException.class, () -> scoreboard.updateScore("Mexico", "Canada", 1000, 0));
    }
}
