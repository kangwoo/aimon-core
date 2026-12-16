package at.aimon.core.agent.session.transcript;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import at.aimon.core.agent.SubmitOptions;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.llm.ToolUse;

/**
 * The turn that began and has not completed — what a resumer needs to continue a turn a shutdown cut (design
 * {@code docs/design/session/turn-resume.md} §3.1).
 *
 * <p>
 * <b>Not the rewind point.</b> A {@link SessionRewindPoint} is an address in the log: every reader of it takes
 * "present" to mean "the log can be cut there", and the codec checks its position before anything else. This record
 * has no position, and its lifetime differs: in-place compaction drops the point — the entries it addressed are gone —
 * but the turn it belonged to is still the one that was cut. Kept apart, and written under its own field, a build that
 * predates it reads the document as before.
 *
 * <p>
 * <b>Lifecycle</b> (owned by {@link TranscriptBuffer}): created when a turn begins, with a fresh
 * {@linkplain #getTurnToken() token} and the turn's {@link SubmitOptions}; cleared when it ends any way but
 * interrupted; given its {@linkplain #getInterruptReason() reason} when it ends interrupted; kept by
 * {@code replaceWith}; cleared by a rewind, which takes the turn back out.
 *
 * <p>
 * Immutable and therefore thread-safe.
 */
public final class SessionOpenTurn {

    private final String turnToken;
    private final SubmitOptions submitOptions;
    private final InterruptReason interruptReason;
    private final List<ToolUse> inFlightToolUses;

    private SessionOpenTurn(Builder b) {
        this.turnToken = Objects.requireNonNull(b.turnToken, "turnToken cannot be null");
        if (turnToken.isBlank()) {
            throw new IllegalArgumentException("turnToken cannot be blank");
        }
        this.submitOptions = Objects.requireNonNull(b.submitOptions, "submitOptions cannot be null");
        this.interruptReason = b.interruptReason;
        this.inFlightToolUses = List
                .copyOf(Objects.requireNonNull(b.inFlightToolUses, "inFlightToolUses cannot be null"));
    }

    /**
     * Opens a turn with a fresh token.
     *
     * @param submitOptions
     *            the options the turn was submitted with (must not be null)
     * @return the open turn (never null)
     */
    public static SessionOpenTurn begin(SubmitOptions submitOptions) {
        return builder().turnToken(UUID.randomUUID().toString()).submitOptions(submitOptions).build();
    }

    /**
     * @return a new builder; {@code submitOptions} defaults to {@link SubmitOptions#empty()}
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * @return a builder holding this record's values
     */
    public Builder toBuilder() {
        return new Builder().turnToken(turnToken).submitOptions(submitOptions).interruptReason(interruptReason)
                .inFlightToolUses(inFlightToolUses);
    }

    /**
     * Returns the name of this turn. A seq would not do — a turn begun at the same place after a rewind shares it —
     * nor would the input, which a user can repeat.
     *
     * @return the token (never null or blank)
     */
    public String getTurnToken() {
        return turnToken;
    }

    /**
     * @return the options the turn was submitted with (never null)
     */
    public SubmitOptions getSubmitOptions() {
        return submitOptions;
    }

    /**
     * Returns why the turn was interrupted, once it ended so. Empty while it runs — and for a turn whose process died
     * before its end-of-turn bookkeeping ran.
     *
     * @return the reason, if recorded
     */
    public Optional<InterruptReason> getInterruptReason() {
        return Optional.ofNullable(interruptReason);
    }

    /**
     * Returns the tool calls of the iteration running when this was written: recorded before they execute and
     * cleared once their messages are committed, because the executor commits an iteration's assistant message only
     * after its tools returned (design §3.2).
     *
     * @return the calls, empty when none is running (never null)
     */
    public List<ToolUse> getInFlightToolUses() {
        return inFlightToolUses;
    }

    /**
     * @param reason
     *            the reason (null to clear)
     * @return this record with the reason replaced (never null)
     */
    public SessionOpenTurn withInterruptReason(InterruptReason reason) {
        return Objects.equals(interruptReason, reason) ? this : toBuilder().interruptReason(reason).build();
    }

    /**
     * @param toolUses
     *            the calls now running (must not be null; empty when none is)
     * @return this record with the calls replaced (never null)
     */
    public SessionOpenTurn withInFlightToolUses(List<ToolUse> toolUses) {
        return inFlightToolUses.equals(toolUses) ? this : toBuilder().inFlightToolUses(toolUses).build();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SessionOpenTurn other)) {
            return false;
        }
        return turnToken.equals(other.turnToken) && submitOptions.equals(other.submitOptions)
                && interruptReason == other.interruptReason && inFlightToolUses.equals(other.inFlightToolUses);
    }

    @Override
    public int hashCode() {
        return Objects.hash(turnToken, submitOptions, interruptReason, inFlightToolUses);
    }

    @Override
    public String toString() {
        return "SessionOpenTurn{turnToken=" + turnToken
                + (interruptReason != null ? ", interrupted=" + interruptReason : "")
                + (inFlightToolUses.isEmpty() ? "" : ", inFlight=" + inFlightToolUses.size()) + "}";
    }

    /** Builder for {@link SessionOpenTurn}. Not thread-safe. */
    public static final class Builder {
        private String turnToken;
        private SubmitOptions submitOptions = SubmitOptions.empty();
        private InterruptReason interruptReason;
        private List<ToolUse> inFlightToolUses = List.of();

        private Builder() {
        }

        /**
         * @param v
         *            the token (required)
         * @return this builder
         */
        public Builder turnToken(String v) {
            this.turnToken = v;
            return this;
        }

        /**
         * @param v
         *            the submit options (must not be null)
         * @return this builder
         */
        public Builder submitOptions(SubmitOptions v) {
            this.submitOptions = v;
            return this;
        }

        /**
         * @param v
         *            the interrupt reason, or null for none
         * @return this builder
         */
        public Builder interruptReason(InterruptReason v) {
            this.interruptReason = v;
            return this;
        }

        /**
         * @param v
         *            the in-flight tool calls (must not be null)
         * @return this builder
         */
        public Builder inFlightToolUses(List<ToolUse> v) {
            this.inFlightToolUses = v;
            return this;
        }

        /**
         * @return the record (never null)
         */
        public SessionOpenTurn build() {
            return new SessionOpenTurn(this);
        }
    }
}
