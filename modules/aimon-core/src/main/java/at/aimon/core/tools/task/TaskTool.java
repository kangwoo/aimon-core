package at.aimon.core.tools.task;

import static at.aimon.core.tools.ToolContextKeys.AGENT_RUNTIME_ID;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.Constants;
import at.aimon.core.agent.interrupt.CancellationSignal;
import at.aimon.core.agent.interrupt.InterruptBehavior;
import at.aimon.core.agent.interrupt.NoopCancellationSignal;
import at.aimon.core.agent.interrupt.Terminator;
import at.aimon.core.agent.interrupt.TerminatorRegistrar;
import at.aimon.core.agent.queue.MessageQueueManager;
import at.aimon.core.agent.session.transcript.SessionSnapshot;
import at.aimon.core.agent.stream.AgentExecutionEvent;
import at.aimon.core.agent.tool.AbstractTool;
import at.aimon.core.agent.tool.ConcurrencyBehavior;
import at.aimon.core.agent.tool.DataReach;
import at.aimon.core.agent.tool.InterruptToolKeys;
import at.aimon.core.agent.tool.ToolCategories;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolContextEnricher;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolRegistry;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.base.Principal;
import at.aimon.core.hook.HookRegistry;
import at.aimon.core.knowledge.KnowledgeScope;
import at.aimon.core.knowledge.KnowledgeStore;
import at.aimon.core.llm.DynamicToolDefinitionProvider;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.subagent.Subagent;
import at.aimon.core.subagent.SubagentExecutionManager;
import at.aimon.core.subagent.SubagentExecutionPolicy;
import at.aimon.core.subagent.SubagentExecutionPolicyResolver;
import at.aimon.core.subagent.SubagentLaunchContext;
import at.aimon.core.subagent.SubagentPolicyCapability;
import at.aimon.core.subagent.SubagentRegistry;
import at.aimon.core.subagent.SubagentResultTruncation;
import at.aimon.core.subagent.exception.SubagentNotFoundException;
import at.aimon.core.subagent.execution.SubagentExecutionResult;
import at.aimon.core.subagent.execution.SubagentOutcomePayload;
import at.aimon.core.subagent.execution.SubagentResultFormatter;
import at.aimon.core.subagent.task.ResumableSession;
import at.aimon.core.subagent.task.ScopedSessionSnapshotStore;
import at.aimon.core.subagent.task.SessionSnapshotStore;
import at.aimon.core.subagent.task.TaskOutputStore;
import at.aimon.core.subagent.task.TaskResultStore;
import at.aimon.core.tools.CallerAllowedTools;
import at.aimon.core.tools.CallerProgrammatic;
import at.aimon.core.tools.ExecutionEnvironmentAccess;
import at.aimon.core.tools.ForkAccess;
import at.aimon.core.tools.HookRegistryAccess;
import at.aimon.core.tools.InvokingSessionAccess;
import at.aimon.core.tools.ToolContextKeys;

/**
 * Tool for launching specialized subagents to handle complex, multi-step tasks.
 *
 * <p>
 * The Task tools enables parallel execution of independent tasks by spawning specialized subagents. Each subagent type
 * has specific capabilities and tools available to it.
 *
 * <p>
 * Features:
 *
 * <ul>
 * <li>Multiple subagent types (general-purpose, Explore, Plan, etc.)
 * <li>Autonomous execution with clear prompts
 * <li>Per-run model override (a model id the configured provider serves, sent as written)
 * <li>Background execution support
 * <li>Resume capability for continuing a previous run
 * </ul>
 *
 * <p>
 * Thread-safe as long as SubagentRegistry and SubagentExecutor are thread-safe.
 *
 * <p>
 * Example usage:
 *
 * <pre>
 * {
 *     &#64;code
 *     SubagentRegistry registry = new DefaultSubagentRegistry(repository, parser);
 *     SubagentExecutionManager executionManager = new DefaultSubagentExecutionManager(llmClient, toolExecutionManager,
 *             hookExecutionManager);
 *     Tool taskTool = new TaskTool(defaultModel, registry, toolRegistry, hookRegistry, executionManager);
 *
 *     ToolContext context = ToolContext.empty();
 *
 *     // Launch a subagent
 *     ToolInput input = ToolInput
 *             .of(Map.of("subagent_name", "Explore", "prompt", "Find all authentication-related files in the codebase",
 *                     "description", "Find auth files"));
 *     ToolResult result = taskTool.execute(input, context);
 * }
 * </pre>
 */
public class TaskTool extends AbstractTool {

    public static final String TOOL_NAME = "Task";

    private static final Logger log = LoggerFactory.getLogger(TaskTool.class);

    /**
     * The {@code model} parameter's description. It names no model on purpose: this tool does not know the configured
     * provider, the value reaches the request as written (no alias is resolved), and it wins over the subagent's own
     * model — so any name listed here would be sent to a provider that may not serve it.
     */
    private static final String MODEL_DESCRIPTION = "Optional model id for this run only. It is sent to the configured"
            + " provider exactly as written - no alias is resolved - and it overrides the subagent's own model. Leave"
            + " it out unless you were given a specific model id: the run then uses the subagent's model, or the main"
            + " agent's when the subagent names none.";

