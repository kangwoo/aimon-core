package at.aimon.core.llms.openai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientImpl;
import com.openai.core.ClientOptions;
import com.openai.core.RequestOptions;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionMessageParam;
import com.openai.models.chat.completions.ChatCompletionStreamOptions;
import com.openai.models.chat.completions.ChatCompletionSystemMessageParam;
import com.openai.models.chat.completions.ChatCompletionTool;

import at.aimon.core.agent.prompt.SystemPromptParts;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.llm.LlmCancellation;
import at.aimon.core.llm.LlmClient;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.llm.LlmResponse;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.ReasoningEffort;
import at.aimon.core.llm.ToolDefinition;
import at.aimon.core.llm.capability.ModelCapabilities;
import at.aimon.core.llm.exception.LlmCallCancelledException;
import at.aimon.core.llm.exception.LlmClientException;
import at.aimon.core.llm.streaming.ChunkAggregator;
import at.aimon.core.llm.streaming.LlmStreamSink;
import at.aimon.core.llm.streaming.LlmStreamingOptions;

/**
 * OpenAI implementation of {@link LlmClient}.
 *
 * <p>
 * Supports both of OpenAI's request surfaces with tool calling, and picks between them <em>per request</em> rather
 * than per client: a model whose {@link ModelCapabilities#supportsReasoningTraceRoundTrip()} is true goes to
 * {@code /v1/responses}, where its reasoning items can be replayed on the next turn so the reasoning survives a tool
 * call; everything else goes to {@code /v1/chat/completions} exactly as before. Everything that differs between the
 * two lives behind {@link OpenAIEndpointExchange}; everything they share — the cancellation fast path, the abort
 * lever, the catch cascade and the per-request timeout — stays here, once.
 *
 * <p>
 * Cancellation cuts the transport, never the stream. The SDK is assembled over this module's own OkHttp transport
 * ({@link OpenAIAbortableHttpClient}) so that each cancellable streaming call has an abort object
 * ({@link OpenAICallAbort}) whose lever is {@code okhttp3.Call.cancel()} on the attempt in flight — registered with the
 * token <em>before</em> the request goes out, so the header wait and every SDK retry are covered, and refused by the
 * transport hook on any attempt the SDK would make after it. {@code StreamResponse.close()} is run on the consumer
 * thread only, once, after its own read has unwound; it is not thread-safe against that read and is not the lever. A
 * call whose token can never fire ({@code LlmCancellation.none()}) opens no abort object and carries no abort key.
 *
 * <p>
 * Key features:
 *
 * <ul>
 * <li>Uses OpenAI tool calling for tool execution
 * <li>Supports GPT-4o, GPT-5.x, and other chat models
 * <li>Carries reasoning traces across tool calls for models that return them
 * </ul>
 *
 * <p>
 * Thread-safe if OpenAIClient is thread-safe.
 *
 * <p>
 * Example usage:
 *
 * <pre>
 * {
 *     &#64;code
 *     OpenAIConfig config = OpenAIConfig.builder().apiKey(System.getenv("OPENAI_API_KEY")).model("gpt-4o")
 *             .build();
 *
 *     LlmClient client = new OpenAILlmClient(config);
 *
 *     List<Message> messages = List.of(Message.user("What is 2+2?"));
 *
 *     LlmResponse response = client.sendMessage("You are a helpful assistant", messages, List.of());
 * }
 * </pre>
 */
