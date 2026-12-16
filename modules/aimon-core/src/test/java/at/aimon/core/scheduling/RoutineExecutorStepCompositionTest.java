/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.Agent;
import at.aimon.core.agent.AgentRuntime;
import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.DefaultAgent;
import at.aimon.core.agent.DefaultAgentRuntimeRegistry;
import at.aimon.core.agent.tool.AbstractTool;
import at.aimon.core.agent.tool.IdempotencyBehavior;
import at.aimon.core.agent.tool.Tool;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.base.Principal;
import at.aimon.core.scheduling.event.ScheduledTaskEventListener;
import at.aimon.core.scheduling.event.SimpleScheduledTaskEventPublisher;
import at.aimon.core.scheduling.event.StepFailedEvent;
import at.aimon.core.scheduling.event.TaskCompletedEvent;
import at.aimon.core.scheduling.event.TaskFailedEvent;

/**
 * Step references, {@code continue_on_failure} and the refusal of detaching calls (routine-step-composition design).
 *
 * <p>
 * Tasks here go straight to the executor, not through {@code ScheduledTaskManager.register}, so they stand for a
 * stored definition the registration checks never saw &mdash; the run-time checks are the ones under test.
 */
class RoutineExecutorStepCompositionTest {

    private static final Duration NO_DELAY = Duration.ofMillis(1);

    private DefaultAgentRuntimeRegistry registry;
    private RoutineExecutor executor;
    private Events events;
    private AgentRuntimeId runtimeId;

    @BeforeEach
    void setUp() {
        registry = new DefaultAgentRuntimeRegistry();
        final SimpleScheduledTaskEventPublisher publisher = new SimpleScheduledTaskEventPublisher();
        events = new Events();
        publisher.addListener(events);
        executor = new RoutineExecutor(registry, publisher);
        runtimeId = AgentRuntimeId.fromName("composition");
    }

    @AfterEach
    void tearDown() {
        executor.shutdown();
    }

    @Nested
    @DisplayName("references")
    class References {

        @Test
        @DisplayName("$step.<index>.result is replaced by that step's whole output")
        void indexReference() {
            final RecordingTool echo = RecordingTool.returning("Echo", "hello");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(echo, sink);

            final RoutineResult result = executor
                    .execute(task(step("Echo", "{}"), step("Sink", "{\"text\": \"got: $step.0.result.\"}")));

            assertThat(result.isSuccess()).isTrue();
            // The trailing dot is text: a path belongs to the braced form only.
            assertThat(sink.inputs).singleElement()
                    .satisfies(input -> assertThat(input.get("text")).isEqualTo("got: hello."));
        }

        @Test
        @DisplayName("$step.<id>.result names the step by its id")
        void idReference() {
            final RecordingTool echo = RecordingTool.returning("Echo", "hello");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(echo, sink);

            executor.execute(task(RoutineStep.builder().id("fetch").tool("Echo").toolParams("{}").build(),
                    step("Sink", "{\"text\": \"$step.fetch.result\"}")));

            assertThat(sink.inputs).singleElement()
                    .satisfies(input -> assertThat(input.get("text")).isEqualTo("hello"));
        }

        @Test
        @DisplayName("a value that is exactly one braced reference keeps the field's JSON type")
        void bracedWholeValueIsTyped() {
            final RecordingTool fetch = RecordingTool.returning("Fetch",
                    "{\"total\": 3, \"items\": [{\"name\": \"a\"}], \"meta\": {\"x.y\": true}}");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(fetch, sink);

            executor.execute(task(RoutineStep.builder().id("fetch").tool("Fetch").toolParams("{}").build(),
                    step("Sink",
                            "{\"count\": \"${step.fetch.result.total}\", "
                                    + "\"first\": \"${step.fetch.result.items[0]}\", "
                                    + "\"flag\": \"${step.0.result.meta[\\\"x.y\\\"]}\"}")));

            assertThat(sink.inputs).singleElement().satisfies(input -> {
                assertThat(input.get("count")).isEqualTo(3);
                assertThat(input.get("first")).isEqualTo(Map.of("name", "a"));
                assertThat(input.get("flag")).isEqualTo(true);
            });
        }

        @Test
        @DisplayName("a braced reference inside text is spliced in: strings as-is, anything else as compact JSON")
        void bracedInsideTextIsText() {
            final RecordingTool fetch = RecordingTool.returning("Fetch", "{\"name\": \"web-1\", \"tags\": [1, 2]}");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(fetch, sink);

            executor.execute(task(step("Fetch", "{}"),
                    step("Sink", "{\"text\": \"${step.0.result.name} has ${step.0.result.tags}\"}")));

            assertThat(sink.inputs).singleElement()
                    .satisfies(input -> assertThat(input.get("text")).isEqualTo("web-1 has [1,2]"));
        }

