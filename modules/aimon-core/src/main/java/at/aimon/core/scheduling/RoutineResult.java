/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import at.aimon.core.agent.interrupt.InterruptReason;

/**
 * Represents the result of executing a complete routine.
 *
 * <p>
 * A run ends one of three ways, and the third is not a flavour of the second: it {@link #isSuccess() succeeded}, it
 * failed on a step, or it was {@link #isCancelled() cancelled} before it could finish. A cancelled run reports
 * {@code isSuccess() == false} like a failure does &mdash; there is no completed routine to hand back &mdash; but it
 * carries an {@link #getInterruptReason() interrupt reason} instead of a fault, and callers that distinguish "this
 * task is broken" from "somebody stopped it" must read that rather than the success flag.
 *
 * <p>
 * A fourth ending is neither: the run was {@link #isHalted() halted} by a step whose tool reported that the work now
 * waits on something outside the run (a human approval, say). The run ended normally and early; no step failed and
 * nobody stopped it. Like a cancelled run it reports {@code isSuccess() == false}, and carries a
 * {@link #getHaltReason() halt reason} instead of a fault.
 *
 * <p>
 * A fifth ending is {@link #isDegraded() degraded}: the run went through every step, but one or more steps that
 * declared {@link RoutineStep#isContinueOnFailure()} failed on the way. It reports {@code isSuccess() == false}, since
 * a step did not do what it was asked, and its {@link #getErrorMessage() error message} names the first tolerated
 * failure. It is kept apart from a failure that stopped the run: what an operator needs to know there is that the steps
 * after the broken one did not run, and here they did.
 */
public final class RoutineResult {

    private final ScheduledTaskId taskId;
    private final boolean success;
    private final List<StepResult> stepResults;
    private final String errorMessage;
    private final InterruptReason interruptReason;
    private final String haltReason;
    private final boolean degraded;
    private final Instant startedAt;
    private final Instant completedAt;

    private RoutineResult(Builder builder) {
        taskId = Objects.requireNonNull(builder.taskId, "Task ID cannot be null");
        success = builder.success;
        stepResults = builder.stepResults != null ? List.copyOf(builder.stepResults) : List.of();
        errorMessage = builder.errorMessage;
        interruptReason = builder.interruptReason;
        haltReason = builder.haltReason;
        degraded = builder.degraded;
        startedAt = builder.startedAt;
        completedAt = builder.completedAt;
    }

    /**
     * Creates a successful routine result.
     */
    public static RoutineResult success(ScheduledTaskId taskId, List<StepResult> stepResults, Instant startedAt,
            Instant completedAt) {
        return builder().taskId(taskId).success(true).stepResults(stepResults).startedAt(startedAt)
                .completedAt(completedAt).build();
    }

    /**
     * Creates a failed routine result.
     */
    public static RoutineResult failure(ScheduledTaskId taskId, List<StepResult> stepResults, String errorMessage,
            Instant startedAt, Instant completedAt) {
        return builder().taskId(taskId).success(false).stepResults(stepResults).errorMessage(errorMessage)
                .startedAt(startedAt).completedAt(completedAt).build();
    }

    /**
     * Creates a cancelled routine result &mdash; the run was interrupted before it could complete every step.
     *
     * <p>
     * {@code stepResults} holds the steps that had already been attempted; the steps after them were never started.
     *
     * @param taskId
     *            the task whose run was cancelled
     * @param stepResults
     *            results of the steps attempted before the interrupt landed
     * @param interruptReason
     *            why the run was interrupted (must not be null)
     * @param startedAt
     *            when the run started
     * @param completedAt
     *            when the run unwound
     * @return the cancelled result
     */
    public static RoutineResult cancelled(ScheduledTaskId taskId, List<StepResult> stepResults,
            InterruptReason interruptReason, Instant startedAt, Instant completedAt) {
        Objects.requireNonNull(interruptReason, "Interrupt reason cannot be null");
        return builder().taskId(taskId).success(false).stepResults(stepResults).interruptReason(interruptReason)
                .errorMessage("Routine cancelled: " + interruptReason).startedAt(startedAt).completedAt(completedAt)
                .build();
    }

    /**
     * Creates a halted routine result &mdash; a step's tool asked the run to stop after it, and it did.
     *
     * <p>
     * {@code stepResults} ends with the halted step; the steps after it were never started.
     *
     * @param taskId
     *            the task whose run halted
     * @param stepResults
     *            results of the steps attempted, the halted one last
     * @param haltReason
     *            the reason the halting step gave (must not be null)
     * @param startedAt
     *            when the run started
     * @param completedAt
     *            when the run ended
     * @return the halted result
     */
    public static RoutineResult halted(ScheduledTaskId taskId, List<StepResult> stepResults, String haltReason,
            Instant startedAt, Instant completedAt) {
        Objects.requireNonNull(haltReason, "Halt reason cannot be null");
        return builder().taskId(taskId).success(false).stepResults(stepResults).haltReason(haltReason)
                .startedAt(startedAt).completedAt(completedAt).build();
    }

    /**
     * Creates a degraded routine result &mdash; every step was attempted, and at least one tolerated failure happened.
     *
     * @param taskId
     *            the task whose run finished degraded
     * @param stepResults
     *            results of every step, the tolerated failures among them
     * @param errorMessage
     *            what went wrong, naming the first tolerated failure (must not be null)
     * @param startedAt
     *            when the run started
     * @param completedAt
     *            when the run ended
     * @return the degraded result
     */
    public static RoutineResult degraded(ScheduledTaskId taskId, List<StepResult> stepResults, String errorMessage,
            Instant startedAt, Instant completedAt) {
        Objects.requireNonNull(errorMessage, "Error message cannot be null");
        return builder().taskId(taskId).success(false).degraded(true).stepResults(stepResults)
                .errorMessage(errorMessage).startedAt(startedAt).completedAt(completedAt).build();
    }

