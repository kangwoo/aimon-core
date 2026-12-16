package at.aimon.spring.boot.autoconfigure;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.DeprecatedConfigurationProperty;

import at.aimon.bootstrap.runtime.AgentRuntimeEviction;
import at.aimon.bootstrap.spec.AgentRuntimeSpec;
import at.aimon.bootstrap.spec.ExecutionEnvironmentSpec;
import at.aimon.bootstrap.spec.SessionSpec;
import at.aimon.core.agent.ContextEngineKind;
import at.aimon.core.agent.session.transcript.SessionLogFormat;
import at.aimon.core.agent.tool.ShellEngineToolScope;
import at.aimon.core.filesystem.VirtualFileSystems;
import at.aimon.core.knowledge.SimpleDocumentChunker;
import at.aimon.core.llm.ReasoningEffort;
import at.aimon.core.llm.capability.InMemoryModelCapabilityRegistry;
import at.aimon.core.llm.capability.ModelCapabilityDeclaration;
import at.aimon.core.llm.capability.ThinkingDialect;
import at.aimon.core.memory.MemoryInjectionMode;
import at.aimon.core.programmatic.CodeExecutionLimits;
import at.aimon.core.tools.artifact.ArtifactPolicy;
import at.aimon.core.tracing.TracePayloadPolicy;
import at.aimon.core.tracing.impl.InMemoryTraceSpanStore;
import at.aimon.session.routing.DeploymentMode;
import at.aimon.session.routing.resume.TurnResumePolicy;
import at.aimon.session.routing.wake.WakePolicy;

/**
 * Binding target for the {@code aimon.*} configuration tree.
 *
 * <p>
 * <b>Why this class has setters.</b> Every other value type in AIMON is immutable with a builder — see
 * {@code .claude/rules/immutability-pattern.md}. This one is not, and the exception is deliberate: a
 * {@code @ConfigurationProperties} class is a binding target owned by the framework, not a domain object.
 * JavaBean binding is the shape Spring Boot's configuration processor understands best (relaxed binding,
 * partial overrides across profiles, {@code @ConfigurationProperties} scanning, IDE metadata), and a
 * constructor-bound immutable variant would trade all of that for an immutability that nothing in the
 * application ever observes — the bean is populated once at startup and read-only from then on.
 *
 * <p>
 * <b>Why validation lives in {@link #afterPropertiesSet()}.</b> The failure a user is most likely to hit is an
 * empty configuration, and the message they get has to name the property that would fix it. Validating inside
 * whichever slice happens to need the value first would make that message depend on bean creation order, which
 * is not something this starter controls. This bean is a dependency of every slice, so its initialization
 * always runs first — putting the checks here makes the message deterministic. The one check that is
 * <em>not</em> here is the workspace write probe: it is I/O, it belongs with the filesystem concern, and it is
 * the filesystem slice that knows whether the workspace is even going to be used.
 *
 * <p>
 * <b>Why the checks are hand-written rather than JSR-380 annotations.</b> {@code @Validated} on a
 * {@code @ConfigurationProperties} class is not a validation guarantee — it is a request that Boot honours only
 * when a JSR-303 provider is on the classpath. {@code ConfigurationPropertiesBinder} looks up its JSR-303
 * validator behind an {@code isJsr303Present} check and installs nothing when the answer is no, so annotating
 * this class without forcing {@code hibernate-validator} onto every application that embeds AIMON would produce
 * constraints that are silently unenforced — the failure mode these checks exist to remove, reintroduced one
 * layer up. Forcing the dependency is the other half of a choice with no good side: a starter should not add a
 * validation engine to someone's deployment for rules that fit in the methods below. The one thing annotations
 * would have given for free — the property path in the message — is written out by hand here instead.
 *
 * <p>
 * <b>Declared and rejected beats undeclared.</b> Several selectors below accept values this version cannot yet
 * honour, and they are bound anyway so that {@link #afterPropertiesSet()} can refuse them by name. Leaving them
 * undeclared is not the safer option: Boot ignores unknown properties in silence, so the configuration would
 * read as if it had taken effect. A property that binds and does nothing is worse than one that does not exist;
 * a property that binds and says why it cannot work yet is better than either.
 *
 * <p>
 * Only the checks that hold regardless of which beans exist live here. Whether {@code aimon.llm.api-key} is
 * required, for instance, depends on whether the application defined its own {@code LlmClient} — so that check
 * belongs in the LLM slice, after {@code @ConditionalOnMissingBean} has answered the question. This bean cannot
 * see beans, and guessing from here would reject a configuration that is in fact complete.
 */
@ConfigurationProperties(prefix = AimonProperties.PREFIX)
public class AimonProperties implements InitializingBean {

    /** Root prefix of every property this starter binds. */
    public static final String PREFIX = "aimon";

    /** Kill switch — {@code false} publishes a disabled facade and creates nothing else. */
    public static final String ENABLED = PREFIX + ".enabled";

    /** Refuse to start when the assembled stack reports any degraded capability. */
    public static final String FAIL_FAST = PREFIX + ".fail-fast";

    /** Directory the agent's file tools are rooted at. */
    public static final String WORKSPACE_ROOT = PREFIX + ".workspace.root";

    /** Whether startup verifies the workspace is writable. */
    public static final String WORKSPACE_ENSURE_WRITABLE = PREFIX + ".workspace.ensure-writable";

    /** Map of agent ref to agent settings. */
    public static final String AGENTS = PREFIX + ".agents";

    /**
     * Map of credential profile to its fields — {@code aimon.credentials.<profile>.<field>}.
     *
     * <p>
     * The plural is load-bearing rather than grammatical. The masking function this starter publishes
     * ({@code AimonObservabilityAutoConfiguration.ActuatorSanitizingConfiguration}) matches Boot's own word list,
     * whose one substring is {@code credentials}, and it tests the whole key rather than its last segment — so
     * every leaf under this prefix is masked no matter what the leaf is called, which is the only way an
     * arbitrarily-named tree can be covered by a name-based rule at all. Spelled {@code aimon.credential.*} the
     * same tree would print in full at {@code show-values=ALWAYS}. {@code AimonPropertyMaskingTest} pins this.
     */
    public static final String CREDENTIALS = PREFIX + ".credentials";

    /** Agent used by submits that do not name one. */
    public static final String DEFAULT_AGENT = PREFIX + ".agent-defaults.default-agent";

    /** What happens to a tenant runtime nobody is using. */
    public static final String AGENT_RUNTIME_EVICTION = PREFIX + ".agent-runtime.eviction";

    /** How long an unused tenant runtime is kept. */
    public static final String AGENT_RUNTIME_IDLE_TTL = PREFIX + ".agent-runtime.idle-ttl";

    /** How often idle tenant runtimes are looked for. */
    public static final String AGENT_RUNTIME_SWEEP_INTERVAL = PREFIX + ".agent-runtime.sweep-interval";

    /** Ceiling on tenant runtimes held at once. */
    public static final String AGENT_RUNTIME_MAX_ENTRIES = PREFIX + ".agent-runtime.max-entries";

    /** LLM vendor selector. */
    public static final String LLM_PROVIDER = PREFIX + ".llm.provider";

    /** Credential for the selected LLM vendor. */
    public static final String LLM_API_KEY = PREFIX + ".llm.api-key";

    /** Property name: {@code aimon.llm.model}. */
    public static final String LLM_MODEL = PREFIX + ".llm.model";

    /**
     * How hard the model should think — {@code aimon.llm.reasoning-effort}.
     *
     * <p>
     * Shared rather than {@code aimon.llm.<provider>.*}, and by the same rule that sent
     * {@link #LLM_ANTHROPIC}'s three keys the other way. Both of that rule's tests answer "no" here: the
     * <em>name</em> is the neutral SPI type's own ({@code at.aimon.core.llm.ReasoningEffort}), carrying no vendor
     * concept, and the question it answers — how much deliberation should this call spend — means the same thing of
     * either vendor. What each does with the answer differs (OpenAI has a rung parameter, Anthropic a token budget),
     * and translating that is what a neutral enum is for.
     *
     * <p>
     * Both branches read it, which is what makes the shared namespace honest rather than merely defensible.
     */
    public static final String LLM_REASONING_EFFORT = PREFIX + ".llm.reasoning-effort";

    /**
     * Map of model name to its capability declaration — {@code aimon.llm.model-capabilities.<model>.<flag>}.
     *
     * <p>
     * A map rather than a list because the model name <em>is</em> the identity, and because a map is what this
     * starter's own documentation guard can walk into: {@code AimonDocumentedPropertiesTest} records a wildcard
     * segment for a map and descends into its value type, while a {@code List<X>} is recorded as a leaf and its
     * fields never become known keys.
     *
     * <p>
     * The key stays under the shared {@code aimon.llm.*} namespace rather than moving to {@code aimon.llm.openai.*}
     * because neither test for a provider-specific key applies: the name carries no vendor concept — it names a
     * provider-neutral SPI — and the question it answers ("what does this model's request surface accept?") means the
     * same thing for every vendor. That was decided while only one branch read it, on the prediction that a second
     * consumer was coming; the Anthropic branch now reads it too, so the shared namespace is honest because both
     * branches consume it rather than because one of them refuses it by name.
     */
    public static final String LLM_MODEL_CAPABILITIES = PREFIX + ".llm.model-capabilities";

    /**
     * Anthropic-only settings — {@code aimon.llm.anthropic.*}.
     *
     * <p>
     * The first subtree under {@code aimon.llm} that is <em>not</em> shared, and it fills the slot the property
     * tree in {@code docs/design/integration/spring-boot-starter.md} §9.3 reserved before anything occupied it.
     * The rule that put it here is the one {@link #LLM_MODEL_CAPABILITIES} states and fails: a key goes to
     * {@code aimon.llm.<provider>.*} when its <em>name</em> carries a vendor concept or when the same key would
     * mean different things per vendor. All four keys below fail the first test — "thinking" is Anthropic's word
     * for the phenomenon this codebase otherwise calls {@code ReasoningEffort} / {@code ReasoningTrace},
     * {@code budget_tokens} is a literal field of the Anthropic request body, a "thinking block" is a signed
     * {@code thinking} content block on that vendor's wire, and {@code display} is a field inside that vendor's
     * {@code thinking} object.
     *
     * <p>
     * A block written under another provider is refused by name rather than ignored, from inside the branch that
     * actually runs — see {@code AimonLlmAutoConfiguration}.
     */
    public static final String LLM_ANTHROPIC = PREFIX + ".llm.anthropic";

    /** Which thinking dialect Anthropic requests speak. */
    public static final String LLM_ANTHROPIC_THINKING_MODE = LLM_ANTHROPIC + ".thinking-mode";

    /** Which HTTP header carries the Anthropic API key. */
    public static final String LLM_ANTHROPIC_API_KEY_HEADER = LLM_ANTHROPIC + ".api-key-header";

    /** Whether Anthropic requests ask for readable thinking text, and stream it. */
    public static final String LLM_ANTHROPIC_THINKING_DISPLAY = LLM_ANTHROPIC + ".thinking-display";

    /**
     * Explicit {@code budget_tokens} for the {@code extended} dialect.
     *
     * <p>
     * There is no sibling constant for {@code replay-thinking-blocks}: it is a boolean, so no value of it is
     * refusable and no message ever has to name it. These constants exist to be spoken, not to enumerate.
     */
    public static final String LLM_ANTHROPIC_THINKING_BUDGET_TOKENS = LLM_ANTHROPIC + ".thinking-budget-tokens";

    /**
     * The deployment's default {@code temperature} for Anthropic requests, {@code 0.0} to {@code 1.0}.
     *
     * <p>
     * A vendor key and not a shared {@code aimon.llm.temperature} by the second test of the rule that placed
     * {@link #LLM_ANTHROPIC}: the name is neutral, but the meaning is not — the same number is in range for one
     * vendor and out of range for the other, and one vendor has parameters the other has no counterpart for. It is
     * the only sampling key in this block because it is the only sampling value {@code AnthropicConfig} carries.
     */
    public static final String LLM_ANTHROPIC_TEMPERATURE = LLM_ANTHROPIC + ".temperature";

    /**
     * OpenAI-only settings — {@code aimon.llm.openai.*}.
     *
     * <p>
     * The second non-shared subtree under {@code aimon.llm}, opened by the same rule that put
     * {@link #LLM_ANTHROPIC} where it is and failing the same first test: {@code reasoning.summary} is the literal
     * path in the OpenAI request body and {@code auto} / {@code concise} / {@code detailed} is that vendor's value
     * vocabulary, meaningless to the other one. Behind the name is that vendor's model of the world — here the
     * reasoning itself is {@code encrypted_content}, so a <em>summary</em> is the only readable surrogate that
     * exists; Anthropic has no summary and gates the model's own thinking text with {@code display} instead.
     *
     * <p>
     * The property tree in {@code docs/design/integration/spring-boot-starter.md} §9.3 has held this slot open since
     * before anything occupied it, and {@code docs/backlog/llm-config-surface-open-items.md} {@code L-2} names
     * {@code responsesApiEnabled} as an eventual second key here. {@code reasoning-summary} arrived first and
     * {@code responses-api-enabled} followed it.
     *
     * <p>
     * A block written under another provider is refused by name rather than ignored, from inside the branch that
     * actually runs — see {@code AimonLlmAutoConfiguration}. That refusal is now symmetric in both directions.
     */
    public static final String LLM_OPENAI = PREFIX + ".llm.openai";

    /** How detailed a reasoning summary OpenAI requests ask for. */
    public static final String LLM_OPENAI_REASONING_SUMMARY = LLM_OPENAI + ".reasoning-summary";

    /** Which endpoint OpenAI requests go to: {@code auto}, {@code chat-completions} or {@code responses}. */
    public static final String LLM_OPENAI_ENDPOINT = LLM_OPENAI + ".endpoint";

    /**
     * Whether OpenAI requests may be routed to the Responses API at all.
     *
     * @deprecated use {@link #LLM_OPENAI_ENDPOINT}
     */
    @Deprecated
    public static final String LLM_OPENAI_RESPONSES_API_ENABLED = LLM_OPENAI + ".responses-api-enabled";

    /** The deployment's default {@code temperature} for OpenAI requests, {@code 0.0} to {@code 2.0}. */
    public static final String LLM_OPENAI_TEMPERATURE = LLM_OPENAI + ".temperature";

    /** The deployment's default {@code top_p} for OpenAI requests, {@code 0.0} to {@code 1.0}. */
    public static final String LLM_OPENAI_TOP_P = LLM_OPENAI + ".top-p";

    /** The deployment's default {@code presence_penalty} for OpenAI requests, {@code -2.0} to {@code 2.0}. */
    public static final String LLM_OPENAI_PRESENCE_PENALTY = LLM_OPENAI + ".presence-penalty";

    /** The deployment's default {@code frequency_penalty} for OpenAI requests, {@code -2.0} to {@code 2.0}. */
    public static final String LLM_OPENAI_FREQUENCY_PENALTY = LLM_OPENAI + ".frequency-penalty";

    /** Backing store for session records. */
    public static final String SESSION_STORE = PREFIX + ".session.store";

    /** Deployment topology of the session layer. */
    public static final String SESSION_MODE = PREFIX + ".session.mode";

    /** The session log format this node writes. */
    public static final String SESSION_LOG_WRITE_FORMAT = PREFIX + ".session.log-write-format";

    /** Identity this node claims session leases under. */
    public static final String SESSION_NODE_ID = PREFIX + ".session.node-id";

    /** Default answer to "may this skill run?" when no prior approval covers it. */
    public static final String SKILL_APPROVAL_MODE = PREFIX + ".skill.approval.mode";

    /** Skill names auto-approved under the allow-list mode. */
    public static final String SKILL_APPROVAL_ALLOW = PREFIX + ".skill.approval.allow";

    /** How long a suspended turn waits for an out-of-band approval. */
    public static final String SKILL_APPROVAL_PENDING_TURN_TTL = PREFIX + ".skill.approval.pending-turn-ttl";

    /** Directories a symbolic link in an on-disk agent bundle's {@code skills/} directory may resolve into. */
    public static final String SKILL_ALLOWED_LINK_ROOTS = PREFIX + ".skill.allowed-link-roots";

    /** Engine that runs scheduled tasks. */
    public static final String SCHEDULING_BACKEND = PREFIX + ".scheduling.backend";

    /** Prefix of the rolling context engine's tuning properties. */
    public static final String CONTEXT_ROLLING = PREFIX + ".context.rolling";

    /**
     * Removed: where the rolling engine started compacting. Bound only so that setting it fails startup by name.
     *
     * @deprecated auto compaction starts at one ratio for both engines, AGENT.md {@code context.auto-compact-ratio}
     */
    @Deprecated
    public static final String CONTEXT_ROLLING_AUTO_COMPACT_RATIO = CONTEXT_ROLLING + ".auto-compact-ratio";

    /** Whether the scheduling engine starts with the application context. */
    public static final String SCHEDULING_AUTO_STARTUP = PREFIX + ".scheduling.auto-startup";

