package at.aimon.core.skill.execution.llm;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.ExecutionId;
import at.aimon.core.agent.InvokerType;
import at.aimon.core.agent.budget.StalledIterationGuard;
import at.aimon.core.agent.budget.TruncatedResponses;
import at.aimon.core.agent.context.ContextEngine;
import at.aimon.core.agent.context.ContextRequest;
import at.aimon.core.agent.quota.QuotaGuard;
import at.aimon.core.agent.quota.QuotaViolation;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.transcript.TranscriptBuffer;
import at.aimon.core.agent.tool.InlineSkillCeiling;
import at.aimon.core.agent.tool.ProgrammaticToolSettings;
import at.aimon.core.agent.tool.SideEffectLevel;
import at.aimon.core.agent.tool.ToolCallDispatcher;
import at.aimon.core.agent.tool.ToolCallOrigin;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolDescriptor;
import at.aimon.core.agent.tool.ToolExecutionManager;
import at.aimon.core.agent.tool.ToolOfferContext;
import at.aimon.core.agent.tool.permission.AllowedTool;
import at.aimon.core.agent.tool.permission.AllowedTools;
import at.aimon.core.llm.LlmCallMetadata;
import at.aimon.core.llm.LlmClient;
import at.aimon.core.llm.LlmResponse;
import at.aimon.core.llm.Message;
import at.aimon.core.llm.TokenUsage;
import at.aimon.core.llm.ToolDefinition;
import at.aimon.core.llm.ToolUse;
import at.aimon.core.llm.ToolUseResult;
import at.aimon.core.llm.cost.CostEstimator;
import at.aimon.core.llm.cost.Money;
import at.aimon.core.skill.ExecutionMode;
import at.aimon.core.skill.Skill;
import at.aimon.core.skill.execution.SkillExecutionContext;
import at.aimon.core.skill.execution.SkillExecutionMetadata;
import at.aimon.core.skill.execution.SkillExecutionRequest;
import at.aimon.core.skill.execution.SkillExecutionResult;
import at.aimon.core.skill.execution.SkillExecutor;
import at.aimon.core.skill.fork.NoOpSkillForkExecutor;
import at.aimon.core.skill.fork.SkillForkExecutor;
import at.aimon.core.skill.fork.SkillForkOutcome;
import at.aimon.core.skill.hook.NoOpSkillHookActivator;
import at.aimon.core.skill.hook.SkillHookScope;
import at.aimon.core.skill.render.RenderContext;
import at.aimon.core.skill.render.SkillContentRenderer;
import at.aimon.core.subagent.execution.ForkGoalRenderer;
import at.aimon.core.toolinvocation.InlineSkillNarrowing;
import at.aimon.core.toolinvocation.ToolCallTracing;
import at.aimon.core.toolinvocation.ToolDispatchResults;
import at.aimon.core.tools.CallerAllowedTools;
import at.aimon.core.tools.CallerProgrammatic;
import at.aimon.core.tools.HookRegistryAccess;
import at.aimon.core.tools.SkillRenderContextAccess;
import at.aimon.core.tools.ToolContextKeys;
import at.aimon.core.tools.code.CodeOfferKeys;
import at.aimon.core.tools.code.CodeSpanAttributes;
import at.aimon.core.tracing.SpanType;
import at.aimon.core.tracing.Spans;
import at.aimon.core.tracing.TracePayloadPolicy;
import at.aimon.core.tracing.Tracer;

/**
 * LLM-based implementation of {@link SkillExecutor}.
 *
 * <p>
 * Mirrors {@code at.aimon.core.command.execution.llm.LlmCommandExecutor} but operates on a
 * {@link at.aimon.core.skill.Skill} input. The two stages that {@code LlmCommandExecutor} runs separately —
 * dynamic-token formatting (e.g. {@code !`cmd`}, {@code @file}) and argument interpolation ({@code $1}, {@code
 * $ARGUMENTS}) — are collapsed into a single {@link SkillContentRenderer#render(Skill, String,
 * at.aimon.core.skill.render.RenderContext) renderer.render(...)} call. Otherwise the ReAct loop, permission
 * filtering, and metadata accumulation are functionally identical.
 *
 * <p>
 * Execution flow:
 *
 * <ol>
 * <li>Render the skill body via {@link SkillContentRenderer} (single pass).
 * <li>Build the system prompt with tools restrictions.
 * <li>Create a fresh transcript buffer, labelled with the run's {@link ExecutionId}, and add the user message
 * (rendered body).
 * <li>Filter tools by {@link Skill#hasToolRestrictions() declared restrictions}.
 * <li>Call the LLM. Loop while the response contains tool uses, executing tools and feeding results back.
 * <li>Stop when the loop finishes naturally, {@code max-iterations} is reached, or
 * {@link StalledIterationGuard#MAX_CONSECUTIVE_STALLED_ITERATIONS} iterations in a row had every tool call fail.
 * </ol>
 *
 * <p>
 * <b>A response cut off at {@code max_tokens}.</b> This loop gives the answers both agent executors give
 * ({@link TruncatedResponses}). None of a cut response's tool calls is dispatched, on either path below: each is
 * answered with {@link TruncatedResponses#refusal(ToolUse)}, because a cut call's arguments did not arrive and the
 * response does not say which call was cut. A cut final answer comes back as a success whose text ends with
 * {@link TruncatedResponses#TRUNCATION_MARKER} and whose {@link SkillExecutionResult#isTruncated()} is {@code true} — a
 * skill result has no completion reason, so the flag is the type signal a slash invocation's turn reads to end
 * {@code TRUNCATED}; a fork-mode skill whose fork was cut reports the same two things. Both log a WARN naming the
 * skill. The executors' stalled-iteration guard ({@link StalledIterationGuard}) stops this loop too, so a streak of
 * refused or failing calls fails the skill with the guard's stop message instead of running to {@code max-iterations};
 * nothing else could stop it, because a slash command cannot be interrupted.
 *
 * <p>
 * <b>How tool calls leave this loop.</b> Step 5 runs every call through the {@link ToolCallDispatcher} the caller
 * bound under {@link ToolContextKeys#TOOL_CALL_DISPATCHER} — on the user-slash path, the agent executor's own —
 * narrowed to the skill's registry and its {@code allowed-tools} intersected with the caller's. The hooks and the
 * side-effect approval gate that stand in front of an agent's tools therefore stand in front of a skill's too, and the
 * skill's {@code allowed-tools} is enforced when a call runs, not only when the offer is filtered. Each call reaches
 * the hooks as {@link ToolCallOrigin#skill(String) a skill call}. A context with no dispatcher bound is refused before
 * the first LLM call: nothing falls back to calling the {@link ToolExecutionManager} directly. A test or an embedder
 * with no hooks binds {@code ToolCallDispatchers.ungated(...)} and says so by name.
 *
 * <p>
 * A denied or failing call comes back as an error result for that one tool and the skill keeps going, as on the
 * agent's own loop.
 *
 * <p>
 * Thread-safe if all dependencies are thread-safe.
 *
 * @see at.aimon.core.skill.render.DefaultSkillContentRenderer
 */
