package at.aimon.cli.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.PropertyBindingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import at.aimon.cli.exception.ConfigurationException;
import at.aimon.core.filesystem.VirtualFileSystems;

public class CliConfigLoader {

    /** The developer's own embedded override, ignored by git. Replaces the shipped file whole when present. */
    private static final String LOCAL_DEFAULT_CONFIG = "default-config-local.yaml";

    /** The embedded configuration the project ships. */
    private static final String SHIPPED_DEFAULT_CONFIG = "default-config.yaml";

    private static final Pattern JAVA_TYPE_ASIDE = Pattern.compile("\\s*\\((?:class|enum class) [^)]*\\)");

    private final ObjectMapper yamlMapper;
    private final Function<String, String> envVarResolver;

    /** CliConfigLoader를 생성한다. */
    public CliConfigLoader() {
        this(System::getenv);
    }

    /**
     * 테스트를 위한 환경 변수 리졸버를 지정하는 CliConfigLoader를 생성한다.
     *
     * @param envVarResolver
     *            환경 변수 이름을 값으로 변환하는 함수 (값이 없으면 null 반환)
     */
    CliConfigLoader(Function<String, String> envVarResolver) {
        // ACCEPT_CASE_INSENSITIVE_ENUMS so that `lowestReasoningEffort: low` works as well as `LOW`, matching what the
        // starter's relaxed binding already accepts. It widens six keys across three enums. Four are ReasoningEffort:
        // llm.reasoningEffort, and the three capability spellings of a model's ladder (lowestReasoningEffort, and
        // each element of acceptedReasoningEfforts). The fifth is ThinkingDialect, on
        // llm.modelCapabilities.<model>.thinkingDialect -- added by #69. The sixth is SessionLogFormat, on
        // cli.sessionLogWriteFormat, so `v2` binds as the starter's aimon.session.log-write-format=v2 does. Three
        // other fields look like they would reach this feature and none does. Two
        // are not enums at all: MemoryDreamerConfig.ScorerConfig.type is a
        // String routed through ScorerType.fromString (which already folds case itself), and
        // McpServerEntry.transportType is a String parsed by hand; a MapperFeature reaches neither. The third,
        // AnthropicProviderConfig.thinkingMode, does bind an enum and still does not reach this feature: it carries
        // @JsonDeserialize, which replaces the EnumDeserializer this MapperFeature is consumed by, so that field folds
        // case itself with equalsIgnoreCase. Measured -- with this feature disabled, `thinkingMode: auto` still binds.
        // It needs its own deserializer for a different reason: `off` is a YAML 1.1 boolean and never arrives as a
        // string at all.
        this.yamlMapper = JsonMapper.builder(new YAMLFactory()).enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
                .build();
        this.envVarResolver = envVarResolver;
    }

    /** 지정된 경로에서 CLI 설정을 로드한다. */
    public CliConfig load(String path) {
        if (path == null || path.trim().isEmpty()) {
            return loadDefault();
        }

        String expandedPath = expandPath(path);
        File file = new File(expandedPath);

        if (!file.exists()) {
            throw new ConfigurationException("Configuration file not found: " + expandedPath);
        }

        if (!file.canRead()) {
            throw new ConfigurationException("Configuration file is not readable: " + expandedPath);
        }

        try (JsonParser parser = new PlaceholderExpandingParser(yamlMapper.createParser(file), envVarResolver)) {
            CliConfig config = yamlMapper.readValue(parser, CliConfig.class);
            validateConfig(config);
            return config;
        } catch (JsonParseException e) {
            throw new ConfigurationException("Invalid YAML syntax in: " + expandedPath, e);
        } catch (JsonMappingException e) {
            // A placeholder failure thrown while a property was being read arrives wrapped in this; unwrapping it is
            // what keeps "Environment variable not set: X" instead of the generic structure message.
            throw PlaceholderExpandingParser.placeholderFailureIn(e).orElseGet(() -> new ConfigurationException(
                    "Invalid configuration structure in: " + expandedPath + describeMappingFailure(e), e));
        } catch (IOException e) {
            throw new ConfigurationException("Failed to read configuration from: " + expandedPath, e);
        }
    }

