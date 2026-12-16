package at.aimon.session.postgres;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;

/**
 * Postgres-backed {@link TurnResumeLedger}: the turns a shutdown cut, waiting for any node's resumer (turn-resume
 * design §5.1).
 *
 * <p>
 * One row per session in {@code turn_resume_ledger} ({@code db/postgres/V5__turn_resume_ledger.sql}).
 * {@link #register} is an upsert that replaces the whole row. {@link #findDue} is one range query on the
 * {@code due_at} index. {@link #update} runs in one transaction: it locks the row with {@code SELECT ... FOR UPDATE},
 * applies the change in Java and writes or deletes the result — so two nodes claiming one session serialize on the row
 * lock and the second sees the first one's due time. With no row it writes nothing and does not call the change.
 *
 * <p>
 * All backend errors surface as {@link IllegalStateException} — the JDBC {@link SQLException} never crosses the module
 * boundary.
 */
public final class PostgresTurnResumeLedger implements TurnResumeLedger {

    private static final Logger log = LoggerFactory.getLogger(PostgresTurnResumeLedger.class);

    private static final String COLUMNS = "session_id, generation, agent_ref, context_discriminator, reason, "
            + "interrupted_at, interrupted_by, attempts, state, due_at";

    private static final String SQL_REGISTER = "INSERT INTO turn_resume_ledger (" + COLUMNS + ", updated_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (session_id) DO UPDATE SET "
            + "generation = EXCLUDED.generation, agent_ref = EXCLUDED.agent_ref, "
            + "context_discriminator = EXCLUDED.context_discriminator, reason = EXCLUDED.reason, "
            + "interrupted_at = EXCLUDED.interrupted_at, interrupted_by = EXCLUDED.interrupted_by, "
            + "attempts = EXCLUDED.attempts, state = EXCLUDED.state, due_at = EXCLUDED.due_at, "
            + "updated_at = EXCLUDED.updated_at";

    private static final String SQL_FIND_DUE = "SELECT " + COLUMNS
            + " FROM turn_resume_ledger WHERE due_at <= ? ORDER BY due_at, session_id LIMIT ?";

    private static final String SQL_LOCK = "SELECT " + COLUMNS
            + " FROM turn_resume_ledger WHERE session_id = ? FOR UPDATE";

    private static final String SQL_WRITE = "UPDATE turn_resume_ledger SET generation = ?, agent_ref = ?, "
            + "context_discriminator = ?, reason = ?, interrupted_at = ?, interrupted_by = ?, attempts = ?, "
            + "state = ?, due_at = ?, updated_at = ? WHERE session_id = ?";

    private static final String SQL_REMOVE = "DELETE FROM turn_resume_ledger WHERE session_id = ?";

    private final DataSource dataSource;
    private final Clock clock;

    /**
     * Creates a ledger with the system UTC clock.
     *
     * @param dataSource
     *            the JDBC data source (must not be null; owned by the caller)
     */
    public PostgresTurnResumeLedger(DataSource dataSource) {
        this(dataSource, Clock.systemUTC());
    }