public class LlmSkillExecutor implements SkillExecutor {

    private static final Logger log = LoggerFactory.getLogger(LlmSkillExecutor.class);

    private static final NoOpSkillHookActivator NO_HOOKS = new NoOpSkillHookActivator();

    /** The skill loop never shrinks its view (context-engine design › 호출 지점): its scratch buffer stays short. */
    private static final ContextEngine CONTEXT_ENGINE = ContextEngine.passthrough();

    private final LlmClient llmClient;
    private final SkillContentRenderer renderer;
    private final SkillSystemPromptBuilder systemPromptBuilder;
    private final ToolExecutionManager toolExecutionManager;
    private final SkillForkExecutor forkExecutor;

    /**
     * Cost estimator that prices each LLM call of the skill loop for the turn's usage quota. Defaults to
     * {@link CostEstimator#NOOP}, under which a call is charged tokens only, until pricing is wired via
     * {@link #withCostEstimator(CostEstimator)}. {@code volatile} because it is set after construction and read on the
     * executing turn's thread.
     */
    private volatile CostEstimator costEstimator = CostEstimator.NOOP;

    /**
     * Creates a new executor with a {@link NoOpSkillForkExecutor}.
     *
     * <p>
     * Provided for backward compatibility with callers wired before fork-mode support landed in the user-slash path.
     * Skills declared as {@code execution.mode: fork} will fail with a clear "fork execution is not configured" error
     * rather than silently inlining.
     *
     * @param llmClient
     *            The LLM client (must not be null)
     * @param renderer
     *            The skill content renderer (must not be null)
     * @param toolExecutionManager
     *            The tool execution manager (must not be null)
     */
    public LlmSkillExecutor(LlmClient llmClient, SkillContentRenderer renderer,
            ToolExecutionManager toolExecutionManager) {
        this(llmClient, renderer, toolExecutionManager, new NoOpSkillForkExecutor());
    }

    /**
     * Creates a new executor with an explicit {@link SkillForkExecutor}.
     *
     * <p>
     * Mirrors the fork-branching {@code SkillTool} performs for the LLM tool-call path, so user-slash invocations of
     * fork-mode skills delegate to the same subagent machinery instead of being silently inlined. Pass a
     * {@link NoOpSkillForkExecutor} for deployments without subagent infrastructure.
     *
     * @param llmClient
     *            The LLM client (must not be null)
     * @param renderer
     *            The skill content renderer (must not be null)
     * @param toolExecutionManager
     *            The tool execution manager (must not be null)
     * @param forkExecutor
     *            The fork executor consulted when a skill declares {@code execution.mode: fork} (must not be null;
     *            use {@link NoOpSkillForkExecutor} when subagent infrastructure is unavailable)
     */
    public LlmSkillExecutor(LlmClient llmClient, SkillContentRenderer renderer,
            ToolExecutionManager toolExecutionManager, SkillForkExecutor forkExecutor) {
        this.llmClient = Objects.requireNonNull(llmClient, "LLM client cannot be null");
        this.renderer = Objects.requireNonNull(renderer, "Skill content renderer cannot be null");
        this.toolExecutionManager = Objects.requireNonNull(toolExecutionManager,
                "Tool execution manager cannot be null");
        this.forkExecutor = Objects.requireNonNull(forkExecutor, "Fork executor cannot be null");
        this.systemPromptBuilder = new SkillSystemPromptBuilder();
    }

    /**
     * Injects a cost estimator so each LLM call of the skill loop is priced when it is charged to the turn's usage
     * quota, as the turn's and a fork's calls are. Default is {@link CostEstimator#NOOP} (charged tokens only).
     *
     * @param estimator
     *            the cost estimator (must not be null)
     * @return this executor
     */
    public LlmSkillExecutor withCostEstimator(CostEstimator estimator) {
        this.costEstimator = Objects.requireNonNull(estimator, "estimator cannot be null");
        return this;
    }

