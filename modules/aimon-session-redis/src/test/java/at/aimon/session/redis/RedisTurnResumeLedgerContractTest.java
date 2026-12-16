package at.aimon.session.redis;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.session.testkit.AbstractTurnResumeLedgerContractTest;
import io.lettuce.core.api.StatefulRedisConnection;

@DisplayName("RedisTurnResumeLedger — the TurnResumeLedger contract")
@Tag("docker")
class RedisTurnResumeLedgerContractTest extends AbstractTurnResumeLedgerContractTest {

    private static final Instant T0 = Instant.parse("2026-12-16T09:12:03.123Z");

    private StatefulRedisConnection<String, String> connection;
    private StatefulRedisConnection<String, String> otherConnection;
    private TurnResumeLedger ledger;
    private TurnResumeLedger otherNode;

    @BeforeEach
    void setUp() {
        RedisTestSupport.flushAll();
        connection = RedisTestSupport.connect();
        ledger = new RedisTurnResumeLedger(connection);
        otherConnection = RedisTestSupport.connect();
        otherNode = new RedisTurnResumeLedger(otherConnection);
    }

    @AfterEach
    void tearDown() {
        connection.close();
        otherConnection.close();
    }

    @Override
    protected TurnResumeLedger ledger() {
        return ledger;
    }

    @Override
    protected TurnResumeLedger otherNodeLedger() {
        return otherNode;
    }

    private static TurnResumeEntry entry(String session, Instant dueAt) {
        return TurnResumeEntry.builder().sessionId(SessionId.of(session)).agentRef("ops")
                .reason(InterruptReason.SYSTEM_SHUTDOWN).interruptedAt(T0).dueAt(dueAt).build();
    }

    @Test
    @DisplayName("an entry and the due index expire a day after the last write")
    void entryCarriesTheExpiry() {
        ledger.register(entry("resume-ttl", T0));

        final long day = RedisTurnResumeLedger.DEFAULT_TTL.toMillis();
        assertThat(connection.sync().pttl("{aimon:resume}:entry:resume-ttl")).isBetween(day - 60_000, day);
        assertThat(connection.sync().pttl("{aimon:resume}:due")).isBetween(day - 60_000, day);
    }

    @Test
    @DisplayName("a due member whose entry expired is skipped, pruned, and does not take a slot")
    void expiredEntryIsSkippedAndPruned() {
        ledger.register(entry("resume-stale", T0));
        ledger.register(entry("resume-live", T0.plusSeconds(1)));
        connection.sync().del("{aimon:resume}:entry:resume-stale");

        assertThat(ledger.findDue(T0.plusSeconds(10), 1)).extracting(e -> e.getSessionId().value())
                .containsExactly("resume-live");
        assertThat(connection.sync().zscore("{aimon:resume}:due", "resume-stale")).isNull();
    }

    @Test
    @DisplayName("an update that removes the entry removes its due member too")
    void removalClearsTheDueMember() {
        ledger.register(entry("resume-gone", T0));

        ledger.update(SessionId.of("resume-gone"), e -> null);

        assertThat(connection.sync().zscore("{aimon:resume}:due", "resume-gone")).isNull();
        assertThat(connection.sync().exists("{aimon:resume}:entry:resume-gone")).isZero();
    }

    @Test
    @DisplayName("a state this build does not define reads back as SUBMITTED")
    void unknownStateDecodesAsSubmitted() {
        ledger.register(entry("resume-state", T0));
        final String key = "{aimon:resume}:entry:resume-state";
        final String json = connection.sync().get(key);
        assertThat(json).contains("\"state\":\"PENDING\"");
        connection.sync().set(key, json.replace("\"state\":\"PENDING\"", "\"state\":\"PARKED\""));

        assertThat(ledger.findDue(T0, 10)).extracting(TurnResumeEntry::getState)
                .containsExactly(TurnResumeEntry.State.SUBMITTED);
    }
}
