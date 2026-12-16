/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import at.aimon.core.agent.tool.Tool;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.scheduling.RoutineReferences.Reference;
import at.aimon.core.scheduling.RoutineReferences.ReferenceException;

/**
 * Checks, when a task is registered, what can be known about its routine before it ever fires.
 *
 * <p>
 * Called by {@link ScheduledTaskManager#register(ScheduledTask)}, never from a value object's constructor: a stored
 * definition is decoded through those constructors, and one that breaks a rule added after it was stored must not
 * take the startup re-registration down with it. Such a definition fails at the step the rule catches, when it fires.
 *
 * <p>
 * What is checked: each step's {@code tool_params} is a JSON object; step ids are unique and not all digits (an
 * all-digit id could not be told from an index); every reference is well formed and names an <b>earlier</b> step;
 * and, for each step whose tool can be resolved now, the call does not {@link Tool#detachesWork(ToolInput) detach}.
 * That last check is best effort &mdash; the runtime or the tool may not be registered yet, or the deciding value may
 * be a reference only known when the task fires &mdash; and the executor makes the same check, with the real input,
 * before every call.
 */
final class RoutineValidator {

    private static final Logger log = LoggerFactory.getLogger(RoutineValidator.class);

    private static final Pattern NUMERIC = Pattern.compile("[0-9]+");

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private RoutineValidator() {
    }

    /**
     * Validates a routine.
     *
     * @param routine
     *            the routine
     * @param tools
     *            finds a step's tool by name, empty when it cannot be resolved now
     * @throws IllegalArgumentException
     *             naming the step and the reason, if the routine breaks a rule
     */
    static void validate(List<RoutineStep> routine, Function<String, Optional<Tool>> tools) {
        Objects.requireNonNull(routine, "routine must not be null");
        Objects.requireNonNull(tools, "tools must not be null");

        final Set<String> ids = new HashSet<>();
        for (int i = 0; i < routine.size(); i++) {
            final String id = routine.get(i).getId();
            if (id == null) {
                continue;
            }
            if (NUMERIC.matcher(id).matches()) {
                throw new IllegalArgumentException(
                        label(routine, i) + ": step id '" + id + "' is all digits and could not be told from an index");
            }
            if (!ids.add(id)) {
                throw new IllegalArgumentException(label(routine, i) + ": step id '" + id + "' is used more than once");
            }
        }

        final Map<String, Integer> idIndex = RoutineReferences.idIndex(routine);
        for (int i = 0; i < routine.size(); i++) {
            try {
                final Map<String, Object> params = RoutineReferences.parseToolParams(routine.get(i), MAPPER);
                for (Reference reference : RoutineReferences.collect(params)) {
                    final int target = RoutineReferences.targetIndex(reference, idIndex);
                    if (target >= i) {
                        throw new ReferenceException(reference.raw() + " refers to step " + target
                                + ", which does not run before this step");
                    }
                }
                if (detaches(routine.get(i), params, tools)) {
                    throw new IllegalArgumentException(label(routine, i) + ": tool '" + routine.get(i).getTool()
                            + "' is called in a mode that returns before its work is done (a background run). A"
                            + " routine step must finish its work: call it in the foreground, with a timeout_ms long"
                            + " enough for it");
                }
            } catch (ReferenceException e) {
                throw new IllegalArgumentException(label(routine, i) + ": " + e.getMessage(), e);
            }
        }
    }

    /**
     * Asks the step's tool, if it can be found, whether the call as written detaches. A tool that cannot be found or
     * a declaration that throws gives no answer here; the executor's check before the call is the one that decides.
     */
    private static boolean detaches(RoutineStep step, Map<String, Object> params,
            Function<String, Optional<Tool>> tools) {
        final Optional<Tool> tool;
        try {
            tool = tools.apply(step.getTool());
        } catch (RuntimeException e) {
            log.debug("Could not resolve tool '{}' at registration; its detach check waits for the run: {}",
                    step.getTool(), e.toString());
            return false;
        }
        if (tool.isEmpty()) {
            return false;
        }
        try {
            return tool.get().detachesWork(ToolInput.of(params));
        } catch (RuntimeException e) {
            log.debug("Tool '{}' could not say at registration whether its call detaches: {}", step.getTool(),
                    e.toString());
            return false;
        }
    }

    private static String label(List<RoutineStep> routine, int index) {
        final String id = routine.get(index).getId();
        return "Routine step " + index + (id != null ? " ('" + id + "')" : "");
    }
}
