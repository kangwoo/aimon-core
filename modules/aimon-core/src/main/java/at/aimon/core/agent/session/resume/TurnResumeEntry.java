package at.aimon.core.agent.session.resume;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;

/**
 * One session whose turn a shutdown cut, waiting in a {@link TurnResumeLedger} to be continued (design
 * {@code docs/design/session/turn-resume.md} §5.1).
 *
 * <p>
 * <b>Generation.</b> {@link #getGeneration()} names this registration. A resumed turn that is itself cut by the next
 * shutdown makes the router register the same session again, replacing this entry; everything the resumer does to an
 * entry is therefore conditioned on the generation it read, so it never deletes or postpones a newer one.
 *
 * <p>
 * <b>Due time doubles as the claim.</b> {@link #getDueAt()} is when the entry should next be looked at. A node that
 * takes an entry moves it into the future by the claim TTL; while there it is invisible to every other node's
 * {@link TurnResumeLedger#findDue}, and it reappears if the node dies mid-way. One field keeps {@code findDue} a
 * single range query.
 *
 * <p>
 * Immutable; thread-safe. Built with {@link #builder()} or derived with {@link #toBuilder()}.
 */
public final class TurnResumeEntry {

    /** Where an entry stands. */
    public enum State {
        /** Waiting for a node to submit its resume turn. */
        PENDING,
        /**
         * A resume turn was submitted and its outcome is awaited. If the submitting node dies before it settles, the
         * entry is left to age out rather than submitted again: whether that turn ran is unknown.
         */
        SUBMITTED;

        /**
         * Reads a state another node wrote, without failing on one this build does not define. An unknown state reads
         * as {@link #SUBMITTED} — the entry then ages out instead of being submitted, the safe direction for a value
         * whose meaning is not known — so one entry from a newer build cannot stop every sweep that meets it.
         *
         * @param name
         *            the name as written by {@link #name()}; may be null
         * @return the state (never null)
         */
        public static State fromWireName(String name) {
            if (name != null) {
                try {
                    return valueOf(name);
                } catch (IllegalArgumentException e) {
                    // A newer build's state: fall through.
                }
            }
            return SUBMITTED;
        }
    }

    private final SessionId sessionId;
    private final String generation;
    private final String agentRef;
    private final String contextDiscriminator;
    private final InterruptReason reason;
    private final Instant interruptedAt;
    private final String interruptedBy;
    private final int attempts;
    private final State state;
    private final Instant dueAt;

