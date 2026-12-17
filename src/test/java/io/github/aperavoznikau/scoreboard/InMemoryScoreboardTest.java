package io.github.aperavoznikau.scoreboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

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
    void startMatchStripsSurroundingWhitespaceAndKeepsCase() {
        Match match = scoreboard.startMatch(" \u2003Costa Rica\t", "USA");

        assertEquals(new Match("Costa Rica", "USA", 0, 0), match);
    }

    @Test
    void startMatchKeepsWhitespaceInsideName() {
        Match match = scoreboard.startMatch("Costa  Rica", "USA");

        assertEquals(new Match("Costa  Rica", "USA", 0, 0), match);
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

        Match match = scoreboard.updateScore(" costa RICA ", "usa", 1, 0);

        assertEquals(new Match("Costa Rica", "USA", 1, 0), match);
    }

    @Test
    void updateScoreAcceptsScoreBoundaries() {
        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(new Match("Mexico", "Canada", 0, Integer.MAX_VALUE),
                scoreboard.updateScore("Mexico", "Canada", 0, Integer.MAX_VALUE));
        assertEquals(new Match("Mexico", "Canada", Integer.MAX_VALUE, 0),
                scoreboard.updateScore("Mexico", "Canada", Integer.MAX_VALUE, 0));
        assertEquals(new Match("Mexico", "Canada", Integer.MAX_VALUE, Integer.MAX_VALUE),
                scoreboard.updateScore("Mexico", "Canada", Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @ParameterizedTest
    @CsvSource({"-1, 0", "0, -1", "-2147483648, 0"})
    void updateScoreRejectsNegativeScore(int homeScore, int awayScore) {
        scoreboard.startMatch("Mexico", "Canada");

        assertThrows(NegativeScoreException.class,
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
    void updateScoreRejectsFinishedMatch() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.finishMatch("Mexico", "Canada");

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
    void updateScoreRejectedLeavesScoreUnchanged() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 2, 1);

        assertThrows(NegativeScoreException.class, () -> scoreboard.updateScore("Mexico", "Canada", -1, 0));
        assertThrows(MatchNotFoundException.class, () -> scoreboard.updateScore("Canada", "Mexico", 0, 0));

        assertEquals(List.of(new Match("Mexico", "Canada", 2, 1)), scoreboard.getSummary());
    }

    @Test
    void updateScoreChecksScoresBeforeLookingUpMatch() {
        assertThrows(NegativeScoreException.class, () -> scoreboard.updateScore("Mexico", "Canada", -1, 0));
    }

    @Test
    void finishMatchReturnsFinalScore() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 0, 5);

        Match match = scoreboard.finishMatch("Mexico", "Canada");

        assertEquals(new Match("Mexico", "Canada", 0, 5), match);
    }

    @Test
    void finishMatchRemovesMatchFromSummary() {
        scoreboard.startMatch("Mexico", "Canada");

        scoreboard.finishMatch("Mexico", "Canada");

        assertEquals(List.of(), scoreboard.getSummary());
    }

    @Test
    void finishMatchLeavesOtherMatchesInProgress() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.startMatch("Spain", "Brazil");
        scoreboard.startMatch("Germany", "France");

        scoreboard.finishMatch("Spain", "Brazil");

        assertEquals(List.of(
                new Match("Germany", "France", 0, 0),
                new Match("Mexico", "Canada", 0, 0)
        ), scoreboard.getSummary());
    }

    @Test
    void finishMatchRejectsMatchNotInProgress() {
        assertThrows(MatchNotFoundException.class, () -> scoreboard.finishMatch("Mexico", "Canada"));
    }

    @Test
    void finishMatchRejectsAlreadyFinishedMatch() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.finishMatch("Mexico", "Canada");

        assertThrows(MatchNotFoundException.class, () -> scoreboard.finishMatch("Mexico", "Canada"));
    }

    @Test
    void finishMatchRejectsSwappedHomeAndAwayTeams() {
        scoreboard.startMatch("Mexico", "Canada");

        assertThrows(MatchNotFoundException.class, () -> scoreboard.finishMatch("Canada", "Mexico"));
        assertEquals(List.of(new Match("Mexico", "Canada", 0, 0)), scoreboard.getSummary());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void finishMatchRejectsInvalidTeamName(String invalidName) {
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.finishMatch(invalidName, "Canada"));
        assertThrows(InvalidTeamNameException.class, () -> scoreboard.finishMatch("Mexico", invalidName));
    }

    @Test
    void finishMatchFindsMatchByNormalizedNamesAndKeepsNamesFromStart() {
        scoreboard.startMatch("Costa Rica", "USA");

        Match match = scoreboard.finishMatch(" costa RICA ", "usa");

        assertEquals(new Match("Costa Rica", "USA", 0, 0), match);
    }

    @Test
    void finishMatchAllowsSameTeamsToStartAgain() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 2, 2);
        scoreboard.finishMatch("Mexico", "Canada");

        Match match = scoreboard.startMatch("Canada", "Mexico");

        assertEquals(new Match("Canada", "Mexico", 0, 0), match);
    }

    @Test
    void getSummaryIsEmptyForNewBoard() {
        assertEquals(List.of(), scoreboard.getSummary());
    }

    @Test
    void getSummaryReturnsStartedMatch() {
        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(List.of(new Match("Mexico", "Canada", 0, 0)), scoreboard.getSummary());
    }

    @Test
    void getSummaryOrdersByTotalScoreDescending() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.startMatch("Spain", "Brazil");
        scoreboard.updateScore("Mexico", "Canada", 3, 2);
        scoreboard.updateScore("Spain", "Brazil", 1, 0);

        assertEquals(List.of(
                new Match("Mexico", "Canada", 3, 2),
                new Match("Spain", "Brazil", 1, 0)
        ), scoreboard.getSummary());
    }

    @Test
    void getSummaryOrdersByTotalScoreEvenWhenTotalExceedsIntRange() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.startMatch("Spain", "Brazil");
        scoreboard.updateScore("Mexico", "Canada", Integer.MAX_VALUE, 1);
        scoreboard.updateScore("Spain", "Brazil", 1, 0);

        assertEquals(List.of(
                new Match("Mexico", "Canada", Integer.MAX_VALUE, 1),
                new Match("Spain", "Brazil", 1, 0)
        ), scoreboard.getSummary());
    }

    @Test
    void getSummaryOrdersTiesByMostRecentlyStartedFirst() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.startMatch("Spain", "Brazil");

        assertEquals(List.of(
                new Match("Spain", "Brazil", 0, 0),
                new Match("Mexico", "Canada", 0, 0)
        ), scoreboard.getSummary());
    }

    @Test
    void getSummaryBreaksTiesByStartOrderNotByUpdateOrder() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.startMatch("Spain", "Brazil");
        scoreboard.updateScore("Spain", "Brazil", 1, 1);
        scoreboard.updateScore("Mexico", "Canada", 1, 1);

        assertEquals(List.of(
                new Match("Spain", "Brazil", 1, 1),
                new Match("Mexico", "Canada", 1, 1)
        ), scoreboard.getSummary());
    }

    @Test
    void getSummaryMatchesTaskExample() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.startMatch("Spain", "Brazil");
        scoreboard.startMatch("Germany", "France");
        scoreboard.startMatch("Uruguay", "Italy");
        scoreboard.startMatch("Argentina", "Australia");
        scoreboard.updateScore("Mexico", "Canada", 0, 5);
        scoreboard.updateScore("Spain", "Brazil", 10, 2);
        scoreboard.updateScore("Germany", "France", 2, 2);
        scoreboard.updateScore("Uruguay", "Italy", 6, 6);
        scoreboard.updateScore("Argentina", "Australia", 3, 1);

        assertEquals(List.of(
                new Match("Uruguay", "Italy", 6, 6),
                new Match("Spain", "Brazil", 10, 2),
                new Match("Mexico", "Canada", 0, 5),
                new Match("Argentina", "Australia", 3, 1),
                new Match("Germany", "France", 2, 2)
        ), scoreboard.getSummary());
    }

    @Test
    void getSummaryReturnsUnmodifiableList() {
        scoreboard.startMatch("Mexico", "Canada");
        List<Match> summary = scoreboard.getSummary();

        assertThrows(UnsupportedOperationException.class, () -> summary.add(new Match("Spain", "Brazil", 0, 0)));
    }

    @Test
    void getSummaryIsNotAffectedByLaterUpdates() {
        scoreboard.startMatch("Mexico", "Canada");
        List<Match> summary = scoreboard.getSummary();

        scoreboard.updateScore("Mexico", "Canada", 1, 0);
        scoreboard.startMatch("Spain", "Brazil");

        assertEquals(List.of(new Match("Mexico", "Canada", 0, 0)), summary);
    }
}