    private final LlmModel defaultModel;
    private final SubagentRegistry subagentRegistry;
    private final ToolRegistry toolRegistry;
    private final HookRegistry hookRegistry;

    private final SubagentExecutionManager subagentExecutionManager;
    private final List<ToolContextEnricher> toolContextEnrichers;
    private final TaskOutputStore taskOutputStore;
    private final SessionSnapshotStore sessionSnapshotStore;
    private final TaskResultStore taskResultStore;
    private final SubagentExecutionPolicyResolver executionPolicyResolver;

    /**
     * Creates a TaskTool without tool-context enrichers (backward-compatible overload).
     *
     * @param defaultModel
     *            the default model for spawned subagents (must not be null)
     * @param subagentRegistry
     *            the subagent registry (must not be null)
     * @param toolRegistry
     *            the tool registry available to subagents (must not be null)
     * @param hookRegistry
     *            the hook registry (must not be null)
     * @param subagentExecutionManager
     *            the subagent execution manager (must not be null)
     */
    public TaskTool(LlmModel defaultModel, SubagentRegistry subagentRegistry, ToolRegistry toolRegistry,
            HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager) {
        this(defaultModel, subagentRegistry, toolRegistry, hookRegistry, subagentExecutionManager, List.of());
    }

    /**
     * Creates a TaskTool that forwards the supplied tool-context enrichers into spawned subagents so subagent tools
     * receive the same module-supplied context keys as the main-agent tools (backward-compatible overload without a
     * task output store).
     *
     * @param defaultModel
     *            the default model for spawned subagents (must not be null)
     * @param subagentRegistry
     *            the subagent registry (must not be null)
     * @param toolRegistry
     *            the tool registry available to subagents (must not be null)
     * @param hookRegistry
     *            the hook registry (must not be null)
     * @param subagentExecutionManager
     *            the subagent execution manager (must not be null)
     * @param toolContextEnrichers
     *            the enrichers to forward (nullable; treated as empty when absent)
     */
    public TaskTool(LlmModel defaultModel, SubagentRegistry subagentRegistry, ToolRegistry toolRegistry,
            HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager,
            List<ToolContextEnricher> toolContextEnrichers) {
        this(defaultModel, subagentRegistry, toolRegistry, hookRegistry, subagentExecutionManager, toolContextEnrichers,
                null);
    }