    private TurnResumeEntry(Builder b) {
        this.sessionId = Objects.requireNonNull(b.sessionId, "sessionId must not be null");
        this.generation = requireText(b.generation, "generation");
        this.agentRef = requireText(b.agentRef, "agentRef");
        this.contextDiscriminator = b.contextDiscriminator;
        this.reason = Objects.requireNonNull(b.reason, "reason must not be null");
        this.interruptedAt = Objects.requireNonNull(b.interruptedAt, "interruptedAt must not be null");
        this.interruptedBy = b.interruptedBy;
        if (b.attempts < 0) {
            throw new IllegalArgumentException("attempts must not be negative: " + b.attempts);
        }
        this.attempts = b.attempts;
        this.state = Objects.requireNonNull(b.state, "state must not be null");
        this.dueAt = Objects.requireNonNull(b.dueAt, "dueAt must not be null");
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    /**
     * Starts a builder. {@link Builder#generation} defaults to a fresh random value, {@link Builder#state} to
     * {@link State#PENDING}, {@link Builder#attempts} to 0 and {@link Builder#dueAt} to {@code interruptedAt}.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * @return a builder holding this entry's values
     */
    public Builder toBuilder() {
        return new Builder().sessionId(sessionId).generation(generation).agentRef(agentRef)
                .contextDiscriminator(contextDiscriminator).reason(reason).interruptedAt(interruptedAt)
                .interruptedBy(interruptedBy).attempts(attempts).state(state).dueAt(dueAt);
    }

    /**
     * @return the session (never null)
     */
    public SessionId getSessionId() {
        return sessionId;
    }

    /**
     * @return this registration's name; every conditional change compares it (never null or blank)
     */
    public String getGeneration() {
        return generation;
    }

    /**
     * @return the agent the cut turn ran (never null or blank)
     */
    public String getAgentRef() {
        return agentRef;
    }

    /**
     * @return the runtime discriminator the cut turn ran under, if any — no record keeps it, so the entry carries it
     */
    public Optional<String> getContextDiscriminator() {
        return Optional.ofNullable(contextDiscriminator);
    }

    /**
     * @return why the turn was cut (never null)
     */
    public InterruptReason getReason() {
        return reason;
    }

    /**
     * @return when the turn was cut (never null)
     */
    public Instant getInterruptedAt() {
        return interruptedAt;
    }

    /**
     * @return the node that cut it, for observability
     */
    public Optional<String> getInterruptedBy() {
        return Optional.ofNullable(interruptedBy);
    }

    /**
     * @return how many times a resume turn was submitted for this entry (never negative)
     */
    public int getAttempts() {
        return attempts;
    }

    /**
     * @return where the entry stands (never null)
     */
    public State getState() {
        return state;
    }

    /**
     * @return when the entry should next be looked at; also the end of a node's claim (never null)
     */
    public Instant getDueAt() {
        return dueAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TurnResumeEntry other)) {
            return false;
        }
        return attempts == other.attempts && sessionId.equals(other.sessionId) && generation.equals(other.generation)
                && agentRef.equals(other.agentRef) && Objects.equals(contextDiscriminator, other.contextDiscriminator)
                && reason == other.reason && interruptedAt.equals(other.interruptedAt)
                && Objects.equals(interruptedBy, other.interruptedBy) && state == other.state
                && dueAt.equals(other.dueAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sessionId, generation, agentRef, contextDiscriminator, reason, interruptedAt, interruptedBy,
                attempts, state, dueAt);
    }

    @Override
    public String toString() {
        return "TurnResumeEntry{sessionId=" + sessionId + ", generation=" + generation + ", agentRef=" + agentRef
                + ", reason=" + reason + ", interruptedAt=" + interruptedAt + ", attempts=" + attempts + ", state="
                + state + ", dueAt=" + dueAt + "}";
    }

    /** Builder for {@link TurnResumeEntry}. Not thread-safe. */
    public static final class Builder {
        private SessionId sessionId;
        private String generation = UUID.randomUUID().toString();
        private String agentRef;
        private String contextDiscriminator;
        private InterruptReason reason;
        private Instant interruptedAt;
        private String interruptedBy;
        private int attempts;
        private State state = State.PENDING;
        private Instant dueAt;

        private Builder() {
        }

        /**
         * @param v
         *            the session (required)
         * @return this builder
         */
        public Builder sessionId(SessionId v) {
            this.sessionId = v;
            return this;
        }

        /**
         * @param v
         *            the registration's name (defaults to a random value)
         * @return this builder
         */
        public Builder generation(String v) {
            this.generation = v;
            return this;
        }

        /**
         * @param v
         *            the agent the cut turn ran (required)
         * @return this builder
         */
        public Builder agentRef(String v) {
            this.agentRef = v;
            return this;
        }

        /**
         * @param v
         *            the runtime discriminator, or null for none
         * @return this builder
         */
        public Builder contextDiscriminator(String v) {
            this.contextDiscriminator = v;
            return this;
        }

        /**
         * @param v
         *            why the turn was cut (required)
         * @return this builder
         */
        public Builder reason(InterruptReason v) {
            this.reason = v;
            return this;
        }

        /**
         * @param v
         *            when the turn was cut (required)
         * @return this builder
         */
        public Builder interruptedAt(Instant v) {
            this.interruptedAt = v;
            return this;
        }

        /**
         * @param v
         *            the node that cut it, or null
         * @return this builder
         */
        public Builder interruptedBy(String v) {
            this.interruptedBy = v;
            return this;
        }

        /**
         * @param v
         *            submissions so far (must not be negative)
         * @return this builder
         */
        public Builder attempts(int v) {
            this.attempts = v;
            return this;
        }

        /**
         * @param v
         *            the state (defaults to {@link State#PENDING})
         * @return this builder
         */
        public Builder state(State v) {
            this.state = v;
            return this;
        }

        /**
         * @param v
         *            when to look next (defaults to {@code interruptedAt})
         * @return this builder
         */
        public Builder dueAt(Instant v) {
            this.dueAt = v;
            return this;
        }

        /**
         * @return the entry
         * @throws NullPointerException
         *             if a required value is missing
         * @throws IllegalArgumentException
         *             if a value is out of range
         */
        public TurnResumeEntry build() {
            if (dueAt == null) {
                dueAt = interruptedAt;
            }
            return new TurnResumeEntry(this);
        }
    }
}
