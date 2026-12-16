package at.aimon.session.routing.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("TurnResumePolicy — on by default, validated")
class TurnResumePolicyTest {

    @Test
    @DisplayName("defaults are enabled and carry the documented values")
    void defaultsAreEnabled() {
        final TurnResumePolicy p = TurnResumePolicy.defaults();

        assertThat(p.isEnabled()).isTrue();
        assertThat(p.getInitialDelay()).isEqualTo(TurnResumePolicy.DEFAULT_INITIAL_DELAY);
        assertThat(p.getSweepInterval()).isEqualTo(TurnResumePolicy.DEFAULT_SWEEP_INTERVAL);
        assertThat(p.getBatchSize()).isEqualTo(TurnResumePolicy.DEFAULT_BATCH_SIZE);
        assertThat(p.getMaxChain()).isEqualTo(2);
        assertThat(p.getMaxAge()).isEqualTo(Duration.ofMinutes(30));
        assertThat(p.getMaxAttempts()).isEqualTo(5);
        assertThat(p.getRetryDelay()).isEqualTo(Duration.ofSeconds(30));
        assertThat(p.getClaimTtl()).isEqualTo(Duration.ofMinutes(2));
    }

    @Test
    @DisplayName("disabled() is not enabled and is a stable value")
    void disabledIsOff() {
        assertThat(TurnResumePolicy.disabled().isEnabled()).isFalse();
        assertThat(TurnResumePolicy.disabled()).isSameAs(TurnResumePolicy.disabled());
        assertThat(TurnResumePolicy.disabled().toString()).contains("disabled");
    }

    @Test
    @DisplayName("builder overrides are kept")
    void builderOverrides() {
        final TurnResumePolicy p = TurnResumePolicy.builder().maxChain(7).maxAttempts(3).batchSize(4)
                .maxAge(Duration.ofSeconds(9)).initialDelay(Duration.ZERO).build();

        assertThat(p.getMaxChain()).isEqualTo(7);
        assertThat(p.getMaxAttempts()).isEqualTo(3);
        assertThat(p.getBatchSize()).isEqualTo(4);
        assertThat(p.getMaxAge()).isEqualTo(Duration.ofSeconds(9));
        assertThat(p.getInitialDelay()).isZero();
    }

    @Test
    @DisplayName("non-positive counts and durations are rejected")
    void rejectsNonPositive() {
        assertThatThrownBy(() -> TurnResumePolicy.builder().maxChain(0).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().maxAttempts(-1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().batchSize(0).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().maxAge(Duration.ZERO).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().sweepInterval(Duration.ofSeconds(-1)).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().retryDelay(Duration.ZERO).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().claimTtl(Duration.ZERO).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a negative initial delay is rejected, zero is allowed, null is rejected")
    void initialDelayBounds() {
        assertThatThrownBy(() -> TurnResumePolicy.builder().initialDelay(Duration.ofSeconds(-1)).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnResumePolicy.builder().initialDelay(null).build())
                .isInstanceOf(NullPointerException.class);
        assertThat(TurnResumePolicy.builder().initialDelay(Duration.ZERO).build().getInitialDelay()).isZero();
    }

    @Test
    @DisplayName("maxAge past the shared ledgers' expiry is rejected; exactly that limit is accepted")
    void maxAgeIsCapped() {
        assertThat(TurnResumePolicy.builder().maxAge(Duration.ofHours(12)).build().getMaxAge())
                .isEqualTo(TurnResumePolicy.MAX_MAX_AGE).isEqualTo(Duration.ofHours(12));
        assertThatThrownBy(() -> TurnResumePolicy.builder().maxAge(Duration.ofHours(12).plusMillis(1)).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxAge");
        assertThatThrownBy(() -> TurnResumePolicy.builder().maxAge(Duration.ofDays(2)).build())
                .isInstanceOf(IllegalArgumentException.class);
    }
}
