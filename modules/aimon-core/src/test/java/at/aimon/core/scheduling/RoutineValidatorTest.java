/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.tool.AbstractTool;
import at.aimon.core.agent.tool.Tool;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolResult;

class RoutineValidatorTest {

    private static final Function<String, Optional<Tool>> NO_TOOLS = name -> Optional.empty();

    @Test
    @DisplayName("a routine with backward references by index and by id passes")
    void validRoutinePasses() {
        assertThatCode(() -> RoutineValidator.validate(
                List.of(step("fetch", "Echo", "{}"),
                        step(null, "Sink",
                                "{\"a\": \"$step.0.result\", \"b\": \"${step.fetch.result.items[0][\\\"k\\\"]}\"}")),
                NO_TOOLS)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("empty tool_params pass")
    void emptyParamsPass() {
        assertThatCode(() -> RoutineValidator.validate(List.of(step(null, "Echo", "")), NO_TOOLS))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("tool_params that are not JSON, or not a JSON object, are refused")
    void unreadableParamsAreRefused() {
        assertThatThrownBy(() -> RoutineValidator.validate(List.of(step(null, "Echo", "{nope")), NO_TOOLS))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Routine step 0")
                .hasMessageContaining("tool_params");
        assertThatThrownBy(() -> RoutineValidator.validate(List.of(step(null, "Echo", "[1]")), NO_TOOLS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a duplicate step id is refused")
    void duplicateIdIsRefused() {
        assertThatThrownBy(
                () -> RoutineValidator.validate(List.of(step("a", "Echo", "{}"), step("a", "Echo", "{}")), NO_TOOLS))
                .hasMessageContaining("Routine step 1 ('a')").hasMessageContaining("used more than once");
    }

    @Test
    @DisplayName("an all-digit step id is refused, since it could not be told from an index")
    void numericIdIsRefused() {
        assertThatThrownBy(() -> RoutineValidator.validate(List.of(step("1", "Echo", "{}")), NO_TOOLS))
                .hasMessageContaining("all digits");
    }

    @Test
    @DisplayName("a reference to the step itself, a later step or a missing id is refused")
    void referencesMustPointBackward() {
        assertThatThrownBy(
                () -> RoutineValidator.validate(List.of(step(null, "Echo", "{\"v\": \"$step.0.result\"}")), NO_TOOLS))
                .hasMessageContaining("does not run before this step");
        assertThatThrownBy(() -> RoutineValidator.validate(
                List.of(step(null, "Echo", "{\"v\": \"$step.later.result\"}"), step("later", "Echo", "{}")), NO_TOOLS))
                .hasMessageContaining("does not run before this step");
        assertThatThrownBy(() -> RoutineValidator
                .validate(List.of(step(null, "Echo", "{\"v\": [\"$step.ghost.result\"]}")), NO_TOOLS))
                .hasMessageContaining("no step has id 'ghost'");
    }

    @Test
    @DisplayName("a malformed reference is refused, nested values included")
    void malformedReferenceIsRefused() {
        assertThatThrownBy(() -> RoutineValidator.validate(
                List.of(step("a", "Echo", "{}"), step(null, "Echo", "{\"outer\": {\"v\": \"${step.a.result.}\"}}")),
                NO_TOOLS)).hasMessageContaining("Malformed step reference");
    }

    @Test
    @DisplayName("a call the resolvable tool says would detach is refused")
    void detachingCallIsRefused() {
        final Tool background = new BackgroundTool();

        assertThatThrownBy(() -> RoutineValidator.validate(List.of(step(null, "Bg", "{\"run_in_background\": true}")),
                name -> Optional.of(background))).hasMessageContaining("background run");
        assertThatCode(
                () -> RoutineValidator.validate(List.of(step(null, "Bg", "{}")), name -> Optional.of(background)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the detach check gives no answer, and passes, when the tool cannot be resolved or cannot tell")
    void detachCheckIsBestEffort() {
        final Tool throwing = new BackgroundTool() {
            @Override
            public boolean detachesWork(ToolInput input) {
                throw new IllegalStateException("cannot tell");
            }
        };

        assertThatCode(
                () -> RoutineValidator.validate(List.of(step(null, "Bg", "{\"run_in_background\": true}")), NO_TOOLS))
                .doesNotThrowAnyException();
        assertThatCode(() -> RoutineValidator.validate(List.of(step(null, "Bg", "{\"run_in_background\": true}")),
                name -> Optional.of(throwing))).doesNotThrowAnyException();
        assertThatCode(() -> RoutineValidator.validate(List.of(step(null, "Bg", "{}")), name -> {
            throw new IllegalStateException("registry down");
        })).doesNotThrowAnyException();
    }

    private static RoutineStep step(String id, String tool, String params) {
        return RoutineStep.builder().id(id).tool(tool).toolParams(params).build();
    }

    private static class BackgroundTool extends AbstractTool {
        BackgroundTool() {
            super("Bg", "test tool", Map.of("type", "object", "properties", Map.of()));
        }

        @Override
        public boolean detachesWork(ToolInput input) {
            return Boolean.TRUE.equals(input.get("run_in_background"));
        }

        @Override
        public ToolResult execute(ToolInput input, ToolContext context) {
            return ToolResult.success("started");
        }
    }
}
