package at.aimon.core.tools.bash;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.aimon.core.agent.interrupt.CancellationSignal;
import at.aimon.core.agent.interrupt.InterruptBehavior;
import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.tool.AbstractTool;
import at.aimon.core.agent.tool.DataReach;
import at.aimon.core.agent.tool.InterruptAccess;
import at.aimon.core.agent.tool.ToolCategories;
import at.aimon.core.agent.tool.ToolContext;
import at.aimon.core.agent.tool.ToolInput;
import at.aimon.core.agent.tool.ToolResult;
import at.aimon.core.agent.tool.permission.PermissionSubject;
import at.aimon.core.agent.tool.permission.ToolPattern;
import at.aimon.core.agent.tool.permission.ToolPermissionSubjectAware;
import at.aimon.core.environment.ExecutionEnvironment;
import at.aimon.core.environment.UnavailableExecutionEnvironment;
import at.aimon.core.environment.exception.ExecutionEnvironmentUnavailableException;
import at.aimon.core.shell.ExecutionOptions;
import at.aimon.core.shell.ShellCancellation;
import at.aimon.core.shell.ShellCancellationSource;
import at.aimon.core.shell.ShellCommandResult;
import at.aimon.core.shell.ShellFeature;
import at.aimon.core.shell.VirtualShell;
import at.aimon.core.shell.exception.ShellCancelledException;
import at.aimon.core.shell.exception.ShellExecutionException;
import at.aimon.core.shell.exception.ShellTimeoutException;
import at.aimon.core.tools.BackgroundTaskOwner;
import at.aimon.core.tools.EnvironmentNotices;
import at.aimon.core.tools.ExecutionEnvironmentAccess;

/**
 * Tool for executing bash commands in a shell environment.
 *
 * <p>
 * This tools executes shell commands with timeout control and output management. It supports various terminal
 * operations including git, build tools, package managers, and system commands.
 *
 * <p>
 * Key features:
 *
 * <ul>
 * <li>Command execution with configurable timeout
 * <li>Output truncation at 30,000 characters
 * <li>Exit code reporting
 * <li>Stderr and stdout capture
 * </ul>
 *
 * <p>
 * <strong>CRITICAL</strong>: This tools is for terminal operations ONLY. DO NOT use it for file operations - use
 * specialized tools instead:
 *
 * <ul>
 * <li>Use Glob for finding files (not find/ls)
 * <li>Use Grep for searching content (not grep/rg)
 * <li>Use Read for reading files (not cat/head/tail)
 * <li>Use Edit for editing files (not sed/awk)
 * <li>Use Write for writing files (not echo/cat)
 * </ul>
 *
 * <p>
 * Thread-safe: {@link VirtualShell} implementations are required to be thread-safe, and this tool keeps no
 * per-execution state of its own.
 *
 * <p>
 * <b>Process teardown belongs to the shell.</b> This tool does not wrap the foreground call in a future — it blocks
 * directly in {@link VirtualShell#execute(at.aimon.core.shell.ShellCommand, ExecutionOptions)}, which honours the
 * timeout in {@link ExecutionOptions} and kills the process (and its descendants) when the deadline passes or the
 * calling thread is interrupted. That is what makes {@link InterruptBehavior#THREAD_INTERRUPT} mean something here: the
 * interrupt no longer only wakes a waiter while the command keeps running.
 *
 * <p>
 * <b>The stop is sent twice, on purpose.</b> Reacting to a thread interrupt is something {@code LocalShell} does, not
 * something the shell contract promises: a remote shell's blocking call may not notice the interrupt, and where it does
 * the remote command keeps running. So a foreground call also carries a {@link ShellCancellation} that is tripped by
 * the execution's own signal ({@link InterruptAccess#signalOf(ToolContext)}) — the stop a shell declares it honours
 * with {@link ShellFeature#CANCELLATION}, and the one a background command is stopped with. Whichever of the two ends
 * the command, the model reads the same result.
 *
 * <p>
 * Example usage:
 *
 * <pre>
 * {
 *     &#64;code
 *     BashTool bashTool = new BashTool();
 *     // the shell comes from the execution's environment, read on every call
 *     ToolContext context = ToolContext.builder().put(ToolContextKeys.EXECUTION_ENVIRONMENT, env).build();
 *
 *     // Execute git command
 *     ToolInput gitInput = ToolInput.of(Map.of("command", "git status", "description", "Check git status"));
 *     ToolResult result = bashTool.execute(gitInput, context);
 *
 *     // Execute build command with custom timeout
 *     ToolInput buildInput = ToolInput
 *             .of(Map.of("command", "./gradlew build", "description", "Build project with Gradle", "timeout", 300000));
 *     ToolResult buildResult = bashTool.execute(buildInput, context);
 * }
 * </pre>
 */
