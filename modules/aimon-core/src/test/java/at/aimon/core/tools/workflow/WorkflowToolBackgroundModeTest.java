package at.aimon.core.tools.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import at.aimon.core.agent.quota.QuotaGuard;
import at.aimon.core.agent.quota.QuotaLimit;
import at.aimon.core.agent.quota.impl.InMemoryUsageLedger;
import at.aimon.core.agent.tool.DefaultToolRegistry;
import at.aimon.core.agent.tool.ProgrammaticToolSettings;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.agent.tool.permission.AllowedTool;
import at.aimon.core.hook.DefaultHookRegistry;
import at.aimon.core.hook.HookEventType;
import at.aimon.core.hook.event.PostToolHook;
import at.aimon.core.hook.event.PreToolHook;
import at.aimon.core.hook.execution.HookResult;
import at.aimon.core.llm.LlmModel;
import at.aimon.core.skill.hook.SkillHookSet;
import at.aimon.core.skill.hook.SkillScopedHookRegistry;
import at.aimon.core.subagent.InMemorySubagentRegistry;
import at.aimon.core.subagent.SubagentExecutionManager;
import at.aimon.core.tools.ToolContextKeys;
import at.aimon.core.workflow.BackgroundSubmission;
import at.aimon.core.workflow.RunHandle;
import at.aimon.core.workflow.RunId;
import at.aimon.core.workflow.RunQuery;
import at.aimon.core.workflow.WorkflowRun;
import at.aimon.core.workflow.WorkflowRunner;
import at.aimon.core.workflow.WorkflowScript;
import at.aimon.core.workflow.exception.BackgroundRunRefusedException;

/**
 * Covers {@link WorkflowTool}'s background-run branch: without a runner it returns an error (never throws); with
 * an injected runner it submits the run and returns the run id immediately, never touching the foreground execution
 * path.
 */
@DisplayName("WorkflowTool — background run mode")
class WorkflowToolBackgroundModeTest {

    private final LlmModel model = LlmModel.builder().name("gpt-4").build();