public class OpenAILlmClient implements LlmClient, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(OpenAILlmClient.class);

    /**
     * Ceiling on how many distinct divergences either register — {@link #reportedDivergences} or
     * {@link #recurringDivergences} — remembers.
     *
     * <p>
     * Distinct values come from configuration — an agent definition's frontmatter, a starter property — so in any real
     * deployment the count is the number of agents, not the number of requests. The cap exists because this client
     * outlives every request that passes through it, and a caller that generates model configs programmatically would
     * otherwise grow the set without bound. Past the cap the client stops reporting rather than stops remembering: by
     * then it has already emitted 32 warnings, and a deployment that diverges in 32 distinct ways has a configuration
     * problem that a log line is the wrong instrument for.
     */
    private static final int MAX_REPORTED_DIVERGENCES = 32;

    private final OpenAIConfig config;
    private final OpenAIClient client;
    /** The abort objects of the streaming calls in flight; shared with the transport hook. */
    private final OpenAIAbortRegistry aborts = new OpenAIAbortRegistry();
    /** This module's transport under {@link #client}, or {@code null} when a client was supplied (tests). */
    private final OpenAIAbortableHttpClient transport;
    private final OpenAIMessageConverter converter;
    private final OpenAIResponsesMessageConverter responsesConverter;
    private final OpenAIResponsesRequestFactory responsesRequestFactory;
    /** Set by the first {@link #close()}; later calls do nothing. */
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * Request divergences already reported, so a value dropped on every request is said once instead of once per ReAct
     * iteration.
     *
     * <p>
     * Keyed by parameter, value <em>and model</em>, not by parameter alone. One client is shared by every agent bound
     * to this provider and a deployment can address more than one model, so keying more narrowly would report whichever
     * combination went first and leave the others silent — which is the failure this reporting exists to remove.
     */
    private final Set<String> reportedDivergences = ConcurrentHashMap.newKeySet();

    /**
     * Occurrence counts for divergences that are <strong>not</strong> configuration facts.
     *
     * <p>
     * {@link #reportDivergence} says a thing once because what it describes was set once, in a config file. Four of
     * the conditions this client reports are not like that: a stored trace authored by another provider, a stored
     * payload this build cannot parse, a trace anchored to a tool call that is gone, and reasoning that came back
     * without {@code encrypted_content}. Those are properties of the traffic, they can start halfway through a
     * process, and their signatures are constant — so once-per-signature would report the first occurrence and then
     * be silent for every one after it. They are counted instead and reported on the 1st, 10th, 100th … occurrence,
     * the same register {@code AnthropicLlmClient} keeps for the same conditions.
     */
    private final Map<String, AtomicLong> recurringDivergences = new ConcurrentHashMap<>();

    /**
     * Creates a new OpenAILlmClient.
     *
     * @param config
     *            The OpenAI configuration (must not be null)
     * @throws NullPointerException
     *             if config is null
     */
    public OpenAILlmClient(OpenAIConfig config) {
        this.config = Objects.requireNonNull(config, "Config cannot be null");
        final ClientOptions.Builder options = clientOptions(config);
        this.transport = new OpenAIAbortableHttpClient(options.timeout(), aborts);
        this.client = new OpenAIClientImpl(options.httpClient(transport).build());
        this.converter = new OpenAIMessageConverter();
        this.responsesConverter = new OpenAIResponsesMessageConverter();
        this.responsesRequestFactory = new OpenAIResponsesRequestFactory(this.responsesConverter, this.config,
                this::reportDivergence, this::reportRecurringDivergence);
    }

    /**
     * The SDK client options for {@code config}, without a transport yet.
     *
     * <p>
     * This is what {@code OpenAIOkHttpClient.Builder.build()} does for the four settings this client passes, taken
     * apart because that builder offers no way to put a transport other than the SDK's own OkHttp adapter under the
     * client, and the abort lever needs this module's ({@link OpenAIAbortableHttpClient}). The transport takes the
     * same {@link com.openai.core.Timeout} the options carry, as the SDK's builder gives its adapter.
     *
     * @param config
     *            The OpenAI configuration
     * @return the options, with the credential, base URL, timeout and retry policy set and the transport still to add
     */
    private static ClientOptions.Builder clientOptions(OpenAIConfig config) {
        final ClientOptions.Builder options = ClientOptions.builder().apiKey(config.getApiKey())
                .timeout(config.getTimeout());

        String baseUrl = config.getBaseUrl();
        if (baseUrl != null && !baseUrl.isEmpty()) {
            options.baseUrl(baseUrl);
        }
        // Only when set: an unset value must leave the SDK's own default in place, not a copy of it.
        config.getMaxRetries().ifPresent(options::maxRetries);

        return options;
    }

    /**
     * Creates a new OpenAILlmClient with custom client (for testing).
     *
     * @param config
     *            The OpenAI configuration
     * @param client
     *            The OpenAI client
     */
    OpenAILlmClient(OpenAIConfig config, OpenAIClient client) {
        this.config = Objects.requireNonNull(config, "Config cannot be null");
        this.client = Objects.requireNonNull(client, "Client cannot be null");
        // No transport of this module's under a supplied client: the abort objects are still opened and released,
        // and their keys still go on the params, but nothing looks them up.
        this.transport = null;
        this.converter = new OpenAIMessageConverter();
        this.responsesConverter = new OpenAIResponsesMessageConverter();
        this.responsesRequestFactory = new OpenAIResponsesRequestFactory(this.responsesConverter, this.config,
                this::reportDivergence, this::reportRecurringDivergence);
    }

    /**
     * This module's transport under the SDK client, for the resource checks in tests; empty under a supplied client.
     */
    Optional<OpenAIAbortableHttpClient> transport() {
        return Optional.ofNullable(transport);
    }

    @Override
    public LlmResponse sendMessage(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
            LlmModel modelConfig) {
        Objects.requireNonNull(systemPrompt, "System prompt cannot be null");
        Objects.requireNonNull(messages, "Messages cannot be null");
        Objects.requireNonNull(tools, "Tools cannot be null");
        Objects.requireNonNull(modelConfig, "Model config cannot be null");

        // Built before the try, exactly where buildRequest used to run: a failure while building the request escapes
        // unmapped, as it does today, rather than being accidentally improved or worsened by the refactor.
        final OpenAIEndpointExchange exchange = exchangeFor(systemPrompt, messages, tools, modelConfig, null);

        try {
            // Call OpenAI API. When the caller set a per-request timeout, pass it through as a
            // RequestOptions override; otherwise keep the single-argument overload so the client-wide default timeout
            // applies unchanged (zero behaviour change for the common case).
            return exchange.callBlocking(perRequestOptions(modelConfig));

        } catch (LlmClientException e) {
            // Do not double-wrap framework exceptions propagated from response conversion.
            throw e;
        } catch (Exception e) {
            log.error("OpenAI API call failed: {}", e.getMessage(), e);
            throw OpenAIExceptionMapper.map(e, "OpenAI API call failed");
        }
    }

    @Override
    public LlmResponse sendMessage(SystemPromptParts systemPromptParts, List<Message> messages,
            List<ToolDefinition> tools, LlmModel modelConfig, LlmCallMetadata metadata, LlmCancellation cancellation) {
        Objects.requireNonNull(systemPromptParts, "systemPromptParts");
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(tools, "tools");
        Objects.requireNonNull(modelConfig, "modelConfig");
        Objects.requireNonNull(metadata, "metadata");
        Objects.requireNonNull(cancellation, "cancellation");

        // Non-streaming in-flight abort: a blocking chat().completions().create() call exposes no handle we can
        // trip mid-flight, so on its own it can only observe cancellation at the next iteration boundary. When the
        // caller supplied a live cancellation token, route the non-streaming request through the streaming path —
        // which owns the per-call abort object whose lever cancels the transport — and reassemble the aggregated
        // chunks into a single response. The caller wanted a non-streaming *result*, not incremental delivery, so chunk
        // emissions are discarded; usage is still requested (includeUsage defaults to true, wiring
        // stream_options.include_usage) so token accounting matches the blocking path. When the token can never fire
        // (LlmCancellation.none(), the common non-cancellation case), keep the cheaper single-shot blocking call. It
        // runs over this module's transport like every other call, which is behaviourally equivalent to the SDK's
        // adapter for the settings this module passes (see OpenAIAbortableHttpClient for what is not replicated).
        if (!cancellation.isSupported()) {
            return sendMessage(systemPromptParts, messages, tools, modelConfig, metadata);
        }
        return sendMessageStreaming(systemPromptParts, messages, tools, modelConfig, metadata,
                LlmStreamingOptions.defaults(), LlmStreamSink.discarding(), cancellation);
    }

    @Override
    public LlmResponse sendMessageStreaming(SystemPromptParts systemPromptParts, List<Message> messages,
            List<ToolDefinition> tools, LlmModel modelConfig, LlmCallMetadata metadata, LlmStreamingOptions options,
            LlmStreamSink sink) {
        Objects.requireNonNull(systemPromptParts, "systemPromptParts");
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(tools, "tools");
        Objects.requireNonNull(modelConfig, "modelConfig");
        Objects.requireNonNull(metadata, "metadata");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(sink, "sink");

        return sendMessageStreaming(systemPromptParts, messages, tools, modelConfig, metadata, options, sink,
                LlmCancellation.none());
    }

    @Override
    public LlmResponse sendMessageStreaming(SystemPromptParts systemPromptParts, List<Message> messages,
            List<ToolDefinition> tools, LlmModel modelConfig, LlmCallMetadata metadata, LlmStreamingOptions options,
            LlmStreamSink sink, LlmCancellation cancellation) {
        Objects.requireNonNull(systemPromptParts, "systemPromptParts");
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(tools, "tools");
        Objects.requireNonNull(modelConfig, "modelConfig");
        Objects.requireNonNull(metadata, "metadata");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(cancellation, "cancellation");

        // Fast path: cancelled before we open the HTTP connection.
        if (cancellation.isCancelled()) {
            throw new LlmCallCancelledException("OpenAI streaming call cancelled before start");
        }

        final OpenAIEndpointExchange exchange = exchangeFor(systemPromptParts.concatenated(), messages, tools,
                modelConfig, options);
        final ChunkAggregator aggregator = new ChunkAggregator();

        // A per-request timeout, when set, also bounds the streaming call (worst-case ceiling incl. no-progress
        // stalls); when unset, keep the single-argument overload so the client-wide default applies unchanged.
        final RequestOptions requestOptions = perRequestOptions(modelConfig);
        // A token that can never fire (LlmCancellation.none()) gets no abort object at all: nothing to register and
        // no key on the params, so the transport hook finds no entry and the attempt runs as a plain OkHttp call.
        final OpenAICallAbort abort = cancellation.isSupported() ? aborts.open() : null;
        try {
            if (abort != null) {
                // The abort lever, registered BEFORE the request goes out: a trip during the header wait, or during
                // any retry the SDK makes inside this call, cancels the attempt in flight, and the transport hook
                // refuses to send another. If the token already fired, onCancel runs the lever now and the first
                // attempt is refused before a byte is sent. The lever cuts the transport only; the mapper then sees
                // the SDK's I/O failure and classifies it by the token and the terminal event (a cut after the
                // terminal event still returns the whole answer), and the catch blocks below map whatever reaches
                // them. StreamResponse.close() is not the lever: it is the consumer thread's cleanup, run once in
                // closeHandle after this thread's read unwound.
                cancellation.onCancel(abort::abort);
            }
            final OpenAIStreamHandle handle = exchange.openStream(requestOptions, sink, aggregator, cancellation,
                    abort);
            consumeAndClose(handle);
        } catch (LlmCallCancelledException e) {
            throw e;
        } catch (LlmClientException e) {
            if (cancellation.isCancelled()) {
                throw new LlmCallCancelledException("OpenAI streaming call aborted by cancellation", e);
            }
            throw e;
        } catch (Exception e) {
            // A cut stream surfaces here as the SDK's I/O failure, or as the transport's OpenAICallAbortedException
            // when the hook refused or cut an attempt; under a tripped token both are the cancellation they are
            // (terminal, non-retryable), not a generic transient failure.
            if (cancellation.isCancelled()) {
                throw new LlmCallCancelledException("OpenAI streaming call aborted by cancellation", e);
            }
            log.error("OpenAI streaming call failed: {}", e.getMessage(), e);
            throw OpenAIExceptionMapper.map(e, "OpenAI streaming call failed");
        } finally {
            // The call is over, whichever way: a late abort finds nothing to cut, and the hook finds no entry.
            if (abort != null) {
                aborts.release(abort);
            }
        }

        return aggregator.toLlmResponse();
    }

    /**
     * Drains the handle and closes it, on this thread, exactly once.
     *
     * <p>
     * Not try-with-resources, because that classifies a close failure after a whole answer as a provider failure,
     * which the gateway would retry — a second full response, billed twice, for a socket that did not close cleanly.
     * The response is whole and billed; it is returned, and the close failure is logged at WARN. After a cancellation
     * or a provider failure the close failure is attached to the thrown exception as suppressed, so the primary
     * exception is still the cancellation or the mapped failure.
     */
    private static void consumeAndClose(OpenAIStreamHandle handle) {
        Throwable failure = null;
        try {
            handle.consume();
        } catch (Throwable t) {
            failure = t;
            throw t;
        } finally {
            closeHandle(handle, failure);
        }
    }

    private static void closeHandle(OpenAIStreamHandle handle, Throwable failure) {
        try {
            handle.close();
        } catch (RuntimeException e) {
            if (failure != null) {
                failure.addSuppressed(e);
                return;
            }
            // OkHttp has already marked the connection unusable; the transport cancelled the call on top. Nothing
            // leaks, and the answer is whole.
            log.warn("OpenAI stream did not close cleanly after a complete response; the response is returned", e);
        }
    }

    /**
     * Picks the endpoint for this request and builds its parameters.
     *
     * <p>
     * The model name is resolved once — the request's {@link LlmModel} overrides this client's configured model — and
     * everything that varies per model comes back through the capability registry, so there is still no model-name
     * string anywhere in this decision. That the name comes from the <em>request</em> is what makes the choice
     * per-request rather than per-client: a {@code gpt-4o} compaction call inside a {@code gpt-5.x} session is the
     * ordinary case, not an exotic one, and it must reach Chat Completions while its session reaches Responses.
     *
     * <p>
     * The provider name is resolved here for the same reason and at the same moment, then handed to both halves of
     * the reasoning round trip, so the name a trace is tagged with is the name it is later matched against.
     *
     * <p>
     * Two inputs, answering two different questions. {@link ModelCapabilities#supportsReasoningTraceRoundTrip()}
     * says what the <em>model</em> does; {@link OpenAIConfig#getEndpoint()} says which endpoint this
     * <em>deployment</em> uses, and only {@link OpenAiEndpoint#AUTO} hands the choice to the model. Under it, a model
     * whose capabilities could not be resolved degrades to {@link ModelCapabilities#unknown()}, whose answer is
     * {@code false}, so an unresolvable model is never routed to the new endpoint unless the deployment says so.
     *
     * @param streamingOptions
     *            when non-null, enables {@code stream_options.include_usage} per the caller's preference on the Chat
     *            path; when null the request is built for the synchronous path. The Responses API has no counterpart
     *            — its {@code stream_options} carries only {@code include_obfuscation} — because usage is not opt-in
     *            there.
     */
    private OpenAIEndpointExchange exchangeFor(String systemPrompt, List<Message> messages, List<ToolDefinition> tools,
            LlmModel modelConfig, LlmStreamingOptions streamingOptions) {
        final String modelName = modelConfig.getName().orElse(config.getModel());
        final ModelCapabilities capabilities = capabilitiesFor(modelName);
        // Resolved once for the request: the agent's model.reasoningSummary over this client's key. The request
        // factory resolves the same answer, so the stream's gate opens exactly when the ask went out.
        final Optional<OpenAiReasoningSummary> requestedSummary = OpenAiRequestParameters.requestedSummary(modelConfig,
                config);

        if (routesToResponses(capabilities)) {
            // Read once, and used on both sides of the round trip: the request factory decides which stored traces
            // are ours, the exchange tags the ones that come back. getProviderName() is overridable, so resolving it
            // in two places at two times is how a subclass ends up tagging traces it then drops as foreign.
            final String providerName = getProviderName();
            reportForcedWithoutRoundTrip(capabilities, modelName);
            return new OpenAIResponsesExchange(client, responsesConverter,
                    responsesRequestFactory.build(systemPrompt, messages, tools, modelConfig, capabilities, modelName,
                            providerName),
                    providerName, this::reportRecurringDivergence, requestedSummary.isPresent(),
                    capabilities.supportsReasoningTraceRoundTrip());
        }
        reportInertReasoningSummary(requestedSummary, capabilities, modelName);
        return new OpenAIChatCompletionsExchange(client, converter, buildChatRequest(systemPrompt, messages, tools,
                modelConfig, streamingOptions, capabilities, modelName));
    }

    /**
     * Whether this request goes to {@code /v1/responses}: always under {@link OpenAiEndpoint#RESPONSES}, never under
     * {@link OpenAiEndpoint#CHAT_COMPLETIONS}, and under {@link OpenAiEndpoint#AUTO} when the model's row does the
     * reasoning trace round trip — the only one of the three the model decides.
     */
    private boolean routesToResponses(ModelCapabilities capabilities) {
        return switch (config.getEndpoint()) {
            case RESPONSES -> true;
            case CHAT_COMPLETIONS -> false;
            case AUTO -> capabilities.supportsReasoningTraceRoundTrip();
        };
    }

    /**
     * Says once per model that a request bound for {@code /v1/responses} carries no reasoning items.
     *
     * <p>
     * The capability, not the endpoint, decides whether they are asked for and replayed — which is what keeps
     * {@link OpenAiEndpoint#RESPONSES} a routing choice rather than a claim about the model; the request factory
     * reads the same flag. A model forced here whose row does not do the round trip therefore gets neither
     * {@code include: ["reasoning.encrypted_content"]} nor the session's stored traces. Said because a deployment that
     * forced the endpoint may well expect the round trip to come with it.
     */
    private void reportForcedWithoutRoundTrip(ModelCapabilities capabilities, String modelName) {
        if (capabilities.supportsReasoningTraceRoundTrip()) {
            return;
        }
        reportDivergence("reasoningTraceRoundTripOff@" + modelName,
                "{} is sent to the Responses API because this client's endpoint is RESPONSES, but its capability row "
                        + "does not say it replays reasoning items, so none are requested or replayed. Declare "
                        + "supportsReasoningTraceRoundTrip: true for the model if it does.",
                modelName);
    }

    /**
     * Says once that {@code reasoningSummary} reaches nothing because this request went to Chat Completions.
     *
     * <p>
     * {@code reasoning.summary} is a Responses parameter and Chat Completions has no counterpart — no ask goes out, no
     * summary events come back, and nothing else in the system would tell an operator that the key they set is inert.
     * That is the "configured and never read" state this client reports everywhere else, and it is a different thing
     * from a model that received the ask and ignored it: that one is quiet because the model produced no summary,
     * which is honest, while this one is quiet because nobody asked.
     *
     * <p>
     * The message names which of the two conditions routed the request, because the remedies differ: a model that
     * does not do the reasoning round trip needs a different model, while
     * {@link OpenAiEndpoint#CHAT_COMPLETIONS} is a switch the operator set. Once per signature rather than per call,
     * for {@link #reportDivergence}'s stated reason — both are properties of the configuration.
     */
    private void reportInertReasoningSummary(Optional<OpenAiReasoningSummary> requestedSummary,
            ModelCapabilities capabilities, String modelName) {
        if (requestedSummary.isEmpty()) {
            return;
        }
        if (config.getEndpoint() == OpenAiEndpoint.AUTO) {
            reportDivergence("reasoningSummaryOffResponsesPath@" + modelName,
                    "reasoningSummary {} is set on this request but {} is not routed to the Responses API (it does not "
                            + "support the reasoning trace round trip), and Chat Completions has no reasoning.summary "
                            + "parameter. Nothing is asked for and no reasoning text streams.",
                    requestedSummary.get(), modelName);
            return;
        }
        reportDivergence("reasoningSummaryWithResponsesDisabled@" + modelName,
                "reasoningSummary {} is set on this request but this client's endpoint is CHAT_COMPLETIONS, so {} "
                        + "goes to Chat Completions, which has no reasoning.summary parameter. Nothing is asked for "
                        + "and no reasoning text streams. Set the endpoint to AUTO or RESPONSES to act on it.",
                requestedSummary.get(), modelName);
    }

    /**
     * Builds a {@link ChatCompletionCreateParams} request shared by both the synchronous and streaming entry points.
     *
     * @param streamingOptions
     *            when non-null, enables {@code stream_options.include_usage} per the caller's preference; when null
     *            the request is built for the synchronous path.
     */
    private ChatCompletionCreateParams buildChatRequest(String systemPrompt, List<Message> messages,
            List<ToolDefinition> tools, LlmModel modelConfig, LlmStreamingOptions streamingOptions,
            ModelCapabilities capabilities, String modelName) {
        List<ChatCompletionMessageParam> chatMessages = buildChatMessages(systemPrompt, messages);

        ChatCompletionCreateParams.Builder requestBuilder = ChatCompletionCreateParams.builder().model(modelName)
                .messages(chatMessages)
                .maxCompletionTokens((long) modelConfig.getMaxTokens().orElse(config.getMaxTokens()));

        applySamplingParameters(requestBuilder, modelConfig, capabilities, modelName);
        applyReasoningEffort(requestBuilder, modelConfig, capabilities, modelName, tools);

        if (!tools.isEmpty()) {
            List<ChatCompletionTool> openaiTools = converter.convertTools(tools);
            requestBuilder.tools(openaiTools);
        }

        if (streamingOptions != null) {
            requestBuilder.streamOptions(
                    ChatCompletionStreamOptions.builder().includeUsage(streamingOptions.isIncludeUsage()).build());
        }

        return requestBuilder.build();
    }

    /**
     * Sets {@code temperature} / {@code top_p} / the two penalties, or sets none of them.
     *
     * <p>
     * "Sets none of them" means the setters are never called. It cannot be expressed as passing {@code null} or an
     * empty {@link Optional}: both SDK overloads route through {@code JsonField.ofNullable}, which turns null into
     * {@code JsonNull} and puts {@code "temperature": null} on the wire — and a model that rejects the parameter
     * rejects it by <em>presence</em>, so the null form fails exactly like the value form. That is why the capability
     * check branches before the builder call rather than computing a nullable effective value.
     *
     * <p>
     * When sampling is accepted, a parameter is set if and only if somebody put a value on the request: the request's
     * {@link LlmModel} first, then this client's {@link OpenAIConfig}. There is no third step — this client does not
     * manufacture a sampling value nobody asked for, so an unconfigured request leaves the server's own default in
     * force. All four parameters resolve and apply identically.
     */
    private void applySamplingParameters(ChatCompletionCreateParams.Builder requestBuilder, LlmModel modelConfig,
            ModelCapabilities capabilities, String modelName) {
        // The rule itself lives in OpenAiRequestParameters, because it is the same rule on both endpoints and a
        // second copy would drift silently. The reporter is this client's own method so that the WARN keeps this
        // class's logger and its single once-per-signature set no matter which endpoint the request took.
        OpenAiRequestParameters.applySampling(modelConfig, config, capabilities, modelName,
                new ChatSamplingSink(requestBuilder), this::reportDivergence);
    }

    /** Applies accepted sampling values to a Chat Completions request; all four parameters exist on this endpoint. */
    private static final class ChatSamplingSink implements OpenAiRequestParameters.SamplingSink {

        private final ChatCompletionCreateParams.Builder builder;

        private ChatSamplingSink(ChatCompletionCreateParams.Builder builder) {
            this.builder = builder;
        }

        @Override
        public void temperature(double value) {
            builder.temperature(value);
        }

        @Override
        public void topP(double value) {
            builder.topP(value);
        }

        @Override
        public void presencePenalty(double value) {
            builder.presencePenalty(value);
        }

        @Override
        public void frequencyPenalty(double value) {
            builder.frequencyPenalty(value);
        }
    }

    /**
     * Sets {@code reasoning_effort}, or leaves it off.
     *
     * <p>
     * Three ways it comes off, and only the second is a Chat Completions rule. A model that takes no reasoning effort
     * gets nothing, which is what every release before this one sent to every model. A model that takes one but
     * cannot combine it with tools has the effort <em>omitted</em> whenever tools are present — that middle case is
     * the endpoint's, and {@code /v1/responses} deliberately has no counterpart to it. A rung the model's ladder does
     * not have is omitted by {@link OpenAiRequestParameters#maySendEffort}, which is <em>shared</em> with the other
     * endpoint precisely because it is a fact about the model rather than about this request surface. Otherwise the
     * configured effort goes through as asked, or nothing does when none was configured.
     *
     * <p>
     * The middle case used to send {@link ReasoningEffort#NONE} explicitly, on the theory that omission would leave
     * the server's own default of {@code medium} in force and fail. Measured against the live API on 2026-09-09, both
     * halves of that were wrong: {@code none} is not an accepted value for these models ({@code gpt-5-nano} answers
     * <em>Supported values are: 'minimal', 'low', 'medium', and 'high'</em>), while a tools request that simply omits
     * the parameter returns 200. So the remedy is omission, and sending {@code NONE} was itself the bug. The probe
     * table is in section 6.3 of {@code docs/design/llm/model-capabilities.md}.
     */
    private void applyReasoningEffort(ChatCompletionCreateParams.Builder requestBuilder, LlmModel modelConfig,
            ModelCapabilities capabilities, String modelName, List<ToolDefinition> tools) {
        final Optional<ReasoningEffort> requested = OpenAiRequestParameters.requestedEffort(modelConfig, config);

        if (!capabilities.supportsReasoningEffort()) {
            requested.ifPresent(effort -> OpenAiRequestParameters.reportUnsupportedEffort(effort, modelName,
                    this::reportDivergence));
            return;
        }

        // Endpoint rule, and the only one of the three that is: it exists because Chat Completions is where tools and
        // reasoning were believed to conflict. It stays here rather than in OpenAiRequestParameters for that reason.
        if (!tools.isEmpty() && !capabilities.supportsToolsWithReasoning()) {
            requested.ifPresent(effort -> reportDivergence("reasoningEffortOmitted=" + effort + "@" + modelName,
                    "reasoningEffort {} is set on this request but {} does not accept tools together with reasoning; "
                            + "it is being omitted for this call.",
                    effort, modelName));
            reportForcedChatToolsWithoutNone(Optional.empty(), capabilities, modelName, tools);
            return;
        }

        // Model rule, shared with the Responses path: NONE is off every OpenAI ladder measured to date except
        // gpt-5.6-terra's, gpt-6-sol's and gpt-6-luna's, MINIMAL is off the o-series one, and MINIMAL is off those
        // three too -- which is why the
        // capability is the set of accepted rungs rather than the lowest one.
        if (requested.isPresent() && !OpenAiRequestParameters.maySendEffort(requested.get(), capabilities, modelName,
                this::reportDivergence)) {
            // Omitted, so what goes out is tools with no effort at all — which is itself one of the refused shapes.
            reportForcedChatToolsWithoutNone(Optional.empty(), capabilities, modelName, tools);
            return;
        }

        reportForcedChatToolsWithoutNone(requested, capabilities, modelName, tools);
        requested.ifPresent(effort -> requestBuilder.reasoningEffort(OpenAiReasoningEfforts.toWire(effort)));
    }

    /**
     * Says that a tools request is about to go out in a shape {@code api.openai.com} is measured to refuse.
     *
     * <p>
     * A model whose row does the reasoning round trip belongs on {@code /v1/responses}; it is on Chat Completions here
     * only because the endpoint is {@link OpenAiEndpoint#CHAT_COMPLETIONS}. For such a model whose ladder holds
     * {@link ReasoningEffort#NONE}, that endpoint answers a request carrying function tools with a 400 unless
     * {@code reasoning_effort} is {@code none}. On {@code gpt-5.6-terra} every rung was measured: on 2026-09-10 with
     * no effort and on 2026-10-05 with {@code low}, {@code medium} and {@code high}, each <em>"Function tools with
     * reasoning_effort are not supported … use /v1/responses or set reasoning_effort to 'none'"</em>. The
     * {@code gpt-6-sol} and {@code gpt-6-luna} rows have the same shape and reach this warning too; for them the
     * refusal without an effort and the acceptance at {@code none} were measured on 2026-10-14, and the refusal at
     * the other rungs is inferred from terra and the vendor guide. The row's {@code supportsToolsWithReasoning} is a
     * fact about the other endpoint, so the tools rule above does not catch it.
     *
     * <p>
     * <strong>Reported, not repaired.</strong> Sending {@code none} in place of what was configured would put a
     * request on the wire that nobody made — the rule {@link OpenAiRequestParameters#maySendEffort} states — and the
     * switch exists for gateways, which may answer differently from the server this was measured against. So the
     * request goes out as configured and the operator is told what was measured and what the two exits are. A model
     * with no {@code none} rung is not reported: the server's stated exit does not exist for it and nothing measured
     * says its request fails.
     *
     * @param requested
     *            the effort about to be sent, or empty when none is — because none was configured, or because a gate
     *            above omitted the one that was
     * @param capabilities
     *            the resolved capabilities
     * @param modelName
     *            the resolved model name, for the warning text
     * @param tools
     *            the tools on this request
     */
    private void reportForcedChatToolsWithoutNone(Optional<ReasoningEffort> requested, ModelCapabilities capabilities,
            String modelName, List<ToolDefinition> tools) {
        if (tools.isEmpty() || config.getEndpoint() != OpenAiEndpoint.CHAT_COMPLETIONS
                || !capabilities.supportsReasoningTraceRoundTrip()
                || !capabilities.acceptedReasoningEfforts().contains(ReasoningEffort.NONE)
                || requested.filter(ReasoningEffort.NONE::equals).isPresent()) {
            return;
        }
        final String carried = requested.map(effort -> "reasoningEffort " + effort).orElse("no reasoningEffort");
        reportDivergence("forcedChatToolsWithoutNone=" + carried + "@" + modelName,
                "{} is on Chat Completions because this client's endpoint is CHAT_COMPLETIONS, and this request "
                        + "carries tools with {}. api.openai.com refuses function tools on Chat Completions for the "
                        + "models whose capabilities look like this -- gpt-5.6-terra, gpt-6-sol and gpt-6-luna -- "
                        + "unless reasoning_effort is 'none' (HTTP 400). "
                        + "The request is sent as configured. If it is refused, set reasoningEffort: none or set the "
                        + "endpoint to AUTO or RESPONSES.",
                modelName, carried);
    }

    /**
     * Resolves the model's capabilities, degrading to {@link ModelCapabilities#unknown()} if the registry misbehaves.
     *
     * <p>
     * The registry is caller-supplied, and {@link #exchangeFor} — this method's only caller — runs <em>outside</em>
     * the streaming path's try: an exception escaping here would bypass both the exception mapper and
     * the cancellation classification. Swallowing it applies this SPI's own fail-open rule to the SPI itself, so a
     * third-party bug costs a warning rather than the request.
     */
    private ModelCapabilities capabilitiesFor(String modelName) {
        try {
            final ModelCapabilities resolved = config.getModelCapabilityRegistry().resolve(modelName);
            if (resolved == null) {
                // resolve() is documented as total, but an implementation may override the default method and break
                // that. Reported rather than absorbed: the throwing branch below warns, and a silent degradation
                // sitting beside a reported one teaches an operator that capability lookups never fail.
                reportDivergence("capabilityLookupReturnedNull@" + modelName,
                        "Model capability lookup for {} returned null, which its contract forbids; treating the "
                                + "model as unknown, so the request keeps its default shape.",
                        modelName);
                return ModelCapabilities.unknown();
            }
            return resolved;
        } catch (RuntimeException e) {
            reportDivergence("capabilityLookupFailed@" + modelName,
                    "Model capability lookup for {} failed ({}); treating the model as unknown, so the request keeps "
                            + "its default shape.",
                    modelName, e.toString());
            return ModelCapabilities.unknown();
        }
    }

    /**
     * Reports, at most once per distinct signature, that this provider is not sending a configured value as given.
     *
     * <p>
     * {@code WARN} rather than {@code DEBUG} because the observable outcome is a request that <em>succeeds</em> with
     * settings other than the ones configured: there is no error, no status code, and nothing else in the system that
     * would tell an operator the two differ. At {@code DEBUG} the divergence exists but nobody sees it, which is
     * indistinguishable from it not happening.
     *
     * <p>
     * Once per signature rather than once per call because its callers — {@link #exchangeFor} and everything it
     * builds a request through — all run on every ReAct iteration: a value set once in an agent definition would
     * otherwise warn for the lifetime of the process. Conditions of the traffic rather than of the configuration go
     * through {@link #reportRecurringDivergence} instead.
     *
     * @param signature
     *            parameter, value and model, the key that decides whether this has already been said
     * @param message
     *            SLF4J-formatted message
     * @param args
     *            values for the message placeholders
     */
    private void reportDivergence(String signature, String message, Object... args) {
        // size() before add() can let a burst of concurrent first-time divergences overshoot the cap by the number of
        // threads in flight. That is a bounded, harmless overshoot, and paying for exactness here would mean locking
        // on a path that runs once per LLM call.
        if (reportedDivergences.size() >= MAX_REPORTED_DIVERGENCES || !reportedDivergences.add(signature)) {
            return;
        }
        log.warn(message, args);
    }

    /**
     * Reports a divergence that is a property of the <em>traffic</em> rather than of the configuration, on the 1st,
     * 10th, 100th … occurrence.
     *
     * <p>
     * {@link #reportDivergence}'s once-per-signature rule is right for a value someone typed into an agent definition
     * and wrong for a dropped reasoning trace: those signatures are constant, so once-only would describe the first
     * occurrence and then say nothing while the condition ran for the rest of the process. The count in the message is
     * the point — one line means it happened once, and a line saying "occurrence 100" means the feature is off.
     *
     * <p>
     * Deliberately a copy of {@code AnthropicLlmClient}'s rather than a shared helper: the WARN has to come from this
     * client's logger and the register is per client (request-parameters.md §6).
     *
     * @param signature
     *            the condition, the key that decides whether this has already been said
     * @param message
     *            SLF4J-formatted message; one extra {@code {}} placeholder is appended for the count past the first
     * @param args
     *            values for the message placeholders
     */
    private void reportRecurringDivergence(String signature, String message, Object... args) {
        final AtomicLong counter = recurringDivergences.get(signature);
        if (counter == null && recurringDivergences.size() >= MAX_REPORTED_DIVERGENCES) {
            return;
        }
        final long count = recurringDivergences.computeIfAbsent(signature, key -> new AtomicLong()).incrementAndGet();
        if (!isReportableOccurrence(count)) {
            return;
        }
        if (count == 1) {
            log.warn(message, args);
            return;
        }
        final Object[] withCount = Arrays.copyOf(args, args.length + 1);
        withCount[args.length] = count;
        log.warn(message + " (occurrence {}; this condition is reported at 1, 10, 100 … so the gaps are silent)",
                withCount);
    }

    /**
     * Whether this occurrence is one of the ones that gets a line: 1, 10, 100, 1000 …
     *
     * <p>
     * Computed by dividing rather than by multiplying up to the count, because {@code threshold *= 10} overflows to a
     * negative on a long-lived process and a loop guarded on {@code <= count} would then never end.
     */
    private static boolean isReportableOccurrence(long count) {
        if (count <= 0) {
            return false;
        }
        long remaining = count;
        while (remaining % 10 == 0) {
            remaining /= 10;
        }
        return remaining == 1;
    }

    /**
     * Builds a per-request {@link RequestOptions} carrying the model's {@code requestTimeout} worst-case ceiling,
     * or {@code null} when no per-request timeout is set.
     *
     * <p>
     * Returning {@code null} lets the caller keep the single-argument SDK overload, so the client-wide
     * {@link OpenAIConfig#getTimeout()} default applies unchanged — a true no-op for the common case. The
     * single-{@link java.time.Duration} {@code timeout(...)} sets the overall request ceiling; connect/read/write
     * fall back to the client defaults via the SDK's {@code applyDefaults}.
     */
    private RequestOptions perRequestOptions(LlmModel modelConfig) {
        return modelConfig.getRequestTimeout().map(timeout -> RequestOptions.builder().timeout(timeout).build())
                .orElse(null);
    }

    @Override
    public String getProviderName() {
        return "OpenAI";
    }

    @Override
    public Optional<String> getDefaultModelName() {
        return Optional.of(config.getModel());
    }

    /**
     * Closes the SDK client, which closes the transport under it — for a client built from {@link OpenAIConfig}, this
     * module's {@link OpenAIAbortableHttpClient} and the {@code okhttp3.OkHttpClient} it owns (dispatcher threads,
     * pooled connections). Idempotent: only the first call closes anything. Calls in flight are not cancelled.
     *
     * <p>
     * Calls made after {@code close()} are not supported: nothing refuses them up front, and what they do is the
     * closed transport's business.
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            client.close();
        }
    }

    /**
     * Builds chat messages including system prompt.
     *
     * @param systemPrompt
     *            The system prompt
     * @param messages
     *            The conversation messages
     * @return List of chat messages
     */
    private List<ChatCompletionMessageParam> buildChatMessages(String systemPrompt, List<Message> messages) {
        List<ChatCompletionMessageParam> chatMessages = new ArrayList<>();

        // Add system message
        chatMessages.add(ChatCompletionMessageParam
                .ofSystem(ChatCompletionSystemMessageParam.builder().content(systemPrompt).build()));

        // Add conversation messages (with role conversion)
        chatMessages.addAll(converter.convertMessages(messages));

        return chatMessages;
    }
}
