package at.aimon.core.agent;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import at.aimon.core.agent.tool.ProgrammaticToolSettings;
import at.aimon.core.agent.tool.permission.AllowedTool;
import at.aimon.core.llm.LlmModel;

/**
 * Default implementation of Agent interface.
 *
 * <p>
 * Immutable value object built using the builder pattern.
 *
 * <p>
 * Example usage:
 *
 * <pre>
 * {
 *     &#64;code
 *     Agent agent = DefaultAgent.builder().name("MyAgent").maxIterations(10)
 *             .systemPrompt("You are a helpful assistant...").modelConfig(LlmModel.builder().temperature(0.7).build())
 *             .build();
 * }
 * </pre>
 */
public final class DefaultAgent implements Agent {

    private final AgentMetadata metadata;
    private final AgentContent content;

    /**
     * Creates a new DefaultAgent.
     *
     * @param metadata
     *            The agent metadata
     * @param content
     *            The agent content
     */
    private DefaultAgent(AgentMetadata metadata, AgentContent content) {
        this.metadata = Objects.requireNonNull(metadata, "Metadata cannot be null");
        this.content = Objects.requireNonNull(content, "Content cannot be null");
    }

    /**
     * Creates a new builder.
     *
     * @return A new DefaultAgent.Builder
     */
    public static Builder builder() {
        return new Builder();
    }

    @Override
    public AgentMetadata getMetadata() {
        return metadata;
    }

    @Override
    public AgentContent getContent() {
        return content;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        DefaultAgent that = (DefaultAgent) o;
        return metadata.equals(that.metadata) && content.equals(that.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, content);
    }

    @Override
    public String toString() {
        return "DefaultAgent{" + "metadata=" + metadata + ", content=" + content + '}';
    }

    /** Builder for DefaultAgent. */
    public static final class Builder {
        private AgentMetadata metadata;
        private AgentContent content;
        private AgentMetadata.Builder metadataBuilder;
        private AgentContent.Builder contentBuilder;

        private Builder() {
        }

        /**
         * Sets the agent metadata.
         *
         * @param metadata
         *            The agent metadata (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if metadata is null
         */
        public Builder metadata(AgentMetadata metadata) {
            this.metadata = Objects.requireNonNull(metadata, "Metadata cannot be null");
            this.metadataBuilder = null;
            return this;
        }

        /**
         * Sets the agent content.
         *
         * @param content
         *            The agent content (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if content is null
         */
        public Builder content(AgentContent content) {
            this.content = Objects.requireNonNull(content, "Content cannot be null");
            this.contentBuilder = null;
            return this;
        }

        /**
         * 에이전트 이름을 설정한다.
         *
         * @param name
         *            에이전트 이름
         * @return This builder
         */
        public Builder name(String name) {
            ensureMetadataBuilder();
            this.metadataBuilder.name(name);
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
            ensureMetadataBuilder();
            this.metadataBuilder.maxIterations(maxIterations);
            return this;
        }

        /**
         * Sets the system prompt.
         *
         * @param systemPrompt
         *            The system prompt (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if systemPrompt is null
         */
        public Builder systemPrompt(String systemPrompt) {
            ensureContentBuilder();
            this.contentBuilder.systemPrompt(systemPrompt);
            return this;
        }

        /**
         * Sets the model configuration.
         *
         * @param modelConfig
         *            The model configuration (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if modelConfig is null
         */
        public Builder model(LlmModel modelConfig) {
            ensureMetadataBuilder();
            this.metadataBuilder.model(modelConfig);
            return this;
        }

        /**
         * Sets the allow-list from raw specification strings (e.g. {@code "Read"}, {@code "Bash(git:*)"}).
         *
         * @param tools
         *            The tool-specification strings (must not be null)
         * @return This builder
         * @throws NullPointerException
         *             if tools is null
         */
        public Builder tools(List<String> tools) {
            ensureMetadataBuilder();
            this.metadataBuilder.tools(tools);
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
            ensureMetadataBuilder();
            this.metadataBuilder.allowedTools(allowedTools);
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
            ensureMetadataBuilder();
            this.metadataBuilder.contextEngine(contextEngine);
            return this;
        }