    /** Whether AIMON borrows the application's Quartz scheduler instead of building its own. */
    public static final String SCHEDULING_QUARTZ_USE_APPLICATION_SCHEDULER = PREFIX
            + ".scheduling.quartz.use-application-scheduler";

    /** Name the Quartz scheduler AIMON builds registers itself under. */
    public static final String SCHEDULING_QUARTZ_INSTANCE_NAME = PREFIX + ".scheduling.quartz.instance-name";

    /** Worker threads of the Quartz scheduler AIMON builds. */
    public static final String SCHEDULING_QUARTZ_THREAD_COUNT = PREFIX + ".scheduling.quartz.thread-count";

    /** Whether the threads of the Quartz scheduler AIMON builds are daemons. */
    public static final String SCHEDULING_QUARTZ_DAEMON_THREADS = PREFIX + ".scheduling.quartz.daemon-threads";

    /** Whether shutting the Quartz scheduler AIMON built down waits for running jobs. */
    public static final String SCHEDULING_QUARTZ_WAIT_FOR_JOBS_ON_SHUTDOWN = PREFIX
            + ".scheduling.quartz.wait-for-jobs-on-shutdown";

    /** Whether the agent records spans. */
    public static final String TRACING_ENABLED = PREFIX + ".tracing.enabled";

    /** How much of a span's content is recorded. */
    public static final String TRACING_PAYLOAD_CAPTURE = PREFIX + ".tracing.payload-capture";

    /** Ceiling on the characters kept per captured payload. */
    public static final String TRACING_MAX_CHARS = PREFIX + ".tracing.max-chars";

    /** Ceiling on the spans the in-memory span store keeps. */
    public static final String TRACING_MAX_SPANS = PREFIX + ".tracing.max-spans";

    /** Store backing knowledge search. */
    public static final String KNOWLEDGE_BACKEND = PREFIX + ".knowledge.backend";

    /** Characters per chunk the built-in keyword store indexes. */
    public static final String KNOWLEDGE_CHUNK_SIZE = PREFIX + ".knowledge.chunk-size";

    /** Characters two neighbouring chunks share. */
    public static final String KNOWLEDGE_CHUNK_OVERLAP = PREFIX + ".knowledge.chunk-overlap";

    /** Stores backing peer memory. */
    public static final String MEMORY_BACKEND = PREFIX + ".memory.backend";

    /** Workspace every representation and observation is stored under. */
    public static final String MEMORY_WORKSPACE_ID = PREFIX + ".memory.workspace-id";

    /** Whether memory belongs to one named peer or to whoever the execution runs for. */
    public static final String MEMORY_PEER_MODE = PREFIX + ".memory.peer-mode";

    /** Identity of the one peer, under {@code peer-mode=fixed}. */
    public static final String MEMORY_PEER_ID = PREFIX + ".memory.peer-id";

    /** How much of the memory snapshot reaches the prompt. */
    public static final String MEMORY_INJECTION_MODE = PREFIX + ".memory.injection-mode";

    /** Ceiling on the injected memory part's estimated tokens. */
    public static final String MEMORY_MAX_TOKENS = PREFIX + ".memory.max-tokens";

    /** What is stripped out of an observation before it is stored. */
    public static final String MEMORY_REDACTION = PREFIX + ".memory.redaction";

    /**
     * Backend value selecting the built-in heap-backed memory stores.
     *
     * <p>
     * A literal for the same reason as {@link #SCHEDULING_BACKEND_QUARTZ}: the store beans are conditional on it,
     * and {@code @ConditionalOnProperty} needs a compile-time constant.
     */
    public static final String MEMORY_BACKEND_IN_MEMORY = "in-memory";

    /** Provider value selecting the Anthropic client. Also the value assumed when the property is absent. */
    public static final String PROVIDER_ANTHROPIC = "anthropic";

    /** Provider value selecting the OpenAI client. */
    public static final String PROVIDER_OPENAI = "openai";

    /** Provider value that builds no client at all — the application defines its own {@code LlmClient} bean. */
    public static final String PROVIDER_NONE = "none";

    /**
     * Backend value selecting the Quartz scheduler.
     *
     * <p>
     * Spelt out as a literal rather than derived from {@link SchedulingBackend#QUARTZ}, because
     * {@code @ConditionalOnProperty(havingValue = ...)} needs a compile-time constant and an enum name is not one.
     * The relaxed binder accepts this exact spelling for that enum, so the two stay in step.
     */
    public static final String SCHEDULING_BACKEND_QUARTZ = "quartz";

    private boolean enabled = true;

    /**
     * Defaults to {@code false}, which reverses the original design intent, because three of the documented
     * server defaults each register a degradation on purpose: the in-memory session store, the deny-all skill
     * approval channel and disabled scheduling. Defaulting this to {@code true} would mean the minimal
     * five-property configuration this starter advertises fails to start. Degradations are logged at WARN
     * either way; this knob only decides whether they are also fatal.
     */
    private boolean failFast;

    private final Workspace workspace = new Workspace();

    private Map<String, AgentEntry> agents = new LinkedHashMap<>();

    /**
     * Profile to field to value, the shape {@code CredentialStore} is already keyed by.
     *
     * <p>
     * The one day-1 extension point that is data rather than code, which is why it has a property tree while the
     * customizer, the file backend and the approval channel do not. A deployment's set of credential profiles
     * changes with the environment it runs in, and expressing it as a {@code @Bean} makes that set a compile-time
     * decision — the deployment that adds a profile has to change Java to do it.
     */
    private Map<String, Map<String, String>> credentials = new LinkedHashMap<>();

    private final AgentDefaults agentDefaults = new AgentDefaults();

    private final AgentRuntimeProperties agentRuntime = new AgentRuntimeProperties();

    private final Llm llm = new Llm();

    private final Budget budget = new Budget();

    private final SessionProperties session = new SessionProperties();

    private final ContextProperties context = new ContextProperties();

    private final Tools tools = new Tools();

    private final Programmatic programmatic = new Programmatic();

    private final EnvironmentProperties environment = new EnvironmentProperties();

    private final Skill skill = new Skill();

    private final Scheduling scheduling = new Scheduling();

    private final Tracing tracing = new Tracing();

    private final Knowledge knowledge = new Knowledge();

    private final Memory memory = new Memory();

    @Override
    public void afterPropertiesSet() {
        if (!enabled) {
            return;
        }
        validateWorkspace();
        validateAgents();
        validateCredentials();
        validateLlm();
        validateBounds();
        validateSessionTopology();
        validateScheduling();
        validateTracing();
        validateKnowledge();
        validateMemory();
    }

    /**
     * Refuses tracing settings the selected mode cannot act on.
     *
     * <p>
     * This method replaced a blanket refusal of {@code aimon.tracing.enabled=true}, which was correct while the
     * starter built no {@code Tracer} and became a lie the moment it did. What survives from it is the shape: a
     * setting that binds and reaches nothing is refused by name rather than ignored.
     *
     * <p>
     * {@code max-chars} is refused under {@code payload-capture=none} for the same reason. It is not a
     * contradiction the way an unreachable tracer was — a cap on content nobody records is merely inert — but
     * inert is exactly what nobody notices, and the deployment that set it believed it had bounded something.
     */
    private void validateTracing() {
        if (!tracing.isEnabled()) {
            final List<String> ineffective = new ArrayList<>();
            if (tracing.getPayloadCapture() != PayloadCapture.NONE) {
                ineffective.add(TRACING_PAYLOAD_CAPTURE);
            }
            if (tracing.getMaxChars() != null) {
                ineffective.add(TRACING_MAX_CHARS);
            }
            if (tracing.getMaxSpans() != null) {
                ineffective.add(TRACING_MAX_SPANS);
            }
            refuseIneffective(ineffective, TRACING_ENABLED + "=false records no span at all",
                    "Set " + TRACING_ENABLED + "=true");
            return;
        }
        if (tracing.getPayloadCapture() == PayloadCapture.NONE && tracing.getMaxChars() != null) {
            refuseIneffective(List.of(TRACING_MAX_CHARS),
                    TRACING_PAYLOAD_CAPTURE + "=none keeps no payload for a character cap to apply to",
                    "Set " + TRACING_PAYLOAD_CAPTURE + "=full");
        }
        requireAtLeastOne(tracing.getMaxChars(), TRACING_MAX_CHARS);
        requireAtLeastOne(tracing.getMaxSpans(), TRACING_MAX_SPANS);
    }

    /**
     * Refuses knowledge settings the selected backend cannot act on.
     *
     * <p>
     * The chunk settings belong to the built-in keyword store and to nothing else. Under {@code backend=supplied}
     * the application's own store decides how it splits a document, so a chunk size bound here is a number this
     * starter reads and then has nowhere to put — the case {@link #refuseIneffective} exists for.
     */
    private void validateKnowledge() {
        final List<String> chunkSettingsInUse = new ArrayList<>();
        if (knowledge.getChunkSize() != null) {
            chunkSettingsInUse.add(KNOWLEDGE_CHUNK_SIZE);
        }
        if (knowledge.getChunkOverlap() != null) {
            chunkSettingsInUse.add(KNOWLEDGE_CHUNK_OVERLAP);
        }
        if (knowledge.getBackend() == KnowledgeBackend.NONE) {
            refuseIneffective(chunkSettingsInUse, KNOWLEDGE_BACKEND + "=none builds no knowledge store",
                    "Set " + KNOWLEDGE_BACKEND + "=keyword");
            return;
        }
        if (knowledge.getBackend() == KnowledgeBackend.SUPPLIED) {
            refuseIneffective(
                    chunkSettingsInUse, KNOWLEDGE_BACKEND
                            + "=supplied takes the store from the application, which does its own" + " chunking",
                    "Set " + KNOWLEDGE_BACKEND + "=keyword to have AIMON build the store");
            return;
        }
        requireAtLeastOne(knowledge.getChunkSize(), KNOWLEDGE_CHUNK_SIZE);
        requireNonNegative(knowledge.getChunkOverlap(), KNOWLEDGE_CHUNK_OVERLAP);
        final int chunkSize = knowledge.chunkSizeOrDefault();
        final int overlap = knowledge.chunkOverlapOrDefault();
        if (overlap >= chunkSize) {
            throw new IllegalStateException(KNOWLEDGE_CHUNK_OVERLAP + "=" + overlap + " must be smaller than "
                    + KNOWLEDGE_CHUNK_SIZE + "=" + chunkSize + ". An overlap at or above the chunk size means each"
                    + " chunk starts at or before the previous one, so indexing a document of any length would not"
                    + " terminate.");
        }
    }

    /**
     * Refuses memory settings that would bind and reach nothing, and requires the two that have no safe default.
     *
     * <p>
     * The two requirements are here rather than in the slice because both are questions about what memory
     * <em>is</em>, and neither has an answer this starter could pick. A workspace id is the partition every
     * representation and observation is filed under, so a default would be one shared namespace for every
     * deployment that forgot; and a peer id under {@code peer-mode=fixed} names whose memory every agent reads,
     * so a default would be a privacy decision made by omission. Both fail with the property name in hand.
     *
     * <p>
     * The remaining checks are the usual {@link #refuseIneffective} shape, with one entry worth naming: a peer id
     * left behind under {@code peer-mode=caller} reads as "this deployment has a peer" and is not consulted at
     * all. It is what a properties file looks like a minute after someone switched modes.
     */
    private void validateMemory() {
        if (memory.getBackend() == MemoryBackend.NONE) {
            refuseIneffective(memorySettingsInUse(), MEMORY_BACKEND + "=none wires no memory at all",
                    "Set " + MEMORY_BACKEND + " to in-memory or supplied");
            return;
        }
        if (isBlank(memory.getWorkspaceId())) {
            throw new IllegalStateException(MEMORY_BACKEND + "=" + asPropertyValue(memory.getBackend()) + " needs "
                    + MEMORY_WORKSPACE_ID + ". Every representation and observation is filed under a workspace, and"
                    + " a default would silently put unrelated deployments in the same one.");
        }
        if (memory.peerModeOrDefault() == MemoryPeerMode.FIXED && isBlank(memory.getPeerId())) {
            throw new IllegalStateException(MEMORY_PEER_MODE + "=fixed needs " + MEMORY_PEER_ID + ", which names the"
                    + " one peer whose memory every agent in this application reads and writes. Set it, or set "
                    + MEMORY_PEER_MODE + "=caller to follow whoever the execution runs for — that mode registers no"
                    + " memory tools, and the stack says so as a degradation.");
        }
        if (memory.peerModeOrDefault() == MemoryPeerMode.CALLER && !isBlank(memory.getPeerId())) {
            refuseIneffective(List.of(MEMORY_PEER_ID),
                    MEMORY_PEER_MODE + "=caller resolves the peer per execution and never reads this one",
                    "Set " + MEMORY_PEER_MODE + "=fixed");
        }
        requireNonNegative(memory.getMaxTokens(), MEMORY_MAX_TOKENS);
    }

    private List<String> memorySettingsInUse() {
        final List<String> set = new ArrayList<>();
        if (!isBlank(memory.getWorkspaceId())) {
            set.add(MEMORY_WORKSPACE_ID);
        }
        if (memory.getPeerMode() != null) {
            set.add(MEMORY_PEER_MODE);
        }
        if (!isBlank(memory.getPeerId())) {
            set.add(MEMORY_PEER_ID);
        }
        if (memory.getInjectionMode() != null) {
            set.add(MEMORY_INJECTION_MODE);
        }
        if (memory.getMaxTokens() != null) {
            set.add(MEMORY_MAX_TOKENS);
        }
        if (memory.getRedaction() != null) {
            set.add(MEMORY_REDACTION);
        }
        return set;
    }

    /**
     * Refuses scheduling settings the selected backend cannot act on.
     *
     * <p>
     * Everything under {@code aimon.scheduling} except the backend itself is nullable, so "left alone" and "set to
     * the value that happens to be the default" are distinguishable here — and the second one is what this method
     * exists to catch. A {@code thread-count} under a borrowed scheduler is the clearest case: it binds, it reads
     * as applied, and the pool it names belongs to somebody else. Refusing costs a startup failure with the
     * property named; ignoring costs a production incident with no evidence in it.
     */
    private void validateScheduling() {
        if (scheduling.getBackend() == SchedulingBackend.NONE) {
            final List<String> ineffective = new ArrayList<>(quartzSettingsInUse());
            if (scheduling.getAutoStartup() != null) {
                ineffective.add(SCHEDULING_AUTO_STARTUP);
            }
            refuseIneffective(ineffective, SCHEDULING_BACKEND + "=none builds no scheduling engine",
                    "Set " + SCHEDULING_BACKEND + " to in-memory or quartz");
            return;
        }
        if (scheduling.getBackend() == SchedulingBackend.IN_MEMORY) {
            refuseIneffective(quartzSettingsInUse(),
                    SCHEDULING_BACKEND + "=in-memory runs the engine's own scheduler, not Quartz",
                    "Set " + SCHEDULING_BACKEND + "=quartz");
            return;
        }
        if (scheduling.getQuartz().usesApplicationScheduler()) {
            final List<String> ineffective = new ArrayList<>(quartzSettingsInUse());
            ineffective.remove(SCHEDULING_QUARTZ_USE_APPLICATION_SCHEDULER);
            refuseIneffective(ineffective,
                    SCHEDULING_QUARTZ_USE_APPLICATION_SCHEDULER + "=true borrows the application's scheduler, which"
                            + " AIMON neither configures nor shuts down",
                    "Configure it through spring.quartz.* instead, or set "
                            + SCHEDULING_QUARTZ_USE_APPLICATION_SCHEDULER + "=false to have AIMON build its own");
            return;
        }
        requireAtLeastOne(scheduling.getQuartz().getThreadCount(), SCHEDULING_QUARTZ_THREAD_COUNT);
    }

    /** Returns the {@code aimon.scheduling.quartz.*} properties that were actually set. */
    private List<String> quartzSettingsInUse() {
        final Quartz quartz = scheduling.getQuartz();
        final List<String> set = new ArrayList<>();
        if (quartz.getUseApplicationScheduler() != null) {
            set.add(SCHEDULING_QUARTZ_USE_APPLICATION_SCHEDULER);
        }
        if (quartz.getInstanceName() != null) {
            set.add(SCHEDULING_QUARTZ_INSTANCE_NAME);
        }
        if (quartz.getThreadCount() != null) {
            set.add(SCHEDULING_QUARTZ_THREAD_COUNT);
        }
        if (quartz.getDaemonThreads() != null) {
            set.add(SCHEDULING_QUARTZ_DAEMON_THREADS);
        }
        if (quartz.getWaitForJobsOnShutdown() != null) {
            set.add(SCHEDULING_QUARTZ_WAIT_FOR_JOBS_ON_SHUTDOWN);
        }
        return set;
    }

    private static void refuseIneffective(List<String> properties, String because, String remedy) {
        if (properties.isEmpty()) {
            return;
        }
        throw new IllegalStateException(because + ", so the following are bound and act on nothing:" + "\n  - "
                + String.join("\n  - ", properties) + "\nRemove them, or " + remedy + ".");
    }

