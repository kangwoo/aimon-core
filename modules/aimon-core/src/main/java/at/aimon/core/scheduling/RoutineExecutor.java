/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import at.aimon.core.agent.AgentDefinitionVersion;
import at.aimon.core.agent.AgentRuntime;
import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.AgentRuntimeRegistry;
import at.aimon.core.agent.ExecutionId;
import at.aimon.core.agent.budget.CompletionReason;
import at.aimon.core.agent.interrupt.CancellationSignal;
import at.aimon.core.agent.interrupt.DefaultInterruptCoordinator;
import at.aimon.core.agent.interrupt.InterruptBehavior;
import at.aimon.core.agent.interrupt.InterruptCoordinator;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.interrupt.TerminatorRegistrar;
import at.aimon.core.agent.quota.QuotaGuard;
import at.aimon.core.agent.quota.QuotaGuardFactory;
import at.aimon.core.agent.quota.QuotaResolutionContext;
import at.aimon.core.agent.quota.QuotaViolation;
import at.aimon.core.agent.quota.exception.QuotaLedgerUnavailableException;
import at.aimon.core.agent.tool.IdempotencyBehavior;
import at.aimon.core.agent.tool.InterruptToolKeys;
import at.aimon.core.agent.tool.SideEffectLevel;
import at.aimon.core.agent.tool.Tool;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolDescriptor;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolOfferContext;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.base.ExternallyManaged;
import at.aimon.core.environment.EnvironmentProviding;
import at.aimon.core.environment.EnvironmentRequest;
import at.aimon.core.environment.ExecutionEnvironment;
import at.aimon.core.environment.ExecutionEnvironmentProvider;
import at.aimon.core.environment.ExecutionEnvironments;
import at.aimon.core.environment.UnavailableExecutionEnvironment;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.scheduling.event.ScheduledTaskEventPublisher;
import at.aimon.core.scheduling.event.StepCompletedEvent;
import at.aimon.core.scheduling.event.StepFailedEvent;
import at.aimon.core.scheduling.event.TaskCompletedEvent;
import at.aimon.core.scheduling.event.TaskFailedEvent;
import at.aimon.core.scheduling.event.TaskHaltedEvent;
import at.aimon.core.scheduling.event.TaskInterruptedEvent;
import at.aimon.core.scheduling.event.TaskStartedEvent;
import at.aimon.core.scheduling.scheduler.ScheduledFire;
import at.aimon.core.toolinvocation.ToolCallTracing;
import at.aimon.core.tools.ToolContextKeys;
import at.aimon.core.tools.file.ReadTool;
import at.aimon.core.tracing.SpanType;
import at.aimon.core.tracing.Spans;
import at.aimon.core.tracing.TracePayloadPolicy;
import at.aimon.core.tracing.Tracer;

/**
 * Executes routines for scheduled tasks.
 *
 * <p>
 * The executor runs each step in sequence, with retry and timeout support. Results from previous steps can be passed to
 * subsequent steps.
 * </p>
 *
 * <p>
 * Tools are resolved at execution time by looking up the task's {@link ScheduledTask#getBoundRuntimeId() bound
 * agent runtime} from the {@link AgentRuntimeRegistry}.
 * </p>
 *
 * <h2>Retries</h2>
 *
 * <p>
 * A failed step is attempted again up to {@link RoutineStep#getMaxRetries()} times, but only when repeating it is
 * known to be safe. A step whose tool is {@link SideEffectLevel#MUTATING} and does not declare
 * {@link IdempotencyBehavior#IDEMPOTENT} runs once whatever its retry count says: an attempt that timed out or threw
 * may still have done its write, and running it again can do that write twice &mdash; a second message, a second change
 * applied. A failure the tool marked {@link ToolResult#notRetryable()} is not retried either. An attempt that failed
 * before its tool was found (no runtime registered yet, an unknown tool name) ran nothing and keeps its retries. A
 * step whose last attempt timed out is recorded as {@link StepResult#isOutcomeUnknown() outcome unknown}.
 *
 * <h2>Halting</h2>
 *
 * <p>
 * A tool can end a run early without failing it, by returning a result marked
 * {@link ToolResult#haltingRoutine(String)} &mdash; its work waits on something outside the run, such as a human
 * approval. The step is recorded as {@link StepResult#isHalted() halted}, it is not retried, no later step starts, and
 * the run ends as {@link RoutineResult#halted halted} with a {@link TaskHaltedEvent}. The next fire runs as usual.
 *
 * <h2>Hooks do not run here</h2>
 *
 * <p>
 * Steps call {@link Tool#execute} directly. No PreTool or PostTool hook, permission rule or approval gate sees a
 * scheduled step, so a host's hook-based guards do not cover scheduled work; the place to vet a routine is when it is
 * scheduled ({@link ScheduledTaskPolicy}).
 *
 * <h2>Cancelling a run in flight</h2>
 *
 * <p>
 * Every run owns a fresh {@link InterruptCoordinator} for its lifetime, exactly as a session's turn does, and
 * {@link #interrupt(ScheduledTaskId, InterruptReason)} trips it from any thread. Unscheduling a task cannot stop work
 * that has already begun &mdash; a routine with a long-running step would otherwise carry on for minutes after its
 * owner cancelled it, which is the failure this seam exists to close.
 *
 * <p>
 * Propagation follows the framework's cooperative-first rule (see {@code docs/design/scheduling/routine-interrupt.md} ›
 * 전파 사다리), so what an interrupt actually stops depends on the step's tool:
 *
 * <ul>
 * <li>The run stops at the next <b>step boundary</b> unconditionally. This holds for every tool, including ones that
 * ignore interrupts entirely, and it is the guarantee the other two are optimisations of.
 * <li>{@link InterruptBehavior#COOPERATIVE} steps see the signal through
 * {@link InterruptToolKeys#CANCELLATION_SIGNAL} on their {@link ToolContext} and can return early from within a step.
 * <li>{@link InterruptBehavior#THREAD_INTERRUPT} and {@link InterruptBehavior#EXTERNALLY_TERMINATED} steps are
 * terminated where they stand &mdash; see {@link #executeWithTimeout}.
 * </ul>
 *
 * <p>
 * <b>Node-locality.</b> The in-flight registry is this instance's; an interrupt can only be honoured by the node
 * running the work. In a scale-out deployment a run on another node is reported as "nothing running here" rather than
 * stopped, the same limitation {@code TaskStop} carries for background subagent tasks.
 *
 * <p>
 * <b>One occurrence, not the task.</b> A run started for a {@link ScheduledFire} that carries a slot
 * ({@link #execute(ScheduledTask, ScheduledFire)}) is registered under the fire's occurrence key, and
 * {@link #interrupt(ScheduledTaskId, String, InterruptReason)} stops only that run — a cancel aimed at an occurrence
 * that arrives after it finished is a no-op instead of stopping the next occurrence's run. A cancel that arrives
 * <em>before</em> its occurrence's run registers here is not lost either: it leaves a short-lived, bounded tombstone
 * for that one occurrence, and the run trips itself the moment it registers (see the keyed {@code interrupt}).
 *
 * <h2>Draining</h2>
 *
 * <p>
 * {@link #inFlightRunCount()} and {@link #awaitIdle(Duration)} let a host drain a node without tearing anything down:
 * they only watch. Stopping new fires is the engine's half ({@link SchedulingEngine#pauseFires()}); {@link #shutdown()}
 * remains the destructive end, which interrupts whatever is still running.
 *
 * <h2>Tracing</h2>
 *
 * <p>
 * With a tracer wired ({@link #withTracer(Tracer)}), each run is a {@link SpanType#ROUTINE ROUTINE} root span and each
 * step attempt a {@link SpanType#TOOL TOOL} child of it. The attempt's tool receives call metadata pointing at that
 * span, so a subagent the step starts ({@code Task}, {@code Workflow}, a fork-mode skill) nests under it. A routine
 * has no session, so the trace's group key is {@code routine:<taskId>}: every fire of one task groups together, each
 * fire its own trace. Without a tracer nothing is recorded and the step context is unchanged.
 *
 * <h2>Usage quota</h2>
 *
 * <p>
 * With a {@link QuotaGuardFactory} wired ({@link #withQuotaGuardFactory(QuotaGuardFactory)}), each run resolves
 * <b>one</b> {@link QuotaGuard}, as a turn does: no session, the task's owner as principal, the run's execution
 * attributes. The steps' context carries it under {@link ToolContextKeys#QUOTA_GUARD}, so a subagent a step starts
 * ({@code Task}, {@code Workflow}, a fork-mode skill) or an inline LLM skill charges the owner's keys instead of none,
 * and every step and retry of the run shares it.
 *
 * <p>
 * The executor does not refuse a step itself. A usage quota limits LLM spend, and every LLM call a step can reach
 * &mdash; a fork's iterations, an inline skill's calls &mdash; already checks this guard before it is made, the same
 * check a turn makes before each iteration. So once the owner is over quota, the forks and skills a step starts stop
 * before their first call, while a step that calls no LLM ({@code Bash}, {@code Read}) runs as it always did. How the
 * stop shows depends on the tool: a fork-mode skill fails with {@code QUOTA_EXCEEDED} in its error, while {@code Task}
 * reports every fork stop, this one included, as a {@code Completion reason:} line in a successful result. The
 * executor adds two things, neither of which refuses a step. An attempt that failed <em>because</em> of the quota,
 * while the guard still reports it, is not retried, since the retry would stop the same way. And a run filed as a
 * success while the guard reports a violation logs a WARN, so a run whose LLM work was stopped does not pass silently
 * (backlog UQ-4). Without a factory no guard is resolved and the key is absent, as before (usage-quota design ›
 * 예약 루틴).
 */
public class RoutineExecutor {

    private static final Logger log = LoggerFactory.getLogger(RoutineExecutor.class);

    /**
     * How a usage-quota stop opens wherever it reaches a step's error: a fork's stop result
     * ({@code DefaultSubagentExecutor}) and an inline skill's ({@code LlmSkillExecutor}) both say it this way, and a
     * fork-mode skill's error carries the fork's. The bare reason name is not enough &mdash; a cloud CLI's own
     * {@code QUOTA_EXCEEDED} error has nothing to do with LLM usage.
     */
    private static final String QUOTA_STOP_PREFIX = "Execution stopped: " + CompletionReason.QUOTA_EXCEEDED.name();

    @ExternallyManaged
    private final AgentRuntimeRegistry agentRuntimeRegistry;
    private final ScheduledTaskEventPublisher eventPublisher;
    private final Clock clock;
    private final ExecutorService timeoutExecutor;
    private final ObjectMapper objectMapper;