        @Test
        @DisplayName("a step that succeeded without output stands for the empty string")
        void emptyOutputIsEmptyString() {
            final RecordingTool quiet = RecordingTool.returning("Quiet", "");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(quiet, sink);

            final RoutineResult result = executor
                    .execute(task(step("Quiet", "{}"), step("Sink", "{\"text\": \"[$step.0.result]\"}")));

            assertThat(result.isSuccess()).isTrue();
            assertThat(sink.inputs).singleElement().satisfies(input -> assertThat(input.get("text")).isEqualTo("[]"));
        }

        @Test
        @DisplayName("_steps still carries earlier outputs keyed by index")
        void legacyStepsMapIsUnchanged() {
            final RecordingTool echo = RecordingTool.returning("Echo", "hello");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(echo, sink);

            executor.execute(
                    task(RoutineStep.builder().id("fetch").tool("Echo").toolParams("{}").build(), step("Sink", "{}")));

            assertThat(sink.inputs).singleElement()
                    .satisfies(input -> assertThat(input.get("_steps")).isEqualTo(Map.of("0", "hello")));
        }

        @Test
        @DisplayName("a reference to a later step fails the step without calling its tool and without retries")
        void forwardReferenceFails() {
            final RecordingTool sink = RecordingTool.returning("Sink", "ok").idempotent();
            final RecordingTool later = RecordingTool.returning("Later", "x");
            register(sink, later);

            final RoutineResult result = executor.execute(task(
                    RoutineStep.withRetry("Sink", "{\"text\": \"$step.1.result\"}", 3, NO_DELAY), step("Later", "{}")));

            assertThat(result.isSuccess()).isFalse();
            assertThat(sink.inputs).isEmpty();
            assertThat(later.inputs).isEmpty();
            assertThat(result.getStepResults()).singleElement().satisfies(step -> {
                assertThat(step.getAttemptCount()).isEqualTo(1);
                assertThat(step.getErrorMessage()).hasValueSatisfying(message -> assertThat(message)
                        .contains("$step.1.result").contains("does not run before this step"));
            });
        }

        @Test
        @DisplayName("a malformed reference is an error, not text")
        void malformedReferenceFails() {
            final RecordingTool echo = RecordingTool.returning("Echo", "hello");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(echo, sink);

            final RoutineResult result = executor
                    .execute(task(step("Echo", "{}"), step("Sink", "{\"text\": \"$step.0.reslt\"}")));

            assertThat(result.isSuccess()).isFalse();
            assertThat(sink.inputs).isEmpty();
            assertThat(result.getErrorMessage())
                    .hasValueSatisfying(message -> assertThat(message).contains("Malformed step reference"));
        }

        @Test
        @DisplayName("a path into a result that is not JSON, or into nothing, fails the step")
        void pathWithoutValueFails() {
            final RecordingTool echo = RecordingTool.returning("Echo", "plain text");
            final RecordingTool fetch = RecordingTool.returning("Fetch", "{\"a\": 1}");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(echo, fetch, sink);

            final RoutineResult notJson = executor
                    .execute(task(step("Echo", "{}"), step("Sink", "{\"v\": \"${step.0.result.a}\"}")));
            final RoutineResult missing = executor
                    .execute(task(step("Fetch", "{}"), step("Sink", "{\"v\": \"${step.0.result.b}\"}")));

            assertThat(sink.inputs).isEmpty();
            assertThat(notJson.getErrorMessage())
                    .hasValueSatisfying(message -> assertThat(message).contains("is not JSON"));
            assertThat(missing.getErrorMessage())
                    .hasValueSatisfying(message -> assertThat(message).contains("has nothing at 'b'"));
        }

        @Test
        @DisplayName("tool_params that are not a JSON object fail the step without retries")
        void unreadableParamsFail() {
            final RecordingTool sink = RecordingTool.returning("Sink", "ok").idempotent();
            register(sink);

            final RoutineResult result = executor
                    .execute(task(RoutineStep.withRetry("Sink", "{not json", 3, NO_DELAY)));

            assertThat(sink.inputs).isEmpty();
            assertThat(result.getStepResults()).singleElement()
                    .satisfies(step -> assertThat(step.getAttemptCount()).isEqualTo(1));
        }
    }

    @Nested
    @DisplayName("continue_on_failure")
    class ContinueOnFailure {