    /**
     * Loads the embedded configuration: {@code default-config-local.yaml} when it is on the classpath, otherwise the
     * shipped {@code default-config.yaml}.
     *
     * <p>
     * The local file replaces the shipped one whole; the two are not merged. It is a developer's own override, ignored
     * by git, so nothing that asks what the project ships should read it &mdash; see {@link #loadShippedDefault()}.
     *
     * @return the loaded configuration
     * @throws ConfigurationException
     *             if neither file is found, or the found one cannot be read or bound
     */
    public CliConfig loadDefault() {
        if (getClass().getClassLoader().getResource(LOCAL_DEFAULT_CONFIG) != null) {
            return loadResource(LOCAL_DEFAULT_CONFIG);
        }
        return loadShippedDefault();
    }

    /**
     * Loads the shipped {@code default-config.yaml} and nothing else, whatever local override is on the classpath.
     *
     * <p>
     * For assertions about what the project ships. Through {@link #loadDefault()} they would read a developer's
     * {@code default-config-local.yaml} instead, and pass or fail with that file rather than with the shipped one.
     *
     * @return the shipped configuration
     * @throws ConfigurationException
     *             if the file is missing, or cannot be read or bound
     */
    CliConfig loadShippedDefault() {
        return loadResource(SHIPPED_DEFAULT_CONFIG);
    }

    private CliConfig loadResource(String resource) {
        final InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        if (input == null) {
            throw new ConfigurationException("Default configuration file not found: " + resource);
        }

        try (InputStream configInput = input;
                JsonParser parser = new PlaceholderExpandingParser(yamlMapper.createParser(configInput),
                        envVarResolver)) {
            CliConfig config = yamlMapper.readValue(parser, CliConfig.class);
            validateConfig(config);
            return config;
        } catch (IOException e) {
            // The only catch here is IOException, and a JsonMappingException is one -- so without the same unwrap
            // load(String) does, a placeholder failure would be reported as "Failed to load configuration from" and
            // lose the variable name.
            throw PlaceholderExpandingParser.placeholderFailureIn(e)
                    .orElseGet(() -> new ConfigurationException("Failed to load configuration from: " + resource, e));
        }
    }

