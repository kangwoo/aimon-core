package at.aimon.core.agent.session.transcript;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.input.TextInput;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.base.Principal;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.ToolUse;

/**
 * Pins the buffer's half of the turn-resume contract (design turn-resume.md §3.1, §3.2): when the open turn appears,
 * changes and goes, which of those raise a checkpoint, and that compaction keeps it while dropping the rewind point.
 */
class TranscriptBufferOpenTurnTest {

    private static final SessionId SESSION = SessionId.of("resume-session");
    private static final SubmitOptions OPTIONS = SubmitOptions.builder().principal(Principal.user("operator-7"))
            .build();
    private static final List<ToolUse> CALLS = List.of(ToolUse.of("call_1", "Bash", Map.of("command", "deploy")));

    private static TranscriptBuffer withHistory() {
        return new TranscriptBuffer(SESSION, "prompt",
                List.of(Message.user("earlier"), Message.assistant("earlier answer")));
    }

    @Test
    void beginTurnOpensATurnWithAFreshTokenAndTheTurnsOptions() {
        final TranscriptBuffer buffer = withHistory();

        buffer.beginTurn(TextInput.of("deploy it"), OPTIONS);
        final SessionOpenTurn first = buffer.getOpenTurn().orElseThrow();
        buffer.beginTurn(TextInput.of("deploy it"), OPTIONS);
        final SessionOpenTurn second = buffer.getOpenTurn().orElseThrow();

        assertThat(first.getSubmitOptions()).isEqualTo(OPTIONS);
        assertThat(first.getInterruptReason()).isEmpty();
        assertThat(first.getInFlightToolUses()).isEmpty();
        assertThat(second.getTurnToken()).isNotEqualTo(first.getTurnToken());
    }

    @Test
    void endTurnClosesItAndMarkInterruptedRecordsTheReason() {
        final TranscriptBuffer ended = withHistory();
        ended.beginTurn(TextInput.of("ask"), OPTIONS);
        ended.endTurn();
        assertThat(ended.getOpenTurn()).isEmpty();

        final TranscriptBuffer cut = withHistory();
        cut.beginTurn(TextInput.of("ask"), OPTIONS);
        cut.markInterrupted(InterruptReason.SYSTEM_SHUTDOWN);
        assertThat(cut.getOpenTurn().orElseThrow().getInterruptReason()).contains(InterruptReason.SYSTEM_SHUTDOWN);
        assertThat(cut.getRewindPoint()).isPresent();
    }

    @Test
    void inFlightCallsAreRecordedAndClearedWithACheckpointEachTime() {
        final TranscriptBuffer buffer = withHistory();
        buffer.beginTurn(TextInput.of("ask"), OPTIONS);
        final AtomicInteger checkpoints = new AtomicInteger();
        buffer.setDirtyListener(memory -> checkpoints.incrementAndGet());

        buffer.markToolsInFlight(CALLS);
        assertThat(buffer.getOpenTurn().orElseThrow().getInFlightToolUses()).isEqualTo(CALLS);
        assertThat(checkpoints).hasValue(1);

        buffer.clearToolsInFlight();
        assertThat(buffer.getOpenTurn().orElseThrow().getInFlightToolUses()).isEmpty();
        assertThat(checkpoints).hasValue(2);

        buffer.clearToolsInFlight();
        assertThat(checkpoints).as("nothing to clear, nothing to save").hasValue(2);
    }

    @Test
    void theTurnEdgesAreBookkeepingOnly() {
        final TranscriptBuffer buffer = withHistory();
        final AtomicInteger checkpoints = new AtomicInteger();
        buffer.setDirtyListener(memory -> checkpoints.incrementAndGet());

        buffer.beginTurn(TextInput.of("ask"), OPTIONS);
        buffer.markInterrupted(InterruptReason.SYSTEM_SHUTDOWN);
        buffer.endTurn();

        assertThat(checkpoints).hasValue(0);
    }

    @Test
    void compactionDropsTheRewindPointButKeepsTheOpenTurn() {
        final TranscriptBuffer buffer = withHistory();
        buffer.beginTurn(TextInput.of("ask"), OPTIONS);
        buffer.addMessage(Message.user("ask"));
        final SessionOpenTurn open = buffer.getOpenTurn().orElseThrow();

        buffer.replaceWith(List.of(Message.user("summary of everything so far")));

        assertThat(buffer.getRewindPoint()).isEmpty();
        assertThat(buffer.getOpenTurn()).contains(open);
    }

    @Test
    void rewindAndClearCloseTheOpenTurn() {
        final TranscriptBuffer rewound = withHistory();
        rewound.beginTurn(TextInput.of("ask"), OPTIONS);
        rewound.addMessage(Message.user("ask"));
        rewound.rewind();
        assertThat(rewound.getOpenTurn()).isEmpty();

        final TranscriptBuffer cleared = withHistory();
        cleared.beginTurn(TextInput.of("ask"), OPTIONS);
        cleared.clear();
        assertThat(cleared.getOpenTurn()).isEmpty();
    }

    @Test
    void theOpenTurnTravelsThroughASnapshot() {
        final TranscriptBuffer buffer = withHistory();
        buffer.beginTurn(TextInput.of("ask"), OPTIONS);
        buffer.markToolsInFlight(CALLS);
        buffer.markInterrupted(InterruptReason.SYSTEM_SHUTDOWN);

        final TranscriptBuffer restored = TranscriptBuffer.fromSnapshot(buffer.toSnapshot());

        assertThat(restored.getOpenTurn()).isEqualTo(buffer.getOpenTurn());
    }

    @Test
    void cuttingTheLogBackPastTheTurnTakesTheOpenTurnWithIt() {
        final TranscriptBuffer buffer = withHistory();
        buffer.beginTurn(TextInput.of("ask"), OPTIONS);
        buffer.addMessage(Message.user("ask"));
        final SessionLogState state = buffer.getLogState();
        final long turnStart = state.getRewindPoint().orElseThrow().getSeq();

        assertThat(state.truncateFrom(turnStart).getOpenTurn()).isEmpty();
        assertThat(state.truncateFrom(turnStart + 1).getOpenTurn()).isPresent();
        assertThat(state.clear().getOpenTurn()).isEmpty();
    }
}
