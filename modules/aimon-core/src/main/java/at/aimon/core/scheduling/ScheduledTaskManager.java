/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.AgentRuntimeRegistry;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.tool.Tool;
import at.aimon.core.base.Principal;
import at.aimon.core.scheduling.cron.UnixCronExpression;
import at.aimon.core.scheduling.event.ScheduledTaskEventPublisher;
import at.aimon.core.scheduling.event.TaskCancelledEvent;
import at.aimon.core.scheduling.event.TaskDisabledEvent;
import at.aimon.core.scheduling.event.TaskRegisteredEvent;
import at.aimon.core.scheduling.exception.InvalidCronExpressionException;
import at.aimon.core.scheduling.exception.QuotaExceededException;
import at.aimon.core.scheduling.exception.TaskNotFoundException;
import at.aimon.core.scheduling.exception.UnauthorizedTaskAccessException;
import at.aimon.core.scheduling.exception.UnresolvableBoundRuntimeException;
import at.aimon.core.scheduling.quota.TaskQuotaManager;
import at.aimon.core.scheduling.repository.ScheduledTaskExecutionHistoryRepository;
import at.aimon.core.scheduling.repository.ScheduledTaskRepository;
import at.aimon.core.scheduling.scheduler.ScheduledFire;
import at.aimon.core.scheduling.scheduler.ScheduledTaskExecutor;
import at.aimon.core.scheduling.scheduler.TaskScheduler;

/**
 * Service for managing scheduled tasks.
 *
 * <p>
 * Provides operations for registering, listing, and cancelling scheduled tasks with quota enforcement and authorization
 * checks.
 * </p>
 */