    /**
     * Creates a ledger with an explicit clock, which stamps {@code updated_at}.
     *
     * @param dataSource
     *            the JDBC data source (must not be null; owned by the caller)
     * @param clock
     *            the clock (must not be null)
     */
    public PostgresTurnResumeLedger(DataSource dataSource, Clock clock) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void register(TurnResumeEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SQL_REGISTER)) {
            ps.setString(1, entry.getSessionId().value());
            ps.setString(2, entry.getGeneration());
            ps.setString(3, entry.getAgentRef());
            ps.setString(4, entry.getContextDiscriminator().orElse(null));
            ps.setString(5, entry.getReason().name());
            ps.setTimestamp(6, Timestamp.from(entry.getInterruptedAt()));
            ps.setString(7, entry.getInterruptedBy().orElse(null));
            ps.setInt(8, entry.getAttempts());
            ps.setString(9, entry.getState().name());
            ps.setTimestamp(10, Timestamp.from(entry.getDueAt()));
            ps.setTimestamp(11, Timestamp.from(clock.instant()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Postgres error registering the turn-resume entry of " + entry.getSessionId(), e);
        }
    }

    @Override
    public List<TurnResumeEntry> findDue(Instant now, int limit) {
        Objects.requireNonNull(now, "now must not be null");
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SQL_FIND_DUE)) {
            ps.setTimestamp(1, Timestamp.from(now));
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                final List<TurnResumeEntry> found = new ArrayList<>();
                while (rs.next()) {
                    found.add(read(rs));
                }
                return found;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Postgres error listing due turn-resume entries", e);
        }
    }

    @Override
    public Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        Objects.requireNonNull(change, "change must not be null");
        try (Connection c = dataSource.getConnection()) {
            final boolean autoCommit = c.getAutoCommit();
            final int isolation = c.getTransactionIsolation();
            // The row lock is what serializes two nodes, and that holds under READ COMMITTED: a stricter level would
            // turn the wait into a serialization failure, whatever the pool is configured with.
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                final TurnResumeEntry current;
                try (PreparedStatement ps = c.prepareStatement(SQL_LOCK)) {
                    ps.setString(1, sessionId.value());
                    try (ResultSet rs = ps.executeQuery()) {
                        current = rs.next() ? read(rs) : null;
                    }
                }
                if (current == null) {
                    c.commit();
                    return Optional.empty();
                }
                final TurnResumeEntry next = change.apply(current);
                if (next == null) {
                    try (PreparedStatement ps = c.prepareStatement(SQL_REMOVE)) {
                        ps.setString(1, sessionId.value());
                        ps.executeUpdate();
                    }
                } else {
                    if (!next.getSessionId().equals(sessionId)) {
                        throw new IllegalArgumentException(
                                "change returned an entry for " + next.getSessionId() + " while updating " + sessionId);
                    }
                    try (PreparedStatement ps = c.prepareStatement(SQL_WRITE)) {
                        ps.setString(1, next.getGeneration());
                        ps.setString(2, next.getAgentRef());
                        ps.setString(3, next.getContextDiscriminator().orElse(null));
                        ps.setString(4, next.getReason().name());
                        ps.setTimestamp(5, Timestamp.from(next.getInterruptedAt()));
                        ps.setString(6, next.getInterruptedBy().orElse(null));
                        ps.setInt(7, next.getAttempts());
                        ps.setString(8, next.getState().name());
                        ps.setTimestamp(9, Timestamp.from(next.getDueAt()));
                        ps.setTimestamp(10, Timestamp.from(clock.instant()));
                        ps.setString(11, sessionId.value());
                        ps.executeUpdate();
                    }
                }
                c.commit();
                return Optional.ofNullable(next);
            } catch (SQLException | RuntimeException e) {
                try {
                    c.rollback();
                } catch (SQLException rollback) {
                    e.addSuppressed(rollback);
                }
                throw e;
            } finally {
                try {
                    c.setAutoCommit(autoCommit);
                    c.setTransactionIsolation(isolation);
                } catch (SQLException restore) {
                    log.debug("Could not restore the connection after a turn-resume ledger update: {}",
                            restore.toString());
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Postgres error updating the turn-resume entry of " + sessionId, e);
        }
    }

    @Override
    public void remove(SessionId sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(SQL_REMOVE)) {
            ps.setString(1, sessionId.value());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Postgres error removing the turn-resume entry of " + sessionId, e);
        }
    }

    private static TurnResumeEntry read(ResultSet rs) throws SQLException {
        try {
            return TurnResumeEntry.builder().sessionId(SessionId.of(rs.getString("session_id")))
                    .generation(rs.getString("generation")).agentRef(rs.getString("agent_ref"))
                    .contextDiscriminator(rs.getString("context_discriminator"))
                    .reason(InterruptReason.fromWireName(rs.getString("reason")))
                    .interruptedAt(rs.getTimestamp("interrupted_at").toInstant())
                    .interruptedBy(rs.getString("interrupted_by")).attempts(rs.getInt("attempts"))
                    .state(TurnResumeEntry.State.fromWireName(rs.getString("state")))
                    .dueAt(rs.getTimestamp("due_at").toInstant()).build();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalStateException("Unreadable turn_resume_ledger row: " + e.getMessage(), e);
        }
    }
}
