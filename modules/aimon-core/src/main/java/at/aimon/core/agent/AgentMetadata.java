package at.aimon.core.agent;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import at.aimon.core.agent.tool.ProgrammaticToolSettings;
import at.aimon.core.agent.tool.permission.AllowedTool;
import at.aimon.core.base.DefinitionAttributes;
import at.aimon.core.llm.LlmModel;

/**
 * Metadata for an agent.
 *
 * <p>
 * Contains configuration parameters that control agent behavior.
 *
 * <p>
 * Immutable value object.
 *
 * <p>
 * Example usage:
 *
 * <pre>
 * {
 *     &#64;code
 *     AgentMetadata metadata = AgentMetadata.builder().maxIterations(10)
 *             .modelConfig(LlmModel.builder().temperature(0.7).build()).build();
 * }
 * </pre>
 */
public final class AgentMetadata {
    public static final int DEFAULT_MAX_ITERATIONS = Integer.MAX_VALUE;

    private final String name;
    private final LlmModel model;
    private final int maxIterations;
    private final Set<String> tags;
    private final List<AllowedTool> allowedTools;
    private final ContextEngineKind contextEngine;
    private final ContextPolicy contextPolicy;
    private final Map<String, String> attributes;
    private final ProgrammaticToolSettings programmatic;
    private final boolean resumeOnRestart;

