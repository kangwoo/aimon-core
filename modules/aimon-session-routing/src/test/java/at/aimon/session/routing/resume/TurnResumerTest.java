package at.aimon.session.routing.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import at.aimon.core.agent.AgentExecutionResult;
import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.budget.CompletionReason;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.TurnId;
import at.aimon.core.agent.session.resume.InMemoryTurnResumeLedger;
import at.aimon.core.agent.session.resume.TurnResumeAttributes;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.core.agent.session.store.InMemorySessionLeaseStore;
import at.aimon.core.agent.session.store.InMemorySessionRecordStore;
import at.aimon.core.agent.session.transcript.SessionLogState;
import at.aimon.core.agent.session.transcript.SessionOpenTurn;
import at.aimon.core.agent.session.transcript.SessionSnapshot;
import at.aimon.core.base.Principal;
import at.aimon.session.routing.SessionRouter;
import at.aimon.session.routing.SubmitDisposition;
import at.aimon.session.routing.SubmitRequest;
import at.aimon.session.routing.exception.NodeDrainingException;
import at.aimon.session.routing.exception.TurnNotRunException;
import at.aimon.session.routing.metrics.SessionMetrics;

@DisplayName("TurnResumer — continues the turns a shutdown cut, within its caps")
class TurnResumerTest {

    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");
    private static final SessionId SID = SessionId.of("s-1");
    private static final Principal ALICE = Principal.user("alice");
    private static final Principal BOB = Principal.user("bob");
    private static final Instant FAR = Instant.parse("2100-01-01T00:00:00Z");

    private SessionRouter router;
    private SessionMetrics metrics;
    private InMemorySessionRecordStore records;
    private InMemorySessionLeaseStore leases;
    private InMemoryTurnResumeLedger ledger;
    private TurnResumePolicy policy;
    private boolean agentAllows;
    private TurnResumer resumer;
    private CompletableFuture<AgentExecutionResult> turn;

    @BeforeEach
    void setUp() {
        router = mock(SessionRouter.class);
        metrics = mock(SessionMetrics.class);
        records = new InMemorySessionRecordStore();
        leases = new InMemorySessionLeaseStore();
        ledger = new InMemoryTurnResumeLedger();
        policy = TurnResumePolicy.defaults();
        agentAllows = true;
        turn = new CompletableFuture<>();
        when(router.submit(any())).thenAnswer(i -> SubmitDisposition.executedLocally(TurnId.generate(), turn));
    }

    @AfterEach
    void tearDown() {
        if (resumer != null) {
            resumer.close();
        }
    }

    private TurnResumer resumer() {
        resumer = TurnResumer.builder(router, records, leases, ledger).policy(policy)
                .agentAllowsResume(a -> agentAllows).metrics(metrics).clock(Clock.fixed(NOW, ZoneOffset.UTC)).build();
        return resumer;
    }

    private static TurnResumeEntry.Builder entry() {
        return TurnResumeEntry.builder().sessionId(SID).generation("g1").agentRef("ops").contextDiscriminator("acme")
                .reason(InterruptReason.SYSTEM_SHUTDOWN).interruptedAt(NOW.minusSeconds(60)).interruptedBy("node-a")
                .dueAt(NOW.minusSeconds(1));
    }

    private static SessionOpenTurn.Builder openTurn() {
        return SessionOpenTurn.builder().turnToken("tok-1")
                .submitOptions(SubmitOptions.builder().principal(BOB).build())
                .interruptReason(InterruptReason.SYSTEM_SHUTDOWN);
    }

    private void record(SessionOpenTurn openTurn, Principal owner) {
        records.provision(SID, "ops", owner);
        final SessionLogState.Builder log = SessionLogState.builder();
        if (openTurn != null) {
            log.openTurn(openTurn);
        }
        records.mergeFromSnapshot(SessionSnapshot.fromLog(SID, "sys", log.build()));
    }

    private Optional<TurnResumeEntry> stored() {
        return ledger.findDue(FAR, 10).stream().findFirst();
    }

    private void sweep() {
        resumer().sweepNow();
    }

