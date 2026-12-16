package at.aimon.core.agent.impl.orca;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.DefaultAgent;
import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.budget.CompletionReason;
import at.aimon.core.agent.interrupt.CancellationSignal;
import at.aimon.core.agent.interrupt.DefaultInterruptCoordinator;
import at.aimon.core.agent.interrupt.InterruptBehavior;
import at.aimon.core.agent.interrupt.InterruptCoordinator;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.interrupt.TerminatorRegistrar;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeAttributes;
import at.aimon.core.agent.session.store.InMemorySessionRecordStore;
import at.aimon.core.agent.session.transcript.DefaultTranscriptManager;
import at.aimon.core.agent.session.transcript.SessionLogState;
import at.aimon.core.agent.session.transcript.SessionOpenTurn;
import at.aimon.core.agent.session.transcript.SessionSnapshot;
import at.aimon.core.agent.stream.AgentExecutionEvent;
import at.aimon.core.agent.stream.ExecutionCompleted;
import at.aimon.core.agent.tool.AbstractTool;
import at.aimon.core.agent.tool.DefaultToolExecutionManager;
import at.aimon.core.agent.tool.DefaultToolRegistry;
import at.aimon.core.agent.tool.InterruptToolKeys;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.command.DefaultCommandExecutionManager;
import at.aimon.core.command.DefaultCommandRegistry;
import at.aimon.core.environment.TestExecutionEnvironments;
import at.aimon.core.filesystem.impl.local.LocalFileSystem;
import at.aimon.core.filesystem.impl.local.LocalFileSystemConfig;
import at.aimon.core.hook.DefaultHookExecutionManager;
import at.aimon.core.hook.DefaultHookRegistry;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.llm.LlmClient;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.llm.LlmResponse;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.TokenUsage;
import at.aimon.core.llm.ToolDefinition;
import at.aimon.core.llm.ToolUse;
import at.aimon.core.llm.ToolUseResult;
import at.aimon.core.skill.DefaultSkillRegistry;
import at.aimon.core.subagent.DefaultSubagentExecutionManager;
import at.aimon.core.subagent.DefaultSubagentRegistry;

/**
 * Behavioural interrupt test for {@link OrcaAgentExecutor}: verifies that each ReAct turn owns a fresh
 * {@link InterruptCoordinator}, that cooperative tools see a live {@link CancellationSignal} through
 * {@link ToolContext}, that THREAD_INTERRUPT/EXTERNALLY_TERMINATED tools receive a {@link TerminatorRegistrar},
 * and that a tripped signal short-circuits the loop with
 * {@link CompletionReason#INTERRUPTED} instead of issuing another LLM call.
 */
@DisplayName("OrcaAgentExecutor interrupt wiring")
class OrcaAgentExecutorInterruptTest {

    @TempDir
    Path tempDir;

    private final InMemorySessionRecordStore records = new InMemorySessionRecordStore();

    // ---- turn resume (docs/design/session/turn-resume.md) -------------------------------------------------------