    /**
     * Creates a TaskTool that additionally forwards a {@link TaskOutputStore} into background subagents so their live
     * progress log is recorded and can be tailed via the {@code AgentOutput} tool (backward-compatible overload without
     * a session snapshot store, so {@code resume} stays disabled).
     *
     * @param defaultModel
     *            the default model for spawned subagents (must not be null)
     * @param subagentRegistry
     *            the subagent registry (must not be null)
     * @param toolRegistry
     *            the tool registry available to subagents (must not be null)
     * @param hookRegistry
     *            the hook registry (must not be null)
     * @param subagentExecutionManager
     *            the subagent execution manager (must not be null)
     * @param toolContextEnrichers
     *            the enrichers to forward (nullable; treated as empty when absent)
     * @param taskOutputStore
     *            the task output store for background live-output streaming (nullable; background tasks stream to a
     *            no-op sink when absent)
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public TaskTool(LlmModel defaultModel, SubagentRegistry subagentRegistry, ToolRegistry toolRegistry,
            HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager,
            List<ToolContextEnricher> toolContextEnrichers, TaskOutputStore taskOutputStore) {
        this(defaultModel, subagentRegistry, toolRegistry, hookRegistry, subagentExecutionManager, toolContextEnrichers,
                taskOutputStore, null);
    }

    /**
     * Creates a TaskTool that additionally forwards a {@link SessionSnapshotStore} so a finished subagent's
     * transcript is persisted by {@code taskId} and can be continued with {@code resume=<taskId>}.
     *
     * @param defaultModel
     *            the default model for spawned subagents (must not be null)
     * @param subagentRegistry
     *            the subagent registry (must not be null)
     * @param toolRegistry
     *            the tool registry available to subagents (must not be null)
     * @param hookRegistry
     *            the hook registry (must not be null)
     * @param subagentExecutionManager
     *            the subagent execution manager (must not be null)
     * @param toolContextEnrichers
     *            the enrichers to forward (nullable; treated as empty when absent)
     * @param taskOutputStore
     *            the task output store for background live-output streaming (nullable; background tasks stream to a
     *            no-op sink when absent)
     * @param sessionSnapshotStore
     *            the session snapshot store enabling resume (nullable; when absent a {@code resume} request is
     *            rejected and no snapshot is persisted)
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public TaskTool(LlmModel defaultModel, SubagentRegistry subagentRegistry, ToolRegistry toolRegistry,
            HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager,
            List<ToolContextEnricher> toolContextEnrichers, TaskOutputStore taskOutputStore,
            SessionSnapshotStore sessionSnapshotStore) {
        this(defaultModel, subagentRegistry, toolRegistry, hookRegistry, subagentExecutionManager, toolContextEnrichers,
                taskOutputStore, sessionSnapshotStore, null);
    }

    /**
     * Creates a TaskTool that additionally forwards a {@link TaskResultStore}, so a background subagent's final result
     * is persisted by {@code taskId} and the {@code AgentOutput} tool can serve it from the store instead of from a
     * node-local future — which is what lets a task launched here be collected on another node, or after a restart.
     *
     * @param defaultModel
     *            the default model for spawned subagents (must not be null)
     * @param subagentRegistry
     *            the subagent registry (must not be null)
     * @param toolRegistry
     *            the tool registry available to subagents (must not be null)
     * @param hookRegistry
     *            the hook registry (must not be null)
     * @param subagentExecutionManager
     *            the subagent execution manager (must not be null)
     * @param toolContextEnrichers
     *            the enrichers to forward (nullable; treated as empty when absent)
     * @param taskOutputStore
     *            the task output store for background live-output streaming (nullable; background tasks stream to a
     *            no-op sink when absent)
     * @param sessionSnapshotStore
     *            the session snapshot store enabling resume (nullable; when absent a {@code resume} request is
     *            rejected and no snapshot is persisted)
     * @param taskResultStore
     *            the task result store (nullable; when absent a finished background task keeps no retrievable result)
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public TaskTool(LlmModel defaultModel, SubagentRegistry subagentRegistry, ToolRegistry toolRegistry,
            HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager,
            List<ToolContextEnricher> toolContextEnrichers, TaskOutputStore taskOutputStore,
            SessionSnapshotStore sessionSnapshotStore, TaskResultStore taskResultStore) {
        this(defaultModel, subagentRegistry, toolRegistry, hookRegistry, subagentExecutionManager, toolContextEnrichers,
                taskOutputStore, sessionSnapshotStore, taskResultStore, SubagentExecutionPolicyResolver.none());
    }

    /**
     * Creates a TaskTool that launches every subagent under the trusted policy {@code executionPolicyResolver} supplies
     * for its name ({@link SubagentExecutionPolicy}). The policy comes from code and only from code: nothing in the
     * {@code Task} input reaches it, so a model cannot raise a limit by what it writes, and the subagent definition the
     * name resolves to cannot either. A name the resolver has no policy for launches exactly as before.
     *
     * <p>
     * A policy is checked against what the execution manager enforces before anything is spawned; a launch whose
     * policy uses a limit the manager cannot enforce is refused rather than run unbounded.
     *
     * @param defaultModel
     *            the default model for spawned subagents (must not be null)
     * @param subagentRegistry
     *            the subagent registry (must not be null)
     * @param toolRegistry
     *            the tool registry available to subagents (must not be null)
     * @param hookRegistry
     *            the hook registry (must not be null)
     * @param subagentExecutionManager
     *            the subagent execution manager (must not be null)
     * @param toolContextEnrichers
     *            the enrichers to forward (nullable; treated as empty when absent)
     * @param taskOutputStore
     *            the task output store for background live-output streaming (nullable)
     * @param sessionSnapshotStore
     *            the session snapshot store enabling resume (nullable)
     * @param taskResultStore
     *            the task result store (nullable)
     * @param executionPolicyResolver
     *            the trusted policies (must not be null; {@link SubagentExecutionPolicyResolver#none()} for none)
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public TaskTool(LlmModel defaultModel, SubagentRegistry subagentRegistry, ToolRegistry toolRegistry,
            HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager,
            List<ToolContextEnricher> toolContextEnrichers, TaskOutputStore taskOutputStore,
            SessionSnapshotStore sessionSnapshotStore, TaskResultStore taskResultStore,
            SubagentExecutionPolicyResolver executionPolicyResolver) {
        super(new DynamicToolDefinitionProvider(TOOL_NAME, ToolCategories.EXECUTION,
                () -> buildDescription(Objects.requireNonNull(subagentRegistry, "Subagent registry cannot be null")),
                createInputSchema()));
        this.defaultModel = Objects.requireNonNull(defaultModel, "Default model config cannot be null");
        this.subagentRegistry = Objects.requireNonNull(subagentRegistry, "Subagent registry cannot be null");
        this.toolRegistry = Objects.requireNonNull(toolRegistry, "Tool registry bundle cannot be null");
        this.hookRegistry = Objects.requireNonNull(hookRegistry, "Hook registry cannot be null");
        this.subagentExecutionManager = Objects.requireNonNull(subagentExecutionManager,
                "Subagent execution manager cannot be null");
        this.toolContextEnrichers = toolContextEnrichers != null ? List.copyOf(toolContextEnrichers) : List.of();
        this.taskOutputStore = taskOutputStore;
        this.sessionSnapshotStore = sessionSnapshotStore;
        this.taskResultStore = taskResultStore;
        this.executionPolicyResolver = Objects.requireNonNull(executionPolicyResolver,
                "Execution policy resolver cannot be null");
    }

    /**
     * Declares {@link InterruptBehavior#EXTERNALLY_TERMINATED} so the parent executor hands this tool a
     * {@link TerminatorRegistrar}. For the synchronous (foreground) launch path the tool registers a
     * {@code Thread.currentThread()::interrupt} terminator so a parent-initiated cancel breaks the in-flight subagent
     * call instead of waiting for it to finish. Cooperative cancellation is additionally wired by forwarding the
     * parent's {@link CancellationSignal} into the subagent (see {@link #execute(ToolInput, ToolContext)}).
     *
     * @return {@link InterruptBehavior#EXTERNALLY_TERMINATED}
     */
    @Override
    public InterruptBehavior getInterruptBehavior() {
        return InterruptBehavior.EXTERNALLY_TERMINATED;
    }

