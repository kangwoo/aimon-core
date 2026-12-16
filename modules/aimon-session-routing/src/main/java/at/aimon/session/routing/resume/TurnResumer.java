package at.aimon.session.routing.resume;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.AgentExecutionResult;
import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.prompt.SystemReminderFormatter;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeAttributes;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.core.agent.session.store.SessionLeaseStore;
import at.aimon.core.agent.session.store.SessionRecordStore;
import at.aimon.core.agent.session.store.SessionRecordView;
import at.aimon.core.agent.session.transcript.SessionOpenTurn;
import at.aimon.core.base.Principal;
import at.aimon.session.routing.SessionRouter;
import at.aimon.session.routing.SubmitDisposition;
import at.aimon.session.routing.SubmitRequest;
import at.aimon.session.routing.exception.NodeDrainingException;
import at.aimon.session.routing.exception.TurnNotRunException;
import at.aimon.session.routing.metrics.SessionMetrics;
import at.aimon.session.routing.wake.WakeRequestCustomizer;

/**
 * Continues the session turns a shutdown cut (design {@code docs/design/session/turn-resume.md} §6).
 *
 * <p>
 * <b>A client of the router</b>, like {@code IdleSessionWaker}: the resume turn goes through
 * {@link SessionRouter#submit(SubmitRequest)}, so the router reopens the session, serializes the turn with any other,
 * forwards it to the node holding the session, and relays its events. Its input is a fixed notice telling the model the
 * previous turn was stopped and how to continue; the trail of that turn stays in the history.
 *
 * <p>
 * <b>Sweeps.</b> Once after {@link TurnResumePolicy#getInitialDelay()} and then every
 * {@link TurnResumePolicy#getSweepInterval()}, it reads the due entries of the {@link TurnResumeLedger}, claims each by
 * moving its due time, checks it against the session's record, and submits. Every change it makes to an entry is
 * conditioned on the generation it read — and a submission's settling also on the state and attempt — so it never
 * deletes or rewinds an entry a later shutdown wrote. The submitted turn carries the open turn's token
 * ({@link TurnResumeAttributes#EXPECT}); the executor checks it inside the session's turn serialization, so a session
 * that moved on since the check is left untouched.
 *
 * <p>
 * <b>Threads.</b> One scheduler thread does all checking and submitting; a submitted turn's future is never waited on,
 * its settling is handed back to that thread.
 *
 * <p>
 * Application-scoped, like the router. Thread-safe.
 */
public final class TurnResumer implements AutoCloseable {

    /** The {@code <system-reminder>} key the resume notice is wrapped in. */
    public static final String RESUME_REMINDER_KEY = "turn-resume";

    private static final Logger log = LoggerFactory.getLogger(TurnResumer.class);
    private static final long CLOSE_WAIT_SECONDS = 5;

    private final SessionRouter router;
    private final SessionRecordStore records;
    private final SessionLeaseStore leases;
    private final TurnResumeLedger ledger;
    private final TurnResumePolicy policy;
    private final Predicate<String> agentAllowsResume;
    private final WakeRequestCustomizer customizer;
    private final SessionMetrics metrics;
    private final Clock clock;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();