    @Override
    public SkillExecutionResult execute(SkillExecutionContext context, SkillExecutionRequest request) {
        Objects.requireNonNull(context, "Context cannot be null");
        Objects.requireNonNull(request, "Request cannot be null");

        final Instant startTime = Instant.now();
        TokenUsage accumulatedTokens = TokenUsage.empty();

        final Skill skill = context.getSkill();
        final String rawArguments = request.getRawArguments();
        // The loop's ITERATION spans, under the COMMAND span the caller's metadata names; the OFF instance when the
        // caller is not traced, so tracing off opens and allocates nothing (TC-23).
        SkillIterationTrace trace = SkillIterationTrace.OFF;

        try {
            final String renderedBody = renderer.render(skill, rawArguments, request.getRenderContext());

            // Branch on execution mode: FORK delegates to a subagent through the configured SkillForkExecutor; INLINE
            // keeps the historical ReAct-loop behaviour. Mirrors SkillTool's fork branching so user-slash and
            // LLM tool-call invocation paths agree on what fork-mode means.
            if (skill.getMetadata().getExecutionMode() == ExecutionMode.FORK) {
                return executeFork(skill, renderedBody, forkGoalRenderer(skill, rawArguments, request),
                        context.getToolContext(), startTime, accumulatedTokens);
            }

            final List<AllowedTool> callerAllowed = CallerAllowedTools.of(context.getToolContext());
            final List<AllowedTool> declaredTools = skill.getMetadata().getAllowedTools();
            final Optional<List<AllowedTool>> bounded = AllowedTools.intersect(callerAllowed, declaredTools);
            if (bounded.isEmpty()) {
                return disjointAllowLists(skill, callerAllowed, declaredTools, accumulatedTokens, startTime);
            }
            final List<AllowedTool> allowedTools = bounded.get();
            final ProgrammaticToolSettings programmatic = effectiveProgrammatic(skill, context);

            final TranscriptBuffer transcriptBuffer = new TranscriptBuffer(
                    scratchTranscriptLabel(context.getExecutionId()), systemPromptBuilder.build(allowedTools));
            transcriptBuffer.addUserMessage(renderedBody);

            // The gates of whoever invoked the skill, narrowed to the skill's registry and allow-list, so a skill can
            // only do less than its caller. Refused before the first LLM call when none is bound: a skill loop never
            // reaches a tool by a path with no permission hooks and no approval gate in front of it.
            final Optional<ToolCallDispatcher> boundDispatcher = context.getToolContext()
                    .get(ToolContextKeys.TOOL_CALL_DISPATCHER);
            if (boundDispatcher.isEmpty()) {
                return noDispatcher(skill, accumulatedTokens, startTime);
            }
            final ToolCallDispatcher toolDispatcher = boundDispatcher.get().narrow(context.getToolRegistry(),
                    allowedTools, programmatic);
            final ToolCallOrigin origin = ToolCallOrigin.skill(skill.getName());

            // The skill's own ceiling, which a model-invoked inline skill the loop activates narrows for the rest of
            // this execution (tool-call-dispatcher design §5.3). Put afresh into every call's context by
            // dispatch, never copied from the caller's.
            final InlineSkillCeiling ceiling = InlineSkillCeiling.startingAt(allowedTools, programmatic);
            final InlineSkillNarrowing narrowing = new InlineSkillNarrowing(toolDispatcher, context.getToolRegistry());
            // The offer, the system prompt and the dispatcher are fixed until the ceiling is narrowed, so one offer
            // context serves every iteration of a version: the offer is made from it and each iteration's tool context
            // binds it, so the ceiling's refusal and the approval gate judge the descriptors offered
            // (programmatic-tool-calling design decision 9).
            SkillOffer offer = offerFor(ceiling.snapshot(), narrowing, allowedTools, programmatic, skill, context);

            // The skill loop compacts nothing: it runs on a fresh scratch buffer per execution that never grows long
            // enough to need it. It still asks the engine for the view, so no LLM call reads the transcript directly.
            final ContextRequest contextRequest = ContextRequest.builder().transcriptBuffer(transcriptBuffer)
                    .model(context.getDefaultModel()).build();
            // The turn's quota guard, bound into the command tool context: a `/my-skill` loop runs inside the turn, so
            // it is checked and charged like the turn's own calls, or a slash would be a way past a spent quota.
            final QuotaGuard quotaGuard = context.getToolContext().get(ToolContextKeys.QUOTA_GUARD)
                    .orElseGet(QuotaGuard::disabled);
            final Optional<SkillExecutionResult> quotaStopBeforeFirstCall = quotaStop(skill, quotaGuard, 0,
                    accumulatedTokens, startTime);
            if (quotaStopBeforeFirstCall.isPresent()) {
                return quotaStopBeforeFirstCall.get();
            }
            trace = SkillIterationTrace.of(context.getToolContext(), skill);
            trace.next(0, offer.offerContext);
            LlmResponse currentResponse = sendAndCharge(transcriptBuffer.getSystemPrompt(), contextRequest, offer.tools,
                    context, quotaGuard, trace.llmCarrier());
            accumulatedTokens = accumulatedTokens.add(currentResponse.getTokenUsage());

            int iterationCount = 0;
            final int maxIterations = skill.getMetadata().getMaxIterations();
            // The death-spiral guard both agent executors stop on. A slash command cannot be interrupted, so without it
            // a skill whose calls keep failing — or keep being refused at max_tokens — runs to max-iterations.
            final StalledIterationGuard stalledIterationGuard = new StalledIterationGuard();
            while (currentResponse.hasToolUses()) {
                if (iterationCount >= maxIterations) {
                    final SkillExecutionMetadata metadata = buildMetadata(iterationCount, accumulatedTokens, startTime);
                    final String errorMsg = "Max tools execution iterations (" + maxIterations + ") exceeded";
                    trace.error(errorMsg);
                    return SkillExecutionResult.failure(errorMsg, new IllegalStateException(errorMsg), metadata);
                }

                // A response cut off at max_tokens is read once, here: its tool calls are refused rather than
                // dispatched, the answer both agent executors give (TruncatedResponses).
                final boolean truncated = TruncatedResponses.isTruncated(currentResponse);

                final Message assistantMessage = Message
                        .assistant(currentResponse.getTextContent(), currentResponse.getToolUses())
                        .withReasoningTraces(currentResponse.getReasoningTraces());
                transcriptBuffer.addMessage(assistantMessage);

                // Built on the real execution ToolContext (principal, agent runtime id, filesystem, ...) — the same one
                // the fork path forwards — rather than an empty context, so user-invoked skill tools run with identity
                // and environment. SkillExecutionContext guarantees a non-null ToolContext (defaults to empty).
                final List<ToolUseResult> toolResults = truncated
                        ? refuseTruncatedToolUses(skill, currentResponse, iterationCount)
                        : dispatch(offer.dispatcher, origin, offer.offerContext, ceiling, trace,
                                context.getToolContext(), currentResponse.getToolUses(), iterationCount);

                final Message toolResultMessage = Message.toolUseResults(toolResults);
                transcriptBuffer.addMessage(toolResultMessage);

                // Before the next call, so a stalled skill spends no further request on the streak.
                if (stalledIterationGuard.recordToolIteration(toolResults, truncated)) {
                    trace.error(stalledIterationGuard.stopMessage());
                    return stalledFailure(skill, stalledIterationGuard, iterationCount + 1, accumulatedTokens,
                            startTime);
                }

                final Optional<SkillExecutionResult> quotaStopBeforeNextCall = quotaStop(skill, quotaGuard,
                        iterationCount + 1, accumulatedTokens, startTime);
                if (quotaStopBeforeNextCall.isPresent()) {
                    trace.error(quotaStopBeforeNextCall.get().getResponse());
                    return quotaStopBeforeNextCall.get();
                }
                // An inline skill this iteration activated narrows the rest of the execution: the next call is offered,
                // prompted and dispatched from the narrowed ceiling (timing rule: tool-call-dispatcher design §5.3).
                final InlineSkillCeiling.Snapshot snapshot = ceiling.snapshot();
                if (snapshot.getVersion() != offer.version) {
                    offer = offerFor(snapshot, narrowing, allowedTools, programmatic, skill, context);
                    transcriptBuffer.setSystemPrompt(systemPromptBuilder.build(offer.allowedTools));
                }
                iterationCount++;
                trace.next(iterationCount, offer.offerContext);
                currentResponse = sendAndCharge(transcriptBuffer.getSystemPrompt(), contextRequest, offer.tools,
                        context, quotaGuard, trace.llmCarrier());
                accumulatedTokens = accumulatedTokens.add(currentResponse.getTokenUsage());
            }

            return finalAnswer(skill, transcriptBuffer, currentResponse, iterationCount, accumulatedTokens, startTime);

        } catch (Exception e) {
            trace.error(e);
            final SkillExecutionMetadata metadata = buildMetadata(0, accumulatedTokens, startTime);
            return SkillExecutionResult.failure(e, metadata);
        } finally {
            // Every exit closes the iteration span still open, whichever iteration it was.
            trace.close();
        }
    }

