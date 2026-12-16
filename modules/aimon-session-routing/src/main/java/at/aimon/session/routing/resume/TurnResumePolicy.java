package at.aimon.session.routing.resume;

import java.time.Duration;
import java.util.Objects;

/**
 * How a {@link TurnResumer} continues turns a shutdown cut (design {@code docs/design/session/turn-resume.md} §7,
 * §8.2).
 *
 * <p>
 * <b>On by default.</b> Unlike {@code WakePolicy} — off unless given, an absent policy meaning no waking — this policy
 * has an explicit {@link #disabled()}, because the default is on and "switched off on purpose" needs a value of its
 * own. On is still not enough by itself: a stack resumes nothing until it is also given a durable
 * {@code TurnResumeLedger}.
 *
 * <p>
 * Immutable; thread-safe.
 */
public final class TurnResumePolicy {

    /** Default delay before the first sweep after start. */
    public static final Duration DEFAULT_INITIAL_DELAY = Duration.ofSeconds(5);
    /** Default interval between sweeps. */
    public static final Duration DEFAULT_SWEEP_INTERVAL = Duration.ofSeconds(30);
    /** Default number of entries one sweep looks at. */
    public static final int DEFAULT_BATCH_SIZE = 50;
    /** Default cap on resumes in a row. */
    public static final int DEFAULT_MAX_CHAIN = 2;
    /** Default age past which a cut turn is no longer resumed. */
    public static final Duration DEFAULT_MAX_AGE = Duration.ofMinutes(30);
    /** The longest {@code maxAge} allowed: shorter than the shared ledgers' one-day expiry of an entry. */
    public static final Duration MAX_MAX_AGE = Duration.ofHours(12);
    /** Default cap on submissions of one entry. */
    public static final int DEFAULT_MAX_ATTEMPTS = 5;
    /** Default delay before an entry is looked at again after a deferral. */
    public static final Duration DEFAULT_RETRY_DELAY = Duration.ofSeconds(30);
    /** Default time a node holds an entry it is working on. */
    public static final Duration DEFAULT_CLAIM_TTL = Duration.ofMinutes(2);

    private static final TurnResumePolicy DISABLED = builder().enabled(false).build();

    private final boolean enabled;
    private final Duration initialDelay;
    private final Duration sweepInterval;
    private final int batchSize;
    private final int maxChain;
    private final Duration maxAge;
    private final int maxAttempts;
    private final Duration retryDelay;
    private final Duration claimTtl;

    private TurnResumePolicy(Builder b) {
        this.enabled = b.enabled;
        this.initialDelay = requireNotNegative(b.initialDelay, "initialDelay");
        this.sweepInterval = requirePositive(b.sweepInterval, "sweepInterval");
        this.batchSize = requirePositive(b.batchSize, "batchSize");
        this.maxChain = requirePositive(b.maxChain, "maxChain");
        this.maxAge = requirePositive(b.maxAge, "maxAge");
        // The shared ledgers expire an entry a day after its last write. An age bound past that would let an entry
        // vanish on Redis or Mongo while it would still be resumed on Postgres.
        if (maxAge.compareTo(MAX_MAX_AGE) > 0) {
            throw new IllegalArgumentException("maxAge must not exceed " + MAX_MAX_AGE + ": " + maxAge);
        }
        this.maxAttempts = requirePositive(b.maxAttempts, "maxAttempts");
        this.retryDelay = requirePositive(b.retryDelay, "retryDelay");
        this.claimTtl = requirePositive(b.claimTtl, "claimTtl");
    }