    private TurnResumer(Builder b) {
        this.router = Objects.requireNonNull(b.router, "router must not be null");
        this.records = Objects.requireNonNull(b.records, "records must not be null");
        this.leases = Objects.requireNonNull(b.leases, "leases must not be null");
        this.ledger = Objects.requireNonNull(b.ledger, "ledger must not be null");
        this.policy = Objects.requireNonNull(b.policy, "policy must not be null");
        this.agentAllowsResume = Objects.requireNonNull(b.agentAllowsResume, "agentAllowsResume must not be null");
        this.customizer = Objects.requireNonNull(b.customizer, "customizer must not be null");
        this.metrics = Objects.requireNonNull(b.metrics, "metrics must not be null");
        this.clock = Objects.requireNonNull(b.clock, "clock must not be null");
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            final Thread t = new Thread(r, "turn-resumer");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Creates a builder.
     *
     * @param router
     *            the router resume turns are submitted to (must not be null)
     * @param records
     *            the session record store, read for the binding, the open turn and the owner (must not be null)
     * @param leases
     *            the session lease store, asked whether anyone holds a session whose open turn has no reason yet (must
     *            not be null)
     * @param ledger
     *            the ledger the router writes at shutdown (must not be null)
     * @return a new builder with the default policy
     */
    public static Builder builder(SessionRouter router, SessionRecordStore records, SessionLeaseStore leases,
            TurnResumeLedger ledger) {
        return new Builder(router, records, leases, ledger);
    }

    /**
     * @return the policy this resumer applies
     */
    public TurnResumePolicy getPolicy() {
        return policy;
    }

    /**
     * Starts sweeping: once after the initial delay, then at the sweep interval. Idempotent; does nothing once closed
     * or when the policy is disabled.
     */
    public void start() {
        if (!policy.isEnabled() || closed.get() || !started.compareAndSet(false, true)) {
            return;
        }
        try {
            scheduler.scheduleWithFixedDelay(this::sweepQuietly, policy.getInitialDelay().toMillis(),
                    policy.getSweepInterval().toMillis(), TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            log.debug("Turn resumer closed before it started");
        }
    }

    /**
     * Forgets a deleted session's entry.
     *
     * @param sessionId
     *            the deleted session (must not be null)
     */
    public void forget(SessionId sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        try {
            ledger.remove(sessionId);
        } catch (RuntimeException e) {
            log.warn("Turn-resume ledger could not forget {}: {}", sessionId, e.toString());
        }
    }

    /**
     * Runs one sweep now, on the caller's thread. For tests and for hosts that drive sweeps themselves; the scheduled
     * sweeps run on the resumer's own thread.
     */
    public void sweepNow() {
        sweep();
    }

    /**
     * Stops sweeping, letting a sweep already running finish (up to {@value #CLOSE_WAIT_SECONDS} seconds). Submitted
     * turns run on, and their settling still applies — conditioned on the generation it read, so it leaves alone any
     * entry the router writes while shutting down after this. Idempotent.
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(CLOSE_WAIT_SECONDS, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void sweepQuietly() {
        try {
            sweep();
        } catch (RuntimeException e) {
            log.warn("Turn-resume sweep failed: {}", e.toString());
        }
    }

    private void sweep() {
        if (closed.get() || router.isDraining()) {
            return;
        }
        final List<TurnResumeEntry> due = ledger.findDue(clock.instant(), policy.getBatchSize());
        for (TurnResumeEntry entry : due) {
            if (closed.get() || router.isDraining()) {
                return;
            }
            try {
                process(entry);
            } catch (RuntimeException e) {
                log.warn("Resuming session {} failed: {}", entry.getSessionId(), e.toString());
            }
        }
    }

    private void process(TurnResumeEntry seen) {
        final SessionId sessionId = seen.getSessionId();
        final String generation = seen.getGeneration();
        // Whole milliseconds: the claim is recognised below by reading back the due time it wrote, and the shared
        // ledgers store an instant no finer than that (Mongo's Date, the Redis score). Finer, it would never match.
        final Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        final Instant claimUntil = now.plus(policy.getClaimTtl());
        final Optional<TurnResumeEntry> claimed = ledger.update(sessionId,
                current -> generation.equals(current.getGeneration()) && !current.getDueAt().isAfter(now)
                        ? current.toBuilder().dueAt(claimUntil).build()
                        : current);
        if (claimed.isEmpty() || !generation.equals(claimed.get().getGeneration())
                || !claimed.get().getDueAt().equals(claimUntil)) {
            return; // another node took it, or a later shutdown replaced it
        }
        final TurnResumeEntry entry = claimed.get();

        if (entry.getState() == TurnResumeEntry.State.SUBMITTED) {
            // It reappears only once its age is up: the node that submitted it never saw the outcome. Whether that
            // turn ran is unknown, so it is not submitted again.
            drop(entry, TurnResumeDropReason.TOO_OLD, "its resume turn was submitted and never settled");
            return;
        }
        if (entry.getInterruptedAt().plus(policy.getMaxAge()).isBefore(now)) {
            drop(entry, TurnResumeDropReason.TOO_OLD, "it was cut more than " + policy.getMaxAge() + " ago");
            return;
        }
        if (entry.getAttempts() >= policy.getMaxAttempts()) {
            drop(entry, TurnResumeDropReason.MAX_ATTEMPTS, "it was submitted " + entry.getAttempts() + " times");
            return;
        }
        final Optional<SessionRecordView> record = records.load(sessionId);
        if (record.isEmpty() || !record.get().getAgentRef().map(entry.getAgentRef()::equals).orElse(false)) {
            drop(entry, TurnResumeDropReason.NO_RECORD, "its record is gone or bound to another agent");
            return;
        }
        if (!allowed(entry.getAgentRef())) {
            drop(entry, TurnResumeDropReason.AGENT_OPTED_OUT, "agent '" + entry.getAgentRef() + "' does not resume");
            return;
        }
        final Optional<SessionOpenTurn> openTurn = record.get().getLogState().getOpenTurn();
        if (openTurn.isEmpty()) {
            drop(entry, TurnResumeDropReason.TURN_FINISHED, "it has no open turn");
            return;
        }
        final Optional<InterruptReason> reason = openTurn.get().getInterruptReason();
        if (reason.isPresent() && reason.get() != InterruptReason.SYSTEM_SHUTDOWN) {
            drop(entry, TurnResumeDropReason.SUPERSEDED, "its open turn was interrupted by " + reason.get());
            return;
        }
        final int chain = chainOf(openTurn.get().getSubmitOptions());
        if (chain >= policy.getMaxChain()) {
            drop(entry, TurnResumeDropReason.MAX_CHAIN, "it was already resumed " + chain + " time(s) in a row");
            return;
        }
        if (reason.isEmpty() && leases.findHolder(sessionId).isPresent()) {
            // No reason means a turn still running, or one that died before its end-of-turn save. While anyone
            // holds the session, assume the first and look again later.
            defer(entry, false, "its open turn has no reason yet and the session is held");
            return;
        }
        final Optional<Principal> principal = openTurn.get().getSubmitOptions().getPrincipal()
                .or(() -> records.loadOwner(sessionId));
        if (principal.isEmpty()) {
            drop(entry, TurnResumeDropReason.NO_PRINCIPAL, "neither its turn nor its record names a principal");
            return;
        }
        submit(entry, record.get(), openTurn.get(), principal.get(), chain);
    }

    private void submit(TurnResumeEntry entry, SessionRecordView record, SessionOpenTurn openTurn, Principal principal,
            int chain) {
        final SessionId sessionId = entry.getSessionId();
        final SubmitRequest.Builder request = SubmitRequest.builder().sessionId(sessionId).agentRef(entry.getAgentRef())
                .contextDiscriminator(entry.getContextDiscriminator().orElse(null)).initiator(Principal.system());
        try {
            customizer.customize(request, record);
        } catch (RuntimeException e) {
            defer(entry, true, "the request customizer failed: " + e);
            return;
        }
        request.userInput(notice(entry)).submitOptions(resumeOptions(openTurn, principal, chain)).idempotencyKey(
                "resume:" + sessionId.value() + ":" + entry.getGeneration() + ":" + entry.getAttempts());
        final SubmitDisposition disposition;
        try {
            disposition = router.submit(request.build());
        } catch (NodeDrainingException e) {
            // This node's state, not the entry's: give it back as it was for a node that is not going down.
            release(entry);
            return;
        } catch (RuntimeException e) {
            defer(entry, true, "the submit was refused: " + e);
            return;
        }
        final String generation = entry.getGeneration();
        final int attempts = entry.getAttempts();
        final Optional<TurnResumeEntry> marked = ledger.update(sessionId,
                current -> matches(current, generation, TurnResumeEntry.State.PENDING, attempts)
                        ? current.toBuilder().state(TurnResumeEntry.State.SUBMITTED)
                                .dueAt(entry.getInterruptedAt().plus(policy.getMaxAge())).build()
                        : current);
        if (marked.isEmpty() || marked.get().getState() != TurnResumeEntry.State.SUBMITTED
                || !generation.equals(marked.get().getGeneration())) {
            log.warn("Resume turn of session {} was submitted, but its ledger entry had changed meanwhile", sessionId);
        }
        safeMetric(() -> metrics.onTurnResumeSubmitted(sessionId));
        log.info("Resuming session {}: its turn was cut by {} at {} on {} (resume {} in a row)", sessionId,
                entry.getReason(), entry.getInterruptedAt(), entry.getInterruptedBy().orElse("?"), chain + 1);
        final CompletionStage<AgentExecutionResult> turn = disposition.getFuture();
        turn.whenComplete((result, error) -> {
            final Runnable settle = () -> settled(sessionId, generation, attempts, result, error);
            try {
                scheduler.execute(settle);
            } catch (RejectedExecutionException closing) {
                // Closed meanwhile: settle here. Conditioned on the generation, so harmless to an entry the router
                // wrote while shutting down.
                settle.run();
            }
        });
    }

    private void settled(SessionId sessionId, String generation, int attempts, AgentExecutionResult result,
            Throwable error) {
        try {
            if (notRun(error) != null) {
                final Instant retryAt = clock.instant().plus(policy.getRetryDelay());
                ledger.update(sessionId,
                        current -> submittedBy(current, generation, attempts)
                                ? current.toBuilder().state(TurnResumeEntry.State.PENDING).attempts(attempts + 1)
                                        .dueAt(retryAt).build()
                                : current);
                safeMetric(metrics::onTurnResumeDeferred);
                log.info("Resume turn of session {} did not run; it will be tried again", sessionId);
                return;
            }
            if (error != null) {
                log.warn("Resume turn of session {} did not complete: {}", sessionId, error.toString());
            }
            ledger.update(sessionId, current -> submittedBy(current, generation, attempts) ? null : current);
            safeMetric(
                    () -> metrics.onTurnResumeSettled(sessionId, result == null ? null : result.getCompletionReason()));
        } catch (RuntimeException e) {
            log.warn("Could not settle the resume of session {}: {}", sessionId, e.toString());
        }
    }

    private SubmitOptions resumeOptions(SessionOpenTurn openTurn, Principal principal, int chain) {
        final SubmitOptions original = openTurn.getSubmitOptions();
        final Map<String, Object> attributes = new LinkedHashMap<>(original.getExecutionAttributes());
        attributes.put(TurnResumeAttributes.REASON, InterruptReason.SYSTEM_SHUTDOWN.name());
        attributes.put(TurnResumeAttributes.CHAIN, Integer.toString(chain + 1));
        attributes.put(TurnResumeAttributes.EXPECT, openTurn.getTurnToken());
        return SubmitOptions.builder().principal(principal).systemPromptVariables(original.getSystemPromptVariables())
                .executionAttributes(attributes).llmCallMetadata(original.getLlmCallMetadata().orElse(null)).build();
    }

    /**
     * The resume turn's input. A pure function of the entry: the same attempt is the same submission on every node,
     * and the idempotency store refuses a key reused with a different input (design §4.1).
     */
    static String notice(TurnResumeEntry entry) {
        final String body = "The previous turn was stopped by a server shutdown at " + entry.getInterruptedAt()
                + " before it finished.\n" + "The messages and tool results above are what happened before the stop.\n"
                + "- A tool result marked \"outcome unknown\" or \"interrupted by server shutdown\" may or may not have"
                + " taken effect.\n" + "  Check the current state before repeating any action that changes something.\n"
                + "- Background commands, monitors and subagents started before the stop are no longer running.\n"
                + "- If an action needs approval and is refused, stop and report what is left instead of retrying.\n"
                + "Continue the request in the last user message before the stop. If that work is already complete,"
                + " say so briefly.\n" + "Answer in the language the user wrote in.";
        return SystemReminderFormatter.wrap(RESUME_REMINDER_KEY, body);
    }

    private static int chainOf(SubmitOptions options) {
        final Object raw = options.getExecutionAttributes().get(TurnResumeAttributes.CHAIN);
        if (raw == null) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.toString().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private boolean allowed(String agentRef) {
        try {
            return agentAllowsResume.test(agentRef);
        } catch (RuntimeException e) {
            log.warn("Could not tell whether agent '{}' resumes; not resuming: {}", agentRef, e.toString());
            return false;
        }
    }

    /**
     * Whether the entry is still the one this settling submitted. PENDING counts too: a turn refused at once can settle
     * before the submitting thread marked the entry SUBMITTED — on a caller's {@link #sweepNow()} thread, or inline
     * after close — and that mark, conditioned on the same generation, state and attempt, then finds nothing to mark.
     */
    private static boolean submittedBy(TurnResumeEntry current, String generation, int attempts) {
        return generation.equals(current.getGeneration()) && current.getAttempts() == attempts;
    }

    private static boolean matches(TurnResumeEntry current, String generation, TurnResumeEntry.State state,
            int attempts) {
        return generation.equals(current.getGeneration()) && current.getState() == state
                && current.getAttempts() == attempts;
    }

    private void drop(TurnResumeEntry entry, TurnResumeDropReason reason, String why) {
        final String generation = entry.getGeneration();
        ledger.update(entry.getSessionId(), current -> generation.equals(current.getGeneration()) ? null : current);
        safeMetric(() -> metrics.onTurnResumeDropped(reason));
        if (reason == TurnResumeDropReason.TURN_FINISHED || reason == TurnResumeDropReason.SUPERSEDED) {
            log.info("Not resuming session {}: {}", entry.getSessionId(), why);
        } else {
            log.warn("Not resuming session {}: {} ({}); its interrupted turn can still be retried by hand",
                    entry.getSessionId(), why, reason);
        }
    }

    private void defer(TurnResumeEntry entry, boolean countAttempt, String why) {
        final String generation = entry.getGeneration();
        final int attempts = entry.getAttempts();
        final Instant retryAt = clock.instant().plus(policy.getRetryDelay());
        final UnaryOperator<TurnResumeEntry> change = current -> matches(current, generation,
                TurnResumeEntry.State.PENDING, attempts)
                        ? current.toBuilder().attempts(countAttempt ? attempts + 1 : attempts).dueAt(retryAt).build()
                        : current;
        ledger.update(entry.getSessionId(), change);
        safeMetric(metrics::onTurnResumeDeferred);
        log.info("Resume of session {} postponed: {}", entry.getSessionId(), why);
    }

    private void release(TurnResumeEntry entry) {
        final String generation = entry.getGeneration();
        final int attempts = entry.getAttempts();
        final Instant now = clock.instant();
        ledger.update(entry.getSessionId(),
                current -> matches(current, generation, TurnResumeEntry.State.PENDING, attempts)
                        ? current.toBuilder().dueAt(now).build()
                        : current);
    }

    private static TurnNotRunException notRun(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof TurnNotRunException notRun) {
                return notRun;
            }
            if (cause.getCause() == cause) {
                return null;
            }
        }
        return null;
    }

    private static void safeMetric(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException e) {
            log.warn("SessionMetrics turn-resume callback threw: {}", e.toString());
        }
    }

