/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.tools.scheduling;

import static at.aimon.core.tools.ToolContextKeys.AGENT_RUNTIME_ID;
import static at.aimon.core.tools.ToolContextKeys.PRINCIPAL;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.Agent;
import at.aimon.core.agent.AgentDefinitionVersion;
import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.tool.AbstractTool;
import at.aimon.core.agent.tool.DataReach;
import at.aimon.core.agent.tool.ToolCategories;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.base.Principal;
import at.aimon.core.scheduling.RoutineStep;
import at.aimon.core.scheduling.ScheduledTask;
import at.aimon.core.scheduling.ScheduledTaskId;
import at.aimon.core.scheduling.ScheduledTaskManager;
import at.aimon.core.scheduling.ScheduledTaskPolicy;
import at.aimon.core.scheduling.exception.InvalidCronExpressionException;
import at.aimon.core.scheduling.exception.QuotaExceededException;
import at.aimon.core.scheduling.exception.UnresolvableBoundRuntimeException;
import at.aimon.core.tools.HookRegistryAccess;

/**
 * Tool for scheduling a new task.
 *
 * <p>
 * The bound agent runtime id captured on each {@link ScheduledTask} comes from the
 * {@link at.aimon.core.tools.ToolContextKeys#AGENT_RUNTIME_ID AGENT_RUNTIME_ID} tool context entry &mdash;
 * the <i>current agent's</i> agent-scoped {@link AgentRuntimeId}. Because that id is derived deterministically
 * from the agent (e.g., {@code agent:<name>}), it resolves to the same {@code AgentRuntime} on every cron
 * re-fire, even after the originating session has ended.
 *
 * <p>
 * What that id does <i>not</i> promise is that the agent behind it still says the same thing. Definitions are loaded
 * from markdown and can be edited between the schedule and the fire. When the tool is built through
 * {@link #forAgent(ScheduledTaskManager, Agent)} it therefore stamps each task with the agent's
 * {@link AgentDefinitionVersion} as of scheduling, which {@code RoutineExecutor} compares at fire time and logs. The
 * old definition is deliberately not pinned &mdash; see {@link ScheduledTask#getAgentDefinitionVersion()}.
 *
 * <p>
 * Inside the fork of a skill whose guard hooks are active the tool refuses: the routine would fire on the runtime's
 * registry, where the skill's hooks are not, so it would be a way to do later, unguarded, what the guards block now
 * (see {@link HookRegistryAccess#activeSkillGuards(ToolContext)}).
 *
 * <h2>Routine steps run without hooks</h2>
 *
 * <p>
 * A scheduled step calls its tool directly ({@code RoutineExecutor}): no PreTool or PostTool hook, permission rule or
 * approval gate sees it. Whatever a host's hooks would refuse in a turn, a routine can do unattended unless it is
 * refused <em>here</em>, while the model is still in a turn. The host's say is the manager's
 * {@link ScheduledTaskPolicy}: it picks the runtime the task is bound to
 * ({@link ScheduledTaskPolicy#resolveBoundRuntimeId}) and may refuse the task as it would be stored — its tools, its
 * cron cadence, its size ({@link ScheduledTaskPolicy#checkSchedule}). A policy that throws refuses.
 *
 * <p>
 * The bound runtime is then checked to be registered (unless the engine was built with
 * {@code validateBoundRuntime(false)}): a task bound to a runtime nobody can resolve is refused with an error rather
 * than reported as scheduled and left to fail at every fire.
 */
public class ScheduleTaskTool extends AbstractTool {

    public static final String TOOL_NAME = "schedule_task";

    private static final Logger log = LoggerFactory.getLogger(ScheduleTaskTool.class);

    private final ScheduledTaskManager taskManager;
    private final Supplier<AgentRuntimeId> defaultBoundRuntimeIdSupplier;
    private final Agent agent;
    private final AgentDefinitionVersion agentDefinitionVersion;

    /**
     * Creates a new ScheduleTaskTool that requires the caller to inject the bound context id via the tool context's
     * {@code AGENT_RUNTIME_ID} key. If the key is missing at execution time the tool fails with
     * {@link IllegalStateException} surfaced as a {@code ToolResult.error}.
     *
     * <p>
     * Production wiring (Orca executor) always populates {@code AGENT_RUNTIME_ID} with the current agent's
     * agent-scoped context id, so this is the path used at runtime.
     *
     * <p>
     * Tasks created through this constructor carry no definition version. Prefer
     * {@link #forAgent(ScheduledTaskManager, Agent)} where the agent is known.
     */
    public ScheduleTaskTool(ScheduledTaskManager taskManager) {
        this(taskManager, requireRuntimeIdFromContext(), null);
    }