    /** Builder를 생성한다. */
    public static Builder builder() {
        return new Builder();
    }

    public ScheduledTaskId getTaskId() {
        return taskId;
    }

    public boolean isSuccess() {
        return success;
    }

    public List<StepResult> getStepResults() {
        return stepResults;
    }

    public Optional<String> getErrorMessage() {
        return Optional.ofNullable(errorMessage);
    }

    /**
     * Reports whether this run was cancelled rather than completed or failed on its own.
     *
     * @return {@code true} if an interrupt ended the run
     */
    public boolean isCancelled() {
        return interruptReason != null;
    }

    /**
     * @return why the run was interrupted, or empty if it was not
     */
    public Optional<InterruptReason> getInterruptReason() {
        return Optional.ofNullable(interruptReason);
    }

    /**
     * Reports whether a step halted this run: it ended early and normally, at a step whose work waits on something
     * outside the run.
     *
     * @return {@code true} if the run halted
     */
    public boolean isHalted() {
        return haltReason != null;
    }

    /**
     * Returns why a step halted this run.
     *
     * @return the halt reason, or empty if the run did not halt
     */
    public Optional<String> getHaltReason() {
        return Optional.ofNullable(haltReason);
    }

    /**
     * Reports whether this run went through every step with at least one tolerated failure (see
     * {@link RoutineStep#isContinueOnFailure()}).
     *
     * @return {@code true} if the run finished degraded
     */
    public boolean isDegraded() {
        return degraded;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    /** 실행 소요 시간을 반환한다. */
    public Duration getDuration() {
        if (startedAt != null && completedAt != null) {
            return Duration.between(startedAt, completedAt);
        }
        return Duration.ZERO;
    }

    public int getCompletedStepCount() {
        return (int) stepResults.stream().filter(StepResult::isSuccess).count();
    }

    public int getTotalStepCount() {
        return stepResults.size();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        final RoutineResult that = (RoutineResult) o;
        return success == that.success && taskId.equals(that.taskId) && stepResults.equals(that.stepResults)
                && Objects.equals(errorMessage, that.errorMessage)
                && Objects.equals(interruptReason, that.interruptReason) && Objects.equals(haltReason, that.haltReason)
                && degraded == that.degraded && Objects.equals(startedAt, that.startedAt)
                && Objects.equals(completedAt, that.completedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(taskId, success, stepResults, errorMessage, interruptReason, haltReason, degraded,
                startedAt, completedAt);
    }

    @Override
    public String toString() {
        return "RoutineResult{taskId='" + taskId + "', success=" + success + ", steps=" + getCompletedStepCount() + '/'
                + getTotalStepCount() + (interruptReason != null ? ", cancelled=" + interruptReason : "")
                + (haltReason != null ? ", halted='" + haltReason + "'" : "") + (degraded ? ", degraded" : "")
                + ", duration=" + getDuration() + '}';
    }

    /**
     * Builder for {@link RoutineResult}.
     */
    public static final class Builder {

        private ScheduledTaskId taskId;
        private boolean success;
        private List<StepResult> stepResults = new ArrayList<>();
        private String errorMessage;
        private InterruptReason interruptReason;
        private String haltReason;
        private boolean degraded;
        private Instant startedAt;
        private Instant completedAt;

        private Builder() {
        }

        /** 태스크 ID를 설정한다. */
        public Builder taskId(ScheduledTaskId taskId) {
            this.taskId = taskId;
            return this;
        }

        /** 성공 여부를 설정한다. */
        public Builder success(boolean success) {
            this.success = success;
            return this;
        }

        /** 단계 결과 목록을 설정한다. */
        public Builder stepResults(List<StepResult> stepResults) {
            this.stepResults = stepResults != null ? new ArrayList<>(stepResults) : new ArrayList<>();
            return this;
        }

        /** 단계 결과를 추가한다. */
        public Builder addStepResult(StepResult stepResult) {
            stepResults.add(stepResult);
            return this;
        }

        /** 에러 메시지를 설정한다. */
        public Builder errorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
            return this;
        }

        /** 중단 사유를 설정한다. 설정하면 결과가 취소된 실행으로 표시된다. */
        public Builder interruptReason(InterruptReason interruptReason) {
            this.interruptReason = interruptReason;
            return this;
        }

        /**
         * 루틴 중단 사유를 설정한다. 설정하면 결과가 중단(halted)된 실행으로 표시된다.
         *
         * @param haltReason
         *            중단 사유 (중단되지 않았으면 null)
         * @return 이 빌더
         */
        public Builder haltReason(String haltReason) {
            this.haltReason = haltReason;
            return this;
        }

        /**
         * Marks the result degraded (see {@link RoutineResult#isDegraded()}).
         *
         * @param degraded
         *            whether every step was attempted with at least one tolerated failure
         * @return this builder
         */
        public Builder degraded(boolean degraded) {
            this.degraded = degraded;
            return this;
        }

        /** 시작 시각을 설정한다. */
        public Builder startedAt(Instant startedAt) {
            this.startedAt = startedAt;
            return this;
        }

        /** 완료 시각을 설정한다. */
        public Builder completedAt(Instant completedAt) {
            this.completedAt = completedAt;
            return this;
        }

        /** RoutineResult를 생성한다. */
        public RoutineResult build() {
            return new RoutineResult(this);
        }
    }
}