    @Test
    @DisplayName("background mode with no runner configured returns an error (not a throw)")
    void backgroundModeWithoutRunnerReturnsError() {
        final WorkflowTool tool = new WorkflowTool(model, new InMemorySubagentRegistry(), new DefaultToolRegistry(),
                new DefaultHookRegistry(), mock(SubagentExecutionManager.class), List.of());

        final ToolResult result = tool.execute(ToolInput.of(Map.of("prompt", "x", "mode", "background")),
                ToolContext.empty());

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent()).contains("Background mode is not available");
    }

    @Test
    @DisplayName("background mode submits to the injected runner and returns the run id immediately")
    void backgroundModeSubmitsToRunner() {
        final RecordingRunner runner = new RecordingRunner();
        final WorkflowTool tool = tool(runner);

        final ToolResult result = tool.execute(ToolInput.of(Map.of("prompt", "should we ship?", "mode", "background")),
                ToolContext.empty());

        assertThat(result.isSuccess()).isTrue();
        assertThat(runner.recordedRunId).isNotNull();
        assertThat(runner.recordedRunId.value()).contains("workflow");
        assertThat(result.getContent()).contains(runner.recordedRunId.value()).contains("/runs");
    }

    @Test
    @DisplayName("an unrecognized mode returns an error rather than silently running foreground")
    void invalidModeReturnsError() {
        final ToolResult result = tool(new RecordingRunner())
                .execute(ToolInput.of(Map.of("prompt", "x", "mode", "async")), ToolContext.empty());

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent())
                .contains("Parameter 'mode' must be one of [foreground, background], but was 'async'. "
                        + "The tool was not executed.");
    }

    @Test
    @DisplayName("an explicitly empty mode is rejected rather than read as foreground")
    void emptyModeReturnsError() {
        // The old hand-written check tolerated "" and fell through to foreground. The declared set never allowed it,
        // so the leniency contradicted what the model was told; binding now enforces the declaration.
        final ToolResult result = tool(new RecordingRunner()).execute(ToolInput.of(Map.of("prompt", "x", "mode", "")),
                ToolContext.empty());

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent()).contains("Parameter 'mode' must be one of [foreground, background]");
    }

    @Test
    @DisplayName("the run id is derived from the full request: identical requests share an id, differing ones do not")
    void runIdReflectsFullRequest() {
        final RecordingRunner runner = new RecordingRunner();
        final WorkflowTool tool = tool(runner);

        tool.execute(ToolInput.of(Map.of("prompt", "migrate?", "perspectives", "technical,risk", "mode", "background")),
                ToolContext.empty());
        final RunId first = runner.recordedRunId;
        // Same prompt but different perspectives must NOT collapse onto the same run (the earlier hashCode-only bug).
        tool.execute(ToolInput.of(Map.of("prompt", "migrate?", "perspectives", "cost", "mode", "background")),
                ToolContext.empty());
        final RunId second = runner.recordedRunId;
        // An identical request maps back to the first id (idempotent join, not a duplicate run).
        tool.execute(ToolInput.of(Map.of("prompt", "migrate?", "perspectives", "technical,risk", "mode", "background")),
                ToolContext.empty());
        final RunId third = runner.recordedRunId;

        assertThat(first.value()).isNotEqualTo(second.value());
        assertThat(third.value()).isEqualTo(first.value());
    }

    @Test
    @DisplayName("a background run is handed the submitting execution's quota guard — it is no way around a quota")
    void backgroundRunCarriesTheQuotaGuard() {
        final RecordingRunner runner = new RecordingRunner();
        final QuotaGuard guard = QuotaGuard.builder().ledger(new InMemoryUsageLedger())
                .policy(scope -> List.of(QuotaLimit.total().maxTokens(1).build())).build();

        final ToolResult result = tool(runner).execute(ToolInput.of(Map.of("prompt", "x", "mode", "background")),
                ToolContext.builder().put(ToolContextKeys.QUOTA_GUARD, guard).build());

        assertThat(result.isSuccess()).isTrue();
        assertThat(runner.recordedQuotaGuard).isSameAs(guard);
    }

    // --- skill hooks cannot follow a background run (EE-49) ----------------------------------------------------------

    private static final PreToolHook GUARD = ctx -> HookResult.success();
    private static final PostToolHook AUDIT = ctx -> HookResult.success();

    private static ToolContext insideSkill(SkillScopedHookRegistry view) {
        return ToolContext.builder().put(ToolContextKeys.HOOK_REGISTRY, view).build();
    }

    private ToolResult runInBackground(RecordingRunner runner, ToolContext context) {
        return tool(runner).execute(ToolInput.of(Map.of("prompt", "should we ship?", "mode", "background")), context);
    }

    @Test
    @DisplayName("an active skill guard refuses background mode, and the runner is never reached")
    void activeSkillGuardRefusesBackgroundMode() {
        final RecordingRunner runner = new RecordingRunner();
        final SkillScopedHookRegistry view = new SkillScopedHookRegistry(new DefaultHookRegistry(), "deploy",
                SkillHookSet.builder().addPreTool(GUARD).build());

        final ToolResult result = runInBackground(runner, insideSkill(view));

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent()).contains("skill 'deploy'").contains("guard hooks").contains("foreground");
        assertThat(runner.recordedRunId).as("no run was submitted").isNull();
    }

    @Test
    @DisplayName("a skill whose only hook is on onStart refuses background mode too (EE-70)")
    void onStartOnlySkillRefusesBackgroundMode() {
        final RecordingRunner runner = new RecordingRunner();
        final SkillScopedHookRegistry view = new SkillScopedHookRegistry(new DefaultHookRegistry(), "gate",
                SkillHookSet.builder().addOnStart(ctx -> HookResult.success()).build());

        final ToolResult result = runInBackground(runner, insideSkill(view));

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent()).contains("skill 'gate'").contains("guard hooks").contains("foreground");
        assertThat(runner.recordedRunId).as("no run was submitted").isNull();
    }

    @Test
    @DisplayName("a guard on an outer skill refuses background mode from inside a nested skill that only observes")
    void outerSkillGuardRefusesBackgroundMode() {
        final RecordingRunner runner = new RecordingRunner();
        final SkillScopedHookRegistry outer = new SkillScopedHookRegistry(new DefaultHookRegistry(), "deploy",
                SkillHookSet.builder().addPreTool(GUARD).build());
        final SkillScopedHookRegistry inner = new SkillScopedHookRegistry(outer, "audit",
                SkillHookSet.builder().addPostTool(AUDIT).build());

        final ToolResult result = runInBackground(runner, insideSkill(inner));

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent()).contains("skill 'deploy'").doesNotContain("audit");
        assertThat(runner.recordedRunId).isNull();
    }

    @Test
    @DisplayName("skill hooks that only observe do not refuse background mode")
    void observationOnlySkillHooksAllowBackgroundMode() {
        final RecordingRunner runner = new RecordingRunner();
        final SkillScopedHookRegistry view = new SkillScopedHookRegistry(new DefaultHookRegistry(), "audit",
                SkillHookSet.builder().addPostTool(AUDIT).build());

        assertThat(runInBackground(runner, insideSkill(view)).isSuccess()).isTrue();
        assertThat(runner.recordedRunId).isNotNull();
    }

    @Test
    @DisplayName("once the skill has returned its guard no longer refuses background mode")
    void closedSkillScopeAllowsBackgroundMode() {
        final RecordingRunner runner = new RecordingRunner();
        final SkillScopedHookRegistry view = new SkillScopedHookRegistry(new DefaultHookRegistry(), "deploy",
                SkillHookSet.builder().addPreTool(GUARD).build());
        view.deactivate();

        assertThat(runInBackground(runner, insideSkill(view)).isSuccess()).isTrue();
        assertThat(runner.recordedRunId).isNotNull();
    }

    @Test
    @DisplayName("a plain runtime registry in the context changes nothing")
    void runtimeRegistryAllowsBackgroundMode() {
        final RecordingRunner runner = new RecordingRunner();
        final DefaultHookRegistry runtime = new DefaultHookRegistry();
        runtime.register(HookEventType.PRE_TOOL, GUARD);

        assertThat(runInBackground(runner, ToolContext.builder().put(ToolContextKeys.HOOK_REGISTRY, runtime).build())
                .isSuccess()).isTrue();
        assertThat(runner.recordedRunId).isNotNull();
    }

    @Test
    @DisplayName("TC-25: the submission carries the calling loop's allow-list and programmatic settings")
    void backgroundRunCarriesTheCallersCeiling() {
        final RecordingRunner runner = new RecordingRunner();
        final ProgrammaticToolSettings programmatic = ProgrammaticToolSettings.builder().tools(List.of("Read")).build();

        tool(runner).execute(ToolInput.of(Map.of("prompt", "x", "mode", "background")),
                ToolContext.builder().put(ToolContextKeys.CALLER_ALLOWED_TOOLS, List.of(AllowedTool.parse("Read")))
                        .put(ToolContextKeys.CALLER_PROGRAMMATIC, programmatic).build());

        assertThat(runner.recordedSubmission.getCallerAllowedTools()).contains(List.of(AllowedTool.parse("Read")));
        assertThat(runner.recordedSubmission.getCallerProgrammatic()).contains(programmatic);
    }

    @Test
    @DisplayName("TC-25: the same request from two ceilings gets two run ids; from one ceiling, one (joined)")
    void runIdReflectsTheCallersCeiling() {
        final RecordingRunner runner = new RecordingRunner();
        final WorkflowTool tool = tool(runner);
        final ToolContext narrow = ToolContext.builder()
                .put(ToolContextKeys.CALLER_ALLOWED_TOOLS, List.of(AllowedTool.parse("Read"))).build();
        final ToolContext narrowAgain = ToolContext.builder()
                .put(ToolContextKeys.CALLER_ALLOWED_TOOLS, List.of(AllowedTool.parse("Read"))).build();

        tool.execute(ToolInput.of(Map.of("prompt", "same", "mode", "background")), ToolContext.empty());
        final RunId agentWide = runner.recordedRunId;
        tool.execute(ToolInput.of(Map.of("prompt", "same", "mode", "background")), narrow);
        final RunId narrowed = runner.recordedRunId;
        tool.execute(ToolInput.of(Map.of("prompt", "same", "mode", "background")), narrowAgain);
        final RunId narrowedAgain = runner.recordedRunId;

        assertThat(narrowed.value()).isNotEqualTo(agentWide.value());
        assertThat(narrowedAgain.value()).isEqualTo(narrowed.value());
    }

    @Test
    @DisplayName("TC-25: a refused submission is a tool error that reads as a refusal, not as a failure")
    void refusedSubmissionIsAToolError() {
        final RecordingRunner runner = new RecordingRunner();
        runner.refusal = "background run refused: the caller's allow-list and the agent's share no tool";

        final ToolResult result = tool(runner).execute(ToolInput.of(Map.of("prompt", "x", "mode", "background")),
                ToolContext.empty());

        assertThat(result.isError()).isTrue();
        assertThat(result.getContent()).contains("background run refused").doesNotContain("Workflow failed");
    }

    @Test
    @DisplayName("detachesWork: only mode=background detaches")
    void detachesWorkReadsMode() {
        final WorkflowTool workflow = tool(null);

        assertThat(workflow.detachesWork(ToolInput.of(Map.of("mode", "background")))).isTrue();
        assertThat(workflow.detachesWork(ToolInput.of(Map.of("mode", "foreground")))).isFalse();
        assertThat(workflow.detachesWork(ToolInput.of(Map.of()))).isFalse();
    }

    private WorkflowTool tool(WorkflowRunner backgroundRunner) {
        return new WorkflowTool(model, new InMemorySubagentRegistry(), new DefaultToolRegistry(),
                new DefaultHookRegistry(), mock(SubagentExecutionManager.class), List.of(), backgroundRunner);
    }

    /**
     * Minimal {@link WorkflowRunner} that records the {@link RunId} handed to {@code runInBackground} and returns
     * an already-completed handle. The foreground/control-plane methods are never exercised by these tests.
     */
    private static final class RecordingRunner implements WorkflowRunner {

        private RunId recordedRunId;
        private QuotaGuard recordedQuotaGuard;
        private BackgroundSubmission recordedSubmission;
        /** When set, every submission is refused with this message, as a runner whose ceilings are disjoint does. */
        private String refusal;

        @Override
        public <T> RunHandle<T> runInBackground(WorkflowScript<T> script, RunId runId,
                BackgroundSubmission submission) {
            if (refusal != null) {
                throw new BackgroundRunRefusedException(refusal);
            }
            this.recordedSubmission = submission;
            this.recordedQuotaGuard = submission.getQuotaGuard().orElse(null);
            return runInBackground(script, runId);
        }

        @Override
        public <T> T run(WorkflowScript<T> script, RunId runId) {
            throw new UnsupportedOperationException("foreground run not used in background tests");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> RunHandle<T> runInBackground(WorkflowScript<T> script, RunId runId) {
            this.recordedRunId = runId;
            return (RunHandle<T>) new RunHandle<>(runId, CompletableFuture.completedFuture((Object) "ignored"));
        }

        @Override
        public boolean stop(RunId runId) {
            throw new UnsupportedOperationException("stop not used in background tests");
        }

        @Override
        public List<WorkflowRun> list(RunQuery query) {
            throw new UnsupportedOperationException("list not used in background tests");
        }

        @Override
        public Optional<WorkflowRun> status(RunId runId) {
            throw new UnsupportedOperationException("status not used in background tests");
        }

        @Override
        public void close() {
            // no-op
        }
    }
}