    /**
     * Checks the settings that only mean something in relation to each other.
     *
     * <p>
     * Distributed mode is the one selector whose correctness is not a property of its own value. Every check here
     * is a combination this starter can evaluate without seeing a single bean — which is the whole reason they are
     * in this class rather than in the session slice, where the beans are visible but the failure would come
     * after some other slice's message.
     */
    private void validateSessionTopology() {
        if (!isBlank(session.getNodeId())) {
            requireNodeId(session.getNodeId());
        }
        if (session.getMode() != DeploymentMode.DISTRIBUTED) {
            return;
        }
        if (isBlank(session.getNodeId())) {
            throw new IllegalStateException(SESSION_MODE + "=distributed requires " + SESSION_NODE_ID + " — it is the"
                    + " identity this node claims session leases under, and it must differ between nodes and survive"
                    + " a reconnect on the same one. A generated per-process id would satisfy the first and fail the"
                    + " second: after a restart the node would be unable to reclaim the sessions it had held. Use the"
                    + " pod or host name (${HOSTNAME} in most container images).");
        }
        if (session.getStore() == SessionStoreType.IN_MEMORY) {
            throw new IllegalStateException(SESSION_MODE + "=distributed cannot run with " + SESSION_STORE
                    + "=in-memory. Leases, signals and inboxes would be shared while every node kept its transcripts"
                    + " on its own heap, so routing a session to its holder would send it to a node that has never"
                    + " seen the conversation — worse than single-node rather than a step towards multi-node. Set "
                    + SESSION_STORE + " to postgres, mongodb or redis.");
        }
    }

    private void validateWorkspace() {
        if (isBlank(workspace.getRoot())) {
            throw new IllegalStateException(WORKSPACE_ROOT + " must be set — it is the directory the agent's file"
                    + " tools are rooted at, and there is no safe default for it. Point it at a directory the"
                    + " application may write to, or define your own VirtualFileSystem bean to take the workspace"
                    + " out of this starter's hands entirely.");
        }
    }

    /**
     * Checks the agent map and the ref that submits fall back to.
     *
     * <p>
     * The one rule worth explaining is the last: with more than one agent declared, an unnamed default is
     * rejected rather than resolved. A map has an iteration order — this one is a {@link LinkedHashMap}, so it
     * is declaration order — and taking its first entry would work, deterministically, right up until someone
     * reorders the YAML or a profile contributes an agent that lands first. Traffic would then move to a
     * different agent with no property changed and nothing logged. One agent is different: there is no choice
     * to get wrong, so it stays implicit.
     */
    private void validateAgents() {
        if (agents.isEmpty() && isBlank(agentDefaults.getDefaultAgent())) {
            throw new IllegalStateException("No agent is configured. Set " + DEFAULT_AGENT + " to the name of an"
                    + " agent bundle on the classpath (agents/<name>/agent.md), or declare it under " + AGENTS
                    + ".<name>.");
        }
        agents.forEach((ref, entry) -> {
            requireIdSegment(ref, AGENTS + ".<ref>", "agent ref");
            if (!isBlank(entry.getBundle())) {
                requireBundleName(entry.getBundle(), AGENTS + "." + ref + ".bundle");
            }
        });
        final String defaultAgent = agentDefaults.getDefaultAgent();
        if (!agents.isEmpty() && !isBlank(defaultAgent) && !agents.containsKey(defaultAgent)) {
            throw new IllegalStateException(DEFAULT_AGENT + "=" + defaultAgent + " names an agent that is not"
                    + " declared under " + AGENTS + " (declared: " + agents.keySet() + ").");
        }
        if (agents.size() > 1 && isBlank(defaultAgent)) {
            throw new IllegalStateException(AGENTS + " declares " + agents.size() + " agents (" + agents.keySet()
                    + "), so " + DEFAULT_AGENT + " must name the one that serves submits which do not choose."
                    + " Picking the first declared entry would move traffic to another agent the day the"
                    + " declaration order changes.");
        }
    }

    /**
     * Refuses credential entries no reference could reach.
     *
     * <p>
     * The dot rule is not stylistic. A tool names a credential as {@code profile.field} and splits on a dot it
     * requires to appear exactly once ({@code TypeActionHandler.resolveCredentialRef}), so a profile or field
     * spelled with a dot of its own binds perfectly and is then unreachable — the same shape as the tracing
     * settings refused above, and the reason it is caught here rather than at the point of use is that the point
     * of use is a tool call in production.
     *
     * <p>
     * This makes the property surface narrower than the bean it builds: {@code InMemoryCredentialStore} will hold
     * a dotted profile quite happily, and an application that has some other way of resolving one may still
     * define the store itself. What is refused is declaring one <em>here</em>, where the only consumer is the
     * reference syntax that cannot express it.
     */
    private void validateCredentials() {
        credentials.forEach((profile, fields) -> {
            requireReferenceable(profile, CREDENTIALS + ".<profile>", "credential profile");
            if (fields == null || fields.isEmpty()) {
                throw new IllegalStateException(CREDENTIALS + "." + profile + " declares no fields. A profile is"
                        + " referenced as '" + profile + ".<field>', so an empty one can only ever resolve to a"
                        + " missing credential at the moment a tool asks for it.");
            }
            fields.keySet().forEach(
                    field -> requireReferenceable(field, CREDENTIALS + "." + profile + ".<field>", "credential field"));
        });
    }

    /**
     * Refuses a model capability declaration that would bind and do nothing, by property name.
     *
     * <p>
     * The judgement is not made here. This method builds the registry the LLM slice would build — the same call, the
     * same core implementation — and throws the result away; what it adds is the property name, which the core
     * exception cannot know. Doing it in {@code afterPropertiesSet} rather than in the slice is what makes the failure
     * arrive before any bean is created, next to the other checks whose message has to name a property.
     *
     * <p>
     * Not checked here: whether a declaration is <em>read</em>. That depends on which provider branch fires and on
     * whether the application defined its own {@code LlmClient}, neither of which this bean can see —
     * {@code AimonLlmAutoConfiguration} refuses a declaration under the Anthropic branch at the moment that branch
     * actually runs, for the same reason {@code requireApiKey} lives there.
     */
    private void validateLlm() {
        modelCapabilityRegistry(llm);
    }

    /**
     * Builds the capability registry the {@code aimon.llm.model-capabilities} tree describes.
     *
     * <p>
     * Shared by {@link #validateLlm()} and the LLM slice so that "the declaration is valid" and "the declaration is
     * what the client uses" cannot be two different answers. Returns the plain built-in table when nothing is
     * declared.
     *
     * <p>
     * Public because of the one deployment shape neither branch of {@code AimonLlmAutoConfiguration} covers: an
     * application that defines its own {@link at.aimon.core.llm.LlmClient} bean reaches no branch, so a declaration
     * it wrote is neither refused nor read — it is that application's to consume. Saying so while keeping the only
     * way to consume it package-private would leave that application re-implementing this translation, which is the
     * second copy of the rules this whole seam exists to prevent. From such an application's own bean method:
     *
     * <pre>
     * {@code
     * LlmClient myGatewayClient(AimonProperties properties) {
     *     return new OpenAILlmClient(OpenAIConfig.builder().apiKey(key).model("prod-assistant")
     *             .modelCapabilityRegistry(AimonProperties.modelCapabilityRegistry(properties.getLlm())).build());
     * }
     * }
     * </pre>
     *
     * @param llm
     *            the bound LLM properties
     * @return the built-in table extended by every declared entry
     * @throws IllegalStateException
     *             if an entry names nothing, is blank, is padded, collides with another once case is folded,
     *             declares none of the eight flags, or states both ladder keys at once
     */
    public static InMemoryModelCapabilityRegistry modelCapabilityRegistry(Llm llm) {
        final Map<String, ModelCapabilityDeclaration> declarations = new LinkedHashMap<>();
        llm.getModelCapabilities().forEach((model, entry) -> declarations.put(model, declarationOf(model, entry)));
        try {
            return InMemoryModelCapabilityRegistry.withDefaultsExtendedBy(declarations);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(LLM_MODEL_CAPABILITIES + " is invalid: " + e.getMessage(), e);
        }
    }

    private static ModelCapabilityDeclaration declarationOf(String model, ModelCapabilityProperties entry) {
        if (entry == null) {
            // withDefaultsExtendedBy refuses this with the message an empty entry deserves, and it does so whichever
            // of the two shapes the binder produced for one -- a null value, or an object with eight null fields.
            return null;
        }
        try {
            return entry.toDeclaration();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(LLM_MODEL_CAPABILITIES + "." + model + " is invalid: " + e.getMessage(), e);
        }
    }

    /**
     * Requires a name the {@code profile.field} reference syntax can express.
     *
     * @param value
     *            the profile or field name as it was bound
     * @param key
     *            the property key to name in the message
     * @param what
     *            what the name is, for the message
     */
    private static void requireReferenceable(String value, String key, String what) {
        if (isBlank(value)) {
            throw new IllegalStateException(key + " must not be blank.");
        }
        if (value.indexOf('.') >= 0) {
            throw new IllegalStateException(key + "=" + value + " contains a dot, and a " + what + " cannot: a tool"
                    + " names a credential as 'profile.field' and requires exactly one dot, so this entry would"
                    + " bind and then be unreachable. Use a name without dots.");
        }
    }

    /**
     * Rejects values that are the right type and the wrong number.
     *
     * <p>
     * The framework rejects most of these too, from constructors several layers down — {@code ExecutionBudget}
     * refuses a ceiling below one, {@code SessionRouterConfig} refuses an unusable cache bound. What it cannot
     * do is say which property produced the number, because by then the number has been copied out of the
     * property tree and into a builder argument. Checking here costs a few lines and buys the name.
     *
     * <p>
     * A {@code null} passes every check, but not as a way for a user to remove a ceiling. Writing
     * {@code aimon.budget.max-tokens=} does not produce one: Boot converts the empty value to {@code null} and
     * the JavaBean binder then declines to call the setter, so the field keeps its initialiser and the default
     * comes back. Nothing in the property tree can null these fields out, and that matches the intent — see the
     * {@link Budget} javadoc for why an unbounded loop is not something a server configuration should be able to
     * ask for. The tolerance here is for values set programmatically, and it keeps this check and the spec
     * assembler agreeing about what {@code null} means.
     */
    private void validateBounds() {
        requireAtLeastOne(budget.getMaxIterations(), PREFIX + ".budget.max-iterations");
        requireAtLeastOne(budget.getMaxTokens(), PREFIX + ".budget.max-tokens");
        requireAtLeastOne(session.getCache().getMaxEntries(), PREFIX + ".session.cache.max-entries");
        requirePositive(budget.getMaxWallClock(), PREFIX + ".budget.max-wall-clock");
        requirePositive(llm.getTimeout(), PREFIX + ".llm.timeout");
        requirePositive(session.getCache().getIdleTtl(), PREFIX + ".session.cache.idle-ttl");
        requireNonNegative(session.getShutdownDrainTimeout(), PREFIX + ".session.shutdown-drain-timeout");
        requireAtLeastOne(agentRuntime.getMaxEntries(), AGENT_RUNTIME_MAX_ENTRIES);
        requirePositive(agentRuntime.getIdleTtl(), AGENT_RUNTIME_IDLE_TTL);
        requirePositive(agentRuntime.getSweepInterval(), AGENT_RUNTIME_SWEEP_INTERVAL);
        requirePositive(skill.getApproval().getPendingTurnTtl(), SKILL_APPROVAL_PENDING_TURN_TTL);
        requireNoBlankEntry(skill.getApproval().getAllow(), SKILL_APPROVAL_ALLOW);
        skill.toAllowedLinkRoots();
        // Checked here, not only when a rolling runtime is built: an agent can pick rolling in its AGENT.md later,
        // and a bad ratio should not wait for that agent to be the one that fails.
        final ContextProperties.Rolling rolling = context.getRolling();
        if (rolling.getAutoCompactRatio() != null) {
            // Bound and refused, not dropped: an ignored key would read as if the rolling engine still started there.
            throw new IllegalStateException(CONTEXT_ROLLING_AUTO_COMPACT_RATIO + "=" + rolling.getAutoCompactRatio()
                    + " is no longer supported: " + ContextProperties.Rolling.AUTO_COMPACT_RATIO_REMOVED
                    + ". Remove the property.");
        }
        requireRatio(rolling.getHeadTokenRatio(), CONTEXT_ROLLING + ".head-token-ratio");
        requireRatio(rolling.getTailTokenRatio(), CONTEXT_ROLLING + ".tail-token-ratio");
        requireRatio(rolling.getSummaryTokenRatio(), CONTEXT_ROLLING + ".summary-token-ratio");
        requireRatio(rolling.getMinTailRatio(), CONTEXT_ROLLING + ".min-tail-ratio");
        requireAtLeastOne(rolling.getPruneMinTokens(), CONTEXT_ROLLING + ".prune-min-tokens");
    }

    private static void requireRatio(Double value, String property) {
        if (value != null && !(value > 0.0 && value <= 1.0)) {
            throw new IllegalStateException(property + "=" + value + " must be in (0, 1] — a fraction of the"
                    + " model's effective context window.");
        }
    }

    private static void requireAtLeastOne(Integer value, String property) {
        if (value != null && value < 1) {
            throw new IllegalStateException(property + "=" + value + " must be at least 1. Zero and negative"
                    + " values are not a way to say \"unlimited\", and neither is clearing the property — an"
                    + " empty value restores the default. Raise the number instead.");
        }
    }

    private static void requirePositive(Duration value, String property) {
        if (value != null && (value.isZero() || value.isNegative())) {
            throw new IllegalStateException(property + "=" + value + " must be a positive duration.");
        }
    }

    private static void requireNonNegative(Duration value, String property) {
        if (value != null && value.isNegative()) {
            throw new IllegalStateException(property + "=" + value + " must not be negative.");
        }
    }

    private static void requireNonNegative(Integer value, String property) {
        if (value != null && value < 0) {
            throw new IllegalStateException(property + "=" + value + " must not be negative.");
        }
    }

    /**
     * Rejects a blank entry in a list of names.
     *
     * <p>
     * A blank entry is never what was meant, and it is silent everywhere downstream — an allow-list holding one
     * matches a skill whose name is blank, which is no skill. It usually arrives from an indexed property with a
     * gap in it, or from a trailing comma.
     */
    private static void requireNoBlankEntry(List<String> values, String property) {
        for (int i = 0; i < values.size(); i++) {
            if (isBlank(values.get(i))) {
                throw new IllegalStateException(property + "[" + i + "] is blank. Remove the entry — a blank name"
                        + " matches no skill, so it is either a gap in an indexed property or a stray comma.");
            }
        }
    }

    /**
     * Rejects a value that cannot be a segment of an agent runtime id.
     *
     * <p>
     * {@code AgentRuntimeId} refuses these too, but from a static factory two layers into the stack builder,
     * where the message can only quote the value. The colon is the id's own separator: {@code agent:ops:acme}
     * parses back into a name and a discriminator, so a ref containing one would produce an id that reads as an
     * agent this deployment never declared.
     */
    private static void requireIdSegment(String value, String property, String what) {
        if (isBlank(value)) {
            throw new IllegalStateException(property + " must not be blank — it is the " + what + ".");
        }
        if (value.indexOf(':') >= 0) {
            throw new IllegalStateException(property + "=" + value + " must not contain ':' — it is the separator"
                    + " between the agent name and the tenant in a runtime id (agent:<ref>:<tenant>).");
        }
    }

    /**
     * Rejects a node id one of the three lease stores would refuse.
     *
     * <p>
     * The colon is a Redis constraint, not a general one: {@code RedisSessionLeaseStore} stamps the lock value as
     * {@code holderId + ':' + token} and reads it back with {@code lastIndexOf(':')}, so it rejects a holder id
     * containing one. Mongo and Postgres do not care. Checking it for all three is the deliberate answer to a
     * choice with no clean side — this class cannot see beans, so it cannot know which lease store the deployment
     * will supply, and the alternative to the intersection is a value that binds cleanly and then throws on the
     * first {@code tryAcquire}, i.e. on the first request rather than at startup. The cost is a rejected
     * {@code host:port}; the replacement is the host name alone, or the pod name.
     *
     * <p>
     * The id is not normalized. Rewriting {@code a:b} into {@code a-b} would put an id in the lease rows and the
     * logs that nobody configured, and reading a stuck lease is hard enough without the holder having a name that
     * appears in no file.
     */
    private static void requireNodeId(String value) {
        if (value.indexOf(':') >= 0) {
            throw new IllegalStateException(SESSION_NODE_ID + "=" + value + " must not contain ':'. It becomes the"
                    + " lease holder identity, and the Redis lease store stores it in a colon-delimited stamp, so"
                    + " it refuses one. Use the host or pod name without the port.");
        }
    }

