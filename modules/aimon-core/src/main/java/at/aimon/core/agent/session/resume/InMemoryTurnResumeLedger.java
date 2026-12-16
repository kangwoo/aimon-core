package at.aimon.core.agent.session.resume;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.UnaryOperator;

import at.aimon.core.agent.session.SessionId;

/**
 * A {@link TurnResumeLedger} in this process's memory.
 *
 * <p>
 * <b>Resumes nothing across a restart.</b> The entries die with the process that wrote them during its shutdown, and
 * that process's resumer has already stopped by then. It is here for tests and for the shared contract suite; a stack
 * that wants turns resumed supplies a session backend's ledger.
 */
public final class InMemoryTurnResumeLedger implements TurnResumeLedger {

    private final ConcurrentMap<SessionId, TurnResumeEntry> entries = new ConcurrentHashMap<>();

    @Override
    public void register(TurnResumeEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        entries.put(entry.getSessionId(), entry);
    }

    @Override
    public List<TurnResumeEntry> findDue(Instant now, int limit) {
        Objects.requireNonNull(now, "now must not be null");
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        return entries.values().stream().filter(e -> !e.getDueAt().isAfter(now))
                .sorted(Comparator.comparing(TurnResumeEntry::getDueAt)).limit(limit).toList();
    }

    @Override
    public Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        Objects.requireNonNull(change, "change must not be null");
        return Optional.ofNullable(entries.computeIfPresent(sessionId, (id, current) -> {
            final TurnResumeEntry next = change.apply(current);
            if (next != null && !next.getSessionId().equals(id)) {
                throw new IllegalArgumentException(
                        "change returned an entry for " + next.getSessionId() + " while updating " + id);
            }
            return next;
        }));
    }

    @Override
    public void remove(SessionId sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        entries.remove(sessionId);
    }
}