    private AgentMetadata(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "Agent name cannot be null");
        if (builder.maxIterations <= 0) {
            throw new IllegalArgumentException("Max iterations must be positive");
        }
        this.maxIterations = builder.maxIterations;
        this.model = Objects.requireNonNull(builder.model, "Model config cannot be null");
        this.tags = Collections.unmodifiableSet(new LinkedHashSet<>(builder.tags));
        this.allowedTools = List.copyOf(builder.allowedTools);
        this.contextEngine = builder.contextEngine;
        this.contextPolicy = Objects.requireNonNullElse(builder.contextPolicy, ContextPolicy.none());
        this.attributes = DefinitionAttributes.copyOf(builder.attributes);
        this.programmatic = Objects.requireNonNullElse(builder.programmatic, ProgrammaticToolSettings.none());
        this.resumeOnRestart = builder.resumeOnRestart;
    }

    /**
     * Creates a new builder.
     *
     * @return A new AgentMetadata.Builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Gets the agent name.
     *
     * @return The agent name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the maximum number of iterations.
     *
     * @return The maximum iterations
     */
    public int getMaxIterations() {
        return maxIterations;
    }

    /**
     * Gets the model configuration.
     *
     * @return The model configuration (never null)
     */
    public LlmModel getModel() {
        return model;
    }

    /**
     * Gets the agent tags.
     *
     * @return An unmodifiable set of tags (never null, may be empty)
     */
    public Set<String> getTags() {
        return tags;
    }

    /**
     * Returns the allow-list bounding every tool call this agent makes.
     *
     * <p>
     * The same {@link AllowedTool} vocabulary the subagent, skill and command surfaces use, applied to the main agent
     * for the first time. <b>An empty list means unrestricted</b>, which is what every validator in
     * {@code at.aimon.core.agent.tool.permission} does with one, and is the default — an agent that declares nothing
     * behaves exactly as it did before this field existed.
     *
     * @return An immutable list of allowed tools (never null, may be empty)
     */
    public List<AllowedTool> getAllowedTools() {
        return allowedTools;
    }

    /**
     * Returns whether this agent declares any tool restriction at all.
     *
     * @return true when the allow-list is non-empty
     */
    public boolean hasToolRestrictions() {
        return !allowedTools.isEmpty();
    }

    /**
     * Returns the context engine this agent asks for, from AGENT.md frontmatter {@code context-engine}. Empty means
     * the deployment's default decides.
     *
     * @return the declared engine, or empty
     */
    public Optional<ContextEngineKind> getContextEngine() {
        return Optional.ofNullable(contextEngine);
    }

    /**
     * Returns when this agent's context is compacted, from AGENT.md frontmatter {@code context}. Applied on top of the
     * model's window to every model the agent's runtime calls.
     *
     * @return the policy ({@link ContextPolicy#none()} when the agent declares none)
     */
    public ContextPolicy getContextPolicy() {
        return contextPolicy;
    }

    /**
     * Returns the free-form attributes from the definition's {@code attributes} frontmatter, flattened to dotted keys
     * ({@code sandbox.slot}). The framework carries them and never reads them: they are for a component it does not
     * know about, such as an execution environment provider picking a sandbox (see {@link DefinitionAttributes}).
     *
     * @return an unmodifiable map (never null, may be empty)
     */
    public Map<String, String> getAttributes() {
        return attributes;
    }

    /**
     * Returns what this agent opens to model-written code, from AGENT.md frontmatter {@code programmatic-tools},
     * {@code programmatic-only} and {@code programmatic-engine} ({@code docs/design/tool/programmatic-tool-calling.md}
     * §6.2).
     *
     * @return the settings ({@link ProgrammaticToolSettings#none()} when the agent opens nothing — then
     *         {@code ExecuteCode} is not offered)
     */
    public ProgrammaticToolSettings getProgrammatic() {
        return programmatic;
    }

    /**
     * Returns whether a turn of this agent that a shutdown cut is continued automatically once the session is picked up
     * again — by this node after a restart or by a peer during a rolling deploy — from AGENT.md frontmatter
     * {@code resume-on-restart} ({@code docs/design/session/turn-resume.md} §8.1).
     *
     * @return {@code true} unless the agent opted out (the default is {@code true})
     */
    public boolean isResumeOnRestart() {
        return resumeOnRestart;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        AgentMetadata that = (AgentMetadata) o;
        return name.equals(that.name) && maxIterations == that.maxIterations && model.equals(that.model)
                && tags.equals(that.tags) && allowedTools.equals(that.allowedTools)
                && contextEngine == that.contextEngine && contextPolicy.equals(that.contextPolicy)
                && attributes.equals(that.attributes) && programmatic.equals(that.programmatic)
                && resumeOnRestart == that.resumeOnRestart;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, maxIterations, model, tags, allowedTools, contextEngine, contextPolicy, attributes,
                programmatic, resumeOnRestart);
    }

    @Override
    public String toString() {
        return "AgentMetadata{" + "name='" + name + "', maxIterations=" + maxIterations + ", model=" + model + ", tags="
                + tags + ", allowedTools=" + allowedTools
                + (contextEngine != null ? ", contextEngine=" + contextEngine.configValue() : "")
                + (contextPolicy.isEmpty() ? "" : ", contextPolicy=" + contextPolicy)
                + (attributes.isEmpty() ? "" : ", attributes=" + attributes)
                + (programmatic.isEnabled() ? ", programmatic=" + programmatic : "")
                + (resumeOnRestart ? "" : ", resumeOnRestart=false") + '}';
    }

    /** Builder for AgentMetadata. */
    public static final class Builder {
        private String name;
        private LlmModel model = LlmModel.builder().build();
        private int maxIterations = DEFAULT_MAX_ITERATIONS;
        private Set<String> tags = new LinkedHashSet<>();
        private List<AllowedTool> allowedTools = List.of();
        private ContextEngineKind contextEngine;
        private ContextPolicy contextPolicy;
        private ProgrammaticToolSettings programmatic;
        private boolean resumeOnRestart = true;
        private Map<String, String> attributes = Map.of();

        private Builder() {
        }

        /**
         * Sets when this agent's context is compacted.
         *
         * @param contextPolicy
         *            the policy, or {@code null} for none
         * @return This builder
         */
        public Builder contextPolicy(ContextPolicy contextPolicy) {
            this.contextPolicy = contextPolicy;
            return this;
        }

        /**
         * Sets the free-form attributes.
         *
         * @param attributes
         *            the attributes, already flat (must not be null, nor contain null keys or values)
         * @return This builder
         * @throws NullPointerException
         *             if the map, a key or a value is null
         */
        public Builder attributes(Map<String, String> attributes) {
            this.attributes = DefinitionAttributes.copyOf(attributes);
            return this;
        }

        /**
         * Sets the context engine this agent asks for.
         *
         * @param contextEngine
         *            the engine, or {@code null} to leave it to the deployment's default
         * @return This builder
         */
        public Builder contextEngine(ContextEngineKind contextEngine) {
            this.contextEngine = contextEngine;
            return this;
        }

        /**
         * Sets the agent name.
         *
         * @param name
         *            The agent name (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if name is null
         */
        public Builder name(String name) {
            this.name = Objects.requireNonNull(name, "Agent name cannot be null");
            return this;
        }

        /**
         * Sets the maximum number of iterations.
         *
         * @param maxIterations
         *            The maximum iterations (must be positive)
         * @return This builder
         * @throws IllegalArgumentException
         *             if maxIterations is not positive
         */
        public Builder maxIterations(int maxIterations) {
            if (maxIterations <= 0) {
                throw new IllegalArgumentException("Max iterations must be positive");
            }
            this.maxIterations = maxIterations;
            return this;
        }

        /**
         * Sets the model configuration.
         *
         * @param model
         *            The model (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if model is null
         */
        public Builder model(LlmModel model) {
            this.model = Objects.requireNonNull(model, "Model cannot be null");
            return this;
        }

        /**
         * Adds a tag.
         *
         * @param tag
         *            The tag to add (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if tag is null
         */
        public Builder tag(String tag) {
            this.tags.add(Objects.requireNonNull(tag, "Tag cannot be null"));
            return this;
        }

        /**
         * Replaces all tags with the given collection.
         *
         * @param tags
         *            The tags (must not be null or contain null elements)
         * @return This builder
         * @throws NullPointerException
         *             if tags or any element is null
         */
        public Builder tags(Collection<String> tags) {
            Objects.requireNonNull(tags, "Tags cannot be null");
            final Set<String> replacement = new LinkedHashSet<>();
            for (String tag : tags) {
                replacement.add(Objects.requireNonNull(tag, "Tag cannot be null"));
            }
            this.tags = replacement;
            return this;
        }

        /**
         * Sets the allow-list from raw specification strings (e.g. {@code "Read"}, {@code "Bash(git:*)"}), parsed
         * through the same path as the {@code allowed-tools} frontmatter of an {@code agent.md}.
         *
         * @param tools
         *            The tool-specification strings (must not be null or contain null elements)
         * @return This builder
         * @throws NullPointerException
         *             if tools or any element is null
         */
        public Builder tools(List<String> tools) {
            Objects.requireNonNull(tools, "Tools cannot be null");
            this.allowedTools = tools.stream()
                    .map(spec -> AllowedTool.parse(Objects.requireNonNull(spec, "Tool specification cannot be null")))
                    .collect(Collectors.toUnmodifiableList());
            return this;
        }

        /**
         * Sets the allow-list directly from parsed {@link AllowedTool} entries.
         *
         * @param allowedTools
         *            The allowed tools (must not be null; an empty list means unrestricted)
         * @return This builder
         * @throws NullPointerException
         *             if allowedTools is null
         */
        public Builder allowedTools(List<AllowedTool> allowedTools) {
            this.allowedTools = List.copyOf(Objects.requireNonNull(allowedTools, "Allowed tools cannot be null"));
            return this;
        }

        /**
         * Sets what this agent opens to model-written code.
         *
         * @param programmatic
         *            the settings; {@code null} means {@link ProgrammaticToolSettings#none()}
         * @return This builder
         */
        public Builder programmatic(ProgrammaticToolSettings programmatic) {
            this.programmatic = programmatic;
            return this;
        }

        /**
         * Sets whether a turn a shutdown cut is continued automatically (see
         * {@link AgentMetadata#isResumeOnRestart()}).
         *
         * @param resumeOnRestart
         *            {@code false} to opt out; the default is {@code true}
         * @return This builder
         */
        public Builder resumeOnRestart(boolean resumeOnRestart) {
            this.resumeOnRestart = resumeOnRestart;
            return this;
        }

        /**
         * Builds the AgentMetadata.
         *
         * @return A new AgentMetadata
         */
        public AgentMetadata build() {
            return new AgentMetadata(this);
        }
    }
}