    /**
     * Declares {@link ConcurrencyBehavior#DEDICATED_THREAD}: several foreground subagents of one batch may run at once,
     * but each needs a thread of its own that is never reused. The foreground path registers a
     * {@code Thread.currentThread()::interrupt} terminator, and that interrupt can arrive after the subagent returned;
     * on a dedicated thread it dies with the thread instead of landing on a pooled worker's next task.
     *
     * <p>
     * The batch gate treats this like {@link ConcurrencyBehavior#SEQUENTIAL}, so without a
     * {@code DedicatedThreadDispatcher} installed (the default) every {@code Task} call still runs in order on the
     * calling thread.
     *
     * @return {@link ConcurrencyBehavior#DEDICATED_THREAD}
     */
    @Override
    public ConcurrencyBehavior getConcurrencyBehavior() {
        return ConcurrencyBehavior.DEDICATED_THREAD;
    }

    /**
     * Builds the tools description including available subagents. A definition marked
     * {@linkplain at.aimon.core.subagent.SubagentMetadata#isHidden() hidden} is left out: it is registered to be looked
     * up by name (a {@code Workflow} role, a GraalJS {@code agentType}), not to be offered to the model.
     *
     * @param registry
     *            The subagent registry
     * @return The complete tools description with available subagents
     */
    private static String buildDescription(SubagentRegistry registry) {
        Objects.requireNonNull(registry, "Subagent registry cannot be null");

        final StringBuilder desc = new StringBuilder();
        desc.append("Launch specialized subagents that autonomously handle complex, multi-step tasks. ");
        desc.append("Each subagent has specific capabilities and tools. ");
        desc.append("The subagent will work independently and return results when complete.")
                .append(Constants.DOUBLE_NEWLINE);

        final List<Subagent> subagents = visibleSubagents(registry);
        if (!subagents.isEmpty()) {
            desc.append("<available_subagents>").append(Constants.NEWLINE);
            for (Subagent subagent : subagents) {
                desc.append("- ").append(subagent.getName()).append(": ")
                        .append(subagent.getMetadata().getDescription());
                final String whenToUse = subagent.getMetadata().getWhenToUse();
                if (whenToUse != null && !whenToUse.isBlank()) {
                    desc.append(" (Use when: ").append(whenToUse).append(")");
                }
                desc.append(Constants.NEWLINE);
            }
            desc.append("</available_subagents>").append(Constants.NEWLINE);
        } else {
            desc.append("(No subagents currently available)");
        }

        return desc.toString();
    }

    /**
     * Creates the JSON Schema for task tools input.
     *
     * @return The input schema map
     */
    private static Map<String, Object> createInputSchema() {
        return Map.of("type", "object", "additionalProperties", false, "properties", Map.of("subagent_name",
                Map.of("type", "string", "description",
                        "The name of the subagent to use (e.g., 'code-reviewer', 'Explore', 'Plan')"),
                "prompt",
                Map.of("type", "string", "description", "The task for the agent to perform. Be clear and detailed."),
                "description",
                Map.of("type", "string", "description", "A short (3-5 word) description of the task for tracking"),
                "model", Map.of("type", "string", "description", MODEL_DESCRIPTION), "run_in_background",
                Map.of("type", "boolean", "description",
                        "Set to true to run this agent in the background. Use AgentOutput tools to read output later."),
                "resume",
                Map.of("type", "string", "description",
                        "Optional task ID to resume from. If provided, continues from previous execution.")),
                "required", List.of("subagent_name", "prompt", "description"));
    }