    /**
     * Creates a new ScheduleTaskTool with an explicit fallback supplier for the bound context id. Intended for tests
     * that exercise the tool without a fully-wired executor context.
     */
    public ScheduleTaskTool(ScheduledTaskManager taskManager, Supplier<AgentRuntimeId> defaultBoundRuntimeIdSupplier) {
        this(taskManager, defaultBoundRuntimeIdSupplier, null);
    }

    /**
     * Creates a ScheduleTaskTool that records the scheduling agent's definition version on every task it creates.
     *
     * <p>
     * This is the production wiring. The version is computed once here rather than per call, because an {@link Agent}
     * is an immutable definition &mdash; a changed definition arrives as a new agent and a rebuilt runtime, which
     * builds a new tool alongside it.
     *
     * @param taskManager
     *            The manager tasks are registered with (must not be null)
     * @param agent
     *            The agent this tool is registered for (must not be null)
     * @return A tool that stamps the definition version
     * @throws NullPointerException
     *             if either argument is null
     */
    public static ScheduleTaskTool forAgent(ScheduledTaskManager taskManager, Agent agent) {
        Objects.requireNonNull(agent, "Agent cannot be null");
        return new ScheduleTaskTool(taskManager, requireRuntimeIdFromContext(), agent);
    }

    private ScheduleTaskTool(ScheduledTaskManager taskManager, Supplier<AgentRuntimeId> defaultBoundRuntimeIdSupplier,
            Agent agent) {
        super(TOOL_NAME, createDescription(), ToolCategories.EXECUTION, createInputSchema());
        this.taskManager = Objects.requireNonNull(taskManager, "Task manager cannot be null");
        this.defaultBoundRuntimeIdSupplier = Objects.requireNonNull(defaultBoundRuntimeIdSupplier,
                "Default bound context ID supplier cannot be null");
        this.agent = agent;
        agentDefinitionVersion = agent != null ? AgentDefinitionVersion.from(agent) : null;
    }

    private static Supplier<AgentRuntimeId> requireRuntimeIdFromContext() {
        return () -> {
            throw new IllegalStateException(
                    "AGENT_RUNTIME_ID is required in ToolContext but was not provided by the executor");
        };
    }

    private static String createDescription() {
        return "Schedule a new recurring task. The task will execute a routine (an ordered "
                + "sequence of tool steps) according to the specified cron schedule. Returns the task ID on success. "
                + "Each step's tool_params is a JSON string that will be parsed as tool input. "
                + "Reference an earlier step's result with $step.<index-or-id>.result (index is 0-based; give "
                + "the step an id to refer to it by name), or read one field of a JSON result with "
                + "${step.<index-or-id>.result<path>}, e.g. ${step.fetch.result.items[0].name}. A reference that "
                + "cannot be resolved fails the step instead of being sent as text. "
                + "Steps run strictly in order and the routine stops at the first failing step, unless that step "
                + "sets continue_on_failure. If the routine needs branching, loops or parallel work, put a single "
                + "step that calls a tool able to do that (a workflow or code-execution tool, if one is available) "
                + "and give it a generous timeout_ms. Background calls (run_in_background, mode: background) are "
                + "refused: a step must finish its work.";
    }

    private static Map<String, Object> createInputSchema() {
        return Map.ofEntries(Map.entry("type", "object"), Map.entry("additionalProperties", false),
                Map.entry("properties",
                        Map.of("name",
                                Map.of("type", "string", "minLength", 1, "description",
                                        "Task name (human-friendly, stable identifier)."),
                                "description", Map.of("type", "string", "description", "Optional description."),
                                "schedule", createScheduleSchema(), "routine", createRoutineSchema())),
                Map.entry("required", List.of("name", "schedule", "routine")));
    }

