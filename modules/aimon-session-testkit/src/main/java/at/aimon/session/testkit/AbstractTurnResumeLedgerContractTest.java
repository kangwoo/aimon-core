package at.aimon.session.testkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;

/**
 * The contract every {@link TurnResumeLedger} backend must honour (turn-resume design §5.1), written once and run
 * against each.
 *
 * <p>
 * What matters most: {@code update} is atomic and never creates, {@code register} replaces, and {@code findDue} answers
 * a single range query on the due time — earliest first, bounded, inclusive at {@code now}. A ledger that loses an
 * update lets two nodes resume one turn; one whose {@code update} creates resurrects an entry the resumer just settled.
 *
 * <p>
 * Subclasses return a ledger over an emptied backend from {@link #ledger()}; each test uses its own session ids.
 */
public abstract class AbstractTurnResumeLedgerContractTest {

    /** Millisecond-truncated: Mongo stores {@code Date}, which has no finer precision. */
    private static final Instant T0 = Instant.parse("2026-12-16T09:12:03.123Z");

    /**
     * @return the ledger under test, over an emptied backend
     */
    protected abstract TurnResumeLedger ledger();

    /**
     * A second ledger over the same backend, as another node would hold it. The concurrency test splits its writers
     * between the two.
     *
     * @return a second ledger over the backend {@link #ledger()} uses; the same one by default
     */
    protected TurnResumeLedger otherNodeLedger() {
        return ledger();
    }

    private static TurnResumeEntry entry(String session, Instant dueAt) {
        return TurnResumeEntry.builder().sessionId(SessionId.of(session)).agentRef("ops").contextDiscriminator("t1")
                .reason(InterruptReason.SYSTEM_SHUTDOWN).interruptedAt(T0).interruptedBy("node-a").dueAt(dueAt).build();
    }

    private List<TurnResumeEntry> due(Instant now, int limit, String prefix) {
        return ledger().findDue(now, limit).stream().filter(e -> e.getSessionId().value().startsWith(prefix)).toList();
    }

    @Test
    @DisplayName("every field of a registered entry reads back exactly")
    void registerRoundTrips() {
        final TurnResumeEntry written = entry("resume-roundtrip", T0).toBuilder().attempts(3)
                .state(TurnResumeEntry.State.SUBMITTED).build();

        ledger().register(written);

        assertThat(due(T0, 10, "resume-roundtrip")).containsExactly(written);
    }

    @Test
    @DisplayName("an entry without a discriminator or node reads back without them")
    void optionalFieldsRoundTrip() {
        final TurnResumeEntry written = TurnResumeEntry.builder().sessionId(SessionId.of("resume-bare")).agentRef("ops")
                .reason(InterruptReason.SYSTEM_SHUTDOWN).interruptedAt(T0).build();

        ledger().register(written);

        assertThat(due(T0, 10, "resume-bare")).containsExactly(written);
    }

    @Test
    @DisplayName("register replaces the session's entry — the later shutdown wins")
    void registerReplaces() {
        final TurnResumeEntry first = entry("resume-replace", T0);
        final TurnResumeEntry second = entry("resume-replace", T0.plusSeconds(5));

        ledger().register(first);
        ledger().register(second);

        assertThat(due(T0.plusSeconds(60), 10, "resume-replace")).containsExactly(second);
    }

    @Test
    @DisplayName("findDue returns entries due at or before now, earliest first, at most limit")
    void findDueIsARangeQuery() {
        ledger().register(entry("resume-due-b", T0.plusSeconds(20)));
        ledger().register(entry("resume-due-a", T0.plusSeconds(10)));
        ledger().register(entry("resume-due-c", T0.plusSeconds(30)));
        ledger().register(entry("resume-due-later", T0.plusSeconds(31)));

        final List<TurnResumeEntry> found = due(T0.plusSeconds(30), 10, "resume-due-");

        assertThat(found).extracting(e -> e.getSessionId().value()).containsExactly("resume-due-a", "resume-due-b",
                "resume-due-c");
        assertThat(ledger().findDue(T0.plusSeconds(30), 2)).hasSizeLessThanOrEqualTo(2);
        assertThat(due(T0.plusSeconds(9), 10, "resume-due-")).isEmpty();
    }

    @Test
    @DisplayName("moving the due time into the future hides the entry from findDue — the claim")
    void movingDueTimeClaims() {
        final SessionId session = SessionId.of("resume-claim");
        ledger().register(entry("resume-claim", T0));

        ledger().update(session, e -> e.toBuilder().dueAt(T0.plusSeconds(120)).build());

        assertThat(due(T0.plusSeconds(60), 10, "resume-claim")).isEmpty();
        assertThat(due(T0.plusSeconds(120), 10, "resume-claim")).hasSize(1);
    }