    /**
     * The result of a loop that ended with a response carrying no tool call: a success, or — when the provider cut the
     * answer at {@code max_tokens} — a truncated result whose text carries the marker.
     */
    private static SkillExecutionResult finalAnswer(Skill skill, TranscriptBuffer transcriptBuffer,
            LlmResponse currentResponse, int iterationCount, TokenUsage accumulatedTokens, Instant startTime) {
        // A final answer cut off at max_tokens is not a clean one. Keep the partial text — a failure's response
        // would be an error message instead — mark it with the marker the executors put on a TRUNCATED answer, and
        // say so on the result (isTruncated) so a caller does not have to read the marker out of the text.
        if (TruncatedResponses.isTruncated(currentResponse)) {
            final String flaggedAnswer = currentResponse.getTextContent() + TruncatedResponses.TRUNCATION_MARKER;
            log.warn(
                    "Skill '{}' final answer truncated at max_tokens after {} tool iterations; returning flagged "
                            + "partial answer{}",
                    skill.getName(), iterationCount,
                    TruncatedResponses.reasoningClause(currentResponse.getTokenUsage()));
            transcriptBuffer.addMessage(
                    Message.assistant(flaggedAnswer).withReasoningTraces(currentResponse.getReasoningTraces()));
            return SkillExecutionResult.truncated(flaggedAnswer,
                    buildMetadata(iterationCount, accumulatedTokens, startTime));
        }

        // addAssistantMessage(String) cannot carry traces, and this buffer is discarded at the return below, so
        // attaching here is inert today. It is done anyway: the rule is that every site building an assistant
        // message out of an LlmResponse attaches that response's traces, with no per-site judgement about whether
        // the message will be read back. A rule with an exception is a rule nobody can check with one grep.
        transcriptBuffer.addMessage(Message.assistant(currentResponse.getTextContent())
                .withReasoningTraces(currentResponse.getReasoningTraces()));

        final SkillExecutionMetadata metadata = buildMetadata(iterationCount, accumulatedTokens, startTime);
        return SkillExecutionResult.success(currentResponse.getTextContent(), metadata);
    }

    /**
     * Answers every tool call of a response the provider cut off at {@code max_tokens} with
     * {@link TruncatedResponses#refusal(ToolUse)} instead of dispatching it — the answer both agent executors give, for
     * the same reason: a cut call's arguments did not arrive, and the response does not say which call was cut.
     *
     * <p>
     * Nothing on either dispatch path runs for these calls: no PermissionRequest, PreTool or PostTool hook, no
     * approval gate, no allow-list check and no tool. Unlike a turn's refused call, a person watching the REPL sees
     * nothing of it either, because this path emits no lifecycle event for any call; the WARN is where an operator
     * reads it, and the stop message is where the person running the skill does once a streak of refusals ends it.
     *
     * @param skill
     *            the running skill, named in the WARN
     * @param response
     *            the cut response whose tool calls are refused
     * @param iterationCount
     *            the number of tool iterations completed before this one (the WARN names it 1-based)
     * @return one error result per tool call, in the response's order (never null)
     */
    private static List<ToolUseResult> refuseTruncatedToolUses(Skill skill, LlmResponse response, int iterationCount) {
        final List<ToolUse> toolUses = response.getToolUses();
        log.warn(
                "Skill '{}' response truncated at max_tokens in iteration {} with tool calls {}: none of them is run; "
                        + "each is answered with an error result{}",
                skill.getName(), iterationCount + 1, toolUses.stream().map(ToolUse::getName).toList(),
                TruncatedResponses.reasoningClause(response.getTokenUsage()));
        return toolUses.stream().map(TruncatedResponses::refusal).toList();
    }

    /**
     * The tools the skill's model is offered: {@link ToolOfferContext#offer()} of the skill's offer context — its
     * bounded allow-list, less what is not offerable here (an {@code ExecuteCode} with nothing to run) and what the
     * tool execution manager would refuse anyway. The same one computation the main loop and a fork offer through, so
     * no loop applies an offer rule another skips.
     *
     * <p>
     * The ceiling is read from the manager rather than configured here on purpose: the filter and the refusal then
     * cannot disagree, and a skill offered a tool above the ceiling would spend an iteration picking it and reading the
     * refusal.
     *
     * @param skill
     *            the skill being executed, named in the WARN
     * @param allowedTools
     *            the skill's allow-list, already bounded by the caller's
     * @param context
     *            the execution context supplying the available tools
     * @param offerContext
     *            the skill's offer context ({@link #offerContextOf}), whose descriptors are filtered and offered
     * @return the definitions to offer (never null; may be empty)
     */
    private List<ToolDefinition> offeredTools(Skill skill, List<AllowedTool> allowedTools,
            SkillExecutionContext context, ToolOfferContext offerContext) {
        final SideEffectLevel ceiling = offerContext.getCeiling();
        final List<ToolDefinition> filteredTools = offerContext.offer().stream().map(ToolDescriptor::getDefinition)
                .toList();
        if (filteredTools.isEmpty() && !allowedTools.isEmpty()) {
            // Either filter alone leaves something; together they can leave nothing — a misspelled allowed-tools
            // entry, or one naming only tools above the ceiling. No provider rejects an empty tools field (all omit
            // it), so the model answers from prose and the skill reports a clean result: an answer that looks like
            // work that was never done. The outcome is left alone — a skill that legitimately needs no tool exists —
            // but it is not left silent.
            log.warn(
                    "Skill '{}' is offered no tools: its allowed-tools names {} and the side-effect ceiling is {}, "
                            + "leaving nothing from the {} available tool(s). It will answer without acting.",
                    skill.getName(), allowedTools, ceiling, context.getAvailableTools().size());
        }
        return filteredTools;
    }