    /**
     * Coordinators of the runs currently in progress on this instance, so an interrupt arriving on another thread can
     * find them.
     *
     * <p>
     * A task maps to a <em>set</em> of coordinators rather than to one, because "one run per task at a time" is not
     * this class's guarantee to make: it belongs to {@link ScheduledExecutionGuard}, whose contract explicitly admits
     * a caller that wants overlap ({@link ScheduledExecutionGuard#ALLOW_ALL}). Keying on the task and holding every
     * run under it means an interrupt stops all of that task's work here, which is what the request asks for, however
     * many runs the guard let through.
     *
     * <p>
     * Each entry also remembers the occurrence it runs ({@link ScheduledFire#getOccurrenceKey()}), so
     * {@link #interrupt(ScheduledTaskId, String, InterruptReason)} can stop one occurrence and leave the next alone.
     */
    private final Map<ScheduledTaskId, Set<InFlightRun>> inFlightRuns = new ConcurrentHashMap<>();

    /**
     * How many runs are in progress here, across every task; guarded by {@link #idleLock}, which
     * {@link #awaitIdle(Duration)} waits on. A count beside the map rather than a sum over it, so a waiter can be woken
     * exactly when it reaches zero.
     */
    private int inFlightCount;

    private final Object idleLock = new Object();

    /**
     * How long a keyed interrupt that found no run of its occurrence here is remembered
     * ({@link #interrupt(ScheduledTaskId, String, InterruptReason)}). Long enough to cover the gap between a fire being
     * admitted and its run registering — an execution-guard round-trip and a task load, normally well under a second —
     * with a wide margin; short enough that the tombstones of occurrences that ran elsewhere, or had already finished,
     * do not linger.
     */
    static final Duration OCCURRENCE_TOMBSTONE_TTL = Duration.ofMinutes(10);

    /**
     * At most this many occurrence tombstones are kept on this instance; past it the oldest goes first. A bound so that
     * a stream of cancels for occurrences that never run here — every node of a cluster records the ones it does not
     * run — cannot grow the set without limit.
     */
    static final int OCCURRENCE_TOMBSTONE_LIMIT = 1024;

    /**
     * Guards {@link #occurrenceTombstones} and the keyed half of the in-flight registry together: a keyed interrupt
     * scans the registry and, finding nothing, records a tombstone in one step, and a keyed run adds itself to the
     * registry and consumes its tombstone in one step. So whichever comes second sees the first — an interrupt racing
     * a run's registration either finds the run or leaves the tombstone the run then finds.
     */
    private final Object occurrenceLock = new Object();

    /**
     * Occurrence-targeted interrupts that arrived before their occurrence's run registered here, keyed by
     * {@code (taskId, occurrenceKey)}, in insertion order so expiry and eviction both take from the head. Guarded by
     * {@link #occurrenceLock}.
     */
    private final Map<Map.Entry<ScheduledTaskId, String>, Tombstone> occurrenceTombstones = new LinkedHashMap<>();

    /**
     * Records a ROUTINE span per run and a TOOL span per step attempt. Defaults to {@link Tracer#noop()}; wired via
     * {@link #withTracer(Tracer)}. {@code volatile} because it is set after construction and read by every fire.
     */
    private volatile Tracer tracer = Tracer.noop();

    /**
     * Whether step TOOL spans capture the tool result content. Defaults to {@link TracePayloadPolicy#summaryOnly()};
     * {@code volatile} for the same reason as {@link #tracer}.
     */
    private volatile TracePayloadPolicy tracePayloadPolicy = TracePayloadPolicy.summaryOnly();

    /**
     * Asked once per run for the run's execution attributes (issue #252). Defaults to
     * {@link RoutineExecutionAttributes#NONE}; {@code volatile} for the same reason as {@link #tracer}.
     */
    private volatile RoutineExecutionAttributes executionAttributes = RoutineExecutionAttributes.NONE;

    /**
     * Builds each run's usage-quota guard. Defaults to {@link QuotaGuardFactory#disabled()}; wired via
     * {@link #withQuotaGuardFactory(QuotaGuardFactory)}. {@code volatile} for the same reason as {@link #tracer}.
     */
    private volatile QuotaGuardFactory quotaGuardFactory = QuotaGuardFactory.disabled();

    /**
     * RoutineExecutor를 생성한다 (system UTC clock 사용).
     */
    public RoutineExecutor(@ExternallyManaged AgentRuntimeRegistry agentRuntimeRegistry,
            ScheduledTaskEventPublisher eventPublisher) {
        this(agentRuntimeRegistry, eventPublisher, Clock.systemUTC());
    }

