package at.aimon.session.routing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.InMemoryTurnResumeLedger;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.session.routing.fixture.RequestFixtures;
import at.aimon.session.routing.fixture.TestLiveSession;
import at.aimon.session.routing.fixture.TestManagerHarness;
import at.aimon.session.routing.metrics.SessionMetrics;

/**
 * Turn-resume design §5.2: a turn still running when graceful shutdown cuts it is recorded in the
 * {@link TurnResumeLedger} before the interrupt.
 */
@DisplayName("SessionRouter records cut turns for resume at shutdown")
class SessionRouterTurnResumeRegistrationTest {

    private static final Instant FAR = Instant.parse("2100-01-01T00:00:00Z");

    private static TestLiveSession startTurn(TestManagerHarness harness, SessionId id) throws Exception {
        harness.manager().submit(RequestFixtures.submit(id, "alpha", "long work"));
        final long deadline = System.currentTimeMillis() + TestLiveSession.DEFAULT_AWAIT_MS;
        while (harness.session(id) == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        final TestLiveSession session = harness.session(id);
        assertThat(session).isNotNull();
        assertThat(session.awaitTurnStarted()).isTrue();
        return session;
    }

    @Test
    @DisplayName("a turn still running at the timeout is registered with SYSTEM_SHUTDOWN and its runtime")
    void runningTurnIsRegistered() throws Exception {
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        final TestManagerHarness harness = TestManagerHarness.builder().nodeId("node-x").turnResumeLedger(ledger)
                .build();
        try {
            final SessionId id = SessionId.of("resume-1");
            startTurn(harness, id);
            final AgentRuntimeId runtime = harness.openedRuntimeId(id);
            final Instant before = Instant.now();

            final boolean drained = harness.manager().closeGracefully(Duration.ofMillis(100));

            assertThat(drained).isFalse();
            final List<TurnResumeEntry> entries = ledger.findDue(FAR, 10);
            assertThat(entries).hasSize(1);
            final TurnResumeEntry e = entries.get(0);
            assertThat(e.getSessionId()).isEqualTo(id);
            assertThat(e.getReason()).isEqualTo(InterruptReason.SYSTEM_SHUTDOWN);
            assertThat(e.getAgentRef()).isEqualTo(runtime.agentName());
            assertThat(e.getContextDiscriminator()).isEqualTo(runtime.discriminator());
            assertThat(e.getInterruptedBy()).contains("node-x");
            assertThat(e.getState()).isEqualTo(TurnResumeEntry.State.PENDING);
            assertThat(e.getAttempts()).isZero();
            assertThat(e.getInterruptedAt()).isBetween(before, Instant.now());
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("a turn already cut by a person is not registered")
    void alreadyInterruptedTurnIsSkipped() throws Exception {
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        final TestManagerHarness harness = TestManagerHarness.builder().turnResumeLedger(ledger).build();
        try {
            final SessionId id = SessionId.of("resume-2");
            final TestLiveSession session = startTurn(harness, id);
            session.reportInterruptReason(InterruptReason.USER_SIGINT);

            harness.manager().closeGracefully(Duration.ofMillis(100));

            assertThat(ledger.findDue(FAR, 10)).isEmpty();
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("a turn already cut by the shutdown itself is still registered")
    void shutdownInterruptedTurnIsRegistered() throws Exception {
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        final TestManagerHarness harness = TestManagerHarness.builder().turnResumeLedger(ledger).build();
        try {
            final SessionId id = SessionId.of("resume-3");
            final TestLiveSession session = startTurn(harness, id);
            session.reportInterruptReason(InterruptReason.SYSTEM_SHUTDOWN);

            harness.manager().closeGracefully(Duration.ofMillis(100));

            assertThat(ledger.findDue(FAR, 10)).hasSize(1);
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("a turn that finishes inside the timeout is not registered")
    void finishedTurnIsNotRegistered() throws Exception {
        final InMemoryTurnResumeLedger ledger = new InMemoryTurnResumeLedger();
        final TestManagerHarness harness = TestManagerHarness.builder().turnResumeLedger(ledger).build();
        try {
            final SessionId id = SessionId.of("resume-4");
            final TestLiveSession session = startTurn(harness, id);
            final Thread completer = new Thread(() -> {
                try {
                    Thread.sleep(50L);
                    session.completeCurrentTurn(TestLiveSession.ok("done"));
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            completer.setDaemon(true);
            completer.start();

            assertThat(harness.manager().closeGracefully(Duration.ofSeconds(2))).isTrue();

            assertThat(ledger.findDue(FAR, 10)).isEmpty();
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("a ledger that throws does not stop the shutdown, and is counted as a failure")
    void throwingLedgerDoesNotStopShutdown() throws Exception {
        final int[] failed = new int[1];
        final SessionMetrics metrics = new SessionMetrics() {
            @Override
            public void onTurnResumeRegisterFailed() {
                failed[0]++;
            }
        };
        final TurnResumeLedger broken = new TurnResumeLedger() {
            @Override
            public void register(TurnResumeEntry entry) {
                throw new IllegalStateException("ledger down");
            }

            @Override
            public List<TurnResumeEntry> findDue(Instant now, int limit) {
                return List.of();
            }

            @Override
            public Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change) {
                return Optional.empty();
            }

            @Override
            public void remove(SessionId sessionId) {
            }
        };
        final TestManagerHarness harness = TestManagerHarness.builder().turnResumeLedger(broken).metrics(metrics)
                .build();
        try {
            final SessionId id = SessionId.of("resume-5");
            final TestLiveSession session = startTurn(harness, id);

            harness.manager().closeGracefully(Duration.ofMillis(100));

            assertThat(session.recordedInterrupts()).contains(InterruptReason.SYSTEM_SHUTDOWN);
            assertThat(failed[0]).isEqualTo(1);
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("without a ledger the shutdown behaves as before")
    void noLedgerNoRegistration() throws Exception {
        final TestManagerHarness harness = TestManagerHarness.builder().build();
        try {
            final SessionId id = SessionId.of("resume-6");
            final TestLiveSession session = startTurn(harness, id);

            harness.manager().closeGracefully(Duration.ofMillis(100));

            assertThat(session.recordedInterrupts()).contains(InterruptReason.SYSTEM_SHUTDOWN);
        } finally {
            harness.close();
        }
    }
}
