package at.aimon.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import at.aimon.bootstrap.spec.AgentSpec;
import at.aimon.bootstrap.spec.LlmSpec;
import at.aimon.bootstrap.spec.SessionSpec;
import at.aimon.core.agent.DefaultAgent;
import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.impl.AgentBundle;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.InMemoryTurnResumeLedger;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.store.InMemorySessionRecordStore;
import at.aimon.core.agent.session.transcript.SessionLogState;
import at.aimon.core.agent.session.transcript.SessionOpenTurn;
import at.aimon.core.agent.session.transcript.SessionSnapshot;
import at.aimon.core.base.Principal;
import at.aimon.core.llm.LlmClient;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.llm.LlmResponse;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.ToolDefinition;
import at.aimon.session.routing.resume.TurnResumePolicy;

@DisplayName("AimonStack — the turn resumer is built only with a ledger and an enabled policy")
class AimonStackTurnResumeTest {

    private static final SessionId SESSION = SessionId.of("cut-1");
    private static final Instant FAR = Instant.parse("2100-01-01T00:00:00Z");

    private static final TurnResumePolicy FAST = TurnResumePolicy.builder().initialDelay(Duration.ZERO)
            .sweepInterval(Duration.ofMillis(20)).build();

    private static final LlmClient LLM = new LlmClient() {
        @Override
        public LlmResponse sendMessage(String systemPrompt, java.util.List<at.aimon.core.llm.Message> messages,
                java.util.List<at.aimon.core.llm.ToolDefinition> tools, at.aimon.core.llm.LlmModel modelConfig) {
            return LlmResponse.text("ok");
        }

        @Override
        public String getProviderName() {
            return "stub";
        }
    };

    private static AimonStackSpec spec(Path workspace, SessionSpec.Builder session, boolean resumeOnRestart) {
        return AimonStackSpec.builder().workspaceRoot(workspace.toString()).llm(LlmSpec.of(LLM))
                .agent(AgentSpec
                        .of(AgentBundle.builder()
                                .agent(DefaultAgent.builder().name("ops").systemPrompt("You are a test agent.")
                                        .maxIterations(5).resumeOnRestart(resumeOnRestart).build())
                                .build()))
                .session(session.build()).build();
    }

