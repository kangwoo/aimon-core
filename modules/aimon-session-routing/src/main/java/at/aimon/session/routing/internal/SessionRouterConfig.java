package at.aimon.session.routing.internal;

import java.time.Duration;
import java.util.List;

import at.aimon.core.agent.session.SessionLifecycleListener;
import at.aimon.core.agent.session.idempotency.IdempotencyStore;
import at.aimon.core.agent.session.inbox.SessionInbox;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.core.agent.session.signal.SessionSignalBus;
import at.aimon.core.agent.session.store.SessionLogSegmentStore;
import at.aimon.core.agent.session.store.SessionStore;
import at.aimon.core.skill.policy.session.SessionApprovalStore;
import at.aimon.session.routing.admission.TurnAdmission;
import at.aimon.session.routing.metrics.SessionMetrics;

/**
 * Immutable holder grouping the shared collaborators the two {@link DefaultSessionRouter} constructors take
 * APART from the session source (the {@code LiveSessionOpener} / {@code LiveSessionFactory}).
 *
 * <p>
 * Internal to the module; constructed by {@link at.aimon.session.routing.builder.SessionRouterBuilder}. Field
 * semantics and validation are unchanged from the previous flat constructor argument list.
 */
public final class SessionRouterConfig {

    private final SessionStore store;
    private final SessionSignalBus signalBus;
    private final SessionInbox inbox;
    private final IdempotencyStore idempotencyStore;
    private final String nodeId;
    private final Duration idleTtl;
    private final int maxCachedSessions;
    private final Duration lockLease;
    private final Duration lockExtendInterval;
    private final Duration statusHeartbeatInterval;
    private final Duration holderLossSweepInterval;
    private final Duration idempotencyPrimaryTtl;
    private final Duration idempotencySecondaryTtl;
    private final Duration idempotencyForwardTtl;
    private final Duration releaseInterruptTimeout;
    private final Duration relayCloseDrainTimeout;
    private final SessionMetrics metrics;
    private final SessionApprovalStore sessionApprovalStore;
    private final SessionLogSegmentStore segmentStore;
    private final List<SessionLifecycleListener> lifecycleListeners;
    private final TurnAdmission turnAdmission;
    private final TurnResumeLedger turnResumeLedger;
    private final boolean forwardSubmitsWhileDraining;