    /**
     * RoutineExecutor를 생성한다.
     *
     * <p>
     * 결정론적 테스트를 위해 {@link Clock}을 주입할 수 있다. 프로덕션 코드에서는 일반적으로
     * {@link #RoutineExecutor(AgentRuntimeRegistry, ScheduledTaskEventPublisher)} 오버로드를 통해 {@link Clock#systemUTC()}을
     * 사용한다.
     */
    public RoutineExecutor(@ExternallyManaged AgentRuntimeRegistry agentRuntimeRegistry,
            ScheduledTaskEventPublisher eventPublisher, Clock clock) {
        this.agentRuntimeRegistry = Objects.requireNonNull(agentRuntimeRegistry, "Context registry cannot be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "Event publisher cannot be null");
        this.clock = Objects.requireNonNull(clock, "Clock cannot be null");
        objectMapper = JsonMapper.builder().build();
        timeoutExecutor = Executors.newCachedThreadPool(r -> {
            final Thread thread = new Thread(r, "routine-timeout");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Injects the tracer that records a ROUTINE span per run and a TOOL span per step attempt. Returns {@code this} for
     * fluent configuration; when unset, the executor keeps {@link Tracer#noop()} and behaviour is unchanged. The tracer
     * is application-scoped like this executor; neither owns nor closes the other.
     *
     * @param tracer
     *            the tracer (must not be null)
     * @return this executor
     */
    public RoutineExecutor withTracer(Tracer tracer) {
        this.tracer = Objects.requireNonNull(tracer, "tracer cannot be null");
        return this;
    }

    /**
     * Injects the policy deciding whether step TOOL spans capture the tool result content. When unset, the executor
     * keeps {@link TracePayloadPolicy#summaryOnly()}.
     *
     * @param policy
     *            the payload capture policy (must not be null)
     * @return this executor
     */
    public RoutineExecutor withTracePayloadPolicy(TracePayloadPolicy policy) {
        this.tracePayloadPolicy = Objects.requireNonNull(policy, "policy cannot be null");
        return this;
    }

    /**
     * Injects the host resolver asked once per run for the run's execution attributes: their {@code environment.*}
     * subset reaches the run's {@link EnvironmentRequest#requestAttributes()}, and the whole map reaches its steps'
     * {@link ToolContextKeys#EXECUTION_ATTRIBUTES_KEY}. When unset, the executor keeps
     * {@link RoutineExecutionAttributes#NONE} and behaviour is unchanged.
     *
     * @param executionAttributes
     *            the resolver (must not be null)
     * @return this executor
     */
    public RoutineExecutor withExecutionAttributes(RoutineExecutionAttributes executionAttributes) {
        this.executionAttributes = Objects.requireNonNull(executionAttributes, "executionAttributes cannot be null");
        return this;
    }

    /**
     * Injects the factory that builds each run's usage-quota guard, so the forks a step starts are charged to the
     * task's owner as a turn's forks are charged to its caller. Returns {@code this} for fluent configuration; when
     * unset, the executor keeps {@link QuotaGuardFactory#disabled()} and behaviour is unchanged. The factory, and the
     * ledger it holds, are application-scoped like this executor: borrowed, never closed.
     *
     * @param quotaGuardFactory
     *            the factory (must not be null)
     * @return this executor
     */
    public RoutineExecutor withQuotaGuardFactory(QuotaGuardFactory quotaGuardFactory) {
        this.quotaGuardFactory = Objects.requireNonNull(quotaGuardFactory, "quotaGuardFactory cannot be null");
        return this;
    }

    /**
     * Executes a routine for the given scheduled task, outside any scheduled fire — a direct call such as a manual
     * "run now". Delegates to {@link #execute(ScheduledTask, ScheduledFire)} with {@link ScheduledFire#untimed} fire.
     *
     * <p>
     * <b>Not the scheduler's entry point.</b> {@link ScheduledTaskManager} starts every scheduled run — keyed and
     * untimed fires alike — through {@link #execute(ScheduledTask, ScheduledFire)}, never through this method. A
     * subclass or test double that wants to observe or replace scheduled runs must override that method; overriding
     * only this one sees direct calls alone.
     *
     * @param task
     *            the scheduled task to execute
     * @return the routine execution result
     */
    public RoutineResult execute(ScheduledTask task) {
        Objects.requireNonNull(task, "Task cannot be null");
        return execute(task, ScheduledFire.untimed(task.getId()));
    }

    /**
     * Executes a routine for one fire of a scheduled task, with the run registered under the fire's
     * {@link ScheduledFire#getOccurrenceKey() occurrence key} so that
     * {@link #interrupt(ScheduledTaskId, String, InterruptReason)} can address it. A fire without a slot
     * ({@link ScheduledFire#untimed}) has no key, and its run is reachable by the task-wide
     * {@link #interrupt(ScheduledTaskId, InterruptReason)} only — exactly like a run started through
     * {@link #execute(ScheduledTask)}.
     *
     * <p>
     * This is the single entry point {@link ScheduledTaskManager} uses for every scheduled run, untimed fires included;
     * {@link #execute(ScheduledTask)} delegates here too. Override this method, not the one-argument form, to observe
     * or replace scheduled runs.
     *
     * <p>
     * When a keyed interrupt for this fire's occurrence arrived before the run registered (and within
     * {@link #OCCURRENCE_TOMBSTONE_TTL}), the run starts already interrupted with that request's reason and ends as
     * cancelled before its first step.
     *
     * @param task
     *            the scheduled task to execute (must not be null)
     * @param fire
     *            the fire this run serves (must not be null; {@link ScheduledFire#untimed} for a run without a slot);
     *            its task id must be {@code task}'s
     * @return the routine execution result
     * @throws NullPointerException
     *             if {@code task} or {@code fire} is null
     * @throws IllegalArgumentException
     *             if {@code fire} names a different task
     */
    public RoutineResult execute(ScheduledTask task, ScheduledFire fire) {
        Objects.requireNonNull(task, "Task cannot be null");
        Objects.requireNonNull(fire, "Fire cannot be null");
        if (!fire.getTaskId().equals(task.getId())) {
            throw new IllegalArgumentException(
                    "Fire " + fire + " does not belong to task '" + task.getId() + "'; refusing to run it");
        }
        final String occurrenceKey = fire.getOccurrenceKey().orElse(null);

        // Minted here rather than with the step context so the run's root span can name it too.
        final ExecutionId executionId = ExecutionId.generate("routine:" + task.getId());
        // Snapshot the volatile tracing fields once, so one run traces consistently.
        final RoutineTrace trace = RoutineTrace.open(tracer, tracePayloadPolicy, task, executionId);
        final InterruptCoordinator coordinator = new DefaultInterruptCoordinator();
        final InFlightRun run = new InFlightRun(coordinator, occurrenceKey);
        final Optional<InterruptReason> earlyCancel = registerRun(task.getId(), run);
        if (earlyCancel.isPresent()) {
            // Tripped before the first step, so the run's own gate records it as cancelled rather than running it.
            log.info("Occurrence '{}' of task '{}' was cancelled before its run started here ({}); not running it",
                    occurrenceKey, task.getId(), earlyCancel.get());
            coordinator.requestInterrupt(earlyCancel.get());
        }
        RoutineResult result = null;
        try {
            result = runRoutine(task, coordinator, executionId, trace);
            return result;
        } finally {
            try {
                trace.close(result);
            } finally {
                // Nested, so a Tracer that throws while closing the span cannot leave the run registered: the
                // in-flight count would stay raised for good, awaitIdle would never see zero and isRunning would
                // stay true. Deregister before closing, so an interrupt racing this teardown either finds the
                // coordinator and trips a run that is already unwinding (harmless), or does not find it at all.
                // Closing first would leave a window where the registry hands out a coordinator that rejects new
                // registrars.
                try {
                    deregisterRun(task.getId(), run);
                } finally {
                    coordinator.close();
                }
            }
        }
    }

    /**
     * Interrupts every run of {@code taskId} currently in progress <b>on this instance</b>.
     *
     * <p>
     * Cooperative, in both senses. The call returns as soon as the signal is tripped rather than waiting for the run
     * to unwind, so a run may still be in progress for a moment afterwards; and how quickly it unwinds is set by the
     * step it is in, which is the propagation ladder described on this class. What is guaranteed is that no
     * <em>further</em> step starts.
     *
     * @param taskId
     *            the task whose runs should be stopped (must not be null)
     * @param reason
     *            why (must not be null)
     * @return {@code true} if at least one in-flight run was signalled here, {@code false} if nothing of this task is
     *         running on this instance — including the case where it runs on another node
     * @throws NullPointerException
     *             if either argument is null
     */
    public boolean interrupt(ScheduledTaskId taskId, InterruptReason reason) {
        Objects.requireNonNull(taskId, "Task ID cannot be null");
        Objects.requireNonNull(reason, "Reason cannot be null");

        final Set<InFlightRun> runs = inFlightRuns.get(taskId);
        if (runs == null || runs.isEmpty()) {
            log.debug("No in-flight run of task '{}' on this instance; interrupt({}) is a no-op", taskId, reason);
            return false;
        }

        int signalled = 0;
        for (InFlightRun run : runs) {
            run.coordinator.requestInterrupt(reason);
            signalled++;
        }

        // The set can empty out between the check above and this loop, in which case nothing was signalled and this
        // is the same non-event as an unknown task id — say so at the same level rather than announcing zero runs.
        if (signalled == 0) {
            log.debug("The last run of task '{}' finished before interrupt({}) reached it", taskId, reason);
            return false;
        }

        log.info("Interrupted {} in-flight run(s) of task '{}' ({})", signalled, taskId, reason);
        return true;
    }

    /**
     * Interrupts the run of one occurrence of {@code taskId} — the one started for the fire whose
     * {@link ScheduledFire#getOccurrenceKey() occurrence key} is {@code occurrenceKey} — if it is in progress <b>on
     * this instance</b>.
     *
     * <p>
     * Differs from {@link #interrupt(ScheduledTaskId, InterruptReason)} in what happens when the named occurrence is no
     * longer the running one. The task-wide form stops whatever of the task is running now — correct for an owner
     * stopping a wedged task or a node shutting down, wrong for a host cancelling the occurrence it queued: by the time
     * the request arrives, possibly across the bus, that occurrence may have finished and the next one started, and the
     * task-wide form would stop that one instead. This form compares the key against each run's and does nothing on a
     * mismatch.
     *
     * <p>
     * A run started without a slot — through {@link #execute(ScheduledTask)}, or for a {@link ScheduledFire#untimed}
     * fire — has no occurrence key and is never matched here; only the task-wide form reaches it. Cooperative in the
     * same senses as the task-wide form.
     *
     * <p>
     * <b>Early cancels.</b> A host cancelling a fire it queued may be faster than the fire: the request can arrive
     * while the fire is still between admission and its run (an execution-guard round-trip, a task load). So when
     * nothing matches, the request is remembered as a tombstone for exactly {@code (taskId, occurrenceKey)}, and a run
     * of that occurrence that registers within {@link #OCCURRENCE_TOMBSTONE_TTL} starts already interrupted with this
     * {@code reason}; the first such run consumes the tombstone. A tombstone names one occurrence, so it never touches
     * any other occurrence of the task, nor a run without a slot — the guarantee that a late cancel cannot stop the
     * next occurrence is unchanged. The set is node-local and bounded ({@link #OCCURRENCE_TOMBSTONE_LIMIT}, oldest
     * evicted first); a tombstone for an occurrence that never runs here (it ran on another node, or had finished)
     * simply expires. One consequence: if the same occurrence is run again here within the TTL after a cancel that
     * arrived once it had finished (a scheduler re-delivering a fire it already delivered), that repeat is cancelled —
     * which is what the cancel named.
     *
     * @param taskId
     *            the task (must not be null)
     * @param occurrenceKey
     *            the occurrence to stop, as {@link ScheduledFire#getOccurrenceKey()} gave it (must not be null or
     *            blank)
     * @param reason
     *            why (must not be null)
     * @return {@code true} if a run of that occurrence was signalled here, {@code false} if none is in progress on this
     *         instance — because it has finished, has not started (it will start interrupted if it registers here
     *         within the TTL), runs on another node, or the key names another occurrence
     * @throws NullPointerException
     *             if any argument is null
     * @throws IllegalArgumentException
     *             if {@code occurrenceKey} is blank
     */
    public boolean interrupt(ScheduledTaskId taskId, String occurrenceKey, InterruptReason reason) {
        Objects.requireNonNull(taskId, "Task ID cannot be null");
        Objects.requireNonNull(occurrenceKey, "Occurrence key cannot be null");
        Objects.requireNonNull(reason, "Reason cannot be null");
        if (occurrenceKey.isBlank()) {
            // A blank key matches no run here, but a bus would carry it and a remote decoder reads blank as task-wide,
            // so the same call would stop nothing locally and everything remotely. Refuse it at the door.
            throw new IllegalArgumentException("Occurrence key cannot be blank");
        }

        int signalled = 0;
        synchronized (occurrenceLock) {
            final Set<InFlightRun> runs = inFlightRuns.get(taskId);
            if (runs != null) {
                for (InFlightRun run : runs) {
                    if (occurrenceKey.equals(run.occurrenceKey)) {
                        run.coordinator.requestInterrupt(reason);
                        signalled++;
                    }
                }
            }
            if (signalled == 0) {
                recordTombstone(taskId, occurrenceKey, reason);
            }
        }
        if (signalled == 0) {
            log.debug(
                    "No in-flight run of occurrence '{}' of task '{}' on this instance; interrupt({}) is remembered"
                            + " for {} in case that run has not registered yet",
                    occurrenceKey, taskId, reason, OCCURRENCE_TOMBSTONE_TTL);
            return false;
        }
        log.info("Interrupted the in-flight run of occurrence '{}' of task '{}' ({})", occurrenceKey, taskId, reason);
        return true;
    }

    /**
     * Returns how many routine runs are in progress on this instance, across every task. For a host draining a node:
     * reading it changes nothing, and the answer can change the moment it is read, so pair it with
     * {@link #awaitIdle(Duration)} rather than polling it into control flow.
     *
     * @return the number of runs in progress here
     */
    public int inFlightRunCount() {
        synchronized (idleLock) {
            return inFlightCount;
        }
    }

    /**
     * Waits until no routine run is in progress on this instance, or until {@code timeout} has passed — whichever
     * comes first. <b>Nothing is interrupted</b>: this only watches. A host draining a worker stops new fires first
     * ({@link SchedulingEngine#pauseFires()}), then waits here, and only once this returns {@code false} decides
     * whether to stop what is left ({@link #interrupt(ScheduledTaskId, InterruptReason)}, or the engine's
     * {@link SchedulingEngine#close() close()}).
     *
     * <p>
     * <b>{@code close()} does not always interrupt.</b> It shuts the task scheduler down before this executor, and an
     * owned Quartz scheduler waits for its running jobs on shutdown by default — those jobs are the routines still
     * running here, so {@code close()} blocks until they end and never gets to interrupt them. Build that scheduler
     * with {@code QuartzTaskSchedulerBuilder.waitForJobsOnShutdown(false)} for a drain whose timeout should end in an
     * interrupt; the waiting has already been done here.
     *
     * <p>
     * Idle is a moment, not a state: unless new fires are refused, a run may start the instant this returns
     * {@code true}.
     *
     * @param timeout
     *            how long to wait at most (must not be null or negative; zero checks without waiting)
     * @return {@code true} if no run was in progress when this returned, {@code false} if the timeout passed first
     * @throws InterruptedException
     *             if the calling thread is interrupted while waiting
     */
    public boolean awaitIdle(Duration timeout) throws InterruptedException {
        Objects.requireNonNull(timeout, "Timeout cannot be null");
        if (timeout.isNegative()) {
            throw new IllegalArgumentException("Timeout cannot be negative: " + timeout);
        }
        final long deadline = System.nanoTime() + SchedulingDurations.saturatedNanos(timeout);
        synchronized (idleLock) {
            while (inFlightCount > 0) {
                final long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    return false;
                }
                TimeUnit.NANOSECONDS.timedWait(idleLock, remaining);
            }
            return true;
        }
    }

    /**
     * Reports whether a run of {@code taskId} is in progress on this instance. Intended for tests and diagnostics —
     * do not gate control flow on it, since the answer can change between the read and the act.
     *
     * @param taskId
     *            the task id to check (must not be null)
     * @return {@code true} if at least one run of the task is in progress here
     */
    public boolean isRunning(ScheduledTaskId taskId) {
        Objects.requireNonNull(taskId, "Task ID cannot be null");
        final Set<InFlightRun> runs = inFlightRuns.get(taskId);
        return runs != null && !runs.isEmpty();
    }

    /**
     * Adds {@code run} to the registry and, for a keyed run, consumes the tombstone an early cancel left for its
     * occurrence.
     *
     * @return the reason of the early cancel to apply to the run, or empty
     */
    private Optional<InterruptReason> registerRun(ScheduledTaskId taskId, InFlightRun run) {
        synchronized (idleLock) {
            inFlightCount++;
        }
        if (run.occurrenceKey == null) {
            inFlightRuns.computeIfAbsent(taskId, id -> ConcurrentHashMap.newKeySet()).add(run);
            return Optional.empty();
        }
        synchronized (occurrenceLock) {
            inFlightRuns.computeIfAbsent(taskId, id -> ConcurrentHashMap.newKeySet()).add(run);
            return consumeTombstone(taskId, run.occurrenceKey);
        }
    }

    /** Remembers an early cancel for one occurrence. Caller holds {@link #occurrenceLock}. */
    private void recordTombstone(ScheduledTaskId taskId, String occurrenceKey, InterruptReason reason) {
        final Instant now = clock.instant();
        expireTombstones(now);
        final Map.Entry<ScheduledTaskId, String> key = Map.entry(taskId, occurrenceKey);
        // Re-inserted rather than updated, so a repeated cancel moves to the tail and keeps insertion order = expiry.
        occurrenceTombstones.remove(key);
        occurrenceTombstones.put(key, new Tombstone(reason, now.plus(OCCURRENCE_TOMBSTONE_TTL)));
        final var oldest = occurrenceTombstones.entrySet().iterator();
        while (occurrenceTombstones.size() > OCCURRENCE_TOMBSTONE_LIMIT) {
            oldest.next();
            oldest.remove();
        }
    }

    /** Takes the live tombstone for one occurrence, if any. Caller holds {@link #occurrenceLock}. */
    private Optional<InterruptReason> consumeTombstone(ScheduledTaskId taskId, String occurrenceKey) {
        if (occurrenceTombstones.isEmpty()) {
            return Optional.empty();
        }
        final Instant now = clock.instant();
        expireTombstones(now);
        final Tombstone tombstone = occurrenceTombstones.remove(Map.entry(taskId, occurrenceKey));
        return tombstone == null ? Optional.empty() : Optional.of(tombstone.reason);
    }

    /** Drops expired tombstones from the head. Caller holds {@link #occurrenceLock}. */
    private void expireTombstones(Instant now) {
        final var it = occurrenceTombstones.values().iterator();
        while (it.hasNext()) {
            if (it.next().expiresAt.isAfter(now)) {
                return;
            }
            it.remove();
        }
    }

    /**
     * How many occurrence tombstones are held on this instance, expired or not. For tests.
     *
     * @return the number of remembered early cancels
     */
    int occurrenceTombstoneCount() {
        synchronized (occurrenceLock) {
            return occurrenceTombstones.size();
        }
    }

    private void deregisterRun(ScheduledTaskId taskId, InFlightRun run) {
        try {
            removeRun(taskId, run);
        } finally {
            synchronized (idleLock) {
                inFlightCount--;
                if (inFlightCount == 0) {
                    idleLock.notifyAll();
                }
            }
        }
    }

    private void removeRun(ScheduledTaskId taskId, InFlightRun run) {
        inFlightRuns.computeIfPresent(taskId, (id, runs) -> {
            runs.remove(run);
            // Drop the entry rather than leaving an empty set behind: the map is keyed by task id and a long-lived
            // engine would otherwise accumulate one entry per task ever fired.
            return runs.isEmpty() ? null : runs;
        });
    }

    private void interruptAll(InterruptReason reason) {
        for (Set<InFlightRun> runs : inFlightRuns.values()) {
            for (InFlightRun run : runs) {
                run.coordinator.requestInterrupt(reason);
            }
        }
    }

    private RoutineResult runRoutine(ScheduledTask task, InterruptCoordinator coordinator, ExecutionId executionId,
            RoutineTrace trace) {
        final CancellationSignal signal = coordinator.getSignal();
        final Instant startedAt = clock.instant();
        final List<StepResult> stepResults = new ArrayList<>();
        final RunOutputs outputs = new RunOutputs(task.getRoutine());
        final List<StepResult> toleratedFailures = new ArrayList<>();

        log.info("Starting routine execution for task '{}'", task.getId());
        logDefinitionDrift(task);
        eventPublisher.publish(new TaskStartedEvent(task));

        final RunAttributes attributes = resolveExecutionAttributes(task, executionId);
        final RunQuota quota = createQuotaGuard(task, attributes);
        final ToolContext context = buildToolContext(task, signal, executionId, trace, attributes, quota);

        for (int i = 0; i < task.getRoutine().size(); i++) {
            // Step boundary gate. Every step from here on is simply not started, which is why the run stops within
            // one step of the interrupt even when its tools ignore cancellation entirely. The per-step machinery
            // below only shortens that last step; this is what makes stopping correct rather than merely prompt.
            if (signal.isCancelled()) {
                return cancelled(task, stepResults, signal, startedAt);
            }

            final RoutineStep step = task.getRoutine().get(i);
            outputs.current = i;
            final Optional<StepResult> attempted = executeStep(task, step, i, context, outputs,
                    new StepRun(coordinator, trace, quota.guard));
            if (attempted.isEmpty()) {
                // An interrupt arrived between the gate above and the step's own, so the step never started. Record
                // nothing for it: a run's step results are what it attempted, and counting a step it never began
                // would make getTotalStepCount() describe the routine's length rather than the run.
                return cancelled(task, stepResults, signal, startedAt);
            }

            final StepResult stepResult = attempted.get();
            stepResults.add(stepResult);

            if (stepResult.isHalted()) {
                // A stop that landed while the step ran wins, as it does over a failure: the run was stopped, and
                // that is the record an operator who pressed stop expects.
                if (signal.isCancelled()) {
                    return cancelled(task, stepResults, signal, startedAt);
                }
                return halted(task, stepResults, stepResult.getHaltReason().orElseThrow(), startedAt);
            }

            if (stepResult.isSuccess()) {
                outputs.succeeded(i, stepResult.getStdout());
                eventPublisher.publish(new StepCompletedEvent(task, step, stepResult, i));
            } else {
                // An interrupt that lands inside a step arrives here as an ordinary step failure — a terminated tool
                // returns an error like any other. Reading the signal before the failure is what keeps a stopped run
                // from being filed as a broken one; the step's own error is preserved in stepResults regardless.
                if (signal.isCancelled()) {
                    return cancelled(task, stepResults, signal, startedAt);
                }

                eventPublisher.publish(new StepFailedEvent(task, step, stepResult, i));

                // A tolerated failure lets the run go on. Safe because a later step that references this one fails in
                // turn without calling its tool (RunOutputs), so nothing runs on a result that was never produced. A
                // quota stop is not tolerated: the next step's fork or skill would stop the same way, over quota.
                if (step.isContinueOnFailure() && !isQuotaStop(stepResult)) {
                    outputs.failed(i);
                    toleratedFailures.add(stepResult);
                    log.warn("Step {} of task '{}' failed and is tolerated (continue_on_failure): {}", i, task.getId(),
                            stepResult.getErrorMessage().orElse("no message"));
                    continue;
                }

                final Instant completedAt = clock.instant();
                final String errorMessage = stepResult.getErrorMessage().orElse("Step " + i + " failed");
                final RoutineResult result = RoutineResult.failure(task.getId(), stepResults, errorMessage, startedAt,
                        completedAt);

                log.error("Routine execution failed for task '{}' at step {}: {}", task.getId(), i, errorMessage);
                eventPublisher.publish(new TaskFailedEvent(task, result));

                return result;
            }
        }

        if (!toleratedFailures.isEmpty()) {
            return degraded(task, stepResults, toleratedFailures, startedAt);
        }

        final Instant completedAt = clock.instant();
        final RoutineResult result = RoutineResult.success(task.getId(), stepResults, startedAt, completedAt);

        warnIfCompletedOverQuota(task, quota.guard);
        log.info("Routine execution completed successfully for task '{}'", task.getId());
        eventPublisher.publish(new TaskCompletedEvent(task, result));

        return result;
    }

    /**
     * Builds and announces the result of a run that went through every step with tolerated failures.
     *
     * <p>
     * It is announced as a {@link TaskFailedEvent}, not as a completion: {@code TaskCompletedEvent} means every step
     * succeeded, and a listener that alerts on failures must not quietly miss a run whose steps failed. A listener that
     * cares about the difference reads {@link RoutineResult#isDegraded()}.
     */
    private RoutineResult degraded(ScheduledTask task, List<StepResult> stepResults, List<StepResult> toleratedFailures,
            Instant startedAt) {
        final StepResult first = toleratedFailures.get(0);
        final String errorMessage = "Step " + first.getStepIndex() + " failed: "
                + first.getErrorMessage().orElse("no message")
                + (toleratedFailures.size() > 1 ? " (+" + (toleratedFailures.size() - 1) + " more)" : "");
        final Instant completedAt = clock.instant();
        final RoutineResult result = RoutineResult.degraded(task.getId(), stepResults, errorMessage, startedAt,
                completedAt);

        log.warn("Routine execution for task '{}' completed degraded, {} tolerated failure(s): {}", task.getId(),
                toleratedFailures.size(), errorMessage);
        eventPublisher.publish(new TaskFailedEvent(task, result));

        return result;
    }

    /** Whether a step's failure is a usage-quota stop (see {@link #QUOTA_STOP_PREFIX}). */
    private static boolean isQuotaStop(StepResult stepResult) {
        return stepResult.getErrorMessage().map(message -> message.contains(QUOTA_STOP_PREFIX)).orElse(false);
    }

    /**
     * Builds and announces the result of a run that was stopped before it finished.
     *
     * <p>
     * The reason comes from the signal rather than from the caller, so the record names whoever actually tripped it
     * first — a host shutdown that overtakes an owner's cancellation is reported as the shutdown it was.
     */
    private RoutineResult cancelled(ScheduledTask task, List<StepResult> stepResults, CancellationSignal signal,
            Instant startedAt) {
        final InterruptReason reason = signal.getReason().orElse(InterruptReason.TASK_CANCELLED);
        final Instant completedAt = clock.instant();
        final RoutineResult result = RoutineResult.cancelled(task.getId(), stepResults, reason, startedAt, completedAt);

        log.info("Routine execution for task '{}' cancelled ({}) after {}/{} step(s)", task.getId(), reason,
                stepResults.size(), task.getRoutine().size());
        eventPublisher.publish(new TaskInterruptedEvent(task, result, reason));

        return result;
    }

    /**
     * Builds and announces the result of a run a step halted on purpose. Not a failure — no {@link TaskFailedEvent},
     * and no {@code StepFailedEvent} for the halting step.
     */
    private RoutineResult halted(ScheduledTask task, List<StepResult> stepResults, String reason, Instant startedAt) {
        final Instant completedAt = clock.instant();
        final RoutineResult result = RoutineResult.halted(task.getId(), stepResults, reason, startedAt, completedAt);

        log.info("Routine execution for task '{}' halted at step {}/{}: {}", task.getId(), stepResults.size(),
                task.getRoutine().size(), reason);
        eventPublisher.publish(new TaskHaltedEvent(task, result));

        return result;
    }

    /**
     * Reports whether the bound agent's definition still matches what it was when the task was scheduled.
     *
     * <p>
     * A cron task outlives the moment it was created, and the definition it fires against is whatever the registry
     * holds now &mdash; someone may have edited the agent's {@code agent.md} in between. That is allowed on purpose:
     * pinning the old definition would mean a task quietly running a prompt its owner has since rewritten, which is
     * the worse outcome. What is owed instead is a record, so that a surprising run can be explained afterwards
     * rather than guessed at.
     *
     * <p>
     * The comparison is skipped, silently, when the task carries no recorded version (created before the field
     * existed, or by a caller that did not supply one) or when the bound runtime is not registered. Neither is this
     * method's business to complain about &mdash; the second is reported with a real failure a few steps later, where
     * the run actually stops.
     */
    private void logDefinitionDrift(ScheduledTask task) {
        final Optional<AgentDefinitionVersion> scheduled = task.getAgentDefinitionVersion();
        if (scheduled.isEmpty()) {
            return;
        }

        final Optional<AgentRuntime> runtime = agentRuntimeRegistry.get(task.getBoundRuntimeId());
        if (runtime.isEmpty()) {
            return;
        }

        final AgentDefinitionVersion current = AgentDefinitionVersion.from(runtime.get().getAgent());
        if (current.equals(scheduled.get())) {
            log.debug("Task '{}' runs the agent definition it was scheduled against (version {})", task.getId(),
                    current);
        } else {
            log.warn(
                    "Agent definition for '{}' changed since task '{}' was scheduled: {} -> {}. "
                            + "The task runs the current definition — scheduling does not pin the old one.",
                    task.getBoundRuntimeId(), task.getId(), scheduled.get(), current);
        }
    }

    /**
     * Builds the {@link ToolContext} shared by every step of one routine run.
     *
     * <p>
     * Five entries are populated, besides the execution environment. The first two are taken from the task itself, so
     * a cron re-fire long after the originating session ended still carries them:
     *
     * <ul>
     * <li>{@link ToolContextKeys#AGENT_RUNTIME_ID} &mdash; the task's bound runtime. This is the same value the tools
     * are resolved from a few lines below, so a step that reads it can only ever see the runtime that is actually
     * running it. Without it the scheduling tools are unusable from a routine: {@code ScheduleTask} rejects the call
     * outright, and {@code Task} / {@code TaskList} / {@code TaskStop} / {@code AgentOutput} either throw or silently
     * fall back to an unscoped view.</li>
     * <li>{@link ToolContextKeys#PRINCIPAL} &mdash; the task's owner. Previously a routine step that created a nested
     * task recorded {@code Principal.system()} as its owner (the fallback in {@code ScheduleTaskTool}), erasing the
     * human the work was scheduled for.</li>
     * <li>{@link ToolContextKeys#EXECUTION_ID} &mdash; a fresh {@link ExecutionId} per fire, unlike the two above. It
     * is what a step should correlate its own logs and per-run state on: two fires of the same task, or two tasks
     * firing concurrently, share a runtime id and an owner but never an execution id.</li>
     * <li>{@link InterruptToolKeys#CANCELLATION_SIGNAL} &mdash; this run's cancellation signal, so a
     * {@link InterruptBehavior#COOPERATIVE} step can poll it and return early instead of running to completion in a
     * run that has already been stopped. Steps that ignore it are no worse off than before: they finish, and the
     * boundary gate stops the run at the next step.</li>
     * <li>{@link ReadTool#FILE_STAMPS_KEY} &mdash; a fresh, empty read-stamp map per fire, the same thing the two
     * agent executors put into each of their executions (execution-environment-files design §5). With it a routine's
     * {@code Edit} step works after a {@code Read} step of the same run, and a {@code Write} step that overwrites an
     * existing file is refused unless that file was read (or written) earlier in the same run. The map is created
     * here and referenced only by this run's context: it is not kept on this executor, on the task or on the runtime,
     * all of which outlive the run, so nothing read in one fire licenses a write in the next. A subagent a step starts
     * gets its own map from {@code DefaultSubagentExecutor}, as a fork of a turn does.</li>
     * </ul>
     *
     * <p>
     * With a {@link RoutineExecutionAttributes} resolver wired, the context also carries the run's attributes under
     * {@link ToolContextKeys#EXECUTION_ATTRIBUTES_KEY}, as a turn's does; without one the key is absent, as before.
     *
     * <p>
     * {@link ToolContextKeys#SESSION_ID} and {@link ToolContextKeys#INVOKING_SESSION_ID} remain deliberately
     * <b>not</b> set, and the execution id is what makes leaving them empty affordable. A scheduled run has no
     * session: nobody is waiting on it and there is no transcript to attribute it to. Minting a synthetic
     * {@code SessionId} would let per-session state (skill approvals among them) key on a value no user ever saw and
     * that changes on every fire &mdash; so a run that needs an identifier gets one that admits what it is.
     *
     * <p>
     * Publishing {@code AGENT_RUNTIME_ID} widens one thing on purpose, and it is not a no-op: a skill invoked from a
     * routine step now reaches {@code AgentApprovalStore}, which it could not do while the context was empty. The
     * remaining chain stays fail-closed &mdash; the session-scoped store still misses (no session id) and the
     * rule-based tail still defaults to {@code ASK}, which {@code SkillTool} treats as a denial. What changes is that
     * an explicit "always allow for this agent" grant now also covers this agent's unattended runs, which is precisely
     * what that grant is documented to mean: agent-wide, no TTL, not cleared by {@code /clear}. Narrow it with
     * {@code /revoke}, or approve per-session instead.
     *
     * <p>
     * With tracing on, the context also carries {@link ToolContextKeys#LLM_CALL_METADATA_KEY} pointing at the run's
     * ROUTINE span; each step attempt rotates it to its own TOOL span. Tracing off, the key is absent, as before.
     *
     * <p>
     * With a {@link QuotaGuardFactory} wired, the context carries the run's guard under
     * {@link ToolContextKeys#QUOTA_GUARD} &mdash; the disabled guard if resolving it failed, so the write-once slot is
     * filled honestly. Without one the key is absent, as before.
     */
    private ToolContext buildToolContext(ScheduledTask task, CancellationSignal signal, ExecutionId executionId,
            RoutineTrace trace, RunAttributes attributes, RunQuota quota) {
        final ToolContext.Builder builder = ToolContext.builder()
                .put(ToolContextKeys.AGENT_RUNTIME_ID, task.getBoundRuntimeId())
                .put(ToolContextKeys.PRINCIPAL, task.getOwner()).put(ToolContextKeys.EXECUTION_ID, executionId)
                .put(InterruptToolKeys.CANCELLATION_SIGNAL, signal)
                .put(ReadTool.FILE_STAMPS_KEY, new ConcurrentHashMap<>());
        if (!attributes.values.isEmpty()) {
            builder.put(ToolContextKeys.EXECUTION_ATTRIBUTES_KEY, attributes.values);
        }
        if (quota.published) {
            builder.put(ToolContextKeys.QUOTA_GUARD, quota.guard);
        }
        putExecutionEnvironment(builder, task, executionId, attributes);
        trace.metadata().ifPresent(metadata -> builder.put(ToolContextKeys.LLM_CALL_METADATA_KEY, metadata)
                // and the tracer beside it, so a step tool that makes calls of its own (ExecuteCode) traces them
                .put(ToolContextKeys.TRACER, trace.tracer)
                // and the run's payload policy, so those nested spans record what the step spans record
                .put(ToolContextKeys.TRACE_PAYLOAD_POLICY, trace.policy));
        return builder.build();
    }

    /**
     * Resolves the run's execution environment once, from the bound runtime's provider, so a routine's
     * {@code Bash}/{@code Read} steps run where the agent's executions do (execution-environment design §6). A
     * runtime that is not registered, or that carries no provider, yields an unavailable environment whose tools fail
     * with the cause — a routine never falls back to the host. So does a resolver that failed to answer: its
     * placement intent is unknown, and resolving without it would silently ignore it.
     */
    private void putExecutionEnvironment(ToolContext.Builder builder, ScheduledTask task, ExecutionId executionId,
            RunAttributes attributes) {
        final Optional<AgentRuntime> runtime = agentRuntimeRegistry.get(task.getBoundRuntimeId());
        final ExecutionEnvironmentProvider provider = runtime.filter(EnvironmentProviding.class::isInstance)
                .map(EnvironmentProviding.class::cast).map(EnvironmentProviding::getExecutionEnvironmentProvider)
                .orElse(null);
        final ExecutionEnvironment environment;
        if (runtime.isEmpty()) {
            environment = UnavailableExecutionEnvironment
                    .of("no agent runtime registered for " + task.getBoundRuntimeId());
        } else if (provider == null) {
            environment = UnavailableExecutionEnvironment.of("agent runtime " + runtime.get().getClass().getName()
                    + " provides no ExecutionEnvironmentProvider");
        } else if (attributes.failure != null) {
            environment = UnavailableExecutionEnvironment.of(attributes.failure);
        } else {
            environment = ExecutionEnvironments.resolveOrUnavailable(provider,
                    EnvironmentRequest.builder().agentRuntimeId(task.getBoundRuntimeId())
                            .agent(runtime.get().getAgent()).executionId(executionId).principal(task.getOwner()),
                    attributes.values);
        }
        builder.put(ToolContextKeys.EXECUTION_ENVIRONMENT, environment);
        if (provider != null) {
            builder.put(ToolContextKeys.EXECUTION_ENVIRONMENT_PROVIDER, provider);
        }
    }

    /**
     * Asks the host resolver for the run's execution attributes, once. Never throws: a resolver that throws, returns
     * null, or returns a map {@link Map#copyOf} refuses (a null key or value) yields no attributes and a failure that
     * makes the run's environment unavailable, rather than aborting the run.
     */
    private RunAttributes resolveExecutionAttributes(ScheduledTask task, ExecutionId executionId) {
        final RoutineExecutionAttributes resolver = executionAttributes;
        try {
            final Map<String, Object> resolved = resolver.resolve(task, executionId);
            if (resolved == null) {
                throw new IllegalStateException(resolver.getClass().getName() + " returned no execution attributes");
            }
            return new RunAttributes(Map.copyOf(resolved), null);
        } catch (RuntimeException e) {
            log.warn("Execution attributes for task '{}' could not be resolved; the run's environment is unavailable:"
                    + " {}", task.getId(), e.getMessage(), e);
            return new RunAttributes(Map.of(), e);
        }
    }

    /**
     * One run's execution attributes, or why there are none. A failure is kept rather than logged and dropped,
     * because it decides the run's environment.
     */
    private static final class RunAttributes {
        private final Map<String, Object> values;
        private final RuntimeException failure;

        private RunAttributes(Map<String, Object> values, RuntimeException failure) {
            this.values = values;
            this.failure = failure;
        }
    }

    /**
     * Builds the run's usage-quota guard, once, the way a turn's executor builds a turn's: the bound runtime, no
     * session (a routine has none, so no {@code SESSION} scope), the task's owner as principal, and the run's
     * execution attributes, from which a resolver may read a tenant.
     *
     * <p>
     * Fail-safe, as a turn's is (usage-quota › 장부 장애): an application resolver or policy that throws leaves the run
     * unmetered, loudly, rather than stopping it. Only the ledger's failures are subject to {@code failClosed}.
     */
    private RunQuota createQuotaGuard(ScheduledTask task, RunAttributes attributes) {
        // Read once, so one run uses one factory. No ledger, no work: nothing is resolved and nothing is published.
        final QuotaGuardFactory factory = quotaGuardFactory;
        if (!factory.isEnabled()) {
            return RunQuota.UNCONFIGURED;
        }
        try {
            return new RunQuota(factory.create(QuotaResolutionContext.builder().agentRuntimeId(task.getBoundRuntimeId())
                    .sessionId(null).principal(task.getOwner()).attributes(attributes.values).build()), true);
        } catch (RuntimeException e) {
            log.warn("Quota guard setup failed for task '{}'; this run is not metered: {}", task.getId(), e.toString());
            return new RunQuota(QuotaGuard.disabled(), true);
        }
    }

    /** One run's usage-quota guard, and whether it goes on the step context (only when a factory is wired). */
    private static final class RunQuota {
        private static final RunQuota UNCONFIGURED = new RunQuota(QuotaGuard.disabled(), false);

        private final QuotaGuard guard;
        private final boolean published;

        private RunQuota(QuotaGuard guard, boolean published) {
            this.guard = guard;
            this.published = published;
        }
    }

    /**
     * Runs one step, retries included.
     *
     * <p>
     * No attempt is refused for quota: the LLM calls a step can reach check the run's guard themselves. Only a retry
     * is, when the failed attempt reports a {@code QUOTA_EXCEEDED} stop and the guard still reports a violation &mdash;
     * the retry would stop the same way, so the step fails at once, before its backoff, with
     * {@code "Execution stopped by quota: ..."} and the attempt's own error. A cancelled run is not asked, so
     * cancellation keeps winning.
     *
     * @return the step's result, or empty if the run was cancelled before a single attempt was made — the caller
     *         records nothing for a step that never started
     */
    private Optional<StepResult> executeStep(ScheduledTask task, RoutineStep step, int stepIndex, ToolContext context,
            RunOutputs outputs, StepRun run) {
        final InterruptCoordinator coordinator = run.coordinator;
        final CancellationSignal signal = coordinator.getSignal();
        final Instant startedAt = clock.instant();
        int attemptCount = 0;
        String lastError = null;
        boolean lastTimedOut = false;

        while (attemptCount <= step.getMaxRetries()) {
            // Retrying a cancelled run spends its whole backoff budget on work nobody is waiting for. The first pass
            // through this gate is normally a formality — the run's own boundary gate already checked — but not
            // always: an interrupt can arrive between the two, and every retry after the first reaches it for real.
            if (signal.isCancelled()) {
                break;
            }
            attemptCount++;
            // Each attempt is its own TOOL span: a retry runs the tool again and may start a different subagent.
            final StepAttemptTrace attemptTrace = new StepAttemptTrace(run.trace, stepIndex, attemptCount);
            // Why this attempt must be the last, or null while a retry is still allowed. Set only once the tool was
            // found: an attempt that failed before that ran nothing, so repeating it cannot repeat a write.
            String noRetry = null;
            lastTimedOut = false;

            try {
                log.debug("Executing step {} (tool: '{}') (attempt {}/{}) for task '{}'", stepIndex, step.getTool(),
                        attemptCount, step.getMaxRetries() + 1, task.getId());

                final Tool tool = resolveTool(task.getBoundRuntimeId(), step);
                noRetry = retryRefusal(tool, step.getTool());
                final ToolInput input = prepareInput(tool, step, outputs);
                final ToolResult toolResult = executeWithTimeout(tool, step, input, context, coordinator, attemptTrace);
                attemptTrace.recordResult(toolResult, signal);

                final Optional<String> haltReason = toolResult.getHaltReason();
                if (haltReason.isPresent()) {
                    final Instant completedAt = clock.instant();
                    return Optional.of(StepResult.halted(stepIndex, step, haltReason.get(), toolResult.getContent(),
                            attemptCount, startedAt, completedAt));
                }
                if (toolResult.isSuccess()) {
                    final Instant completedAt = clock.instant();
                    return Optional.of(StepResult.success(stepIndex, step, toolResult.getContent(), attemptCount,
                            startedAt, completedAt));
                }
                lastError = toolResult.getContent();
                if (noRetry == null && !toolResult.isRetryable()) {
                    noRetry = "the tool marked the failure as not retryable";
                }
                log.warn("Step {} attempt {} failed for task '{}': {}", stepIndex, attemptCount, task.getId(),
                        lastError);
            } catch (StepRefusedException e) {
                // Refused before the tool was called, for a reason the same input gives every time: a reference with
                // nothing to stand for, unreadable tool_params, a call that would detach. A retry would be refused the
                // same way, so this attempt is the last whatever the step's retry count says.
                lastError = e.getMessage();
                noRetry = "the step's input was refused before its tool was called";
                attemptTrace.recordError(lastError);
                log.warn("Step {} of task '{}' refused before its tool was called: {}", stepIndex, task.getId(),
                        lastError);
            } catch (TimeoutException e) {
                lastError = "Step timed out after " + step.getTimeout() + " (outcome unknown: the tool may have"
                        + " finished its work after the executor stopped waiting)";
                lastTimedOut = true;
                attemptTrace.recordError(lastError);
                log.warn("Step {} attempt {} timed out for task '{}'", stepIndex, attemptCount, task.getId());
            } catch (Exception e) {
                lastError = e.getMessage();
                attemptTrace.recordFailure(e, context);
                log.warn("Step {} attempt {} threw exception for task '{}': {}", stepIndex, attemptCount, task.getId(),
                        e.getMessage(), e);
            } finally {
                attemptTrace.close();
            }

            if (noRetry != null && attemptCount <= step.getMaxRetries()) {
                log.warn("Step {} of task '{}' is not retried ({} of {} retries unused): {}", stepIndex, task.getId(),
                        step.getMaxRetries() - attemptCount + 1, step.getMaxRetries(), noRetry);
                break;
            }

            if (attemptCount <= step.getMaxRetries()) {
                // Ask before the backoff, not after: an attempt the quota stopped would otherwise hold the run for
                // the whole retry delay, only for the retry to be stopped the same way.
                final Optional<String> retryRefusal = signal.isCancelled()
                        ? Optional.empty()
                        : quotaStopsRetry(run.quotaGuard, task, stepIndex, lastError);
                if (retryRefusal.isPresent()) {
                    lastError = retryRefusal.get();
                    break;
                }
                if (!awaitRetryDelay(step.getRetryDelay(), coordinator)) {
                    break;
                }
            }
        }

        if (attemptCount == 0) {
            // Only reachable through the gate at the top of the loop on its first pass: the step was never begun.
            return Optional.empty();
        }

        final Instant completedAt = clock.instant();
        return Optional.of(StepResult.builder().stepIndex(stepIndex).step(step).success(false).errorMessage(lastError)
                .attemptCount(attemptCount).outcomeUnknown(lastTimedOut).startedAt(startedAt).completedAt(completedAt)
                .build());
    }

    /**
     * Resolves a step's tool from the bound runtime, at execution time, so a runtime registered after the task was
     * scheduled is found.
     */
    private Tool resolveTool(AgentRuntimeId boundRuntimeId, RoutineStep step) {
        final AgentRuntime agentRuntime = agentRuntimeRegistry.get(boundRuntimeId)
                .orElseThrow(() -> new IllegalStateException("No agent runtime registered for binding: "
                        + boundRuntimeId + ". Ensure the context is registered before task execution."));
        return agentRuntime.findToolByName(step.getTool())
                .orElseThrow(() -> new IllegalArgumentException("Tool not found: " + step.getTool()));
    }

    /**
     * Decides from a tool's declarations whether a failed attempt of it may be repeated.
     *
     * <p>
     * Read-only tools and tools declaring {@link IdempotencyBehavior#IDEMPOTENT} may be; every other tool — including
     * every tool that declares nothing, since {@code MUTATING} and {@code NON_IDEMPOTENT} are the defaults — may not.
     * The idempotency axis is read only for a {@code MUTATING} tool, as the axes' consumer rule says. The axes are
     * read from the tool's {@link Tool#describe descriptor} in {@link ToolOfferContext#none()} — a routine offers
     * nothing to a model, so a tool whose grade depends on an offer answers with its most conservative one.
     *
     * @return why the tool must not be retried, or {@code null} if it may be
     */
    static String retryRefusal(Tool tool, String toolName) {
        final ToolDescriptor descriptor = tool.describe(ToolOfferContext.none());
        if (descriptor.getSideEffectLevel() == SideEffectLevel.READ_ONLY
                || descriptor.getIdempotencyBehavior() == IdempotencyBehavior.IDEMPOTENT) {
            return null;
        }
        return "tool '" + toolName + "' writes and does not declare IdempotencyBehavior.IDEMPOTENT, so a"
                + " repeated attempt could repeat its write";
    }

    /**
     * Says so, at WARN, when a run is about to be filed as a success while its owner's usage quota is reached.
     *
     * <p>
     * {@code Task} and {@code Workflow} report a quota-stopped fork as a successful result, so a routine of such steps
     * can be recorded as having worked while its LLM work never ran, and no {@code TaskFailedEvent} fires. This line
     * is what an operator can alert on until the result carries the stop structurally (backlog UQ-4). It refuses
     * nothing, costs one ledger read per successful metered run, and also fires when the last step's fork overshot the
     * limit &mdash; the next run's forks will stop either way. The guard cannot tell whether the run's steps started
     * any LLM work, so a routine of token-free steps logs it too, and the message says "may". A ledger that cannot be
     * read is skipped quietly: the run is over, and the forks already reported their own ledger failures.
     */
    private static void warnIfCompletedOverQuota(ScheduledTask task, QuotaGuard guard) {
        if (!guard.isEnabled()) {
            return;
        }
        final Optional<QuotaViolation> violation;
        try {
            violation = guard.check();
        } catch (QuotaLedgerUnavailableException e) {
            log.debug("Usage ledger unavailable at the end of task '{}': {}", task.getId(), e.toString());
            return;
        }
        violation.ifPresent(v -> log.warn("Routine run for task '{}' completed while its owner's usage quota is"
                + " reached ({}): LLM work its steps started after the limit (a Task, Workflow or skill fork) was"
                + " stopped, so the run may have done less than its success suggests", task.getId(), v.describe()));
    }

    /**
     * Decides whether a failed attempt is retried, as far as the usage quota goes.
     *
     * <p>
     * Only an attempt whose own error carries a quota stop ({@link #QUOTA_STOP_PREFIX}) &mdash; a fork or skill the
     * guard stopped &mdash; is a candidate, so a step that spends no usage keeps every retry it was configured with
     * even while its owner is over quota. The guard then confirms the violation still stands. The message is worded as
     * a turn's quota stop ({@code OrcaAgentExecutor#handleQuotaStop}), so logs and alerts match one string, and keeps
     * the attempt's error. A fail-closed ledger that fails here gives no answer, so the retry goes ahead and meets the
     * ledger itself.
     *
     * @param lastError
     *            the failed attempt's error
     * @return the step's error message if the retry is not to start, empty otherwise (always empty on a disabled
     *         guard)
     */
    private static Optional<String> quotaStopsRetry(QuotaGuard guard, ScheduledTask task, int stepIndex,
            String lastError) {
        if (lastError == null || !lastError.contains(QUOTA_STOP_PREFIX)) {
            return Optional.empty();
        }
        final Optional<QuotaViolation> violation;
        try {
            violation = guard.check();
        } catch (QuotaLedgerUnavailableException e) {
            log.warn("Usage ledger unavailable for task '{}' at step {}; retrying as configured: {}", task.getId(),
                    stepIndex, e.toString());
            return Optional.empty();
        }
        if (violation.isEmpty()) {
            return Optional.empty();
        }
        log.warn("Usage quota reached for task '{}' at step {}; not retrying: {}", task.getId(), stepIndex,
                violation.get().describe());
        return Optional
                .of("Execution stopped by quota: " + violation.get().describe() + " (last attempt: " + lastError + ")");
    }

    /**
     * Waits out a step's retry backoff, returning early if the run is cancelled meanwhile.
     *
     * <p>
     * A plain {@code Thread.sleep} would hold a cancelled run for the rest of the delay. With retry delays configured
     * in minutes that is the difference between a run that stops and one that stops eventually — and it is the
     * cheapest place in the routine to get that wrong, because nothing is executing to notice the signal.
     *
     * <p>
     * The latch is counted down by the signal's own listener, and registering on an already-tripped signal fires the
     * listener synchronously, so an interrupt that arrived before this call needs no separate branch.
     *
     * @return {@code true} if the delay elapsed and the step may be retried, {@code false} if the run was cancelled
     */
    private static boolean awaitRetryDelay(Duration retryDelay, InterruptCoordinator coordinator) {
        final CountDownLatch cancelled = new CountDownLatch(1);
        final CancellationSignal.Registration registration = coordinator.getSignal().onCancel(cancelled::countDown);
        try {
            return !cancelled.await(Math.max(0L, retryDelay.toMillis()), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            // Somebody interrupted the thread driving this routine without going through the coordinator. The catch
            // has already consumed the flag, so promote it into the run's signal rather than re-arming it: the run
            // then unwinds reporting CANCELLED, which carries the fact the flag no longer can, and no live interrupt
            // rides along into the next step's blocking calls (interrupt design › 승격).
            coordinator.requestInterrupt(InterruptReason.PARENT_CANCELLED);
            return false;
        } finally {
            registration.remove();
        }
    }

    /**
     * Runs one step's tool on the timeout pool, honouring the tool's declared {@link InterruptBehavior}.
     *
     * <p>
     * Only tools that declare themselves terminable get a {@link TerminatorRegistrar}, which is the framework's
     * cooperative-first rule applied here: a tool that has not said it can be stopped mid-call is left to finish, and
     * the run's step-boundary gate is what stops the routine. For a {@link InterruptBehavior#THREAD_INTERRUPT} step the
     * terminator cancels the step's future — the tool runs on a pool worker rather than on this thread, so cancelling
     * the future is what "interrupt the tool thread" means here. {@link InterruptBehavior#EXTERNALLY_TERMINATED} steps
     * register their own handle through the registrar on their {@link ToolContext}.
     *
     * <p>
     * The attempt's TOOL span opens once the tool is found and its input is resolved, right before the tool is handed
     * to the pool: an attempt that fails before that never ran a tool, so it leaves no TOOL span, and its error reaches
     * the ROUTINE span through the run's result.
     */
    private ToolResult executeWithTimeout(Tool tool, RoutineStep step, ToolInput input, ToolContext context,
            InterruptCoordinator coordinator, StepAttemptTrace attemptTrace) throws TimeoutException {
        final InterruptBehavior behavior = tool.getInterruptBehavior();
        final boolean needsRegistrar = behavior == InterruptBehavior.THREAD_INTERRUPT
                || behavior == InterruptBehavior.EXTERNALLY_TERMINATED;
        final TerminatorRegistrar registrar = needsRegistrar ? coordinator.newTerminatorRegistrar() : null;

        try {
            final ToolContext tracedContext = attemptTrace.open(step, input, context);
            final ToolContext stepContext = registrar == null
                    ? tracedContext
                    : ToolContext.builder().putAll(tracedContext.getContext())
                            .put(InterruptToolKeys.TERMINATOR_REGISTRAR, registrar).build();

            final Future<ToolResult> future = timeoutExecutor.submit(() -> tool.execute(input, stepContext));

            if (registrar != null && behavior == InterruptBehavior.THREAD_INTERRUPT) {
                // Registering after submit is safe by the registrar's contract: on an already-tripped coordinator the
                // terminator fires on this thread immediately, which cancels a future that has only just been queued.
                registrar.register(() -> future.cancel(true));
            }

            try {
                return future.get(step.getTimeout().toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                future.cancel(true);
                throw new TimeoutException("Tool execution timed out");
            } catch (CancellationException e) {
                // A terminator cancelled this step's future. Report it as a tool error rather than letting an
                // unchecked exception escape with no message: what the run reports is decided one level up, by the
                // gate that reads the signal, and it needs a step result to file either way.
                return ToolResult.error("Step interrupted: the routine run was cancelled");
            } catch (InterruptedException e) {
                // The catch consumed the flag; promote rather than re-arm, for the reason spelled out on
                // awaitRetryDelay. Cancel the future too — nothing is waiting on its result any more.
                future.cancel(true);
                coordinator.requestInterrupt(InterruptReason.PARENT_CANCELLED);
                return ToolResult.error("Step interrupted: the thread driving this routine was interrupted");
            } catch (ExecutionException e) {
                final Throwable cause = e.getCause();
                if (cause instanceof RuntimeException) {
                    throw (RuntimeException) cause;
                }
                throw new RuntimeException("Tool execution failed", cause);
            }
        } finally {
            if (registrar != null) {
                registrar.close();
            }
        }
    }

    /**
     * Builds a step's input from its {@code tool_params} and the run's earlier outputs, and refuses it if the call
     * would detach.
     *
     * <p>
     * The detach check reads the input after substitution: that is the input the tool would actually receive, and a
     * value written as a reference is only known now. A declaration that throws is read as "detaches" &mdash; the input
     * is one the tool could not have read either, and refusing is the side that cannot record unfinished work as done.
     *
     * <p>
     * The {@code _steps} key still carries the outputs of the earlier successful steps that produced one, keyed by
     * index, as it always has. It is neither widened nor relied on here (routine-step-composition design §3.4).
     *
     * @throws StepRefusedException
     *             if the input cannot be built or the call would detach
     */
    private ToolInput prepareInput(Tool tool, RoutineStep step, RunOutputs outputs) throws StepRefusedException {
        final Map<String, Object> toolParams;
        try {
            toolParams = RoutineReferences.parseToolParams(step, objectMapper);
            RoutineReferences.resolveAll(toolParams, outputs, objectMapper);
        } catch (RoutineReferences.ReferenceException e) {
            throw new StepRefusedException(e.getMessage());
        }
        if (!outputs.legacyView.isEmpty()) {
            toolParams.put("_steps", Map.copyOf(outputs.legacyView));
        }
        final ToolInput input = ToolInput.of(toolParams);

        boolean detaches;
        try {
            detaches = tool.detachesWork(input);
        } catch (RuntimeException e) {
            log.warn("Tool '{}' could not say whether a call detaches; refusing the step: {}", step.getTool(),
                    e.toString());
            detaches = true;
        }
        if (detaches) {
            throw new StepRefusedException("Tool '" + step.getTool() + "' was called in a mode that returns before its"
                    + " work is done (a background run). A routine step must finish its work: call it in the"
                    + " foreground, with a timeout_ms long enough for it");
        }
        return input;
    }

    /**
     * Why a step was refused before its tool was called. The message is the step's error.
     */
    private static final class StepRefusedException extends Exception {

        private static final long serialVersionUID = 1L;

        private StepRefusedException(String message) {
            super(message);
        }
    }

    /**
     * What one run's steps have produced so far, and the lookup its references resolve against.
     *
     * <p>
     * A reference resolves only to a step that ran before the current one and succeeded; one that failed under
     * {@code continue_on_failure} has no output, and a step that references it fails in turn. A step that succeeded
     * without output stands for the empty string.
     */
    private static final class RunOutputs implements RoutineReferences.Outputs {

        private final Map<String, Integer> idIndex;
        private final Map<Integer, String> outputs = new HashMap<>();
        private final Set<Integer> failedSteps = new HashSet<>();
        /** The {@code _steps} view: index to output, for successful steps that produced one. */
        private final Map<String, String> legacyView = new HashMap<>();
        /** The index of the step being prepared. */
        private int current;

        private RunOutputs(List<RoutineStep> routine) {
            idIndex = RoutineReferences.idIndex(routine);
        }

        private void succeeded(int index, Optional<String> stdout) {
            outputs.put(index, stdout.orElse(""));
            stdout.ifPresent(value -> legacyView.put(String.valueOf(index), value));
        }

        private void failed(int index) {
            failedSteps.add(index);
        }

        @Override
        public String output(RoutineReferences.Reference reference) throws RoutineReferences.ReferenceException {
            final int index = RoutineReferences.targetIndex(reference, idIndex);
            if (index >= current) {
                throw new RoutineReferences.ReferenceException(
                        reference.raw() + " refers to step " + index + ", which does not run before this step");
            }
            if (failedSteps.contains(index)) {
                throw new RoutineReferences.ReferenceException(
                        reference.raw() + " has no value: step " + index + " failed");
            }
            final String output = outputs.get(index);
            if (output == null) {
                throw new RoutineReferences.ReferenceException(
                        reference.raw() + " has no value: step " + index + " did not complete");
            }
            return output;
        }
    }

    /**
     * Shuts down the executor.
     *
     * <p>
     * In-flight runs are signalled before the pool is asked to drain. Without that, the grace period below is spent
     * waiting for steps that have never been told to stop, and the shutdown reliably runs out the clock and falls
     * through to {@code shutdownNow()}; with it, cooperative and terminable steps unwind and the pool usually drains
     * at once.
     */
    public void shutdown() {
        interruptAll(InterruptReason.SYSTEM_SHUTDOWN);

        timeoutExecutor.shutdown();
        try {
            if (!timeoutExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                timeoutExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            timeoutExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /** An early cancel waiting for its occurrence's run: the reason to apply, and when it stops counting. */
    private static final class Tombstone {
        private final InterruptReason reason;
        private final Instant expiresAt;

        Tombstone(InterruptReason reason, Instant expiresAt) {
            this.reason = reason;
            this.expiresAt = expiresAt;
        }
    }

    /**
     * One run in the in-flight registry: its coordinator, and the occurrence it serves ({@code null} for a run started
     * without a slot). Identity equality on purpose — two runs of the same occurrence, which an
     * {@link ScheduledExecutionGuard#ALLOW_ALL} guard lets through, are two entries.
     */
    private static final class InFlightRun {
        private final InterruptCoordinator coordinator;
        private final String occurrenceKey;

        InFlightRun(InterruptCoordinator coordinator, String occurrenceKey) {
            this.coordinator = coordinator;
            this.occurrenceKey = occurrenceKey;
        }
    }

    /**
     * What every step of one run shares beyond its context: the run's coordinator, its trace and its quota guard.
     */
    private static final class StepRun {
        private final InterruptCoordinator coordinator;
        private final RoutineTrace trace;
        private final QuotaGuard quotaGuard;

        private StepRun(InterruptCoordinator coordinator, RoutineTrace trace, QuotaGuard quotaGuard) {
            this.coordinator = coordinator;
            this.trace = trace;
            this.quotaGuard = quotaGuard;
        }
    }

    /**
     * The ROUTINE root span of one run, and the call metadata its steps nest under.
     *
     * <p>
     * The metadata starts from the group key ({@code routine:<taskId>}) before it is rotated under the root: a child
     * span reads its group key from {@link LlmCallMetadata#getTraceId()}, not from the reserved tags, so without it
     * only the root would be filed under the task and every descendant under an empty key.
     */
    private static final class RoutineTrace {
        /** The no-op tracer's trace: nothing is opened and nothing is allocated per fire. */
        private static final RoutineTrace OFF = new RoutineTrace(Tracer.noop(), TracePayloadPolicy.summaryOnly(), null,
                null);

        private final Tracer tracer;
        private final TracePayloadPolicy policy;
        /** The root span, or {@code null} when tracing is off. */
        private final Tracer.Span root;
        /** The metadata steps nest under, or {@code null} when there is no real root to nest under. */
        private final LlmCallMetadata metadata;

        private RoutineTrace(Tracer tracer, TracePayloadPolicy policy, Tracer.Span root, LlmCallMetadata metadata) {
            this.tracer = tracer;
            this.policy = policy;
            this.root = root;
            this.metadata = metadata;
        }

        static RoutineTrace open(Tracer tracer, TracePayloadPolicy policy, ScheduledTask task,
                ExecutionId executionId) {
            if (tracer == Tracer.noop()) {
                return OFF;
            }
            final String groupKey = "routine:" + task.getId().value();
            final Map<String, Object> inputs = new LinkedHashMap<>();
            inputs.put("taskId", task.getId().value());
            inputs.put("totalSteps", task.getRoutine().size());
            final Tracer.Span root = Spans.startRootSafely(tracer, groupKey, SpanType.ROUTINE, groupKey, inputs);
            root.setAttribute("taskId", task.getId().value());
            root.setAttribute("agentRuntimeId", task.getBoundRuntimeId().value());
            root.setAttribute("executionId", executionId.value());
            root.setAttribute("principal", task.getOwner().getType() + ":" + task.getOwner().getId());
            final LlmCallMetadata base = LlmCallMetadata.builder().traceId(groupKey).build();
            final LlmCallMetadata rotated = Spans.enrichSafely(root, base);
            // An unchanged instance means a no-op root (the tracer failed): publish no key, as with tracing off.
            return new RoutineTrace(tracer, policy, root, rotated == base ? null : rotated);
        }

        Optional<LlmCallMetadata> metadata() {
            return Optional.ofNullable(metadata);
        }

        /**
         * Closes the root with the run's outcome: OK for a run that finished, INTERRUPTED for one that was stopped,
         * ERROR for one that failed — or that threw before producing a result at all.
         */
        void close(RoutineResult result) {
            if (root == null) {
                return;
            }
            if (result == null) {
                root.error("Routine run did not complete");
            } else {
                final Map<String, Object> outputs = new LinkedHashMap<>();
                outputs.put("success", result.isSuccess());
                outputs.put("completedSteps", result.getCompletedStepCount());
                outputs.put("totalSteps", result.getTotalStepCount());
                root.setOutputs(outputs);
                if (result.isHalted()) {
                    root.setAttribute("haltReason", result.getHaltReason().orElse(""));
                } else if (result.isCancelled()) {
                    root.interrupted();
                } else if (!result.isSuccess()) {
                    root.error(result.getErrorMessage().orElse("Routine run failed"));
                }
            }
            root.close();
        }
    }

    /**
     * The TOOL span of one step attempt. Opened by {@link #executeWithTimeout} once the tool is about to run, and
     * recorded and closed by {@link #executeStep}, which sees how the attempt ended.
     */
    private static final class StepAttemptTrace {
        private final RoutineTrace trace;
        private final int stepIndex;
        private final int attempt;
        /** The attempt's span, or {@code null} until opened (and when there is no parent to nest under). */
        private Tracer.Span span;

        private StepAttemptTrace(RoutineTrace trace, int stepIndex, int attempt) {
            this.trace = trace;
            this.stepIndex = stepIndex;
            this.attempt = attempt;
        }

        /**
         * Opens the span under the run's root and returns {@code context} rotated to it, or {@code context} itself
         * when the run has no root to nest under.
         *
         * <p>
         * The resolved input is not like an executor's {@code toolUse.getInput()}: its {@code $step.N.result}
         * substitutions and its {@code _steps} map carry earlier steps' output, which {@link #recordResult} keeps out
         * of those steps' own spans unless the policy captures content. So the same gate applies here — the step's
         * authored parameters (templates unresolved) are always recorded, the resolved input only with content.
         */
        ToolContext open(RoutineStep step, ToolInput input, ToolContext context) {
            if (trace.metadata == null) {
                return context;
            }
            span = Spans.startChildOfLazily(trace.tracer, trace.metadata, SpanType.TOOL, step.getTool(), () -> {
                final Map<String, Object> inputs = new LinkedHashMap<>();
                inputs.put("stepIndex", stepIndex);
                inputs.put("attempt", attempt);
                inputs.put("toolParams", step.getToolParams());
                if (trace.policy.capturesContent()) {
                    inputs.put("input", input.toMap());
                }
                return inputs;
            }).orElse(null);
            if (span == null) {
                return context;
            }
            // Not an InvokerType: those name the agent hierarchy, and a routine is not part of it.
            span.setAttribute("invoker", "ROUTINE");
            span.setAttribute("stepIndex", String.valueOf(stepIndex));
            span.setAttribute("attempt", String.valueOf(attempt));
            return ToolCallTracing.contextUnder(span, context);
        }

        /**
         * Records how the attempt ended. An error result returned once the run's signal tripped is the tool reporting
         * the stop — a terminated {@code THREAD_INTERRUPT} future, or a cooperative tool that gave up — so it ends the
         * span INTERRUPTED, as a thrown failure does, rather than ERROR under an INTERRUPTED root.
         */
        void recordResult(ToolResult result, CancellationSignal signal) {
            if (span == null) {
                return;
            }
            final String content = result.getContent();
            final Map<String, Object> outputs = new LinkedHashMap<>();
            outputs.put("isError", !result.isSuccess());
            outputs.put("contentChars", content == null ? 0 : content.length());
            if (trace.policy.capturesContent() && content != null) {
                outputs.put("content", trace.policy.truncate(content));
            }
            span.setOutputs(outputs);
            if (!result.isSuccess()) {
                if (signal.isCancelled()) {
                    span.interrupted();
                } else {
                    span.error(content);
                }
            }
        }

        void recordError(String message) {
            if (span != null) {
                span.error(message);
            }
        }

        void recordFailure(Exception failure, ToolContext context) {
            if (span != null) {
                ToolCallTracing.recordFailure(span, failure, context);
            }
        }

        void close() {
            if (span != null) {
                span.close();
            }
        }
    }
}