    private static Map<String, Object> createScheduleSchema() {
        return Map.ofEntries(Map.entry("type", "object"), Map.entry("additionalProperties", false), Map.entry(
                "properties",
                Map.of("type", Map.of("type", "string", "enum", List.of("cron"), "description", "Schedule type."),
                        "cron_expression",
                        Map.of("type", "string", "minLength", 1, "description",
                                "Cron expression with exactly 5 fields: minute hour day-of-month month day-of-week. "
                                        + "No seconds field. Day-of-week is 0-6 with 0 = Sunday (7 also means Sunday), "
                                        + "or names such as MON. Supports *, ranges (1-5), steps (*/15) and lists "
                                        + "(1,3,5). Does not support ?, L, W, # or @daily-style nicknames. "
                                        + "Restricting day-of-month and day-of-week at the same time means 'either "
                                        + "day' and is not supported by every scheduler backend - use two tasks.",
                                "examples", List.of("*/5 * * * *", "0 0 * * *", "30 9 * * MON-FRI", "0 3 1 * *")),
                        "timezone",
                        Map.of("type", "string", "description",
                                "IANA timezone the cron expression is evaluated in, e.g., Asia/Seoul. "
                                        + "Omitted: the server's own zone.",
                                "examples", List.of("Asia/Seoul")))),
                Map.entry("required", List.of("type", "cron_expression")));
    }

    private static Map<String, Object> createRoutineSchema() {
        return Map.of("type", "array", "minItems", 1, "description", "Routine steps executed in order.", "items",
                createRoutineItemSchema());
    }

    private static Map<String, Object> createRoutineItemSchema() {
        return Map.ofEntries(Map.entry("type", "object"), Map.entry("additionalProperties", false),
                Map.entry("properties", Map.of("id",
                        Map.of("type", "string", "pattern", "^[A-Za-z_][A-Za-z0-9_-]*$", "description",
                                "Optional step id: a name later steps reference this step's result by "
                                        + "($step.<id>.result). Unique within the routine."),
                        "tool", Map.of("type", "string", "minLength", 1, "description", "Tool name to execute."),
                        "tool_params",
                        Map.of("type", "string", "description",
                                "Tool parameters as a JSON object string. Its references are checked when "
                                        + "scheduling; whether the parameters suit the tool surfaces at step "
                                        + "execution time as a step failure. Can use $step.<index-or-id>.result for "
                                        + "an earlier step's whole result, or ${step.<index-or-id>.result<path>} for "
                                        + "one field of a JSON result. A string value that is exactly one "
                                        + "${...} reference keeps the field's JSON type. "
                                        + "Example: \"{\\\"message\\\": \\\"Result: $step.0.result\\\"}\""),
                        "max_retries",
                        Map.of("type", "integer", "minimum", 0, "default", RoutineStep.DEFAULT_MAX_RETRIES,
                                "description",
                                "Max retries for this step. Applied only when the tool is read-only or declares "
                                        + "itself idempotent; a tool that writes and is not idempotent runs once, "
                                        + "whatever this says, so a timed-out write is not repeated."),
                        "timeout_ms",
                        Map.of("type", "integer", "minimum", 0, "description", "Optional per-step timeout."),
                        "continue_on_failure",
                        Map.of("type", "boolean", "default", false, "description",
                                "If true, a failure of this step does not stop the routine; the next step runs. A "
                                        + "later step that references this step's result after it failed fails "
                                        + "too. A run with such a failure is recorded as DEGRADED."))),
                Map.entry("required", List.of("tool", "tool_params")));
    }

