package io.github.aperavoznikau.scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * In-memory implementation of {@link Scoreboard}.
 *
 * <p>Thread-safe. Arguments are validated before any lock is taken. Methods that change the
 * board run under a write lock, so a check and the change that follows it (for example,
 * "team is not playing" and adding the match) are atomic. {@link #getSummary()} runs under
 * a read lock, so concurrent readers do not block each other and always see a consistent state.
 */
public final class InMemoryScoreboard implements Scoreboard {

    private static final Comparator<LiveMatch> SUMMARY_ORDER =
            Comparator.comparingInt(LiveMatch::totalScore).reversed()
                    .thenComparing(Comparator.comparingLong(LiveMatch::startSequence).reversed());

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    // Both fields, and the LiveMatch objects in the list, are accessed only under the lock.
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

        lock.writeLock().lock();
        try {
            requireNotPlaying(home, homeKey);
            requireNotPlaying(away, awayKey);

            LiveMatch match = new LiveMatch(home, away, homeKey, awayKey, nextStartSequence++);
            matches.add(match);
            return match.toMatch();
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public Match updateScore(String homeTeam, String awayTeam, int homeScore, int awayScore) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");
        Scores.requireValid(homeScore, "homeScore");
        Scores.requireValid(awayScore, "awayScore");

        lock.writeLock().lock();
        try {
            LiveMatch match = findMatch(home, away);
            match.updateScore(homeScore, awayScore);
            return match.toMatch();
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public Match finishMatch(String homeTeam, String awayTeam) {
        String home = TeamNames.normalize(homeTeam, "homeTeam");
        String away = TeamNames.normalize(awayTeam, "awayTeam");

        lock.writeLock().lock();
        try {
            LiveMatch match = findMatch(home, away);
            matches.remove(match);
            return match.toMatch();
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public List<Match> getSummary() {
        lock.readLock().lock();
        try {
            return matches.stream()
                    .sorted(SUMMARY_ORDER)
                    .map(LiveMatch::toMatch)
                    .toList();
        } finally {
            lock.readLock().unlock();
        }
    }

    // Caller must hold the write lock.
    private LiveMatch findMatch(String home, String away) {
        String homeKey = TeamNames.key(home);
        String awayKey = TeamNames.key(away);
        return matches.stream()
                .filter(match -> match.isBetween(homeKey, awayKey))
                .findFirst()
                .orElseThrow(() -> new MatchNotFoundException(home, away));
    }

    // Caller must hold the write lock.
    private void requireNotPlaying(String team, String teamKey) {
        if (matches.stream().anyMatch(match -> match.involves(teamKey))) {
            throw new TeamAlreadyPlayingException(team);
        }
    }
}