    private static void await(BooleanSupplier condition) {
        final long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not met within 5s");
            }
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("interrupted while waiting", e);
            }
        }
    }

    private SubmitRequest submitted() {
        final ArgumentCaptor<SubmitRequest> c = ArgumentCaptor.forClass(SubmitRequest.class);
        verify(router).submit(c.capture());
        return c.getValue();
    }

    private void assertDropped(TurnResumeDropReason reason) {
        verify(router, never()).submit(any());
        verify(metrics).onTurnResumeDropped(reason);
        assertThat(stored()).isEmpty();
    }

    @Test
    @DisplayName("submits the notice as the owner of the cut turn and marks the entry SUBMITTED")
    void happyPath() {
        record(openTurn().build(), ALICE);
        final TurnResumeEntry e = entry().build();
        ledger.register(e);

        sweep();

        final SubmitRequest r = submitted();
        assertThat(r.getSessionId()).isEqualTo(SID);
        assertThat(r.getAgentRef()).isEqualTo("ops");
        assertThat(r.getContextDiscriminator()).contains("acme");
        assertThat(r.getInitiator()).isEqualTo(Principal.system());
        assertThat(r.getUserInput().asText()).contains("<system-reminder key=\"turn-resume\">");
        assertThat(r.getSubmitOptions().getPrincipal()).contains(BOB);
        assertThat(r.getSubmitOptions().getExecutionAttributes())
                .containsEntry(TurnResumeAttributes.REASON, "SYSTEM_SHUTDOWN")
                .containsEntry(TurnResumeAttributes.CHAIN, "1").containsEntry(TurnResumeAttributes.EXPECT, "tok-1");
        assertThat(r.getIdempotencyKey()).contains("resume:s-1:g1:0");
        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getState()).isEqualTo(TurnResumeEntry.State.SUBMITTED);
        assertThat(after.getDueAt()).isEqualTo(e.getInterruptedAt().plus(policy.getMaxAge()));
        verify(metrics).onTurnResumeSubmitted(SID);
    }

    @Test
    @DisplayName("claims work against a ledger that keeps only whole milliseconds, as the shared ones do")
    void claimSurvivesMillisecondLedgers() {
        record(openTurn().build(), ALICE);
        final TurnResumeLedger millis = new MillisecondLedger(ledger);
        millis.register(entry().build());
        resumer = TurnResumer.builder(router, records, leases, millis).policy(policy).metrics(metrics)
                .clock(Clock.fixed(NOW.plusNanos(123_456), ZoneOffset.UTC)).build();

        resumer.sweepNow();

        verify(router).submit(any());
    }

    @Test
    @DisplayName("falls back to the record's owner when the open turn names no principal")
    void principalFallsBackToOwner() {
        record(openTurn().submitOptions(SubmitOptions.builder().build()).build(), ALICE);
        ledger.register(entry().build());

        sweep();

        assertThat(submitted().getSubmitOptions().getPrincipal()).contains(ALICE);
    }

    @Test
    @DisplayName("the notice is a pure function of the entry")
    void noticeIsDeterministic() {
        final TurnResumeEntry e = entry().build();

        assertThat(TurnResumer.notice(e)).isEqualTo(TurnResumer.notice(e.toBuilder().build())).contains("turn-resume")
                .contains(e.getInterruptedAt().toString());
    }

    @Test
    @DisplayName("an entry that is not yet due is left alone")
    void notDueIsUntouched() {
        record(openTurn().build(), ALICE);
        final TurnResumeEntry e = entry().dueAt(NOW.plusSeconds(30)).build();
        ledger.register(e);

        sweep();

        verify(router, never()).submit(any());
        assertThat(stored()).contains(e);
    }

    @Test
    @DisplayName("settling with a result removes the entry")
    void settleRemoves() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().build());
        sweep();

        turn.complete(null);

        await(() -> stored().isEmpty());
        verify(metrics, org.mockito.Mockito.timeout(5000)).onTurnResumeSettled(SID, null);
    }

    @Test
    @DisplayName("settling with TurnNotRunException re-pends the entry with one more attempt")
    void settleNotRunRePends() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().build());
        sweep();

        turn.completeExceptionally(new TurnNotRunException(null, TurnNotRunException.Reason.NOT_HOLDER, "gone"));

        await(() -> stored().map(x -> x.getState() == TurnResumeEntry.State.PENDING).orElse(false));
        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getAttempts()).isEqualTo(1);
        assertThat(after.getDueAt()).isEqualTo(NOW.plus(policy.getRetryDelay()));
        verify(metrics, org.mockito.Mockito.timeout(5000)).onTurnResumeDeferred();
    }

    @Test
    @DisplayName("settling with another failure still removes the entry")
    void settleOtherFailureRemoves() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().build());
        sweep();

        turn.completeExceptionally(new IllegalStateException("boom"));

        await(() -> stored().isEmpty());
    }

    @Test
    @DisplayName("a settle whose generation no longer matches leaves the newer entry")
    void settleLeavesNewerGeneration() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().build());
        sweep();
        final TurnResumeEntry newer = entry().generation("g2").dueAt(NOW.plusSeconds(500)).build();
        ledger.register(newer);

        turn.complete(null);

        verify(metrics, org.mockito.Mockito.timeout(5000)).onTurnResumeSettled(any(), any());
        assertThat(stored()).contains(newer);
    }

    @Test
    @DisplayName("TOO_OLD when cut longer ago than maxAge")
    void tooOld() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().interruptedAt(NOW.minus(policy.getMaxAge()).minusSeconds(1)).build());

        sweep();

        assertDropped(TurnResumeDropReason.TOO_OLD);
    }

    @Test
    @DisplayName("a SUBMITTED entry that reappears is dropped as TOO_OLD, not submitted again")
    void submittedReappearsDropped() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().state(TurnResumeEntry.State.SUBMITTED).build());

        sweep();

        assertDropped(TurnResumeDropReason.TOO_OLD);
    }

    @Test
    @DisplayName("MAX_ATTEMPTS when already submitted maxAttempts times")
    void maxAttempts() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().attempts(policy.getMaxAttempts()).build());

        sweep();

        assertDropped(TurnResumeDropReason.MAX_ATTEMPTS);
    }

    @Test
    @DisplayName("NO_RECORD when the session has no record")
    void noRecord() {
        ledger.register(entry().build());

        sweep();

        assertDropped(TurnResumeDropReason.NO_RECORD);
    }

    @Test
    @DisplayName("NO_RECORD when the record is bound to another agent")
    void otherAgent() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().agentRef("other").build());

        sweep();

        assertDropped(TurnResumeDropReason.NO_RECORD);
    }

    @Test
    @DisplayName("AGENT_OPTED_OUT when the agent does not allow resume")
    void optedOut() {
        record(openTurn().build(), ALICE);
        agentAllows = false;
        ledger.register(entry().build());

        sweep();

        assertDropped(TurnResumeDropReason.AGENT_OPTED_OUT);
    }

    @Test
    @DisplayName("TURN_FINISHED when the record has no open turn")
    void turnFinished() {
        record(null, ALICE);
        ledger.register(entry().build());

        sweep();

        assertDropped(TurnResumeDropReason.TURN_FINISHED);
    }

    @Test
    @DisplayName("SUPERSEDED when the open turn was interrupted by a person")
    void superseded() {
        record(openTurn().interruptReason(InterruptReason.USER_SIGINT).build(), ALICE);
        ledger.register(entry().build());

        sweep();

        assertDropped(TurnResumeDropReason.SUPERSEDED);
    }

    @Test
    @DisplayName("MAX_CHAIN when the cut turn was already a resume maxChain times")
    void maxChain() {
        final SubmitOptions options = SubmitOptions.builder().principal(BOB)
                .executionAttribute(TurnResumeAttributes.CHAIN, Integer.toString(policy.getMaxChain())).build();
        record(openTurn().submitOptions(options).build(), ALICE);
        ledger.register(entry().build());

        sweep();

        assertDropped(TurnResumeDropReason.MAX_CHAIN);
    }

    @Test
    @DisplayName("a chain below the cap is continued with chain+1")
    void chainBelowCapContinues() {
        final SubmitOptions options = SubmitOptions.builder().principal(BOB)
                .executionAttribute(TurnResumeAttributes.CHAIN, "1").build();
        record(openTurn().submitOptions(options).build(), ALICE);
        ledger.register(entry().build());

        sweep();

        assertThat(submitted().getSubmitOptions().getExecutionAttributes()).containsEntry(TurnResumeAttributes.CHAIN,
                "2");
    }

    @Test
    @DisplayName("NO_PRINCIPAL when neither the turn nor the record names one")
    void noPrincipal() {
        record(openTurn().submitOptions(SubmitOptions.builder().build()).build(), null);
        ledger.register(entry().build());

        sweep();

        assertDropped(TurnResumeDropReason.NO_PRINCIPAL);
    }

    @Test
    @DisplayName("an open turn without a reason is deferred, without an attempt, while the session is held")
    void heldSessionDefers() {
        record(openTurn().interruptReason(null).build(), ALICE);
        leases.tryAcquire(SID, "other-node", Duration.ofHours(1));
        ledger.register(entry().build());

        sweep();

        verify(router, never()).submit(any());
        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getAttempts()).isZero();
        assertThat(after.getDueAt()).isEqualTo(NOW.plus(policy.getRetryDelay()));
        verify(metrics).onTurnResumeDeferred();
    }

    @Test
    @DisplayName("an open turn without a reason is resumed when nobody holds the session")
    void unheldSessionResumes() {
        record(openTurn().interruptReason(null).build(), ALICE);
        ledger.register(entry().build());

        sweep();

        assertThat(submitted().getSessionId()).isEqualTo(SID);
    }

    @Test
    @DisplayName("NodeDrainingException from submit gives the entry back without counting an attempt")
    void drainingReleases() {
        record(openTurn().build(), ALICE);
        when(router.submit(any())).thenThrow(new NodeDrainingException("n", SID));
        ledger.register(entry().build());

        sweep();

        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getState()).isEqualTo(TurnResumeEntry.State.PENDING);
        assertThat(after.getAttempts()).isZero();
        assertThat(after.getDueAt()).isEqualTo(NOW);
        verify(metrics, never()).onTurnResumeSubmitted(any());
    }

    @Test
    @DisplayName("any other submit failure counts an attempt and postpones")
    void submitFailureCountsAttempt() {
        record(openTurn().build(), ALICE);
        when(router.submit(any())).thenThrow(new IllegalStateException("refused"));
        ledger.register(entry().build());

        sweep();

        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getState()).isEqualTo(TurnResumeEntry.State.PENDING);
        assertThat(after.getAttempts()).isEqualTo(1);
        assertThat(after.getDueAt()).isEqualTo(NOW.plus(policy.getRetryDelay()));
        verify(metrics).onTurnResumeDeferred();
    }

    @Test
    @DisplayName("a shutdown-cut turn is resumed even while another holder has the lease")
    void shutdownReasonResumesDespiteTheLease() {
        record(openTurn().build(), ALICE);
        leases.tryAcquire(SID, "other-node", Duration.ofHours(1));
        ledger.register(entry().build());

        sweep();

        assertThat(submitted().getSessionId()).isEqualTo(SID);
        assertThat(stored().orElseThrow().getState()).isEqualTo(TurnResumeEntry.State.SUBMITTED);
    }

    @Test
    @DisplayName("settling hands the turn's actual completion reason to the metrics")
    void settlePassesTheCompletionReason() {
        record(openTurn().build(), ALICE);
        ledger.register(entry().build());
        sweep();
        final AgentExecutionResult result = mock(AgentExecutionResult.class);
        when(result.getCompletionReason()).thenReturn(CompletionReason.ABORTED);

        turn.complete(result);

        verify(metrics, org.mockito.Mockito.timeout(5000)).onTurnResumeSettled(SID, CompletionReason.ABORTED);
        await(() -> stored().isEmpty());
    }

    @Test
    @DisplayName("a sync submit failure after another node already marked the entry SUBMITTED leaves it SUBMITTED")
    void syncFailureDoesNotRevertASubmittedEntry() {
        record(openTurn().build(), ALICE);
        when(router.submit(any())).thenAnswer(i -> {
            ledger.update(SID, current -> current.toBuilder().state(TurnResumeEntry.State.SUBMITTED).build());
            throw new IllegalStateException("refused here, accepted there");
        });
        ledger.register(entry().build());

        sweep();

        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getState()).isEqualTo(TurnResumeEntry.State.SUBMITTED);
        assertThat(after.getAttempts()).isZero();
    }

    @Test
    @DisplayName("a customizer that throws defers the entry with an attempt counted")
    void throwingCustomizerDefers() {
        record(openTurn().build(), ALICE);
        resumer = TurnResumer.builder(router, records, leases, ledger).policy(policy).metrics(metrics)
                .customizer((request, view) -> {
                    throw new IllegalStateException("host customizer down");
                }).clock(Clock.fixed(NOW, ZoneOffset.UTC)).build();
        ledger.register(entry().build());

        resumer.sweepNow();

        verify(router, never()).submit(any());
        final TurnResumeEntry after = stored().orElseThrow();
        assertThat(after.getState()).isEqualTo(TurnResumeEntry.State.PENDING);
        assertThat(after.getAttempts()).isEqualTo(1);
        assertThat(after.getDueAt()).isEqualTo(NOW.plus(policy.getRetryDelay()));
        verify(metrics).onTurnResumeDeferred();
    }

    @Test
    @DisplayName("a draining router gets no submit and the entry stays untouched")
    void drainingRouterSubmitsNothing() {
        record(openTurn().build(), ALICE);
        when(router.isDraining()).thenReturn(true);
        final TurnResumeEntry e = entry().build();
        ledger.register(e);

        sweep();

        verify(router, never()).submit(any());
        assertThat(stored()).contains(e);
    }

    @Test
    @DisplayName("forget removes the entry; a throwing predicate means not allowed")
    void forgetAndThrowingPredicate() {
        ledger.register(entry().build());
        resumer().forget(SID);
        assertThat(stored()).isEmpty();

        record(openTurn().build(), ALICE);
        ledger.register(entry().build());
        resumer = TurnResumer.builder(router, records, leases, ledger).policy(policy).metrics(metrics)
                .agentAllowsResume(a -> {
                    throw new IllegalStateException("registry down");
                }).clock(Clock.fixed(NOW, ZoneOffset.UTC)).build();

        resumer.sweepNow();

        verify(metrics).onTurnResumeDropped(TurnResumeDropReason.AGENT_OPTED_OUT);
        verify(router, never()).submit(any());
    }

    @Test
    @DisplayName("a metrics callback that throws does not break the sweep")
    void throwingMetricsTolerated() {
        record(openTurn().build(), ALICE);
        org.mockito.Mockito.doThrow(new IllegalStateException("m")).when(metrics).onTurnResumeSubmitted(any());
        ledger.register(entry().build());

        sweep();

        assertThat(stored().orElseThrow().getState()).isEqualTo(TurnResumeEntry.State.SUBMITTED);
    }

    /** Stores every due time cut to whole milliseconds, like Mongo's {@code Date} and the Redis score. */
    private static final class MillisecondLedger implements TurnResumeLedger {
        private final TurnResumeLedger delegate;

        MillisecondLedger(TurnResumeLedger delegate) {
            this.delegate = delegate;
        }

        private static TurnResumeEntry cut(TurnResumeEntry e) {
            return e == null ? null : e.toBuilder().dueAt(e.getDueAt().truncatedTo(ChronoUnit.MILLIS)).build();
        }

        @Override
        public void register(TurnResumeEntry entry) {
            delegate.register(cut(entry));
        }

        @Override
        public List<TurnResumeEntry> findDue(Instant now, int limit) {
            return delegate.findDue(now, limit);
        }

        @Override
        public Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change) {
            return delegate.update(sessionId, current -> cut(change.apply(current)));
        }

        @Override
        public void remove(SessionId sessionId) {
            delegate.remove(sessionId);
        }
    }
}