    /**
     * Names the key Jackson rejected and its own short reason, so the operator does not need {@code --verbose} to
     * learn which line of the file is wrong. Empty when Jackson reports no path.
     */
    static String describeMappingFailure(JsonMappingException e) {
        final StringBuilder key = new StringBuilder();
        for (JsonMappingException.Reference reference : e.getPath()) {
            if (reference.getFieldName() != null) {
                if (key.length() > 0) {
                    key.append('.');
                }
                key.append(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                key.append('[').append(reference.getIndex()).append(']');
            }
        }
        if (key.length() == 0) {
            return "";
        }
        // Jackson's own reason is kept only where it cannot carry a value: a property-name error, whose text names
        // the field the operator wrote. Every other reason may quote the value ("from String \"…\"", "Numeric value
        // (…) out of range"), and this sentence reaches stderr without --verbose -- the value may be a secret
        // expanded from ${ENV} into the wrong key. Those name only the expected shape. The full text stays on the
        // cause for --verbose.
        final String reason;
        if (e instanceof PropertyBindingException) {
            // First line only: the rest lists every known property, which the key makes unnecessary. The
            // "(class ...)" aside names a Java type the operator never wrote.
            final String original = e.getOriginalMessage() == null ? "" : e.getOriginalMessage();
            reason = JAVA_TYPE_ASIDE.matcher(original.lines().findFirst().orElse("")).replaceAll("").trim();
        } else if (e instanceof MismatchedInputException mismatched) {
            reason = describeExpected(mismatched.getTargetType());
        } else {
            reason = "invalid value";
        }
        return reason.isEmpty() ? " (at " + key + ")" : " (at " + key + ": " + reason + ")";
    }

    private static String describeExpected(Class<?> targetType) {
        if (targetType == null) {
            return "invalid value";
        }
        if (targetType.isEnum()) {
            final StringJoiner accepted = new StringJoiner(", ", "invalid value; expected one of: ", "");
            for (Object constant : targetType.getEnumConstants()) {
                accepted.add(((Enum<?>) constant).name().toLowerCase(Locale.ROOT));
            }
            return accepted.toString();
        }
        return "invalid value; expected " + targetType.getSimpleName();
    }

    private String expandPath(String path) {
        if (path.startsWith("~")) {
            return System.getProperty("user.home") + path.substring(1);
        }

        File file = new File(path);
        if (!file.isAbsolute()) {
            return new File(System.getProperty("user.dir"), path).getAbsolutePath();
        }

        return path;
    }

    /**
     * Turns {@code agent.allowedSkillLinkRoots} into paths, refusing an entry the link rule cannot use — and saying
     * which one, by key and index, here rather than when the agent bundle is loaded.
     *
     * <p>
     * An entry must be an absolute path. A relative one, the empty string included, would name a different directory
     * depending on where the CLI is started; {@code ~} is not expanded, so write {@code ${HOME}/...}. A filesystem
     * root ({@code /}) is refused because every path lies under it. A directory that does not exist is accepted and
     * matches nothing. The message carries no value: this sentence reaches stderr without {@code --verbose}, and the
     * value may have been expanded from the environment.
     *
     * @param agentConfig
     *            the {@code agent} block (must not be null)
     * @return the allowed link roots, normalised, in the order written
     * @throws ConfigurationException
     *             if an entry is empty, not a path, not absolute, or a filesystem root
     */
    public static List<Path> allowedSkillLinkRoots(AgentConfig agentConfig) {
        final List<String> written = agentConfig.getAllowedSkillLinkRoots();
        final List<Path> roots = new ArrayList<>(written.size());
        for (int i = 0; i < written.size(); i++) {
            final String key = "agent.allowedSkillLinkRoots[" + i + "]";
            final String value = written.get(i);
            if (value == null || value.isBlank()) {
                throw new ConfigurationException(key + " is empty. Remove the entry, or write the absolute path of"
                        + " a directory skills may be linked into.");
            }
            final Path root;
            try {
                root = Path.of(value);
            } catch (InvalidPathException e) {
                throw new ConfigurationException(key + " is not a valid path.", e);
            }
            if (!root.isAbsolute()) {
                throw new ConfigurationException(key + " must be an absolute path. A relative path (and `~`, which is"
                        + " not expanded -- write ${HOME}) would name a different directory wherever the CLI is"
                        + " started.");
            }
            try {
                roots.addAll(VirtualFileSystems.checkedLinkRoots(List.of(root)));
            } catch (IllegalArgumentException e) {
                throw new ConfigurationException(key + " must not be a filesystem root: every path lies under it, so"
                        + " it would allow a skill link to resolve anywhere.", e);
            }
        }
        return List.copyOf(roots);
    }

    private void validateConfig(CliConfig config) {
        LlmProviderConfig llmConfig = config.getLlmConfig();
        if (llmConfig == null) {
            throw new ConfigurationException("LLM configuration is required");
        }

        if (llmConfig.getProvider() == null || llmConfig.getProvider().trim().isEmpty()) {
            throw new ConfigurationException("LLM provider is required");
        }

        if (llmConfig.getApiKey() == null || llmConfig.getApiKey().trim().isEmpty()) {
            throw new ConfigurationException("LLM API key is required");
        }

        if (config.getAgentConfig() == null) {
            config.setAgentConfig(new AgentConfig());
        }
        allowedSkillLinkRoots(config.getAgentConfig());

        if (config.getCliSettings() == null) {
            config.setCliSettings(new CliSettings());
        }
    }
}
