package at.aimon.core.skill.fork;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.AgentRuntimeId;
import at.aimon.core.agent.budget.CompletionReason;
import at.aimon.core.agent.tool.ProgrammaticToolSettings;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolRegistry;
import at.aimon.core.agent.tool.permission.AllowedTool;
import at.aimon.core.agent.tool.permission.AllowedTools;
import at.aimon.core.base.Principal;
import at.aimon.core.hook.HookRegistry;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.skill.Skill;
import at.aimon.core.subagent.Subagent;
import at.aimon.core.subagent.SubagentExecutionManager;
import at.aimon.core.subagent.SubagentLaunchContext;
import at.aimon.core.subagent.SubagentRegistry;
import at.aimon.core.subagent.SubagentToolScope;
import at.aimon.core.subagent.execution.ForkGoalRenderer;
import at.aimon.core.subagent.execution.SubagentExecutionResult;
import at.aimon.core.tools.CallerAllowedTools;
import at.aimon.core.tools.CallerProgrammatic;
import at.aimon.core.tools.ExecutionEnvironmentAccess;
import at.aimon.core.tools.ForkAccess;
import at.aimon.core.tools.HookRegistryAccess;
import at.aimon.core.tools.InvokingSessionAccess;
import at.aimon.core.tools.ToolContextKeys;

/**
 * Production {@link SkillForkExecutor} implementation that delegates fork-mode skill execution to a named subagent via
 * {@link SubagentExecutionManager}.
 *
 * <p>
 * Wires the same subagent execution machinery that {@code TaskTool} uses, so a fork-mode skill behaves identically to
 * an explicit {@code Task(subagent_name=..., prompt=<rendered skill body>)} call.
 *
 * <p>
 * Fails fast at fork time when the named subagent is missing from the registry — the SkillTool surfaces this as a
 * tool-level error so the parent LLM can recover gracefully.
 */
public final class SubagentBackedSkillForkExecutor implements SkillForkExecutor {

    private static final Logger log = LoggerFactory.getLogger(SubagentBackedSkillForkExecutor.class);

    private final LlmModel defaultModel;
    private final SubagentRegistry subagentRegistry;
    private final ToolRegistry toolRegistry;
    private final HookRegistry hookRegistry;
    private final SubagentExecutionManager subagentExecutionManager;

    /**
     * Creates a new SubagentBackedSkillForkExecutor.
     *
     * @param defaultModel
     *            The default LLM model used for subagent execution when no per-subagent override is set (must not be
     *            null)
     * @param subagentRegistry
     *            Registry consulted to validate that the target subagent exists before forking (must not be null)
     * @param toolRegistry
     *            Tool registry exposed to the forked subagent (must not be null)
     * @param hookRegistry
     *            Hook registry exposed to the forked subagent (must not be null)
     * @param subagentExecutionManager
     *            Manager that performs the actual subagent execution (must not be null)
     */
    public SubagentBackedSkillForkExecutor(LlmModel defaultModel, SubagentRegistry subagentRegistry,
            ToolRegistry toolRegistry, HookRegistry hookRegistry, SubagentExecutionManager subagentExecutionManager) {
        this.defaultModel = Objects.requireNonNull(defaultModel, "Default model cannot be null");
        this.subagentRegistry = Objects.requireNonNull(subagentRegistry, "Subagent registry cannot be null");
        this.toolRegistry = Objects.requireNonNull(toolRegistry, "Tool registry cannot be null");
        this.hookRegistry = Objects.requireNonNull(hookRegistry, "Hook registry cannot be null");
        this.subagentExecutionManager = Objects.requireNonNull(subagentExecutionManager,
                "Subagent execution manager cannot be null");
    }