public class BashTool extends AbstractTool implements ToolPermissionSubjectAware, AutoCloseable {
    public static final String TOOL_NAME = "Bash";
    private static final Logger log = LoggerFactory.getLogger(BashTool.class);
    private static final int DEFAULT_TIMEOUT_MS = 120_000; // 2 minutes
    private static final int MAX_TIMEOUT_MS = 600_000; // 10 minutes
    private static final int MAX_OUTPUT_LENGTH = 30_000; // 30,000 characters
    private static final int MAX_COMMAND_LENGTH = 32_768; // 32 KB

    /**
     * Lower bound on the effective timeout.
     *
     * <p>
     * Required, not cosmetic. The shell reads a zero or negative {@link Duration} as "wait forever"
     * ({@code LocalShell} falls through to a bare {@code waitFor()}), so clamping only at the top would let
     * {@code timeout: 0} — which the old thread wrapper turned into an immediate abort — become an unkillable command.
     * The schema advertises the same floor as a {@code minimum}: the clamp is the defence, the schema is the
     * information the model gets.
     */
    private static final int MIN_TIMEOUT_MS = 1_000;

    /**
     * Default ceiling for background commands, deliberately far above {@link #MAX_TIMEOUT_MS}. The execution's
     * environment replaces it when it states its own ({@link ExecutionEnvironment#backgroundCommandTimeout()}).
     *
     * <p>
     * Background execution exists for work that outlives a foreground turn, so it cannot share the 10-minute cap. It
     * cannot be unbounded either: passing no timeout would reintroduce the very leak this tool was changed to fix.
     * {@code KillShell} stops a command the model remembers; the ceiling is for the one it forgets, and for shells
     * that cannot stop a command at all. A day is effectively unlimited while still guaranteeing the shell eventually
     * reaps the process.
     */
    private static final long BACKGROUND_TIMEOUT_MS = Duration.ofHours(24).toMillis();

    /** Cap on bytes the shell captures per stream, mirroring the 30k-character output cap this tool applies. */
    private static final long MAX_CAPTURE_BYTES = 1_000_000L;

    /**
     * Told to the model when the shell stopped capturing at {@link #MAX_CAPTURE_BYTES}.
     *
     * <p>
     * Distinct from the 30,000-character cut in {@link #renderOutput(String)}, and both can appear on one result: the
     * cut says the model is not being shown everything the shell captured, this says the shell never captured
     * everything the command printed. Only the second is unrecoverable, which is why it is worded as it is rather than
     * as a byte count the model cannot act on.
     *
     * <p>
     * Shared with {@link BashOutputTool} on purpose — the same condition should read the same way whether the command
     * ran in the foreground or was collected later. This tool owns the wording because this tool sets the cap, for
     * both paths.
     */
    static final String CAPTURE_TRUNCATION_NOTICE = "[Output truncated: the shell reached its capture limit, "
            + "so some output was discarded and is not recoverable]";

    /**
     * Prefix of each {@link ShellCommandResult#notices() environment notice} line placed before the output. The same
     * string the core uses for the environment's own queued notices, so both channels read alike.
     */
    static final String ENVIRONMENT_NOTICE_PREFIX = EnvironmentNotices.PREFIX;

