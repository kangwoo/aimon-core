/*
 * Copyright 2025 the original author or authors.
 */

package at.aimon.core.scheduling;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * References from one routine step's tool parameters to an earlier step's result.
 *
 * <p>
 * Two forms exist. The bare form {@code $step.<ref>.result} stands for the referenced step's whole output, as a string.
 * The braced form {@code ${step.<ref>.result<path>}} reads that output as JSON and follows the path: {@code .name},
 * {@code [index]} and {@code ["any key"]} segments, in any order. {@code <ref>} is a 0-based step index or a step
 * {@link RoutineStep#getId() id}. A path is only ever part of the braced form: after the bare form, {@code .word} is
 * text, so {@code "done: $step.0.result."} reads the way it always has.
 *
 * <p>
 * Substitution happens in the string values of the parsed parameter map. A string value that is exactly one braced
 * reference is replaced by the JSON value at the end of the path, keeping its type, so a number reaches the tool as a
 * number. Anywhere else the value is spliced in as text: a JSON string as-is, anything else as compact JSON.
 *
 * <p>
 * Every occurrence of {@code $step.} or {@code ${step.} must parse as a reference. One that does not, or one that
 * cannot be resolved, is an error rather than text left in place: the old behaviour of leaving it there sent the
 * literal {@code $step.5.result} to the tool and recorded the step as a success. The design is
 * {@code docs/design/scheduling/routine-step-composition.md} §3.
 */
final class RoutineReferences {

    private static final String TARGET = "([0-9]+|[A-Za-z_][A-Za-z0-9_-]*)";
    private static final String SEGMENT_ALTERNATIVES = "\\.[A-Za-z_][A-Za-z0-9_-]*|\\[[0-9]+\\]"
            + "|\\[\"(?:[^\"\\\\]|\\\\.)*\"\\]";
    private static final String SEGMENTS = "((?:" + SEGMENT_ALTERNATIVES + ")*)";

    private static final Pattern START = Pattern.compile("\\$\\{?step\\.");
    private static final Pattern BRACED = Pattern.compile("\\$\\{step\\." + TARGET + "\\.result" + SEGMENTS + "\\}");
    private static final Pattern BARE = Pattern.compile("\\$step\\." + TARGET + "\\.result");
    private static final Pattern SEGMENT = Pattern
            .compile("\\.([A-Za-z_][A-Za-z0-9_-]*)|\\[([0-9]+)\\]|\\[\"((?:[^\"\\\\]|\\\\.)*)\"\\]");
    private static final Pattern ESCAPE = Pattern.compile("\\\\(.)");
    private static final Pattern NUMERIC = Pattern.compile("[0-9]+");

    private static final TypeReference<Map<String, Object>> MAP_TYPE_REF = new TypeReference<>() {
    };

    /** Marks an id that more than one step uses, so a reference to it is ambiguous. */
    private static final int AMBIGUOUS = -1;

    private RoutineReferences() {
    }

    /**
     * Supplies the output a reference points at, or says why there is none.
     */
    interface Outputs {

        /**
         * Returns the referenced step's output.
         *
         * @param reference
         *            the reference
         * @return the step's output, empty if it succeeded without one (never null)
         * @throws ReferenceException
         *             if the reference has no output to stand for
         */
        String output(Reference reference) throws ReferenceException;
    }

    /**
     * A reference that cannot be parsed or resolved. Its message is written for the model that authored the routine.
     */
    static final class ReferenceException extends Exception {

        private static final long serialVersionUID = 1L;

        ReferenceException(String message) {
            super(message);
        }
    }

    /**
     * One reference, as written.
     */
    static final class Reference {

        private final String raw;
        private final int start;
        private final int end;
        private final String target;
        private final List<Object> path;
        private final boolean braced;

        private Reference(String raw, int start, int end, String target, List<Object> path, boolean braced) {
            this.raw = raw;
            this.start = start;
            this.end = end;
            this.target = target;
            this.path = path;
            this.braced = braced;
        }

        /** The reference as written. */
        String raw() {
            return raw;
        }

        /** The step index or id the reference names. */
        String target() {
            return target;
        }

        /** Whether the reference names its step by index rather than by id. */
        boolean byIndex() {
            return NUMERIC.matcher(target).matches();
        }
    }

    /**
     * Parses a step's tool parameters into a mutable map.
     *
     * @param step
     *            the step
     * @param mapper
     *            the mapper to read with
     * @return the parameters, empty if the step has none
     * @throws ReferenceException
     *             if the parameters are not a JSON object
     */
    static Map<String, Object> parseToolParams(RoutineStep step, ObjectMapper mapper) throws ReferenceException {
        final String json = step.getToolParams();
        if (json.isBlank()) {
            return new HashMap<>();
        }
        try {
            final Map<String, Object> params = mapper.readValue(json, MAP_TYPE_REF);
            if (params == null) {
                throw new ReferenceException("tool_params of step '" + step.getTool() + "' must be a JSON object");
            }
            return new HashMap<>(params);
        } catch (JsonProcessingException e) {
            throw new ReferenceException(
                    "Failed to parse tool_params JSON for step '" + step.getTool() + "': " + e.getOriginalMessage());
        }
    }

    /**
     * Maps each step id to its index; an id more than one step uses maps to {@link #AMBIGUOUS}.
     *
     * @param routine
     *            the routine
     * @return the id index
     */
    static Map<String, Integer> idIndex(List<RoutineStep> routine) {
        final Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < routine.size(); i++) {
            final String id = routine.get(i).getId();
            if (id != null) {
                index.merge(id, i, (a, b) -> AMBIGUOUS);
            }
        }
        return index;
    }

    /**
     * Resolves which step a reference names.
     *
     * @param reference
     *            the reference
     * @param idIndex
     *            the routine's {@link #idIndex(List) id index}
     * @return the step's index (not checked against the routine's length)
     * @throws ReferenceException
     *             if no single step has the id, or the index is out of any routine's range
     */
    static int targetIndex(Reference reference, Map<String, Integer> idIndex) throws ReferenceException {
        if (reference.byIndex()) {
            try {
                return Integer.parseInt(reference.target);
            } catch (NumberFormatException e) {
                throw new ReferenceException(
                        reference.raw + " refers to step " + reference.target + ", which does not exist");
            }
        }
        final Integer index = idIndex.get(reference.target);
        if (index == null) {
            throw new ReferenceException(
                    reference.raw + " refers to no step: no step has id '" + reference.target + "'");
        }
        if (index == AMBIGUOUS) {
            throw new ReferenceException(
                    reference.raw + " is ambiguous: more than one step has id '" + reference.target + "'");
        }
        return index;
    }

    /**
     * Collects every reference in a parameter tree's string values.
     *
     * @param node
     *            a parameter map, list or value
     * @return the references, in no particular order
     * @throws ReferenceException
     *             if an occurrence of {@code $step.} or {@code ${step.} is not a well-formed reference
     */
    static List<Reference> collect(Object node) throws ReferenceException {
        final List<Reference> found = new ArrayList<>();
        collect(node, found);
        return found;
    }

    private static void collect(Object node, List<Reference> found) throws ReferenceException {
        if (node instanceof String text) {
            found.addAll(parse(text));
        } else if (node instanceof Map<?, ?> map) {
            for (Object value : map.values()) {
                collect(value, found);
            }
        } else if (node instanceof List<?> list) {
            for (Object value : list) {
                collect(value, found);
            }
        }
    }

    /**
     * Replaces every reference in a parameter map's string values, nested maps and lists included.
     *
     * @param params
     *            the parameter map (modified in place; nested maps and lists must be mutable, as Jackson's are)
     * @param outputs
     *            where referenced outputs come from
     * @param mapper
     *            the mapper to read and write JSON with
     * @throws ReferenceException
     *             if a reference is malformed or cannot be resolved
     */
    @SuppressWarnings("unchecked")
    static void resolveAll(Map<String, Object> params, Outputs outputs, ObjectMapper mapper) throws ReferenceException {
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            final Object value = entry.getValue();
            if (value instanceof String text) {
                entry.setValue(resolve(text, outputs, mapper));
            } else if (value instanceof Map) {
                resolveAll((Map<String, Object>) value, outputs, mapper);
            } else if (value instanceof List) {
                resolveAll((List<Object>) value, outputs, mapper);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void resolveAll(List<Object> list, Outputs outputs, ObjectMapper mapper) throws ReferenceException {
        for (int i = 0; i < list.size(); i++) {
            final Object value = list.get(i);
            if (value instanceof String text) {
                list.set(i, resolve(text, outputs, mapper));
            } else if (value instanceof Map) {
                resolveAll((Map<String, Object>) value, outputs, mapper);
            } else if (value instanceof List) {
                resolveAll((List<Object>) value, outputs, mapper);
            }
        }
    }

    /**
     * Resolves the references in one string value.
     *
     * @return the string with references replaced, or the typed JSON value when the string is exactly one braced
     *         reference (possibly {@code null} for a JSON {@code null})
     */
    static Object resolve(String text, Outputs outputs, ObjectMapper mapper) throws ReferenceException {
        final List<Reference> references = parse(text);
        if (references.isEmpty()) {
            return text;
        }
        if (references.size() == 1) {
            final Reference only = references.get(0);
            if (only.braced && only.start == 0 && only.end == text.length()) {
                return mapper.convertValue(walk(only, outputs.output(only), mapper), Object.class);
            }
        }
        final StringBuilder resolved = new StringBuilder();
        int at = 0;
        for (Reference reference : references) {
            resolved.append(text, at, reference.start).append(asText(reference, outputs.output(reference), mapper));
            at = reference.end;
        }
        return resolved.append(text, at, text.length()).toString();
    }

    /**
     * Parses the references in one string.
     *
     * @return the references in order of appearance
     * @throws ReferenceException
     *             if an occurrence of {@code $step.} or {@code ${step.} is not a well-formed reference
     */
    static List<Reference> parse(String text) throws ReferenceException {
        if (!text.contains("step.")) {
            return Collections.emptyList();
        }
        final List<Reference> references = new ArrayList<>();
        final Matcher start = START.matcher(text);
        int from = 0;
        while (start.find(from)) {
            final int at = start.start();
            final boolean braced = text.charAt(at + 1) == '{';
            final Matcher form = (braced ? BRACED : BARE).matcher(text).region(at, text.length());
            if (!form.lookingAt()) {
                throw new ReferenceException("Malformed step reference at '" + excerpt(text, at)
                        + "': write $step.<index-or-id>.result, or ${step.<index-or-id>.result<path>} to read a"
                        + " field of a JSON result, e.g. ${step.fetch.result.items[0].name}");
            }
            final List<Object> path = braced ? segments(form.group(2)) : List.of();
            references.add(new Reference(form.group(), at, form.end(), form.group(1), path, braced));
            from = form.end();
        }
        return references;
    }

    private static List<Object> segments(String path) {
        final List<Object> segments = new ArrayList<>();
        final Matcher segment = SEGMENT.matcher(path);
        while (segment.find()) {
            if (segment.group(1) != null) {
                segments.add(segment.group(1));
            } else if (segment.group(2) != null) {
                segments.add(Integer.valueOf(segment.group(2)));
            } else {
                segments.add(ESCAPE.matcher(segment.group(3)).replaceAll("$1"));
            }
        }
        return List.copyOf(segments);
    }

    private static String asText(Reference reference, String output, ObjectMapper mapper) throws ReferenceException {
        if (!reference.braced) {
            return output;
        }
        final JsonNode node = walk(reference, output, mapper);
        if (node.isTextual()) {
            return node.textValue();
        }
        try {
            return mapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new ReferenceException(reference.raw + " could not be written as text: " + e.getOriginalMessage());
        }
    }

    private static JsonNode walk(Reference reference, String output, ObjectMapper mapper) throws ReferenceException {
        JsonNode node;
        try {
            node = mapper.readTree(output);
        } catch (JsonProcessingException e) {
            throw new ReferenceException(
                    reference.raw + " reads a JSON field, but the result of step " + reference.target + " is not JSON");
        }
        if (node == null || node.isMissingNode()) {
            throw new ReferenceException(
                    reference.raw + " reads a JSON field, but step " + reference.target + " produced no output");
        }
        for (Object segment : reference.path) {
            final JsonNode next;
            if (segment instanceof Integer index) {
                next = node.isArray() ? node.get(index) : null;
            } else {
                next = node.isObject() ? node.get((String) segment) : null;
            }
            if (next == null) {
                throw new ReferenceException(reference.raw + " has no value: the result of step " + reference.target
                        + " has nothing at " + describe(segment));
            }
            node = next;
        }
        return node;
    }

    private static String describe(Object segment) {
        return segment instanceof Integer ? "[" + segment + "]" : "'" + segment + "'";
    }

    private static String excerpt(String text, int at) {
        final int end = Math.min(text.length(), at + 40);
        return text.substring(at, end) + (end < text.length() ? "..." : "");
    }
}
