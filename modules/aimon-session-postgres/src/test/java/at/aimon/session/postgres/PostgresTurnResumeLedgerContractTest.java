package at.aimon.session.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.session.testkit.AbstractTurnResumeLedgerContractTest;

@DisplayName("PostgresTurnResumeLedger — the TurnResumeLedger contract")
@Tag("docker")
class PostgresTurnResumeLedgerContractTest extends AbstractTurnResumeLedgerContractTest {

    private TurnResumeLedger ledger;

    @BeforeEach
    void setUp() {
        PostgresTestSupport.truncateAll();
        ledger = new PostgresTurnResumeLedger(PostgresTestSupport.dataSource());
    }

    @Override
    protected TurnResumeLedger ledger() {
        return ledger;
    }

    /** Its own instance; every update takes its own connection from the pool, as another node's would. */
    @Override
    protected TurnResumeLedger otherNodeLedger() {
        return new PostgresTurnResumeLedger(PostgresTestSupport.dataSource());
    }

    @Test
    @DisplayName("a state this build does not define reads back as SUBMITTED")
    void unknownStateDecodesAsSubmitted() throws SQLException {
        final Instant t0 = Instant.parse("2026-12-16T09:12:03.123Z");
        ledger.register(TurnResumeEntry.builder().sessionId(SessionId.of("resume-state")).agentRef("ops")
                .reason(InterruptReason.SYSTEM_SHUTDOWN).interruptedAt(t0).dueAt(t0).build());
        try (Connection c = PostgresTestSupport.dataSource().getConnection();
                PreparedStatement ps = c
                        .prepareStatement("UPDATE turn_resume_ledger SET state = 'PARKED' WHERE session_id = ?")) {
            ps.setString(1, "resume-state");
            ps.executeUpdate();
        }

        assertThat(ledger.findDue(t0, 10)).extracting(TurnResumeEntry::getState)
                .containsExactly(TurnResumeEntry.State.SUBMITTED);
    }
}