    /**
     * Makes one LLM call of the skill loop and charges it to the turn's usage quota. With a cost estimator wired the
     * call is priced, as the turn's own calls are; with {@link CostEstimator#NOOP} it is charged tokens only, as an
     * unpriced fork call is.
     *
     * @param systemPrompt
     *            the system prompt to send
     * @param contextRequest
     *            the request the context engine builds the view from
     * @param tools
     *            the tools offered
     * @param context
     *            the execution context supplying the model
     * @param quotaGuard
     *            the turn's guard ({@link QuotaGuard#disabled()} when none was bound)
     * @param metadata
     *            where the call sits in the span tree — the iteration's span carrier, no attribution — or
     *            {@link LlmCallMetadata#empty()} when untraced
     * @return the response (never null)
     */
    private LlmResponse sendAndCharge(String systemPrompt, ContextRequest contextRequest, List<ToolDefinition> tools,
            SkillExecutionContext context, QuotaGuard quotaGuard, LlmCallMetadata metadata) {
        // The metadata overload, so a tracing client nests the LLM span under the iteration. It carries the span
        // position only (Spans.traceCarrier): the four-argument call this replaced carried no attribution, and the
        // turn's would change what usage is metered under.
        final LlmResponse response = llmClient.sendMessage(systemPrompt,
                CONTEXT_ENGINE.prepare(contextRequest).getView().getMessages(), tools, context.getDefaultModel(),
                metadata);
        final String modelName = context.getDefaultModel().getName().orElse(null);
        final Money callCost = costEstimator != CostEstimator.NOOP
                ? costEstimator.estimate(modelName, response.getTokenUsage())
                : null;
        quotaGuard.charge(modelName, response.getTokenUsage(), callCost);
        return response;
    }

    /**
     * Checks the turn's usage quota before an LLM call, the boundary both agent executors check it at.
     *
     * <p>
     * A reached quota fails the skill with a message naming {@code QUOTA_EXCEEDED} and the key that stopped it — a
     * skill result carries no completion reason, so the message is where the caller learns retrying will not help. A
     * guard that fails closed throws {@code QuotaLedgerUnavailableException} out of the check, and the loop's catch
     * turns it into a plain failure.
     *
     * @param skill
     *            the skill being executed
     * @param quotaGuard
     *            the turn's guard ({@link QuotaGuard#disabled()} when none was bound)
     * @param toolIterations
     *            tool iterations completed so far, for the metadata
     * @param accumulatedTokens
     *            tokens spent so far, for the metadata
     * @param startTime
     *            when the skill started, for the metadata
     * @return the failure to return when the quota is reached, or empty to make the call
     */
    private static Optional<SkillExecutionResult> quotaStop(Skill skill, QuotaGuard quotaGuard, int toolIterations,
            TokenUsage accumulatedTokens, Instant startTime) {
        final Optional<QuotaViolation> violation = quotaGuard.check();
        if (violation.isEmpty()) {
            return Optional.empty();
        }
        final String message = "Execution stopped: QUOTA_EXCEEDED — " + violation.get().describe();
        log.info("Skill '{}' stopped before an LLM call: {}", skill.getName(), message);
        return Optional.of(SkillExecutionResult.failure(message, new IllegalStateException(message),
                buildMetadata(toolIterations, accumulatedTokens, startTime)));
    }

    /**
     * The failure of a skill the stalled-iteration guard stopped.
     *
     * <p>
     * The response is the guard's stop message ({@link StalledIterationGuard#stopMessage()}), which names
     * {@code max_tokens} when every iteration of the streak was a refused cut response; it is what the turn commits and
     * what a person running the skill reads. The WARN does not name {@code max_tokens}, so each cut response keeps the
     * one WARN that does.
     *
     * @param skill
     *            the stopped skill, named in the WARN
     * @param guard
     *            the guard that tripped
     * @param toolIterations
     *            the tool iterations completed, the one that tripped the guard included
     * @param tokens
     *            the run's accumulated token usage
     * @param startTime
     *            when the run started
     * @return the failure result (never null)
     */
    private static SkillExecutionResult stalledFailure(Skill skill, StalledIterationGuard guard, int toolIterations,
            TokenUsage tokens, Instant startTime) {
        log.warn(
                "Skill '{}' stalled-iteration guard tripped: consecutiveStalledIterations={}, iterations={}, tokens={}",
                skill.getName(), guard.getConsecutiveStalledIterations(), toolIterations, tokens.getTotalTokens());
        final String message = guard.stopMessage();
        return SkillExecutionResult.failure(message, new IllegalStateException(message),
                buildMetadata(toolIterations, tokens, startTime));
    }

    /**
     * The skill's effective programmatic settings: its own opt-in narrowed by its caller's. Computed once per execution
     * and handed to both consumers — the offer and the narrowed dispatcher, which publishes it to every call as the
     * ceiling of any fork the skill spawns — so what the skill is offered and what bounds its forks cannot drift apart.
     * A skill without programmatic keys is {@code none()}: a ceiling of "nothing" (tool-call-dispatcher design §5.2).
     */
    private static ProgrammaticToolSettings effectiveProgrammatic(Skill skill, SkillExecutionContext context) {
        return skill.getMetadata().getProgrammatic().narrowedBy(CallerProgrammatic.of(context.getToolContext()));
    }