    private final BackgroundBashManager backgroundManager;

    /**
     * Creates a new BashTool without background execution support.
     *
     * <p>
     * The tools is configured with the following schema:
     *
     * <ul>
     * <li>Name: "Bash"
     * <li>Required parameter: "command" (string) - The bash command to execute
     * <li>Optional parameters: description, timeout, run_in_background
     * </ul>
     */
    public BashTool() {
        this(null);
    }

    /**
     * Creates a new BashTool with optional background execution support.
     *
     * <p>
     * The tool holds no shell. Each call runs in the shell of the execution's environment
     * ({@code ToolContextKeys.EXECUTION_ENVIRONMENT}); a background command captures that shell when it starts and
     * keeps it for its whole run (background-commands design §2). The shell is <b>borrowed</b> — its provider
     * owns and closes it — so this tool never closes it. It holds no thread pool either: a background command runs
     * on the manager's threads, because the command may outlive the runtime this tool instance was registered in.
     *
     * @param backgroundManager
     *            The manager for background tasks, or null to disable background execution
     */
    public BashTool(BackgroundBashManager backgroundManager) {
        super(TOOL_NAME, "Executes bash commands in a shell environment. "
                + "CRITICAL: This tools is for terminal operations like git, npm, docker, etc. "
                + "DO NOT use it for file operations. "
                + "Use Glob for finding files, Grep for searching content, Read for reading files, "
                + "Edit for editing files, and Write for writing files. "
                + "Provides timeout control (default 120s, max 600s) and output truncation at 30,000 characters.",
                ToolCategories.EXECUTION, createInputSchema());
        this.backgroundManager = backgroundManager;
    }

    /**
     * Creates the JSON Schema for bash tools input.
     *
     * @return The input schema map
     */
    private static Map<String, Object> createInputSchema() {
        return Map.ofEntries(Map.entry("type", "object"), Map.entry("additionalProperties", false), Map.entry(
                "properties",
                Map.ofEntries(Map.entry("command", Map.of("type", "string", "description", "The command to execute")),
                        Map.entry("description", Map.of("type", "string", "description",
                                "Clear, concise description of what this command does in 5-10 words, in active voice")),
                        Map.entry("timeout",
                                Map.of("type", "number", "description",
                                        "Optional timeout in milliseconds (min 1000, max 600000)", "minimum",
                                        MIN_TIMEOUT_MS, "maximum", MAX_TIMEOUT_MS)),
                        Map.entry("run_in_background", Map.of("type", "boolean", "description",
                                "Set to true to run this command in the background. "
                                        + "Use BashOutput to read the output later " + "and KillShell to stop it.")))),
                Map.entry("required", List.of("command")));
    }

