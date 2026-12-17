package io.github.aperavoznikau.scoreboard;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static io.github.aperavoznikau.scoreboard.EventType.MATCH_FINISHED;
import static io.github.aperavoznikau.scoreboard.EventType.MATCH_STARTED;
import static io.github.aperavoznikau.scoreboard.EventType.SCORE_UPDATED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InMemoryScoreboardEventsTest {

    private final Scoreboard scoreboard = new InMemoryScoreboard();
    private final List<ScoreboardEvent> events = new ArrayList<>();

    @Test
    void startMatchSendsMatchStarted() {
        scoreboard.subscribe(events::add);

        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(List.of(event(MATCH_STARTED, "Mexico", "Canada", 0, 0)), events);
    }

    @Test
    void updateScoreSendsScoreUpdatedWithNewScore() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.subscribe(events::add);

        scoreboard.updateScore("Mexico", "Canada", 0, 5);

        assertEquals(List.of(event(SCORE_UPDATED, "Mexico", "Canada", 0, 5)), events);
    }

    @Test
    void updateScoreSendsScoreUpdatedEvenWhenScoreDoesNotChange() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.subscribe(events::add);

        scoreboard.updateScore("Mexico", "Canada", 0, 0);

        assertEquals(List.of(event(SCORE_UPDATED, "Mexico", "Canada", 0, 0)), events);
    }

    @Test
    void finishMatchSendsMatchFinishedWithFinalScore() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 0, 5);
        scoreboard.subscribe(events::add);

        scoreboard.finishMatch("Mexico", "Canada");

        assertEquals(List.of(event(MATCH_FINISHED, "Mexico", "Canada", 0, 5)), events);
    }

    @Test
    void rejectedCallSendsNoEvent() {
        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.subscribe(events::add);

        assertThrows(TeamAlreadyPlayingException.class, () -> scoreboard.startMatch("Mexico", "Spain"));
        assertThrows(NegativeScoreException.class, () -> scoreboard.updateScore("Mexico", "Canada", -1, 0));
        assertThrows(MatchNotFoundException.class, () -> scoreboard.finishMatch("Spain", "Brazil"));

        assertEquals(List.of(), events);
    }

    @Test
    void listenersReceiveEventsInSubscriptionOrder() {
        List<String> calls = new ArrayList<>();
        scoreboard.subscribe(event -> calls.add("first"));
        scoreboard.subscribe(event -> calls.add("second"));

        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(List.of("first", "second"), calls);
    }

    @Test
    void throwingListenerDoesNotBreakOperationOrOtherListeners() {
        scoreboard.subscribe(event -> {
            throw new IllegalStateException("listener bug");
        });
        scoreboard.subscribe(events::add);

        Match match = scoreboard.startMatch("Mexico", "Canada");

        assertEquals(new Match("Mexico", "Canada", 0, 0), match);
        assertEquals(List.of(match), scoreboard.getSummary());
        assertEquals(List.of(event(MATCH_STARTED, "Mexico", "Canada", 0, 0)), events);
    }

    @Test
    void closedSubscriptionReceivesNothing() {
        Subscription subscription = scoreboard.subscribe(events::add);

        subscription.close();
        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(List.of(), events);
    }

    @Test
    void secondCloseDoesNotRemoveAnotherSubscriptionOfSameListener() {
        ScoreboardListener listener = events::add;
        Subscription first = scoreboard.subscribe(listener);
        scoreboard.subscribe(listener);

        first.close();
        first.close();
        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(List.of(event(MATCH_STARTED, "Mexico", "Canada", 0, 0)), events);
    }

    @Test
    void subscribeRejectsNullListener() {
        assertThrows(InvalidListenerException.class, () -> scoreboard.subscribe(null));
    }

    @Test
    void listenerSubscribedDuringDeliveryReceivesOnlyLaterEvents() {
        scoreboard.subscribe(event -> {
            if (event.type() == MATCH_STARTED) {
                scoreboard.subscribe(events::add);
            }
        });

        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 1, 0);

        assertEquals(List.of(event(SCORE_UPDATED, "Mexico", "Canada", 1, 0)), events);
    }

    @Test
    void listenerChangingBoardGetsReentrancyExceptionAndBoardIsUnchanged() {
        scoreboard.startMatch("Mexico", "Canada");
        AtomicReference<RuntimeException> thrownInListener = new AtomicReference<>();
        scoreboard.subscribe(event -> {
            try {
                scoreboard.updateScore("Mexico", "Canada", 9, 9);
            } catch (RuntimeException e) {
                thrownInListener.set(e);
            }
        });

        scoreboard.updateScore("Mexico", "Canada", 1, 0);

        assertInstanceOf(ListenerReentrancyException.class, thrownInListener.get());
        assertEquals(List.of(new Match("Mexico", "Canada", 1, 0)), scoreboard.getSummary());
    }

    @Test
    void listenerCannotStartOrFinishMatch() {
        scoreboard.startMatch("Mexico", "Canada");
        List<RuntimeException> thrownInListener = new ArrayList<>();
        scoreboard.subscribe(event -> {
            try {
                scoreboard.startMatch("Spain", "Brazil");
            } catch (RuntimeException e) {
                thrownInListener.add(e);
            }
            try {
                scoreboard.finishMatch("Mexico", "Canada");
            } catch (RuntimeException e) {
                thrownInListener.add(e);
            }
        });

        scoreboard.updateScore("Mexico", "Canada", 1, 0);

        assertEquals(2, thrownInListener.size());
        thrownInListener.forEach(e -> assertInstanceOf(ListenerReentrancyException.class, e));
        assertEquals(List.of(new Match("Mexico", "Canada", 1, 0)), scoreboard.getSummary());
    }

    @Test
    void listenerPassingInvalidArgumentsGetsArgumentExceptionFirst() {
        scoreboard.startMatch("Mexico", "Canada");
        AtomicReference<RuntimeException> thrownInListener = new AtomicReference<>();
        scoreboard.subscribe(event -> {
            try {
                scoreboard.updateScore("Mexico", "Canada", -1, 0);
            } catch (RuntimeException e) {
                thrownInListener.set(e);
            }
        });

        scoreboard.updateScore("Mexico", "Canada", 1, 0);

        assertInstanceOf(NegativeScoreException.class, thrownInListener.get());
    }

    @Test
    void errorFromListenerPropagatesAfterChangeAndReleasesLock() {
        scoreboard.subscribe(event -> {
            if (event.type() == MATCH_STARTED) {
                throw new Error("fatal listener failure");
            }
        });
        scoreboard.subscribe(events::add);

        assertThrows(Error.class, () -> scoreboard.startMatch("Mexico", "Canada"));

        assertEquals(List.of(new Match("Mexico", "Canada", 0, 0)), scoreboard.getSummary());
        assertEquals(List.of(), events, "an Error skips the remaining listeners");
        // A lock left held by this thread would make the next call look like a call from a listener.
        assertEquals(new Match("Mexico", "Canada", 1, 0), scoreboard.updateScore("Mexico", "Canada", 1, 0));
    }

    @Test
    void matchFinishedIsSentAfterMatchIsRemoved() {
        scoreboard.startMatch("Mexico", "Canada");
        AtomicReference<List<Match>> summaryInListener = new AtomicReference<>();
        scoreboard.subscribe(event -> summaryInListener.set(scoreboard.getSummary()));

        scoreboard.finishMatch("Mexico", "Canada");

        assertEquals(List.of(), summaryInListener.get());
    }

    @Test
    void listenerClosingItsSubscriptionDuringDeliveryReceivesNoLaterEvents() {
        AtomicReference<Subscription> subscription = new AtomicReference<>();
        subscription.set(scoreboard.subscribe(event -> {
            events.add(event);
            subscription.get().close();
        }));

        scoreboard.startMatch("Mexico", "Canada");
        scoreboard.updateScore("Mexico", "Canada", 1, 0);

        assertEquals(List.of(event(MATCH_STARTED, "Mexico", "Canada", 0, 0)), events);
    }

    @Test
    void listenerCanReadSummaryIncludingTheChange() {
        AtomicReference<List<Match>> summaryInListener = new AtomicReference<>();
        scoreboard.subscribe(event -> summaryInListener.set(scoreboard.getSummary()));

        scoreboard.startMatch("Mexico", "Canada");

        assertEquals(List.of(new Match("Mexico", "Canada", 0, 0)), summaryInListener.get());
    }

    private static ScoreboardEvent event(EventType type, String home, String away, int homeScore, int awayScore) {
        return new ScoreboardEvent(type, new Match(home, away, homeScore, awayScore));
    }
}