public class ScheduledTaskManager {

    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskManager.class);

    private final ScheduledTaskRepository taskRepository;
    private final ScheduledTaskExecutionHistoryRepository historyRepository;
    private final RoutineExecutor routineExecutor;
    private final TaskScheduler taskScheduler;
    private final ScheduledTaskEventPublisher eventPublisher;
    private final TaskQuotaManager quotaManager;
    private final ScheduledExecutionGuard executionGuard;
    private final ScheduledTaskInterruptBus interruptBus;
    /** Resolves bound runtimes for the two checks below; {@code null} turns both off. */
    private final AgentRuntimeRegistry agentRuntimeRegistry;
    private final boolean validateBoundRuntime;
    private final UnresolvableRuntimePolicy unresolvableRuntimePolicy;
    private final ScheduledTaskPolicy taskPolicy;
    /** Whether other nodes run fires of the same tasks, so one this node cannot run should be left to them. */
    private final boolean multiNode;

    /**
     * Serialises this node's changes to its own triggers: {@link #register}, {@link #cancel}, {@link #setEnabled} and
     * the {@link #reconcile()} pass. Each pairs a repository write with a trigger change, and a reconcile pass landing
     * between the two halves of one of them reads the repository's half and acts on it — scheduling a task that
     * {@code register} is about to schedule (Quartz then refuses the second, and the loser is whichever thread got
     * there last), or re-scheduling one {@code cancel} has unscheduled but not yet deleted. Node-local because the
     * triggers are: what other nodes do to theirs is reconciled, not locked against.
     */
    private final Object triggerLock = new Object();

    /**
     * Guards {@link #acceptingFires} and {@link #admittedFires} together, so that once {@link #pauseFires()} returns no
     * fire can be admitted that {@link #awaitIdle(Duration)} would not see.
     */
    private final Object admissionLock = new Object();

    /** Whether {@link #executeFire} admits fires on this node; guarded by {@link #admissionLock}. */
    private boolean acceptingFires = true;

    /** Fires admitted and not yet finished on this node; guarded by {@link #admissionLock}. */
    private int admittedFires;

    /**
     * ScheduledTaskManager를 생성한다. Uses the default in-memory {@link ScheduledExecutionGuard} (prevents overlapping
     * executions of the same task on this instance).
     */
    public ScheduledTaskManager(ScheduledTaskRepository taskRepository,
            ScheduledTaskExecutionHistoryRepository historyRepository, RoutineExecutor routineExecutor,
            TaskScheduler taskScheduler, ScheduledTaskEventPublisher eventPublisher, TaskQuotaManager quotaManager) {
        this(builder().taskRepository(taskRepository).historyRepository(historyRepository)
                .routineExecutor(routineExecutor).taskScheduler(taskScheduler).eventPublisher(eventPublisher)
                .quotaManager(quotaManager));
    }

    /**
     * ScheduledTaskManager를 생성한다. Accepts a custom {@link ScheduledExecutionGuard} — inject a distributed guard for
     * cluster-wide single-execution semantics in a scale-out deployment. Stop requests reach this node only
     * ({@link ScheduledTaskInterruptBus#LOCAL_ONLY}).
     */
    public ScheduledTaskManager(ScheduledTaskRepository taskRepository,
            ScheduledTaskExecutionHistoryRepository historyRepository, RoutineExecutor routineExecutor,
            TaskScheduler taskScheduler, ScheduledTaskEventPublisher eventPublisher, TaskQuotaManager quotaManager,
            ScheduledExecutionGuard executionGuard) {
        this(builder().taskRepository(taskRepository).historyRepository(historyRepository)
                .routineExecutor(routineExecutor).taskScheduler(taskScheduler).eventPublisher(eventPublisher)
                .quotaManager(quotaManager).executionGuard(executionGuard));
    }

    private ScheduledTaskManager(Builder builder) {
        taskRepository = Objects.requireNonNull(builder.taskRepository, "Task repository cannot be null");
        historyRepository = Objects.requireNonNull(builder.historyRepository, "History repository cannot be null");
        routineExecutor = Objects.requireNonNull(builder.routineExecutor, "Routine executor cannot be null");
        taskScheduler = Objects.requireNonNull(builder.taskScheduler, "Task scheduler cannot be null");
        eventPublisher = Objects.requireNonNull(builder.eventPublisher, "Event publisher cannot be null");
        quotaManager = Objects.requireNonNull(builder.quotaManager, "Quota manager cannot be null");
        executionGuard = Objects.requireNonNull(builder.executionGuard, "Execution guard cannot be null");
        interruptBus = Objects.requireNonNull(builder.interruptBus, "Interrupt bus cannot be null");
        agentRuntimeRegistry = builder.agentRuntimeRegistry;
        validateBoundRuntime = builder.validateBoundRuntime;
        unresolvableRuntimePolicy = Objects.requireNonNull(builder.unresolvableRuntimePolicy,
                "Unresolvable runtime policy cannot be null");
        taskPolicy = Objects.requireNonNull(builder.taskPolicy, "Task policy cannot be null");
        multiNode = builder.multiNode;
        if (multiNode && unresolvableRuntimePolicy == UnresolvableRuntimePolicy.DISABLE) {
            // One node's miss is a fact about that node, and disabling writes it into the repository every node reads.
            throw new IllegalStateException("UnresolvableRuntimePolicy.DISABLE cannot be used on one node of several:"
                    + " a runtime one node has not registered yet would disable the task for all of them");
        }
    }

    /**
     * Returns a builder, which is the only way to reach the collaborators the constructors above do not take.
     *
     * <p>
     * The constructors stop at seven parameters because Checkstyle does, and the eighth — a
     * {@link ScheduledTaskInterruptBus} — is exactly the one a multi-node deployment has to supply. Rather than pick
     * which cluster seam gets to be the last positional argument, both of them live here.
     *
     * @return a new builder with the single-node defaults already in place
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Fluent builder for {@link ScheduledTaskManager}.
     *
     * <p>
     * The four required collaborators have no defaults and are null-checked on {@link #build()}. The two that do have
     * defaults are the seams a cluster replaces — {@link ScheduledExecutionGuard} and {@link ScheduledTaskInterruptBus}
     * — and both default to the single-node answer, so a deployment that never scales out never has to name them.
     */
    public static final class Builder {

        private ScheduledTaskRepository taskRepository;
        private ScheduledTaskExecutionHistoryRepository historyRepository;
        private RoutineExecutor routineExecutor;
        private TaskScheduler taskScheduler;
        private ScheduledTaskEventPublisher eventPublisher;
        private TaskQuotaManager quotaManager;
        private ScheduledExecutionGuard executionGuard = new InMemoryScheduledExecutionGuard();
        private ScheduledTaskInterruptBus interruptBus = ScheduledTaskInterruptBus.LOCAL_ONLY;
        private AgentRuntimeRegistry agentRuntimeRegistry;
        private boolean validateBoundRuntime = true;
        private UnresolvableRuntimePolicy unresolvableRuntimePolicy = UnresolvableRuntimePolicy.KEEP_SCHEDULED;
        private ScheduledTaskPolicy taskPolicy = ScheduledTaskPolicy.PERMIT_ALL;
        private boolean multiNode;

        private Builder() {
        }

        /**
         * Sets the repository holding the task records.
         *
         * @param repository
         *            the task repository
         * @return this builder
         */
        public Builder taskRepository(ScheduledTaskRepository repository) {
            taskRepository = repository;
            return this;
        }

        /**
         * Sets the repository holding execution history.
         *
         * @param repository
         *            the history repository
         * @return this builder
         */
        public Builder historyRepository(ScheduledTaskExecutionHistoryRepository repository) {
            historyRepository = repository;
            return this;
        }

        /**
         * Sets the executor that runs a task's routine.
         *
         * @param executor
         *            the routine executor
         * @return this builder
         */
        public Builder routineExecutor(RoutineExecutor executor) {
            routineExecutor = executor;
            return this;
        }

        /**
         * Sets the scheduler the manager registers and unregisters triggers with.
         *
         * @param scheduler
         *            the task scheduler
         * @return this builder
         */
        public Builder taskScheduler(TaskScheduler scheduler) {
            taskScheduler = scheduler;
            return this;
        }

        /**
         * Sets the publisher lifecycle events are emitted on.
         *
         * @param publisher
         *            the event publisher
         * @return this builder
         */
        public Builder eventPublisher(ScheduledTaskEventPublisher publisher) {
            eventPublisher = publisher;
            return this;
        }

        /**
         * Sets the quota manager enforcing the per-owner ceiling.
         *
         * @param manager
         *            the quota manager
         * @return this builder
         */
        public Builder quotaManager(TaskQuotaManager manager) {
            quotaManager = manager;
            return this;
        }

        /**
         * Sets the guard consulted before each fire. Defaults to {@link InMemoryScheduledExecutionGuard}, which
         * prevents a task from overlapping itself on this node only.
         *
         * @param guard
         *            the execution guard
         * @return this builder
         */
        public Builder executionGuard(ScheduledExecutionGuard guard) {
            executionGuard = guard;
            return this;
        }

        /**
         * Sets the bus stop requests are published to. Defaults to {@link ScheduledTaskInterruptBus#LOCAL_ONLY}, which
         * reaches this node and no other.
         *
         * @param bus
         *            the interrupt bus
         * @return this builder
         */
        public Builder interruptBus(ScheduledTaskInterruptBus bus) {
            interruptBus = bus;
            return this;
        }

        /**
         * Sets the registry bound runtimes are resolved against. Without one the manager cannot tell whether a task's
         * runtime exists, so neither {@link #validateBoundRuntime(boolean)} nor
         * {@link #unresolvableRuntimePolicy(UnresolvableRuntimePolicy)} has any effect. The registry is borrowed: the
         * manager neither owns nor closes it.
         *
         * @param registry
         *            the registry
         * @return this builder
         */
        public Builder agentRuntimeRegistry(AgentRuntimeRegistry registry) {
            agentRuntimeRegistry = registry;
            return this;
        }

        /**
         * Sets whether {@link ScheduledTaskManager#register(ScheduledTask)} refuses a task whose bound runtime is not
         * registered. Defaults to {@code true}; needs {@link #agentRuntimeRegistry(AgentRuntimeRegistry)}.
         *
         * @param validate
         *            whether to check
         * @return this builder
         */
        public Builder validateBoundRuntime(boolean validate) {
            validateBoundRuntime = validate;
            return this;
        }

        /**
         * Sets what a fire does when its task's bound runtime is not registered. Defaults to
         * {@link UnresolvableRuntimePolicy#KEEP_SCHEDULED}; needs {@link #agentRuntimeRegistry(AgentRuntimeRegistry)}.
         *
         * @param policy
         *            the policy
         * @return this builder
         */
        public Builder unresolvableRuntimePolicy(UnresolvableRuntimePolicy policy) {
            unresolvableRuntimePolicy = policy;
            return this;
        }

        /**
         * Sets the host policy the scheduling tools consult. Defaults to {@link ScheduledTaskPolicy#PERMIT_ALL}.
         *
         * @param policy
         *            the policy
         * @return this builder
         */
        public Builder taskPolicy(ScheduledTaskPolicy policy) {
            taskPolicy = policy;
            return this;
        }

        /**
         * Says other nodes run fires of the same tasks. A fire whose bound runtime this node has not registered is
         * then left to them — skipped before the {@link ScheduledExecutionGuard} is asked, so it does not claim the
         * occurrence — rather than run here to fail. {@link UnresolvableRuntimePolicy#DISABLE} is refused in this mode.
         * Defaults to {@code false}.
         *
         * @param multiNode
         *            whether other nodes fire the same tasks
         * @return this builder
         */
        public Builder multiNode(boolean multiNode) {
            this.multiNode = multiNode;
            return this;
        }

        /**
         * Builds the manager.
         *
         * @return a new manager (never null)
         * @throws NullPointerException
         *             if any collaborator without a default was left unset
         */
        public ScheduledTaskManager build() {
            return new ScheduledTaskManager(this);
        }
    }

    /**
     * Registers a new scheduled task.
     *
     * <p>
     * Either the task is stored, quota-charged and (if enabled) scheduled, or none of the three happened — a scheduler
     * that refuses the schedule leaves no trace of the attempt behind.
     *
     * @param task
     *            the task to register
     * @return the registered task
     * @throws QuotaExceededException
     *             if the owner's quota is exceeded
     * @throws InvalidCronExpressionException
     *             if the cron expression is invalid, or if the installed scheduler cannot express it
     * @throws IllegalArgumentException
     *             if the task's timezone is not a zone id {@link ZoneId#of(String)} accepts, or its routine breaks a
     *             rule that can be checked before it fires: unreadable {@code tool_params}, a duplicate or all-digit
     *             step id, a malformed reference or one to a step that does not run earlier, or a call that would
     *             return before its work is done (see {@code RoutineValidator})
     * @throws UnresolvableBoundRuntimeException
     *             if the task's bound runtime is not registered and the check is on (see
     *             {@link Builder#validateBoundRuntime(boolean)})
     */
    public ScheduledTask register(ScheduledTask task) {
        Objects.requireNonNull(task, "Task cannot be null");

        // Validate cron expression
        validateCronExpression(task.getCronExpression());
        zoneOf(task);
        RoutineValidator.validate(task.getRoutine(), toolName -> findTool(task.getBoundRuntimeId(), toolName));

        // A task bound to a runtime nobody can resolve would be stored, scheduled and reported as scheduled, and then
        // fail at every fire with nobody left to tell. This is the last point the caller is still listening.
        if (validateBoundRuntime && agentRuntimeRegistry != null && !isResolvable(task.getBoundRuntimeId())) {
            log.warn("Refused to register task '{}': its bound runtime '{}' is not registered", task.getName(),
                    task.getBoundRuntimeId());
            throw new UnresolvableBoundRuntimeException(task.getBoundRuntimeId());
        }

        // Check quota
        quotaManager.checkQuota(task.getOwner());

        synchronized (triggerLock) {
            saveAndSchedule(task);
        }

        log.info("Registered task '{}' for owner {}", task.getId(), task.getOwner());
        eventPublisher.publish(new TaskRegisteredEvent(task));

        return task;
    }

    /**
     * Finds a tool on the task's bound runtime for the registration-time routine check, empty when there is no
     * registry, no such runtime yet, or no such tool.
     */
    private Optional<Tool> findTool(AgentRuntimeId runtimeId, String toolName) {
        if (agentRuntimeRegistry == null) {
            return Optional.empty();
        }
        return agentRuntimeRegistry.get(runtimeId).flatMap(runtime -> runtime.findToolByName(toolName));
    }

    private void saveAndSchedule(ScheduledTask task) {
        // Save task
        taskRepository.save(task);
        quotaManager.incrementUsage(task.getOwner());

        // Schedule if enabled. A backend may refuse an expression this manager accepted — validation here answers "is
        // this a legal schedule", which is not the same question as "can the installed backend express it" (Quartz, for
        // one, has no shape for a day-of-month and a day-of-week together). Undo the two writes above rather than
        // leaving a stored task that will never fire and a quota unit charged for it.
        if (task.isEnabled()) {
            try {
                scheduleTask(task);
            } catch (RuntimeException e) {
                taskRepository.deleteById(task.getId());
                quotaManager.decrementUsage(task.getOwner());
                throw e;
            }
        }
    }

    /**
     * Returns the host policy the scheduling tools consult before they schedule, list or cancel a task.
     *
     * @return the policy ({@link ScheduledTaskPolicy#PERMIT_ALL} unless one was set)
     */
    public ScheduledTaskPolicy getTaskPolicy() {
        return taskPolicy;
    }

    private boolean isResolvable(AgentRuntimeId runtimeId) {
        return agentRuntimeRegistry.get(runtimeId).isPresent();
    }

    /**
     * Lists all tasks owned by a principal.
     *
     * @param owner
     *            the owning principal
     * @return list of tasks
     */
    public List<ScheduledTask> listByOwner(Principal owner) {
        Objects.requireNonNull(owner, "Owner cannot be null");
        return taskRepository.findByOwner(owner);
    }

    /**
     * Lists all enabled tasks owned by a principal.
     *
     * @param owner
     *            the owning principal
     * @return list of enabled tasks
     */
    public List<ScheduledTask> listEnabledByOwner(Principal owner) {
        Objects.requireNonNull(owner, "Owner cannot be null");
        return taskRepository.findByOwnerAndEnabledTrue(owner);
    }

    /**
     * Lists all tasks.
     *
     * @return list of all tasks
     */
    public List<ScheduledTask> listAll() {
        return taskRepository.findAll();
    }

    /**
     * Gets a task by ID, checking authorization.
     *
     * @param taskId
     *            the task ID
     * @param principal
     *            the principal requesting access
     * @return the task
     * @throws TaskNotFoundException
     *             if the task doesn't exist
     * @throws UnauthorizedTaskAccessException
     *             if the principal doesn't own the task
     */
    public ScheduledTask getById(ScheduledTaskId taskId, Principal principal) {
        Objects.requireNonNull(taskId, "Task ID cannot be null");
        Objects.requireNonNull(principal, "Principal cannot be null");

        final ScheduledTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(taskId.value()));

        if (!task.getOwner().equals(principal)) {
            throw new UnauthorizedTaskAccessException(taskId.value(), principal);
        }

        return task;
    }

    /**
     * Cancels a scheduled task: it stops firing, its record is deleted, and any run of it already in progress is
     * interrupted — here directly, and on every other node through the {@link ScheduledTaskInterruptBus}.
     *
     * <p>
     * That last part is what makes the word honest. Unscheduling only governs future fires, so a routine that was
     * mid-step when its owner cancelled it used to keep going — writing files, calling out to systems — for as long
     * as its remaining steps took, against a task that no longer existed. Stopping the run is therefore not an extra
     * courtesy on top of cancelling; it is part of it.
     *
     * <p>
     * Interrupting is a request, not a join: this returns once the signal is tripped, and a run needs until its
     * current step yields to actually unwind (see
     * {@link RoutineExecutor#interrupt(ScheduledTaskId, at.aimon.core.agent.interrupt.InterruptReason)}). Reaching
     * another node adds a second delay on top of that one, since the request has to travel. So the deletes below can
     * and do land while a run is still winding down somewhere. Nothing here waits for that; the write-back on the far
     * side is what is conditional ({@link ScheduledTaskRepository#updateIfPresent}), so a run finishing after the
     * delete records nothing rather than recreating what was deleted — and that guarantee is node-agnostic, which is
     * what lets this method decline to wait.
     *
     * @param taskId
     *            the task ID
     * @param principal
     *            the principal requesting cancellation
     * @throws TaskNotFoundException
     *             if the task doesn't exist
     * @throws UnauthorizedTaskAccessException
     *             if the principal doesn't own the task
     */
    public void cancel(ScheduledTaskId taskId, Principal principal) {
        final ScheduledTask task = getById(taskId, principal);

        synchronized (triggerLock) {
            unscheduleAndDelete(taskId);
        }

        // Decrement quota
        quotaManager.decrementUsage(task.getOwner());

        log.info("Cancelled task '{}' by {}", taskId, principal);
        eventPublisher.publish(new TaskCancelledEvent(task));
    }

    private void unscheduleAndDelete(ScheduledTaskId taskId) {
        // Unschedule
        taskScheduler.unschedule(taskId);

        // Stop work already under way. Ordered after unschedule so a cron re-fire cannot slip a fresh run in behind
        // the interrupt. It is deliberately NOT ordered so that the interrupted run finishes before the deletes
        // below — that race is unwinnable by ordering, and is closed instead at the other end: the run writes its
        // task back through updateIfPresent, which does nothing once the delete has happened (see executeTask).
        routineExecutor.interrupt(taskId, InterruptReason.TASK_CANCELLED);
        broadcastStop(taskId, InterruptReason.TASK_CANCELLED);

        // Delete from repository
        taskRepository.deleteById(taskId);
        historyRepository.deleteByTaskId(taskId);
    }

    /**
     * Stops a task's in-flight run while leaving its schedule alone — it will fire again at its next cron time.
     *
     * <p>
     * The narrower half of {@link #cancel(ScheduledTaskId, Principal)}, and the project's vocabulary is the reason
     * the two are separate calls rather than a flag: <em>interrupt</em> cuts short what is running, <em>cancel</em>
     * ends the thing outright. A task wedged on one bad run is the case for this one — the run is the problem, the
     * schedule is not.
     *
     * @param taskId
     *            the task whose current run should be stopped
     * @param principal
     *            the principal requesting the interrupt
     * @return {@code true} if a run was signalled <b>on this instance</b>. {@code false} does not mean nothing was
     *         stopped: the request is also broadcast to the other nodes, and a fan-out has no answer to report back,
     *         so a run held elsewhere is stopped without this ever returning true
     * @throws TaskNotFoundException
     *             if the task doesn't exist
     * @throws UnauthorizedTaskAccessException
     *             if the principal doesn't own the task
     */
    public boolean interrupt(ScheduledTaskId taskId, Principal principal) {
        // Authorization first: stopping someone else's work is as much of a decision as deleting it.
        getById(taskId, principal);

        final boolean signalled = routineExecutor.interrupt(taskId, InterruptReason.TASK_CANCELLED);
        broadcastStop(taskId, InterruptReason.TASK_CANCELLED);
        if (signalled) {
            log.info("Interrupted in-flight run of task '{}' by {}", taskId, principal);
        } else {
            log.info("Task '{}' has no run in progress on this instance; interrupt requested by {} was broadcast only",
                    taskId, principal);
        }
        return signalled;
    }

    /**
     * Stops the run of one occurrence of a task — the one started for the fire whose
     * {@link ScheduledFire#getOccurrenceKey() occurrence key} is {@code occurrenceKey} — here and, through the
     * {@link ScheduledTaskInterruptBus}, on every other node. The schedule is left alone.
     *
     * <p>
     * Differs from {@link #interrupt(ScheduledTaskId, Principal)} when the named occurrence is no longer the running
     * one: that form stops whatever of the task runs now, this one does nothing on a mismatch. It is the form for a
     * host cancelling a fire it queued or dispatched, whose cancel may arrive after that occurrence has finished and
     * the next one has started (see {@link RoutineExecutor#interrupt(ScheduledTaskId, String, InterruptReason)}).
     *
     * <p>
     * A bus implementation that predates occurrence keys widens the request to the whole task
     * ({@link ScheduledTaskInterruptBus#publish(ScheduledTaskId, String, InterruptReason)} defaults to the task-wide
     * publish). That widening reaches every node the bus delivers to — and this one too when the bus delivers a
     * request back to its own publisher (the {@link ScheduledTaskInterruptBus#subscribe subscribe} contract allows it;
     * the MongoDB bus filters its own requests out, a custom bus may not). With such a bus the local half is not exact
     * either: the direct local interrupt this method makes is, but the self-delivered task-wide request that follows
     * may stop the next occurrence's run here as well. Only a bus that carries the key keeps the whole request exact.
     *
     * <p>
     * A request that arrives before the occurrence's run has registered — the fire is admitted but still in the
     * execution guard or loading the task — is not lost: every node that finds no run of the occurrence remembers it
     * briefly, and the run starts already interrupted (see
     * {@link RoutineExecutor#interrupt(ScheduledTaskId, String, InterruptReason)}).
     *
     * @param taskId
     *            the task
     * @param occurrenceKey
     *            the occurrence to stop (must not be null or blank)
     * @param principal
     *            the principal requesting the interrupt
     * @return {@code true} if the occurrence's run was signalled <b>on this instance</b>; {@code false} does not mean
     *         nothing was stopped, as for {@link #interrupt(ScheduledTaskId, Principal)}, nor that nothing will be — a
     *         run of the occurrence that has not registered yet starts interrupted
     * @throws IllegalArgumentException
     *             if {@code occurrenceKey} is blank
     * @throws TaskNotFoundException
     *             if the task doesn't exist
     * @throws UnauthorizedTaskAccessException
     *             if the principal doesn't own the task
     */
    public boolean interrupt(ScheduledTaskId taskId, String occurrenceKey, Principal principal) {
        Objects.requireNonNull(occurrenceKey, "Occurrence key cannot be null");
        if (occurrenceKey.isBlank()) {
            throw new IllegalArgumentException("Occurrence key cannot be blank");
        }
        getById(taskId, principal);

        final boolean signalled = routineExecutor.interrupt(taskId, occurrenceKey, InterruptReason.TASK_CANCELLED);
        try {
            interruptBus.publish(taskId, occurrenceKey, InterruptReason.TASK_CANCELLED);
        } catch (RuntimeException e) {
            log.warn("Failed to broadcast the stop request for occurrence '{}' of task '{}'; a run of it on another"
                    + " node is not stopped: {}", occurrenceKey, taskId, e.getMessage(), e);
        }
        if (signalled) {
            log.info("Interrupted in-flight run of occurrence '{}' of task '{}' by {}", occurrenceKey, taskId,
                    principal);
        } else {
            log.info("Occurrence '{}' of task '{}' has no run in progress on this instance; interrupt requested by {}"
                    + " was broadcast only", occurrenceKey, taskId, principal);
        }
        return signalled;
    }

    /**
     * Asks the other nodes to stop their runs of {@code taskId}, and never lets that ask break the caller.
     *
     * <p>
     * The bus is remote I/O in any distributed implementation, so publishing can fail. What has already happened when
     * it does — the local run tripped, the schedule removed, the record about to be deleted — is not undone by a
     * broker being unreachable, and cancelling would be a strange thing to refuse on those grounds. The failure is
     * therefore logged and swallowed: the cost is a run elsewhere that is not stopped — it works through its remaining
     * steps, and only its write-back is suppressed once its task is gone — which is exactly where this feature
     * started. Nothing at a step boundary looks the task up again; the boundary checks the run's own signal only.
     */
    private void broadcastStop(ScheduledTaskId taskId, InterruptReason reason) {
        try {
            interruptBus.publish(taskId, reason);
        } catch (RuntimeException e) {
            log.warn("Failed to broadcast the stop request for task '{}' ({}); runs on other nodes are not stopped and"
                    + " will finish their remaining steps: {}", taskId, reason, e.getMessage(), e);
        }
    }

    /**
     * Gets recent execution history for a task.
     *
     * @param taskId
     *            the task ID
     * @param principal
     *            the principal requesting access
     * @param limit
     *            maximum number of records
     * @return list of execution history records
     * @throws TaskNotFoundException
     *             if the task doesn't exist
     * @throws UnauthorizedTaskAccessException
     *             if the principal doesn't own the task
     */
    public List<ScheduledTaskExecutionHistory> getHistory(ScheduledTaskId taskId, Principal principal, int limit) {
        // Check authorization
        getById(taskId, principal);

        return historyRepository.findByTaskIdOrderByStartedAtDesc(taskId, limit);
    }

    /**
     * Enables or disables a task.
     *
     * @param taskId
     *            the task ID
     * @param principal
     *            the principal requesting the change
     * @param enabled
     *            the new enabled status
     * @return the updated task
     * @throws TaskNotFoundException
     *             if the task doesn't exist
     * @throws UnauthorizedTaskAccessException
     *             if the principal doesn't own the task
     */
    public ScheduledTask setEnabled(ScheduledTaskId taskId, Principal principal, boolean enabled) {
        final ScheduledTask task = getById(taskId, principal);

        if (task.isEnabled() == enabled) {
            return task;
        }

        final ScheduledTask updatedTask = task.withEnabled(enabled);
        synchronized (triggerLock) {
            taskRepository.save(updatedTask);

            if (enabled) {
                scheduleTask(updatedTask);
            } else {
                taskScheduler.unschedule(taskId);
            }
        }

        log.info("Task '{}' {} by {}", taskId, enabled ? "enabled" : "disabled", principal);
        return updatedTask;
    }

    /**
     * Validates a cron expression against the framework's canonical dialect.
     *
     * <p>
     * The dialect is {@link UnixCronExpression} — five fields, Sunday {@code 0} — and this is the same check every
     * backend applies on the way in, so an expression accepted here is one the configured {@link TaskScheduler} can
     * schedule. That was not always true: the check here and the check in the Quartz backend once used different
     * dialects whose accepted sets did not overlap at all, and registration against that backend failed for every
     * expression a caller could write.
     *
     * @param cronExpression
     *            the cron expression to validate
     * @throws InvalidCronExpressionException
     *             if the expression is invalid
     */
    public void validateCronExpression(String cronExpression) {
        Objects.requireNonNull(cronExpression, "Cron expression cannot be null");
        UnixCronExpression.parse(cronExpression);
    }

    /**
     * Puts back what a restart took: schedules every stored, enabled task the scheduler is not already holding.
     *
     * <p>
     * A scheduled task has two halves — the record in the {@link ScheduledTaskRepository} and the trigger in the
     * {@link TaskScheduler} — and they need not have the same lifetime. Over a durable repository and the in-memory
     * scheduler the records come back after a restart and the triggers do not; this is what rebuilds them. Over a
     * scheduler that keeps its own triggers (a Quartz JDBC job store) {@link TaskScheduler#exists} is already true
     * for each and nothing is scheduled, apart from a task whose trigger went missing. Over the default in-memory
     * repository there is nothing stored at start and this does nothing.
     *
     * <p>
     * A task the scheduler refuses is logged and skipped rather than allowed to stop the rest: one expression the
     * installed backend cannot express must not leave every other task unscheduled. A repository that cannot be read
     * at all is different — that throws. A repository that can be read but holds records this build cannot decode
     * leaves those out of its answer (that is the repository's choice, and it logs them); they are not scheduled.
     *
     * <p>
     * Idempotent: a second call finds every trigger in place.
     *
     * <p>
     * <b>The fires missed while the process was down are not made up</b> by the in-memory scheduler, which computes
     * the next fire from now. And a task bound to a runtime that is created lazily is scheduled here before that
     * runtime exists; its fires fail until the runtime is registered.
     *
     * <p>
     * <b>Each node rebuilds its own triggers.</b> With a scheduler that is not shared between nodes
     * ({@link TaskScheduler#isClusterWide()}), every node that calls this over one repository schedules every task,
     * and each fires it. {@link SchedulingEngine#start()} does not call this on such a node — see
     * {@link SchedulingEngineBuilder#multiNode(boolean)}.
     *
     * @return how many tasks were scheduled by this call
     */
    public int rehydrate() {
        return scheduleStored(readStoredEnabled());
    }

    /** The read half of {@link #rehydrate()}, apart so the engine can do it before it starts the scheduler. */
    List<ScheduledTask> readStoredEnabled() {
        return taskRepository.findByEnabledTrue();
    }

    /** The scheduling half of {@link #rehydrate()}; needs a running scheduler. */
    int scheduleStored(List<ScheduledTask> stored) {
        synchronized (triggerLock) {
            return scheduleStoredLocked(stored);
        }
    }

    private int scheduleStoredLocked(List<ScheduledTask> stored) {
        int scheduled = 0;
        for (ScheduledTask task : stored) {
            final ScheduledTaskId taskId = task.getId();
            try {
                if (taskScheduler.exists(taskId)) {
                    continue;
                }
                scheduleTask(task);
                // The list is a snapshot, and a cancel or a disable may have landed since it was read: both
                // unschedule first and write second, so they found nothing to unschedule. Without this look the
                // trigger just created would outlive its task — for good, in a job store that survives restarts,
                // since no later pass visits a task the repository no longer lists.
                if (taskRepository.findById(taskId).filter(ScheduledTask::isEnabled).isEmpty()) {
                    taskScheduler.unschedule(taskId);
                    continue;
                }
                scheduled++;
            } catch (RuntimeException e) {
                log.warn(
                        "Stored task '{}' could not be scheduled and will not fire until it is scheduled by a later"
                                + " reconcile pass, disabled and enabled again, or the engine restarts: {}",
                        taskId, e.getMessage(), e);
            }
        }
        if (scheduled > 0) {
            log.info("Scheduled {} stored task(s) this node was not holding", scheduled);
        }
        return scheduled;
    }

    /**
     * Converges this node's triggers on the repository: schedules each stored, enabled task it is not holding, and —
     * when the scheduler can list what it holds — unschedules each trigger whose task is gone or disabled.
     *
     * <p>
     * This is what keeps several nodes with per-node schedulers in step. {@link #register}, {@link #cancel} and
     * {@link #setEnabled} change the triggers of the node they run on and no other, so without it a task registered on
     * node A fires only on A, and a task cancelled on B keeps a trigger on A that fires — and skips — at every cron
     * time until A restarts. Each node has to run this itself: what it corrects is that node's own scheduler, so
     * electing one node to run it would converge one node.
     *
     * <p>
     * Every node then holds every task's trigger, so a fire happens on every node and only a
     * {@link ScheduledExecutionGuard} that sees all of them keeps it to one run. {@link SchedulingEngine} runs this
     * periodically only in that configuration (see {@link SchedulingEngineBuilder#reconcileInterval}).
     *
     * <p>
     * Idempotent, and it never throws for one task: a task the scheduler refuses, or a trigger it cannot remove, is
     * logged and left for the next pass. A repository or scheduler listing that fails throws.
     *
     * @return how many triggers this call created or removed
     */
    public int reconcile() {
        synchronized (triggerLock) {
            return reconcileLocked();
        }
    }

    private int reconcileLocked() {
        final List<ScheduledTask> desired = readStoredEnabled();
        int changed = scheduleStoredLocked(desired);

        final Optional<Set<ScheduledTaskId>> observed = taskScheduler.scheduledTaskIds();
        if (observed.isEmpty()) {
            return changed;
        }
        final Set<ScheduledTaskId> desiredIds = new HashSet<>();
        desired.forEach(task -> desiredIds.add(task.getId()));
        for (ScheduledTaskId taskId : observed.get()) {
            if (desiredIds.contains(taskId)) {
                continue;
            }
            try {
                // The desired list is a snapshot too: a task registered since it was read is enabled and wanted.
                if (taskRepository.findById(taskId).filter(ScheduledTask::isEnabled).isPresent()) {
                    continue;
                }
                taskScheduler.unschedule(taskId);
                changed++;
                log.info("Removed trigger of task '{}': it is no longer stored or no longer enabled", taskId);
            } catch (RuntimeException e) {
                log.warn("Could not remove the stale trigger of task '{}'; the next pass tries again: {}", taskId,
                        e.getMessage(), e);
            }
        }
        return changed;
    }

    /**
     * Schedules a task's trigger in the task's own time zone. A task without one goes through the two-argument method
     * and is evaluated in the scheduler's zone, as every task used to be — the zone used to be stored, advertised to
     * the model, and then dropped on the way here.
     */
    private void scheduleTask(ScheduledTask task) {
        final Optional<ZoneId> zone = zoneOf(task);
        if (zone.isPresent()) {
            taskScheduler.scheduleRecurrently(task.getId(), task.getCronExpression(), zone.get());
        } else {
            taskScheduler.scheduleRecurrently(task.getId(), task.getCronExpression());
        }
    }

    /**
     * The task's time zone, or empty when it names none.
     *
     * @throws IllegalArgumentException
     *             if it names one {@link ZoneId#of(String)} does not accept
     */
    private static Optional<ZoneId> zoneOf(ScheduledTask task) {
        final String timezone = task.getTimezone();
        if (timezone == null || timezone.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(ZoneId.of(timezone.trim()));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(
                    "Unknown timezone '" + timezone + "': use an IANA zone id such as Asia/Seoul", e);
        }
    }

    /**
     * Executes the task identified by {@code taskId}. This is the attach point for a {@link TaskScheduler}'s
     * {@link at.aimon.core.scheduling.scheduler.ScheduledTaskExecutor}: when a trigger fires, the scheduler calls back
     * here.
     *
     * <p>
     * It is public because an externally supplied scheduler is wired from application code in a different package.
     * Wire such a scheduler with {@link #asExecutor()}, not with {@code taskId -> taskManager.executeTask(taskId)}: a
     * fire reaching this method carries no scheduled time or slot, so a {@link ScheduledExecutionGuard} that compares
     * slots can only fall back to the task id.
     * </p>
     *
     * <p>
     * The call never throws: a fire is skipped when the {@link ScheduledExecutionGuard} denies the lease (an execution
     * of the same task is already in progress) or when the task is missing or disabled, and a routine failure is logged
     * rather than propagated — a scheduler thread must not be torn down by one bad task.
     * </p>
     *
     * @param taskId
     *            the task to execute
     */
    public void executeTask(ScheduledTaskId taskId) {
        executeFire(ScheduledFire.untimed(taskId));
    }

    /**
     * Executes one fire of a task — {@link #executeTask(ScheduledTaskId)} with the fire's scheduled time and cron slot,
     * which reach the {@link ScheduledExecutionGuard} so a distributed guard can refuse a late duplicate of an
     * occurrence that already ran (see {@link ScheduledExecutionGuard#tryBegin(ScheduledFire)}).
     *
     * <p>
     * The run is registered with the {@link RoutineExecutor} under the fire's occurrence key, so
     * {@link #interrupt(ScheduledTaskId, String, Principal)} can stop this occurrence without touching the next. A host
     * that persisted the fire into its own queue rebuilds it with {@link ScheduledFire#of} (or
     * {@link ScheduledFire#untimed} when it had no slot) from the getters and passes it here.
     *
     * <p>
     * While fires are paused on this node ({@link SchedulingEngine#pauseFires()}) the fire is refused before the guard
     * is asked, so the occurrence is not claimed here and stays available to a node that is still accepting — on
     * schedulers whose triggers fire on every node. Never throws, for the reason given on
     * {@link #executeTask(ScheduledTaskId)}.
     *
     * @param fire
     *            the fire to execute
     */
    public void executeFire(ScheduledFire fire) {
        Objects.requireNonNull(fire, "Fire cannot be null");
        if (!admit()) {
            log.info("{} refused: fires are paused on this node", fire);
            return;
        }
        try {
            executeAdmitted(fire);
        } finally {
            release();
        }
    }

    private boolean admit() {
        synchronized (admissionLock) {
            if (!acceptingFires) {
                return false;
            }
            admittedFires++;
            return true;
        }
    }

    private void release() {
        synchronized (admissionLock) {
            admittedFires--;
            if (admittedFires == 0) {
                admissionLock.notifyAll();
            }
        }
    }

    /**
     * Stops admitting fires on this node: from the moment this returns, {@link #executeFire} and
     * {@link #executeTask} refuse every fire — before the execution guard is asked, so the occurrence is not claimed
     * here. Fires already admitted, and the routines they run, carry on untouched; nothing is interrupted or closed.
     *
     * <p>
     * This is the manager's half of draining a node. It does not stop the scheduler's triggers, so on a scheduler
     * whose trigger fires on one node of the cluster (Quartz on a clustered store) a fire that still lands here is
     * refused and that occurrence is <b>not</b> run anywhere. Use {@link SchedulingEngine#pauseFires()}, which puts
     * the scheduler in standby first and so hands the triggers to the other nodes. Idempotent.
     *
     * <p>
     * Package-private for that reason: calling it alone drops occurrences, so the engine is its only caller.
     */
    void pauseFires() {
        synchronized (admissionLock) {
            acceptingFires = false;
        }
        log.info("Fires paused on this node; runs already in progress continue");
    }

    /** Admits fires again after {@link #pauseFires()}. Idempotent. */
    void resumeFires() {
        synchronized (admissionLock) {
            acceptingFires = true;
        }
        log.info("Fires resumed on this node");
    }

    /**
     * Whether this node admits fires.
     *
     * @return {@code false} between {@link #pauseFires()} and {@link #resumeFires()}
     */
    boolean isAcceptingFires() {
        synchronized (admissionLock) {
            return acceptingFires;
        }
    }

    /**
     * Waits until no admitted fire is in progress on this node — its routine run finished and its outcome recorded —
     * or until {@code timeout} has passed. Nothing is interrupted. Meaningful after {@link #pauseFires()}; without it a
     * fire may be admitted the moment this returns {@code true}. Runs started on the {@link RoutineExecutor} directly,
     * not through this manager, are not counted here; {@link SchedulingEngine#awaitIdle(Duration)} waits for both.
     *
     * @param timeout
     *            how long to wait at most (must not be null or negative)
     * @return {@code true} if no admitted fire was in progress when this returned, {@code false} on timeout
     * @throws InterruptedException
     *             if the calling thread is interrupted while waiting
     */
    boolean awaitIdle(Duration timeout) throws InterruptedException {
        Objects.requireNonNull(timeout, "Timeout cannot be null");
        if (timeout.isNegative()) {
            throw new IllegalArgumentException("Timeout cannot be negative: " + timeout);
        }
        final long deadline = System.nanoTime() + SchedulingDurations.saturatedNanos(timeout);
        synchronized (admissionLock) {
            while (admittedFires > 0) {
                final long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    return false;
                }
                TimeUnit.NANOSECONDS.timedWait(admissionLock, remaining);
            }
            return true;
        }
    }

    private void executeAdmitted(ScheduledFire fire) {
        final ScheduledTaskId taskId = fire.getTaskId();
        if (multiNode && leftToOtherNodes(taskId)) {
            return;
        }
        // Idempotency guard: skip if this task is already being executed (overlap / duplicate or multi-node re-fire).
        // The lease is released when the execution finishes (try-with-resources below).
        final Optional<ScheduledExecutionGuard.ExecutionLease> lease;
        try {
            lease = executionGuard.tryBegin(fire);
        } catch (RuntimeException e) {
            log.error("Execution guard failed for {}; the fire is skipped: {}", fire, e.getMessage(), e);
            return;
        }
        if (lease.isEmpty()) {
            log.info("{} skipped: the execution guard refused it (overlap or duplicate fire prevented)", fire);
            return;
        }

        try (ScheduledExecutionGuard.ExecutionLease held = lease.get()) {
            final ScheduledTask task = taskRepository.findById(taskId).orElse(null);
            if (task == null || !task.isEnabled()) {
                log.warn("Task '{}' not found or disabled, skipping execution", taskId);
                return;
            }

            if (disableIfUnresolvable(task)) {
                return;
            }

            // One entry point for every scheduled run, keyed or untimed: the executor registers a keyed fire under its
            // occurrence key and an untimed one under none. A subclass or test double observing scheduled runs
            // overrides execute(ScheduledTask, ScheduledFire); the one-argument form is for direct calls only.
            final RoutineResult result = routineExecutor.execute(task, fire);

            // Record the run. Conditional, not a blind save: the task can be cancelled while this run is in flight —
            // that is now the normal case rather than a rare one, since cancelling interrupts the run — and a plain
            // save would recreate the record cancel() just deleted. And narrow, not the copy read above: writing the
            // whole task back would undo a disable that landed mid-run, and the engine would schedule it again at the
            // next start. A false here means the task is gone, so the run's outcome has nowhere to go.
            if (!taskRepository.recordExecution(taskId, Instant.now())) {
                log.info("Task '{}' was deleted while its run was in progress; last-executed and history writes "
                        + "skipped", taskId);
                return;
            }

            // Save history
            final String historyId = UUID.randomUUID().toString();
            final ScheduledTaskExecutionHistory history = ScheduledTaskExecutionHistory.fromRoutineResult(historyId,
                    result);
            historyRepository.save(history);

            // The two repositories have no shared transaction, so a cancel landing between the guard above and this
            // write leaves a history row for a task that no longer exists. Such a row is unreachable — getHistory
            // authorizes through getById, which throws once the task is gone — so it is a leak rather than a wrong
            // answer, but it is cheap to sweep and there is nothing else that ever would.
            if (!taskRepository.existsById(taskId)) {
                historyRepository.deleteByTaskId(taskId);
            }

        } catch (Exception e) {
            log.error("Error executing task '{}': {}", taskId, e.getMessage(), e);
        }
    }

    /**
     * On one node of several, decides before the guard is asked whether this node can run the fire at all. A runtime
     * registered lazily (on the first session for its agent) is missing here until that session arrives, while
     * another node may hold it; claiming the occurrence here only to fail would take it from that node.
     */
    private boolean leftToOtherNodes(ScheduledTaskId taskId) {
        if (agentRuntimeRegistry == null) {
            return false;
        }
        try {
            final Optional<ScheduledTask> task = taskRepository.findById(taskId);
            if (task.isEmpty() || isResolvable(task.get().getBoundRuntimeId())) {
                return false;
            }
            log.warn("Task '{}' skipped on this node: its bound runtime '{}' is not registered here, so the fire is"
                    + " left to a node that has it", taskId, task.get().getBoundRuntimeId());
            return true;
        } catch (RuntimeException e) {
            // The lease path reads the task again and reports a repository that cannot be read; do not decide here.
            return false;
        }
    }

    /**
     * Applies {@link UnresolvableRuntimePolicy#DISABLE}: a task whose runtime is gone is disabled rather than left to
     * fail at every fire.
     *
     * @return whether the fire must be skipped
     */
    private boolean disableIfUnresolvable(ScheduledTask task) {
        if (unresolvableRuntimePolicy != UnresolvableRuntimePolicy.DISABLE || agentRuntimeRegistry == null
                || isResolvable(task.getBoundRuntimeId())) {
            return false;
        }
        final String reason = "bound runtime '" + task.getBoundRuntimeId() + "' is not registered";
        // Conditional, as every write from a fire is: a cancel that landed meanwhile must stay a cancel.
        if (!taskRepository.updateIfPresent(task.withEnabled(false))) {
            return true;
        }
        try {
            taskScheduler.unschedule(task.getId());
        } catch (RuntimeException e) {
            log.warn("Task '{}' was disabled but its trigger could not be removed; its fires skip: {}", task.getId(),
                    e.getMessage(), e);
        }
        log.warn("Disabled task '{}': {}. Enable it again once the runtime exists", task.getId(), reason);
        eventPublisher.publish(new TaskDisabledEvent(task.withEnabled(false), reason));
        return true;
    }

    /**
     * Returns an executor that dispatches a scheduler's fires to this manager, fire time and slot included. Wire an
     * externally built scheduler with this rather than {@code taskId -> manager.executeTask(taskId)}: a lambda only
     * implements the task-id half of {@link ScheduledTaskExecutor}, and a fire reaching it loses its slot.
     *
     * @return the executor
     */
    public ScheduledTaskExecutor asExecutor() {
        return new ScheduledTaskExecutor() {
            @Override
            public void execute(ScheduledTaskId taskId) {
                executeTask(taskId);
            }

            @Override
            public void execute(ScheduledFire fire) {
                executeFire(fire);
            }
        };
    }
}