    /** Builder for {@link TurnResumer}. Not thread-safe. */
    public static final class Builder {
        private final SessionRouter router;
        private final SessionRecordStore records;
        private final SessionLeaseStore leases;
        private final TurnResumeLedger ledger;
        private TurnResumePolicy policy = TurnResumePolicy.defaults();
        private Predicate<String> agentAllowsResume = agentRef -> true;
        private WakeRequestCustomizer customizer = WakeRequestCustomizer.NONE;
        private SessionMetrics metrics = SessionMetrics.NOOP;
        private Clock clock = Clock.systemUTC();

        private Builder(SessionRouter router, SessionRecordStore records, SessionLeaseStore leases,
                TurnResumeLedger ledger) {
            this.router = router;
            this.records = records;
            this.leases = leases;
            this.ledger = ledger;
        }

        /**
         * @param v
         *            the policy (must not be null)
         * @return this builder
         */
        public Builder policy(TurnResumePolicy v) {
            this.policy = Objects.requireNonNull(v, "policy must not be null");
            return this;
        }

        /**
         * Sets which agents' turns are resumed — asked at resume time with the agent ref, so a deploy that turned an
         * agent's {@code resume-on-restart} off stops its resumes. An answer that throws means no. Defaults to every
         * agent.
         *
         * @param v
         *            the test (must not be null)
         * @return this builder
         */
        public Builder agentAllowsResume(Predicate<String> v) {
            this.agentAllowsResume = Objects.requireNonNull(v, "agentAllowsResume must not be null");
            return this;
        }

        /**
         * Sets what fills in a resume request's reopen options — the same hook the idle-session waker uses. A
         * customizer that throws postpones the resume.
         *
         * @param v
         *            the customizer (must not be null)
         * @return this builder
         */
        public Builder customizer(WakeRequestCustomizer v) {
            this.customizer = Objects.requireNonNull(v, "customizer must not be null");
            return this;
        }

        /**
         * @param v
         *            the metrics sink (must not be null)
         * @return this builder
         */
        public Builder metrics(SessionMetrics v) {
            this.metrics = Objects.requireNonNull(v, "metrics must not be null");
            return this;
        }

        /**
         * @param v
         *            the clock (must not be null)
         * @return this builder
         */
        public Builder clock(Clock v) {
            this.clock = Objects.requireNonNull(v, "clock must not be null");
            return this;
        }

        /**
         * @return the resumer, not yet started — call {@link TurnResumer#start()}
         */
        public TurnResumer build() {
            return new TurnResumer(this);
        }
    }
}