    @Override
    public ToolResult execute(ToolInput input, ToolContext context) {
        Objects.requireNonNull(input, "Input cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");

        // A routine fires later on the runtime's registry, outside this execution, so the guard hooks of a skill this
        // call runs inside would not cover it. Refused for the same reason a background workflow run is (EE-63).
        final List<String> guardSkills = HookRegistryAccess.activeSkillGuards(context);
        if (!guardSkills.isEmpty()) {
            log.warn("ScheduleTask refused: skill guard hooks are active ({})", guardSkills);
            return ToolResult.error(HookRegistryAccess.scheduleRefusal(guardSkills));
        }

        final AgentRuntimeId callerRuntimeId;
        final AgentRuntimeId boundRuntimeId;
        try {
            callerRuntimeId = context.get(AGENT_RUNTIME_ID).orElseGet(defaultBoundRuntimeIdSupplier);
        } catch (IllegalStateException e) {
            // Expected configuration error — the executor wiring did not populate AGENT_RUNTIME_ID. Surface this
            // as a tool error at WARN level (not ERROR with stacktrace) per .claude/rules/error-handling.md.
            log.warn("AGENT_RUNTIME_ID is missing in ToolContext: {}", e.getMessage());
            return ToolResult.error("ScheduleTask requires AGENT_RUNTIME_ID in context: " + e.getMessage());
        }

        final ScheduledTaskPolicy policy = taskManager.getTaskPolicy();
        try {
            boundRuntimeId = Objects.requireNonNull(policy.resolveBoundRuntimeId(callerRuntimeId, context),
                    "the policy resolved no runtime id");
        } catch (RuntimeException e) {
            log.error("Scheduled task policy failed to resolve the bound runtime for '{}': {}", callerRuntimeId,
                    e.getMessage(), e);
            return ToolResult.error("Failed to schedule task: the scheduling policy failed: " + e.getMessage());
        }

        try {
            final ScheduleTaskRequest request = ScheduleTaskRequest.fromMap(input.toMap());

            final Principal owner = context.get(PRINCIPAL).orElseGet(Principal::system);

            final ScheduledTaskId taskId = ScheduledTaskId.generate();

            final ScheduledTask task = ScheduledTask.builder().id(taskId).name(request.getName())
                    .description(request.getDescription()).cronExpression(request.getCronExpression())
                    .timezone(request.getTimezone()).routine(request.getRoutine()).owner(owner)
                    .boundRuntimeId(boundRuntimeId).agentDefinitionVersion(versionFor(boundRuntimeId)).enabled(true)
                    .build();

            final ScheduledTaskPolicy.Decision decision = PolicyCalls.decide("scheduling '" + request.getName() + "'",
                    () -> policy.checkSchedule(task, context));
            if (!decision.isAllowed()) {
                final String reason = decision.getRefusalReason().orElse("");
                log.warn("Scheduling '{}' for {} refused by policy: {}", request.getName(), owner, reason);
                return ToolResult.error("Task not scheduled: " + reason);
            }

            final ScheduledTask registered = taskManager.register(task);

            log.info("Scheduled task '{}' with ID '{}' for owner {} (bound to {})", request.getName(), taskId, owner,
                    boundRuntimeId);

            return ToolResult.success("Task scheduled successfully.\n" + "Task ID: " + registered.getId() + '\n'
                    + "Name: " + registered.getName() + '\n' + "Schedule: " + registered.getCronExpression());

        } catch (InvalidCronExpressionException e) {
            log.warn("Invalid cron expression: {}", e.getMessage());
            return ToolResult.error("Invalid cron expression: " + e.getMessage());
        } catch (UnresolvableBoundRuntimeException e) {
            log.warn("Task not scheduled: {}", e.getMessage());
            return ToolResult.error("Task not scheduled: " + e.getMessage() + ". Scheduled tasks run on a registered"
                    + " agent runtime, and this conversation's runtime is not one the scheduler can find.");
        } catch (QuotaExceededException e) {
            log.warn("Quota exceeded: {}", e.getMessage());
            return ToolResult.error("Quota exceeded: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid request: {}", e.getMessage());
            return ToolResult.error("Invalid request: " + e.getMessage());
        } catch (Exception e) {
            log.error("Failed to schedule task: {}", e.getMessage(), e);
            return ToolResult.error("Failed to schedule task: " + e.getMessage());
        }
    }

    /**
     * Returns the definition version to stamp on a task bound to the given runtime id, or {@code null} when there is
     * nothing trustworthy to stamp.
     *
     * <p>
     * The agent-name guard is not ceremony. This tool holds one agent's definition, while the bound runtime id arrives
     * from the tool context and is only <i>normally</i> that same agent's. Stamping unconditionally would write agent
     * A's version onto a task that fires agent B, and the drift check would then report a change on every single run.
     * Recording nothing is the documented, harmless case &mdash; recording the wrong thing is not.
     *
     * <p>
     * The comparison is on the agent-name segment alone, so a discriminated runtime id
     * ({@code agent:<name>:<tenant>}) still matches: the definition is the same either way, since the discriminator
     * splits runtimes, not definitions.
     */
    private AgentDefinitionVersion versionFor(AgentRuntimeId boundRuntimeId) {
        if (agent == null) {
            return null;
        }
        if (!agent.getName().equals(boundRuntimeId.agentName())) {
            log.debug("Not recording a definition version for a task bound to '{}': this tool serves agent '{}'",
                    boundRuntimeId, agent.getName());
            return null;
        }
        return agentDefinitionVersion;
    }

    /**
     * Declares {@link DataReach#HOST}: it reaches host-side state — a store or registry the host owns — and not the
     * open outside world.
     */
    @Override
    public DataReach dataReach() {
        return DataReach.HOST;
    }
}