    /**
     * Executes the task tools to launch a subagent.
     *
     * <p>
     * The method performs the following operations:
     *
     * <ol>
     * <li>Validates required parameters (subagent_name, prompt, description)
     * <li>Looks up the subagent in the registry
     * <li>Generates unique task ID
     * <li>Builds execution request
     * <li>Executes subagent through executor
     * <li>Formats and returns result
     * </ol>
     *
     * @param input
     *            The input parameters containing subagent parameters
     * @param context
     *            The execution context (currently unused)
     * @return A success result with subagent output if successful, or an error result if the subagent cannot be found
     *         or execution fails
     * @throws NullPointerException
     *             if input or context is null
     */
    @Override
    public ToolResult execute(ToolInput input, ToolContext context) {
        Objects.requireNonNull(input, "Input cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");

        try {
            // Extract required parameters
            final String subagentName = input.getRequiredString("subagent_name");
            final String prompt = input.getRequiredString("prompt");
            final String description = input.getRequiredString("description");

            // A hidden definition is not the model's to launch. Leaving it out of the description is not enough — the
            // model can still name it (it may have seen the name in a workflow step label or an operator's /agents
            // output) — so the call is refused here, before a resume snapshot is loaded or anything is spawned.
            if (isHidden(subagentName)) {
                log.warn("Task refused: subagent '{}' is hidden from the model (hidden: true)", subagentName);
                return ToolResult.error("Subagent not available to Task: " + subagentName + ". Available subagents: "
                        + String.join(", ", getAvailableSubagentNames()));
            }

            // Extract optional model override. When supplied it wins over the subagent's own `model` frontmatter
            // and the default model during resolution. A present-but-blank value is a caller error.
            final String model = input.getString("model", null);
            if (model != null && model.isBlank()) {
                return ToolResult.error("Invalid parameter: model must not be blank when provided");
            }

            // Extract optional run_in_background parameter
            final boolean runInBackground = input.getBoolean("run_in_background", false);

            // Resolve the calling agent's runtime id once. It scopes the resume load below and, further down,
            // stamps the spawned subagent's environment (its absence there is a hard error on the Orca path).
            final Optional<AgentRuntimeId> maybeAgentRuntimeId = context.get(AGENT_RUNTIME_ID);

            // Extract optional resume parameter. When present, load the prior run's session snapshot so the
            // subagent continues from its previous transcript instead of starting fresh. A present-but-blank value
            // is a caller error; resume requires a configured snapshot store; an unknown id has no resumable
            // transcript.
            final String resumeAgentId = input.getString("resume", null);
            SessionSnapshot previousSnapshot = null;
            if (resumeAgentId != null) {
                if (resumeAgentId.isBlank()) {
                    return ToolResult.error("Invalid parameter: resume must not be blank when provided");
                }
                if (sessionSnapshotStore == null) {
                    return ToolResult.error("Resume is not available: no session snapshot store is configured.");
                }
                // Confine the load to the caller's own runtime: background task ids are globally unique but shared
                // across agents in one snapshot store, so without scoping any agent could resume — and thereby read —
                // another agent's transcript just by knowing its id. A foreign-context or untagged transcript loads as
                // empty, indistinguishable from an unknown id. Non-Orca paths without a context id pass through
                // unscoped (see ScopedSessionSnapshotStore#scopeOrPassThrough).
                final SessionSnapshotStore scopedStore = ScopedSessionSnapshotStore
                        .scopeOrPassThrough(sessionSnapshotStore, maybeAgentRuntimeId);
                final ResumableSession resumable = scopedStore.load(resumeAgentId).orElse(null);
                if (resumable == null) {
                    return ToolResult.error("No resumable task found for id: " + resumeAgentId);
                }
                // The resumed transcript is replayed under the REQUESTED subagent's system prompt and tool allowlist,
                // so resuming a different subagent's transcript would leave the history referencing tools this subagent
                // cannot use. Reject the mismatch rather than silently grafting a foreign session's transcript.
                if (!resumable.getSubagentName().equals(subagentName)) {
                    return ToolResult.error("Resume id '" + resumeAgentId + "' belongs to subagent '"
                            + resumable.getSubagentName() + "', not '" + subagentName + "'.");
                }
                previousSnapshot = resumable.getSnapshot();
            }

            // Require the agent runtime id to spawn the subagent (resolved above; scopes resume + stamps the launch
            // context).
            final AgentRuntimeId agentRuntimeId = maybeAgentRuntimeId
                    .orElseThrow(() -> new IllegalStateException("Agent runtime ID not found in tool context"));

            // The trusted policy for the subagent the model named. Checked against what the manager enforces before
            // anything is spawned: a limit that would be dropped is a refusal, not an unbounded run.
            final SubagentExecutionPolicy policy = executionPolicyResolver.resolve(subagentName).orElse(null);
            if (policy != null) {
                final Set<SubagentPolicyCapability> missing = policy.unsupportedBy(
                        subagentExecutionManager.supportedPolicyCapabilities(),
                        context.get(ToolContextKeys.CONTEXT_ENGINE).orElse(null));
                if (!missing.isEmpty()) {
                    // The operator's misconfiguration, so the detail goes to the log; the model is told only that
                    // this subagent cannot be launched here.
                    log.warn("Task refused: execution policy '{}' for subagent '{}' needs {}, which this runtime does"
                            + " not enforce", policy.getRole(), subagentName, missing);
                    return ToolResult.error("Subagent '" + subagentName + "' cannot be launched in this runtime.");
                }
            }

            // Build the launch context once for reuse
            final SubagentLaunchContext launchContext = buildLaunchContext(context, agentRuntimeId, model,
                    previousSnapshot, policy);

            // Generate unique task ID
            final String taskId = UUID.randomUUID().toString();

            if (runInBackground) {
                // A background subagent outlives the skill whose fork starts it: the skill's hook layer goes off
                // when the Skill tool returns and the subagent runs on under the runtime's hooks only. A guard that
                // would silently stop applying is refused, as for a background workflow run (EE-63); a hook that
                // only observes is not (EE-69). The judgment is HookRegistryAccess's, the same one.
                final List<String> guardSkills = HookRegistryAccess.activeSkillGuards(context);
                if (!guardSkills.isEmpty()) {
                    log.warn("Task (background) refused: skill guard hooks are active ({})", guardSkills);
                    return ToolResult.error(HookRegistryAccess.backgroundTaskRefusal(guardSkills));
                }
                final List<String> hookSkills = HookRegistryAccess.activeSkillHooks(context);
                if (!hookSkills.isEmpty()) {
                    log.warn("Task (background): the hooks of skill(s) {} stop firing for this subagent once the"
                            + " skill returns", hookSkills);
                }
                // Launch subagent in background. The cancellation signal carried on launchContext still cooperatively
                // stops the background subagent while the parent execution is alive; once that execution ends,
                // cancellation of the background task is owned by the execution manager's TaskStop control plane.
                final CompletableFuture<SubagentExecutionResult> future = subagentExecutionManager
                        .executeInBackground(launchContext, taskId, subagentName, prompt, description);

                return ToolResult
                        .success(String.format(
                                "Background task launched successfully.\n" + "Task ID: %s\n" + "Subagent: %s\n"
                                        + "Task: %s\n\n" + "Use the " + AgentOutputTool.TOOL_NAME
                                        + " tools with taskId='%s' to retrieve results.",
                                taskId, subagentName, description, taskId))
                        .withRenderPayload(SubagentOutcomePayload.launched(taskId, subagentName, policy));
            }

            // Synchronous (foreground) launch: the subagent runs on this tool's thread. Register a thread-interrupt
            // terminator on the parent-issued registrar (EXTERNALLY_TERMINATED) so a parent cancel can break a blocking
            // subagent call out-of-band, in addition to the cooperative signal carried on launchContext.
            final SubagentExecutionResult result = runForeground(context, launchContext, taskId, subagentName, prompt,
                    description);

            // Format result
            final var formattedResult = formatSubagentResult(result, subagentName, description, policy);

            // The same outcome, structured, beside the text: what a wrapper reads instead of parsing it. Delivering the
            // result is not the subagent completing — the payload's completionReason and exitConfirmed say which.
            return ToolResult.success(formattedResult)
                    .withRenderPayload(SubagentOutcomePayload.of(taskId, subagentName, policy, result));

        } catch (IllegalArgumentException e) {
            return ToolResult.error("Invalid parameter: " + e.getMessage());
        } catch (SubagentNotFoundException e) {
            return ToolResult.error("Subagent not found: " + e.getSubagentName() + ". " + "Available subagents: "
                    + String.join(", ", getAvailableSubagentNames()));
        } catch (Exception e) {
            return ToolResult.error("Task execution failed: " + e.getMessage());
        }
    }