    @Override
    public SkillForkOutcome fork(Skill skill, String goal, ToolContext toolContext) {
        Objects.requireNonNull(skill, "Skill cannot be null");
        Objects.requireNonNull(goal, "Goal cannot be null");
        Objects.requireNonNull(toolContext, "Tool context cannot be null");
        return forkWith(skill, goal, null, toolContext);
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * The renderer is handed to the fork through {@link SubagentLaunchContext#getForkGoalRenderer()}.
     */
    @Override
    public SkillForkOutcome fork(Skill skill, String goal, ForkGoalRenderer forkGoal, ToolContext toolContext) {
        Objects.requireNonNull(skill, "Skill cannot be null");
        Objects.requireNonNull(goal, "Goal cannot be null");
        Objects.requireNonNull(forkGoal, "Fork goal renderer cannot be null");
        Objects.requireNonNull(toolContext, "Tool context cannot be null");
        return forkWith(skill, goal, forkGoal, toolContext);
    }

    private SkillForkOutcome forkWith(Skill skill, String goal, ForkGoalRenderer forkGoal, ToolContext toolContext) {

        final String agentName = skill.getMetadata().getForkAgentName();
        if (agentName == null || agentName.isBlank()) {
            return SkillForkOutcome.failure(String
                    .format("Skill '%s' is declared as fork mode but has no execution.agent set", skill.getName()));
        }

        // Fail fast when the target subagent does not exist; otherwise the executor would surface a less specific
        // SubagentNotFoundException nested inside a generic execution failure.
        final Subagent target = subagentRegistry.getSubagent(agentName).orElse(null);
        if (target == null) {
            return SkillForkOutcome
                    .failure(String.format("Skill '%s' references unknown subagent '%s'", skill.getName(), agentName));
        }

        // Carry the skill's own allow-list into the fork. Without this the fork runs under the target subagent's list
        // alone, so `allowed-tools` is enforced on a skill's inline path (LlmSkillExecutor) and not at all here — the
        // looser of the two paths being the one the skill author did not pick. The two lists apply together: the
        // result never permits what either refuses.
        final List<AllowedTool> skillAllowed = skill.getMetadata().getAllowedTools();
        final Optional<List<AllowedTool>> effective = AllowedTools.intersect(skillAllowed,
                target.getMetadata().getAllowedTools());
        if (effective.isEmpty()) {
            // Empty means "nothing in common", which an allow-list cannot express — an empty list reads as
            // unrestricted. Refusing is the only safe reading, and it names both sides so the mismatch is fixable.
            return SkillForkOutcome.failure(String.format(
                    "Skill '%s' cannot fork to subagent '%s': their allowed-tools have nothing in common "
                            + "(skill allows %s, subagent allows %s)",
                    skill.getName(), agentName, skillAllowed, target.getMetadata().getAllowedTools()));
        }
        final Subagent allowListBound = SubagentToolScope.withAllowedTools(target, effective.get());
        // Programmatic tool calling follows the subagent: in fork mode the skill *is* the fork, so a skill without
        // programmatic keys defers to its target's opt-in, and one that declares them narrows it. The caller's
        // settings are the ceiling either way, applied by the execution manager as for any fork. (An inline skill is
        // different: without keys it is a ceiling of "nothing" for the forks it spawns — tool-call-dispatcher design
        // §5.2.)
        final ProgrammaticToolSettings skillProgrammatic = skill.getMetadata().getProgrammatic();
        final Subagent effectiveTarget = skillProgrammatic.isEnabled()
                ? SubagentToolScope.withProgrammatic(allowListBound,
                        allowListBound.getMetadata().getProgrammatic().narrowedBy(skillProgrammatic))
                : allowListBound;

        final AgentRuntimeId agentRuntimeId = toolContext.get(ToolContextKeys.AGENT_RUNTIME_ID).orElse(null);
        if (agentRuntimeId == null) {
            return SkillForkOutcome.failure(String
                    .format("Cannot fork skill '%s': agent runtime ID not available in tool context", skill.getName()));
        }

        final Map<String, Object> executionAttributes = toolContext.get(ToolContextKeys.EXECUTION_ATTRIBUTES_KEY)
                .orElse(Map.of());

        final LlmCallMetadata parentMetadata = toolContext.get(ToolContextKeys.LLM_CALL_METADATA_KEY).orElseGet(() -> {
            log.debug("LLM_CALL_METADATA_KEY absent in ToolContext; subagent usage will lack parent "
                    + "traceId/principal.");
            return LlmCallMetadata.empty();
        });

        // Forward the caller's principal the same way TaskTool and WorkflowTool do. The fork resolves its execution
        // environment with this principal (DefaultSubagentExecutor), so dropping it here left the fork's file and shell
        // tools refused as "not permitted" even though the same skill ran inline without trouble.
        final Principal principal = toolContext.get(ToolContextKeys.PRINCIPAL).orElse(null);

        final SubagentLaunchContext launchContext = SubagentLaunchContext.builder().agentRuntimeId(agentRuntimeId)
                .subagentRegistry(subagentRegistry).toolRegistry(toolRegistry)
                // The caller's registry, which for a skill with hooks is the view SkillTool layered them onto.
                .hookRegistry(HookRegistryAccess.of(toolContext).orElse(hookRegistry)).defaultModel(defaultModel)
                .executionAttributes(executionAttributes).parentLlmCallMetadata(parentMetadata).principal(principal)
                .callerAllowedTools(CallerAllowedTools.of(toolContext))
                .callerProgrammatic(CallerProgrammatic.of(toolContext))
                .invokingSessionId(InvokingSessionAccess.idToPropagate(toolContext).orElse(null))
                // The fork resolves its own environment from the spawning runtime's provider, with this execution's
                // environment as its parent (execution-environment design §8).
                .executionEnvironment(ExecutionEnvironmentAccess.of(toolContext).orElse(null))
                .executionEnvironmentProvider(ExecutionEnvironmentAccess.providerOf(toolContext).orElse(null))
                // The spawning execution's quota guard: the fork is charged to its keys, never resolves its own.
                .quotaGuard(toolContext.get(ToolContextKeys.QUOTA_GUARD).orElse(null))
                // The body rendered again where the fork runs, when that is not here (EE-81).
                .forkGoalRenderer(forkGoal)
                // One deeper than the calling run.
                .forkDepth(ForkAccess.childDepthOf(toolContext)).build();

        final String taskId = UUID.randomUUID().toString();
        final String description = "skill:" + skill.getName();

        try {
            final SubagentExecutionResult result = subagentExecutionManager.executeInline(launchContext, taskId,
                    effectiveTarget, goal, description);
            if (result.isSuccess()) {
                // A fork cut at max_tokens is a success whose answer is partial; say so by type, not only by the
                // marker its text ends in, so a slash invocation can end its turn TRUNCATED (L-26).
                return result.getCompletionReason() == CompletionReason.TRUNCATED
                        ? SkillForkOutcome.truncated(result.getFinalAnswer())
                        : SkillForkOutcome.success(result.getFinalAnswer());
            }
            return SkillForkOutcome.failure(result.getErrorMessage());
        } catch (RuntimeException e) {
            log.error("Fork execution of skill '{}' via subagent '{}' failed: {}", skill.getName(), agentName,
                    e.getMessage(), e);
            return SkillForkOutcome.failure("Fork execution failed: " + e.getMessage());
        }
    }
}
