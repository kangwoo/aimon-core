package at.aimon.session.mongodb;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.mongodb.client.MongoClient;
import com.mongodb.client.model.Filters;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.session.mongodb.internal.DocumentKeys;
import at.aimon.session.testkit.AbstractTurnResumeLedgerContractTest;

@DisplayName("MongoTurnResumeLedger — the TurnResumeLedger contract")
@Tag("docker")
class MongoTurnResumeLedgerContractTest extends AbstractTurnResumeLedgerContractTest {

    private static final Instant T0 = Instant.parse("2026-12-16T09:12:03.123Z");

    private TurnResumeLedger ledger;
    private MongoClient otherClient;
    private TurnResumeLedger otherNode;

    @BeforeEach
    void setUp() {
        MongoTestSupport.dropAndApplyDdl();
        ledger = new MongoTurnResumeLedger(MongoTestSupport.sharedDatabase());
        otherClient = MongoTestSupport.newClient();
        otherNode = new MongoTurnResumeLedger(otherClient.getDatabase(MongoTestSupport.DATABASE_NAME));
    }

    @AfterEach
    void tearDown() {
        otherClient.close();
    }

    @Override
    protected TurnResumeLedger ledger() {
        return ledger;
    }

    @Override
    protected TurnResumeLedger otherNodeLedger() {
        return otherNode;
    }

    private static TurnResumeEntry entry(String session) {
        return TurnResumeEntry.builder().sessionId(SessionId.of(session)).agentRef("ops")
                .reason(InterruptReason.SYSTEM_SHUTDOWN).interruptedAt(T0).build();
    }

    @Test
    @DisplayName("a document expires a day after its last write")
    void documentCarriesTheExpiry() {
        final Instant now = Instant.parse("2026-12-16T10:00:00Z");
        new MongoTurnResumeLedger(MongoTestSupport.sharedDatabase(), MongoTurnResumeLedger.DEFAULT_TTL,
                Clock.fixed(now, ZoneOffset.UTC)).register(entry("resume-ttl"));

        final Document doc = MongoTestSupport.sharedDatabase().getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER)
                .find(Filters.eq("_id", "resume-ttl")).first();
        assertThat(doc.getDate("expiresAt")).isEqualTo(Date.from(now.plus(MongoTurnResumeLedger.DEFAULT_TTL)));
    }

    @Test
    @DisplayName("a document without a version is updated, not stuck")
    void documentWithoutVersionIsUpdated() {
        ledger.register(entry("resume-unversioned"));
        MongoTestSupport.sharedDatabase().getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER).updateOne(
                Filters.eq("_id", "resume-unversioned"), new Document("$unset", new Document("version", "")));

        final TurnResumeEntry stored = ledger
                .update(SessionId.of("resume-unversioned"), e -> e.toBuilder().attempts(e.getAttempts() + 1).build())
                .orElseThrow();

        assertThat(stored.getAttempts()).isEqualTo(1);
    }

    @Test
    @DisplayName("a reason this build does not define reads back as UNKNOWN")
    void unknownReasonDecodesAsUnknown() {
        ledger.register(entry("resume-future"));
        MongoTestSupport.sharedDatabase().getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER).updateOne(
                Filters.eq("_id", "resume-future"), new Document("$set", new Document("reason", "FROM_THE_FUTURE")));

        assertThat(ledger.findDue(T0, 10)).extracting(TurnResumeEntry::getReason)
                .containsExactly(InterruptReason.UNKNOWN);
    }

    @Test
    @DisplayName("a state this build does not define reads back as SUBMITTED")
    void unknownStateDecodesAsSubmitted() {
        ledger.register(entry("resume-state"));
        MongoTestSupport.sharedDatabase().getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER)
                .updateOne(Filters.eq("_id", "resume-state"), new Document("$set", new Document("state", "PARKED")));

        assertThat(ledger.findDue(T0, 10)).extracting(TurnResumeEntry::getState)
                .containsExactly(TurnResumeEntry.State.SUBMITTED);
    }
}