    private SessionRouterConfig(Builder builder) {
        this.store = builder.store;
        this.signalBus = builder.signalBus;
        this.inbox = builder.inbox;
        this.idempotencyStore = builder.idempotencyStore;
        this.nodeId = builder.nodeId;
        this.idleTtl = builder.idleTtl;
        this.maxCachedSessions = builder.maxCachedSessions;
        this.lockLease = builder.lockLease;
        this.lockExtendInterval = builder.lockExtendInterval;
        this.statusHeartbeatInterval = builder.statusHeartbeatInterval;
        this.holderLossSweepInterval = builder.holderLossSweepInterval;
        this.idempotencyPrimaryTtl = builder.idempotencyPrimaryTtl;
        this.idempotencySecondaryTtl = builder.idempotencySecondaryTtl;
        this.idempotencyForwardTtl = builder.idempotencyForwardTtl;
        this.releaseInterruptTimeout = builder.releaseInterruptTimeout;
        this.relayCloseDrainTimeout = builder.relayCloseDrainTimeout;
        this.metrics = builder.metrics;
        this.sessionApprovalStore = builder.sessionApprovalStore;
        this.segmentStore = builder.segmentStore;
        this.lifecycleListeners = builder.lifecycleListeners == null
                ? List.of()
                : List.copyOf(builder.lifecycleListeners);
        this.turnAdmission = builder.turnAdmission == null ? TurnAdmission.alwaysAdmit() : builder.turnAdmission;
        this.turnResumeLedger = builder.turnResumeLedger;
        this.forwardSubmitsWhileDraining = builder.forwardSubmitsWhileDraining;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * The single door to session state: holder election, the durable record, and the agent binding.
     *
     * <p>
     * One store per manager. Two managers in one JVM must not share one — the store remembers which leases the local
     * node holds, and sharing it would make each manager see the other's leases as its own.
     *
     * @return the session store
     */
    public SessionStore store() {
        return store;
    }

    public SessionSignalBus signalBus() {
        return signalBus;
    }

    public SessionInbox inbox() {
        return inbox;
    }

    public IdempotencyStore idempotencyStore() {
        return idempotencyStore;
    }

    public String nodeId() {
        return nodeId;
    }

    public Duration idleTtl() {
        return idleTtl;
    }

    public int maxCachedSessions() {
        return maxCachedSessions;
    }

    public Duration lockLease() {
        return lockLease;
    }

    public Duration lockExtendInterval() {
        return lockExtendInterval;
    }

    /**
     * Cadence of the holder-side {@code STATUS} heartbeat. Independent of {@link #lockExtendInterval()} — it was an
     * alias of it until the two decisions were separated, so a deployment that tuned one no longer moves the other.
     *
     * @return the heartbeat cadence
     */
    public Duration statusHeartbeatInterval() {
        return statusHeartbeatInterval;
    }

    public Duration holderLossSweepInterval() {
        return holderLossSweepInterval;
    }

    public Duration idempotencyPrimaryTtl() {
        return idempotencyPrimaryTtl;
    }

    public Duration idempotencySecondaryTtl() {
        return idempotencySecondaryTtl;
    }

    /**
     * How long a key stays reserved after its submit lost the lock and forwarded the turn to the inbox. Covers the
     * expected inbox wait rather than a lease length — nobody touches the entry while it is queued.
     *
     * @return the forward-reservation TTL
     */
    public Duration idempotencyForwardTtl() {
        return idempotencyForwardTtl;
    }

    public Duration releaseInterruptTimeout() {
        return releaseInterruptTimeout;
    }

    /**
     * How long the end of a turn waits for its {@code EVENT} frames to reach the signal bus.
     *
     * @return the relay's close-drain timeout
     */
    public Duration relayCloseDrainTimeout() {
        return relayCloseDrainTimeout;
    }

    public SessionMetrics metrics() {
        return metrics;
    }

    /**
     * The session-scoped skill approval store to purge when a session is released or deleted, or {@code null}
     * when the deployment does not cache approvals per session.
     *
     * @return the store, or {@code null}
     */
    public SessionApprovalStore sessionApprovalStore() {
        return sessionApprovalStore;
    }

    /**
     * The store holding the sealed segments of session logs, whose segments a session delete removes after the record,
     * or {@code null} when the deployment seals nothing.
     *
     * @return the store, or {@code null}
     */
    public SessionLogSegmentStore segmentStore() {
        return segmentStore;
    }

    /**
     * The listeners a session delete notifies once the record is gone, in registration order.
     *
     * @return the listeners (never null, may be empty, immutable)
     */
    public List<SessionLifecycleListener> lifecycleListeners() {
        return lifecycleListeners;
    }

    /**
     * The node-local gate consulted before a pass starts here (routing.md §8.4).
     *
     * @return the gate (never null; {@link TurnAdmission#alwaysAdmit()} when none was configured)
     */
    public TurnAdmission turnAdmission() {
        return turnAdmission;
    }

    /**
     * Where a forced shutdown records the turns it cuts, for a resumer to continue (turn-resume design §5.2).
     *
     * @return the ledger, or {@code null} when turns are not resumed
     */
    public TurnResumeLedger turnResumeLedger() {
        return turnResumeLedger;
    }

    /**
     * What a draining node does with a submit it will not run: {@code true} delivers it to the shared inbox for a peer
     * to collect (the {@code DISTRIBUTED} answer), {@code false} refuses it with
     * {@link at.aimon.session.routing.exception.NodeDrainingException} (the {@code SINGLE_NODE} answer, where no peer
     * exists). Defaults to {@code true}.
     *
     * @return whether submits are forwarded while draining
     */
    public boolean forwardSubmitsWhileDraining() {
        return forwardSubmitsWhileDraining;
    }

    public static final class Builder {

        private SessionStore store;
        private SessionSignalBus signalBus;
        private SessionInbox inbox;
        private IdempotencyStore idempotencyStore;
        private String nodeId;
        private Duration idleTtl;
        private int maxCachedSessions;
        private Duration lockLease;
        private Duration lockExtendInterval;
        private Duration statusHeartbeatInterval;
        private Duration holderLossSweepInterval;
        private Duration idempotencyPrimaryTtl;
        private Duration idempotencySecondaryTtl;
        private Duration idempotencyForwardTtl;
        private Duration releaseInterruptTimeout;
        private Duration relayCloseDrainTimeout = SessionEventRelay.DEFAULT_CLOSE_DRAIN_TIMEOUT;
        private SessionMetrics metrics;
        private SessionApprovalStore sessionApprovalStore;
        private SessionLogSegmentStore segmentStore;
        private List<SessionLifecycleListener> lifecycleListeners;
        private TurnAdmission turnAdmission;
        private TurnResumeLedger turnResumeLedger;
        private boolean forwardSubmitsWhileDraining = true;

        private Builder() {
        }

        public Builder store(SessionStore store) {
            this.store = store;
            return this;
        }

        public Builder signalBus(SessionSignalBus signalBus) {
            this.signalBus = signalBus;
            return this;
        }

        public Builder inbox(SessionInbox inbox) {
            this.inbox = inbox;
            return this;
        }

        public Builder idempotencyStore(IdempotencyStore idempotencyStore) {
            this.idempotencyStore = idempotencyStore;
            return this;
        }

        public Builder nodeId(String nodeId) {
            this.nodeId = nodeId;
            return this;
        }

        public Builder idleTtl(Duration idleTtl) {
            this.idleTtl = idleTtl;
            return this;
        }

        public Builder maxCachedSessions(int maxCachedSessions) {
            this.maxCachedSessions = maxCachedSessions;
            return this;
        }

        public Builder lockLease(Duration lockLease) {
            this.lockLease = lockLease;
            return this;
        }

        public Builder lockExtendInterval(Duration lockExtendInterval) {
            this.lockExtendInterval = lockExtendInterval;
            return this;
        }

        public Builder statusHeartbeatInterval(Duration statusHeartbeatInterval) {
            this.statusHeartbeatInterval = statusHeartbeatInterval;
            return this;
        }

        public Builder holderLossSweepInterval(Duration holderLossSweepInterval) {
            this.holderLossSweepInterval = holderLossSweepInterval;
            return this;
        }

        public Builder idempotencyPrimaryTtl(Duration idempotencyPrimaryTtl) {
            this.idempotencyPrimaryTtl = idempotencyPrimaryTtl;
            return this;
        }

        public Builder idempotencySecondaryTtl(Duration idempotencySecondaryTtl) {
            this.idempotencySecondaryTtl = idempotencySecondaryTtl;
            return this;
        }

        public Builder idempotencyForwardTtl(Duration idempotencyForwardTtl) {
            this.idempotencyForwardTtl = idempotencyForwardTtl;
            return this;
        }

        public Builder releaseInterruptTimeout(Duration releaseInterruptTimeout) {
            this.releaseInterruptTimeout = releaseInterruptTimeout;
            return this;
        }

        public Builder relayCloseDrainTimeout(Duration relayCloseDrainTimeout) {
            this.relayCloseDrainTimeout = relayCloseDrainTimeout;
            return this;
        }

        public Builder metrics(SessionMetrics metrics) {
            this.metrics = metrics;
            return this;
        }

        public Builder sessionApprovalStore(SessionApprovalStore sessionApprovalStore) {
            this.sessionApprovalStore = sessionApprovalStore;
            return this;
        }

        public Builder segmentStore(SessionLogSegmentStore segmentStore) {
            this.segmentStore = segmentStore;
            return this;
        }

        public Builder lifecycleListeners(List<SessionLifecycleListener> lifecycleListeners) {
            this.lifecycleListeners = lifecycleListeners;
            return this;
        }

        public Builder turnAdmission(TurnAdmission turnAdmission) {
            this.turnAdmission = turnAdmission;
            return this;
        }

        public Builder turnResumeLedger(TurnResumeLedger turnResumeLedger) {
            this.turnResumeLedger = turnResumeLedger;
            return this;
        }

        public Builder forwardSubmitsWhileDraining(boolean forwardSubmitsWhileDraining) {
            this.forwardSubmitsWhileDraining = forwardSubmitsWhileDraining;
            return this;
        }

        /**
         * Validates the lease timings and freezes the config.
         *
         * <p>
         * The checks live here rather than in {@code SessionRouterBuilder} alone because this is the one door
         * every construction path goes through — the fluent builder, the test harnesses, and any embedder holding the
         * internal type. The manager is what breaks when the invariant is violated, so the type it consumes is where
         * the violation has to be refused.
         *
         * @return the config (never null)
         * @throws IllegalStateException
         *             if a duration is non-positive, or if {@code lockExtendInterval >= lockLease}
         */
        public SessionRouterConfig build() {
            requirePositive(lockLease, "lockLease");
            requirePositive(lockExtendInterval, "lockExtendInterval");
            requirePositive(statusHeartbeatInterval, "statusHeartbeatInterval");
            // Documented on SessionRouterBuilder#lockLease since that builder existed, enforced nowhere until
            // now. An interval at or above the lease is not a slow configuration, it is a broken one: the renewer's
            // first tick fires after the lease it exists to extend has already expired, so every holder loses its
            // session on a timer and a peer is free to start a second turn on it.
            if (lockExtendInterval.compareTo(lockLease) >= 0) {
                throw new IllegalStateException(
                        "lockExtendInterval (" + lockExtendInterval + ") must be strictly less than lockLease ("
                                + lockLease + ") — otherwise the lease expires before the first renewal tick fires");
            }
            if (relayCloseDrainTimeout == null || relayCloseDrainTimeout.isNegative()) {
                throw new IllegalStateException(
                        "relayCloseDrainTimeout must not be null or negative, was: " + relayCloseDrainTimeout);
            }
            return new SessionRouterConfig(this);
        }

        private static void requirePositive(Duration value, String name) {
            if (value == null) {
                throw new IllegalStateException(name + " must not be null");
            }
            if (value.isZero() || value.isNegative()) {
                throw new IllegalStateException(name + " must be positive: " + value);
            }
        }
    }
}