    /**
     * Collects everything the spawned subagent inherits from the calling execution into one launch context.
     *
     * <p>
     * Every value read here is optional: {@code TaskTool} is reachable from non-Orca paths that populate little or
     * nothing in the {@link ToolContext}, and the subagent must still run. Absence therefore degrades a capability
     * rather than failing the call.
     *
     * @param context
     *            the calling tool context (must not be null)
     * @param agentRuntimeId
     *            the calling agent's runtime id (must not be null)
     * @param model
     *            the caller's model override, or null to use the subagent's own frontmatter
     * @param previousSnapshot
     *            the transcript to resume from, or null for a fresh run
     * @param policy
     *            the trusted execution policy, or null to launch without one
     * @return the launch context to launch the subagent with
     */
    private SubagentLaunchContext buildLaunchContext(ToolContext context, AgentRuntimeId agentRuntimeId, String model,
            SessionSnapshot previousSnapshot, SubagentExecutionPolicy policy) {

        // Extract execution attributes from tool context for subagent propagation
        final Map<String, Object> executionAttributes = context.get(ToolContextKeys.EXECUTION_ATTRIBUTES_KEY)
                .orElse(Map.of());

        // Forward the parent execution's LLM call metadata so subagent usage stays correlated with the parent
        // request (traceId, principal, tenant tags, ...). The subagent executor will override component/feature.
        // If the key is absent, fall back to empty metadata — this happens when TaskTool is invoked from a
        // non-Orca execution path that does not populate ToolContext; log at DEBUG to make the silent fallback
        // observable during integration testing without flooding normal runs.
        final LlmCallMetadata parentMetadata = context.get(ToolContextKeys.LLM_CALL_METADATA_KEY).orElseGet(() -> {
            log.debug("LLM_CALL_METADATA_KEY not present in ToolContext; subagent usage will lack parent "
                    + "traceId/principal. Caller wiring may be incomplete.");
            return LlmCallMetadata.empty();
        });

        // Forward the parent execution's cancellation signal so a parent-initiated cancel cascades into the
        // subagent's ReAct loop and its cooperative tools. The parent is a turn only on the session path: a nested
        // Task call inside a fork reads that fork's coordinator instead (DefaultSubagentExecutor). Absent in non-Orca
        // call paths (e.g. unit tests) — defaults to the never-cancelled NoopCancellationSignal.
        final CancellationSignal parentSignal = context.get(InterruptToolKeys.CANCELLATION_SIGNAL)
                .orElse(NoopCancellationSignal.INSTANCE);

        // Forward the parent's principal (caller identity) so subagent tools observe the same PRINCIPAL key as the
        // main-agent tools. Absent on non-Orca call paths — the subagent simply sees no principal.
        final Principal principal = context.get(ToolContextKeys.PRINCIPAL).orElse(null);

        // Forward the parent's knowledge store/scope (already present in this tool context when a knowledge base is
        // configured) so subagent tools can search the same knowledge base under the same scope.
        final KnowledgeStore knowledgeStore = context.get(ToolContextKeys.KNOWLEDGE_STORE).orElse(null);
        final KnowledgeScope knowledgeScope = context.get(ToolContextKeys.KNOWLEDGE_SCOPE).orElse(null);

        // Forward the parent's message queue and event sink so a BACKGROUND subagent completion can notify the
        // launching agent — a guaranteed <task-notification> pushed onto the queue plus a best-effort
        // SubagentTaskCompleted stream event. Absent on non-Orca call paths; the background completion path then
        // simply skips notification (the model still learns the result by polling with AgentOutput).
        final MessageQueueManager messageQueueManager = context.get(ToolContextKeys.MESSAGE_QUEUE_MANAGER).orElse(null);
        final Consumer<AgentExecutionEvent> parentEventSink = context.get(ToolContextKeys.AGENT_EVENT_SINK)
                .orElse(null);

        return SubagentLaunchContext.builder().agentRuntimeId(agentRuntimeId).subagentRegistry(subagentRegistry)
                .toolRegistry(toolRegistry)
                // The caller's registry first: inside a forked skill it carries the skill's hooks, and a subagent
                // started from there must stay under them.
                .hookRegistry(HookRegistryAccess.of(context).orElse(hookRegistry)).defaultModel(defaultModel)
                .modelOverride(model).executionAttributes(executionAttributes).parentLlmCallMetadata(parentMetadata)
                .cancellationSignal(parentSignal).principal(principal).knowledgeStore(knowledgeStore)
                .knowledgeScope(knowledgeScope).toolContextEnrichers(toolContextEnrichers)
                .taskOutputStore(taskOutputStore).taskResultStore(taskResultStore)
                .sessionSnapshotStore(sessionSnapshotStore).previousSnapshot(previousSnapshot)
                .messageQueueManager(messageQueueManager).parentEventSink(parentEventSink)
                .callerAllowedTools(CallerAllowedTools.of(context)).callerProgrammatic(CallerProgrammatic.of(context))
                .invokingSessionId(InvokingSessionAccess.idToPropagate(context).orElse(null))
                // The fork resolves its own environment from the spawning runtime's provider, with this execution's
                // environment as its parent (execution-environment design §8).
                .executionEnvironment(ExecutionEnvironmentAccess.of(context).orElse(null))
                .executionEnvironmentProvider(ExecutionEnvironmentAccess.providerOf(context).orElse(null))
                // The spawning execution's quota guard: the fork is charged to its keys, never resolves its own.
                .quotaGuard(context.get(ToolContextKeys.QUOTA_GUARD).orElse(null))
                // One deeper than the calling run, so a dispatcher inside the fork knows how deep it is.
                .forkDepth(ForkAccess.childDepthOf(context))
                // The trusted policy, and what the spawning run hands down for it: its deadline, which bounds the
                // fork's, and its context engine, which the fork runs under only when the policy inherits it.
                .executionPolicy(policy).parentDeadline(context.get(ToolContextKeys.EXECUTION_DEADLINE).orElse(null))
                .parentContextEngine(context.get(ToolContextKeys.CONTEXT_ENGINE).orElse(null)).build();
    }