        @Test
        @DisplayName("a tolerated failure lets the next step run, and the run ends degraded, announced as a failure")
        void toleratedFailureContinues() {
            final RecordingTool check = RecordingTool.failing("Check", "disk check failed");
            final RecordingTool report = RecordingTool.returning("Report", "sent");
            register(check, report);

            final RoutineResult result = executor.execute(task(tolerant("Check", "{}"), step("Report", "{}")));

            assertThat(report.inputs).hasSize(1);
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.isDegraded()).isTrue();
            assertThat(result.getStepResults()).hasSize(2);
            assertThat(result.getErrorMessage()).hasValue("Step 0 failed: disk check failed");
            assertThat(events.stepFailed).hasSize(1);
            assertThat(events.failed).singleElement()
                    .satisfies(event -> assertThat(event.getResult().isDegraded()).isTrue());
            assertThat(events.completed).isEmpty();
            assertThat(ScheduledTaskExecutionHistory.fromRoutineResult("h", result).getStatus())
                    .isEqualTo(ScheduledTaskExecutionHistory.Status.DEGRADED);
        }

        @Test
        @DisplayName("a step that references a tolerated failure fails in turn, without calling its tool")
        void referenceToFailedStepFails() {
            final RecordingTool check = RecordingTool.failing("Check", "boom");
            final RecordingTool sink = RecordingTool.returning("Sink", "ok");
            register(check, sink);

            final RoutineResult result = executor
                    .execute(task(tolerant("Check", "{}"), step("Sink", "{\"text\": \"$step.0.result\"}")));

            assertThat(sink.inputs).isEmpty();
            assertThat(result.isDegraded()).isFalse();
            assertThat(result.getErrorMessage())
                    .hasValueSatisfying(message -> assertThat(message).contains("step 0 failed"));
            assertThat(ScheduledTaskExecutionHistory.fromRoutineResult("h", result).getStatus())
                    .isEqualTo(ScheduledTaskExecutionHistory.Status.FAILURE);
        }

        @Test
        @DisplayName("more than one tolerated failure is counted in the message")
        void severalToleratedFailures() {
            register(RecordingTool.failing("A", "first"), RecordingTool.failing("B", "second"),
                    RecordingTool.returning("C", "ok"));

            final RoutineResult result = executor
                    .execute(task(tolerant("A", "{}"), tolerant("B", "{}"), step("C", "{}")));

            assertThat(result.getErrorMessage()).hasValue("Step 0 failed: first (+1 more)");
        }

        @Test
        @DisplayName("a usage-quota stop is not tolerated")
        void quotaStopIsNotTolerated() {
            final RecordingTool fork = RecordingTool.failing("Fork",
                    "Execution stopped: QUOTA_EXCEEDED (daily token limit reached)");
            final RecordingTool next = RecordingTool.returning("Next", "ok");
            register(fork, next);

            final RoutineResult result = executor.execute(task(tolerant("Fork", "{}"), step("Next", "{}")));

            assertThat(next.inputs).isEmpty();
            assertThat(result.isDegraded()).isFalse();
            assertThat(result.isSuccess()).isFalse();
        }