    private static Duration requireNotNegative(Duration value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isNegative()) {
            throw new IllegalArgumentException(name + " must not be negative: " + value);
        }
        return value;
    }

    private static Duration requirePositive(Duration value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isNegative() || value.isZero()) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
        return value;
    }

    private static int requirePositive(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
        return value;
    }

    /**
     * @return the default policy: on, with the defaults of design §7
     */
    public static TurnResumePolicy defaults() {
        return builder().build();
    }

    /**
     * @return a policy that resumes nothing
     */
    public static TurnResumePolicy disabled() {
        return DISABLED;
    }

    /**
     * @return a builder with the defaults
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * @return whether turns are resumed at all
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * @return the delay before the first sweep after start
     */
    public Duration getInitialDelay() {
        return initialDelay;
    }

    /**
     * @return the interval between sweeps
     */
    public Duration getSweepInterval() {
        return sweepInterval;
    }

    /**
     * @return how many due entries one sweep looks at
     */
    public int getBatchSize() {
        return batchSize;
    }

    /**
     * @return how many resumes in a row are allowed; the turn a resume would continue must have been a resume fewer
     *         times than this
     */
    public int getMaxChain() {
        return maxChain;
    }

    /**
     * @return the age past which a cut turn is no longer resumed
     */
    public Duration getMaxAge() {
        return maxAge;
    }

    /**
     * @return how many times one entry is submitted before it is given up
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * @return the delay before a deferred entry is looked at again
     */
    public Duration getRetryDelay() {
        return retryDelay;
    }

    /**
     * @return how long a node holds an entry it is working on before others may take it
     */
    public Duration getClaimTtl() {
        return claimTtl;
    }

    @Override
    public String toString() {
        return enabled
                ? "TurnResumePolicy{maxChain=" + maxChain + ", maxAge=" + maxAge + ", maxAttempts=" + maxAttempts
                        + ", sweepInterval=" + sweepInterval + "}"
                : "TurnResumePolicy{disabled}";
    }

    /** Builder for {@link TurnResumePolicy}. Not thread-safe. */
    public static final class Builder {
        private boolean enabled = true;
        private Duration initialDelay = DEFAULT_INITIAL_DELAY;
        private Duration sweepInterval = DEFAULT_SWEEP_INTERVAL;
        private int batchSize = DEFAULT_BATCH_SIZE;
        private int maxChain = DEFAULT_MAX_CHAIN;
        private Duration maxAge = DEFAULT_MAX_AGE;
        private int maxAttempts = DEFAULT_MAX_ATTEMPTS;
        private Duration retryDelay = DEFAULT_RETRY_DELAY;
        private Duration claimTtl = DEFAULT_CLAIM_TTL;

        private Builder() {
        }

        /**
         * @param v
         *            whether turns are resumed (default true)
         * @return this builder
         */
        public Builder enabled(boolean v) {
            this.enabled = v;
            return this;
        }

        /**
         * @param v
         *            the delay before the first sweep (must not be negative)
         * @return this builder
         */
        public Builder initialDelay(Duration v) {
            this.initialDelay = v;
            return this;
        }

        /**
         * @param v
         *            the interval between sweeps (must be positive)
         * @return this builder
         */
        public Builder sweepInterval(Duration v) {
            this.sweepInterval = v;
            return this;
        }

        /**
         * @param v
         *            entries per sweep (must be positive)
         * @return this builder
         */
        public Builder batchSize(int v) {
            this.batchSize = v;
            return this;
        }

        /**
         * @param v
         *            resumes in a row (must be positive)
         * @return this builder
         */
        public Builder maxChain(int v) {
            this.maxChain = v;
            return this;
        }

        /**
         * @param v
         *            the age past which a cut turn is not resumed (must be positive, at most {@link #MAX_MAX_AGE})
         * @return this builder
         */
        public Builder maxAge(Duration v) {
            this.maxAge = v;
            return this;
        }

        /**
         * @param v
         *            submissions per entry (must be positive)
         * @return this builder
         */
        public Builder maxAttempts(int v) {
            this.maxAttempts = v;
            return this;
        }

        /**
         * @param v
         *            the delay before a deferred entry is looked at again (must be positive)
         * @return this builder
         */
        public Builder retryDelay(Duration v) {
            this.retryDelay = v;
            return this;
        }

        /**
         * @param v
         *            how long a node holds an entry (must be positive)
         * @return this builder
         */
        public Builder claimTtl(Duration v) {
            this.claimTtl = v;
            return this;
        }

        /**
         * @return the policy
         * @throws IllegalArgumentException
         *             if a value is out of range
         */
        public TurnResumePolicy build() {
            return new TurnResumePolicy(this);
        }
    }
}
