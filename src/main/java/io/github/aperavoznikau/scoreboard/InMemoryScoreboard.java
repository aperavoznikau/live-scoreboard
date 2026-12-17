package io.github.aperavoznikau.scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-memory implementation of {@link Scoreboard}.
 *
 * <p>Thread-safe. Arguments are validated before the lock is taken. Every method that reads
 * or changes the board then runs in a {@code synchronized} block on one private lock, so a
 * check and the change that follows it (for example, "team is not playing" and adding the
 * match) are atomic, and {@link #getSummary()} always sees a consistent state.
 *
 * <p>Events are delivered to listeners while the lock is held, which keeps them in the exact
 * order of the changes. See {@link ScoreboardListener} for what this means for listeners.
 */
public final class InMemoryScoreboard implements Scoreboard {

    private static final System.Logger LOGGER = System.getLogger(InMemoryScoreboard.class.getName());
    private static final Comparator<LiveMatch> SUMMARY_ORDER =
            Comparator.comparingLong(LiveMatch::totalScore).reversed()
                    .thenComparing(Comparator.comparingLong(LiveMatch::startSequence).reversed());

    // Private, so no outside code can synchronize on it and interfere with the board.
    private final Object lock = new Object();

    // Both fields, and the LiveMatch objects in the list, are accessed only under the lock.
    private final List<LiveMatch> matches = new ArrayList<>();
    private long nextStartSequence;

    // Thread-safe on its own: subscribing or unsubscribing during delivery is allowed.
    private final List<ScoreboardListener> listeners = new CopyOnWriteArrayList<>();

    @Override
    public Match startMatch(String homeTeam, String awayTeam) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");
        String homeKey = TeamNames.key(home);
        String awayKey = TeamNames.key(away);
        if (homeKey.equals(awayKey)) {
            throw new SameTeamException(home);
        }
        requireNotCalledFromListener();

        synchronized (lock) {
            requireNotPlaying(home, homeKey);
            requireNotPlaying(away, awayKey);

            LiveMatch match = new LiveMatch(home, away, homeKey, awayKey, nextStartSequence++);
            matches.add(match);
            Match snapshot = match.toMatch();
            publish(EventType.MATCH_STARTED, snapshot);
            return snapshot;
        }
    }

    @Override
    public Match updateScore(String homeTeam, String awayTeam, int homeScore, int awayScore) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");
        requireNotNegative(homeScore, "homeScore");
        requireNotNegative(awayScore, "awayScore");
        requireNotCalledFromListener();

        synchronized (lock) {
            LiveMatch match = findMatch(home, away);
            match.updateScore(homeScore, awayScore);
            Match snapshot = match.toMatch();
            publish(EventType.SCORE_UPDATED, snapshot);
            return snapshot;
        }
    }

    @Override
    public Match finishMatch(String homeTeam, String awayTeam) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");
        requireNotCalledFromListener();

        synchronized (lock) {
            LiveMatch match = findMatch(home, away);
            matches.remove(match);
            Match snapshot = match.toMatch();
            publish(EventType.MATCH_FINISHED, snapshot);
            return snapshot;
        }
    }

    @Override
    public List<Match> getSummary() {
        // A listener may call this during delivery: synchronized is reentrant.
        synchronized (lock) {
            return matches.stream()
                    .sorted(SUMMARY_ORDER)
                    .map(LiveMatch::toMatch)
                    .toList();
        }
    }

    @Override
    public Subscription subscribe(ScoreboardListener listener) {
        if (listener == null) {
            throw new InvalidListenerException();
        }
        listeners.add(listener);

        AtomicBoolean closed = new AtomicBoolean();
        return () -> {
            if (closed.compareAndSet(false, true)) {
                listeners.remove(listener);
            }
        };
    }

    // Outside event delivery no caller holds the lock when entering a public method,
    // so holding it here means the call comes from a listener.
    private void requireNotCalledFromListener() {
        if (Thread.holdsLock(lock)) {
            throw new ListenerReentrancyException();
        }
    }

    // Caller must hold the lock.
    private void publish(EventType type, Match match) {
        ScoreboardEvent event = new ScoreboardEvent(type, match);
        for (ScoreboardListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException e) {
                LOGGER.log(System.Logger.Level.WARNING, "Listener failed on " + event, e);
            }
        }
    }

    // Caller must hold the lock.
    private LiveMatch findMatch(String home, String away) {
        String homeKey = TeamNames.key(home);
        String awayKey = TeamNames.key(away);
        return matches.stream()
                .filter(match -> match.isBetween(homeKey, awayKey))
                .findFirst()
                .orElseThrow(() -> new MatchNotFoundException(home, away));
    }

    // Caller must hold the lock.
    private void requireNotPlaying(String team, String teamKey) {
        if (matches.stream().anyMatch(match -> match.involves(teamKey))) {
            throw new TeamAlreadyPlayingException(team);
        }
    }

    private static void requireNotNegative(int score, String parameterName) {
        if (score < 0) {
            throw new NegativeScoreException(parameterName, score);
        }
    }
}
