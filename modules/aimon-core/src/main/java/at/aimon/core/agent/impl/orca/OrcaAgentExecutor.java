package at.aimon.core.agent.impl.orca;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.concurrent.SubmissionPublisher;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.Agent;
import at.aimon.core.agent.AgentContent;
import at.aimon.core.agent.AgentContentRenderer;
import at.aimon.core.agent.AgentExecutor;
import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.InvokerType;
import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.artifact.ArtifactCollector;
import at.aimon.core.agent.artifact.FileArtifact;
import at.aimon.core.agent.budget.BudgetDecision;
import at.aimon.core.agent.budget.BudgetTracker;
import at.aimon.core.agent.budget.CompletionReason;
import at.aimon.core.agent.budget.ExecutionBudget;
import at.aimon.core.agent.budget.StalledIterationGuard;
import at.aimon.core.agent.budget.TruncatedResponses;
import at.aimon.core.agent.compact.CompactionKind;
import at.aimon.core.agent.compact.CompactionMetadata;
import at.aimon.core.agent.context.ContextAssembler;
import at.aimon.core.agent.context.ContextAssemblyRequest;
import at.aimon.core.agent.context.ContextBlock;
import at.aimon.core.agent.context.ContextBlockKind;
import at.aimon.core.agent.context.ContextCaller;
import at.aimon.core.agent.context.ContextDecision;
import at.aimon.core.agent.context.ContextEngine;
import at.aimon.core.agent.context.ContextRequest;
import at.aimon.core.agent.context.ContextView;
import at.aimon.core.agent.exception.ContextWindowExceededException;
import at.aimon.core.agent.impl.orca.tool.OrcaSkillForkExecutorResolver;
import at.aimon.core.agent.impl.orca.tool.OrcaSkillHookActivatorResolver;
import at.aimon.core.agent.interrupt.CancellationSignal;
import at.aimon.core.agent.interrupt.CancellationSignals;
import at.aimon.core.agent.interrupt.CancelledExecutionException;
import at.aimon.core.agent.interrupt.DefaultInterruptCoordinator;
import at.aimon.core.agent.interrupt.InterruptBehavior;
import at.aimon.core.agent.interrupt.InterruptCoordinator;
import at.aimon.core.agent.interrupt.InterruptDetail;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.interrupt.SignalBackedLlmCancellation;
import at.aimon.core.agent.interrupt.TerminatorRegistrar;
import at.aimon.core.agent.loop.LoopTransition;
import at.aimon.core.agent.loop.LoopTransitionReason;
import at.aimon.core.agent.prompt.SystemPromptParts;
import at.aimon.core.agent.prompt.SystemReminderFormatter;
import at.aimon.core.agent.queue.MessageQueueManager;
import at.aimon.core.agent.queue.QueuedInput;
import at.aimon.core.agent.queue.QueuedInputPriority;
import at.aimon.core.agent.quota.QuotaGuard;
import at.aimon.core.agent.quota.QuotaGuardFactory;
import at.aimon.core.agent.quota.QuotaResolutionContext;
import at.aimon.core.agent.quota.QuotaViolation;
import at.aimon.core.agent.session.resume.TurnResumeAttributes;
import at.aimon.core.agent.session.transcript.LogOrigin;
import at.aimon.core.agent.session.transcript.SessionLogReader;
import at.aimon.core.agent.session.transcript.SessionLogSource;
import at.aimon.core.agent.session.transcript.SessionOpenTurn;
import at.aimon.core.agent.session.transcript.TranscriptBuffer;
import at.aimon.core.agent.session.transcript.TranscriptManager;
import at.aimon.core.agent.stream.AgentExecutionEvent;
import at.aimon.core.agent.stream.AssistantReasoningDelta;
import at.aimon.core.agent.stream.AssistantTextDelta;
import at.aimon.core.agent.stream.AssistantTextStreamCompleted;
import at.aimon.core.agent.stream.AssistantTextStreamReset;
import at.aimon.core.agent.stream.CompactBoundary;
import at.aimon.core.agent.stream.ExecutionCompleted;
import at.aimon.core.agent.stream.ExecutionError;
import at.aimon.core.agent.stream.SkillTurnSuspendedEvent;
import at.aimon.core.agent.stream.StreamingAgentExecutor;
import at.aimon.core.agent.stream.SubagentTaskCompleted;
import at.aimon.core.agent.stream.ToolResultReady;
import at.aimon.core.agent.stream.ToolUseStarted;
import at.aimon.core.agent.tool.DefaultParallelToolDispatcher;
import at.aimon.core.agent.tool.InlineSkillCeiling;
import at.aimon.core.agent.tool.InterruptToolKeys;
import at.aimon.core.agent.tool.ParallelToolDispatcher;
import at.aimon.core.agent.tool.SideEffectLevel;
import at.aimon.core.agent.tool.StreamingToolScheduler;
import at.aimon.core.agent.tool.Tool;
import at.aimon.core.agent.tool.ToolCallDispatcher;
import at.aimon.core.agent.tool.ToolCallOrigin;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolContextEnricher;
import at.aimon.core.agent.tool.ToolContextEnrichmentInfo;
import at.aimon.core.agent.tool.ToolDescriptor;
import at.aimon.core.agent.tool.ToolExecutionManager;
import at.aimon.core.agent.tool.ToolOfferContext;
import at.aimon.core.agent.tool.ToolRegistry;
import at.aimon.core.agent.tool.permission.AllowedTools;
import at.aimon.core.agent.tool.search.ToolSearchCatalog;
import at.aimon.core.agent.tool.search.ToolSearchRegistry;
import at.aimon.core.base.Principal;
import at.aimon.core.command.CommandExecutionManager;
import at.aimon.core.command.execution.CommandExecutionResult;
import at.aimon.core.command.execution.ExecutionMetadata;
import at.aimon.core.environment.EnvironmentDescriptor;
import at.aimon.core.environment.EnvironmentRequest;
import at.aimon.core.environment.ExecutionEnvironment;
import at.aimon.core.environment.ExecutionEnvironmentProvider;
import at.aimon.core.environment.ExecutionEnvironments;
import at.aimon.core.hook.HookExecutionManager;
import at.aimon.core.hook.HookFeedback;
import at.aimon.core.hook.HookRegistry;
import at.aimon.core.hook.event.OnStartContext;
import at.aimon.core.hook.event.OnStopContext;
import at.aimon.core.hook.exception.ExecutionBlockedByHookException;
import at.aimon.core.hook.execution.HookResult;
import at.aimon.core.internal.ToolDispatchRefusals;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.llm.LlmClient;
import at.aimon.core.llm.LlmResponse;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.MessageArtifact;
import at.aimon.core.llm.Role;
import at.aimon.core.llm.StopReason;
import at.aimon.core.llm.TokenUsage;
import at.aimon.core.llm.ToolDefinition;
import at.aimon.core.llm.ToolUse;
import at.aimon.core.llm.ToolUseResult;
import at.aimon.core.llm.cost.CostEstimator;
import at.aimon.core.llm.cost.CostSummary;
import at.aimon.core.llm.cost.Money;
import at.aimon.core.llm.exception.LlmCallCancelledException;
import at.aimon.core.llm.exception.LlmClientException;
import at.aimon.core.llm.exception.LlmPromptTooLongException;
import at.aimon.core.llm.invoke.LlmCallGateway;
import at.aimon.core.llm.retry.LlmFallbackPolicy;
import at.aimon.core.llm.retry.LlmRetryPolicy;
import at.aimon.core.llm.streaming.ChunkAggregator;
import at.aimon.core.llm.streaming.LlmStreamChunk;
import at.aimon.core.llm.streaming.LlmStreamSink;
import at.aimon.core.llm.streaming.LlmStreamTarget;
import at.aimon.core.llm.streaming.LlmStreamingOptions;
import at.aimon.core.memory.ExecutionMemorySink;
import at.aimon.core.memory.ExecutionMemoryUpdate;
import at.aimon.core.memory.MemoryContextProvider;
import at.aimon.core.memory.MemoryContextRequest;
import at.aimon.core.skill.fork.SkillForkExecutor;
import at.aimon.core.skill.policy.SkillPreflightScanResult;
import at.aimon.core.skill.policy.SkillPreflightScanner;
import at.aimon.core.skill.policy.pending.PendingSkillRequest;
import at.aimon.core.skill.policy.pending.PendingTurn;
import at.aimon.core.skill.policy.pending.PendingTurnId;
import at.aimon.core.skill.policy.pending.PendingTurnRegistry;
import at.aimon.core.subagent.SubagentExecutionManager;
import at.aimon.core.toolinvocation.DefaultToolCallDispatcher;
import at.aimon.core.toolinvocation.InlineSkillNarrowing;
import at.aimon.core.toolinvocation.SingleToolInvoker;
import at.aimon.core.toolinvocation.ToolCallTracing;
import at.aimon.core.toolinvocation.ToolDispatchResults;
import at.aimon.core.toolinvocation.TracingCompactionObserver;
import at.aimon.core.toolinvocation.approval.SideEffectApprovalGate;
import at.aimon.core.tools.EnvironmentNotices;
import at.aimon.core.tools.ToolContextKeys;
import at.aimon.core.tools.code.CodeOfferKeys;
import at.aimon.core.tools.code.CodeSpanAttributes;
import at.aimon.core.tools.code.ExecuteCodeLanguageNotice;
import at.aimon.core.tools.code.ExecuteCodeTool;
import at.aimon.core.tools.file.ReadTool;
import at.aimon.core.tools.session.SessionHistoryTool;
import at.aimon.core.tools.skill.SkillTool;
import at.aimon.core.tools.todo.TodoWriteTool;
import at.aimon.core.tracing.SpanType;
import at.aimon.core.tracing.Spans;
import at.aimon.core.tracing.TracePayloadPolicy;
import at.aimon.core.tracing.Tracer;

/**
 * Core agent implementation using the ReAct (Reasoning and Acting) pattern.
 *
 * <p>
 * The ReAct pattern combines reasoning and acting in an iterative loop:
 *
 * <ol>
 * <li><b>Thought:</b> The agent analyzes the current situation and plans the next action
 * <li><b>Action:</b> The agent uses tools to gather information or perform operations
 * <li><b>Observation:</b> The agent observes the results of the action
 * <li>Repeat until the goal is achieved or max iterations reached
 * </ol>
 *
 * <p>
 * Thread-safe if the provided LlmClient and ToolExecutor are thread-safe.
 *
 * <p>
 * Example usage:
 *
 * <pre>
 * {
 *     &#64;code
 *     // Create executor with required components
 *     OrcaAgentExecutor executor = new OrcaAgentExecutor(llmClient, sessionRecordStore, toolExecutionManager,
 *             hookExecutionManager, commandExecutionManager, subagentExecutionManager);
 *
 *     // Build the agent runtime with agent and tools
 *     OrcaAgentRuntime context = OrcaAgentRuntime.builder().agent(agent).toolRegistry(toolRegistry)
 *             .hookRegistry(hookRegistry).commandRegistry(commandRegistry).build();
 *
 *     // Build execution request with user input and optional session ID
 *     OrcaAgentExecutionRequest request = OrcaAgentExecutionRequest.builder()
 *             .userInput(UserInput.text("What files are in the current directory?")).sessionId("session-123")
 *             .build();
 *
 *     // Execute and get result
 *     OrcaAgentExecutionResult result = executor.execute(context, request);
 *     System.out.println(result.getFinalAnswer());
 * }
 * </pre>
 */