    /**
     * Builds what one version of the skill's ceiling offers: the allow-list and programmatic settings in force (the
     * skill's own until a model-invoked inline skill narrows them), the offer context made from them, the definitions
     * it offers, and the dispatcher held to them. {@code ptc.unavailable_reason} is annotated from this offer context,
     * so an inline-skill narrowing inside a slash skill shows on the iteration spans that follow it.
     */
    private SkillOffer offerFor(InlineSkillCeiling.Snapshot snapshot, InlineSkillNarrowing narrowing,
            List<AllowedTool> allowedTools, ProgrammaticToolSettings programmatic, Skill skill,
            SkillExecutionContext context) {
        final List<AllowedTool> effectiveAllowed = InlineSkillNarrowing.factsAllowList(allowedTools, snapshot);
        final ToolOfferContext offerContext = offerContextOf(effectiveAllowed,
                InlineSkillNarrowing.programmatic(programmatic, snapshot),
                InlineSkillNarrowing.programmaticCeilingReason(null, snapshot), skill, context);
        return new SkillOffer(snapshot.getVersion(), effectiveAllowed, offerContext,
                offeredTools(skill, effectiveAllowed, context, offerContext), narrowing.dispatcherFor(snapshot));
    }

    /** One version of the skill loop's offer ({@link #offerFor}); immutable. */
    private static final class SkillOffer {
        private final int version;
        private final List<AllowedTool> allowedTools;
        private final ToolOfferContext offerContext;
        private final List<ToolDefinition> tools;
        private final ToolCallDispatcher dispatcher;

        private SkillOffer(int version, List<AllowedTool> allowedTools, ToolOfferContext offerContext,
                List<ToolDefinition> tools, ToolCallDispatcher dispatcher) {
            this.version = version;
            this.allowedTools = allowedTools;
            this.offerContext = offerContext;
            this.tools = tools;
            this.dispatcher = dispatcher;
        }
    }

    /**
     * Builds the skill's offer context: the narrowed registry, the skill's bounded allow-list as the admission filter
     * (by name), and the execution manager's ceiling — the bound its refusal reads.
     *
     * <p>
     * The admission filter narrows the offer to the names the <b>effective</b> allow-list admits — the skill's own list
     * already intersected with its caller's, so the offer and the dispatch that follows are bounded by one value and
     * cannot disagree. The caller's half is what stops an agent's allow-list from ending at a skill: without it,
     * {@code /my-skill} — or a model call to {@code Skill} — runs that skill's tools under the skill's list alone, so a
     * skill naming {@code Bash} reaches {@code Bash} inside an agent narrowed to {@code Read, Grep}. It arrives through
     * the tool context, published by {@code SingleToolInvoker} on the tool-call path and by the agent executor's
     * command tool context on the user-slash path; absent, it is empty and imposes nothing.
     *
     * <p>
     * The skill's effective programmatic settings and the environment's static facts let {@code ExecuteCode} describe
     * itself for this offer; the {@code Bash} fact reads the same effective allow-list. When an inline skill emptied
     * those settings, its reason rides along so the span says so. The agent name is {@code skill:<name>}, so an
     * operator warning names the skill.
     */
    private ToolOfferContext offerContextOf(List<AllowedTool> allowedTools, ProgrammaticToolSettings programmatic,
            String programmaticCeilingReason, Skill skill, SkillExecutionContext context) {
        final Set<String> allowedToolNames = allowedTools.stream().map(AllowedTool::getToolName)
                .collect(Collectors.toSet());
        return CodeOfferKeys.putEnvironmentFacts(
                ToolOfferContext.builder().registry(context.getToolRegistry())
                        .admission(tool -> allowedToolNames.isEmpty()
                                || allowedToolNames.contains(tool.getDefinition().getName()))
                        .ceiling(toolExecutionManager.getMaxSideEffectLevel()).programmatic(programmatic)
                        .programmaticCeilingReason(programmaticCeilingReason).agentName("skill:" + skill.getName()),
                context.getToolContext(), allowedTools).build();
    }

    /**
     * Runs one response's tool calls through the narrowed dispatcher, in order, and turns each result into what the
     * scratch transcript records.
     *
     * <p>
     * The context each call runs with is built anew from the caller's: the caller's dispatcher is replaced by the
     * narrowed one (a tool that dispatches further — a program, a nested skill — is held to the skill's bounds), the
     * caller's offer context, if any, by the skill's, and the caller's inline-skill ceiling, if any, by the skill's
     * own, put afresh so the write-once key can never collide. The loop's iteration is published for the Pre/PostTool
     * contexts. When the loop is traced, the iteration's metadata replaces the COMMAND span's, and each call runs under
     * a {@code TOOL} span of its own, so what it starts — a fork, an {@code ExecuteCode} program — nests under it.
     */
    // Every argument is a distinct value of the running iteration; bundling them would only move the list.
    @SuppressWarnings("checkstyle:ParameterNumber")
    private static List<ToolUseResult> dispatch(ToolCallDispatcher dispatcher, ToolCallOrigin origin,
            ToolOfferContext offerContext, InlineSkillCeiling ceiling, SkillIterationTrace trace,
            ToolContext callerContext, List<ToolUse> toolUses, int iterationCount) {
        final ToolContext.Builder builder = ToolContext.builder();
        callerContext.getContext().forEach((name, value) -> {
            if (!ToolContextKeys.TOOL_CALL_DISPATCHER.name().equals(name)
                    && !ToolContextKeys.TOOL_OFFER_CONTEXT.name().equals(name)
                    && !ToolContextKeys.INLINE_SKILL_CEILING.name().equals(name)) {
                builder.put(name, value);
            }
        });
        builder.put(ToolContextKeys.TOOL_CALL_DISPATCHER, dispatcher)
                .put(ToolContextKeys.TOOL_OFFER_CONTEXT, offerContext)
                .put(ToolContextKeys.INLINE_SKILL_CEILING, ceiling)
                .put(ToolContextKeys.ITERATION_COUNT, iterationCount);
        trace.putIterationMetadata(builder);
        final ToolContext skillContext = builder.build();
        final List<ToolUseResult> results = new ArrayList<>(toolUses.size());
        for (ToolUse toolUse : toolUses) {
            results.add(trace.dispatchTraced(dispatcher, origin, skillContext, toolUse, iterationCount));
        }
        return results;
    }