    /**
     * Runs the subagent synchronously on the calling tool thread, registering a thread-interrupt terminator on the
     * parent-issued {@link TerminatorRegistrar} when present so a parent cancel can break a blocking subagent call.
     *
     * <p>
     * The terminator is unregistered in a finally block so it cannot leak into a later tool invocation should the
     * parent re-use the registrar. When no registrar is present (non-Orca call paths), the subagent simply runs to
     * completion and cancellation falls back to the cooperative {@code parentSignal} forwarded into
     * {@code launchContext}.
     *
     * @param context
     *            the tool context (used to read the optional {@link InterruptToolKeys#TERMINATOR_REGISTRAR})
     * @param launchContext
     *            the launch context
     * @param taskId
     *            the generated task id
     * @param subagentName
     *            the subagent name
     * @param prompt
     *            the subagent goal/prompt
     * @param description
     *            the short task description
     * @return the subagent execution result (never null)
     */
    private SubagentExecutionResult runForeground(ToolContext context, SubagentLaunchContext launchContext,
            String taskId, String subagentName, String prompt, String description) {
        final TerminatorRegistrar registrar = context.get(InterruptToolKeys.TERMINATOR_REGISTRAR).orElse(null);
        if (registrar == null) {
            return subagentExecutionManager.execute(launchContext, taskId, subagentName, prompt, description);
        }
        final Thread toolThread = Thread.currentThread();
        final Terminator terminator = toolThread::interrupt;
        registrar.register(terminator);
        try {
            return subagentExecutionManager.execute(launchContext, taskId, subagentName, prompt, description);
        } finally {
            registrar.unregister(terminator);
        }
    }

