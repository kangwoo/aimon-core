package at.aimon.core.agent.definition.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.ContextEngineKind;
import at.aimon.core.agent.ContextPolicy;
import at.aimon.core.agent.definition.AgentDefinition;
import at.aimon.core.agent.definition.exception.AgentDefinitionParseException;
import at.aimon.core.agent.tool.permission.AllowedTool;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.llm.ReasoningEffort;
import at.aimon.core.llm.ReasoningSummary;

@DisplayName("MarkdownAgentDefinitionParser Tests")
class MarkdownAgentDefinitionParserTest {

    private final MarkdownAgentDefinitionParser parser = new MarkdownAgentDefinitionParser();

    private static InputStream stream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("tags parsing")
    class TagsParsing {

        @Test
        @DisplayName("Should parse YAML list form and preserve insertion order")
        void shouldParseListForm() {
            final String content = """
                    ---
                    name: test
                    tags:
                      - coding
                      - java
                      - backend
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getTags()).containsExactly("coding", "java", "backend");
        }

        @Test
        @DisplayName("Should parse YAML inline list form")
        void shouldParseInlineListForm() {
            final String content = """
                    ---
                    name: test
                    tags: [a, b, c]
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getTags()).containsExactly("a", "b", "c");
        }

        @Test
        @DisplayName("Should return empty set when tags key is missing")
        void shouldReturnEmptyWhenMissing() {
            final String content = """
                    ---
                    name: test
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getTags()).isEmpty();
        }

        @Test
        @DisplayName("Should return empty set when tags is an empty list")
        void shouldReturnEmptyWhenListEmpty() {
            final String content = """
                    ---
                    name: test
                    tags: []
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getTags()).isEmpty();
        }

        @Test
        @DisplayName("Should trim whitespace and drop blank elements")
        void shouldTrimAndDropBlank() {
            final String content = """
                    ---
                    name: test
                    tags:
                      - "  coding  "
                      - ""
                      - java
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getTags()).containsExactly("coding", "java");
        }

        @Test
        @DisplayName("Should deduplicate while preserving first occurrence")
        void shouldDeduplicate() {
            final String content = """
                    ---
                    name: test
                    tags:
                      - java
                      - coding
                      - java
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getTags()).containsExactly("java", "coding");
        }

        @Test
        @DisplayName("Should throw when tags is a scalar instead of list")
        void shouldThrowOnScalar() {
            final String content = """
                    ---
                    name: test
                    tags: coding
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("tags");
        }
    }

    @Nested
    @DisplayName("model.reasoningEffort")
    class ReasoningEffortParsing {

        @Test
        @DisplayName("Should bind the rung onto the neutral enum")
        void shouldBindTheRung() {
            final AgentDefinition definition = parser.parse(stream(definitionWithEffort("high")));

            assertThat(definition.getModel().getReasoningEffort()).contains(ReasoningEffort.HIGH);
        }

        @Test
        @DisplayName("Should accept any casing, as the yaml surface does for the same enum")
        void shouldFoldCase() {
            for (String written : new String[]{"high", "HIGH", "High", " high "}) {
                assertThat(parser.parse(stream(definitionWithEffort(written))).getModel().getReasoningEffort())
                        .as("written as %s", written).contains(ReasoningEffort.HIGH);
            }
        }

        @Test
        @DisplayName("Should throw naming the key and every accepted spelling when the rung is unknown")
        void shouldThrowOnAnUnknownRung() {
            // Loudly, as all four keys in this block now are (#74). The extra thing this one carries is the list of
            // accepted spellings: a rung nobody recognises would otherwise reach the provider as "no effort
            // configured" and the operator would read that absence as their setting being honoured.
            assertThatThrownBy(() -> parser.parse(stream(definitionWithEffort("mediumish"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("model.reasoningEffort")
                    .hasMessageContaining("mediumish").hasMessageContaining("none").hasMessageContaining("minimal")
                    .hasMessageContaining("low").hasMessageContaining("medium").hasMessageContaining("high");
        }

        @Test
        @DisplayName("A definition without the key produces the model it produced before the key existed")
        void anAbsentKeyChangesNothing() {
            final String content = """
                    ---
                    name: test
                    model:
                      name: gpt-5.1
                    ---
                    body""";

            assertThat(parser.parse(stream(content)).getModel()).isEqualTo(LlmModel.builder().name("gpt-5.1").build());
        }

        private String definitionWithEffort(String written) {
            return """
                    ---
                    name: test
                    model:
                      name: gpt-5.1
                      reasoningEffort: "%s"
                    ---
                    body""".formatted(written);
        }
    }

    @Nested
    @DisplayName("model.reasoningSummary")
    class ReasoningSummaryParsing {

        @Test
        @DisplayName("Should bind each of the four values onto the neutral enum")
        void shouldBindEveryValue() {
            assertThat(parser.parse(stream(definitionWithSummary("\"none\""))).getModel().getReasoningSummary())
                    .contains(ReasoningSummary.NONE);
            assertThat(parser.parse(stream(definitionWithSummary("auto"))).getModel().getReasoningSummary())
                    .contains(ReasoningSummary.AUTO);
            assertThat(parser.parse(stream(definitionWithSummary("concise"))).getModel().getReasoningSummary())
                    .contains(ReasoningSummary.CONCISE);
            assertThat(parser.parse(stream(definitionWithSummary("detailed"))).getModel().getReasoningSummary())
                    .contains(ReasoningSummary.DETAILED);
        }

        @Test
        @DisplayName("An unquoted none is the word, not a YAML null")
        void anUnquotedNoneIsTheWord() {
            assertThat(parser.parse(stream(definitionWithSummary("none"))).getModel().getReasoningSummary())
                    .contains(ReasoningSummary.NONE);
        }

        @Test
        @DisplayName("Should accept any casing, as model.reasoningEffort does")
        void shouldFoldCase() {
            for (String written : new String[]{"detailed", "DETAILED", "Detailed", "\" detailed \""}) {
                assertThat(parser.parse(stream(definitionWithSummary(written))).getModel().getReasoningSummary())
                        .as(written).contains(ReasoningSummary.DETAILED);
            }
        }

        @Test
        @DisplayName("Should throw naming the key and the four accepted values when the word is unknown")
        void shouldThrowOnAnUnknownWord() {
            assertThatThrownBy(() -> parser.parse(stream(definitionWithSummary("brief"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("model.reasoningSummary")
                    .hasMessageContaining("brief")
                    .hasMessageContaining("Accepted values: none, auto, concise, detailed.");
        }

        @Test
        @DisplayName("off, booleans and an empty value are refused rather than read as none")
        void offAndBooleansAreRefused() {
            // YAML reads an unquoted off as the boolean false, so the two arrive here as the same thing. Neither is
            // guessed to mean none: the message names the word that does.
            for (String written : new String[]{"off", "\"off\"", "false", "true", "no", "", "~"}) {
                assertThatThrownBy(() -> parser.parse(stream(definitionWithSummary(written)))).as(written)
                        .isInstanceOf(AgentDefinitionParseException.class)
                        .hasMessageContaining("model.reasoningSummary")
                        .hasMessageContaining("Accepted values: none, auto, concise, detailed.");
            }
        }

        @Test
        @DisplayName("A definition without the key leaves the summary request unset")
        void anAbsentKeyLeavesItUnset() {
            final String content = """
                    ---
                    name: test
                    model:
                      name: gpt-5.1
                    ---
                    body""";

            assertThat(parser.parse(stream(content)).getModel().getReasoningSummary()).isEmpty();
        }

        private String definitionWithSummary(String written) {
            return """
                    ---
                    name: test
                    model:
                      name: gpt-5.1
                      reasoningSummary: %s
                    ---
                    body""".formatted(written);
        }
    }

    @Nested
    @DisplayName("numeric and text frontmatter")
    class NumericFrontmatter {

        private String withModelKey(String written) {
            return """
                    ---
                    name: test
                    model:
                      %s
                    ---
                    body""".formatted(written);
        }

        @Test
        @DisplayName("Should reject a temperature that is not a number rather than substituting 1.0")
        void anUnparseableTemperatureIsAnError() {
            // Issue #74's reproduction. `temperature: hot` bound 1.0 and the agent ran on a sampling parameter its
            // author did not choose, beside a key that had been throwing on the same class of input since #61.
            for (String written : new String[]{"hot", "\"\"", "1,5", "true"}) {
                assertThatThrownBy(() -> parser.parse(stream(withModelKey("temperature: " + written))))
                        .as("temperature written as `%s`", written).isInstanceOf(AgentDefinitionParseException.class)
                        .hasMessageContaining("model.temperature").hasMessageContaining("Expected a number");
            }
        }

        @Test
        @DisplayName("Should reject .nan and .inf for a sampling key as it rejects a number outside the range")
        void nanAndInfinityAreOutOfRange() {
            // snakeyaml hands `.nan` over as a Double, so "Expected a number" does not catch it: the range does.
            // The range is LlmModel's, and its refusal arrives as the cause — for 2.5 as much as for .nan.
            for (String written : new String[]{".nan", ".NaN", ".inf", "-.inf", "2.5"}) {
                assertThatThrownBy(() -> parser.parse(stream(withModelKey("temperature: " + written))))
                        .as("temperature written as `%s`", written).isInstanceOf(AgentDefinitionParseException.class)
                        .hasRootCauseMessage("Temperature must be between 0.0 and 2.0");
                assertThatThrownBy(() -> parser.parse(stream(withModelKey("topP: " + written))))
                        .as("topP written as `%s`", written).isInstanceOf(AgentDefinitionParseException.class)
                        .hasRootCauseMessage("Top P must be between 0.0 and 1.0");
            }
        }

        @Test
        @DisplayName("Should reject a topP that is not a number rather than substituting 1.0")
        void anUnparseableTopPIsAnError() {
            assertThatThrownBy(() -> parser.parse(stream(withModelKey("topP: high"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("model.topP")
                    .hasMessageContaining("high");
        }

        @Test
        @DisplayName("Should reject a maxTokens that is not a number rather than substituting 4096")
        void anUnparseableMaxTokensIsAnError() {
            assertThatThrownBy(() -> parser.parse(stream(withModelKey("maxTokens: many"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("model.maxTokens")
                    .hasMessageContaining("many");
        }

        @Test
        @DisplayName("Should reject a maxIterations that is not a number rather than running unbounded")
        void anUnparseableMaxIterationsIsAnError() {
            // The fourth call site, which the issue's count of three omits: the default here is Integer.MAX_VALUE,
            // so `maxIterations: fifty` did not merely pick a number the author did not choose -- it removed the
            // ceiling from the ReAct loop.
            final String content = """
                    ---
                    name: test
                    maxIterations: fifty
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("maxIterations").hasMessageContaining("fifty");
        }

        @Test
        @DisplayName("Should reject a whole number too large for its target rather than narrowing it")
        void anOutOfRangeWholeNumberIsAnError() {
            final String content = """
                    ---
                    name: test
                    maxIterations: 9999999999
                    ---
                    body""";

            // Silently became 1410065407 through intValue().
            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("maxIterations").hasMessageContaining("9999999999")
                    .hasMessageContaining("32-bit");
        }

        @Test
        @DisplayName("Should reject a real fraction on a whole-number key rather than truncating it")
        void aFractionalWholeNumberIsAnError() {
            // Silently became 4096 through intValue().
            assertThatThrownBy(() -> parser.parse(stream(withModelKey("maxTokens: 4096.5"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("model.maxTokens")
                    .hasMessageContaining("4096.5");
        }

        @Test
        @DisplayName("Should reject a model name written with nothing after it rather than substituting gpt5.1")
        void aPresentButEmptyModelNameIsAnError() {
            assertThatThrownBy(() -> parser.parse(stream(withModelKey("name:"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("model.name")
                    .hasMessageContaining("no value");
        }

        @Test
        @DisplayName("Should reject a version written with nothing after it rather than substituting 1.0.0")
        void aPresentButEmptyVersionIsAnError() {
            final String content = """
                    ---
                    name: test
                    version:
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("version").hasMessageContaining("no value");
        }

        @Test
        @DisplayName("Should keep taking the documented default when a key is simply absent")
        void anAbsentKeyStillTakesItsDefault() {
            final String content = """
                    ---
                    name: test
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getMaxIterations()).isEqualTo(Integer.MAX_VALUE);
            assertThat(definition.getVersion().toString()).isEqualTo("1.0.0");
            assertThat(definition.getModel()).isEqualTo(LlmModel.builder().build());
        }

        @Test
        @DisplayName("Should keep binding the numbers that already bound")
        void wellFormedNumbersAreUnaffected() {
            final String content = """
                    ---
                    name: test
                    maxIterations: 50
                    model:
                      temperature: 0.7
                      topP: 0.9
                      maxTokens: 4096
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getMaxIterations()).isEqualTo(50);
            assertThat(definition.getModel().getTemperature()).contains(0.7);
            assertThat(definition.getModel().getTopP()).contains(0.9);
            assertThat(definition.getModel().getMaxTokens()).contains(4096);
        }

        @Test
        @DisplayName("Should keep accepting the numeric forms snakeyaml already widened")
        void widenedNumericFormsStillBind() {
            // A whole-valued Double on a whole-number key is accepted, which is the answer ToolInputBinder gives on
            // the tool surface for the same question; an int written where a double is wanted still widens; and
            // `1e-3` arrives from snakeyaml as a Double already, which is why no String coercion is needed.
            final String content = """
                    ---
                    name: test
                    model:
                      maxTokens: 4096.0
                      temperature: 1
                      topP: 1e-3
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getModel().getMaxTokens()).contains(4096);
            assertThat(definition.getModel().getTemperature()).contains(1.0);
            assertThat(definition.getModel().getTopP()).contains(0.001);
        }
    }

    @Nested
    @DisplayName("allowed-tools parsing")
    class AllowedToolsParsing {

        @Test
        @DisplayName("Should parse the YAML list form, keeping patterns intact")
        void shouldParseListForm() {
            final String content = """
                    ---
                    name: test
                    allowed-tools:
                      - Read
                      - Bash(git:*)
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getAllowedTools()).hasSize(2);
            assertThat(definition.getAllowedTools().get(0).getToolName()).isEqualTo("Read");
            assertThat(definition.getAllowedTools().get(0).hasPattern()).isFalse();
            assertThat(definition.getAllowedTools().get(1).getToolName()).isEqualTo("Bash");
            assertThat(definition.getAllowedTools().get(1).hasPattern()).isTrue();
        }

        @Test
        @DisplayName("Should parse the comma-separated string form the subagent parser also accepts")
        void shouldParseStringForm() {
            final String content = """
                    ---
                    name: test
                    allowed-tools: Read, Grep , Bash(git:*)
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getAllowedTools()).extracting(AllowedTool::getToolName).containsExactly("Read",
                    "Grep", "Bash");
        }

        @Test
        @DisplayName("Should yield an empty list when the key is absent, which means unrestricted")
        void anAbsentKeyMeansUnrestricted() {
            final String content = """
                    ---
                    name: test
                    ---
                    body""";

            assertThat(parser.parse(stream(content)).getAllowedTools()).isEmpty();
        }

        @Test
        @DisplayName("Should reject the camelCase spelling instead of ignoring it")
        void shouldRejectTheCamelCaseSpelling() {
            // The rest of this file's keys are camelCase, so `allowedTools` is the spelling this surface invites —
            // and an unknown key is otherwise dropped in silence, which would hand back an unrestricted agent while
            // the operator believes they restricted it. Naming the accepted spelling is the whole point of failing.
            final String content = """
                    ---
                    name: test
                    allowedTools: Read
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("allowedTools").hasMessageContaining("allowed-tools");
        }

        @Test
        @DisplayName("Should reject a space-separated list rather than read it as one oddly-named tool")
        void shouldRejectASpaceSeparatedList() {
            // The realistic mistake: a SKILL.md allow-list is space-delimited, so this is what a copied list looks
            // like. Read as one tool named "Read Grep" it would leave the agent matching nothing at all.
            final String content = """
                    ---
                    name: test
                    allowed-tools: Read Grep
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("whitespace").hasMessageContaining("commas");
        }

        @Test
        @DisplayName("Should keep accepting a pattern that legitimately contains a space")
        void shouldAcceptASpaceInsideAPattern() {
            // The reason the check is on the tool name and not the whole spec.
            final String content = """
                    ---
                    name: test
                    allowed-tools: Bash(npm install), Read
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getAllowedTools()).extracting(AllowedTool::getToolName).containsExactly("Bash",
                    "Read");
            assertThat(definition.getAllowedTools().get(0).hasPattern()).isTrue();
        }

        @Test
        @DisplayName("Should reject a value that is neither a list nor a string")
        void shouldRejectAMapping() {
            final String content = """
                    ---
                    name: test
                    allowed-tools:
                      Read: yes
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("allowed-tools");
        }

        @Test
        @DisplayName("Should reject a non-scalar list element rather than make a tool name out of it")
        void shouldRejectANonScalarListElement() {
            // `- Read: yes` is a one-entry map, and AllowedTool.parse would happily name a tool "{Read=yes}".
            final String content = """
                    ---
                    name: test
                    allowed-tools:
                      - Read: yes
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("expected a string");
        }

        @Test
        @DisplayName("Should reject an entry that is not a valid tool specification")
        void shouldRejectAMalformedEntry() {
            final String content = """
                    ---
                    name: test
                    allowed-tools: Bash(git:*
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("allowed-tools");
        }
    }

    @Nested
    @DisplayName("context-engine")
    class ContextEngineParsing {

        private String withContextEngine(String line) {
            return "---\nname: test\n" + line + "\n---\nbody";
        }

        @Test
        @DisplayName("Should bind the engine, ignoring case")
        void shouldBindTheEngine() {
            assertThat(parser.parse(stream(withContextEngine("context-engine: rolling"))).getContextEngine())
                    .contains(ContextEngineKind.ROLLING);
            assertThat(parser.parse(stream(withContextEngine("context-engine: Default"))).getContextEngine())
                    .contains(ContextEngineKind.DEFAULT);
        }

        @Test
        @DisplayName("An absent key leaves the choice to the deployment")
        void anAbsentKeyIsEmpty() {
            assertThat(parser.parse(stream(withContextEngine("maxIterations: 3"))).getContextEngine()).isEmpty();
        }

        @Test
        @DisplayName("Should reject an unknown engine, listing the accepted ones")
        void shouldRejectAnUnknownEngine() {
            assertThatThrownBy(() -> parser.parse(stream(withContextEngine("context-engine: sliding"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("context-engine")
                    .hasMessageContaining("default").hasMessageContaining("rolling");
        }

        @Test
        @DisplayName("Should reject the camelCase spelling rather than ignore it")
        void shouldRejectCamelCase() {
            assertThatThrownBy(() -> parser.parse(stream(withContextEngine("contextEngine: rolling"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("context-engine");
        }
    }

    @Nested
    @DisplayName("resume-on-restart")
    class ResumeOnRestartParsing {

        private String with(String line) {
            return "---\nname: test\n" + line + "\n---\nbody";
        }

        @Test
        @DisplayName("An absent key resumes — the default is true")
        void absentKeyDefaultsToTrue() {
            assertThat(parser.parse(stream(with("maxIterations: 3"))).isResumeOnRestart()).isTrue();
        }

        @Test
        @DisplayName("Should bind an unquoted boolean")
        void shouldBindABoolean() {
            assertThat(parser.parse(stream(with("resume-on-restart: false"))).isResumeOnRestart()).isFalse();
            assertThat(parser.parse(stream(with("resume-on-restart: true"))).isResumeOnRestart()).isTrue();
        }

        @Test
        @DisplayName("Should reject a quoted string, a number and an empty value")
        void shouldRejectNonBooleans() {
            for (String line : new String[]{"resume-on-restart: \"false\"", "resume-on-restart: 0",
                    "resume-on-restart:"}) {
                assertThatThrownBy(() -> parser.parse(stream(with(line)))).as(line)
                        .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("resume-on-restart");
            }
        }

        @Test
        @DisplayName("Should reject the camelCase spelling rather than ignore it")
        void shouldRejectCamelCase() {
            assertThatThrownBy(() -> parser.parse(stream(with("resumeOnRestart: false"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("resume-on-restart");
        }
    }

    @Nested
    @DisplayName("context")
    class ContextPolicyParsing {

        private String withContext(String block) {
            return "---\nname: test\n" + block + "\n---\nbody";
        }

        @Test
        @DisplayName("Should bind max-window-tokens and auto-compact-ratio")
        void shouldBindThePolicy() {
            assertThat(parser
                    .parse(stream(withContext("context:\n  max-window-tokens: 500000\n  auto-compact-ratio: 0.5")))
                    .getContextPolicy())
                    .isEqualTo(ContextPolicy.builder().maxWindowTokens(500_000).autoCompactRatio(0.5).build());
        }

        @Test
        @DisplayName("Should bind either key alone")
        void shouldBindEitherKeyAlone() {
            assertThat(parser.parse(stream(withContext("context:\n  auto-compact-ratio: 0.7"))).getContextPolicy())
                    .isEqualTo(ContextPolicy.builder().autoCompactRatio(0.7).build());
            assertThat(parser.parse(stream(withContext("context:\n  max-window-tokens: 200000"))).getContextPolicy())
                    .isEqualTo(ContextPolicy.builder().maxWindowTokens(200_000).build());
        }

        @Test
        @DisplayName("Should accept a whole-valued number for max-window-tokens, as the other integer keys do")
        void shouldAcceptAnIntegralDouble() {
            assertThat(parser.parse(stream(withContext("context:\n  max-window-tokens: 500000.0"))).getContextPolicy())
                    .isEqualTo(ContextPolicy.builder().maxWindowTokens(500_000).build());
        }

        @Test
        @DisplayName("An absent block is the empty policy")
        void anAbsentBlockIsEmpty() {
            assertThat(parser.parse(stream(withContext("maxIterations: 3"))).getContextPolicy().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("Should reject a block written with nothing after it")
        void shouldRejectAnEmptyBlock() {
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("Invalid context: null")
                    .hasMessageContaining("'max-window-tokens' and 'auto-compact-ratio'");
            assertThatThrownBy(() -> parser.parse(stream(withContext("context: 0.5"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("Expected a map");
        }

        @Test
        @DisplayName("Should reject an unknown key, naming the accepted ones")
        void shouldRejectAnUnknownKey() {
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  max-tokens: 500000"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("context.max-tokens")
                    .hasMessageContaining("'max-window-tokens' and 'auto-compact-ratio'");
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  maxWindowTokens: 500000"))))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("context.maxWindowTokens");
        }

        @Test
        @DisplayName("Should reject a fraction, an overflowing number and a value-less key for max-window-tokens")
        void shouldRejectBadCaps() {
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  max-window-tokens: 500000.5"))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.max-window-tokens: 500000.5");
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  max-window-tokens: 9999999999"))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.max-window-tokens: 9999999999")
                    .hasMessageContaining("32-bit");
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  max-window-tokens:"))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.max-window-tokens: null");
        }

        @Test
        @DisplayName("Should reject a cap below the smallest window the compaction buffers fit in")
        void shouldRejectACapBelowTheMinimum() {
            final int tooSmall = ContextPolicy.MIN_MAX_WINDOW_TOKENS - 1;
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  max-window-tokens: " + tooSmall))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.max-window-tokens: " + tooSmall)
                    .hasMessageContaining(String.valueOf(ContextPolicy.MIN_MAX_WINDOW_TOKENS));
        }

        @Test
        @DisplayName("Should reject a string ratio and a ratio outside [0.1, 1]")
        void shouldRejectBadRatios() {
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  auto-compact-ratio: \"0.5\""))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.auto-compact-ratio: 0.5. Expected a number.");
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  auto-compact-ratio: 2"))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.auto-compact-ratio: 2.0");
            assertThatThrownBy(() -> parser.parse(stream(withContext("context:\n  auto-compact-ratio: 0.05"))))
                    .isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("Invalid context.auto-compact-ratio: 0.05")
                    .hasMessageContaining(String.valueOf(ContextPolicy.MIN_AUTO_COMPACT_RATIO));
        }
    }

    @Nested
    @DisplayName("attributes parsing")
    class AttributesParsing {

        @Test
        @DisplayName("Should flatten nested maps to dotted keys and keep scalars as text, in the order written")
        void shouldFlattenNestedAttributes() {
            final String content = """
                    ---
                    name: test
                    attributes:
                      sandbox:
                        slot: build
                        profile: large
                      team: infra
                      replicas: 2
                      gpu: true
                    ---
                    body""";

            final AgentDefinition definition = parser.parse(stream(content));

            assertThat(definition.getAttributes()).containsExactly(Map.entry("sandbox.slot", "build"),
                    Map.entry("sandbox.profile", "large"), Map.entry("team", "infra"), Map.entry("replicas", "2"),
                    Map.entry("gpu", "true"));
        }

        @Test
        @DisplayName("Should return empty attributes when the key is missing")
        void shouldReturnEmptyWhenMissing() {
            final AgentDefinition definition = parser.parse(stream("---\nname: test\n---\nbody"));

            assertThat(definition.getAttributes()).isEmpty();
        }

        @Test
        @DisplayName("Should reject a list value, naming the attribute")
        void shouldRejectListValue() {
            final String content = """
                    ---
                    name: test
                    attributes:
                      sandbox:
                        slot: [a, b]
                    ---
                    body""";

            assertThatThrownBy(() -> parser.parse(stream(content))).isInstanceOf(AgentDefinitionParseException.class)
                    .hasMessageContaining("sandbox.slot").hasMessageContaining("list");
        }

        @Test
        @DisplayName("Should reject an attributes value that is not a map")
        void shouldRejectNonMap() {
            assertThatThrownBy(() -> parser.parse(stream("---\nname: test\nattributes: build\n---\nbody")))
                    .isInstanceOf(AgentDefinitionParseException.class).hasMessageContaining("attributes");
        }
    }
}