        @Test
        @DisplayName("a halt still ends the run")
        void haltIsNotTolerated() {
            final RecordingTool approve = new RecordingTool("Approve",
                    input -> ToolResult.success("asked").haltingRoutine("awaiting approval"));
            final RecordingTool next = RecordingTool.returning("Next", "ok");
            register(approve, next);

            final RoutineResult result = executor.execute(task(tolerant("Approve", "{}"), step("Next", "{}")));

            assertThat(result.isHalted()).isTrue();
            assertThat(next.inputs).isEmpty();
        }
    }

    @Nested
    @DisplayName("detaching calls")
    class Detaching {

        @Test
        @DisplayName("a call that would detach is refused before the tool runs, without retries")
        void detachingCallIsRefused() {
            final RecordingTool background = RecordingTool.returning("Bg", "started").idempotent()
                    .detachingWhen(input -> Boolean.TRUE.equals(input.get("run_in_background")));
            register(background);

            final RoutineResult result = executor
                    .execute(task(RoutineStep.withRetry("Bg", "{\"run_in_background\": true}", 3, NO_DELAY)));

            assertThat(background.inputs).isEmpty();
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getStepResults()).singleElement().satisfies(step -> {
                assertThat(step.getAttemptCount()).isEqualTo(1);
                assertThat(step.getErrorMessage())
                        .hasValueSatisfying(message -> assertThat(message).contains("background run"));
            });
        }

        @Test
        @DisplayName("the same tool in the foreground runs")
        void foregroundCallRuns() {
            final RecordingTool background = RecordingTool.returning("Bg", "done")
                    .detachingWhen(input -> Boolean.TRUE.equals(input.get("run_in_background")));
            register(background);

            final RoutineResult result = executor.execute(task(step("Bg", "{\"run_in_background\": false}")));

            assertThat(result.isSuccess()).isTrue();
            assertThat(background.inputs).hasSize(1);
        }

        @Test
        @DisplayName("the check reads the input after substitution")
        void checkReadsResolvedInput() {
            final RecordingTool config = RecordingTool.returning("Config", "{\"bg\": true}");
            final RecordingTool background = RecordingTool.returning("Bg", "started")
                    .detachingWhen(input -> Boolean.TRUE.equals(input.get("run_in_background")));
            register(config, background);

            final RoutineResult result = executor.execute(
                    task(step("Config", "{}"), step("Bg", "{\"run_in_background\": \"${step.0.result.bg}\"}")));

            assertThat(background.inputs).isEmpty();
            assertThat(result.isSuccess()).isFalse();
        }

        @Test
        @DisplayName("a declaration that throws is read as detaching")
        void throwingDeclarationRefuses() {
            final RecordingTool odd = RecordingTool.returning("Odd", "x").detachingWhen(input -> {
                throw new IllegalStateException("cannot tell");
            });
            register(odd);

            final RoutineResult result = executor.execute(task(step("Odd", "{}")));

            assertThat(odd.inputs).isEmpty();
            assertThat(result.isSuccess()).isFalse();
        }
    }

    private void register(Tool... tools) {
        final Agent agent = DefaultAgent.builder().name("composition").systemPrompt("test").build();
        registry.register(new FakeRuntime(runtimeId, agent, List.of(tools)));
    }

    private ScheduledTask task(RoutineStep... steps) {
        return ScheduledTask.builder().id(ScheduledTaskId.generate()).name("t").cronExpression("* * * * *")
                .routine(List.of(steps)).owner(Principal.user("alice")).boundRuntimeId(runtimeId).enabled(true).build();
    }

    private static RoutineStep step(String tool, String params) {
        return RoutineStep.builder().tool(tool).toolParams(params).maxRetries(0).build();
    }

    private static RoutineStep tolerant(String tool, String params) {
        return RoutineStep.builder().tool(tool).toolParams(params).maxRetries(0).continueOnFailure(true).build();
    }

    private static final class RecordingTool extends AbstractTool {
        final List<ToolInput> inputs = new CopyOnWriteArrayList<>();
        private final Function<ToolInput, ToolResult> body;
        private Predicate<ToolInput> detaches = input -> false;
        private IdempotencyBehavior idempotency = IdempotencyBehavior.NON_IDEMPOTENT;

        RecordingTool(String name, Function<ToolInput, ToolResult> body) {
            super(name, "test tool", Map.of("type", "object", "properties", Map.of()));
            this.body = body;
        }

        static RecordingTool returning(String name, String content) {
            return new RecordingTool(name, input -> ToolResult.success(content));
        }

        static RecordingTool failing(String name, String error) {
            return new RecordingTool(name, input -> ToolResult.error(error));
        }

        RecordingTool idempotent() {
            idempotency = IdempotencyBehavior.IDEMPOTENT;
            return this;
        }

        RecordingTool detachingWhen(Predicate<ToolInput> detaches) {
            this.detaches = detaches;
            return this;
        }

        @Override
        public IdempotencyBehavior getIdempotencyBehavior() {
            return idempotency;
        }

        @Override
        public boolean detachesWork(ToolInput input) {
            return detaches.test(input);
        }

        @Override
        public ToolResult execute(ToolInput input, ToolContext context) {
            inputs.add(input);
            return body.apply(input);
        }
    }

    private static final class Events implements ScheduledTaskEventListener {
        final List<TaskFailedEvent> failed = new CopyOnWriteArrayList<>();
        final List<TaskCompletedEvent> completed = new CopyOnWriteArrayList<>();
        final List<StepFailedEvent> stepFailed = new CopyOnWriteArrayList<>();

        @Override
        public void onTaskFailed(TaskFailedEvent event) {
            failed.add(event);
        }

        @Override
        public void onTaskCompleted(TaskCompletedEvent event) {
            completed.add(event);
        }

        @Override
        public void onStepFailed(StepFailedEvent event) {
            stepFailed.add(event);
        }
    }

    private static final class FakeRuntime implements AgentRuntime {
        private final AgentRuntimeId id;
        private final Agent agent;
        private final List<Tool> tools;

        FakeRuntime(AgentRuntimeId id, Agent agent, List<Tool> tools) {
            this.id = Objects.requireNonNull(id);
            this.agent = Objects.requireNonNull(agent);
            this.tools = List.copyOf(tools);
        }

        @Override
        public AgentRuntimeId getId() {
            return id;
        }

        @Override
        public Agent getAgent() {
            return agent;
        }

        @Override
        public List<Tool> getAvailableTools() {
            return tools;
        }
    }
}
