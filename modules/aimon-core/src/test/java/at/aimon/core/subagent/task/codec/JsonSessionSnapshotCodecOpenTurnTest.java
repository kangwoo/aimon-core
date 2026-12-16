package at.aimon.core.subagent.task.codec;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.transcript.SessionLogFormat;
import at.aimon.core.agent.session.transcript.SessionLogState;
import at.aimon.core.agent.session.transcript.SessionOpenTurn;
import at.aimon.core.agent.session.transcript.SessionSnapshot;
import at.aimon.core.base.Principal;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.ToolUse;

/**
 * The open turn's wire form (design turn-resume.md §3.1): its own field beside the rewind point, written only when
 * there is one, read forgivingly — an unreadable open turn costs one resume, never the record.
 */
class JsonSessionSnapshotCodecOpenTurnTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final SessionId SESSION = SessionId.of("c");

    private static SessionOpenTurn openTurn() {
        return SessionOpenTurn.builder().turnToken("token-1")
                .submitOptions(SubmitOptions.builder().principal(Principal.user("operator-7"))
                        .executionAttribute("aimon.resume.chain", "1").build())
                .interruptReason(InterruptReason.SYSTEM_SHUTDOWN)
                .inFlightToolUses(List.of(ToolUse.of("call_1", "Bash", Map.of("command", "kubectl rollout")))).build();
    }

    private static SessionSnapshot snapshot(SessionLogFormat format, SessionOpenTurn openTurn) {
        final SessionLogState state = SessionLogState.ofMessages(List.of(Message.user("deploy")), null)
                .withFormatAtLeast(format).withOpenTurn(openTurn);
        return SessionSnapshot.fromLog(SESSION, "prompt", state);
    }

    @Test
    void roundTripsInBothFormats() {
        for (SessionLogFormat format : SessionLogFormat.values()) {
            final JsonSessionSnapshotCodec codec = new JsonSessionSnapshotCodec(format);

            final SessionSnapshot decoded = codec.decode(codec.encode(snapshot(format, openTurn())));

            assertThat(decoded.getLogState().getOpenTurn()).as(format.name()).contains(openTurn());
        }
    }

    @Test
    void aSessionWithoutAnOpenTurnWritesNoField() throws Exception {
        final JsonSessionSnapshotCodec codec = new JsonSessionSnapshotCodec();

        final String encoded = codec.encode(snapshot(SessionLogFormat.V1, null));

        assertThat(MAPPER.readTree(encoded).has("openTurn")).isFalse();
        assertThat(codec.decode(encoded).getLogState().getOpenTurn()).isEmpty();
    }

    @Test
    void aReasonThisBuildDoesNotNameReadsAsUnknown() throws Exception {
        final JsonSessionSnapshotCodec codec = new JsonSessionSnapshotCodec();
        final ObjectNode root = (ObjectNode) MAPPER.readTree(codec.encode(snapshot(SessionLogFormat.V1, openTurn())));
        ((ObjectNode) root.get("openTurn")).put("interruptReason", "SOMETHING_NEWER");

        final SessionOpenTurn decoded = codec.decode(MAPPER.writeValueAsString(root)).getLogState().getOpenTurn()
                .orElseThrow();

        assertThat(decoded.getInterruptReason()).contains(InterruptReason.UNKNOWN);
    }

    @Test
    void anUnreadableOpenTurnCostsTheResumeNotTheRecord() throws Exception {
        final JsonSessionSnapshotCodec codec = new JsonSessionSnapshotCodec();
        final ObjectNode root = (ObjectNode) MAPPER.readTree(codec.encode(snapshot(SessionLogFormat.V2, openTurn())));
        ((ObjectNode) root.get("openTurn")).remove("turnToken");

        final SessionSnapshot decoded = codec.decode(MAPPER.writeValueAsString(root));

        assertThat(decoded.getLogState().getOpenTurn()).isEmpty();
        assertThat(decoded.getConversationHistory()).containsExactly(Message.user("deploy"));
    }

    @Test
    void documentsWrittenBeforeTheFieldExistedDecodeWithNoOpenTurn() {
        final JsonSessionSnapshotCodec codec = new JsonSessionSnapshotCodec();
        final String v1 = "{\"version\":1,\"conversationId\":\"c\",\"systemPrompt\":\"prompt\","
                + "\"messages\":[{\"role\":\"USER\",\"content\":[{\"type\":\"text\",\"text\":\"deploy\"}]}]}";
        final String v2 = "{\"version\":2,\"conversationId\":\"c\",\"systemPrompt\":\"prompt\","
                + "\"nextSeq\":1,\"floorSeq\":0,\"entries\":[{\"seq\":0,\"origin\":\"CONVERSATION\","
                + "\"message\":{\"role\":\"USER\",\"content\":[{\"type\":\"text\",\"text\":\"deploy\"}]}}]}";

        for (String document : List.of(v1, v2)) {
            final SessionSnapshot decoded = codec.decode(document);

            assertThat(decoded.getLogState().getOpenTurn()).isEmpty();
            assertThat(decoded.getConversationHistory()).containsExactly(Message.user("deploy"));
        }
    }
}