    @Test
    @DisplayName("update sees the current entry and stores what the change returns")
    void updateReplaces() {
        final SessionId session = SessionId.of("resume-update");
        final TurnResumeEntry written = entry("resume-update", T0);
        ledger().register(written);
        final List<TurnResumeEntry> seen = new ArrayList<>();

        final TurnResumeEntry stored = ledger().update(session, e -> {
            seen.add(e);
            return e.toBuilder().attempts(e.getAttempts() + 1).build();
        }).orElseThrow();

        assertThat(seen.get(seen.size() - 1)).isEqualTo(written);
        assertThat(stored.getAttempts()).isEqualTo(1);
        assertThat(due(T0, 10, "resume-update")).containsExactly(stored);
    }

    @Test
    @DisplayName("update never creates — with no entry nothing is stored and the change is not called")
    void updateDoesNotCreate() {
        final SessionId session = SessionId.of("resume-absent");
        final AtomicInteger calls = new AtomicInteger();

        assertThat(ledger().update(session, e -> {
            calls.incrementAndGet();
            return entry("resume-absent", T0);
        })).isEmpty();

        assertThat(calls).hasValue(0);
        assertThat(due(T0.plusSeconds(3600), 10, "resume-absent")).isEmpty();
    }

    @Test
    @DisplayName("an update that returns null removes the entry")
    void updateToNullRemoves() {
        final SessionId session = SessionId.of("resume-settle");
        ledger().register(entry("resume-settle", T0));

        assertThat(ledger().update(session, e -> null)).isEmpty();

        assertThat(due(T0.plusSeconds(3600), 10, "resume-settle")).isEmpty();
    }

    @Test
    @DisplayName("a conditional update leaves a newer generation alone")
    void conditionalUpdateKeepsNewerGeneration() {
        final SessionId session = SessionId.of("resume-generation");
        final TurnResumeEntry old = entry("resume-generation", T0);
        ledger().register(old);
        final TurnResumeEntry newer = entry("resume-generation", T0.plusSeconds(5));
        ledger().register(newer);

        ledger().update(session, e -> e.getGeneration().equals(old.getGeneration()) ? null : e);

        assertThat(due(T0.plusSeconds(60), 10, "resume-generation")).containsExactly(newer);
    }

    @Test
    @DisplayName("an update prepared against a deleted entry does not land on the entry registered after it")
    void staleUpdateDoesNotLandOnAReRegisteredEntry() throws Exception {
        final SessionId session = SessionId.of("resume-aba");
        final TurnResumeEntry a = entry("resume-aba", T0);
        ledger().register(a);
        final TurnResumeEntry b = entry("resume-aba", T0.plusSeconds(5));
        final AtomicBoolean first = new AtomicBoolean(true);
        final ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            ledger().update(session, e -> {
                if (first.compareAndSet(true, false)) {
                    // Another node deletes the entry and registers the next shutdown's while this change is prepared.
                    // A backend that locks the row holds the other node up until this update ends — it gets a moment,
                    // then the update goes on, and the outcome must be the same.
                    final CountDownLatch done = new CountDownLatch(1);
                    pool.submit(() -> {
                        otherNodeLedger().remove(session);
                        otherNodeLedger().register(b);
                        done.countDown();
                    });
                    try {
                        done.await(1, TimeUnit.SECONDS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                // What a resumer's change does: touch only the generation it holds.
                return e.getGeneration().equals(a.getGeneration())
                        ? e.toBuilder().attempts(e.getAttempts() + 1).build()
                        : e;
            });
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(due(T0.plusSeconds(60), 10, "resume-aba")).containsExactly(b);
    }

    @Test
    @DisplayName("an update that returns another session's entry is refused")
    void updateKeepsTheSession() {
        final SessionId session = SessionId.of("resume-same");
        ledger().register(entry("resume-same", T0));

        assertThatThrownBy(() -> ledger().update(session, e -> entry("resume-other", T0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("remove forgets one session and leaves the others")
    void removeForgetsOneSession() {
        ledger().register(entry("resume-rm-gone", T0));
        ledger().register(entry("resume-rm-kept", T0));

        ledger().remove(SessionId.of("resume-rm-gone"));
        ledger().remove(SessionId.of("resume-rm-never"));

        assertThat(due(T0, 10, "resume-rm-")).extracting(e -> e.getSessionId().value())
                .containsExactly("resume-rm-kept");
    }

    @Test
    @DisplayName("concurrent updates of one entry, from two nodes, lose nothing")
    void concurrentUpdatesAreAtomic() throws Exception {
        final SessionId session = SessionId.of("resume-concurrent");
        ledger().register(entry("resume-concurrent", T0));
        final int threads = 8;
        final int perThread = 25;
        final ExecutorService pool = Executors.newFixedThreadPool(threads);
        final CountDownLatch start = new CountDownLatch(1);
        try {
            final List<Future<?>> done = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final TurnResumeLedger node = t % 2 == 0 ? ledger() : otherNodeLedger();
                done.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        node.update(session, e -> e.toBuilder().attempts(e.getAttempts() + 1).build());
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : done) {
                f.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(due(T0, 10, "resume-concurrent").get(0).getAttempts()).isEqualTo(threads * perThread);
    }
}