    /**
     * Rejects a bundle name that would resolve to something other than one directory under {@code agents/}.
     *
     * <p>
     * The name is pasted into the classpath location {@code agents/<bundle>/agent.md}, so a separator or a
     * {@code ..} segment in it selects a resource elsewhere on the classpath. That was unreachable while the
     * bundle name had to equal the ref, since a ref is a map key a deployment writes deliberately; it becomes
     * reachable the moment the two are allowed to differ, and this is the check that keeps the property meaning
     * what it says.
     */
    private static void requireBundleName(String value, String property) {
        if (value.indexOf('/') >= 0 || value.indexOf('\\') >= 0 || "..".equals(value)) {
            throw new IllegalStateException(property + "=" + value + " must be a single directory name, not a"
                    + " path. The bundle is read from the classpath location agents/<bundle>/agent.md.");
        }
    }

    /**
     * Renders an enum constant the way it is written in a properties file.
     *
     * <p>
     * A message that quotes {@code IN_MEMORY} sends the reader looking for a string they never typed. Relaxed
     * binding accepts the kebab-case spelling, the YAML examples use it, and so should anything that repeats a
     * value back.
     *
     * @param value
     *            the bound constant
     * @return its kebab-case spelling
     */
    public static String asPropertyValue(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Resolves the agent ref that submits without an explicit agent should use.
     *
     * <p>
     * Falling back to the sole map entry is safe precisely because {@link #validateAgents()} has already refused
     * a configuration where the fallback would be a choice: past one agent, the default must be named.
     *
     * @return the configured default agent, or the single declared agent when no default is named
     */
    public String resolveDefaultAgentRef() {
        if (!isBlank(agentDefaults.getDefaultAgent())) {
            return agentDefaults.getDefaultAgent();
        }
        return agents.keySet().iterator().next();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isFailFast() {
        return failFast;
    }

    public void setFailFast(boolean failFast) {
        this.failFast = failFast;
    }

    public Workspace getWorkspace() {
        return workspace;
    }

    public Map<String, AgentEntry> getAgents() {
        return agents;
    }

    public void setAgents(Map<String, AgentEntry> agents) {
        this.agents = agents == null ? new LinkedHashMap<>() : agents;
    }

    public Map<String, Map<String, String>> getCredentials() {
        return credentials;
    }

    public void setCredentials(Map<String, Map<String, String>> credentials) {
        this.credentials = credentials == null ? new LinkedHashMap<>() : credentials;
    }

    public AgentDefaults getAgentDefaults() {
        return agentDefaults;
    }

    public AgentRuntimeProperties getAgentRuntime() {
        return agentRuntime;
    }

    public Llm getLlm() {
        return llm;
    }

    public Budget getBudget() {
        return budget;
    }

    public ContextProperties getContext() {
        return context;
    }

    public SessionProperties getSession() {
        return session;
    }

    public Tools getTools() {
        return tools;
    }

    /** @return the programmatic tool calling settings */
    public Programmatic getProgrammatic() {
        return programmatic;
    }

    public EnvironmentProperties getEnvironment() {
        return environment;
    }

    public Skill getSkill() {
        return skill;
    }

    public Scheduling getScheduling() {
        return scheduling;
    }

    public Tracing getTracing() {
        return tracing;
    }

    public Knowledge getKnowledge() {
        return knowledge;
    }

    public Memory getMemory() {
        return memory;
    }

    /** Where the agent's file tools are rooted. */
    public static class Workspace {

        /**
         * Directory the agent's file tools are rooted at. Required — including when the application supplies
         * its own {@code VirtualFileSystem} bean, which makes the value unused. Relaxing that would mean
         * deciding whether the property is required from a bean that cannot see beans, and the alternative
         * (moving the check into the filesystem slice) costs the one thing this check exists for: with an empty
         * configuration, the first error a user sees names the property that unblocks them.
         */
        private String root;

        /**
         * Whether startup creates the workspace if missing and verifies it is writable. Leaving this on turns
         * a read-only mount into a startup failure instead of a tool error on the agent's first write.
         */
        private boolean ensureWritable = true;

        public String getRoot() {
            return root;
        }

        public void setRoot(String root) {
            this.root = root;
        }

        public boolean isEnsureWritable() {
            return ensureWritable;
        }

        public void setEnsureWritable(boolean ensureWritable) {
            this.ensureWritable = ensureWritable;
        }
    }

    /**
     * One entry of the {@code aimon.agents} map. The map key is the agent ref.
     *
     * <p>
     * A map rather than a list, because the key is the ref a submit routes by — the name segment of
     * {@code agent:<ref>} — and that is the identity everything else joins on.
     */
    public static class AgentEntry {

        /**
         * Classpath bundle directory ({@code agents/<bundle>/agent.md}). Defaults to the map key.
         *
         * <p>
         * The two are separable because a deployment can want the same bundle twice under different refs — an
         * {@code ops} and an {@code ops-readonly} built from one definition, told apart by their customizers and
         * their {@link #getProperties() properties}. What routes is the ref; what is read from the classpath is
         * the bundle.
         */
        private String bundle;

        /**
         * Host-supplied facts about this agent, handed to every {@code AimonAgentCustomizer} through the
         * descriptor.
         *
         * <p>
         * The starter reads none of these. They exist so a customizer can branch on deployment data — a region,
         * a team, an escalation channel — without the application inventing a second configuration tree keyed by
         * agent ref and keeping it in step with this one by hand.
         */
        private Map<String, String> properties = new LinkedHashMap<>();

        public String getBundle() {
            return bundle;
        }

        public void setBundle(String bundle) {
            this.bundle = bundle;
        }

        public Map<String, String> getProperties() {
            return properties;
        }

        public void setProperties(Map<String, String> properties) {
            this.properties = properties == null ? new LinkedHashMap<>() : properties;
        }
    }

    /** Settings that apply to agents without being per-agent. */
    public static class AgentDefaults {

        /** Agent ref used by submits that do not name one. */
        private String defaultAgent;

        public String getDefaultAgent() {
            return defaultAgent;
        }

        public void setDefaultAgent(String defaultAgent) {
            this.defaultAgent = defaultAgent;
        }
    }

    /**
     * How long tenant runtimes are kept and how many of them there may be.
     *
     * <p>
     * These bound the <em>tenant</em> runtimes only — {@code agent:<ref>:<tenant>}, created on first use because
     * the tenant set cannot be enumerated. The runtimes for the declared agents are built at startup, are the
     * basis of the stack's fail-fast check, and are never evicted: closing one would mean the next request
     * rebuilds it on a path that never ran that check.
     *
     * <p>
     * The defaults come from {@code AgentRuntimeSpec} rather than being repeated here, so a deployment that sets
     * nothing gets whatever the framework considers current, and this class does not become a second place where
     * "30 minutes" is written down.
     */
    public static class AgentRuntimeProperties {

        /** What happens to a tenant runtime nobody is using. */
        private AgentRuntimeEviction eviction = AgentRuntimeEviction.IDLE;

        /**
         * How long a tenant runtime with no holders is kept. Null uses {@link AgentRuntimeSpec#DEFAULT_IDLE_TTL}.
         *
         * <p>
         * The clock starts when the last holder releases and is reset by the next acquire, so a runtime serving
         * traffic is never a candidate however old it is.
         */
        private Duration idleTtl;

        /**
         * How often idle runtimes are looked for. Null sweeps at the idle TTL.
         *
         * <p>
         * Worth setting only to make eviction less eager than the TTL implies; a value below the TTL cannot
         * evict anything sooner, since a runtime is only a candidate once the TTL has passed.
         */
        private Duration sweepInterval;

        /**
         * Ceiling on tenant runtimes held at once. Null uses {@link AgentRuntimeSpec#DEFAULT_MAX_ENTRIES}.
         *
         * <p>
         * Exceeding it with nothing idle to reclaim fails the request rather than growing past the bound —
         * every held runtime owns a file system, a tool registry and any MCP connections the agent opened, and
         * quietly holding more of those than configured is how a process runs out of file handles.
         */
        private Integer maxEntries;

        public AgentRuntimeEviction getEviction() {
            return eviction;
        }

        public void setEviction(AgentRuntimeEviction eviction) {
            this.eviction = eviction;
        }

        public Duration getIdleTtl() {
            return idleTtl;
        }

        public void setIdleTtl(Duration idleTtl) {
            this.idleTtl = idleTtl;
        }

        public Duration getSweepInterval() {
            return sweepInterval;
        }

        public void setSweepInterval(Duration sweepInterval) {
            this.sweepInterval = sweepInterval;
        }

        public Integer getMaxEntries() {
            return maxEntries;
        }

        public void setMaxEntries(Integer maxEntries) {
            this.maxEntries = maxEntries;
        }
    }

    /** LLM vendor selection and credentials. */
    public static class Llm {

        /**
         * Vendor selector. A {@code String} rather than an enum so a third-party module can contribute its own
         * client under a value this starter has never heard of; the built-in values are documented as hints in
         * {@code additional-spring-configuration-metadata.json}, which is the price of not being an enum — the
         * other five selectors carry their values in the metadata's {@code type} for free.
         */
        private String provider = PROVIDER_ANTHROPIC;

        /** Vendor credential. Required for the built-in providers. */
        private String apiKey;

        /** Model id. Null leaves the vendor client's own default in place. */
        private String model;

        /** Override for the vendor API endpoint — a gateway, a proxy, a compatible third-party service. */
        private String baseUrl;

        /**
         * Total per-call ceiling for the vendor client, streaming included — the SDKs apply it to the whole HTTP call
         * and retry (billed) when it is hit. Null (the default) leaves each client's own default in place:
         * Anthropic 600s, OpenAI 60s.
         *
         * <p>
         * The ceiling holds per attempt, and the SDK retries a timed-out attempt — twice by default — so a call that
         * stalls can wait about three times this value before it fails: about 30 minutes at Anthropic's 600s. Lower
         * this to shorten every attempt.
         */
        private Duration timeout;

        /**
         * How hard the model should think. Null leaves whatever the vendor decides on its own in place.
         *
         * <p>
         * The framework's own enum rather than a {@code String}, which is the opposite of what {@code thinkingMode}
         * beside it had to do. That one folds a String by hand because {@code AnthropicThinkingMode} lives in a
         * {@code compileOnly} module and naming it in a signature here would be a {@code NoClassDefFoundError} on an
         * OpenAI-only classpath. {@code ReasoningEffort} is an {@code aimon-core} type — a hard dependency of this
         * module — so the enum costs nothing and buys two things: relaxed binding folds case for free, and the
         * configuration processor records the type, so an IDE offers the five constants with no hand-written
         * metadata hint.
         *
         * <p>
         * A per-request {@code LlmModel} value, including an agent definition's {@code model.reasoningEffort}, wins
         * over this one on both providers.
         */
        private ReasoningEffort reasoningEffort;

        /**
         * Per-model capability declarations, keyed by the name this deployment calls the model by.
         *
         * <p>
         * The built-in capability table knows models by their real names, so a gateway or Azure deployment that
         * renames one falls through to the fail-open path and keeps hitting whatever the table would have fixed.
         * Declaring the deployment's own name here closes that. Declarations <em>extend</em> the built-in table —
         * they are registered as exact entries, which the registry's existing precedence rule already resolves in
         * their favour — so naming one model leaves every other row in place.
         */
        private Map<String, ModelCapabilityProperties> modelCapabilities = new LinkedHashMap<>();

        /**
         * Anthropic-only settings. Unlike the shared keys beside it, this block is read by one branch — the reason
         * is on {@link AimonProperties#LLM_ANTHROPIC}.
         */
        private final Anthropic anthropic = new Anthropic();

        /**
         * OpenAI-only settings. The mirror of {@link #anthropic} beside it and read by one branch — the reason is on
         * {@link AimonProperties#LLM_OPENAI}.
         */
        private final OpenAi openai = new OpenAi();

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public Duration getTimeout() {
            return timeout;
        }

        public void setTimeout(Duration timeout) {
            this.timeout = timeout;
        }

        public ReasoningEffort getReasoningEffort() {
            return reasoningEffort;
        }

        public void setReasoningEffort(ReasoningEffort reasoningEffort) {
            this.reasoningEffort = reasoningEffort;
        }

        public Map<String, ModelCapabilityProperties> getModelCapabilities() {
            return modelCapabilities;
        }

        public void setModelCapabilities(Map<String, ModelCapabilityProperties> modelCapabilities) {
            this.modelCapabilities = modelCapabilities == null ? new LinkedHashMap<>() : modelCapabilities;
        }

        public Anthropic getAnthropic() {
            return anthropic;
        }

        public OpenAi getOpenai() {
            return openai;
        }

        /**
         * The {@code aimon.llm.openai.*} block.
         *
         * <p>
         * Nested inside {@code AimonProperties} for the reason {@link ModelCapabilityProperties} states, and its
         * selector property is a {@code String} for the reason {@link Anthropic}'s is: {@code aimon-llm-openai} is
         * {@code compileOnly} here, so a vendor-typed accessor on a bean Spring binds throws
         * {@code NoClassDefFoundError} on a deployment carrying only the other vendor's module. The fold onto
         * {@code OpenAiReasoningSummary} happens inside the {@code @ConditionalOnClass}-guarded slice, over
         * {@code values()} so the two configuration surfaces cannot come to accept different spellings. The switch
         * beside it is a JDK {@code Boolean} and needs none of that.
         */
        public static class OpenAi {

            /** How the deprecated {@code responses-api-enabled} maps onto {@code endpoint}. */
            private static final String ENDPOINT_MAPPING = "false is endpoint=chat-completions, true is endpoint=auto";

            /**
             * How detailed a summary of its reasoning to ask OpenAI for, and — the same key's other half — whether
             * that text is streamed to subscribers as it is produced: {@code auto}, {@code concise} or
             * {@code detailed}. Case-insensitive. Unset by default, and unset means the request is byte-for-byte
             * what it was and no reasoning text streams.
             *
             * <p>
             * Responses API only. A model that does not support the reasoning trace round trip is routed to Chat
             * Completions, which has no such parameter; the client warns once rather than leaving the key silently
             * inert.
             */
            private String reasoningSummary;

            public String getReasoningSummary() {
                return reasoningSummary;
            }

            /**
             * Which endpoint requests go to: {@code auto}, {@code chat-completions} or {@code responses}.
             * Case-insensitive, and {@code -} / {@code _} are interchangeable. Unset by default, and unset is
             * {@code auto}.
             *
             * <p>
             * {@code auto} is what this client has always done: a model whose capability row does the reasoning
             * trace round trip goes to {@code /v1/responses}, every other model to Chat Completions.
             * {@code chat-completions} sends every request to Chat Completions — for a gateway that implements
             * nothing else, and what {@code responses-api-enabled=false} used to say. {@code responses} sends every
             * request to {@code /v1/responses}, whatever the model; a model whose row does not do the round trip is
             * sent there without reasoning items, and the client warns once.
             *
             * <p>
             * Forcing an endpoint says nothing about the model, so sampling suppression and the effort ladder keep
             * applying. Writing this together with {@code responses-api-enabled} fails startup, and so does a value
             * that names no endpoint.
             */
            private String endpoint;

            /**
             * Deprecated — use {@code endpoint}: {@code false} is {@code chat-completions}, {@code true} is
             * {@code auto}.
             *
             * <p>
             * Whether requests may be routed to the Responses API ({@code /v1/responses}). {@code false} sends every
             * request to Chat Completions. Unset by default, and unset leaves the vendor config's own default
             * ({@code true}) standing — which is why this is a nullable {@code Boolean} rather than a primitive.
             *
             * <p>
             * Set it to {@code false} when {@code aimon.llm.base-url} points at an OpenAI-compatible gateway that
             * implements only {@code /v1/chat/completions} and passes real model names through: a {@code gpt-5*} or
             * o-series name resolves to its built-in capability row, is routed to {@code /v1/responses}, and gets a
             * 404. Turning the route off says nothing false about the model, so the rest of that row keeps applying.
             *
             * <p>
             * What goes with it: Chat Completions has no reasoning-item round trip and no reasoning summary, so
             * {@code reasoning-summary} beside this key reaches nothing and the client warns once.
             */
            private Boolean responsesApiEnabled;

            /**
             * The deployment's default {@code temperature}, {@code 0.0} to {@code 2.0}. Unset by default, and unset
             * means no {@code temperature} is sent unless the request carries its own.
             *
             * <p>
             * It is the middle of three: an agent definition's {@code model.temperature} wins over it, and when
             * neither is written the parameter is left out and the server's default applies — the client does not
             * invent a value. It applies to every request this client sends whose model carries no temperature, not
             * only to agent turns. Subagent requests follow the same rule: they inherit the parent agent's value, and
             * when its definition has none nothing is put on the request, so this key reaches them.
             *
             * <p>
             * A value outside the range fails startup naming this property. A model whose capability row says it
             * does not accept sampling parameters ({@code gpt-5*}, the o-series) is sent none, and the client warns
             * once.
             */
            private Double temperature;

            /**
             * The deployment's default {@code top_p}, {@code 0.0} to {@code 1.0}. Unset by default. Same precedence
             * and the same suppression as {@code temperature}.
             */
            private Double topP;

            /**
             * The deployment's default {@code presence_penalty}, {@code -2.0} to {@code 2.0}. Unset by default. Same
             * precedence and the same suppression as {@code temperature}.
             *
             * <p>
             * Chat Completions only. The Responses API has no penalty parameters, so on a request routed there the
             * value is not sent and the client warns once.
             */
            private Double presencePenalty;

            /**
             * The deployment's default {@code frequency_penalty}, {@code -2.0} to {@code 2.0}. Unset by default.
             * Chat Completions only, as {@code presence-penalty} is.
             */
            private Double frequencyPenalty;

            public void setReasoningSummary(String reasoningSummary) {
                this.reasoningSummary = reasoningSummary;
            }

            /**
             * Returns the written endpoint.
             *
             * @return the written value, or {@code null} when the key is absent and {@code auto} applies
             */
            public String getEndpoint() {
                return endpoint;
            }

            /**
             * Sets the endpoint requests go to.
             *
             * @param endpoint
             *            {@code auto}, {@code chat-completions} or {@code responses}; {@code null} to keep the default
             */
            public void setEndpoint(String endpoint) {
                this.endpoint = endpoint;
            }

            /**
             * Returns whether the Responses API path is used.
             *
             * @return the written value, or {@code null} when the key is absent and the client's default applies
             */
            @DeprecatedConfigurationProperty(replacement = LLM_OPENAI_ENDPOINT, reason = ENDPOINT_MAPPING)
            public Boolean getResponsesApiEnabled() {
                return responsesApiEnabled;
            }

            /**
             * Sets whether the Responses API path is used.
             *
             * @param responsesApiEnabled
             *            {@code false} to send every request to Chat Completions; {@code null} to keep the default
             */
            public void setResponsesApiEnabled(Boolean responsesApiEnabled) {
                this.responsesApiEnabled = responsesApiEnabled;
            }

            /**
             * Whether nothing under this block was written.
             *
             * <p>
             * Reads fields for null and loads no vendor class, which is what lets the refusal in
             * {@code AimonLlmAutoConfiguration} sit on the enclosing class rather than inside a guarded slice. It
             * asks whether a key was written, not whether it changes anything: {@code responses-api-enabled=true}
             * restates the default and is still a line the Anthropic branch never reads.
             *
             * @return true when every key is absent
             */
            public boolean isEmpty() {
                return reasoningSummary == null && endpoint == null && responsesApiEnabled == null
                        && temperature == null && topP == null && presencePenalty == null && frequencyPenalty == null;
            }

            /**
             * Returns the deployment's default temperature.
             *
             * @return the written value, or {@code null} when the key is absent
             */
            public Double getTemperature() {
                return temperature;
            }

            /**
             * Sets the deployment's default temperature.
             *
             * @param temperature
             *            {@code 0.0} to {@code 2.0}, or {@code null} to send none by default
             */
            public void setTemperature(Double temperature) {
                this.temperature = temperature;
            }

            /**
             * Returns the deployment's default {@code top_p}.
             *
             * @return the written value, or {@code null} when the key is absent
             */
            public Double getTopP() {
                return topP;
            }

            /**
             * Sets the deployment's default {@code top_p}.
             *
             * @param topP
             *            {@code 0.0} to {@code 1.0}, or {@code null} to send none by default
             */
            public void setTopP(Double topP) {
                this.topP = topP;
            }

            /**
             * Returns the deployment's default presence penalty.
             *
             * @return the written value, or {@code null} when the key is absent
             */
            public Double getPresencePenalty() {
                return presencePenalty;
            }

            /**
             * Sets the deployment's default presence penalty.
             *
             * @param presencePenalty
             *            {@code -2.0} to {@code 2.0}, or {@code null} to send none by default
             */
            public void setPresencePenalty(Double presencePenalty) {
                this.presencePenalty = presencePenalty;
            }

            /**
             * Returns the deployment's default frequency penalty.
             *
             * @return the written value, or {@code null} when the key is absent
             */
            public Double getFrequencyPenalty() {
                return frequencyPenalty;
            }

            /**
             * Sets the deployment's default frequency penalty.
             *
             * @param frequencyPenalty
             *            {@code -2.0} to {@code 2.0}, or {@code null} to send none by default
             */
            public void setFrequencyPenalty(Double frequencyPenalty) {
                this.frequencyPenalty = frequencyPenalty;
            }
        }

        /**
         * The {@code aimon.llm.anthropic.*} block — which thinking dialect requests speak, how much of it, whether
         * its text is shown, whether stored thinking blocks are replayed, and the deployment's default
         * {@code temperature}.
         *
         * <p>
         * Nested inside {@code AimonProperties} for the reason {@link ModelCapabilityProperties} states: the
         * documentation guard's walker only descends into types whose name starts with {@code AimonProperties$},
         * so a top-level class would put this whole subtree outside it.
         *
         * <p>
         * <b>{@code thinkingMode} is a {@code String} here and an {@code AnthropicThinkingMode} on the CLI, and
         * that asymmetry is load-bearing rather than an oversight.</b> {@code aimon-llm-anthropic} is
         * {@code compileOnly} in this module, so a deployment that carries only the OpenAI module has no
         * {@code AnthropicThinkingMode} at runtime — and Spring's {@code JavaBeanBinder} calls
         * {@code Class.getDeclaredMethods()} on every bean it binds, which resolves the signatures of the methods
         * it finds. Measured: with the vendor class absent, reading a vendor-typed <em>field</em> for a null check
         * costs nothing, but {@code getDeclaredMethods()} on a class declaring a vendor-typed accessor throws
         * {@code NoClassDefFoundError} — an {@code Error}, which Boot's {@code BindException} wrapping does not
         * catch. The binder short-circuits before that point while nothing under this prefix is set
         * ({@code Binder.containsNoDescendantOf}), so the failure would arrive exactly when somebody first writes
         * {@code aimon.llm.anthropic.*} — most likely by copying the yaml out of the guide and forgetting the
         * dependency. The string is folded onto the enum inside the {@code @ConditionalOnClass}-guarded slice,
         * over {@code AnthropicThinkingMode.values()} so the two surfaces cannot accept different spellings —
         * {@code AimonLlmAutoConfiguration.AnthropicClientConfiguration.thinkingMode(String)} here, and
         * {@code at.aimon.cli.config.AnthropicProviderConfig.ThinkingModeDeserializer} on the CLI.
         *
         * <p>
         * Every field is boxed, and null means "not written": that is what lets an absent block leave
         * {@code AnthropicConfig}'s own defaults (mode {@code OFF}, no budget, no display, replay {@code true})
         * standing, and what lets {@link #isEmpty()} tell an unwritten block from one that says
         * {@code replay-thinking-blocks: true}.
         */
        public static class Anthropic {

            /**
             * Which of Anthropic's two mutually exclusive thinking request shapes to send:
             * {@code off} (the default — send none), {@code extended}, {@code adaptive}, or {@code auto} to send
             * whichever one the capability table says this model speaks. Case-insensitive.
             */
            private String thinkingMode;

            /**
             * Explicit {@code budget_tokens}, at least 1024. Legal <em>only</em> together with
             * {@code thinking-mode: extended} — under any other mode the number would reach nothing, and startup
             * fails rather than dropping it silently. It is clamped below the request's {@code max_tokens}.
             */
            private Integer thinkingBudgetTokens;

            /**
             * Whether to ask the adaptive dialect for readable thinking text — {@code summarized}, the only value
             * offered — and, the same key's other half, whether that text is streamed to subscribers as it is
             * produced. Case-insensitive. Unset by default, and unset means the request is byte-for-byte what it
             * was and no thinking text streams. The server's other accepted value, {@code omitted}, is its own
             * default and is deliberately not offered: it would open the stream and ask for nothing to fill it.
             *
             * <p>
             * On {@code thinking-mode: adaptive} it writes {@code thinking.display}, without which this model
             * generation omits the text entirely. On {@code extended} the deltas already arrive, so it only opens
             * the forwarding gate and no {@code display} is written; under {@code off} nothing reaches it. Both of
             * those latter cases produce one WARN rather than passing in silence.
             */
            private String thinkingDisplay;

            /**
             * Whether stored thinking blocks are replayed on the next request. Defaults to replaying them;
             * {@code false} strips them, which is the vendor's own remedy for <em>"Invalid {@code signature} in
             * {@code thinking} block. The block is bound to a different conversation."</em>
             */
            private Boolean replayThinkingBlocks;

            /**
             * The deployment's default {@code temperature}, {@code 0.0} to {@code 1.0} — Anthropic's range, which is
             * narrower than OpenAI's. Unset by default, and unset means no {@code temperature} is sent unless the
             * request carries its own.
             *
             * <p>
             * It is the middle of three: an agent definition's {@code model.temperature} wins over it, and when
             * neither is written the parameter is left out and the server's default applies. It applies to every
             * request this client sends whose model carries no temperature, not only to agent turns. Subagent
             * requests follow the same rule: they inherit the parent agent's value, and when its definition has none
             * nothing is put on the request, so this key reaches them.
             *
             * <p>
             * A value outside the range fails startup naming this property. A value inside it is not sent either:
             * Anthropic API version 2026-10-21 refuses {@code temperature} on every model, so the client omits it,
             * warns once, and the server's default sampling applies.
             *
             * <p>
             * This is the only sampling key in the block. The Anthropic API has no penalties, and the client reads
             * {@code top_p} from the request alone, so {@code top-p} here is an unknown key and fails startup.
             */
            private Double temperature;

            /**
             * Which HTTP header carries the API key: {@code authorization} (the default, sent as
             * {@code Authorization: Bearer}) or {@code x-api-key}, for a gateway that reads nothing else. The
             * Anthropic API takes either. An unknown value fails startup naming this property.
             */
            private String apiKeyHeader;

            public String getThinkingMode() {
                return thinkingMode;
            }

            public void setThinkingMode(String thinkingMode) {
                this.thinkingMode = thinkingMode;
            }

            public Integer getThinkingBudgetTokens() {
                return thinkingBudgetTokens;
            }

            public void setThinkingBudgetTokens(Integer thinkingBudgetTokens) {
                this.thinkingBudgetTokens = thinkingBudgetTokens;
            }

            public String getThinkingDisplay() {
                return thinkingDisplay;
            }

            public void setThinkingDisplay(String thinkingDisplay) {
                this.thinkingDisplay = thinkingDisplay;
            }

            /**
             * Returns which HTTP header carries the API key.
             *
             * @return the written value, or null when not written
             */
            public String getApiKeyHeader() {
                return apiKeyHeader;
            }

            /**
             * Sets which HTTP header carries the API key.
             *
             * @param apiKeyHeader
             *            {@code authorization} or {@code x-api-key}
             */
            public void setApiKeyHeader(String apiKeyHeader) {
                this.apiKeyHeader = apiKeyHeader;
            }

            public Boolean getReplayThinkingBlocks() {
                return replayThinkingBlocks;
            }

            public void setReplayThinkingBlocks(Boolean replayThinkingBlocks) {
                this.replayThinkingBlocks = replayThinkingBlocks;
            }

            /**
             * Whether nothing under this block was written.
             *
             * <p>
             * Reads fields for null and loads no vendor class, which is what lets the refusal in
             * {@code AimonLlmAutoConfiguration} sit on the enclosing class rather than inside a guarded slice.
             *
             * @return true when every key is absent
             */
            public boolean isEmpty() {
                return thinkingMode == null && thinkingBudgetTokens == null && thinkingDisplay == null
                        && replayThinkingBlocks == null && temperature == null && apiKeyHeader == null;
            }

            /**
             * Returns the deployment's default temperature.
             *
             * @return the written value, or {@code null} when the key is absent
             */
            public Double getTemperature() {
                return temperature;
            }

            /**
             * Sets the deployment's default temperature.
             *
             * @param temperature
             *            {@code 0.0} to {@code 1.0}, or {@code null} to send none by default
             */
            public void setTemperature(Double temperature) {
                this.temperature = temperature;
            }
        }
    }

    /**
     * What one model's request surface accepts, as configuration states it.
     *
     * <p>
     * Every flag is boxed so that "not declared" and "declared false" are different things: an omitted flag keeps
     * {@code ModelCapabilities.unknown()}'s fail-open value, so an entry naming one flag changes that one flag and
     * nothing else. Requiring all six would make an operator answer questions they cannot — a gateway operator knows
     * {@code temperature} earns a 400 and does not know whether the model replays reasoning traces — and inventing
     * {@code supports-reasoning-trace-round-trip=true} routes the deployment at an endpoint a Chat-only gateway does
     * not have. An entry that declares <em>nothing</em> is refused instead, in {@link AimonProperties#validateLlm()};
     * so is one that states <em>both</em> ladder keys, which describe the same fact two ways.
     *
     * <p>
     * Nested inside {@code AimonProperties} rather than beside it because
     * {@code AimonDocumentedPropertiesTest}'s walker only descends into types whose name starts with
     * {@code AimonProperties$}; a top-level class here would leave this whole subtree outside the guard that keeps
     * the documented property names honest.
     *
     * <p>
     * Named with a {@code Properties} suffix, unlike most nested classes here. {@link SessionProperties} carries the
     * same suffix for a different reason — its simple name is banned project-wide — while this one would otherwise
     * collide with {@code at.aimon.core.llm.capability.ModelCapabilities}, a type this module also handles: the LLM
     * slice translates these declarations into it.
     */
    public static class ModelCapabilityProperties {

        /** {@code false} when the model rejects {@code temperature} / {@code top_p} / the penalties. */
        private Boolean supportsSamplingParameters;

        /** {@code true} when the model takes a reasoning-effort parameter at all. */
        private Boolean supportsReasoningEffort;

        /** {@code false} when the endpoint rejects tools together with a non-{@code NONE} effort. */
        private Boolean supportsToolsWithReasoning;

        /** {@code true} when the model returns reasoning traces a client should replay on the next turn. */
        private Boolean supportsReasoningTraceRoundTrip;

        /**
         * The lowest rung on this model's reasoning ladder — the least effort it accepts as a value.
         *
         * <p>
         * The framework's own enum rather than a String: the configuration processor then records the type, so an IDE
         * offers the constants and this starter needs no hand-written metadata hint for them.
         */
        private ReasoningEffort lowestReasoningEffort;

        /**
         * Every rung this model accepts — the general form, for a ladder that cannot be written as a floor because
         * it has a gap in it. The built-in {@code gpt-5.6-terra} row is one: measured, it takes {@code none} and
         * rejects {@code minimal}.
         *
         * <p>
         * A {@code List} because that is what relaxed binding produces for both spellings an operator can write
         * ({@code a,b,c} and an indexed list); the core turns it into a set, where a repeated rung folds because no
         * reading of it differs from the single one. Mutually exclusive with {@link #lowestReasoningEffort} — an
         * entry stating both fails the context rather than picking a winner the operator could not have predicted.
         */
        private List<ReasoningEffort> acceptedReasoningEfforts;

        /**
         * Which shape this model's thinking-request parameter takes — {@code unknown}, {@code either},
         * {@code budgeted} or {@code adaptive}.
         *
         * <p>
         * The framework's own enum rather than a String, for the same reason {@link #lowestReasoningEffort} is: the
         * configuration processor records the type, so an IDE offers the constants and no hand-written metadata hint
         * is needed. This says <em>what a model is</em>, which is why it lives here rather than beside
         * {@code aimon.llm.anthropic.thinking-mode} — that key says what this deployment wants, and
         * {@code thinking-mode: auto} is the value that comes here to ask.
         *
         * <p>
         * Declaring {@code unknown} is not the same as leaving the key out: it states that no built-in row for this
         * name should be acted on.
         */
        private ThinkingDialect thinkingDialect;

        /**
         * {@code false} when the endpoint serving this model rejects a request for a reasoning summary — the gateway
         * that implements {@code reasoning.effort} and 400s on {@code reasoning.summary}.
         */
        private Boolean supportsReasoningSummary;

        /**
         * {@code true} when the model accepts Anthropic's {@code thinking.block_binding} with adaptive thinking, so a
         * client that replays thinking blocks asks the server to drop a stale one instead of failing the request.
         * Built in for {@code claude-sonnet-5-5}, {@code claude-opus-5-5} and {@code claude-haiku-5-5}.
         */
        private Boolean supportsThinkingBlockBinding;

        public Boolean getSupportsSamplingParameters() {
            return supportsSamplingParameters;
        }

        public void setSupportsSamplingParameters(Boolean supportsSamplingParameters) {
            this.supportsSamplingParameters = supportsSamplingParameters;
        }

        public Boolean getSupportsReasoningEffort() {
            return supportsReasoningEffort;
        }

        public void setSupportsReasoningEffort(Boolean supportsReasoningEffort) {
            this.supportsReasoningEffort = supportsReasoningEffort;
        }

        public Boolean getSupportsToolsWithReasoning() {
            return supportsToolsWithReasoning;
        }

        public void setSupportsToolsWithReasoning(Boolean supportsToolsWithReasoning) {
            this.supportsToolsWithReasoning = supportsToolsWithReasoning;
        }

        public Boolean getSupportsReasoningTraceRoundTrip() {
            return supportsReasoningTraceRoundTrip;
        }

        public void setSupportsReasoningTraceRoundTrip(Boolean supportsReasoningTraceRoundTrip) {
            this.supportsReasoningTraceRoundTrip = supportsReasoningTraceRoundTrip;
        }

        public ReasoningEffort getLowestReasoningEffort() {
            return lowestReasoningEffort;
        }

        public void setLowestReasoningEffort(ReasoningEffort lowestReasoningEffort) {
            this.lowestReasoningEffort = lowestReasoningEffort;
        }

        public List<ReasoningEffort> getAcceptedReasoningEfforts() {
            return acceptedReasoningEfforts;
        }

        public void setAcceptedReasoningEfforts(List<ReasoningEffort> acceptedReasoningEfforts) {
            this.acceptedReasoningEfforts = acceptedReasoningEfforts;
        }

        public ThinkingDialect getThinkingDialect() {
            return thinkingDialect;
        }

        public void setThinkingDialect(ThinkingDialect thinkingDialect) {
            this.thinkingDialect = thinkingDialect;
        }

        public Boolean getSupportsReasoningSummary() {
            return supportsReasoningSummary;
        }

        public void setSupportsReasoningSummary(Boolean supportsReasoningSummary) {
            this.supportsReasoningSummary = supportsReasoningSummary;
        }

        /**
         * @return whether the model accepts {@code thinking.block_binding}, or {@code null} when undeclared
         */
        public Boolean getSupportsThinkingBlockBinding() {
            return supportsThinkingBlockBinding;
        }

        /**
         * @param supportsThinkingBlockBinding
         *            {@code true} when the model accepts {@code thinking.block_binding} with adaptive thinking;
         *            {@code null} to leave the flag undeclared
         */
        public void setSupportsThinkingBlockBinding(Boolean supportsThinkingBlockBinding) {
            this.supportsThinkingBlockBinding = supportsThinkingBlockBinding;
        }

        /**
         * Translates this entry into the framework's neutral declaration type.
         *
         * <p>
         * A field copy and nothing more — what an omitted flag means is decided by
         * {@link ModelCapabilityDeclaration}, and what a declared entry does to the table by
         * {@link InMemoryModelCapabilityRegistry#withDefaultsExtendedBy(Map)}. Neither rule is restated here.
         *
         * @return the declaration this entry stands for
         * @throws IllegalArgumentException
         *             if the entry declares none of the flags, or if it declares both ladder keys
         */
        ModelCapabilityDeclaration toDeclaration() {
            return ModelCapabilityDeclaration.builder().supportsSamplingParameters(supportsSamplingParameters)
                    .supportsReasoningEffort(supportsReasoningEffort)
                    .supportsToolsWithReasoning(supportsToolsWithReasoning)
                    .supportsReasoningTraceRoundTrip(supportsReasoningTraceRoundTrip)
                    .lowestReasoningEffort(lowestReasoningEffort).acceptedReasoningEfforts(rungSet())
                    .thinkingDialect(thinkingDialect).supportsReasoningSummary(supportsReasoningSummary)
                    .supportsThinkingBlockBinding(supportsThinkingBlockBinding).build();
        }

        /**
         * The declared rungs as a set, or {@code null} when the key was not written.
         *
         * <p>
         * An <em>empty</em> list is deliberately not folded into {@code null}: it becomes an empty set and the core
         * refuses it by name. Treating it as "not declared" would make something the operator wrote do nothing, and
         * a silent no-op is the failure this whole surface exists to remove.
         *
         * <p>
         * An empty <em>element</em> is refused for the same reason, and names <em>which</em> one. The spelling that
         * reaches here is the comma-delimited one — {@code accepted-reasoning-efforts=none,,high}, and a trailing
         * comma alike — where the empty token survives the split and relaxed conversion makes it a {@code null} in
         * the list. Skipping it would narrow which requests this model is allowed to send without saying so, and a
         * narrowed ladder does not fail: it surfaces later as an omitted parameter, which reads as the model's
         * behaviour rather than as a typo. The property path is put on the message by {@code declarationOf}'s catch.
         *
         * <p>
         * The <em>indexed</em> spelling never gets this far, and that is Boot's doing rather than ours: measured,
         * {@code accepted-reasoning-efforts[1]=} leaves that index <strong>unbound</strong> instead of converting it
         * to {@code null}, and {@code IndexedElementsBinder} then refuses it and every index after it. So that
         * spelling of the mistake was already loud, for an unrelated reason.
         */
        private Set<ReasoningEffort> rungSet() {
            if (acceptedReasoningEfforts == null) {
                return null;
            }
            final Set<ReasoningEffort> rungs = EnumSet.noneOf(ReasoningEffort.class);
            for (int index = 0; index < acceptedReasoningEfforts.size(); index++) {
                final ReasoningEffort rung = acceptedReasoningEfforts.get(index);
                if (rung == null) {
                    throw new IllegalArgumentException("accepted-reasoning-efforts[" + index + "] has no value. An"
                            + " empty list entry is a configuration error rather than a rung to skip — skipping it"
                            + " would narrow which requests this model is allowed to send without saying so. Remove"
                            + " the entry, or give it one of: none, minimal, low, medium, high.");
                }
                rungs.add(rung);
            }
            return rungs;
        }
    }

    /**
     * Ceiling applied to a single turn.
     *
     * <p>
     * Finite by default, unlike the framework's own {@code ExecutionBudget.unlimited()}. An unbounded ReAct
     * loop is a defensible default for an interactive CLI where a human watches it and can press Ctrl-C; it is
     * not one for a server process where the same loop is a request handler nobody is watching.
     */
    public static class Budget {

        /** Maximum ReAct iterations in one turn. */
        private Integer maxIterations = 20;

        /** Maximum tokens across one turn. */
        private Integer maxTokens = 100_000;

        /** Wall-clock ceiling for one turn. */
        private Duration maxWallClock = Duration.ofSeconds(120);

        public Integer getMaxIterations() {
            return maxIterations;
        }

        public void setMaxIterations(Integer maxIterations) {
            this.maxIterations = maxIterations;
        }

        public Integer getMaxTokens() {
            return maxTokens;
        }

        public void setMaxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
        }

        public Duration getMaxWallClock() {
            return maxWallClock;
        }

        public void setMaxWallClock(Duration maxWallClock) {
            this.maxWallClock = maxWallClock;
        }
    }

    /**
     * {@code aimon.context.*} — how an agent's LLM view is shrunk as a conversation grows.
     */
    public static class ContextProperties {

        /**
         * The context engine agents get when their AGENT.md names none ({@code context-engine}): {@code default}
         * compacts the whole view into one summary near the model's limit; {@code rolling} keeps the start and the
         * recent end verbatim, summarizes the middle earlier and in smaller steps, and registers the
         * {@code SessionHistory} tool. {@code rolling} requires {@code aimon.session.log-write-format=v2}; startup
         * fails otherwise.
         */
        private ContextEngineKind engine = ContextEngineKind.DEFAULT;

        /**
         * {@code aimon.context.rolling.*} — thresholds of the rolling engine, for every agent that runs it (chosen
         * here or in its AGENT.md). An unset value keeps the engine default. The summary model is not a property; set
         * it through {@code ExecutorSpec.rollingContextEngineCustomizer}.
         */
        private final Rolling rolling = new Rolling();

        public ContextEngineKind getEngine() {
            return engine;
        }

        public void setEngine(ContextEngineKind engine) {
            this.engine = engine;
        }

        public Rolling getRolling() {
            return rolling;
        }

        /** The rolling engine's thresholds; ratios are fractions of the model's effective window, in (0, 1]. */
        public static class Rolling {

            /** Why {@code auto-compact-ratio} is refused, and what replaced it. */
            static final String AUTO_COMPACT_RATIO_REMOVED = "auto compaction now starts at one ratio of the"
                    + " effective window for both context engines, set per agent with AGENT.md"
                    + " context.auto-compact-ratio (default 0.8)";

            /** Removed; setting it fails startup (see {@link #getAutoCompactRatio()}). */
            private Double autoCompactRatio;

            /** Cap on the head's conversation tokens (engine default 0.05). */
            private Double headTokenRatio;

            /** Budget of the verbatim tail (engine default 0.20). */
            private Double tailTokenRatio;

            /** Summary length asked of the model (engine default 0.08). */
            private Double summaryTokenRatio;

            /** Smallest tail rolling must be able to keep, else a call falls back to the default engine (0.05). */
            private Double minTailRatio;

            /** Smallest tool result, in tokens, worth eliding before summarizing (engine default 500). */
            private Integer pruneMinTokens;

            /**
             * Returns the removed rolling start ratio, bound so that {@link AimonProperties#afterPropertiesSet()} can
             * refuse it by name.
             *
             * @return the written value, or {@code null} when the key is absent
             * @deprecated removed — auto compaction starts at one ratio for both engines, set per agent with AGENT.md
             *             {@code context.auto-compact-ratio}; setting this property fails startup
             */
            @Deprecated
            @DeprecatedConfigurationProperty(reason = AUTO_COMPACT_RATIO_REMOVED)
            public Double getAutoCompactRatio() {
                return autoCompactRatio;
            }

            /**
             * Sets the removed rolling start ratio; any value fails startup.
             *
             * @param autoCompactRatio
             *            the written value
             * @deprecated see {@link #getAutoCompactRatio()}
             */
            @Deprecated
            public void setAutoCompactRatio(Double autoCompactRatio) {
                this.autoCompactRatio = autoCompactRatio;
            }

            public Double getHeadTokenRatio() {
                return headTokenRatio;
            }

            public void setHeadTokenRatio(Double headTokenRatio) {
                this.headTokenRatio = headTokenRatio;
            }

            public Double getTailTokenRatio() {
                return tailTokenRatio;
            }

            public void setTailTokenRatio(Double tailTokenRatio) {
                this.tailTokenRatio = tailTokenRatio;
            }

            public Double getSummaryTokenRatio() {
                return summaryTokenRatio;
            }

            public void setSummaryTokenRatio(Double summaryTokenRatio) {
                this.summaryTokenRatio = summaryTokenRatio;
            }

            public Double getMinTailRatio() {
                return minTailRatio;
            }

            public void setMinTailRatio(Double minTailRatio) {
                this.minTailRatio = minTailRatio;
            }

            public Integer getPruneMinTokens() {
                return pruneMinTokens;
            }

            public void setPruneMinTokens(Integer pruneMinTokens) {
                this.pruneMinTokens = pruneMinTokens;
            }

            /** Whether any threshold is set. */
            public boolean isTuned() {
                return headTokenRatio != null || tailTokenRatio != null || summaryTokenRatio != null
                        || minTailRatio != null || pruneMinTokens != null;
            }
        }
    }

    /**
     * Session storage and cache tuning.
     *
     * <p>
     * Not named {@code Session}: that simple name is banned project-wide because it does not say which of the
     * two session lifetimes it means, and an ArchUnit rule enforces it.
     */
    public static class SessionProperties {

        /**
         * Backing store. Anything other than {@code in-memory} requires the application to define the matching
         * {@code SessionRecordStore} bean — this starter selects, it does not construct.
         */
        private SessionStoreType store = SessionStoreType.IN_MEMORY;

        /**
         * Deployment topology. The framework's own enum rather than a starter-local copy: this value decides
         * whether missing session SPIs may default to in-memory implementations, and a second enum that had to
         * be translated into the first would be a place for the two meanings to drift apart.
         */
        private DeploymentMode mode = DeploymentMode.SINGLE_NODE;

        /**
         * Identity this node claims session leases under. Required under {@code mode=distributed}; ignored
         * otherwise, where the router generates one per process.
         *
         * <p>
         * It has to be stable across restarts of the same node, not merely unique — a node that comes back under a
         * new identity cannot reclaim the leases it left behind, so its sessions wait out the lease TTL before any
         * node can serve them. A pod or host name satisfies both; a generated UUID satisfies only the first.
         */
        private String nodeId;

        /** How long shutdown waits for in-flight turns to finish before abandoning them. */
        private Duration shutdownDrainTimeout = SessionSpec.DEFAULT_DRAIN_TIMEOUT;

        /**
         * The session log format this node writes: {@code v2} (default) or {@code v1}. Every build reads both; a
         * cluster that still runs nodes of a build that cannot read {@code v2} pins {@code v1} until every node can.
         * {@code v2} keeps the log append-only and is what {@code aimon.context.engine=rolling} requires.
         */
        private SessionLogFormat logWriteFormat = SessionLogFormat.V2;

        /**
         * How often this node sweeps the segment store for orphan log segments — the ones per-session garbage
         * collection never reaches because nobody resumes their session. Unset (the default) leaves the sweep off.
         * Needs a segment store: an in-memory record store brings one, a supplied record store needs a
         * {@code SessionLogSegmentStore} bean. Safe on every node of a cluster at once, and cheap there too: with a
         * {@code SessionLeaseStore} bean the nodes take the pass in turns through a sweep lease, so the cluster scans
         * the store once per interval rather than once per node.
         */
        private Duration segmentSweepInterval;

        /**
         * How old an orphan segment must be before the sweep deletes it. Unset means 24 hours. Setting it without
         * {@code segment-sweep-interval} is refused at startup rather than ignored — a grace with no sweep to apply it
         * to is a configuration that does nothing.
         */
        private Duration segmentSweepGrace;

        private final Cache cache = new Cache();

        private final Wake wake = new Wake();
        private final TurnResume turnResume = new TurnResume();

        public SessionStoreType getStore() {
            return store;
        }

        public void setStore(SessionStoreType store) {
            this.store = store;
        }

        public DeploymentMode getMode() {
            return mode;
        }

        public void setMode(DeploymentMode mode) {
            this.mode = mode;
        }

        public String getNodeId() {
            return nodeId;
        }

        public void setNodeId(String nodeId) {
            this.nodeId = nodeId;
        }

        public Duration getShutdownDrainTimeout() {
            return shutdownDrainTimeout;
        }

        public SessionLogFormat getLogWriteFormat() {
            return logWriteFormat;
        }

        public void setLogWriteFormat(SessionLogFormat logWriteFormat) {
            // Null restores the default, as SessionSpec and the CLI read it, so the starter's own check agrees.
            this.logWriteFormat = logWriteFormat == null ? SessionLogFormat.V2 : logWriteFormat;
        }

        public Duration getSegmentSweepInterval() {
            return segmentSweepInterval;
        }

        public void setSegmentSweepInterval(Duration segmentSweepInterval) {
            this.segmentSweepInterval = segmentSweepInterval;
        }

        public Duration getSegmentSweepGrace() {
            return segmentSweepGrace;
        }

        public void setSegmentSweepGrace(Duration segmentSweepGrace) {
            this.segmentSweepGrace = segmentSweepGrace;
        }

        public void setShutdownDrainTimeout(Duration shutdownDrainTimeout) {
            this.shutdownDrainTimeout = shutdownDrainTimeout;
        }

        public Cache getCache() {
            return cache;
        }

        /** @return the settings for waking idle sessions */
        public Wake getWake() {
            return wake;
        }

        /** @return the settings for continuing turns a shutdown cut */
        public TurnResume getTurnResume() {
            return turnResume;
        }

        /**
         * Continuing the session turns a shutdown cut, on this node after a restart or on a peer during a rolling
         * deploy (design {@code docs/design/session/turn-resume.md}). On by default, but it takes effect only with a
         * {@code TurnResumeLedger} bean — a session backend's ledger, which outlives the process. An agent opts out
         * with {@code resume-on-restart: false} in its definition.
         */
        public static class TurnResume {

            /** On by default: a resumed turn continues work the user asked for and was waiting on. */
            private boolean enabled = true;

            /** The age past which a cut turn is no longer resumed. */
            private Duration maxAge = TurnResumePolicy.DEFAULT_MAX_AGE;

            /** How many resumes in a row are allowed. */
            private int maxChain = TurnResumePolicy.DEFAULT_MAX_CHAIN;

            /** How many times one cut turn is submitted before it is given up. */
            private int maxAttempts = TurnResumePolicy.DEFAULT_MAX_ATTEMPTS;

            /** The interval between ledger sweeps. */
            private Duration sweepInterval = TurnResumePolicy.DEFAULT_SWEEP_INTERVAL;

            /** @return whether turns a shutdown cut are continued */
            public boolean isEnabled() {
                return enabled;
            }

            /**
             * @param enabled
             *            whether turns a shutdown cut are continued
             */
            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            /** @return the age past which a cut turn is no longer resumed */
            public Duration getMaxAge() {
                return maxAge;
            }

            /**
             * @param maxAge
             *            the age past which a cut turn is no longer resumed
             */
            public void setMaxAge(Duration maxAge) {
                this.maxAge = maxAge;
            }

            /** @return how many resumes in a row are allowed */
            public int getMaxChain() {
                return maxChain;
            }

            /**
             * @param maxChain
             *            how many resumes in a row are allowed
             */
            public void setMaxChain(int maxChain) {
                this.maxChain = maxChain;
            }

            /** @return how many times one cut turn is submitted */
            public int getMaxAttempts() {
                return maxAttempts;
            }

            /**
             * @param maxAttempts
             *            how many times one cut turn is submitted
             */
            public void setMaxAttempts(int maxAttempts) {
                this.maxAttempts = maxAttempts;
            }

            /** @return the interval between ledger sweeps */
            public Duration getSweepInterval() {
                return sweepInterval;
            }

            /**
             * @param sweepInterval
             *            the interval between ledger sweeps
             */
            public void setSweepInterval(Duration sweepInterval) {
                this.sweepInterval = sweepInterval;
            }

            /** @return the policy these properties describe */
            public TurnResumePolicy toPolicy() {
                if (!enabled) {
                    return TurnResumePolicy.disabled();
                }
                return TurnResumePolicy.builder().maxAge(maxAge).maxChain(maxChain).maxAttempts(maxAttempts)
                        .sweepInterval(sweepInterval).build();
            }
        }

        /**
         * Waking an idle session for its background notifications — a monitor's events — so the agent reacts while
         * nobody is typing (design {@code docs/design/session/idle-wake.md}). A woken session runs a turn as its
         * recorded owner; a session without an owner is never woken. A {@code WakeLedger} bean keeps the caps across
         * nodes.
         */
        public static class Wake {

            /** Off by default: a woken session runs LLM calls nobody typed. */
            private boolean enabled;

            /**
             * Queue entry kinds that wake a session: {@code monitor-event} (default) and
             * {@code subagent-task-completed}.
             */
            private List<String> kinds = new ArrayList<>(List.of(WakePolicy.MONITOR_EVENTS));

            /** How long notifications are gathered into one turn. */
            private Duration debounce = WakePolicy.defaults().getDebounce();

            /** The most wakes of one session within an hour. */
            private int maxPerHour = WakePolicy.DEFAULT_MAX_PER_HOUR;

            /** The most wakes of one session in a row without a turn of the user's in between. */
            private int maxConsecutive = WakePolicy.DEFAULT_MAX_CONSECUTIVE;

            /** @return whether idle sessions are woken */
            public boolean isEnabled() {
                return enabled;
            }

            /**
             * @param enabled
             *            whether idle sessions are woken
             */
            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            /** @return the queue entry kinds that wake a session */
            public List<String> getKinds() {
                return kinds;
            }

            /**
             * @param kinds
             *            the queue entry kinds that wake a session
             */
            public void setKinds(List<String> kinds) {
                this.kinds = kinds;
            }

            /** @return how long notifications are gathered into one turn */
            public Duration getDebounce() {
                return debounce;
            }

            /**
             * @param debounce
             *            how long notifications are gathered into one turn
             */
            public void setDebounce(Duration debounce) {
                this.debounce = debounce;
            }

            /** @return the most wakes of one session within an hour */
            public int getMaxPerHour() {
                return maxPerHour;
            }

            /**
             * @param maxPerHour
             *            the most wakes of one session within an hour
             */
            public void setMaxPerHour(int maxPerHour) {
                this.maxPerHour = maxPerHour;
            }

            /** @return the most wakes in a row without a user turn */
            public int getMaxConsecutive() {
                return maxConsecutive;
            }

            /**
             * @param maxConsecutive
             *            the most wakes in a row without a user turn
             */
            public void setMaxConsecutive(int maxConsecutive) {
                this.maxConsecutive = maxConsecutive;
            }

            /** @return the policy these properties describe, or null when waking is off */
            public WakePolicy toPolicy() {
                if (!enabled) {
                    return null;
                }
                return WakePolicy.builder().kinds(new LinkedHashSet<>(kinds)).debounce(debounce).maxPerHour(maxPerHour)
                        .maxConsecutive(maxConsecutive).build();
            }
        }

        /** Bounds on the node-local live-session cache. */
        public static class Cache {

            /** Maximum live sessions held on this node before the least recently used one is evicted. */
            private Integer maxEntries = 1000;

            /** How long a live session may sit idle before it is evicted. Its stored history survives. */
            private Duration idleTtl = Duration.ofMinutes(30);

            public Integer getMaxEntries() {
                return maxEntries;
            }

            public void setMaxEntries(Integer maxEntries) {
                this.maxEntries = maxEntries;
            }

            public Duration getIdleTtl() {
                return idleTtl;
            }

            public void setIdleTtl(Duration idleTtl) {
                this.idleTtl = idleTtl;
            }
        }
    }

    /**
     * Programmatic tool calling ({@code aimon.programmatic.*}; {@code docs/design/tool/programmatic-tool-calling.md}
     * §16): whether the stack assembles the code execution engines on the class path and registers {@code ExecuteCode},
     * and the limits every program is held to. What an agent opens to code is its own definition
     * ({@code programmatic-tools}).
     */
    public static class Programmatic {

        /**
         * Off by default. When on, every engine on the class path is created ({@code aimon-graaljs} adds the
         * JavaScript one; {@code aimon-core} always adds the Python shell engine, which runs only in a sandboxed
         * environment) — GraalJS has no hard guest-heap limit, so a program can exhaust this JVM's memory.
         */
        private boolean enabled;

        /**
         * How far the tools an agent opens to the shell engine (Python in a sandbox) may reach: {@code environment}
         * (default), {@code host} or {@code unrestricted} ({@code docs/design/tool/programmatic-tool-calling-shell.md}
         * §12.2). An agent's {@code shell-engine-tool-scope} can only narrow it; {@code unrestricted} is warned at
         * startup.
         */
        private ShellEngineToolScope shellEngineToolScope = ShellEngineToolScope.ENVIRONMENT;

        private final Limits limits = new Limits();

        /** @return the application's shell engine tool scope */
        public ShellEngineToolScope getShellEngineToolScope() {
            return shellEngineToolScope;
        }

        /**
         * @param shellEngineToolScope
         *            the application's shell engine tool scope
         */
        public void setShellEngineToolScope(ShellEngineToolScope shellEngineToolScope) {
            this.shellEngineToolScope = shellEngineToolScope;
        }

        /** @return whether programmatic tool calling is assembled */
        public boolean isEnabled() {
            return enabled;
        }

        /**
         * @param enabled
         *            whether programmatic tool calling is assembled
         */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        /** @return the limits */
        public Limits getLimits() {
            return limits;
        }

        /** {@code aimon.programmatic.limits.*}: each unset key keeps the design's default. */
        public static class Limits {

            /** The default wall clock of one program (120s). */
            private Duration wallClock;

            /** The most a program may ask for with {@code timeout_seconds} (600s). */
            private Duration maxWallClock;

            /** The most tool calls one program may make (200). */
            private Integer maxNestedCalls;

            /** The most calls one program may make to one MUTATING tool (20). */
            private Integer maxMutatingCallsPerTool;

            /** The most nested calls running at once (8). */
            private Integer maxConcurrentCalls;

            /** The JavaScript statement limit (10M). */
            private Long maxStatements;

            /** The largest arguments of one nested call, in bytes (1 MiB). */
            private Integer maxArgumentBytes;

            /** The total bytes of tool results one program may take in (16 MiB). */
            private Long maxResultBytes;

            /** The total output one program may write (4 MiB). */
            private Long maxScriptOutputBytes;

            /** The longest output the observation keeps (20,000). */
            private Integer maxObservationChars;

            /** The longest log tail the observation keeps (4,000). */
            private Integer maxLogChars;

            /** @return the value, or null for the default */
            public Duration getWallClock() {
                return wallClock;
            }

            /**
             * @param wallClock
             *            the value, or null for the default
             */
            public void setWallClock(Duration wallClock) {
                this.wallClock = wallClock;
            }

            /** @return the value, or null for the default */
            public Duration getMaxWallClock() {
                return maxWallClock;
            }

            /**
             * @param maxWallClock
             *            the value, or null for the default
             */
            public void setMaxWallClock(Duration maxWallClock) {
                this.maxWallClock = maxWallClock;
            }

            /** @return the value, or null for the default */
            public Integer getMaxNestedCalls() {
                return maxNestedCalls;
            }

            /**
             * @param maxNestedCalls
             *            the value, or null for the default
             */
            public void setMaxNestedCalls(Integer maxNestedCalls) {
                this.maxNestedCalls = maxNestedCalls;
            }

            /** @return the value, or null for the default */
            public Integer getMaxMutatingCallsPerTool() {
                return maxMutatingCallsPerTool;
            }

            /**
             * @param maxMutatingCallsPerTool
             *            the value, or null for the default
             */
            public void setMaxMutatingCallsPerTool(Integer maxMutatingCallsPerTool) {
                this.maxMutatingCallsPerTool = maxMutatingCallsPerTool;
            }

            /** @return the value, or null for the default */
            public Integer getMaxConcurrentCalls() {
                return maxConcurrentCalls;
            }

            /**
             * @param maxConcurrentCalls
             *            the value, or null for the default
             */
            public void setMaxConcurrentCalls(Integer maxConcurrentCalls) {
                this.maxConcurrentCalls = maxConcurrentCalls;
            }

            /** @return the value, or null for the default */
            public Long getMaxStatements() {
                return maxStatements;
            }

            /**
             * @param maxStatements
             *            the value, or null for the default
             */
            public void setMaxStatements(Long maxStatements) {
                this.maxStatements = maxStatements;
            }

            /** @return the value, or null for the default */
            public Integer getMaxArgumentBytes() {
                return maxArgumentBytes;
            }

            /**
             * @param maxArgumentBytes
             *            the value, or null for the default
             */
            public void setMaxArgumentBytes(Integer maxArgumentBytes) {
                this.maxArgumentBytes = maxArgumentBytes;
            }

            /** @return the value, or null for the default */
            public Long getMaxResultBytes() {
                return maxResultBytes;
            }

            /**
             * @param maxResultBytes
             *            the value, or null for the default
             */
            public void setMaxResultBytes(Long maxResultBytes) {
                this.maxResultBytes = maxResultBytes;
            }

            /** @return the value, or null for the default */
            public Long getMaxScriptOutputBytes() {
                return maxScriptOutputBytes;
            }

            /**
             * @param maxScriptOutputBytes
             *            the value, or null for the default
             */
            public void setMaxScriptOutputBytes(Long maxScriptOutputBytes) {
                this.maxScriptOutputBytes = maxScriptOutputBytes;
            }

            /** @return the value, or null for the default */
            public Integer getMaxObservationChars() {
                return maxObservationChars;
            }

            /**
             * @param maxObservationChars
             *            the value, or null for the default
             */
            public void setMaxObservationChars(Integer maxObservationChars) {
                this.maxObservationChars = maxObservationChars;
            }

            /** @return the value, or null for the default */
            public Integer getMaxLogChars() {
                return maxLogChars;
            }

            /**
             * @param maxLogChars
             *            the value, or null for the default
             */
            public void setMaxLogChars(Integer maxLogChars) {
                this.maxLogChars = maxLogChars;
            }

            /**
             * Returns the limits as the core value.
             *
             * @return the limits (never null)
             */
            public CodeExecutionLimits toLimits() {
                final CodeExecutionLimits.Builder builder = CodeExecutionLimits.builder();
                if (wallClock != null) {
                    builder.wallClock(wallClock);
                }
                if (maxWallClock != null) {
                    builder.maxWallClock(maxWallClock);
                }
                if (maxNestedCalls != null) {
                    builder.maxNestedCalls(maxNestedCalls);
                }
                if (maxMutatingCallsPerTool != null) {
                    builder.maxMutatingCallsPerTool(maxMutatingCallsPerTool);
                }
                if (maxConcurrentCalls != null) {
                    builder.maxConcurrentCalls(maxConcurrentCalls);
                }
                if (maxStatements != null) {
                    builder.maxStatements(maxStatements);
                }
                if (maxArgumentBytes != null) {
                    builder.maxArgumentBytes(maxArgumentBytes);
                }
                if (maxResultBytes != null) {
                    builder.maxResultBytes(maxResultBytes);
                }
                if (maxScriptOutputBytes != null) {
                    builder.maxScriptOutputBytes(maxScriptOutputBytes);
                }
                if (maxObservationChars != null) {
                    builder.maxObservationChars(maxObservationChars);
                }
                if (maxLogChars != null) {
                    builder.maxLogChars(maxLogChars);
                }
                return builder.build();
            }
        }
    }

    /** Which built-in tools the agent is given. */
    public static class Tools {

        private final Bash bash = new Bash();

        private final Artifact artifact = new Artifact();

        private final Monitor monitor = new Monitor();

        public Bash getBash() {
            return bash;
        }

        /** @return the background monitor tools' settings */
        public Monitor getMonitor() {
            return monitor;
        }

        /**
         * The background {@code Monitor} / {@code MonitorStop} tools. Beans of type {@code MonitorSourceFactory} are
         * registered as monitor sources the model can start by name, and a {@code MonitorStore} bean replaces the
         * in-memory record of running monitors.
         */
        public static class Monitor {

            /**
             * Off by default: a monitor puts messages into a conversation that nobody typed, and its command form runs
             * a shell command for up to half an hour. The command form is further bounded by the {@code Bash}
             * permission entries.
             */
            private boolean enabled;

            /**
             * Whether monitors may open WebSockets (the built-in {@code websocket} source; public hosts only). The
             * built-in {@code shell} source follows {@code aimon.tools.bash.enabled} instead.
             */
            private boolean websocketEnabled = true;

            /** @return whether monitors may open WebSockets */
            public boolean isWebsocketEnabled() {
                return websocketEnabled;
            }

            /**
             * @param websocketEnabled
             *            whether monitors may open WebSockets
             */
            public void setWebsocketEnabled(boolean websocketEnabled) {
                this.websocketEnabled = websocketEnabled;
            }

            /** @return whether {@code Monitor} and {@code MonitorStop} are registered */
            public boolean isEnabled() {
                return enabled;
            }

            /**
             * @param enabled
             *            whether to register {@code Monitor} and {@code MonitorStop}
             */
            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }

        public Artifact getArtifact() {
            return artifact;
        }

        /**
         * Whether {@code Write}/{@code Edit} register what they write as downloadable artifacts, and how much an
         * execution whose environment is not durable may archive into the control store (execution-environment-files
         * design §7).
         */
        public static class Artifact {

            /** Off by default, as before: a server that offers no download endpoint has no use for artifacts. */
            private boolean enabled;

            /** The largest single file archived from a non-durable environment (default 50 MB). */
            private long maxFileBytes = ArtifactPolicy.DEFAULT_MAX_FILE_BYTES;

            /** The most one execution archives from a non-durable environment in total (default 100 MB). */
            private long maxExecutionBytes = ArtifactPolicy.DEFAULT_MAX_EXECUTION_BYTES;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public long getMaxFileBytes() {
                return maxFileBytes;
            }

            public void setMaxFileBytes(long maxFileBytes) {
                this.maxFileBytes = maxFileBytes;
            }

            public long getMaxExecutionBytes() {
                return maxExecutionBytes;
            }

            public void setMaxExecutionBytes(long maxExecutionBytes) {
                this.maxExecutionBytes = maxExecutionBytes;
            }

            /** @return the policy these properties describe */
            public ArtifactPolicy toPolicy() {
                return ArtifactPolicy.builder().enabled(enabled).maxFileBytes(maxFileBytes)
                        .maxExecutionBytes(maxExecutionBytes).build();
            }
        }

        /** The shell tool. */
        public static class Bash {

            /**
             * Off by default. The CLI hands the agent a shell because a human approves each command; a server
             * process has nobody to ask, so arbitrary command execution has to be opted into explicitly.
             */
            private boolean enabled;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }
        }
    }

    /**
     * Where the agents' executions run: the filesystem their file tools see and the shell {@code Bash} runs in
     * (execution-environment design §4). A bean of type {@code ExecutionEnvironmentProvider} replaces the local
     * default for every runtime.
     */
    public static class EnvironmentProperties {

        private final Staging staging = new Staging();

        /**
         * Whether the control store ({@code .aimon/} of each workspace — skill, agent and command definitions, task
         * outputs) is visible and writable to the file tools. Off by default: the model does not edit its own skills
         * by accident. Turning it on is the explicit opt-in.
         */
        private boolean controlWritable;

        /**
         * The longest a background command ({@code Bash} with {@code run_in_background}) may run before the shell
         * stops it — the backstop for a command the model never stops with {@code KillShell}. Unset, it is 24 hours.
         * Applies to the local provider; an {@code ExecutionEnvironmentProvider} bean answers for its own
         * environments.
         */
        private Duration backgroundCommandTimeout;

        public Staging getStaging() {
            return staging;
        }

        public Duration getBackgroundCommandTimeout() {
            return backgroundCommandTimeout;
        }

        public void setBackgroundCommandTimeout(Duration backgroundCommandTimeout) {
            this.backgroundCommandTimeout = backgroundCommandTimeout;
        }

        public boolean isControlWritable() {
            return controlWritable;
        }

        public void setControlWritable(boolean controlWritable) {
            this.controlWritable = controlWritable;
        }

        /** Skill files staged into the workspace for the model's shell and file tools. */
        public static class Staging {

            /**
             * The limit on one skill directory's staged size (default 50 MB); exclude large files with .stageignore.
             */
            private long maxBytes = ExecutionEnvironmentSpec.DEFAULT_MAX_STAGED_BYTES;

            public long getMaxBytes() {
                return maxBytes;
            }

            public void setMaxBytes(long maxBytes) {
                this.maxBytes = maxBytes;
            }
        }
    }

    /** Skill loading and invocation policy. */
    public static class Skill {

        private final Approval approval = new Approval();

        /**
         * Directories a symbolic link in an agent bundle's skills/ directory may resolve into, besides that directory
         * itself. Absolute paths; a relative path, a blank entry or a filesystem root (/) fails startup. Empty by
         * default: a skill with a link that leaves skills/ is not loaded. Reaches bundles read from a directory on
         * the class path, not ones inside a jar.
         */
        private List<String> allowedLinkRoots = new ArrayList<>();

        public Approval getApproval() {
            return approval;
        }

        /**
         * Returns {@code aimon.skill.allowed-link-roots} as written; {@link #toAllowedLinkRoots()} checks it.
         *
         * @return the entries, possibly empty, never null
         */
        public List<String> getAllowedLinkRoots() {
            return allowedLinkRoots;
        }

        /**
         * Sets {@code aimon.skill.allowed-link-roots}.
         *
         * @param allowedLinkRoots
         *            the entries, or null for none
         */
        public void setAllowedLinkRoots(List<String> allowedLinkRoots) {
            this.allowedLinkRoots = (allowedLinkRoots == null) ? new ArrayList<>() : allowedLinkRoots;
        }

        /**
         * Turns {@code aimon.skill.allowed-link-roots} into the paths the stack spec takes, refusing an entry the
         * link rule cannot use — by property and index, at startup, rather than when the first bundle is read (a
         * bundle in a jar never reads the list at all).
         *
         * <p>
         * An entry must be an absolute path: a relative one would name a different directory depending on where the
         * application is started, and a blank one is a gap in an indexed property or a stray comma. A filesystem root
         * is refused because every path lies under it, which would switch the rule off while it still looks
         * configured. A directory that does not exist is accepted and matches nothing.
         *
         * @return the allowed link roots, normalised, in the order written
         * @throws IllegalStateException
         *             if an entry is blank, not a path, not absolute, or a filesystem root
         */
        public List<Path> toAllowedLinkRoots() {
            final List<Path> roots = new ArrayList<>(allowedLinkRoots.size());
            for (int i = 0; i < allowedLinkRoots.size(); i++) {
                final String property = SKILL_ALLOWED_LINK_ROOTS + "[" + i + "]";
                final String value = allowedLinkRoots.get(i);
                if (isBlank(value)) {
                    throw new IllegalStateException(property + " is blank. Remove the entry — it is either a gap in"
                            + " an indexed property or a stray comma, and it allows no directory.");
                }
                final Path root;
                try {
                    root = Path.of(value);
                } catch (InvalidPathException e) {
                    throw new IllegalStateException(property + "=" + value + " is not a valid path.", e);
                }
                if (!root.isAbsolute()) {
                    throw new IllegalStateException(property + "=" + value + " must be an absolute path. A relative"
                            + " path would name a different directory wherever the application is started.");
                }
                try {
                    roots.addAll(VirtualFileSystems.checkedLinkRoots(List.of(root)));
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException(property + "=" + value + " must not be a filesystem root: every"
                            + " path lies under it, so it would allow a skill link to resolve anywhere.", e);
                }
            }
            return List.copyOf(roots);
        }

        /**
         * What happens when a skill runs that no stored approval covers.
         *
         * <p>
         * Two of the three settings here only mean something under a particular {@link #getMode() mode}, and
         * neither is validated against it. Setting {@code allow} under {@code mode=deny} is not an error, it is
         * a list nothing reads — the same way {@code pending-turn-ttl} under any mode but {@code suspend} is a
         * TTL on turns that are never suspended. Rejecting those combinations would turn every temporary
         * mode change into an edit of two properties.
         */
        public static class Approval {

            /** Default decision for an unapproved skill invocation. */
            private ApprovalMode mode = ApprovalMode.DENY;

            /**
             * Skill names auto-approved under {@link ApprovalMode#ALLOW_LIST}, matched literally.
             *
             * <p>
             * There is no wildcard: an entry of {@code *} allows a skill actually named {@code *}. An empty
             * list under that mode denies everything, which is deny-all reached by a longer route — usually
             * the sign of a list bound from a key that does not exist.
             */
            private List<String> allow = new ArrayList<>();

            /**
             * How long a turn suspended under {@link ApprovalMode#SUSPEND} waits before it is dropped.
             *
             * <p>
             * Unset leaves the framework default of thirty minutes, which was chosen for a terminal — the
             * person who was asked is the person sitting there. A server's approvals come from somewhere else,
             * so the figure that matters is how long that somewhere takes to answer: too short and an approval
             * on its way finds nothing waiting; too long and unanswered turns accumulate in the pending-turn
             * registry with nothing to release them.
             */
            private Duration pendingTurnTtl;

            public ApprovalMode getMode() {
                return mode;
            }

            public void setMode(ApprovalMode mode) {
                this.mode = mode;
            }

            public List<String> getAllow() {
                return allow;
            }

            public void setAllow(List<String> allow) {
                this.allow = (allow == null) ? new ArrayList<>() : allow;
            }

            public Duration getPendingTurnTtl() {
                return pendingTurnTtl;
            }

            public void setPendingTurnTtl(Duration pendingTurnTtl) {
                this.pendingTurnTtl = pendingTurnTtl;
            }
        }
    }

    /** Whether and how the agent's scheduled tasks run. */
    public static class Scheduling {

        /** Engine that runs scheduled tasks. Off by default — a stack with no cron task should pay nothing. */
        private SchedulingBackend backend = SchedulingBackend.NONE;

        /**
         * Whether the engine starts with the context. Null means the default, {@code true}.
         *
         * <p>
         * Nullable rather than a primitive so that setting it while no engine exists can be refused instead of
         * silently doing nothing — see {@code validateScheduling()}. The same is true of every field below.
         */
        private Boolean autoStartup;

        private final Quartz quartz = new Quartz();

        public SchedulingBackend getBackend() {
            return backend;
        }

        public void setBackend(SchedulingBackend backend) {
            this.backend = backend;
        }

        public Boolean getAutoStartup() {
            return autoStartup;
        }

        public void setAutoStartup(Boolean autoStartup) {
            this.autoStartup = autoStartup;
        }

        /**
         * Returns whether the engine starts with the context.
         *
         * @return {@code true} unless explicitly turned off
         */
        public boolean startsAutomatically() {
            return autoStartup == null || autoStartup;
        }

        public Quartz getQuartz() {
            return quartz;
        }
    }

    /**
     * Settings of the Quartz backend.
     *
     * <p>
     * All but the first apply to a scheduler AIMON builds. With {@link #usesApplicationScheduler()} left on, the
     * scheduler belongs to the application, which configures and shuts it down through {@code spring.quartz.*} —
     * setting any of them here is refused rather than ignored.
     */
    public static class Quartz {

        /**
         * Whether to borrow the application's {@code Scheduler} bean. Null means the default, {@code true}.
         *
         * <p>
         * Borrowing is the default because the alternative is two Quartz schedulers in one process, each with its
         * own thread pool, and because an application that has set up a JDBC job store has done that work once
         * already. AIMON neither starts nor stops a borrowed scheduler.
         */
        private Boolean useApplicationScheduler;

        /**
         * Name the scheduler registers under. Null derives a per-instance one.
         *
         * <p>
         * The nodes of a Quartz cluster are the schedulers sharing a name, so a clustered deployment must set this
         * to the same value on every node — and a single-node one must not set it at all, since a fixed name makes
         * two contexts in one JVM resolve to one scheduler.
         */
        private String instanceName;

        /** Worker threads. Null uses the adapter's default, one per available processor. */
        private Integer threadCount;

        /** Whether the scheduler's threads are daemons. Null uses the adapter's default, {@code true}. */
        private Boolean daemonThreads;

        /**
         * Whether shutdown waits for running jobs. Null means {@code false} here.
         *
         * <p>
         * This inverts the adapter's own default, and deliberately. The wait runs at the head of the shutdown
         * sequence, before anything that drains inbound requests, so inside a server one long job holds the whole
         * process open. A standalone process, where the scheduler is the reason it is running, is the case the
         * adapter defaults for.
         */
        private Boolean waitForJobsOnShutdown;

        public Boolean getUseApplicationScheduler() {
            return useApplicationScheduler;
        }

        public void setUseApplicationScheduler(Boolean useApplicationScheduler) {
            this.useApplicationScheduler = useApplicationScheduler;
        }

        /**
         * Returns whether the application's scheduler is borrowed.
         *
         * @return {@code true} unless explicitly turned off
         */
        public boolean usesApplicationScheduler() {
            return useApplicationScheduler == null || useApplicationScheduler;
        }

        public String getInstanceName() {
            return instanceName;
        }

        public void setInstanceName(String instanceName) {
            this.instanceName = instanceName;
        }

        public Integer getThreadCount() {
            return threadCount;
        }

        public void setThreadCount(Integer threadCount) {
            this.threadCount = threadCount;
        }

        public Boolean getDaemonThreads() {
            return daemonThreads;
        }

        public void setDaemonThreads(Boolean daemonThreads) {
            this.daemonThreads = daemonThreads;
        }

        public Boolean getWaitForJobsOnShutdown() {
            return waitForJobsOnShutdown;
        }

        public void setWaitForJobsOnShutdown(Boolean waitForJobsOnShutdown) {
            this.waitForJobsOnShutdown = waitForJobsOnShutdown;
        }

        /**
         * Returns whether shutdown waits for running jobs.
         *
         * @return {@code false} unless explicitly turned on
         */
        public boolean waitsForJobsOnShutdown() {
            return waitForJobsOnShutdown != null && waitForJobsOnShutdown;
        }
    }

    /** Span recording. */
    public static class Tracing {

        /** Whether spans are recorded at all. */
        private boolean enabled;

        /**
         * How much of a span's content is recorded. Separate from {@link #enabled} because turning tracing on
         * and deciding what goes into it are different decisions with different reviewers — the second one is
         * where message text and tool output leave the process.
         */
        private PayloadCapture payloadCapture = PayloadCapture.NONE;

        /**
         * Characters kept per captured payload. Boxed and null by default so that "left alone" stays
         * distinguishable from "set to the value that happens to be the default", which is what lets a cap set
         * under {@code payload-capture=none} be refused rather than silently ignored. Unset means
         * {@code TracePayloadPolicy.DEFAULT_MAX_CHARS}.
         */
        private Integer maxChars;

        /**
         * Spans the in-memory store keeps before evicting the oldest. Boxed for the same reason as
         * {@link #maxChars}; unset means {@code InMemoryTraceSpanStore.DEFAULT_MAX_SPANS}.
         */
        private Integer maxSpans;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public PayloadCapture getPayloadCapture() {
            return payloadCapture;
        }

        public void setPayloadCapture(PayloadCapture payloadCapture) {
            this.payloadCapture = payloadCapture;
        }

        public Integer getMaxChars() {
            return maxChars;
        }

        public void setMaxChars(Integer maxChars) {
            this.maxChars = maxChars;
        }

        public Integer getMaxSpans() {
            return maxSpans;
        }

        public void setMaxSpans(Integer maxSpans) {
            this.maxSpans = maxSpans;
        }

        /**
         * Returns the payload policy this configuration selects.
         *
         * @return the policy, never null
         */
        public TracePayloadPolicy toPayloadPolicy() {
            if (payloadCapture == PayloadCapture.NONE) {
                return TracePayloadPolicy.summaryOnly();
            }
            return maxChars == null ? TracePayloadPolicy.full() : TracePayloadPolicy.full(maxChars);
        }

        /**
         * Returns the span-store bound this configuration selects.
         *
         * @return the ceiling, defaulted when unset
         */
        public int maxSpansOrDefault() {
            return maxSpans == null ? InMemoryTraceSpanStore.DEFAULT_MAX_SPANS : maxSpans;
        }
    }

    /**
     * Knowledge search.
     *
     * <p>
     * A selector rather than a boolean, for the reason every other backend here is: {@code enabled=true} would
     * have to mean "build one" and "take the application's" at once, and the two have opposite failure modes. The
     * value names which, and a bean that contradicts it is refused by name rather than quietly ignored.
     */
    public static class Knowledge {

        /** Which store backs search. Defaults to none — a store nobody asked for indexes nothing. */
        private KnowledgeBackend backend = KnowledgeBackend.NONE;

        /** Boxed so a value set under a backend that cannot use it is refusable. */
        private Integer chunkSize;

        /** Boxed for the same reason as {@link #chunkSize}. */
        private Integer chunkOverlap;

        public KnowledgeBackend getBackend() {
            return backend;
        }

        public void setBackend(KnowledgeBackend backend) {
            this.backend = backend;
        }

        public Integer getChunkSize() {
            return chunkSize;
        }

        public void setChunkSize(Integer chunkSize) {
            this.chunkSize = chunkSize;
        }

        public Integer getChunkOverlap() {
            return chunkOverlap;
        }

        public void setChunkOverlap(Integer chunkOverlap) {
            this.chunkOverlap = chunkOverlap;
        }

        /**
         * Returns the chunk size the built-in store is built with.
         *
         * @return the configured size, or the chunker's own default
         */
        public int chunkSizeOrDefault() {
            return chunkSize == null ? SimpleDocumentChunker.DEFAULT_CHUNK_SIZE : chunkSize;
        }

        /**
         * Returns the chunk overlap the built-in store is built with.
         *
         * @return the configured overlap, or the chunker's own default
         */
        public int chunkOverlapOrDefault() {
            return chunkOverlap == null ? SimpleDocumentChunker.DEFAULT_OVERLAP : chunkOverlap;
        }
    }

    /**
     * What the agents remember between sessions, and whose memory it is.
     *
     * <p>
     * Everything except {@link #backend} is boxed or nullable, and that carries more weight here than in the
     * other groups. Memory has no output an operator can check at startup — a mis-wired one produces an empty
     * memory part, which is exactly what a correctly wired one produces for a peer nobody has observed yet. So
     * the only place a mistake can still be caught is while the properties are being read, and a setting that
     * cannot be told apart from its own default cannot be caught there at all.
     */
    public static class Memory {

        /** Which stores are wired. Defaults to none — memory that is on and empty reads as memory that is broken. */
        private MemoryBackend backend = MemoryBackend.NONE;

        /** Required once a backend is named; see {@code validateMemory()} for why there is no default. */
        private String workspaceId;

        /** Boxed so that leaving it alone is distinguishable from choosing {@code fixed}. */
        private MemoryPeerMode peerMode;

        /** Required under {@code peer-mode=fixed}, refused under {@code caller}. */
        private String peerId;

        /** Boxed for the same reason as {@link #peerMode}. */
        private MemoryInjectionMode injectionMode;

        /** Boxed; {@code 0} is a legal value meaning no cap, so it cannot double as "unset". */
        private Integer maxTokens;

        /** Boxed; the resolved default is {@link MemoryRedaction#DEFAULT}, which is deliberate — see that enum. */
        private MemoryRedaction redaction;

        public MemoryBackend getBackend() {
            return backend;
        }

        public void setBackend(MemoryBackend backend) {
            this.backend = backend;
        }

        public String getWorkspaceId() {
            return workspaceId;
        }

        public void setWorkspaceId(String workspaceId) {
            this.workspaceId = workspaceId;
        }

        public MemoryPeerMode getPeerMode() {
            return peerMode;
        }

        public void setPeerMode(MemoryPeerMode peerMode) {
            this.peerMode = peerMode;
        }

        public String getPeerId() {
            return peerId;
        }

        public void setPeerId(String peerId) {
            this.peerId = peerId;
        }

        public MemoryInjectionMode getInjectionMode() {
            return injectionMode;
        }

        public void setInjectionMode(MemoryInjectionMode injectionMode) {
            this.injectionMode = injectionMode;
        }

        public Integer getMaxTokens() {
            return maxTokens;
        }

        public void setMaxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
        }

        public MemoryRedaction getRedaction() {
            return redaction;
        }

        public void setRedaction(MemoryRedaction redaction) {
            this.redaction = redaction;
        }

        /**
         * Returns whose memory is read.
         *
         * @return the configured mode, or {@link MemoryPeerMode#FIXED} — the mode that wires the whole feature
         */
        public MemoryPeerMode peerModeOrDefault() {
            return peerMode == null ? MemoryPeerMode.FIXED : peerMode;
        }

        /**
         * Returns the redaction applied to observations.
         *
         * @return the configured policy selector, or {@link MemoryRedaction#DEFAULT}
         */
        public MemoryRedaction redactionOrDefault() {
            return redaction == null ? MemoryRedaction.DEFAULT : redaction;
        }

        /**
         * Returns the cap on the injected memory part.
         *
         * @return the configured cap, or {@code 0} for no cap
         */
        public int maxTokensOrDefault() {
            return maxTokens == null ? 0 : maxTokens;
        }
    }
}