        /**
         * Sets when this agent's context is compacted (see {@link AgentMetadata#getContextPolicy()}).
         *
         * @param contextPolicy
         *            the policy, or {@code null} for none
         * @return This builder
         */
        public Builder contextPolicy(ContextPolicy contextPolicy) {
            ensureMetadataBuilder();
            this.metadataBuilder.contextPolicy(contextPolicy);
            return this;
        }

        /**
         * Sets the free-form attributes (see {@link AgentMetadata#getAttributes()}).
         *
         * @param attributes
         *            the attributes, already flat (must not be null)
         * @return This builder
         */
        public Builder attributes(Map<String, String> attributes) {
            ensureMetadataBuilder();
            this.metadataBuilder.attributes(attributes);
            return this;
        }

        /**
         * Sets what this agent opens to model-written code (see {@link AgentMetadata#getProgrammatic()}).
         *
         * @param programmatic
         *            the settings, or {@code null} for none
         * @return This builder
         */
        public Builder programmatic(ProgrammaticToolSettings programmatic) {
            ensureMetadataBuilder();
            this.metadataBuilder.programmatic(programmatic);
            return this;
        }

        /**
         * Sets whether a turn of this agent a shutdown cut is continued automatically (see
         * {@link AgentMetadata#isResumeOnRestart()}).
         *
         * @param resumeOnRestart
         *            {@code false} to opt out; the default is {@code true}
         * @return This builder
         */
        public Builder resumeOnRestart(boolean resumeOnRestart) {
            ensureMetadataBuilder();
            this.metadataBuilder.resumeOnRestart(resumeOnRestart);
            return this;
        }

        private void ensureMetadataBuilder() {
            if (metadataBuilder == null) {
                metadataBuilder = AgentMetadata.builder();
            }
        }

        private void ensureContentBuilder() {
            if (contentBuilder == null) {
                contentBuilder = AgentContent.builder();
            }
        }

        /**
         * Builds the DefaultAgent.
         *
         * @return A new DefaultAgent
         * @throws IllegalStateException
         *             if neither metadata nor name/model has been set, or if neither content nor systemPrompt has been
         *             set
         */
        public DefaultAgent build() {
            if (metadata == null && metadataBuilder == null) {
                throw new IllegalStateException("Agent metadata must be set (use metadata() or name()/model())");
            }
            if (content == null && contentBuilder == null) {
                throw new IllegalStateException("Agent content must be set (use content() or systemPrompt())");
            }
            // A whole metadata object and the convenience setters are two ways to say the same thing, and mixing
            // them used to drop one of them in silence — whichever order they were called in, since metadata(...)
            // clears the builder and the builder is only consulted when metadata is absent. That is tolerable while
            // the droppable fields are a name and an iteration cap; it is not once one of them is allowedTools,
            // because the value that goes missing is a restriction and it goes missing fail-open. Refusing the
            // ambiguous spec is the same answer this repository gives a configured-but-unread store.
            if (metadata != null && metadataBuilder != null) {
                throw new IllegalStateException("Agent metadata was set both ways: metadata(...) and the convenience "
                        + "setters (name/model/maxIterations/tools/allowedTools) cannot be combined, because one of "
                        + "them would be silently discarded. Put every field on the AgentMetadata, or use only the "
                        + "convenience setters.");
            }
            if (content != null && contentBuilder != null) {
                throw new IllegalStateException("Agent content was set both ways: content(...) and the convenience "
                        + "setters (systemPrompt/...) cannot be combined, because one of them would be silently "
                        + "discarded.");
            }
            AgentMetadata finalMetadata = metadata != null ? metadata : metadataBuilder.build();
            AgentContent finalContent = content != null ? content : contentBuilder.build();
            return new DefaultAgent(finalMetadata, finalContent);
        }
    }
}