public class OrcaAgentExecutor
        implements
            AgentExecutor<OrcaAgentRuntime, OrcaAgentExecutionRequest, OrcaAgentExecutionResult>,
            StreamingAgentExecutor<OrcaAgentRuntime, OrcaAgentExecutionRequest, OrcaAgentExecutionResult> {
    private static final Logger log = LoggerFactory.getLogger(OrcaAgentExecutor.class);

    /**
     * Reminder key used to wrap mid-turn injected queue messages.
     *
     * <p>
     * This is observable via the {@code <system-reminder key="..."} marker in the injected user message content.
     */
    public static final String MID_TURN_INJECTION_KEY = "user-mid-turn-message";

    /**
     * Marker appended to a final assistant turn that the provider cut off at its max-output-token limit
     * ({@link StopReason#MAX_TOKENS}). The partial text is still surfaced to the caller, but this suffix makes the
     * truncation explicit both to the human reader and to any downstream consumer inspecting the final answer.
     *
     * <p>
     * Its value is {@link TruncatedResponses#TRUNCATION_MARKER}, which a subagent fork appends too. The constant keeps
     * its name and text here for callers that already read it from this class.
     */
    public static final String TRUNCATION_MARKER = TruncatedResponses.TRUNCATION_MARKER;

    /**
     * Death-spiral guard: the number of <em>consecutive</em> stalled iterations tolerated before the ReAct loop
     * aborts with {@link CompletionReason#ERROR}. An iteration is "stalled" when it issued tool calls but every one of
     * them failed (see {@link #isStalledIteration(List)}) — i.e. the model kept acting but made zero forward progress.
     * Once this many stalled iterations land back-to-back, the loop stops driving new LLM calls instead of burning the
     * remaining budget on a request that is not converging. A response cut off at {@code max_tokens} inside its tool
     * calls counts: every one of its calls is refused rather than run ({@link TruncatedResponses}), so consecutive cut
     * responses end the turn here.
     *
     * <p>
     * Its value is {@link StalledIterationGuard#MAX_CONSECUTIVE_STALLED_ITERATIONS}: a subagent fork and a skill's loop
     * stop on the same guard. The constant keeps its name and value here for callers that already read it from this
     * class.
     */
    // The declaration below is 122 characters on one line, and the formatter joins a wrapped line; keep it wrapped.
    // spotless:off
    public static final int MAX_CONSECUTIVE_STALLED_ITERATIONS
            = StalledIterationGuard.MAX_CONSECUTIVE_STALLED_ITERATIONS;
    // spotless:on

    /**
     * The {@code tool_result} content returned for a {@code tool_use} that never started because the turn was
     * interrupted first. Phrased for the model, which may see it if the conversation is resumed: it explains that the
     * call was cancelled, not that the tool failed.
     */
    static final String INTERRUPTED_TOOL_SKIP_MESSAGE = "Interrupted — skipped: the turn was cancelled before this "
            + "tool started";

    /**
     * The {@code tool_result} content given to a call the history shows no result for, because the process stopped
     * while it ran (turn-resume design §4.2). The call may have acted; the model is told so rather than told it failed.
     */
    static final String UNKNOWN_OUTCOME_MESSAGE = "Outcome unknown — the process stopped while this tool call was "
            + "running. It may or may not have taken effect.";

    /**
     * Put in front of the result of a call that was running when a server shutdown interrupted the turn (turn-resume
     * design §4.3). What the tool returned then is the error of being interrupted, not the outcome of what it started
     * — a remote operation may well carry on.
     */
    static final String SHUTDOWN_INTERRUPTED_PREFIX = "[Interrupted by server shutdown while running — the outcome is "
            + "uncertain; verify before retrying]\n";

    /**
     * Tracing-span attribute key naming the {@link LoopTransitionReason} that re-entered this iteration. Present
     * only on ITERATION spans for iteration 2+ (the first iteration is the loop's entry, not a re-entry).
     */
    public static final String LOOP_TRANSITION_ATTR = "loop.transition";

    /** Tracing-span attribute key carrying the one-based iteration a {@link LoopTransition} introduced. */
    public static final String LOOP_TRANSITION_ITERATION_ATTR = "loop.transition.iteration";

    /**
     * Tracing-span attribute key carrying a {@link LoopTransition}'s optional secondary note (omitted if absent).
     */
    public static final String LOOP_TRANSITION_NOTE_ATTR = "loop.transition.note";

    /**
     * Tracing-span attribute key on an ITERATION span listing the background subagent task ids whose completion
     * notifications were drained into the conversation just before it (comma-separated, drain order). Omitted when
     * none were.
     */
    public static final String RECEIVED_SUBAGENT_TASK_IDS_ATTR = "subagent.received.taskIds";

    /**
     * Tracing-span attribute key on a TURN span listing the background subagent task ids whose completion
     * notifications the turn's last tail drained into the conversation but no LLM call of the turn read
     * (comma-separated, drain order). Omitted when none were.
     */
    public static final String UNREAD_SUBAGENT_TASK_IDS_ATTR = "subagent.received.unreadTaskIds";

    /**
     * {@link CompactBoundary#getStrategyName() strategy name} reported when a compaction step runs before an
     * iteration. It is a fixed compaction-boundary label, not a statement of what the step did: the same value is
     * emitted for every {@code COMPACT} decision the context engine returns, including a rolling engine's
     * {@code PRUNE} that elides tool results without summarizing anything. What the step actually did is the
     * {@link at.aimon.core.agent.compact.CompactionKind} in {@code CompactionMetadata.kind} ({@code PRUNE},
     * {@code ROLLING}, {@code FULL} or {@code FALLBACK}). The budget-forced dimension is observable via the
     * {@code BUDGET_COMPACT} {@link LoopTransition} tag on the iteration span.
     */
    public static final String COMPACTION_STRATEGY_NAME = "summarization";

    private final LlmCallGateway<TranscriptBuffer> gateway;
    private final TranscriptManager transcriptManager;

    private final ToolExecutionManager toolExecutionManager;
    private final HookExecutionManager hookExecutionManager;
    private final CommandExecutionManager commandExecutionManager;
    private final SubagentExecutionManager subagentExecutionManager;

    /**
     * Shared per-tool invocation pipeline; identical logic drives the subagent {@code DefaultSubagentExecutor}.
     */
    private final SingleToolInvoker singleToolInvoker;

    /**
     * Optional message queue manager for mid-turn injection. When {@code null}, mid-turn injection is a no-op and the
     * executor behaves exactly as it did before CQ-03. See {@link #injectQueuedMessages(ExecutionScope)} for the drain
     * contract.
     */
    private final MessageQueueManager messageQueueManager;

    /** Renders the dynamic system prompt (agent content + environment + memory + assembled SYSTEM blocks). */
    private final SystemPromptRenderer systemPromptRenderer;

    /** Where each execution's new messages are offered to memory, or null when nothing writes memory here. */
    private final ExecutionMemorySink executionMemorySink;

    /**
     * STREAM-03: package-private fan-out helper that dispatches {@link AgentExecutionEvent}s to listeners registered
     * via {@link #addEventListener(Consumer)}. Zero listeners is the common path and incurs only a null-check plus an
     * {@code isEmpty()} read.
     */
    private final EventEmitter eventEmitter = new EventEmitter();

    /**
     * Factory for the per-turn {@link InterruptCoordinator}. Invoked once per turn by {@code runTurn}, before the
     * {@code onStart} hooks fire; the returned coordinator owns the turn-scoped {@link CancellationSignal} that the
     * turn's hooks are tied to, that {@link #executeReActLoop(ExecutionScope)} injects into every {@link ToolContext},
     * and the {@link TerminatorRegistrar}s issued to {@link InterruptBehavior#THREAD_INTERRUPT}/
     * {@link InterruptBehavior#EXTERNALLY_TERMINATED} tools. A slash-command turn invokes it a second time, for the
     * coordinator {@code executeCommand} hands the command's tools, after {@code runTurn} has closed the turn's — so a
     * supplier that returns one shared instance hands the command a coordinator that is already closed.
     *
     * <p>
     * Package-private so tests inside {@code at.aimon.core.agent.impl.orca} can substitute a supplier that retains the
     * coordinator instance, letting them trip the signal from the test side. Production paths must not mutate this
     * field.
     */
    Supplier<InterruptCoordinator> interruptCoordinatorFactory = DefaultInterruptCoordinator::new;

    /**
     * PAR-03: dispatcher that decides, per tool batch, whether independent {@code CONCURRENT_SAFE} tools run in
     * parallel. Defaults to a sequential dispatcher (parallel execution disabled) so behaviour is unchanged unless a
     * parallel-enabled dispatcher is injected via {@link Builder#parallelToolDispatcher(ParallelToolDispatcher)}.
     *
     * <p>
     * Package-private and non-final, mirroring {@link #interruptCoordinatorFactory}: a defaulted collaborator the
     * builder (and tests inside {@code at.aimon.core.agent.impl.orca}) can override without threading another argument
     * through the telescoping constructor chain. Production paths must not mutate this after construction.
     *
     * <p>
     * {@code volatile}: the builder ({@link Builder#build()}) and {@link OrcaAgentExecutorFactory} write it
     * <em>after</em> construction, while request threads read it in {@code executeToolUses}. The executor is an
     * agent-scoped singleton shared across concurrent sessions, so without {@code volatile} a reader could observe
     * the default sequential dispatcher instead of an injected parallel one.
     */
    volatile ParallelToolDispatcher parallelToolDispatcher = DefaultParallelToolDispatcher.sequential();

    /**
     * Ceiling on the {@link SideEffectLevel} a tool may declare and still be offered to the LLM. Defaults to
     * {@link SideEffectLevel#MUTATING}, which permits every tool — behaviour is unchanged unless a stricter ceiling is
     * injected via {@link OrcaAgentExecutorFactory#withMaxSideEffectLevel(SideEffectLevel)}.
     *
     * <p>
     * Filtering here keeps blocked tools out of the LLM's tool list entirely, so no iteration is spent proposing a call
     * that would be refused. It is <em>not</em> the enforcement point: a model can name a tool it was never shown, so
     * {@code DefaultToolExecutionManager} carries the same ceiling and refuses at execution time.
     *
     * <p>
     * {@code volatile} for the same reason as {@link #parallelToolDispatcher} — written after construction, read by
     * request threads on an agent-scoped singleton shared across concurrent sessions.
     */
    volatile SideEffectLevel maxSideEffectLevel = SideEffectLevel.MUTATING;

    /**
     * TRACE-01: records a per-turn {@code TraceSpan} tree (turn → llm/tool) for LangSmith-style debugging. Defaults to
     * {@link Tracer#noop()} (zero overhead); a real tracer is injected via {@link Builder#tracer(Tracer)}. Like
     * {@link #parallelToolDispatcher} this is {@code volatile} because the executor is an agent-scoped singleton shared
     * across concurrent sessions.
     */
    volatile Tracer tracer = Tracer.noop();

    /**
     * TRACE-02: governs whether tool result content is captured in {@code TOOL} span outputs (in addition to the
     * {@code isError}/{@code contentChars} summary). Defaults to {@link TracePayloadPolicy#summaryOnly()} (summary
     * only, no content); a content-capturing policy is injected via
     * {@link Builder#tracePayloadPolicy(TracePayloadPolicy)}. {@code volatile} for the same reason as {@link #tracer} —
     * the executor is an agent-scoped singleton shared across concurrent sessions.
     */
    volatile TracePayloadPolicy tracePayloadPolicy = TracePayloadPolicy.summaryOnly();

    /**
     * Prices each LLM call so per-model cost can be accumulated into the execution's {@link CostSummary} and (when
     * a {@link at.aimon.core.agent.budget.ExecutionBudget#getMaxCostUsd() cost budget} is set) enforced as a hard STOP.
     * Defaults to {@link CostEstimator#NOOP} (every call priced at zero), so cost tracking is entirely opt-in and
     * wiring nothing leaves behaviour unchanged. {@code volatile} for the same reason as {@link #tracer} — the executor
     * is an agent-scoped singleton written after construction and read from concurrent request threads.
     */
    volatile CostEstimator costEstimator = CostEstimator.NOOP;

    /**
     * Assembles the runtime context (environment / git branch / directory summary / user extensions / between-turn
     * attachments) injected into each turn. Defaults to {@link ContextAssembler#NOOP} (assembles nothing), so context
     * assembly is entirely opt-in and wiring nothing leaves the prompt shape unchanged. {@code volatile} for the same
     * reason as {@link #costEstimator} — the executor is an agent-scoped singleton written after construction and read
     * from concurrent request threads.
     */
    volatile ContextAssembler contextAssembler = ContextAssembler.NOOP;

    /**
     * Builds each turn's {@link QuotaGuard} — the accumulated-usage check and charge the turn and every fork under it
     * share. Defaults to {@link QuotaGuardFactory#disabled()} (every guard meters nothing), so quotas are entirely
     * opt-in and wiring nothing leaves behaviour unchanged. {@code volatile} for the same reason as
     * {@link #costEstimator}.
     */
    volatile QuotaGuardFactory quotaGuardFactory = QuotaGuardFactory.disabled();

    /**
     * PSTREAM-09: when {@code true}, the ReAct loop routes LLM calls through
     * {@link LlmCallGateway#sendMessageStreaming} so the caller observes token-level {@link AssistantTextDelta} events.
     * When {@code false} (the default), the legacy non-streaming path is used.
     */
    private final boolean useStreaming;

    /**
     * PSTREAM-09: per-call options threaded into the streaming gateway. Only consulted when {@link #useStreaming} is
     * {@code true}; otherwise ignored. Never {@code null} when streaming is enabled — defaults to
     * {@link LlmStreamingOptions#defaults()}.
     */
    private final LlmStreamingOptions streamingOptions;

    /**
     * SK-11.4: optional pre-flight scanner that inspects {@code Skill} tool_uses returned by the LLM and decides
     * whether the turn must be suspended pending out-of-band approval. When {@code null}, no scanning is performed and
     * skill invocations follow the per-tool {@code SkillTool} policy path (so {@link
     * at.aimon.core.skill.policy.SkillInvocationDecision#ASK} surfaces as a per-tool error — fail-closed for
     * headless contexts).
     */
    private final SkillPreflightScanner skillPreflightScanner;

    /**
     * SK-11.4: optional registry that records suspended turns. Required iff {@link #skillPreflightScanner} is non-null
     * — without a registry there is no way to surface the suspension to an approval channel. Validated at construction
     * time.
     */
    private final PendingTurnRegistry pendingTurnRegistry;

    /**
     * SK-11.4: TTL applied when a pre-flight scan suspends a turn. Conservative default (30 minutes) lets a user step
     * away briefly without losing the prompt; the timeout reaper (SK-11.5) drops expired entries.
     */
    public static final Duration DEFAULT_PENDING_TURN_TTL = Duration.ofMinutes(30);

    /**
     * How long a suspended turn waits for its approval, defaulting to {@link #DEFAULT_PENDING_TURN_TTL}.
     *
     * <p>
     * The right value follows from who answers rather than from the value itself. Thirty minutes suits a terminal,
     * where the person who was asked is the person sitting there. It is far too long for a service whose approvals
     * arrive from a queue that is either draining or down — a suspended turn holds its place in
     * {@code PendingTurnRegistry} until the reaper takes it, so a backlog of them is memory nothing will release.
     * It is far too short for an approval that goes to a human on another shift.
     */
    private final Duration pendingTurnTtl;

    /**
     * Creates a new OrcaAgentExecutor backed by a pre-configured {@link LlmCallGateway}.
     *
     * <p>
     * This is the preferred constructor: callers that want retry/fallback/prompt-too-long semantics inject a fully
     * configured gateway. The ReAct loop invokes {@link LlmCallGateway} for every LLM call.
     *
     * @param gateway
     *            The LLM call gateway wrapping the underlying {@link LlmClient} with retry/fallback/PTL semantics
     *            (must not be null)
     * @param transcriptManager
     *            The transcript manager for managing session lifecycle (must not be null)
     * @param toolExecutionManager
     *            The tool execution manager for executing tools (must not be null)
     * @param hookExecutionManager
     *            The hook execution manager for executing hooks (must not be null)
     * @param commandExecutionManager
     *            The command execution manager for executing commands (must not be null)
     * @param subagentExecutionManager
     *            The subagent execution manager for managing subagents (must not be null)
     * @throws NullPointerException
     *             if any parameter is null
     */
    public OrcaAgentExecutor(LlmCallGateway<TranscriptBuffer> gateway, TranscriptManager transcriptManager,
            ToolExecutionManager toolExecutionManager, HookExecutionManager hookExecutionManager,
            CommandExecutionManager commandExecutionManager, SubagentExecutionManager subagentExecutionManager) {
        this(builder().gateway(gateway).transcriptManager(transcriptManager).toolExecutionManager(toolExecutionManager)
                .hookExecutionManager(hookExecutionManager).commandExecutionManager(commandExecutionManager)
                .subagentExecutionManager(subagentExecutionManager));
    }

    /**
     * Creates a new OrcaAgentExecutor with an optional {@link MessageQueueManager} for CQ-03 mid-turn injection.
     *
     * <p>
     * Convenience overload that delegates to the primary constructor. See the primary constructor for full
     * semantics.
     *
     * @param gateway
     *            The LLM call gateway wrapping the underlying {@link LlmClient} with retry/fallback/PTL semantics
     *            (must not be null)
     * @param transcriptManager
     *            The transcript manager for managing session lifecycle (must not be null)
     * @param toolExecutionManager
     *            The tool execution manager for executing tools (must not be null)
     * @param hookExecutionManager
     *            The hook execution manager for executing hooks (must not be null)
     * @param commandExecutionManager
     *            The command execution manager for executing commands (must not be null)
     * @param subagentExecutionManager
     *            The subagent execution manager for managing subagents (must not be null)
     * @param messageQueueManager
     *            The message queue manager for mid-turn injection, or {@code null} to disable mid-turn injection
     * @throws NullPointerException
     *             if any non-optional parameter is null
     */
    // checkstyle: ParameterNumber — existing warning, acknowledged; see CQ-03 design note.
    public OrcaAgentExecutor(LlmCallGateway<TranscriptBuffer> gateway, TranscriptManager transcriptManager,
            ToolExecutionManager toolExecutionManager, HookExecutionManager hookExecutionManager,
            CommandExecutionManager commandExecutionManager, SubagentExecutionManager subagentExecutionManager,
            MessageQueueManager messageQueueManager) {
        this(builder().gateway(gateway).transcriptManager(transcriptManager).toolExecutionManager(toolExecutionManager)
                .hookExecutionManager(hookExecutionManager).commandExecutionManager(commandExecutionManager)
                .subagentExecutionManager(subagentExecutionManager).messageQueueManager(messageQueueManager));
    }

    /**
     * Canonical constructor. Reads every dependency from the {@link Builder}, applies the same defaults and null-checks
     * the former telescoping constructors used, and folds in the post-build collaborator overrides
     * ({@link #parallelToolDispatcher}, {@link #tracer}, {@link #tracePayloadPolicy}, {@link #costEstimator},
     * {@link #contextAssembler}) so construction is atomic. Reachable only through {@link Builder#build()} and the
     * public convenience constructors, which funnel here.
     *
     * @param builder
     *            the populated builder (never null)
     */
    private OrcaAgentExecutor(Builder builder) {
        this.gateway = Objects.requireNonNull(builder.gateway, "gateway cannot be null");
        this.transcriptManager = Objects.requireNonNull(builder.transcriptManager, "Transcript manager cannot be null");
        this.toolExecutionManager = Objects.requireNonNull(builder.toolExecutionManager,
                "Tool execution manager cannot be null");
        this.hookExecutionManager = Objects.requireNonNull(builder.hookExecutionManager, "Hook handler cannot be null");
        this.singleToolInvoker = new SingleToolInvoker(toolExecutionManager, hookExecutionManager,
                builder.approvalGate);
        this.commandExecutionManager = Objects.requireNonNull(builder.commandExecutionManager,
                "Command handler cannot be null");
        this.subagentExecutionManager = Objects.requireNonNull(builder.subagentExecutionManager,
                "Subagent execution manager cannot be null");
        this.messageQueueManager = builder.messageQueueManager;
        this.useStreaming = builder.useStreaming;
        this.streamingOptions = builder.useStreaming && builder.streamingOptions == null
                ? LlmStreamingOptions.defaults()
                : builder.streamingOptions;
        if (!builder.useStreaming && builder.streamingOptions != null) {
            log.debug("streamingOptions supplied but useStreaming=false; options will be ignored");
        }
        if (builder.skillPreflightScanner != null && builder.pendingTurnRegistry == null) {
            throw new IllegalArgumentException(
                    "pendingTurnRegistry must be provided when skillPreflightScanner is non-null");
        }
        this.skillPreflightScanner = builder.skillPreflightScanner;
        this.pendingTurnRegistry = builder.pendingTurnRegistry;
        this.pendingTurnTtl = builder.pendingTurnTtl == null ? DEFAULT_PENDING_TURN_TTL : builder.pendingTurnTtl;
        if (this.pendingTurnTtl.isNegative() || this.pendingTurnTtl.isZero()) {
            // A zero TTL is not "expire immediately" in any useful sense: the turn would be registered and reaped
            // before the approval it is waiting for could be written, so every ASK would suspend and then vanish.
            throw new IllegalArgumentException("pendingTurnTtl must be positive: " + this.pendingTurnTtl);
        }
        this.systemPromptRenderer = new SystemPromptRenderer(new AgentContentRenderer(), builder.memoryContextProvider);
        this.executionMemorySink = builder.executionMemorySink;
        // Fold in the post-build collaborator overrides so construction is atomic. Each field carries a non-null
        // default from its declaration; only a builder-supplied override replaces it.
        if (builder.parallelToolDispatcher != null) {
            this.parallelToolDispatcher = builder.parallelToolDispatcher;
        }
        if (builder.tracer != null) {
            this.tracer = builder.tracer;
        }
        if (builder.tracePayloadPolicy != null) {
            this.tracePayloadPolicy = builder.tracePayloadPolicy;
        }
        if (builder.costEstimator != null) {
            this.costEstimator = builder.costEstimator;
        }
        if (builder.contextAssembler != null) {
            this.contextAssembler = builder.contextAssembler;
        }
        if (builder.quotaGuardFactory != null) {
            this.quotaGuardFactory = builder.quotaGuardFactory;
        }
    }

    /**
     * Creates a new OrcaAgentExecutor from a raw {@link LlmClient}, auto-wrapping it in a pass-through
     * {@link LlmCallGateway} that uses {@link LlmRetryPolicy#defaultPolicy()} and {@link LlmFallbackPolicy#none()}
     * and no {@link at.aimon.core.llm.invoke.PromptTooLongHandler} (so prompt-too-long errors are rethrown as-is,
     * preserving legacy behavior).
     *
     * <p>
     * Prefer {@link #OrcaAgentExecutor(LlmCallGateway, TranscriptManager, ToolExecutionManager,
     * HookExecutionManager, CommandExecutionManager, SubagentExecutionManager)} when you need custom retry/fallback
     * semantics or a concrete prompt-too-long handler.
     *
     * @param llmClient
     *            The LLM client for communicating with language models (must not be null)
     * @param transcriptManager
     *            The transcript manager for managing session lifecycle (must not be null)
     * @param toolExecutionManager
     *            The tool execution manager for executing tools (must not be null)
     * @param hookExecutionManager
     *            The hook execution manager for executing hooks (must not be null)
     * @param commandExecutionManager
     *            The command execution manager for executing commands (must not be null)
     * @param subagentExecutionManager
     *            The subagent execution manager for managing subagents (must not be null)
     * @throws NullPointerException
     *             if any parameter is null
     */
    public OrcaAgentExecutor(LlmClient llmClient, TranscriptManager transcriptManager,
            ToolExecutionManager toolExecutionManager, HookExecutionManager hookExecutionManager,
            CommandExecutionManager commandExecutionManager, SubagentExecutionManager subagentExecutionManager) {
        this(LlmCallGateway.<TranscriptBuffer>withDefaultRetry(llmClient), transcriptManager, toolExecutionManager,
                hookExecutionManager, commandExecutionManager, subagentExecutionManager);
    }

    /**
     * Returns a {@link Builder} for constructing an {@code OrcaAgentExecutor} without going through the telescoping
     * constructor chain. Required dependencies must be set; optional fields default to {@code null}/legacy behavior.
     *
     * <p>
     * Preferred for new call sites; existing constructors are kept for back-compat.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Fluent builder that replaces the telescoping constructor chain. Use {@link OrcaAgentExecutor#builder()} to
     * obtain an instance. Required fields are validated in {@link #build()}; optional fields default to legacy
     * behaviour (no streaming, no skill pre-flight, no memory injection, etc.).
     */
    public static final class Builder {
        private LlmCallGateway<TranscriptBuffer> gateway;
        private TranscriptManager transcriptManager;
        private ToolExecutionManager toolExecutionManager;
        private HookExecutionManager hookExecutionManager;
        private SideEffectApprovalGate approvalGate;
        private CommandExecutionManager commandExecutionManager;
        private SubagentExecutionManager subagentExecutionManager;
        private MessageQueueManager messageQueueManager;
        private boolean useStreaming;
        private LlmStreamingOptions streamingOptions;
        private SkillPreflightScanner skillPreflightScanner;
        private PendingTurnRegistry pendingTurnRegistry;
        private Duration pendingTurnTtl;
        private MemoryContextProvider memoryContextProvider;
        private ExecutionMemorySink executionMemorySink;
        private ParallelToolDispatcher parallelToolDispatcher;
        private Tracer tracer;
        private TracePayloadPolicy tracePayloadPolicy;
        private CostEstimator costEstimator;
        private ContextAssembler contextAssembler;
        private QuotaGuardFactory quotaGuardFactory;

        private Builder() {
        }

        public Builder gateway(LlmCallGateway<TranscriptBuffer> gateway) {
            this.gateway = gateway;
            return this;
        }

        public Builder llmClient(LlmClient llmClient) {
            this.gateway = LlmCallGateway.<TranscriptBuffer>withDefaultRetry(llmClient);
            return this;
        }

        public Builder transcriptManager(TranscriptManager transcriptManager) {
            this.transcriptManager = transcriptManager;
            return this;
        }

        public Builder toolExecutionManager(ToolExecutionManager toolExecutionManager) {
            this.toolExecutionManager = toolExecutionManager;
            return this;
        }

        public Builder hookExecutionManager(HookExecutionManager hookExecutionManager) {
            this.hookExecutionManager = hookExecutionManager;
            return this;
        }

        /**
         * Sets the gate that requires user approval before a tool declaring a side effect runs. Unlike the other
         * executor overrides this one is set at construction, because the {@link SingleToolInvoker} that consults it
         * is built in the constructor.
         *
         * @param approvalGate
         *            the gate, or {@code null} (the default) to run without approval prompts
         * @return this builder
         */
        public Builder approvalGate(SideEffectApprovalGate approvalGate) {
            this.approvalGate = approvalGate;
            return this;
        }

        public Builder commandExecutionManager(CommandExecutionManager commandExecutionManager) {
            this.commandExecutionManager = commandExecutionManager;
            return this;
        }

        public Builder subagentExecutionManager(SubagentExecutionManager subagentExecutionManager) {
            this.subagentExecutionManager = subagentExecutionManager;
            return this;
        }

        public Builder messageQueueManager(MessageQueueManager messageQueueManager) {
            this.messageQueueManager = messageQueueManager;
            return this;
        }

        public Builder useStreaming(boolean useStreaming) {
            this.useStreaming = useStreaming;
            return this;
        }

        public Builder streamingOptions(LlmStreamingOptions streamingOptions) {
            this.streamingOptions = streamingOptions;
            return this;
        }

        public Builder skillPreflightScanner(SkillPreflightScanner skillPreflightScanner) {
            this.skillPreflightScanner = skillPreflightScanner;
            return this;
        }

        public Builder pendingTurnRegistry(PendingTurnRegistry pendingTurnRegistry) {
            this.pendingTurnRegistry = pendingTurnRegistry;
            return this;
        }

        /**
         * SK-11.4: sets how long a suspended turn waits before the reaper drops it.
         *
         * @param pendingTurnTtl
         *            the TTL; must be positive, or {@code null} to keep
         *            {@link OrcaAgentExecutor#DEFAULT_PENDING_TURN_TTL}
         * @return this builder
         */
        public Builder pendingTurnTtl(Duration pendingTurnTtl) {
            this.pendingTurnTtl = pendingTurnTtl;
            return this;
        }

        public Builder executionMemorySink(ExecutionMemorySink executionMemorySink) {
            this.executionMemorySink = executionMemorySink;
            return this;
        }

        public Builder memoryContextProvider(MemoryContextProvider memoryContextProvider) {
            this.memoryContextProvider = memoryContextProvider;
            return this;
        }

        /**
         * PAR-03/PAR-06: injects the dispatcher that may parallelise batches of {@code CONCURRENT_SAFE} tools. When
         * unset (or {@code null}), the executor keeps its default sequential dispatcher and behaviour is unchanged.
         */
        public Builder parallelToolDispatcher(ParallelToolDispatcher parallelToolDispatcher) {
            this.parallelToolDispatcher = parallelToolDispatcher;
            return this;
        }

        /**
         * TRACE-01: injects the tracer that records the per-turn span tree. When unset (or {@code null}), the executor
         * keeps {@link Tracer#noop()} and behaviour is unchanged.
         */
        public Builder tracer(Tracer tracer) {
            this.tracer = tracer;
            return this;
        }

        /**
         * TRACE-02: injects the payload capture policy governing whether tool result content is captured in TOOL span
         * outputs. When unset (or {@code null}), the executor keeps {@link TracePayloadPolicy#summaryOnly()} and only
         * the summary is recorded.
         */
        public Builder tracePayloadPolicy(TracePayloadPolicy tracePayloadPolicy) {
            this.tracePayloadPolicy = tracePayloadPolicy;
            return this;
        }

        /**
         * Injects the estimator that prices each LLM call for per-model cost tracking and optional cost-budget
         * enforcement. When unset (or {@code null}), the executor keeps {@link CostEstimator#NOOP} (every call priced
         * at zero) and behaviour is unchanged.
         */
        public Builder costEstimator(CostEstimator costEstimator) {
            this.costEstimator = costEstimator;
            return this;
        }

        /**
         * Injects the assembler that builds the runtime context blocks (environment / git / directory summary /
         * user extensions / attachments) injected into each turn. When unset (or {@code null}), the executor keeps
         * {@link ContextAssembler#NOOP} (assembles nothing) and the prompt shape is unchanged.
         */
        public Builder contextAssembler(ContextAssembler contextAssembler) {
            this.contextAssembler = contextAssembler;
            return this;
        }

        /**
         * Injects the factory that builds each turn's usage-quota guard. When unset (or {@code null}), the executor
         * keeps {@link QuotaGuardFactory#disabled()} (nothing is metered) and behaviour is unchanged.
         *
         * @param quotaGuardFactory
         *            the factory (may be {@code null} to keep the disabled default)
         * @return this builder
         */
        public Builder quotaGuardFactory(QuotaGuardFactory quotaGuardFactory) {
            this.quotaGuardFactory = quotaGuardFactory;
            return this;
        }

        public OrcaAgentExecutor build() {
            // Validate required fields up front so the failure message identifies the missing builder field
            // (rather than surfacing a generic "X cannot be null" from the underlying constructor).
            Objects.requireNonNull(gateway, "gateway is required (use Builder.gateway(...) or Builder.llmClient(...))");
            Objects.requireNonNull(transcriptManager, "transcriptManager is required");
            Objects.requireNonNull(toolExecutionManager, "toolExecutionManager is required");
            Objects.requireNonNull(hookExecutionManager, "hookExecutionManager is required");
            Objects.requireNonNull(commandExecutionManager, "commandExecutionManager is required");
            Objects.requireNonNull(subagentExecutionManager, "subagentExecutionManager is required");
            return new OrcaAgentExecutor(this);
        }
    }

    /**
     * Creates a tool context with the execution-scoped state and artifact collector.
     *
     * @param scope
     *            The execution scope containing context, user info, attributes, and artifact collector
     * @param sessionRegistry
     *            The per-session tool registry (may be a {@link ToolSearchRegistry})
     * @param cancellationSignal
     *            The turn-scoped cancellation signal that cooperative tools poll (must not be null)
     * @param messageQueueManager
     *            The session-scoped message queue, or {@code null} when none is configured. Published so the
     *            {@code Task} tool can forward it to a background subagent for guaranteed completion notification.
     * @param agentEventSink
     *            A bound reference to this executor's event emitter (never null). Published so the {@code Task}
     *            tool can forward it to a background subagent for best-effort {@code SubagentTaskCompleted} emission.
     * @param logReader
     *            reads the session's sealed ranges, or {@code null} when the transcript manager seals nothing
     * @param toolCallDispatcher
     *            the turn's dispatcher, bound under the write-once {@link ToolContextKeys#TOOL_CALL_DISPATCHER}
     * @param approvalChannel
     *            whether the turn can suspend for skill approval (a pre-flight scanner is configured). Read as "this
     *            is a main-loop turn" by {@link InlineSkillCeiling#isApprovalInNewTurn()}: any execution of an executor
     *            with a scanner counts, as on the pre-flight path's own headless check
     * @return The tool context (never null)
     */
    // Every argument is a distinct per-execution value the context publishes; bundling them would only move the list.
    @SuppressWarnings("checkstyle:ParameterNumber")
    private static ToolContext createToolContext(ExecutionScope scope, ToolRegistry sessionRegistry,
            CancellationSignal cancellationSignal, MessageQueueManager messageQueueManager,
            Consumer<AgentExecutionEvent> agentEventSink, SessionLogReader logReader,
            ToolCallDispatcher toolCallDispatcher, boolean approvalChannel) {
        final ToolContext.Builder builder = ToolContext.builder();
        builder.put(ToolContextKeys.AGENT_RUNTIME_ID, scope.agentRuntime.getId());
        builder.put(ToolContextKeys.SESSION_ID, scope.transcriptBuffer.getSessionId());

        if (scope.getPrincipal() != null) {
            builder.put(ToolContextKeys.PRINCIPAL, scope.getPrincipal());
        }

        builder.put(ToolContextKeys.EXECUTION_ATTRIBUTES_KEY, scope.getExecutionAttributes());
        builder.put(ToolContextKeys.LLM_CALL_METADATA_KEY, scope.llmCallMetadata);
        builder.put(ToolContextKeys.ARTIFACT_COLLECTOR, scope.artifactCollector);
        builder.put(TodoWriteTool.CONTEXT_ID_KEY, scope.transcriptBuffer.getSessionId().value());
        // The spawn tools read it into the launch context, so a fork charges this turn's quota keys.
        builder.put(ToolContextKeys.QUOTA_GUARD, scope.quotaGuard);
        // The runtime's context engine, so a fork whose execution policy inherits it compacts under the same engine
        // as this turn (each fork keyed on its own transcript). Unused by a fork without such a policy.
        builder.put(ToolContextKeys.CONTEXT_ENGINE, scope.agentRuntime.getContextEngine());

        // PAR-05 / execution-environment-files §5: inject a thread-safe, execution-scoped map of read stamps. It backs
        // the stale-write guard of Edit (and of Write over an existing file), and it is concurrency-safe so parallel
        // CONCURRENT_SAFE Read tools can record stamps without racing. It is created once per execution
        // (createToolContext is called once before the iteration loop), so reads persist across iterations but not
        // across turns — a file read in an earlier turn must be read again before it is modified.
        builder.put(ReadTool.FILE_STAMPS_KEY, new ConcurrentHashMap<>());

        // Publish the turn-scoped signal so cooperative tools can poll it through InterruptAccess#signalOf.
        builder.put(InterruptToolKeys.CANCELLATION_SIGNAL, cancellationSignal);

        // Publish the session-scoped message queue (when present) and this executor's event sink so the Task
        // tool can forward both onto a background subagent's environment, enabling completion notification back to the
        // launching agent (guaranteed queue path + best-effort stream event).
        if (messageQueueManager != null) {
            builder.put(ToolContextKeys.MESSAGE_QUEUE_MANAGER, messageQueueManager);
        }
        builder.put(ToolContextKeys.AGENT_EVENT_SINK, agentEventSink);

        // The running session's log — this turn's buffer plus its sealed ranges — for SessionHistory, which reads back
        // what the context engine no longer shows. Read through the buffer, not the record: the record lags a turn.
        builder.put(SessionHistoryTool.LOG_SOURCE_KEY, SessionLogSource.of(scope.transcriptBuffer, logReader));

        // Inject per-session ToolSearchRegistry if applicable
        if (sessionRegistry instanceof ToolSearchRegistry searchRegistry) {
            builder.put(ToolContextKeys.TOOL_SEARCH_REGISTRY, searchRegistry);
        }

        // Inject KnowledgeStore and KnowledgeScope if configured
        scope.agentRuntime.getKnowledgeStore().ifPresent(ks -> {
            builder.put(ToolContextKeys.KNOWLEDGE_STORE, ks);
            builder.put(ToolContextKeys.KNOWLEDGE_SCOPE, new at.aimon.core.knowledge.KnowledgeScope(
                    scope.getAgent().getMetadata().getName(), scope.agentRuntime.getId().value()));
        });

        putExecutionEnvironment(builder, scope);
        // The registry this execution dispatches against, for the forks its tools spawn. Write-once and before the
        // enrichers, like the environment.
        if (scope.getHookRegistry() != null) {
            builder.put(ToolContextKeys.HOOK_REGISTRY, scope.getHookRegistry());
        }
        // The gates every tool call of this turn passes. Write-once and before the enrichers, so no enricher can
        // swap them out.
        builder.put(ToolContextKeys.TOOL_CALL_DISPATCHER, toolCallDispatcher);
        // The turn's tool ceiling, which a model-invoked inline skill narrows for the rest of the turn; the loop
        // applies it from the next iteration (tool-call-dispatcher design §5.3). Write-once and before the
        // enrichers, like the dispatcher it narrows. With a pre-flight scanner, an approval a narrowed turn cannot ask
        // for can be asked for in the next turn, and SkillTool says so; without one no turn can.
        builder.put(ToolContextKeys.INLINE_SKILL_CEILING, InlineSkillCeiling.startingAt(
                scope.getAgent().getAllowedTools(), scope.getAgent().getMetadata().getProgrammatic(), approvalChannel));

        applyEnrichers(builder, scope);

        return builder.build();
    }

    /**
     * Publishes the execution's environment and the provider it came from. Both keys are write-once and are put
     * before the enrichers run, so an enricher that writes either throws inside its own try/catch and the environment
     * stays the one the provider resolved (execution-environment design §6).
     */
    private static void putExecutionEnvironment(ToolContext.Builder builder, ExecutionScope scope) {
        builder.put(ToolContextKeys.EXECUTION_ENVIRONMENT, scope.executionEnvironment);
        final ExecutionEnvironmentProvider provider = scope.agentRuntime.getExecutionEnvironmentProvider();
        if (provider != null) {
            builder.put(ToolContextKeys.EXECUTION_ENVIRONMENT_PROVIDER, provider);
        }
    }

    /**
     * Invokes the agent runtime's {@link ToolContextEnricher enrichers}, isolating each failure so a misbehaving
     * enricher cannot abort tool-context assembly.
     *
     * <p>
     * {@code invokingSessionId} is deliberately left unset: the main agent is the invoker, not an invokee. Its
     * session id is the one every fork below it inherits, so there is no outer session to defer to and
     * {@code getInvokingSessionId().or(this::getSessionId)} correctly collapses to this session. The session id
     * itself, unlike a fork's, is a real one — this run <em>is</em> that session's turn — which is why this path sets
     * it where the fork path sets an execution id instead.
     */
    private static void applyEnrichers(ToolContext.Builder builder, ExecutionScope scope) {
        final List<ToolContextEnricher> enrichers = scope.agentRuntime.getToolContextEnrichers();
        if (enrichers.isEmpty()) {
            return;
        }
        final ToolContextEnrichmentInfo info = ToolContextEnrichmentInfo.builder()
                .sessionId(scope.transcriptBuffer.getSessionId()).agentRuntimeId(scope.agentRuntime.getId()).build();
        for (ToolContextEnricher enricher : enrichers) {
            try {
                enricher.enrich(builder, info);
            } catch (Exception e) {
                log.warn("ToolContextEnricher {} failed: {}", enricher.getClass().getName(), e.getMessage(), e);
            }
        }
    }

    /**
     * Creates a per-session tool registry. If the underlying registry is a {@link ToolSearchCatalog}, a new
     * {@link ToolSearchRegistry} is created for session-scoped tool activation. Otherwise, the original registry
     * is returned unchanged.
     *
     * @param toolRegistry
     *            the agent runtime.s tool registry
     * @return the per-session registry
     */
    private static ToolRegistry createSessionRegistry(ToolRegistry toolRegistry) {
        if (toolRegistry instanceof ToolSearchCatalog catalog) {
            return catalog.createRegistry();
        }
        return toolRegistry;
    }

    /**
     * Builds execution metadata for the current execution state.
     *
     * @param iterationCount
     *            The number of iterations completed
     * @param tokenUsage
     *            The accumulated token usage
     * @param startTime
     *            The execution start time
     * @return The execution metadata (never null)
     */
    private static ExecutionMetadata buildExecutionMetadata(int iterationCount, TokenUsage tokenUsage,
            Instant startTime) {
        return ExecutionMetadata.builder().iterationCount(iterationCount).tokenUsage(tokenUsage)
                .timestamps(startTime, Instant.now()).build();
    }

    /**
     * Determines the appropriate error message based on the exception type.
     *
     * @param exception
     *            The exception that occurred
     * @return The error message (never null)
     */
    private static String determineErrorMessage(Exception exception) {
        if (exception instanceof ExecutionBlockedByHookException e) {
            return e.getMessage();
        } else if (exception instanceof LlmClientException e) {
            return "LLM client error: " + e.getMessage();
        } else {
            return "Unexpected error: " + exception.getMessage();
        }
    }

    /**
     * Logs the error with appropriate log level and message.
     *
     * @param exception
     *            The exception that occurred
     * @param errorMessage
     *            The error message to log
     */
    private static void logError(Exception exception, String errorMessage) {
        if (exception instanceof ExecutionBlockedByHookException) {
            log.warn(errorMessage);
        } else {
            log.error(errorMessage, exception);
        }
    }

    /**
     * Executes the agent with the given agent runtime and request.
     *
     * <p>
     * The agent will use the ReAct pattern to iteratively reason and act until it can provide a final answer or reaches
     * the maximum iteration limit.
     *
     * <p>
     * This method allows runtime injection of tools, configuration, and user information, providing maximum flexibility
     * for dynamic execution.
     *
     * @param agentRuntime
     *            The agent runtime with tools and config (must not be null)
     * @param executionRequest
     *            The execution request with user message and info (must not be null)
     * @return The execution result containing the final answer or error
     * @throws NullPointerException
     *             if any parameter is null
     */
    @Override
    public OrcaAgentExecutionResult execute(OrcaAgentRuntime agentRuntime, OrcaAgentExecutionRequest executionRequest) {
        return execute(agentRuntime, executionRequest, null);
    }

    /**
     * Internal execution entry point that also accepts a per-execution event listener.
     *
     * <p>
     * H1: {@code perExecutionListener} is non-null only for the streaming {@link #events} / {@link #executeAsync}
     * surfaces. It is registered on this turn's own {@link ExecutionScope#eventSink} rather than the executor-wide
     * shared emitter, so concurrent sessions of the same agent never observe each other's events. The
     * synchronous 2-arg {@link #execute(OrcaAgentRuntime, OrcaAgentExecutionRequest)} passes {@code null}.
     */
    private OrcaAgentExecutionResult execute(OrcaAgentRuntime agentRuntime, OrcaAgentExecutionRequest executionRequest,
            Consumer<AgentExecutionEvent> perExecutionListener) {
        Objects.requireNonNull(agentRuntime, "Agent runtime cannot be null");
        Objects.requireNonNull(executionRequest, "Execution request cannot be null");

        log.debug("Starting agent execution");

        final Agent agent = agentRuntime.getAgent();

        // Resolve the execution environment once, before prompt assembly and before any tool runs
        // (execution-environment design §6): the
        // environment the prompt describes and the one the tools use are then the same value. A failing or missing
        // provider yields an unavailable environment whose tools fail with the cause — never the host. The request
        // carries the environment.* subset of this turn's execution attributes (issue #252), read from the request
        // itself rather than from a tool context, so no enricher or hook can change what the provider sees.
        final ExecutionEnvironment executionEnvironment = ExecutionEnvironments.resolveOrUnavailable(
                agentRuntime.getExecutionEnvironmentProvider(),
                EnvironmentRequest.builder().agentRuntimeId(agentRuntime.getId()).agent(agent)
                        .sessionId(executionRequest.getSessionId())
                        .principal(executionRequest.getPrincipal().orElse(null)),
                executionRequest.getExecutionAttributes());

        // Assemble the runtime context blocks once at turn start. Empty under the NOOP assembler, so the prompt
        // shape is unchanged unless an assembler is wired. SYSTEM blocks fold into the system prompt; USER_PREPEND /
        // ATTACHMENT blocks are injected as synthetic user-role <system-reminder> messages below.
        final List<ContextBlock> assembledContext = assembleContext(agent, executionEnvironment);

        // Build dynamic system prompt as structured parts (CTX-05). The concatenated() form is stored in
        // TranscriptBuffer to preserve the on-disk/session representation, while the parts form is passed
        // directly to the parts-aware LlmClient.sendMessage overload inside the ReAct loop.
        final SystemPromptParts systemPromptParts = systemPromptRenderer.buildSystemPromptParts(agent.getContent(),
                executionRequest.getSystemPromptVariables(), executionEnvironment.descriptor(), assembledContext,
                buildMemoryContextRequest(executionRequest));
        final String systemPrompt = systemPromptRenderer.renderSystemPromptString(systemPromptParts, agent.getContent(),
                executionRequest.getSystemPromptVariables(), executionEnvironment.descriptor());

        // Initialize transcript buffer before try-finally so it is always saved,
        // even when OnStart hooks block the execution.
        //
        // The init flow is three steps (initialize, mark the turn, add the user message) so that the assembled
        // context blocks can be inserted BEFORE the real user message.
        final Message userMessage = UserInputConverter.buildUserMessage(executionRequest.getUserInput());
        final TranscriptBuffer transcriptBuffer = transcriptManager.initialize(executionRequest.getSessionId(),
                systemPrompt);
        final OrcaAgentExecutionResult staleResume = prepareTurnStart(executionRequest, transcriptBuffer);
        if (staleResume != null) {
            return staleResume;
        }
        // Mark where this turn starts before it adds anything at all. The synthetic context blocks below belong to
        // the turn as much as the user message does, so a retry that left them behind would inject a second copy on
        // a fresh conversation and leave an orphaned one on every other.
        //
        // The request's own input is what is recorded, not the message just built from it: a retry re-submits the
        // request and the conversion runs again, so an image, a document or a multimodal turn replays as itself
        // instead of as the text representation that is all a Message can be read back as. The options go with it,
        // because a turn is also who submitted it and under what context — replaying the words alone would run the
        // same request as a different caller.
        transcriptBuffer.beginTurn(executionRequest.getUserInput(),
                withoutResumePremise(executionRequest.getSubmitOptions()));
        // Same position, same fragility: a replaceWith between here and the finally invalidates both marks together.
        transcriptBuffer.markIngestPoint();
        // Inject the assembled USER_PREPEND / ATTACHMENT blocks (if any) as a synthetic <system-reminder> user
        // message before the real user message. No-op when the assembler contributed no such blocks (always the
        // case under the NOOP default).
        injectAssembledUserContext(transcriptBuffer, assembledContext);
        transcriptBuffer.addMessage(userMessage);

        // Resolve effective LLM call metadata: caller-supplied wins, otherwise auto-derive from agent + session. The
        // request's principal is the identity the turn runs as, so it books the turn's calls even over a principal the
        // caller also put on the metadata; with none, the metadata's principal stands.
        final LlmCallMetadata baseMetadata = executionRequest.getLlmCallMetadata()
                .withDefaults(LlmCallMetadata.builder().component(agent.getName()).feature("react-loop")
                        .traceId(transcriptBuffer.getSessionId().value()).build())
                .withPrincipal(executionRequest.getPrincipal().orElse(null));

        // TRACE-01: mint the per-turn root span and enrich the metadata so downstream LLM (decorator) and tool spans
        // nest under it. enrich(...) is a no-op under Tracer.noop(), so tracing-off leaves the metadata untouched.
        // Fail-safe: tracing must never break the turn. A misbehaving Tracer falls back to a no-op span and the
        // original metadata so the try/finally below (session save) is always reached.
        Tracer.Span turnSpan;
        LlmCallMetadata effectiveMetadata;
        // Snapshot the volatile payload policy once so the turn-span inputs are built against a single, consistent
        // policy (the executor is agent-scoped and the policy may be swapped concurrently); mirrors
        // ToolCallTracing.recordOutcome.
        final TracePayloadPolicy payloadPolicy = tracePayloadPolicy;
        try {
            turnSpan = tracer.startRoot(transcriptBuffer.getSessionId().value(), SpanType.TURN,
                    "turn:" + agent.getName(), turnInputs(userMessage.getContent(), systemPrompt, payloadPolicy));
            effectiveMetadata = turnSpan.enrich(baseMetadata);
        } catch (RuntimeException e) {
            log.warn("Tracing setup failed; continuing without a turn span: {}", e.getMessage());
            turnSpan = Tracer.noop().startRoot(transcriptBuffer.getSessionId().value(), SpanType.TURN,
                    "turn:" + agent.getName(), Map.of());
            effectiveMetadata = baseMetadata;
        }

        final BudgetTracker budgetTracker = new BudgetTracker(
                executionRequest.getBudget().orElseGet(ExecutionBudget::unlimited));

        final ExecutionScope scope = new ExecutionScope(agentRuntime, executionRequest, transcriptBuffer,
                systemPromptParts, effectiveMetadata, budgetTracker, executionEnvironment);
        // Usage quota: one guard per turn, inherited by every fork the turn starts (tool context key QUOTA_GUARD).
        scope.quotaGuard = createQuotaGuard(agentRuntime, executionRequest);
        // TRACE-01: the turn span is the active parent until the ReAct loop swaps in per-iteration spans.
        scope.activeSpan = turnSpan;
        recordDeliveredSubagentTask(turnSpan, executionRequest.getExecutionAttributes());

        // H1: streaming callers deliver events to THIS execution only. Register their listener on the scope's own
        // sink (before any event is emitted) so concurrent sessions of the same agent cannot observe each
        // other's events. Global addEventListener() observers keep receiving all events via the shared emitter.
        if (perExecutionListener != null) {
            scope.eventSink.addListener(perExecutionListener);
        }

        // Per-turn event dispatcher: fans every AgentExecutionEvent out to the shared emitter (global observers) and
        // this turn's own sink. Built after the sink is wired and before the first event is emitted.
        scope.eventDispatcher = new AgentEventDispatcher(eventEmitter, scope.agentRuntime.getId(), scope.startTime,
                scope.eventSink);

        // Captured so the finally below can tell whether the turn already reported a cancellation as its
        // CompletionReason. Stays null when the turn exits by throwing.
        OrcaAgentExecutionResult turnResult = null;
        try {
            // Attach the per-model cost summary once here — the single choke point every terminal flow funnels
            // through — so no other completion path needs to thread it. Empty (a no-op wither) when no cost estimator
            // was wired or the command flow ran (no LLM calls).
            final OrcaAgentExecutionResult result = runTurn(scope, userMessage.getContent())
                    .withCostSummary(scope.costSummary);
            recordTurnOutcome(turnSpan, result, payloadPolicy);
            turnResult = result;
            return result;
        } catch (RuntimeException e) {
            turnSpan.error(e);
            throw e;
        } finally {
            recordUnreadSubagentTasks(turnSpan, scope.receivedTaskIdsAwaitingRead);
            turnSpan.close();
            // Interrupt-flag hygiene: consume any interrupt still live at turn end BEFORE saveSilently — an
            // interrupt-sensitive SessionRecordStore would otherwise abort the persist of the very turn we just
            // finished. Any path that does not cross a checkpoint after the flag was set arrives here with it live:
            // the command flow (which has no checkpoints at all), an interrupt landing after the loop's final tail
            // check, and exits that bypass the checkpoints entirely (an LlmClient that restores the flag and then
            // throws is the reachable example today).
            consumeLingeringInterrupt(scope, "turn end");
            // Before the save, so what is persisted already says whether this session has a turn to retry or resume.
            closeTurnMarks(scope, transcriptBuffer, turnResult);
            transcriptManager.saveSilently(transcriptBuffer);
            feedMemoryThenRearmInterrupt(scope, turnResult);
        }
    }

    /**
     * Runs the turn under its own {@link InterruptCoordinator}: the OnStart hooks, then the command flow or the ReAct
     * loop.
     *
     * <p>
     * One coordinator per turn, created before the OnStart hooks so their commands have a signal to be tied to
     * (EE-80). AutoCloseable drops pending registrars on any exit path (normal return, budget stop, interrupt, thrown
     * exception) — and it is closed when this method returns, so the coordinator is already closed when
     * {@code execute()} persists the turn and feeds it to memory, as it was when the loop owned it.
     *
     * <p>
     * A slash-command turn is done with it sooner: nothing the command flow runs reads the turn's signal, so the
     * coordinator is closed before the command starts rather than after it. An interrupt during the command is then
     * the coordinator's own logged no-op instead of a trip nobody reads, and whoever holds the published coordinator
     * can see that from {@link InterruptCoordinator#isClosed()} — a command is not interruptible (EE-93).
     *
     * @param scope
     *            The execution scope
     * @param userMessage
     *            The user message text that triggered the execution
     * @return The turn's result, without its cost summary (never null)
     * @throws ExecutionBlockedByHookException
     *             if any OnStart hook blocks the execution
     */
    private OrcaAgentExecutionResult runTurn(ExecutionScope scope, String userMessage) {
        try (InterruptCoordinator coordinator = Objects.requireNonNull(interruptCoordinatorFactory.get(),
                "interruptCoordinatorFactory must not return null")) {
            scope.coordinator = coordinator;
            // Publish the fresh coordinator to the request's observer exactly once so session/queue-level
            // callers (DefaultLiveSession, REPL SIGINT handler, priority-queue preemption) can trip the turn. The
            // observer is a no-op by default, preserving behaviour for requests that do not opt in. Published here
            // rather than at loop entry: an interrupt that arrives while an OnStart hook runs has to reach the turn.
            scope.executionRequest.getInterruptObserver().accept(coordinator);

            // Execute OnStart hooks and check for blocks
            if (!checkOnStartHooks(scope, userMessage)) {
                // Returned, not thrown, so it takes the same road out as any other interrupted turn: execute()'s
                // finally sees CompletionReason.INTERRUPTED and keeps the turn's retry mark.
                return handleInterrupted(scope, 0, TokenUsage.empty());
            }
            // Check if the user input is a command (starts with /)
            if (commandExecutionManager.isCommand(scope.executionRequest)) {
                // The command flow reads nothing of the turn's coordinator (its OnStop is handed no signal and
                // executeCommand mints its own), so the turn is done with it here. The try-with-resources close
                // below is then a no-op.
                coordinator.close();
                return executeCommandFlow(scope, scope.executionRequest);
            }
            return executeReActLoop(scope);
        }
    }

    /**
     * Interrupt-flag hygiene: consumes a thread interrupt that is still live at a turn-finalisation point and
     * latches the fact on the scope.
     *
     * <p>
     * Two finalisation points call this. {@link #invokeOnStop} runs first, on every terminal path: its hooks execute
     * under {@code DefaultHookExecutor}'s {@code Future#get(timeout)}, whose fail-open policy maps the
     * {@link InterruptedException} a live flag triggers into a successful {@code HookResult} — an OnStop hook would
     * silently never run. {@code execute()}'s finally runs last, guarding {@code saveSilently} and deciding whether
     * the caller's interrupt has to be handed back on the way out.
     *
     * @param scope
     *            the execution scope whose {@code interruptConsumed} latch is set when a live flag is found
     * @param where
     *            short label naming the finalisation point, for the diagnostic log
     * @return {@code true} if a live interrupt was found and cleared
     */
    private static boolean consumeLingeringInterrupt(ExecutionScope scope, String where) {
        if (!Thread.interrupted()) {
            return false;
        }
        scope.interruptConsumed = true;
        log.debug("Cleared a lingering thread interrupt at {} for session {}", where,
                scope.transcriptBuffer.getSessionId().value());
        return true;
    }

    /**
     * Feeds the memory seam and then hands the caller's interrupt back, in that order and whatever the feed does.
     *
     * <p>
     * The order is {@link #feedExecutionMemory}'s contract: the feed must see a swept thread. The {@code finally} is
     * what keeps that ordering from costing anything. The feed's own guard catches {@link RuntimeException}, so an
     * {@link Error} out of a sink — a {@link LinkageError} from an optional backend jar, an {@link AssertionError}
     * from a sink written with {@code assert} — would otherwise escape {@code execute()}'s finally without ever
     * reaching the re-arm, and a cancellation the caller was owed would be lost to a failure that has nothing to do
     * with it. Widening the feed's catch to {@code Error} was the alternative and is worse: it would swallow the ones
     * that must propagate.
     *
     * @param scope
     *            the execution being finalised
     * @param turnResult
     *            the turn's result, or {@code null} when it exited by throwing
     */
    private void feedMemoryThenRearmInterrupt(ExecutionScope scope, OrcaAgentExecutionResult turnResult) {
        try {
            feedExecutionMemory(scope);
        } finally {
            // The flag is only SWALLOWED when the turn already reported the cancellation as
            // CompletionReason.INTERRUPTED — the result carries that news, so a poisoned thread would add nothing
            // and an embedder driving turns from a reused worker would just see its next blocking call fail. On
            // every other outcome the caller asked this thread to stop and nothing else recorded the request, so
            // eating it would silently break their cancellation protocol: re-arm it.
            if (scope.interruptConsumed && !finalisedAsInterrupted(turnResult)) {
                log.debug("Re-arming the caller's interrupt: turn {} finalised as {}, not INTERRUPTED",
                        scope.transcriptBuffer.getSessionId().value(),
                        turnResult == null ? "an exception" : turnResult.getCompletionReason());
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Offers this execution's own messages to the memory write seam, if one is wired.
     *
     * <p>
     * Called from {@code execute()}'s finally, after the transcript has been persisted: memory is an enrichment and
     * must not be able to delay or disturb the save of the turn it describes.
     *
     * <p>
     * An interrupted or failed execution feeds too, and that is deliberate — what was said still happened, and a
     * backend that only ever saw the executions that finished cleanly would hold a version of the conversation nobody
     * had.
     *
     * <p>
     * <b>That promise is what fixes where the call sits.</b> It runs in the same window the persist runs in — after
     * the sweep, before the caller's interrupt is re-armed. A sink is contracted to be quick and to swallow its own
     * failures; it is not contracted to be uninterruptible, and the remote backends this seam exists for reach a
     * network. Called after the re-arm, an interruptible call inside such a sink would throw on entry for precisely
     * the interrupted turns this method promises to feed — and a sink that caught the {@link InterruptedException}
     * without restoring the flag would erase a cancellation the caller was owed.
     *
     * <p>
     * "The same window as the persist" is the exact claim, and it is weaker than "on a swept thread": the persist
     * sits between the sweep and this call, and a {@code SessionRecordStore} that catches an
     * {@link InterruptedException} and restores the flag would re-arm it before the sink is reached. That hole is the
     * persist's, not this seam's — it is the reason the sweep is where it is — and nothing else in the gap can set
     * the flag.
     *
     * <p>
     * The delta comes from the mark set at the top of {@code execute()}: the conversation entries added since, without
     * what the runtime injected. On a version-2 log compaction leaves the log alone, so a compacted execution is fed
     * as it was said; only in the version-1 write mode is it empty when the history was rewritten underneath the
     * execution — see {@link TranscriptBuffer#messagesSinceIngestMark()} for why that execution is skipped rather than
     * re-sent. The sink is contracted to swallow its own failures; the catch here is for a sink that is wrong about
     * that, because nothing in memory is worth throwing out of a finally block that has already saved the transcript.
     */
    private void feedExecutionMemory(ExecutionScope scope) {
        if (executionMemorySink == null) {
            return;
        }
        try {
            final List<Message> added = scope.transcriptBuffer.messagesSinceIngestMark();
            if (added.isEmpty()) {
                return;
            }
            executionMemorySink
                    .afterExecution(ExecutionMemoryUpdate.builder().sessionId(scope.transcriptBuffer.getSessionId())
                            .principal(scope.executionRequest.getPrincipal().orElse(null)).messages(added).build());
        } catch (RuntimeException e) {
            log.warn("Memory sink threw at execution end; the execution is unaffected: {}", e.getMessage());
        }
    }

    /**
     * What a turn does with the session before it marks its own start (turn-resume design §6.3, §4.2).
     *
     * <p>
     * A resume turn carries the open turn it was checked against. Checked first, inside the session's turn
     * serialization and before this turn changes anything: if another turn started — or the interrupted one was rewound
     * — since the resumer looked, there is nothing to continue and the turn ends untouched.
     *
     * <p>
     * Then the previous turn's trail, so what is added belongs before this turn's rewind point: a call the process
     * died running, recorded but never committed, and a call committed without its result. Every turn, not only a
     * resume: a history ending in an unanswered tool_use is refused by the providers whichever turn sends it next.
     *
     * @return the result to end a stale resume with, or {@code null} to run the turn
     */
    private static OrcaAgentExecutionResult prepareTurnStart(OrcaAgentExecutionRequest executionRequest,
            TranscriptBuffer transcriptBuffer) {
        final OrcaAgentExecutionResult staleResume = refuseStaleResume(executionRequest, transcriptBuffer);
        if (staleResume == null) {
            healUnansweredToolUses(transcriptBuffer);
        }
        return staleResume;
    }

    /**
     * Leaves the turn's rewind point and open turn as its outcome says (turn-resume design §3.1). A turn that was
     * stopped leaves its marks in place, so the partial trail can be taken back out and the turn run again — or
     * continued; any other outcome drops them. Called before the save rather than after: a process that dies between
     * the two would otherwise leave a completed turn looking interrupted.
     *
     * <ul>
     * <li>A shutdown tripped and the turn did not finish on its own: kept, with the reason. A shutdown rarely lands
     * between iterations — it aborts the LLM call or tool in flight, and the turn then ends as an ERROR result rather
     * than INTERRUPTED. The failure is the shutdown's; dropping the marks would lose the resume it is the reason for.
     * <li>Interrupted otherwise: kept, with the reason a resumer reads — a turn a person cut is not continued.
     * <li>Any other outcome: dropped.
     * </ul>
     * INTERRUPTED with no reason to read (no coordinator was ever published) keeps the rewind point as before and
     * leaves the open turn without a reason, which no resumer continues without a shutdown entry.
     */
    private static void closeTurnMarks(ExecutionScope scope, TranscriptBuffer transcriptBuffer,
            OrcaAgentExecutionResult turnResult) {
        final InterruptReason tripReason = scope.coordinator == null
                ? null
                : scope.coordinator.getSignal().getReason().orElse(null);
        if (tripReason == InterruptReason.SYSTEM_SHUTDOWN && !finishedOnItsOwn(turnResult)) {
            transcriptBuffer.markInterrupted(tripReason);
        } else if (finalisedAsInterrupted(turnResult) && tripReason != null) {
            transcriptBuffer.markInterrupted(tripReason);
        } else if (!finalisedAsInterrupted(turnResult)) {
            transcriptBuffer.endTurn();
        }
    }

    /**
     * Ends a resume turn at once when the session's open turn is no longer the one the resumer checked (turn-resume
     * design §6.3): nothing is added, no model is called, and neither the rewind point nor the open turn changes.
     *
     * @return the result to return, or {@code null} when the turn is not a resume or its premise still holds
     */
    static OrcaAgentExecutionResult refuseStaleResume(OrcaAgentExecutionRequest executionRequest,
            TranscriptBuffer transcriptBuffer) {
        final Object expected = executionRequest.getExecutionAttributes().get(TurnResumeAttributes.EXPECT);
        if (expected == null) {
            return null;
        }
        final String current = transcriptBuffer.getOpenTurn().map(SessionOpenTurn::getTurnToken).orElse(null);
        if (expected.toString().equals(current)) {
            return null;
        }
        log.info("Resume of session {} skipped: its open turn is no longer the interrupted one the resumer checked",
                transcriptBuffer.getSessionId());
        final Instant now = Instant.now();
        return OrcaAgentExecutionResult.failure(
                "Resume skipped: the interrupted turn is no longer the session's open turn",
                transcriptBuffer.toSnapshot(), buildExecutionMetadata(0, TokenUsage.empty(), now), List.of(),
                CompletionReason.ABORTED);
    }

    /**
     * Gives the previous turn's unanswered tool calls a result (turn-resume design §4.2): the calls the open turn
     * recorded as running and the history does not hold — the process died before the iteration was committed — and
     * the calls of a final assistant message no result follows. Calls the history already holds are skipped, so a
     * checkpoint that caught both the committed iteration and its record does not restore it twice.
     */
    static void healUnansweredToolUses(TranscriptBuffer transcriptBuffer) {
        final List<Message> history = transcriptBuffer.getMessages();
        final Set<String> issued = new HashSet<>();
        for (Message message : history) {
            for (ToolUse toolUse : message.getToolUses()) {
                issued.add(toolUse.getId());
            }
        }
        final List<ToolUse> lost = new ArrayList<>();
        for (ToolUse toolUse : transcriptBuffer.getOpenTurn().map(SessionOpenTurn::getInFlightToolUses)
                .orElse(List.of())) {
            if (!issued.contains(toolUse.getId())) {
                lost.add(toolUse);
            }
        }
        if (!lost.isEmpty()) {
            transcriptBuffer.addMessage(Message.assistant("", lost));
            transcriptBuffer.addMessage(Message.toolUseResults(unknownOutcomes(lost)));
            log.info("Restored {} tool call(s) of session {} that were running when the process stopped", lost.size(),
                    transcriptBuffer.getSessionId());
            return;
        }
        if (!history.isEmpty()) {
            final Message last = history.get(history.size() - 1);
            if (last.getRole() == Role.ASSISTANT && last.hasToolUses()) {
                transcriptBuffer.addMessage(Message.toolUseResults(unknownOutcomes(last.getToolUses())));
                log.info("Answered {} tool call(s) of session {} left without a result when the process stopped",
                        last.getToolUses().size(), transcriptBuffer.getSessionId());
            }
        }
    }

    private static List<ToolUseResult> unknownOutcomes(List<ToolUse> toolUses) {
        final List<ToolUseResult> results = new ArrayList<>(toolUses.size());
        for (ToolUse toolUse : toolUses) {
            results.add(ToolUseResult.error(toolUse.getId(), UNKNOWN_OUTCOME_MESSAGE));
        }
        return results;
    }

    /**
     * Marks the results of calls a server shutdown interrupted while they ran (turn-resume design §4.3). A call that
     * never started already says so and a call that succeeded is left alone; an error produced once the shutdown
     * tripped is most likely the tool's report of being interrupted, which reads as a definite failure to a model that
     * would then start the operation again.
     */
    static List<ToolUseResult> markShutdownInterrupted(InterruptCoordinator coordinator, List<ToolUseResult> results) {
        if (coordinator == null
                || coordinator.getSignal().getReason().orElse(null) != InterruptReason.SYSTEM_SHUTDOWN) {
            return results;
        }
        final List<ToolUseResult> marked = new ArrayList<>(results.size());
        for (ToolUseResult result : results) {
            // Only errors: a call that succeeded finished what it started, whether the shutdown came before or after.
            // An error after a trip is most likely the tool's report of being interrupted; a call that failed on its
            // own just before reads as uncertain, the safe direction.
            marked.add(!result.isError() || INTERRUPTED_TOOL_SKIP_MESSAGE.equals(result.getContent())
                    ? result
                    : result.withContent(SHUTDOWN_INTERRUPTED_PREFIX + result.getContent()));
        }
        return marked;
    }

    /**
     * Whether a turn reached an end of its own — an answer, or a limit it ran into — so that a shutdown tripping at the
     * same moment did not cut it.
     */
    private static boolean finishedOnItsOwn(OrcaAgentExecutionResult result) {
        if (result == null) {
            return false;
        }
        return result.isSuccess() || switch (result.getCompletionReason()) {
            case TRUNCATED, MAX_ITERATIONS, MAX_ITERATIONS_GRACE, TOKEN_BUDGET_EXCEEDED, COST_BUDGET_EXCEEDED,
                    WALL_CLOCK_EXCEEDED, TOOL_CALL_BUDGET_EXCEEDED, QUOTA_EXCEEDED, BLOCKED, SUSPENDED ->
                true;
            default -> false;
        };
    }

    /**
     * The options a turn records for its retry and its resume, without the resume premise it was checked against
     * (turn-resume design §6.3). The premise names the open turn this turn replaces; kept, a retry of this turn would
     * carry it again and be refused against an open turn the rewind itself removed.
     */
    private static SubmitOptions withoutResumePremise(SubmitOptions options) {
        if (!options.getExecutionAttributes().containsKey(TurnResumeAttributes.EXPECT)) {
            return options;
        }
        final Map<String, Object> attributes = new LinkedHashMap<>(options.getExecutionAttributes());
        attributes.remove(TurnResumeAttributes.EXPECT);
        return SubmitOptions.builder().principal(options.getPrincipal().orElse(null))
                .systemPromptVariables(options.getSystemPromptVariables()).executionAttributes(attributes)
                .llmCallMetadata(options.getLlmCallMetadata().orElse(null)).build();
    }

    /**
     * Whether the turn finished by reporting the cancellation itself. Only then is swallowing a consumed
     * interrupt lossless — the {@link CompletionReason#INTERRUPTED} on the result already carries the news.
     *
     * @param result
     *            the turn's result, or {@code null} when the turn exited by throwing
     * @return {@code true} if the result reports {@link CompletionReason#INTERRUPTED}
     */
    private static boolean finalisedAsInterrupted(OrcaAgentExecutionResult result) {
        return result != null && result.getCompletionReason() == CompletionReason.INTERRUPTED;
    }

    /**
     * TRACE-01: records the turn span's outcome (success, iterations, completion reason, final-answer size). Only a
     * genuine error message flips the span to ERROR; interrupted/budget stops are reflected via the outputs.
     *
     * <p>
     * TRACE-02: the (truncated) final answer itself is attached only when {@code policy} captures content — the rule
     * the SUBAGENT span's {@code finalAnswer} follows — so a summary-only deployment keeps answers out of the trace
     * store. {@code finalAnswerChars} stays the untruncated length, which is what tells a cut answer from a short one.
     * The policy is the snapshot the turn inputs were built against, so one turn span follows one policy.
     */
    private static void recordTurnOutcome(Tracer.Span turnSpan, OrcaAgentExecutionResult result,
            TracePayloadPolicy policy) {
        final String finalAnswer = result.getFinalAnswer();
        final Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("success", result.isSuccess());
        outputs.put("iterations", result.getIterationCount());
        outputs.put("completionReason", String.valueOf(result.getCompletionReason()));
        outputs.put("finalAnswerChars", finalAnswer == null ? 0 : finalAnswer.length());
        if (policy.capturesContent() && finalAnswer != null) {
            outputs.put("finalAnswer", policy.truncate(finalAnswer));
        }
        turnSpan.setOutputs(outputs);
        if (!result.isSuccess() && result.getErrorMessage() != null) {
            turnSpan.error(result.getErrorMessage());
        }
    }

    /**
     * Builds the TURN span inputs (TRACE-02). The system prompt is assembled once per turn (outside the ReAct loop), so
     * the turn span is its natural capture point — recording it here keeps each iteration's LLM span lean rather than
     * repeating the near-identical prompt on every call. {@code systemPromptChars} is always recorded as a summary; the
     * full prompt text is attached (truncated to the policy cap) only when {@code policy} captures content. The policy
     * is passed in (rather than read from the field) so the caller can snapshot the volatile once, mirroring
     * {@link ToolCallTracing#recordOutcome}. Secret masking is applied separately by the tracer's {@code SpanRedactor}
     * at storage time.
     *
     * @param userMessage
     *            the rendered user message content for this turn
     * @param systemPrompt
     *            the rendered system prompt string for this turn
     * @param policy
     *            the payload capture policy snapshot governing full-text capture
     * @return a mutable inputs map for the turn span (never null)
     */
    private static Map<String, Object> turnInputs(String userMessage, String systemPrompt, TracePayloadPolicy policy) {
        final Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("userMessage", userMessage);
        inputs.put("systemPromptChars", systemPrompt == null ? 0 : systemPrompt.length());
        if (policy.capturesContent() && systemPrompt != null) {
            inputs.put("systemPrompt", policy.truncate(systemPrompt));
        }
        return inputs;
    }

    /**
     * Assembles the runtime context blocks for this turn via the wired {@link ContextAssembler}.
     *
     * <p>
     * Returns an empty list under the {@link ContextAssembler#NOOP default} assembler, so nothing changes unless an
     * assembler is wired. The call is snapshotted once (the field is {@code volatile}) and guarded defensively: the
     * assembler's contract already forbids throwing, but a misbehaving custom assembler must never break the turn.
     *
     * @param agent
     *            the invoking agent (must not be null)
     * @param executionEnvironment
     *            the execution's environment, which the providers read the filesystem and descriptor from
     * @return the assembled blocks in injection order; never null, empty when nothing applies
     */
    private List<ContextBlock> assembleContext(Agent agent, ExecutionEnvironment executionEnvironment) {
        final ContextAssembler assembler = contextAssembler;
        if (assembler == ContextAssembler.NOOP) {
            return List.of();
        }
        try {
            final ContextAssemblyRequest request = ContextAssemblyRequest.builder()
                    .executionEnvironment(executionEnvironment).agentName(agent.getName()).iteration(0).build();
            final List<ContextBlock> blocks = assembler.assemble(request);
            return blocks == null ? List.of() : blocks;
        } catch (RuntimeException e) {
            log.warn("ContextAssembler failed; proceeding without assembled context: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * Injects the assembled {@link ContextBlockKind#USER_PREPEND USER_PREPEND} and
     * {@link ContextBlockKind#ATTACHMENT ATTACHMENT} blocks as a single synthetic user-role {@code <system-reminder>}
     * message.
     *
     * <p>
     * No-op when no such blocks were assembled. {@link ContextBlockKind#SYSTEM SYSTEM} blocks are handled separately by
     * {@link #buildSystemPromptParts}. Wrapping is delegated to {@link SystemReminderFormatter}; the whole step is
     * guarded so a malformed block (e.g. a body containing a nested reminder marker) is logged and skipped rather than
     * breaking the turn.
     *
     * @param transcriptBuffer
     *            the memory to append the synthetic block to (must not be null)
     * @param assembledContext
     *            the blocks assembled for this turn (must not be null)
     */
    private void injectAssembledUserContext(TranscriptBuffer transcriptBuffer, List<ContextBlock> assembledContext) {
        if (assembledContext.isEmpty()) {
            return;
        }
        final Map<String, String> entries = new LinkedHashMap<>();
        for (ContextBlock block : assembledContext) {
            if (block.getKind() == ContextBlockKind.USER_PREPEND || block.getKind() == ContextBlockKind.ATTACHMENT) {
                entries.put(block.getKey(), block.getBody());
            }
        }
        if (entries.isEmpty()) {
            return;
        }
        try {
            final String body = SystemReminderFormatter.wrapMany(entries);
            transcriptBuffer.addMessage(Message.user(body), LogOrigin.SYNTHETIC);
            log.debug("Injected {} assembled user-context block(s) as a synthetic reminder message", entries.size());
        } catch (RuntimeException e) {
            log.warn("Failed to inject assembled user-context blocks; skipping: {}", e.getMessage());
        }
    }

    /**
     * Executes OnStart hooks, throws if any hook blocks the execution, and otherwise feeds any advisory hook feedback
     * back into the conversation.
     *
     * <p>
     * An interrupt that is already there when the turn gets here — one {@code DefaultLiveSession} kept while the turn
     * was being set up and delivered as the coordinator was published (EE-93) — ends the turn before the chain is
     * dispatched. No {@code onStart} hook of any kind runs for it: stopping at the first shell guard would let every
     * programmatic, {@code http} and {@code mcp} hook ahead of that guard run in full, up to its own timeout, for a
     * turn the user had already stopped.
     *
     * <p>
     * An interrupt that landed while the chain ran is read first, before the blocks. The user stopped the turn; no
     * guard refused the input — and a shell guard answers a cancelled command with a block, so reading the blocks
     * first would report the interrupt as a veto, and only when the hook that happened to be running was a shell one.
     * A fork reads in the same order ({@code DefaultSubagentExecutor#startFork}), so the same interrupt ends a fork
     * {@code INTERRUPTED} too.
     *
     * <p>
     * Only the signal is read. A cancellation that arrives purely as {@link Thread#interrupt()} on the turn's thread
     * does not trip it; the hook executor answers that interrupt with a block, and the turn still ends as
     * {@link ExecutionBlockedByHookException} (EE-96).
     *
     * <p>
     * The feedback message is appended after the real user message (already in memory at this point) so the model
     * reads the note as context for the turn it is about to take, and is wrapped in a {@code <system-reminder>} block
     * so it is not mistaken for genuine user intent. The feedback handling mirrors
     * {@code DefaultSubagentExecutor#checkOnStartHooks}; without this the main agent silently dropped feedback that
     * subagents surfaced.
     *
     * @param scope
     *            The execution scope
     * @param userMessage
     *            The user message text that triggered the execution
     * @return {@code true} if the turn may proceed, {@code false} if it was interrupted during the chain and must end
     *         as {@link CompletionReason#INTERRUPTED}
     * @throws ExecutionBlockedByHookException
     *             if any OnStart hook blocks the execution
     */
    private boolean checkOnStartHooks(ExecutionScope scope, String userMessage) {
        if (scope.coordinator.getSignal().isCancelled()) {
            log.debug("Turn interrupted before OnStart; its OnStart hooks are not run");
            return false;
        }
        final List<HookResult> onStartResults = invokeOnStart(scope, userMessage);
        if (scope.coordinator.getSignal().isCancelled()) {
            if (hookExecutionManager.hasBlockedResult(onStartResults)) {
                log.debug("Turn interrupted during OnStart; not reporting the hook block(s): {}",
                        hookExecutionManager.collectBlockedReasons(onStartResults));
            }
            return false;
        }
        if (hookExecutionManager.hasBlockedResult(onStartResults)) {
            final List<String> blockReasons = hookExecutionManager.collectBlockedReasons(onStartResults);
            throw new ExecutionBlockedByHookException(InvokerType.MAIN_AGENT, scope.getAgent().getName(), "OnStart",
                    blockReasons);
        }
        HookFeedback.toReminderBlock(HookFeedback.collectAdvisory(onStartResults))
                .ifPresent(block -> scope.transcriptBuffer.addMessage(Message.user(block), LogOrigin.SYNTHETIC));
        return true;
    }

    /**
     * Executes the complete command flow including execution, result handling, and hooks.
     *
     * @param scope
     *            The execution scope
     * @param executionRequest
     *            The agent execution request containing the command
     * @return The execution result (never null)
     */
    private OrcaAgentExecutionResult executeCommandFlow(ExecutionScope scope,
            OrcaAgentExecutionRequest executionRequest) {
        final String userMessage = executionRequest.getUserInput().asText();
        log.info("Executing command: {}", userMessage);

        final CommandExecutionResult commandExecutionResult = executeCommand(scope, executionRequest,
                scope.transcriptBuffer);

        // Extract metadata from command result if available
        final ExecutionMetadata metadata = commandExecutionResult.getMetadata()
                .orElseGet(() -> buildExecutionMetadata(0, TokenUsage.empty(), scope.startTime));

        // Attach any artifacts produced during command execution to the assistant message. The reply is the command's,
        // not the model's, so it goes into the log as a runtime injection.
        final List<FileArtifact> commandArtifacts = scope.artifactCollector.getArtifacts();
        if (commandArtifacts.isEmpty()) {
            scope.transcriptBuffer.addMessage(Message.assistant(commandExecutionResult.getResponse()),
                    LogOrigin.SYNTHETIC);
        } else {
            final List<MessageArtifact> messageArtifacts = commandArtifacts.stream()
                    .map(FileArtifact::toMessageArtifact).toList();
            scope.transcriptBuffer.addMessage(
                    Message.assistant(commandExecutionResult.getResponse(), List.of(), messageArtifacts),
                    LogOrigin.SYNTHETIC);
        }

        // No signal: nothing the command flow runs reads the turn's, so the honest answer for this OnStop is "none
        // can trip" rather than a signal that is live but inert.
        invokeOnStop(scope, null, commandExecutionResult.isSuccess(), commandExecutionResult.getResponse(), metadata);

        // Return command execution result as failure or success based on command result. A command whose final answer
        // was cut at max_tokens — a slash skill, inline or fork-mode — ends the turn as the agent's own cut answer
        // does: a success carrying the flagged partial text, with TRUNCATED as its reason (createTruncatedResult).
        if (commandExecutionResult.isSuccess()) {
            return OrcaAgentExecutionResult.success(commandExecutionResult.getResponse(),
                    scope.transcriptBuffer.toSnapshot(), metadata, scope.artifactCollector.getArtifacts(),
                    commandExecutionResult.isTruncated() ? CompletionReason.TRUNCATED : CompletionReason.COMPLETED)
                    .withCompactionEvents(scope.compactionEvents);
        } else {
            return OrcaAgentExecutionResult.failure(commandExecutionResult.getResponse(),
                    scope.transcriptBuffer.toSnapshot(), metadata, scope.artifactCollector.getArtifacts())
                    .withCompactionEvents(scope.compactionEvents);
        }
    }

    /**
     * Executes the ReAct loop until completion or max iterations.
     *
     * @param scope
     *            The execution scope
     * @return The execution result (never null)
     */
    // The ReAct loop is one cohesive control flow: a single interrupt-coordinator scope wrapping the
    // reason -> act iteration with interleaved cancellation, budget/compaction, streaming-overlap and suspend/resume
    // handling. Splitting it into helpers would fragment that shared state and control flow across the framework's
    // most critical path for no real gain, so the method-length limit is suppressed here rather than force-extracted.
    @SuppressWarnings("checkstyle:MethodLength")
    private OrcaAgentExecutionResult executeReActLoop(ExecutionScope scope) {
        // Create per-session registry (enables ToolSearch activation isolation)
        final ToolRegistry sessionRegistry = createSessionRegistry(scope.agentRuntime.getToolRegistry());

        // The turn's coordinator, created and published by runTurn before the OnStart hooks. runTurn closes it.
        final InterruptCoordinator coordinator = scope.coordinator;
        final CancellationSignal cancellationSignal = coordinator.getSignal();
        // LLM-CANCEL: one adapter per turn bridges the turn signal to the active LLM HTTP call so a trip can
        // actively abort the in-flight stream (not just wait for the next iteration boundary). Created once — it
        // registers a single signal listener for the whole turn (see SignalBackedLlmCancellation).
        final SignalBackedLlmCancellation llmCancellation = new SignalBackedLlmCancellation(cancellationSignal);

        // Live-metrics seam: publish the per-turn BudgetTracker so session-level callers
        // (DefaultLiveSession.status()) can read live iteration / token / elapsed counters. No-op by default,
        // so requests that do not opt in are unaffected. Published once, here at loop entry — it is what marks
        // the turn as running, which a turn still in its OnStart hooks or a slash-command turn is not.
        scope.executionRequest.getBudgetObserver().accept(scope.budgetTracker);

        // The turn's single entrance to the tool gates, bound into the turn's context (tool-call-dispatcher design §4).
        final ToolCallDispatcher toolCallDispatcher = gatedDispatcher(scope.agentRuntime,
                scope.getExecutionAttributes(), sessionRegistry, coordinator);
        final ToolContext toolContext = createToolContext(scope, sessionRegistry, cancellationSignal,
                messageQueueManager, event -> scope.eventDispatcher.dispatch(event),
                transcriptManager.getLogReader().orElse(null), toolCallDispatcher, skillPreflightScanner != null);
        // Applies the turn's inline-skill ceiling at each iteration boundary: the turn's dispatcher until a
        // model-invoked inline skill narrows it, then that dispatcher narrowed to the skill (TC-26).
        final InlineSkillNarrowing inlineSkillNarrowing = new InlineSkillNarrowing(toolCallDispatcher,
                scope.agentRuntime.getToolRegistry());
        // Entries addressed to this session that arrived while it was idle are read by the first LLM call, not left for
        // the first tool-using iteration's tail (see injectSessionQueuedMessages).
        injectSessionQueuedMessages(scope);

        TokenUsage accumulatedTokens = TokenUsage.empty();
        // Model name for cost attribution — constant for the whole execution, resolved once. Empty (null) when
        // the agent left the model name defaulted; the estimator/summary bucket such calls under "unknown".
        final String costModelName = scope.getAgent().getMetadata().getModel().getName().orElse(null);
        // Cost tracking is opt-in. When the default NOOP estimator is in place nothing is recorded, so the
        // exposed CostSummary stays empty. Resolved once so a mid-loop field swap cannot toggle behaviour per turn.
        final boolean costTrackingEnabled = costEstimator != CostEstimator.NOOP;
        int iterationCount = 0;
        // Consecutive stalled-iteration streak (reset on any iteration that made progress). Tripping
        // MAX_CONSECUTIVE_STALLED_ITERATIONS aborts the loop before the next LLM call — the death-spiral guard.
        final StalledIterationGuard stalledIterationGuard = new StalledIterationGuard();
        // Number of queued user inputs drained at the PREVIOUS iteration's tail. Read at the top of the next
        // iteration to tag its LoopTransition as QUEUED_INPUT (observation-only; never drives control flow).
        int injectedLastTail = 0;
        final int maxIterations = scope.getAgent().getMetadata().getMaxIterations();
        // The agent's own allow-list, reduced to a name-admission predicate once per execution: the list is fixed
        // for the execution, while the registry it filters is re-read every iteration for newly activated
        // deferred tools. An agent that declares nothing admits everything, which is what it did before the
        // declaration existed.
        final Predicate<Tool> agentAdmits = AllowedTools.admissionFilter(scope.getAgent().getAllowedTools());

        // CONV-COMPACT-01: resolve the context engine once per ReAct loop. It is the one place the LLM view is
        // shrunk — the compaction gate below and the prompt-too-long recovery in invokeGateway both go through it.
        // A runtime configured with no guard and no recovery strategy yields an engine that does neither.
        final ContextEngine contextEngine = scope.agentRuntime.getContextEngine();

        try {
            while (iterationCount < maxIterations) {
                // Honour a trip that landed before this iteration starts (e.g. between tool-result commit
                // and the next sendMessage call, or before the very first LLM call). No new LLM traffic or tool
                // invocation is issued once the signal is raised.
                if (isInterrupted(coordinator)) {
                    return handleInterrupted(scope, iterationCount, accumulatedTokens);
                }

                // Consult the budget tracker BEFORE starting a new iteration so exhausted budgets do not incur
                // another LLM call. The agent-metadata maxIterations bound in the while-condition remains in place;
                // when hit, the loop finalises via handleMaxIterations — a normal
                // CompletionReason.MAX_ITERATIONS return, no longer a thrown MaxIterationsExceededException.
                final BudgetDecision decision = scope.budgetTracker.check();
                if (decision == BudgetDecision.STOP) {
                    return handleBudgetStop(scope, iterationCount, accumulatedTokens);
                }
                // Usage quota, at the same boundary: a quota a fork or another session already spent stops the turn
                // here, before the LLM call — at iteration 0 when it was spent before the turn began. A fail-closed
                // guard whose ledger failed throws, and the catch below ends the turn as ERROR.
                final Optional<QuotaViolation> quotaViolation = scope.quotaGuard.check();
                if (quotaViolation.isPresent()) {
                    return handleQuotaStop(scope, iterationCount, accumulatedTokens, quotaViolation.get());
                }
                // A soft budget hint asks us to proactively compact before spending more tokens. This iteration's
                // ContextRequest is marked budget-forced and goes through ContextEngine.prepare like any other
                // iteration; the engine lowers its effective trigger to the warning band instead of the normal
                // auto-compact band. Self-limiting: once the context has been compacted below the warning band, the
                // engine does not compact again until the context regrows.
                final boolean budgetForcedCompaction = decision == BudgetDecision.SHOULD_COMPACT;
                if (budgetForcedCompaction) {
                    log.info("Budget hint: SHOULD_COMPACT — forcing proactive compaction before iteration {}",
                            iterationCount + 1);
                }

                iterationCount++;
                scope.budgetTracker.recordIteration();
                log.debug("Starting iteration {} of {}", iterationCount, maxIterations);

                // CONV-COMPACT-01: AUTO compaction gate. The engine evaluates the conversation against per-model
                // thresholds, may compact it before the next LLM call, and returns the view that call is sent.
                // When the budget tracker requested proactive compaction, the request's budgetForced flag lowers
                // the effective trigger to the warning band.
                // Snapshot the message count BEFORE the engine runs — in place, the engine rewrites memory, so
                // this is the only point where the pre-compaction size is observable for the CompactBoundary
                // event below. An engine that reports the view's own sizes wins: with an append-only log the
                // log does not shrink, only the view does (context-engine › 호출 지점).
                final int messagesBeforeCompaction = scope.transcriptBuffer.size();
                final ContextRequest contextRequest = contextRequest(scope, budgetForcedCompaction, iterationCount);
                final ContextDecision compactionDecision = contextEngine.prepare(contextRequest);
                switch (compactionDecision.getAction()) {
                    case BLOCK :
                        // An interrupted preCompact guard blocks, the compaction is skipped, and a view over the
                        // blocking limit then answers BLOCK. That window error was caused by the interrupt, so it is
                        // the interrupt: read the signal alone — isInterrupted would also consume a thread flag.
                        if (cancellationSignal.isCancelled()) {
                            log.debug("Compaction guard blocked iteration {} after an interrupt: {}", iterationCount,
                                    compactionDecision.getReason());
                            return handleInterrupted(scope, iterationCount, accumulatedTokens);
                        }
                        log.error("Compaction guard blocked iteration {}: {}", iterationCount,
                                compactionDecision.getReason());
                        throw new ContextWindowExceededException(compactionDecision.getEstimatedTokens(),
                                compactionDecision.getBlockingLimit(), compactionDecision.getReason());
                    case COMPACT :
                        log.info("Compaction performed before iteration {}: {}", iterationCount,
                                compactionDecision.getReason());
                        compactionDecision.getCompactionMetadata().ifPresent(scope.compactionEvents::add);
                        // Publish the compaction-boundary observability event. Emitted here (not at the
                        // iteration tail) so it is ordered immediately before this iteration's IterationStarted,
                        // reflecting that the compaction happened just before the LLM call it precedes.
                        final boolean viewSized = compactionDecision.getViewSizeBefore().isPresent();
                        scope.eventDispatcher.emitCompactBoundary(iterationCount,
                                compactionDecision.getViewSizeBefore().orElse(messagesBeforeCompaction),
                                viewSized
                                        ? compactionDecision.getView().getMessages().size()
                                        : scope.transcriptBuffer.size());
                        // What the view stopped showing verbatim can leave the record now, on this thread, so a
                        // long turn's mid-turn checkpoints do not keep rewriting it (session-log §5.3). Runs after
                        // the boundary event, which may still read the buffer's size.
                        transcriptManager.seal(scope.transcriptBuffer);
                        break;
                    case WARN :
                        log.warn("Compaction guard warning at iteration {}: {}", iterationCount,
                                compactionDecision.getReason());
                        // A rolling engine that could not bring the view down says so as a FALLBACK record: it
                        // belongs with the compactions in the result, not only in the log (context-engine › 선택과 관측).
                        compactionDecision.getCompactionMetadata().filter(m -> m.getKind() == CompactionKind.FALLBACK)
                                .ifPresent(scope.compactionEvents::add);
                        break;
                    case NONE :
                    default :
                        break;
                }

                // STREAM-03: publish iteration-start boundary before issuing the LLM call.
                scope.eventDispatcher.emitIterationStarted(iterationCount);

                // TRACE-01: open an ITERATION span; this iteration's LLM and tool spans nest under it. The active
                // span is restored and the iteration span closed in the finally below (covers every exit path).
                final Tracer.Span iterationSpan = Spans.startChildSafely(tracer, scope.activeSpan.context(),
                        SpanType.ITERATION, "iteration#" + iterationCount, null);
                final Tracer.Span parentActiveSpan = scope.activeSpan;
                scope.activeSpan = iterationSpan;
                // Tag every re-entry (iteration 2+) with why the loop continued. The first iteration is the
                // loop's entry, not a re-entry, so it carries no transition. Observation-only: attached to the
                // span, never consulted for control flow.
                if (iterationCount > 1) {
                    annotateLoopTransition(iterationSpan,
                            resolveLoopTransition(iterationCount, budgetForcedCompaction, injectedLastTail));
                }
                // Iteration 1 too: the turn-start drain can deliver a completion notice its LLM call reads first.
                annotateReceivedSubagentTasks(iterationSpan, scope.receivedTaskIdsAwaitingRead);
                try {

                    // Query available tools each iteration so newly activated deferred tools are included.
                    // Two axes are withheld, and each reads its bound from the same value the refusal reads, so a
                    // filter and a refusal cannot disagree: the side-effect ceiling, and the agent's own
                    // allow-list (the same list dispatchSingleTool hands the execution manager). A tool the model
                    // could only pick to read a refusal costs it an iteration. Both read the tools' descriptors in
                    // this iteration's offer context, which is then bound into the iteration's tool context so the
                    // ceiling's refusal and the approval gate judge the very descriptors offered here
                    // (programmatic-tool-calling design decision 9).
                    // The agent's programmatic settings and the environment's static facts let ExecuteCode
                    // describe itself for this offer (programmatic-tool-calling design §5.2, §6.4).
                    // Once a model-invoked inline skill has narrowed the turn, the offer, the environment facts and
                    // the dispatcher of this iteration are all built from the ceiling read here, so what is offered
                    // and what is run cannot disagree (tool-call-dispatcher design §5.3).
                    final InlineSkillCeiling.Snapshot ceilingSnapshot = InlineSkillNarrowing.snapshotOf(toolContext,
                            scope.getAgent().getAllowedTools(), scope.getAgent().getMetadata().getProgrammatic());
                    final ToolOfferContext offerContext = CodeOfferKeys
                            .putEnvironmentFacts(
                                    ToolOfferContext.builder().registry(sessionRegistry)
                                            .admission(InlineSkillNarrowing.admission(agentAdmits, ceilingSnapshot))
                                            .ceiling(maxSideEffectLevel)
                                            .programmatic(InlineSkillNarrowing.programmatic(
                                                    scope.getAgent().getMetadata().getProgrammatic(), ceilingSnapshot))
                                            .programmaticCeilingReason(InlineSkillNarrowing
                                                    .programmaticCeilingReason(null, ceilingSnapshot))
                                            .agentName(scope.getAgent().getName()),
                                    toolContext, InlineSkillNarrowing.factsAllowList(scope.getAgent().getAllowedTools(),
                                            ceilingSnapshot))
                            .build();
                    final List<ToolDescriptor> offered = offerContext.offer();
                    final List<ToolDefinition> availableTools = offered.stream().map(ToolDescriptor::getDefinition)
                            .toList();
                    // Why ExecuteCode was left out, for an agent that opens tools to code (programmatic-tool-calling
                    // design §11.4).
                    CodeSpanAttributes.annotateIteration(iterationSpan, offerContext);
                    // Whether ExecuteCode's language changed since the programs the model can still see
                    // (programmatic-tool-calling design §11.3),
                    // read from the conversation this iteration sends; delivered on its first tool result.
                    final Optional<String> languageNotice = languageNotice(scope, compactionDecision.getView(),
                            offered);
                    final ToolContext iterationToolContext = ToolContext.builder()
                            .putAll(InlineSkillNarrowing
                                    .withDispatcher(toolContext, inlineSkillNarrowing.dispatcherFor(ceilingSnapshot))
                                    .getContext())
                            .put(ToolContextKeys.TOOL_OFFER_CONTEXT, offerContext).build();
                    warnOnEmptyToolOffer(scope, availableTools, sessionRegistry, iterationCount);

                    // Streaming-tool overlap (design §11): when the executor streams AND the dispatcher
                    // supports eager dispatch (parallel + the streamingOverlap opt-in, pool open), install a
                    // per-iteration scheduler so completed side-effect-free tool_use blocks run during the token
                    // stream. It shares the executor-scoped pool via the dispatcher and holds only per-attempt
                    // state. When overlap is off this stays null and every path below is byte-identical to the
                    // non-overlap behaviour. Built here (iteration span already active) so the eager runner's
                    // effective tool context matches the harvest path exactly.
                    final boolean overlapActive = useStreaming && parallelToolDispatcher.supportsEagerDispatch();
                    scope.streamingToolScheduler = overlapActive
                            ? new StreamingToolScheduler(parallelToolDispatcher, sessionRegistry,
                                    toolRunner(scope, iterationToolContext, iterationCount, coordinator))
                            : null;

                    final LlmResponse response;
                    try {
                        response = invokeGateway(scope, contextEngine, contextRequest, compactionDecision.getView(),
                                iterationCount, availableTools, cancellationSignal, llmCancellation);
                    } finally {
                        // LLM-CANCEL: drop the just-finished call's abort lever so a trip landing while the next
                        // tools run does not fire a stale one. A lever only ever reaches its own call and is a no-op
                        // once that call is over, so this is hygiene rather than strictly required.
                        llmCancellation.clearAbort();
                    }

                    // Accumulate tokens
                    accumulatedTokens = accumulatedTokens.add(response.getTokenUsage());
                    scope.budgetTracker.recordTokens(response.getTokenUsage());

                    // When a cost estimator is wired (opt-in), price this call and fold the cost into the
                    // per-model summary + the opt-in cost budget axis. With the default CostEstimator.NOOP the
                    // whole block is skipped so the exposed CostSummary stays empty (isEmpty()==true) — cost tracking
                    // is entirely opt-in and adds no per-model bookkeeping when unused. The budget axis is USD-only by
                    // contract, so a non-USD estimate (advanced misconfiguration) still accumulates in the summary but
                    // is not enforced as a STOP.
                    Money callCost = null;
                    if (costTrackingEnabled) {
                        callCost = costEstimator.estimate(costModelName, response.getTokenUsage());
                        scope.costSummary = scope.costSummary.record(costModelName, response.getTokenUsage(), callCost);
                        if (Money.USD.equals(callCost.getCurrency())) {
                            scope.budgetTracker.recordCost(callCost);
                        }
                    }
                    // The same call, charged to the turn's quota keys. Unpriced (no estimator) charges tokens only.
                    scope.quotaGuard.charge(costModelName, response.getTokenUsage(), callCost);

                    // STREAM-03: publish assistant-message-received for intermediate (tool-calling) responses only.
                    // The terminal response (no tool uses) is surfaced through AgentExecutionResult#getFinalAnswer
                    // and rendered by the REPL's displayResult; emitting it here would duplicate the final answer line.
                    if (response.hasToolUses()) {
                        scope.eventDispatcher.emitAssistantMessageReceived(iterationCount, response);
                    }

                    // A response the provider cut off at max_tokens is read once, here, and both of its
                    // shapes branch on it below: a final answer ends as TRUNCATED, and tool calls are refused
                    // rather than run. DefaultSubagentExecutor gives a fork the same two answers
                    // (TruncatedResponses).
                    final boolean truncated = TruncatedResponses.isTruncated(response);

                    // SK-11.4: pre-flight scan of Skill tool_uses. If any need user approval, suspend the turn
                    // atomically — no assistant message and no tool_result are committed to TranscriptBuffer, so
                    // a subsequent resume can re-issue the LLM call from the same memory state and the cached approvals
                    // (populated by the approval channel before resume) flip the policy to ALLOW. Skipped when the
                    // scanner is unconfigured (headless context) so the legacy fail-closed path through SkillTool
                    // continues to apply. Also skipped for a cut response: its calls are refused below, and nobody
                    // should be asked to approve a call whose arguments may be the part that was cut.
                    //
                    // Not once an inline skill has narrowed the turn (tool-call-dispatcher design §5.3, decision 11): a
                    // suspension ends the execution, and the resumed one would start from the agent's ceiling while
                    // the skill's instructions are still in view. The response is dispatched instead, and an
                    // approval-requiring Skill call takes SkillTool's fail-closed path.
                    final InlineSkillCeiling.Snapshot preflightCeiling = InlineSkillNarrowing.snapshotOf(toolContext,
                            scope.getAgent().getAllowedTools(), scope.getAgent().getMetadata().getProgrammatic());
                    if (skillPreflightScanner != null && response.hasToolUses() && !truncated
                            && preflightCeiling.isNarrowed()) {
                        logPreflightSkippedForNarrowedTurn(scope, response, preflightCeiling);
                    }
                    if (skillPreflightScanner != null && response.hasToolUses() && !truncated
                            && !preflightCeiling.isNarrowed()) {
                        final SkillPreflightScanResult scan = skillPreflightScanner.scan(response.getToolUses(),
                                scope.agentRuntime.getId(), scope.transcriptBuffer.getSessionId(),
                                scope.getPrincipal());
                        if (scan.shouldSuspend()) {
                            // The turn suspends without committing this response — drop any eager tool work so
                            // nothing from the abandoned response is harvested on resume. Safe: eager tools are
                            // side-effect-free, so their partial execution is simply discarded.
                            discardEagerToolUses(scope);
                            return handleSuspended(scope, iterationCount, accumulatedTokens, scan.getPendingSkills());
                        }
                    }

                    // If no tools uses, we have the final answer
                    if (!response.hasToolUses()) {
                        // A turn the provider cut off at max_tokens is NOT a clean final answer. Surface the
                        // partial text with an explicit marker and terminate as TRUNCATED (isSuccessful()=false) so
                        // callers can distinguish it from a normal COMPLETED finish, rather than silently treating
                        // the truncated fragment as the agent's considered answer.
                        if (truncated) {
                            final String flaggedAnswer = response.getTextContent() + TRUNCATION_MARKER;
                            scope.transcriptBuffer.addMessage(Message.assistant(flaggedAnswer, response.getToolUses())
                                    .withReasoningTraces(response.getReasoningTraces()));
                            scope.eventDispatcher.emitIterationCompleted(iterationCount, false);
                            scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.TRUNCATED);
                            return createTruncatedResult(scope, flaggedAnswer, iterationCount, accumulatedTokens,
                                    response.getTokenUsage());
                        }
                        scope.transcriptBuffer
                                .addMessage(Message.assistant(response.getTextContent(), response.getToolUses())
                                        .withReasoningTraces(response.getReasoningTraces()));
                        // STREAM-03: iteration-complete + execution-complete(COMPLETED) for the terminal-success
                        // path.
                        scope.eventDispatcher.emitIterationCompleted(iterationCount, false);
                        scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.COMPLETED);
                        return createSuccessResult(scope, response.getTextContent(), iterationCount, accumulatedTokens);
                    }

                    // Mark the artifact count before tool execution; sliceFrom() below closes the window.
                    final int artifactCountBefore = scope.artifactCollector.size();

                    // Execute all tool uses — unless the response was cut off at max_tokens. Then none of
                    // them runs: a cut call's arguments did not arrive, and the response does not say which
                    // call was cut. Everything after this is the same for both: the assistant commit, the
                    // result commit, the stalled-iteration guard, the queue drain and the iteration-tail
                    // checks.
                    // Recorded before they run: the assistant message below is committed only once they returned,
                    // so a process that dies mid-tool would otherwise leave no trace of calls that may have acted
                    // (turn-resume design §3.2).
                    if (!truncated) {
                        scope.transcriptBuffer.markToolsInFlight(response.getToolUses());
                    }
                    final List<ToolUseResult> toolUseResults = truncated
                            ? refuseTruncatedToolUses(scope, response, iterationCount)
                            : markShutdownInterrupted(coordinator,
                                    executeToolUses(scope, iterationToolContext, response.getToolUses(), iterationCount,
                                            coordinator, sessionRegistry, languageNotice));

                    // Collect artifacts produced during this iteration's tool execution and convert to
                    // MessageArtifact. One snapshot does the slicing — reading the collector twice (size, then
                    // elements) would let a late add shift the window between the two reads.
                    final List<MessageArtifact> iterationArtifacts = scope.artifactCollector
                            .sliceFrom(artifactCountBefore).stream().map(FileArtifact::toMessageArtifact).toList();

                    // Add assistant response with artifacts to conversation
                    scope.transcriptBuffer.addMessage(
                            Message.assistant(response.getTextContent(), response.getToolUses(), iterationArtifacts)
                                    .withReasoningTraces(response.getReasoningTraces()));

                    if (!toolUseResults.isEmpty()) {
                        scope.transcriptBuffer.addMessage(Message.toolUseResults(toolUseResults));
                    }
                    scope.transcriptBuffer.clearToolsInFlight();

                    // Death-spiral guard (StalledIterationGuard, which a fork and a skill's loop share): an
                    // iteration that issued tool calls but had every one of them fail made no forward progress.
                    // Once MAX_CONSECUTIVE_STALLED_ITERATIONS such iterations land back-to-back, abort here —
                    // BEFORE the queue drain and budget continuation below — rather than feeding the all-error
                    // result back into another LLM call and spending the rest of the budget on a request that is
                    // not converging. Any iteration that made progress resets the streak.
                    // An interrupted batch is not a death spiral. Once the signal is tripped every
                    // not-yet-started tool_use is short-circuited to an error result (see toolRunner), so an
                    // interrupted iteration looks all-error to the guard. Counting it would let a trip that lands
                    // on the third consecutive failing iteration finalise the turn as a stall (ERROR) instead of
                    // INTERRUPTED. Read the signal directly here — the consuming isInterrupted(coordinator) check
                    // below owns the thread-interrupt half and must stay the single evaluation point for it.
                    if (cancellationSignal.isCancelled()) {
                        stalledIterationGuard.reset();
                    } else if (stalledIterationGuard.recordToolIteration(toolUseResults, truncated)) {
                        scope.eventDispatcher.emitIterationCompleted(iterationCount, false);
                        return handleStalledIteration(scope, iterationCount, accumulatedTokens, stalledIterationGuard);
                    }

                    // CQ-03: iteration-tail mid-turn injection. After tool results are committed to memory and
                    // BEFORE the next sendMessage call, drain queued user inputs scoped to this agent runtime and
                    // append them as <system-reminder>-wrapped user messages. When no queue manager is configured this
                    // is a no-op, preserving legacy behavior. The drained count is carried into the next iteration so
                    // its LoopTransition can be tagged QUEUED_INPUT.
                    injectedLastTail = injectQueuedMessages(scope, scope.receivedTaskIdsAwaitingRead);

                    // Iteration-tail trip check. A tool may have cooperatively tripped the signal during
                    // this iteration, or an external caller may have landed a trip between tool return and the next LLM
                    // call. Exit cleanly as INTERRUPTED rather than launching another sendMessage.
                    if (isInterrupted(coordinator)) {
                        scope.eventDispatcher.emitIterationCompleted(iterationCount, false);
                        return handleInterrupted(scope, iterationCount, accumulatedTokens);
                    }

                    // STREAM-03: iteration-complete with willContinue=true — another LLM call will follow.
                    scope.eventDispatcher.emitIterationCompleted(iterationCount, true);
                } finally {
                    scope.activeSpan = parentActiveSpan;
                    iterationSpan.close();
                }
            }

            // The agent-metadata iteration ceiling is a policy limit, not an error. Finalise via a normal
            // return carrying CompletionReason.MAX_ITERATIONS — the same shape as budget-driven stops — rather
            // than throwing MaxIterationsExceededException into the catch below and routing through the generic
            // error path.
            return handleMaxIterations(scope, iterationCount, accumulatedTokens, maxIterations);

        } catch (CancelledExecutionException e) {
            // PSTREAM-09: streaming sink raised the checkpoint mid-stream. Partial text (if any) has already been
            // appended to memory inside invokeGateway and an AssistantTextStreamCompleted(finishReason=
            // "interrupted") event has been emitted; fall through to the shared INTERRUPTED finalisation path.
            log.debug("ReAct loop cancelled: {}", e.getMessage());
            return handleInterrupted(scope, iterationCount, accumulatedTokens);
        } catch (Exception e) {
            return handleExecutionError(e, scope, iterationCount, accumulatedTokens);
        }
    }

    /**
     * The loop's single cancellation checkpoint. Reports whether this turn must stop, treating a live thread
     * interrupt as equivalent to a tripped {@link CancellationSignal} — and, crucially, <b>consuming</b> that flag via
     * {@link CancellationSignals#isCancelledOrInterrupted(CancellationSignal)}.
     *
     * <p>
     * Consuming the flag is what makes the check safe rather than merely thorough. A {@code THREAD_INTERRUPT} tool's
     * terminator (or a tool that restored the flag after catching {@link InterruptedException}) leaves the executing
     * thread interrupted. Everything the loop subsequently runs under a blocking wait then fails immediately —
     * including {@code DefaultHookExecutor}'s {@code Future#get(timeout)}, whose fail-open policy maps the resulting
     * {@link InterruptedException} to a successful {@code HookResult}. A PreTool hook that returned BLOCKED would
     * therefore be downgraded to an allow, silently bypassing the permission gate. Clearing the flag at every
     * checkpoint removes that window; leaving it set was the defect.
     *
     * <p>
     * When the flag was the <em>only</em> evidence of cancellation, it is promoted into the turn-scoped signal so the
     * decision survives its own consumption: subsequent checkpoints, the tail finalisation and any registered
     * terminator all observe a normally tripped turn. {@link InterruptReason#PARENT_CANCELLED} is the closest match —
     * an interrupt on the executing thread means an owner of that thread (session, {@code Future#cancel(true)},
     * managed shutdown) asked this execution to stop.
     *
     * <p>
     * Because the thread-interrupt half is consumed, this must be evaluated <b>once</b> per decision point; a second
     * call at the same point sees only the (now promoted) signal.
     *
     * @param coordinator
     *            the turn-scoped interrupt coordinator (must not be null)
     * @return {@code true} if the turn must stop
     */
    private boolean isInterrupted(InterruptCoordinator coordinator) {
        final CancellationSignal signal = coordinator.getSignal();
        if (!CancellationSignals.isCancelledOrInterrupted(signal)) {
            return false;
        }
        if (!signal.isCancelled()) {
            log.debug("Promoting a thread interrupt into the turn's cancellation signal");
            coordinator.requestInterrupt(InterruptReason.PARENT_CANCELLED);
        }
        return true;
    }

    /**
     * Drains queued user inputs scoped to the current agent runtime and appends them as user-role messages wrapped
     * in {@code <system-reminder key="user-mid-turn-message">} blocks.
     *
     * <p>
     * This is a no-op when {@link #messageQueueManager} is {@code null}. The drain is scoped by matching
     * {@link QueuedInput#getAgentRuntimeId()} against the active {@link OrcaAgentRuntime#getId() agent runtime id}, so
     * sub-agent or other-agent queue entries are NOT consumed here — and an entry addressed to a session
     * ({@link QueuedInput#getSessionId()}) is consumed only by an execution of that session. Only
     * {@link QueuedInputPriority#NEXT} (and higher-priority) entries are drained — the
     * {@link QueuedInputPriority#LATER} tier is left in place. The {@code TURN_END} drain path is owned by CQ-05.
     *
     * <p>
     * Ordering: messages are appended in priority-then-FIFO order as returned by {@link MessageQueueManager}. Each
     * queued entry becomes its own user message; no batching or coalescing is performed at this layer.
     *
     * @param scope
     *            the active execution scope; must not be null
     * @param injectedTaskIds
     *            cleared, then filled with the task ids of the background-subagent completion notifications that were
     *            appended, in drain order (see {@link #annotateReceivedSubagentTasks})
     * @return the number of queued inputs drained and appended (0 when the queue is disabled or empty); used by the
     *         loop to tag the next iteration's {@link LoopTransition} as {@link LoopTransitionReason#QUEUED_INPUT}
     */
    private int injectQueuedMessages(ExecutionScope scope, List<String> injectedTaskIds) {
        final AgentRuntimeId agentRuntimeId = scope.agentRuntime.getId();
        final String sessionId = scope.transcriptBuffer.getSessionId().value();
        return drainAndInject(scope, injectedTaskIds, q -> agentRuntimeId.equals(q.getAgentRuntimeId())
                && q.getSessionId().map(sessionId::equals).orElse(true));
    }

    /**
     * Drains, before the first LLM call of the execution, the queued inputs addressed to this execution's session
     * ({@link QueuedInput#getSessionId()}), and appends them the way
     * {@link #injectQueuedMessages(ExecutionScope, List)} does.
     *
     * <p>
     * Without it an entry that arrived while the session was idle would wait for the first tool-using iteration of
     * some later turn — the iteration tail is the only other drain — and a turn that answers without a tool would
     * never see it. Entries addressed to the runtime alone are left where they are: a host that replays them after a
     * turn (the CLI does) owns them, and taking them here would change what that host does.
     *
     * @param scope
     *            the active execution scope; must not be null
     * @return the number of inputs drained and appended
     */
    private int injectSessionQueuedMessages(ExecutionScope scope) {
        final AgentRuntimeId agentRuntimeId = scope.agentRuntime.getId();
        final String sessionId = scope.transcriptBuffer.getSessionId().value();
        return drainAndInject(scope, scope.receivedTaskIdsAwaitingRead,
                q -> agentRuntimeId.equals(q.getAgentRuntimeId())
                        && q.getSessionId().filter(sessionId::equals).isPresent());
    }

    private int drainAndInject(ExecutionScope scope, List<String> injectedTaskIds, Predicate<QueuedInput> filter) {
        injectedTaskIds.clear();
        if (messageQueueManager == null) {
            return 0;
        }
        final List<QueuedInput> drained = messageQueueManager.drainForInjection(filter, QueuedInputPriority.NEXT);
        if (drained.isEmpty()) {
            return 0;
        }
        int injected = 0;
        for (QueuedInput queued : drained) {
            // Per-message isolation: these entries are already drained (removed) from the queue, so a throw from wrap()
            // or addMessage() must not abort the turn or discard the co-drained siblings. Log and skip just the bad
            // one.
            try {
                // Read before the message is added, so an entry whose metadata cannot be read is skipped whole
                // rather than injected and then logged as skipped.
                final Optional<String> notifiedTaskId = SubagentTaskCompleted.notifiedTaskId(queued.getMetadata());
                final String wrapped = SystemReminderFormatter.wrap(MID_TURN_INJECTION_KEY, queued.getInputText());
                scope.transcriptBuffer.addMessage(Message.user(wrapped));
                injected++;
                notifiedTaskId.ifPresent(injectedTaskIds::add);
                log.debug("Injected queued user message uuid={} priority={} into session {}", queued.getUuid(),
                        queued.getPriority(), scope.transcriptBuffer.getSessionId().value());
            } catch (RuntimeException e) {
                log.warn("Skipped injecting queued user message uuid={} priority={}: {}", queued.getUuid(),
                        queued.getPriority(), e.getMessage());
            }
        }
        return injected;
    }

    /**
     * Derives the {@link LoopTransition} that explains why the loop is re-entering {@code iteration} (always &gt;=
     * 2; the first iteration is the loop's entry, not a re-entry). Pure function of the two re-entry signals — it reads
     * no fields and mutates nothing — so it is package-private and static for direct unit testing.
     *
     * <p>
     * When both signals are set (the previous iteration drained queued input <em>and</em> the budget tracker forced a
     * compaction before this one), the more operationally significant {@link LoopTransitionReason#BUDGET_COMPACT} wins
     * and the queued-input drain is preserved in the note. This precedence is observation-only and never affects
     * control flow.
     *
     * @param iteration
     *            the one-based iteration being entered (must be &gt;= 2 in practice)
     * @param budgetForcedCompaction
     *            whether the budget tracker requested a proactive compaction before this iteration
     * @param injectedLastTail
     *            the number of queued user inputs drained at the previous iteration's tail
     * @return the resolved transition (never null)
     */
    static LoopTransition resolveLoopTransition(int iteration, boolean budgetForcedCompaction, int injectedLastTail) {
        final String queuedNote = injectedLastTail > 0 ? injectedLastTail + " queued input(s) drained" : null;
        if (budgetForcedCompaction) {
            return LoopTransition.of(LoopTransitionReason.BUDGET_COMPACT, iteration, queuedNote);
        }
        if (injectedLastTail > 0) {
            return LoopTransition.of(LoopTransitionReason.QUEUED_INPUT, iteration, queuedNote);
        }
        return LoopTransition.of(LoopTransitionReason.NEXT_ITERATION, iteration);
    }

    /**
     * Attaches a {@link LoopTransition} to an ITERATION tracing span as string attributes. The note attribute is
     * written only when present, so {@code loop.transition.note} is absent (not blank) for note-less transitions.
     *
     * @param span
     *            the iteration span to annotate (must not be null)
     * @param transition
     *            the transition to record (must not be null)
     */
    private static void annotateLoopTransition(Tracer.Span span, LoopTransition transition) {
        span.setAttribute(LOOP_TRANSITION_ATTR, transition.getReason().name());
        span.setAttribute(LOOP_TRANSITION_ITERATION_ATTR, Integer.toString(transition.getIteration()));
        transition.getNote().ifPresent(note -> span.setAttribute(LOOP_TRANSITION_NOTE_ATTR, note));
    }

    /**
     * Records on an ITERATION span the background subagent tasks whose completion notifications the previous
     * iteration's tail drained into the conversation — the iteration whose LLM call first reads those results. The
     * value is the comma-separated task ids in drain order, matching the {@code taskId} attribute of each task's
     * SUBAGENT span (same trace, nested under the {@code Task} call that launched it), so a background result can be
     * followed from where it ran to where the parent received it. Absent when no such notification was drained.
     *
     * <p>
     * Covers the mid-turn drain. The two other places a background result reaches the parent land on the TURN span:
     * a notification a caller's between-turn drain delivers as a turn's input ({@link #recordDeliveredSubagentTask}),
     * and one drained at the tail of a turn that then stopped before reading it ({@link #recordUnreadSubagentTasks}).
     * The ids are cleared once recorded here, so what remains at turn end is exactly the unread ones.
     *
     * @param span
     *            the iteration span to annotate (must not be null)
     * @param taskIds
     *            the task ids drained at the previous tail; nothing is recorded when empty
     */
    private static void annotateReceivedSubagentTasks(Tracer.Span span, List<String> taskIds) {
        if (taskIds.isEmpty()) {
            return;
        }
        try {
            span.setAttribute(RECEIVED_SUBAGENT_TASK_IDS_ATTR, String.join(",", taskIds));
        } catch (RuntimeException e) {
            log.debug("Recording received subagent tasks on the iteration span failed: {}", e.getMessage());
        } finally {
            // Read now, recorded or not: what is left at turn end is what no iteration of this turn read
            // (recordUnreadSubagentTasks).
            taskIds.clear();
        }
    }

    /**
     * Records on the TURN span the background subagent tasks this turn received from outside its own loop: the task a
     * caller's between-turn drain delivered as this turn's input, named by the
     * {@link SubagentTaskCompleted#RECEIVED_TASK_ID_ATTRIBUTE} execution attribute. Recorded under
     * {@link #RECEIVED_SUBAGENT_TASK_IDS_ATTR}, the key an ITERATION uses for a mid-turn drain, so one search finds
     * both. Fail-safe: a non-string value or a throwing span records nothing.
     */
    private static void recordDeliveredSubagentTask(Tracer.Span turnSpan, Map<String, Object> executionAttributes) {
        try {
            if (executionAttributes.get(SubagentTaskCompleted.RECEIVED_TASK_ID_ATTRIBUTE) instanceof String taskId
                    && !taskId.isBlank()) {
                turnSpan.setAttribute(RECEIVED_SUBAGENT_TASK_IDS_ATTR, taskId);
            }
        } catch (RuntimeException e) {
            log.debug("Recording the delivered subagent task on the turn span failed: {}", e.getMessage());
        }
    }

    /**
     * Records on the TURN span the background subagent tasks whose completion notifications were drained into the
     * conversation at the tail of this turn's last iteration but read by no LLM call of the turn — it stopped right
     * after the drain (interrupt, budget, quota, compaction block, the iteration cap). The notifications stay in the
     * transcript, so the next turn's first LLM call reads them — unless this turn is rewound or retried, which removes
     * them with its other messages. Recorded under {@link #UNREAD_SUBAGENT_TASK_IDS_ATTR}; absent when nothing was
     * left. Fail-safe.
     */
    private static void recordUnreadSubagentTasks(Tracer.Span turnSpan, List<String> unreadTaskIds) {
        if (unreadTaskIds.isEmpty()) {
            return;
        }
        try {
            turnSpan.setAttribute(UNREAD_SUBAGENT_TASK_IDS_ATTR, String.join(",", unreadTaskIds));
        } catch (RuntimeException e) {
            log.debug("Recording unread subagent tasks on the turn span failed: {}", e.getMessage());
        }
    }

    /**
     * Executes a command and returns the result.
     *
     * @param scope
     *            The execution scope carrying agent-runtime attribution
     * @param executionRequest
     *            The agent execution request containing the command
     * @param transcriptBuffer
     *            The conversation context for commands that need to modify it
     * @return The command execution result (never null)
     */
    private CommandExecutionResult executeCommand(ExecutionScope scope, OrcaAgentExecutionRequest executionRequest,
            TranscriptBuffer transcriptBuffer) {
        // The command's own span under the turn, so a fork it starts nests under the command that started it rather
        // than straight under the turn. Snapshot the volatile tracing fields once, as the turn span does.
        final Tracer commandTracer = tracer;
        final TracePayloadPolicy commandPayloadPolicy = tracePayloadPolicy;
        final CommandTrace commandTrace = CommandTrace.open(commandTracer, scope.llmCallMetadata,
                executionRequest.getUserInput().asText(), commandPayloadPolicy);
        // One coordinator per command, closed on every exit path so no terminator outlives the command that
        // registered it. It is not the turn's coordinator that runTurn created for the OnStart hooks: that one
        // is published to the interrupt observer, and handing its signal to the command's tools would make a slash
        // command interruptible as a side effect — runTurn has closed it by now. Nothing trips this one
        // today — a slash command is not interruptible — but an inline skill's tools must still be handed a
        // registrar, because SingleToolInvoker asks for one whenever the target tool declares THREAD_INTERRUPT.
        try (InterruptCoordinator commandCoordinator = Objects.requireNonNull(interruptCoordinatorFactory.get(),
                "interruptCoordinatorFactory must not return null")) {
            final OrcaAgentRuntime agentRuntime = scope.agentRuntime;
            // Forward parent agent-runtime attribution into the command flow so user-slash invocations of
            // fork-mode skills can propagate the agent runtime ID, execution attributes, and LLM call metadata
            // to the spawned subagent. The fork executor is resolved with the same availability check
            // OrcaSkillToolProvider uses for SkillTool, so both invocation paths share fork wiring semantics.
            final SkillForkExecutor skillForkExecutor = OrcaSkillForkExecutorResolver.resolve(agentRuntime.getAgent(),
                    agentRuntime.getSubagentRegistry(), agentRuntime.getToolRegistry(), agentRuntime.getHookRegistry(),
                    subagentExecutionManager);
            final ToolContext.Builder commandContextBuilder = ToolContext.builder();
            // The command renders skills, which stage their files through this execution's environment
            // (execution-environment-staging design §12).
            putExecutionEnvironment(commandContextBuilder, scope);
            // The caller's identity, published by hand for the same reason as the keys below: a `/my-skill` fork
            // resolves its execution environment under this principal, and without it the fork's shell and file
            // tools were refused as "not permitted" while the Skill tool-call path (createToolContext) worked.
            if (scope.getPrincipal() != null) {
                commandContextBuilder.put(ToolContextKeys.PRINCIPAL, scope.getPrincipal());
            }
            // The registry this execution dispatches against, published by hand like the caller's identity: a
            // `/my-skill` fork layers the skill's own hooks over it (EE-68), as a Skill tool call's fork does over the
            // one createToolContext publishes.
            if (scope.getHookRegistry() != null) {
                commandContextBuilder.put(ToolContextKeys.HOOK_REGISTRY, scope.getHookRegistry());
            }
            // The read stamps an inline skill's Read records and its Edit checks (execution-environment-files §5),
            // published by hand like the keys above (EE-31). Without the map Edit answered "not read" to every call,
            // read or not. Fresh per command, as createToolContext's is fresh per execution: a file read by an earlier
            // turn or an earlier slash command must be read again before this one modifies it.
            commandContextBuilder.put(ReadTool.FILE_STAMPS_KEY, new ConcurrentHashMap<>());
            // The turn's quota guard, by hand like the keys above: a `/my-skill` fork charges the session that typed
            // it, as a Skill tool call's fork does.
            commandContextBuilder.put(ToolContextKeys.QUOTA_GUARD, scope.quotaGuard);
            // A `/compact` opens its COMPACTION span under the command span through this observer. Tracing off there
            // is no command span and no key, so the context is the one built before the key existed.
            commandTrace.compactionObserver(commandTracer, commandPayloadPolicy)
                    .ifPresent(observer -> commandContextBuilder.put(ToolContextKeys.COMPACTION_OBSERVER, observer));
            // The tracer beside the command span's metadata, so a tool that makes calls of its own (ExecuteCode in an
            // inline skill) opens their TOOL spans under the command span.
            if (commandTrace.traced()) {
                commandContextBuilder.put(ToolContextKeys.TRACER, commandTracer)
                        .put(ToolContextKeys.TRACE_PAYLOAD_POLICY, commandPayloadPolicy);
            }
            final ToolContext commandToolContext = commandContextBuilder
                    .put(ToolContextKeys.AGENT_RUNTIME_ID, agentRuntime.getId())
                    // The session id belongs here too: a `/my-skill` invocation of a fork-mode skill spawns a
                    // subagent, and the spawn site reads this key to tell the fork which session it acts for.
                    // Without it the user's own slash command would produce a fork that inherits none of the
                    // approvals granted in the session the user typed it into.
                    .put(ToolContextKeys.SESSION_ID, transcriptBuffer.getSessionId())
                    .put(ToolContextKeys.EXECUTION_ATTRIBUTES_KEY, scope.getExecutionAttributes())
                    .put(ToolContextKeys.LLM_CALL_METADATA_KEY, commandTrace.metadata())
                    .put(ToolContextKeys.SKILL_FORK_EXECUTOR_KEY, skillForkExecutor)
                    // The activator SkillTool is given, so a `/my-skill` fork runs under the skill's own hooks (EE-68).
                    .put(ToolContextKeys.SKILL_HOOK_ACTIVATOR_KEY,
                            OrcaSkillHookActivatorResolver.resolve(agentRuntime.getHookRegistry()))
                    // The agent's allow-list, as the ceiling on everything this command causes. This context is
                    // hand-built rather than enriched by SingleToolInvoker — the slash path has no tool call above
                    // it — so it is the one place the key has to be published by hand, and without it a user-typed
                    // /my-skill would run a skill's tools, and spawn a fork-mode skill's subagent, unbounded by the
                    // restriction the agent itself is under.
                    .put(ToolContextKeys.CALLER_ALLOWED_TOOLS, agentRuntime.getAgent().getAllowedTools())
                    // The agent's programmatic settings, by hand for the same reason: the ceiling an inline skill's own
                    // opt-in is narrowed by. The same value gatedDispatcher binds below, so a skill sees one caller
                    // ceiling whether the user typed /skill or the model called Skill.
                    .put(ToolContextKeys.CALLER_PROGRAMMATIC, agentRuntime.getAgent().getMetadata().getProgrammatic())
                    // The gates an inline skill's tool calls pass: the agent's own, which the skill loop narrows to
                    // the skill's registry and allowed-tools. Without it the skill loop refuses to run any tool.
                    // Stamped MAIN_AGENT: a skill is not a subagent, it is the agent doing what the user asked. The
                    // agent registry stands in as the session registry, as no per-session view exists outside a turn.
                    .put(ToolContextKeys.TOOL_CALL_DISPATCHER, gatedDispatcher(agentRuntime,
                            scope.getExecutionAttributes(), agentRuntime.getToolRegistry(), commandCoordinator))
                    .build();
            return commandTrace.record(commandExecutionManager.execute(executionRequest, transcriptBuffer,
                    agentRuntime.getCommandRegistry(), agentRuntime.getToolRegistry(),
                    agentRuntime.getAgent().getMetadata().getModel(), commandToolContext));
        } catch (Exception e) {
            return commandTrace.record(CommandExecutionResult.failure("Command execution error: " + e.getMessage(), e));
        } finally {
            commandTrace.close();
        }
    }

    /**
     * Builds the gated {@link ToolCallDispatcher} for one execution of this agent: the agent's registry and allow-list
     * (the same list the offer filter reads, so the two cannot disagree about what this agent may call; empty reads as
     * unrestricted), its hook registry, its programmatic settings (published to every call as the ceiling of the forks
     * it spawns), and the {@code MAIN_AGENT} identity.
     *
     * @param agentRuntime
     *            the agent runtime supplying registry, allow-list and hooks (must not be null)
     * @param executionAttributes
     *            the execution attributes threaded through every hook context (must not be null)
     * @param sessionRegistry
     *            the registry the target tool's interrupt behaviour is read from (must not be null)
     * @param coordinator
     *            the interrupt coordinator per-tool registrars are minted from (must not be null)
     * @return the dispatcher (never null)
     */
    private ToolCallDispatcher gatedDispatcher(OrcaAgentRuntime agentRuntime, Map<String, Object> executionAttributes,
            ToolRegistry sessionRegistry, InterruptCoordinator coordinator) {
        final Agent agent = agentRuntime.getAgent();
        return DefaultToolCallDispatcher.builder().invoker(singleToolInvoker).invokerType(InvokerType.MAIN_AGENT)
                .invokerName(agent.getName()).hookRegistry(agentRuntime.getHookRegistry())
                .executionAttributes(executionAttributes).toolRegistry(agentRuntime.getToolRegistry())
                .sessionRegistry(sessionRegistry).allowedTools(agent.getAllowedTools()).coordinator(coordinator)
                .programmatic(agent.getMetadata().getProgrammatic()).build();
    }

    /**
     * Executes multiple tool uses and returns their results.
     *
     * <p>
     * STREAM-03: Emits a {@link ToolUseStarted} event before each tool invocation and a
     * {@link ToolResultReady} event after each tool result is produced. Both emissions are listener-gated so the
     * zero-listener path pays only an {@code isEmpty()} read per boundary.
     *
     * <p>
     * The {@code coordinator} and {@code sessionRegistry} parameters thread the turn-scoped interrupt
     * machinery down to {@link #executeSingleTool} so each invocation can allocate a
     * {@link TerminatorRegistrar} sized to the target tool's declared {@link InterruptBehavior}.
     *
     * @param scope
     *            The execution scope carrying event-emission context, the agent runtime, and the execution
     *            attributes (must not be null)
     * @param toolContext
     *            The tool execution context
     * @param toolUses
     *            The list of tool uses to execute
     * @param iterationCount
     *            The current iteration count
     * @param coordinator
     *            The turn-scoped interrupt coordinator used to mint per-tool registrars (must not be null)
     * @param sessionRegistry
     *            The per-session tool registry used to look up the target tool's
     *            {@link InterruptBehavior} declaration (must not be null)
     * @return The list of tool use results (never null)
     */
    private List<ToolUseResult> executeToolUses(ExecutionScope scope, ToolContext toolContext, List<ToolUse> toolUses,
            int iterationCount, InterruptCoordinator coordinator, ToolRegistry sessionRegistry,
            Optional<String> languageNotice) {
        final Function<ToolUse, ToolUseResult> runner = toolRunner(scope, toolContext, iterationCount, coordinator);
        // The language notice rides on the first tool result in tool_use order, deterministic under parallel dispatch.
        // It is applied where each result is published (ToolResultReady) and to the returned list alike: the event
        // stream sees every result before this method returns, so prepending afterwards would miss it.
        final UnaryOperator<ToolUseResult> deliver = languageNotice.isEmpty() || toolUses.isEmpty()
                ? UnaryOperator.identity()
                : noticeOn(toolUses.get(0).getId(), languageNotice.get());

        // Streaming-tool overlap (design §11.2): when a per-iteration scheduler eagerly ran the safe prefix of this
        // batch during the token stream, harvest those results (and run any deferred suffix inline on this thread)
        // instead of re-dispatching. Lifecycle events still fire in input order at harvest, so the observable event
        // stream and the results are byte-identical to the non-overlap path — only wall-clock is reduced. When no eager
        // work exists (overlap off, batch poisoned at tool 0, or a retry disabled it) this falls through to the
        // ordinary batch-dispatch path unchanged.
        final StreamingToolScheduler scheduler = scope.streamingToolScheduler;
        if (scheduler != null && scheduler.hasAnyEager()) {
            return harvestEagerToolUses(scope, iterationCount, toolUses, runner, scheduler, sessionRegistry, deliver);
        }

        // PAR-03: delegate batch execution to the dispatcher. The gate (inside the dispatcher) consults
        // sessionRegistry — the same source executeSingleTool uses for the interrupt-behaviour lookup. When the
        // gate fails (default sequential dispatcher, single tool, or a SEQUENTIAL/unsafe tool in the batch) this is
        // 1:1 equivalent to the previous for-loop, including event ordering. executeSingleTool is unchanged and still
        // owns Pre/PostTool hooks, permission checks, and interrupt registration.
        return parallelToolDispatcher.dispatch(toolUses, sessionRegistry, runner,
                toolUse -> scope.eventDispatcher.emitToolUseStarted(iterationCount, toolUse),
                (toolUse, result) -> scope.eventDispatcher.emitToolResultReady(iterationCount, toolUse,
                        deliver.apply(result)))
                .stream().map(deliver).toList();
    }

    /**
     * The language-change notice for this iteration, when {@code ExecuteCode} is offered and its language differs from
     * the newest known marker in the view the iteration sends ({@link ExecuteCodeLanguageNotice}).
     */
    private static Optional<String> languageNotice(ExecutionScope scope, ContextView view,
            List<ToolDescriptor> offered) {
        for (ToolDescriptor descriptor : offered) {
            if (ExecuteCodeTool.TOOL_NAME.equals(descriptor.getName())) {
                return ExecuteCodeLanguageNotice.check(view.getMessages(),
                        ExecuteCodeLanguageNotice.loggedResults(scope.transcriptBuffer::getMessages), descriptor);
            }
        }
        return Optional.empty();
    }

    /**
     * Returns what puts {@code notice} at the head of the result answering {@code toolUseId}, rendered as an
     * environment notice ({@link EnvironmentNotices#render}), and leaves every other result as it is.
     */
    private static UnaryOperator<ToolUseResult> noticeOn(String toolUseId, String notice) {
        final String rendered = EnvironmentNotices.render(List.of(notice));
        return result -> toolUseId.equals(result.getToolUseId())
                ? result.withContent(rendered + (result.getContent() == null ? "" : result.getContent()))
                : result;
    }

    /**
     * Builds the single-tool execution callback the dispatcher / scheduler invoke per tool_use. It closes over the
     * effective tool context (the active-span-enriched {@link LlmCallMetadata}) so eager and harvest execution use the
     * same {@code executeSingleTool} pathway — Pre/PostTool hooks, permission checks, interrupt registration all
     * unchanged.
     *
     * <p>
     * Interrupt gate (interrupt design › 루프 게이트): the callback is gated on the turn's cancellation state, so a trip
     * that lands <em>mid-batch</em> stops the batch instead of only the next iteration. Without this, a tool that
     * cooperatively tripped the signal (or an external Ctrl+C landing between two tools) still let every remaining
     * {@code tool_use} of the same LLM response execute — a user who cancelled at tool 1 of 5 watched the other four
     * run to completion.
     *
     * <p>
     * The gate lives here rather than in the dispatcher so all three dispatch shapes inherit it from one place:
     * sequential batches, parallel batches, and the eager/harvest split. It deliberately gates only work that has
     * <b>not started</b>, and "started" is measured on the thread about to run the tool: the callback body is what
     * evaluates the gate, and under parallel/eager dispatch that body runs on the pool worker. A task already
     * submitted to the dispatch pool but not yet picked up by a worker is therefore still skipped. Only a tool that
     * has already entered {@link #executeSingleTool} is awaited and contributes its real result — abandoning those
     * would leak running work and lose side effects the model already caused; stopping them is the {@code Terminator}
     * machinery's job, not this gate's.
     *
     * <p>
     * A skipped tool returns an error result rather than nothing: every {@code tool_use} in the assistant message
     * must be answered by exactly one {@code tool_result}, or the provider rejects the conversation on the next turn.
     */
    private Function<ToolUse, ToolUseResult> toolRunner(ExecutionScope scope, ToolContext toolContext,
            int iterationCount, InterruptCoordinator coordinator) {
        // The iteration rides on the context the dispatcher is handed, which puts it on the Pre/PostTool contexts.
        final ToolContext effectiveToolContext = ToolContext.builder()
                .putAll(resolveEffectiveToolContext(scope, toolContext).getContext())
                .put(ToolContextKeys.ITERATION_COUNT, iterationCount).build();
        return toolUse -> {
            if (isInterrupted(coordinator)) {
                log.debug("Skipping tool_use {} ({}): the turn was interrupted before it started", toolUse.getId(),
                        toolUse.getName());
                return ToolUseResult.error(toolUse.getId(), INTERRUPTED_TOOL_SKIP_MESSAGE);
            }
            return executeSingleTool(effectiveToolContext, toolUse, iterationCount);
        };
    }

    /**
     * TRACE-01: when tracing is active, give tools the active (ITERATION) span's metadata so TOOL spans nest under the
     * current iteration; {@link #executeSingleTool} then rotates it once more so a subagent a tool spawns nests under
     * that tool's span. A no-op tracer returns the same metadata instance, so the tool context is passed through
     * unchanged (zero overhead when tracing is off). With tracing on, the tracer and this executor's payload policy are
     * bound beside the metadata ({@link ToolContextKeys#TRACER}, {@link ToolContextKeys#TRACE_PAYLOAD_POLICY}).
     */
    private ToolContext resolveEffectiveToolContext(ExecutionScope scope, ToolContext toolContext) {
        final LlmCallMetadata iterationMetadata = scope.activeSpan.enrich(scope.llmCallMetadata);
        if (iterationMetadata == scope.llmCallMetadata) {
            return toolContext;
        }
        final ToolContext.Builder builder = ToolContext.builder().putAll(toolContext.getContext())
                .put(ToolContextKeys.LLM_CALL_METADATA_KEY, iterationMetadata);
        // The tracer beside the metadata that names a span, so a tool that makes calls of its own (ExecuteCode) opens
        // their TOOL spans under its own (programmatic-tool-calling design §11.4). Write-once: bound only where the
        // copied context lacks it.
        if (toolContext.get(ToolContextKeys.TRACER).isEmpty()) {
            builder.put(ToolContextKeys.TRACER, tracer);
        }
        // The payload policy beside it, under the same absent-only guard: the key is write-once too, and nested spans
        // record what this executor's direct spans record.
        if (toolContext.get(ToolContextKeys.TRACE_PAYLOAD_POLICY).isEmpty()) {
            builder.put(ToolContextKeys.TRACE_PAYLOAD_POLICY, tracePayloadPolicy);
        }
        return builder.build();
    }

    /**
     * Harvests a batch whose safe prefix already executed eagerly during the token stream. Iterates the batch in
     * the model's original order: an eager tool's result is joined; a deferred (non-eager) tool runs inline here,
     * exactly as the sequential dispatch path would. {@code onStarted}/{@code onCompleted} fire per tool in input
     * order, so the event stream matches the non-overlap path.
     *
     * <p>
     * When the dispatcher {@linkplain ParallelToolDispatcher#routesHarvestTail() routes the harvest tail} (a
     * dedicated-thread dispatcher, installed only when parallel foreground tasks are enabled), the tail from the first
     * deferred tool to the end is handed to it in one {@code dispatch} call instead, so foreground {@code Task} calls
     * after an eager prefix still fan out. The prefix is harvested exactly as above; the dispatcher fires the tail's
     * events under the same contract (started on this thread in input order, ready as each completes). Any other
     * dispatcher keeps the inline loop byte for byte.
     */
    private List<ToolUseResult> harvestEagerToolUses(ExecutionScope scope, int iterationCount, List<ToolUse> toolUses,
            Function<ToolUse, ToolUseResult> runner, StreamingToolScheduler scheduler, ToolRegistry sessionRegistry,
            UnaryOperator<ToolUseResult> deliver) {
        final List<ToolUseResult> results = new ArrayList<>(toolUses.size());
        final int tailStart = parallelToolDispatcher.routesHarvestTail()
                ? deferredTailStart(toolUses, scheduler)
                : toolUses.size();
        for (ToolUse toolUse : toolUses.subList(0, tailStart)) {
            scope.eventDispatcher.emitToolUseStarted(iterationCount, toolUse);
            final ToolUseResult result = deliver.apply(scheduler.hasEager(toolUse.getId())
                    ? scheduler.joinEager(toolUse)
                    : runToolOnCallingThread(runner, toolUse));
            scope.eventDispatcher.emitToolResultReady(iterationCount, toolUse, result);
            results.add(result);
        }
        if (tailStart < toolUses.size()) {
            parallelToolDispatcher.dispatch(List.copyOf(toolUses.subList(tailStart, toolUses.size())), sessionRegistry,
                    runner, toolUse -> scope.eventDispatcher.emitToolUseStarted(iterationCount, toolUse),
                    (toolUse, result) -> scope.eventDispatcher.emitToolResultReady(iterationCount, toolUse,
                            deliver.apply(result)))
                    .forEach(result -> results.add(deliver.apply(result)));
        }
        return results;
    }

    /**
     * Returns the index of the first tool the scheduler did not run eagerly, or {@code toolUses.size()} when every
     * tool ran eagerly. Prefix-safety makes the eager set a prefix; should a later tool still have an eager result,
     * this returns {@code toolUses.size()} so the whole batch takes the inline harvest loop and no tool runs twice.
     */
    private static int deferredTailStart(List<ToolUse> toolUses, StreamingToolScheduler scheduler) {
        int first = 0;
        while (first < toolUses.size() && scheduler.hasEager(toolUses.get(first).getId())) {
            first++;
        }
        for (int i = first; i < toolUses.size(); i++) {
            if (scheduler.hasEager(toolUses.get(i).getId())) {
                return toolUses.size();
            }
        }
        return first;
    }

    /**
     * Runs a single deferred tool on the calling thread for the harvest suffix, isolating a runner contract
     * violation (null return or throw) into an error result — mirroring the dispatcher's own {@code runSafely} so the
     * suffix behaves identically to the sequential path.
     */
    private ToolUseResult runToolOnCallingThread(Function<ToolUse, ToolUseResult> runner, ToolUse toolUse) {
        try {
            final ToolUseResult result = runner.apply(toolUse);
            if (result != null) {
                return result;
            }
            log.error("Tool runner returned null for tool_use {} ({})", toolUse.getId(), toolUse.getName());
            return ToolUseResult.error(toolUse.getId(), "Tool execution error: runner returned no result");
        } catch (Exception e) {
            log.error("Tool runner threw for tool_use {} ({}): {}", toolUse.getId(), toolUse.getName(), e.getMessage(),
                    e);
            return ToolUseResult.error(toolUse.getId(), "Tool execution error: " + e.getMessage());
        }
    }

    /**
     * Discards any eager tool work for the current iteration without harvesting it — used on the skill-approval
     * suspend path that abandons the response. Safe because eager tools are side-effect-free; their partial execution
     * is simply dropped. No-op when overlap is off.
     */
    private void discardEagerToolUses(ExecutionScope scope) {
        final StreamingToolScheduler scheduler = scope.streamingToolScheduler;
        if (scheduler != null) {
            scheduler.cancelAll();
        }
    }

    /**
     * Answers every tool call of a response the provider cut off at {@code max_tokens} with
     * {@link TruncatedResponses#refusal(ToolUse)}, instead of running it.
     *
     * <p>
     * Nothing on the tool path runs for these calls — no permission check, no hook, no execution, no TOOL span — the
     * same shape as the interrupt skip in {@link #toolRunner}. {@code ToolUseStarted} and {@code ToolResultReady} still
     * fire per call, in order, so an event consumer sees each refused call and the reason. Eager work that streaming
     * overlap already started from this response is discarded first: only {@code CONCURRENT_SAFE} tools start early, so
     * such a call changed nothing, and its result is dropped for the refusal. The WARN says which of the two happened.
     *
     * <p>
     * A refused iteration is all-error, so the stalled-iteration guard counts it, and
     * {@link #MAX_CONSECUTIVE_STALLED_ITERATIONS} cut responses in a row end the turn, with a stop message that names
     * {@code max_tokens} ({@link StalledIterationGuard#stopMessage()}).
     *
     * @param scope
     *            the execution scope (event dispatcher and the iteration's streaming scheduler)
     * @param response
     *            the cut response whose tool calls are refused
     * @param iterationCount
     *            the current iteration count
     * @return one error result per tool call, in the response's order (never null)
     */
    private List<ToolUseResult> refuseTruncatedToolUses(ExecutionScope scope, LlmResponse response,
            int iterationCount) {
        final StreamingToolScheduler scheduler = scope.streamingToolScheduler;
        final boolean eagerWorkStarted = scheduler != null && scheduler.hasAnyEager();
        discardEagerToolUses(scope);
        final List<ToolUse> toolUses = response.getToolUses();
        log.warn(
                "Agent response truncated at max_tokens in iteration {} with tool calls {}: {}; each is answered with "
                        + "an error result{}",
                iterationCount, toolUses.stream().map(ToolUse::getName).toList(),
                eagerWorkStarted
                        ? "calls streaming overlap had already started have their results discarded, and the others "
                                + "are not run"
                        : "none of them is run",
                TruncatedResponses.reasoningClause(response.getTokenUsage()));
        final List<ToolUseResult> results = new ArrayList<>(toolUses.size());
        for (ToolUse toolUse : toolUses) {
            scope.eventDispatcher.emitToolUseStarted(iterationCount, toolUse);
            final ToolUseResult result = TruncatedResponses.refusal(toolUse);
            scope.eventDispatcher.emitToolResultReady(iterationCount, toolUse, result);
            results.add(result);
        }
        return results;
    }

    /**
     * Creates a success result with proper metadata and hooks.
     *
     * @param scope
     *            The execution scope
     * @param finalAnswer
     *            The final answer from the agent
     * @param iterationCount
     *            The number of iterations completed
     * @param accumulatedTokens
     *            The accumulated token usage
     * @return The success result (never null)
     */
    private OrcaAgentExecutionResult createSuccessResult(ExecutionScope scope, String finalAnswer, int iterationCount,
            TokenUsage accumulatedTokens) {
        log.info("Agent execution completed successfully in {} iterations", iterationCount);
        log.debug("Token usage: {}", accumulatedTokens);

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, true, finalAnswer, metadata);

        // PSTREAM-09: thread the streaming flag through so the CLI/REPL can skip duplicate rendering of the final
        // answer when it has already been streamed via AssistantTextDelta events.
        return OrcaAgentExecutionResult
                .success(finalAnswer, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.COMPLETED, useStreaming)
                .withCompactionEvents(scope.compactionEvents);
    }

    /**
     * Creates a terminal result for a final turn that the provider truncated at its max-output-token limit.
     *
     * <p>
     * Mirrors {@link #createSuccessResult} — same metadata, {@code OnStop} hooks, streaming flag, and compaction-event
     * propagation — but carries {@link CompletionReason#TRUNCATED} instead of {@link CompletionReason#COMPLETED}. The
     * {@code finalAnswer} passed in already carries the {@link #TRUNCATION_MARKER} suffix. The underlying result's
     * {@code success} flag stays {@code true} (the flagged partial text is still surfaced to the caller), while the
     * completion reason lets callers detect that the answer is incomplete via {@code getCompletionReason()} /
     * {@link CompletionReason#isSuccessful()}.
     *
     * @param scope
     *            The execution scope
     * @param finalAnswer
     *            The partial answer, already suffixed with {@link #TRUNCATION_MARKER}
     * @param iterationCount
     *            The number of iterations completed
     * @param accumulatedTokens
     *            The accumulated token usage
     * @param responseUsage
     *            The cut response's own token usage, read for the WARN's reasoning clause
     *            ({@link TruncatedResponses#reasoningClause(TokenUsage)}); with no reasoning tokens reported the WARN
     *            reads as it always has
     * @return The truncated result (never null)
     */
    private OrcaAgentExecutionResult createTruncatedResult(ExecutionScope scope, String finalAnswer, int iterationCount,
            TokenUsage accumulatedTokens, TokenUsage responseUsage) {
        log.warn("Agent execution truncated at max_tokens after {} iterations; surfacing flagged partial answer{}",
                iterationCount, TruncatedResponses.reasoningClause(responseUsage));
        log.debug("Token usage: {}", accumulatedTokens);

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, true, finalAnswer, metadata);

        return OrcaAgentExecutionResult
                .success(finalAnswer, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.TRUNCATED, useStreaming)
                .withCompactionEvents(scope.compactionEvents);
    }

    /**
     * TRACE-01: wraps {@link #dispatchSingleTool} in a {@code TOOL} span parented to the active iteration span (read
     * from the tool context metadata). Captures the tool name, input, iteration, invoker type, and success/error
     * outcome. The tool itself receives a context whose metadata points at the TOOL span, so a sub-execution it starts
     * ({@code Task}, {@code Workflow}, a fork-mode skill) nests under this call. When tracing is off (no enriched span
     * context in the metadata), no span is created and dispatch runs unchanged with the original context.
     */
    private ToolUseResult executeSingleTool(ToolContext toolContext, ToolUse toolUse, int iterationCount) {
        final Tracer.Span toolSpan = ToolCallTracing.open(tracer, toolContext, toolUse, iterationCount,
                InvokerType.MAIN_AGENT);
        if (toolSpan == null) {
            return dispatchSingleTool(toolContext, toolUse);
        }
        try {
            final ToolUseResult result = dispatchSingleTool(ToolCallTracing.contextUnder(toolSpan, toolContext),
                    toolUse);
            ToolCallTracing.recordOutcome(toolSpan, result, tracePayloadPolicy);
            return result;
        } catch (RuntimeException | Error e) {
            ToolCallTracing.recordFailure(toolSpan, e, toolContext);
            throw e;
        } finally {
            toolSpan.close();
        }
    }

    /**
     * Logs, once per response, that the SK-11.4 pre-flight approval scan was skipped because an inline skill has
     * narrowed the turn — only when the response calls {@code Skill}, the one tool the scan judges. An
     * approval-requiring skill among those calls then fails closed in {@code SkillTool} with a message that says why.
     */
    private static void logPreflightSkippedForNarrowedTurn(ExecutionScope scope, LlmResponse response,
            InlineSkillCeiling.Snapshot ceiling) {
        final List<String> skillCalls = response.getToolUses().stream()
                .filter(toolUse -> SkillTool.TOOL_NAME.equals(toolUse.getName())).map(ToolUse::getId).toList();
        if (!skillCalls.isEmpty()) {
            log.info(
                    "Turn of session {} is narrowed by inline skill(s) {}: pre-flight approval scan skipped for Skill "
                            + "call(s) {}; an approval-requiring skill fails closed instead of suspending the turn",
                    scope.transcriptBuffer.getSessionId().value(), ceiling.getSkills(), skillCalls);
        }
    }

    /**
     * Runs one tool call through the turn's {@link ToolCallDispatcher}, read from the context it was bound into, and
     * turns the result into what the transcript records: the hooks' feedback appended, the environment's notices
     * prepended ({@link ToolDispatchResults#toToolUseResult}).
     *
     * <p>
     * The dispatcher owns the per-tool sequence — interrupt-registrar lifecycle, PermissionRequest, the approval gate,
     * PreTool, the tool, PostTool. A context with no dispatcher bound is refused rather than run around the gates; the
     * turn always binds one, so that answer only reaches a caller that built a context by hand. Package-private for
     * the test that pins that refusal.
     *
     * @param toolContext
     *            the tool context, carrying the dispatcher and the iteration
     * @param toolUse
     *            the tool use request from the LLM
     * @return the tool use result (never null)
     */
    static ToolUseResult dispatchSingleTool(ToolContext toolContext, ToolUse toolUse) {
        final Optional<ToolCallDispatcher> dispatcher = toolContext.get(ToolContextKeys.TOOL_CALL_DISPATCHER);
        if (dispatcher.isEmpty()) {
            return ToolUseResult.error(toolUse.getId(), ToolDispatchRefusals.NO_DISPATCHER);
        }
        return ToolDispatchResults
                .toToolUseResult(dispatcher.get().dispatch(toolUse, ToolCallOrigin.direct(), toolContext));
    }

    /**
     * Warns once when an execution's tool offer is empty while the agent declares an allow-list.
     *
     * <p>
     * Either filter alone always left something; together they can leave nothing — an allow-list of misspelled names,
     * one naming only tools above the side-effect ceiling, or one omitting {@code ToolSearch} in a deployment whose
     * tools are all deferred. Every provider omits an empty {@code tools} field rather than rejecting it, so the model
     * answers from prose and the turn completes cleanly: an answer that looks like work that was never done. The
     * outcome is deliberately unchanged — an agent that legitimately needs no tool exists — but it is not left silent.
     *
     * <p>
     * Logging on the first iteration only, and not as a sample: both bounds are fixed for the execution, and the
     * registry it draws from grows rather than shrinks on the path that motivates re-reading it at all (a
     * {@code ToolSearchRegistry} refuses {@code unregister}). A plain registry can be emptied mid-execution by a
     * hook or an embedder, in which case the warning is missed — the cost of that is a missing log line, not a
     * missing bound.
     *
     * @param scope
     *            the running execution's scope
     * @param offered
     *            the definitions about to be sent to the LLM
     * @param sessionRegistry
     *            the registry the offer was drawn from, named in the message for its size
     * @param iterationCount
     *            the 1-based iteration about to call the LLM
     */
    private void warnOnEmptyToolOffer(ExecutionScope scope, List<ToolDefinition> offered, ToolRegistry sessionRegistry,
            int iterationCount) {
        final Agent agent = scope.getAgent();
        if (!offered.isEmpty() || iterationCount != 1 || !agent.hasToolRestrictions()) {
            return;
        }
        log.warn(
                "Agent '{}' is offered no tools: its allowed-tools names {} and the side-effect ceiling is {}, "
                        + "leaving nothing from the {} registered tool(s). It will answer without acting.",
                agent.getName(), agent.getAllowedTools(), maxSideEffectLevel, sessionRegistry.findAll().size());
    }

    /**
     * Invokes the OnStart hooks before agent execution begins.
     *
     * @param scope
     *            The execution scope
     * @param userMessage
     *            The user message that triggered the execution
     * @return The list of hook results from all OnStart hooks
     */
    private List<HookResult> invokeOnStart(ExecutionScope scope, String userMessage) {
        final OnStartContext onStartContext = OnStartContext.builder().executorType(InvokerType.MAIN_AGENT)
                .invokerName(scope.getAgent().getName()).hookRegistry(scope.getHookRegistry())
                .executionEnvironment(scope.executionEnvironment).executionCancellation(scope.coordinator.getSignal())
                .userMessage(userMessage).executionAttributes(scope.getExecutionAttributes()).build();
        return hookExecutionManager.executeOnStart(onStartContext);
    }

    /**
     * Invokes the OnStop hooks after agent execution completes, tied to the turn's cancellation signal.
     *
     * @param scope
     *            The execution scope
     * @param success
     *            Whether the execution was successful
     * @param finalAnswer
     *            The final answer or error message from the execution
     * @param metadata
     *            The execution metadata including iteration count, token usage, and timestamps
     */
    private void invokeOnStop(ExecutionScope scope, boolean success, String finalAnswer, ExecutionMetadata metadata) {
        invokeOnStop(scope, scope.coordinator.getSignal(), success, finalAnswer, metadata);
    }

    /**
     * Invokes the OnStop hooks after agent execution completes.
     *
     * @param scope
     *            The execution scope
     * @param executionCancellation
     *            The signal the hooks' commands are tied to while it has not tripped, or {@code null} where none can
     *            trip (the command flow)
     * @param success
     *            Whether the execution was successful
     * @param finalAnswer
     *            The final answer or error message from the execution
     * @param metadata
     *            The execution metadata including iteration count, token usage, and timestamps
     */
    private void invokeOnStop(ExecutionScope scope, CancellationSignal executionCancellation, boolean success,
            String finalAnswer, ExecutionMetadata metadata) {
        // Interrupt-flag hygiene: OnStop hooks are the turn's last hooks and run on whatever thread finalised
        // it — which, on the error path, is a thread the loop's checkpoints never swept (an LlmClient that restored
        // the flag before throwing reaches handleExecutionError directly). A live flag makes the hook executor's timed
        // get throw InterruptedException, which its fail-open policy maps to a successful HookResult, so the hooks
        // would be silently skipped. Consume it here, ahead of the hooks, rather than in execute()'s finally which
        // runs only after every terminal path has already invoked them.
        consumeLingeringInterrupt(scope, "OnStop");
        final OnStopContext onStopContext = OnStopContext.builder().executorType(InvokerType.MAIN_AGENT)
                .invokerName(scope.getAgent().getName()).hookRegistry(scope.getHookRegistry())
                .executionEnvironment(scope.executionEnvironment).executionCancellation(executionCancellation)
                .success(success).finalAnswer(finalAnswer).metadata(metadata)
                .executionAttributes(scope.getExecutionAttributes()).build();
        hookExecutionManager.executeOnStop(onStopContext);
    }

    /**
     * Death-spiral guard: decides whether a completed iteration was <em>stalled</em> — one that issued tool
     * calls but had <b>every</b> tool result come back an error, i.e. the model acted yet made no forward progress.
     *
     * <p>
     * An iteration with no tool calls at all is never stalled: the loop treats an empty-tool response as a terminal
     * answer and this predicate is not reached for it. An iteration where at least one tool succeeded is treated as
     * progress and resets the consecutive-stall counter. This keeps the guard conservative — it fires only on
     * genuinely non-converging iterations, not on a single transient tool failure.
     *
     * <p>
     * Delegates to {@link StalledIterationGuard#isStalled(List)}, the one definition a fork and a skill's loop share.
     *
     * @param toolUseResults
     *            the results of the tools executed this iteration (never null; may be empty)
     * @return {@code true} if the iteration issued at least one tool call and all of them failed
     */
    static boolean isStalledIteration(List<ToolUseResult> toolUseResults) {
        return StalledIterationGuard.isStalled(toolUseResults);
    }

    /**
     * Death-spiral guard: finalises a ReAct loop that has produced
     * {@link #MAX_CONSECUTIVE_STALLED_ITERATIONS} consecutive {@link #isStalledIteration(List) stalled iterations}.
     *
     * <p>
     * Mirrors {@link #handleBudgetStop} structurally: builds execution metadata from the current accumulators, invokes
     * the {@code OnStop(success=false)} hooks, emits an {@link ExecutionCompleted} boundary carrying
     * {@link CompletionReason#ERROR}, and returns a failure result. The assistant message and tool_results for the
     * final stalled iteration have already been committed to memory by the loop, so the snapshot reflects the point
     * at which convergence was abandoned.
     *
     * <p>
     * The failure message is the guard's ({@link StalledIterationGuard#stopMessage()}): it names
     * {@code max_tokens} when every stalled iteration was a cut response whose calls were refused. The WARN does
     * not, so each cut response's own WARN stays the one line per response that says {@code max_tokens}.
     *
     * @param scope
     *            the execution scope (must not be null)
     * @param iterationCount
     *            the number of iterations completed when the guard tripped
     * @param accumulatedTokens
     *            the accumulated token usage at the trip point
     * @param stalledIterationGuard
     *            the guard that tripped, which supplies the streak length and the stop message
     * @return the failure result carrying {@link CompletionReason#ERROR} (never null)
     */
    private OrcaAgentExecutionResult handleStalledIteration(ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens, StalledIterationGuard stalledIterationGuard) {
        final String stopMessage = stalledIterationGuard.stopMessage();
        log.warn("Death-spiral guard tripped: consecutiveStalledIterations={}, iterations={}, tokens={}",
                stalledIterationGuard.getConsecutiveStalledIterations(), iterationCount,
                accumulatedTokens.getTotalTokens());

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, stopMessage, metadata);

        scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.ERROR);

        return OrcaAgentExecutionResult
                .failure(stopMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.ERROR, useStreaming)
                .withCompactionEvents(scope.compactionEvents);
    }

    /**
     * Handles a {@link BudgetDecision#STOP} by finalising execution with the appropriate {@link CompletionReason}.
     *
     * <p>
     * The assistant text from the previous iteration (if any) is already preserved in the session snapshot
     * attached to the result; the {@code finalAnswer} slot carries a concise explanation of the stop cause so callers
     * that ignore the snapshot still see why execution ended.
     *
     * @param scope
     *            The execution scope
     * @param iterationCount
     *            The number of iterations completed before the stop decision
     * @param accumulatedTokens
     *            The accumulated token usage at the stop point
     * @return The failure result carrying the budget completion reason (never null)
     */
    private OrcaAgentExecutionResult handleBudgetStop(ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens) {
        final CompletionReason reason = scope.budgetTracker.getStopReason().orElse(CompletionReason.ABORTED);
        final String stopMessage = "Execution stopped by budget: " + reason;
        log.warn("Budget exhausted: reason={}, iterations={}, tokens={}, elapsed={}", reason, iterationCount,
                accumulatedTokens.getTotalTokens(), scope.budgetTracker.elapsed());

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, stopMessage, metadata);

        // STREAM-03: budget-driven terminal boundary carries the concrete stop reason.
        scope.eventDispatcher.emitExecutionCompleted(iterationCount, reason);

        return OrcaAgentExecutionResult.failure(stopMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                scope.artifactCollector.getArtifacts(), reason).withCompactionEvents(scope.compactionEvents);
    }

    /**
     * Builds the turn's usage-quota guard. Scopes come from the request rather than the transcript — a turn without a
     * session id (a scheduled routine, a rewake replay) gets no session scope, not the id the transcript minted for it.
     *
     * <p>
     * Fail-safe like the tracing setup in {@code execute()}, and for the same reason: it runs before the try/finally
     * that saves the transcript, so an application resolver or policy that throws must not lose the turn. Only the
     * ledger's failures are subject to {@code failClosed} (usage-quota › 장부 장애); a broken resolver leaves the turn
     * unmetered, loudly.
     */
    private QuotaGuard createQuotaGuard(OrcaAgentRuntime agentRuntime, OrcaAgentExecutionRequest executionRequest) {
        // No ledger, no work: a stack without quotas resolves nothing and so can never log the WARN below.
        if (!quotaGuardFactory.isEnabled()) {
            return QuotaGuard.disabled();
        }
        try {
            return quotaGuardFactory.create(QuotaResolutionContext.builder().agentRuntimeId(agentRuntime.getId())
                    .sessionId(executionRequest.getSessionId()).principal(executionRequest.getPrincipal().orElse(null))
                    .attributes(executionRequest.getExecutionAttributes()).build());
        } catch (RuntimeException e) {
            log.warn("Quota guard setup failed; this turn is not metered: {}", e.toString());
            return QuotaGuard.disabled();
        }
    }

    /**
     * Ends the turn because a usage quota was reached. Shaped like {@link #handleBudgetStop}: the OnStop hooks fire
     * with {@code success=false}, the terminal boundary carries {@link CompletionReason#QUOTA_EXCEEDED}, and the
     * result names the violation ({@link OrcaAgentExecutionResult#getQuotaViolation()}).
     *
     * @param scope
     *            The execution scope
     * @param iterationCount
     *            The number of iterations completed before the stop
     * @param accumulatedTokens
     *            The accumulated token usage at the stop point
     * @param violation
     *            The quota that was reached
     * @return The failure result carrying {@link CompletionReason#QUOTA_EXCEEDED} (never null)
     */
    private OrcaAgentExecutionResult handleQuotaStop(ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens, QuotaViolation violation) {
        final String stopMessage = "Execution stopped by quota: " + violation.describe();
        log.warn("Usage quota reached: {}, iterations={}, tokens={}", violation.describe(), iterationCount,
                accumulatedTokens.getTotalTokens());

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, stopMessage, metadata);

        scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.QUOTA_EXCEEDED);

        return OrcaAgentExecutionResult
                .failure(stopMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.QUOTA_EXCEEDED)
                .withCompactionEvents(scope.compactionEvents).withQuotaViolation(violation);
    }

    /**
     * Finalises a turn whose turn-scoped {@link CancellationSignal} was tripped: mid-iteration (a cooperative tool
     * returned early), between iterations (an external caller invoked
     * {@link InterruptCoordinator#requestInterrupt(InterruptReason)} between a tool-result commit and the next
     * {@code sendMessage} call), or before the loop was entered at all, while the OnStart hooks ran — then with an
     * iteration count of zero, for a ReAct and a slash-command turn alike.
     *
     * <p>
     * Mirrors {@link #handleBudgetStop} structurally: builds execution metadata from the current iteration and token
     * accumulators, invokes the {@code OnStop(success=false)} hooks, emits an {@link ExecutionCompleted} boundary
     * carrying {@link CompletionReason#INTERRUPTED}, and returns a failure result whose final-answer slot carries a
     * concise "interrupted" marker so callers that ignore the session snapshot still see the termination cause.
     *
     * @param scope
     *            The execution scope (must not be null)
     * @param iterationCount
     *            The number of iterations completed before the trip was observed
     * @param accumulatedTokens
     *            The accumulated token usage at the interrupt point
     * @return The failure result carrying {@link CompletionReason#INTERRUPTED} (never null)
     */
    private OrcaAgentExecutionResult handleInterrupted(ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens) {
        final String stopMessage = "Execution interrupted";
        // Null only if the trip came before a coordinator existed, which handleInterrupted's callers rule out; read
        // defensively all the same, since the log line and event below are the whole point of the reason and detail.
        final CancellationSignal signal = scope.coordinator == null ? null : scope.coordinator.getSignal();
        final InterruptReason interruptReason = signal == null ? null : signal.getReason().orElse(null);
        // A detail is only reported beside a reason; a signal that offers one without the other (a custom
        // implementation) must not make the terminal event fail to build and lose the interrupted result with it.
        // Normalised again for the log line: a CancellationSignal from outside this repository need not have done it.
        final String interruptDetail = interruptReason == null
                ? null
                : signal.getDetail().flatMap(InterruptDetail::normalize).orElse(null);
        // The detail goes last, quoted and escaped, so a detail shaped like "x, iterations=0" or containing a quote
        // cannot pass for further fields; "-" when there is none, rather than a detail that reads "null".
        final String loggedDetail = interruptDetail == null
                ? "-"
                : '"' + interruptDetail.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
        log.info("Execution interrupted: reason={}, iterations={}, tokens={}, detail={}", interruptReason,
                iterationCount, accumulatedTokens.getTotalTokens(), loggedDetail);

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, stopMessage, metadata);

        scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.INTERRUPTED, interruptReason,
                interruptDetail);

        // PSTREAM-09: preserve the streaming flag on the interrupted result so callers that streamed partial text
        // don't re-render it from the final failure payload.
        return OrcaAgentExecutionResult
                .failure(stopMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.INTERRUPTED, useStreaming)
                .withCompactionEvents(scope.compactionEvents);
    }

    /**
     * SK-11.4: finalises a ReAct loop whose pre-flight scan flagged at least one {@code Skill} tool_use as needing
     * out-of-band approval.
     *
     * <p>
     * Performs an "atomic suspension" — neither the assistant message nor any tool_result for the in-flight LLM
     * iteration is committed to {@link TranscriptBuffer}. Registers a {@link PendingTurn} on the configured registry,
     * emits a {@link SkillTurnSuspendedEvent} so approval channels can surface it to the user, then mirrors
     * {@link #handleInterrupted} for the OnStop hook + iteration-complete + execution-complete sequence and returns a
     * failure result with {@link CompletionReason#SUSPENDED}.
     *
     * @param scope
     *            the execution scope (must not be null)
     * @param iterationCount
     *            the number of iterations completed when the suspension was decided
     * @param accumulatedTokens
     *            the accumulated token usage at the suspension point
     * @param pendingSkills
     *            the requests that need user approval (must not be null or empty)
     * @return the failure result carrying {@link CompletionReason#SUSPENDED} (never null)
     */
    private OrcaAgentExecutionResult handleSuspended(ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens, List<PendingSkillRequest> pendingSkills) {
        final Instant now = Instant.now();
        final PendingTurn turn = PendingTurn.builder().id(PendingTurnId.generate())
                .agentRuntimeId(scope.agentRuntime.getId()).sessionId(scope.transcriptBuffer.getSessionId())
                .pendingSkills(pendingSkills).createdAt(now).ttl(pendingTurnTtl).build();
        pendingTurnRegistry.register(turn);

        final String stopMessage = "Execution suspended pending approval for " + pendingSkills.size()
                + " skill invocation(s); pendingTurnId=" + turn.getId();
        log.info("Skill turn suspended: pendingTurnId={}, skills={}, iteration={}", turn.getId(), pendingSkills.size(),
                iterationCount);

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, stopMessage, metadata);

        scope.eventDispatcher.emitSkillTurnSuspended(iterationCount, turn);
        scope.eventDispatcher.emitIterationCompleted(iterationCount, false);
        scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.SUSPENDED);

        return OrcaAgentExecutionResult
                .failure(stopMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.SUSPENDED)
                .withCompactionEvents(scope.compactionEvents);
    }

    /**
     * Finalises a ReAct loop that reached the agent-metadata {@code maxIterations} ceiling.
     *
     * <p>
     * The iteration ceiling is a policy limit, not an error, so this path mirrors {@link #handleBudgetStop} rather than
     * {@link #handleExecutionError}: it builds execution metadata, invokes the {@code OnStop(success=false)} hooks,
     * emits an {@link ExecutionCompleted} boundary carrying {@link CompletionReason#MAX_ITERATIONS}, and returns a
     * failure result whose {@code finalAnswer} slot carries a concise cause marker. Replacing the former
     * {@code throw new MaxIterationsExceededException} keeps the exhaustion out of control flow and aligns the result's
     * completion reason with the emitted event (previously the generic error path returned {@code ERROR} while emitting
     * {@code MAX_ITERATIONS}).
     *
     * <p>
     * The last iteration already emitted its {@link #emitIterationCompleted} boundary at the loop tail, so — like
     * {@link #handleBudgetStop} — this method does not emit another one.
     *
     * @param scope
     *            the execution scope (must not be null)
     * @param iterationCount
     *            the number of iterations completed (equals {@code maxIterations} at this point)
     * @param accumulatedTokens
     *            the accumulated token usage at the ceiling
     * @param maxIterations
     *            the configured ceiling, surfaced in the stop message
     * @return the failure result carrying {@link CompletionReason#MAX_ITERATIONS} (never null)
     */
    private OrcaAgentExecutionResult handleMaxIterations(ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens, int maxIterations) {
        final String stopMessage = "Maximum iterations exceeded: " + maxIterations;
        log.warn("Max iterations reached: max={}, iterations={}, tokens={}", maxIterations, iterationCount,
                accumulatedTokens.getTotalTokens());

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, stopMessage, metadata);

        // STREAM-03: policy-driven clean termination — the agent-metadata iteration ceiling acts as a fixed-size
        // iteration budget, emitted as ExecutionCompleted(MAX_ITERATIONS) for symmetry with budget-driven STOP.
        scope.eventDispatcher.emitExecutionCompleted(iterationCount, CompletionReason.MAX_ITERATIONS);

        return OrcaAgentExecutionResult
                .failure(stopMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                        scope.artifactCollector.getArtifacts(), CompletionReason.MAX_ITERATIONS)
                .withCompactionEvents(scope.compactionEvents);
    }

    /**
     * Handles execution errors by logging, invoking OnStop hooks, and creating a failure result.
     *
     * @param exception
     *            The exception that occurred
     * @param scope
     *            The execution scope
     * @param iterationCount
     *            The number of iterations completed
     * @param accumulatedTokens
     *            The accumulated token usage
     * @return The failure result (never null)
     */
    private OrcaAgentExecutionResult handleExecutionError(Exception exception, ExecutionScope scope, int iterationCount,
            TokenUsage accumulatedTokens) {
        final String errorMessage = determineErrorMessage(exception);
        logError(exception, errorMessage);

        final ExecutionMetadata metadata = buildExecutionMetadata(iterationCount, accumulatedTokens, scope.startTime);

        invokeOnStop(scope, false, errorMessage, metadata);

        // STREAM-03: terminal event emission. All exceptions reaching this path surface as ExecutionError with cause
        // preserved for observers. (Max-iterations exhaustion is no longer routed here — it is finalised via a normal
        // return in handleMaxIterations.)
        scope.eventDispatcher.emitExecutionError(exception, errorMessage);

        return OrcaAgentExecutionResult.failure(errorMessage, scope.transcriptBuffer.toSnapshot(), metadata,
                scope.artifactCollector.getArtifacts()).withCompactionEvents(scope.compactionEvents);
    }

    /**
     * Names the execution the memory provider is being asked about.
     *
     * <p>
     * Both fields are taken from the request rather than from anything the executor holds, because the executor is
     * agent-scoped: it serves every session of this agent, and a peer or session captured here would be the one every
     * session got. A session-less execution (subagent fork, rewake replay, scheduled routine) simply carries neither,
     * and the resolver decides what that means.
     */
    private static MemoryContextRequest buildMemoryContextRequest(OrcaAgentExecutionRequest executionRequest) {
        return MemoryContextRequest.builder().sessionId(executionRequest.getSessionId())
                .principal(executionRequest.getPrincipal().orElse(null)).build();
    }

    /**
     * Package-private test seam: builds the structured system prompt for the given agent content, delegating to
     * {@link SystemPromptRenderer}. External callers must go through the public {@code execute(...)} entry point.
     *
     * @param agentContent
     *            the agent content containing the base system prompt (must not be null)
     * @param systemPromptVariables
     *            the system prompt variables (must not be null, may be empty)
     * @param environment
     *            the execution environment's descriptor, or {@code null} to omit the environment segment
     * @return the structured prompt; never {@code null}
     */
    SystemPromptParts buildSystemPromptParts(AgentContent agentContent, Map<String, Object> systemPromptVariables,
            EnvironmentDescriptor environment) {
        return systemPromptRenderer.buildSystemPromptParts(agentContent, systemPromptVariables, environment);
    }

    /**
     * Gets the LLM client wrapped by the gateway.
     *
     * @return The LLM client (never null)
     */
    public LlmClient getLlmClient() {
        return gateway.getClient();
    }

    /**
     * Gets the LLM call gateway.
     *
     * @return The LLM call gateway (never null)
     */
    public LlmCallGateway<TranscriptBuffer> getGateway() {
        return gateway;
    }

    /**
     * Gets the transcript manager.
     *
     * @return The transcript manager (never null)
     */
    public TranscriptManager getTranscriptManager() {
        return transcriptManager;
    }

    /**
     * Gets the tool execution manager.
     *
     * @return The tool execution manager (never null)
     */
    public ToolExecutionManager getToolExecutionManager() {
        return toolExecutionManager;
    }

    /**
     * Gets the hook execution manager.
     *
     * @return The hook execution manager (never null)
     */
    public HookExecutionManager getHookExecutionManager() {
        return hookExecutionManager;
    }

    /**
     * Gets the command execution manager.
     *
     * @return The command execution manager (never null)
     */
    public CommandExecutionManager getCommandExecutionManager() {
        return commandExecutionManager;
    }

    /**
     * Gets the subagent execution manager.
     *
     * @return The subagent execution manager (never null)
     */
    public SubagentExecutionManager getSubagentExecutionManager() {
        return subagentExecutionManager;
    }

    // =================================================================================================================
    // STREAM-03: streaming event support
    // =================================================================================================================

    /**
     * Registers {@code listener} to receive {@link AgentExecutionEvent}s emitted by subsequent executions.
     *
     * <p>
     * Listeners are invoked on the executor's thread at each progress point. Exceptions thrown by listeners are caught
     * and logged by the framework; they do not propagate back to the ReAct loop or cancel the execution.
     *
     * <p>
     * <b>Package-private by design:</b> this global fan-out model is an Orca-specific extension that is not part of
     * the public {@link StreamingAgentExecutor} contract. External consumers should subscribe per-execution via
     * {@link #events(OrcaAgentRuntime, OrcaAgentExecutionRequest)} or
     * {@link #executeAsync(OrcaAgentRuntime, OrcaAgentExecutionRequest, Consumer)} instead.
     *
     * @param listener
     *            the listener to register (must not be null)
     * @throws NullPointerException
     *             if {@code listener} is null
     */
    void addEventListener(Consumer<AgentExecutionEvent> listener) {
        eventEmitter.addListener(listener);
    }

    /**
     * Removes a previously registered listener.
     *
     * <p>
     * Removal is identity-based: only the first registered instance {@code ==} to {@code listener} is removed.
     *
     * <p>
     * Package-private: see {@link #addEventListener(Consumer)} for the rationale.
     *
     * @param listener
     *            the listener to remove (must not be null)
     * @return {@code true} if the listener was found and removed; {@code false} otherwise
     * @throws NullPointerException
     *             if {@code listener} is null
     */
    boolean removeEventListener(Consumer<AgentExecutionEvent> listener) {
        return eventEmitter.removeListener(listener);
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * Returns a cold, unicast publisher: the agent is executed on the first subscription. The publisher delivers every
     * emitted event (including a terminal {@link ExecutionCompleted} or {@link ExecutionError}) on the caller thread
     * and then calls {@link Flow.Subscriber#onComplete()}. Listeners registered via {@link #addEventListener(Consumer)}
     * continue to receive the same events in parallel.
     */
    @Override
    public Flow.Publisher<AgentExecutionEvent> events(OrcaAgentRuntime context, OrcaAgentExecutionRequest request) {
        Objects.requireNonNull(context, "context cannot be null");
        Objects.requireNonNull(request, "request cannot be null");
        return subscriber -> {
            Objects.requireNonNull(subscriber, "subscriber cannot be null");
            final Executor inlineExecutor = Runnable::run;
            try (SubmissionPublisher<AgentExecutionEvent> publisher = new SubmissionPublisher<>(inlineExecutor,
                    Flow.defaultBufferSize())) {
                publisher.subscribe(subscriber);
                final Consumer<AgentExecutionEvent> forwarder = publisher::submit;
                // H1: deliver events for THIS execution only — register on the turn's own scope sink (via the
                // per-execution execute overload), not the shared emitter, to avoid cross-session bleed.
                execute(context, request, forwarder);
            }
        };
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * Executes the agent synchronously on a fresh per-call single-thread executor, invoking {@code listener} once per
     * emitted event in wall-clock order. Exceptions thrown by {@code listener} are caught and logged; they do not
     * abort the execution or prevent subsequent events from being delivered.
     *
     * <p>
     * <b>Executor lifecycle:</b> each call allocates its own {@link ExecutorService} and shuts it down in
     * {@link CompletableFuture#whenComplete} to prevent single-thread-executor leaks when callers repeatedly invoke
     * {@code executeAsync}. The worker thread is a daemon, so a missed shutdown would not block JVM exit, but the
     * explicit {@code shutdown()} keeps the thread table clean across long-lived test runs and embedded hosts.
     */
    @Override
    public CompletionStage<OrcaAgentExecutionResult> executeAsync(OrcaAgentRuntime context,
            OrcaAgentExecutionRequest request, Consumer<AgentExecutionEvent> listener) {
        Objects.requireNonNull(context, "context cannot be null");
        Objects.requireNonNull(request, "request cannot be null");
        Objects.requireNonNull(listener, "listener cannot be null");
        final ExecutorService asyncExecutor = Executors.newSingleThreadExecutor(r -> {
            final Thread t = new Thread(r, "orca-executeAsync");
            t.setDaemon(true);
            return t;
        });
        return CompletableFuture.supplyAsync(() -> {
            // H1: deliver events for THIS execution only — the listener is registered on the turn's own scope sink
            // (via the per-execution execute overload), not the shared emitter, to avoid cross-session bleed.
            return execute(context, request, listener);
        }, asyncExecutor).whenComplete((result, error) -> asyncExecutor.shutdown());
    }

    // =================================================================================================================
    // PSTREAM-09: streaming integration
    // =================================================================================================================

    /**
     * PSTREAM-09: issues one LLM call using either the streaming or non-streaming gateway entry point.
     *
     * <p>
     * In non-streaming mode this is a thin delegate to {@link LlmCallGateway#sendMessage}. In streaming mode a
     * fresh {@link StreamingEventSink} is allocated per iteration and threaded to
     * {@link LlmCallGateway#sendMessageStreaming}; if the sink raises a {@link CancelledExecutionException} during
     * {@link LlmStreamChunk.Kind#TEXT_DELTA} checkpointing, the accumulated partial text is appended to the
     * conversation as a user-less assistant message so the next LLM call has an accurate history view, a terminal
     * {@link AssistantTextStreamCompleted} event carrying {@code finishReason="interrupted"} is emitted, and the
     * exception is rethrown so the outer ReAct loop routes into {@link #handleInterrupted}. If any other
     * {@link RuntimeException} escapes the gateway after at least one delta was emitted, a synthetic
     * {@code finishReason="error"} completion is emitted so UI consumers observe a terminal event for every started
     * stream; the exception is then rethrown so the ReAct loop's normal error path handles it.
     *
     * @param scope
     *            the active execution scope (must not be null)
     * @param iteration
     *            the 1-based iteration number currently executing
     * @param availableTools
     *            the tool definitions visible to the LLM for this iteration
     * @param cancellationSignal
     *            the turn-scoped cancellation signal polled from inside the streaming sink
     * @return the aggregated LLM response
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    private LlmResponse invokeGateway(ExecutionScope scope, ContextEngine contextEngine, ContextRequest contextRequest,
            ContextView view, int iteration, List<ToolDefinition> availableTools, CancellationSignal cancellationSignal,
            SignalBackedLlmCancellation llmCancellation) {
        try {
            return invokeGatewayOnce(scope, view, iteration, availableTools, cancellationSignal, llmCancellation);
        } catch (LlmPromptTooLongException e) {
            // Post-call prompt-too-long fallback. The context engine shrinks the view (the default engine drops the
            // oldest non-protected user message) and the call is retried once. If the engine cannot shrink it or the
            // retry itself fails, the original behaviour resumes — the exception propagates to the ReAct loop's error
            // path.
            final Optional<ContextView> recovered = contextEngine.recover(contextRequest, e);
            if (recovered.isEmpty()) {
                log.warn("Prompt-too-long recovery declined at iteration {}; rethrowing", iteration);
                throw e;
            }
            log.warn("Prompt-too-long recovery applied at iteration {}", iteration);
            return invokeGatewayOnce(scope, recovered.get(), iteration, availableTools, cancellationSignal,
                    llmCancellation);
        }
    }

    /**
     * Builds the {@link ContextRequest} of one iteration's LLM call. Carries no execution id: the main loop runs a
     * session's turn, so the buffer's session id is the identity a compaction's hooks are given.
     *
     * <p>
     * The request carries the turn's metadata without its call site ({@link LlmCallMetadata#withoutCallSite()}): the
     * active span's position, the principal and every tag the caller attached, so a compaction summary call nests in
     * the trace, is booked to the principal whose turn triggered it, and reaches the provider with the same routing
     * and policy tags as the turn's own calls. The principal is the turn's: the request's, which already won over one
     * in the caller's metadata when the turn's metadata was resolved. The gate runs before the iteration span opens,
     * so that position is the turn span. Component and feature stay the engine's: it merges with caller fields
     * winning, and the turn's {@code react-loop} feature would otherwise book the summary call.
     *
     * <p>
     * With tracing on the request also carries a {@link TracingCompactionObserver} over that same position, so a
     * compaction the engine attempts opens a COMPACTION span under the turn span — a preceding sibling of the
     * iteration it gates — and the summary LLM span nests under it. Tracing off, no observer is set and the request is
     * the one built before the observer existed. {@code recover} reuses the request and never reads the observer.
     */
    private ContextRequest contextRequest(ExecutionScope scope, boolean budgetForced, int iterationCount) {
        final ContextRequest.Builder request = ContextRequest.builder().transcriptBuffer(scope.transcriptBuffer)
                .model(scope.getAgent().getMetadata().getModel()).hookRegistry(scope.getHookRegistry())
                .executionEnvironment(scope.executionEnvironment).executionCancellation(scope.coordinator.getSignal())
                .caller(ContextCaller.builder().principal(scope.getPrincipal()).build()).budgetForced(budgetForced);
        final LlmCallMetadata turnMetadata = Spans.enrichSafely(scope.activeSpan, scope.llmCallMetadata);
        final Optional<LlmCallMetadata> carrier = Spans.traceCarrier(turnMetadata);
        final LlmCallMetadata callMetadata = turnMetadata.withoutCallSite();
        if (!callMetadata.isEmpty()) {
            request.callMetadata(callMetadata);
        }
        carrier.flatMap(position -> TracingCompactionObserver.under(tracer, position, tracePayloadPolicy,
                scope.coordinator.getSignal(), compactionSpanAttributes(iterationCount, budgetForced)))
                .ifPresent(request::compactionObserver);
        return request.build();
    }

    /** The attributes of a turn's COMPACTION span: the iteration it gates, and the budget hint only when it forced. */
    private static Map<String, String> compactionSpanAttributes(int iterationCount, boolean budgetForced) {
        final Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("iteration", String.valueOf(iterationCount));
        attributes.put("invokerType", InvokerType.MAIN_AGENT.name());
        if (budgetForced) {
            attributes.put("budgetForced", "true");
        }
        return attributes;
    }

    private LlmResponse invokeGatewayOnce(ExecutionScope scope, ContextView view, int iteration,
            List<ToolDefinition> availableTools, CancellationSignal cancellationSignal,
            SignalBackedLlmCancellation llmCancellation) {
        // TRACE-01: attribute this LLM call to the active span (the current ITERATION span, or the turn span outside
        // the loop). enrich(...) is a no-op under Tracer.noop(), so the metadata is unchanged when tracing is off.
        final LlmCallMetadata callMetadata = scope.activeSpan.enrich(scope.llmCallMetadata);
        if (!useStreaming) {
            try {
                return gateway.sendMessage(scope.systemPromptParts, view.getMessages(), availableTools,
                        scope.getAgent().getMetadata().getModel(), callMetadata, llmCancellation);
            } catch (LlmCallCancelledException e) {
                // Two sources can raise this on the blocking path: the gateway's pre-attempt short-circuit, and a
                // genuine in-flight abort — a cancellable token (isSupported()) makes the provider reroute the blocking
                // call through its streaming path, which owns a transport abort lever. Both translate to
                // CancelledExecutionException so the ReAct loop unwinds through handleInterrupted like every other
                // cancellation.
                throw toCancelledExecution(cancellationSignal, e);
            }
        }

        // Streaming-tool overlap: re-arm eager dispatch for this attempt. On a prompt-too-long re-issue the same
        // per-iteration scheduler is reused, so this cancels any leftover futures from the discarded attempt and clears
        // the poison/disabled flags before the fresh stream starts. Null when overlap is off.
        final StreamingToolScheduler scheduler = scope.streamingToolScheduler;
        if (scheduler != null) {
            scheduler.resetForNewAttempt();
        }

        final StreamingEventSink sink = new StreamingEventSink(scope, iteration, cancellationSignal, scheduler);
        try {
            final LlmStreamTarget streamTarget = LlmStreamTarget.builder().options(streamingOptions).sink(sink)
                    .retryListener(sink::onRetry).build();
            return gateway.sendMessageStreaming(scope.systemPromptParts, view.getMessages(), availableTools,
                    scope.getAgent().getMetadata().getModel(), callMetadata, streamTarget, llmCancellation);
        } catch (CancelledExecutionException e) {
            // The turn is being cancelled mid-stream — drop any eager tool work (side-effect-free, so safe to
            // discard) before preserving the streamed prefix.
            if (scheduler != null) {
                scheduler.cancelAll();
            }
            final String partial = sink.peekText();
            if (!partial.isEmpty()) {
                // Preserve the streamed prefix so the final session snapshot and any follow-up LLM call carry
                // exactly what the user saw. Tool uses are intentionally empty — a mid-stream cancel cannot complete
                // a tool_call.
                scope.transcriptBuffer.addMessage(Message.assistant(partial, List.of()));
            }
            sink.emitInterruptedCompletion();
            throw e;
        } catch (LlmCallCancelledException e) {
            // LLM-CANCEL: the provider actively aborted the HTTP stream because the turn signal tripped (distinct from
            // the sink-checkpoint CancelledExecutionException path above — this fires when close() wins the race).
            // Treat it identically: drop eager tool work, preserve the streamed prefix, emit an interrupted completion,
            // then translate to CancelledExecutionException so the ReAct loop routes into handleInterrupted.
            if (scheduler != null) {
                scheduler.cancelAll();
            }
            final String partial = sink.peekText();
            if (!partial.isEmpty()) {
                scope.transcriptBuffer.addMessage(Message.assistant(partial, List.of()));
            }
            sink.emitInterruptedCompletion();
            throw toCancelledExecution(cancellationSignal, e);
        } catch (RuntimeException e) {
            // Unexpected provider failure (or a prompt-too-long rethrow) after deltas were emitted: drop eager tool
            // work and close the stream with a synthetic "error" completion so UI consumers see a terminal event for
            // every started stream, then rethrow to the ReAct loop's normal error path (or invokeGateway's
            // prompt-too-long recovery, which re-arms via resetForNewAttempt above on the retry).
            if (scheduler != null) {
                scheduler.cancelAll();
            }
            sink.emitErrorCompletion();
            throw e;
        }
    }

    /**
     * Maps a provider/gateway {@link LlmCallCancelledException} onto the turn's {@link CancelledExecutionException},
     * carrying the {@link InterruptReason} recorded on the signal so downstream observability sees the true cause. The
     * original llm-side exception is attached as a suppressed exception for diagnostics. The signal is expected to be
     * tripped whenever this exception is produced; {@link InterruptReason#USER_SIGINT} is a defensive fallback.
     *
     * @param cancellationSignal
     *            the turn's signal, read for its trip reason
     * @param cause
     *            the llm-side cancellation exception being translated
     * @return the mapped {@link CancelledExecutionException} to throw into the ReAct loop
     */
    private static CancelledExecutionException toCancelledExecution(CancellationSignal cancellationSignal,
            LlmCallCancelledException cause) {
        final CancelledExecutionException mapped = new CancelledExecutionException(
                cancellationSignal.getReason().orElse(InterruptReason.USER_SIGINT));
        mapped.addSuppressed(cause);
        return mapped;
    }

    @Override
    public String toString() {
        // getProviderName() is the vendor alone since #45, so the model has to be recomposed here or someone at a
        // debugger sees only "OpenAI". The segment is dropped rather than filled with a placeholder when the client
        // reports no default model: a router or a recorded fixture legitimately has none.
        final LlmClient client = gateway.getClient();
        return "OrcaAgentExecutor{" + "provider='" + client.getProviderName() + '\''
                + client.getDefaultModelName().map(model -> ", model='" + model + '\'').orElse("") + '}';
    }

    /**
     * PSTREAM-09: per-iteration streaming sink. Bridges {@link LlmStreamChunk}s delivered by the gateway into
     * {@link AssistantTextDelta} / {@link AssistantReasoningDelta} / {@link AssistantTextStreamCompleted} /
     * {@link AssistantTextStreamReset} events, while mirroring the text into a {@link ChunkAggregator} so
     * {@link #peekText()} exposes the prefix already shown to the user in the event of a mid-stream cancel.
     *
     * <p>
     * The reasoning channel is deliberately absent from {@link #peekText()}: the aggregator keeps it in a second
     * buffer, so a mid-stream cancel commits the assistant's answer to the transcript and never its deliberation.
     * The two channels carry <em>separate</em> chunk-index sequences, both reset together on
     * {@link #onRetry(int, int, String)} — sharing one would leave holes in the text sequence and break the ordering
     * contract {@link AssistantTextDelta#getChunkIndex()} documents.
     *
     * <p>
     * Lifecycle:
     * <ul>
     * <li>One aggregator per attempt. On {@link #onRetry(int, int, String)} the slot is swapped for a fresh
     * aggregator and the per-attempt chunk counter is reset, ensuring {@link AssistantTextDelta#getChunkIndex()} is
     * monotonic within each attempt and starts at {@code 0} on the upcoming one.</li>
     * <li>Exactly one {@link AssistantTextStreamCompleted} per attempt — emitted either from the terminal
     * {@code STREAM_END} chunk or, on mid-stream cancel, via {@link #emitInterruptedCompletion()}.</li>
     * <li>A successful call receives its {@code STREAM_END} chunk through {@link #accept(LlmStreamChunk)} and
     * {@code emitInterruptedCompletion()} is <b>not</b> invoked on that path.</li>
     * </ul>
     */
    private final class StreamingEventSink implements LlmStreamSink {

        private final ExecutionScope scope;
        private final int iteration;
        private final CancellationSignal cancellationSignal;
        private final StreamingToolScheduler streamingToolScheduler;
        private ChunkAggregator aggregator;
        private int nextChunkIndex;
        private int nextReasoningChunkIndex;
        private boolean completionEmitted;

        StreamingEventSink(ExecutionScope scope, int iteration, CancellationSignal cancellationSignal,
                StreamingToolScheduler streamingToolScheduler) {
            this.scope = Objects.requireNonNull(scope, "scope");
            this.iteration = iteration;
            this.cancellationSignal = Objects.requireNonNull(cancellationSignal, "cancellationSignal");
            // Nullable by design: null when streaming-tool overlap is off. A null scheduler simply ignores
            // TOOL_USE_READY chunks (which providers still emit), so overlap-off streaming is unchanged.
            this.streamingToolScheduler = streamingToolScheduler;
            this.aggregator = new ChunkAggregator();
            this.nextChunkIndex = 0;
            this.nextReasoningChunkIndex = 0;
            this.completionEmitted = false;
        }

        @Override
        public void accept(LlmStreamChunk chunk) {
            Objects.requireNonNull(chunk, "chunk");
            aggregator.accept(chunk);
            switch (chunk.getKind()) {
                case TEXT_DELTA -> {
                    final String delta = chunk.getTextDelta().orElseThrow();
                    scope.eventDispatcher.emitAssistantTextDelta(iteration, delta, nextChunkIndex++);
                    // Honour a trip landed during streaming. Throws CancelledExecutionException out of the
                    // provider's stream loop; invokeGateway catches it, preserves the partial prefix, and rethrows.
                    cancellationSignal.checkpoint();
                }
                case REASONING_DELTA -> {
                    // Deliberation, not answer. Emitted on its own event and its own index sequence, and never fed
                    // into the text buffer peekText() reads — see the aggregator.
                    //
                    // No cancellation checkpoint here, deliberately, and the reason has to be the abort lever rather
                    // than the next chunk: a long deliberation is exactly the case this channel exists for, so "the
                    // next text delta follows closely" is the one thing it does not promise. What does hold is that
                    // both providers register a per-call transport abort with cancellation.onCancel before the
                    // request is sent (AnthropicLlmClient, OpenAILlmClient), so a trip during a reasoning-only window
                    // cuts the HTTP transport from the interrupting thread, the consumer's blocked read fails, and the
                    // call unwinds as LlmCallCancelledException — the same preserve-the-prefix arm a checkpoint here
                    // would have reached, one exception later.
                    final String delta = chunk.getReasoningDelta().orElseThrow();
                    scope.eventDispatcher.emitAssistantReasoningDelta(iteration, delta, nextReasoningChunkIndex++);
                }
                case TOOL_USE_READY -> {
                    // Streaming-tool overlap: a tool_use block finished streaming. Hand it to the scheduler so a
                    // side-effect-free tool starts executing now, overlapping the remaining token stream. No lifecycle
                    // event is emitted here — onStarted/onCompleted fire at harvest in input order, keeping the event
                    // stream identical to the non-overlap path. Providers emit this chunk regardless of overlap config,
                    // so a null scheduler (overlap off) correctly ignores it.
                    if (streamingToolScheduler != null) {
                        streamingToolScheduler.onToolUseReady(chunk.getToolUse().orElseThrow());
                    }
                }
                case STREAM_END -> {
                    final TokenUsage tokenUsage = chunk.getTokenUsage().orElse(null);
                    final String finishReason = chunk.getFinishReason().orElse(null);
                    scope.eventDispatcher.emitAssistantTextStreamCompleted(iteration, aggregator.peekText().length(),
                            tokenUsage, finishReason);
                    completionEmitted = true;
                }
                default -> throw new IllegalStateException("Unknown chunk kind: " + chunk.getKind());
            }
        }

        /**
         * Gateway callback invoked between discarded attempts. Swaps the aggregator and emits the reset event so the
         * caller can clear any rendered prefix before the next attempt's chunks arrive.
         */
        void onRetry(int previousAttemptIndex, int nextAttemptIndex, String reason) {
            // Streaming-tool overlap: the previous attempt is being discarded — cancel and drop its eager tool
            // work so nothing from it is harvested, and keep eager off for the remainder of this streaming call (a
            // fresh invokeGatewayOnce re-arms via resetForNewAttempt). The retried attempt's tools then run on the
            // ordinary harvest path. Safe because eager tools are side-effect-free.
            if (streamingToolScheduler != null) {
                streamingToolScheduler.disableForRetry();
            }
            scope.eventDispatcher.emitAssistantTextStreamReset(iteration, previousAttemptIndex, nextAttemptIndex,
                    reason);
            this.aggregator = new ChunkAggregator();
            this.nextChunkIndex = 0;
            this.nextReasoningChunkIndex = 0;
            this.completionEmitted = false;
        }

        /** @return the accumulated assistant text for the current attempt; never null. */
        String peekText() {
            return aggregator.peekText();
        }

        /**
         * Emits the synthetic "interrupted" completion event when a mid-stream cancel aborts the call before
         * STREAM_END is observed. No-op if a completion event has already been emitted for the current attempt.
         */
        void emitInterruptedCompletion() {
            if (completionEmitted) {
                return;
            }
            scope.eventDispatcher.emitAssistantTextStreamCompleted(iteration, aggregator.peekText().length(), null,
                    "interrupted");
            completionEmitted = true;
        }

        /**
         * Emits a synthetic {@code finishReason="error"} completion when the gateway raises an unexpected
         * {@link RuntimeException} after deltas have already been emitted. No-op if no deltas were emitted on the
         * current attempt (UI never observed a stream start) or if a completion has already been emitted.
         *
         * <p>
         * "Deltas" means either channel: an attempt that streamed only reasoning and then failed has started a
         * stream the subscriber is rendering, so it needs the close as much as a text-only one does.
         */
        void emitErrorCompletion() {
            if (completionEmitted || (nextChunkIndex == 0 && nextReasoningChunkIndex == 0)) {
                return;
            }
            scope.eventDispatcher.emitAssistantTextStreamCompleted(iteration, aggregator.peekText().length(), null,
                    "error");
            completionEmitted = true;
        }
    }

    /**
     * Bundles the per-execution state that flows through the execution pipeline.
     *
     * <p>
     * Introduced to reduce method parameter counts. One instance per execution — never shared across turns, which is
     * what lets the mutable half below exist at all.
     *
     * <p>
     * The fields split in two, and the split is the contract:
     * <ul>
     * <li><b>{@code final}</b> — the collaborators and per-execution values fixed once (the six constructor parameters,
     * plus {@link #startTime}, {@link #artifactCollector}, {@link #compactionEvents} and {@link #eventSink}, which the
     * sole call site always derived here anyway). Note that {@code final} bounds the <i>reference</i>, not the object:
     * {@code artifactCollector} and {@code compactionEvents} are mutated throughout the execution.
     * <li><b>mutable</b> — {@link #eventDispatcher}, {@link #costSummary}, {@link #activeSpan},
     * {@link #streamingToolScheduler} and {@link #interruptConsumed} are assigned or reassigned after construction.
     * Each carries its own javadoc stating when it is written and by whom; those are the authority, not this list.
     * </ul>
     *
     * <p>
     * Thread-safety follows from that split rather than from any lock: the pipeline writes the mutable fields from the
     * execution thread, so the two that a parallel-tool worker thread may read concurrently ({@code activeSpan},
     * {@code interruptConsumed}) are {@code volatile}. A new mutable field readable off the execution thread needs the
     * same treatment.
     */
    private static class ExecutionScope {
        final OrcaAgentRuntime agentRuntime;
        final OrcaAgentExecutionRequest executionRequest;
        final TranscriptBuffer transcriptBuffer;
        final SystemPromptParts systemPromptParts;
        final LlmCallMetadata llmCallMetadata;
        // Defaults captured at scope construction — the sole call site always passed Instant.now() / a fresh
        // ArtifactCollector, so they are initialized here rather than threaded through the constructor.
        final Instant startTime = Instant.now();
        final ArtifactCollector artifactCollector = new ArtifactCollector();
        final BudgetTracker budgetTracker;
        final List<CompactionMetadata> compactionEvents = new ArrayList<>();

        /**
         * The execution's environment, resolved once at the top of {@code execute()} before prompt assembly. Published
         * to tools under the write-once {@code EXECUTION_ENVIRONMENT} key by both context-building sites.
         */
        final ExecutionEnvironment executionEnvironment;

        /**
         * H1: per-execution event sink. The streaming surfaces ({@link #events} / {@link #executeAsync}) register
         * their listener HERE rather than on the executor-wide shared {@code eventEmitter}, so an agent-scoped
         * executor that serves multiple concurrent sessions never fans one turn's token/tool events out to
         * another turn's subscriber. Global observers registered via {@link #addEventListener} still receive every
         * execution's events through the shared emitter (their documented, opt-in cross-execution contract).
         */
        final EventEmitter eventSink = new EventEmitter();

        /**
         * Per-turn emitter of {@link AgentExecutionEvent}s to both the shared emitter and {@link #eventSink}. Assigned
         * once in {@code execute()} after the scope is built and before the first event is emitted.
         */
        AgentEventDispatcher eventDispatcher;

        /**
         * Per-model estimated cost accumulated across this execution's LLM calls. Reassigned functionally each
         * iteration ({@code costSummary = costSummary.record(...)}) since {@link CostSummary} is immutable, and
         * attached once to the result at the {@code execute()} choke point. Starts empty (zero cost) so the field is
         * safe even when no cost estimator is wired.
         */
        CostSummary costSummary = CostSummary.empty();

        /**
         * The turn's usage-quota guard. Assigned once in {@code execute()} right after the scope is built, before
         * anything reads it; the disabled guard until then. Published to tools under {@code QUOTA_GUARD} so every
         * fork of the turn shares it.
         */
        QuotaGuard quotaGuard = QuotaGuard.disabled();

        /**
         * TRACE-01: the span that downstream LLM/tool calls attach under. Set to the turn span after construction, then
         * swapped to the current ITERATION span for the duration of each iteration (restored in a finally). Volatile
         * because parallel tools read it on worker threads.
         */
        volatile Tracer.Span activeSpan = Tracer.noop().startRoot("", SpanType.TURN, "uninitialized", Map.of());

        /**
         * Task ids of the background-subagent completion notifications the last iteration tail drained into the
         * conversation, until an iteration reads them. Filled by {@code injectQueuedMessages}, recorded and cleared by
         * the next iteration's span annotation; what is left at turn end goes on the TURN span as unread. Touched only
         * on the execution thread.
         */
        final List<String> receivedTaskIdsAwaitingRead = new ArrayList<>();

        /**
         * Streaming-tool overlap (design §11.2): the per-iteration eager-tool scheduler, or {@code null} when
         * overlap is off (non-streaming, parallelism disabled, or the {@code streamingOverlap} opt-in unset). Assigned
         * before each iteration's LLM call and consumed by {@link #executeToolUses}; discarded on suspend / cancel. Not
         * shared across iterations — a fresh instance (or {@code null}) is installed each iteration.
         */
        StreamingToolScheduler streamingToolScheduler;

        /**
         * The turn's interrupt coordinator. Assigned once in {@code runTurn}, before the OnStart hooks fire and
         * before anything else reads the scope, and closed by {@code runTurn} when the turn's flow returns — for a
         * slash-command turn, before the command flow starts. Its signal is what the turn's hooks and the ReAct loop's
         * tools are tied to; the command flow hands its tools a coordinator of its own.
         */
        InterruptCoordinator coordinator;

        /**
         * Interrupt-flag hygiene: latched once a finalisation point consumed a live thread interrupt (see
         * {@code consumeLingeringInterrupt}). {@code execute()}'s finally reads it to decide whether the caller's
         * cancellation request still has to be re-armed on the way out — without the latch, an earlier consumption in
         * {@code invokeOnStop} would make the flag look like it was never set. Volatile so the latch is visible
         * whichever thread finalised the turn.
         */
        volatile boolean interruptConsumed;

        ExecutionScope(OrcaAgentRuntime agentRuntime, OrcaAgentExecutionRequest executionRequest,
                TranscriptBuffer transcriptBuffer, SystemPromptParts systemPromptParts, LlmCallMetadata llmCallMetadata,
                BudgetTracker budgetTracker, ExecutionEnvironment executionEnvironment) {
            this.agentRuntime = agentRuntime;
            this.executionEnvironment = executionEnvironment;
            this.executionRequest = executionRequest;
            this.transcriptBuffer = transcriptBuffer;
            this.systemPromptParts = systemPromptParts;
            this.llmCallMetadata = llmCallMetadata;
            this.budgetTracker = budgetTracker;
        }

        Agent getAgent() {
            return agentRuntime.getAgent();
        }

        Principal getPrincipal() {
            return executionRequest.getPrincipal().orElse(null);
        }

        Map<String, Object> getExecutionAttributes() {
            return executionRequest.getExecutionAttributes();
        }

        HookRegistry getHookRegistry() {
            return agentRuntime.getHookRegistry();
        }

        ToolRegistry getToolRegistry() {
            return agentRuntime.getToolRegistry();
        }
    }

}
