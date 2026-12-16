/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Represents the execution history of a scheduled task.
 */
public final class ScheduledTaskExecutionHistory {

    private final String id;
    private final ScheduledTaskId taskId;
    private final Status status;
    private final int completedSteps;
    private final int totalSteps;
    private final String errorMessage;
    private final boolean outcomeUnknown;
    private final Instant startedAt;
    private final Instant completedAt;

    private ScheduledTaskExecutionHistory(Builder builder) {
        id = Objects.requireNonNull(builder.id, "History ID cannot be null");
        taskId = Objects.requireNonNull(builder.taskId, "Task ID cannot be null");
        status = Objects.requireNonNull(builder.status, "Status cannot be null");
        completedSteps = builder.completedSteps;
        totalSteps = builder.totalSteps;
        errorMessage = builder.errorMessage;
        outcomeUnknown = builder.outcomeUnknown;
        startedAt = Objects.requireNonNull(builder.startedAt, "Started at cannot be null");
        completedAt = Objects.requireNonNull(builder.completedAt, "Completed at cannot be null");
    }

    /**
     * Creates a history record from a routine result.
     *
     * <p>
     * Cancellation is read before the step counts, because a cancelled run is not a partially failed one. Both stop
     * short of the last step, but only one of them says anything about the task: {@link Status#PARTIAL} invites a look
     * at the step that broke, and there is no such step here. Folding the two together would make a task that someone
     * stopped read, in its own history, exactly like a task that is failing intermittently.
     */
    public static ScheduledTaskExecutionHistory fromRoutineResult(String historyId, RoutineResult result) {
        final Status status;
        if (result.isSuccess()) {
            status = Status.SUCCESS;
        } else if (result.isHalted()) {
            status = Status.HALTED;
        } else if (result.isCancelled()) {
            status = Status.CANCELLED;
        } else if (result.isDegraded()) {
            status = Status.DEGRADED;
        } else if (result.getCompletedStepCount() > 0) {
            status = Status.PARTIAL;
        } else {
            status = Status.FAILURE;
        }

        return builder().id(historyId).taskId(result.getTaskId()).status(status)
                .completedSteps(result.getCompletedStepCount()).totalSteps(result.getTotalStepCount())
                .errorMessage(result.getErrorMessage().or(result::getHaltReason).orElse(null))
                .outcomeUnknown(result.getStepResults().stream().anyMatch(StepResult::isOutcomeUnknown))
                .startedAt(result.getStartedAt()).completedAt(result.getCompletedAt()).build();
    }

    /** Builder를 생성한다. */
    public static Builder builder() {
        return new Builder();
    }

    public String getId() {
        return id;
    }

    public ScheduledTaskId getTaskId() {
        return taskId;
    }

    public Status getStatus() {
        return status;
    }

    public int getCompletedSteps() {
        return completedSteps;
    }

    public int getTotalSteps() {
        return totalSteps;
    }

    public Optional<String> getErrorMessage() {
        return Optional.ofNullable(errorMessage);
    }

    /**
     * Whether a step of this run ended with its effect unknown ({@link StepResult#isOutcomeUnknown()}): its last
     * attempt timed out, so the tool may have done its work after all. The run is still recorded as failed; this says
     * that "failed" does not prove nothing happened.
     *
     * @return {@code true} if a step's effect is unknown
     */
    public boolean isOutcomeUnknown() {
        return outcomeUnknown;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Duration getDuration() {
        return Duration.between(startedAt, completedAt);
    }

    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        final ScheduledTaskExecutionHistory that = (ScheduledTaskExecutionHistory) o;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "ScheduledTaskExecutionHistory{id='" + id + "', taskId='" + taskId + "', status=" + status + ", steps="
                + completedSteps + '/' + totalSteps + ", duration=" + getDuration()
                + (outcomeUnknown ? ", outcomeUnknown=true" : "") + '}';
    }

    /**
     * Execution status.
     *
     * <p>
     * {@code CANCELLED} is not a kind of failure. A run that was interrupted &mdash; by its owner cancelling the task,
     * or by the host shutting down &mdash; carries no fault to attribute to the task, so it is kept apart from
     * {@code FAILURE} and {@code PARTIAL}, which both mean a step did not do what it was asked.
     *
     * <p>
     * {@code HALTED} is not a failure either. A step's tool reported that its work waits on something outside the run
     * (a human approval, say), and the run stopped there on purpose; the record's error message carries the reason the
     * tool gave. A durable history store that maps this enum by name has to accept the new constant.
     */
    public enum Status {
        SUCCESS, FAILURE, PARTIAL, CANCELLED,

        /** A step halted the run on purpose; its work waits on something outside the run. */
        HALTED,

        /**
         * Every step was attempted, and at least one that declared {@link RoutineStep#isContinueOnFailure()} failed.
         * Unlike {@code PARTIAL}, the steps after the broken one ran. A durable history store that maps this enum by
         * name has to accept the new constant.
         */
        DEGRADED
    }

    /**
     * Builder for {@link ScheduledTaskExecutionHistory}.
     */
    public static final class Builder {

        private String id;
        private ScheduledTaskId taskId;
        private Status status;
        private int completedSteps;
        private int totalSteps;
        private String errorMessage;
        private boolean outcomeUnknown;
        private Instant startedAt;
        private Instant completedAt;

        private Builder() {
        }

        /** 이력 ID를 설정한다. */
        public Builder id(String id) {
            this.id = id;
            return this;
        }

        /** 태스크 ID를 설정한다. */
        public Builder taskId(ScheduledTaskId taskId) {
            this.taskId = taskId;
            return this;
        }

        /** 실행 상태를 설정한다. */
        public Builder status(Status status) {
            this.status = status;
            return this;
        }

        /** 완료된 단계 수를 설정한다. */
        public Builder completedSteps(int completedSteps) {
            this.completedSteps = completedSteps;
            return this;
        }

        /** 전체 단계 수를 설정한다. */
        public Builder totalSteps(int totalSteps) {
            this.totalSteps = totalSteps;
            return this;
        }

        /** 에러 메시지를 설정한다. */
        public Builder errorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
            return this;
        }

        /**
         * 단계의 결과를 알 수 없는 실행인지 설정한다.
         *
         * @param outcomeUnknown
         *            단계의 결과를 알 수 없으면 {@code true} (기본값 {@code false})
         * @return this builder
         */
        public Builder outcomeUnknown(boolean outcomeUnknown) {
            this.outcomeUnknown = outcomeUnknown;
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

        /** ScheduledTaskExecutionHistory를 생성한다. */
        public ScheduledTaskExecutionHistory build() {
            return new ScheduledTaskExecutionHistory(this);
        }
    }
}