    @Test
    @DisplayName("a turn a shutdown cuts keeps its open turn with the reason")
    void shutdownLeavesTheOpenTurnWithItsReason() {
        final AtomicReference<InterruptCoordinator> coordinatorRef = new AtomicReference<>();
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.of("deploying",
                List.of(ToolUse.of("tu-1", CapturingCooperativeTool.TOOL_NAME, Map.of())), TokenUsage.empty()));
        tool.sideEffect = () -> coordinatorRef.get().requestInterrupt(InterruptReason.SYSTEM_SHUTDOWN);
        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            coordinatorRef.set(c);
            return c;
        };
        final SessionId session = SessionId.generate();

        executor.execute(createContext(registryOf(tool)), request(session));

        final SessionLogState state = records.load(session).orElseThrow().getLogState();
        assertThat(state.getOpenTurn().orElseThrow().getInterruptReason()).contains(InterruptReason.SYSTEM_SHUTDOWN);
        assertThat(state.getOpenTurn().orElseThrow().getInFlightToolUses()).isEmpty();
        final Message results = state.getMessages().get(state.getMessages().size() - 1);
        // It finished before the shutdown landed: a success keeps its result unmarked.
        assertThat(results.getToolUseResults()).singleElement()
                .satisfies(r -> assertThat(r.getContent()).isEqualTo("ok"));
    }

    @Test
    @DisplayName("a shutdown that aborts the model call mid-flight still leaves a resumable open turn")
    void shutdownThatEndsTheTurnAsAnErrorKeepsTheOpenTurn() {
        final AtomicReference<InterruptCoordinator> coordinatorRef = new AtomicReference<>();
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient() {
            @Override
            public LlmResponse sendMessage(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
                    LlmModel modelConfig, LlmCallMetadata metadata) {
                coordinatorRef.get().requestInterrupt(InterruptReason.SYSTEM_SHUTDOWN);
                throw new IllegalStateException("connection reset by the shutdown");
            }

            @Override
            public LlmResponse sendMessage(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
                    LlmModel modelConfig) {
                return sendMessage(systemPrompt, messages, tools, modelConfig, null);
            }
        };
        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            coordinatorRef.set(c);
            return c;
        };
        final SessionId session = SessionId.generate();

        final OrcaAgentExecutionResult result = executor.execute(createContext(registryOf(tool)), request(session));

        assertThat(result.getCompletionReason()).isNotEqualTo(CompletionReason.COMPLETED);
        final SessionLogState state = records.load(session).orElseThrow().getLogState();
        assertThat(state.getOpenTurn().orElseThrow().getInterruptReason()).contains(InterruptReason.SYSTEM_SHUTDOWN);
        assertThat(state.getRewindPoint()).isPresent();
    }

    @Test
    @DisplayName("the shutdown prefix marks only errors, not calls that succeeded")
    void shutdownPrefixMarksOnlyErrors() {
        final InterruptCoordinator coordinator = new DefaultInterruptCoordinator();
        coordinator.requestInterrupt(InterruptReason.SYSTEM_SHUTDOWN);

        final List<ToolUseResult> marked = OrcaAgentExecutor.markShutdownInterrupted(coordinator,
                List.of(ToolUseResult.success("a", "deployed"), ToolUseResult.error("b", "Command failed: killed"),
                        ToolUseResult.error("c", OrcaAgentExecutor.INTERRUPTED_TOOL_SKIP_MESSAGE)));

        assertThat(marked.get(0).getContent()).isEqualTo("deployed");
        assertThat(marked.get(1).getContent()).startsWith("[Interrupted by server shutdown");
        assertThat(marked.get(2).getContent()).isEqualTo(OrcaAgentExecutor.INTERRUPTED_TOOL_SKIP_MESSAGE);
    }

    @Test
    @DisplayName("a turn a person cuts records their reason; a completed turn leaves no open turn")
    void openTurnReasonFollowsWhoStoppedIt() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient cutClient = new RecordingLlmClient();
        final OrcaAgentExecutor cut = createExecutor(cutClient, tool);
        cut.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            c.requestInterrupt(InterruptReason.USER_SIGINT);
            return c;
        };
        final SessionId cutSession = SessionId.generate();
        cut.execute(createContext(registryOf(tool)), request(cutSession));
        assertThat(
                records.load(cutSession).orElseThrow().getLogState().getOpenTurn().orElseThrow().getInterruptReason())
                .contains(InterruptReason.USER_SIGINT);

        final RecordingLlmClient doneClient = new RecordingLlmClient();
        doneClient.enqueue(LlmResponse.text("done"));
        final SessionId doneSession = SessionId.generate();
        createExecutor(doneClient, tool).execute(createContext(registryOf(tool)), request(doneSession));
        assertThat(records.load(doneSession).orElseThrow().getLogState().getOpenTurn()).isEmpty();
    }

    @Test
    @DisplayName("a resume whose open turn moved on ends ABORTED without calling the model or touching the session")
    void staleResumeIsRefusedUntouched() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("unreachable"));
        final SessionId session = SessionId.generate();
        final SessionLogState before = SessionLogState.ofMessages(List.of(Message.user("deploy")), null)
                .withOpenTurn(SessionOpenTurn.builder().turnToken("newer").build());
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent", before));

        final OrcaAgentExecutionResult result = createExecutor(llmClient, tool).execute(createContext(registryOf(tool)),
                OrcaAgentExecutionRequest.builder().userInput("resume").sessionId(session)
                        .executionAttributes(Map.of(TurnResumeAttributes.EXPECT, "older")).build());

        assertThat(result.getCompletionReason()).isEqualTo(CompletionReason.ABORTED);
        assertThat(llmClient.callCount).isZero();
        assertThat(records.load(session).orElseThrow().getLogState().getOpenTurn().orElseThrow().getTurnToken())
                .isEqualTo("newer");
        assertThat(records.load(session).orElseThrow().getMessages()).containsExactly(Message.user("deploy"));
    }

    @Test
    @DisplayName("a resume whose open turn is the one checked runs")
    void matchingResumeRuns() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("continued"));
        final SessionId session = SessionId.generate();
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent",
                SessionLogState.ofMessages(List.of(Message.user("deploy")), null).withOpenTurn(SessionOpenTurn.builder()
                        .turnToken("cut").interruptReason(InterruptReason.SYSTEM_SHUTDOWN).build())));

        final OrcaAgentExecutionResult result = createExecutor(llmClient, tool).execute(createContext(registryOf(tool)),
                OrcaAgentExecutionRequest.builder().userInput("resume").sessionId(session)
                        .executionAttributes(Map.of(TurnResumeAttributes.EXPECT, "cut")).build());

        assertThat(result.isSuccess()).isTrue();
        assertThat(llmClient.callCount).isEqualTo(1);
        assertThat(records.load(session).orElseThrow().getLogState().getOpenTurn()).isEmpty();
    }

    @Test
    @DisplayName("calls recorded as running but never committed are restored with an unknown outcome")
    void inFlightCallsAreRestored() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("checked"));
        final SessionId session = SessionId.generate();
        final ToolUse lost = ToolUse.of("tu-lost", "Bash", Map.of("command", "kubectl rollout restart"));
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent",
                SessionLogState.ofMessages(List.of(Message.user("deploy")), null).withOpenTurn(
                        SessionOpenTurn.builder().turnToken("cut").inFlightToolUses(List.of(lost)).build())));

        createExecutor(llmClient, tool).execute(createContext(registryOf(tool)), request(session));

        final List<Message> sent = llmClient.lastMessages;
        assertThat(sent.get(1).getToolUses()).containsExactly(lost);
        assertThat(sent.get(2).getToolUseResults()).singleElement().satisfies(r -> {
            assertThat(r.isError()).isTrue();
            assertThat(r.getToolUseId()).isEqualTo("tu-lost");
            assertThat(r.getContent()).startsWith("Outcome unknown");
        });
    }

    @Test
    @DisplayName("a committed call without a result is answered before the next turn, once")
    void danglingToolUseIsAnswered() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("checked"));
        final SessionId session = SessionId.generate();
        final ToolUse dangling = ToolUse.of("tu-1", "Bash", Map.of("command", "deploy"));
        // The record also still names the call as running: a checkpoint caught both. It must not be restored twice.
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent", SessionLogState
                .ofMessages(List.of(Message.user("deploy"), Message.assistant("", List.of(dangling))), null)
                .withOpenTurn(SessionOpenTurn.builder().turnToken("cut").inFlightToolUses(List.of(dangling)).build())));

        createExecutor(llmClient, tool).execute(createContext(registryOf(tool)), request(session));

        final List<Message> sent = llmClient.lastMessages;
        assertThat(sent).filteredOn(Message::hasToolUses).hasSize(1);
        assertThat(sent.get(2).getToolUseResults()).singleElement()
                .satisfies(r -> assertThat(r.getContent()).startsWith("Outcome unknown"));
    }

    @Test
    @DisplayName("a resume turn records its options without the premise, so a retry of it is not refused")
    void resumeTurnDoesNotRecordItsPremiseAndItsRetryRuns() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final SessionId session = SessionId.generate();
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent",
                SessionLogState.ofMessages(List.of(Message.user("deploy")), null).withOpenTurn(SessionOpenTurn.builder()
                        .turnToken("cut").interruptReason(InterruptReason.SYSTEM_SHUTDOWN).build())));
        final RecordingLlmClient first = new RecordingLlmClient();
        final OrcaAgentExecutor cutAgain = createExecutor(first, tool);
        cutAgain.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            c.requestInterrupt(InterruptReason.USER_SIGINT);
            return c;
        };

        final OrcaAgentExecutionResult interrupted = cutAgain.execute(createContext(registryOf(tool)),
                OrcaAgentExecutionRequest.builder().userInput("resume").sessionId(session)
                        .submitOptions(SubmitOptions.builder().executionAttribute(TurnResumeAttributes.EXPECT, "cut")
                                .executionAttribute("aimon.resume.chain", "1").build())
                        .executionAttributes(Map.of(TurnResumeAttributes.EXPECT, "cut")).build());

        assertThat(interrupted.getCompletionReason()).isEqualTo(CompletionReason.INTERRUPTED);
        final SessionLogState state = records.load(session).orElseThrow().getLogState();
        final SessionOpenTurn open = state.getOpenTurn().orElseThrow();
        assertThat(open.getTurnToken()).isNotEqualTo("cut");
        assertThat(open.getSubmitOptions().getExecutionAttributes()).doesNotContainKey(TurnResumeAttributes.EXPECT)
                .containsEntry("aimon.resume.chain", "1");
        final SubmitOptions recorded = state.getRewindPoint().orElseThrow().getSubmitOptions();
        assertThat(recorded.getExecutionAttributes()).doesNotContainKey(TurnResumeAttributes.EXPECT);

        // What a retry does: submit again with the options the rewind point recorded.
        final RecordingLlmClient second = new RecordingLlmClient();
        second.enqueue(LlmResponse.text("retried"));
        final OrcaAgentExecutionResult retried = createExecutor(second, tool).execute(createContext(registryOf(tool)),
                OrcaAgentExecutionRequest.builder().userInput("resume").sessionId(session).submitOptions(recorded)
                        .executionAttributes(recorded.getExecutionAttributes()).build());

        assertThat(retried.isSuccess()).isTrue();
        assertThat(second.callCount).isEqualTo(1);
    }

    @Test
    @DisplayName("a resume with no open turn at all ends ABORTED without calling the model or changing the history")
    void resumeWithoutAnOpenTurnIsRefused() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("unreachable"));
        final SessionId session = SessionId.generate();
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent",
                SessionLogState.ofMessages(List.of(Message.user("deploy")), null)));

        final OrcaAgentExecutionResult result = createExecutor(llmClient, tool).execute(createContext(registryOf(tool)),
                OrcaAgentExecutionRequest.builder().userInput("resume").sessionId(session)
                        .executionAttributes(Map.of(TurnResumeAttributes.EXPECT, "cut")).build());

        assertThat(result.getCompletionReason()).isEqualTo(CompletionReason.ABORTED);
        assertThat(llmClient.callCount).isZero();
        final SessionLogState state = records.load(session).orElseThrow().getLogState();
        assertThat(state.getOpenTurn()).isEmpty();
        assertThat(state.getRewindPoint()).isEmpty();
        assertThat(state.getMessages()).containsExactly(Message.user("deploy"));
    }

    @Test
    @DisplayName("a history whose tool calls all have results is sent unchanged")
    void healthyHistoryIsLeftAlone() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("next"));
        final SessionId session = SessionId.generate();
        final Message user = Message.user("deploy");
        final Message call = Message.assistant("", List.of(ToolUse.of("tu-1", "Bash", Map.of("command", "ls"))));
        final Message answer = Message.toolUseResults(List.of(ToolUseResult.success("tu-1", "ok")));
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent",
                SessionLogState.ofMessages(List.of(user, call, answer), null)));

        createExecutor(llmClient, tool).execute(createContext(registryOf(tool)), request(session));

        assertThat(llmClient.lastMessages).hasSize(4);
        assertThat(llmClient.lastMessages.subList(0, 3)).containsExactly(user, call, answer);
    }

    @Test
    @DisplayName("an error a tool returns while a shutdown is tripped is committed with the shutdown prefix")
    void toolErrorDuringShutdownIsCommittedMarked() {
        final AtomicReference<InterruptCoordinator> coordinatorRef = new AtomicReference<>();
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        tool.sideEffect = () -> coordinatorRef.get().requestInterrupt(InterruptReason.SYSTEM_SHUTDOWN);
        tool.result = ToolResult.error("Command failed: killed");
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.of("deploying",
                List.of(ToolUse.of("tu-1", CapturingCooperativeTool.TOOL_NAME, Map.of())), TokenUsage.empty()));
        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            coordinatorRef.set(c);
            return c;
        };
        final SessionId session = SessionId.generate();

        executor.execute(createContext(registryOf(tool)), request(session));

        final List<Message> messages = records.load(session).orElseThrow().getLogState().getMessages();
        assertThat(messages.get(messages.size() - 1).getToolUseResults()).singleElement().satisfies(r -> {
            assertThat(r.isError()).isTrue();
            assertThat(r.getContent()).startsWith("[Interrupted by server shutdown").contains("Command failed: killed");
        });
    }

    @Test
    @DisplayName("healed messages sit before the new turn's rewind point, so a retry keeps them")
    void healedMessagesPrecedeTheRewindPoint() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final SessionId session = SessionId.generate();
        final ToolUse lost = ToolUse.of("tu-lost", "Bash", Map.of("command", "kubectl rollout restart"));
        records.mergeFromSnapshot(SessionSnapshot.fromLog(session, "You are a test agent",
                SessionLogState.ofMessages(List.of(Message.user("deploy")), null).withOpenTurn(
                        SessionOpenTurn.builder().turnToken("cut").inFlightToolUses(List.of(lost)).build())));
        final OrcaAgentExecutor executor = createExecutor(new RecordingLlmClient(), tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            c.requestInterrupt(InterruptReason.USER_SIGINT);
            return c;
        };

        executor.execute(createContext(registryOf(tool)), request(session));

        final SessionLogState state = records.load(session).orElseThrow().getLogState();
        // deploy (0), the restored call (1) and its unknown outcome (2) come before the turn's mark.
        assertThat(state.getRewindPoint().orElseThrow().getSeq()).isEqualTo(3);
        final List<Message> kept = state.rewind().getMessages();
        assertThat(kept).hasSize(3);
        assertThat(kept.get(1).getToolUses()).containsExactly(lost);
    }

    @Test
    @DisplayName("cooperative tool observes a non-Noop CancellationSignal via ToolContext")
    void cooperativeToolSeesLiveSignal() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.of("calling tool",
                List.of(ToolUse.of("tu-1", CapturingCooperativeTool.TOOL_NAME, Map.of())), TokenUsage.empty()));
        llmClient.enqueue(LlmResponse.text("done"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.execute(createContext(registryOf(tool)), request());

        assertThat(tool.observed).as("cooperative tool must see a live signal (not Noop)").isNotNull();
        assertThat(tool.observed.isCancelled()).as("signal must not be tripped at invocation time").isFalse();
    }

    @Test
    @DisplayName("trip fired during tool execution => next iteration exits with CompletionReason.INTERRUPTED")
    void trippedSignalShortCircuitsLoop() {
        final AtomicReference<InterruptCoordinator> coordinatorRef = new AtomicReference<>();

        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        // Two turns worth of responses — only the first should ever be consumed.
        llmClient.enqueue(LlmResponse.of("calling tool",
                List.of(ToolUse.of("tu-1", CapturingCooperativeTool.TOOL_NAME, Map.of())), TokenUsage.empty()));
        llmClient.enqueue(LlmResponse.text("unreachable"));

        // Trip during the tool's execute() call so the iteration-tail check fires.
        tool.sideEffect = () -> coordinatorRef.get().requestInterrupt(InterruptReason.USER_SIGINT);

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            coordinatorRef.set(c);
            return c;
        };

        final OrcaAgentExecutionResult result = executor.execute(createContext(registryOf(tool)), request());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getCompletionReason()).isEqualTo(CompletionReason.INTERRUPTED);
        assertThat(result.getErrorMessage()).isEqualTo("Execution interrupted");
        // The terminal LLM call was NOT issued — only the first request is on the wire.
        assertThat(llmClient.callCount).isEqualTo(1);
    }

    @Test
    @DisplayName("NON_INTERRUPTIBLE tool sees NO TerminatorRegistrar in its ToolContext")
    void nonInterruptibleToolReceivesNoRegistrar() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.of("calling tool",
                List.of(ToolUse.of("tu-1", CapturingCooperativeTool.TOOL_NAME, Map.of())), TokenUsage.empty()));
        llmClient.enqueue(LlmResponse.text("done"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.execute(createContext(registryOf(tool)), request());

        assertThat(tool.observedRegistrar).as("cooperative (non-interruptible tier) must NOT receive a registrar")
                .isNull();
    }

    @Test
    @DisplayName("THREAD_INTERRUPT tool receives a registrar that is closed on return")
    void threadInterruptToolReceivesRegistrarAndItIsClosed() {
        final ThreadInterruptTool tool = new ThreadInterruptTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.of("calling tool",
                List.of(ToolUse.of("tu-1", ThreadInterruptTool.TOOL_NAME, Map.of())), TokenUsage.empty()));
        llmClient.enqueue(LlmResponse.text("done"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.execute(createContext(registryOf(tool)), request());

        assertThat(tool.observedRegistrar).as("THREAD_INTERRUPT tool must receive a registrar").isNotNull();
        // The registrar was closed in the finally block: attempting to register() after return throws
        // IllegalStateException per the TerminatorRegistrar contract.
        assertThat(tool.observedRegistrar).isNotNull();
        final TerminatorRegistrar captured = tool.observedRegistrar;
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> captured.register(() -> {
        })).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("pre-tripped signal before first iteration => INTERRUPTED without any LLM call")
    void preTrippedSignalShortCircuitsBeforeFirstCall() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        // Enqueue one response just in case; it must remain unused.
        llmClient.enqueue(LlmResponse.text("unreachable"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            c.requestInterrupt(InterruptReason.USER_SIGINT);
            return c;
        };

        final OrcaAgentExecutionResult result = executor.execute(createContext(registryOf(tool)), request());

        assertThat(result.getCompletionReason()).isEqualTo(CompletionReason.INTERRUPTED);
        assertThat(llmClient.callCount).as("no LLM call must be issued when signal is pre-tripped").isZero();
    }

    @Test
    @DisplayName("the interrupt's reason and detail reach the terminal ExecutionCompleted event")
    void interruptReasonAndDetailReachExecutionCompleted() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("unreachable"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final InterruptCoordinator c = new DefaultInterruptCoordinator();
            c.requestInterrupt(InterruptReason.USER_SIGINT, "wrong directory");
            return c;
        };
        final List<AgentExecutionEvent> seen = new ArrayList<>();
        executor.addEventListener(seen::add);

        executor.execute(createContext(registryOf(tool)), request());

        assertThat(seen).filteredOn(ExecutionCompleted.class::isInstance).singleElement()
                .isInstanceOfSatisfying(ExecutionCompleted.class, completed -> {
                    assertThat(completed.getCompletionReason()).isEqualTo(CompletionReason.INTERRUPTED);
                    assertThat(completed.getInterruptReason()).contains(InterruptReason.USER_SIGINT);
                    assertThat(completed.getInterruptDetail()).contains("wrong directory");
                });
    }

    @Test
    @DisplayName("an execution that was not interrupted carries no interrupt reason on ExecutionCompleted")
    void uninterruptedExecutionCarriesNoInterruptReason() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("done"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        final List<AgentExecutionEvent> seen = new ArrayList<>();
        executor.addEventListener(seen::add);

        executor.execute(createContext(registryOf(tool)), request());

        assertThat(seen).filteredOn(ExecutionCompleted.class::isInstance).singleElement()
                .isInstanceOfSatisfying(ExecutionCompleted.class, completed -> {
                    assertThat(completed.getCompletionReason()).isEqualTo(CompletionReason.COMPLETED);
                    assertThat(completed.getInterruptReason()).isEmpty();
                    assertThat(completed.getInterruptDetail()).isEmpty();
                });
    }

    @Test
    @DisplayName("a custom signal that offers a detail without a reason still ends INTERRUPTED, reporting neither")
    void detailWithoutReasonDoesNotBreakTheTerminalEvent() {
        final CapturingCooperativeTool tool = new CapturingCooperativeTool();
        final RecordingLlmClient llmClient = new RecordingLlmClient();
        llmClient.enqueue(LlmResponse.text("unreachable"));

        final OrcaAgentExecutor executor = createExecutor(llmClient, tool);
        executor.interruptCoordinatorFactory = () -> {
            final DefaultInterruptCoordinator real = new DefaultInterruptCoordinator();
            real.requestInterrupt(InterruptReason.USER_SIGINT);
            final CancellationSignal reasonless = new CancellationSignal() {
                @Override
                public boolean isCancelled() {
                    return true;
                }

                @Override
                public java.util.Optional<InterruptReason> getReason() {
                    return java.util.Optional.empty();
                }

                @Override
                public java.util.Optional<String> getDetail() {
                    return java.util.Optional.of("orphan detail");
                }

                @Override
                public void checkpoint() {
                    real.getSignal().checkpoint();
                }

                @Override
                public Registration onCancel(Runnable listener) {
                    return real.getSignal().onCancel(listener);
                }
            };
            return new InterruptCoordinator() {
                @Override
                public CancellationSignal getSignal() {
                    return reasonless;
                }

                @Override
                public void requestInterrupt(InterruptReason reason) {
                    real.requestInterrupt(reason);
                }

                @Override
                public TerminatorRegistrar newTerminatorRegistrar() {
                    return real.newTerminatorRegistrar();
                }

                @Override
                public void close() {
                    real.close();
                }
            };
        };
        final List<AgentExecutionEvent> seen = new ArrayList<>();
        executor.addEventListener(seen::add);

        final OrcaAgentExecutionResult result = executor.execute(createContext(registryOf(tool)), request());

        assertThat(result.getCompletionReason()).isEqualTo(CompletionReason.INTERRUPTED);
        assertThat(seen).filteredOn(ExecutionCompleted.class::isInstance).singleElement()
                .isInstanceOfSatisfying(ExecutionCompleted.class, completed -> {
                    assertThat(completed.getInterruptReason()).isEmpty();
                    assertThat(completed.getInterruptDetail()).isEmpty();
                });
    }

    // ---------- helpers ----------

    private DefaultToolRegistry registryOf(AbstractTool tool) {
        final DefaultToolRegistry registry = new DefaultToolRegistry();
        registry.register(tool);
        return registry;
    }

    private OrcaAgentExecutionRequest request() {
        return request(SessionId.generate());
    }

    private OrcaAgentExecutionRequest request(SessionId session) {
        return OrcaAgentExecutionRequest.builder().userInput("hi").sessionId(session).build();
    }

    private OrcaAgentRuntime createContext(DefaultToolRegistry toolRegistry) {
        final LocalFileSystem fileSystem = new LocalFileSystem(new LocalFileSystemConfig(tempDir.toString()));
        fileSystem.initialize();
        return OrcaAgentRuntime.builder().id(AgentRuntimeId.of("agent:test-1"))
                .agent(DefaultAgent.builder().name("TestAgent").maxIterations(5).systemPrompt("You are a test agent")
                        .build())
                .toolRegistry(toolRegistry).hookRegistry(new DefaultHookRegistry())
                .commandRegistry(new DefaultCommandRegistry(fileSystem, ".aimon/commands"))
                .subagentRegistry(new DefaultSubagentRegistry(fileSystem, ".aimon/agents"))
                .skillRegistry(new DefaultSkillRegistry(fileSystem, ".aimon/skills")).controlFileSystem(fileSystem)
                .executionEnvironmentProvider(TestExecutionEnvironments.provider(fileSystem)).build();
    }

    private OrcaAgentExecutor createExecutor(LlmClient client, AbstractTool... ignored) {
        final DefaultToolExecutionManager toolManager = new DefaultToolExecutionManager();
        final DefaultHookExecutionManager hookManager = new DefaultHookExecutionManager();
        final DefaultCommandExecutionManager commandManager = new DefaultCommandExecutionManager(client);
        final DefaultSubagentExecutionManager subagentManager = new DefaultSubagentExecutionManager(client, toolManager,
                hookManager);
        return new OrcaAgentExecutor(client, new DefaultTranscriptManager(records), toolManager, hookManager,
                commandManager, subagentManager);
    }

    /**
     * Cooperative tool that captures the {@link CancellationSignal} (always injected) and the
     * {@link TerminatorRegistrar} (only injected for THREAD_INTERRUPT/EXTERNALLY_TERMINATED). It optionally runs a
     * side-effect that tests use to trip the signal from inside the tool call.
     */
    private static final class CapturingCooperativeTool extends AbstractTool {
        static final String TOOL_NAME = "Coop";
        CancellationSignal observed;
        TerminatorRegistrar observedRegistrar;
        Runnable sideEffect;
        ToolResult result = ToolResult.success("ok");

        CapturingCooperativeTool() {
            super(TOOL_NAME, "cooperative tool",
                    Map.of("type", "object", "properties", Map.of(), "required", List.of()));
        }

        @Override
        public InterruptBehavior getInterruptBehavior() {
            return InterruptBehavior.COOPERATIVE;
        }

        @Override
        public ToolResult execute(ToolInput input, ToolContext context) {
            observed = context.get(InterruptToolKeys.CANCELLATION_SIGNAL).orElse(null);
            observedRegistrar = context.get(InterruptToolKeys.TERMINATOR_REGISTRAR).orElse(null);
            if (sideEffect != null) {
                sideEffect.run();
            }
            return result;
        }
    }

    /**
     * THREAD_INTERRUPT tool that captures the registrar reference so tests can verify the executor closes it after
     * the call returns.
     */
    private static final class ThreadInterruptTool extends AbstractTool {
        static final String TOOL_NAME = "Thr";
        TerminatorRegistrar observedRegistrar;
        final AtomicBoolean interrupted = new AtomicBoolean();

        ThreadInterruptTool() {
            super(TOOL_NAME, "thread-interrupt tool",
                    Map.of("type", "object", "properties", Map.of(), "required", List.of()));
        }

        @Override
        public InterruptBehavior getInterruptBehavior() {
            return InterruptBehavior.THREAD_INTERRUPT;
        }

        @Override
        public ToolResult execute(ToolInput input, ToolContext context) {
            observedRegistrar = context.get(InterruptToolKeys.TERMINATOR_REGISTRAR).orElse(null);
            interrupted.set(Thread.interrupted());
            return ToolResult.success("ok");
        }
    }

    /** Records every {@code sendMessage} call so tests can count and inspect LLM traffic. */
    private static class RecordingLlmClient implements LlmClient {
        private final List<LlmResponse> responses = new ArrayList<>();
        int callCount;
        List<Message> lastMessages = List.of();

        void enqueue(LlmResponse response) {
            responses.add(response);
        }

        private LlmResponse record() {
            callCount++;
            if (responses.isEmpty()) {
                return LlmResponse.text("unexpected-extra-call");
            }
            return responses.remove(0);
        }

        @Override
        public LlmResponse sendMessage(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
                LlmModel modelConfig) {
            lastMessages = List.copyOf(messages);
            return record();
        }

        @Override
        public LlmResponse sendMessage(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
                LlmModel modelConfig, LlmCallMetadata metadata) {
            lastMessages = List.copyOf(messages);
            return record();
        }

        @Override
        public String getProviderName() {
            return "Recording";
        }

    }
}