    /**
     * Formats the subagent execution result for display.
     *
     * <p>
     * When the subagent did not finish on its own terms, a {@code Completion reason:} line follows the result. For a
     * final answer cut off at {@code max_tokens} it is what says, besides the marker at the end of the answer, that a
     * {@code Status: SUCCESS} result is incomplete ({@link SubagentExecutionResult#getCompletionReason()}). It goes
     * <em>after</em> the result, never beside {@code Status:}: {@code aimon-cli}'s {@code SubagentResultDisplayHook}
     * parses this block and accepts nothing but whitespace between {@code Status:} and {@code Result:}, so a line
     * there would silently stop the CLI rendering subagent results. A {@code COMPLETED} result reads exactly as it
     * always has.
     *
     * <p>
     * The answer is bounded to {@link SubagentResultFormatter#DEFAULT_MAX_CHARS}, keeping its tail, unless the
     * subagent's execution policy names another budget or another part to keep
     * ({@link SubagentExecutionPolicy#getResultMaxChars()}, {@link SubagentExecutionPolicy#getResultTruncation()}).
     *
     * <p>
     * Under a policy with a result schema, the structured result the subagent reported follows the answer whole, as
     * one line of JSON — or a {@code Structured result: MISSING} line when it reported none
     * ({@link SubagentResultFormatter#structuredResultBlock}). Both go before the {@code Completion reason:} line,
     * which stays the last line the CLI looks for.
     *
     * @param result
     *            The subagent execution result
     * @param subagentName
     *            The subagent name
     * @param description
     *            The task description
     * @param policy
     *            The execution policy the subagent ran under, or null
     * @return A formatted string representation
     */
    private String formatSubagentResult(SubagentExecutionResult result, String subagentName, String description,
            SubagentExecutionPolicy policy) {
        final StringBuilder output = new StringBuilder();

        output.append("=== Subagent Task Result ===").append(Constants.NEWLINE);
        output.append("Subagent: ").append(subagentName).append(Constants.NEWLINE);
        output.append("Task: ").append(description).append(Constants.NEWLINE);
        output.append("Status: ").append(result.getStatus()).append(Constants.NEWLINE);
        output.append("Iterations: ").append(result.getIterationCount()).append(Constants.NEWLINE);
        output.append("Tokens: ").append(result.getMetadata().getTokenUsage().getTotalTokens())
                .append(Constants.DOUBLE_NEWLINE);

        // Bound the (potentially large) subagent answer so it does not overrun the parent context. Foreground
        // results are inlined here rather than recorded in a store, so the truncation marker carries no retrieval
        // pointer.
        output.append("Result:").append(Constants.NEWLINE);
        final int maxChars = policy == null
                ? SubagentResultFormatter.DEFAULT_MAX_CHARS
                : policy.getResultMaxChars().orElse(SubagentResultFormatter.DEFAULT_MAX_CHARS);
        final SubagentResultTruncation truncation = policy == null
                ? SubagentResultTruncation.TAIL
                : policy.getResultTruncation();
        output.append(SubagentResultFormatter.truncate(result.getSummary(), maxChars, truncation, null))
                .append(Constants.NEWLINE);
        // Outside the answer's budget and never truncated; before the reason line, which the CLI reads as the last.
        SubagentResultFormatter.structuredResultBlock(result.getStructuredResult().orElse(null),
                SubagentOutcomePayload.requiresStructuredResult(policy, result)).ifPresent(output::append);

        SubagentResultFormatter.completionReasonLine(result.getCompletionReason(), result.isSuccess())
                .ifPresent(line -> output.append(line).append(Constants.NEWLINE));
        if (!result.isExitConfirmed()) {
            output.append("Exit: UNCONFIRMED (the subagent may still be running; its work is not complete)")
                    .append(Constants.NEWLINE);
        }

        return output.toString();
    }

    /**
     * Gets the list of available subagent names — the ones the model may launch, so hidden definitions are left out.
     *
     * @return A list of subagent names
     */
    private List<String> getAvailableSubagentNames() {
        return visibleSubagents(subagentRegistry).stream().map(Subagent::getName).toList();
    }

    /** The registered subagents the model is shown: every definition that is not marked hidden. */
    private static List<Subagent> visibleSubagents(SubagentRegistry registry) {
        return registry.getAllSubagents().stream().filter(subagent -> !subagent.getMetadata().isHidden()).toList();
    }

    /** Whether {@code subagentName} resolves to a definition marked hidden. An unknown name is not hidden. */
    private boolean isHidden(String subagentName) {
        return subagentRegistry.getSubagent(subagentName).map(subagent -> subagent.getMetadata().isHidden())
                .orElse(false);
    }

    /**
     * A call with {@code run_in_background: true} returns once the subagent is started, so it detaches. Read as
     * {@code execute} reads it: anything but a boolean {@code true} runs in the foreground or is refused there.
     */
    @Override
    public boolean detachesWork(ToolInput input) {
        Objects.requireNonNull(input, "input must not be null");
        return Boolean.TRUE.equals(input.get("run_in_background"));
    }

    /**
     * Declares {@link DataReach#EXTERNAL}: the subagent it starts may use any tool its allow-list grants, open-world
     * ones included.
     */
    @Override
    public DataReach dataReach() {
        return DataReach.EXTERNAL;
    }

    /**
     * Not callable from model-written code: it starts a subagent fork, which runs LLM calls outside a script's limits
     * and budget ({@code docs/design/tool/programmatic-tool-calling.md} decision 15).
     */
    @Override
    public boolean isCodeCallable() {
        return false;
    }
}
