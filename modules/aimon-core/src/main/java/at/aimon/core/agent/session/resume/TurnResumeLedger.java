package at.aimon.core.agent.session.resume;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import at.aimon.core.agent.session.SessionId;

/**
 * Where the sessions whose turns a shutdown cut wait to be continued (design
 * {@code docs/design/session/turn-resume.md} §5).
 *
 * <p>
 * The router writes an entry for each turn it is about to cut in {@code closeGracefully}; a {@code TurnResumer} on
 * any node reads the due ones, claims, checks and resubmits. For that to survive the process that shuts down, the
 * ledger must outlive it — {@link InMemoryTurnResumeLedger} exists for tests and contract suites, and a stack given
 * only that resumes nothing. The session backends ship shared implementations.
 *
 * <p>
 * <b>Atomicity.</b> {@link #update} must be atomic per session: several nodes sweep the same ledger, and a node's
 * router may register a new generation while another node is settling the previous one. A plain read-then-write would
 * lose one of them. {@link #register} replaces an entry wholesale and need not compare anything.
 *
 * <p>
 * Implementations must be thread-safe. A method that fails throws an unchecked exception; the router logs and carries
 * on with shutdown, and the resumer tries that entry on a later sweep.
 */
public interface TurnResumeLedger {

    /**
     * Records an entry, replacing any the session already has — the later shutdown wins.
     *
     * @param entry
     *            the entry (must not be null)
     */
    void register(TurnResumeEntry entry);

    /**
     * Lists entries whose {@link TurnResumeEntry#getDueAt() due time} is at or before {@code now}, earliest first.
     * Reads only; a caller claims an entry by moving its due time with {@link #update}.
     *
     * @param now
     *            the instant to compare against (must not be null)
     * @param limit
     *            the most entries to return (must be positive)
     * @return the due entries, earliest first (never null)
     */
    List<TurnResumeEntry> findDue(Instant now, int limit);

    /**
     * Atomically replaces an existing entry with what {@code change} makes of it, or removes it if {@code change}
     * returns null. Never creates one: with no entry for the session nothing happens and {@code change} is not called.
     *
     * @param sessionId
     *            the session (must not be null)
     * @param change
     *            maps the current entry to the new one, or to null to remove it; must keep the session id, and may be
     *            called more than once by an implementation that retries, so it must be side-effect free (must not be
     *            null)
     * @return the entry now stored, empty if there was none or it was removed
     * @throws IllegalArgumentException
     *             if {@code change} returns an entry for another session
     */
    Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change);

    /**
     * Removes a session's entry whatever its generation. For session deletion only — the resumer removes through
     * {@link #update} so it never removes a generation it did not read.
     *
     * @param sessionId
     *            the session (must not be null)
     */
    void remove(SessionId sessionId);
}