    /**
     * Refuses an inline skill whose context carries no {@link ToolCallDispatcher}. Fail-closed: without one, the only
     * way left to run the skill's tools would skip every gate in front of them.
     */
    private static SkillExecutionResult noDispatcher(Skill skill, TokenUsage tokens, Instant startTime) {
        final String message = "Skill '" + skill.getName() + "' cannot run: no tool call dispatcher is bound to its"
                + " tool context";
        log.warn("{}", message);
        return SkillExecutionResult.failure(message, new IllegalStateException(message),
                buildMetadata(0, tokens, startTime));
    }

    /**
     * Labels the scratch transcript of one skill run.
     *
     * <p>
     * A skill invocation has no session of its own: it runs inside whoever invoked it, and this buffer is node-local
     * scratch space &mdash; never checkpointed, never leased, never snapshotted, discarded when {@code execute}
     * returns. {@link TranscriptBuffer} is keyed on {@link SessionId} by design, so the run's {@link ExecutionId}
     * supplies the label; the executor no longer invents an identity of its own.
     *
     * <p>
     * What this replaced was a {@code new SessionId(UUID.randomUUID().toString())} minted here. That id was a lie in
     * two directions at once: a log line quoting it was indistinguishable from one naming a real user session, and
     * nothing in the type system could object, because a fabricated session id and a genuine one are the same type.
     *
     * @param executionId
     *            the correlation id of this run (must not be null)
     * @return the label for this run's scratch transcript (never null)
     */
    private static SessionId scratchTranscriptLabel(ExecutionId executionId) {
        return SessionId.of(executionId.value());
    }

    private static SkillExecutionMetadata buildMetadata(int iterationCount, TokenUsage tokens, Instant startTime) {
        final Instant endTime = Instant.now();
        return SkillExecutionMetadata.builder().iterationCount(iterationCount).tokenUsage(tokens)
                .timestamps(startTime, endTime).build();
    }

    /**
     * Renders the body again in the fork's environment when the fork is placed elsewhere (EE-81): the same render
     * context with the skill staged where the fork runs. Only a body that names {@code ${AIMON_SKILL_DIR}} needs it.
     *
     * @return the renderer, or null when the body reads the same in every environment
     */
    private ForkGoalRenderer forkGoalRenderer(Skill skill, String rawArguments, SkillExecutionRequest request) {
        if (!SkillRenderContextAccess.rendersSkillDir(skill)) {
            return null;
        }
        final RenderContext spawnerContext = request.getRenderContext();
        return forkEnvironment -> renderer.render(skill, rawArguments, spawnerContext.toBuilder()
                .skillBaseDir(forkEnvironment.stage(skill.getStagedResource().orElseThrow())).build());
    }

    /**
     * Delegates a fork-mode skill invocation to the configured {@link SkillForkExecutor} and translates the resulting
     * {@link SkillForkOutcome} into a {@link SkillExecutionResult}.
     *
     * <p>
     * Prefers a per-execution {@link SkillForkExecutor} carried in {@code toolContext} under
     * {@link ToolContextKeys#SKILL_FORK_EXECUTOR_KEY} (set by the user-slash path so it can resolve a
     * {@link at.aimon.core.skill.fork.SubagentBackedSkillForkExecutor SubagentBackedSkillForkExecutor} from the
     * live {@code OrcaAgentRuntime}); falls back to the constructor-injected executor otherwise.
     *
     * <p>
     * The skill's own hooks are activated around the fork by the {@link at.aimon.core.skill.hook.SkillHookActivator}
     * carried under {@link ToolContextKeys#SKILL_HOOK_ACTIVATOR_KEY} — the activator {@code SkillTool} is given on the
     * model's path — and the registry its scope hands out reaches the fork, so a fork-mode skill's guards hold however
     * the skill was invoked (EE-68). Without that key nothing is activated, which is what every caller got before.
     *
     * <p>
     * Token usage is reported as zero — the forked subagent owns its own token accounting, which is propagated through
     * its execution attribution rather than aggregated into the parent skill's metadata.
     *
     * @param forkGoal
     *            renders the body in the fork's environment, or null when the body reads the same everywhere
     */
    private SkillExecutionResult executeFork(Skill skill, String renderedBody, ForkGoalRenderer forkGoal,
            ToolContext toolContext, Instant startTime, TokenUsage accumulatedTokens) {
        final SkillForkExecutor effectiveForkExecutor = toolContext.get(ToolContextKeys.SKILL_FORK_EXECUTOR_KEY)
                .orElse(forkExecutor);
        final SkillForkOutcome outcome;
        try (SkillHookScope hookScope = toolContext.get(ToolContextKeys.SKILL_HOOK_ACTIVATOR_KEY).orElse(NO_HOOKS)
                .activate(skill, toolContext)) {
            final ToolContext forkContext = hookScope.hookRegistry()
                    .map(registry -> HookRegistryAccess.withHookRegistry(toolContext, registry)).orElse(toolContext);
            outcome = forkGoal == null
                    ? effectiveForkExecutor.fork(skill, renderedBody, forkContext)
                    : effectiveForkExecutor.fork(skill, renderedBody, forkGoal, forkContext);
        }
        final SkillExecutionMetadata metadata = buildMetadata(0, accumulatedTokens, startTime);
        if (outcome.isTruncated()) {
            // The fork's answer was cut at max_tokens and already ends in the marker; hand the fact on as well.
            return SkillExecutionResult.truncated(outcome.getFinalAnswer().orElse(""), metadata);
        }
        if (outcome.isSuccess()) {
            return SkillExecutionResult.success(outcome.getFinalAnswer().orElse(""), metadata);
        }
        final String message = String.format("Skill fork failed for '%s': %s", skill.getName(),
                outcome.getErrorMessage().orElse("(no message)"));
        return SkillExecutionResult.failure(message, new IllegalStateException(message), metadata);
    }

    /**
     * The refusal when a skill's allow-list and its caller's admit nothing in common.
     *
     * <p>
     * An empty list reads as <em>unrestricted</em> everywhere in {@code at.aimon.core.agent.tool.permission}, so
     * carrying on with the empty intersection would invert the strictest possible pairing into the loosest — the
     * reason {@link AllowedTools#intersect} answers with an {@link Optional} rather than a list. The message names
     * both sides, because the mismatch is a configuration error and fixing it means seeing them together.
     */
    private SkillExecutionResult disjointAllowLists(Skill skill, List<AllowedTool> callerAllowed,
            List<AllowedTool> declaredTools, TokenUsage accumulatedTokens, Instant startTime) {
        final String message = String
                .format("Skill '%s' cannot run: its allowed-tools and the caller's have nothing in common "
                        + "(caller allows %s, skill allows %s)", skill.getName(), callerAllowed, declaredTools);
        return SkillExecutionResult.failure(message, new IllegalStateException(message),
                buildMetadata(0, accumulatedTokens, startTime));
    }