    /**
     * Executes a bash command with timeout control.
     *
     * <p>
     * The method performs the following operations:
     *
     * <ol>
     * <li>Validates the command parameter
     * <li>Extracts timeout (default 120s, max 600s)
     * <li>Executes the command with timeout
     * <li>Captures stdout and stderr
     * <li>Truncates output if longer than 30,000 characters
     * <li>Returns formatted result with exit code information
     * </ol>
     *
     * @param input
     *            The input parameters containing command and optional parameters
     * @param context
     *            The execution context (currently unused)
     * @return A success result with command output if successful, or an error result if the command fails or parameters
     *         are invalid
     * @throws NullPointerException
     *             if input or context is null
     */
    @Override
    public ToolResult execute(ToolInput input, ToolContext context) {
        Objects.requireNonNull(input, "Input cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");

        try {
            // Extract command parameter
            final String command = input.getRequiredString("command");

            // Validate command
            if (command.trim().isEmpty()) {
                return ToolResult.error("Command cannot be empty");
            }
            if (command.length() > MAX_COMMAND_LENGTH) {
                return ToolResult.error("Command exceeds maximum length of " + MAX_COMMAND_LENGTH + " characters");
            }

            log.debug("Executing bash command: {}", command);

            // Extract optional parameters. The floor matters as much as the ceiling now that the shell owns the
            // waiting: it reads a non-positive timeout as "wait forever" (see MIN_TIMEOUT_MS).
            final int rawTimeout = input.getInteger("timeout", DEFAULT_TIMEOUT_MS);
            final int timeout = Math.min(Math.max(rawTimeout, MIN_TIMEOUT_MS), MAX_TIMEOUT_MS);
            final boolean runInBackground = input.getBoolean("run_in_background", false);

            final ExecutionEnvironment environment;
            try {
                environment = ExecutionEnvironmentAccess.require(context);
            } catch (IllegalStateException e) {
                log.warn("No execution environment: {}", e.getMessage());
                return ToolResult.error(e.getMessage());
            }
            final VirtualShell shell = environment.shell();

            // Handle background execution
            if (runInBackground) {
                if (backgroundManager == null) {
                    return ToolResult
                            .error("Background execution is not supported. BackgroundBashManager was not provided.");
                }
                // Checked here because the background path defers the shell call: without it an unavailable
                // environment would be reported as "Background task started" and fail only when polled. The
                // foreground path needs no check — its shell call throws right away.
                if (environment instanceof UnavailableExecutionEnvironment unavailable) {
                    log.warn("Execution environment unavailable: {}", unavailable.message());
                    return ToolResult.error(unavailable.message());
                }
                return executeInBackground(environment, shell, command, context);
            }

            // Execute the command. No future wrapper: the shell enforces the timeout and destroys the process tree,
            // so the tool thread simply blocks here. The executor's pre-registered Thread.interrupt() terminator
            // (see getInterruptBehavior below) unblocks the shell's waitFor, which then kills the process on its way
            // out — under the old wrapper an interrupt woke this thread but left the command running.
            //
            // The same stop also goes out on the command's own cancellation signal, for a shell whose blocking call
            // does not answer a thread interrupt. The coordinator trips the execution's signal before it interrupts
            // any thread, so a shell that honours both usually ends through this one; both ends are reported alike.
            // The listener lives exactly as long as the shell call: the execution's signal outlives this command, and
            // a later interrupt must find nothing of it.
            final CancellationSignal signal = InterruptAccess.signalOf(context);
            final ShellCancellationSource stop = ShellCancellationSource.create();
            final CancellationSignal.Registration stopOnInterrupt = signal.onCancel(stop::cancel);
            final ShellCommandResult result;
            try {
                result = shell.execute(() -> command, foregroundOptions(timeout, stop.token()));
            } catch (ShellCancelledException e) {
                // Only the execution's signal trips this command's cancellation, so this is the interrupt arriving by
                // the other road. Same result as the thread-interrupt branch below, down to the wording.
                log.warn("Bash command execution was interrupted");
                return interruptedResult(signal);
            } catch (ShellTimeoutException e) {
                log.warn("Bash command timed out after {}ms", timeout);
                // Whatever the command printed before the shell killed it is the only diagnostic there will ever be,
                // and the exception already carries it. The adapter this tool replaced threw it away, which made a
                // build that hung on step 9 of 10 indistinguishable from one that never started.
                return ToolResult.error(renderNotices(e.notices()) + renderBody(mergeStreams(e.stdout(), e.stderr()),
                        "[timed out after " + timeout + "ms]", e.outputTruncated()));
            } catch (ExecutionEnvironmentUnavailableException e) {
                log.warn("Execution environment unavailable: {}", e.getMessage());
                return ToolResult.error(e.getMessage());
            } catch (ShellExecutionException e) {
                if (e.getCause() instanceof InterruptedException) {
                    // The shell restores the interrupt flag before throwing; report the reason from the signal.
                    log.warn("Bash command execution was interrupted");
                    return interruptedResult(InterruptAccess.signalOf(context));
                }
                log.warn("Bash command failed to execute: {}", e.getMessage());
                // The one outcome with no exit status to report: the command never ran, so there is no output to
                // carry either. Everything else goes through renderBody.
                return ToolResult.error(renderNotices(e.notices()) + "Command failed: " + e.getMessage());
            } finally {
                stopOnInterrupt.remove();
            }

            // An exit code is a value, not an exception. The shell reports every code — including 0 — the same way,
            // and this is the only place that decides what a code means to the model.
            final String body = renderNotices(result.notices()) + renderBody(
                    mergeStreams(result.stdout(), result.stderr()),
                    result.isSuccess() ? null : "[exit code: " + result.exitCode() + "]", result.outputTruncated());

            if (result.isFailure()) {
                log.warn("Bash command exited with code {}", result.exitCode());
                return ToolResult.error(body);
            }

            log.debug("Bash command completed successfully");
            return ToolResult.success(body);

        } catch (IllegalArgumentException e) {
            log.warn("Invalid parameter: {}", e.getMessage());
            return ToolResult.error("Invalid parameter: " + e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error executing bash command", e);
            return ToolResult.error("Unexpected error: " + e.getMessage());
        }
    }

    /**
     * Executes a command in the background.
     *
     * <p>
     * The shell is captured here, when the task starts, and the running command keeps it: the task may outlive the
     * execution that started it — and the runtime — and the shell's lifetime is its provider's, not the execution's
     * (background-commands design §2). The manager runs the command and owns the task, recorded under the owner it was
     * started for ({@link BackgroundTaskOwner#of(ToolContext)}).
     *
     * @param environment
     *            The execution environment, asked for its background ceiling
     * @param shell
     *            The execution environment's shell
     * @param command
     *            The command to execute
     * @param context
     *            The execution context, read for the task's owner
     * @return A ToolResult with the task ID
     */
    private ToolResult executeInBackground(ExecutionEnvironment environment, VirtualShell shell, String command,
            ToolContext context) {
        final Optional<Duration> ceiling = backgroundCeiling(environment);
        final long timeoutMs = ceiling.map(BashTool::saturatedMillis).orElse(BACKGROUND_TIMEOUT_MS);
        final BackgroundTaskOwner owner = BackgroundTaskOwner.of(context);

        final BackgroundBashTask task;
        try {
            task = backgroundManager.start(owner, command, shell, backgroundOptions(timeoutMs));
        } catch (RuntimeException e) {
            // The task list is closed, or its store could not record the task. Either way no command was started.
            log.warn("Background command was not started: {}", e.getMessage());
            return ToolResult.error("Background command was not started: " + e.getMessage());
        }
        final String taskId = task.getTaskId();

        final StringBuilder started = new StringBuilder("Background task started with ID: ").append(taskId).append('\n')
                .append("Command: ").append(command).append("\n\n").append("Use BashOutput(taskId=\"").append(taskId)
                .append("\") to check progress and retrieve output.");
        final boolean stoppable = shell.supports(ShellFeature.CANCELLATION);
        if (stoppable) {
            started.append('\n').append("Use ").append(KillShellTool.TOOL_NAME).append("(taskId=\"").append(taskId)
                    .append("\") to stop it.");
        }
        // Said only when it is news: the default ceiling is a day, which no model plans around. A ceiling the
        // environment chose, or a command nothing can stop early, is something it should know before it relies on
        // the command still being there — or on being able to end it.
        if (ceiling.isPresent() || !stoppable) {
            started.append('\n');
            if (!stoppable) {
                started.append("This environment's shell cannot stop a running command: it runs until it ends");
                started.append(" or is stopped at its limit of ").append(describe(timeoutMs)).append('.');
            } else {
                started.append("The environment stops it after ").append(describe(timeoutMs))
                        .append(" if it is still running.");
            }
        }
        return ToolResult.success(started.toString());
    }

    /**
     * Reads the environment's ceiling for background commands.
     *
     * <p>
     * A zero or negative value is refused, not passed on: the shell reads it as "wait forever", which is the opposite
     * of what a ceiling is for. The floor is the foreground one, for the same reason it exists there.
     *
     * @param environment
     *            the execution environment
     * @return the ceiling the environment sets, or empty to use {@link #BACKGROUND_TIMEOUT_MS}
     */
    private static Optional<Duration> backgroundCeiling(ExecutionEnvironment environment) {
        final Optional<Duration> stated = environment.backgroundCommandTimeout();
        if (stated.isEmpty()) {
            return Optional.empty();
        }
        final Duration ceiling = stated.get();
        if (ceiling.isZero() || ceiling.isNegative()) {
            log.warn("Ignoring the execution environment's background command timeout {}: it is not positive."
                    + " Using the default of {}ms.", ceiling, BACKGROUND_TIMEOUT_MS);
            return Optional.empty();
        }
        return Optional.of(Duration.ofMillis(Math.max(saturatedMillis(ceiling), MIN_TIMEOUT_MS)));
    }

    /** A duration too long to count in milliseconds is, for a timeout, simply the longest one there is. */
    private static long saturatedMillis(Duration duration) {
        try {
            return duration.toMillis();
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    /** {@link #describe(Duration)} for a ceiling held in milliseconds. */
    static String describe(long timeoutMs) {
        return describe(Duration.ofMillis(timeoutMs));
    }

    /** Renders a ceiling the way the model reads it: whole seconds, with larger units when they divide evenly. */
    static String describe(Duration duration) {
        if (duration.toSecondsPart() == 0 && duration.toMillisPart() == 0) {
            if (duration.toMinutesPart() == 0) {
                return duration.toHours() + (duration.toHours() == 1 ? " hour" : " hours");
            }
            return duration.toMinutes() + (duration.toMinutes() == 1 ? " minute" : " minutes");
        }
        final long seconds = Math.max(1, duration.toSeconds());
        return seconds + (seconds == 1 ? " second" : " seconds");
    }

    /**
     * Builds the options for one foreground call.
     *
     * <p>
     * Built per call, never cached in a field: holding a single instance is what silently dropped the caller's
     * {@code timeout} before, since the value is only known once the input is read.
     *
     * @param timeoutMs
     *            the already-clamped timeout in milliseconds
     * @param cancellation
     *            the signal that stops this command; a shell that does not declare
     *            {@link ShellFeature#CANCELLATION} ignores it
     * @return the execution options
     */
    private static ExecutionOptions foregroundOptions(long timeoutMs, ShellCancellation cancellation) {
        return ExecutionOptions.builder().timeout(Duration.ofMillis(timeoutMs)).maxCaptureBytes(MAX_CAPTURE_BYTES)
                .redirectErrorStream(true).charset(StandardCharsets.UTF_8).cancellation(cancellation).build();
    }

    /**
     * Builds the options for one background call.
     *
     * <p>
     * Identical to {@link #foregroundOptions(long, ShellCancellation)} except for the timeout, which is the whole
     * point: a background command must not inherit the foreground ceiling, and must not run without one either — and
     * for {@link ExecutionOptions#isBackground()}, which tells a shell with a persistent session not to let this
     * command hold it. The cancellation signal is not set here: the manager adds one per task when the shell can
     * honour it, and it is the task's, not the execution's — a background command outlives the execution that
     * started it, so that execution's interrupt must not stop it.
     *
     * @param timeoutMs
     *            the ceiling in milliseconds — the environment's, or the default
     * @return the execution options
     */
    private static ExecutionOptions backgroundOptions(long timeoutMs) {
        return foregroundOptions(timeoutMs, ShellCancellation.none()).toBuilder().background(true).build();
    }

    /**
     * Renders the environment's notices as {@code [environment] ...} lines placed before the command's output. They
     * are never mixed into the output itself: stderr is what the command printed, and the model reads it as the
     * command's own errors. Shared with {@link BashOutputTool} so a background command's notices read the same.
     *
     * @param notices
     *            the notices of the result
     * @return the rendered lines, each ending in a newline, or an empty string
     */
    static String renderNotices(List<String> notices) {
        if (notices.isEmpty()) {
            return "";
        }
        final StringBuilder sb = new StringBuilder();
        for (String notice : notices) {
            sb.append(ENVIRONMENT_NOTICE_PREFIX).append(notice).append('\n');
        }
        return sb.toString();
    }

    /**
     * Merges stdout and stderr into the single stream the model sees.
     *
     * <p>
     * With {@code redirectErrorStream(true)} the shell already folds stderr into stdout and leaves
     * {@link ShellCommandResult#stderr()} empty, so the append below is a fallback for shells that do not honour the
     * flag rather than the normal path.
     *
     * <p>
     * Takes the two streams rather than a {@link ShellCommandResult} because the timeout path has no result — it has a
     * {@link ShellTimeoutException} carrying the same two strings, and it must render them the same way.
     *
     * @param stdout
     *            the captured standard output
     * @param stderr
     *            the captured standard error
     * @return the merged output
     */
    private static String mergeStreams(String stdout, String stderr) {
        if (stderr.isEmpty()) {
            return stdout;
        }
        return stdout.isEmpty() ? stderr : stdout + '\n' + stderr;
    }

    /**
     * Assembles the one text body the model sees for a command that reached the shell.
     *
     * <p>
     * Every such outcome funnels through here — success, non-zero exit, timeout. Letting each call site build its own
     * string is what produced {@code "Command failed: Command failed with exit code 3: ..."} and what left truncation
     * applying to successful commands only.
     *
     * <p>
     * <b>Order is load-bearing.</b> The 30,000-character cut happens first and the markers are appended after it.
     * Appending first would place {@code [exit code: N]} inside the region the cut removes, so precisely the failures
     * with the most output — the ones whose status matters most — would lose it.
     *
     * @param output
     *            the merged output, possibly partial
     * @param marker
     *            the bracketed status marker to append, or null when the command succeeded
     * @param captureTruncated
     *            whether the shell stopped capturing at its byte cap
     * @return the assembled body
     */
    private static String renderBody(String output, String marker, boolean captureTruncated) {
        final StringBuilder body = new StringBuilder(renderOutput(output));
        if (marker != null) {
            appendOnItsOwnLine(body, marker);
        }
        if (captureTruncated) {
            appendOnItsOwnLine(body, CAPTURE_TRUNCATION_NOTICE);
        }
        return body.toString();
    }

    /**
     * Appends a marker so that it starts a line, without inventing blank lines.
     *
     * <p>
     * Command output usually already ends in a newline and sometimes there is no output at all — {@code grep} with no
     * match being the everyday case. Appending {@code "\n" + marker} unconditionally would answer that command with a
     * body that opens on an empty line.
     *
     * @param body
     *            the body being assembled
     * @param marker
     *            the marker to append
     */
    private static void appendOnItsOwnLine(StringBuilder body, String marker) {
        if (body.length() > 0 && body.charAt(body.length() - 1) != '\n') {
            body.append('\n');
        }
        body.append(marker);
    }

    /**
     * Truncates output to the maximum length, appending a notice when anything was dropped.
     *
     * @param output
     *            The output to render
     * @return The output, truncated and annotated if it exceeded the cap
     */
    private static String renderOutput(String output) {
        if (output.length() <= MAX_OUTPUT_LENGTH) {
            return output;
        }
        return output.substring(0, MAX_OUTPUT_LENGTH) + "\n\n[Output truncated at 30,000 characters]";
    }

    /**
     * Declares {@link InterruptBehavior#THREAD_INTERRUPT}: the tool thread blocks inside the shell's wait on the
     * process, which is interruptible. The coordinator's pre-registered {@code Thread.interrupt()} terminator is what
     * the framework does for this tool — a shell that reacts to it, as {@code LocalShell} does, destroys the process
     * (and its descendants) and throws, so waking the waiter and killing the command are the same event.
     *
     * <p>
     * It is not the only stop. A foreground call also hands the shell a cancellation signal tripped by the execution's
     * {@link CancellationSignal} (see {@link #execute(ToolInput, ToolContext)}), because the shell contract promises
     * to honour that signal and promises nothing about thread interrupts. The declaration stays
     * {@code THREAD_INTERRUPT} all the same: the interrupt is still what unblocks a shell that knows nothing of
     * cancellation, and this value is also what keeps the tool off the parallel worker pool.
     *
     * <p>
     * There is no registrar-bound terminator. The {@code future.cancel(true)} handle that used to be registered here
     * belonged to the foreground future wrapper; with the wrapper gone there is nothing for it to cancel, and
     * registering one would only claim a teardown path that does not exist. This is a simplification, not a lost
     * capability: cancelling the future never killed the process either. The cancellation signal is not such a
     * handle — it is a listener on the execution's signal, removed when the shell call returns.
     */
    @Override
    public InterruptBehavior getInterruptBehavior() {
        return InterruptBehavior.THREAD_INTERRUPT;
    }

    private ToolResult interruptedResult(CancellationSignal signal) {
        final String reason = signal.getReason().map(InterruptReason::name).orElse("UNKNOWN");
        return ToolResult.error("Bash command interrupted: " + reason);
    }

    /**
     * Names the {@code command} argument as the value a {@code Bash(...)} pattern is matched against.
     *
     * <p>
     * <b>Example allowed patterns:</b>
     *
     * <ul>
     * <li>{@code Bash(git:*)} - Allow all git commands
     * <li>{@code Bash(./gradlew:*)} - Allow all Gradle commands
     * <li>{@code Bash(npm install)} - Allow exactly that command
     * </ul>
     *
     * <p>
     * The subject is a {@link PermissionSubject.Kind#COMMAND}, so {@link ToolPattern} judges it — {@code prefix:*} or
     * an exact match, with shell metacharacters rejected outright so that {@code git log; rm -rf /} cannot ride in on
     * a {@code Bash(git:*)} grant.
     *
     * <p>
     * This replaces the {@code BashToolPermissionRule} that used to do the same job: with the subject named here, the
     * matching itself is the framework's, and this tool no longer has to reach into the permission package to state
     * something as simple as "judge me on my command".
     *
     * @return the command to judge, or empty when the call carries none
     */
    @Override
    public Optional<PermissionSubject> permissionSubject(ToolInput input, ToolContext context) {
        Objects.requireNonNull(input, "Input cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");

        // Read the raw value: ToolInput#getStringOrNull throws on a type mismatch, and this runs before execute(),
        // where nothing would catch it. A non-string command cannot be judged — same answer as a missing one.
        if (!(input.get("command") instanceof String command) || command.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(PermissionSubject.command(command));
    }

    /**
     * Does nothing: this tool holds no resource. Background commands run on the {@link BackgroundBashManager}'s
     * threads, and closing that manager is what ends them. Kept so that code written against the tool that owned a
     * thread pool still compiles.
     */
    @Override
    public void close() {
        // Nothing to release.
    }

    /**
     * Does nothing; see {@link #close()}.
     */
    public void shutdown() {
        // Nothing to release.
    }

    /**
     * A call with {@code run_in_background: true} returns once the command is started, so it detaches. Read as
     * {@code execute} reads it: anything but a boolean {@code true} runs in the foreground or is refused there.
     */
    @Override
    public boolean detachesWork(ToolInput input) {
        Objects.requireNonNull(input, "input must not be null");
        return Boolean.TRUE.equals(input.get("run_in_background"));
    }

    /**
     * Declares {@link DataReach#ENVIRONMENT}: it runs in the execution environment and reaches nothing the environment
     * does not already reach.
     */
    @Override
    public DataReach dataReach() {
        return DataReach.ENVIRONMENT;
    }
}