    private static TurnResumeEntry entry() {
        return TurnResumeEntry.builder().sessionId(SESSION).agentRef("ops").reason(InterruptReason.SYSTEM_SHUTDOWN)
                .interruptedAt(Instant.now().minusSeconds(5)).dueAt(Instant.now().minusSeconds(1)).build();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        final long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not met within 10s");
            }
            Thread.sleep(20);
        }
    }

    @Test
    @DisplayName("with a ledger, the resumer starts with startRuntimes() and drops an entry whose record is gone")
    void resumerStartsWithRuntimes(@TempDir Path workspace) throws Exception {
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        ledger.register(entry());
        final SessionSpec.Builder session = SessionSpec.builder().recordStore(new InMemorySessionRecordStore())
                .turnResume(FAST).turnResumeLedger(ledger);

        try (AimonStack stack = AimonStackBuilder.assemble(spec(workspace, session, true))) {
            Thread.sleep(150);
            assertThat(ledger.findDue(FAR, 10)).as("not started before startRuntimes()").hasSize(1);

            stack.startRuntimes();

            await(() -> ledger.findDue(FAR, 10).isEmpty());
        }
    }

    @Test
    @DisplayName("without a ledger no resumer is built, and with one it is part of the teardown plan")
    void noLedgerNoResumer(@TempDir Path workspace) throws Exception {
        final SessionSpec.Builder without = SessionSpec.builder().recordStore(new InMemorySessionRecordStore())
                .turnResume(FAST);
        final SessionSpec.Builder with = SessionSpec.builder().recordStore(new InMemorySessionRecordStore())
                .turnResume(FAST).turnResumeLedger(new InMemoryTurnResumeLedger());

        try (AimonStack stack = AimonStackBuilder.build(spec(workspace.resolve("without"), without, true))) {
            stack.startRuntimes();
            assertThat(stack.teardownPlan()).noneMatch(line -> line.contains("turnResumer"));
        }
        try (AimonStack stack = AimonStackBuilder.build(spec(workspace.resolve("with"), with, true))) {
            assertThat(stack.teardownPlan()).anyMatch(line -> line.contains("turnResumer"));
        }
    }

    @Test
    @DisplayName("a disabled policy builds no resumer even with a ledger")
    void disabledPolicyBuildsNoResumer(@TempDir Path workspace) throws Exception {
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        ledger.register(entry());
        final SessionSpec.Builder session = SessionSpec.builder().recordStore(new InMemorySessionRecordStore())
                .turnResume(TurnResumePolicy.disabled()).turnResumeLedger(ledger);

        try (AimonStack stack = AimonStackBuilder.build(spec(workspace, session, true))) {
            stack.startRuntimes();
            Thread.sleep(200);

            assertThat(stack.teardownPlan()).noneMatch(line -> line.contains("turnResumer"));
            assertThat(ledger.findDue(FAR, 10)).as("never swept").hasSize(1);
        }
    }

    @Test
    @DisplayName("a turn a shutdown cut is continued end to end: the model reads the notice, the ledger empties, the open turn closes")
    void cutTurnIsResumedEndToEnd(@TempDir Path workspace) throws Exception {
        final List<List<Message>> calls = new CopyOnWriteArrayList<>();
        final LlmClient recording = new LlmClient() {
            @Override
            public LlmResponse sendMessage(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
                    LlmModel modelConfig) {
                calls.add(List.copyOf(messages));
                return LlmResponse.text("already done");
            }

            @Override
            public String getProviderName() {
                return "recording";
            }
        };
        final InMemorySessionRecordStore records = new InMemorySessionRecordStore();
        records.provision(SESSION, "ops", Principal.user("alice"));
        final SessionOpenTurn open = SessionOpenTurn.builder().turnToken("t")
                .submitOptions(SubmitOptions.builder().principal(Principal.user("alice")).build())
                .interruptReason(InterruptReason.SYSTEM_SHUTDOWN).build();
        records.mergeFromSnapshot(SessionSnapshot.fromLog(SESSION, "sys",
                SessionLogState.ofMessages(List.of(Message.user("deploy the release")), null).withOpenTurn(open)));
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        ledger.register(entry());
        final SessionSpec.Builder session = SessionSpec.builder().recordStore(records).turnResume(FAST)
                .turnResumeLedger(ledger);
        final AimonStackSpec spec = AimonStackSpec.builder().workspaceRoot(workspace.toString())
                .llm(LlmSpec.of(recording))
                .agent(AgentSpec.of(AgentBundle.builder().agent(DefaultAgent.builder().name("ops")
                        .systemPrompt("You are a test agent.").maxIterations(5).build()).build()))
                .session(session.build()).build();

        try (AimonStack stack = AimonStackBuilder.build(spec)) {
            stack.startRuntimes();

            await(() -> !calls.isEmpty());
            final List<Message> sent = calls.get(0);
            assertThat(sent.get(0).getContent()).isEqualTo("deploy the release");
            assertThat(sent.get(sent.size() - 1).getContent()).contains("key=\"turn-resume\"");
            await(() -> ledger.findDue(FAR, 10).isEmpty());
            await(() -> records.load(SESSION).orElseThrow().getLogState().getOpenTurn().isEmpty());
            assertThat(records.load(SESSION).orElseThrow().getSessionTotals().getTurnCount()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("an agent with resume-on-restart false has its entry dropped instead of resumed")
    void optedOutAgentDropped(@TempDir Path workspace) throws Exception {
        final InMemorySessionRecordStore records = new InMemorySessionRecordStore();
        records.provision(SESSION, "ops", Principal.user("alice"));
        final SessionOpenTurn open = SessionOpenTurn.builder().turnToken("t")
                .submitOptions(SubmitOptions.builder().build()).interruptReason(InterruptReason.SYSTEM_SHUTDOWN)
                .build();
        records.mergeFromSnapshot(
                SessionSnapshot.fromLog(SESSION, "sys", SessionLogState.builder().openTurn(open).build()));
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        ledger.register(entry());
        final SessionSpec.Builder session = SessionSpec.builder().recordStore(records).turnResume(FAST)
                .turnResumeLedger(ledger);

        try (AimonStack stack = AimonStackBuilder.build(spec(workspace, session, false))) {
            stack.startRuntimes();

            await(() -> ledger.findDue(FAR, 10).isEmpty());
            assertThat(records.load(SESSION).orElseThrow().getSessionTotals().getTurnCount()).isZero();
        }
    }
}