    /**
     * The {@code ITERATION} and {@code TOOL} spans of one slash-skill execution (register TC-23), modelled on the
     * fork's {@code IterationTrace}.
     *
     * <p>
     * Each LLM call of the loop opens an {@code ITERATION} span under the span the caller's
     * {@link ToolContextKeys#LLM_CALL_METADATA_KEY} names — the COMMAND span on the user-slash path — carrying
     * {@code iteration}, {@code invokerType=MAIN_AGENT} (a slash skill runs inside the main turn; no new
     * {@link InvokerType}) and {@code skill=<name>}. The call carries that span's position only, and each tool call of
     * the iteration opens a {@code TOOL} span under it. Every span operation is fail-safe ({@link Spans}), so a tracer
     * that throws never fails the skill.
     *
     * <p>
     * {@link #OFF} stands in when the caller is untraced (no tracer, or metadata that names no span): every method is
     * then a no-op and nothing is allocated. Used by the loop's thread only.
     */
    private static final class SkillIterationTrace {
        /** The untraced instance: opens nothing, allocates nothing. */
        private static final SkillIterationTrace OFF = new SkillIterationTrace(null, null, null, null);

        private final Tracer tracer;
        private final LlmCallMetadata parentMetadata;
        private final TracePayloadPolicy payloadPolicy;
        private final String skill;
        /** The open iteration span, or {@code null} before the first or when the parent named none. */
        private Tracer.Span span;
        /** The open iteration's metadata, naming {@link #span}; {@code null} with it. */
        private LlmCallMetadata metadata;

        private SkillIterationTrace(Tracer tracer, LlmCallMetadata parentMetadata, TracePayloadPolicy payloadPolicy,
                String skill) {
            this.tracer = tracer;
            this.parentMetadata = parentMetadata;
            this.payloadPolicy = payloadPolicy;
            this.skill = skill;
        }

        /** Returns the trace of a skill execution under {@code callerContext}, or {@link #OFF} when it is untraced. */
        private static SkillIterationTrace of(ToolContext callerContext, Skill skill) {
            final Optional<Tracer> tracer = callerContext.get(ToolContextKeys.TRACER);
            final Optional<LlmCallMetadata> parent = callerContext.get(ToolContextKeys.LLM_CALL_METADATA_KEY);
            if (tracer.isEmpty() || parent.isEmpty() || Spans.traceCarrier(parent.get()).isEmpty()) {
                return OFF;
            }
            return new SkillIterationTrace(tracer.get(), parent.get(),
                    callerContext.get(ToolContextKeys.TRACE_PAYLOAD_POLICY).orElse(TracePayloadPolicy.summaryOnly()),
                    skill.getName());
        }

        /**
         * Closes the open iteration span and opens the next, annotated with why {@code ExecuteCode} was left out of
         * {@code offerContext}'s offer, if it was.
         */
        private void next(int iteration, ToolOfferContext offerContext) {
            if (tracer == null) {
                return;
            }
            close();
            span = Spans.startChildOf(tracer, parentMetadata, SpanType.ITERATION, "iteration#" + iteration, null)
                    .orElse(null);
            if (span == null) {
                return;
            }
            Spans.setAttributeSafely(span, "iteration", String.valueOf(iteration));
            Spans.setAttributeSafely(span, "invokerType", InvokerType.MAIN_AGENT.name());
            Spans.setAttributeSafely(span, "skill", skill);
            CodeSpanAttributes.annotateIteration(span, offerContext);
            metadata = Spans.enrichSafely(span, parentMetadata);
        }

        /** The metadata the iteration's LLM call carries: the span carrier only, or empty when untraced. */
        private LlmCallMetadata llmCarrier() {
            return metadata == null
                    ? LlmCallMetadata.empty()
                    : Spans.traceCarrier(metadata).orElse(LlmCallMetadata.empty());
        }

        /** Points the calls' context at the open iteration, so their TOOL spans nest under it, not the COMMAND span. */
        private void putIterationMetadata(ToolContext.Builder builder) {
            if (metadata != null) {
                builder.put(ToolContextKeys.LLM_CALL_METADATA_KEY, metadata);
            }
        }

        /** Runs one call, under a {@code TOOL} span of its own when the iteration is traced. */
        private ToolUseResult dispatchTraced(ToolCallDispatcher dispatcher, ToolCallOrigin origin,
                ToolContext skillContext, ToolUse toolUse, int iterationCount) {
            final Tracer.Span toolSpan = metadata == null
                    ? null
                    : ToolCallTracing.open(tracer, skillContext, toolUse, iterationCount, InvokerType.MAIN_AGENT);
            if (toolSpan == null) {
                return ToolDispatchResults.toToolUseResult(dispatcher.dispatch(toolUse, origin, skillContext));
            }
            Spans.setAttributeSafely(toolSpan, "skill", skill);
            final ToolContext callContext = ToolCallTracing.contextUnder(toolSpan, skillContext);
            try {
                final ToolUseResult result = ToolDispatchResults
                        .toToolUseResult(dispatcher.dispatch(toolUse, origin, callContext));
                ToolCallTracing.recordOutcome(toolSpan, result, payloadPolicy);
                return result;
            } catch (RuntimeException | Error e) {
                ToolCallTracing.recordFailure(toolSpan, e, callContext);
                throw e;
            } finally {
                Spans.closeSafely(toolSpan);
            }
        }

        /** Ends the open iteration in error: max-iterations, a stall or a reached quota. */
        private void error(String message) {
            if (span != null) {
                Spans.errorSafely(span, message);
            }
        }

        /** Ends the open iteration in error: an exception unwound the loop. */
        private void error(Throwable failure) {
            if (span != null) {
                Spans.errorSafely(span, failure);
            }
        }

        private void close() {
            if (span != null) {
                Spans.closeSafely(span);
                span = null;
                metadata = null;
            }
        }
    }
}
