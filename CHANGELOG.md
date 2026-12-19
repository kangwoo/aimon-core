# Changelog

All notable AIMON changes are recorded here. The format is loosely based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project follows
semantic versioning at the module level (each `aimon-*` module published to Maven
Central is versioned independently).

## [Unreleased]

### Changed: `claude-sonnet-4-5` is warned about as retired, not deprecated

The vendor retired `claude-sonnet-4-5` on 2026-11-30; a request naming it was measured answering `404 not_found_error` on
2026-12-19. `AnthropicModelLifecycle` now lists it with the retired names, so a deployment that pins it (or one of its
dated snapshots) logs "is retired; requests to it fail with 404 not_found_error" once instead of a retirement date in the
future tense. Still a warning, never a refusal; the capability, context-window and price rows stay. Move to
`claude-sonnet-5-5`, the default since 0.3.4.

### Fixed: the OpenAI transport no longer carries `api-key` across a redirect to another origin

`aimon-llm-openai` sends requests through its own OkHttp transport (so a cancelled call can cut its connection), and that
transport did not copy the SDK adapter's network interceptor that drops credential headers when a redirect leaves the
origin. OkHttp strips only `Authorization` on such a redirect, so an Azure OpenAI key in `api-key` would have followed
it. The transport now drops `Authorization` and `api-key` whenever a redirect changes scheme, host or port, like the
SDK's adapter; same-origin redirects keep both.

### Changed: two OpenAI `reasoningSummary` warnings say "is set on this request"

`reasoningSummaryOffResponsesPath@<model>` and `reasoningSummaryWithResponsesDisabled@<model>` said the summary "is
configured"; the value can come from the client configuration, an agent definition or a subagent's inheritance, so they
now say "is set on this request", like the other divergence reports. Signatures are unchanged.

## [0.3.5] - 2026-12-16

### Added: turns a shutdown cut are continued after a restart or on a peer

A session turn that `SessionRouter.closeGracefully` had to interrupt with `SYSTEM_SHUTDOWN` — still running when the
drain timeout ran out — is continued once the node is back, or by a peer during a rolling deploy. It is continued, not
rewound and resubmitted: the trail stays and a new turn opens with a fixed `<system-reminder key="turn-resume">` notice,
so the model sees which tools already ran. Turns a person interrupted are still retried only by hand. Design:
`docs/design/session/turn-resume.md`.

- **On by default, but only with a ledger.** `SessionSpec.turnResume(TurnResumePolicy)` (default on) and
  `SessionSpec.turnResumeLedger(TurnResumeLedger)`; with the starter `aimon.session.turn-resume.enabled` (default
  `true`), `max-age`, `max-chain`, `max-attempts`, `sweep-interval` and a `TurnResumeLedger` bean. Without a ledger the
  stack builds no resumer and logs one INFO line; the ledger must outlive the process, so use a session backend's:
  `RedisTurnResumeLedger` (keys `{aimon:resume}:*`), `PostgresTurnResumeLedger` (new table `turn_resume_ledger`,
  `V5__turn_resume_ledger.sql`; the unshipped `V5__indexes.sql` is now `V6__indexes.sql`), `MongoTurnResumeLedger` (new
  `turn_resume_ledger` collection with its indexes in `init.js`). The contract is `AbstractTurnResumeLedgerContractTest`
  in `aimon-session-testkit`.
- **Rolling upgrade.** The deploy that introduces this does not resume the turns it cuts: the nodes going down are the
  old build, which writes no ledger entry. During a mixed-version window, an old node that rewrites a session record
  drops its `openTurn` field, and that session is then not resumed (its trail and rewind point stay).
- **Per agent.** New AGENT.md frontmatter key `resume-on-restart` (unquoted boolean, default `true`;
  `AgentMetadata.isResumeOnRestart()`), read at resume time. The camelCase `resumeOnRestart` is refused.
- **Changed for every stack, ledger or not.** The session snapshot carries a new `openTurn` field while a turn is open
  or was interrupted (older builds ignore it). An iteration that runs tools records its calls before running them and
  clears them after, each raising a checkpoint. Every turn now answers a previous turn's unanswered `tool_use` with an
  "Outcome unknown" result before it starts, instead of sending a history the providers refuse. When a shutdown cuts a
  turn, the error results of calls it interrupted are prefixed "Interrupted by server shutdown while running".
- **New API.** `LiveSession.currentInterruptReason()` (default empty); `SessionMetrics` callbacks
  `onTurnResumeRegistered`, `onTurnResumeRegisterFailed`, `onTurnResumeSubmitted`, `onTurnResumeDropped`,
  `onTurnResumeDeferred`, `onTurnResumeSettled` (all default no-ops); `TurnResumeAttributes` names the execution
  attributes a resume turn carries (`aimon.resume.reason`, `aimon.resume.chain`, `aimon.resume.expect`) — a hook
  (`HookContext.getExecutionAttributes()`) or a tool can tell a resume turn by the first. An `AskPromptHandler` cannot:
  it receives only the prompt text, so an interactive one needs its own deadline. Operations guide:
  `docs/features/session/turn-resume-guide.md`.

### Added / Changed: routine steps reference by id and JSON path, tolerate a failure, and refuse background calls

Step references in a scheduled routine fail loudly instead of passing through as text, a step can declare that its
failure does not stop the run, and a call that returns before its work is done can no longer be a step. Design:
`docs/design/scheduling/routine-step-composition.md`.

- **References.** `$step.<index-or-id>.result` names an earlier step by index or by its `id`;
  `${step.<index-or-id>.result<path>}` reads one field of a JSON result (`.name`, `[0]`, `["a.b"]`). A string value that
  is exactly one braced reference keeps the field's JSON type. A step that succeeded with no output stands for `""`.
- **Changed: an unresolvable or malformed reference fails the step** (without calling its tool, without retries).
  Before, it was sent to the tool as the literal `$step.5.result` and the step was recorded as a success. Stored tasks
  with such a reference now fail at that step.
- **Checked at registration.** `ScheduledTaskManager.register` refuses (with `IllegalArgumentException`) a routine whose
  `tool_params` is not a JSON object, whose step ids repeat or are all digits, or whose references are malformed or do
  not point at an earlier step. Startup re-registration does not run these checks.
- **`RoutineStep.continueOnFailure`** (`continue_on_failure` in `schedule_task`). A failure of that step lets the run
  go on; a later step that references it fails in turn. A halt, an interrupt and a usage-quota stop still end the run.
  A run that reaches its end this way is `RoutineResult.isDegraded()`, recorded as the new history status
  **`DEGRADED`**, and announced as `TaskFailedEvent`. A durable history store that maps statuses by name must accept it.
- **New `Tool.detachesWork(ToolInput)`** (default `false`), implemented by `Bash` and `Task` (`run_in_background`),
  `Workflow` and `WorkflowJs` (`mode: background`). A routine refuses such a call before calling the tool, and at
  registration when the bound runtime's tool can be resolved. A tool that wraps another must delegate it.
- **Storage.** `aimon-session-mongodb` writes the step field `continueOnFailure` only when it is `true`; documents
  without it read as `false`.

### Added: a free-text explanation on interrupts

An interrupt can now say why in words, next to its `InterruptReason` — "wrong directory", "deploy freeze". It is for
observability only: it is never sent to the model. Every new interface method is a `default` that drops the detail and
delegates, so implementations outside this repository keep interrupting and only report no detail. Design:
`docs/design/agent-execution/interrupt.md` §3.1.

- **Where to give it.** `InterruptCoordinator.requestInterrupt(reason, detail)`, `LiveSession.interrupt(reason, detail)`
  and `interrupt(turnId, reason, detail)`, `SessionRouter.interrupt(sessionId[, turnId], reason, detail)`, and
  `AimonSessions.interrupt(sessionId, turnId, reason, detail)`.
- **Where it shows up.** `CancellationSignal.getDetail()`, the interrupted execution's log line, and two new optional
  fields on the terminal `ExecutionCompleted` event: `getInterruptReason()` and `getInterruptDetail()`. The reason was
  not on that event before either.
- **Normalised, never refused.** Control characters, Unicode line/paragraph separators, invisible format characters
  (bidi overrides, zero-width, U+E0000 tag characters) and unpaired surrogates become spaces; surrounding whitespace is stripped; blank means none; anything over 500
  UTF-16 units is cut with an ellipsis (`InterruptDetail.normalize`, idempotent). It is applied wherever a detail
  enters, including the `ExecutionCompleted` builder, so a relayed event is bounded too. Like the reason, only the
  interrupt that trips the execution keeps its detail.
- **`ExecutionCompleted.Builder` rejects a detail without a reason** (`IllegalArgumentException`). A blank detail counts
  as none.
- **Wrappers must forward it.** The defaults drop the detail, so a decorator over `LiveSession`, `SessionRouter`,
  `InterruptCoordinator` or `AimonSessions` has to override the new overloads to pass it on. `LeasedLiveSession` does.
  The testkit's `RecordingTestSession` records it (`recordedInterruptDetails()`), and now records turn-addressed
  interrupts too instead of ignoring them.
- **Mockito users.** Untyped matchers are now ambiguous: `SessionRouter.interrupt(any(), any(), any())` matches both
  `(SessionId, InterruptReason, String)` and `(SessionId, TurnId, InterruptReason)`, and `LiveSession.interrupt(any(),
  any())` matches both `(InterruptReason, String)` and `(TurnId, InterruptReason)`; type the matchers. Mocks do not run
  default methods, so a mocked `LiveSession` behind `DefaultSessionRouter` and a mocked `SessionRouter` behind
  `DefaultAimonSessions` are now called through the detail overloads, as is a mocked `InterruptCoordinator` behind
  `DefaultLiveSession` (`requestInterrupt(reason, detail)`): verify the detail overload with `null` instead of the
  overload without a detail.
- **Not on the result.** `AgentExecutionResult` still says only `CompletionReason.INTERRUPTED`; read the reason and
  detail from the `ExecutionCompleted` event.
- **Across nodes.** The detail travels as an optional `detail` key on the `INTERRUPT` signal; the router normalises it
  before sending and again on receipt. `ExecutionCompleted` relays carry the two new fields as optional keys. A node on
  an older build ignores both and still interrupts.
- **Not yet carried.** Scheduled-task cancellation and parent-to-child cascade (`PARENT_CANCELLED`) do not carry a
  detail yet (`docs/backlog/interrupt-open-items.md` item 10).

### Fixed: cancellation reaches shared approval waiters, and a late interrupt no longer cuts PostTool hooks

- **A call waiting on another call's approval prompt now wakes when its own execution is cancelled.** Parallel `Task`
  calls asking the same question share one prompt; the others wait for that answer. Their threads carry no terminator
  yet (the gate runs before the tool does), so a cancelled parent's waiters used to sleep until a person answered.
  `SideEffectApprovalGate` now also waits on the waiter's cancellation signal and refuses the call, remembering nothing.
  A call whose execution is already cancelled is refused without putting a prompt in front of the user (PF-5). The
  refusal now reads "this run was cancelled before the user answered".
- **`TerminatorRegistrar.close()` is now a barrier.** When it returns, no terminator of that registrar is running or
  will run; a terminator already being fired — by a concurrent interrupt, or immediately by `register()` on a tripped
  signal — is waited for. `SingleToolInvoker` closes the registrar before the hooks that report on the call (PostTool,
  and PermissionDenied on a refusal) and, when the execution has been cancelled, clears the thread's interrupt flag,
  which a terminator may have left (the execution's signal already records the cancellation). Previously that flag made
  the hook executor answer the hooks' waits with BLOCKED, so a PostTool hook that does not declare `ignoresInterrupt()`
  — an output-masking hook written in code, say — could miss a result the tool had already produced (PF-3). A flag on an
  execution that has not been cancelled is the caller's own interrupt and is left alone. As a consequence, a cancelled
  call now waits for those hooks to finish (up to their timeout) instead of abandoning them at once, including a cancel
  that arrives while those hooks are already running. Implementations of `TerminatorRegistrar` outside this repository
  must give `close()` the same guarantee, and a terminator must not wait on the thread that closes its registrar. (#362)

### Build: `aimon-knowledge-opensearch` ships `reactive-streams` for opensearch-java 3.11.0

- **opensearch-java 3.10.0 → 3.11.0, plus `org.reactivestreams:reactive-streams:1.0.4` at runtime scope.** 3.11.0's
  `OpenSearchClient` and its Apache HttpClient 5 transport link `org.reactivestreams.Publisher` (the new streaming bulk
  API), but its POM does not declare the jar, so `OpenSearchClientFactory` failed with `NoClassDefFoundError` while
  building the transport. The module now declares it itself; drop the entry once an opensearch-java release does (#356).

## [0.3.4] - 2026-11-10

### Added: drain mode and node turn admission on `SessionRouter`

A host can now stop a node from taking new agent turns without killing the turns it is running and without closing it —
what splitting API servers from agent workers and rolling or shrinking the workers needs. Until now the only exit was
`closeGracefully(timeout)`, which interrupts every surviving turn and closes the router when the timeout runs out. Both
additions are in `aimon-session-routing` and change nothing unless used. Design: `docs/design/session/routing.md` §8.4.

- **`SessionRouter.beginDrain()` → `DrainHandle`.** Idempotent. No new submit runs here once it returns — every turn
  that starts after it was already counted: a pass counts itself before its last read of the drain flag, a submit
  counts itself before its first, and `beginDrain` only sets the flag, so any later snapshot sees the counter. On a
  `DISTRIBUTED` router no inbox pass (the pass that collects a session's queued messages) starts here either. "Drain"
  means only this node drain throughout. Running turns keep running, renewing their leases and persisting results.
  Sessions held while idle hand their lease back right away (on a worker thread) and turns hand over when they end:
  the inbox, approvals and event subscribers are kept, no `EVICT` is sent, and the doorbell is re-rung when the inbox
  still has work, so a node that is not draining collects it. A doorbell relay whose publish fails is retried by the
  router itself, about once a second on its own scheduler. `DrainHandle.awaitIdle(timeout)` and `snapshot()` only
  watch — neither interrupts, returns a lease, publishes or closes anything, and how often a host calls them changes
  nothing. On timeout `awaitIdle` returns `false`; it throws `InterruptedException` if the waiting thread is
  interrupted (the same shape as `SchedulingEngine.awaitIdle`), and a timeout too long for nanoseconds waits instead
  of overflowing. `DrainSnapshot` counts submits in progress (`getInFlightSubmits`), in-flight turns, held turn gates
  (`getHeldTurnGates`), held leases, owed doorbell relays (`getOwedDoorbellRelays`), queued drain hand-overs
  (`getQueuedHandOvers`) and pending forwards. `close()` and `closeGracefully()` behave exactly as before, drained or
  not — a `closeGracefully` before the drain is idle may cut off a queued hand-over's doorbell relay (leases still go
  back via `closeAll`), and a forward registered after closing began now fails at once instead of waiting forever.
  `docs/design/session/routing.md` §8.4 has a worker-drain recipe that sequences this with
  `SchedulingEngine.pauseFires()` / `awaitIdle`.
- **A submit that reaches a draining node does not run there.** A `DISTRIBUTED` router delivers it to the shared inbox
  (`FORWARDED`); a `SINGLE_NODE` router throws the new `exception.NodeDrainingException` (an `IllegalStateException`)
  before queuing anything — and when the drain began after the submit had already reserved its idempotency key, the
  reservation is reset first — so the caller can retry the same key elsewhere. A draining `SINGLE_NODE` router still
  runs every message already queued in its inbox (behind a running turn, or deferred by its admission gate), and its
  forwards count toward idleness (`DrainSnapshot.isForwardsRunHere()`), since no peer could run them.
- **Quiescence covers only what the router sees.** Background subagent tasks, workflows, monitors and other
  `AgentRuntime`-owned work that outlives a turn, and `LiveSession`s driven outside the router, are not counted; a host
  running them must combine its own in-flight state before stopping the process.
- **`admission.TurnAdmission` (new SPI) via `SessionRouterBuilder.turnAdmission(...)`.** A node-local gate asked before a
  pass would start here — on a local submit and on an inbox pass — always before the inbox is collected and before a
  lease is claimed, at the same boundary as the drain flag. A deferral loses nothing: a deferred submit goes to the
  inbox, a deferred inbox pass leaves the inbox untouched. A permit covers one pass (the serial turns one session runs
  while it holds the turn gate) and is released exactly once, including on failure and on abandonment before the first
  turn. A gate that throws counts as a deferral. The default `alwaysAdmit()` keeps today's behaviour. Each time a permit
  is released the router re-rings one session its gate deferred, so capacity freed on a node goes to waiting work at
  once. When every node defers at the moment a message is announced, the node waiting on it (the forward's origin) also
  re-asks its gate once per forward poll interval and, if it still defers or is draining, re-announces the message to
  the cluster. Trade-off on `DISTRIBUTED`: a holder whose gate is momentarily full gives its idle session up (evicted,
  lease returned) so a peer can run it — warm sessions can turn into cold opens; size the gate accordingly. On
  `SINGLE_NODE` there is no peer, so a deferral keeps the session cached and costs only latency.
- **Migration note:** `SessionRouter.beginDrain()` is a default method that throws `UnsupportedOperationException`, and
  `isDraining()` defaults to `false`. A decorator or delegating `SessionRouter` must forward both explicitly, or the
  delegate's drain is unreachable through it.

### Added / Changed (subclasses, testkit): occurrence-targeted routine interrupt and node drain for scheduling

A host that splits API servers from workers can now cancel one queued fire without hitting the next one, and drain a
worker without killing the routines it is running. Additive for callers. Changed for `RoutineExecutor` subclasses and
test doubles (scheduled fires now arrive through the two-argument `execute`) and for custom interrupt buses run against
the published contract testkit (see the migration notes). Design:
`docs/design/agent-execution/interrupt.md` §12.8–§12.9, `docs/design/scheduling/llm-scheduling-agent.md` §6.1, §7.6.

- **Added: `RoutineExecutor.execute(ScheduledTask, ScheduledFire)` and
  `interrupt(ScheduledTaskId, String occurrenceKey, InterruptReason)`.** A run started for a fire with a slot is
  registered under `ScheduledFire.getOccurrenceKey()`; the keyed interrupt trips only that run and is a no-op on a
  mismatch, so a cancel that arrives after its occurrence finished no longer stops the next occurrence's run (the
  scheduling counterpart of `SessionRouter.interrupt(SessionId, TurnId, …)`). Runs without a slot (`execute(task)`,
  `ScheduledFire.untimed`) have no key and are reached by the task-wide form only, which is unchanged.
  `ScheduledTaskManager` now starts **every** scheduled run — keyed and untimed fires alike — through
  `execute(ScheduledTask, ScheduledFire)`; `execute(ScheduledTask)` delegates to it with an untimed fire and is the
  entry point for direct calls only. A blank occurrence key is refused (`IllegalArgumentException`) by
  `RoutineExecutor.interrupt`, `ScheduledTaskManager.interrupt` and both buses' keyed `publish`, since a receiver reads
  a blank key as task-wide. The fire is required (`NullPointerException` for `null`; use `ScheduledFire.untimed`).
  A keyed interrupt that arrives **before** its occurrence's run registers is not lost: a node that finds no run of
  that occurrence keeps a tombstone for exactly `(taskId, occurrenceKey)` — node-local, at most 1024 entries (oldest
  evicted), 10 minutes — and a run of that occurrence registering in that time starts interrupted and ends cancelled
  before its first step. A tombstone never matches another occurrence or an untimed run.
- **Added: `ScheduledTaskManager.interrupt(ScheduledTaskId, String occurrenceKey, Principal)`** — authorizes, trips the
  local run of that occurrence, and broadcasts the keyed request.
- **Added (SPI, default methods): `ScheduledTaskInterruptBus.publish(taskId, occurrenceKey, reason)` and
  `InterruptListener.onInterruptRequested(taskId, occurrenceKey, reason)`.** Both defaults widen to the task-wide
  method, so buses and lambda listeners written before keys keep compiling and keep stopping what they always stopped —
  over-stopping is chosen over dropping a stop. `InMemoryScheduledTaskInterruptBus` and `MongoScheduledTaskInterruptBus`
  carry the key; `SchedulingEngine`'s subscriber routes it to the keyed interrupt. The contract testkit gains matching
  cases (see the migration notes).
- **Added: drain visibility.** `RoutineExecutor.inFlightRunCount()` / `awaitIdle(Duration)` and
  `SchedulingEngine.inFlightRunCount()` / `awaitIdle(Duration)` only watch — a timeout returns `false` and interrupts
  nothing; a timeout too large for nanoseconds is clamped and waits instead of throwing.
  `SchedulingEngine.pauseFires()` / `resumeFires()` / `isAcceptingFires()` stop this node from starting new runs
  without closing anything. `pauseFires()` returns whether the scheduler actually stopped firing here (`false`: fires
  it keeps handing this node are refused and, with cluster-wide triggers, run nowhere), and it is serialized with
  `resumeFires()` so a concurrent pause and resume cannot leave the scheduler firing into a refusing manager. The
  scheduler stops firing here (`TaskScheduler.pauseFiring()` / `resumeFiring()`, new default methods returning
  "cannot pause"; in-memory scheduler skips due occurrences, owned Quartz goes to node-local
  `standby()`, borrowed Quartz is left alone), then the task manager refuses any fire that still arrives — before the
  execution guard, so the occurrence is not claimed here. The manager is paused even when the scheduler's pause
  throws, and a `pauseFires()` made before `start()` stays in effect (owned Quartz starts straight into standby). The
  manager's own pause / resume / await methods are package-private: called alone they drop occurrences. Owned Quartz
  standby is not a hard barrier — a trigger already acquired and within milliseconds of firing, or a job already on a
  worker thread, still reaches the manager and is refused, and Quartz counts it as fired. Typical drain:
  `pauseFires()` → `awaitIdle(grace)` → `close()`.
- **Migration notes** — `RoutineExecutor` subclasses and stubs: a subclass, Mockito stub or verification written
  against `execute(ScheduledTask)` no longer sees scheduled fires — cron and untimed fires alike now arrive through
  `execute(ScheduledTask, ScheduledFire)`. Override, stub or verify that method instead (`execute(any(), any())`); a
  `verify(executor, never()).execute(any())` left on the old form passes vacuously. Wire format:
  `MongoScheduledTaskInterruptBus` documents gain an optional `occurrenceKey` field. Old documents (no field) decode
  as task-wide; a node on the previous release reading a keyed document ignores the
  field and stops every run of the task, so during a rolling upgrade a keyed cancel may stop more than asked but is
  never lost. No DDL change. A custom `ScheduledTaskInterruptBus` still compiles and runs, widening keyed requests to
  the task until it overrides the new `publish` — but run against the published `aimon-scheduling-testkit`, it now
  **fails** `AbstractScheduledTaskInterruptBusContractTest`'s new cases `occurrenceKeyCrossesToTheOtherNode` (the
  key must reach the other node's keyed listener intact; relying on the widening default fails it) and
  `blankOccurrenceKeyIsRefused` (the keyed `publish` must throw `IllegalArgumentException` for a blank key); the third
  new case, `occurrenceCancelFromAnotherNodeStopsOnlyThatOccurrence`, needs the same. Override
  `publish(taskId, occurrenceKey, reason)` and deliver through
  `InterruptListener.onInterruptRequested(taskId, occurrenceKey, reason)` to pass. With a scheduler that cannot pause
  (a borrowed Quartz, or one without `pauseFiring`; `pauseFires()` then returns `false`), a cluster-wide trigger
  landing on a paused node is refused and that occurrence runs nowhere — standby
  the application's scheduler yourself. Owned Quartz waits for running jobs on `shutdown` by default, so `close()` after
  a timed-out `awaitIdle` blocks on what is left; build with `waitForJobsOnShutdown(false)` to have it interrupted
  instead.

### Changed (breaking default): Anthropic default model `claude-sonnet-4-5` → `claude-sonnet-5-5`

`claude-sonnet-4-5` is deprecated and retires on **2026-11-30**; from then on every deployment that names no Anthropic
model, and every CLI user of the `default-anthropic` bundle, would fail on every request. The default moves to the
current Sonnet, and the client is made to work with the 5.5 generation's breaking API changes. Design:
`docs/design/llm/anthropic-default-model-sonnet-5-5.md`.

- **Changed (breaking default): the default model.** `AnthropicConfig`'s default and the CLI's `default-anthropic`
  bundle are `claude-sonnet-5-5`. The bundle also drops its `temperature: 0.2`, which never reached the wire (API
  2026-10-21 has no sampling) and only produced a WARN at the start of every CLI session.
- **Changed (breaking default): `AnthropicConfig` default `maxTokens` 4096 → 16000.** The new default thinks
  adaptively by default (effort `high`) even under `thinkingMode: off`, and thinking counts toward `max_tokens`; at
  4096 a turn could end on `max_tokens` with no text. Anyone who sets `maxTokens` (every CLI bundle sets 40000) is
  unaffected.
- **Changed (breaking default): Anthropic default `timeout` 60s → 600s, and the CLI and Spring no longer pin 60s.** The
  timeout is a **total** per-call ceiling (OkHttp `callTimeout`), streaming included, and a hit is retried by the SDK
  and billed. The CLI's shipped `llm.timeout: 60` is now commented out and Spring's `aimon.llm.timeout` no longer
  defaults to 60s, so each provider client's own default applies: Anthropic 600s, OpenAI 60s (unchanged). To restore
  the old ceiling, set `llm.timeout: 60` / `aimon.llm.timeout=60s`. The ceiling holds per SDK attempt, and the SDK
  retries a timed-out attempt (twice by default), so a stalled call can wait about (1 + retries) × timeout before it
  fails — about 30 minutes at the Anthropic defaults. `AnthropicConfig.maxRetries(0)` makes the timeout the whole
  call's ceiling; from the CLI or Spring, a lower `timeout` shortens every attempt.
- **Changed: preserved thinking on the 5.5 models.** On `claude-sonnet-5-5`, `claude-opus-5-5` and `claude-haiku-5-5`,
  with `replayThinkingBlocks: true` (the default), requests carry `thinking.block_binding.prefix_mismatch_behavior:
  drop_block` and the `thinking-binding-controls-2026-08-01` beta header. Those models check that the system prompt,
  tools and earlier messages are unchanged since a replayed thinking block was produced, and AIMON edits that prefix (a
  system prompt re-rendered on a new turn, client-side compaction), which on new accounts would otherwise fail the
  request — and every later one. Stale blocks are now dropped instead; the drops listed in the response's
  `input_transformations` are WARNed per reason on the 1st, 10th, 100th … occurrence. Under `thinkingMode: off` this
  means `thinking: {type: adaptive}` (the server's own default on those models) is now sent as the binding's carrier;
  how much the model thinks does not change. Verified live on Sonnet 5.5 and Haiku 5.5, with a control showing the
  same request without `drop_block` is a 400. With the rolling context engine the window drops old messages on nearly
  every request once full, so replayed blocks are dropped and the drop WARN fires — expected, not a bug.
- **Added: capability flag `supportsThinkingBlockBinding`** (`ModelCapabilities`, `ModelCapabilityDeclaration`; CLI
  `llm.modelCapabilities.<model>.supportsThinkingBlockBinding`, Spring
  `aimon.llm.model-capabilities.<model>.supports-thinking-block-binding`). Fail-open `false`. Other models that run the
  check (Fable 5.1, Mythos 5.1) are not flagged; if they hit the "bound to a different conversation" 400, the client
  logs both remedies once (declare the flag, or turn replay off).
- **Added: a deprecation / retirement WARN.** A request on `claude-sonnet-4-5` (any snapshot) logs once per model name
  that it retires on 2026-11-30; retired names (`claude-3-*`, `claude-2.*`, the 4.0/4.1 Sonnet and Opus snapshots) log
  that they are retired. A warning, never a refusal. **Pin the old model until 2026-11-30** with
  `model: claude-sonnet-4-5`; its capability row stays.
- **Behaviour on the new default:** adaptive thinking runs even with `thinkingMode: off` — use `reasoningEffort: low`
  with `auto`/`adaptive` to think less. Text between tool calls may arrive as thinking blocks, so the CLI can be quieter
  between tool calls. A caller-built assistant prefill now gets a 400 on the 5.5 models instead of an empty response.
  Cost is $2/$10 per MTok, against $3/$15 for the previous default.
- **Registry:** capability — exact rows for `claude-sonnet-5-5`, `claude-opus-5-5`, `claude-haiku-5-5` (adaptive,
  sampling refused, block binding); this fixes `thinkingMode: extended` (was a 400) and `auto` (sent nothing) on
  `claude-haiku-5-5`. Context window — 1M for the `claude-{sonnet,opus,haiku,fable}-5*` and `claude-mythos` families.
  Price — Sonnet 5.x ($2/$10), Haiku 5.5, Opus 5.5 ($4/$20), Opus 5 ($5/$25). **The Haiku 5.5 row uses the ≤100K-prompt
  card** ($0.10/$0.50); with the 1M window long sessions routinely go past 100K and are under-reported by up to 5x
  there ($0.50/$2.50 billed).
- **Build only:** the real-model E2E defaults to `claude-haiku-5-5` with `maxTokens` 16000; the adaptive live suite runs
  on `claude-sonnet-5-5`; new gated live test `AnthropicThinkingBindingLiveTest`.

### Changed: PTC last polish — inline-skill span reason, spaced host paths, live E2E answer check

Closes backlog TC-32 (registered and closed here) and the PTC wrap-up review's remaining non-blocking findings. No
breaking change: the new methods are additions.

- **Changed: an inline skill that empties an execution's programmatic settings says so on its trace.** After a
  model-invoked skill narrows a turn, a fork or a slash skill's loop to no programmatic tools, each following
  `ITERATION` span carries `ptc.unavailable_reason` (for example "inline skill 'probe' sets no programmatic-tools, …"),
  as a fork emptied by its caller's ceiling already did. New: `InlineSkillCeiling.Snapshot.getProgrammaticReason()` and
  `InlineSkillNarrowing.programmaticCeilingReason(String, Snapshot)` (backlog TC-32, closed).
- **Changed (model-visible): host paths with spaces are scrubbed whole.** When a shell-engine run ends without `DONE`,
  the environment's working directory and the JVM's temp root are replaced literally, with the path under them, before
  the path pattern runs, so `/Users/Jane Doe/…` no longer leaves `Doe/…/aimon_ptc.py` in `[logs]` (backlog TC-31,
  follow-up).
- **Build only:** the real-model `ExecuteCode` E2E accepts `ANTHROPIC_KEY_FILE` like `OPENAI_KEY_FILE`, asserts that a
  program printed (or the final answer named) exactly the expected hosts, and prints `answer=CORRECT|WRONG
  programPrinted=[…] finalAnswerMatches=…` instead of `answerMatches=`. The final answer alone had marked correct
  JavaScript runs as wrong, because the model printed the names and only said so. The fixture's host tools now
  describe their JSON object. Guarding comments and javadoc on the programmatic-ceiling reasons and the
  approval-channel flag; two over-width test lines split.

### Changed: PTC wrap-up — fork span reason, no-`DONE` stderr, skill-result text

Closes backlog TC-30 and TC-31 and the non-blocking findings left by the PTC leftovers PRs. No breaking change: the
new methods are additions, and `InlineSkillCeiling.startingAt(List, ProgrammaticToolSettings)` keeps its meaning.

- **Changed: a fork whose caller's ceiling empties its `programmatic-tools` says so on its trace.** Each of its
  `ITERATION` spans now carries `ptc.unavailable_reason` (for example "the subagent sets programmatic-tools [Read,
  Grep], but its caller opens no tool to code, …"), as a main-loop agent that opts in already did. New:
  `SubagentExecutionContext.getProgrammaticCeilingReason()` and its builder setter,
  `ToolOfferContext.getProgrammaticCeilingReason()` and `ToolOfferContext.Builder.programmaticCeilingReason(String)`
  (backlog TC-30, closed).
- **Changed (model-visible): a shell-engine run that ends without `DONE` no longer shows host paths in `[logs]`.** When
  the runtime sent no logs, the shell's own stderr tail goes to the host log at WARN, and the model gets only its last
  non-blank line, with every absolute path replaced by `<host path>` (backlog TC-31, closed).
- **Changed (model-visible): an inline skill's result lists the tools that are left.** "Allowed Tools:", above "For
  the rest of this turn only these tools are available.", is the skill's list as the execution's ceiling bounded it,
  not as the skill declared it.
- **Changed (model-visible): "ask for it again in a new turn" only where a new turn can ask.** An approval-requiring
  skill in a narrowed turn gets that advice only in a main-loop turn with an approval channel (the SK-11.4 pre-flight
  scanner). A fork, a slash skill's loop or a headless turn gets "… no approval channel is available in this
  context.", as it did before it was narrowed. New: `InlineSkillCeiling.startingAt(List, ProgrammaticToolSettings,
  boolean)` and `isApprovalInNewTurn()`.
- **Changed: the Python runtime's unraisable header keeps CPython's colon.** On 3.14, where CPython passes an
  `err_msg` that names the object and no object, the header now ends in `:` as CPython's own hook prints it; a colon
  already in `err_msg` is not doubled.
- **Docs:** the `BackgroundSubmission` and `BackgroundSubmissions.of` javadoc say that a submission built from a tool
  call always sets the ceiling, so a context without programmatic settings narrows a background run to none (fail
  closed) rather than inheriting the agent's.
- **Build only:** `CommentReflowTest` fails on an `ALLOWED` entry no line matches any more, builds its keys with `/` on
  every platform, and scans `MAINTAINERS.md`; the Python unraisable test accepts either CPython header shape and pins
  both on any interpreter.

### Changed: PTC leftovers — the comment-reflow guard covers the whole repository

`docs/design/tool/ptc-leftovers-core.md` (PR 3). No runtime or API change.

- **Build only:** `CommentReflowTest` now scans every module's main and test Java sources, every `docs/**` Markdown
  file and the root documents (`CHANGELOG` only for `[Unreleased]`); the 865 Java and 17 Markdown lines it found were
  rejoined by whitespace-only reflow, with no word changed (backlog TC-21, closed).

### Changed: PTC leftovers — slash-skill spans, the background-run and inline-skill ceilings

`docs/design/tool/ptc-leftovers-core.md` (PR 2). **One breaking SPI change** — `WorkflowRunner.runInBackground` —
listed first; the behaviour changes follow it.

- **Breaking:** `WorkflowRunner.runInBackground(WorkflowScript, RunId, QuotaGuard)` is replaced by
  `runInBackground(WorkflowScript, RunId, BackgroundSubmission)`. The new value `BackgroundSubmission` (in
  `at.aimon.core.workflow`) carries what a background run takes from its submitter: the quota guard, as before, and now
  the submitter's allow-list and programmatic settings. Callers that passed a guard pass
  `BackgroundSubmission.builder().quotaGuard(guard).build()`; `BackgroundSubmission.none()` takes nothing. The default
  method still delegates to the two-argument form.
- **Changed: a background `Workflow` / `WorkflowJs` run is bounded by the loop that started it.** The agent-scoped
  runner narrows its base launch context by the submission — the allow-list to the intersection, the programmatic
  settings to the submitter's narrowed by the agent's — before it claims the run. A run started from a slash skill, a
  fork or a turn an inline skill narrowed can no longer reach tools the agent allows but that loop does not. When the
  two allow-lists share no tool, the submission is refused (`BackgroundRunRefusedException`, a tool error that says
  so). The run id now includes a digest of the submitter's ceiling, so the same request from a narrower caller starts
  its own run instead of joining one in flight under a wider ceiling (backlog TC-25). That includes runs submitted
  before the upgrade: their ids have no digest, so the same request sent after it starts a new run rather than joining
  one still in flight.
- **Changed (model-visible): an inline skill the model invokes through `Skill` narrows the rest of the execution.** Its
  `allowed-tools` and programmatic keys now bound the turn, fork or slash skill that invoked it, from the next
  iteration until that execution ends: the offer, the environment facts (a patterned `Bash` turns the shell engine
  off) and the dispatcher — so the forks and background runs started afterwards — follow the skill. Calls in the same
  response as the `Skill` call run as offered. A skill without programmatic keys takes `ExecuteCode` away for the rest
  of the execution in an agent that has it, as on the slash path. The skill result says what was narrowed ("For the
  rest of this turn only these tools are available." / "ExecuteCode is not available for the rest of this turn.").
  A skill whose allow-list shares no tool with the current ceiling is refused without its instructions. A turn an
  inline skill has narrowed no longer suspends for skill approval; an approval-requiring skill there fails with
  "… cannot be asked for in a turn an inline skill has narrowed; ask for it again in a new turn." New:
  `at.aimon.core.agent.tool.InlineSkillCeiling`, write-once `ToolContextKeys.INLINE_SKILL_CEILING`,
  `at.aimon.core.toolinvocation.InlineSkillNarrowing` (backlog TC-26).
- **Changed: the slash-skill loop is traced.** `LlmSkillExecutor` opens an `ITERATION` span per LLM call under the
  COMMAND span (`invokerType=MAIN_AGENT`, `skill=<name>`, `ptc.unavailable_reason`) and a `TOOL` span per call; a
  skill's `ExecuteCode` nested calls nest under that call's span instead of the COMMAND span. Its LLM calls use the
  metadata overload carrying the span position only, so usage attribution is unchanged (backlog TC-23).
- **Decided:** no declaration lets a subagent open programmatic tool calling where its caller has none — the permission
  is the root agent's `programmatic-tools` (backlog TC-24, closed).
- **Build only:** `ShellRuntimeSweepTest`'s join timings tolerate a loaded runner, and the unraisable-hook case in
  `ShellRuntimeProgramTest` fails without the runtime's hook.

### Changed: PTC leftovers — model-visible error text, the Python runtime's event loop, nested-span payloads

`docs/design/tool/ptc-leftovers-core.md` (PR 1). **One breaking signature change** — `ExecuteCodeLanguageNotice` —
listed first; the behaviour changes follow it.

- **Breaking:** `ExecuteCodeLanguageNotice.check(List<Message>, Function<String, Optional<String>>, ToolDescriptor)` now
  takes `Function<String, Optional<ToolUseResult>>`, and `loggedResults(...)` returns that type: the log lookup carries
  the result's error flag as well as its content. Callers that passed `loggedResults(...)` through are unchanged.
- **Fixed: a refused `ExecuteCode` call no longer triggers the conservative language notice.** An `ExecuteCode` result
  that is an error without a summary line ran no program (an invalid parameter, a language not available here, a hook,
  permission or approval denial, a schema refusal), so the notice skips it instead of counting it as unreadable. A fresh
  session whose first `ExecuteCode` call was refused used to be told "earlier ExecuteCode programs … may be in another
  language" once, although nothing had run.
- **Changed (model-visible): a script error whose message ends with a caret line shows the message line.** A GraalJS
  syntax error used to reach the model as `ExecuteCode script error:  ^`; it is now the message line
  (`SyntaxError: <program>:1:14 Expected …`) followed by the source line and the caret, indented so the caret stays
  aligned. A source line over 200 characters (minified code) gets the message line alone. Every other message keeps the
  last-line rule. The rule lives in core, not in the engine (backlog TC-28).
- **Changed (model-visible): the Python runtime prints only the program's own frames.** An uncaught exception, a
  thread's, an asyncio "Task exception was never retrieved", an unraisable exception and a warning (a never-awaited tool
  call) no longer show the runtime's frames, the run directory's host path or the interpreter's install path in
  `[logs]`; the program's frames now show their code line (backlog TC-29).
- **Changed: the Python runtime runs an event loop only for a program with top-level `await`.** A program without
  top-level `await` runs synchronously, so its own `asyncio.run(main())` works — and it no longer runs inside a loop, so
  a top-level `asyncio.get_running_loop()` or `asyncio.create_task(...)` now raises "no running event loop"; `asyncio`
  and `json` are pre-imported.
  The `ExecuteCode` description (model-visible) now says "Use top-level await (a program without top-level await may run
  its own asyncio.run(main()) instead). asyncio and json are already imported." instead of "never call asyncio.run()".
  A tool named `asyncio`, `json`, `ToolError`, `call_tool`, a Python keyword or a dunder name is rendered as
  `call_tool("name", args)`, since the runtime does not bind it as a function (`ToolApiRenderer.PYTHON_RESERVED`).
- **Changed: with content capture on, an `ExecuteCode` program's nested `TOOL` spans carry the result content too.**
  New write-once tool-context key `ToolContextKeys.TRACE_PAYLOAD_POLICY`, bound beside `TRACER` with the executor's
  policy (main loop, slash commands, forks, routines); absent means summary only, as before (backlog TC-22).
- **Changed: the shell engine's reply drain is 2 s** (was 5 s), measured (backlog TC-20), and its WARN names how many
  writes were still in flight. A program stopped at the output limit or by a protocol violation no longer waits up to 2
  s for the stale-run sweep before `DONE`.
- **New API:** `Spans.setAttributeSafely`, `setAttributeQuietly`, `setOutputsSafely`, `errorSafely`, `interruptedSafely`
  and `closeSafely` — fail-safe recording on an open span (a `RuntimeException` is logged, the first per operation at
  WARN; an `Error` propagates). Every `ExecuteCode` span site and the loops' `TOOL` span recording use them, so a span
  that throws can no longer fail a nested call or replace its exception; the loops' `ITERATION` and `TURN` span handling
  is not changed here.
- **Build only:** `CommentReflowTest` also flags the formatter's other artefact — the medium-length remainder of a line
  broken by force (form B) — and reads `{@link …}` as one unit; the sites it found were rejoined. A grandchild-fork
  test pins the programmatic ceiling across two fork levels. The `[Unreleased]` lines over 120 columns were rewrapped.

### Added: `ExecuteCode` in forks and slash skills; the CLI assembles the shell engine; a real-model E2E harness

`docs/design/tool/ptc-features-core.md` Part B (PR 2). **One breaking SPI change** — `ToolCallDispatcher.narrow` —
listed first.

- **Breaking:** `ToolCallDispatcher.narrow(ToolRegistry, List<AllowedTool>)` is now
  `narrow(ToolRegistry, List<AllowedTool>, ProgrammaticToolSettings)`. The narrowed dispatcher publishes
  `programmatic.narrowedBy(<its own settings>)` to every call as `ToolContextKeys.CALLER_PROGRAMMATIC`, the ceiling of
  any fork the call spawns. A subagent started from inside a slash skill is therefore bounded by the skill's
  programmatic settings, not by the agent's. Implementations add the parameter and must not return settings wider than
  their own. Callers that do not mean to pass programmatic settings pass `ProgrammaticToolSettings.none()`.
  `DefaultToolCallDispatcher.Builder.programmatic(...)` is new and required (`build()` throws without it).
  `ToolCallDispatchers.ungated(manager, registry, programmatic)` is new; the two-argument `ungated` publishes `none()`.
- **Forks and slash skills can offer `ExecuteCode`** (ptc §7.2, §21 B-DV1). Subagent definitions (frontmatter and
  `Subagent.Builder.programmatic`) and skill frontmatter take the same four keys as an agent — `programmatic-tools`,
  `programmatic-only`, `programmatic-engine`, `shell-engine-tool-scope`. What a fork or skill uses is its own
  declaration narrowed by its caller's effective settings (`ProgrammaticToolSettings.narrowedBy`): tools intersected,
  code-only tools united, an explicit engine conflict is none, the narrower tool scope. A caller without programmatic
  tool calling is a ceiling of nothing, so a fork under a non-PTC agent is never offered `ExecuteCode`; a misconfigured
  definition is warned about once per subagent. A fork-mode skill uses its target subagent's declaration, narrowed by
  the skill's own keys when it has any; an inline skill without keys is a ceiling of nothing for the forks it spawns.
  The fork loop's iteration span now carries `ptc.unavailable_reason` too.
- **New API:** `ProgrammaticToolSettings.narrowedBy(...)` and `hasEngineConflict(...)`; `ProgrammaticFrontmatter`
  (the frontmatter reading the agent, subagent and skill parsers share; the agent parser's messages are unchanged);
  `SubagentMetadata.getProgrammatic()` / `Builder.programmatic(...)`, `Subagent.Builder.programmatic(...)`,
  `SubagentContentResult.getProgrammatic()` / `withProgrammatic(...)`, `SubagentToolScope.withProgrammatic(...)`;
  `SkillMetadata.getProgrammatic()` / `Builder.programmatic(...)`; `ToolContextKeys.CALLER_PROGRAMMATIC` and
  `CallerProgrammatic.of(...)` (absent means none — the opposite of `CallerAllowedTools`);
  `SubagentLaunchContext.getCallerProgrammatic()` / `Builder.callerProgrammatic(...)` (default none).
- **Changed: the `ExecuteCode` description says where the functions come from.** Python: the functions are predefined
  globals (do not import them), the program already runs inside an event loop (use top-level `await`, never
  `asyncio.run()`), and a JSON result is parsed with `json.loads`. JavaScript: a JSON result is parsed with
  `JSON.parse`. Real models guessed `from functions import …` and `asyncio.run(...)` without it (ptc §21).
- **`ExecuteCode`'s render payload gains `stdout`** (and `returnValue` when the program produced one) — what the program
  printed before the observation cut it. It is never sent to the model.
- **CLI:** `programmatic.enablePython` (default `false`) assembles the Python shell engine beside the JavaScript one,
  and `programmatic.shellEngineToolScope` (`environment` by default; a bad value fails the configuration load naming the
  key) reaches the stack. On the CLI's local host the Python engine is inert — an agent asking for
  `programmatic-engine: python` is told why it cannot run. The engine is CLI-owned and closed at shutdown and when the
  stack fails to build. `programmatic.limits` now apply whichever engines are assembled.
- **Real-model E2E harness:** `OPENAI_KEY_FILE=<path> ./gradlew :aimon-cli:llmTest` (or `OPENAI_KEY` / `ANTHROPIC_KEY`;
  `ANTHROPIC_API_KEY` is accepted too) runs an agent whose only way to two host tools is `ExecuteCode`, on the GraalJS
  engine and on the shell engine over a local environment that declares itself sandboxed, and asserts that the model's
  program dispatched at least two nested calls covering both tools in a single program and that only what it printed
  came back. Not part of `test`, `checkAll`, CI or the release gate; see CONTRIBUTING.md, "Real-model ExecuteCode E2E".

### Added: `ExecuteCode` tracing spans and the language-change notice; shell-engine and review follow-ups

`docs/design/tool/ptc-features-core.md` (PR 1). No public API is removed or changed incompatibly; the additions are
listed below.

- **Each call an `ExecuteCode` program makes is a `TOOL` span under the `ExecuteCode` span** (ptc §12.2), with
  `tool.path=code`, `ptc.parent_tool_use_id` and `ptc.language`; its outputs are the summary only (`isError`,
  `contentChars`), never the result's content. A call the bridge refuses before the dispatcher (closed, call limit, not
  callable, argument size, write cap, quota) gets a zero-length span with `ptc.refused`, ended in error. A throwing
  tracer never fails a call.
- **The `ExecuteCode` span carries `ptc.language`, and `ptc.tool_scope` for an engine bound by
  `shell-engine-tool-scope`** — on every such run, not only `unrestricted`. An iteration span carries
  `ptc.unavailable_reason` when an agent with `programmatic-tools` is not offered `ExecuteCode` (the main loop; the
  slash-skill loop has no spans). The operator WARNs stay.
- **Language-change notice** (ptc §6.2): when the language `ExecuteCode` runs changes between executions of a session
  (host ↔ sandboxed), the first tool result of the iteration starts with `[environment] ExecuteCode now runs Python
  (was JavaScript)`. The previous language is read from the conversation the iteration sends — no new session state —
  so it survives restarts and node moves; it is sent once.
- **New API:** tool-context keys `ToolContextKeys.TRACER` (write-once; bound by the main loop, forks, slash commands and
  routines beside metadata that names a span) and `ToolContextKeys.TOOL_SPAN`; `at.aimon.core.tracing.SpanAttributes`
  (`Tracer.Span` now extends it — binary compatible); `at.aimon.core.tools.ToolSpans`;
  `at.aimon.core.tools.code.CodeSpanAttributes`, `ExecuteCodeLanguageNotice`; `ToolDescriptor.getUnavailableReason()`
  and `getCodeLanguage()` with their builder methods; `ToolOfferContext.getUnavailableReasons()`.
- **Changed:** the summary line of every `ExecuteCode` observation names the language —
  `[ExecuteCode (Python): 14 tool calls …]`, was `[ExecuteCode: …]`. Direct `TOOL` spans carry `tool.path=direct`.
- **Changed:** the shell engine's runtime waits (at most 2 s) for its sweep of stale `.aimon-ptc/` entries before it
  sends `DONE`, so a short program no longer cuts the sweep off.
- **Fixed:** the shell engine kept the program's stderr tail by copying it on every chunk — quadratic for a large
  `maxLogChars`. It is now a bounded ring that grows by doubling (`ByteTail`), linear in what the program writes.
- **Build only:** `CommentReflowTest` fails on a comment line in the PTC code (or a prose line in its design documents)
  stranded by a wrap — one or two words a reflow would have joined to the next line; the existing sites were rejoined.
  The shell-engine tests now prove the sweep ran (a canary entry, or a guard trace) and that every kill went by process
  group (`fallbackKills() == 0`).

### Fixed: the shell engine's runtime no longer outlives the shell's kill (Q-C4), and D1/C review follow-ups

`docs/design/tool/ptc-qc4-and-nonblocking-fixes.md`. No public API changes; two javadocs gained a sentence.

- **A timed-out, cancelled or limit-stopped shell-engine run now ends its program and every child the program started.**
  The runtime used to leave the shell's process group (`os.setpgid(0, 0)`), so a provider that ends a command by killing
  its process group — `aimon-sandbox` does — never reached it, and `TIMED_OUT` / `CANCELLED` runs kept spinning in the
  sandbox. The process the shell starts now forks: the parent (the anchor) stays in the shell's group and holds no
  secret, the child (the runtime) leads a group of its own, and a watchdog process in that group kills it when the
  anchor dies. A process, not a thread, so a program that holds the GIL in one long builtin cannot delay it. A `CALL`
  line that arrives once the run is stopping (stopped, cancelled or out of wall clock) is still verified but no longer
  runs a tool.
- **Behaviour change:** when a program completes, background processes it started and did not wait for are killed
  with the runtime's process group. They used to survive `ExecuteCode`. Use `Bash` with `run_in_background` for a
  process that must outlive the call.
- **A program that catches the nested-call-limit or fork-quota refusal and runs to its end is `LIMIT_EXCEEDED`,** not
  `COMPLETED` (§13.1). A protocol violation is no longer masked by a bridge limit: it stays `PROTOCOL_VIOLATION`, not
  retryable, with its ERROR log.
- **The sweep of stale `.aimon-ptc/` run directories follows the configured `maxWallClock`.** Each run's runtime sweeps
  entries older than `max(2 × maxWallClock, 20 min)` under its own reply directory's parent only (a guarded
  `.aimon-ptc`, never a symlink), instead of the probe sweeping at a fixed 20 minutes — a `maxWallClock` above
  10 minutes could have had a live run swept. `probe-*` entries are skipped.
- **Reply writes drain before the run directory is deleted:** closing a run waits (at most 5 s) for a reply write
  already started, so none lands after the delete.
- **A large log tail arrives whole:** the runtime sends the stderr tail in 32 KiB `ERR` chunks (one line could pass the
  64 KiB line limit with a large `maxLogChars`, and the log was then empty), and the host decodes all `ERR` bytes once.
- **Output and log cuts no longer split a UTF-8 character** into U+FFFD.
- **Warn-once operator warnings belong to their owner:** `ExecuteCodeToolProvider` keeps the set for its own warning
  and for every `ExecuteCodeTool` it registers, so two stacks in one JVM each warn and the set goes with the stack. The
  `programmatic-only` warning of `ToolOfferContext` stays process-wide, bounded at 256 keys.
- **A tool whose `describe` returns null now fails every offer path alike** — `offer()`, `eligible()` and the code-only
  check — with an NPE naming the tool. One path used to skip such a tool silently; an agent with a broken third-party
  tool now fails its iteration instead of losing the tool without a word (`Tool.describe` is "never null").
- **`ExecutionEnvironment.shell()` and `VirtualShell.supports(...)` javadoc** now say that neither provisions anything:
  an offer calls both on every iteration.
- **Build only:** `InternalPackageBoundaryTest` also requires an importer of an `internal` package to be in the module
  that declares it, not only under the same package prefix.

### Added: the shell engine of `ExecuteCode` — Python in a sandboxed environment (core half)

Piece D1 of `docs/design/tool/programmatic-tool-calling-shell.md`. A model-written Python program runs as `python3`
inside a sandboxed execution environment; its tool calls come back to the host as HMAC-authenticated lines with one
monotonic sequence number, and the host answers with HMAC reply files written through a new runtime file system.
The `aimon-sandbox` half (piece D2) needs this release of core and is not part of it.

- **No source- or binary-breaking public-API change.** Every addition below is a new type, a new overload or a default
  method; existing constructors and implementations compile as before. One behavioural contract change for
  `VirtualShell` implementors: the streaming contract now says a call is foreground exactly when it is none of
  background, hook and isolated — so a shell that streams at all must stream an isolated call — and that a line is
  capped before it is materialized.
- **New engine `at.aimon.core.tools.code.shell.ShellCodeExecutionEngine`** (language `python`) with its runtime
  `aimon_ptc.py`. Graded and approved as `Bash` (approval key `Bash`, prompt "via ExecuteCode (Python)"), offered only
  on an environment that declares `SANDBOXED` isolation, the `python3` runtime, a runtime file system and a shell with
  `STREAMING`, `RUN_DIRECTORY` and `ISOLATED_EXECUTION`, and only to an agent whose `Bash` is unconstrained (named in
  `allowed-tools` without a pattern, and no `PermissionRequest`/`PreTool` hook that may apply to it). Any line or reply
  that breaks the protocol ends the run as `PROTOCOL_VIOLATION` (not retryable), records every nested call as
  unattributed, and disables the engine for that environment object.
- **Assembly:** `aimon-core` registers the shell engine's `CodeExecutionEngineFactory`, so `aimon-bootstrap` with
  `ToolSpec.programmaticEnabled(true)` and the starter with `aimon.programmatic.enabled=true` now always get a Python
  engine next to any JavaScript one. It is statically unavailable outside a sandbox, so a host environment sees no
  change. The bootstrap's "no engine on the class path" warning became "no JavaScript engine on the class path". The
  CLI does not assemble the shell engine (its environment is always the local host).
- **`shell-engine-tool-scope`** (`environment` default / `host` / `unrestricted`) bounds by data reach the tools an
  agent opens to the shell engine: `ToolSpec.shellEngineToolScope(...)`, starter
  `aimon.programmatic.shell-engine-tool-scope`, and agent frontmatter `shell-engine-tool-scope`, which can only narrow
  the application's value. `unrestricted` is warned at startup. New enum
  `at.aimon.core.agent.tool.ShellEngineToolScope`, `ProgrammaticToolSettings.getShellEngineToolScope()`, and new
  `ExecuteCodeTool` / `ExecuteCodeToolProvider` constructors that take it (the old ones keep `environment`).
- **Environment and shell SPI additions:** `at.aimon.core.environment.RuntimeFileSystem` (`writeNew` atomic and
  create-only, `read` capped without following links, `delete`, `createDirectories`; the local implementation
  `at.aimon.core.environment.impl.LocalRuntimeFileSystem`) and `ExecutionEnvironment.runtimeFileSystem()` (default empty
  — never handed to a model tool); `EnvironmentDescriptor.runtimes()` with `RUNTIME_PYTHON3`;
  `RunDirectory.Builder.secretFile(...)`, `isSecret`, `getSecretPaths` — a shell never inlines a secret file into a
  process argument; `ShellCommandResult.killCause()` / `withKillCause(...)` with `ShellKillCause`
  (`LINE_LIMIT_EXCEEDED`, `OTHER`) for a command the shell ended itself.
- **Programmatic SPI additions:** `CodeExecutionEngine.isToolScopeBound()`, `ToolCallBridge.markUnattributed()`, and
  `OfferFacts` shell features, runtime-file-system presence and `isBashUnconstrained()`. `CodeOfferKeys` gained
  `SHELL_FEATURES`, `RUNTIME_FILE_SYSTEM`, `BASH_SETTINGS_UNCONSTRAINED` and a `putEnvironmentFacts` overload taking the
  agent's allow-list (the main loop uses it; without it `Bash` never counts as unconstrained).
- **Hooks:** `at.aimon.core.hook.event.ToolScopedHook` lets a tool hook say which tools it may act on;
  `ToolInputPredicate.mayMatchTool(...)` answers it for declarative `preTool` matchers. A hook that does not say is
  taken to apply to every tool.
- **`aimon-code-engine-testkit`:** `AbstractCodeExecutionEngineContractTest.toolContext()` (an engine that runs in the
  execution environment gets one carrying it) and `PythonPrograms`. Core runs the suite on the shell engine over
  `LocalShell`.

### Added: `ExecuteCode` — programmatic tool calling with a GraalJS engine; `aimon-workflow-graaljs` is now `aimon-graaljs`

Piece C of `docs/design/tool/programmatic-tool-calling.md`. A program the model writes calls tools as functions; loops,
filters and aggregation stay in the program, and only its output becomes the observation.

- **Breaking — module and package rename.** `aimon-workflow-graaljs` is now **`aimon-graaljs`**
  (`at.aimon.core:aimon-graaljs`); the old artifacts stay on Maven Central and are not published again. Package
  `at.aimon.workflow.graaljs` splits into `at.aimon.graaljs` (`GraalJsEngineHolder`, `JsSandboxConfig`),
  `at.aimon.graaljs.workflow` (`GraalJsWorkflowTool`, `GraalJsWorkflowScript`, `SubagentResolver`, ...),
  `at.aimon.graaljs.exception` and `at.aimon.graaljs.internal`. Full map: `docs/migration/rename-maps.md`.
- **Behaviour change in the GraalJS sandbox (`WorkflowJs` too):** the built-in `print` and `console` are switched off
  and the context's output goes nowhere — before, they wrote to the JVM's `System.out` (the terminal, in the CLI).
  `WorkflowJs`'s opt-in `console` bridge is unchanged. Values copied out of the guest now carry a byte and node budget
  (a workflow result: 16 MiB / 1M nodes), so a huge array or a shared-reference DAG is refused instead of exhausting
  the host heap.
- **New tool `ExecuteCode`** (`at.aimon.core.tools.code`, registered by `ExecuteCodeToolProvider`). Offered only when
  the agent opens tools to code in its AGENT.md — new keys `programmatic-tools` (exact names), `programmatic-only`
  (withheld from the direct offer; `READ_ONLY` tools only) and `programmatic-engine` (`auto` / `javascript` /
  `python`) — and an engine can run. Nested calls go through the iteration's `ToolCallDispatcher` on the `CODE` path:
  the same gates as a direct call, never a prompt, a per-script cap on `MUTATING` calls, the fork's `ToolCallQuota`,
  a nested-call limit, and notices and hook feedback collected after the output. A program that times out or is
  stopped at a limit keeps the output it printed before the stop in its error result.
- **New engine SPI `at.aimon.core.programmatic`:** `CodeExecutionEngine`, `ToolCallBridge`, `CodeExecutionRequest`,
  `CodeExecutionOutcome`, `CodeExecutionLimits`, `EngineAvailability`, `OfferFacts`, `ToolGrade`, and
  `CodeExecutionEngineFactory` for `ServiceLoader` discovery. `aimon-graaljs` provides
  `at.aimon.graaljs.code.GraalJsCodeExecutionEngine` and registers its factory.
- **New published module `aimon-code-engine-testkit`:** `AbstractCodeExecutionEngineContractTest`, the contract every
  engine runs (observation, string results, catchable failures, fan-out, timeout, cancellation, limits).
- **Assembly:** CLI `programmatic.enableJs` and `programmatic.limits.*` (the GraalJS engine holder is now built when
  either `cli.enableWorkflowJs` or `programmatic.enableJs` is on and shared by both); `ToolSpec.programmaticEnabled`
  / `programmaticLimits` / `codeExecutionEngines` in `aimon-bootstrap` (the stack alone registers `ExecuteCode`: over
  caller-owned engines, or over engines it finds by `ServiceLoader` and closes in `SCRIPT_ENGINES`; a second
  `ExecuteCodeToolProvider` from `addProvider` or a customizer is refused); starter
  `aimon.programmatic.enabled` and `aimon.programmatic.limits.*`. All off by default.
- **Additive core API:** `EnvironmentDescriptor.isolation()` (`EnvironmentIsolation.HOST` / `SANDBOXED`, empty when
  undeclared; the local environment declares `HOST`), `AgentMetadata` / `AgentDefinition.getProgrammatic()`,
  `ToolOfferContext.programmatic(...)` / `eligible(...)` / `isCodeOnly(...)`, `ToolDescriptor.isOfferable()` /
  `getApprovalVia()`. A direct call to a code-only tool is refused while `ExecuteCode` is offered and can call it; when
  it cannot be offered, `programmatic-only` is ignored (and the reason is a WARN) so no tool disappears. An approval
  asked under another tool's key now names the path, e.g. `'Bash' — via ExecuteCode (Python), 'ExecuteCode(code=…)'`.

### Changed: tool axes are read from a per-offer `ToolDescriptor`; the approval gate knows the call's path

The groundwork of programmatic tool calling (piece B of `docs/design/tool/programmatic-tool-calling.md`; no
`ExecuteCode` tool yet).

- **`Tool.describe(ToolOfferContext)` returns a `ToolDescriptor`** — the offered definition plus every axis
  (side effect, destructiveness, idempotency, concurrency, interrupt, `codeCallable`, `dataReach`, `approvalDelegated`,
  `approvalKey`). The default is the tool's getters and static definition, so no tool changes. The three loops build a
  `ToolOfferContext` per iteration, filter their offer through it and bind it into the iteration's tool context
  (write-once `ToolContextKeys.TOOL_OFFER_CONTEXT`); the side-effect ceiling's refusal, `SideEffectApprovalGate` and
  `RoutineExecutor`'s retry rule read the descriptor instead of the getters.
- **New declarations:** `Tool.dataReach()` (`DataReach.ENVIRONMENT` / `HOST` / `EXTERNAL`, default `EXTERNAL`) and
  `Tool.isCodeCallable()` (default `true`, `false` for `DEDICATED_THREAD`). Every built-in tool declares its reach;
  `Task`, `Skill`, `Workflow`, `WorkflowJs`, `ToolSearch`, `MemoryChat` and the four `Wiki*` tools are not
  code-callable. An architecture test enforces both.
- **MCP:** `McpToolTraits` resolves `openWorldHint` into `DataReach` — `HOST` only for a `TRUST` server that says
  `false`, otherwise `EXTERNAL` (closes TC-15).
- **Breaking:** `SideEffectApprovalGate.denialReason(Tool, ToolUse, ToolContext)` is now
  `denialReason(ToolDescriptor, ToolUse, ToolCallOrigin, ToolContext)`. Answers are remembered under the descriptor's
  `approvalKey` (the tool name unless a tool says otherwise); an `approvalDelegated` descriptor is never asked about;
  a call on the `CODE` path is never prompted — a remembered answer decides it and none refuses it.
- **Hooks:** on the `CODE` path a PermissionRequest or PreTool hook's `ASK` is resolved to a refusal without calling
  the `AskPromptHandler`.
- **New public `ToolCallQuota`** (thread-safe). A fork binds its tool-call budget under the write-once
  `ToolContextKeys.TOOL_CALL_QUOTA`, so a tool that dispatches calls of its own can admit them against it.
- A mocked `Tool` (Mockito) no longer runs `describe`'s default; tests that mock `Tool` and reach the approval gate
  stub `describe` too.

### Changed: every model-chosen tool call reaches the gates through one `ToolCallDispatcher`

The main loop, a fork's loop and a slash-command skill's loop now call the tool gates (allow-list, ceiling,
PermissionRequest, approval, PreTool, the tool, PostTool) through one entrance, `ToolCallDispatcher`, bound into the
loop's tool context under the write-once `ToolContextKeys.TOOL_CALL_DISPATCHER`. Design:
`docs/design/tool/tool-call-dispatcher.md`.

- **A slash-command skill with no dispatcher bound is refused, not run ungated.** `LlmSkillExecutor` used to fall back
  to `ToolExecutionManager.executeAll` when no `SkillToolDispatcher` was bound, skipping every hook and the approval
  gate. It now fails the skill before its first LLM call. `OrcaAgentExecutor` binds one on every slash command, so an
  agent sees no difference; an embedder driving `LlmSkillExecutor` itself binds a dispatcher, or
  `ToolCallDispatchers.ungated(executionManager, registry)` to choose no gates by name.
- **A skill's `allowed-tools` is enforced when a call runs**, not only when the offer is filtered: the skill loop
  narrows the bound dispatcher to the skill's registry and allow-list (`ToolCallDispatcher#narrow`). A call outside it,
  or any permission violation, is an error result for that one call and the skill continues; before, a permission
  violation on the fallback path failed the whole skill with "Permission denied".
- **Hooks see the path a call arrived by.** `PreToolContext`, `PostToolContext` and `PermissionRequestContext` carry a
  required `ToolCallOrigin` (`getOrigin()`; path `DIRECT`, `CODE`, `SKILL` or `REPLAY`), and shell hooks on `preTool`,
  `postTool` and `permissionRequest` receive `AIMON_TOOL_PATH` and `AIMON_TOOL_PARENT_ID`. A call from a slash-command
  skill, reported as `MAIN_AGENT` like any other, is now told apart as `SKILL`.
- **Removed:** `SkillToolDispatcher` and `ToolContextKeys.SKILL_TOOL_DISPATCHER_KEY`. **Breaking:** the three hook
  context builders require `origin(...)`; `SingleToolInvoker.invoke` returns a `ToolDispatchResult` with the hooks'
  feedback and the environment's notices beside the text instead of spliced into it (`ToolDispatchResults
  .toToolUseResult` splices them); `ToolInvocationSpec` requires `origin(...)`.
- An ArchUnit rule now allows `ToolExecutionManager#execute` / `#executeAll` to be called only from
  `at.aimon.core.toolinvocation..`.
- **Removed (breaking):** `EnvironmentNotices.deliver(ToolUseResult, ExecutionEnvironment, String)`. It had no caller
  left once the dispatch paths began handing notices on beside the text, and calling it beside a dispatcher would
  drain the queue a second time and splice the notices in a second place. Drain with `EnvironmentNotices.drain` and
  splice through `ToolDispatchResults.toToolUseResult`, which renders them with `EnvironmentNotices.render`.
- The main loop and a fork's loop answer a tool call whose context has no dispatcher bound with one shared text. It
  is internal (`at.aimon.core.internal`), not public API.

### Changed: `aimon-llm-anthropic` is on Anthropic SDK 3 and API version 2026-10-21

`com.anthropic:anthropic-java` moves from 2.71.0 to 3.3.0. SDK 3 sends `anthropic-version: 2026-10-21`, and that version
answers 400 to `temperature`, `top_p` and `top_k` on every model. Design: `docs/design/llm/request-parameters.md` §3.4.

- **`temperature` and `topP` no longer reach Anthropic.** `LlmModel` values and `llm.anthropic.temperature` /
  `aimon.llm.anthropic.temperature` are still accepted and range-checked, then omitted with one WARN per value and
  model. A model where a low `temperature` had an effect, such as Claude Sonnet 4.6, now samples at the server default
  of 1.0, and nothing replaces it. Models that took only the default, Claude 4.7 and later, sample as before.
- **The API key is sent as `Authorization: Bearer`, not `X-Api-Key`.** The Anthropic API takes either. For a gateway
  behind `AnthropicConfig.baseUrl` that reads only the old header, set `apiKeyHeader(X_API_KEY)` —
  `llm.anthropic.apiKeyHeader: x-api-key` on the CLI, `aimon.llm.anthropic.api-key-header=x-api-key` on the starter.
- **A gateway must accept `anthropic-version: 2026-10-21`,** and must not forward requests to Amazon Bedrock models
  older than Claude 4.7, where this version is unavailable; there is no setting to send the old version.
- **A refusal from a gateway says what to check.** When the server behind `baseUrl` answers 401, 403 or an
  invalid-request 400, the client adds one WARN per client naming the header or the API version as a possible cause.
  The exception is unchanged.
- **The SDK creates its own OpenTelemetry spans** when an application has registered a global tracer provider (spans
  hold no request or response content), and adds trace context headers to its requests. `opentelemetry-api` is a new
  transitive dependency of this module.
- **The Anthropic SDK is now Apache-2.0** (it was MIT).

### Added: a distributed scheduled execution guard on MongoDB

`MongoScheduledExecutionGuard` (new, `aimon-session-mongodb`) is the first `ScheduledExecutionGuard` that sees other
nodes: of all the nodes firing a task, one runs each occurrence, and runs do not overlap. Supplying it to
`SchedulingEngineBuilder.executionGuard(...)` on `multiNode(true)` with a per-node scheduler also turns on the periodic
`reconcile()`. One document per task in the new `scheduled_execution_guards` collection, holding the lease and the last
slot that began. Slots are compared by size, so an older misfire is refused too. A slot more than `maxSkew` (5 minutes
by default) ahead of the server's clock is refused and not recorded, with a WARN naming the cause, so one fast clock
cannot stop a task on every node. With per-node triggers another node then runs that occurrence. With a cluster-wide
scheduler the occurrence is lost, and since Quartz acquires triggers by the local clock a fast node can take occurrence
after occurrence until its clock is fixed, so treat that WARN as an alert. Design:
`docs/design/scheduling/llm-scheduling-agent.md` §6.5.

- **At most once.** The slot is recorded when the run begins, so an occurrence whose node dies is not run again. A Mongo
  failure in `tryBegin` skips the fire; `ScheduledTaskManager` already treated a guard exception that way, and that is
  now in the SPI's javadoc and pinned by a test.
- **Lease** — 30 seconds by default, renewed by a heartbeat thread per lease, so a dead node holds its tasks for one
  lease at most while a long run keeps its own. A run that loses its lease (cut off for longer than one) is logged but
  not stopped: the SPI has no way to.
- **Lifecycle** — application-scoped and owned by the host: close the engine, then the guard, then the `MongoClient`.
- **Migration notes** — new collection: re-run `db/mongodb/init.js`, or let the first write create it. **Do not add a
  TTL index to it**: a lost document forgets the slot, and a late fire of that occurrence runs again. Nothing changes
  unless you pass the guard. Set `socketTimeoutMS` well below the lease: the driver has none by default, and a call to a
  stalled server then blocks instead of failing. On per-node schedulers, set `ScheduledTask.timezone` or run every node
  in the same time zone: otherwise nodes compute different slots and the occurrence runs once per zone.

### Added: scheduled execution history says when a run's outcome is unknown

`ScheduledTaskExecutionHistory.isOutcomeUnknown()` (new; builder `outcomeUnknown(boolean)`, default `false`) is true
when any step of the run reports `StepResult.isOutcomeUnknown()` — its last attempt timed out, so the tool may have done
its work after all. An operations screen no longer has to parse `errorMessage` to tell such a failure from one the tool
reported. Design: `docs/design/scheduling/llm-scheduling-agent.md` §5.4.

- **Migration notes** — the in-memory repository needs no change. An external durable
  `ScheduledTaskExecutionHistoryRepository` must store and read the new field, or every run reads back as known. Rows
  written before the upgrade have no value; read them as `false`, which is what they would have said had anyone asked:
  it does not mean they were not timeouts. `AbstractScheduledTaskExecutionHistoryRepositoryContractTest`'s round trip
  now checks the field.

### Fixed: a scheduled task's timezone is honoured

`ScheduledTask.timezone` was stored and advertised by `schedule_task`, but never reached a scheduler: every task fired
in the JVM's zone. `TaskScheduler.scheduleRecurrently(taskId, cron, ZoneId)` (new overload) now carries it; the
in-memory scheduler computes the next fire in that zone and `QuartzTaskScheduler` sets it on the trigger
(`inTimeZone`). A task without a timezone still uses the two-argument method. `register` refuses an unknown zone id
(`IllegalArgumentException`). Design: `docs/design/scheduling/llm-scheduling-agent.md` §4.4.

- **Migration notes** — an external `TaskScheduler` that implements only the two-argument method gets a default that
  refuses any zone other than the JVM's (`TaskSchedulerException`, and the registration is undone) rather than ignoring
  it. Override the overload. Tasks already stored with a timezone fire at a different instant after the upgrade if
  their zone differs from the node's — that is the fix, but it is a change for anyone who had compensated for it.
  A Quartz JDBC job store keeps triggers created before the upgrade, and the engine does not re-create a trigger that
  exists, so those keep firing in the JVM's zone until the task is disabled and enabled again (or re-registered).

### Changed: scheduled steps are retried only when the tool is safe to repeat

A failed routine step is now retried only if its tool declares `SideEffectLevel.READ_ONLY` or the new
`IdempotencyBehavior.IDEMPOTENT`. A tool that declares neither — every writing tool that has not been audited, since
`MUTATING` and `NON_IDEMPOTENT` are the defaults — runs **once**, whatever the step's `max_retries` says: a timed-out or
throwing attempt may already have done its write. Design: `docs/design/scheduling/llm-scheduling-agent.md` §5.4,
`docs/design/tool/side-effect-axes.md` §8.2.

- **`IdempotencyBehavior`** (new, `at.aimon.core.agent.tool`) and **`Tool.getIdempotencyBehavior()`** (default
  `NON_IDEMPOTENT`). MCP tools read `idempotentHint` under `AnnotationTrust.TRUST`
  (`McpToolTraits.getIdempotencyBehavior()`).
- A failure marked `ToolResult.notRetryable()` is no longer retried in a routine either. An attempt that failed before
  its tool was found (runtime not registered, unknown tool) still keeps its retries.
- A step whose last attempt timed out reports `StepResult.isOutcomeUnknown()`.
- `schedule_task` advertised `max_retries` with `"default": 0` while the executor used 3; the schema now says 3.
- **Migration notes** — a writing tool whose scheduled steps relied on retries must declare `getIdempotencyBehavior()` →
  `IDEMPOTENT`. Test doubles extending `AbstractTool` that exercise routine retries need the same.

### Added: scheduling host hardening — halt, fire slots, runtime checks, policy, reconcile, testkit

Seven gaps a host found while building scheduled execution on top of `SchedulingEngine`. Design:
`docs/design/scheduling/llm-scheduling-agent.md` §5.2, §6.1–§6.4.

- **Halting a routine** — `ToolResult.haltingRoutine(reason)` / `getHaltReason()`: the call's work waits on something
  outside the run (a human approval, say). `RoutineExecutor` records the step as halted (`StepResult.isHalted()`), does
  not retry it, starts no later step and ends the run with `RoutineResult.halted(...)` (`isHalted()`,
  `getHaltReason()`), a `TaskHaltedEvent` and history status `HALTED`. Not a failure: no `TaskFailedEvent`. Inert
  outside routines.
- **Fire slots for the guard** — `ScheduledFire` (new, `at.aimon.core.scheduling.scheduler`): task id, scheduled fire
  time, and the cron slot it folds back to (`UnixCronExpression.previousOrSameExecution`). Schedulers call
  `ScheduledTaskExecutor.execute(ScheduledFire)` (default bridges to the task-id method), the manager calls
  `ScheduledExecutionGuard.tryBegin(ScheduledFire)` (default bridges to `tryBegin(ScheduledTaskId)`), and
  `ScheduledTaskManager.executeFire(...)` / `asExecutor()` are the new entry points. `QuartzTaskScheduler` keeps the
  five-field expression in its job data and folds misfire recoveries back onto the grid in the trigger's zone. A
  distributed guard holds one lease per task and compares the fire's slot with the last one that began;
  `InMemoryScheduledExecutionGuard` keeps its task-id behaviour.
- **Bound runtime checks** — `register` refuses a task whose bound runtime is not in the registry
  (`UnresolvableBoundRuntimeException`; `schedule_task` returns it as an error). On by default;
  `SchedulingEngineBuilder.validateBoundRuntime(false)` turns it off. `unresolvableRuntimePolicy(DISABLE)` disables a
  stored task whose runtime is gone at fire time and publishes `TaskDisabledEvent`; the default `KEEP_SCHEDULED` keeps
  today's behaviour, because web hosts register runtimes lazily.
- **Host policy** — `ScheduledTaskPolicy` (`SchedulingEngineBuilder.taskPolicy(...)`, read by the three scheduling tools
  through `ScheduledTaskManager.getTaskPolicy()`): `resolveBoundRuntimeId`, `checkSchedule` (sees the task as it would
  be stored), `checkAccess(LIST | CANCEL)` (narrows ownership only). A policy that throws refuses. The tools' javadoc
  now says that routine steps run without hooks.
- **Per-node trigger convergence** — `TaskScheduler.scheduledTaskIds()` (default: cannot list; implemented by the
  in-memory and Quartz schedulers) and `ScheduledTaskManager.reconcile()`. `SchedulingEngine` runs it every
  `reconcileInterval` (default 1 minute) only on `multiNode(true)` + per-node scheduler + supplied guard, the same
  condition under which it rehydrates.
- **One node of several** (`multiNode(true)`) — a fire whose bound runtime this node has not registered is skipped
  before the guard is asked, so it does not claim the occurrence from a node that has the runtime;
  `UnresolvableRuntimePolicy.DISABLE` is refused there (one node's miss would disable the task for all). Register,
  cancel, enable/disable and the reconcile pass are serialised on a node-local lock. The periodic reconcile does not run
  behind a supplied node-local guard (`InMemoryScheduledExecutionGuard`, `ALLOW_ALL`).
- **Daylight saving** — `UnixCronExpression.previousOrSameExecution` treats both instants of a repeated wall-clock time
  as on the grid, so a Quartz fire in the second one (cron-utils picks the first) folds onto itself rather than onto an
  hour earlier.
- **Assembled stacks** — `SchedulingSpec.withTaskPolicy`, `withBoundRuntimeValidation`, `withUnresolvableRuntimePolicy`
  and `withReconcileInterval`, wired by `AimonStackBuilder`; a `ScheduledTaskPolicy` bean is picked up by the Spring
  starter. The other three have no starter property — publish your own `SchedulingSpec` bean to set them.
- **`aimon-scheduling-testkit`** (new, **published**) — `AbstractScheduledTaskRepositoryContractTest` and
  `AbstractScheduledTaskInterruptBusContractTest` (moved from the unpublished `aimon-session-testkit`; package
  `at.aimon.session.testkit` → `at.aimon.scheduling.testkit`), plus new
  `AbstractScheduledTaskExecutionHistoryRepositoryContractTest` and `AbstractScheduledExecutionGuardContractTest`.
- **Migration notes** — `ScheduledTaskExecutionHistory.Status` has a new constant `HALTED`; a store that maps it by name
  must accept it. `ScheduledTaskEventListener` gained `onTaskHalted` / `onTaskDisabled` (default no-ops). A call
  `guard.tryBegin(null)` no longer compiles (two overloads); cast the argument. Tests or hosts that register tasks
  against runtimes they never register need `validateBoundRuntime(false)`
  (`SchedulingSpec.withBoundRuntimeValidation(false)` on an assembled stack). Mocks of `ScheduledTaskManager` used with
  the scheduling tools must stub `getTaskPolicy()`.

### Added: per-call usage measurements — applied tier, prompt cache, timing

`MeteringLlmClient` now records what a per-call price needs, taken from the response rather than the request. Guide:
`docs/features/llm/llm-usage-metering.md` §4.

- **`LlmUsageEvent`** (new, `at.aimon.core.llm.usage`) and the default method
  **`LlmUsageRecorder.record(LlmUsageEvent)`** — provider, requested and served model, `TokenUsage`, applied
  `ServiceTier`, `startedAt` / `completedAt` / latency, and an outcome (`COMPLETED`, or `ABORTED` with no usage for a
  stream that broke after it started answering or a call cut by its cancellation token). The default forwards completed
  calls to the existing four-argument method with the measured values as tags (`service_tier`, `cached_input_tokens`,
  `cache_write_tokens`); caller tags under those keys are removed first. Existing recorders keep working, and still
  receive the requested model.
- **`TokenUsage` cache counters** — `withCacheTokens(Integer, Integer)`, `getCacheReadTokens()` /
  `getCacheWriteTokens()` (`OptionalInt`: unmeasured is distinct from a measured `0`). Both are subsets of the prompt.
- **`ServiceTier`** (new, `at.aimon.core.llm`) — `standard` / `fast` / `flex` / `batch`, with unknown values preserved.
  **`LlmResponse.withServedBy(...)`**, `getServedModel()`, `getServiceTier()`; `ChunkAggregator.recordServedBy(...)`
  for the streaming path. `LlmCallMetadata.withoutTags(Set)`.
- **Providers** — OpenAI (Responses and Chat Completions) and Anthropic report the served model, the applied tier
  (OpenAI `default`→`standard`, `priority`→`fast`; Anthropic `priority` preserved) and the cache counters (OpenAI
  cache writes are a measured `0`; Anthropic writes with a one-hour TTL are left unmeasured).
- **Migration notes** — the tag keys `service_tier`, `cached_input_tokens`, `cache_write_tokens`, `cache_usage_known`
  and `context_input_tokens` are now reserved: a caller tag under one of them is removed before recording. Use
  `TokenUsage.isZero()` rather than `equals(TokenUsage.empty())` to ask whether a usage counted anything.
- **Persistence** — `SessionRecordCodec` totals (`cacheReadTokens` / `cacheWriteTokens`) and the session-routing
  `STATUS` / `EVENT` payloads carry the cache counters, written only when measured. A document or map without them —
  anything written before this change, or by a node not yet upgraded — decodes them as unmeasured, never as `0`, so a
  session whose stored totals predate this change keeps reporting its cumulative cache counters as unmeasured. The same
  holds for a session an old node writes during a rolling upgrade: cumulative cache counters are best-effort until the
  whole fleet runs this version.

### Changed: `TokenUsage.getPromptTokens()` is the whole input context on Anthropic

Anthropic's `input_tokens` excludes the prompt cache, so `aimon-llm-anthropic` now adds `cache_read_input_tokens` and
`cache_creation_input_tokens` back. The prompt count, the total and token-based budgets go up for calls that hit or fill
the cache. OpenAI already counted the cache inside its input and is unchanged.

### Added: prompt-cache rates on `ModelPrice`

`ModelPrice` takes optional `cacheReadPricePerMillionTokens` / `cacheWritePricePerMillionTokens` (and a four-argument
`perMillionUsd`). `costOf` prices a cache part at its own rate only when the counter is measured and the rate is set;
otherwise the prompt is priced at the input rate exactly as before. `InMemoryModelPriceTable.withDefaults()` now carries
OpenAI cached-input rates and Anthropic cache read (0.1x) / five-minute write (1.25x) rates, so cost estimates for
cached Anthropic calls are no longer inflated by the whole-context prompt count.

### Added: background monitors (`Monitor` / `MonitorStop`)

An agent can now watch a long-running source and keep working while its events arrive as messages. Opt-in:
`ToolSpec.monitorEnabled(true)`, `aimon.tools.monitor.enabled=true`, or `cli.enableMonitor: true`. User guide:
`docs/features/tool/monitor-guide.md`; design: `docs/design/tool/monitor.md`.

- **`at.aimon.core.tools.monitor`** (new) — `MonitorSource` / `MonitorEventSink` / `MonitorHandle` /
  `MonitorSourceFactory` SPI, the application-scoped `MonitorManager` (batching, rate limit, timeout up to 30 minutes,
  caps, at most one waiting queue entry per monitor), `MonitorStore` / `InMemoryMonitorStore`, and the `Monitor` and
  `MonitorStop` tools (`OrcaMonitorToolProvider`). Built-in sources: `shell` (each stdout line) and `websocket` (each
  text message, over the SSRF-hardened OkHttp client). A host registers its own kinds —
  `ToolSpec.Builder#addMonitorSource`, or a `MonitorSourceFactory` bean.
- **Delivery** — events reach only the session that started the monitor, at the next tool-calling iteration of a
  running turn or before the first LLM call of the next one. An idle session is not woken.
- **Lifetime** — a monitor ends at its source's end, `MonitorStop`, its timeout, the rate limit, the deletion of its
  session (on the deleting node), or stack shutdown. An execution without a session cannot start one.
- **Sources follow the stack's switches** — the `shell` source exists only when `Bash` is enabled;
  `ToolSpec.monitorWebSocketEnabled` / `aimon.tools.monitor.websocket-enabled` turns the `websocket` source off.
  `MonitorManager.Builder#excludeSource` leaves a kind out.

### Added: waking idle sessions for background notifications

An idle session can now be woken when a background notification addressed to it arrives — a monitor's events by
default — so the agent reacts while nobody is typing. Opt-in: `SessionSpec.wake(WakePolicy)` or
`aimon.session.wake.enabled=true`, and in the CLI `cli.enableWake: true`. Design: `docs/design/session/idle-wake.md`.

- **The CLI wakes too** (`cli.enableWake`, off by default): at an empty prompt the REPL is taken back from JLine — a
  widget called from the waker's timer thread interrupts the read — and the wake's turn runs on the REPL thread like a
  typed one, so it renders, asks for approvals and answers Ctrl+C the same way. A half-typed line is left alone, and so
  is the prompt while a cap holds. Same `WakePolicy` defaults; a prompt the user types ends the streak.

- **`at.aimon.session.routing.wake`** (new) — `IdleSessionWaker` listens to the message queue and opens the turn through
  `SessionRouter.submit`, with the drained notifications as its input (wrapped as
  `<system-reminder key="background-wake">`) and the execution attribute `aimon.wake.reason`. `WakePolicy` (kinds —
  `monitor-event` by default, `subagent-task-completed` optional — debounce, hourly and consecutive caps),
  `WakeRequestCustomizer`.
- **`at.aimon.core.agent.session.wake`** (new, in core so backends can implement it) — `WakeLedger` (atomic `update`) /
  `InMemoryWakeLedger` for the caps' counters, `WakeState`.
- **The caps are shared between nodes** with a backend's ledger: `RedisWakeLedger` (Lua compare-and-set, 1-day expiry),
  `PostgresWakeLedger` (`SELECT … FOR UPDATE`; new operator DDL **`V4__wake_ledger.sql`**, so the unshipped
  `V4__indexes.sql` is now `V5__indexes.sql`), `MongoWakeLedger` (version compare-and-set; new `wake_ledger` collection
  with a TTL index in `init.js`). Pass one as `SessionSpec.wakeLedger` or a `WakeLedger` bean; the contract is
  `AbstractWakeLedgerContractTest` in `aimon-session-testkit`.
- **Runs as the session's owner** (`SubmitOptions.principal`) and counts against budgets and quotas like any turn; a
  session without a recorded owner is never woken. A session this node is running a turn for is left to that turn.
- **Nothing is lost on a refused submit**: the drained notifications go back into the queue and the session is tried
  again later. Past its caps a session's notifications wait for its next turn.
- **A reopened session can get the host's options**: `WakeRequestCustomizer` (`SessionSpec.wakeRequestCustomizer`, or a
  bean) fills in the `LiveSessionOptions` / `OpenAttributes` a wake turn reopening an evicted session should carry.
- **Not in the CLI yet.**

### Added: telling a turn that never ran from one that may have (`TurnNotRunException`)

A forwarded turn's failure now says when no node ran it, so its input can be submitted again without running twice.
Design: `docs/design/session/routing.md` §11.3.

- **`at.aimon.session.routing.exception.TurnNotRunException`** (new, extends `IllegalStateException`) with a `Reason`:
  `PURGED`, `NOT_HOLDER`, `UNREADABLE`, `REJECTED`. Every other failure stays a plain `IllegalStateException` — it may
  have run.
- **A release or delete knows what it purged**: it collects the inbox until empty (atomic removal that returns what it
  removed) instead of purging blind, answers each removed message with the new `TURN_RESULT` code `PURGED` (after giving
  its idempotency key back), and names those turns in the `EVICT` payload (`purgedTurns`) so the answer does not depend
  on signal order. No SPI change. A node one release behind reads `PURGED` as `FAILED` and loses only the proof.
- **A retry under a freed key is its own attempt**: a submission that queues its own message no longer adopts an earlier
  forward outstanding for its key (it would have queued under that attempt's turn id, and a late `PURGED` would have
  claimed "not run" for it), and a failure announced for another turn no longer reaches it by key.
- **Waking idle sessions recovers its notifications** when a wake's turn did not run: they go back into the queue and
  the session is tried again after the retry delay; the wake stays counted against the caps, so a refusal that repeats
  stops there (open item W-3 of the idle-wake design).

### Added: line-by-line shell streaming

- **`ShellLineListener#onStderrLine`** (default: nothing) — standard error streams too. `LocalShell` follows its stderr
  capture file unless the call merges the streams. A monitor's failure notice now carries the *last* lines of stderr
  kept as they streamed, not the end of the result's stderr, which is cut to the capture limit from its start.

`ShellFeature.STREAMING` and `VirtualShell#execute(ShellCommand, ExecutionOptions, ShellLineListener)` (default:
refuses). `LocalShell` implements it by reading its stdout capture file as it grows; `WorkingDirectoryShell` forwards
it. A shell that wraps another and forwards `supports(...)` must forward the new method too. A shell may refuse a
foreground streamed call (aimon-sandbox's does, rather than drop `cd`/`export`); stream background work.

### Added: permission delegation

`ToolPermissionDelegationAware` and `PermissionDelegation`: a tool that can do another tool's job names that tool and
a subject, and `DefaultToolPermissionValidator` also judges the call against that tool's allowed-tools entries. The
`Monitor` command form delegates to `Bash` — `Bash(git:*)` plus a bare `Monitor` runs only `git` commands, and a list
without `Bash` runs no command monitor.

### Changed (behaviour change): queued input is addressed to its session

`QueuedInput#getSessionId()` (new, optional). The message queue is one per application and a runtime serves every
session of its agent, so an entry addressed only to the runtime could be taken by another session's turn.
`LiveSession#offerAsync` follow-ups and background subagent completion notices now carry their session, the `NOW`
listener ignores other sessions' entries, and an entry addressed to a session is also drained before the first LLM
call of that session's turn. A completion notice that arrives while the session is idle is therefore read at the start
of the next turn instead of being replayed by the CLI as a turn of its own. Entries without a session behave as
before.

### Renamed: `BackgroundBashOwner` → `BackgroundTaskOwner`

`at.aimon.core.tools.bash.BackgroundBashOwner` is now `at.aimon.core.tools.BackgroundTaskOwner`, shared by background
`Bash` and monitors. No member changed; no alias. See `docs/migration/rename-maps.md`.

### Added: trusted execution policies for subagent forks

A fork launched through `Task` can now run under limits supplied by code — never by the model's `Task` input or a
subagent definition file — and its context can be managed by its spawner's context engine. Design:
`docs/design/subagent/execution-policy.md`.

- **`SubagentExecutionPolicy`** (new) — optional, independent caps on iterations, cumulative tokens, tool calls run and
  wall clock from launch, plus compaction hints (`compactionTokenThreshold`, `contextTargetTokens`), AUTO-compaction
  summary instructions, `inheritContextEngine` and an exit grace period. **`SubagentExecutionPolicyResolver`** (new)
  supplies one per subagent name; install it with the new `TaskTool` constructor that takes one or
  `OrcaAgentRuntimeFactory#withSubagentExecutionPolicies` (exposed to providers as
  `OrcaToolProviderContext#getSubagentExecutionPolicyResolver`, beside a new `getContextEngine`).
- **Refused, not dropped** — `SubagentPolicyCapability` (new); `SubagentExecutor#supportedPolicyCapabilities()` and
  `SubagentExecutionManager#supportedPolicyCapabilities()` (new, default: none). `TaskTool` refuses a policy the
  manager cannot enforce before spawning; the manager refuses it again at run time, and refuses any policy for a code
  behavior. An executor whose own engine is `ContextEngine.passthrough()` (as `OrcaAgentExecutorFactory` builds it)
  does not claim the compaction hints or instructions (`SubagentPolicyCapability.contextAxes()`), so a policy using
  them must inherit a compacting engine.
- **Token cap** — a response that pushes the fork past its budget has its tool calls answered, not run, and the fork
  stops before its next LLM call.
- **Tool-call cap** — calls over the cap are answered with an error result and not run; the fork ends with the new
  **`CompletionReason.TOOL_CALL_BUDGET_EXCEEDED`** (an older peer reads it as `ERROR`).
- **Deadline** — **`ExecutionDeadline`** (new, monotonic) anchored at launch, background queue wait included, and
  held to a parent fork's deadline (`ToolContextKeys.EXECUTION_DEADLINE`, new). It trips the fork's cancellation —
  aborting an in-flight LLM call, firing tool terminators — and the fork reports `WALL_CLOCK_EXCEEDED` rather than
  `INTERRUPTED`; a fork whose deadline passed before it started does not start.
- **Unconfirmed exits** — a foreground fork under a deadline runs on its own thread; one that has not exited a grace
  period after its deadline or cancellation is returned with `SubagentExecutionResult#isExitConfirmed() == false` and
  listed by `SubagentExecutionManager#lingeringRuns()` (`LingeringSubagentRun`, new) until it does.
- **Context** — the fork honours `SHOULD_COMPACT` and the context target as `ContextRequest.budgetForced`;
  `ContextRequest` / `CompactionGuardRequest` gain `compactionInstructions`, handed to the summary of an AUTO
  compaction; `OrcaAgentExecutor` publishes the runtime's engine as `ToolContextKeys.CONTEXT_ENGINE` (new) and a fork
  under `inheritContextEngine` runs under it.
- **Results** — `SubagentExecutionResult#getToolCallCount()`; `TaskTool` attaches a structured
  **`SubagentOutcomePayload`** as the `ToolResult` render payload, and adds an `Exit: UNCONFIRMED` line when the run
  had not exited. A launch without a policy behaves exactly as before.
- **Grace round** — `SubagentExecutionPolicy.Builder#graceRound(true)` (`SubagentPolicyCapability.GRACE_ROUND`): a
  fork that reaches its `max-iterations` or the policy's `maxIterations` makes one more LLM call, opened by a fixed
  final-round reminder, in which no tool runs (the same tool definitions are sent, so the cache prefix holds; any
  tool call in the answer is dropped). It ends with the new **`CompletionReason.MAX_ITERATIONS_GRACE`** — a success
  carrying the answer, whose reason is not successful, like `TRUNCATED`. Skipped, ending `MAX_ITERATIONS` as before,
  when a cancellation, the deadline, a spent budget or a quota would stop the call; also when the call yields no
  text. An older peer reads the new name as `COMPLETED`, since the result's success flag is set.
- **Failing tools stop being run** — `maxConsecutiveToolFailures(n)`
  (`SubagentPolicyCapability.MAX_CONSECUTIVE_TOOL_FAILURES`): a tool whose calls failed n times in a row in a fork is
  not run again there; its calls are answered with an error result and take none of the tool-call budget. A success
  resets the count. A failure the tool marks **not retryable** (`ToolResult#notRetryable()`, below) blocks the tool
  after that one failure instead of n, for the rest of the fork — per tool, not per input, and no later success lifts
  it — and the refusal says so ("reported its failure as not retryable"). Without
  this axis the mark is inert — there is no separate switch.
- **Result shape** — `resultMaxChars(n)` and `resultTruncation(SubagentResultTruncation)` (new enum: `TAIL`, `HEAD`,
  `HEAD_AND_TAIL`) set how much of the answer the foreground `Task` result inlines and which part it keeps;
  `SubagentResultFormatter#truncate` (new). Without them the result is the 32,000-character tail-keep it was.
- **Structured result, never truncated** — `resultSchema(Map)` and `resultPayloadMaxChars(n)` (default
  `DEFAULT_RESULT_PAYLOAD_MAX_CHARS`, 100,000; `SubagentPolicyCapability.STRUCTURED_RESULT`). The fork is offered a
  `ReportResult` tool (`StructuredResultReport.TOOL_NAME`, new) whose input schema is the policy's, whatever its
  `allowed-tools` say; the executor answers it itself — no hook, permission prompt or approval. A payload is checked
  with the shared `ToolInputSchemaValidator` at every level of `properties` / `items` (shape only: `required`,
  `type`, `enum`, `additionalProperties: false`; a `type` may be a list such as `["object", "null"]`, and a `null`
  array item is rejected unless its schema allows `null`) and against the cap as compact JSON; numbers are first
  normalised to the schema (`3.0` → `3` for an `integer`, `1.0` → `1` for an `enum` of `1`). A violation is answered
  with an error naming what to fix, so the fork can correct it and the spawner never sees the invalid value. The last
  accepted payload wins. A report takes none of the tool-call budget, counts for no failure streak, is judged even in
  a batch that spent the token budget, and is the one call honoured in the grace round — unless that response was
  cut off at `max_tokens`. Mixed batches keep the response's order, matched by position. Every result of a fork
  whose policy has a schema is marked as requiring a structured result, including the ones the manager makes itself
  (refusal, exception, unconfirmed exit, rejected background task). `at.aimon.core.base.JsonValues` (new) makes the
  deep immutable copies. `SubagentExecutionResult#getStructuredResult()` /
  `isStructuredResultRequired()`; `SubagentOutcomePayload` gains `structuredResult` and `structuredResultMissing`;
  the `Task` and `AgentOutput` text show the payload as a one-line JSON block after the (possibly truncated) answer
  and before the `Completion reason:` line, or a `Structured result: MISSING` line. `TaskResult` and
  `JsonTaskResultCodec` carry both values (format version unchanged: an older node ignores the new fields). A launch
  whose policy has no result schema behaves, and reads, exactly as before. Design: `execution-policy.md` §8.3.

### Added: tools can mark a failure as not retryable

A tool that knows a failure will not change on retry (a source over a size limit, a denied authorization) can now say
so, and a policy fork stops running it at once (above). Guide: `docs/features/tool/tool-development-guide.md`.

- **`ToolResult#notRetryable()` / `#isRetryable()`** (new) — returns a copy of an error marked not retryable; a no-op on
  a success. Every existing factory still produces a retryable result. `equals` / `hashCode` / `toString` include the
  flag. `ToolExecutionException.notRetryable(message[, cause])` and `#isRetryable()` (new) do the same for a
  `GenericTool`'s `doExecute()`.
- **Carried, not sent** — `ToolExecutionResult#isRetryable()`, `ToolUseResult#notRetryable()` / `#isRetryable()` and
  `ToolUseResult#withContent(String)` (new; replaces the content and keeps the error status, render payload and flag).
  The flag is `@JsonIgnore`, no provider converter reads it, and the session snapshot codec does not write it: a result
  read back from history is retryable. Hook feedback, environment notices and `Message#mapText` keep it; a PostTool
  output rewrite keeps the tool's mark while the result stays an error (a hook may add the mark, not clear it).
  `PostToolContext#originalOutput()` / `#currentOutput()` expose it, and `ToolResult#toToolUseResult(String)` (new)
  turns a hook's rewritten output back into a `ToolUseResult` with it. MCP tool results are always retryable.

### Fixed: `GenericTool` keeps the exception a `doExecute()` threw as a `ToolExecutionException`

`GenericTool#execute` turned a `ToolExecutionException` into `ToolResult.error(message)` (`.notRetryable()` when so
marked) and dropped the exception, so the cause passed to `new ToolExecutionException(message, cause)` or
`ToolExecutionException.notRetryable(message, cause)` never reached `ToolResult#getException()` /
`ToolExecutionResult#getException()`. The exception itself is now attached, cause chain included, on both paths — as
the fallback for any other exception already did. What the model reads is unchanged: the content is still exactly the
message, the not-retryable mark is kept, the exception is `@JsonIgnore` and never copied into a `ToolUseResult`. The
WARN line is unchanged (message only, no stack trace); the stack trace, cause included, is now logged at DEBUG.

### Changed (behaviour change): `ToolDefinition` keeps the input schema's top-level key order

`ToolDefinition` copied its input schema with `Map.copyOf`, whose iteration order is salted per JVM, so the top-level
keys (`type`, `properties`, `required`, …) reached the provider in an order that changed between processes, and with
it the prompt-cache prefix the tool list leads. The copy now keeps the order of the map it is given (pass a
`LinkedHashMap`); it is still unmodifiable and still rejects null keys and values. The Anthropic, OpenAI Chat and
OpenAI Responses converters write that order, which their tests now pin.

### Changed (behaviour change): the request principal books every LLM call of a turn or fork

An execution's request principal (`OrcaAgentExecutionRequest.principal`, `SubagentExecutionRequest.principal`) reached
hooks, the execution environment and the tool context, but not the LLM call metadata — only a compaction summary call
used it. A caller that set the principal on the request alone saw its turn's and its forks' calls metered with no
principal (`LlmUsageKey`), and a fork's summary call booked differently from the main turn's.

- **`LlmCallMetadata.withPrincipal(Principal)`** (new) — a copy with the principal replaced; `null` keeps the current
  one.
- **Main turn** (`OrcaAgentExecutor`) — the request principal now wins over a `principal` on the caller's metadata for
  every call of the turn (the react-loop calls, sub-executions that read the tool context's metadata, compaction).
  With no request principal the metadata's principal stands, as before.
- **Forks** (`SubagentLlmDefaults.effectiveMetadata(String, LlmCallMetadata, Principal)`, new overload; used by both
  `DefaultSubagentExecutor` and the code-behavior path) — the fork request's principal wins over the one inherited
  from the parent. The two-argument overload is unchanged.
- **Usage keys change** for a caller that set a request principal but no metadata principal, or two different ones:
  those calls are now keyed by the request principal.
- **Forks spawned by a scheduled routine** (`Task` from a routine step) are now booked to the task owner, which
  `RoutineExecutor` hands the fork as its request principal; they used to be metered with no principal. Quota was
  already keyed to the owner, so enforcement is unchanged.

### Changed (behaviour change): compaction summary calls carry the caller's principal and tags, not just its span position

An automatic compaction's summary LLM call used to receive only the caller's span position (and, for a main turn, the
request principal), so tags an application attached to a turn — provider routing markers, markers an `LlmClient`
wrapper checks before it lets a call through — never reached the summary call. All three callers now hand the engine
their metadata without its call site; `DefaultCompactionEngine` is unchanged and still supplies `compaction-engine` /
`COMPACTION`, which the caller no longer overrides.

- **`LlmCallMetadata.withoutCallSite()`** (new) — drops `component`, `parentComponent` and `feature`; keeps
  `principal`, `traceId` and every tag, the reserved span tags included.
- **Main turn** (`OrcaAgentExecutor`) — the turn's principal, group key and tags reach the summary call; the request
  principal still wins over one in the turn's metadata, and a turn with no request principal now books its summary
  call to the one in its metadata (it used to carry none). `ContextCaller.principal` is unchanged — still the
  request's.
- **Forks** (`DefaultSubagentExecutor`) — the summary call now carries the principal and tags the fork inherited from
  its caller (forks used to hand over the span position alone), and its group key is the caller's, as the fork's own
  calls are.
- **`/compact`** — the tags of the tool context's metadata travel too, and so does its principal when the request
  names none; the command's own attribution, group key and request principal still win.
- **Tracing off is no longer metadata-free.** A `ContextRequest` built by either executor now carries at least the
  group key, plus the principal and tags when the caller has them. A custom `ContextEngine` or `CompactionEngine` that
  treated a present `callMetadata` as "traced" or "`/compact`" will see it on every automatic compaction.

## [0.3.3] - 2026-10-21

> **This patch release is not compatible with 0.3.2 — an exception to the patch promise in
> [`docs/project/api-stability.md`](docs/project/api-stability.md) §1, made knowingly: aimon-sandbox already requires
> 0.3.3.** Upgrade from 0.3.2 as you would across a minor. The edges a library user hits: `ModelContextLimits` and
> `RollingContextEngine.Builder` lose their auto-compact buffer and ratio members, and setting
> `aimon.context.rolling.auto-compact-ratio` now fails startup (#285); the session log is written as version 2 by
> default, so a mixed-version cluster must pin `v1` and a durable record store needs its segment store (#286); and with
> a sandbox provider, `hooks.json` command handlers need an aimon-sandbox that declares `ShellFeature.ISOLATED_EXECUTION`
> and `ShellFeature.RUN_DIRECTORY`, or `"shell": "host"` (#273, #275).

### Added: parallel foreground `Task` — consecutive subagent calls of one batch run at once, opt-in

Foreground `Task` calls in one LLM response used to run one after another. With
`OrcaAgentExecutorFactory.withDedicatedThreadConfig(DedicatedThreadConfig.enabled(n))`, each run of consecutive
foreground `Task` calls fans out onto dedicated threads — one per call, created for it and never reused, so a late
terminator interrupt dies with its thread instead of hitting a pooled worker's next task. Results still come back in
`tool_use` order, other tools keep their existing rules, and a parent cancel reaches every child. Off by default; with
it off nothing is installed. Design: `docs/design/subagent/parallel-foreground-task.md`.

- **`ConcurrencyBehavior.DEDICATED_THREAD`**, declared by `TaskTool`. The batch gate treats it as `SEQUENTIAL`, so the
  pool path is unchanged; `DedicatedThreadDispatcher` (a `ParallelToolDispatcher` decorator) fans those segments out.
- **`DedicatedThreadConfig`** — `maxThreads` (default 4) bounds dedicated threads across everything one factory built;
  a call that finds no free permit runs inline on the calling thread instead of waiting, so nesting cannot deadlock.
  `maxForkDepth` (default 1) lets only root executions — a session's turn, a routine, a rewake replay; anything with
  no fork ancestor — fan out unless raised; forks now carry their depth
  (`ToolContextKeys.FORK_DEPTH`, `SubagentLaunchContext.getForkDepth()`, read through `ForkAccess`).
- **`ParallelToolDispatcher`** gains two default methods: a `dispatch` overload taking `DispatchOptions` (the fork depth)
  and `routesHarvestTail()`. Existing implementations are unaffected.
- With the feature on, each fork carries its task id as the execution attribute `aimon.subagent.task_id`
  (`ForkAccess.TASK_ID_ATTRIBUTE`) — the fork's **own** id, seen by its hooks and tools. It is not the tracing-side
  `aimon.subagent.received_task_id`, which marks a turn started to deliver a finished background task. The CLI labels
  concurrent forks (`[Subagent] Explore#3fa2c1d0`, `[Tool] (Explore#3fa2c1d0) Read`) and an approval prompt raised
  inside a fork starts with `[task 3fa2c1d0]` (both use `ForkAccess.shortTaskId`). With the feature off the attribute is absent and CLI output is
  byte-identical to before.

### Changed (behaviour change): the same approval question asked concurrently is asked once; the CLI prompt is one at a time

- **`SideEffectApprovalGate`** now shares the question in front of the user per (scope, tool): concurrent calls of the
  same tool in the same session prompt once and share the answer; different questions never wait on each other. Only a
  real answer is shared and remembered: if the asking caller's prompt is cancelled (its thread was interrupted) the
  resulting denial is not stored in the session's approval store, and the callers waiting on that question ask for
  themselves; if the asking caller throws, the waiters retry rather than being told the user did not approve. This
  also changes two configurations reachable with the new feature off — background forks, and a pool-parallel batch of
  `CONCURRENT_SAFE` tools that the gate covers — where the same question used to be asked twice.
- **`InteractiveAskPromptHandler`** (CLI) shows one prompt at a time. A caller interrupted while waiting for the console,
  or already interrupted when its turn comes, is denied without a prompt — for that call only: the gate does not
  remember a denial that came from a cancelled prompt, so the question is asked again the next time.
- **`OutputFormatter.displaySubagentResult`** (CLI) writes its multi-line block in one call so concurrent subagents'
  output cannot interleave inside it. The bytes are unchanged.

### Fixed: an LLM call's cancellation cuts the transport, not the stream, and a cancelled request is never re-sent (aimon-llm-openai, aimon-llm-anthropic)

Both provider clients registered `StreamResponse.close()` as the cancellation lever. On the cancelling thread that closed
the OkHttp response body under the consumer's in-flight read — on HTTP/1.1 a body close *reads* the socket to drain it,
so Okio failed it with `IllegalStateException("Unbalanced enter/exit")` and the consumer stayed blocked until the read
timeout — and then took the reader's lock, so the lever itself blocked. The lever was also registered only after the
stream had opened, so a cancellation during the header wait was not observed until headers arrived, and because the SDKs
retry every `IOException`, an attempt cut during the header wait could be answered with a fresh request.

- **The lever cuts the transport only.** Each cancellable streaming call (a token whose `isSupported()` is true) gets
  an abort object registered with its `LlmCancellation` *before* the request is sent. Its `abort()` is thread-safe,
  idempotent and never throws, and cancels that call's current attempt: `okhttp3.Call.cancel()` on OpenAI, which
  returns at once; on Anthropic, the SDK adapter's future cancel during the header wait and its race-safe response
  close during the body — bounded rather than instant, because with no read in flight that close drains the body on
  the cancelling thread for up to about 100 ms on HTTP/1.1. It closes the adapter's response, never `StreamResponse`
  or its reader. `StreamResponse.close()` now
  runs on the consumer thread only, exactly once, after its own read has unwound — also after an abort. For this the
  OpenAI client is assembled over the module's own OkHttp transport (`OpenAIAbortableHttpClient`; the SDK's adapter
  exposes no safe lever) and the Anthropic client over a decorator of the SDK's adapter
  (`AnthropicAbortableHttpClient`). New public types: `OpenAICallAbortedException` and `AnthropicCallAbortedException`,
  the non-retryable failures of a refused or cut attempt (they surface as `LlmCallCancelledException`).
  `LlmCancellation.onCancel` is unchanged; its Javadoc no longer names `StreamResponse.close()` as a typical lever.
- **No retry after a cancellation.** The transport hook sees every attempt the SDK makes, including its retries, and
  refuses any attempt of a call that was aborted with a type the SDK does not retry, so exactly one request reaches
  the wire. A cancellation that lands during an SDK backoff sleep is observed when the next attempt starts; the sleep
  itself is not cut (`docs/design/llm/cancellation.md` §4.4).
- **Behaviour change: a transport failure after the terminal event returns the whole answer.** Once a mapper has
  recorded the stream's terminal event (`message_stop`, the `finish_reason` chunk, `response.completed` /
  `response.incomplete`), a cut or reset of the trailing transport no longer fails the call as a cancellation or a
  provider failure: the answer is complete and is returned, `STREAM_END` reaches the sink exactly once, and the
  failure is logged (DEBUG under a cancelled token, WARN otherwise). Before, a reset after `message_stop` or
  `response.completed` was a provider failure the gateway retried, discarding a complete answer; on Chat Completions a
  cut between `finish_reason` and the usage chunk now returns the text with empty usage rather than failing.
- **Behaviour change: a close failure after a complete response no longer fails the call.** The response is returned
  and the failure logged at WARN; after a cancellation or a provider failure it is attached to that exception as
  suppressed. The clients no longer close the stream with try-with-resources.
- **Behaviour change: both clients' `close()` now really release the SDK client.** `AnthropicLlmClient.close()` now
  closes the SDK client it built, and with it the transport; it used to test for `AutoCloseable`, which
  `AnthropicClient` deliberately is not, so nothing was closed. `OpenAILlmClient` is now `AutoCloseable` too, and its
  `close()` closes the SDK client and the OkHttp client the module now owns (dispatcher threads, pooled connections).
  Both are idempotent. Calls made after `close()` are not supported (nothing refuses them up front; a cancellable
  Anthropic call then fails as an I/O error). A container that calls `close()` on a client bean it shares — Spring infers `close()` as a
  destroy method — now really shuts that client down, so a client shared beyond the container's lifetime must not be
  registered as a closeable bean.
- A cancellable Anthropic call's header wait now goes through OkHttp's `Dispatcher` (64 concurrent per client, a slot
  held only until the headers arrive); the body phase is uncapped as before. Non-cancellable calls — blocking or
  streaming with `LlmCancellation.none()` (the gateway's non-cancellable streams), or the SDK used directly — open no
  abort object and carry no abort key, so they keep the adapter's synchronous path and take no slot.
- OpenAI's non-cancellable calls run over `OpenAIAbortableHttpClient` too. For the settings this module passes that is
  behaviourally equivalent to the SDK's adapter, not identical: the adapter's Azure cross-origin `api-key` redirect
  interceptor is not replicated, and fixes to the SDK's OkHttp adapter are no longer picked up by an SDK upgrade, so
  each openai-java upgrade re-checks that adapter against this transport (`docs/backlog/interrupt-open-items.md` items
  6 and 8).
- Tests only: `StallingSseServer` moved to `aimon-llm-testkit` and can stall before the headers, hold the chunk
  terminator or reset the connection; the regression tests are `OpenAICancellationTransportTest` and
  `AnthropicCancellationTransportTest`, over the real SDKs and a local HTTP/1.1 server.

Design: `docs/design/llm/cancellation-abort-close.md` (the plan) and `docs/design/llm/cancellation-abort-close-design.md`
(the approved design, with its §11 recording where the build departed); the normative text is
`docs/design/llm/cancellation.md` §4.1 and §4.4.

### Added: a COMPACTION span around each compaction attempt, with the summary LLM call under it (ST-5) (#296)

With tracing on, every compaction **attempt** now leaves one `COMPACTION` span — `compaction:auto` before an
iteration, `compaction:manual` for `/compact` — and the summary LLM span (`feature=compaction`) nests under it. An AUTO
compaction sits under the run root (the TURN, or the SUBAGENT in a fork) as the preceding sibling of the ITERATION it
gates, with `iteration`, `invokerType`, `budgetForced` (only when a budget hint forced it) and, in a fork, `executionId`
attributes; `/compact` sits under its COMMAND span. Inputs: `trigger`, `strategy` (`in-place` / `view` / `rolling`),
`blockingForced`, `messagesBefore`. Outputs, read after the summary is installed: `success`, `outcome` (`compacted` /
`blocked` / `failed` / `interrupted`), `kind`, `trigger`, `preTokens`, `postTokens`, `messagesSummarized`,
`summaryCalls`, `summaryChars`, `discoveredToolCount`; `blockingLimit` / `overBlockingLimit` when the record reports a
limit; the view shape, `summaryTokens` and the absorbed seq range for a rolling compaction; `errorType` / `errorMessage`
on failure; the summary text as `summary` only under a content-capturing policy. No token usage — the LLM children
carry it.

- **Status.** An attempt whose engine threw ends `ERROR` ("Compaction did not complete"); one that failed because the
  execution was cancelled (signal tripped, and the failure is the cancelled summary call or a cancelled PreCompact
  hook's block) ends `INTERRUPTED`, while another failure that merely coincides with a cancel stays `ERROR`; one a PreCompact hook blocked ends `OK` with
  `outcome=blocked`; any other failure ends `ERROR`; a success is `OK`, also when the view is still over the blocking
  limit. `/compact` passes no signal, so it never ends `INTERRUPTED`.
- **No span when nothing was attempted** — under the threshold, the warning band, the circuit breaker, a concurrent
  compaction, a precondition not met, nothing to summarize, no legal cut. The blocking-limit two-summary pass is one
  span with two LLM children. A rolling prune is a span with no LLM child.
- **New public SPI**, with no tracing dependency: `at.aimon.core.agent.compact.CompactionObserver` (`begin` →
  `Attempt.enrich` / `record` / `close`; `none()`, `failSafe()`) and `CompactionStart`, carried by
  `ContextRequest.Builder.compactionObserver(…)` and `CompactionGuardRequest.Builder.compactionObserver(…)` (default
  `none()`, wrapped fail-safe). The tracing implementation is `at.aimon.core.toolinvocation.TracingCompactionObserver`.
  The executor hands `/compact` its observer through the new `ToolContextKeys.COMPACTION_OBSERVER`, set only when the
  command has a span. A custom `CompactionGuard` that relies on the interface's default
  `maybeCompact(CompactionGuardRequest)` drops the observer, so it produces no COMPACTION span.
- **Tracing off is unchanged**: no observer is set, the requests, the summary call's metadata and the command's tool
  context are what they were, and no span is opened. An observer or tracer that throws is swallowed.

### Changed (behaviour change): the summary LLM span moves under COMPACTION; a fork's compaction gate runs before its ITERATION span (ST-5) (#296)

- **The compaction summary LLM span's parent changes** from the TURN (main turn), the ITERATION (fork) or the COMMAND
  (`/compact`) to the new COMPACTION span. A custom `ContextEngine` / `CompactionEngine` that reads the summary call's
  metadata sees `aimon.parent_span_id` name the COMPACTION span; every other field is as before.
- **`DefaultSubagentExecutor` runs its compaction gate before opening the iteration's ITERATION span**, as the main
  turn already did, and hands the engine the fork's own span position (the SUBAGENT span) instead of the iteration's.
  A fork whose gate blocks therefore leaves no ITERATION span — it used to leave one in `ERROR` — and ends with the
  same `Context window exceeded` failure (or `INTERRUPTED`) as before.

### Added: the TURN span records background tasks it received outside the loop or never read (ST-12) (#295)

Closes the two cases #293 left unrecorded, both on the TURN span under the same key family:

- **`subagent.received.unreadTaskIds`** — task ids of completion notifications drained at the tail of the turn's last
  iteration that no LLM call of the turn read, because the turn stopped right after the drain (interrupt, budget,
  quota, compaction block, the iteration cap). The notifications stay in the transcript, so the next turn reads them — unless the turn is rewound or
  retried, which removes them with the turn's other messages (they are already gone from the queue).
  Key: `OrcaAgentExecutor.UNREAD_SUBAGENT_TASK_IDS_ATTR`.
- **`subagent.received.taskIds` on a TURN** — set when the turn was started to deliver a notification and carries the
  new execution attribute `aimon.subagent.received_task_id` (`SubagentTaskCompleted.RECEIVED_TASK_ID_ATTRIBUTE`, a
  `String` task id). The CLI's between-turn drain now sets it when it replays a completion notification; other
  replayed input still goes through the slash-command routing as before. Like any execution attribute, the value also
  reaches the turn's tools and hooks, and the subagents it forks inherit it. An embedder with its own between-turn drain sets the same attribute to get the
  record.

### Changed (behaviour change): a cancelled LLM call's span is INTERRUPTED, not ERROR; LLM spans add `stopReason` and streaming `ttftMs` (#294)

`TracingLlmClient` records more of each LLM call:

- **`stopReason`** in the outputs whenever the provider reported one (`END_TURN`, `TOOL_USE`, `MAX_TOKENS`, …), so an
  answer cut at `max_tokens` is visible in the trace. It is a summary field and is recorded under every payload policy.
- **Streaming calls** carry `streaming=true` and `ttftMs`: milliseconds from the call's start to the first content
  chunk (text, reasoning or a ready tool_use; the end marker does not count) handed to the sink the client was given.
  Under `LlmCallGateway` that is the gateway's per-attempt sink, so the value is the provider's latency for that
  attempt, not what an end user saw behind the gateway's buffering. `ttftMs` is absent when the stream delivered no
  content. Chunks reach the caller's sink unchanged. Constants:
  `TracingLlmClient.STREAMING_ATTR`, `TracingLlmClient.TTFT_ATTR`.
- **A cancelled call** (`LlmCallCancelledException` on a call whose `LlmCancellation` token was cancelled) now ends
  `INTERRUPTED` — it used to end `ERROR` — matching the TURN and SUBAGENT status rule. Anything that counts or alerts
  on ERROR LLM spans stops seeing requested cancellations. The exception is still rethrown. A cancellation nobody
  requested (the token is not cancelled, or the overload takes no token) and one that reaches the client as another
  exception type are still `ERROR` — the rule `DefaultCompactionEngine` applies to the same exception.
- **Fail-safe span start and recording.** A tracer that throws while opening the LLM span used to fail the LLM call;
  the span now falls back to a no-op and the call goes ahead untraced (`Spans.startChildSafely`), as the executors
  already did. Recording is fail-safe too: a span whose setters throw neither fails a call that succeeded nor
  replaces the exception of one that failed.

### Added: TURN `finalAnswer` under FULL; ITERATION `subagent.received.taskIds` (#293)

- **TURN `finalAnswer`.** Under a content-capturing `TracePayloadPolicy` (`FULL`) the TURN span's outputs now carry
  the turn's final answer as `finalAnswer`, truncated to the policy's `maxChars` — the rule the SUBAGENT span's
  `finalAnswer` already followed. It goes through the `SpanRedactor` like every payload, but that redactor is
  key-based: free text is not scanned, so a secret the model repeats in its answer is stored as written.
  `finalAnswerChars` stays the untruncated length, so a cut answer can be told from a short one. Under the default
  summary-only policy the outputs are unchanged. A turn with no final answer records `finalAnswerChars: 0` and no
  `finalAnswer`, as before.
- **`subagent.received.taskIds` on ITERATION spans.** When background-subagent completion notifications are drained
  into a running turn, the iteration whose LLM call first reads them records their task ids, comma-separated in drain
  order. That iteration is normally tagged `loop.transition=QUEUED_INPUT` (`BUDGET_COMPACT` with a drain note when a
  budget compaction coincides). Each id matches the `taskId` attribute of that task's SUBAGENT span, so a background
  result can be followed from where it ran to where the parent received it. Two cases record nothing: a turn that
  stops right after the drain (interrupt, budget, quota, the iteration cap), and a notification that arrives while the
  parent is idle, which the caller's between-turn drain delivers as a new turn — backlog ST-12. The attribute key is
  `OrcaAgentExecutor.RECEIVED_SUBAGENT_TASK_IDS_ATTR`.
- **Queued-notification metadata keys are now constants** on `SubagentTaskCompleted` (`QUEUED_KIND_KEY`,
  `QUEUED_KIND`, `QUEUED_TASK_ID_KEY`, `QUEUED_OUTCOME_KEY`, and `notifiedTaskId(Map)`). The wire values
  (`kind=subagent-task-completed`, `taskId`, `outcome`) are unchanged.

### Fixed: the stand-in rg timeout and cancellation tests no longer fail on macOS (tests only) (#289)

`RipgrepControlStoreTest`'s stand-in rg cases wrote fresh `#!/bin/sh` stand-ins for every test and executed them inside
the timed region. On macOS 13+ the first `execve` of a new executable written by a process with app provenance waits
for syspolicyd's Gatekeeper scan, which is serialised machine-wide; with other unsigned binaries being built on the
same machine (about 20 seconds each) the stand-in queued behind them, so the timeout case killed an rg that had not
started yet (no pid file) and the cancellation case ran 62 seconds against a 10-second limit, while Linux CI passed.
The stand-in cannot become an exported function as in the release-gate fix (#288) — `RipgrepContentSearch` executes the
configured path directly with rg's arguments — so the stand-ins are now written once per class and each executed once
with a `--warm-up` argument rg is never given first, which pays the scan before any test starts. The scan's verdict
is cached per file, so the timed regions measure only the search; every assertion is unchanged.

### Fixed: the release-gate refusal tests no longer time out on macOS (tests only) (#288)

`ReleaseGateMatchesCiGateTest`'s key-refusal cases put a freshly written `#!/bin/sh` stub `git` on `PATH` and
executed it. On macOS 13+ the first `execve` of a new executable written by a process with app provenance waits for
syspolicyd's Gatekeeper scan, which is serialised machine-wide and was observed at 19–75 seconds per unsigned file; with
other unsigned binaries being built on the same machine the stub queued past the harness's 30-second timeout, so the
cases failed locally while Linux CI passed. The stub is now a bash function passed in `BASH_FUNC_git%%` with an empty
`PATH`, so the harness executes nothing but bash; the refusal assertions, including the call log that pins the
refusal's ordering, are unchanged, and a self-check fails the test if bash did not import the function.

### Changed (behaviour change): the session log is written as version 2 by default (#286)

Every assembly now writes the session log as version 2 unless told otherwise: `SessionSpec.logWriteFormat`, Spring
`aimon.session.log-write-format`, the CLI's `cli.sessionLogWriteFormat`,
`OrcaAgentRuntimeFactory.withSessionLogWriteFormat`, `DefaultContextEngine.Builder.writeFormat` and the
`DefaultTranscriptManager` constructors that take no format all default to `V2`. Version 2 keeps the log append-only — compaction, prompt-too-long recovery and pruning are recorded in the view
state instead of rewriting the log, so memory ingest and rewind see the original messages — and it is what the rolling
context engine needs, which therefore now starts without any setting.

- **Mixed-version clusters must pin `v1`.** A node of a build that cannot read version 2 cannot load a record a
  version-2 node wrote, and records stay version 2 once written. Until every node runs a build that reads version 2,
  set the write format to `v1` explicitly (session-log §7.3).
- **Supply a segment store with a durable record store.** Over a supplied record store with no
  `SessionLogSegmentStore`, nothing is sealed: each record keeps its whole history and every save rewrites it. The
  stack reports this as the `session-log-sealing` degradation, and the Spring starter **fails startup** on it (a
  `SessionRecordStore` bean, no `SessionLogSegmentStore` bean, `log-write-format=v2`). Register the backend's segment
  store (`PostgresSessionLogSegmentStore`, `MongoSessionLogSegmentStore`, `RedisSessionLogSegmentStore`) as a bean or
  pass it to `SessionSpec.segmentStore(...)`, or pin `v1`. An application `InMemorySessionRecordStore` bean is paired
  with an `InMemorySessionLogSegmentStore` instead, as the stack's own in-memory default is.
- **A one-message turn is no longer summarized.** The version-2 view keeps the tail verbatim and summarizes only what
  comes before it, so a compaction over a lone user message has nothing to summarize; version 1 rewrote it in place.
- **`DefaultContextEngine.builder()` with a custom `CompactionGuard`** (anything but `DefaultCompactionGuard` /
  `NoOpCompactionGuard`) or a `CompactionEngine` that does not summarize now fails `build()` unless it declares
  `.writeFormat(SessionLogFormat.V1)`. The in-tree adapters over the version-1 compaction SPI
  (`OrcaAgentRuntime.Builder` without a context engine, `CompactCommand(CompactionEngine, CompactionGuard, ...)`,
  `DefaultSubagentExecutor(..., CompactionGuard)`) declare it themselves, so their behaviour is unchanged.

### Changed (behaviour change): auto compaction starts at one ratio of the effective window; per-agent `context` policy (#285)

Auto compaction now starts at `autoCompactRatio × effective window` (effective = window − 20,000 reserved output),
default **0.8**, for every model and for both context engines. The fixed 13,000-token buffer below the window and the
rolling engine's own 0.6 ratio are gone. Warning stays 20,000 below the start point (never below 0) and the blocking
limit stays 3,000 under the effective window.

| Model window | Default engine before | Rolling engine before | Both engines now |
|---|---|---|---|
| 128K | 95,000 | 64,800 | 86,400 |
| 200K | 167,000 | 108,000 | 144,000 |
| `gpt-6*` 1.05M | 95,000 (fell to the 128K default) | 64,800 | 824,000 |

- **AGENT.md `context` block** — `max-window-tokens` caps the window the agent uses (`min(model window, cap)`, never
  raising it; at least 40,001) and `auto-compact-ratio` (0.1 – 1) replaces the model entry's ratio. Applied per resolved
  model in the agent's own turns; subagent, skill and workflow forks have no compaction gate. Unknown keys, an empty
  `context:`, a fractional or out-of-range cap and a non-numeric ratio fail parsing. Code-defined agents use
  `DefaultAgent.Builder.contextPolicy(ContextPolicy)`.
- **`gpt-6` window** — `InMemoryModelContextWindowRegistry.withDefaults()` maps the `gpt-6` prefix (`gpt-6.1-*`
  included) to 1,050,000 tokens.
- **Removed**: `ModelContextLimits.autoCompactBuffer` / `getAutoCompactBuffer()` / `DEFAULT_AUTO_COMPACT_BUFFER`;
  `RollingContextEngine.Builder.autoCompactRatio`, `getAutoCompactRatio()` and `DEFAULT_AUTO_COMPACT_RATIO`. Added
  `ModelContextLimits.autoCompactRatio` / `DEFAULT_AUTO_COMPACT_RATIO` and `toBuilder()`.
- **Spring Boot starter**: setting `aimon.context.rolling.auto-compact-ratio` now **fails startup**, naming AGENT.md
  `context.auto-compact-ratio` as the replacement.

### Security (narrowing) · Changed (behaviour change): hooks no longer run from agent-writable staged copies (#275, EE-109)

> **Required with a sandbox provider: aimon-sandbox with `ShellFeature.RUN_DIRECTORY` support, or `"shell": "host"` on
> each `hooks.json` command handler that names `AIMON_HOOK_DIR`.** Such a handler placed in an environment whose shell
> does not declare the feature is not run (`RUN_DIRECTORY_UNSUPPORTED`), and a guard then blocks every matching tool call
> unless it declares `failOpen`. Upgrade core and aimon-sandbox together, or move those handlers to `"shell": "host"`
> first. Handlers that do not name the variable, and every handler under the local provider, are unaffected. The
> sandbox side is tracked as EE-114 and [kangwoo/aimon-sandbox#33](https://github.com/kangwoo/aimon-sandbox/issues/33).

An operator's in-environment hook runs as the same uid as the agent's shell, so anything it reads from the workspace
the agent can rewrite. This change closes the two windows that did not need the hook to be running — a staged copy
trusted after its first check, and a checked copy reopened by path — without introducing a privilege boundary. Design
and departures: `docs/design/tool/execution-environment-ee109-hook-tamper-narrowing.md`; backlog EE-109 and EE-111
(closed), EE-113 – EE-116 (new). The follow-ups from the aimon-sandbox implementation (#283, F1–F4 under EE-114) are
folded into the bullets below; their design is `docs/design/tool/execution-environment-283-run-directory-followups.md`,
and EE-117 – EE-118 (new) hold its open questions.

- **Staged copies are checked on every call.** `ExecutionEnvironment.stage()`'s contract now says an existing copy is
  checked against the resource's content key on every call, never served because an earlier call checked it.
  `LocalStaging` re-lists and re-hashes the copy each time (bounded by the staging limit) and copies again on a
  mismatch; files that are not the resource's (`__pycache__`) are removed at every call, not only the first. A copy a
  skill script rewrote is restored at the next `stage()`.
- **A hook's files travel with the command.** New shell SPI: `RunDirectory`, `ExecutionOptions.getRunDirectory()` /
  `Builder.runDirectory(...)` (carried by `toBuilder()`), `ShellFeature.RUN_DIRECTORY` and
  `RunDirectoryIntegrityException`. A shell that declares the feature places the given bytes in a fresh directory for
  that one command, exports it in the named variable (over the same name in `getEnvironment()`), and removes it
  afterwards; bytes that travelled through something the agent can write are checked against digests before the
  command starts. `LocalShell` declares it (`aimon-run-*` under `java.io.tmpdir`, 0700 / 0600). The builder refuses what
  no shell could place, so a shell can rely on it (#283): at most `RunDirectory.MAX_TOTAL_BYTES` (4 MiB, public, the
  cap a shell sizes its transfer for), no path with a control character (`Character.isISOControl`: U+0000–U+001F,
  U+007F, U+0080–U+009F, escaped as `\uXXXX` in the message), and no path that is both a file and the parent directory
  of another. A raise of the cap is an SPI change: shells that check it must be rebuilt and released first.
- **`AIMON_HOOK_DIR` (environment placement) is a per-firing run directory, not a staged copy.** Core reads and hashes
  the layer's `hooks/` at every firing (an edit still runs from the next firing) and hands the bytes to the shell; no
  `.aimon-staged/hooks-*` copy is made any more, so nothing of the user layer lands in the workspace. A script that
  writes beside itself loses that file at the next firing. `hooks/` is capped at `RunDirectory.MAX_TOTAL_BYTES`,
  4 MiB (`.stageignore` excludes); over that, or unreadable, is `HOOK_DIR_STAGING_FAILED`. Host placement is unchanged.
- **A skill hook's `AIMON_SKILL_DIR` is a per-firing run directory** of the skill as loaded (checked against its
  content key, kept in a bounded in-memory cache) where the shell declares `RUN_DIRECTORY`. That holds while the
  skill's entry stays in the cache (32 MiB, least recently used first); once it is evicted, a skill edited since load
  runs as it is now (EE-3), as when no staged copy of the loaded version exists. Elsewhere, or for a skill
  over 4 MiB, it is still the staged path — now checked on every firing — and one WARN per shell class and skill says
  so. The skill **body**'s `${AIMON_SKILL_DIR}` is unchanged. The stdin payload of a skill hook no longer carries
  `skill_dir` (the shell decides the value); the variable is still set. A provider's `maxStagedBytes` no longer bounds
  a skill hook that gets a run directory. **A skill inside the workspace loses its in-place directory:** `stage()`
  answered such a skill with its live source directory, so a hook saw the source's file modes, the files
  `.stageignore` excludes and any edit since load. A run directory holds only the listed files, as loaded, all 0600 — a
  guard that runs `"$AIMON_SKILL_DIR/scripts/guard.sh"` directly now exits 126 and blocks. Run scripts through an
  interpreter (`bash "$AIMON_SKILL_DIR/scripts/guard.sh"`), as `docs/references/aimon-skill-extensions.md` advises.
- **Hook and isolated commands keep no I/O file reachable by name (local, on Unix).** `LocalShell` unlinks a hook's or
  isolated command's capture files as soon as the process has started and reads them through descriptors opened
  before, and feeds its stdin through a pipe. On Windows an open file cannot be unlinked, so the capture files keep
  their names until the command ends (not tested on Windows). Model-facing commands are unchanged.
- **New not-run causes.** `ShellHookOutcome.Unrun.RUN_DIRECTORY_UNSUPPORTED` (fail closed, like
  `ISOLATION_UNSUPPORTED`) and `HOOK_FILES_TAMPERED` — the shell found the placed files, or the hook's input (a stdin it
  uploaded, with or without a run directory), changed and did not run the command (#283; the deny reason reads "the
  hook's files or input changed before the run"). **`HOOK_FILES_TAMPERED` blocks a guard whatever `failOpen` says**,
  as `CANCELLED` does: it is evidence of tampering, and honouring `failOpen` would let whoever can touch the files
  switch the guard off. Observer events only log it.
- **Changed (#283): a hook file name a run directory cannot place is refused, not placed or staged.** On a shell that
  declares `RUN_DIRECTORY`, a skill or `hooks/` directory holding a name with a control character, or a file and a
  directory of one name, is `STAGING_FAILED` / `HOOK_DIR_STAGING_FAILED`: a guard blocks unless it declares `failOpen`
  (it is the hook's own defect, not tampering), and a skill within the cap does not fall back to staging. The names
  this newly reaches are DEL and C1 controls from a local source — the local filesystem's scan already refused C0 ones
  (`\n`, `\r`, `\t`) — and any of them from another source (S3, GridFS, an in-memory filesystem), which the shell used
  to place or fail on (`EXECUTION_FAILED`). Rename the file, or list it in `.stageignore`.
- **Docs (#283): what a hook leaves running.** `ExecutionOptions.isHook()` / `isIsolated()` and the hook guides say an
  execution environment may end what a hook started and left running (`cmd &`) when the hook ends; aimon-sandbox does,
  about half a second after the hook exits. `LocalShell` leaves it running (a timeout, cancellation or interrupt ends
  the descendants still reachable), but removes the run directory at once. The guide no longer advises a report hook
  to hand long work to the background: work that must outlive the hook goes to something that is not its process.
- **Embedders.** `ShellActionExecutor` gains `run(action, context, env, stdin, Optional<StagedResource>)`; its default
  stages the skill and exports the path, as every executor did before, so a third-party executor keeps working.
  `DefaultShellActionExecutor` overrides it. A replacement environment executor for `hooks.json`
  (`HookHotReloadBootstrap.Builder#environmentShellExecutor`) that honours `AIMON_HOOK_DIR` must now hand the files to
  the shell as a run directory rather than staging them.
- **What remains (by design, see EE-113).** A same-uid agent can still interfere with a hook *while it runs*: rewrite
  its run directory between the shell's check and the interpreter opening a file, inject into its stdin or output
  through `/proc`, or signal it into a timeout. Only `"shell": "host"` is out of reach of an agent whose shell runs in a
  sandbox; under the local provider the agent's `Bash` is the host user, so no placement is. The hook guides say so.

### Fixed: a skill edited, then reverted and reloaded, is staged as reloaded (#281)

`LocalStaging` remembered what an edited skill was staged as (EE-3) and kept staging that for the provider's
lifetime, even after the source was reverted and the registry reloaded it under its original content key. A call that
finds such an answer now first hashes the source's recorded files (no copy is written); if they are back at the loaded
version, the resource is staged as loaded. While the source differs, each `stage()` reads it once more. The bug was
older than EE-109.

### Changed (behaviour change): `hooks.json` commands and fork hooks run in the execution's environment (#273)

> **Required with a sandbox provider: aimon-sandbox with `ShellFeature.ISOLATED_EXECUTION` support, or `"shell": "host"`
> on each `hooks.json` command handler.** A command placed in an environment whose shell does not declare the feature is
> not run (`ISOLATION_UNSUPPORTED`), and a guard then blocks every matching tool call. No shipped assembly combines
> `hooks.json` with the sandbox today; the CLI pins the local provider, whose `LocalShell` declares the feature. The
> sandbox side is tracked as EE-111 and [kangwoo/aimon-sandbox#31](https://github.com/kangwoo/aimon-sandbox/issues/31).

A hook now runs in the environment of the execution it is about, and on the host only when there is no execution.
Before, operator `hooks.json` commands always ran on a host shell, so a `preTool` policy hook could not see the
workspace it polices under a provider that gives executions another environment. Design and departures:
`docs/design/tool/execution-environment-ee48-ee52-ee81-hooks-in-environment.md`; backlog EE-48, EE-52 and EE-81
(closed), EE-109 – EE-112 (new).

- **Placement.** A `command` handler with no `"shell"` key runs in the execution's environment on events that fire
  inside an execution (`preTool`, `postTool` and the rest), and on the host on `onSessionStart`, `onSessionEnd` and
  `onConfigReload`. `"shell": "host"` keeps a handler on the host on every event; `"shell": "environment"` forces the
  environment (skipped with a WARN on the three out-of-execution events). A firing with no execution behind it — the
  `subagentStart` of a subagent the agent-scoped workflow runner (background `Workflow`) launched, and its
  `subagentStop` only when that subagent never resolved an environment — runs on the host
  (`HookContext.hasExecution()`). A context that has an execution but carries no environment (a hand-built
  `ToolContext`, a third-party `CompactionGuard` that does not forward one) is now `notRun(NO_ENVIRONMENT)` where it
  used to run on the host; guards block. The remedy is `"shell": "host"`. One exception: `subagentStart` and
  `subagentStop` judge "no execution" from the spawner's environment, so the `subagentStart` of a `Task` called from
  such a hand-built `ToolContext` reads as a firing with no execution and runs on the host.
- **An isolated exec.** A command placed in the environment runs as a separate exec, not in the agent's shell session:
  it sees none of the agent's `export`s (`PATH`, `BASH_ENV` …) or its `cd`, and starts at the environment's root with
  the environment's base variables. Core sets no `PATH`. New SPI: `ExecutionOptions.isIsolated()` /
  `Builder.isolated(boolean)` (carried by `toBuilder()`) and `ShellFeature.ISOLATED_EXECUTION`, declared by
  `LocalShell`. In an isolated workflow branch the command runs on the branch's base environment (the end of
  `isolatedFrom()`), so under the local provider it runs at the workspace root, not in `.worktrees/{key}/`; relative
  writes land in the workspace root and are not promoted by a merge. Skill-declared hooks are not isolated and are
  unchanged.
- **The CLI's `hooks.json` commands run in the workspace root, for every event.** The host shell used to run in the
  JVM's `user.dir`; it is now rooted at the workspace root (the jar's directory under `java -jar`, otherwise
  `user.dir`), where environment-placed commands, the agent's `Bash` and the project-layer `hooks.json` already are.
  Nothing changes when the two are the same (an IDE run, `./gradlew :aimon-cli:run`, launching from the jar's
  directory). Under `java -jar modules/aimon-cli/build/libs/aimon-cli-*.jar` run from the repository root, relative
  paths in commands now resolve against the jar's directory.
- **`AIMON_HOOK_DIR`.** A command that names it gets its layer's `hooks/` directory: the host path on the host, a copy
  staged into the environment otherwise (re-scanned at every firing, so an edited script runs from the next firing). A
  missing `hooks/` makes the handler inapplicable (startup stops under a guard event); a staging failure is
  `notRun(HOOK_DIR_STAGING_FAILED)`. A staged copy sits in the agent-writable `.aimon-staged/`, and the user layer's
  scripts become readable by the model's file tools there; `"shell": "host"` keeps them out of reach (EE-109,
  [#275](https://github.com/kangwoo/aimon-core/issues/275)). A
  command placed in an environment that names a host `.aimon` path and exits 126/127 gets a hint in its deny reason.
- **`asyncRewake`.** A command handler with no `"shell"` that declares `asyncRewake` on a rewake-capable event stays on
  the host (the replay fires outside any execution), with a WARN that `"shell": "host"` silences. The WARN is logged
  each time the config is applied, so it repeats on every hot reload.
- **`"shell"` is strict.** An unknown value, or `"shell"` on a handler that is not a `command`, fails the parse:
  startup stops and a hot reload keeps the previous config.
- **`subagentStop` runs in, and carries, the fork's environment** (EE-52); `subagentStart` keeps the spawner's, since
  the fork's is not resolved yet. `SubagentExecutionResult` gains `withExecutionEnvironment` /
  `getExecutionEnvironment()` (a live handle, not part of the value). Under today's sandbox the difference is only the
  fork's `exec:` shell state, which an isolated `hooks.json` command does not read.
- **A fork-mode skill body's `${AIMON_SKILL_DIR}` is the fork's staged path** when the fork runs in another
  environment and the body names the variable (EE-81). A staging failure there fails the fork before `onStart`. New
  API: `ForkGoalRenderer`, `SubagentLaunchContext.Builder#forkGoalRenderer`,
  `SubagentExecutionRequest.Builder#forkGoalRenderer`, `SkillRenderContextAccess.builderFor(Skill, ToolContext,
  ExecutionEnvironment)`, `RenderContext#toBuilder()` and a default `SkillForkExecutor#fork(Skill, String,
  ForkGoalRenderer, ToolContext)` that a custom executor need not override (it then keeps the spawner's path).
- **Embedders.** `HookRegistryApplier` takes a host and an environment executor; the four-argument constructor is
  deprecated and now feeds only host-placed handlers, as does `HookHotReloadBootstrap.Builder#shellExecutor(...)`. The
  environment side defaults to the new `IsolatedShellActionExecutor`; `Builder#environmentShellExecutor(...)` replaces
  it, and a replacement must export `AIMON_HOOK_DIR` itself (`ShellAction#getScriptDirectory()`). Also new:
  `ExecutionOrHostShellActionExecutor`, `HookScriptDirectory`, `HookHandlerSpec.Shell` / `getShell()`,
  `ShellHookOutcome.Unrun.ISOLATION_UNSUPPORTED` and `HOOK_DIR_STAGING_FAILED`, `SkillHookEnv.AIMON_HOOK_DIR`,
  `SubagentStartContext` / `SubagentStopContext.Builder#spawnedOutsideExecution`.

### Fixed: scheduled routine forks are charged to the task owner's usage quota (#267)

A scheduled routine called tools without a turn, so its steps' context carried no `QuotaGuard`, and a `Task`,
`Workflow` or fork-mode skill step ran its subagent unmetered even though the task has an owner. An owner who had used
up a principal quota in sessions could run the same LLM work through a cron task. Design and departures:
`docs/design/agent-execution/usage-quota-routine-forks.md`; backlog UQ-2 (routine half closed, the app-invoked
`WorkflowRunner` half still open).

- **One guard per routine run.** With a quota factory wired, `RoutineExecutor` resolves one guard per run: no
  session (so no `SESSION` scope), the task owner as principal, and the run's execution attributes. Every step and
  retry shares it, and so do the forks the steps start, background ones included. An inline (non-fork) LLM skill
  called from a step is metered by it too.
- **The forks stop, not the steps.** Every LLM call a step can reach — a fork's iterations, an inline skill's calls —
  already checks the inherited guard before it is made, so an over-quota owner's forks stop before their first LLM
  call. The executor refuses no step: steps that call no LLM (`Bash`, `Read`) run whatever the owner has spent, as
  before. A forked skill's stop fails its step with `QUOTA_EXCEEDED` in the error; `Task` reports it, like any fork
  stop, as a `Completion reason: QUOTA_EXCEEDED` line in a successful result, so such a run can end as a success
  (backlog UQ-4).
- **No retry into the same wall.** An attempt whose error carries a fork's or skill's quota stop
  (`Execution stopped: QUOTA_EXCEEDED`), while the guard still reports a violation, is not retried: the step fails at
  once, without its backoff, with `Execution stopped by quota: … (last attempt: …)`. Any other failure keeps its
  configured retries, including one that merely names `QUOTA_EXCEEDED`, such as a cloud CLI's resource quota.
- **A WARN when a run that did less is filed as a success.** A metered run that completes while the guard reports a
  violation logs `Routine run for task '…' completed while its owner's usage quota is reached (…)`. It refuses
  nothing; it is what to alert on until a quota stop reaches `RoutineResult` structurally (backlog UQ-4). It also fires
  for token-free routines, since the guard cannot tell what the steps did, so alert only on tasks with an LLM step.
- **Only with a `QuotaSpec` ledger.** `AimonStackBuilder` hands the scheduling engine the same factory it gives the
  executors. Without a ledger the factory is disabled: no guard is resolved, the steps' context has no `QUOTA_GUARD`,
  and routines behave exactly as before.
- **New API (additive):** `RoutineExecutor#withQuotaGuardFactory(QuotaGuardFactory)` and
  `SchedulingEngineBuilder#quotaGuardFactory(QuotaGuardFactory)`. The latter is the LLM **usage** quota; the builder's
  existing `quotaManager` / `defaultMaxQuota` still cap how many tasks a runtime may schedule.

### Added: a shared `SessionRecordStore` contract suite (tests only) (#266)

The Postgres, MongoDB and Redis record-store integration tests restated the same cases separately and had begun to
drift: each checked a round trip the others did not. They now extend one `AbstractSessionRecordStoreContractTest` (22
cases) in the unpublished `aimon-session-testkit` and keep only what needs raw backend access — Redis 8 cases, Mongo 1,
Postgres none. Design and departures: `docs/design/session/session-record-store-contract.md`; backlog SO-7 (closed).

- **Six subjects.** The three backends (`integrationTest`), and in the unit tier `InMemorySessionRecordStore`,
  `DefaultSessionStore`'s fenced record view and the bootstrap's `LateBoundFencedRecordStore` — so a decorator that
  inherits the owner-refusing `provision` default instead of forwarding fails the build.
- **New coverage per backend, no backend change.** NUL bytes in the transcript and system prompt (new for Mongo and
  Redis), tool-input keys with `.` and a leading `$` (new for Postgres), `$`-prefixed `agentRef` and owner values (new
  for Postgres and Redis), and session ids containing `:` through `listSessionIds` (new for Postgres and Mongo). All
  passed as they stood.
- Not published: every `SessionRecordStore` lives in this repository. If one appears outside it, the class can move
  into a published testkit unchanged (backlog SO-9).

### Fixed: compaction summary calls carry their caller, `/compact` nests under its command span, `/skill` calls are priced (#265)

Three LLM calls outside the ReAct loops were booked less completely than the loops' own calls. Backlog ST-9 and ST-10
(closed) and UQ-1 (narrowed).

- **Automatic compaction is booked to the turn's principal.** The main turn's compaction summary call now carries the
  caller's principal in its call metadata, as `/compact`'s already did, so per-principal usage (`LlmUsageKey`) counts
  it. Component and feature stay the engine's (`compaction-engine` · `compaction`). With tracing off the
  `ContextRequest` used to carry no call metadata; it now carries the principal alone when there is one — visible to a
  custom `ContextEngine` / `CompactionEngine`. Forks are unchanged.
- **`/compact`'s summary LLM span nests under the COMMAND span.** `CompactCommand` takes the span position from its
  command tool context (`LLM_CALL_METADATA_KEY`), so the summary call is no longer missing from the trace. Its usage
  attribution is unchanged; with tracing off its metadata is byte-for-byte the same.
- **`/skill` calls are charged with their cost.** `LlmSkillExecutor#withCostEstimator` prices each call of an inline
  slash skill when it is charged to the turn's usage quota, so a cost quota now stops it. The factory's
  `withCostEstimator` (and so `AimonStack`) wires it into the default command execution manager, as it already did for
  forks. Without an estimator calls are charged tokens only, as before. A host that supplies its own command execution
  manager calls `withCostEstimator` itself. Compaction summary calls are still not recorded on the quota ledger (UQ-1).

### Added: read a session's owner without its transcript — `SessionRecordStore#loadOwner` (#262)

The only way to read the owner core records for a session (#253) was `SessionRecordStore.load(id)`, which decodes the
whole record, transcript included. So each owner check cost time in proportion to the session's length, and
aimon-sandbox makes one on every root bind. Design and departures: `docs/design/session/session-owner-narrow-read.md`;
backlog SO-5 (closed).

- **Opt-in default, no change for third-party stores.** `loadOwner(SessionId)` is a `default` method that returns
  `load(id).flatMap(SessionRecordView::getOwner)`. A store that does not override it keeps compiling and answers
  correctly, at the old cost.
- **Every shipped store reads the owner alone.** Postgres selects the `owner` column, MongoDB projects `owner`, Redis
  does one `HGET`, and the in-memory store returns the field without the deep copy `load` makes. No schema change or
  migration. A corrupt owner fails with `SessionRecordStoreException`; it never reads as "no owner". A corrupt
  transcript fails `load` but not `loadOwner`, because `loadOwner` never reads it.
- **Forwarded through the fenced views.** `SessionStore.records()` (both fences) and the bootstrap's
  `LateBoundFencedRecordStore` forward it unfenced, as they forward `load`, so the narrow read is not lost behind
  them. A store that wraps another should do the same.
- **Empty means no record or no owner.** A caller that must tell the two apart asks `exists(id)`.
- aimon-sandbox's `SessionOwnerLookup.recorded` already calls `loadOwner` (kangwoo/aimon-sandbox#30), so a root bind
  no longer reads the whole record for its owner. It builds against `0.3.3-SNAPSHOT`; 0.3.3 is the release it ships
  against (backlog SO-8, closed).

### Added: per-execution environment attributes (`EnvironmentRequest#requestAttributes`)

An `ExecutionEnvironmentProvider` could key placement on the agent or fork definition, or on the session, but never on
"this run" — nothing the caller attached to one execution reached it (#252). Design and departures:
`docs/design/tool/execution-environment-ee102-request-attributes.md`; backlog EE-102.

- **Opt-in, no change by default.** `EnvironmentRequest.requestAttributes()` is a new accessor, empty unless a caller
  attaches something; no method was added to the provider SPI, and providers that never call it are unaffected.
- **A reserved prefix.** Execution attributes under `environment.` reach the provider with the prefix removed:
  `SubmitOptions.executionAttribute("environment.sandbox.workspace", "ws-7")` arrives as
  `requestAttributes().get("sandbox.workspace")`, the spelling `definitionAttributes()` uses. Values must be `String`s.
  The one extraction rule is `EnvironmentRequestAttributes.extract`; `EnvironmentRequest#toString` prints the key names,
  never the values.
- **Main turns and scheduled routines; never forks.** A turn takes them from its `SubmitOptions`. A routine has no
  submit call, so the host supplies a `RoutineExecutionAttributes` resolver, asked once per run after its execution id
  is minted — `SchedulingEngineBuilder#routineExecutionAttributes`, `SchedulingSpec#withRoutineExecutionAttributes`, or a
  `RoutineExecutionAttributes` bean in the Spring Boot starter (refused at startup under `aimon.scheduling.backend=none`,
  like the other scheduling beans). The resolver's whole map also reaches the routine steps' `ToolContext` under
  `EXECUTION_ATTRIBUTES_KEY`, which routine steps never had. Subagent forks, skill forks and workflow steps always get an
  empty map: their placement is the parent environment's business.
- **Host-only.** The `environment.*` namespace is placement input; a host must never fill it from model output. Routines
  take it from the host resolver, not from `ScheduledTask`, because the model creates tasks.
- **Operator-visible: `environment.` is now reserved.** A non-`String` value (or `null`) under it, or a key that is
  exactly `environment.`, makes that execution's environment unavailable — file and shell tools fail with the cause, the
  turn still runs, and the provider is not called. A host that already sent such a key for another purpose (say
  `executionAttribute("environment.debug", true)` read only by a hook) loses its environment on those turns. A routine
  resolver that throws or returns `null` does the same to that run rather than aborting it. The prefix and its spelling
  are settled (backlog EE-103): `environment.` inside the execution attributes, with no separate typed field.

### Added: environment notices on every tool result — `ExecutionEnvironment.drainNotices()` (#254)

Only a `Bash` result could carry what an environment had to tell the model (`ShellCommandResult.notices()`), so a turn
that only read and edited files never heard that its sandbox had been re-created and `/workspace` was empty.

- **New SPI method, default empty.** `ExecutionEnvironment.drainNotices()` returns and removes the environment's queued
  notices. The core calls it once after every model-facing tool call, whichever tool it was, and puts the notices at
  the head of that call's result as `[environment] …` lines — the shape `Bash` already uses. Denied, blocked, unknown
  and failed calls carry them too.
- **Never into hooks.** The drain runs after the PostTool hooks, so no hook sees or rewrites a notice, and a notice a
  hook's own shell command caused still reaches the model on that tool's result. Workflow-script tool calls and
  scheduled routine steps do not drain.
- **Nothing changes for local or custom environments** that do not override the method. External providers
  (aimon-sandbox) may move environment-level notices off `ShellCommandResult` onto this method. Per-command notices
  stay where they are. The contract — atomic, one-shot, one queue per environment instance, never shared with a fork —
  is in the method's javadoc and in `docs/design/tool/execution-environment.md` §8.1 · §13.
- `EnvironmentNotices.PREFIX` (`at.aimon.core.tools`) is the shared `[environment] ` prefix.
- Not yet: a turn whose model makes no tool call hears nothing (backlog `EE-106`). A user-typed inline `/skill` drains
  the main turn's environment, so its notices land in the skill's own loop and the main agent never hears them; no
  provider can tell the two loops apart (`EE-107`, narrowed to this on 2026-10-18 — queue scope across forks is settled
  in aimon-sandbox). Hooks are told, not prevented, not to drain (`EE-108`).

### Added: session owner and session deletion listener (#253)

A session record had no owner and nothing observed its deletion, so every multi-tenant extension kept its own
session → owner map and had to be told by the host about every delete. Design:
`docs/design/session/session-owner-deletion-event.md`.

- **Owner.** `SubmitRequest.Builder#owner(Principal)` records the session's owning principal when its record is
  provisioned; `SessionRecordView#getOwner()` reads it. First wins and nothing overwrites it, like the agent binding. It
  is not derived from `initiator`, and a forwarded first submit carries it through the inbox
  (`InboundMessage#getOwner()`).
- **Core records the owner but does not enforce it.** A submit naming a different owner is not rejected —
  authorization is the host's or the extension's.
- **Deletion listener.** `SessionLifecycleListener#onDeleted(SessionDeletedEvent)` is called once, on the deleting
  node, under the lease, after `SessionRouter#deleteSession` has deleted the record — also when a later teardown step
  fails. At most once; a listener's `RuntimeException` is logged, and the lease is returned even when a listener
  throws an `Error`. Register it with `SessionRouterBuilder#lifecycleListener`, `SessionSpec.Builder#lifecycleListener`,
  or as a Spring bean; `SessionLifecycleListener.whenDeleted(Consumer)` wraps a lambda. A raw
  `SessionRecordStore#delete` fires nothing.
- **SPI.** `SessionRecordStore#provision(SessionId, String, Principal)` and
  `SessionStore#claim(SessionId, String, Principal, String, Duration)` are new `default` methods: an existing store
  keeps working and throws `UnsupportedOperationException` only when asked to persist an owner. All shipped stores
  (in-memory, Postgres, MongoDB, Redis) persist it. `RedisSessionRecordStore#provision` now rejects an empty-string
  `agentRef` (pass `null` for no binding).
- **Upgrade note — Postgres.** Apply `V3__session_record_owner.sql` (`ALTER TABLE session_record ADD COLUMN IF NOT
  EXISTS owner jsonb`) **before** rolling out: this build reads the column on every provision and load, whether or not
  a host sets an owner. The README's not-yet-shipped `V3__indexes.sql` is now `V4__indexes.sql`.

### Fixed: an invalid `agentRef` no longer poisons a session (#260)

`SubmitRequest.Builder#build()` now throws `IllegalArgumentException` for an `agentRef` that is blank or contains `:`.
These are the names `AgentRuntimeId.fromName` refuses. Before, the router claimed the session and bound it to such a
name, and only then failed to derive the runtime id. Because the binding is first-wins, every later submit with a
valid agent was refused with `ConflictingAgentException` until the session was deleted. A caller that sent such a
name now fails at `build()` instead of at the first turn.

### Added: usage quotas — accumulated session, principal and tenant limits, in total or per day (`at.aimon.core.agent.quota`)

`ExecutionBudget` bounds one execution and starts again on the next, so nothing bounded what a session spends over
many turns, what a user spends over many sessions, or what a tenant spends in a day — and a subagent fork, with its own
`BudgetTracker`, was a way around any session-level limit. Phase 1 of `docs/design/agent-execution/usage-quota.md`.

- **Opt-in, no change by default.** Without a ledger the executor uses `QuotaGuardFactory.disabled()` and behaves as
  before. Wire one with `OrcaAgentExecutorFactory#withQuotaGuardFactory` or `AimonStackSpec.Builder#quota(QuotaSpec)`.
- **One ledger, three scopes, two windows.** `UsageLedger` (application-scoped; `InMemoryUsageLedger` in `.impl`)
  counts tokens and USD cost per `QuotaKey` — `SESSION` · `PRINCIPAL` · `TENANT` × `TOTAL` · `DAILY` (local midnight in
  the configured zone, UTC by default). `StaticQuotaPolicy` sets limits per scope kind; `DefaultQuotaScopeResolver`
  picks the session and principal, and a tenant only when given a function for it.
- **Forks are charged to their turn.** The turn's `QuotaGuard` reaches every fork — `Task`, `Workflow` (background
  runs included, via the new default `WorkflowRunner#runInBackground(script, runId, QuotaGuard)`), `WorkflowJs`, forked
  skills, forks inside forks — through the write-once `ToolContextKeys.QUOTA_GUARD` and
  `SubagentLaunchContext#getQuotaGuard()`. A fork never resolves scopes of its own.
- **Soft limit.** Checked at each iteration boundary right after the budget, charged after each LLM call. A reached
  quota ends the execution with the new `CompletionReason.QUOTA_EXCEEDED` before its next LLM call, and the result
  names the key, limit and usage (`AgentExecutionResult#getQuotaViolation()`). The `Task` tool's reason line tells the
  parent model that retrying or launching another subagent will stop the same way.
- **A typed `/my-skill` is metered too.** The inline skill loop reads the turn's guard from the command tool context,
  checks it before every LLM call and charges tokens after it (no cost estimator there, so not cost).
- **Ledger failure fails open** (WARN, execution continues). `failClosed(true)` ends it with `ERROR` instead, not
  `QUOTA_EXCEEDED`.
- `CompletionReason` gains a constant: a peer on an older build reads `QUOTA_EXCEEDED` as `ERROR` through
  `fromWireName`. Code that `switch`es over the enum without a `default` needs a case.
- Not yet: CLI display and Spring Boot properties (phase 2), Redis / Postgres ledgers (phase 3). Calls outside the two
  ReAct loops (compaction, memory, wiki) are not metered, nor are forks a scheduled routine's steps start — backlog
  `UQ-1` · `UQ-2`.

### Added: `aimon-llm-testkit` — one `CountingHttpServer` for both provider modules' SDK-retry tests (tests only)

The OpenAI and Anthropic `*LlmClientSdkRetryTest`s each carried a copy of the local HTTP server they count attempts
against, identical but for the package. It is now `at.aimon.llm.testkit.CountingHttpServer` in a new module, taken on
`testImplementation` by both. Not published, and it depends on nothing — plain JDK sockets, no aimon-core, no JUnit.

- A module rather than `java-test-fixtures`, for the reason in `aimon-filesystem-testkit`'s build script.
- Hardened on the way to being shared: an empty script is rejected, the acceptor thread is a daemon, accepted
  connections time out, one failed request no longer ends the serve loop silently, and the bind address is the
  `127.0.0.1` that `url()` advertises. Its limits — one connection at a time, `Content-Length` bodies only — are in the
  class javadoc.

### Added: cap the SDK's own retries — `OpenAIConfig.Builder.maxRetries(Integer)`, `AnthropicConfig.Builder.maxRetries(Integer)`

Both vendor SDKs retry a failed request on their own (408 · 409 · 429 · 5xx · I/O errors), underneath `LlmClient`. A
wrapper around the client — one that admits, meters or reserves budget per call — saw one call however many HTTP
attempts the SDK made for it. The constructor that takes a ready-made SDK client is package-private (it exists for
tests), so an application had no supported way to turn that off.

- **Unset** (the default, and `null`): the SDK builder's retry setter is not called; its own policy applies unchanged.
  The config does not copy the SDK's count.
- **`0`**: each request is sent once and the first failure is returned. **`N`**: at most `N + 1` attempts. Which
  failures are retried stays the SDK's decision. **Negative** fails `build()`.
- `getMaxRetries()` returns `Optional<Integer>`, so unset and an explicit `0` are distinguishable.
  `AnthropicConfig`'s `equals` / `hashCode` / `toString` include it.
- Applies to every path built on that SDK client — OpenAI Chat Completions and Responses, Anthropic Messages, blocking
  and streaming. A stream that fails after its first event is never replayed by the SDK, whatever this says.
- With `N > 0` the client's `timeout` and a per-request `requestTimeout` bound each attempt, not the call, and a
  cancellation is not observed while the SDK is retrying; `0` makes both hold for the whole call. The builder javadoc
  and `docs/design/llm/cancellation.md` §7 say so.
- It touches nothing above the client: a retry made by the caller still goes through any wrapper again. Builder only —
  no CLI or starter key. `OpenAIEmbeddingConfig` is unchanged.
- Verified by counting the requests a local HTTP server receives (`*LlmClientSdkRetryTest`), including the SDK
  default (two retries in OpenAI 4.69.2 / Anthropic 2.65.0) for the unset case. The same server pins the cancellation
  side: a call cancelled before it starts sends no request, and one cancelled mid-stream is not sent again even with
  retries left.

### Added: name the OpenAI endpoint explicitly — `OpenAIConfig.endpoint(OpenAiEndpoint)`, `llm.openai.endpoint`, `aimon.llm.openai.endpoint`

`responsesApiEnabled` could only take the Responses API away; it could not send a request there. A model's capability
row decided, so `gpt-4o` or a gateway name the built-in table does not know always went to Chat Completions. The
endpoint is now a three-value choice made when the client is built.

- **`AUTO`** (the default, and the old behaviour): a model whose row does the reasoning trace round trip goes to
  `/v1/responses`, every other model to Chat Completions.
- **`CHAT_COMPLETIONS`**: every request to `/v1/chat/completions` — what `responsesApiEnabled(false)` did.
- **`RESPONSES`**: every request to `/v1/responses`, whatever the model.
- **Forcing an endpoint changes routing, not what the model is said to do.** Sampling suppression and the effort
  ladder still come from the capability row. A model sent to `/v1/responses` whose row does not say it does the
  reasoning trace round trip is sent **without** `include: ["reasoning.encrypted_content"]` and without stored
  reasoning traces, and the client warns once per model (`reasoningTraceRoundTripOff@<model>`). Declare
  `supportsReasoningTraceRoundTrip: true` for the model to get the round trip too.
- **Configuration:** CLI `llm.openai.endpoint`, starter `aimon.llm.openai.endpoint`, written `auto` ·
  `chat-completions` · `responses` (case-insensitive; `-` and `_` are the same). Both surfaces fold through
  `OpenAiEndpoint.fromConfigValue`. An unknown value fails startup naming the key and listing the accepted values.
- **Deprecated:** `OpenAIConfig.Builder.responsesApiEnabled(boolean)`, `OpenAIConfig.isResponsesApiEnabled()`,
  `llm.openai.responsesApiEnabled` and `aimon.llm.openai.responses-api-enabled`. They still work (`false` →
  `CHAT_COMPLETIONS`, `true` → `AUTO`), and the configuration keys warn once at startup. **Setting both the old
  switch and `endpoint` fails** — in the builder and on both configuration surfaces — even when they agree.
- `isResponsesApiEnabled()` answers `true` for `RESPONSES` as well as `AUTO`; read `getEndpoint()` to tell them
  apart.
- The two Chat-path warnings that named `responsesApiEnabled` (an inert `reasoningSummary`, a forced-Chat tools
  request) now name `endpoint` first and the old switch in parentheses.

### Added: built-in capability rows for the GPT-6 names — `gpt-6-astra`, `gpt-6-sol`, `gpt-6-luna`, `gpt-6.1-sol`

Until now these names resolved to `ModelCapabilities.unknown()`, which kept them on Chat Completions and sent a
configured `temperature` — the endpoint OpenAI's guide says refuses their function-tool requests, and a parameter it
says they reject. `InMemoryModelCapabilityRegistry.withDefaults()` now carries an exact row for each.

- **All four are routed to `/v1/responses`**, omit the sampling parameters (with the usual one-time WARN when one was
  configured) and take a reasoning effort.
- **Ladders:** `gpt-6-sol` and `gpt-6-luna` accept `none`, `low`, `medium`, `high`; `gpt-6-astra` and `gpt-6.1-sol`
  accept `low`, `medium`, `high`. `minimal` is omitted with a WARN on all four.
- **Measured against `api.openai.com` on 2026-10-14.** The values were transcribed from the vendor's "Using GPT-6"
  guide and the `gpt-6-luna` model page, then probed, and every value sent agreed with the server: the ladders' rungs
  (`minimal` refused on all four, `none` refused on astra and 6.1-sol; `medium` was not sent, and is on every
  enumeration the server returned), `temperature` refused at the default effort,
  the Chat Completions refusal of a tools request without `none`, and the reasoning item round trip — replay accepted,
  and a replay with corrupted ciphertext refused. [`docs/design/llm/model-capabilities.md`](docs/design/llm/model-capabilities.md)
  §6.1 · §6.3 give the evidence per value and §6.4 what is still unmeasured (`medium` / `max`, `top_p`, reasoning
  summaries, streaming). A `modelCapabilities` entry for the name replaces the row.
- **`OpenAIReasoningLiveTest` re-asserts them** when `OPENAI_KEY` is set: `Gpt6Rows` (the round trip with its
  corrupted-payload control per name, the Chat Completions refusal, `none` on Chat for sol / luna, a dropped `none`
  for astra / 6.1-sol) and `ForcedResponses` (a tool turn and its result on `gpt-4o-mini` under `endpoint: responses`).
- **Changed for existing deployments on these names:** a `temperature` / `topP` that used to be sent is now omitted,
  including on `gpt-6-sol` / `gpt-6-luna` with `reasoningEffort: none`, where the server does accept `temperature`.
- **Not covered:** the bare `gpt-6` / `gpt-6.1` (not model ids), dated snapshots and any other `gpt-6*` name still
  resolve to `unknown()`. The context-window registry and the price table have no GPT-6 entries.
- The forced-Chat tools warning (`responsesApiEnabled: false`) no longer names `gpt-5.6-terra` as the model the
  capabilities were measured on, since `gpt-6-sol` and `gpt-6-luna` now reach it too.

## [0.3.2] - 2026-10-08

> **This patch release is not compatible with 0.3.1 — an exception to the patch promise in
> [`docs/project/api-stability.md`](docs/project/api-stability.md) §1, recorded here after the fact (at 0.3.3).**
> It removed `UserLocale`, renamed `SubagentExecutionEnvironment` → `SubagentLaunchContext`, and made declarative guard
> hooks fail closed. Upgrade from 0.3.1 as you would across a minor: read every `(breaking)` section below.

### Changed: the follow-ups to hook cancellation — report commands run through an interrupt, and four edges (EE-93 – EE-98)

EE-80 (next entry) left five things open. Three are built, one is half built, one is decided against; EE-98 then
replaced the option EE-97 had built with a rule. The design, what the build changed in it and the reasons are in
[`docs/design/hook/hook-cancellation-followups-ee93-ee97.md`](docs/design/hook/hook-cancellation.md).

- **A report hook's shell command is never stopped by the execution's interrupt (EE-97, EE-98).** On `onStop`,
  `subagentStop`, `postCompact`, `postTool`, `permissionDenied` and `subagentStart`, a `command` / `shell` action runs
  until it finishes or its own `timeout` ends it — whether the interrupt arrives before the command starts or while
  it runs, and on both roads an interrupt takes: the execution's cancellation signal, and the thread interrupt a
  stopped background fork also gets. A cleanup is therefore not cut in half by the next input. Guard events are the
  other half of the same sentence and are unchanged: a command on `onStart` / `preCompact` / `preTool` /
  `permissionRequest` is always stopped, and a cancelled guard blocks regardless of `failOpen`. The rule follows from
  the event; there is **no configuration key** for it. What it costs: the execution's thread — a finished turn's too —
  waits for report commands, on every shell. The wait is **per hook, and hooks in a chain add up**: the command that
  was running takes what is left of its `timeout`, every later report hook of that chain starts and may take all of
  its own, and so do the chains that still fire while the execution unwinds (`postTool`, then `onStop`, then
  `subagentStop`). Three `onStop` handlers at the 30-second default can hold the next input for 90 seconds. One hook is
  cut off by the executor at its `timeout` plus 5 seconds, and at 10 minutes plus 5 seconds whatever it declared. Keep
  report hooks' `timeout` short. Process exit still ends the command, and so does hook-pool teardown — when the
  stack owns the pool (an injected pool is the caller's to close) and the shell answers a thread interrupt; a command
  on a remote shell that ignores one keeps running there until its `timeout`. `http` / `mcp` handlers on `postTool`
  are not part of this: they were never tied to the signal and are still cancelled by a thread interrupt.
- **Changed against the last release: an interrupt of the thread that fired a report hook no longer stops its
  command — which includes shutdown.** Up to `v0.3.1`, `DefaultHookExecutor` cancelled any hook whose firing thread
  was interrupted, and a shell that answers thread interrupts (`LocalShell`) then stopped the command. That applied to
  every sender of such an interrupt, and for a report command none of them stops it now: `Task.stop` on a background
  fork, a workflow stop (`RunControl.requestStop`), `SessionRouter.close()` (`shutdownNow()` on the turn pool) and
  `DefaultSubagentExecutionManager.close()` (`shutdownNow()` on the background pool) — on all six report events, so a
  stopped fork that was in a `postTool` command waits for it as much as one in its `onStop`. **For an operator:
  shutting a node down while a report command runs now waits on that command** until it ends, its `timeout` runs
  out, or the hook-pool teardown phase (after sessions and runtimes) reaches it. The router and the subagent manager
  still wait for their own pools for a few seconds only and move on, so their `close()` returns as before; what
  outlives it is the worker thread waiting for the command. Only the signal road is unchanged against the release: a
  turn's `onStop` command was not reached by `LiveSession.interrupt` or a preempting input before, and is not now.
- **`ExecutionHook` gained `ignoresInterrupt()` (default `false`).** A hook that returns `true` is waited for when the
  thread that fired it is interrupted: `DefaultHookExecutor` no longer cancels its task, returns the hook's own result
  (or times out as usual), and re-arms the thread's interrupt flag. The declarative shell hooks return `true` on the
  six report events and `false` everywhere else. A hook registered in code keeps the default — a thread interrupt
  still cancels it, on a report event too — unless it overrides the method; the executor does not know the event, so
  an override is honoured on any event, and on a guard event that makes an interrupted execution wait for the guard —
  it never turns an interrupt into a pass. A custom `HookExecutor` has to honour the method itself.
- **A `ShellActionExecutor` is handed a view of the hook context on the report events.** There the `context` argument
  of `run` is not the event's own context type but a wrapper whose `getExecutionCancellation()` is empty — that is how
  the command stays untied from the signal without the executor knowing the event. Use the argument through
  `HookContext` only; an executor outside this repository that downcasts it (to `OnStopContext`, `PostToolContext`, …)
  now fails on those six events. On the guard events and the events outside any execution it is the context itself, as
  before.
- **The AUTO-compaction summary call is aborted by an interrupt (EE-95).** When the compaction request carries the
  execution's signal, `DefaultCompactionEngine` makes the summary call with a cancellation token, so an interrupt
  during a compaction no longer waits the call out; a signal that has already tripped makes no call. The turn or fork
  ends `INTERRUPTED`. Two things an embedder can see: (1) while a signal is present the summary call runs over the
  provider's **streaming transport** — a provider handed a live token reroutes a blocking call that way; the request
  itself is the same (on OpenAI Chat Completions the streaming call adds `stream_options`). `/compact`, and any
  request without a signal, uses the same overload as before. A custom `LlmClient` that does not override the
  cancellation-aware `sendMessage` behaves as before. (2) A cancelled summary comes back as
  `CompactionResult.failure` carrying `LlmCallCancelledException`, and neither circuit breaker
  (`DefaultCompactionGuard`, `RollingContextEngine`) counts it. A client that throws that exception while the signal
  is live is reported as an ordinary `LlmClientException` and is counted. (3) Once the signal has tripped, whatever
  the call does is that same cancelled failure: a summary the client **returns** after the trip is not installed, and
  an error of any other kind is not counted or logged at ERROR. The engine does not rely on the client to say
  "cancelled" — an aborted stream can come back as the part of the summary that had arrived, or as a transport error.
  The cost is a summary that had in fact finished when the signal tripped: it is discarded as well. Below the blocking
  limit an interrupted turn reports the failed attempt in `compactionEvents`, as any failed compaction is reported
  (EE-100).
- **Fixed: an interrupt during a streaming LLM call is reported as a cancellation, not as a finished answer.**
  `AnthropicLlmClient` and `OpenAILlmClient` (Chat Completions and Responses) abort an in-flight call by closing its
  stream, and classified the cancellation only where the read threw. The SDKs (anthropic-java 2.65.0, openai-java
  4.69.2) do not throw out of a closed stream — it ends — so the client closed the response normally and returned
  what had arrived. Both now throw `LlmCallCancelledException` when a stream ends without its terminal event
  (`message_stop`, a `finish_reason`, `response.completed` / `response.incomplete`) while the call's token is tripped,
  and hand the sink no `STREAM_END` for it. A stream that reached its terminal event is returned as before, tripped
  token or not; so is one that ends early under a live token. What changes for a caller: a turn or fork interrupted
  mid-call ends `INTERRUPTED` with the streamed prefix kept as the assistant message and an `interrupted` stream
  completion — what `OrcaAgentExecutor` already did when the read threw — where it used to end `COMPLETED` with the
  prefix (or an empty string) as the final answer; and the AUTO-compaction summary call above is actually cancelled,
  where it used to install a half-sentence summary over the transcript or fail as "Compaction summary was empty" and
  move the breakers. A custom `LlmClient` over one of these SDKs needs the same check.
- **`SignalBackedLlmCancellation` is `AutoCloseable`.** `close()` removes its listener from the signal, for an adapter
  that lives shorter than the signal. The executors' per-execution instances are not closed and behave as before.
- **A fork interrupted while its `onStart` hooks run ends `INTERRUPTED`, not `BLOCKED` (EE-94).** The fork now reads its
  cancellation right after the `onStart` chain, before the blocks, as a turn does. Visible to the parent model and to
  anything that reads a fork's result: the reason is `CompletionReason.INTERRUPTED` and the message is "Execution
  interrupted" instead of "…blocked by OnStart hook: …execution cancelled…"; the fork's `onStop` hooks now fire
  (`success=false`); and the result carries the transcript as it stood **before** the goal, so a goal whose guard was
  cut off is not persisted and replayed by a later `Task(resume=…)` — that last part also changes a fork interrupted
  during a programmatic `onStart` hook, which already ended `INTERRUPTED`. No new enum constant. A code-behavior
  subagent is unchanged (EE-99).
- **`LiveSessionStatus#isInterruptible()` no longer says `true` where an interrupt does nothing (EE-93).** It is now
  `true` only while the turn's coordinator is open. A slash-command turn is interruptible during its `onStart` hooks
  and not after — the executor closes the turn's coordinator before the command runs, so an interrupt there is a
  logged no-op instead of a trip nothing reads. A ReAct turn also reads `false` in the short stretch after its work is
  done, while it is persisted. The wire shape of `StatusSnapshotPayload` is unchanged (same key, same type); in a
  mixed-version cluster an old and a new node report different **values** for those two states.
  `InterruptCoordinator` gained `isClosed()` (default `false`, so a custom coordinator is reported as before). A custom
  `interruptCoordinatorFactory` that returns one shared instance now hands a slash command a closed coordinator.
- **An interrupt that arrives before a turn's `onStart` hooks is kept, not dropped (EE-93).** `LiveSession.interrupt`,
  `close()` and a NOW-priority input used to be ignored while the executor was still rendering the prompt and opening
  the transcript. `DefaultLiveSession` now keeps the reason (the first one wins) and hands it to the turn's coordinator
  when the executor publishes it: the turn ends `INTERRUPTED` at `onStart` — no `onStart` hook of any kind is run
  (the executor reads the signal before it dispatches the chain, so a programmatic, `http` or `mcp` hook ahead of the
  first shell guard does not run either), no LLM call, `onStop(success=false)`, and for a slash-command turn the
  command does not run. An `onStop` hook therefore can see a turn whose `onStart` hooks never ran. For a NOW-priority input this means
  the turn that was being set up when the input was enqueued is preempted instead of running and possibly taking that
  input in through its own mid-turn drain; the input stays in the queue for the next turn or the host's drain, as when
  a turn is preempted mid-loop. `isInterruptible()` is `false` in that stretch.
- **Not changed:** a running slash command still cannot be interrupted (EE-93 stays open for that), and a cancellation
  that reaches the firing thread only as `Thread.interrupt()` still does not stop a guard hook's command on a shell
  that ignores thread interrupts (EE-96, decided against for now).

### Changed: a guard hook's shell command follows the execution's interrupt on every event that has one (EE-80)

The first half of EE-80 tied a hook command to the execution's cancellation signal on the tool-scoped events and a
fork's `onStart`. The remaining guard events are now covered, so a guard command on a shell that ignores thread
interrupts (a remote shell) no longer runs to its own timeout after the user interrupts. Report events went the other
way: their commands are not tied to the signal at all (EE-98, above).

- **Guard commands always stop on an interrupt; report commands never do.** `onStart` (now a main turn's too) and
  `preCompact` join `preTool` and `permissionRequest`: a command fired after the interrupt is not started, a running
  one is stopped, and the guard blocks regardless of `failOpen`. On `onStop`, `postCompact`, `subagentStart`,
  `subagentStop`, `postTool` and `permissionDenied` the command is handed no signal, so an audit or cleanup command
  starts and finishes whether or not the execution was interrupted — which is also what a released `onStop` command
  on a local shell has always done. This changes `postTool` and `permissionDenied` from the first half of EE-80, which
  stopped a running command there.
- **`HookContext#getExecutionCancellation()` answers a hook written in code on the report events as well** — the
  execution's signal while it has not tripped, empty afterwards, so a hook that ties its own work to it is never
  refused a start by an execution that was already cancelled. The answer can therefore turn from present to empty over
  the life of one context object; read it when the work starts. The declarative shell commands do not use it there.
- **A turn can be interrupted while its `onStart` hooks run.** The executor creates the turn's coordinator and calls
  `OrcaAgentExecutionRequest#getInterruptObserver()` before `onStart` instead of at loop entry — once per turn, and now
  for a slash-command turn as well. `LiveSession.interrupt`, a NOW-priority input and `close()` used to be ignored in
  that window; they now stop the hook's command and end the turn as `CompletionReason.INTERRUPTED` (`onStop` fired with
  `success=false`, no LLM call, the turn stays retryable) — not as `ExecutionBlockedByHookException`. An interrupt
  earlier than `onStart`, while the prompt is rendered, is kept and delivered then (EE-93, above).
- **`LiveSession.status()` reports `RUNNING` from the published budget tracker alone.** A turn still in its `onStart`
  hooks, and a slash-command turn, stay `IDLE` as before, but `isInterruptible()` is now `true` while their `onStart`
  hooks run. For a slash-command turn it turns `false` after `onStart` — a command is not interruptible (EE-93,
  above).
- **An AUTO compaction blocked by an interrupted `preCompact` no longer surfaces as a context-window error.** A turn ends
  `INTERRUPTED` and a fork ends with its interrupted result instead of `ContextWindowExceededException`.
- **`ContextRequest`, `CompactionGuardRequest`, `CompactionRequest` and `SummaryRequest` gained an optional
  `executionCancellation`.** A custom `ContextEngine` or `CompactionEngine` that builds its own downstream requests
  must forward it, or its `preCompact` guard stays unbound — silently, as before this change. `OnStopContext`,
  `PreCompactContext`, `PostCompactContext`, `SubagentStartContext` and `SubagentStopContext` gained the matching
  builder method.
- **Guards still unbound, because no signal there can trip:** the `preCompact` of a manual `/compact`, a `preCompact`
  chain rebuilt by a rewake replay, and the events outside any execution. The design and what the build changed in it are in
  [`docs/design/hook/hook-shell-cancellation-ee80.md`](docs/design/hook/hook-cancellation.md).

### Added: tasks that compare the context engines under view pressure (tests only)

- **`ContextEngineLiveRig` can now compare the `default` and `rolling` engines on the same input.** A second wiring,
  `forComparison`, puts both engines on one 16K window with the rolling engine at the ratios it ships with, and three
  scripted tasks — fact retention, key-value lookup, log triage — take *view pressure* (estimated tokens pushed into the
  session before the first question, as a multiple of the effective window) as a parameter. Each cell reports accuracy
  next to what the rig can already observe: compactions by kind, the estimated size of every view sent, summary calls,
  `SessionHistory` calls. The task input is fixed by a seed and given unchanged to both engines. No production code
  changed; the two provider modules carry copies of the test sources, held together by a fingerprint of the corpus.
- **A keyless twin runs in every build.** `ContextPressureTasksTest` and `ContextPressureRunTest` drive the tasks with a
  scripted model, so a change that stops the needle task making the rolling engine summarize, or shrinks the control
  level's room, is caught without a key.
- **The live classes need an opt-in besides the key.** `AnthropicContextPressureLiveTest` and
  `OpenAIContextPressureLiveTest` are gated on the existing `ANTHROPIC_KEY` / `OPENAI_KEY` and additionally skip unless
  `AIMON_CONTEXT_PRESSURE` lists the levels to run, because one run is millions of tokens. **No baseline has been
  measured yet** — this adds the instrument the shelved self-managed engine's start condition asks for, not a result.
  How to run it and read its report is under [`CONTRIBUTING.md` › Live-API tests](CONTRIBUTING.md#live-api-tests); the
  definitions are in `docs/design/agent-execution/context-engine.md` §13.11.
### Fixed: a summary request is always closed with the instruction to summarize

A compaction's summary call could come back empty, or come back with an answer to the conversation instead of a summary
of it. Two things were wrong, and both had to change before the failures stopped.

- **The instruction was missing.** The call's input was closed with an instruction only when it ended with an assistant
  message; an input ending with tool results or with a user message was sent as it was. A model that reads a tool result
  last reaches for the next tool call, and since a summary call offers no tools, Anthropic returned no content blocks
  (`stop_reason=end_turn, request ended on a user message`) — six times out of six for a request that ends in the middle
  of a tool chain. An input ending with a question was answered, and the answer was stored as the summary.
  `DefaultCompactionEngine` now appends the instruction whatever the input ends on, and `RollingContextEngine` does the
  same for its own requests. A request its caller already closed is not closed twice.
- **The instruction was too weak.** "Write the summary now" did not stop a model whose last real message was a user
  request to call a tool, after ten turns that had each done exactly that: eight empty responses out of ten. This is the
  shape a compaction forced at the blocking limit produces, and that failure could end the turn with
  `ContextWindowExceededException`. `SUMMARIZE_NOTE` now also says that the conversation is over, that no request in it
  is to be carried out and that no tool is to be called: ten summaries out of ten on the same input.

Measured against `claude-haiku-4-5` in a 16K window: about half of the default engine's summary calls failed before,
none of sixteen after.

- The rolling instruction text moved to the new public constant `DefaultCompactionEngine.ROLLING_SUMMARIZE_NOTE`; a
  rolling request handed straight to `DefaultCompactionEngine.summarize` is closed with it.
- **The text of `SUMMARIZE_NOTE` changed.** Code that matches it by value rather than by the constant no longer matches.
- **A custom `CompactionEngine`** that builds its own summary call from `SummaryRequest.getMessages()` receives one more
  trailing user message from the rolling engine than before when the absorbed range ends with a user message or tool
  results.
### Fixed: a turn's result no longer waits for its event stream to reach the signal bus

In `DISTRIBUTED` mode on a bus where a publish is a database round trip (`MongoSessionSignalBus`), a turn's result could
arrive tens of seconds after its execution finished. `SessionEventRelay` published one signal per event — one per text
delta — and at the end of the turn published whatever was still buffered, on the turn thread, before the result was
announced. A model emits deltas faster than inserts are acknowledged, so the buffer (1024 frames) filled and the turn
waited for all of it: 34 seconds was measured. This happened whether or not any other node was subscribed.

- **The relay publishes in batches.** Up to 256 frames go out in one call to the new
  `SessionSignalBus.publishAll(List<SessionSignal>)`. It is a default method that publishes one at a time, so an
  existing bus needs no change; `MongoSessionSignalBus` overrides it with one ordered `insertMany`. A signal the bus
  cannot publish is skipped and the ones after it are still published. **A bus that wraps another must forward
  `publishAll`**, or the delegate's batching is lost.
- **The end of a turn waits a bounded time for the event stream.** `SessionRouterBuilder.relayCloseDrainTimeout`
  (default 2 s). Past it the text and reasoning deltas still buffered are dropped and counted, and the result is
  announced. The structural frames are still published, **possibly after `TURN_RESULT`**, and always before the
  frames of the session's next turn. Frames still unpublished when the router shuts down are lost.
- **The relay dispatcher is a pool of 2–4 threads**, not one, and a relay gives its thread back after every batch, so
  relays with a backlog take turns. A relay never has two drains in flight, so order within a turn is kept.

`PostgresSessionSignalBus` overrides `publishAll` as well: the list is one multi-row `INSERT` that rings the doorbell
once, in one transaction — two round trips and one commit for up to 256 signals, where the default cost three round
trips and a commit for each. One `NOTIFY` is enough because the listener never reads the id it carries; it fetches every
row past its high-water mark, in id order. A row the server rejects rolls the batch back, and the batch is then
published one signal at a time, so the one at fault fails alone and nothing is published twice. `publish` is unchanged.

### Fixed: the Postgres signal listener no longer loses a row that commits after a later one

`ListenDispatcher` fetched `id > lastSeen`. An id is taken at insert and the row is visible at commit, so with two
publishers a later id could be fetched before an earlier one existed, and the earlier row was then never delivered to
that node. With `publishAll` the row at stake became a whole batch, which can include a turn's terminal frame.

The listener now remembers the ids a fetch stepped over for 60 seconds and asks for them, in the same statement as the
new rows, on each pass. A row found this way is delivered **after** rows with higher ids that an earlier pass already
delivered: order still holds within one publisher's sequential publishes, which is what a session's event stream is,
and not across publishers. A transaction open for longer than 60 seconds still loses its rows on that node. The memory
is bounded — the highest 4,096 ids of any one hole, 16,384 ids in all — and running out of room is logged. No schema change, and nothing changes for publishers, so it takes effect node by node
in a rolling upgrade.

### Added: scheduled tasks survive a restart — `MongoScheduledTaskRepository`, and the engine reschedules what it finds stored (B-7)

Two things were missing for a scheduled task to be there after a restart, and both are in.

- **`SchedulingEngine.start()` now schedules the stored tasks.** It calls the new `ScheduledTaskManager.rehydrate()`,
  which schedules every stored, enabled task the scheduler is not already holding. With the default in-memory
  repository nothing is stored at start and nothing changes. With a durable repository and the in-memory scheduler the
  triggers are rebuilt; with a scheduler that keeps its own (a Quartz JDBC job store) none are, except for a task whose
  trigger went missing. The repository is read before the scheduler starts, and **`start()` now throws if it cannot be
  read**, with nothing left running.
- **`MongoScheduledTaskRepository`** in `aimon-session-mongodb` stores tasks in `scheduled_tasks`. Pass it with
  `SchedulingSpec.withTaskRepository(...)` or as a `ScheduledTaskRepository` bean. **Re-run `db/mongodb/init.js`**: it
  creates the collection and its two indexes.

**On one node of several, stored tasks are not rescheduled unless that is safe.** `SchedulingEngineBuilder.multiNode(true)`
— which the stack sets in distributed mode — makes `start()` reschedule only if the scheduler's triggers are shared by
the deployment (the new `TaskScheduler.isClusterWide()`, true for Quartz on a clustered job store) or a
`ScheduledExecutionGuard` was supplied. Otherwise every node would rebuild every trigger and every node would fire every
task. The stack announces that case as `scheduling-durability`; a supplied repository on a single node is no longer
announced. The starter's `backend: quartz` is a RAM job store and counts as per node.

**Changed: the default quota is counted from the repository.** `SchedulingEngineBuilder` now installs
`StoredTaskQuotaManager` when no quota manager is given: an owner's usage is the number of tasks the repository holds
for them (`ScheduledTaskRepository.countByOwner`, a new default method). The in-memory ledger it replaces was emptied by
a restart the tasks survived, and was per node over a repository the nodes share. `DefaultTaskQuotaManager` is unchanged
and still used when passed explicitly.

**Changed (SPI): `ScheduledTaskRepository.recordExecution(taskId, executedAt)`.** A finished run now records only when it
ran, instead of writing back the whole task as it read it at fire time. That write-back re-enabled a task its owner had
disabled during the run. **A custom `ScheduledTaskRepository` must implement the new method**; it has no default, for the
reason `updateIfPresent` has none — the presence check and the write must be atomic.

Not included: execution history is still in memory only, the starter still has no property for Quartz's JDBC job store,
and a stored document a build cannot decode is skipped by listings and cannot be cancelled through the API.

The contract a task repository has to meet is `AbstractScheduledTaskRepositoryContractTest` in `aimon-session-testkit`.

### Added: `InterruptReason.UNKNOWN` — an interrupt reason from a newer node no longer drops the terminal event (EE-91)

A node reading a cross-node `InterruptedAt` whose reason its build does not define used to discard the event, so a
remote subscriber never heard that the turn had stopped. The reason now reads as the new `InterruptReason.UNKNOWN`
(`InterruptReason.fromWireName`). Nothing interrupts an execution with `UNKNOWN`; it is only ever the result of reading,
and `LiveSession.interrupt` and `SessionRouter.interrupt` now throw `IllegalArgumentException` if given it — a node on
the previous release would drop the frame that carried the name.

**If you `switch` over `InterruptReason` without a `default`, add one.** The value is new to the enum. Other strict
readers named by EE-91 are unchanged: `RejectedAt`'s reason and `SubagentTaskCompleted`'s outcome still discard a frame
whose name they do not know, and an unreadable reason on an `INTERRUPT` or `EVICT` signal still reads as `USER_SIGINT`.

### Fixed: `MongoSessionSignalBus` could go deaf for good while its watcher thread stayed alive

Three ways a node stopped receiving cross-node signals — interrupts, evictions, the event relay — until it was
restarted:

- **A resume token the server refused was retried for ever.** The refusal (a token older than the oplog, among others)
  arrives as a `MongoCommandException` labelled `NonResumableChangeStreamError`; the branch that drops the token only
  caught `MongoChangeStreamException`. The watcher logged a warning twice a second and delivered nothing. It now drops
  the token and starts over, and the token advances on idle polls so that a quiet channel does not leave it stale. Any
  other command error — a killed operation, a step-down — keeps the token, so the watcher resumes and replays.
- **Dropping and recreating `conversation_signals` killed every watcher silently.** The server closes the cursor, the
  insert-only pipeline hides the invalidate, and the cursor then returns nothing without failing. The watcher now
  notices and reopens, with a warning.
- **A handler that threw an `Error` ended the watcher thread**, which nothing restarts. `PostgresSessionSignalBus` had
  the same defect on its listen thread and is fixed too.

Signals published while a watcher starts over without its token are lost; delivery on this bus is best-effort.

### Added: `MongoScheduledTaskInterruptBus` — cancelling a scheduled task reaches the node running it (MongoDB)

`aimon-session-mongodb` ships a `ScheduledTaskInterruptBus` for clusters: a stop request entered on one node is inserted
into a capped collection and every other node hears it through a change stream, the mechanism `MongoSessionSignalBus`
uses. Until now the core shipped a node-local default and an in-JVM bus, and a cluster had to write its own. Pass it with
`SchedulingSpec.withInterruptBus(new MongoScheduledTaskInterruptBus(database, nodeId))`, or as a
`ScheduledTaskInterruptBus` bean under the starter. It is `AutoCloseable` and the application closes it; it does not
close the `MongoDatabase`.

**Re-run `db/mongodb/init.js` before wiring it.** The script now creates `scheduled_task_interrupts` capped at 1 MiB.
The runtime never runs DDL, and publishing into a collection that does not exist makes MongoDB create an uncapped one,
which works and grows for ever. A replica set is required, as for the signal bus.

Delivery is best-effort: a request published while a node's watcher has neither a cursor nor a usable resume token does
not reach that node and is not redelivered. That is the moment before its cursor opens, and the gap while it starts over
after the server refused its resume token or closed its cursor (the collection was dropped or recreated); the latter is
logged at WARN. Other interruptions keep the token, and the watcher resumes and replays. A run
whose node missed the request is not stopped: it finishes its remaining steps, as it would without a bus. A request
whose reason an older node does not know is still honoured. Redis and Postgres have no implementation yet.

`InMemoryScheduledTaskInterruptBus`: closing one subscription twice no longer removes a second subscription of the same
listener.

The contract every such bus has to meet is `AbstractScheduledTaskInterruptBusContractTest` in `aimon-session-testkit`.

### Changed (breaking): a matcher term no tool can be named no longer parses (EE-85)

A matcher term without parentheses is a tool name. One holding a character no tool name has — `^Edit$`, `tool=Bash`,
`Bash & input.command~^npm`, `Bash Edit`, `Bash,Edit`, `mcp__.*` — used to register a hook that never fired. It is now a
matcher that does not parse, and takes the paths EE-72 gave those: a `hooks.json` with one on `preTool` stops startup (a
reload keeps the previous config), and a skill with one on `preTool` or `postTool` does not load. A `hooks.json`
`postTool` matcher keeps working: the term is left out with a warning and the hook fires on the terms beside it
(`Bash|mcp__.*` still fires on `Bash`). A matcher on an event that reads none is no longer parsed. Bare terms accept `[A-Za-z0-9_.-]` and `*`; after `mcp__` the server segment accepts `[a-z0-9-]`.

Not refused: anything inside parentheses (`Bash(git:*)` has the shape of a legitimate glob), and `Bash.*` — `.` is a
tool-name character, so it parses, never fires, and logs a warning that says what it matches. The hook guide said `**`
was a literal inside a matcher glob; it is two wildcards, and both languages are corrected.

### Fixed: a stdio MCP request is bounded by `requestTimeout` from the call (EE-88)

`StdioMcpTransport.sendRequest` waited without limit in two places: on a server that wrote part of a line and stalled,
and behind another request to the same server. Both now count against `requestTimeout`, and both end on an interrupt, so
an `mcp` hook's `timeout` cuts them. A request that ran out of time waiting its turn fails as "never sent".

The two waits are bounded separately: at most one `requestTimeout` to reach the transport, and, once written, a whole
`requestTimeout` to be answered in. N parallel calls to a stalled server return within 2 × the timeout, not N ×. A
parallel call to a slow but healthy server that used to succeed late now fails as "never sent" if the requests ahead of
it take longer than the timeout. A `requestTimeout` too long to count in nanoseconds is treated as unbounded instead of
failing the request. The write of the request is the third wait, bounded under EE-89 below.

### Fixed: a stdio MCP request's write is bounded too, and a cancelled execution ends an MCP tool call (EE-89)

**The write.** A frame larger than the pipe buffer (64 KB), sent to a server that is not reading its stdin, held the
caller in a pipe write that neither `requestTimeout` nor an interrupt could end — and `close()` queued behind it. The
write now runs on a writer thread and the request waits for it for at most `requestTimeout`, or until it is
interrupted. The three waits (for the transport, for the write, for the answer) are counted separately, so a call
returns within three times `requestTimeout` at the very most, and within twice when the server takes the frame at once.

A request that gives up in its write fails with `Request timeout … (the server is not reading its input …)`. Its frame
is not cut short: the write finishes in the background and the transport stays taken until it has, so requests behind
it fail as "never sent". If the server reads again it receives the whole frame and may run it. No process is killed to
end a write; `close()` ends it, by ending the process first when a write is stalled — one still in flight after
200 ms, so a write on its way to a server that is reading does not get that server killed.

Behaviour that changes: a large request to a server that leaves its stdin unread for longer than `requestTimeout` used
to wait, and succeed if the server came back; it now fails after `requestTimeout`.

**Cancellation.** `McpTool` declares `InterruptBehavior.COOPERATIVE` (was the default, `NON_INTERRUPTIBLE`). While its
call is in flight it listens to the execution's cancellation signal and interrupts its own thread when the signal
trips, so a cancelled turn, fork or routine no longer waits out the server's `requestTimeout`; the result is
`MCP tool interrupted: <reason>`, and a call of an execution already cancelled is not made. The request is not
withdrawn — a server that already has it may still run it.

### Fixed: a `Bash(…)` matcher answers for a command too deep or too long to split (EE-90)

The sub-command splitter behind `Bash(…)` matchers recursed once per nested `$(`, quote or backtick with no limit, on
text the model writes: about 14,000 levels (42 KB) overflowed the stack, and a larger command ran the heap out. A
fail-closed guard blocked on that; a `postTool` or `failOpen` hook died and the call went by unrecorded. The check
ran before `Bash`'s own length limit, so one tool call reached it.

A command longer than 65,536 characters, or nested more than 64 levels deep, is now not split, and **matches every
`Bash(…)` glob**: the matcher cannot tell that no sub-command matches, so the hook is asked, with the whole command as
its input. A `deny` denies it, a `command` handler decides, a `postTool` audit runs. Commands inside both limits are
still split, never assumed to match (EE-92 below changes how an unpaired quote in them is read). A WARN names the limit
and the command's length, never the command.

### Fixed: an apostrophe no longer hides the rest of a command from a `Bash(…)` matcher (EE-92)

`echo "it's"; rm -rf x` did not match `Bash(rm -rf*)`. The splitter read the `'` — a plain character inside double
quotes — as an opening quote, found no partner, and gave up on the whole command, matching it as one piece; an
apostrophe in a `#` comment or a here-document did the same. A `deny` or `preTool` guard let the command through and a
`postTool` audit skipped it.

A quote, backtick or `$(` with no partner is now read as the character it is and splitting goes on. Nothing that
matched before stops matching: the unsplit command is still looked at as a piece of its own. A command with a `#` or a
`<<` is split a second time with each comment's quotes and substitutions left unread, and the pieces of that reading are
**added** to the first — two apostrophes in two comments no longer quote the lines between them, and a `#` that is no
comment to a shell (inside double quotes) hides nothing. The second reading knows a here-document as well (`<<WORD` to
the line that is `WORD`; `<<-`, a quoted or empty word) and a `$'…'` string: an apostrophe in either no longer pairs
with one after it and quotes the commands between. There is a third limit beside the two above, with the same answer:
the characters scanned in vain for the partner of an unclosed quote or `$(`, about a million per reading. It bounds
work, not a count — a script of hundreds of `echo "it's …"` lines is split as usual, while dozens of unclosed `$(` in
a long command are not. `Bash(…)` globs remain text comparison, not a shell parser.

Matcher globs no longer backtrack into an earlier `*` (`NameOnlyPredicate.compileGlob`, used by tool-name, path and
`Bash(…)` matchers). A glob with two or more `*` could take seconds to minutes on text the model chose — `*a*a*b`
against 8,000 `a`s did not finish in 100 seconds. What a glob matches is unchanged.

### Fixed: a result with a completion reason this build does not know is read, not dropped (EE-83)

`TurnResultPayload`, `AgentExecutionEventPayload` and the redis, postgres and mongodb idempotency codecs read the reason
through the new `CompletionReason.fromWireName(name, success)`: an unknown name is `COMPLETED` on a success and `ERROR`
otherwise (the two terminal events carry no success flag and read it as `ERROR`). The routing decoders used to discard
the whole frame and the three codecs threw. This ships ahead of any new turn-level reason, so that a later release can
add one under a rolling upgrade.

### Fixed: a subagent's max-tokens is left unset when the spawning agent states none (EE-86)

`SubagentLlmDefaults.resolveModel` put a literal 4096 on such a fork, which won over the client's configured limit. CLI
and starter deployments are unaffected — no configuration surface sets that limit, so they send 4096 either way. An
application that builds `AnthropicConfig` or `OpenAIConfig` with its own `maxTokens` now gets it on forks too.

### Build and docs tooling (D-4, T-10, T-11)

- **`aimon-rewake-webhook` tests run on the `jakarta.annotation-api` the module ships** (2.1.1, was 3.0.0). The other
  three differences the first `checkTestClasspathVersions` run found are accepted with their reasons in
  `gradle/test-classpath-version-differences.txt`; none is left `UNDECIDED`. No shipped classpath changed.
- **The docs site carries a fragment across a translation.** A link from an untranslated page to a translated page's
  Korean anchor used to be dead under `/en/` (six links). The mkdocs hook now rewrites it to the id of the heading at the
  same position. `check-doc-links.py` fails on a link that can never be carried that way (a hand-written `<a id>` only
  the original has, a repeated heading, a twin with no anchor) and reports a pair whose headings are out of step.
- **The docs site no longer makes a heading of a line that starts `#113 …`** (T-11). Python-Markdown reads `#` with no
  space after it as a heading; github.com and the checks here do not. Fifteen lines on five pages — wrapped prose and
  list items that begin with an issue number — were an `<h1>` in the middle of the page and an entry in its table of
  contents. The mkdocs hook replaces that rule with CommonMark's (a space after the `#`); no source line changed, since
  most of them sit in records kept byte-exact.

### Changed (breaking): declarative guard hooks block when they could not judge (EE-64, EE-65, EE-66, EE-69, EE-72, EE-73, EE-80)

A guard event is `preTool`, `onStart`, `preCompact` or `permissionRequest`. A declarative hook on one of them now blocks
whenever it produced no verdict, and `failOpen: true` is the one opt-out. The guide has the full table
(`docs/features/hook/hook-config-guide.md`, "What a guard blocks").

- **Exit 126 and 127 block** (EE-66). A guard command the shell could not start used to read as "script malfunction,
  allow". Other non-zero codes are unchanged — exit 1 still allows.
- **`http` and `mcp` guards block without a verdict** (EE-65): unreachable, timeout, any non-2xx, an unreadable answer,
  an unknown `decision` value (including Claude Code's `"block"`), or no executor wired. All of these used to be a pass.
  `failOpen` is now honoured for these actions — never for a `deny` handler, from either `hooks.json` or front matter.
  A `postTool` handler still warns and proceeds.
- **An `http` guard reads Claude Code's answer shapes:** `hookSpecificOutput.permissionDecision` (`deny`, `allow`,
  `ask`), `hookSpecificOutput.updatedInput` and `continue: false`. When fields disagree the strictest wins, and a deny
  carries only the reason of the field that denied. They used to be read as allow. An `mcp` tool result is read for
  the native fields only — `decision` (now with `block` as a synonym of `deny`), `reason`, `feedback`, top-level
  `updatedInput`.
- **An `http` handler's `timeout` bounds the whole exchange**, response body included, and cancels the request.
- **The hook executor's outer timeout no longer lets a guard through** (EE-64), and neither does a hook pool that
  refuses the hook (saturated or closed) or a hook that throws before reaching its action. `ExecutionHook#getTimeoutBehavior()`
  is new; a hook registered in code that declares `FAIL_CLOSED` gets the same treatment, and hooks that declare nothing
  are unchanged.
- **The `timeout` of an `mcp` hook handler now ends the call.** It used to run up to the MCP server's `requestTimeout`;
  the smaller of the two wins.
- **An inapplicable entry under a guard event in `hooks.json` stops startup** (EE-72) — a `command` handler with no
  command, an unparseable `preTool` matcher, an `http`/`mcp` handler with no executor — with the file, event, entry and
  handler in the message; a reload keeps the previous config. An event name within two edits of a guard event
  (`preTol`) is treated the same way. Other unknown names still warn, now with a suggestion.
- **`Task` with `run_in_background` is refused inside the fork of a skill with active guard hooks** (EE-69), like
  background workflows and `ScheduleTask`: the subagent would outlive the guard. Foreground `Task` is unaffected.
- **`onStart` hooks fire for code-behavior subagents** (`SubagentBehavior`) too (EE-73); a block stops the behavior
  before it runs. The hooks see the spawning execution's environment, and non-blocking feedback is discarded.
- **`ShellHookOutcome.Unrun` gains seven constants** — `CALL_FAILED`, `CANCELLED`, `COMMAND_NOT_EXECUTABLE`,
  `COMMAND_NOT_FOUND`, `EXECUTOR_NOT_WIRED`, `INVALID_RESPONSE`, `STAGING_FAILED` — so an exhaustive `switch` over it
  outside this repository stops compiling. The enum is not serialized.
- **An external `ExecutionEnvironment` is now asked to `stage()` at every skill shell-hook fire** (that is where
  `AIMON_SKILL_DIR` comes from). It must be cheap when repeated; a null or blank answer, or an exception, means the
  command is not run and a guard blocks — so a provider that refuses a skill edited since load now blocks that skill's
  guard hooks where the hook used to run.
- **A hook's shell command stops when its execution is interrupted** (EE-80), through the execution's cancellation
  signal, on `preTool`, `permissionRequest` and a fork's `onStart`. A cancelled guard blocks regardless of `failOpen`.
  Other events are still bounded only by the command's timeout. *(The other guard events were covered later, and the
  report events deliberately left out — see "a guard hook's shell command follows the execution's interrupt on every
  event that has one" above.)*

### Fixed: the hook guide documented matchers the parser never supported

- Regex (`mcp__.*`), input-field (`Bash(command=^git\s+push)`) and `&` matchers **load without error and never fire**.
  The guide taught all three, and three of its example guards were written that way. The grammar is now documented as
  implemented — tool name, `*` glob, `Tool(glob)` for `Bash` and path tools, `|` — and the examples are corrected.
  **Check your own `hooks.json` and skill front matter for `Bash(command=…)`, `mcp__.*` or `&`.**

### Added: `http` and `mcp` hook handlers run in the CLI; skill hooks get `AIMON_SKILL_DIR` (EE-50)

- **`aimon-cli` runs `http` hook handlers, and `mcp` handlers when MCP servers are configured**, from both `hooks.json`
  and skill front matter. They were registered and never called.
- **`HttpActionExecutor.createDefault()` no longer follows redirects** — it re-sent env-templated headers to the
  redirect target and took that host's answer as the verdict — **and reads at most 1 MiB of response.**
- **Skill-declared shell hooks receive `AIMON_SKILL_DIR`** (and `skill_dir` on stdin): the skill's directory staged
  into the environment the hook command runs in, so `bash "$AIMON_SKILL_DIR/scripts/guard.sh"` resolves. It is unset
  for `hooks.json` hooks. If the skill cannot be staged the command is not run, and a guard blocks.

### Removed (breaking): `UserLocale` (EE-60); renamed: `SubagentExecutionEnvironment` → `SubagentLaunchContext` (EE-61)

- **`at.aimon.core.base.UserLocale` is gone**, with every `getUserLocale()` / `userLocale(…)` — on `HookContext` and
  its event contexts, the tool, compaction and subagent contexts — and `ToolContextKeys.USER_LOCALE`. Its one field was
  a time zone nothing read. Delete the calls; drop the `UserLocale` argument from `CompactionGuard` overrides and from
  the `TaskTool`, `WorkflowTool`, `SubagentBackedSkillForkExecutor`, `CompactCommand` and `ReloadInvoker` constructors
  (the other arguments keep their order), and `GraalJsWorkflowTool.Builder.userLocale`. Nothing persisted carried it.
- **`SubagentExecutionEnvironment` is renamed `SubagentLaunchContext`** — same package, same members. It is the bundle
  handed to `SubagentExecutionManager` to launch a subagent, not an execution environment. Replace the type name.
- Both are in `docs/migration/rename-maps.md`.

### Changed (breaking): subagents, forks and completion reasons (EE-44, EE-45, EE-75, L-26, RD-6)

- **A subagent no longer gets an invented `temperature` of 0.7.** It inherits the starting agent's `temperature`,
  `topP` and both penalties, and when the agent states none nothing is put on the request, so the deployment default
  reaches it. It also inherits the agent's `model.reasoningEffort` and `model.reasoningSummary`; each is still judged
  against the subagent's own model, so a rung that model does not accept is omitted and reported once.
- **A fork blocked by an `onStart` hook ends `CompletionReason.BLOCKED`** instead of `ERROR` (`Task` prints
  `Completion reason: BLOCKED`); a node on an older build reads it as `ERROR`. `HookRegistryReloader.bootstrap()` (use
  `loadInitial()`) and `HookHotReloadBootstrap.Started.isBootstrapSucceeded()` are deprecated — always true since EE-71.
- **A turn that runs a slash skill whose final answer was cut at `max_tokens` ends `TRUNCATED`**, not `COMPLETED`
  (inline and fork-mode). `isTruncated()` is new on `SkillExecutionResult`, `SkillForkOutcome` and
  `CommandExecutionResult`; the marker text is unchanged.
- **A `WorkflowJs` script may set only the attribute keys the operator allowed**
  (`GraalJsWorkflowTool.Builder.scriptAttributeKeys`, empty by default); registered keys stay pinned. **`aimon-cli`
  has no setting for the list, so there every script-set attribute is refused** — give the step a registered subagent
  that carries the attributes.
  `SubagentResolver.inline()` / `inline(registry)` refuse all script attributes — use `inline(registry, keys)`.
- **Added:** subagent definitions accept `hidden: true` — `Task` neither lists nor launches the definition, while
  `Workflow` roles, `WorkflowJs` `agentType` and fork skills still resolve it. An agent definition can state
  `model.reasoningSummary` (`none | auto | concise | detailed`), which takes precedence over the deployment key.

### Changed (breaking): context compaction and scheduled routines (SL-6, EE-11)

- **On version-2 logs the default context engine no longer folds what the model has not answered yet into the
  summary.** A fresh tool result or the latest input follows `[boundary, summary]` verbatim. When only that is left it
  warns instead of compacting; `/compact` on a view that is only unanswered input fails with "nothing to compact". At
  the blocking limit the view is brought under the limit within the one `prepare` the executor makes — the unanswered
  part is summarized together with what precedes it whenever leaving it out would not fit — and a forced compaction
  that still ends at or over the limit is reported with `STILL_OVER_BLOCKING` / `isOverBlockingLimit()`. When the
  pass needs two summary calls it is still one reported compaction (`CompactionMetadata.getSummaryCalls()` is 2), and
  the compaction hooks fire once per call. This gives up
  the engine's promise of matching version-1 output.
- **Each scheduled-routine fire carries its own read stamps.** An `Edit` step works after a `Read` step, and a `Write`
  step that overwrites an existing file is refused unless the file was read or written earlier in the same fire.
  Routines that overwrite a file without reading it must be re-registered with a `Read` step before the `Write`.

### Changed: configuration surface (L-1, L-2, L-8, CE-1, CE-2, EE-35)

- **The starter fails startup on an unknown key under `aimon.llm.model-capabilities`, `aimon.llm.anthropic` and
  `aimon.llm.openai`** (breaking), naming the key, instead of ignoring it. Unknown keys elsewhere under `aimon.*` are
  still ignored. An application with its own keys in those subtrees can exclude `AimonPropertiesBindingAutoConfiguration`.
- **Default sampling parameters can be set from configuration:** `aimon.llm.openai.{temperature,top-p,presence-penalty,frequency-penalty}`
  and `aimon.llm.anthropic.temperature` (CLI, in camelCase: `llm.openai.{temperature,topP,presencePenalty,frequencyPenalty}`, `llm.anthropic.temperature`). An agent definition's value
  wins, and a value outside the vendor's range fails startup naming the key.
- **A model-capability declaration that shadows a built-in row without restating one of its flags logs one WARN** at
  startup naming the row, the dropped flags and what to add. The declaration is still registered as written.
- **CLI configuration: `$${NAME}` writes the literal text `${NAME}`** without reading the variable (breaking for anyone
  who relied on it meaning `$` + value; write `$$${NAME}` for that).
- **A key written twice** in the CLI configuration file or in agent, subagent or skill front matter logs a warning
  naming the key; the last value is still the one used. Spellings YAML reads as one key (`yes`/`true`, `~`/`null`,
  `1`/`0x1`) count as the same key.
- **`NaN` is refused as `temperature`, `topP` or a penalty** — in `LlmModel`, `OpenAIConfig` and `AnthropicConfig`, and
  so from starter properties, CLI yaml and agent front matter — with the out-of-range message.
- **The directories a symbolic link in an on-disk bundle's `skills/` may resolve into are configurable:**
  `aimon.skill.allowed-link-roots`, `agent.allowedSkillLinkRoots`, `AimonStackSpec.Builder.allowedSkillLinkRoots`
  (default empty). Roots must be absolute and not a filesystem root — `PathSkillRepository.Builder` and
  `VirtualFileSystems.readOnlyLocal` now reject a relative root or `/` (breaking).

### Fixed: execution environment (EE-3, EE-5, EE-26, EE-46, EE-55)

- **A skill edited on disk before its first use no longer fails staging until restart** (local provider only — an
  external provider's `stage()` is its own): it is rescanned and staged
  under its current content key, with one WARN. Parsed `SKILL.md` content still changes only on reload or restart.
  This applies to resources made by `StagedResource.scan`; one assembled through `StagedResource.builder()` is refused
  when its source changed, as before, so files it never listed cannot reach `.aimon-staged/`. A skill refused for
  exceeding the staging limit stages on the next call once its large files are excluded or deleted.
- **`LocalFileSystem.getMetadata` no longer throws for a file whose modification time is older than its creation
  time** — on Linux, any file copied with `cp -p`, extracted from an archive or synced with `rsync -t`. `Read` failed
  on those files. Not introduced by this release; found by its tests on the Linux CI runner.
- **GridFS files report a content hash as their etag**, so rewriting a file with identical bytes no longer reads as
  "changed since it was read"; files written earlier keep the file id. The local filesystem gains an opt-in content-hash
  etag (`contentHashEtag` / `contentHashStamps`).
- **A workspace-resident skill is staged as a copy for an isolated workflow branch** instead of being handed the
  parent's directory, which the branch's file tools could not read.
- **An isolated workflow branch can no longer address `.worktrees/`** (`InvalidPathException`), and a shell-made
  `.worktrees/` in a branch is never promoted by a merge. These writes used to land in another branch's directory.
- **`LocalShell` re-enumerates a command's process tree when the kill grace runs out**, so a process forked during the
  grace is killed with it. A process whose parent already exited still escapes, and the `KillShell` answer and tool
  description now say so.

### Build and docs tooling (D-3, T-3, T-4, T-5)

- **`checkAll` includes `checkTestClasspathVersions`**: it fails when a module's tests resolve a different library
  version than the module ships, unless `gradle/test-classpath-version-differences.txt` records it with a reason; stale
  entries fail too. A dependency bump that moves a recorded version now fails the gate until the file is updated, and
  a dependency that does not resolve fails it before anything is compared.
- **`check-doc-links.py` fails a link from a docs-site page to a directory the site builds**; the 41 such links were
  retargeted and `docs/migration/` and `docs/project/` have index pages.
- **`check-translation-structure.py` fails on front matter mkdocs and the scripts would read differently**, and gains
  `--drift`, a manual audit of what a translation must not translate.

### Removed (breaking): the user-context block, and the snapshot types that fed it (EE-78, EE-10, EE-24)

- **The framework no longer has a synthetic `messages[0]` user-context block.** It was injected only when an executor
  was given an `AgentEnvironmentSnapshotProvider`, and no shipped assembly — bootstrap, the CLI, the starter — ever
  gave it one, so nothing a stock `AimonStack` sends to the model changes. What it would have carried was the current
  date (collected once per agent, as a UTC instant), a working directory the system prompt already states, and an
  extensions map nothing filled.
- **Removed types:** `AgentEnvironmentSnapshot`, `AgentEnvironmentSnapshotProvider`,
  `DefaultAgentEnvironmentSnapshotProvider`, `UserContextMessageBuilder`.
- **Removed methods:** `OrcaAgentExecutorFactory.withAgentEnvironmentSnapshotProvider`,
  `OrcaAgentExecutor.Builder.agentEnvironmentSnapshotProvider`,
  `OrcaAgentExecutionRequest.isUserContextInjectionEnabled()` and `Builder.userContextInjection(boolean)`,
  `SubmitOptions.getUserContextInjection()` and `Builder.userContextInjection(boolean)`. Delete the calls.
- **Stored data keeps decoding.** `userContextInjection` was a field of the serialized `SubmitOptions` in session
  snapshots and in the Redis, Postgres and MongoDB inboxes. It is no longer written, the name is retired, and a
  document that still carries it decodes to the same options without it. `SubmitOptionsCodec.FIELD_USER_CONTEXT_INJECTION`
  is removed and `TOP_LEVEL_FIELDS` no longer lists it.
- **If your model needs today's date, hand it over yourself**, in the time zone and precision you choose: put
  `{{currentDate}}` in the agent definition's system prompt and fill it per turn with
  `SubmitOptions.systemPromptVariable(...)`. The embedding guide has the example (§6.2.2). An embedder that did set a
  snapshot provider loses the block and should move to that.
- **Sessions that already stored such a block keep it.** It stays in their transcript as a synthetic entry, with the
  date it was given then; new sessions get none.

### Added: `responsesApiEnabled` is a configuration key (L-2)

- **`llm.openai.responsesApiEnabled` (CLI yaml) and `aimon.llm.openai.responses-api-enabled` (starter)** set
  `OpenAIConfig.Builder.responsesApiEnabled`, which was reachable from Java only. `false` sends every request to
  `/v1/chat/completions` — the switch for an OpenAI-compatible gateway that implements only that endpoint while passing
  real model names through, where a `gpt-5*` or o-series name otherwise routes to `/v1/responses` and gets a 404. Unset
  keeps the default (`true`). Under any other provider the key is refused by name, like the rest of the `openai` block.
- **On `api.openai.com` itself, `gpt-5.6-terra` forced onto Chat Completions takes tools only with
  `reasoningEffort: none`.** Measured on 2026-10-05: with one function tool, `none` is a 200 and `low`, `medium` and
  `high` are each a 400 (*"Function tools with reasoning_effort are not supported for gpt-5.6-terra in
  /v1/chat/completions…"*); without tools all four are a 200. The client sends what was configured — it substitutes
  nothing, and a gateway may answer differently — and **warns once before it does**: a tools request for such a model
  that goes out with a rung other than `none`, or with no effort at all — none configured, or one the client omitted
  as off the model's ladder — logs what was measured and the two exits (L-28).
- The sampling parameters (`temperature`, `topP`, the two penalties) got their configuration keys in the same release;
  see "Changed: configuration surface" above.

### Fixed: foreground `Bash` is also stopped through the shell's cancellation signal (EE-54)

- **A foreground `Bash` call now hands the shell a cancellation that the execution's own signal trips.** It was stopped
  only by the thread interrupt, which `LocalShell` answers and the shell contract does not promise — a remote shell's
  blocking call could ignore it, or return while the remote command kept running. The thread interrupt is still sent;
  `getInterruptBehavior()` is still `THREAD_INTERRUPT`. The result reads the same whichever of the two ends the command.
- **Two things an embedder can observe.** Requesting an interrupt now runs the shell's kill on the requesting thread:
  about 200ms for a command that ignores SIGTERM, 0–1ms otherwise. And a command whose execution was already
  interrupted is no longer started and killed; it is not started.
- A shell gets this only if it declares and implements `ShellFeature.CANCELLATION`. Hook shell commands carry it on the
  events listed under EE-80 above, and since the later EE-80 entry on every guard event whose execution has a signal.

### Fixed: skill staging is published in one step and refuses files the disk merged (EE-17, EE-38)

- **A staged copy is written to a temporary sibling directory, verified there, and renamed into place.** `LocalStaging`
  used to copy into the target and delete it on failure, so a second process sharing the workspace could read a
  half-copied skill — or have its finished copy deleted by the other's failed one. On a host directory the publish is one
  atomic rename: a reader sees no target or a complete one, and the loser of a race returns the winner's copy untouched
  — also when an invalid copy was in the way and the winner's landed while the loser was replacing it.
  On a file system without a directory rename (S3, GridFS) files are moved in one by one with the marker last; no stager
  deletes the target, and bytes that failed verification never reach it. The startup sweep also removes leftover
  `*.tmp-*` directories.
- **A skill holding names that differ only by case (`RUN.sh`, `run.sh`) is refused on a disk that merges them.** The
  copy was verified against the bytes read from the source, so it passed while the disk held one file under both names.
  When two names fold to the same string the staged copy is now read back and hashed; a mismatch is a
  `StagingException` naming both paths. On a case-sensitive disk such a skill stages as before.
  `VfsPaths.foldCase` is now public.

### Fixed: `ReadOnlyLocalFileSystem` applies the link rule to every read-side method (EE-36)

- **`exists`, `isDirectory`, `getMetadata` and `list` check the real path first**, as `read` and `listRecursive` did. They
  followed links unchecked, so a link in a skill directory revealed whether a file outside the allowed roots existed and
  how large it was. A link that fails the check is an `InvalidPathException` from all of them — not `false`, which
  would have let a refused directory stage as an empty copy. A dangling link is resolved before it is checked — one
  segment at a time, as the kernel would — so "absent" and "refused" no longer tell the two apart. `listRecursive`
  confines its start directory and the dangling links it meets for the same reason.
- **`read` opens the path it checked**, without following links, closing the window in which the link could be swapped
  between the check and the open.

### Fixed: artifact archiving kept one file per name, counted an edited file twice, and could fail without a word (EE-19)

- **The archive path keeps the file's path under the working directory** (`artifacts/{key}/a/report.md`). `a/report.md`
  and `b/report.md` used to share one archive path: the second overwrote the first and both artifacts pointed at it. A
  file at the working directory's root archives where it did before.
- **A file registered again counts once against the execution's limit**, at its latest size. Every `Edit` used to add
  the whole file again. `ArtifactCollector.totalBytesExcluding(storage, path)` is new.
- **`Edit` no longer archives a file whose size it could not read as zero bytes**, which skipped the limits; the result
  carries `[artifact not registered: its size could not be read, …]`. An unexpected failure while registering now adds a
  note too instead of nothing.
- **A re-registration whose copy fails leaves the earlier archived copy in place.** The copy is written beside the
  archive path and moved over it; it used to be written in place and deleted on failure, taking the copy the earlier
  registration still pointed at. (EE-79)

### Tests: the declaration-to-descriptor hand-off is checked for every capability key (L-13)

- `ModelCapabilityDeclarationTest.everyDeclarableKeyReachesTheDescriptor` checks, with no key named in the test, that
  each declarable key alone yields the `ModelCapabilities` its same-named setter builds. A key added to the declaration
  and forgotten in `resolve(Builder)` used to leave the operator's setting bound and unused, with both surface guards
  green. `aimon-core`'s tests now depend on `aimon-llm-capability-testkit`.

### Tests: the Responses `incomplete` / `max_output_tokens` stop reason is measured live (RD-8)

- Two tests in `OpenAIReasoningLiveTest` (run only with `OPENAI_KEY`) cut a response at the endpoint's minimum budget
  and require `StopReason.MAX_TOKENS` from both the response body and the streaming terminal event. Measured on
  2026-10-05. The `content_filter` branch cannot be provoked and is still read from documentation.

### Docs CI: the heading self-tests fail on ten fence and comment readings they used to ignore (backlog T-9)

- `check-backlog-registers.py --self-test` (57 → 68 cases) and `check-doc-links.py --self-test` (10 → 16) now pin the
  readings `SHARP EDGES` describes. Each of the ten one-line changes listed in T-9 left all four commands green; each
  now turns a self-test red.

### Fixed: follow-ups from #225's final review

- **`Edit` no longer merges a lone CR and an LF into one line break at the edge of an edit.** Deleting the text between
  them, or inserting a break beside one, lost a line in files that mix lone CR with LF. Where an edit's edge would put a
  CR against an LF, an LF now goes between them, so both breaks remain. (EE-76)
- **`PathRuleVirtualFileSystem.search` refuses `maxResults < 1` itself**, as the `VirtualFileSystem` contract says,
  instead of relying on the delegate before slicing the result. (EE-39)
- **The CLI's configuration errors echo no value at all.** Only a property-name error keeps Jackson's wording; any
  other mapping failure names the expected type or accepted values, or just `invalid value` — an out-of-range number
  used to be quoted. (L-5)

### Fixed: `Edit` no longer rewrites line endings it was not asked to touch (EE-76)

- **`Edit` keeps the file's bytes outside `old_string`.** It read files line by line, so every edit dropped one
  trailing newline and turned a CRLF file into LF throughout. It now matches on a view of the file with every line
  break (CRLF, LF, lone CR) folded to `\n` — what `Read` shows, and so what the model writes — and splices the
  replacement into the stored bytes at the matched span only. Lines the edit adds take the file's prevailing ending.
- **Two new refusals.** An empty `old_string` is an error (it used to loop forever counting occurrences), and so is an
  edit whose `old_string` and `new_string` differ only in line endings, which would change nothing.

### Fixed: `S3FileSystem.getUsageSummary(path)` counts only that subtree (EE-77)

- **It used the interface default, which reports the whole bucket.** Wrapped in `PathRuleVirtualFileSystem` or
  `ScopedVirtualFileSystem`, an S3 backend therefore counted every tenant and the control store. It now lists under the
  path's prefix, throws `FileNotFoundException` for a missing path and `InvalidPathException` for a file.
- **Behaviour change at the root:** `getUsageSummary()` now counts empty directories made with `createDirectory`, as
  GridFS does, so the root and per-path counts follow one rule.

### Fixed: messages that did not say what they knew, a REPL renderer that could die mid-turn, stale model examples

- **The CLI's `Invalid configuration structure in: <file>` now names the key.** It appends `(at <dotted.key>: <Jackson's
  reason>)` — `llm.reasoningEffor: Unrecognized field "reasoningEffor", not marked as ignorable` — so a typo or a bad
  value no longer needs `--verbose` to locate. For a value the key cannot take it names the expected type or the
  accepted values instead of Jackson's text, which quotes the value — a secret expanded from `${ENV}` into the wrong
  key would otherwise reach stderr. The full cause is still attached. Backlog L-5.
- **The Anthropic thinking-budget clamp warning reads `only 1 token` and names both remedies.** Besides "Raise
  maxTokens" it names the effort rungs that fit under that `maxTokens` (`low (2048) or minimal (1024)`), or, when the
  budget came from `thinkingBudgetTokens`, says to lower that instead — a configured budget wins over the effort, so
  lowering the effort would change nothing. Backlog L-15.
- **A background subagent's answer cut at `max_tokens` is now named as such where the parent reads it.** `AgentOutput`
  prints the same `Completion reason: TRUNCATED (the subagent's final answer is incomplete)` line after the result that
  the foreground `Task` result prints, and the completion notice (queued notification and `SubagentTaskCompleted`
  detail) puts it at the head, where the notice's 500-character cut cannot drop it. Backlog L-25.
- **The REPL no longer throws on `InterruptedAt` or `RejectedAt`.** `OutputFormatter.displayEvent` handled 14 of the 16
  `AgentExecutionEvent` subtypes; the other two reached an `IllegalStateException`. `InterruptedAt` is now a deliberate
  no-op (the `[Interrupted]` result banner and the streamed text already show it) and `RejectedAt` prints an
  `[Input rejected]` line, since no result follows a dropped input. A test now requires a display method for every
  permitted subtype. Backlog RD-3.
- **Copyable examples no longer name models the API answers 404.** The `aimon-llm-anthropic` README, the
  `AnthropicConfig` / `AnthropicLlmClient` javadoc and the subagent parser format examples drop the model line and say
  what runs without one. Backlog L-27.

### Build: Quartz and OpenSearch tests run on the versions those modules ship (backlog D-2)

- **`aimon-scheduling-quartz` and `aimon-knowledge-opensearch` resolve both test classpaths consistently with
  `runtimeClasspath`**, the block `aimon-cli` has carried since #99. `spring-boot-starter-test` had raised
  `jakarta.xml.bind-api` 4.0.4 → 4.0.5 on the first and `jakarta.annotation-api` 1.3.5 → 3.0.0 on the second, and
  `snakeyaml` 2.7 → 2.6 on both test compile classpaths; all four differences are now 0. Published POMs are unchanged.
- **The annotation jar was inert on both sides** — nothing on the OpenSearch runtime classpath references a class in
  1.3.5, and only `spring-context`, which no test there loads, names 3.0.0 — and it is aligned anyway so the next
  client or Spring Boot bump cannot reopen the gap unseen. Why it is aligned rather than accepted like the
  Testcontainers annotations is in `gradle/libs.versions.toml` and `docs/backlog/module-dependency-scope.md`.

### Docs CI: the link check no longer anchors `#` comments in YAML front matter (backlog T-6)

- **`docs_tree.anchors_of` blanks the front matter before reading headings**, the block
  `check-translation-structure.py` already strips. Seventeen anchors in eight bundled agent files under
  `modules/aimon-cli/src/main/resources/agents/` disappear; none was linked and no `docs/` anchor changed.
  `check-doc-links.py --self-test` gains the case.

### Fixed: the local staging area ignores itself and re-checks a copy it did not make (EE-4, EE-37)

- **The first copy into `.aimon-staged/` writes `.aimon-staged/.gitignore` containing `*`.** Nothing wrote it
  before; the docs asked users to add the directory to their own `.gitignore`, and a workspace that is a repository
  showed every staged copy in `git status`. A `.gitignore` already there is left as it is. A staged resource named
  `.gitignore` is refused.
- **A staged copy is reused only when it is the copy its path names.** The marker used to be checked for existence
  alone, and the path is predictable (`{name}/{contentKey}`), so a copy committed to a repository or planted through
  the shell — with a marker holding the right key and other bytes — was served as is. The first time a provider meets
  a copy it did not make, it now checks that the marker holds the key, that every resource file is there, and that
  they hash to the key; otherwise it copies again. A file that is not the resource's is deleted rather than causing a
  re-copy, so what running a staged script leaves (`__pycache__`) does not delete the copy under a running process on
  every start. The check is remembered per copy, so a copy is read once per process. A shell can still change a copy
  after that check (design §2 non-goals). The `.gitignore` is also written on the reuse path, so copies staged before
  this change get it.

### Fixed: `PathRuleVirtualFileSystem` hides its `DENY`ed subtrees from usage and fills `search` (EE-34, EE-39)

- **`getUsageSummary()` and `getUsageSummary(path)` leave `DENY`ed subtrees out.** The no-arg call was delegated as
  is, and so was a path naming the root or a directory above a hidden prefix, so the local environment's totals
  counted the `.aimon/` control store. Above a hidden prefix the decorator now lists its way down and sums the
  visible entries; elsewhere it still asks the delegate's path-scoped overload. An entry the delegate will not
  describe — on a local workspace, a symbolic link — is counted as a zero-size file, as the delegate's own walk counts
  it, instead of failing the whole total.
- **`search` returns up to `maxResults` visible hits.** It passed `maxResults` to the delegate and then dropped
  hidden hits, so a search whose walk met `.aimon/` first could come back short or empty while visible matches
  existed (reproduced on the local file system). It now repeats the search with a doubled limit until it has enough
  visible hits or the delegate runs out. A directory with no hidden prefix beneath it is searched once, as before.

### Docs: `StackAgentRuntimeProvisioner.Assembly.getFileSystem()` says what it returns (EE-22)

- **Its javadoc now says when the result is the control store** — a local setup with a caller-supplied provider — and
  that a supplied or factory-made file system is returned whole, with `.aimon/` not hidden.

### Fixed: the framework's write-once `ToolContext` keys are checked before `ToolContextKeys` is loaded (EE-32)

- `executionEnvironment`, `executionEnvironmentProvider` and `hookRegistry` were registered as write-once only when
  `ToolContextKeys` was initialised, so a string write that came first was not checked. `ToolContextKey` now knows
  those three names from the start. A write-once key declared elsewhere is still registered when its class loads.

### Docs: the knowledge store guide's runtime example sets an execution environment provider (EE-62)

- **`opensearch-knowledge-store-guide.md` (and its `.en.md`) now builds a `LocalExecutionEnvironmentProvider` and
  passes it to `OrcaAgentRuntime.builder().executionEnvironmentProvider(…)`.** The example filled in the control
  filesystem, the user locale and the knowledge store but not the provider, which the builder does not require. Copied
  as it stood, it built a runtime whose every execution got an unavailable environment: `KnowledgeSearch` worked, and
  every file tool and `Bash` call failed with `Execution environment unavailable: no ExecutionEnvironmentProvider is
  configured`. The guide now says so, says who closes the provider, and points to the embedding guide for the rest of
  the assembly.

### Changed: staging a skill with no execution environment in the context is an error (EE-20)

- **`Skill` and a skill-backed slash command no longer succeed with `${AIMON_SKILL_DIR}` empty when the tool context
  has no `ToolContextKeys.EXECUTION_ENVIRONMENT`.** They logged a WARN and rendered the body anyway, so
  `bash ${AIMON_SKILL_DIR}/x.sh` became `bash /x.sh` and the call reported success. They now fail with `Failed to stage
  skill '<name>': No execution environment in tool context` — the message the file tools and `Bash` give for the same
  missing key (execution-environment design §3: no host fallback). `SkillRenderContextAccess.builderFor` throws the
  `IllegalStateException` that `ExecutionEnvironmentAccess.require` throws.
- **Who notices.** Only a hand-built tool context: every executor (turn, slash command, fork, scheduled routine)
  publishes the key, as an unavailable environment if nothing else. A skill with no staged resource (a hand-built
  `Skill`) needs no environment and still renders with `${AIMON_SKILL_DIR}` empty. Tests that call `SkillTool` with
  `ToolContext.empty()` on a registry-loaded skill need a context carrying an environment.

### Fixed: every skill staging failure is reported as one (EE-15)

- **`SkillBackedCommandExecutor` turns any exception from staging into a failed `CommandExecutionResult`.** It caught
  only `StagingException` and `ExecutionEnvironmentUnavailableException`, but `stage()` can also throw what the
  workspace's filesystem throws mid-copy (`InvalidPathException`, `BackendConnectionException`, …) or whatever a
  provider's own environment throws. Those escaped the executor as exceptions. Through `DefaultCommandExecutionManager`
  they still ended as a failure, but as `Command execution error: …` rather than `Failed to stage skill '<name>': …`;
  a caller of the executor directly got the exception.
- **The `Skill` tool no longer reports a refused skill directory as `Invalid parameter`.** An `InvalidPathException` from
  staging is an `IllegalArgumentException`, so it fell into the tool's input-error branch. It now reads `Failed to stage
  skill '<name>': …` like every other staging failure.

### Fixed: an inline skill invoked as `/my-skill` can `Edit` what it `Read` (EE-31)

- **The slash command's tool context now carries a read-stamp map (`ReadTool.FILE_STAMPS_KEY`).** It is built by hand in
  `OrcaAgentExecutor.executeCommand` and never had one, so an inline skill's `Edit` answered "Read the file before
  modifying it" to every call, even right after a `Read` of the same file. The map is fresh per command, as a turn's is
  fresh per execution: a file read in an earlier turn or an earlier slash command must be read again.
- **What an operator may notice.** The same gap switched `Write`'s stale-write guard off on that path, so an inline
  slash skill could overwrite an existing file it had never read. That is now refused, as it is in a turn. Fork-mode
  skills are unchanged; their fork already had its own map.

### Policy: `internal` packages are not public API, and the build says so

- **`docs/project/api-stability.md` §2 now names `<package>.internal` beside `*.impl`.** The five `internal` packages
  (`at.aimon.core.memory.file.internal`, `at.aimon.session.{mongodb,postgres,redis,routing}.internal`) already
  described themselves that way and every public entry point sits outside them — `SessionRouterBuilder`, not
  `DefaultSessionRouter` — but the policy only listed `impl`, so by its letter they were public. Code that imports one
  of them from another module may break in any release.
- **`InternalPackageBoundaryTest` enforces it.** No main source may import an `internal` package from outside the tree
  that owns it. It reads `import` lines across every module, since four of the five live outside `aimon-core`. One
  accepted exception: the unpublished `aimon-session-testkit` casts to `DefaultSessionRouter`.

### Build: `checkAll` holds undocumented public API to a per-module baseline

- **New `checkJavadocCoverage`, part of `checkAll` (so of CI and the release gate).** Each published module's
  `javadocCoverage` count must equal its line in `config/javadoc/coverage-baseline.properties`; a module with no line
  is held to 0, so a new published module starts fully documented. It fails both ways: above the baseline, with the
  path of the module's warning list; below it, naming the number to lower the line to, so the gain is kept in the same
  change. The baseline starts at the current count, 2,628.
- **What it does not catch.** It compares totals, so documenting one element and adding an undocumented one passes.

### Build: `./gradlew javadocCoverage` counts the public API that has no javadoc

- **A report-only task that measures one of the `1.0` conditions.** The published `javadoc` task runs with
  `-Xdoclint:none`, so nothing could say how far the code was from "javadoc on every public API"
  (`docs/project/api-stability.md` §6). Every published module now has `javadocCoverage`: it runs the toolchain's
  `javadoc` over the module's sources outside `*.impl` and `*.internal` with only doclint's `missing` group, writes each warning to
  `build/reports/javadoc-coverage/warnings.txt` and the counts by kind to `summary.properties`, and never fails. The
  root task of the same name prints one line per module and the total. The published javadoc jar is unchanged.
- **First count: 2,628** across 16 modules — 2,218 of them in `aimon-core`; `aimon-bootstrap`, `aimon-llm-anthropic`
  and `aimon-memory-testkit` have none.

### Fixed: a Markdown, HTML or CSV attachment no longer fails the turn on Anthropic

- **`AnthropicMessageConverter` now sends every text document with `media_type: "text/plain"`.** It used to copy the
  block's own MIME type into the plain-text source, but `text/plain` is the only value the API accepts there, so a
  `text/markdown`, `text/html` or `text/csv` attachment — three of the four text types `DocumentContentBlock` allows —
  answered 400 `media_type: Input should be 'text/plain'` (measured live on 2026-10-05). The SDK does not check its
  schema before sending, so nothing caught it locally; a converter test even pinned `text/markdown` on the wire. The
  file name still reaches the model as the document's `title`.

### Fixed: follow-ups from #164 — `text/*` attachments, a thinking-only stream that fails, OpenAI's traffic warnings

- **A `FileInput` with a `text/*` MIME type the document block does not accept is sent as text instead of
  throwing.** `UserInputConverter` routed every `text/*` file to `DocumentContentBlock`, which accepts five types
  (`application/pdf`, `text/plain`, `text/markdown`, `text/html`, `text/csv`) and threw `IllegalArgumentException` on
  the rest, so attaching `text/yaml`, `text/xml`, `text/x-java` — or `text/plain; charset=utf-8` — failed the turn at
  conversion. The converter now asks the block (new `DocumentContentBlock.isSupportedMimeType(String)`) and degrades
  any other `text/*` to a `TextContentBlock` with the file's UTF-8 content under a `[File: <name> (<mime>)]` header —
  the one the provider converters put on a text document, so two such attachments stay distinguishable. The image
  branch had the same shape: an `image/*` outside `ImageContentBlock`'s four types (`image/svg+xml`, `image/bmp`,
  `image/heic`) threw too. It now asks `ImageContentBlock.isSupportedMimeType(String)` (new) and degrades to the
  `[File: …]` placeholder.
- **A provider error after reasoning-only deltas now emits the synthetic `finishReason="error"` completion.** The
  executor decided whether a subscriber had seen a stream start from the text channel's counter alone, so an attempt
  that streamed only thinking and then failed left its `AssistantReasoningDelta`s with nothing closing them — in the
  REPL, an open `[thinking]` line. Either channel now counts. `totalLength` stays the answer text's length, `0` here.
- **The OpenAI client keeps reporting a dropped reasoning trace while it keeps happening.** A stored trace authored by
  another provider, one this build cannot parse, one anchored to a tool call that is gone, and reasoning that comes back
  without `encrypted_content` were reported through the once-per-signature set, so the first occurrence got a `WARN`
  and every later one was silent. They now go through a recurring counter, as they already did on `AnthropicLlmClient`:
  a line at the 1st, 10th, 100th … occurrence, the count appended from the second line on. Configuration divergences
  (sampling, effort, penalties) stay once-only.
- **The bundled `skill-creator` now says where it was changed.** `references/schemas.md` carries a notice that its
  `benchmark.json` sample was edited by #132, as the skill's Apache-2.0 licence §4(b) asks of modified files.
- **Docs.** The `AnthropicConfig` / `AnthropicLlmClient` javadoc examples and the module README read
  `ANTHROPIC_API_KEY`; they now read `ANTHROPIC_KEY`, the name the live tests, `CONTRIBUTING.md` and the CLI's sample
  config use.

### Fixed: a skill invoked as `/my-skill` runs its fork under the skill's own hooks (EE-68)

- **A fork-mode skill's frontmatter hooks now apply however the skill is invoked.** Until now only the `Skill` tool
  activated them; the same skill typed by the user as a slash command forked without them — its `onStart` hook did not
  fire, an `onStart` guard that blocks let the fork run to a successful answer, and a `preTool` guard did not stop the
  fork's tool calls. `LlmSkillExecutor` now activates the skill's hooks around the fork, the way `SkillTool` does, with
  the activator `OrcaAgentExecutor` publishes in the slash command's tool context (new
  `ToolContextKeys.SKILL_HOOK_ACTIVATOR_KEY`) together with the registry to layer over (`ToolContextKeys.HOOK_REGISTRY`).
  Both paths resolve the activator through one `OrcaSkillHookActivatorResolver`: a `ScopedSkillHookActivator` when the
  runtime has a hook registry, none otherwise.
- **What an operator may notice.** A skill's guards now hold on `/skill` as they do on a model's `Skill` call: an
  `onStart` block fails the command with `Skill fork failed for '<skill>': …`, a `preTool` deny refuses the fork's tool
  call, and background `Workflow` / `WorkflowJs` and `ScheduleTask` are refused inside the fork. Inline-mode skills are
  unchanged — they have no fork, so their hooks fire on neither path. The hooks are still never registered with the
  runtime's registry (EE-49).
- **Embedders.** A `LlmSkillExecutor` called without `SKILL_HOOK_ACTIVATOR_KEY` in its tool context activates nothing,
  as before. The slash path's activator is resolved from the runtime, like its fork executor, not taken from a
  `SkillTool` you registered yourself — a host that gave its own `SkillTool` a `NoOpSkillHookActivator` to switch skill
  hooks off will now see them on `/skill`.

### Added: a shell can tell a hook's command from the model's (`ExecutionOptions.hook`)

- **`ExecutionOptions.isHook()`** (builder: `hook(boolean)`, default `false`, carried by `toBuilder()`) marks a command
  run on behalf of a hook — a skill-declared or `hooks.json` shell hook — rather than as a tool call of the model.
  Every hook shell action sets it: `DefaultShellActionExecutor` and `HostShellActionExecutor` share the ladder that
  builds the options. `Bash` never sets it.
- **What a shell does with it.** A shell that keeps per-session state — a sandbox whose `cd`/`export` persist between
  commands and which runs one command at a time per session — must run a hook's command outside that session: it
  takes no session lock and saves no state, though it may start from the session's current state. Without that, a
  `preTool` shell guard on a parallel tool call could fail on "shell is busy" and be read as a block (EE-51), and a
  hook's `cd`/`export` was kept in the model's shell. `LocalShell` starts a process per command and ignores the flag,
  so nothing changes for the local provider. A wrapper that derives options with `toBuilder()` carries it over;
  `WorkingDirectoryShell` and `BackgroundBashManager` already do.
- **aimon-sandbox** compiles unchanged; its `SandboxShell` keeps treating hook commands as the model's until it reads
  the flag.

## [0.3.1] - 2026-10-04

> **This patch release is not compatible with 0.3.0 — an exception to the patch promise in
> [`docs/project/api-stability.md`](docs/project/api-stability.md) §1, recorded here after the fact.** That
> policy says a patch is source- and binary-compatible; 0.3.1 shipped the `ExecutionEnvironment` work, which
> breaks public SPI and behaviour. Upgrade from 0.3.0 as you would across a minor: read every
> `Changed (breaking)` section below, plus the two marked inline — `ShellActionExecutor`'s `run` signatures
> (under EE-9 · EE-12) and the new `ShellFeature` constant (under EE-13). The sharpest edges for a library user
> are `OrcaToolProviderContext` (tools take a per-execution `ExecutionEnvironment`) and `HookContext`
> (`getEnvironment()` → `getUserLocale()`, EE-14). Old name → new name: [`docs/migration/rename-maps.md`](docs/migration/rename-maps.md).

### Changed (breaking): an `onStart` hook that blocks stops a fork, and a `hooks.json` that does not load stops startup (EE-70, EE-71)

Two places where a guard that could not judge still let the work through are closed. No type, method signature or wire
format changes — both are **behaviour changes an operator's existing configuration can run into**.

**An `onStart` hook that blocks stops the fork (EE-70).**

- **An operator's `hooks.json` `onStart` now gates every fork, not only the main turn.** `onStart` fires each time a
  fork starts — a `Task` subagent, a skill fork, a workflow subagent — with that fork's goal as the user message. Until
  now a block there was dropped and the fork ran. Now a hook that exits 2, or whose command cannot be run (no
  environment, an unavailable one, a timeout, a shell failure — the EE-51 rule), stops the fork before its first LLM
  call. **A hook written to check what the user typed will start refusing forks** whose goal it does not like, or all
  of them if it cannot run there. To keep it to the main turn, branch on `AIMON_INVOKER_TYPE` in the script
  (`MAIN_AGENT` for the turn, `SUBAGENT` for a fork). `failOpen: true` is not that switch: it lets a hook through only
  when its command could not run, and an exit 2 still blocks.
- **What the parent sees.** The fork ends as a failed result — `CompletionReason.ERROR`, zero iterations, the message
  `Execution blocked by OnStart hook [SUBAGENT/<name>]: <reasons>` — delivered the way any failed fork is: `Task`
  reports `Status: FAILURE`, a skill reports `Skill fork failed for '<skill>': …`, a background task settles as
  `FAILED`, a workflow step fails. The fork's `onStop` does not fire (nothing started; a main execution an `onStart`
  hook blocks fires none either); the spawning side's `subagentStop` fires with `success=false` and the reason.
- **A refused goal is not kept for a resume.** The blocked result's snapshot is the transcript as it stood before the
  goal: a blocked resume hands back the restored conversation unchanged, so a later `Task(resume=…)` does not replay
  the refused goal, and a blocked fresh background fork saves nothing, so its task id is not resumable.
- **A skill's `onStart` hook is a guard again.** `SkillHookSet.guardEvents()` is back to four (`onStart`, `preTool`,
  `permissionRequest`, `preCompact`), so a skill whose only hook is on `onStart` now makes `Workflow` / `WorkflowJs`
  background mode and `ScheduleTask` refuse inside its fork, and `failOpen` on a frontmatter `onStart` entry is
  meaningful (it no longer logs "the event cannot block").
- A custom `SubagentExecutor` is unaffected. A subagent whose name has a code behavior (`SubagentBehavior`) registered
  fires no `onStart` at all, so these hooks do not reach it (EE-73).

**A `hooks.json` that does not load stops startup (EE-71).**

- **The CLI no longer starts with a broken `hooks.json`.** A file in any layer (`~/.aimon/hooks.json`,
  `<project>/.aimon/hooks.json`, `<project>/.aimon/hooks.local.json`) that does not parse — broken JSON, an unknown
  handler `type`, a `timeout` of zero or less — used to be logged at WARN and the agent ran with **no** file hooks from
  **any** layer. Now startup fails: `Configuration error: hooks config <path> (<LAYER> layer) is invalid: <parser
  detail, with line and column>`, and the REPL does not open. Fix the file or remove it; a missing file is not an
  error. There is deliberately no flag to start anyway.
- **A file that is there but cannot be read is the same failure.** A `hooks.json` without read permission, a directory
  at that path, or a `.aimon` directory that cannot be searched used to be skipped with a WARN ("intentional
  fail-soft"); each now fails the load (`… could not be read: …`). When whether the file exists cannot be determined
  at all, the message carries the underlying exception, e.g. `cannot determine whether the file exists
  (java.nio.file.AccessDeniedException: …)`.
- **Two situations that are not failures.** An empty `hooks.json` — zero bytes, whitespace only, or `null` — is a layer
  with no hooks and does not stop startup. A path one of whose components is a regular file rather than a directory (`~/.aimon` is a
  file) cannot hold a config file, so that layer is absent, with a WARN naming the file.
- **`HookHotReloadBootstrap.start()` and `HookRegistryReloader.bootstrap()` throw `HookConfigParseException`** instead
  of logging and carrying on; nothing is registered and no watcher is started. `bootstrap()`'s `boolean` and
  `Started.isBootstrapSucceeded()` remain and are now always `true` — code that tested them for `false` has a dead
  branch (EE-75). **A host that calls `start()` at startup now fails to start on a broken file**; in a Spring
  application the bean fails and the context does not come up. A host that wants the old behaviour has to catch the
  exception explicitly. Neither `aimon-bootstrap` nor `aimon-spring-boot-starter` wires `hooks.json` themselves, so
  they are unchanged.
- **`HookConfigLoader.load()` messages name the file and its layer**, so a failed hot reload's `failureReason` does
  too. A failed reload keeps the previous configuration, as before — and a file that is not a regular file or cannot
  be read during a reload is now such a failure, so the previous configuration stays instead of that layer being
  dropped from it.
- Handler-level problems found when the config is applied — a `command` handler with no `command`, an unknown event
  name — are still skipped with a WARN (EE-72).

### Changed (breaking): skill hooks, guard hooks and background commands stay inside the execution they belong to (EE-49, EE-51, EE-58)

Three boundaries that were drawn at the agent runtime are now drawn at the execution, so that a provider giving each
session its own environment (a sandbox) does not have one session's hooks or commands reach into another's. All three
change public SPI; they ship together so external repositories follow once.

**Skill hooks fire in the skill's fork only (EE-49).**

- **A skill's hooks are no longer registered with the runtime's `HookRegistry`.** They are layered over the registry
  the skill's fork dispatches against (`SkillScopedHookRegistry`) and reach that fork and the forks it starts — `Task`,
  `Workflow` / `WorkflowJs` in foreground mode, a nested skill. They no longer fire for another session of the same
  agent, **nor for the execution that invoked the skill** (which used to see them on parallel sibling tool calls while
  a fork-mode skill ran). An inline-mode skill has no fork; its hooks do not fire, and loading one that declares hooks
  logs a WARN. Code that enumerated the runtime registry to find skill hooks finds none.
- **`SkillHookActivator.activate(Skill)` is `activate(Skill, ToolContext)`**, and `SkillHookScope` gains
  `hookRegistry()`. `RegistryBackedSkillHookActivator` is renamed `ScopedSkillHookActivator`.
- **New write-once key `ToolContextKeys.HOOK_REGISTRY`** — the registry an execution dispatches against — read with
  `HookRegistryAccess.of(toolContext)`. **A custom `SkillForkExecutor`, and any custom tool that spawns a subagent,
  must hand the fork that registry** and fall back to its own only when the context has none. One that keeps passing a
  registry captured at construction runs the fork without the skill's hooks: a guard among them is off, silently.
- **`Workflow` and `WorkflowJs` refuse `mode: background` while a skill's guard hooks are active.** A background run
  executes on the agent-scoped runner and cannot carry the caller's registry, so the skill's `onStart` /
  `preTool` / `preCompact` / `permissionRequest` hooks would not cover it. The tool error says to run in foreground mode. Skill
  hooks that only observe do not refuse the run and do not fire for its subagents. A custom tool that calls
  `WorkflowRunner.runInBackground` directly should check `HookRegistryAccess.activeSkillGuards(toolContext)`.
- **`ScheduleTask` refuses for the same reason** while a skill's guard hooks are active: the routine would fire later
  on the runtime's registry, outside the skill's fork, so it could do unguarded what the guards block now. A
  background `Task` is still allowed (EE-69).
- A skill's `onStart` hook is one of those guards: it stops the skill's fork when it blocks (EE-70, above).

**A guard hook whose command could not run blocks (EE-51).**

- **Behaviour change, skill frontmatter and `hooks.json` alike:** on the four events that can refuse (`preTool`,
  `onStart`, `preCompact`, `permissionRequest`) a shell hook whose command produced **no exit code** now blocks or
  denies instead of passing — no execution environment, an unavailable one, **a timeout**, a shell failure. The reason
  names the cause (`Blocked: guard hook '<skill>' (<event>) could not run its command — <cause>: <detail>. …`). A
  command that did exit is read as before: 0 allows, 2 refuses, anything else allows with a WARN. Advisory events are
  unaffected.
- **`failOpen: true` restores the old behaviour per hook**, for hooks that observe rather than guard: an entry-level
  key in skill frontmatter (beside `matcher` and `action`), a handler-level key in `hooks.json`. Only a boolean `true`
  opens the hook — in frontmatter anything else fails the skill's parse; in `hooks.json` `"true"`, `1` or `null` is
  read as `false` with a WARN naming the file and the handler, which stays registered with its guard closed (failing
  the parse would refuse the whole file — and, since EE-71 above, stop startup — over one mistyped flag). An operator's existing
  `command` handlers on those four events start blocking on timeout unless they declare it.
- **A guard hook that throws instead of reporting blocks too.** A `ShellActionExecutor` that throws — or a
  `LinkageError` from a provider built against another core — is read as a command that could not run
  (`EXECUTION_FAILED`), so the fail-closed rule and `failOpen` apply. The reason names only the exception's type: a
  shell's failure message can quote the command, and goes to the log only.
- **`ShellHookOutcome.notObserved()` is removed.** A custom `ShellActionExecutor` reports
  `ShellHookOutcome.notRun(Unrun cause, String detail)` (`NO_ENVIRONMENT`, `ENVIRONMENT_UNAVAILABLE`,
  `SHELL_UNSUPPORTED`, `TIMEOUT`, `EXECUTION_FAILED`); `getUnrunCause()` and `unrunReason()` read it back.
  `DeclarativeHookOptions` gains `failOpen`.
- **`HookRegistryApplier` no longer registers `command` handlers when the shell executor reports
  `isShellSupported() == false`** (WARN). They used to be registered and do nothing; registered now, they would refuse
  every matching call.
- Not covered: the hook executor's own outer timeout still passes under the default `FAIL_OPEN` policy (EE-64), `http`
  / `mcp` actions without a wired executor still degrade to success (EE-65), and exit 126/127 is still an exit code
  (EE-66).

**A background `Bash` command is visible to the session it was started for (EE-58).**

- **Behaviour change:** `BashOutput` and `KillShell` find a task only for the session it was started for — that
  session's turns and the forks spawned for it — or, for a command started by an execution that acts for no session (a
  scheduled routine), for that execution. Another session of the same runtime gets the same "Shell not found" as for an
  id that never existed, on any node. Before, any session of the runtime could read and stop it.
- **`BackgroundBashManager.start` / `find` / `kill` take a `BackgroundBashOwner`** instead of an `AgentRuntimeId`
  (`BackgroundBashOwner.of(toolContext)`; `none()` for a caller outside any runtime). There is no runtime-only
  overload. `BackgroundBashTask.getOwnerRuntimeId()` is `getOwner()`.
- **`BackgroundBashRecord` gains `ownerSessionId` and `ownerExecutionId`.** A custom `BackgroundBashStore` must store
  and return both along with `ownerRuntimeId`: a lookup matches all three, so a store that drops one hides the task
  from everyone, its owner included. Records written before the upgrade carry neither and are no longer found by a
  session; they expire with the retention period, and commands already running end at their ceiling.

External repositories: aimon-sandbox has followed (its PR #6, backlog EE-59). aimon-browser and aimon-ops are not
migrated as part of this release (backlog EE-1). Design and deviations:
`docs/design/tool/execution-environment-ee49-ee51-ee58-isolation-boundary.md`.

### Changed (breaking): `Environment` is gone; its time zone lives in `UserLocale` (EE-14)

- **`at.aimon.core.agent.Environment` is removed.** Its one remaining field, `timeZone`, is now on
  `at.aimon.core.base.UserLocale` (same `createDefault()`, `builder()`, `getTimeZone()`). There is no deprecated
  alias. The name said "environment" for a property of the user, beside `ExecutionEnvironment`, which is where
  commands run.
- **Accessors and builders are renamed with it**: `getEnvironment()` → `getUserLocale()` and
  `Builder.environment(Environment)` → `Builder.userLocale(UserLocale)` on `HookContext` and every hook event
  context, `RewakeCapableRuntime`, `OrcaToolProviderContext`, `OrcaProviderDependencies`, `OrcaCommandProviderContext`,
  `OrcaAgentRuntime`, `ContextRequest`, `CompactionRequest`, `CompactionGuardRequest`, `SummaryRequest`,
  `SubagentExecutionEnvironment`, `SubagentExecutionContext`, `AgentEnvironmentSnapshot`, `ToolInvocationSpec` and
  `ReloadInvoker`. The `Environment` parameter of `CompactionGuard`'s deprecated overloads and of the `TaskTool`,
  `WorkflowTool`, `SubagentBackedSkillForkExecutor` and `CompactCommand` constructors is a `UserLocale`, and
  `GraalJsWorkflowTool.Builder.environment(…)` (`aimon-workflow-graaljs`) is `userLocale(…)`. A custom
  `HookContext`, `RewakeCapableRuntime` or `CompactionGuard` implementation has to rename its method or parameter.
- **`ToolContextKeys.ENVIRONMENT_KEY` is `ToolContextKeys.USER_LOCALE`, and the key's name is `"userLocale"`**, no
  longer `"environment"`. A tool that looked the value up by string — `context.get("environment", …)` or
  `containsKey("environment")` — compiles if it never named the type, and then finds nothing.
- **Not renamed**, though they share the word: `ExecutionEnvironment`, `EnvironmentDescriptor`,
  `HookContext.getExecutionEnvironment()` / `getEnvironmentDescriptor()`, `ExecutionOptions.getEnvironment()` (a
  command's environment variables), the type names `SubagentExecutionEnvironment` and `AgentEnvironmentSnapshot`, and
  every `aimon.environment.*` property. No configuration key changed.
- **No behaviour and no stored data changed.** The value is built where it was (the JVM's default time zone, once per
  runtime) and handed to the same places. It never reached a session record, a transcript, a task codec or a hook
  payload, and the prompt carried no time zone before and carries none now. Nothing in the framework reads
  `getTimeZone()` yet (EE-60).
- **Ships with the release that carries the `OrcaToolProviderContext` break (EE-1)**, so a downstream module is
  rebuilt once. aimon-sandbox has moved to `UserLocale` (its PR #6).
- Old name → new name, and the names that must not be touched:
  [`docs/migration/rename-maps.md`](docs/migration/rename-maps.md).

### Added: `KillShell` stops a background `Bash` command, and the environment sets its ceiling (EE-13)

- **New tool `KillShell(taskId)`**, registered by `OrcaBashToolProvider` next to `Bash` and `BashOutput`. It stops a
  running background command and everything the command started; a process that ignores the polite termination
  request is killed forcibly after a short grace period, even when the command's own shell has already exited. The task then reports `Status: Killed`
  (`BashTaskStatus.KILLED`, no exit code), and what the command printed before it was stopped stays readable through
  `BashOutput`. An agent or skill whose tool allow-list names `BashOutput` only does not get `KillShell`; add it.
- **`KillShell` acts for the runtime, not the session.** Like `BashOutput`, it finds a task by the runtime that started
  it, so any session of one runtime can stop a command another session of that runtime started (EE-58).
- **The shell SPI has a cancellation contract.** `ExecutionOptions.getCancellation()` carries a `ShellCancellation`
  (tripped through `ShellCancellationSource`); `toBuilder()` carries it over. A shell that declares the new
  `ShellFeature.CANCELLATION` stops the command and what it started when the signal is tripped and throws the new
  `ShellCancelledException` (a `ShellExecutionException` carrying the output so far); a signal that is already
  tripped means the command is not started. A shell that does not declare it ignores the signal, and `KillShell`
  answers with an error that names the ceiling the command runs to. `LocalShell` declares it and kills the process
  tree. On cancellation, timeout and interrupt alike it now kills forcibly every process of that tree still alive
  after the 200 ms grace period; before, it did so only when the command's own shell outlived the grace, so a child
  that ignored SIGTERM survived. **Possibly breaking:** code that `switch`es over `ShellFeature` without a `default`
  branch no longer compiles, and a binary built against the old enum throws on the new constant.
- **`ExecutionEnvironment.backgroundCommandTimeout()`** is the longest a background command may run in that
  environment. `Bash` uses it as the command's timeout in place of its own 24 hours — a smaller or a larger value —
  and tells the model when the environment set one. Empty (the default) keeps 24 hours; zero or negative is ignored
  with a WARN. For the local provider: `LocalExecutionEnvironmentProvider.Builder.backgroundCommandTimeout`,
  `ExecutionEnvironmentSpec.Builder.backgroundCommandTimeout`, starter property
  `aimon.environment.background-command-timeout` (these three reject a non-positive value). A ceiling longer than the
  staging sweep grace raises that grace to match.
- **aimon-sandbox** compiles unchanged unless it `switch`es over `ShellFeature` without a `default`, but its background
  commands cannot be stopped by `KillShell` until its shell declares `CANCELLATION`, and they keep a slot awake for a
  day until its environment returns a ceiling (EE-59). This is inferred from the SPI; that repository was not checked.

### Changed: one execution environment provider and one background task list per stack (EE-7)

- **Breaking: `ExecutionEnvironmentSpec.factory(Function<AgentRuntimeId, ExecutionEnvironmentProvider>)` is removed**,
  with `Builder.factory(...)` and `getFactory()`. A stack now has **one** provider for all its runtimes.
  **Migration:** `ExecutionEnvironmentSpec.provider(Supplier)` for a provider the stack builds once, owns and closes
  when it closes, or `shared(provider)` for one the caller closes. Either way the provider picks the workspace from
  `EnvironmentRequest.agentRuntimeId()` instead of being built for one runtime.
- **`AimonStack.fileSystem(id)` with a caller-supplied provider over `FileSystemSpec.localAt(...)` now returns the
  runtime's `.aimon/` control store**, whatever the provider's class. Before, a `factory` that returned a
  `LocalExecutionEnvironmentProvider` made it return that provider's workspace file system. **Migration:** read the
  workspace from your own provider (`PerRuntimeLocalEnvironmentProvider.workspace(id).fileSystem()`, say), or leave
  `ExecutionEnvironmentSpec` at its default so the stack builds the provider and answers with the workspace.
- **Evicting a tenant runtime no longer closes a provider.** It closes the runtime's `RuntimeBinding` — the handle
  the stack gets from the new `ExecutionEnvironmentProvider.bindRuntime(AgentRuntimeId)` (default: a no-op) when it
  builds the runtime. A provider that holds something per runtime releases it there; it must not stop a background
  command the runtime left running. The stack-owned provider closes at stack shutdown, last in `AGENT_RESOURCES`.
  `shared(...)` providers are bound the same way and still never closed by the stack.
- **The stack's default provider is `PerRuntimeLocalEnvironmentProvider`** (new, `at.aimon.core.environment.impl`):
  one local workspace per runtime id, closed when the last runtime of that id is gone. Workspace paths are unchanged.
  It builds a workspace outside its own lock, so one tenant's slow workspace (a remote file system connecting, say)
  does not hold up other tenants' turns; concurrent first requests for an id share one build, and a failed build is
  retried by the next request.
  With `FileSystemSpec.factory`, the file system the factory makes now belongs to that per-id slot rather than to the
  runtime instance, so an invalidated runtime closing late cannot close the file system its successor uses.
- **A background `Bash` task outlives the runtime that started it.** The stack builds one `BackgroundBashManager` and
  every runtime's `Bash`, `BashOutput` and `KillShell` share it, so the runtime rebuilt after an eviction finds the
  task id its predecessor handed out. Before, `BashOutput` answered `Shell not found` while the command ran on,
  untracked, to its ceiling. A core-only assembly that uses `new OrcaBashToolProvider()` keeps a task list per tool
  registry; pass a manager to `new OrcaBashToolProvider(manager)` to share one (EE-56).
- **Task metadata sits behind `BackgroundBashStore`** (default `InMemoryBackgroundBashStore`); replace it with
  `ToolSpec.Builder.backgroundBashStore(...)` or a `BackgroundBashStore` bean in the starter. A record
  (`BackgroundBashRecord`) holds the task id, owner runtime, node, timestamps and outcome — never the command text or
  its output, which may carry secrets. The process, its cancellation signal, the command and its output stay on the
  node that started the command: a task known only from the store is reported as running on another node and can be
  neither read nor stopped from here (EE-53).
- **Behaviour change: a task is visible only to the runtime that started it.** Another runtime's task id answers
  `Shell not found`. Sessions of one runtime still share its tasks. A task started from a tool context without
  `ToolContextKeys.AGENT_RUNTIME_ID` has no owner and is visible to every caller without one, so an assembly that
  shares one manager between runtimes must set that key (the Orca executor does).
- **Behaviour change: a finished task is forgotten 24 hours after it ended** (`BackgroundBashManager.Builder.retention`).
  It used to stay for as long as its runtime lived.
- **Behaviour change: closing the stack stops the background commands still running.** The new
  `TeardownPhase.BACKGROUND_COMMANDS` sits between `AGENT_RUNTIMES` and `AGENT_RESOURCES`. Before, a command the model
  started survived the stack — exiting the CLI now also ends a server the model left running. A command whose shell
  cannot cancel is interrupted instead, which a local shell also answers by killing it.
- **`BashTool` no longer owns a thread pool.** Background commands run on the `BackgroundBashManager`'s daemon
  threads. `BashTool.close()` and `shutdown()` remain and do nothing. `BackgroundBashManager` is now `AutoCloseable`
  and has `start`, `find` and `kill`; its existing id-only methods are unchanged.

### Changed: skill-declared hook shell actions run in the execution environment, not on the host (EE-9, EE-12)

- **A skill hook's `shell` action runs in the shell of the execution it fires in.** Before, every skill hook command
  ran on one host `LocalShell` that was bound when the skill was parsed. With a sandbox provider the same skill's
  script ran in the sandbox through `Bash` and on the host through its hook, which gave a skill author a host shell.
  Now the command goes to `ExecutionEnvironment.shell()` of the firing execution — for a fork-mode skill, the fork's
  own environment.
- **The working directory of a skill hook command changes, also with the local provider.** It was the JVM's working
  directory; it is now the workspace. A hook command that calls a script by relative path resolves it against the
  workspace. Hook commands are not given `${AIMON_SKILL_DIR}` (EE-50).
- **A skill hook does not run when there is no usable execution environment.** If the hook context carries no
  environment, or the environment is unavailable (its provider failed) or its shell is already closed, the command is
  skipped with a WARN and never falls back to the host. The hook then reports success, so a `preTool`, `onStart`,
  `preCompact` or `permissionRequest` guard written as a shell hook is **fail-open** in that case (EE-51). Tools that
  do not use the environment (MCP, web, `Task`) still run.
- **`ShellActionExecutor` is a breaking SPI change.** `run(action, env)` and `run(action, env, stdin)` are replaced by
  `run(action, hookContext, env, stdin)`, and `requiresExecutionEnvironment()` is new. **Migration:** implementers add
  the context parameter and the new method (`false` keeps today's behaviour for an executor that holds its own shell).
- **`DefaultShellActionExecutor` no longer takes a shell.** `new DefaultShellActionExecutor(shell)` does not compile;
  use `new DefaultShellActionExecutor()` for a skill parser. The old behaviour (one fixed shell, context ignored) is
  `new HostShellActionExecutor(shell)`, which is meant for `hooks.json` only — do not hand it to a skill parser.
- **`AimonStackBuilder` opens no skill hook shell**, and `TeardownPhase.SKILL_HOOK_SHELL` is renamed
  `HOOK_CONFIG_SHELL`. The stack puts nothing in that phase; an assembly that wires `hooks.json` hot reload (the CLI)
  enrolls its host shell there. The last phase of a plain stack is now `HOOK_EXECUTOR`. A skill hook that fires after
  `AGENT_RESOURCES` meets a closed environment shell and is skipped with a WARN. (Scheduled routines fire no hooks:
  `RoutineExecutor` calls its tools directly, not through the tool-hook path.)
- **`hooks.json` commands still run on the host shell** (EE-48). An embedder who wires an environment-bound executor
  into `HookRegistryApplier` gets `command` handlers on `onSessionStart`, `onSessionEnd` and `onConfigReload` skipped
  with a WARN at apply time, and `asyncRewake` dropped from `command` handlers, because neither has an environment to
  run in.
- **Every hook that fires inside an execution carries the execution environment.**
  `HookContext.getExecutionEnvironment()` is new and is set on the `preTool`, `postTool`, `permissionRequest`,
  `permissionDenied`, `onStart`, `onStop`, `subagentStart`, `subagentStop`, `preCompact` and `postCompact` contexts.
  `getEnvironmentDescriptor()` is now derived from it and so is filled on all ten, not only on the tool pair.
  `onSessionStart`, `onSessionEnd` and `onConfigReload` fire outside any execution and stay empty, as does a rewake
  replay. `subagentStart` / `subagentStop` carry the spawning execution's environment (EE-52).
  `HookEventType.firesInsideExecution()` names the split. **Migration:**
  `PreToolContext.Builder.environmentDescriptor(...)` and `PostToolContext.Builder.environmentDescriptor(...)` are
  removed; call `executionEnvironment(...)`.
- **`ContextRequest`, `CompactionRequest` and `SummaryRequest` carry an optional `ExecutionEnvironment`**, and
  `CompactionGuard.maybeCompact(CompactionGuardRequest)` is the entry point that passes it on. A custom
  `CompactionGuard` that does not override it keeps working through the four positional methods, but its compaction
  hooks see no environment.
- **`DefaultContextEngine` now calls only `maybeCompact(CompactionGuardRequest)`.** A subclass of
  `DefaultCompactionGuard` that overrides one of the positional `maybeCompact(...)` / `forceCompact(...)` methods is
  no longer reached through that override, because `DefaultCompactionGuard` implements the request-object method
  itself. **Migration:** move the override to `maybeCompact(CompactionGuardRequest)` (the request carries the
  execution id, the execution environment and `isBudgetForced()`, which is what selected `forceCompact` before).
- **Skill frontmatter still rejects `onSessionStart`, `onSessionEnd` and `onConfigReload`**; the error now says why
  (no execution environment for a shell action to run in). No skill that loads today is newly rejected.

### Fixed: one skill that fails to parse no longer breaks the skill list

- **`DefaultSkillRegistry.getAllSkills()` and `reloadAll()` skip a skill whose file does not parse.** They caught
  `SkillRepositoryException` only, and the parser throws the sibling type `SkillParseException`, so one skill with a
  rejected frontmatter (a hook the parser refuses, for instance) took down the `Skill` tool definition, the command
  list and the banner. The skill is now left out with a WARN. `getSkill(name)` and `reloadSkill(name)` still throw for
  that skill.

### Fixed: MongoDB pipeline updates evaluated stored data as expressions, dropping or refusing turns

- **`MongoSessionInbox.deliver` wraps the payload in `$literal`.** It writes through a pipeline update so `deliveredAt`
  can be stamped with the server's `$$NOW`, and a pipeline `$set` evaluates every value as an aggregation expression.
  Two failures followed. On MongoDB 6, any message with empty metadata was refused with code 40180 ("an empty object
  is not a valid value"). That includes every turn `SessionRouter` forwards to another node, so cross-node forwarding
  did not work at all. On every version, a string beginning with `$` (a user input such as `$HOME`, a metadata or
  execution-attribute value) was read as a field path or variable. The entry was stored with the wrong value, failed
  to decode on `collect`, and its turn was dropped as unreadable. The stored document shape is unchanged, and
  delivery is still stamped and ordered by `$$NOW`. If you worked around this with a custom inbox that wraps the payload
  in `$literal`, you can go back to `MongoSessionInbox`.
- **`MongoSessionRecordStore.provision` binds an `agentRef` beginning with `$` as given.** The value sits inside an
  `$ifNull` expression and was read as a field path, so `provision(id, "$_id")` bound the session to its own id.
- **`MongoSessionLeaseStore.tryAcquire` stores a `holderId` beginning with `$` as given** when it takes over an expired
  or released lease. It was read as a field path, so the stored holder differed from the returned lease and that
  lease's `extend` and `release` matched nothing. `MongoSessionRecordStore.mergeFromSnapshot` wraps the transcript the
  same way; the encoded JSON cannot begin with `$`, so that one changes nothing today.
- **The `aimon-session-mongodb` integration tests run on MongoDB 6.0**, not 7.0. 7.0 accepts the empty subdocument
  that 6.0 rejects, which is how the first failure went unnoticed: on 6.0, the existing multi-node forwarding tests
  fail without this fix.

### Changed: a runtime owns the provider its per-runtime function returned (EE-21, EE-23)

- **`OrcaAgentRuntimeFactory.withExecutionEnvironmentProviderFactory(id -> ...)` hands ownership to the runtime.**
  `OrcaAgentRuntime.close()` now closes the returned provider (if it is `AutoCloseable`), last, and `create(...)`
  closes it when the build fails after the function answered. Before, nothing closed it. **Migration:** return a new
  provider on every call. If you shared or cached one across runtimes, pass it through
  `withExecutionEnvironmentProvider(p)` instead, which the runtime still only borrows. If you closed your per-runtime
  providers yourself, stop, or they are closed twice.
- **`OrcaAgentRuntime.close()` is idempotent.** A second call does nothing.
- **Failed builds no longer leak.** `create(...)` closes the agent-scoped `WorkflowRunner` when tool or command
  registration fails. `OrcaAgentRuntimeManager` closes a runtime whose hook registrar or registry registration
  throws. `aimon-bootstrap`'s `StackAgentRuntimeProvisioner` closes the runtime and every resource created for it
  (control store, execution environment provider, file system) when a tenant or startup build fails part-way.
  Before, a failed tenant build left them open until the process exited.

### Fixed: `./gradlew build` failed assembling the CLI jar

- **`:aimon-cli:jar` is written as zip64.** The CLI jar merges the whole runtime classpath, which passed the classic
  zip limit of 65535 entries (now about 73,700), so the task failed with "Archive contains more than 65535 entries".
  CI's `checkAll` never assembles the jar, so only a local `./gradlew build` or `:aimon-cli:jar` hit it. The jar is
  not published; `java -jar` reads zip64 archives.

### Changed: workflow isolation refuses bad input where it starts, and says why (EE-8, EE-25, EE-27, EE-28, EE-29)

Design and departures: `docs/design/tool/workflow-isolation-hardening.md`.

- **A branch's own `.aimon/` is refused at write time.** A local isolated branch applies the parent's path rules again,
  anchored at `.worktrees/{key}/`. Before, the write succeeded, and the merge later failed on the root's `DENY` after
  other files had already been promoted, leaving a half-merge. The rules follow the parent's: an assembly that set
  `pathRules(List.of())` leaves its branches unguarded too. A branch can no longer `deleteRecursive(".")` itself
  through its own filesystem; delete `.worktrees/{key}` through the parent.
- **`ExecutionEnvironment.isolate` may throw, with the reason.** Empty still means "this kind of environment has no
  isolation". `UnavailableExecutionEnvironment.isolate` now throws its `ExecutionEnvironmentUnavailableException` (no
  provider, provider failure), and a local branch's `isolate` throws `UnsupportedOperationException` (nested
  isolation is not supported). The workflow runner's run-fatal `WorkflowException` quotes the reason and chains it as
  the cause, where it used to say "does not support isolation".
- **New default SPI method `ExecutionEnvironment.isolatedFrom()`**, empty by default; a local branch returns its parent.
- **`WorktreeMerge.promote` checks the branches before it reads or writes any file.** The parent itself, a branch
  sharing the parent's filesystem, the same branch twice, or a branch whose `isolatedFrom()` names another environment
  is an `IllegalArgumentException`. Before, the first two copied each file onto itself and then deleted it. (The
  check calls each environment's `fileSystem()`, which is free for the local provider but may provision elsewhere.)
  Before promoting anything it then checks every destination against the parent's path rules, so a file a shell wrote
  under a `READ_ONLY` directory aborts the merge instead of half-failing it, and reads every promoted file's metadata,
  so a shell-made symlink in a branch aborts it too.
- **New `VirtualFileSystems.pathRules(VirtualFileSystem)`** returns the rules of a filesystem `withPathRules` built,
  and an empty list for any other.
- **A branch's shared staging prefix matches ignoring case**, like the path rules: `.AIMON-STAGED/x` from a branch
  meets the parent's read-only rule instead of landing in the branch. A staging directory a shell made inside the
  branch root, which no file-tool path reaches, is left out of the branch's listings and so never promoted.
- **The branch root's absolute path is matched after normalisation and ignoring case.** `{ws}/./.worktrees/k/x`,
  `{ws}//.worktrees/k/x` and `{ws}/.worktrees/K/x` are the branch's `x`; they used to nest as
  `.worktrees/k/.worktrees/k/x`, past the branch's rules.

### Dependencies: the Maven Central publishing plugin reaches 0.37.0

- **`com.vanniktech.maven.publish` goes from 0.32.0 to 0.37.0** (#143). `SonatypeHost` is gone from the DSL, so
  `aimon.publishable` calls `publishToMavenCentral()`, which is the Central Portal. Releasing stays manual.
- **The release waits for Central to validate the bundle.** Since 0.36 the upload task blocks until the Portal
  reports the deployment `VALIDATED`, so a bundle Central rejects now fails `scripts/release.sh` before it commits or
  tags, instead of surfacing later in the Portal UI.
- **The bundle's checksum trimming moved into the plugin.** 0.37 drops the `.asc` checksums and the SHA256/SHA512 pair
  from the Central bundle by default, so the `doLast` that deleted signature checksums and the
  `org.gradle.internal.publish.checksums.insecure` system property in `gradle.properties` are removed. The published
  POMs, `.module` files, jars and signatures are unchanged: compared file by file against a 0.32.0
  `publishToMavenLocal`.

### Changed: `main` carries a `-SNAPSHOT` version between releases

`VERSION_NAME` on `main` is now `0.3.1-SNAPSHOT`, the next patch release, rather than the last released `0.3.0`. A
build of `main` no longer claims to be a version that is already on Maven Central. `scripts/release.sh` handles the
suffix: from `X.Y.Z-SNAPSHOT`, `patch` releases `X.Y.Z` itself, and `minor` / `major` release the smallest version of
that kind at or above it (`0.4.0-SNAPSHOT` + `minor` → `0.4.0`, `0.3.1-SNAPSHOT` + `minor` → `0.4.0`). After tagging,
the script commits `chore(release): prepare next development version X.Y.(Z+1)-SNAPSHOT` and pushes both commits
with the tag. A bare `X.Y.Z` is still accepted and bumps past it as before.

### Changed (breaking): workflow steps carry definition attributes (EE-42)

Workflow steps are forks, but they build their subagent inline, so the `ForkDefinition` on their `EnvironmentRequest`
always had empty attributes and a provider that picks a slot from them placed every step by its default. Design:
`docs/design/tool/execution-environment-ee42-workflow-attributes.md`.

- **`SubagentResolver.resolve(SubagentDescriptor)`** replaces `resolve(agentType, systemPrompt, model, tools,
  maxIterations)` in `aimon-workflow-graaljs`. `SubagentDescriptor` is a new immutable value with a builder; a custom
  resolver moves its arguments onto it. No deprecated overload (`docs/project/api-stability.md` §5).
- **GraalJS `agent({...})` accepts `attributes`**, read like a definition file's `attributes:` block (nested and dotted
  keys are the same attribute; numbers and booleans become text; anything a definition file rejects, and a non-finite
  number such as `NaN`, fails the script). `SubagentResolver.inline(SubagentRegistry)` copies the attributes of the
  subagent registered under the step's `agentType` and adds the step's own; only attributes are taken, and the step
  keeps its `graaljs:<agentType>` name. **The registered definition's keys are pinned:** a step giving one of them a
  different value fails the script (the message names the `agentType`, the key and both values), so a model-written
  script cannot move an operator-registered subagent to another slot; an identical value is a no-op, and keys the
  definition does not set may be added. An unregistered `agentType` has nothing to pin — whether scripts may set
  `attributes` at all is backlog EE-45. `GraalJsWorkflowTool` uses it over its own registry by default; `SubagentResolver.inline()`
  still looks nothing up.
- **`Workflow` built-in steps** copy the attributes of the subagents registered as `workflow-perspective`,
  `workflow-synthesizer`, `workflow-candidate`, `workflow-judge` and `workflow-skeptic`, when those exist, looked up
  once per role at the start of each run. A registry that throws is logged at WARN and those steps run without
  attributes (default placement) — unlike GraalJS, where a registry failure fails the script. Such a definition is
  also an ordinary, `Task`-callable subagent.
- **`DefinitionAttributes.overlay(base, override)`** merges two attribute maps, the override winning per key, and
  rejects a merged key that is both a value and a group. It stays generic; the pinning of registered keys above is a
  check the GraalJS resolver makes before calling it.
- **A rejected GraalJS run reports a host exception's message**, not only its type (`JsResultMarshaller`). This applies
  to every error a binding throws inside the script — a bad descriptor field, a pinned attribute, a failed registry
  lookup — and the message reaches the model as the tool's error text.

### Added: what an out-of-core execution environment provider needs (EE-18, EE-40, EE-41)

Closes the three items `docs/backlog/execution-environment-open-items.md` lists as prerequisites of the workspace
sandbox provider. Additive only — existing constructors and builders keep working.

- **Path rules outside the core** (EE-41). `VirtualFileSystems.withPathRules(VirtualFileSystem, List<PathRule>)` wraps a
  file system in the same path-rule guard the local provider uses (one implementation of path normalisation and
  case/Unicode folding). The result borrows its delegate. The local provider now goes through it too.
- **Background `Bash` and environment notices** (EE-18). A background command in an `UnavailableExecutionEnvironment`
  is an error up front instead of "Background task started" (`UnavailableExecutionEnvironment.message()`).
  `BashOutput` reports a finished task's notices once, ahead of its output and outside `filter`. A blocking
  `BashOutput` no longer reports a task as finished before its exit code, output and notices are recorded.
  `ShellExecutionException` and `ShellTimeoutException` gain `notices()` and constructors taking them, so a shell can
  report a recreated session on a timed-out or failed command; `Bash` prints them ahead of the error.
- **Definition attributes and the fork's definition** (EE-40). `agent.md` and `agents/*.md` accept an `attributes:`
  block, flattened to dotted keys (`sandbox: {slot: build}` → `sandbox.slot=build`) by
  `at.aimon.core.base.DefinitionAttributes`, and exposed as `AgentDefinition` / `AgentMetadata` /
  `SubagentMetadata.getAttributes()` and `Agent.getAttributes()` (builders: `attributes(Map<String, String>)`, also on
  `DefaultAgent.Builder` and `Subagent.Builder`). A list, empty value, empty nested map, blank key, a key written both
  nested and dotted, or a key that is both a value and a group is a parse error; the same key twice at one level keeps
  YAML's last-wins. Quote values that are not plain text — YAML 1.1 retypes `010` and `on`. The core carries
  attributes and never reads them. `EnvironmentRequest.fork()` carries a `ForkDefinition` (subagent name and
  attributes) for every subagent fork, and `EnvironmentRequest.definitionAttributes()` gives a provider the fork's
  attributes, else the agent's. Attributes are part of `AgentDefinitionVersion` when present, so a scheduled routine
  reports a slot change as a definition change; definitions without attributes keep their digest. Workflow steps
  carry attributes too — see the EE-42 entry above.

### Changed (breaking): tools run in a per-execution `ExecutionEnvironment`, and the control store is split out

Design: `docs/design/tool/execution-environment.md` (implementation plan and departures:
`execution-environment-implementation.md`; open items: `docs/backlog/execution-environment-open-items.md`). No
compatibility layer (`docs/project/api-stability.md` §5).

- **New SPI `at.aimon.core.environment`.** `ExecutionEnvironment` (file system, shell, `EnvironmentDescriptor`,
  `stage`, `isolate`, `contentSearch`, `durable`) and `ExecutionEnvironmentProvider`. Both executors and scheduled
  routines resolve one environment per execution, before prompt assembly, and publish it under the **write-once**
  `ToolContextKeys.EXECUTION_ENVIRONMENT` (with `EXECUTION_ENVIRONMENT_PROVIDER` for forks). A second write of a
  write-once name — including an enricher's — throws. A failing or missing provider yields an
  `UnavailableExecutionEnvironment` whose file and shell calls fail with the cause. There is no host fallback. The
  local implementation is `environment.impl.LocalExecutionEnvironmentProvider`.
- **Tools hold no file system or shell.** `ReadTool()`, `WriteTool()` / `WriteTool(boolean)`, `EditTool()`,
  `GrepTool()`, `BashTool(BackgroundBashManager)`, `ArtifactAwareWriteTool/EditTool(ArtifactArchive)`. `WikiIngest` and
  `Skill` read the environment too. Removed: `OrcaToolProviderContext.getFileSystem()` / `getShell()` (use
  `getControlFileSystem()`), `ToolContextKeys.VIRTUAL_FILE_SYSTEM`, `OrcaAgentRuntimeFactory.withShell(...)`,
  `OrcaAgentRuntime.ownedShell`, and `agent.impl.orca.environment.{VirtualExecutionEnvironment,
  LocalExecutionEnvironment, LocalShells}`. `OrcaAgentRuntimeFactory.create(...)` now requires
  `withExecutionEnvironmentProvider(...)`. `Bash` runs in the workspace root, not the JVM's working directory.
- **Control store.** The runtime's file system is now `getControlFileSystem()`. Skill, agent and command definitions,
  task output, task results, snapshots, the CLI wiki and archived artifacts live there. Default directories are
  relative to the control root (`skills`, `agents`, `commands`, `task-output`, `task-result`, `task-snapshot`,
  `step-cache`, `bundled-skills`), and a local stack keeps the control root at `{workspace}/.aimon/`, so physical paths
  are unchanged. The file tools cannot see `.aimon/` (DENY) and cannot modify `.aimon-staged/` (READ_ONLY). The opt-out
  is `aimon.environment.control-writable=true`. The path rules resolve a path the way the backend does, so
  `../<workspace-name>/.aimon/…` and `{workspace}/../<workspace-name>/.aimon/…` are caught; they match ignoring case
  (`.AIMON/` is caught on a case-insensitive store); and a path that leaves the workspace is refused rather than passed
  through.
- **Relocation for direct-core embedders.** The `VirtualFileSystem` passed to
  `OrcaAgentRuntimeFactory.create(...)` / `OrcaAgentRuntimeManager.getOrCreateRuntime(...)` is now the **control
  root**, and the factory's default directories moved with it: `.aimon/skills` → `skills`, `.aimon/agents` → `agents`,
  `.aimon/commands` → `commands`, `.aimon/task-output` → `task-output` (likewise the task-result and snapshot stores).
  An embedder that keeps passing its workspace VFS no longer finds `{workspace}/.aimon/skills|agents|commands`, and
  task output moves into the workspace. Pass `{workspace}/.aimon` instead to keep the physical paths. Likewise a
  `VfsStepResultCache` built over a whole workspace VFS now writes to `{vfs}/step-cache`; build it over the control
  store. Bootstrap, the starter and the CLI already do this.
- **`OrcaAgentRuntimeManager.Builder.build()` requires a factory with a provider.** It no longer defaults to
  `new OrcaAgentRuntimeFactory()` (which could not create a runtime without an `ExecutionEnvironmentProvider`): a
  missing factory, or one without `withExecutionEnvironmentProvider(...)` /
  `withExecutionEnvironmentProviderFactory(...)`, throws `IllegalStateException` at build time. See
  `docs/getting-started/embedding-agent-in-application.md` §A.
- **`${AIMON_SKILL_DIR}` is always a staged copy.** Every `SkillRepository` implements the new abstract
  `resolveSource(String)`, which replaces `resolveBaseDir` (removed with `Skill.getBaseDir()`). The registry scans each
  skill into a `StagedResource`, and rendering calls `env.stage(...)`, which makes a content-addressed, read-only copy
  under `{workspace}/.aimon-staged/{name}/{contentKey}/`. `.stageignore` excludes files. The staging limit is
  `aimon.environment.staging.max-bytes` (default 50 MB).
- **Workflow isolation is `ExecutionEnvironment.isolate(branchKey)`.** Removed: `WorktreeEnvironmentFactory`,
  `WorktreeToolEnvironmentFactory`, `worktreeFactory` on `WorkflowRunnerOptions` / `DefaultWorkflowRunner.Builder` /
  `GraalJsWorkflowTool.Builder`, `withWorktreeEnvironmentFactory`, and the second argument of
  `GraalJsWorkflowToolProvider`. `WorktreeMerge.promote(ExecutionEnvironment parent, List<ExecutionEnvironment>
  branches, Policy)`. Bash commands in a branch default to the branch root.
- **Stale-write protection.** `ReadTool.FILE_STAMPS_KEY` (read stamps: size + mtime, or `FileMetadata.getEtag()` when
  the backend has one — S3 ETag, GridFS file id) replaces `READ_FILES_KEY`. `Edit`, and `Write` over an existing file,
  refuse with "Read the file before modifying it" or "File changed since it was read; Read it again". A file read in an
  earlier turn must be read again.
- **Prompt and hooks describe the execution's environment.** The environment block renders the
  `EnvironmentDescriptor`. `Environment` loses `workingDirectory`, `platform`, `osVersion` and
  `createWithWorkingDirectory`; the `timeZone` that was left moved to `UserLocale` and the type itself is gone
  (EE-14, above). `ContextAssemblyRequest` carries `executionEnvironment` in place of
  `environment` / `fileSystem`. Pre/PostTool hook contexts expose `getEnvironmentDescriptor()`.
- **Smaller additions.** `ExecutionOptions.background`, `ShellCommandResult.notices()` (shown by `Bash` as
  `[environment] …` lines), `ContentSearch` (`Grep` delegates to `rg` when it is on the `PATH`, and matching files are
  now listed in path order), `FileArtifact.getStorage()` (`WORKSPACE` / `CONTROL`) with `ArtifactPolicy` and the
  starter's `aimon.tools.artifact.*`, bootstrap `ExecutionEnvironmentSpec` / `ToolSpec.artifactPolicy`, and
  `RecentFilesRestoreHook(..., ToolContext readContext)`.
- **External modules** that read `OrcaToolProviderContext.getFileSystem()` must move to the new SPI. aimon-sandbox
  had no such code (`OrcaSandboxToolProvider` was never implemented); aimon-browser is not migrated with this release
  (backlog EE-1).

### Added: the rolling context engine and `SessionHistory`

- **`RollingContextEngine`** (`at.aimon.core.agent.context`) keeps the head (up to the first conversation user message)
  and a recent tail verbatim and summarizes the middle into one span that only widens; each compaction updates the
  previous summary instead of re-summarizing it (`SummaryRequest.rolling` / `previousSummary` /
  `targetSummaryTokens`, `SummaryPromptTemplate.buildRollingSystemPrompt`). It compacts at
  `min(0.6 × effective window, auto-compact threshold)`, tries eliding large tool results first (`[tool result elided:
  seq=N]`), retreats from the tail budget to half of it to the last legal cut, warns instead of compacting when no cut
  helps, and absorbs the head only at the blocking limit. Where a model and system prompt cannot sustain rolling, or
  the log is version 1, a call is served by the default engine. `/compact` fails with the new
  `CompactionContendedException` when another compaction of the session is running. Design:
  `docs/design/agent-execution/context-engine.md` §5.
- **`SessionHistoryTool`** (`at.aimon.core.tools.session`, tool name `SessionHistory`) reads back the current session's
  conversation entries by `seq` or by case-insensitive search, sealed ranges included. Registered only when the rolling
  engine is wired. The executor publishes the running log to tools as `SessionLogSource` (`SessionHistoryTool.LOG_SOURCE_KEY`).
  A message longer than one result is returned in parts: pass `offset` with `seq` to read the next one.
- **What the model has not answered yet is never compacted away.** The rolling engine's cuts — tail budget, its
  half, the last legal cut, the blocking limit's head-absorbing cut, and the region L0 prune elides — all stop at the
  view's unread part: what follows the last assistant message (`ViewProjection.firstUnreadPosition()`). A fresh tool
  result larger than the tail budget used to be elided before the model had read it, and reading it back through
  `SessionHistory` could be elided again. When the unread part alone keeps the view over the threshold the engine warns
  (`FALLBACK`); at the blocking limit it summarizes everything before it and sends the view even if still over, with a
  WARN and a `COMPACT` decision whose reason carries `RollingContextEngine.STILL_OVER_BLOCKING`, and blocks
  (`ContextWindowExceededException`) when nothing is left to absorb. The execution result tells that case apart
  without the model's limits: every rolling compaction record carries `CompactionMetadata.getBlockingLimit()`, and
  `isOverBlockingLimit()` is true on the one sent over it. Manual `/compact` stops at the same place: after an
  interrupted turn it summarizes only what precedes the unanswered user message, and a view that is nothing but
  unanswered input fails with "nothing to compact". Prompt-too-long recovery refuses a strategy answer that drops an
  unread message, in both engines. A `SessionHistory` search result stops adding matches
  at `SEARCH_RESULT_PARTS` (10) × `maxResultChars` characters and says so.
- **Choosing the engine.** Spring `aimon.context.engine` (`default` | `rolling`), AGENT.md frontmatter
  `context-engine` (a camelCase `contextEngine` fails parsing), `ExecutorSpec.contextEngine(...)`,
  `OrcaAgentRuntimeFactory.withContextEngine(...)`; the agent's own value wins. New `ContextEngineKind`,
  `AgentMetadata.getContextEngine()`, `AgentDefinition.getContextEngine()`.
- **The write-format switch is exposed**: Spring `aimon.session.log-write-format` (`v1` default | `v2`),
  `SessionSpec.logWriteFormat(...)`, `OrcaAgentRuntimeFactory.withSessionLogWriteFormat(...)`. A runtime asking for
  `rolling` on a version-1 node fails to build — for a declared agent, at startup. With `v2` the runtime factory builds
  the default engine with `writeFormat(V2)`. The CLI has its own key, `cli.sessionLogWriteFormat` (`v1` default |
  `v2`); with `v2` it also pairs an in-memory segment store with its in-memory records, so a `context-engine: rolling`
  agent runs under the CLI.
- **`CompactionMetadata`** gained `getKind()` (`CompactionKind`: `PRUNE` / `ROLLING` / `FULL` / `FALLBACK`; `FULL`
  unless set), the view's head / span / tail tokens, the summary tokens and the absorbed seq range; `equals` and
  `hashCode` include them. A rolling `FALLBACK` decision (no cut can bring the view down) is recorded in
  `OrcaAgentExecutionResult.getCompactionEvents()`, once per iteration that decided so.
- **The in-place fallback no longer erases a version-2 view.** An engine that cannot serve view mode (a custom
  `CompactionGuard`, a `CompactionEngine` without `summarize`) meeting a version-2 buffer that carries a view state or
  sealed ranges now sends the projected view and does not compact it; `compactNow` fails and recovery drops from the
  view. `ContextEngine.passthrough()` sends such a buffer as its projected view too.
- **Live tests for the context engines.** `AnthropicContextEngineLiveTest` and `OpenAIContextEngineLiveTest` run the
  rolling engine through the real executor against the real API, gated on the existing `ANTHROPIC_KEY` /
  `OPENAI_KEY` like the other live classes: a fact planted in a pruned tool result is recovered after several rolling
  cycles, every summary request is accepted (on Anthropic also under extended thinking), sealing happens, and the
  session survives a version-2 codec round trip. The Anthropic class also forces a `/compact` on the default engine in
  view mode. A keyless twin, `ContextEngineLiveRigTest`, runs the same scenario against a scripted model in every
  build. How to run them and what they cost is under
  [`CONTRIBUTING.md` › Live-API tests](CONTRIBUTING.md#live-api-tests).

### Added: tuning the rolling engine without assembling a runtime by hand

- The guide pointed at `RollingContextEngine.builder()` for changing rolling's ratios, but no assembly path took a
  built engine: the factory, `AimonStackSpec` and the starter accepted only a `ContextEngineKind`. The thresholds can
  now be set at each layer — `OrcaAgentRuntimeFactory.withRollingContextEngineCustomizer(Consumer<RollingContextEngine.Builder>)`,
  `ExecutorSpec.Builder.rollingContextEngineCustomizer(...)`, and the starter's `aimon.context.rolling.*`
  (`auto-compact-ratio`, `head-token-ratio`, `tail-token-ratio`, `summary-token-ratio`, `min-tail-ratio`,
  `prune-min-tokens`). The customizer runs before the factory wires the engine's collaborators, so it tunes the engine
  but cannot replace its compaction engine, estimator or write format. The starter refuses an out-of-range ratio at
  startup even when no agent runs rolling yet. `RollingContextEngine` exposes the tuned values through getters.
  Guide: `docs/features/agent-execution/context-engine-guide.md` §4.

### Added: sealing — ranges the view no longer shows leave the record

- **`SessionLogSegmentStore`** (`at.aimon.core.agent.session.store`) holds sealed ranges of session logs outside the
  records; `SessionLogState` carries a manifest of `SessionLogManifestEntry` lines (range, fresh `SegmentId`, content
  hash, entry count) in the `version: 2` document. A segment exists only while a manifest names it. Implementations:
  `InMemorySessionLogSegmentStore`, `MongoSessionLogSegmentStore` (collection `session_log_segments`, index
  `by_session` in `init.js`), `PostgresSessionLogSegmentStore` (table `session_log_segment`, new operator file
  `V2__session_log_segment.sql` — apply it after `V1__init.sql`; the unshipped future index file is now named
  `V3__indexes.sql`), `RedisSessionLogSegmentStore` (prefix `aimon:session:segment`, keys
  `<prefix>:{s:<sessionId>}:data` / `<prefix>:{s:<sessionId>}:created` — one Redis Cluster slot per session; a prefix
  containing `{` is refused; it takes a standalone `StatefulRedisConnection` or a `StatefulRedisClusterConnection`).
  The Mongo `_id` is the `{sessionId, segmentId}` pair. Design:
  `docs/design/session/session-log.md` §5.
- **`DefaultTranscriptManager` seals** when given a `SessionLogStorage` (`minSealTokens` 32K, `segmentGcGrace` 1h —
  never zero —, `maxReadTokens` 32K): the executor seals right after a compaction and the turn-end save seals before it
  writes, on the turn's thread; runs are split at the rewind point. After a successful save it deletes the segments
  `/clear` cut loose and collects orphans older than the grace period. `TranscriptManager` gained default
  `seal(...)` and `getLogReader()`.
- **`SessionLogReader`** reads the whole log, sealed ranges included, a page at a time (pages end at legal cuts), and
  reports a missing or mismatched segment as a `[history unavailable: seq a..b]` gap instead of failing. The CLI's
  session-end derivation reads through it. A page reaching twice `maxReadTokens` is cut even with a `tool_use` left
  unanswered by a crash. `SessionLogReadCache` lets one operation load each segment once across many reads.
- **`SessionStore.segments(raw)`** returns the fenced delete view (new abstract method; `DefaultSessionStore`
  implements it). `SessionRouterBuilder.sessionLogSegmentStore(...)` makes a session delete remove the session's
  segments after its record. `SessionSpec.segmentStore(...)` wires a store into the stack; without one an in-memory
  record store gets an in-memory segment store and a supplied record store seals nothing.
- **The stack's record writes and segment deletes are fenced by the lease.** The transcript manager's turn-end saves
  and checkpoints, the live sessions' totals / budget / persisted-rewind writes, and the turn-end GC and `/clear`
  deletes go through the router's fenced views — new `SessionRouter.fencedRecordStore(SessionFence)` and
  `fencedSegmentStore(SessionFence)` (defaults: empty), over the new `SessionStore.records(SessionFence)` /
  `segments(raw, SessionFence)` (default methods: `HOLDER_ONLY` only). New enum `SessionFence`: `HOLDER_ONLY` in
  `DeploymentMode.DISTRIBUTED`, so a node that lost a session's lease can neither overwrite the new holder's record nor
  delete segments its manifest names; `UNLESS_HELD_ELSEWHERE` for a single-node stack given a lease store, which
  refuses only sessions another node holds and still lets a live session opened outside the router (the CLI's) save and
  collect; no fence on a single-node stack with the default lease store. **Behaviour change in distributed mode:** a
  live session opened outside the router holds no lease, so all of its saves are refused — open every session through
  the router. A refused turn-end save logs one WARN and skips that save's GC; refused checkpoints and fenced GC deletes
  log at DEBUG.
- **A `/clear` no longer leaves a gap behind a late checkpoint.** `SessionCheckpointMailbox.drain(SessionId)` (new;
  `flush` is the same drain without the answer) reports whether a checkpoint of older state can still land, and the
  transcript manager deletes nothing — neither `/clear`'s segments nor orphans — after a save whose drain gave up. The
  `/clear` deletes stay pending on that turn's transcript buffer and are retried only by a later save of the same
  buffer whose drain completes; once the turn ends they are not retried as such — the segments are either named again
  by the manifest the late checkpoint resurrected (and kept), or left as orphans that turn-end GC or the store-wide
  sweep collects after the grace. New
  `SessionCheckpointMailbox.background(Duration drainTimeout)` (default `DEFAULT_DRAIN_TIMEOUT`, 5s).
- **Store-wide orphan sweep** (opt-in): `SessionLogSegmentSweeper` (`at.aimon.core.agent.session.transcript`) walks the
  whole segment store and deletes segments older than a grace (24h by default) that the session's record, read after
  the listing, does not name — the orphans of sessions nobody reopens, which turn-end GC never reaches. Wired with
  `SessionSpec.segmentSweepInterval(...)` / `segmentSweepGrace(...)` or Spring `aimon.session.segment-sweep-interval` /
  `aimon.session.segment-sweep-grace`; off unless the interval is set, and refused at startup without a segment store.
  Safe on every node at once, and run once per cluster per interval when the stack has a lease store: the sweeper's new
  `Builder.coordination(leaseStore, holderId, lease)` makes `sweepIfClaimed()` take a sweep lease on the reserved id
  `aimon:segment-sweep` (`SWEEP_LEASE_ID`) for one interval, renewed page by page and kept after the pass, and skip the
  pass when another node holds it. The holding node's next pass extends the lease it last won instead of acquiring it
  again, so its own tick never loses a race against that lease's expiry. **SPI addition:**
  `SessionLogSegmentStore.scanSessions(createdBefore, cursor, limit)` returning `SegmentScanPage` — a full pass must not
  miss a session holding an old segment, and may over-report or repeat (Redis walks its `:created` keys with `SCAN`,
  every master in turn on a cluster connection). A custom backend implements it.
- **Meaning changes** (session-log §10): once a range is sealed, `TranscriptBuffer.getMessages()`,
  `AgentExecutionResult.getConversationHistory()` and `SessionSnapshot.getConversationHistory()` no longer return it;
  `liveEntryCount()` (and `/clear`'s "Removed N messages") and `hasConversation()` count sealed ranges. Nothing seals
  until the version-2 write mode is turned on.

### Changed: on a version-2 log, compaction changes the view, not the log

- **`SessionViewState` keeps what the LLM view leaves out.** It is part of `SessionLogState` and persisted with it in
  the `version: 2` document: one `SummarySpan` (a seq range shown as the boundary / summary marker pair, with the
  summary text and boundary metadata stored), dropped seq ranges, and elided tool results. It is changed only by
  `SessionLogState.summarize` / `drop` / `elide` (and `TranscriptBuffer.summarizeView` / `dropFromView` /
  `elideInView`), each of which refuses a cut that splits a `tool_use` from its `tool_result` (`LegalCuts`). A rewind
  and `/clear` clean up whatever pointed at the seqs they cut. Design: `docs/design/session/session-log.md` §4, §6.
- **`DefaultContextEngine` has a view mode**, chosen per transcript by its log format. On a version-2 log the model is
  sent exactly what the in-place mode sent — the `[boundary, summary]` pair after a compaction, the view minus the
  oldest user message after a prompt-too-long recovery — but the log keeps every message: the summary is recorded as
  the view state's span, recovery as `drop(s, s + 1)`, and the view is projected deterministically from the log and
  the view state (`ViewProjection`). A version-1 log is still compacted in place. Design:
  `docs/design/agent-execution/context-engine.md` §4, §8.2.
- **SPI additions.** `CompactionEngine.summaryInstalled(...)` fires the PostCompact hooks for a summary the caller
  installed; `DefaultCompactionGuard.decide(...)` takes the guard's decision over a caller's view and leaves the
  compaction to the caller; `ContextDecision.getViewSizeBefore()` makes the executor's compaction-boundary event report
  view sizes; `DefaultContextEngine.Builder.writeFormat(V2)` refuses, at build time, a custom `CompactionGuard` or a
  `CompactionEngine` that cannot `summarize`.
- **Deprecated** (context-engine §8.2, session-log §3.3): `CompactionGuard`, `CompactionEngine.compact(...)`,
  `TranscriptBuffer.replaceWith(...)` / `replaceMessageAt(...)`, `TimeBasedMicrocompact`. All keep working for the
  version-1 write mode.
- **Every summary request ends on the user side.** `DefaultCompactionEngine` appends a synthetic user instruction
  (`SUMMARIZE_NOTE`) to a summary call's input that would otherwise end on an assistant message — the normal shape
  between turns. Anthropic answers such a request as a prefill of a finished answer, with no content blocks, which
  failed `/compact` in view mode against the real provider; the in-place (version-1) and AUTO summaries had the same
  shape. The note goes to the summary call only, never to the log, the view or the buffer. The Anthropic client's
  `No content blocks` error now names the stop reason and whether the request ended on an assistant message. Design:
  `docs/design/agent-execution/context-engine.md` §13.9.
- **Memory ingest reads the log as it was said.** `TranscriptBuffer.messagesSinceIngestMark()` and the CLI's
  session-end derivation (`getConversationMessages()`) leave out `SYNTHETIC` entries; on a version-2 log a compacted
  execution is no longer skipped. Ingest is sent in chunks of `IngestChunks.DEFAULT_MAX_INGEST_TOKENS` (32K estimated
  tokens) cut at legal cuts — `IngestingExecutionMemorySink` gained a constructor taking the budget.

### Changed: the session transcript is a seq-addressed log (`SessionLogState`)

- **One value crosses the load and save chains whole.** `SessionLogState` (`at.aimon.core.agent.session.transcript`)
  holds the log entries — each `(seq, message, origin)` — plus `nextSeq`, `floorSeq`, the rewind point and the format.
  `SessionTranscript`, `SessionSnapshot`, `SessionRecord`, `StoredSessionRecord` and `TranscriptBuffer` hand it on
  instead of copying messages and rewind point field by field. `SessionRecordView` gained a `default getLogState()`.
  Design: `docs/design/session/session-log.md` §2, §7.2.
- **Seqs are never reused.** A rewind cuts the log with `SessionLogState.truncateFrom(seq)` and `/clear` raises
  `floorSeq` to `nextSeq`; neither moves `nextSeq`. `SessionRewindPoint` now holds a seq — `getMessageCount()` became
  `getSeq()` ([`rename-maps.md`](docs/migration/rename-maps.md)).
- **Entries record their origin.** `TranscriptBuffer.addMessage(Message, LogOrigin)` is new; the plain appenders mean
  `CONVERSATION`. The user-context block, assembled reminders, OnStart advisory feedback, a command's reply and the
  post-compaction restore hooks now append `SYNTHETIC` — hooks through the new `PostCompactContext.addSyntheticMessage`.
  Whether a turn is a resumption is `hasConversation()` (a live `CONVERSATION` user entry), not a user-message count.
- **`JsonSessionSnapshotCodec` reads `version: 2`, and still writes `version: 1`.** Version 2 carries the whole log
  state. The write format is `SessionLogFormat` — `V1` by default, switched per node with the new
  `DefaultTranscriptManager(store, mailbox, SessionLogFormat)` or `JsonSessionSnapshotCodec(SessionLogFormat)` once
  every node reads version 2. The upgrade is sticky: a record read as version 2 is written as version 2 even by a node
  still set to version 1. A binary older than this one cannot read version 2.
- **Meaning changes.** `TranscriptBuffer.getMessages()`, `SessionSnapshot.getConversationHistory()` and
  `AgentExecutionResult.getConversationHistory()` are "the log entries the record carries". Today that is still every
  message; once sealing moves part of the log out of the record it will not be. `ClearCommand`'s "Removed N messages"
  counts live entries.

### Changed: the Spring Boot baseline is 4.1, and D6 was reversed to get there

- **`aimon-spring-boot-starter` now compiles against Spring Boot 4.1.1** (Spring Framework 7.0.9), up from 3.5.16.
  One version ref moves the libraries, `spring-boot-starter-test` on every module's test classpath, and the Boot
  Gradle plugin. `docs/design/integration/spring-boot-starter.md` **D6 was rewritten**, not amended: it had fixed the
  baseline at 3.5 deliberately, for the support window rather than the API, and that reasoning is not wrong now —
  3.5 is supported commercially to 2032-06-30 where 4.1 ends 2028-07-31. **This release gives up roughly four years
  of consumer support window.** D6 records what was bought with it.
- **Java 17 is unchanged.** Boot 4 does not require Java 21, contrary to the common expectation:
  `spring-boot-4.1.1`'s `SpringApplication.class` is class-file major version 61. The `java` entry in the version
  catalog did not move.
- **The autoconfiguration surface did not move at all.** `@AutoConfiguration`, every `@ConditionalOn*`,
  `@ConfigurationProperties`, `EnableConfigurationProperties`, the `…AutoConfiguration.imports` mechanism,
  `SanitizingFunction`, and the `ApplicationContextRunner` / `FilteredClassLoader` / `AutoConfigurations` test
  surface are all where they were, as are the fourteen Spring Framework types the starter names.
- **Boot 3 applications lose the health indicator.** Four things moved, and this is the one a consumer feels.
  `org.springframework.boot.actuate.health.{HealthIndicator,Health,Status}` became
  `org.springframework.boot.health.contributor.*` in the separate `spring-boot-health` artifact, so the health
  branch's `@ConditionalOnClass` now names a Boot 4 type. On a Boot 3.5 class path that condition does not match,
  the branch backs off, the context still starts, and `/actuator/health/aimon` is simply absent. That is the same
  loss this starter previously inflicted on Boot 4 applications, with the direction reversed, and it is what "one
  artifact does not serve two majors" means concretely. The other four moves are internal: the metrics
  autoconfiguration names in `afterName` (`…actuate.autoconfigure.metrics.*` → `…micrometer.metrics.autoconfigure.*`);
  `WebServerInitializedEvent` / `WebServerGracefulShutdownLifecycle` (`…web.context.*` → `…web.server.context.*`,
  now in `spring-boot-web-server`, which the starter names at test scope for one constant); and Spring Framework
  7's new `MemberCategory.ACCESS_*` field constants, which `BindingReflectionHintsRegistrar` now registers in
  place of `DECLARED_FIELDS` — visible only to `AimonRuntimeHintsTest`, which asserts the categories Spring's
  registrar chooses and had to follow it.

### Fixed: a skill run as a slash command rendered `${AIMON_SKILL_DIR}` as an empty string

- **`SkillBackedCommandExecutor` never set a render context on the `SkillExecutionRequest`**, so the request fell back
  to `RenderContext.empty()` and every `AIMON_*` variable in a command-invoked skill body rendered empty with a WARN:
  `bash ${AIMON_SKILL_DIR}/scripts/x.sh` became `bash /scripts/x.sh`. Only the `Skill` tool built a context. Both
  paths now build it through **`SkillRenderContextAccess.builderFor(Skill, ToolContext)`** (`at.aimon.core.tools`),
  which copies the agent runtime id, session id, execution id and principal from the tool context on top of
  **`SkillRenderContexts.builderFor(Skill)`** (`at.aimon.core.skill.render`), which sets the base directory. The split
  keeps `skill.render` free of the tool layer.
- **The command path adds two values the tool path does not have.** The command request's principal, when present,
  wins over the tool context's — the command flow's tool context carries none, so it is the only source of
  `${AIMON_USER}` there. And a command run whose tool context names neither a session nor an execution renders
  `${AIMON_EXECUTION_ID}` as the command's own generated execution id; it is never set beside a session id.
- **A skill with no explicit base directory and no root files derived `${AIMON_SKILL_DIR}` one level too deep.** The
  fallback took the parent of the first script (or reference, or asset), so a scripts-only skill resolved to
  `…/scripts` and `${AIMON_SKILL_DIR}/scripts/x.sh` pointed at `…/scripts/scripts/x.sh`; with a nested key such as
  `lib/y.sh` it was deeper still, and which one won depended on map order. It now strips the resource's key and its
  category directory, giving the skill root. Reached by hand-assembled skills and by any `SkillRepository` that does
  not override `resolveBaseDir`; `Vfs`/`PathSkillRepository` set the base directory explicitly and are unaffected.
  This changes the `Skill` tool's output for such skills too.

### Fixed: the native-image resource hint covered nothing below `agents/`

- **`AimonRuntimeHints` registered `agents/*`, which stopped matching when Spring Framework 7 changed what `*`
  means.** Framework 6 expanded it to `.*` and crossed directory separators; Framework 7 uses GraalVM glob
  semantics, where `*` stops at a `/` and only `**` descends. Measured on both, with
  `RuntimeHintsPredicates.resource().forResource(…)`: `agents/*` against `agents/p/agent.md` is `true` on 6.2.19 and
  **`false` on 7.0.9**. Left alone, a native image built on Boot 4 would have carried no bundled skill body, no agent
  definition and no payload file, and would have failed only at runtime in a native build, as a file that is not
  there. The pattern is now `agents/**`, which matches on both versions and is the spelling that was always meant.
  `AimonRuntimeHintsTest`'s drift guard is what caught this.
- **This supersedes the `AimonRuntimeHints` bullet in [0.2.4]**, which states that bundle resources are registered
  as `agents/*` because `ResourcePatternHint#toRegex()` maps `*` to `.*` and crosses separators. That was true of
  the Spring Framework the starter compiled against when it was written; Framework 7 removed `toRegex()` and changed
  the matcher, and the sentence became false rather than merely dated.

### Removed: the classic fat-jar loader comparison

- **`aimon-sample-app` no longer builds a second fat jar with Boot's pre-3.2 loader**, and
  `FatJarPackagingTest.bothBootLoadersAgree` is gone with it. This is a **loss of coverage, not a cleanup**: Boot 4
  removed the classic loader, so there is nothing to build. `LoaderImplementation` is not in
  `spring-boot-loader-tools` 4.1.1 and `BootJar` has no `loaderImplementation` property. The comparison existed
  because AIMON reads skill trees by casting a resource URL's connection to `JarURLConnection`, and that cast is now
  exercised under one loader scheme only; the packaged-versus-exploded comparison is what still keeps it honest. The
  packaging tier is now one fat jar and two JVMs instead of two and three.

### Changed: Jackson 3 reaches the sample app, and nothing else

- **The starter was already immune**, which is D6's side decision earning its keep: the starter builds its own
  `ObjectMapper` rather than injecting the application's, and its main sources contain **zero** Jackson references.
  Boot 4 defaulting to Jackson 3 (`tools.jackson`) therefore does not reach it. `aimon-core` continues to ship
  Jackson 2, and the two majors coexist in one JVM because their package names differ — `packagingTest` starts the
  Boot 4 fat jar and introspects it over HTTP, which is where that stops being a claim.
- **One test helper moved.** `SampleAppProcess` parsed the running app's JSON replies with Jackson 2 taken
  transitively from `spring-boot-starter-web`; Boot 4's web starter no longer carries it. The helper now uses
  `tools.jackson`, declared explicitly and without a version so the sample takes Jackson's version from Boot's
  dependency management, as an application does.

### Fixed: a version-catalog instruction its own value had already violated

- **The `junit` note said "keep it equal to the JUnit that `spring-boot` resolves to (today 5.12.2)" while the line
  below it read `6.1.3`.** Dependabot #161 moved the value on 2026-09-16 and left the sentence. The consequence was
  invisible and material: the `junit-bom` platform is `api` on four testkits, so **11 of this build's projects
  already resolved JUnit 6.1.3 on Boot 3.5, and 8 of them ran tests on it** — the seven modules that take a
  testkit (`aimon-core`, `aimon-cli`, `aimon-spring-boot-starter`, `aimon-filesystem-gridfs`,
  `aimon-session-{mongodb,postgres,redis}`) plus `aimon-llm-capability-testkit`, the one testkit with test
  sources of its own; the other three testkits resolve it for their main sources and publish it, but run
  nothing. Everything else stayed on 5.13.4 or 5.14.4. Measured by
  pinning `spring-boot` back to 3.5.16 and reading `dependencyInsight` on each, not inferred. The note now says
  "at or above", explains which direction is safe, and records that this is why the Boot 4 move did not have to
  pay for a JUnit 6 jump — it had already been paid, across half the build, with nothing saying so. This also
  retires one of old D6's two stated grounds for rejecting a Boot 4 baseline.
- **The Boot 4 move finished that migration rather than starting it.** `spring-boot-starter-test` 4.1.1 asks for
  JUnit 6.0.3, so the modules the testkit platform does not reach moved off JUnit 5 as well. Every project in
  this build now resolves JUnit 6 — 6.1.3 or 6.0.3, measured across all 23. Nothing is on JUnit 5 any more.
- **The floor's own verification was repeated, and the script for it is now stored.** `aimon-memory-testkit`
  publishes `junit-bom` as a platform, so the catalog's `junit` entry is a constraint on consumers rather than
  just a number this build runs — and nothing in an ordinary build exercises it, because a consumer's JUnit
  wins by conflict resolution. The note beside it said to re-run the contract suite pinned to the floor
  whenever that number changed; it had lapsed twice. Re-run on 6.1.3: **21 tests, 0 failed, 0 skipped**, every
  Jupiter and Platform jar at 6.1.3 (JUnit 6 folded the `1.x` platform line into one version). The pin now
  lives in `scripts/verify-junit-floor.init.gradle.kts` — deliberately not wired into any task, because
  re-deriving the pin was the cost that made it skippable, not running it.


## [0.3.0] - 2026-09-20

### Added: the main agent can declare `allowed-tools`, and a delegation cannot exceed it

- **An agent now declares its own allow-list**, the surface a subagent, a skill and a command each already had and
  the agent itself did not. `OrcaAgentExecutor` hard-coded an empty list at dispatch — the spelling of *unrestricted*
  — so the only argument-aware control on the main path was a hand-written `PermissionRequestHook`, which is code
  rather than a declaration. The allow-list is where `toolinvocation/approval`'s own package documentation already
  pointed for risk that depends on the argument rather than the tool (`Bash(git:*)`), and the main agent could not
  reach it.
- **Declared as `allowed-tools`** in an `agent.md` frontmatter, or through `DefaultAgent.builder().tools(...)` /
  `AgentMetadata.Builder.allowedTools(...)`. The key is kebab while every other key in that file is camelCase, which
  is deliberate: it is the Agent Skills specification's name and the three sibling surfaces already spell it that
  way. `allowedTools` is therefore **rejected by name** rather than ignored — an unknown key is otherwise dropped in
  silence, which would hand back an unrestricted agent while its author believes they restricted it.
- **The value is comma-or-list**, matching `agents/*.md`. A `SKILL.md` allow-list is *space*-delimited, so a list
  copied from one would otherwise parse as a single oddly-named tool and leave the agent matching nothing; a tool
  name containing whitespace is rejected, naming the separator to use. The check is on the name rather than the
  whole entry because a pattern may legitimately contain a space — `Bash(npm install)`. A non-scalar list element is
  refused too, rather than becoming a tool called `{Read=yes}`.
- **`DefaultAgent.Builder` refuses an ambiguous spec.** `metadata(...)` and the convenience setters
  (`name`/`model`/`maxIterations`/`tools`/`allowedTools`) are two ways to say the same thing, and combining them
  discarded one of them in whichever order they were called — `metadata(...)` clears the builder, and the builder is
  only consulted when `metadata` is absent. Tolerable while the droppable fields were a name and an iteration cap;
  not once one of them is an allow-list, because what goes missing is a restriction and it goes missing *fail-open*.
  Both combinations now throw. The same guard covers `content(...)` against its own setters. No in-tree caller mixed
  the two; the `Agent` Javadoc example did, and also named an `AgentMetadata.of(int)` factory that does not exist.
- **It acts at the same two points a subagent's does**, reading one value so the two cannot disagree: names absent
  from the list are withheld from the definitions sent to the LLM, and naming one anyway is refused at dispatch as
  *not allowed* rather than *unknown tool*. Only the definitions are narrowed, never the registry, which may carry
  the `ToolSearch` activation state. A pattern entry still offers its tool — a tool list cannot say which arguments
  are allowed.
- **An empty offer is logged**, as it already is for a subagent and a skill: a misspelled name, a list naming only
  tools above the side-effect ceiling, or one omitting `ToolSearch` where the tools are deferred can leave nothing,
  and no provider rejects an empty `tools` field, so the model answers from prose and the turn completes cleanly.
- **Default unchanged.** An agent that declares nothing has an empty list, which every validator reads as
  unrestricted; no existing deployment behaves differently.

### Added: a spawned run is bound by its caller's allow-list as well as its own

- **Delegation is no longer an escalation.** A subagent's, a workflow step's and a skill fork's `allowed-tools` bound
  the spawned run alone, so an agent narrowed to `Read, Grep` reached `Bash` by launching a subagent that names it —
  the narrowing described what the agent did with its own hands rather than what it could cause. Without this the
  new agent allow-list would have been a tool-offer convenience rather than a boundary.
- **The caller's list travels on the tool context.** `SingleToolInvoker` publishes the list it hands the
  `ToolExecutionManager` under `ToolContextKeys.CALLER_ALLOWED_TOOLS`; `Task`, both workflow tools and the skill fork
  executor put it on the `SubagentExecutionEnvironment` they build. Because every run republishes its own effective
  list, the ceiling follows nesting to any depth without a spawn site knowing how deep it is — the property
  `InvokingSessionAccess.idToPropagate` already gives the invoking session. Read it with `CallerAllowedTools.of`, so
  an absent key and an empty list cannot be told apart: both mean unrestricted.
- **Enforced in one place**, `DefaultSubagentExecutionManager` where a resolved subagent becomes an execution
  context. That is the single point both execution branches pass through, so no spawn site can forget to apply it and
  a registered code behavior is handed the same narrowed definition as the ReAct loop. *Handed*, not bound: a
  behavior is trusted code and reaches the full registry through its execution context, exactly as it could before —
  `SubagentToolScope` has always said its registry shape "exposes the allow-list without enforcing it". The ceiling
  binds what runs through `ToolExecutionManager`, which is every tool call the ReAct loop makes.
- **No overlap refuses the run** rather than running it, for the reason `AllowedTools.intersect` returns an
  `Optional`: an empty list reads as unrestricted everywhere in the permission package, so passing on an empty
  intersection would invert the strictest possible pairing into the loosest. The message names both lists.
- **New**: `AllowedTools.admissionFilter(List<AllowedTool>)`, now the one implementation of name-level narrowing that
  the agent and subagent paths share, and `SubagentToolScope.withAllowedTools`, promoted from a private helper in
  `SubagentBackedSkillForkExecutor`. `SubagentExecutionEnvironment.callerAllowedTools` defaults to an empty list, so
  an environment built as before imposes no ceiling.
- **A skill is bound by its caller too**, on both paths into it. `LlmSkillExecutor` intersected nothing: a skill's
  own `allowed-tools` was the only bound on the tools it ran, so a skill naming `Bash` reached `Bash` inside an agent
  narrowed to `Read, Grep` — by a model call to `Skill` or by a user typing `/my-skill`. It now intersects the
  caller's list in once, which bounds the offer, the dispatch and the empty-offer warning from one value. The
  user-slash path additionally needs the key published by hand (`OrcaAgentExecutor`'s command tool context is
  hand-built, with no tool call above it to enrich it), and that also gives a fork-mode skill spawned from a slash
  command the ceiling it was missing.

### Fixed: `AllowedTools.intersect` read a bare name beside a pattern as unrestricted

- **A name-only entry does not remove that tool's other constraints** (#172 regression, promoted in severity here).
  `DefaultToolPermissionValidator` grants a name outright only when *no* entry for it carries a pattern
  (`noneMatch(hasPattern)`) — `Read, Read(/tmp/**)` means `/tmp` only, which the tool guide states. `intersect` asked
  the opposite question (`anyMatch(!hasPattern)`) and treated that side as imposing no constraint on `Read`, handing
  the other side's entries through unchanged.
- **What that cost.** `intersect([Read, Read(/tmp/**)], [Read])` returned `[Read]`, and
  `intersect([Read, Read(/tmp/**)], [Read(/etc/**)])` returned `[Read(/etc/**)]` — a spawned run reading `/etc` that
  its caller is denied. It was also order-dependent, and the ceiling call site used the looser order. Reachable
  before this release only for a fork-mode skill against its target subagent; this release makes the same function
  the enforcement behind every `Task`, workflow and skill-fork spawn, which is why it is fixed here rather than
  noted.
- Two sentences of `intersect`'s own Javadoc were false and are corrected: the precondition is the absence of every
  pattern for that name, not the presence of one entry without one. The result is now order-independent.

### Fixed: a fork-mode skill's `allowed-tools` reached the fork, and a tool-less skill says so

- **A skill's own allow-list now binds its fork** (#172). `SubagentBackedSkillForkExecutor` handed the target
  subagent's name to the execution manager and nothing else, so a fork ran under that subagent's `allowed-tools`
  alone and the skill's own list stopped at the fork boundary. `allowed-tools: Read` therefore bound a skill on its
  inline path (`LlmSkillExecutor`) and **not at all** on its fork path — the looser of the two being the one the
  skill author did not choose. The two lists now apply together.
- **Together, not either-or.** `AllowedTools.intersect` returns the narrowest list that is a subset of both, and it
  is exact wherever it can be: an empty side restricts nothing so the other governs; a name only one side mentions
  is dropped; a side naming a tool with no pattern yields to the other's pattern, so a skill's `Bash` against a
  subagent's `Bash(git:*)` forks as `Bash(git:*)`. Two *different* patterns are dropped rather than approximated —
  the intersection of two globs is not computable in general, and guessing wide would grant what one side refused.
- **No overlap refuses the fork instead of running it.** This is the reason `intersect` returns an `Optional` rather
  than a list: an empty allow-list means *unrestricted* to every validator in that package, so handing on the
  intersection of two disjoint lists as an empty list would invert the strictest pairing into the loosest. The fork
  fails with a message naming both lists.
- **New `SubagentExecutionManager.executeInline(env, taskId, subagent, goal, description)`** carries the adjusted
  definition with the task id and description the name-based method puts into hooks and task records. Deliberately
  not an overload of `execute`: a name and a definition are not interchangeable, and overloading them made a call
  with a matcher in that position ambiguous to the compiler as well.
- **A skill offered no tools is logged**, the counterpart of the subagent warning above: its allow-list and the
  side-effect ceiling can compose to nothing, and the model then answers from prose while the skill reports a clean
  result. The outcome is unchanged; it is no longer silent.

### Changed: a subagent is no longer offered tools its own allow-list forbids

- **A fork's tool definitions are now filtered by its `allowed-tools`, not just by the side-effect ceiling** (#172).
  `DefaultSubagentExecutor` built the definition list it sends to the LLM from the whole registry, so a subagent
  declaring `allowed-tools: Read, Grep` was still shown `Bash` — and could pick it, spend an iteration, and read
  a permission refusal. Enforcement was never missing; the allow-list reached `ToolExecutionManager` all along.
  What was missing was withholding the offer.
- **This is the second axis of a rule the same statement already applied.** The line above it filters by the
  ceiling read from the `ToolExecutionManager`, for the stated reason that "a fork shown a tool above the ceiling
  would spend an iteration picking it and reading the refusal" and that reading the ceiling from the manager keeps
  "the filter and the refusal" from disagreeing. The new filter reads `Subagent.getAllowedTools()` — the same value
  passed to the manager for the refusal — so it satisfies that second clause too.
- **A pattern entry still offers its tool, deliberately.** `Bash(git:*)` keeps `Bash` on offer, because a list of
  tools cannot express *which arguments* are allowed; narrowing on the pattern would hide calls that are in fact
  permitted. What is withheld is a tool whose **name** appears nowhere in the allow-list — already a denial before
  any pattern is consulted, which is also why the filter can never withhold something that would have been allowed.
- **Only the definitions are narrowed; the registry is left alone.** Not because dispatch resolves against it — it
  does not, `SingleToolInvoker` hands the execution manager the context's full registry and reads the session registry
  only for interrupt behaviour, so a forbidden name still reports a permission denial rather than `"Unknown tool: …"`
  either way. The reason is that the session registry may be the `ToolSearchRegistry` carrying the execution's
  activation state, which a narrowed copy would discard along with the only route to a deferred tool.
- **A fork offered nothing is now logged.** Either filter alone always left something; together they can leave
  nothing — an allow-list of misspelled names, one naming only tools above the side-effect ceiling, or one omitting
  `ToolSearch` where every tool is deferred. No provider rejects an empty `tools` field (all three omit it), so the
  model answers from prose and the fork reports `COMPLETED`: a fabricated answer a parent reads as clean. The outcome
  is unchanged — changing it is a behaviour change of its own — but it is no longer silent. `ToolSearch` being subject
  to the allow-list is the documented control (`docs/design/tool/tool-search.md` §7), and the subagent guide now says
  what omitting it costs.
- **Nothing changes for a subagent that declares no restrictions**, which is the default for both markdown and
  `Subagent.builder()`: `hasToolRestrictions()` is false and every tool stays on offer. New shared helper
  `at.aimon.core.subagent.SubagentToolScope` now holds the name-matching both execution paths use —
  `DefaultSubagentBehaviorSupport` had a private copy of it and delegates instead.

### Dependencies: the Anthropic SDK reaches 2.62.0, and the thinking-token counter moves onto its typed field

- **`com.anthropic:anthropic-java` goes from 2.13.0 to 2.62.0** (#166). The bump needs exactly one source change,
  in `AnthropicUsages`. Without it the reasoning-token counter reports `0` on every Anthropic response — silently,
  because that class is built never to throw — and four `AnthropicUsageTest` cases are what caught it.
- **The counter went quiet because the SDK started modelling the field.** 2.13.0 modelled neither
  `usage.output_tokens_details` nor the `thinking_tokens` inside it, so both arrived among `_additionalProperties()`
  and were read from there. 2.62.0 adds `OutputTokensDetails`, reachable from `Usage` and `MessageDeltaUsage` alike,
  and a modelled field never lands among the additional properties — so the untyped lookup found nothing. The class
  javadoc had said that when the SDK grew the accessor, one class would change; this is that change, and it is that
  one class.
- **It reads the SDK's raw accessors, not its typed ones.** `outputTokensDetails()` and `thinkingTokens()` raise
  `AnthropicInvalidDataException` on a shape they did not expect, and this counter must not fail a turn that
  otherwise succeeded. `_outputTokensDetails()` and `_thinkingTokens()` carry the same values as `JsonField`, whose
  `asKnown()` and `asNumber()` answer an empty `Optional` on exactly the shapes the typed pair would have thrown on.
  The contract is unchanged: a missing key, a wrong shape, a non-numeric value and an overflow all still yield `0`,
  and the value is still neither priced nor added to `totalTokens`.
- **Two new deprecation warnings are left standing.** `MessageCreateParams.Builder.temperature` and `.topP` are
  deprecated in 2.62.0 because models released after Claude Opus 4.6 reject both parameters outright. Every overload
  is deprecated, so there is nothing to migrate to — the warning is the vendor's notice about the API, not a pending
  edit here — and the suppression `ModelCapabilities.supportsSamplingParameters()` already drives is what keeps those
  models from being sent either value.

### Fixed: the bug-report template offered two modules that do not exist

- **`aimon-memory (file / mongodb / postgres)`** was still a choice in
  `.github/ISSUE_TEMPLATE/bug_report.yml` after `aimon-memory-file` merged into `aimon-core` and the
  other two were removed, so a reporter could file against modules this build has not had for some time.
  The row is now `aimon-memory-testkit`, the one `aimon-memory-*` module that remains; a bug in the
  memory SPI or the file backend belongs to `aimon-core`, which the list already offers. Unrelated to the
  module splits in this release — it dated from the earlier memory removal and was noticed while
  auditing that list for them.

### aimon-browser-playwright moves to its own repository too

- **The module left this build** for [aimon-browser](https://github.com/kangwoo/aimon-browser), group
  `at.aimon.core` → `at.aimon.browser`. Same shape as the sandbox split in this release and same terms: no
  source changed, package `at.aimon.browser.playwright.*` unchanged, `at.aimon.core:aimon-browser-playwright:0.2.4`
  stays on Central. `docs/migration/rename-maps.md` carries the coordinate.
- **Unlike the sandbox modules, this one was costing something**, and that cost is what moved. `playwrightTest`
  was a step in CI's `build` job and a task in the release gate, and it brought a Playwright version-resolution
  guard, an `actions/cache` entry of about 249 MiB, a 94-second cold Chromium install, and a release gate that
  demanded a browser cache on the machine cutting the release. All of it went with the module; `scripts/release.sh`
  now asks for a Docker daemon and nothing else, and the `.claude/skills/release` prerequisite about a browser
  cache is gone.
- **The build has two tagged tiers again, not three.** `ReleaseGateMatchesCiGateTest`'s `TAG_TO_GATE_TASK` drops
  `playwright` → `playwrightTest`; that map fails when a tag has no entry *and* when an entry names a task missing
  from either gate, so it would have gone red either way. The `Archive unit-tier coverage data` step loses its
  second glob and the guard that went with it — a guard over a glob that can never match reads as protection and
  is not.
- **The coverage floor travelled with the module.** 87 was re-frozen after the tier was wired precisely so the
  module could not reach it on the unit tier alone, which is what stopped anyone dropping the tier back out of CI
  quietly. That reasoning belongs where the tier now runs, and `gradle/coverage-baselines.properties` keeps one
  sentence of it rather than the whole note.
- **`SsrfGuard` and `ContentExtractor` are now a cross-repository contract.** Both live in
  `at.aimon.core.tools.web.*` and are shared between this repository's `WebFetchTool` and the browser tool. They
  are public API by the package rule in `docs/project/api-stability.md` §2, so the dependency is legitimate — but
  `SsrfGuard` is a security control, and a hole fixed here now reaches the browser tool only after a release of
  this repository. That is the price of this split, recorded rather than discovered later; the new repository's
  README, its module build file and its version catalog all say so at the dependency.
- **`CustomToolPermissionRule` has no implementation in this repository any more.** Its javadoc named
  `BrowserToolPermissionRule` as "the in-tree example"; it now points at the other repository and says that an
  interface whose only implementation is out of tree is the interface working, not a gap.

### The sandbox modules move to their own repository

- **`aimon-sandbox`, `aimon-sandbox-docker` and `aimon-sandbox-kubernetes` left this build** for
  [aimon-sandbox](https://github.com/kangwoo/aimon-sandbox), and the Maven group moved with them:
  `at.aimon.core:aimon-sandbox*` through 0.2.4, `at.aimon.sandbox:*` from now. This is neither a rename nor a
  removal. No source changed — the package is still `at.aimon.sandbox.*`, `SandboxBackend` keeps every
  signature, and the four tools keep their names, input schemas and `ToolContext` keys — and the 0.2.4
  artifacts stay on Central, so a build that never updates keeps resolving them. Nothing is stored anywhere, so
  nothing migrates: one line per dependency. The mapping is in
  [`docs/migration/rename-maps.md`](docs/migration/rename-maps.md).
- **Why these three and not others.** They were the only leaf in the build: no module depended on them
  (`aimon-cli` and the starter do not wire them, and no build file outside their own named them), and the only
  mention left anywhere in this repository was a package string in an ArchUnit rule. What they take from
  aimon-core is sixteen public types across `agent.orca`, `agent.tool`, `agent.artifact` and `filesystem`, with
  no `*.impl` import — so the seam the split needed was already drawn. The two backends import no aimon-core
  type at all.
- **The BOM stops managing them**, which follows from deriving its constraints from this build's publishing
  subprojects rather than from a decision about sandboxes. A consumer that took the version from the BOM now
  writes it out. The new repository publishes no BOM of its own.
- **`at.aimon.sandbox..` stays in `ArchitectureRulesTest`'s forbidden-package list**, beside
  `at.aimon.memory..`: an implementation package that left is one core may depend on even less than before, and
  a coordinate from Central would satisfy such an import as readily as a project dependency did.
- **Backlog `LA-2` dissolved rather than closed** — whether `scripts/release.sh` should also refuse
  `AIMON_DOCKER_IT` and `AIMON_KUBERNETES_IT`. Both classes those variables gated went with the modules, so
  there is no longer anything to decide here; nothing was decided, which is why it is not a close. The comments
  in `scripts/release.sh`, `ReleaseGateMatchesCiGateTest` and `aimon.java-conventions` that pointed at it were
  rewritten in the same change.
- **Docs that named the modules now name the coordinate and the repository** — the module tables in `README.md`,
  `CONTRIBUTING.md` (+ ko), `CLAUDE.md`, `MAINTAINERS.md`, `docs/README.md` (+ en), `docs/overview/features.md`
  (+ en), `docs/overview/context.md` (+ en) and the integration guide (+ en), plus `SECURITY.md`, whose sandbox
  escape category now routes those reports to the repository that owns the backends. The design document moved
  with the code; `docs/design/README.md` and `docs/design/filesystem/backend-contract.md` point at its new home.

### Docs: the sandbox modules never implemented `VirtualShell`

- **Six places said they did** — `docs/overview/architecture.md` §4.6 and its extension-point table, and three
  rows and a bullet in `docs/getting-started/aimon-core-integration-via-cli-reference.md`, in both languages.
  The word `VirtualShell` appears nowhere in those modules and never did; the only implementation in the build
  is `LocalShell`, and what the sandbox isolates is four tools the model calls by name, not the agent's shell.
  A reader following that advice would have gone looking for a class that does not exist. Corrected in place
  rather than superseded: the sentences described the tree wrongly from the day they were written.

### Docs: what the release gate runs, and javadoc that no longer matched the code

- **Five places described the gate as one task.** `scripts/release.sh` §4, `docs/overview/architecture.md` (ko + en),
  `CONTRIBUTING.md` (+ ko), `CLAUDE.md` and the root `build.gradle.kts` now name what runs: `checkAll` is
  `checkFormat` + `checkStyle` + every module's `test` + the BOM's `verifyBom`, and the gate is that plus
  `integrationTest`, `packagingTest`, `playwrightTest` and `jacocoTestCoverageVerification` in one invocation — the
  same verification tasks CI runs across three jobs, which additionally runs the report-only `jacocoTestReport`. The
  root build's comment on `test` exclusions names all three tags rather than `docker` alone.
- **Javadoc corrected where it contradicted the code.** `ModelCapabilities.supportsToolsWithReasoning()` said a
  provider clamps to `NONE` when tools are present and that `gpt-5` answers `false`; the client omits the effort and
  reports the omission, and every reasoning row the built-in table ships answers `true`. `ReasoningEffort.NONE` said a
  provider may send it explicitly. `InMemoryModelCapabilityRegistry`'s class javadoc said a `false` there makes the
  client send a value the API refuses. `AnthropicThinkingMode.OFF` said the request body carries the sampling
  parameters, which the model's capability row decides on its own. `AnthropicThinkingMode`, `ThinkingDialect` and
  backlog `L-10` placed the `AUTO` × `EITHER` preference in `AnthropicLlmClient`; it is in
  `AnthropicThinkingResolver`.

### Docs: the LLM design records become ten documents, one per concept

- **`docs/design/llm/` is rewritten by concept.** Twenty records, each written for one issue, become ten documents that
  each own one concept: `streaming`, `cancellation`, `multimodal-content`, `model-capabilities`, `request-parameters`,
  `reasoning-traces`, `openai-responses-path`, `anthropic-thinking`, `configuration-surface` and
  `model-name-resolution`. The three release-gate records become `docs/design/testing/release-gate-provider-keys.md`.
  They are written in Korean like the rest of `docs/design/`; the process history is gone, the decisions, their reasons
  and the rejected alternatives stay. The sixteen removed records remain in git history, and `docs/design/README.md` §4
  lists each with the commit of its last revision. Section numbers are not preserved.
- **Links.** The backlog registers, the feature and getting-started guides (ko + en), `docs/migration/rename-maps.md`
  and this file's links point at the new documents. Where a backlog sentence cites an old record's section, it keeps the
  old number and adds the new location. The five §3.4 records change link targets only, and code-span paths in earlier
  entries of this file are left as written.
- **Javadoc.** Comments and test failure messages that cited an old record's section cite the new document's. No code
  changed.
- **`docs/project/documentation-guide.md` §7** says when a wrong record sentence is corrected in place and when it is
  superseded — a rule that until now lived only in one of the removed records.

### Release gate: an edit to the `/release` skill re-runs the tests that read it, and the documents name the gate's tasks

- **`.claude/skills/release/SKILL.md` is an input of `aimon-core`'s `test` task** (#131). `ReleaseGateMatchesCiGateTest`
  reads it in two tests — that the skill names the tasks `scripts/release.sh` gates a release on, and that no line of
  it calls a gated tier opt-in — but the file was not declared, so a local build whose only change was to the skill
  reported `:aimon-core:test` `UP-TO-DATE` and ran neither test; CI, which builds from a fresh checkout, ran both.
  Measured with an earlier revision of the skill that both tests fail on: `UP-TO-DATE` before the declaration; after
  it, the task executed and failed exactly those two. **The price:** a build after an edit to the skill alone also runs
  `aimon-core`'s suite (measured: `:aimon-core:test --rerun` ran 8201 tests in 36s).
- **Documentation.** `docs/project/publishing-guide.md`'s quality-gate row said the gate is `checkAll`, the same task
  CI runs. It now names the five tasks the script runs in one invocation, says CI runs the same tasks as steps of three
  jobs, and says `integrationTest` is why pre-flight checks for a Docker daemon. `CLAUDE.md` and
  `.claude/rules/testing.md` name all three tags `test` excludes, as `CONTRIBUTING.md` does. The design is
  `docs/design/llm/release-gate-docs-and-skill-input.md`.
- **Wording.** The key census's failure message says what it compares — the provider modules' key gates against the
  keys the refusal cases run the script with — where it said the script refuses that list. The test's *What this
  cannot see* limits its `UP-TO-DATE` sentence to modules whose test sources are not inputs. #90's bullet under *Build,
  CI and the release gate* limits its "only" to the two provider modules it is about: `aimon-browser-playwright` had
  excluded `playwright` since before that bullet was written.

### Docs: two feature guides stop giving a subagent a model alias, and the override's javadoc stops calling it one

- **The subagent development guide and the built-in agent skill guide (ko + en) no longer give their example
  subagents the model `sonnet`** (#132). The four examples name no model. A comment in its place says the subagent
  runs on its parent's model, usually the main agent's; that an id is worth writing only to run on another model the
  configured provider serves; and that it goes to the provider as written. The subagent guide's `resolvedModel()` row
  says the name is sent as written and may be empty, as `SubagentBehaviorSupport` does. Backlog `L-27` now lists both
  guides' sites.
- **Javadoc.** The per-invocation model override in `SubagentExecutionEnvironment`, `SubagentExecutionContext` and
  `DefaultSubagentExecutor` is a model name sent as written, not an alias. No signature changed.
- **`aimon-llm-anthropic` README.** `temperature` has no default. A call's `LlmModel` value is sent first, and with
  neither that nor a configured value, none is sent. The table said `0.0`.
- **The bundled skill-creator's `benchmark.json` sample** writes `"executor_model": "<model-name>"`, the placeholder
  `aggregate_benchmark.py` writes, instead of `claude-sonnet-4-20250514`.
- **Backlog.** `L-19` records that #116 changed the default model its registered sentence names.

### CLI: a cut subagent's `Completion reason:` line is no longer coloured as part of a success

- **The line is yellow when the subagent's status is `SUCCESS`** (#133). With colour output on, `OutputFormatter`
  printed the line the Task tool adds after a subagent's result in the colour of the status word. For a fork whose final
  answer was cut at `max_tokens`, which reads `✓ SUCCESS`, the one line that says the answer is incomplete was green
  like the answer above it. The header, the answer's lines, a failed subagent's result — its reason line stays red —
  and every line with colour output off are unchanged. `SubagentResultDisplayHook` now hands that line to
  `OutputFormatter` apart from the summary. `aimon-cli` is an application, and no public API changed.
- **The CLI's parse is tested against what `TaskTool` prints.** `SubagentResultDisplayHookTest` runs `TaskTool` itself
  over a mocked subagent execution manager — a cut, a completed and a stalled fork — and feeds the hook its output. A
  change to `TaskTool`'s text that the hook no longer parses now fails in `aimon-cli`; before, the hook's tests saw only
  strings they built themselves. A background fork's `AgentOutput` and completion notification are unchanged (backlog
  `L-25`).
- **A fork's allow-list check is counted too** (#133). `DefaultSubagentExecutorTruncationTest` gives its subagent a
  `tools:` entry with a pattern and a tool that counts the check's subject reads: none after the cut iteration, at least
  one after the uncut one.
- **Records, comments and a formatter fence** (#133). `docs/design/llm/thinking-reporting-and-dialect-records.md`
  §16.8 still said a fork has no guard. It named a skill's loop among the callers for which the client's `max_tokens`
  WARN is the only signal, and, with §16.10, it spoke of `L-22` and `L-23` as open. §16.11 corrects each, and each is
  struck through where it stands, with a pointer to §16.11.
  `docs/design/agent-execution/skill-loop-truncation-and-fork-stall.md` §12 corrects DV-4. Two comments that called a
  fork's stalled-iteration guard "the turn's" now say it is the fork's own instance of the shared guard. The
  `// spotless:off` fence in `OrcaAgentExecutor` covers `MAX_CONSECUTIVE_STALLED_ITERATIONS`' declaration and no longer
  its javadoc, which `./gradlew format` and `checkFormat` now reach. No behaviour changed with any of these.

### Dependencies: the sample app packs Logback 1.6.3, the CLI stops printing Logback's status, and Dependabot stops dropping updates

- **`aimon-sample-app` packs `logback-classic` and `logback-core` 1.6.3 instead of 1.5.34** (#129). Spring Boot 3.5.16
  manages 1.5.34, inside CVE-2026-13006 (logback-core up to 1.5.36) and CVE-2026-19880 (logback-classic up to 1.6.2),
  and no Boot line manages a Logback outside both. The sample's build script now sets Boot's `logback.version` from the
  catalog's `logback`, the version `aimon-cli` ships, so the two jars move together. Both fat jars start on it: the
  packaging tier passes (6 tests), and each jar also started, by hand, on a `logback-spring.xml` that uses
  `<springProfile>` and `<springProperty>`. The sample is not published, and no version a published module declares
  changes.

- **The CLI no longer prints Logback's configuration status when it starts** (#134). The bundled `logback.xml` defined a
  `CONSOLE` appender that nothing referenced. Logback reports that as a WARN, and a WARN while it configures itself
  makes it print every status line to stdout — 30 lines, before the REPL's first output or a configuration error. The
  appender is gone. Log output still goes only to `~/.aimon/logs/aimon.log`, and nothing else a user sees at start-up
  changes. A replacement `logback.xml` copied from the old one keeps printing the status until the unreferenced
  appender is removed from it. **This supersedes #127's entry below**, which says the file "loads with the same one
  warning as before (its unreferenced `CONSOLE` appender)".

- **Dependabot no longer drops Gradle updates past five open PRs** (#129). `open-pull-requests-limit` goes from 5 to 50.
  At 5, each of the three Gradle runs so far submitted 24 to 29 pull requests and five were opened; the rest were
  dropped with no log line saying so, Logback 1.6.3 among them every time. Expect the first run after this to open
  about twenty PRs, one per production minor or major the catalog is behind on. Grouping and auto-merge are unchanged,
  so those PRs wait for a person.

- **Nothing in the build reports a version inside an advisory range, and the catalog now says so** (#129). The note at
  the top of `gradle/libs.versions.toml` says where to look: NVD by the library's name, and the project's release notes.
  GitHub's advisory database and OSV find an advisory by package only once it is reviewed, and they hold CVE-2026-13006
  and CVE-2026-19880 as unreviewed advisories naming no package, or not at all. #127's entry below said neither CVE had
  a GitHub advisory; that sentence is corrected in place.

- **Records** (#129, #134). Backlog D-2 says what sets each of its two jars apart from #99's accepted annotation jars.
  Two design records carry a correction mark where a placeholder rendered as nothing — §4.10 of
  `docs/design/testing/shipped-logback-and-test-classpath-followups.md`, which also gains a §14 on where #127's findings
  went, and §2.5 of `docs/design/llm/openai-model-capabilities.md`, which gains a §14 for its mark. `buildSrc` drops two
  `@Suppress("UnstableApiUsage")` that suppressed nothing (Kotlin compile warnings unchanged). Six line citations into
  the conventions plugin and the catalog now name what they point at. The design is
  `docs/design/testing/packed-logback-and-advisory-reporting-followups.md`.

### Docs CI: both heading self-tests now fail on the two fence changes #135 reported

- **The two one-line changes to `docs_tree.FENCE` that #135 reported now fail both self-tests** (#135). One also
  opens a fence on a `-`, `*` or `+` marker's line; the other ignores fence markers indented four spaces. Before,
  each left every check green with unchanged output. The backlog check's `--self-test` gains three cases: an item
  heading after the closer of a fence opened on a `- ` marker's line, one between backtick fence markers indented
  four spaces, and one two spaces under `- `. `check-doc-links.py --self-test` gains the first two. Each case holds
  one shape. Changes measured to move only another shape still pass: opening a fence on an ordered, `*` or `+`
  marker's line, or ignoring four-space `~~~` markers (backlog `T-9`).
- **`docs_tree.anchors_of`'s docstring no longer says a heading after a list marker's fence is anchored.** At that
  fence's closer `unfence` falls out of step with the page, so the link check gives a heading right after it no
  anchor. The docstring now says a heading after an exposed `<!--` is anchored only where `unfence` is back in step
  with the page. It names that list-marker pairing, and four-space backtick markers, among the readings both checks
  share.
- **Decision 6 gives kind 4's start as the GFM spec and cmark-gfm 0.29.0.gfm.13 read it**: `<!` and an uppercase
  letter. A heading after a lowercase `<!doctype` shows in that cmark-gfm, run locally, and is read by the check, so
  it is no longer counted among the blocks that hide one. `anchors_of` now names that cmark-gfm version, run
  locally, as "the page".
- **Wording.** The link check's module docstring and the `docs-links` job's comment now say that a change altering
  a case's answer stays red until that case's expected answer changes; both said until a docstring changes. The
  job's comment no longer calls every case a difference from both the page and the backlog check, and the link
  self-test's comment lists the shapes it has cases for. That self-test now reports 9 shapes, and its closing line
  speaks of the shapes it lists rather than every shape the docstring names. `CONTRIBUTING.md` and `.ko.md`
  describe that self-test and where CI runs it.
- **Registered:** backlog `T-9`, ten changes to fence and comment readings in SHARP EDGES, measured to leave every
  self-test green.

### Docs CI: the two doc checks write down where they read headings differently, and the link check pins its side

- **Where the link check and the backlog check read a heading differently is written down** (#121), in
  `docs_tree.anchors_of`'s docstring, with the reason each is left. A heading inside an HTML comment block gets an
  anchor, so a link into one passes and lands at the top of the page. A heading behind one to three spaces, `>` or
  a list marker gets none, so a correct link to one fails, and the backlog check reports it as `unread-heading`. A
  heading after a `<!--` that `unfence` exposes between two shorter markers inside a longer fence is anchored, as
  the page shows it, and the backlog check hides it. That last edge is why the backlog check's comment reading is
  not taken into `anchors_of`: the link check would start failing correct links to headings the page shows.
- **`check-doc-links.py --self-test`**, run by the `docs-links` job after the check, pins the link check's side of
  each difference that docstring names, and of a `<details>` block. The backlog check's `--self-test` gains the
  cases for its side: the mis-paired fence, a `<details>` block with no blank line, and three fence and comment
  shapes SHARP EDGES now describes: a fence and a comment in a list item's continuation, and a comment after `>`.
- **Decision 6 names the raw HTML blocks the backlog check does not follow**: every kind in CommonMark 0.31.2 §4.6
  but the comment. A heading inside `<details>` with no blank line after the opening tags is counted though the
  page shows no heading. `docs/backlog/README.md` tells authors, and its rule seven now names every displaced
  heading that fails: an ID heading, a numbered `## N.` and a state record.
- **Wording.** SHARP EDGES says which fences and comments are recognised in a list item's continuation.
  `CONTRIBUTING.md` and `.ko.md` say "the anchor failure" where "the second" counted failures, not checks. The
  translation glossary counts four backlog words and defines `접힘` as the backlog README does. `features.md` and
  `.en.md` link the feature-guide index's `README` instead of its directory, which mkdocs left unresolved.
- **Registered:** backlog `T-5` (a link to a directory passes the link check, and mkdocs leaves it unresolved) and
  `T-6` (YAML front matter is read as text, so a `#` line in it becomes an anchor).

### Docs: a design record committed as its approved text keeps its test strategy and line citations

- **`docs/design/README.md` §3.4 exempts such a record from part of §3** (#122). The exemption covers a record
  whose `Status` names, by number, the section where the build's departures begin, and says the body before that
  section is the text design review approved, unchanged. Twelve records carry this marker today. Such a record
  keeps its test strategy, implementation order and `file:line` citations, and needs no decision table or
  reference file map. A correction goes into a section after the boundary, never into the body.
- **A citation is dated by its line, not its file.** A body citation is read at the base commit the record names.
  A line after the boundary is read at the commit `git blame` gives for that line, which may be a merge. The
  commit that added the file dates neither.
- **Not lifted:** checkboxes, progress tables and phase logs stay out of every record, and so do usage and
  troubleshooting material. The one allowance is a configuration snippet whose shape is itself the decision. A
  record with a test strategy or citations but no marker is not exempt. Sixteen such records exist, and none was
  edited. Backlog `T-7` records that no check looks for the marker.

### Anthropic client: the built-in default model is one the Messages API serves

- **`aimon-llm-anthropic`: `AnthropicConfig`'s default model is now `claude-sonnet-4-5`** (#116). The Anthropic
  Messages API answered the old default, `claude-sonnet-4-20250514`, with HTTP 404 `not_found_error` on 2026-09-11,
  and so did `GET /v1/models/…`; `claude-sonnet-4-5` was served, as `claude-sonnet-4-5-20250929`. The default applies
  wherever no model is written: an `AnthropicConfig` built without `.model(...)`; the CLI under `provider: anthropic`
  with no `llm.model` — wiki page generation, a main agent whose definition has no `model.name`, a subagent that names
  no model under one, and every memory component, whose startup line now names `claude-sonnet-4-5`; and the Spring
  Boot starter with `aimon.llm.provider=anthropic` and no `aimon.llm.model`. Against the Anthropic Messages API each
  of those requests failed before, so no request that worked there changes. **Behind a `baseUrl` gateway** that still
  served or allowed the old name, such a deployment now sends `claude-sonnet-4-5` instead; a deployment that names its
  model is unaffected.
  - It is the model `default-anthropic` already runs on, and the built-in capability table already describes it; no
    row was added. With a `thinkingMode` set and no model written, `auto` now sends budgeted thinking where it sent
    none, and `adaptive` is translated to budgeted with the existing warning; `extended` and the shipped `off` are
    unchanged. Its price and context-window rows are the ones the old name matched.
  - Backlog `L-24` is closed. **This supersedes two sentences in the entries below**: #109's, that the default memory
    can fall back to is unmeasured and registered as `L-24`, and #45's, that `AnthropicConfig` keeps its default
    because `claude-sonnet-4-20250514` is current.

- **Documentation** (#118). The CLI guide says what a subagent that names no model, and a definition without
  `model.name`, run on when `llm.model` is not set (ko + en), and so does `default-config.yaml`'s `llm.model` comment.
  Core javadoc for a subagent's `model` — `Subagent`, `SubagentMetadata`, `SubagentContentParser`, the
  `at.aimon.core.subagent` package and the public SPI `SubagentBehaviorSupport` — no longer offers `sonnet`, `haiku` or
  `opus`, and says a model id is sent as written; `resolvedModel()`'s name may be empty. No signature changed.

### Agent loop: a skill's loop refuses a cut tool call too, a fork stops after three stalled iterations, and the Task tool says when a fork's answer was cut

- **A slash skill's tool loop no longer runs a tool call cut at `max_tokens`** (#115). `LlmSkillExecutor`, the loop a
  skill invoked as `/<skill>` runs, never read the stop reason: a call cut mid-argument ran with whatever arguments had
  arrived, and a cut final answer came back as a plain success. It now answers a cut response as both agent executors
  do. None of the response's calls is dispatched, through the bound dispatcher or the fallback; each is answered with
  the same `Cut off at max_tokens: …` error result, and the loop continues. A cut final answer is still a success, and
  its text now ends with `[System: response truncated at max_tokens]` — the text the skill result, the turn's final
  answer and the transcript carry. A skill result has no completion reason, so a turn that ran such a skill still ends
  `COMPLETED` (backlog `L-26`). Each case logs a WARN naming the skill — for a cut call, the 1-based iteration and the
  tool names, not their arguments — and the client's own `… truncated due to max_tokens limit` WARN still fires on
  this blocking path.
  - **A person sees less of a refusal here than on a turn.** A turn's refused call emits `ToolUseStarted` and
    `ToolResultReady`, which the REPL prints. The command path emits no lifecycle event for any skill call, refused or
    run, so a single refused call shows only in the log; a streak of them ends the skill with the stop message below,
    which the REPL shows.

- **A slash skill stops after three consecutive iterations whose tool calls all fail** (#115). It used to run to its
  `max-iterations` (100 unless the skill sets one), and a slash command cannot be interrupted. It now fails with the
  turn's stop message, `Execution aborted: 3 consecutive tool-only iterations made no progress (all tool calls
  failed)`, whatever made the calls fail: a tool error or an unknown tool, an allow-list refusal on the dispatcher
  path, a PermissionRequest or PreTool block, the side-effect approval gate denying a call — so a user who declines a
  mutating call three iterations running ends the skill — or refused cut responses. One successful call resets the
  streak. A permission violation on the fallback path still fails the skill at once.

- **A subagent fork stops after three consecutive iterations whose tool calls all fail, and ends `ERROR`** (#115). A
  fork had no stalled-iteration guard, so only `maxIterations` (1000 unless the subagent sets one; no in-tree caller
  gives a fork a budget), a budget, cancellation or an error stopped it. It now stops on the turn's guard, for every
  cause above — including the approval gate denying a call because a fork has no channel to ask through. OnStop hooks
  fire with `success=false`, the progress stream ends `[ended: <stop message>]`, and every reader of the reason gets
  `ERROR`, a value it already handles:
  - task records persist `ERROR`, and a background task is `FAILED` with the stop message as its notification detail;
  - `AgentStepResult.isComplete()` is `false`: the workflow step cache does not store the step,
    `WorkflowPatterns.loopUntilDry` does not count it as a quiet round, `WorkflowPatterns.completenessCritic` stops at
    it, and GraalJS workflow scripts read `isComplete: false` and `completionReason: "ERROR"`;
  - a fork-mode skill fails with `Skill fork failed for '<skill>': <stop message>`;
  - the Task tool prints `Status: FAILURE` and `Completion reason: ERROR`.

  A cancellation that lands on the would-be third stalled iteration still ends the fork `INTERRUPTED`. **No
  `CompletionReason` value was added.**

- **The stop message names `max_tokens` when the streak was made of refused cut responses** (#115). On the turn, the
  fork and a skill's loop, when every one of the three stalled iterations was a response cut at `max_tokens` whose
  calls were refused, the message gains ` — each of those responses was cut off at max_tokens, and its tool calls were
  refused`. Any other streak reads as above, byte for byte. The guards' own WARNs do not name `max_tokens`, so each cut
  response's WARN stays the one that does.

- **`ReActLlmDeriver` refuses a cut tool call too** (#115). A cut `deriver.observation.create` call no longer persists
  an observation from whatever arguments arrived: each call is answered with the refusal, a WARN names `max_tokens`,
  the iteration, the observer and the tool names, and the loop continues inside its six iterations and token budget. A
  cut response with no tool calls ends the loop as before. No in-tree code constructs this deriver.

- **The Task tool says when a fork did not finish on its own terms** (#117). After the result, a foreground Task call
  now prints `Completion reason: <REASON>` whenever the reason is not `COMPLETED`; for a successful result — a fork
  whose final answer was cut at `max_tokens` — it reads `Completion reason: TRUNCATED (the subagent's final answer is
  incomplete)`. Everything from `=== Subagent Task Result ===` through `Result:` is unchanged, because `aimon-cli`'s
  `SubagentResultDisplayHook` parses it and allows only whitespace between `Status:` and `Result:`; the CLI shows the
  new line at the end of the rendered result. A `COMPLETED` result is byte-identical, and
  `SubagentExecutionResult.getStatus()` still reads `SUCCESS` for a cut fork. `AgentOutput`, which reports a background
  task, is unchanged (backlog `L-25`).

- **`ChunkAggregator`'s parse-failure WARN no longer logs the arguments** (#117). It printed Jackson's message and the
  whole accumulated `tool_call` arguments — a file body for a write, a command line. Dropping the arguments alone would
  not have been enough, because Jackson copies the offending token into its message. The WARN now reads `Failed to
  parse accumulated tool_call arguments as JSON: <ExceptionType> at offset N (L chars); the arguments are not logged`,
  without the offset when Jackson does not know it.

- **Pinned by tests** (#117): the entry below's *"No permission check and no PermissionRequest/PreTool/PostTool hook
  runs for a refused call"*. On the turn, the fork and a skill's loop, a test counts the PermissionRequest, PreTool and
  PostTool hooks and the tool across a cut call and then the same call uncut: 0 after the first, 1 after the second.
  The permission check itself is counted on the fork and the skill loop (0, then at least 1), whose tests give the
  allow-list an entry with a pattern so that the check has to read the call — the fork's count was added by #133. The
  turn passes an empty allow-list, and the check returns before it reads anything, so a count there would read 0
  either way.

- **API.** New public `at.aimon.core.agent.budget.StalledIterationGuard` — the threshold, the predicate, the
  per-execution streak and the stop message the three loops share. `OrcaAgentExecutor.MAX_CONSECUTIVE_STALLED_ITERATIONS`
  keeps its name and value (3), now taken from the guard. Nothing was renamed.

- **Records.** `docs/design/agent-execution/orca-executor.md` §2.2 described a `TruncationRecoveryStrategy` and two
  implementations that no source file declares; it now describes what shipped, and the sentences in §2, §5, §12 and
  §13 that leaned on it follow. `AnthropicThinkingBudgetsTest.budgetIsClampedBelowMaxTokens`'s comment carries the
  qualification #101 gave the javadoc. Backlog `L-22` and `L-23` are closed; `L-25` (the background half of the Task
  tool's line) and `L-26` (whether a turn that ran a cut slash skill should end `TRUNCATED`) are registered. The design
  is `docs/design/agent-execution/skill-loop-truncation-and-fork-stall.md`.

- **This entry supersedes two sentences of #113's entry below:** *"`TaskTool` still prints `Status: SUCCESS`; what
  tells the parent model is the marker at the end of the summary"* and *"A fork has no stalled-iteration guard, so a
  fork whose every response is cut repeats the refusal until its `maxIterations` stops it — 1000 unless the subagent
  sets one, since no in-tree caller gives a fork a request budget (backlog `L-23`)."*

### CLI: the distribution ships Logback 1.6.3, past every Logback CVE NVD lists

- **`aimon-cli` now ships `logback-classic` and `logback-core` 1.6.3 instead of 1.5.13** (#114). The CLI is the one
  module that ships the catalog's Logback. 1.5.13 was inside CVE-2025-11226 (GHSA-25qh-j22f-pwp8, fixed in 1.5.19),
  CVE-2026-13006 (logback-core up to 1.5.36, fixed in 1.5.37) and CVE-2026-19880 (logback-classic up to 1.6.2, fixed
  only in 1.6.3), and three LOW advisories fixed by 1.5.34. None of those three named advisories is reachable from the
  CLI as it ships: no Janino on its class path, no `SiftingAppender` in the bundled `logback.xml`, no MDC set by AIMON
  code (measured). The version moves anyway, because a later dependency or a user's own configuration can change each of
  those. Logback describes 1.6.x as its stable line and, apart from Janino conditionals, a drop-in replacement for
  1.5.x. CVE-2026-19880 is the one with no fix on 1.5.x. GitHub's advisory database holds it and CVE-2026-13006 only as
  unreviewed advisories that name no package, so a query by package finds neither (corrected in #129's entry above).
  `slf4j-api` stays 2.0.18. The distribution's `lib/` and the fat jar carry the new pair, and the bundled `logback.xml`
  loads with the same one warning as before (its unreferenced `CONSOLE` appender) and no error.

- **If you replace the bundled `logback.xml`**, Logback's changes since 1.5.13 apply to your file: Janino-based `<if>`
  conditionals are gone (1.5.37; they already needed Janino, which the distribution has never carried); 1.6.0 removed
  deprecated API such as `ReconfigureOnChangeFilter`; 1.6.3 deprecates `ConsoleAppender`'s `withJansi` in favour of
  `JansiConsoleAppender` and strips slashes from `SiftingAppender`'s MDC discriminator values. Logback's release notes
  list the rest.

- **What else moves: nothing published.** The CLI's tests move with its distribution (#99's consistent resolution). Ten
  other projects name the catalog's Logback at test scope, where 1.6.3 now wins over the 1.5.34
  `spring-boot-starter-test` brings. The unpublished `aimon-session-testkit` names it on its main classpaths, which only
  ever join a consumer's tests; its main and test classpaths, 1.5.13 against 1.5.34 before, now both resolve 1.6.3, so
  backlog D-2 drops that row. No published module's POM or module metadata changes, because none declares Logback
  outside test scope. **This supersedes the #99 entry's "so its tests now run on Logback 1.5.13" below.**

- **Four records #99 left, settled** (#120). Nothing a user or consumer resolves changes.
  - `shouldResolveConsistentlyWith`, the `@Incubating` Gradle API that holds the CLI's test classpaths to what it ships,
    stays. `aimon.java-conventions.gradle.kts` now says when a module build script may call incubating API. The CLI's
    comment says what an upgrade that changes it can break: a removal fails every build, while a change in behaviour can
    pass without failing anything. It also names the command that shows the second. Backlog D-3 lists a Gradle upgrade
    as a trigger.
  - `aimon-memory-testkit`'s contract suite was run once on exactly JUnit 5.12.2, the floor it publishes (21 tests, 0
    failures); the `junit` note records how.
  - `ModelCapabilityBindingProbeTest` drives the equality refusal through the probe's public pair check, and
    `requireDistinguishable` is private.
  - D-2 called its differences "not annotation jars", but `jakarta.annotation-api` is one. It now names what does set
    them apart: code, and runtime-read annotations whose package moved from `javax` to `jakarta`.

- **Records.** The design is `docs/design/testing/shipped-logback-and-test-classpath-followups.md`, and §11.5 of
  `docs/design/testing/test-classpath-shipped-versions.md` records where #99's design stopped matching the tree.

### CLI: subagents and memory run on a model the provider serves, and the banner shows what runs

- **The bundled `explore` subagents no longer send `haiku`** (#104). `default-anthropic`, `default-openai` and
  `ops-agent` named `model: haiku`, which nothing resolves to a model id and which the Anthropic Messages API answered
  with HTTP 404 on 2026-09-10. They now name no model and run on their main agent's (`claude-sonnet-4-5`, `gpt-5.1`,
  `gpt-5.1`), so `agent.name` is the one switch for a whole bundle. `default`'s `explore` still names `gpt-5.1`.
  **The "cheaper, faster" `explore` goes with it**: a user who wants one writes `.aimon/agents/explore.md` with a
  full model id, which #92's startup check covers.

- **`aimon-core`: `SubagentLlmDefaults.resolveModel` no longer invents `gpt-4`** (#104). When the Task tool's
  override, the subagent's `model` and the parent model's name are all absent, the resolved `LlmModel` now carries no
  name, and the client sends its own default model — as it already does for a main agent whose definition names none.
  Code that reads the resolved model's name (`SubagentBehaviorSupport.resolvedModel()`, for one) can now find it empty.

- **The Task tool's `model` parameter names no models** (#104). Its description suggested `sonnet`, `gpt-4.1` and
  `gpt-4.1-nano` whatever the provider, and an override wins over everything else. It now says the value is a model
  id sent exactly as written, with no alias resolved, and to leave it out unless given one. The input schema is
  otherwise unchanged.

- **`provider: anthropic` with `memory` on and no `llm.model` now starts** (#105). It used to exit with
  `Unexpected error: llmModelName cannot be null`. The memory components — the dialectic engine, deriver, reconciler,
  and the dreamer with its LLM judge — now receive one name: `llm.model` when it is set, otherwise the client's default
  model. That is a model the user did not write, so startup says so in one line, on the terminal and in
  `~/.aimon/logs/aimon.log`. A client with no default model of its own fails with a `ConfigurationException` that
  names `llm.model`.

- **The startup banner shows what runs** (#106). The parenthesis in `LLM Provider: <provider> (<model>)` is now the
  model the main agent's requests carry — the definition's `model.name`, or the client's default when it names none —
  instead of `llm.model`; as shipped it read `gpt-5.1` while requests carried `gpt-5.6-terra`. A new
  `Agent bundle: <agent.name> (agent name: <definition name>)` line says which bundle loaded, because `default`,
  `default-openai` and `default-anthropic` share the definition name `default-agent`, and with it the prompt and the
  runtime id. **No bundle was renamed: the prompt and `AgentRuntimeId` are unchanged.**

- **Documentation** (#106, #107). `README.md`'s Configuration sample shows `model: "gpt-5.1"`, matching
  `default-config.yaml`; the CLI guide's thinking example writes the Anthropic key as `${ANTHROPIC_KEY}`, as the rest
  of the page does (ko + en); the #92 design record's Status link resolves on both locales. **This entry supersedes
  three sentences of #92's entry below**: that the banner prints `llm.model`, that `memory` needs `llm.model` under
  anthropic, and that `default-anthropic`'s `explore` names `haiku`. Backlog `L-17` to `L-21` are closed, and the
  unmeasured default model memory can now fall back to is registered as `L-24`; the design is
  `docs/design/llm/model-names-sent-and-shown.md`.

### Agent loop: a response cut at `max_tokens` says so on both executors, and its tool calls are not run

- **A tool call in a response that stopped at `max_tokens` is no longer executed** (#108). The main executor used to
  run such calls as they came: a call cut mid-argument reached its tool with an empty argument map, and no log line,
  marker or completion reason said `max_tokens`. Now none of the response's tool calls runs — including calls that look
  complete, because the response does not say which call was cut. Each is answered with an error result saying the
  response was cut off at `max_tokens`, that no call which changes anything was run, and that fewer calls at once, or a
  large argument split across calls, fits under the limit. The loop continues.
  - No permission check and no PermissionRequest/PreTool/PostTool hook runs for a refused call, and a cut `Skill` call
    no longer suspends the turn for approval.
  - With streaming-tool overlap on, a `CONCURRENT_SAFE` call already started from the cut response may have run; its
    result is discarded and the refusal takes its place.
  - Three such responses in a row trip the existing stalled-iteration guard and end the turn as `ERROR`.

- **The operator is told.** One WARN per cut response names `max_tokens`, the iteration and the tool names (not their
  arguments), and says whether overlap had already started any of the calls. `ToolUseStarted` and `ToolResultReady`
  still fire for each refused call; the REPL shows it as `Tool '<name>' failed: Cut off at max_tokens: …`, because its
  usual tool-call line comes from a PreTool hook, which does not run. When the cut response's usage reports reasoning
  tokens — both Anthropic paths and OpenAI's Responses API — this WARN and the existing truncated-answer WARN end with
  `; the response's usage reports N output tokens and R reasoning tokens`. When it reports none (OpenAI Chat
  Completions, or any usage without the counter), the text is what it was.

- **A subagent fork's final answer cut at `max_tokens` is now `TRUNCATED`, not `COMPLETED`** (#100). The fork appends
  the same `[System: response truncated at max_tokens]` marker, logs a WARN, fires OnStop hooks with `success=true`,
  and ends its progress stream with `[completed: TRUNCATED at max_tokens after N iterations]`. `isSuccess()` stays
  `true` and `getSummary()` keeps the partial text, as on a turn. What reads the reason sees the change:
  - `AgentStepResult.isComplete()` is `false` for such a step: the workflow step cache does not store it (a resume
    re-runs it), `WorkflowPatterns.loopUntilDry` does not count it as a quiet round,
    `WorkflowPatterns.completenessCritic` stops at it, and GraalJS workflow scripts read `isComplete: false`;
  - background task results record `TRUNCATED`;
  - `TaskTool` still prints `Status: SUCCESS`; what tells the parent model is the marker at the end of the summary.

  A fork's cut tool calls are refused as above. A fork has no stalled-iteration guard, so a fork whose every response
  is cut repeats the refusal until its `maxIterations` stops it — 1000 unless the subagent sets one, since no in-tree
  caller gives a fork a request budget (backlog `L-23`).

- **Unchanged:** the Anthropic and OpenAI clients' own truncation WARNs, which callers of the blocking overloads still
  reach (compaction, skill LLM execution, peer memory, the wiki); `CompletionReason` and `StopReason` values; and
  `OrcaAgentExecutor.TRUNCATION_MARKER`'s name and text, now defined once in the new
  `at.aimon.core.agent.budget.TruncatedResponses`.

- **Records.** §16.8 of `docs/design/llm/thinking-reporting-and-dialect-records.md` stated three things the code does
  not support and described only the main executor; it now says what the code does, and §16.10 records each
  correction (#101). Three statements in `aimon-llm-anthropic` code are corrected with it, and
  `AnthropicThinkingResolverTest.theOtherTwoConditions` gains the paths §16.8 said it covered. Backlog `L-16` is
  closed; `L-22` (two more tool loops that never read the stop reason) and `L-23` are registered. The design is
  `docs/design/agent-execution/max-tokens-truncation-reporting.md`.

### Release: `scripts/release.sh` refuses to start while a provider API key is in its environment

- **`scripts/release.sh` now stops before anything else when `OPENAI_KEY` or `ANTHROPIC_KEY` is in its
  environment** (#98), even set to the empty string, and `--dry-run` included. It exits 1 before it invokes
  `git`, and so before its network and Docker checks. The message names the variables that are set, never a
  value, and says how to proceed: `unset` them and re-run, or keep them out of one run with
  `env -u <name> scripts/release.sh <args>`. A bad argument still gets exit 2 and the usage line first. No flag
  lets a key through.

- **Why.** The four live-API classes carry no tag, so their variable is their only gate. With a key in the
  environment the gate's `checkAll` ran them: calls billed to that key's account, a gate that could go red for
  a reason on the provider's side, and a gate that was no longer the one CI runs, since CI has no key. Neither
  F-8 nor backlog `LA-1`'s manual-only decision is reopened; the release gate just stops inheriting a key.

- **Observable change.** A release cut from a shell with a key exported used to run those classes inside the
  gate; now it refuses to start. Not measured, carried over from the issue: a release run with a key exported.

- **Refused, not unset.** The key stays exported in the shell the script was started from, where every later
  build bills the same way. Unsetting it inside the script would fix one command of that shell and tell the
  operator nothing.

- **Pinned by running the script, not by reading it.** `ReleaseGateMatchesCiGateTest` runs the real
  `scripts/release.sh --dry-run` from an empty directory, with a cleared environment and a `PATH` holding only
  a stub `git` that records its calls: once per key, once with a key set to the empty string, once with both,
  once with neither, and once with a bad argument. A refusal must come before any `git` call and before
  pre-flight, name exactly the keys that are set, and not print the value; the keyless run must reach
  pre-flight and call the stub, so "no `git` call" cannot pass vacuously. The test also holds the keys those
  cases run on equal to the `@EnabledIfEnvironmentVariable` gates under `modules/aimon-llm-*`, so the script
  must refuse at least those gates, and a new provider's key fails the build until the script refuses it. A
  script that refused more would still pass. `AIMON_DOCKER_IT` and `AIMON_KUBERNETES_IT`, which gated two
  sandbox classes the same way, are not refused; that was backlog `LA-2`, and it dissolved in this same release
  when the sandbox modules left the build and took both classes with them.

- **A change to a provider module's test sources now re-runs that census locally** (#119). They were not inputs of
  `aimon-core`'s `test`, so a build that added a key gate under `modules/aimon-llm-*/src/test` and changed nothing
  else could report `ReleaseGateMatchesCiGateTest` `UP-TO-DATE` and stay green; CI, which builds from a fresh
  checkout, did not. They are declared now, as a glob on the census's own prefix rather than a list of modules.
  **The price:** a `checkAll` after such an edit also runs `aimon-core`'s suite, which it used to skip (measured:
  `:aimon-core:test --rerun` ran 8168 tests in 40s on one macOS arm64 machine). The same test's tag scan reads
  every test source in the repository and keeps its gap — declaring those would re-run that suite after a test edit
  in any module — and the test's javadoc says so.

- **Documentation.** The three CLI quickstarts (`README.md`, `docs/README.md`, `docs/README.en.md`) put the
  key on the command instead of exporting it, and say why in one sentence. `CONTRIBUTING.md` and its Korean
  translation now say the only exclusions in a module's `test` task are by tag — `docker` and `packaging` from
  the conventions plugin, `playwright` from `aimon-browser-playwright` — and give a build after `clean` or
  `cleanTest` as one of the builds that execute it. Both were re-checked against the build files, and the second
  was measured without a key on `:aimon-llm-openai`: a repeated `test` reported `UP-TO-DATE`, and `test` executed
  again after `cleanTest` and again after `clean` (313 tests, its 17 live tests skipped). The design is
  `docs/design/llm/provider-key-release-gate.md`.

- **Records** (#119). `modules/aimon-cli/examples/gpt-5.6-terra.yaml` puts the key on the command, as the
  quickstarts do. `CONTRIBUTING.md`'s test command and Quality Checks name all three tags `test` excludes, in both
  languages. `docs/project/publishing-guide.md` and the `/release` skill name the refusal, and the guide the Docker
  check. `docs/overview/architecture.md` (ko + en) and `docs/project/api-stability.md` describe the test as running
  the script as well as comparing tasks. The design is `docs/design/llm/provider-key-census-claim-and-inputs.md`.

### Docs CI: the backlog check stops counting a commented-out item, and fails on item headings it used to skip

- **A heading inside an HTML comment block is no longer read** (#102). The block does not render, so the
  item is not on the page, and the check counted it anyway: a register whose title matched its visible items
  failed with `… but the items read N+1`, and so did its index row.

- **An ID heading written behind indentation, a `>` or a list marker now fails as `unread-heading`**
  (`   ## CE-3 — …`, `> ## CE-3 — …`, `- ## CE-3 — …`). GitHub shows each as a heading, but the check skipped
  them without a word, which inverted the verdict: a register whose title counted such an item failed with a
  count that disagreed with the page, and one whose title did not count it passed. Move the heading to the
  start of the line. A state record written that way inside an item's section (`   ### 닫힘 (…)`) fails the
  same way. Indentation of any width counts, so an item-heading example in a four-space indented code block
  fails too; examples belong in a fence. No register on `main` is written like this, so none changes verdict.

- **Named, not read:** a setext heading and a raw HTML `<h2>`, in the docstring's BLIND SPOT and in
  `docs/backlog/README.md`. The self-test pins both, so reading either later means changing the docstring too.

- **Prose that went stale with #88's check.** `CONTRIBUTING.md` and `.ko.md` describe the fourth doc check,
  where it runs and in which order. `docs/backlog/README.md` stops calling `결정됨` a kind of 열림 — B-10 is
  decided, closed and counted 닫힘 — and records that `접힘` gets no index column and that section subtotals
  are not checked. `anthropic-thinking-config-surface.md` quotes B-21's heading as it reads now. The check's
  design document is trimmed to `docs/design/README.md`'s rules (decisions, rejected alternatives and
  don'ts; no test plan, no line numbers) and states the order the workflow runs: the check, then
  `--self-test`.

### CLI: startup says so when the agent's model belongs to the other provider

- **Switching `llm.provider` left the agent on the other vendor's model, and nothing said so** (#92). The
  model name each agent request carries comes from the agent definition — both clients send its `model.name`
  in preference to `llm.model` — and the shipped `agent.name: default` names OpenAI models (`gpt-5.6-terra`,
  and `gpt-5.1` for its `explore` subagent). A configuration whose `llm:` block was edited to Anthropic sent
  those names to Anthropic, which answered `gpt-5.6-terra` with HTTP 404 `not_found_error` (measured
  2026-09-10).

- **Startup now prints one message, before the banner, when a loaded definition names the other vendor's
  models.** It goes to the terminal and to `~/.aimon/logs/aimon.log`. The main agent and every subagent the
  runtime resolves are checked, and each line names the key to change (`model.name` for the main agent,
  `model` for a subagent) and where it was read: a bundle file as `classpath agents/<name>/…`, a user subagent
  as its absolute path under `.aimon/agents` in the CLI's working directory. The file is chosen by instance
  identity, so a user copy of a bundled subagent is named as the user file even when it keeps the bundled
  model.

- **It never stops startup, and it stays silent wherever a false alarm is possible.** It fires only when
  `llm.baseUrl` is unset, is the provider's own public host, or is OpenAI's host under `provider: anthropic`
  (what editing only `provider:` in the shipped file produces); behind any other `baseUrl` — a gateway, a
  proxy, Azure — it is silent. It fires only on a name in the *other* vendor's family (`claude-*`; `gpt-*` and
  `o1`/`o3`/`o4`, the prefixes the built-in capability rows are named under), and is silent on names neither
  vendor claims, such as `haiku` or a renamed gateway deployment. There is no key to silence it.

- **Each remedy is offered only where it changes something.** `agent.name: default-anthropic` (or `default`)
  is offered when the main agent mismatches and `agent.name` is not already that bundle; files under
  `.aimon/agents`, which load with every agent, are called out separately; a bundled subagent that mismatches
  under a correct main agent gets "change the key" instead of a bundle switch; and OpenAI's host under
  anthropic gets "remove `llm.baseUrl`" instead of "point it at a gateway".

- **Documentation.** Comments next to `llm.provider`, `llm.model` and `agent.name` in `default-config.yaml`,
  and a new passage in the CLI guide (`docs/getting-started/aimon-core-integration-via-cli-reference.md` §4.1,
  ko + en), which `docs/README` now links to. Both say that switching changes five keys, not one; that
  `llm.model` still reaches peer memory, wiki page generation and the name the banner prints in
  `LLM Provider: <provider> (<model>)`; that `memory` needs it under anthropic; and that `default-anthropic`'s
  `explore` subagent names `haiku`, which is sent as written and which Anthropic answered with HTTP 404 on
  2026-09-10 — registered as backlog `L-17`, with the bundles unchanged. Four findings outside this fix are
  registered beside it as `L-18` to `L-21`; the design is
  `docs/design/llm/provider-switch-agent-model-check.md`.

### Docs CI: backlog registers are checked for duplicate item IDs and for counts that disagree with the items

- **New check `scripts/check-backlog-registers.py`, a second step of the `docs-links` job** (#88). On
  2026-09-10 two branches registered `L-13` in the same register and git merged both item bodies without a
  conflict; only the count lines collided. It fails on an item ID repeated within a register, on a register
  title (`등록 항목 N건 (…)`) that disagrees with the items, on a `docs/backlog/README.md` index row that
  disagrees with them, on a register with no row, and on an ID read in two registers (`L-1` predates the
  check and is declared shared). A duplicate or shared ID's finding names the number to take instead: the
  next one no register with that prefix uses.

- **It reads headings, never tables or prose.** An item is a heading that starts with its ID; its state is
  the heading's bold `열림`/`닫힘`/`완료`/`해소`, or `✅`, or a nested `### 닫힘 (…)`; nothing means open.
  `interrupt-open-items.md` is read by its `## N.` numbers, which is how it is cited. A heading that starts
  with an ID but is not an item fails instead of being skipped, and so does any register the check cannot
  read -- there is no exemption.

- **Two registers had headings reordered so they can be read, and no count changed**: the three §5 group
  headings and the B-21 revival heading in `spring-boot-starter-open-items.md` (which also stops filing
  B-21 under 해소), and `### T-1 (원문)` in `translation-tooling-open-items.md`. Before the edits the starter
  read as 28 items against its title's 34; after them, 34 (열림 4 · 닫힘 26 · 해소 4). No title or index row
  on `main` disagreed with its items, so no count was corrected.

- **`--self-test` runs second, in the same step**: it breaks the real tree one way at a time (a duplicated
  ID, a wrong title, a wrong row), switches each reading rule off in turn against a synthetic register, and
  fires every other finding kind once. It aims only at registers and rows with no finding of their own, so
  drift elsewhere on the tree leaves it green. It runs after the check -- the reverse of the translation
  structure step -- so that a red step names the heading or row that is wrong, not the self-test.

### CLI: the bundled `default` agent runs on `gpt-5.6-terra`, and a `terra` bundle ships beside it

- **The bundled `default` agent now names `gpt-5.6-terra` with `reasoningEffort: medium`** instead of
  `gpt-5.1`. `temperature` and `topP` are gone from it: the built-in capability row says terra rejects
  sampling parameters, so they would only have been omitted with a WARN on every request. `maxTokens: 40000`
  is unchanged. An agent definition's `model.name` wins over `llm.model`, so a deployment whose endpoint
  does not serve terra should pick another bundled agent (`agent.name`) rather than change `llm.model`.

- **Its `explore` subagent names `gpt-5.1`** instead of `haiku`.

- **New: the `terra` bundle and `modules/aimon-cli/examples/gpt-5.6-terra.yaml`.** A minimal agent — no
  subagents, no template variables — and a config that runs it with `llm.openai.reasoningSummary: auto`, so
  the model's reasoning summary streams live and dimmed. Run it with
  `./gradlew :aimon-cli:run --args="--config modules/aimon-cli/examples/gpt-5.6-terra.yaml"`.

### Core: an agent definition's frontmatter reports a number it cannot read instead of substituting one

- **BREAKING for agent definitions that have been quietly running on a default** (#74). A definition
  whose `model.temperature`, `model.topP`, `model.maxTokens`, `maxIterations`, `model.name` or
  `version` holds something the parser cannot read has been starting anyway, on the default, since the
  parser was written. It now fails to load, naming the key and the value. That is the point of the
  change: `temperature: hot` bound `1.0` and the agent ran on a sampling parameter its author did not
  choose, and `maxIterations: fifty` bound `Integer.MAX_VALUE` — a ReAct loop with no ceiling. A
  definition whose numbers are numbers is unaffected, and no definition in this repository changed.

- **The same treatment the key beside them already had.** `model.reasoningEffort` has thrown on this
  class of input since #61, so one key in that method was strict and the rest were lenient. The rule is
  now one rule: an **absent** key takes its documented default; a key **present with a value the parser
  cannot use** is an `AgentDefinitionParseException` naming the key and the value.

- **A key written with nothing after it is "present", not "absent".** `map.get(key) == null` cannot tell
  the two apart, so `model:\n  name:\n` silently ran on `gpt5.1` and `version:` silently became
  `1.0.0`. `containsKey` can, and now does.

- **Two silent numeric conversions inside the same method go with them.** `maxTokens: 4096.5` truncated
  to `4096` and `maxIterations: 9999999999` narrowed to `1410065407`, both through `intValue()`. A
  whole-valued `Double` is still accepted (`4096.0` binds `4096`) — the answer `ToolInputBinder` already
  gives on the tool surface — and a real fraction or an out-of-range whole number is now an error.

### CLI: `${VAR}` is expanded everywhere in the configuration file, not in five places

- **A `${VAR}` outside five hand-listed fields used to be handed on as its literal characters** (#53).
  The CLI's own shipped `default-config.yaml` demonstrates `apiKey: "${OPENAI_KEY}"` inside the `memory`
  block, which the loader never visited, so a deployment that followed the example passed the literal
  seven characters to its embedding provider and read the resulting 401 half an hour later inside a
  Quartz job, naming a workspace and no configuration key.

- **The list is gone rather than extended, and the rule replacing it is one sentence:** every scalar
  value and every mapping key in the configuration file is expanded; `${NAME}` is replaced by the
  environment variable `NAME`, and a variable that is not set fails startup naming the variable and the
  key it was written on. It is stated in
  `docs/getting-started/aimon-core-integration-via-cli-reference.md` §3.1 and at the top of
  `default-config.yaml`. A list that grows by one field every time a block gains a credential is what
  produced this issue.

- **Two behaviour changes a deployment can observe.** An unset variable **anywhere** in the file now
  fails startup — outside those five fields it used to pass through as a literal. And `${VAR}` now works
  on keys whose type is not `String`, such as `llm.timeout` and `llm.anthropic.thinkingMode`, because
  expansion moved to the token stream and runs **before** Jackson binds. The CLI and the Spring starter
  now give the same answer about when placeholders resolve.

- **What did not change**, which is the part a reader of this diff will worry about: a scalar carrying
  no placeholder reaches its deserializer exactly as the YAML parser read it, so `thinkingMode: off`
  still means `off` and a `String`-typed key still sees `0755`, `1.10` and `yes` as written. The
  refusal of two `llm.modelCapabilities` keys that expand to the same name is kept and generalised to
  every mapping; two keys written identically are still yaml's own last-wins.
### LLM: what the Anthropic thinking path tells an operator, and the records behind it

- **Three warnings described a request other than the one that was sent** (#68), and the fix is one
  reporting contract obeyed in one place rather than three patches. A step in the thinking resolution
  now *records* a finding and the **finished request** decides which records are emitted: a finding
  about the thinking parameter is dropped when the request ends up carrying none, and the one finding
  that explains the absence is emitted instead. **Observable change: a request that asks for thinking
  and then abandons it now emits one warning explaining why, instead of up to four describing a
  request that was never sent.** Every divergence signature and every message is unchanged, and the
  per-signature dedup register still sees only surviving findings — so a dropped finding cannot spend
  its signature and silence that message for the life of the process.

- **An effort silently dropped by an explicit budget on a *translated* adaptive request is now
  warned about.** `thinkingBudgetTokens` is legal only under `thinkingMode: extended`, so it reaches
  an adaptive request only by dialect translation — and there the call's `reasoningEffort` was
  discarded with nothing said, because the `thinkingBudgetOverridesEffort` warning lived in the
  budgeted branch alone. One recorder now covers both dialects. Same message, same signature, and
  the combination gains the test it lacked.

- **`thinkingDisplay` together with `reasoningEffort: none` stays silent, and that is now a derived
  decision with a test pinning it** rather than a judgement someone remembered. The rule: an inert
  combination is reported when there is a remedy that reverses nothing the operator set, or when the
  operator could otherwise draw a false conclusion from what they see. Neither holds for this pair,
  so nothing is said.

- **`ThinkingDialect.EITHER`** — the fourth constant, for a model measured to accept **both** request
  shapes (#73). `UNKNOWN` was covering two different situations: *the table cannot answer* and
  *either works*. They differ in exactly one behaviour and it is `thinkingMode: auto`, which had
  nothing to send for the first and can send either for the second. A named mode against an `EITHER`
  row is **honoured unchanged and unreported** — translating a working, explicitly requested shape
  would be a substitution with nothing behind it. `UNKNOWN` and `EITHER` are values a *row* may hold
  and a *request* never speaks.

- **BREAKING, and source-breaking for any out-of-tree exhaustive consumer of `ThinkingDialect`.** A
  `switch` over the three constants that compiled before will no longer compile. `docs/project/api-stability.md`
  §5 permits this at `0.x`, taken in one step rather than through a deprecation window, as with
  `AgentExecutionEvent`'s sixteenth subtype in this same block. In-tree the compiler catches nothing —
  every read is an `==` — so the reads were found by reading and each gained a test.

- **Five new `claude-*` capability rows, measured 2026-09-10** and carrying a dialect and nothing
  else. `claude-opus-4-5` / `claude-sonnet-4-5` / `claude-haiku-4-5` speak the **budgeted** dialect
  (the first `BUDGETED` rows this table has ever shipped); `claude-opus-4-6` / `claude-sonnet-4-6`
  accept **either**. Prefixes rather than exact names because the undated aliases resolve and are
  absent from `GET /v1/models` — three rows cover six measured names. `supportsSamplingParameters`
  stays fail-open `true` on all five: these are the names the table's own `claude-opus-4` warning is
  about, and they accept the parameters a family prefix would have suppressed. The census is
  `docs/design/llm/reasoning-model-enablement.md` §3.5.

- **Behaviour changes those rows produce, on upgrade, with no configuration edit:**
  - `thinkingMode: auto` on those five model families now **sends a thinking parameter and bills for
    it**, where it previously sent nothing and warned. That is what `AUTO` asks for and what a row is
    for, but it is new spending. It also opens the thinking gate in `applySamplingParameters`, so a
    configured `temperature` is now **omitted** on those requests with a
    `temperatureOmittedForThinking` warning, and a `top_p` outside `[0.95, 1.0]` goes the same way.
    **And on the three budgeted families the budget is clamped**: with `AnthropicConfig`'s default
    `maxTokens` of 4096 — what an agent definition that sets no `model.maxTokens` gets; the CLI's
    bundled definitions set 40000 and do not reach this — and no `reasoningEffort` set, the request
    resolves to `budget_tokens: 4095`, leaving one token for the visible answer and raising the
    divergence `thinkingBudgetClamped=4096->4095`, whose message names the remedy. That is the same
    behaviour `extended` has always had on this dialect, arriving for the first time on a deployment
    that only ever wrote `auto` — raise `maxTokens`. Deliberate rather than an oversight: the policy,
    the two alternatives weighed against it and what would re-open it are in
    `docs/design/llm/thinking-reporting-and-dialect-records.md` §16 (#83).
  - `thinkingMode: adaptive` on the three 4-5 families was a **certain HTTP 400**; it is now a
    translated budgeted request that succeeds, with one WARN.
  - `thinkingMode: extended` on `claude-opus-4-6` / `claude-sonnet-4-6` is **unchanged on the wire** —
    `EITHER` honours it. Stated because "we gave these models a row" would otherwise read as a change.
    The vendored SDK's per-call stderr deprecation notice for that shape therefore continues too;
    this client neither suppresses nor paraphrases it.

- **Three records the #54/#60/#61/#62 stack left behind** (#75), none of them a behaviour change:
  the two `AnthropicThinkingMode.values()` folds (CLI deserializer and starter auto-configuration)
  now name each other and state the reassurance neither did — both derive from `values()`, so a fifth
  constant cannot reach one surface and miss the other; `builderWithDefaults()`'s javadoc names
  `gpt-5.6-terra` as the one name its documented `registerPrefix("gpt-5", …)` override no longer
  reaches; and `docs/backlog/README.md`'s index is corrected in two rows, settled by counting the
  items rather than by reconciling to either number.
### LLM: the capability table and its two config surfaces now say only things that are true

- **`thinkingDialect` was advertised as declarable and no config surface bound a key for it** (#69).
  `ModelCapabilityDeclaration.build()`'s refusal message named it, `AnthropicLlmClient`'s `auto` WARN
  prescribed declaring it, and both operator guides repeated that prescription — while following the
  advice was a hard `ConfigurationException` at boot on the CLI (its yaml mapper fails on an unknown
  property) and a silent no-op in the starter (Boot ignores one). Both surfaces bind it now:

  ```yaml
  # aimon-cli — camelCase              # Spring Boot starter — kebab-case
  llm:                                 aimon:
    modelCapabilities:                   llm:
      prod-claude:                         model-capabilities:
        thinkingDialect: adaptive            prod-claude:
                                               thinking-dialect: adaptive
  ```

  Values are the enum constants — `unknown` · `either` · `budgeted` · `adaptive`, any casing — and `unknown` is a
  real statement rather than an absence: *act on no built-in row for this name*, which is the answer for
  an operator who knows a row is wrong and not what the right value is.

- **The key goes in the shared namespace**, which is the third application of
  `docs/design/llm/model-capability-config-key.md` §2.7's criterion and the one where it needed
  refining. #54 sent `thinkingMode` to `llm.anthropic.*` because "thinking" is Anthropic's word, and
  issue #69's own body reads the criterion the same way for this key. It loses on three grounds: the
  criterion picks a namespace for a **key family** rather than for a leaf, and this leaf joins
  `model-capabilities.<model>` — splitting it would put one record type in two namespaces, keyed by
  model name in both; §2.6 already fixed these leaf names as letter-for-letter transcriptions of the
  `ModelCapabilities` Java fields, so nobody *chose* the name the test would be applied to; and #54 §12
  had already placed this exact key here in writing, naming #69's trigger as the moment to do it.

- **`reasoning.summary` now consults the capability table** (#72), through a seventh flag on a
  published `0.x` SPI: `ModelCapabilities.supportsReasoningSummary()`, plus
  `llm.modelCapabilities.<m>.supportsReasoningSummary` and
  `aimon.llm.model-capabilities.<m>.supports-reasoning-summary`. It was the one reasoning parameter on
  the Responses request with no gate at all while its sibling `reasoning.effort` had two, so a gateway
  that implements the effort and rejects the summary answered 400 on the parameter nobody could
  describe. **Fail-open `true`**, which is the same two-sided rule as every other default reaching the
  opposite boolean from `supportsReasoningEffort`: a summary is only ever on a request because somebody
  set `reasoningSummary`, so withholding it would be fail-*closed*. Nothing on the wire moves for a
  deployment that declares none of this. When it does withhold, it reports once, the way
  `maySendEffort` and `applySampling` already do. **`supportsReasoningTraceRoundTrip` was deliberately
  not widened** to also mean "and accepts a summary" — it means something measured, and a gateway
  satisfies the two independently.

- **BEHAVIOUR CHANGE: a `null` element in a reasoning-effort rung list now fails startup** (#70). A
  configuration that boots today stops booting. `acceptedReasoningEfforts: [none, ~, high]` used to bind
  as `{NONE, HIGH}` in silence, and `accepted-reasoning-efforts=none,,high` did the same in the starter
  — two identical folds over the same list, each skipping the element. That value decides **which
  requests the client is allowed to send**, and a silently narrowed ladder does not fail: it makes the
  client refuse an effort the operator declared, and the symptom turns up later as an omitted parameter
  that reads as the model's own behaviour. Both surfaces now refuse it naming the leaf key in that
  surface's own spelling **and the index**, so the fix is deleting the one entry the message points at.
  (The starter's indexed spelling — `accepted-reasoning-efforts[1]=` — was already loud, for a different
  reason: Boot leaves that index unbound and `IndexedElementsBinder` refuses it and every index after
  it.) **#69 carries a narrow behaviour change on the starter for the same reason a key binding can:**
  `thinking-dialect` did not bind at all before, so a deployment that wrote it was silently running on
  the built-in row for that model, and it now runs on a replacing entry — which for a `claude-*` name
  means the two-flag form is what keeps the sampling suppression.

- **A declared entry is the whole row for its name, and three documents said otherwise.** No code
  behaviour changes here. Both operator guides and the CLI's shipped `default-config.yaml` told
  operators that what they leave out keeps today's behaviour — true only for a name the built-in table
  does not describe. `thinkingDialect` is the first key whose documented target is a name that
  **always** has a row (`claude-*`), and those rows carry a **suppression**, so
  `{claude-sonnet-5: {thinkingDialect: unknown}}` hands `supportsSamplingParameters` back at fail-open
  `true` and sends `temperature` to a model measured to refuse it — with no warning, because the
  suppression WARN fires only when the flag is `false`. `withDefaultsExtendedBy`'s javadoc already
  stated the rule; the surfaces did not. The three documents now print the **full** form and say why,
  and a test in each of the three modules pins the behaviour so it is chosen rather than discovered.
  The remaining general case — the same trap on the six older keys, and whether the surface should warn
  — is `L-8` in `docs/backlog/llm-config-surface-open-items.md`.

- **The declaration surface is eight keys and all eight bind on both surfaces**, which is the whole of
  #69: the refusal message became true because the surfaces caught up with it, not because the message
  got shorter. Two new tests keep it that way — one per surface module, each reflecting over
  `ModelCapabilityDeclaration.Builder` and asserting that surface carries a property of the same name.
  Neither can live in `aimon-core`, which cannot see either surface, and that blind spot is exactly what
  #69 was. `L-1` (the CLI-throws / starter-ignores asymmetry) is **widened by two keys and closed by
  none of this**.

- **Those two tests now check that a key's value arrives, not only that the key exists** (#82). As #69
  shipped them they stopped one step short of the only code written by hand for each key —
  `LlmClientFactory.declarationOf` and `ModelCapabilityProperties.toDeclaration()` — so a ninth key with
  a getter and a setter on both surfaces and no forwarding call would bind, say nothing, and never reach
  the declaration, with both tests green. Each now writes two distinct values per key, generated from
  the builder's setter types, through that surface's own forwarding, and compares the whole declaration
  that comes out. The two share one contract in a new unpublished module, `aimon-llm-capability-testkit`:
  the check still cannot live in `aimon-core`, but that never required two copies of it. Nothing an
  operator writes or sees changes; `declarationOf` became package-private so the CLI's test can call it.

### LLM: the reasoning stream is measured against both live APIs, and #43 is closed on evidence

- **#62's streaming path had never been run against a live API on either provider** (#71). Every test
  of it drove a hand-written event stream, which is green whatever the server actually sends — and a
  wrong event name there does not fail, it produces **an empty channel indistinguishable from a model
  that chose not to think**. Both halves are now measured — the event names counted off the raw SSE
  body, then the same request driven through the client by a test that skips without a key:

  | provider | request | what arrived |
  |---|---|---|
  | Anthropic | `claude-opus-5`, `thinkingMode: adaptive` + `thinkingDisplay: summarized`, effort `high` | `thinking_delta` × 34 and one `signature_delta` inside `content_block_delta` |
  | OpenAI | `gpt-5-mini`, `reasoningSummary: auto`, effort `high` | `response.reasoning_summary_text.delta` × 611 |

  Both reach the sink as `LlmStreamChunk.Kind.REASONING_DELTA`, and the deliberation is not inside the
  answer text. **The prompt is part of the measurement:** an easy question returns no deliberation at
  all even at `effort: high` with a display asked for, so both tests use a problem that earns it — a
  test that is flaky for that reason would be worse than no test.

- **`REASONING_DELTA` → `AssistantReasoningDelta` was the one hop nothing asserted.** Both ends were
  pinned and the middle was not: the provider mappers by fixtures, the cross-node codec and the REPL
  formatter by tests that *construct* the event by hand. A chunk that reached the executor and was
  dropped in its switch would have been green everywhere. Now pinned, including that the reasoning
  channel keeps its own chunk-index sequence rather than sharing the text one.

- **`gpt-5.x` tool calling: the fix is confirmed against the live API, and the original 400 still
  happens where the issue found it** (#43). The issue's own reproduction — a config carrying nothing
  but a key and `model("gpt-5.6-terra")`, a default `LlmModel`, a non-empty tool list — is **accepted**
  today. Forcing the same request back onto Chat Completions with `responsesApiEnabled(false)` returns
  the issue's sentence verbatim (`Function tools with reasoning_effort are not supported for
  gpt-5.6-terra in /v1/chat/completions`), with no `temperature` and no `reasoning_effort` sent — so
  the endpoint routing is what fixes it, not a change of parameters. Both are now tests.

- **The reasoning item really does round-trip, and the server really does read it.** A captured
  `[reasoning, function_call]` turn is replayed on turn two and accepted; the same turn with 40
  characters of `encrypted_content` overwritten is refused with *"The encrypted content for item rs_…
  could not be verified"*. Without that control, "the second call succeeded" would be equally
  satisfied by a client that dropped the item — which is not hypothetical: a turn carrying **no**
  reasoning item at all is also accepted.

- **A tool call does not imply a reasoning item, and that is a model decision rather than a defect.**
  Measured: `gpt-5.6-terra` asked for the weather with a tool available returns
  `output: [function_call]` and `reasoning_tokens: 0`. A turn that has to carry a reasoning item must
  earn the reasoning *and* require the tool.

- **One correction to #43's wording, not to the code.** The issue says these models reject sampling
  parameters "by the presence of the parameter, regardless of value". On `/v1/responses`,
  `gpt-5.6-terra` refuses `temperature: 0.0` and accepts `temperature: 1.0` — non-default values are
  what it refuses, which is what `InMemoryModelCapabilityRegistry`'s `gpt-5` row already said and why
  suppressing the parameter loses nothing on the wire.

- **No production code changed.** This entry is tests and records. The evidence, request by request,
  is in `docs/design/llm/reasoning-delta-stream.md` §12.4 and
  `docs/design/llm/openai-responses-path.md` §10; `RD-1` and `RD-2` in
  `docs/backlog/reasoning-delta-stream-open-items.md` record which of their caveats this discharges.

### LLM: a reasoning model's thinking is something a person can watch, and nothing else changes

- **A reasoning model can deliberate for tens of seconds before it emits a visible token, and AIMON
  showed nothing while it did** (#62) — a silence indistinguishable from a hang, on exactly the turns
  where the user most wants to know something is happening. Two independent gaps produced it and
  closing either alone would have left the feature inert, so both close here: the transport had no way
  to say "this text is deliberation, not answer", and nothing asked the provider for the text in the
  first place.

- **`LlmStreamChunk.Kind.REASONING_DELTA`**, with its own factory, its own `reasoningDelta` field and
  its own accessor. Not a reuse of `textDelta`: every existing caller that reads `getTextDelta()`
  without checking the kind would otherwise start reading deliberation, and the constructor now
  refuses a chunk carrying both, from either side.

- **`AssistantReasoningDelta` beside `AssistantTextDelta`**, carrying `delta` and `chunkIndex` on
  **its own** monotone sequence — sharing the text counter would punch holes in that event's
  documented ordering contract. It crosses a node boundary like its sibling, so a web UI on another
  node — precisely who wants to watch thinking — sees it too.

- **BREAKING, and source-breaking for any out-of-tree exhaustive consumer:
  `AgentExecutionEvent` is a `sealed` hierarchy and this is its sixteenth subtype.** A `switch` or an
  `instanceof` chain over the fifteen that compiled before will no longer compile, or will fall
  through to whatever it does with an unrecognized subtype. `docs/project/api-stability.md` §5 permits
  this at `0.x`; taken in one go rather than through an adapter or a deprecation window, which is this
  repository's stated habit there. In-tree the compiler caught the `permits` clause and one `switch`
  **expression**; a third catcher, `AgentExecutionEventTest`'s subtype count, went red on purpose.

- **The deliberation never becomes the answer, and that is a privacy invariant rather than a rendering
  one.** `ChunkAggregator` accumulates reasoning into a **second buffer** that `toLlmResponse()` does
  not read, because `peekText()` — the first one — is what the executor commits to the transcript as
  the assistant's message when an execution is cancelled mid-stream. Folding the two would have
  persisted the model's private reasoning as its public answer, and a transcript is not recoverable.
  Both mid-stream cancel arms are pinned by a test asserting the deliberation is nowhere in the
  session history, not merely absent from one message.

- **Under buffer pressure the relay now sacrifices thinking before answer text.**
  `SessionEventRelay`'s overflow policy grows from two ranks to three — reasoning, then text, then
  everything structural — and the rank of the *incoming* frame counts as well as that of the buffered
  one, so an incoming reasoning delta is dropped rather than displacing buffered answer text. Every
  row that existed before behaves exactly as it did. **A behaviour change worth knowing** for anyone
  reading `getDroppedEventCount()` or a remote event stream.

- **Both providers ask for the text, opt-in and off by default on both**, because forwarding without
  asking ships a channel that is always empty:

  ```yaml
  # aimon-cli — camelCase          # Spring Boot starter — kebab-case
  llm:                             aimon:
    anthropic:                       llm:
      thinkingDisplay: summarized      anthropic:
    openai:                              thinking-display: summarized
      reasoningSummary: auto           openai:
                                         reasoning-summary: auto
  ```

  (Two blocks side by side, not one: a deployment picks one provider, so it writes one of the two
  vendor sub-blocks.)

  Both go to a **vendor** namespace, by `model-capability-config-key.md` §2.7's first test, and the
  two asks are genuinely different things rather than one thing spelled twice: on OpenAI the reasoning
  itself is `encrypted_content` — ciphertext by design — so a *summary* is the only readable surrogate
  that exists, while Anthropic has no summary and gates the model's own thinking text with `display`.
  A neutral `llm.streamReasoning` umbrella would be **shared** by the same criterion and is
  deliberately not shipped; the reasoning and the trigger that would change it are `RD-4` in
  `docs/backlog/reasoning-delta-stream-open-items.md`.

- **Both asks are now measured against the live APIs, and one of them was wrong.**
  `thinkingDisplay` first carried two constants in this round, `summarized` and `updates`, and no
  release ever carried the second one. The server accepts exactly `{summarized, omitted}` and returns
  400 for anything else — the same 400 a deliberately bogus value gets, so the field is validated and
  the accepted spelling is confirmed rather than merely unrejected. **`updates` is gone, and no
  constant replaced it:** `omitted` is the server's own default, so writing it behaves exactly like
  leaving the key unset, and since this key's other half is what opens the streaming gate,
  `thinkingDisplay: omitted` would have meant "open the channel and put nothing in it". The wrong name
  came from `docs/design/llm/anthropic-thinking-traces.md` §8 F-7, which is corrected at the source.
  On the OpenAI side the measurement went the other way and **nothing changed**: `reasoning.summary`
  needs no `include` entry of its own — a request that asks for one is refused with the whole valid
  set enumerated, and none of the eight is a summary — so the reading previously inferred from an
  absent SDK constant is now what the server says. Reasoning:
  `docs/design/llm/reasoning-delta-stream.md` §12.2 and §12.3.

- **`aimon.llm.openai.*` / CLI `llm.openai` is a new namespace**, the slot `L-2` and
  `spring-boot-starter.md` §9.3 have held open since before #46. Its arrival makes the block refusals
  symmetric: the OpenAI branch refuses a populated `llm.anthropic` as it always did, and the Anthropic
  branch now refuses a populated `llm.openai`. An empty block of either kind still refuses nothing.

- **A deployment that writes neither key is unchanged, byte for byte** — verified on the serialised
  request params on both providers rather than asserted, plus at the event-stream altitude, plus by a
  whole-tree `checkAll` (10632 tests) in which the only failure was the subtype count above. **Three
  deliberate exceptions, all of them one WARN saying a key reached nothing:** `thinkingDisplay` under
  the shipped default `thinkingMode: off`; `thinkingDisplay` under `extended`, where the forwarding
  works but the word itself is not sent (the budgeted shape is not given a `display` sibling —
  unmeasured, and the deltas already arrive there); and `reasoningSummary` on a model routed to Chat
  Completions, which has no such parameter. Each is said once per process, because each is a property
  of the configuration rather than of the traffic. `thinkingDisplay` together with
  `reasoningEffort: none` is a fourth inert pair and is deliberately **not** warned about, for the
  reason `reasoningEffort: none` under `thinkingMode: off` is not: the operator asked for no
  reasoning, so there is none to display, and telling them to turn reasoning on would be advice in
  the wrong direction.

- **Anthropic's forwarding is gated on configuration, not on the arrival of the deltas**, and the
  distinction is not academic: on the budgeted dialect `thinking_delta` events arrive **today** and are
  swallowed, so "forward whatever arrives" would have turned a user-visible reasoning stream on for
  every existing `thinkingMode: extended` deployment without it asking. The trace round trip is
  untouched in either position — a thinking block still feeds its signed payload whether or not a
  person is watching.

- **On OpenAI both delta families are forwarded**, `response.reasoning_summary_text.delta` and
  `response.reasoning_text.delta`, under the one gate. Forwarding only the first would leave a model
  that emits raw reasoning text showing nothing to a deployment that asked to see reasoning. Neither
  becomes a `ReasoningTrace`: that payload is the `encrypted_content` the next request replays, and a
  summary is not a substitute for it.

- **The REPL prints it dim and marked.** A `[thinking]` marker opens each run — colour alone
  distinguishes nothing on a monochrome terminal, which is a supported mode — and the text streams
  inline like answer text does. Collapsing, toggling and a `/thinking` command stay out of scope.

  Design: [`reasoning-delta-stream.md`](docs/design/llm/streaming.md).
  Closes `anthropic-thinking-traces.md` §8 **F-4** and **F-7**, and `openai-responses-path.md` §7
  **F-5**. Open items: `docs/backlog/reasoning-delta-stream-open-items.md`.

### LLM: what a model accepts is now a fact the framework can look up, and gpt-5.x tool calling works

- **New provider-neutral SPI `at.aimon.core.llm.capability`** — `ModelCapabilities`,
  `ModelCapabilityRegistry` and `InMemoryModelCapabilityRegistry`. Six fields in all, three of them
  introduced here (`supportsSamplingParameters`, `supportsReasoningEffort`,
  `supportsToolsWithReasoning`), two by the Responses entry below
  (`supportsReasoningTraceRoundTrip`, `lowestReasoningEffort`) and one by the thinking-dialect entry
  that follows (`thinkingDialect`). Purely additive. It sits **beside**
  `ModelContextWindowRegistry` and `ModelPriceTable` rather than folding into either: three per-model
  facts, three reasons to change, and each consumer depends on exactly its own.

- **What it fixes.** Every `gpt-5.x` tool-calling turn — which is every agent turn — failed with HTTP
  400. Two independent causes, and fixing one surfaced the other. The client always called
  `.temperature(...)` because `OpenAIConfig.getTemperature()` defaulted to `0.0` and had no way to say
  "unset", and `gpt-5.x` rejects that value. Both decisions now come from the descriptor. There is no
  `model.startsWith("gpt-5")` anywhere in the request builder.

  **Corrected against the live API on 2026-09-09** (the first release to test rather than infer): two
  of the premises above, taken from the issue report, are wrong. Rejection is by **value**, not by
  presence — `temperature: 1.0` returns 200 on `gpt-5-nano` and `o4-mini`, only non-default values 400.
  And tools on Chat Completions work fine for these models with the effort simply omitted; the
  `reasoning_effort: "none"` workaround is not merely unreachable but **invalid**, since `none` is not
  an accepted value. Suppression stays — omitting yields the default anyway and spares every other
  value a 400 — but the remedy that used to send `none` now omits. See the probe table in
  `docs/design/llm/openai-model-capabilities.md` §11.

- **Fail open, and that has a consequence worth knowing.** A model no registry describes resolves to
  `ModelCapabilities.unknown()`, which is not "everything permitted" but **nothing the caller asked
  for is withheld, and nothing the caller did not ask for is invented** — a sampling value somebody
  set is sent, no reasoning effort is conjured up. The flip side: a deployment behind a gateway or Azure endpoint
  that **renames** its gpt-5 model (`model: prod-assistant`) is unknown to the built-in table and keeps
  hitting the 400. One line closes it programmatically — and, since #46, from configuration too (the
  entry after this one):

  ```java
  OpenAIConfig.builder().apiKey(key).model("prod-assistant")
          .modelCapabilityRegistry(InMemoryModelCapabilityRegistry.builderWithDefaults()
                  .register("prod-assistant", ModelCapabilities.builder()
                          .supportsSamplingParameters(false).supportsReasoningEffort(true)
                          .supportsToolsWithReasoning(false).build())
                  .build())
          .build();
  ```

  Both halves of that table — exact names and prefixes — match **ignoring case**, because the name an
  operator has is the one their portal shows: registering `prod-assistant` for a deployment configured
  as `Prod-Assistant` has to meet, or the one line that closes this gap silently does nothing.

- **The same escape hatch from configuration** (#46) — a **CLI** deployment in that state used to have no
  yaml key for this, which is why the entry above was programmatic-only; that was a config-surface
  decision left to its own issue rather than ridden in on a bug fix. It is decided: the CLI has the key,
  and so does the Spring Boot starter. The two surfaces keep their own spellings and do not mix:

  ```yaml
  # CLI (aimon.yaml) -- camelCase, like every other key in this file
  llm:
    provider: openai
    baseUrl: https://gateway.internal/v1
    model: prod-assistant
    modelCapabilities:
      prod-assistant:
        supportsSamplingParameters: false
  ```

  ```yaml
  # Spring Boot starter -- kebab-case, like every other aimon.* property
  aimon:
    llm:
      provider: openai
      model: prod-assistant
      model-capabilities:
        prod-assistant:
          supports-sampling-parameters: false
  ```

  Five flags are available under a model and **every one of them is optional**: what you leave out keeps
  `ModelCapabilities.unknown()`'s value, so the one-line form above is a complete answer to the 400 and
  does not quietly route the deployment anywhere new. The field names are the descriptor's own, spelled
  out — there is no second vocabulary for the same five facts, and the invariant that every built-in row
  can be transcribed into this surface is held by a test. Declarations **extend** the built-in table
  rather than replacing it, registered as exact entries, so the existing "exact beats every prefix" rule
  is what makes an operator's name win — for that one name: declaring `gpt-5` overrides that exact
  string and leaves `gpt-5-mini` on the built-in `gpt-5` prefix. There is deliberately no way to declare
  a prefix from configuration, because prefix precedence is registration order and a yaml file's line
  order is not a place to keep that. Values are case-insensitive on both surfaces, in the key as well as
  in `lowestReasoningEffort`.

  What is refused rather than ignored: an entry that declares nothing, a blank or space-padded name, two
  names differing only in case, two CLI keys that `${VAR}`-expand to the same name, an unusable
  `lowestReasoningEffort`, and a declaration under a provider that does not read it. An application that
  brings its own `LlmClient` bean reaches neither starter branch, so its declaration is neither refused
  nor read — it consumes it itself through the public
  `AimonProperties.modelCapabilityRegistry(properties.getLlm())`. One asymmetry is worth knowing before
  you rely on it — a **misspelled flag
  name** fails loudly on the CLI, whose mapper rejects unknown properties, and is **silent in the
  starter**, where Spring Boot ignores unknown properties by default; turning that off is a change to
  the whole `aimon.*` tree and not something this fix rides in on. A dotted model name needs bracket
  notation in the starter (`aimon.llm.model-capabilities[gpt-5.7-x]...`); without brackets the entry does
  not arrive at all.

  The other two knobs on this path — `responsesApiEnabled` and the sampling parameters themselves — are
  still programmatic only.

- **The built-in table is five rows** — `gpt-5-chat` (unchanged behaviour), `gpt-5`, then `o1` / `o3` /
  `o4`. The o-series rows were **withheld in the first cut and added on 2026-09-09 once measured**: the
  belief that they reject `temperature` was unverified, and a wrong row is a *silent* sampling change
  while no row leaves those users exactly where they are. The probes settled it — `o3-mini` and
  `o4-mini` reject `0.0`, accept `1.0`, accept tools with no effort, and reject effort `none`. They were
  **not** routed to `/v1/responses` in that cut, because reasoning-item replay had not been measured for
  them, and asserting a round trip nobody has seen is how the `gpt-5` row came out wrong the first time
  — see the round-8 entry below, which measured it and flipped the flag for eight names. The same probes
  fixed their `lowestReasoningEffort` at `LOW` — `o4-mini` rejects `minimal`, so the neutral `MINIMAL`
  has no wire value there either.

- **`ModelCapabilities.lowestReasoningEffort()` — which rungs, as opposed to whether the knob exists.**
  `supportsReasoningEffort()` says the model takes a reasoning-effort parameter; this says where its
  ladder starts, because the two OpenAI families disagree (`gpt-5.x` starts at `minimal`, the o-series
  at `low`). A requested rung below the floor is **omitted and reported**, never raised to meet it
  — a clamp upward is a request the operator did not make, and it would arrive silently. The default
  and `unknown()` value is `MINIMAL`, so the only rung ever withheld from a model no registry describes
  is `NONE`, which no OpenAI ladder measured to date except `gpt-5.6-terra`'s has at all. The rule lives
  in one place and both endpoints ask it; the *tools* clamp stays Chat-only, because that one really is
  a property of the request surface.

- **Breaking: `OpenAIConfig.getTemperature()` returns `Optional<Double>`, not `double`.** A published
  module (`at.aimon.core.llms.openai`), and — like the entries below — not a rename, so there is no row
  in [`rename-maps.md`](docs/migration/rename-maps.md). Per
  [`api-stability.md`](docs/project/api-stability.md) §1 a breaking change cannot ship as a `0.2.x`
  patch: **this forces the next release to be a minor bump.** The break is a compile error, which is
  the point — nothing changes quietly.

  | Was | Is |
  |---|---|
  | `double t = config.getTemperature();` | `config.getTemperature().orElse(0.0)` |

  The nullable shape is not cosmetic: it is what lets the client tell "somebody asked for `0.0`" from
  "nobody asked" — which decides both whether the parameter is sent at all (see the entry below) and
  whether suppressing it deserves a `WARN`. Keeping `0.0` as the builder seed makes those two states
  the same one. `OpenAIConfig` also gains unset-by-default
  `topP` / `presencePenalty` / `frequencyPenalty` / `reasoningEffort` and a `modelCapabilityRegistry`.

- **Additive: `LlmModel.getReasoningEffort()`** and the neutral `at.aimon.core.llm.ReasoningEffort`
  (`NONE`/`MINIMAL`/`LOW`/`MEDIUM`/`HIGH` — the common subset that survives translation to a second
  provider, not one vendor's ladder; the constants are declared in ascending order, and that ordering
  is now load-bearing because `lowestReasoningEffort` compares against it). Not yet readable from agent
  frontmatter or CLI yaml, on purpose: `AnthropicLlmClient` still ignores the field silently, so a key
  for it would do nothing on one of the two shipped providers. Note that the earlier justification for
  withholding the key — *"a non-`NONE` effort is clamped on every tool-calling turn anyway"* — stopped
  being true when the 2026-09-09 probes set `supportsToolsWithReasoning` to `true` on every shipped
  row; nothing is clamped now.

- **Suppression is reported, not silent.** A value that somebody set and that the model will not take
  is logged once per distinct parameter/value/model at `WARN`, bounded at 32 entries, the same shape
  `AnthropicLlmClient` already uses for the penalties it drops. Every suppressible value is now one
  somebody set, so an unconfigured request is silent by construction rather than by a special case.
  Note the wording says only that a value
  "is set on this request": a subagent turn carries a temperature from `SubagentLlmDefaults` rather
  than from an operator, and nothing at that point can tell the two apart.

- **Breaking: an unset sampling parameter is no longer sent at all.** Issue
  [#43](https://github.com/kangwoo/aimon/issues/43)'s rule — *sampling parameters are sent only when
  the caller explicitly set them* — now holds without exception. **Before:** a default-configured
  `gpt-4o` put `temperature: 0.0` on every request, because the client substituted a fallback nobody
  had asked for. **After:** nothing is sent and OpenAI's server default (`1.0`) applies, so agent
  output is **less deterministic**. **Affected:** anyone who never set a temperature explicitly — in
  practice, main-agent turns of agents whose frontmatter has no `model.temperature`. Subagent turns
  are unaffected (`SubagentLlmDefaults` always sets one), and so is any agent that names one.
  **Remedy, one line:** set the old value explicitly — `OpenAIConfig.builder()...temperature(0.0)`
  for an application that assembles its own config, or `model: { temperature: 0.0 }` in the agent's
  frontmatter for a CLI or Spring-starter deployment, since neither of those configuration surfaces
  has a temperature key of its own. `OpenAIConfig.DEFAULT_TEMPERATURE` is gone rather than kept as a
  constant nobody applies.

- **Breaking: `OpenAIConfig` has no default model.** Issue
  [#45](https://github.com/kangwoo/aimon/issues/45). **Before:** `DEFAULT_MODEL = "gpt-4"`, so a
  config that named no model silently talked to a long-superseded one. **After:** `build()` rejects a
  config with no model, and both assembly paths fail at startup naming the key they own — the CLI
  with a `ConfigurationException` naming the yaml `model:`, the starter naming `aimon.llm.model`.
  **Affected:** anyone relying on the default. **Remedy:** name the model. `AnthropicConfig` keeps
  its default (`claude-sonnet-4-20250514` is current, and #45 names OpenAI only).

- **Breaking: `getProviderName()` is the vendor alone; the effective model has its own accessor.**
  Issue [#45](https://github.com/kangwoo/aimon/issues/45). The method takes no arguments, so it could
  never see the per-request model an `LlmModel` names — and per-agent model selection makes that
  override the normal case, so logs, traces and metering reported a model that was never called.
  **Before:** `"OpenAI (gpt-4o)"` / `"Anthropic (claude-…)"`. **After:** `"OpenAI"` /
  `"Anthropic"`, plus a new additive `default Optional<String> LlmClient.getDefaultModelName()`
  (existing implementations and test doubles need no change; the five decorators forward it).
  **Affected:** anything keyed on the old string. Three observable consequences — an out-of-tree
  `LlmUsageRecorder` sees its `provider` label lose the model **and** its `model` label start being
  populated where it was `null`; trace spans are named `llm:<model>` rather than
  `llm:<provider> (<model>)`; the REPL's "LLM Provider:" line is unchanged, because it now composes
  the two. **Remedy:** read the model from the request's `LlmModel`, falling back to
  `getDefaultModelName()`.

- **Fixed: `OrcaAgentExecutor.toString()` names the model again.** Debug output only, and the one
  call site where the vendor-only provider name is strictly less useful than the composite it
  replaced: it read `OrcaAgentExecutor{provider='OpenAI'}`, and now reads
  `OrcaAgentExecutor{provider='OpenAI', model='gpt-4o'}`, composed from `getDefaultModelName()`. The
  `model` segment is omitted rather than filled in when a client reports no default.

- **A capability registry that returns `null` no longer takes the request down with it.** An
  implementation overriding the `default resolve()` to return `null` broke its own never-null
  contract and NPE'd inside the request builder — which on the streaming path runs *before* the
  try-with-resources, so it escaped both the exception mapper and the cancellation classification.
  It now degrades to `unknown()` and is reported once, beside the existing throwing-registry case.

- **One log-only side effect of the upgrade.** `AgentDefinitionVersion.canonicalForm` enumerates every
  `LlmModel` field, so it gained a `model.reasoningEffort` line — which changes **every** agent's
  digest once. A cron task scheduled before the upgrade logs "definition changed" the first time it
  fires afterwards. `AgentDefinitionVersion` is a change detector and not a gate; nothing refuses to
  run on a mismatch.

- **Behaviour change: eight o-series model names now use `/v1/responses`, so their reasoning survives a
  tool call.** Measured on 2026-09-09, which is the whole point — the `false` those rows carried was
  never a measurement, it was the placeholder for *nobody has looked*. `o4-mini`, `o3-mini`, `o3` and
  `o1` each accept a replayed reasoning item (HTTP 200, turn completed), and a control that corrupts the
  encrypted payload earns a 400, so the server **consumes** the item rather than tolerating it. Affected
  names, alias and served snapshot alike: `o1`, `o1-2024-12-17`, `o3`, `o3-2025-04-16`, `o3-mini`,
  `o3-mini-2025-01-31`, `o4-mini`, `o4-mini-2025-04-16`.

  **The flag flipped per measured name, not per prefix.** `o1-pro` and `o4-mini-deep-research` sit under
  the same prefix rows and were never called, so they keep `false`, keep going to Chat Completions, and
  are byte-identical to before; so is any future `o1*` / `o3*` / `o4*` name. The table under-delivers a
  capability until somebody measures the name, rather than asserting a wire change nobody has seen.
  **One trap comes with that shape:** `builderWithDefaults().registerPrefix("o1", …)` no longer reaches
  `o1` or `o1-2024-12-17`, because a built-in exact row beats every prefix; override those names with
  `register("o1", …)` instead. Reverting per deployment is `responsesApiEnabled(false)`; per name it is
  a `register(...)` row with the flag off.

  Landing with it: the first **live streaming** probe of `/v1/responses` (all five names stream cleanly
  and `OpenAIResponsesStreamingMapper` needed no change); two **corrected reasons** that were false
  rather than merely stale — an effort-ladder enumeration is endpoint-scoped as well as model-scoped, so
  the `xhigh` quote above was a Chat reply read as a model's ladder, and `NONE` is *not* a rung no OpenAI
  ladder has, because `gpt-5.6-terra` accepts it on both endpoints. Neither correction moves a default or
  an assertion. And one **known defect, recorded and deliberately unfixed**: terra rejects `minimal`
  while the `gpt-5` row it resolves to declares that as its floor, so a programmatically configured
  `MINIMAL` on that model is a 400 — unreachable from configuration today, unfixable in the current table
  without breaking the `gpt-5` prefix override the class documents, and tracked as L-1 in
  [`openai-model-capabilities-open-items.md`](docs/backlog/openai-model-capabilities-open-items.md).
  Full measurement, controls and decision: [`openai-model-capabilities.md`](docs/design/llm/model-capabilities.md) §13.

### LLM: the Anthropic thinking dialect is a per-model fact now, not a name the operator has to know

- **What it fixes.** Anthropic has two mutually exclusive thinking request shapes, availability is per
  model, and sending the wrong one is an HTTP 400 rather than a degraded answer:

  ```jsonc
  { "thinking": { "type": "enabled", "budget_tokens": 10000 } }                    // budgeted
  { "thinking": { "type": "adaptive" }, "output_config": { "effort": "high" } }    // adaptive
  ```

  Which one reached the wire was decided entirely by `AnthropicConfig.thinkingMode`, **named by the
  operator**. Nothing in the request builder branched on the model, so an operator had to know a
  per-model fact the framework could look up, getting it wrong cost a turn, and there was no value of
  the setting meaning *"whatever this model speaks"* — so the knob could not be set once for a
  deployment running more than one Claude model.

- **The sixth capability field, and why a third value was the whole answer.**
  `ModelCapabilities.thinkingDialect()` returns the new
  `at.aimon.core.llm.capability.ThinkingDialect { UNKNOWN, BUDGETED, ADAPTIVE }`, seeded at `UNKNOWN`
  in the builder beside the five existing fail-open literals. Two previous rounds recorded this axis as
  unmodellable, and the reason they gave was correct for the shape they assumed: both real dialects are
  a 400 on the model that speaks the other, so neither can be the default for a model nobody has
  described. **`UNKNOWN` is not a third dialect** — it is the absence of the fact, *this table cannot
  answer, so do not act on it*, which is exactly the behaviour every model had before the field
  existed. A model no row describes keeps its request **byte for byte**, and a test asserts that
  against the literal body the parent commit produced.

- **Where the rows come from.** The six `claude-*` prefix rows already in the built-in table
  (`claude-fable-5`, `claude-opus-5`, `claude-opus-4-7`, `claude-opus-4-8`, `claude-sonnet-5`, and the
  documentation-derived `claude-mythos`) now state `ADAPTIVE`, read off the vendor's own per-model
  thinking table. That is **documentation, not measurement** — no call was made for this change — and
  it is the same standing this table's Mythos row already had. No row states `BUDGETED`: the Claude
  models that speak that dialect accept the sampling parameters, so nothing in the table needs a row
  for them, and they stay `UNKNOWN` and unchanged.

- **`AnthropicThinkingMode.AUTO`** — use the model's dialect when the table knows it, send nothing when
  it does not. **The default stays `OFF`.** Flipping it would turn thinking on, and bill for it, in
  every Anthropic deployment that upgrades without reading this file; that is its own change with its
  own entry. `AUTO` against a model the registry cannot name is the one case here that sends nothing
  *and warns*: an operator asked the table a question it could not answer, and the warning says
  explicitly that it is the request parameter that is absent rather than the thinking — several current
  models think by default whatever the request says.

- **A mode that contradicts a known dialect is translated, not sent and not refused.** The request goes
  out in the dialect the model speaks, carrying the same intent, and the substitution is reported at
  `WARN` once per signature. This does **not** contradict the repository's standing "omitted and
  reported, never raised to meet it" rule for `lowestReasoningEffort`: there, omitting leaves the
  server's own default in force and the call succeeds; here, honouring the operator literally is a
  guaranteed failed turn and omitting throws away the thinking they asked for. The translation itself
  is free, because the neutral `ReasoningEffort` is the intent both dialects are spellings of. One
  corner is lossy and gets one warning naming both numbers: an explicit `thinkingBudgetTokens` against
  an adaptive-only model has no counterpart there, so it becomes the nearest rung.

- **Nothing changes for a deployment that does not set `AUTO`** unless it is already pointing a
  contradicting `thinkingMode` at a described `claude-*` model — in which case a turn that used to fail
  with a non-retryable `LlmInvalidRequestException` now succeeds with a warning. Every other request is
  byte-identical, `thinkingMode`'s default included.

- **Declarable, and programmatically only for now.** `ModelCapabilityDeclaration` carries the sixth
  flag, so a registry row can be overridden by name — including back to `UNKNOWN`, which is a real
  statement here meaning *do not act on any built-in row for this name*. Neither the CLI's
  `llm.modelCapabilities` nor the starter's `aimon.llm.model-capabilities` gains a key for it; a
  configuration surface for the dialect is not part of this change. (Those two surfaces expose six keys
  after the entry above, which added the second way of writing a model's reasoning ladder — the dialect
  is still not among them.)

  Design and the full mode × dialect table, one test per row:
  [`reasoning-model-enablement.md`](docs/design/llm/anthropic-thinking.md) §3.

### LLM: how hard a model should think is reachable from configuration, and one model's ladder has a hole in it

- **One key on all three surfaces** (#61). `ReasoningEffort` was settable only from Java, so a
  deployment assembled from configuration could not ask a reasoning model to think harder or less.
  Unlike the three keys in the entry below it goes to the **shared** namespace, and by the same
  criterion (`model-capability-config-key.md` §2.7): the name is the neutral SPI type's own
  (`at.aimon.core.llm.ReasoningEffort`) and "how much deliberation should this call spend" means the
  same thing of either vendor, so both of that criterion's tests answer "no". Both provider branches
  read it, which is what makes a shared key honest rather than merely defensible.

  ```yaml
  # aimon-cli — camelCase       # starter — kebab-case          # agent definition frontmatter
  llm:                          aimon:                          model:
    reasoningEffort: medium       llm:                            name: gpt-5.1
                                    reasoning-effort: medium      reasoningEffort: high
  ```

  All three accept any casing. A bad value fails loudly on all three — the CLI with a
  `ConfigurationException`, the starter with a bind failure naming the property, the frontmatter with
  an `AgentDefinitionParseException` naming the key and every accepted spelling. A misspelled *key
  name* is loud on the CLI and in the frontmatter's own block and **silent in the starter**, which is
  `L-1` in `docs/backlog/llm-config-surface-open-items.md`, widened by one key and closed by none of
  this.

- **`AnthropicConfig` gains `reasoningEffort`, with the `LlmModel`-first precedence OpenAI already
  had.** Without it the shared key would have reached one provider and been dropped by the other —
  a key that means the same thing on both had to resolve the same way on both. The precedence is
  pinned by a test on each provider, written alike so the pair reads as one claim.

- **A deployment that writes none of these is unchanged, byte for byte** — every setter is called
  only when its key was written. **One deliberate exception:** a deployment that already sets an
  effort while Anthropic's `thinkingMode` is at its shipped default `OFF` now gets a WARN, once per
  process, saying the effort reaches nothing and naming the mode that would act on it. That state is
  "configured and never read", which this repository refuses to leave silent. `reasoningEffort: none`
  under `OFF` is **not** warned about — both mean "send no thinking parameter", so that pair is
  consistent rather than inert.

- **Breaking, in a published `0.x` SPI: `ModelCapabilities.lowestReasoningEffort()` is gone**,
  replaced by `Set<ReasoningEffort> acceptedReasoningEfforts()`. Taken in one go rather than through
  a deprecated adapter, which is `docs/project/api-stability.md` §5's stated habit for `0.x`. An
  out-of-tree caller reading the floor **fails to compile**, and that is the outcome to want: the
  expression a floor invites — `effort.compareTo(floor) >= 0` — is exactly the one that put
  `"effort":"minimal"` on `gpt-5.6-terra`'s wire.

  The **input** side is unchanged. `Builder.lowestReasoningEffort(X)` stays as shorthand for "the
  ladder starts at X and runs to the top", every built-in row without a hole still uses it, and both
  configuration keys keep their names — renaming `lowest-reasoning-effort` would have made every
  deployment that declared it lose the declaration in silence, which is the failure mode of the
  backlog item above.

- **Why a set.** `gpt-5.6-terra` resolves to the `gpt-5` prefix row, whose ladder starts at `minimal`
  — and terra **rejects** `minimal` while **accepting** `none` (measured 2026-09-09). No floor
  describes a ladder with a gap in the middle: `NONE` sends `minimal` and 400s, `MINIMAL` 400s and
  misdescribes, `LOW` avoids the 400 by writing down something untrue about the model. So terra gets
  an exact row of its own, `{none, low, medium, high}` — the four rungs the neutral vocabulary has;
  the model also takes `xhigh` and `max`, which `ReasoningEffort` deliberately does not carry.

- **That exact row narrows a promise, and the narrowing is the interesting part.**
  `builderWithDefaults().registerPrefix("gpt-5", …)` now reaches `gpt-5-mini`, `gpt-5-nano` and every
  future `gpt-5*` name **but not `gpt-5.6-terra`** — the same shadowing the eight built-in o-series
  exact rows already produce for `o1` and `o1-2024-12-17`, with the same remedy:
  `register("gpt-5.6-terra", …)`, or a configured declaration for that name, displaces the built-in
  row. The stronger promise ("every `gpt-5*` name, always") existed only to keep one javadoc example
  tidy, and it was costing a shipped HTTP 400.

- **A configuration surface for the gap.** `acceptedReasoningEfforts` joins `lowestReasoningEffort`
  on both `modelCapabilities` surfaces — `[none, low, medium, high]` in the CLI's yaml,
  `accepted-reasoning-efforts=none,low,medium,high` in the starter — because an operator whose
  gateway renames terra needs to be able to say what this table says. Writing both keys for one model
  fails at startup naming both and which to keep; an empty list is refused rather than treated as
  undeclared.

- **The divergence signature changed**, since "below" is provably not the reason any more:
  `reasoningEffortBelowLadder=` → `reasoningEffortOffLadder=`, and the message now prints the rungs
  the model does accept instead of the one it starts at. It is internal apart from the log text.

  Design: [`reasoning-effort-config-surface.md`](docs/design/llm/request-parameters.md).
  Closes `L-1` in `docs/backlog/openai-model-capabilities-open-items.md`.

### LLM: Anthropic's thinking settings are reachable from configuration, under a vendor namespace

- **Three keys on both surfaces** (#54). `AnthropicConfig`'s `thinkingMode`, `thinkingBudgetTokens`
  and `replayThinkingBlocks` were programmatic-only, so a deployment assembled from configuration
  could not choose a dialect, set a budget, or turn replay off. Each surface keeps its own notation
  and the two do not mix:

  ```yaml
  # aimon-cli — camelCase                    # aimon-spring-boot-starter — kebab-case
  llm:                                       aimon:
    provider: anthropic                        llm:
    anthropic:                                   anthropic:
      thinkingMode: extended                       thinking-mode: extended
      thinkingBudgetTokens: 4000                   thinking-budget-tokens: 4000
      replayThinkingBlocks: true                   replay-thinking-blocks: true
  ```

- **A deployment that sets nothing is unchanged, byte for byte.** Every setter is called only when
  its key was written, so the vendor defaults — mode `OFF`, no budget, replay on — stand untouched.
  Capture and replay were already unconditional, so an always-on thinking model keeps the benefit of
  the previous entry with nothing configured; what these keys add is *tuning*.

- **They went to `aimon.llm.anthropic.*` / `llm.anthropic.*`, not beside the shared keys — which
  contradicts what #54's own body proposed.** The issue drafted `llm.thinkingMode` /
  `aimon.llm.thinking-mode` and then, two paragraphs later, called `thinkingMode` *"the first key
  whose name carries a vendor concept"* and named itself the trigger for the criterion that decides
  this. The criterion (`model-capability-config-key.md` §2.7) sends a key to a vendor namespace when
  its **name** carries a vendor concept or its **meaning** differs per vendor, and all three fail the
  first test: "thinking" is Anthropic's word for what this codebase calls `ReasoningEffort` /
  `ReasoningTrace`, `budget_tokens` is a literal request-body field, and a "thinking block" is a
  signed content block on that wire. Implementing the draft would have put the first vendor-named key
  into the shared namespace on the first occasion the criterion applied, which makes the criterion
  unfalsifiable. This is its second application and its first split; `B-21` in
  `docs/backlog/spring-boot-starter-open-items.md` records both.

- **A budget is `extended`'s, not an independent knob.** Written with `auto`, `adaptive` or the
  default `off` it fails at startup naming the block, rather than being silently dropped — the rule is
  `AnthropicConfig`'s and the surfaces only add the key path. The likeliest mistake is writing a
  budget with no mode at all, where the mode is `off` and the number would reach nothing. A budget is
  still floored at 1024 and clamped below `max_tokens`, which is 4096 when the agent definition sets
  no `model.maxTokens` (the CLI's bundled definitions set 40000) — so there `thinkingBudgetTokens: 8000`
  goes out as 4095 with a WARN, and raising that ceiling is the agent definition's `model.maxTokens`.

- **An anthropic block under another provider fails at startup**, from inside the branch that runs.
  A subtree named after one vendor leaves no ambiguity about whose it is. Deployments where no branch
  runs — `provider=none`, or an application supplying its own `LlmClient` — are untouched, for the
  reason `requireApiKey` gives: outside a running branch a check turns valid configuration into a
  boot failure. Backlog `L-3` counts three keys more; `L-1` (a misspelled starter key is silent, while
  the CLI's mapper throws) is widened by three keys and closed by none of this.

- **`thinkingMode` binds the vendor enum on the CLI and a `String` in the starter**, and that
  asymmetry is load-bearing rather than an oversight: `aimon-llm-anthropic` is `compileOnly` in the
  starter, and Spring's binder calls `getDeclaredMethods()` on every bean it binds, so a vendor-typed
  accessor would be a raw `NoClassDefFoundError` the first time somebody wrote one of these keys on an
  OpenAI-only classpath. The starter folds the string over `AnthropicThinkingMode.values()` inside the
  guarded slice, so the two surfaces cannot come to accept different spellings. Both accept all four
  values in any case. **In the starter, quote `off`** — YAML reads it unquoted as a boolean, and the
  failure message says so.

  Design: [`anthropic-thinking-config-surface.md`](docs/design/llm/configuration-surface.md).

### LLM: Anthropic's thinking blocks now survive a tool call too

- **Verified against the real API, and one shipped claim was wrong.** The feature was built without a
  key, so its design carried a list of what fixtures could not establish. Those calls have now been made.
  **The load-bearing one holds: a `signature` this client parses and re-serialises through the SDK mapper
  is accepted by Anthropic's verifier** — which is the single property the whole round trip rests on, and
  the reason `AnthropicReasoningTraces` insists on the SDK's own mapper. That is established by a *pair* of
  live assertions, not by acceptance alone: a stripped turn is also accepted, so "the replay succeeded"
  would equally describe a client that silently dropped the block. The negative control is what settles it
  — a signature with **one character changed** is rejected with ``Invalid `signature` in `thinking` block``,
  so the verifier demonstrably reads it. `output_tokens_details.thinking_tokens`
  is real under exactly that name, both dialect rejections are word for word what `AnthropicThinkingMode`'s
  javadoc quotes, and the model/mode matrix matches the live model listing.

  **What was wrong:** `replayThinkingBlocks(false)` under `EXTENDED` was described as a pair that would be
  *rejected* on the second iteration of a tool loop, reasoned from two documented sentences. It is not —
  the request is accepted and the next turn still thinks; the vendor's graceful-degradation sentence is
  the one that governs. The warning stays, because the configuration does have a cost worth naming
  (thinking tokens billed every turn for reasoning discarded before the next), but it now names that cost
  instead of predicting a failure, and it fires for **both** dialects rather than only `EXTENDED`, since
  the cost does not pick one. Nothing about the round trip itself changed.

  **The verbatim rejection on Sonnet 5 / Opus 5 / Opus 4.7 / 4.8 / Fable / Mythos** is
  ``  `temperature` is deprecated for this model. `` So `temperature: 0.0` is rejected, and the sampling
  note below is right that any non-default value is — the word "deprecated" is about the value, not the
  key, which a later round measured by sending `1.0` and getting 200. `AnthropicThinkingMode.ADAPTIVE`
  was the one configuration that reached those models before the entry below fixed it, because asking for
  thinking is what suppressed the parameter.

  The live assertions are `AnthropicThinkingLiveTest`, gated on `ANTHROPIC_KEY` like the existing
  integration test, so a keyless build still skips rather than fails.

- **What it fixes.** `AnthropicLlmClient` dropped every `thinking` and `redacted_thinking` block it
  received (`convertResponse`, the line whose comment said "ignore other block types") and never sent one
  back, so the model re-derived its chain of thought on every ReAct iteration — worse answers, and
  thinking tokens billed again each turn, on exactly the multi-turn tool loops AIMON exists to run.
  `at.aimon.core.llm.ReasoningTrace` was built for this in the entry below and is already persisted end to
  end, so no core type changes shape: this provider now fills the list the OpenAI one fills.

- **Capture and replay are unconditional; only the request parameter is configured.** On Opus 5, Sonnet 5
  and the Fable/Mythos family thinking is **on by default**, so a client that gated its read path on a
  config flag would do nothing on the models the feature matters most for while every test stayed green.
  So blocks are read into traces always, stored traces are replayed unless you say otherwise, and only the
  `thinking` request parameter is a setting.

  **A thinking-off deployment is unchanged, structurally rather than by promise.** A model that is not
  thinking returns no blocks, so capture appends nothing; a transcript written before this change carries
  no Anthropic traces, so replay emits nothing; and with the default `thinkingMode = OFF` the request body
  is byte-identical to yesterday's, `temperature` included. A test asserts the serialised body, not the
  absence of a setter call.

- **Three new `AnthropicConfig` setters, programmatic only.**

  ```java
  AnthropicConfig.builder().apiKey(key).model("claude-sonnet-4-5")
          .thinkingMode(AnthropicThinkingMode.EXTENDED)   // default OFF; also ADAPTIVE
          .thinkingBudgetTokens(10_000)                   // optional, EXTENDED only, >= 1024
          .replayThinkingBlocks(true)                     // default true
          .maxTokens(16_000)
          .build();
  ```

  **There is no yaml or starter property for these yet**, deliberately and following the same precedent as
  the entry below: a config surface is its own issue rather than a rider on a behaviour fix. The
  consequence, stated rather than left implicit: **a CLI or starter deployment cannot turn thinking on
  until that lands** — though it still gets capture and replay for free on the always-on models, because
  that half is not configured.

- **Why the mode is three-valued and not a boolean.** Anthropic has two mutually exclusive thinking
  dialects, availability is per-model, and the wrong one is a 400 rather than a degraded response.
  `{"type":"enabled","budget_tokens":N}` is rejected by Opus 4.7/4.8/5, Sonnet 5 and the Fable/Mythos
  family; `{"type":"adaptive"}` is rejected by Sonnet 4.5, Opus 4.5, Haiku 4.5 and every earlier Claude 4 —
  including `AnthropicConfig`'s own default model. A boolean would have to guess which. The operator names
  the dialect instead, and **nothing in the request builder branches on a model name**, preserving the rule
  the entry below established. Deriving it from a per-model capability table would be better and is a
  separate round: `ModelCapabilities`'s five fields have nowhere to carry a two-valued mutually exclusive
  dialect axis, so "extend the registry" is a design round wearing a small name. The cost is honest — name
  the wrong mode and you get a 400 — and it is mitigated by the failure being non-retryable and therefore
  loud, by the default being `OFF`, and by both exact server messages being quoted in
  `AnthropicThinkingMode`'s javadoc so the error text leads to the one-line fix.

  **Superseded within this release**, by the thinking-dialect entry above — recorded rather than edited
  away, because both entries ship in one release and this bullet is the reason the newer one exists. The
  "separate round" it defers to is in these same notes: `ModelCapabilities` has a sixth field now,
  `thinkingDialect`, and the axis it "has nowhere to carry" turned out not to have to be two-valued.
  `AnthropicThinkingMode.AUTO` asks the table, and a named mode that contradicts a known dialect is
  translated rather than sent as a certain 400 — so **naming the wrong mode no longer costs a turn** on a
  model the table describes. Two things this bullet says do survive: the request builder still branches
  on **no model name** (it branches on the descriptor the registry resolved *for* that name, which is
  the whole point of the registry), and `OFF` is still the default.

- **`ReasoningEffort` maps onto a token budget, and two of the four numbers are made up.** Extended mode
  takes a budget, not a rung, so the mapping is a choice: `MINIMAL 1024 / LOW 2048 / MEDIUM 4096 /
  HIGH 16000`, with `NONE` meaning "send no `thinking` parameter at all". **`MINIMAL` and `HIGH` are the
  vendor's own published numbers** — the documented floor and the documented complex-task starting point;
  **`LOW` and `MEDIUM` are arbitrary**, chosen as doublings of the floor, and the design says so rather than
  dressing them up. What is not arbitrary and is pinned by tests: monotonicity, the 1024 floor, the
  `maxTokens - 1` clamp, and a loud give-up when no legal budget exists. **The clamp bites on
  `AnthropicConfig`'s default** — its `maxTokens` is 4096, so wherever the agent definition sets no
  `model.maxTokens` (the CLI's bundled definitions set 40000) `HIGH` clamps to 4095 and says so at WARN.
  In adaptive mode it is a ladder-to-ladder map onto `output_config.effort`, where the only loss is
  `MINIMAL` and `LOW` collapsing onto `low`.

- **`temperature` is omitted when thinking is on, never substituted.** Verified from the vendor docs rather
  than guessed, because the SDK javadoc says nothing about it: on thinking-capable models `temperature` and
  `top_k` are incompatible with thinking and `top_p` is accepted only between 0.95 and 1. So a request that
  carries a `thinking` parameter does not call the temperature setter at all — omission means never calling
  it, since a key left present with a null value is rejected the same way a value is — and `top_p` is sent
  only inside that window. Every omission goes through the existing `reportDivergence` at WARN, once per
  distinct value, because the observable outcome is a request that **succeeds with settings other than the
  ones configured**: no status code, and nothing else that would tell an operator.

  **A pre-existing, unrelated breakage this surfaces but does not fix.** The same vendor paragraph says that
  on Sonnet 5, Opus 5, Opus 4.7/4.8 and the Fable/Mythos family *any* non-default `temperature` returns 400
  on **every** request, thinking or not — so this client's unconditional `.temperature(0.0)` already blocks
  those models today. That is a model fact needing a per-model source of truth, i.e. the capability work
  above, and it is neither caused nor repaired by this change. Said plainly here so nobody infers that
  thinking support means those models now work. **The "non-default" qualifier in that sentence is right, and
  it was briefly overturned before being measured back** — see the Anthropic sampling entry below, which
  also fixes the breakage.

- **`redacted_thinking` gets no special case, on purpose.** Same slot, same anchor, same replay rule, no
  core-level discriminator: each block's own JSON carries its `type` and the SDK's union deserializer
  dispatches on it. Filtering capture on `block.type == "thinking"` alone is the vendor-documented way to
  break the multi-turn protocol, so the predicate is both kinds and a dedicated test pins the redacted case
  on the blocking and the streaming path.

- **Ordering is captured, not guessed — and the rule is not OpenAI's.** Anthropic puts text *between* the
  thinking block and the tool call on the ordinary `[thinking, text, tool_use]` shape, so OpenAI's "anchor
  to the first following tool call" rule would replay it as `[text, thinking, tool_use]`: a turn that no
  longer begins with a thinking block, which extended mode requires, and a rearranged consecutive sequence,
  which the API rejects. The rule here is *anchor to the first `tool_use` that follows, unless a `text`
  block intervenes first*. Both the blocking converter and the streaming mapper run the same function, which
  is the seam where the OpenAI round trip was nearly lost.

- **Streaming surfaces thinking and signature deltas.** `AnthropicStreamingMapper` reassembles the block
  from `thinking_delta` and `signature_delta` and hands the traces to the aggregator **before** the terminal
  chunk closes it. A block that streams no `thinking_delta` still yields a trace — on newer models the text
  is omitted by default and the signature is the load-bearing half — while a block that never receives a
  `signature_delta` is dropped with one warning rather than replayed unsigned, which would be a guaranteed
  rejection. Thinking text is **not** forwarded to the sink: showing a live thinking stream to a user is a
  different feature and needs a chunk kind `aimon-core` does not have.

- **`TokenUsage.reasoningTokens` is filled from `usage.output_tokens_details.thinking_tokens`.** SDK 2.13.0
  models neither `Usage` nor `MessageDeltaUsage` with that field, so it is read untyped from
  `_additionalProperties()` in one place, degrading to `0` for anything unrecognised and never throwing. It
  is reported and **not** priced and **not** added to `totalTokens`, because thinking tokens are billed as
  output tokens and are therefore already contained in `output_tokens`. The field name comes from the
  vendor docs and **has not been seen on a live response**; if it is wrong the counter reads zero and
  nothing else changes.

- **`AnthropicMessageConverter.convertMessages(List<Message>)` is deprecated**, delegating to a new
  three-argument overload that takes the provider name and a divergence reporter. The old one has no
  provider name to match a stored trace against, so it cannot tell one this client authored from one it must
  not send, and therefore replays none of them. It still compiles and still behaves exactly as it did.

- **`replayThinkingBlocks(false)` alongside `EXTENDED` is warned about at startup of the first request.**
  The two are documented as incompatible: extended mode requires the final assistant turn of a
  thinking-enabled request to begin with a thinking block, and that setting strips exactly that block, so a
  tool loop is expected to be rejected on its second iteration. The warning names `thinkingMode(OFF)` as the
  remedy rather than "turn replay back on" — the switch exists because replay can itself fail, so undoing it
  walks back into the other failure. It is a warning and **not** a constructor refusal, which is what the same
  config class does for a budget set outside `EXTENDED`, because the rule is read from documentation and
  another documented sentence (mid-turn conflicts *"degrade gracefully… the API doesn't error"*) contradicts
  it. A live call settles it; until then an unverified rule is not made un-overridable.

- **Two divergence registers, because "say it once" is right for a setting and wrong for the traffic.** The
  existing once-per-signature rule is justified by the thing it describes having been set once, in an agent
  definition. Four of the conditions this entry adds are not like that — a stream that loses its
  `signature_delta`, a stored payload this build cannot parse, a trace anchored to a tool use that is gone, a
  trace authored by another provider. Those are properties of the traffic, they can start midway through a
  process, and their signatures are constant, so once-only would have described the first occurrence and then
  gone quiet while every following turn lost its reasoning too. They are counted instead and reported on the
  **1st, 10th, 100th …** occurrence with the count in the line: one warning still means it happened once, and
  a line reading *occurrence 100* means the feature is off. Sampling and budget divergences are unchanged.

- **The omitted `temperature` is described differently depending on whose value it was.** `LlmModel` knows
  whether a call set one; `AnthropicConfig` cannot know whether anyone typed its own, and its default is
  `0.0`. Telling an operator who never touched sampling that *"temperature 0.0 is incompatible"* is a
  complaint about a configuration they did not write, so when no per-call temperature is present the message
  says that first. Two signatures, deduplicated separately.

- **What is not verified, and it is the thing the feature rests on.** This work was done with **no
  Anthropic API key**; every test is a fixture test and the suite runs without network. So nothing here
  shows that Anthropic's verifier accepts a replayed signature — only that this client does not change it:
  the decoded `signature` that leaves equals the one that arrived, and the surrounding object gains and
  loses no field, asserted as a parsed tree rather than by substring. The full list of what fixtures cannot
  establish, including the preserved-thinking prefix check that `replayThinkingBlocks(false)` exists to
  escape, is in `docs/design/llm/anthropic-thinking-traces.md` §9.

### LLM: `AnthropicLlmClient` can talk to the current Claude generation again

- **What it fixes.** `buildRequest` called `.temperature(...)` on every non-thinking request, filling it
  from `AnthropicConfig.getTemperature()` — a primitive `double` seeded at `0.0`, so "nobody configured a
  temperature" and "somebody configured 0.0" were the same state. Six of the eleven models this account
  can reach reject `temperature: 0.0`, and the default thinking mode is `OFF`, so **in its default
  configuration this client could not reach the current Claude generation at all** — Fable 5.1, Fable 5,
  Opus 5, Opus 4.8, Opus 4.7 and Sonnet 5, plus the Mythos family it cannot see. Both halves are fixed:
  the model fact comes from the capability registry, and the config stops inventing a value. There is no
  `model.startsWith("claude-")` anywhere in the request builder.

- **The registry is reused, not duplicated.** `at.aimon.core.llm.capability` was already vendor-neutral
  and already had the field this needed (`supportsSamplingParameters`), and the two sibling per-model
  registries in the same area already carry `claude-*` rows beside `gpt-*` ones. `withDefaults()` grows by
  six prefixes — `claude-fable-5` (which also covers `claude-fable-5-1`), `claude-opus-5`,
  `claude-opus-4-7`, `claude-opus-4-8`, `claude-sonnet-5`, and `claude-mythos`. No new type, no new field.
  `AnthropicConfig` takes a `modelCapabilityRegistry(...)` exactly as `OpenAIConfig` does.

  **One consequence of one table with two consumers:** a `claude-*` model name routed through an
  OpenAI-compatible gateway by `OpenAILlmClient` now resolves to these rows and has its sampling
  suppressed too. That is correct — the underlying model does refuse — but it arrives from a direction
  neither client's source shows, so the registry says so beside the rows.

- **Measured against the live API on 2026-09-09**, 58 calls with three controls, and **it corrects the
  Anthropic thinking entry above.** Rejection is by **value** for `temperature` — `1.0` returns 200 on all
  six, so the earlier "refused outright rather than compared against a default" is wrong and the original
  "any non-default value" reading was right — and by **presence** for `top_p`, where even `1.0` is a 400.
  No prior design distinguished the two. The negative control matters as much as the table: the identical
  body with no sampling parameter returns 200 on all six, so **omission cannot 400**, which is what makes
  suppression safe and fail-open the right posture for a model nothing describes. `"temperature": null` is
  a 400 on an accepting model too, so omission means never calling the setter — now measured rather than
  asserted. The five reachable models that **accept** all three are deliberately absent from the table;
  a `claude-opus-4` family prefix would have caught two of them and is what one test exists to prevent.

- **Breaking:** `AnthropicConfig.getTemperature()` returns `Optional<Double>` instead of `double`, and
  `DEFAULT_TEMPERATURE` is gone. The same change `OpenAIConfig` made in #43/#44, for the same reason —
  the provider guide forbids a provider inventing a sampling value, and of the values available to invent
  `0.0` was the measurably worst one. **A deployment that never configured a temperature changes on the
  wire**: it sent `0.0` and now sends nothing, so Anthropic's own default (`1.0`) applies and output is
  less deterministic. On the six refusing models that is moot — those deployments did not work. On the
  five accepting ones it is real, and the remedy is one line: set the temperature you want.

- **Suppression is reported, never silent.** Each dropped value goes through the existing
  `reportDivergence` at WARN, once per distinct value **and model**, naming both. A request nobody put a
  sampling value on says nothing, by construction rather than by a special case. The capability gate sits
  *outside* the older thinking rules, so a `top_p` inside the `[0.95, 1.0]` window that thinking allows is
  still dropped on a model that refuses `top_p` — the one live 400 a temperature-only fix would have left.

- **Unknown models still fail open**, and that is inherited from `ModelCapabilities.unknown()` rather than
  decided here: a model no registry describes keeps today's request shape. A gateway that renames a
  refusing model therefore still hits the 400 until somebody names it — which is what the config surface
  below is for.

- **Both configuration surfaces now reach the Anthropic branch.** `llm.modelCapabilities.<model>` (CLI,
  camelCase) and `aimon.llm.model-capabilities.<model>` (starter, kebab-case) are unchanged in spelling,
  keys and translation; what changes is that the two guards which **refused** them under
  `provider: anthropic` are deleted, because the sentence they carried ("only the OpenAI client consults
  the model capability registry") stopped being true. A configuration that failed fast now boots and
  works. That is what #46 kept the key in the shared `aimon.llm.*` namespace for.

- Design: `docs/design/llm/anthropic-sampling-capabilities.md`, whose §2 carries the probe table and §11
  the rows that were **not** measured — above all `claude-mythos`, which no account here can see and which
  ships as documentation-derived, labelled in the source beside it.

### LLM: a reasoning model's chain of thought now survives a tool call (OpenAI Responses API)

- **What it fixes, and why the phase-1 fix was not enough.** Phase 1 tried to make `gpt-5.x` usable
  with tools by sending `reasoning_effort: none` — a working request bought by turning off the thing
  the model was chosen for, and, as the 2026-09-09 probes later showed, not even a working one, since
  `none` is not an accepted value. That remedy is gone; the effort is now omitted instead. It also left a quieter cost: Chat Completions never returns reasoning items, so
  nothing carried across a tool call and the model re-derived its chain of thought on every ReAct
  iteration. Worse answers, and reasoning tokens billed again each time, on exactly the multi-turn
  tool loops AIMON exists to run. A model whose capabilities say its reasoning traces round-trip now
  goes to `/v1/responses`, where tools and reasoning coexist and the items can be replayed.

- **How the endpoint is chosen: per request, never by name.** `ModelCapabilities` gains a fourth
  flag, `supportsReasoningTraceRoundTrip()` — *does this model return reasoning traces a client
  should send back next turn* — defaulting to `false` in `unknown()`, so every model no registry
  describes keeps the request surface it has today. The built-in table sets it on the `gpt-5` prefix
  and leaves the non-reasoning `gpt-5-chat` variant alone. The decision is made from the
  **per-request** model name (`LlmModel.name(...)` overriding the config's), because a `gpt-4o`
  compaction call inside a `gpt-5.x` session is the ordinary case: that call goes to Chat while its
  session goes to Responses. There is still no `model.startsWith("gpt-5")` anywhere.

  The flag is deliberately not called `usesResponsesApi`: that would name one vendor's endpoint
  inside a provider-neutral type. Anthropic will read the same flag to mean "send the thinking
  blocks back", with no endpoint change at all.

- **New `at.aimon.core.llm.ReasoningTrace`, and `Message` gains an eighth field.** A trace carries
  three things: an opaque provider `payload`, the `providerName` that authored it, and an optional
  `toolUseId` anchoring it to the tool call it precedes. `aimon-core` performs exactly one operation
  on the payload — copy. `MessageArtifact` was examined first and rejected: its `path` and
  `fileName` are both required and would be lies for this content, and it is already consumed as a
  file reference, so a reasoning blob in that list would be offered to a user as a downloadable file.
  **The new field participates in `Message.equals`/`hashCode`/`toString`, and so does
  `LlmResponse`'s** — the same caveat the `TokenUsage` entry below carries, and for the same reason: a
  message or response carrying traces is no longer equal to one without, which can matter to a test
  that builds the expected value by hand (`Message.assistant(text, toolUses)`) and compares it against
  one an executor built from a Responses turn.

- **It lands in the persisted transcript, additively in both directions.** `JsonSessionSnapshotCodec`
  writes a `reasoning` array **only when non-empty**, so every document produced before this field
  existed is byte-identical to one produced now; a reader that has never heard of the key skips it,
  exactly as it already skips anything else it does not know. `FORMAT_VERSION` stays at **1** — the
  codec's existing argument applies unchanged, since bumping it would make every stored snapshot
  undecodable to buy nothing. The three `SessionRecordCodec` backends need no change: they store the
  transcript as an opaque string and cannot see the field.

- **`TokenUsage` gains a fourth field, `reasoningTokens`. Not source-breaking; visible in `equals`.**
  `of(int,int,int)` is retained and yields `0`; a four-argument overload is added; the constructor is
  private, so no caller constructs one directly. **But it participates in `equals`, `hashCode` and
  `toString`** — a usage carrying reasoning tokens is no longer equal to one without, which can
  matter to a test that compares usages built two different ways. **It is deliberately not priced:**
  reasoning tokens are a *subset* of the completion tokens rather than an addition to them (OpenAI
  reports them inside `output_tokens_details`), so `ModelPrice.costOf` has already billed them and
  adding them again would bill them twice. Recorders receive the whole object, so the field reaches
  every metering and tracing sink for free.

- **The cross-node wire carries it, and tolerates a node that does not.** `StatusSnapshotPayload`
  and `AgentExecutionEventPayload` write a new `reasoning` key and read it through a new
  `PayloadValues.asIntOrZero`. The other three token keys keep the strict accessor, because their
  absence really is a malformed payload; this one is read tolerantly because during a rolling
  upgrade a map written by an old node has no such key at all — and both decoders turn any exception
  into a dropped signal, so the strict accessor would discard the whole status update rather than
  report one counter as zero.

- **A gateway that implements only `/v1/chat/completions` can turn the new path off**, with
  `OpenAIConfig.responsesApiEnabled(false)`. **Say the asymmetry plainly:** the situation that needs
  the switch is fully yaml-creatable — `baseUrl` is a CLI key and a starter property, and any real
  `gpt-5*` name hits the built-in table — while the remedy is **Java-only**. That makes it different
  in kind from the other two programmatic-only knobs, which override things that already work; this
  is the one case in this change where a working yaml-configured deployment can break with no
  yaml-reachable fix. Setting it restores phase 1's behaviour exactly.

- **Redaction does not reach a reasoning payload, and that cannot be fixed.**
  `Message.mapText` is the documented single entry point for whole-message text rewriting, and the
  payload deliberately bypasses it: OpenAI's carrier is `encrypted_content` and Anthropic's is a
  `signature`, so rewriting one byte invalidates it and the provider rejects the replay. What is on
  offer is disclosure — stated on `mapText`, in the design doc and here — plus the off switch above.
  A deployment with a hard redaction requirement on everything leaving the process should set
  `responsesApiEnabled(false)` and accept phase 1's behaviour.

- **Transcripts grow.** An `encrypted_content` blob is far larger than the text of the turn, and
  every assistant turn in a reasoning session carries one. Capping or truncating it would break the
  round trip, which is the whole feature. Compaction sheds them — `MessageStripper` now drops traces
  unconditionally while keeping tool uses, so it can never leave a reasoning item whose following
  call is gone — and the switch removes them entirely. Nobody has measured what a 40-turn `gpt-5`
  tool loop does to a session row.

- **Token *estimation* under-counts on this path, deliberately.** `HeuristicTokenEstimator` and
  `TikTokenEstimator` count `0` for reasoning traces while `DefaultCompactionGuard` drives every
  threshold from the estimator rather than from provider usage, so the guard under-counts by roughly
  `reasoning_tokens`. The obvious fix is wrong: counting the base64 blob as text would over-count by
  an order of magnitude and force premature compaction, destroying the traces it was protecting. The
  blast radius is bounded — compaction drops the traces so the error resets, the context limits
  already reserve headroom, and the same estimator already omits tool *definitions*.

- **Also on this path:** Responses stop reasons (`status` + `incomplete_details.reason`, plus whether
  the output carried a tool call) map to real `StopReason` values instead of degrading to `UNKNOWN`;
  `call_id` is what `ToolUse.getId()` holds, because that is the id a `function_call_output` must
  match, and the item's own `id` is never invented on a replay; tool definitions are sent with
  `strict: false`, which is what the field's absence already means on Chat, because strict mode
  rejects schemas this repo explicitly exempts from its own strictness rule (every MCP tool, for one).

- **A provider error on this endpoint arrives as data, not as an SDK exception.** The SSE decoder
  throws only on a top-level `"error"` key, which neither `response.error` nor `response.failed` has,
  and a blocking 200 carrying `status: "failed"` is an ordinary return value. Left alone, the same
  server condition that yields a retryable exception on the Chat path would yield none here. The new
  code builds the exception the mapper would have produced and throws it from inside the client's
  existing cascade, so classification and the retry budget match the blocking path.

- **Chat Completions is unchanged**, and structurally so rather than by promise:
  `OpenAIMessageConverter` is not opened, and a message carrying reasoning traces produces a
  byte-identical Chat request to the same message without them.

- **Two follow-ups to the above, applied.** A tool call whose `arguments` are not JSON now raises the
  same `MessageConversionException` on the Responses blocking path that Chat Completions has always
  raised for the same bytes, instead of running the tool with an empty input map — user-visible, and
  the reason is that an empty map is a *different* answer, not a smaller one. A JSON **`null`** value
  is on the other side of that line and is not malformed at all: it means *absent*, so the key is
  dropped through `NullSafeMaps` and the turn completes, exactly as it does on Chat Completions. (It
  briefly did not: reading the arguments through `Map.copyOf`, which rejects a null value, failed the
  whole turn over an optional parameter a model had filled with `null` instead of omitting.) Streaming
  is unchanged and still degrades, because there `ChunkAggregator` owns those bytes for every provider.
  Separately,
  a streamed `response.completed` whose nested `status` is `failed` or `cancelled` now fails the call
  as the blocking path already did, instead of returning an empty success; no conforming provider
  sends that shape, so nobody in-tree can hit it.

- **Not started, by design: the Anthropic half.** `AnthropicLlmClient` still ignores
  `ThinkingBlock`/`RedactedThinkingBlock`, and `AnthropicStreamingMapper` still does not surface
  thinking deltas. The slot is designed to fit them — signature-carrying blocks round-trip byte-exact
  precisely because nothing in core reads the payload — and the work is recorded as a follow-up
  rather than half-built. Design:
  [`docs/design/llm/openai-responses-path.md`](docs/design/llm/openai-responses-path.md).

### Sessions: one unreadable inbox entry no longer costs the whole batch

- **`SessionInbox.collect` returns `CollectedBatch` instead of `List<InboundMessage>`.** A
  **breaking change** to a published SPI (`at.aimon.core.agent.session.inbox`), and — like the
  `getUserInput()` change below — not a rename, so there is no row in
  [`rename-maps.md`](docs/migration/rename-maps.md): the method resolves exactly as before with a
  different return type. Every implementation and call site is a compile error, which is the whole
  point; there is nothing that breaks quietly.

  | Was | Is |
  |---|---|
  | `List<InboundMessage> m = inbox.collect(id, LATER);` | `inbox.collect(id, LATER).getMessages()` |
  | — | `.getUnreadable()` is new: entries removed from the backend that this build could not decode |

  A `default` method keeping the old signature was considered and rejected: an implementation that
  was never updated would then report "nothing unreadable" without anyone having decided that.

- **What it fixes.** All three backends delete an entry from storage *before* the codec rebuilds it
  — Redis's collect script `XDEL`s inside Lua, Postgres commits its `DELETE … RETURNING`, MongoDB
  uses `findOneAndDelete`. One entry this build could not decode therefore took **every message that
  call collected** with it: gone from storage, delivered to nobody, and the submitters left waiting
  on turns no node would ever run. Reproduced on all three with real containers (a damaged
  `initiator.type` between two sound messages left 0 entries on Redis and Postgres and 1 on MongoDB,
  with the message *ahead* of the poison lost as well). The decode is now guarded **per entry**,
  catching `RuntimeException` — the boundary is the entry, not the exception type, because the value
  objects an envelope rebuilds signal a refusal with exceptions of their own.

- **A dropped entry is not silent.** It is logged at `WARN` naming the session and the backend's
  entry id (never the payload), and whatever remained legible of its address — `turnId`,
  `idempotencyKey`, as raw strings — rides back on the batch so `SessionRouter` fails the waiting
  submitter through the rail it already uses for a message it refused. Without that the caller
  learned nothing until the five-minute forward deadline. A new `TURN_RESULT` outcome `UNREADABLE`
  distinguishes "never attempted" from `FAILED`'s "attempted and threw"; a node one release behind
  reads it as `FAILED` rather than dropping the signal.

- **Not covered:** the dropped entry's bytes are gone. A dead-letter surface was considered and
  deferred — the reasoning, and the trigger that would reopen it, are in
  [`inbox.md`](docs/design/session/inbox.md) (formerly `inbox-collect-durability.md`).

### Sessions: a routed submission carries the input, not a rendering of it

- **`SubmitRequest.getUserInput()` and `InboundMessage.getUserInput()` return `UserInput` instead of
  `String`.** This is a **breaking change** to two published surfaces
  (`at.aimon.session.routing`, `at.aimon.core.agent.session.inbox`), and it closes a **capability**
  gap rather than a runtime one. `LiveSession` has taken a `UserInput` for some time, so an image or
  a document worked on whichever host held the handle; a submission routed through `SessionRouter`
  could not carry one at all, because the builder took only text. **Nothing was being dropped at
  runtime** — an application that scaled out found the call it had been making no longer compiled,
  which is a wall rather than a leak. What this adds is the ability to route such a turn, not the
  recovery of a value the framework used to discard.

  It is not a rename, so there is no row in
  [`rename-maps.md`](docs/migration/rename-maps.md): the name resolves exactly as before, with a
  different type. It is also the shape the rest of the codebase already had —
  `AgentExecutionRequest`, `SessionRewindPoint` and `RewoundTurn` all spell `getUserInput()` that
  way, and these two were the odd ones out.

  | Was | Is |
  |---|---|
  | `String s = request.getUserInput();` | `String s = request.getUserInput().asText();` |
  | `builder.userInput("hello")` | unchanged — the `String` overload stays, as sugar for `TextInput.of` |
  | — | `builder.userInput(image)` is new |

  No producer call site changes; the break falls on consumers, which is where the loss was.

- **The inbox wire gained a key rather than changing one.** `userInput` keeps its spelling *and its
  type*, now holding `asText()`; a non-text input additionally writes its encoding under
  `userInputEncoded`, and a plain-text one writes no sidecar at all — so a text submission is
  byte-for-byte the document the previous build wrote. Decode prefers the sidecar and falls back to
  wrapping the string. **No data migration and no rolling-upgrade coordination is needed**, in either
  direction; [`frozen-names.md`](docs/migration/frozen-names.md) records why the obvious tidy (making
  `userInput` hold the structured value) is the one thing that may not happen — an older node reading
  such an entry gets `""` from `JsonNode.asText()` and runs an empty turn, or, in MongoDB, cannot
  decode it at all.

  What an older node *does* get from a multimodal entry is the `asText()` rendering: a turn that says
  an image was attached rather than one that pretends nothing was. It cannot run the image either
  way, and the alternative — an entry it cannot decode — is a turn nobody runs.

- **An encoding this build cannot read degrades to the text beside it rather than refusing the
  entry.** The wire's forward direction — this build reading what a node one release ahead wrote,
  with a sixth `InputType` in it — costs far more than a refusal usually does, because all three
  backends remove an entry from storage *before* the codec runs (Redis `XDEL`s inside its collect
  script, Postgres commits its `DELETE … RETURNING`, MongoDB uses `findOneAndDelete`). A throw there
  does not reject one message; it destroys every message that call collected. `UserInputCodec`
  therefore exposes `decodeOrText`, which the three inbox codecs call: it falls back to the
  `asText()` rendering stored beside the encoding — the same thing an older node would run — and
  logs at `WARN` **naming the session**, because a silent fallback would be the very failure the
  structured encoding was added to remove, and a warning nobody can attribute to a session is one
  nobody can act on. `JsonSessionSnapshotCodec` still refuses the same failure — and refuses a
  narrower set of them than the inbox catches — and the asymmetry is documented where the decision is
  made: a rewind point has no string to fall back to and loses only a retry the user can re-issue.

  **The boundary is the field, not the kind of failure.** A decoder cannot distinguish a document
  from a newer build from a damaged one, so the rule is the one it can enforce: everything thrown
  while reading that one field degrades, and the rest of the envelope still refuses — a malformed
  `initiator` or an unknown `priority` says *damaged*, and the text beside them stands in for
  nothing. `UserInputCodec` also normalizes what the input value objects declare
  (`ImageInput`/`AudioInput` enforce a MIME prefix and signal with `IllegalArgumentException`) into
  its own exception, the way it always did for invalid base64, so the declared contract of `decode`
  is true for its strict caller as well — which incidentally stops one unreadable rewind point from
  failing the whole snapshot around it.

- **`IdempotencyEntry.inputHash` keeps `sha256(text)` for text turns.** That digest is written to the
  shared store and recomputed by whichever node a retry lands on, which during a rolling upgrade is
  as likely to be one that predates this change. Hashing the encoded form for text would have turned
  every legitimate cross-version retry into `IdempotencyConflictException` — "key reused with
  different input" — for as long as the two builds coexisted. Non-text turns hash over the encoding,
  where there is no earlier value to match.

- **`UserInputCodec` is new** (`at.aimon.core.subagent.task.codec`), lifted unchanged out of three
  private methods on `JsonSessionSnapshotCodec` so the inbox reuses the encoding rather than
  hand-mapping the five shapes a second time — the situation `SubmitOptionsCodec` was extracted to
  stop, one layer up. What made it a class is that those three were private, so no other module
  could call them at all.

  **The stored format is unchanged** — same field names, same type tags, same 32-level nesting
  bound — so every existing snapshot encodes and decodes as before. One thing about *reading* an old
  document did change, and it is the improvement described two bullets down rather than a
  regression: a rewind point whose input a value object refuses (an `image` carrying a `video/mp4`
  MIME type) used to take the whole snapshot down with it, and now drops only the point.

  Unlike its neighbour it takes no `ObjectMapper` (every leaf is a `String`, so no mapper
  configuration can reach the wire) and it offers a text form as well as a node form, which is what
  keeps the MongoDB inbox from acquiring a second representation the way it has one of
  `submitOptions`.

- **`AimonSessions.newRequest(SessionId, UserInput)` is new.** The starter is the scale-out shape,
  so it is where this most needed a route that is not `newRequest(id, "")` followed by
  `.userInput(image)`, which works and submits a turn whose text part is an empty string.

  Additive **for callers, not for implementors**: `AimonSessions` is a published interface and this
  is an abstract method with no `default`, so an application with its own implementation of the
  facade stops compiling until it adds one. That is allowed in a `0.x` minor and is named here rather
  than hidden behind the word "additive". No `default` was given deliberately — a default could only
  throw or flatten the input, and both are worse than a compiler error for a facade whose entire job
  is to fill in the fields a raw `SubmitRequest` leaves dangerous.

- The multi-node contract suite gained the scenario, so it runs over Redis, Postgres and MongoDB:
  what an image has to survive is each backend's own serialization, and no in-memory test can see
  that. Closes the second open item in
  [`interrupt-open-items.md`](docs/backlog/interrupt-open-items.md).

### Memory: the distributed backends leave, the SPI stays

- **`aimon-memory-postgres` and `aimon-memory-mongodb` are removed.** This is a **removal, not a
  migration**, and the distinction is the whole entry: distributed memory now lives in a separate
  service ([aimon-memory](https://github.com/kangwoo/aimon-memory)) whose schema is a different
  design keyed on `(workspace, observer, observed)`. **Nothing migrates the old `mem_*` tables or
  collections into it.** A deployment with data in either backend keeps running on `0.2.4`, or starts
  empty on the service — there is no path that carries the rows across, and the similar module names
  must not be read as one. What each removed piece was replaced *by*, rather than migrated *to*:

  | Removed | Replaced by |
  |---|---|
  | `PostgresDerivationQueueManager` (row-locked derivation queue) | `aimon-memory-worker`'s `WorkerLoop` and its Representation / Summary / Dream / Deletion consumers |
  | `KnowledgeStoreOutboxRelay` (outbox → embedding index) | pgvector natively — `Vectors`, `EmbeddingDimensionCheck`, `aimon-memory-embed` |
  | `Postgres`/`Mongo` `{Observation,Representation,Workspace}Store` | `aimon-memory-store` — Flyway plus twelve JDBC repositories |

  [`docs/project/api-stability.md`](docs/project/api-stability.md) §4.1 covers how this squares with
  the DDL freeze that section used to name these modules in: the freeze is a promise about a *live*
  surface — that stored names do not drift out from under stored data — and a surface that is gone
  has no data left to read out from under.

- **`aimon-memory-file` is merged into `aimon-core`** as `at.aimon.core.memory.file`, beside the
  `InMemory*Store`s it is the durable counterpart to. The classes keep their names and signatures, and
  **the JSONL format, the field names, the sidecar `<log>.lock` and the compaction temp-file swap are
  unchanged** — an existing log is read without conversion. Applications drop
  `implementation("at.aimon.core:aimon-memory-file")` and change the import prefix; the table is in
  [`docs/migration/rename-maps.md`](docs/migration/rename-maps.md). Not `at.aimon.core.memory.impl.file`:
  the memory domain has no `.impl` split today, `aimon-cli` still assembles these classes by name, and an
  `.impl` package with no ArchUnit rule behind it is a label rather than a boundary
  ([`pluggable-memory-backend.md`](docs/design/memory/pluggable-memory-backend.md) §4.2).

  One internal detail changed and nothing observable followed it: `MemoryJsonCodec` no longer registers
  Jackson's `JavaTimeModule`. It never used it — every timestamp is mapped by hand through
  `Instant.toString()` / `Instant.parse` and the mapper only ever handles `JsonNode` trees — and keeping
  it would have made `jackson-datatype-jsr310` a published dependency of `aimon-core` for nothing.

- **`aimon-memory-testkit` is now published** (`at.aimon.core:aimon-memory-testkit`), and joins the BOM
  automatically. The five-tier `PeerMemory` contract suite was deliberately unpublished, following
  `aimon-filesystem-testkit` and `aimon-session-testkit`. Those two describe contracts whose every
  implementation is in this repository, so an unpublished module reaches all of them. This one's
  subjects are `PeerMemory` backends, and after the removals above the implementation that most needs
  holding to the contract — `RemotePeerMemory`, in another repository — was the one implementation that
  could not run it. The other two testkits are unchanged.

- **The `PeerMemory` SPI now has an out-of-repository compile consumer**, which is a new obligation
  rather than a change: `aimon-memory-client` compiles against `at.aimon.core.memory.PeerMemory` and the
  five tier interfaces, so changing those signatures breaks a build this repository's own gate cannot
  see. [`api-stability.md`](docs/project/api-stability.md) §4.2 records the ordering that follows.

- Documentation: [`pluggable-memory-backend.md`](docs/design/memory/pluggable-memory-backend.md) is
  corrected where it predicted otherwise — §4.3 said the three backend modules would not change by a
  single line, and §8.1/§12 expected two in-tree adapter modules (`aimon-memory-honcho`,
  `aimon-memory-dyad`) that were never built. The design's actual claim — that the replacement seam is
  the five service tiers, not the store interfaces — is what the outcome confirms.

### Build, CI and the release gate

- **Three testkits no longer run their consumers' tests against library versions those consumers do not
  ship** (#91). `aimon-filesystem-testkit`, `aimon-session-testkit` and `aimon-llm-capability-testkit`
  governed the JUnit their main sources compile against with `api(platform(libs.spring.boot.dependencies))`,
  and `api` put Spring Boot's whole dependency management on every consumer's test classpath, where a
  managed version newer than the one a module ships wins. Across their seven consumers, 29 artifacts
  resolved under test to a version other than the shipped one, and that platform had moved 21 of them:
  the nine #87 added to `aimon-cli` (HikariCP 6.3.3 against the 5.1.0 it ships among them), the MongoDB
  driver 5.5.2 against 4.11.1 on `aimon-filesystem-gridfs` and `aimon-session-mongodb`, HikariCP on
  `aimon-session-postgres`, `reactor-core` on `aimon-session-redis`, and Caffeine and
  `error_prone_annotations` on the starter. All three now take `platform(libs.junit.bom)`, as
  `aimon-memory-testkit` already did, and 20 of those differences are gone; the 21st, the starter's
  `error_prone_annotations`, fell from 2.49.0 to 2.33.0 under test and still differs from the 2.21.1 it
  ships, now through the vendor SDKs. No consumer gained a difference. The three are unpublished, and the
  POM and module metadata of all 21 published modules are byte-identical before and after. The reason is
  written once, next to `junit` in `gradle/libs.versions.toml`, and the catalog's now-unused
  `spring-boot-dependencies` entry is removed. The nine that remain — that one, and eight that predate
  this — have other sources: `spring-boot-starter-test` (Logback and `jakarta.xml.bind-api` on the CLI),
  Testcontainers (`org.jetbrains:annotations`) and the vendor SDKs on the starter's test classpath
  (`error_prone_annotations`).

- **`aimon-cli`'s tests run on the Logback and JAXB API the CLI ships, and the other remaining test-classpath
  differences are recorded as decisions** (#99). Of the nine artifacts the entry above left resolving under
  test to a version their module does not ship, the three `spring-boot-starter-test` raised on the CLI —
  `logback-classic` and `logback-core` 1.5.34 against the 1.5.13 it ships, `jakarta.xml.bind-api` 4.0.5
  against 4.0.4 — are aligned: the CLI's two test classpaths now resolve consistently with its runtime
  classpath, which is what its distribution packs, so its tests now run on Logback 1.5.13. The other six are
  accepted, each with its measured reason, next to `junit` in `gradle/libs.versions.toml`: Testcontainers'
  `org.jetbrains:annotations` and the provider SDKs' `error_prone_annotations` are annotation jars no code
  here names. Nothing a consumer resolves changes — every compile and runtime classpath in the build, and
  every published POM and module metadata file, is as before. The same note now says why
  `aimon-memory-testkit` publishes a `junit-bom` floor of 5.12.2 while its test classpath, which runs no test,
  resolves 5.13.4; the entry above is corrected (the platform moved 21 artifacts, and 20 differences went
  away); and `ModelCapabilityBindingProbeTest` drives the `declaresAnything()` refusal through the probe's
  public pair check instead of calling the helper that words it. What #99 left undecided — the same source on
  three more modules, and a check that would notice the next difference — is backlog D-2 and D-3.

- **The model-capability binding probe names the right fix when the builder, not the value, refuses a
  probe value** (#91). A declarable key missing from `ModelCapabilityDeclaration.Builder.declaresAnything()`
  made `ModelCapabilityBindingProbe` say *"pick one the declaration accepts"*, which no value can satisfy;
  it now points at `declaresAnything()`, and a test pins that message. The class javadoc of
  `AbstractModelCapabilityBindingContractTest` credited yaml-key binding to `LlmClientFactoryTest`, which
  never reaches Jackson; it is `CliConfigLoaderTest`.

- **`playwrightTest` ran nothing, and now it runs in both gates.** The task was registered without
  `testClassesDirs` or `classpath` — which a bare `register<Test>` does not inherit from `test` — so it
  matched no test class, reported `NO-SOURCE` and finished green in 650ms. It had been in that state
  since the initial commit, so the four `@Tag("playwright")` tests in `PlaywrightLifecycleManagerTest`
  had never executed anywhere, including for anyone who ran the opt-in task deliberately. **A tier
  nothing runs is a tier nothing can tell apart from a passing one**, and the two lists
  `ReleaseGateMatchesCiGateTest` compares could not see it precisely because it was absent from both.

- **Browser binaries are installed by the build, not by the first test.** Playwright's Java bindings
  download from inside `Playwright.create()` — `DriverJar.installBrowsers()` shells out to the bundled
  driver with a bare `install`, fetching every browser marked `installByDefault` (chromium,
  chromium-headless-shell, firefox, webkit, ffmpeg): **158s and 1.0 GB** cold.
  `PlaywrightLifecycleManager` wraps that call in `future.get(30, SECONDS)`, so a cold cache did not
  make the tier slow, it made it **red** — reproduced twice, 2m21s and 2m27s, all four tests failing.
  A half-populated cache was worse: with chromium present and firefox missing, two tests failed and
  two passed in the same run. A new `installPlaywrightBrowsers` task hoists the download out of the
  timeout and narrows it to chromium, which is all these tests launch — **94s and 520 MB** — and
  `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD` stops the run-time call reaching for the rest. From an empty
  cache the tier is now green in 1m48s; warm, 14-28s.

- **The tier joined CI and the release gate on `integrationTest`'s argument, not `packagingTest`'s.**
  `aimon-browser-playwright` is published to Maven Central and these are the only tests in the build
  that start a real browser: `PlaywrightLifecycleManager` — which owns the browser process, the daemon
  worker thread and the shutdown ordering — measures **9% line without them and 57% with them**, and
  the module goes 83.7% → 88.2%. What had blocked the decision was that the install cost had never
  been measured; measured, it is smaller than the tier it was being weighed against. A step in the
  `build` job rather than a job of its own, on the rule `packagingTest` set. **A release now downloads
  Chromium once on a machine with no browser cache** (280 MB, 94s) — a smaller demand than the Docker
  daemon the gate already makes, and a safe one now that a cold machine is slow rather than red.

- **The first ubuntu run settled the two things macOS could not** (run
  [`33998782676`](https://github.com/kangwoo/aimon-core/actions/runs/33998782676), all five jobs green).
  `--with-deps` is not needed — the runner image's own libraries are enough, and the log carries no
  `error while loading shared libraries` anywhere; the comment explaining the question stays, because
  the answer belongs to a runner image rather than to this build. The coverage floor also holds:
  CI measured this module at **714/810 line, identical to the laptop figure it was frozen from**,
  down to the per-class numbers, so the one exception to "measure on CI" in
  `coverage-baselines.properties` is gone rather than excused.

- **The cost this decision was made on was about three times the real one.** The Chromium download
  measured at 94s on a home connection took roughly **six seconds** on the runner, and the whole tier
  cost **32s cold** against the 1m48s measured locally. The decision does not change — it was wrong in
  the direction that makes gating easier to justify — but it is worth writing down that measuring a CI
  cost off a laptop was out by that much.

- **The browser cache is keyed on the Playwright version alone**, not on a hash of the version
  catalogue: the browsers rotate only when that line moves, and hashing the catalogue would discard a
  249 MiB entry on every unrelated dependency bump. `restore-keys` takes an older entry on a miss and
  the install task tops it up with just the new revision. `playwrightTest.exec` now travels with
  `test.exec` into the coverage hand-off — leaving it behind would measure the module with its browser
  tests excluded, the same mistake the `coverage` job exists to correct for the docker tier — and the
  module's floor moves **82 → 87**, which makes the wiring self-enforcing: the module cannot reach 87
  on the unit tier alone, so quietly dropping the tier out of CI fails the floor instead of passing.

- **No tier in this build is opt-in any more**, and **seven** pieces of prose said otherwise, including
  the module's own `build.gradle.kts` header calling it an "Opt-in task". The count was written as
  "three", then "five", then "six" — each time too low, and the last two after the counting rule had
  been written down; the enumeration and what each said are in the backlog item. Three further comments
  called `integrationTest` opt-in, which had been loose since before this work and is corrected with
  them. **One of the seven was missed and caught in review** — three lines below the gate declaration this change had just edited,
  in the one file a release operator reads to decide what has been verified, and
  `releaseSkillDescribesTheRealGate` stayed green throughout because its pattern reads the backticked
  task list and nothing else. So the fix is not only the sentence: a second, narrow check now fails
  when any line of that file calls a gated task opt-in. The `SKILL_GATE_DECLARATION` pattern itself was
  deliberately **not** widened — its javadoc records why it matches a fixed phrase rather than scanning
  loose prose, and that reasoning still holds.

- **`SKILL.md` now states the browser precondition** alongside the Docker one. The gate downloads
  ~280 MB of Chromium on a machine with no cache, which the script's own comment said loudly and the
  skill did not say at all.

- **The `/release` skill's description of the gate is now checked against the gate.**
  `ReleaseGateMatchesCiGateTest` held `scripts/release.sh` and `.github/workflows/build.yml` to each
  other while a third hand-maintained copy of the same list sat unread in
  `.claude/skills/release/SKILL.md` — telling whoever was about to publish that the gate was
  `checkAll` alone, and that `integrationTest` and `packagingTest` stayed out of it "in both places".
  Both had been inside both gates since the release that moved them there. That release corrected the
  test's own javadoc and missed the skill, so this is precisely the failure that javadoc names — a
  stale comment outliving the condition it described because no check read it — recurring in the one
  file the check did not read. A fourth case parses the skill's `Quality gate = …` claim and fails
  when it and the script name different tasks in either direction, and when the sentence is deleted
  rather than corrected.

- **The skill gained the steps cutting 0.2.4 actually needed**: promoting `[Unreleased]` to
  `[X.Y.Z]` before the release rather than after (the script only warns, and a step nobody wrote down
  is a step that gets walked past), the ordering constraint that makes that edit a separate pushed
  commit — `release.sh` wants a clean, in-sync `main` and stages only `gradle.properties` — the
  Docker daemon the gate now requires, and verifying the GitHub Release the tag push triggers, which
  runs after the Central publish and so fails without endangering anything or telling anyone.

- **`translation-staleness` now fails the build on a `source_commit` it cannot resolve.** The job had
  two findings sharing one exit code, and only one of them had an argument for it. A *stale*
  translation — the canonical moved on — is still reported and still passes, for the reason the script
  has always given: a translation backlog that blocks edits to the canonical makes the canonical go
  stale instead, which is the worse failure. That reasoning is about a backlog, and an *unresolvable*
  finding is not one. It is the guard having no opinion at all: absent front matter, a
  `translated_from` naming a canonical that is not there, or a `source_commit` that is not a commit in
  this history. Failing on it pressures nobody to skip a translation; it asks for a SHA that exists,
  which is one line and belongs to whoever wrote the file.

  Left sharing an exit code it hid the thing it was built to catch. The open-source history squash
  retired every pre-squash SHA at once and **19 of 32 translations went unresolvable** — 59% of the
  guard's subjects — and every run after it stayed green. Of the 19 annotations emitted, the
  check-runs API returns 10, and they hang off files no pull request touches, so the job's console was
  the only complete account and a green job gives nobody a reason to open it. Those 19 now carry
  `eec9ccd`, checked pair by pair against the canonical rather than rewritten on faith: a resolvable
  SHA on a translation that no longer matches reports green, which is worse than the silence it
  replaces. **A fork carrying translations with pre-squash SHAs will see this job go red**; point
  `source_commit` at the oldest commit that still holds the canonical in the state you translated.
  Unresolvable findings annotate as `::error` rather than `::warning`, matching the new severity.
  [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CLAUDE.md`](CLAUDE.md) carry the contributor-facing half.

- **The shallow-clone exemption reaches exactly as far as its own reason, and `--strict` changed with
  it.** A shallow clone makes every `source_commit` look absent, so those findings are reported
  without failing — CI passes `fetch-depth: 0` and never takes that path. The exemption is decided per
  finding rather than by one global flag: depth cannot delete front matter, move a canonical, or point
  `translated_from` outside the repository, so those fail at any depth. **`--strict` no longer fails on
  a clean shallow clone** (it did before, when it failed on any finding). It now covers staleness and
  nothing else — excusing a finding under one flag but not the other would make the flag, rather than
  the finding, decide whether depth counts as a defect. Unresolvable findings fail with or without it.
  The flag still has no caller here, and [`scripts/check-translation-staleness.py`](scripts/check-translation-staleness.py)
  records why it is deliberately not in the release gate.

- **Javalin 6.3.0 → 7.2.3, which is a code change and not only a version line.** Dependabot's bump
  ([#11](https://github.com/kangwoo/aimon-core/pull/11)) moved one line in
  `gradle/libs.versions.toml` and failed both gate jobs on the same compile error, because Javalin 7
  moved two things `RewakeWebhookServer` was using: `JavalinConfig.showJavalinBanner` is now
  `config.startup.showJavalinBanner`, and the HTTP verb methods are gone from `Javalin` itself —
  routing is declared through `config.routes` (`JavalinDefaultRoutingApi`) at create time rather than
  chained onto the instance afterwards. Three lines at the one call site; the module's 18 tests,
  including the two that start a real server, pass unchanged.

- **The blast radius is one module, and that was checked rather than assumed.** `aimon-rewake-webhook`
  is the only module that depends on Javalin and **nothing depends on it**, so the Jetty it drags in
  (12.1.12, `ee10-servlet`) meets no other pin in the build — there is no `jetty` entry in the version
  catalog at all. Javalin 7.2.3 is Java 17 bytecode, matching the toolchain. 7.2.1 is the release
  upstream marked unusable over a Jetty bug; this is the fix for it, not that.

- **The live-API test tier is documented as manual-only, because it has no CI signal and never
  did** (#81). Four classes call a provider's real API and gate on `ANTHROPIC_KEY` or `OPENAI_KEY`;
  no workflow supplies either key, so wherever the keys are absent, CI included, they skip and the
  build stays green. The issue offered two ways out — a scheduled workflow with the keys in repository
  secrets, or saying plainly that the tier is verified only when someone chooses to verify it — and
  **the maintainer chose the second**. [`CONTRIBUTING.md`](CONTRIBUTING.md) now carries the command,
  the cost, and the consequence that comes with the choice: rot in this tier is the steady state,
  found by whoever runs it next. `CONTRIBUTING.md` had also named `ANTHROPIC_API_KEY` as the key for
  end-to-end testing, a name no gate in the tree reads; it now says `ANTHROPIC_KEY`. The decision,
  the alternative it did not take, and what would reopen it are recorded in
  [`docs/backlog/live-api-test-tier.md`](docs/backlog/live-api-test-tier.md).

- **The obvious way to run that tier by hand ran nothing.** Gradle does not track environment
  variables as inputs to `test`, so exporting the keys after a keyless run and repeating the same
  command reported both test tasks `UP-TO-DATE` — green in 543ms with zero tests executed. It is the
  `playwrightTest` failure at the top of this section in a new form: a tier that executes nothing
  cannot be told apart from a passing one. The documented command passes `--rerun` to each task, which
  was measured to execute all four classes.

- **Two live assertions stopped pinning a vendor's sentence where their claim did not need one.**
  `AnthropicThinkingLiveTest`'s signature negative control asserted one 400 body verbatim while the
  server answers the same request with either of two — 3 and 3 in six back-to-back runs; it now
  asserts the error type and the path of the block it mutated, which both bodies carry.
  `OpenAIReasoningLiveTest` asserted OpenAI's Chat Completions refusal word for word; it no longer
  reads the message at all, and asserts the structured `type` and `param` of the SDK's
  `BadRequestException` instead — `invalid_request_error` and `reasoning_effort`, both measured as
  filled by the server — which no rewording of the message can change. The assertions that pin whole
  sentences on purpose — the two dialect rejections `AnthropicThinkingMode` quotes for operators to
  grep, and the `temperature` refusal whose exact wording is what separates it from a range error —
  are unchanged. `L-12` is closed.

- **An exported provider key opts that provider's live classes into every ordinary build, and
  `CONTRIBUTING.md` now says so** (#90). The environment variable is the tier's only gate — the four
  classes carry no tag, and in their two modules `test` excludes only `docker` and `packaging` — so while
  `OPENAI_KEY` or `ANTHROPIC_KEY` is exported, `./gradlew test` and `checkAll` run that provider's live classes
  each time the module's `test` task executes, and those runs bill. Measured without a real key: with the variable
  set to a deliberately invalid value, the plain `:aimon-llm-openai:test` executed its 17 live tests and
  failed 16 on HTTP 401, and `:aimon-llm-anthropic:test` executed its 25 and failed 24 — both builds red.
  The same commands without the variable skipped all 42 and stayed green, and repeating a keyed command
  with nothing changed reported `UP-TO-DATE` and ran nothing. The documented command now puts the keys in
  front of itself instead of exporting them. `README.md`'s prerequisite still named the Anthropic key
  `ANTHROPIC_API_KEY`, which no gate reads; it now says `ANTHROPIC_KEY`. The docs site's CLI quickstart
  offered that same variable as an alternative the bundled configuration never reads; it now asks for the
  OpenAI key the configuration does read and points at the CLI reference. Line citations of the live
  classes in `docs/backlog/` that no longer landed — three of them already wrong in the commit that wrote
  them — now name the method or annotation, or the commit they were counted against. Documentation only.

### Docs CI: translations are now checked for shape, not only for age

- **New check `scripts/check-translation-structure.py`, wired as a second step of the CI job that
  was `translation-staleness` and is now `translations`.** The two checks answer different questions
  of the same 32 pairs -- is the translation *current*, and is it *complete* -- and a translation
  that sits at the same commit as its canonical while missing a section used to pass both of them
  green. `CLAUDE.md` and `CONTRIBUTING.md` have always required matching structure; until now the
  only thing enforcing it was a person.

  It compares six things that survive re-wrapping: headings and their level sequence, fences and
  their language sequence, table rows per table, list items and their nesting depth, quote *blocks*,
  and (advisory only) `#` comment lines inside fences. Line counts are used for nothing: Korean
  carries more per column, so all 32 pairs disagree on raw line count and one by 16%.

- **The job renamed from `translation-staleness` to `translations`.** `main` carries no branch
  protection and no rulesets, so no required-check name had to move with it.

- **A structure mismatch fails the build only when the pair is level with its canonical.** When the
  canonical has moved on, the mismatch is reported and the run still exits 0 -- failing there would
  hand a red build to whoever edited the canonical over a translation backlog, which is the pressure
  `check-translation-staleness.py` documents itself as existing to avoid. Doing it from a second
  script would have overturned that decision through a side door.

- **Translations may declare a per-axis exemption** with `structure_exempt` and
  `structure_exempt_reason` in their front matter. Both keys are required and both shapes are
  enforced, because mkdocs reads the same block with a YAML parser while the scripts read it with a
  line regex: a YAML list silently loses its second entry through one of them, and an unquoted
  reason containing a colon or a backtick makes mkdocs drop the metadata and publish it as page
  text with `mkdocs build --strict` still exiting 0. An exemption also expires -- once its axis
  matches again the check asks for the line to be deleted.

- **`scripts/docs_tree.py` gained `translations()`, `frontmatter()`, `canonical_of()` and
  `pair_state()`**, and `check-translation-staleness.py` now sits on them; its output and exit codes
  are unchanged on every branch. That module now runs git, which it did not before -- the cost is
  paid so that two checks cannot compute "is this pair current" differently, which is exactly the
  drift it was created to prevent.

- **`check-translation-structure.py --self-test`** runs in CI ahead of the check itself. It varies
  the *reading* while holding the corpus still: each wrong reading must still split at least one pair
  that the specified reading is happy with. On a corpus with nothing to catch, that is the only thing
  separating a check that measured and found nothing from one that quietly stopped measuring -- and
  because it counts the *difference* between two readings rather than an absolute, a pair that is
  behind its canonical or carries a legitimate exemption cancels out instead of failing the step.

### Documentation: the site's front page is now written for a first-time reader

- **`docs/README.md` is a landing page rather than a catalogue.** It was the index *and* the first
  screen of the published site, and the two jobs pulled in opposite directions: someone arriving at
  <https://kangwoo.github.io/aimon-core/> to find out what AIMON is met "checkboxes go in `plan/` only"
  and a table distinguishing `backlog/` from `design/backlog/`. The page now answers, in order, what
  AIMON is (next to what you would otherwise build yourself), how to run it — CLI in four commands,
  or three Spring properties and one injected `AimonSessions` — how a turn actually loops, what the
  seven names worth knowing mean, which modules exist, and where to go next. `docs/README.en.md`
  follows it.

- **The documentation rules moved to
  [`docs/project/documentation-guide.md`](docs/project/documentation-guide.md)** — where a new document
  goes, what separates `design/` from `plan/` from `backlog/`, the link rules, and the whole translation
  convention. Nothing was dropped in the move; the audience was. `CONTRIBUTING.md` (and its Korean
  translation), `CLAUDE.md` and `docs/design/README.md` now point there for those rules.

- **`backlog/` and `plan/` are no longer published to the docs site.** They were top-level entries in
  the site navigation, which offered a reader looking for "what can I use" a list of what is not done
  and a tracker that gets deleted when its work lands. `mkdocs.yml` excludes them through
  `exclude_docs`, and this is an exclusion rather than a deletion: both directories stay in the
  repository and stay readable on GitHub, and `scripts/mkdocs_github_links.py` now reads that same
  `exclude_docs` list — rather than repeating it — to rewrite links pointing into them into GitHub URLs
  at render time, exactly as it already did for links escaping `docs/`. Sources keep writing relative
  paths and `mkdocs build --strict` still passes.

  The patterns are anchored (`/backlog/`, `/plan/`). Written bare, gitignore semantics would match at
  any depth and take `design/backlog/` with them — deferred *design* rationale, which belongs with the
  rest of `design/` and is still published.

---

## [0.2.4] - 2026-09-04

This section covers everything since `[0.1.11]` — the 0.2.x releases in between shipped without
sections of their own.

Six themes:

1. **The session-first restructure (Stages 0–6)** — the durable aggregate is now `SessionRecord`
   (`SessionId`), the node-local handle is `LiveSession`, the relation is `1 : 0..N`, and a run with
   no session carries an `ExecutionId` instead of a fabricated `SessionId`.
2. **Assembly** — new `aimon-bom`, `aimon-bootstrap` and `aimon-spring-boot-starter`;
   `aimon-session-base` renamed to `aimon-session-routing` with its storage SPIs moved into `aimon-core`.
3. **Tool contract** — schema validation before `execute()`, `GenericTool<I, O>`, permission checks
   that see the call, and side-effect / destructiveness as separate declared axes.
4. **The starter's open-items register, worked end to end** — `docs/backlog/spring-boot-starter-open-items.md`
   went from 25 registered items to 34 registered / 4 open. What that produced is filed under the
   sections below by *what changed*, not by item number; the register keeps the reasoning.
5. **The `VirtualFileSystem` backend contract** — directory semantics, a per-file size cap and
   failure behaviour are now stated once and tested once (`aimon-filesystem-testkit`) instead of
   being whatever each backend happened to do. GridFS is the backend that moves furthest: it stops
   destroying the previous revision on a failed write, stops reading the whole bucket to answer a
   listing, and gets a usable default. Recorded in
   [`docs/design/filesystem/backend-contract.md`](docs/design/filesystem/backend-contract.md).
6. **Every `@Deprecated` in the repository is gone** — eleven symbols removed (one of them by first
   un-deprecating it, then building the replacement it lacked). This
   is the only theme here that breaks source compatibility against **published** coordinates (0.2.1)
   rather than against unreleased work; the removals are listed individually under
   [Breaking](#breaking).

Renames are Java-symbol only. **No wire format, DDL, channel name, key prefix or persisted field
changed anywhere in this block** — see [`docs/migration/frozen-names.md`](docs/migration/frozen-names.md).
The one adjacent value that did change is the GridFS **default** database name, which no deployment
can have stored anything under (MongoDB rejected it); it is filed under [Fixed](#fixed).
Old names are searchable in [`docs/migration/rename-maps.md`](docs/migration/rename-maps.md).

---

### Added

#### Modules

- **`aimon-bom`** — a `java-platform` publishing only `<dependencyManagement>`, so the other
  coordinates can be versionless. It manages AIMON's own coordinates and nothing else: Maven treats
  a BOM entry as an override, so pinning third-party versions here would silently replace a host
  application's Spring Boot-managed logback/lettuce/mongo. The constraint list is derived from the
  subprojects that actually publish; `verifyBom` cross-checks it against each module's
  `POM_ARTIFACT_ID` and runs before publishing (without `evaluationDependsOn` the derivation yields
  **zero** modules while the build still succeeds).

  ```kotlin
  implementation(platform("at.aimon.core:aimon-bom:0.2.0"))
  implementation("at.aimon.core:aimon-spring-boot-starter")
  ```

- **`aimon-memory-testkit`** — the shared five-tier `PeerMemory` contract suite, in a module of its own
  so every backend runs the same one. Not published, the same way `aimon-filesystem-testkit` and
  `aimon-session-testkit` are not, and by the same mechanism: no `aimon.publishable`, so `aimon-bom`
  leaves it out automatically. It depends on none of `aimon-memory-{file,mongodb,postgres}` — those
  implement stores, and stores are the default backend's materials rather than the seam.

  Three of its cases are about the capability model rather than any tier: a tier that is offered must
  answer (not throw `UnsupportedOperationException`), search results are ordered by relevance whether
  or not the backend can score, and a backend that cannot score must reject a positive `minScore`
  rather than ignore it. The first is the loophole the tier boundary cannot close by itself — hand
  the default backend a metadata-only observation store and its SEARCH tier exists and fails on every
  call — which is exactly why it is written down and executed rather than assumed.

- **`aimon-bootstrap`** (`at.aimon.bootstrap`, no Spring) — `AimonStack.from(spec)` replaces copying
  the CLI's 216-line `AgentSetupFactory.create()`. Input is one immutable `AimonStackSpec`
  (`LlmSpec`, `AgentSpec`, `FileSystemSpec`, `SessionSpec`, `SkillApprovalSpec`, `ToolSpec`,
  `ExecutorSpec`, `SchedulingSpec`); output publishes the executor, runtime, session router, record
  store, message-queue manager and scheduling engine plus a `HealthReport`. Teardown is the part
  worth having: `TeardownPhase` is a 16-constant enum whose **declaration order is the shutdown
  order**, `close()` runs every entry even when one throws and is idempotent, and an embedder adds
  its own resources with `own(phase, label, resource)`. One agent per stack — the builder rejects a
  second, because `SkillPreflightScanner` is one scanner per skill registry.

- **`aimon-spring-boot-starter`** — Spring Boot 3.5 autoconfiguration over `aimon-bootstrap`. Set
  `aimon.workspace.root`, `aimon.llm.api-key` and `aimon.agent-defaults.default-agent`, inject
  `AimonSessions`, call `submit(sessionId, input)`. Slices contribute *materials*, never components:
  the session slice leaves `SessionSpec.recordStore` empty on the in-memory default rather than
  publishing a bean, which would satisfy the builder's check and erase the `session-durability`
  degradation. Two beans are closed by Spring — the stack and the LLM client, whose pool the stack
  borrows and never closes; ordering comes from making the spec take the client as a direct
  constructor parameter.

  **Server defaults differ from the CLI's, deliberately**: budgets are finite
  (`max-iterations: 20`, `max-tokens: 100000`, `max-wall-clock: 120s`) where the CLI is unlimited,
  and `BashTool` is off (`aimon.tools.bash.enabled`). The budget prefix is `aimon.budget.*`.
  `aimon.enabled=false` publishes a facade that throws `AimonDisabledException` rather than removing
  the bean; `aimon.fail-fast` defaults to `false` because three documented server defaults each
  register a degradation on purpose. Vendor modules are `compileOnly` behind `@ConditionalOnClass`.
  Scope is single node, in-memory sessions, synchronous turns, one agent.

- **`aimon-filesystem-testkit`** — `AbstractVirtualFileSystemContractTest`, the one description of the
  `VirtualFileSystem` contract that every backend is checked against. A subclass supplies
  `newFileSystem()` and inherits the whole suite; `LocalFileSystem`, `ScopedVirtualFileSystem` and
  `GridFSFileSystem` subclass it today. Deliberately **not published** — it carries no
  `aimon.publishable`, which also keeps it out of `aimon-bom`'s derived constraint list the same way
  the samples stay out.

  It is a normal module rather than `java-test-fixtures` on `aimon-core` because the fixtures plugin
  and `com.vanniktech.maven.publish` 0.30.0 do not coexist on Gradle 9
  (`NoSuchMethodError: ProjectDerivedCapability.<init>(Project, String)` at configuration time), and
  upgrading the publishing plugin to dodge that is a release-pipeline change, not a test-plumbing one.
  `aimon-core` then depends on it at `testImplementation` scope, which points back at a module that
  depends on `aimon-core`: not a cycle, because only *main* source sets have to be acyclic
  (`aimon-core:test` → `aimon-filesystem-testkit:main` → `aimon-core:main`).

  The cap cases are a `default` method returning `null` rather than an abstract one, so a backend that
  has not implemented `maxFileSize` yet still compiles against the suite; the suite then calls
  `assumeTrue`, so those cases report as **skipped**. A silent pass would have been the failure mode
  worth avoiding — the report has to be able to say "not checked here".

- **`aimon-session-testkit`** — `AbstractMultiNodeSessionContractTest`, the seven cross-node scenarios
  every session backend has to satisfy: which node owns a turn, where a message goes when the other
  node holds the lock, whether an interrupt reaches the holder, what the survivor says when the holder
  dies mid-turn. Redis, Postgres and MongoDB each had their own copy — 2,196 lines across nine files,
  with the seven method names identical down to the letter and `RecordingTestSession` byte-identical
  in all three but for a javadoc paragraph in each promising it mirrored the others. That comment is
  what a duplicate writes when it has no way to prove the claim. Now 1,282 lines, and the scenarios
  exist once.

  A backend joins by implementing `SessionBackendFactory`: reset the container, build one node's four
  SPIs (`SessionBackend`), and build a lone lease store / inbox / idempotency store for the three
  scenarios that deliberately bypass the router to reach an SPI directly. Every method takes a
  `Consumer<AutoCloseable>` sink instead of returning something closeable, because the resources behind
  those SPIs differ per backend and outnumber them — three Lettuce connections, two Hikari pools, one
  Mongo client — and the harness should not have to know how many there were.

  The waits are three overridable windows (`settle`, `propagationTimeout`, `holderLossTimeout`)
  defaulting to the Redis values, which a backend may only widen. Consolidating them surfaced that the
  old suites used **two different settle values inside the same backend** — Postgres 200ms and 300ms,
  MongoDB 500ms and 300ms, inverted between the two scenarios — with nothing to justify the difference;
  the wider of each pair won, so no scenario now waits less than it used to. Not published, for the
  same reasons as the filesystem testkit above.

#### Starter — the surfaces an application needed on day one

- **`aimon.credentials.<profile>.<field>`** binds, becomes the stack's shared `CredentialStore`, and
  reaches the tools that resolve a `profile.field` reference. Of the starter's four day-one extension
  points this is the only one that is *data* rather than code, which is why it is the only one that
  becomes a property — a bean would make the profile list a compile-time decision and `${JIRA_PASSWORD}`
  would stop arriving from the environment, a config server or Vault for free. The plural is
  load-bearing: the actuator function below tests the **whole key** and carries `credentials` in its
  word list, so every leaf under this prefix is masked whatever it is called (`username`, `pat`,
  `client-id`); spelled `aimon.credential.*` none of them would be. Profile and field names may not
  contain a dot (`TypeActionHandler.resolveCredentialRef` requires exactly one, so a dotted name would
  bind and then be permanently unreferenceable); a profile with no fields is refused; properties, a
  `CredentialStore` bean and a `CredentialStoreFactory` bean are alternatives and any two refuse each
  other at startup — bean-beats-properties is the conventional resolution and the wrong one here,
  because what loses is a secret and the loss is invisible until a tool reports a missing credential
  hours later. An empty tree leaves the spec's store unset rather than installing an empty one.
- **`AimonRuntimeHints`** (`@ImportRuntimeHints` from `AimonAutoConfiguration`) declares the three
  things AIMON reaches without a compile-time reference, each of which fails *quietly* in a native
  image — the agent starts and then has no skills, or no scheduler, or an empty todo list. Bundle
  resources are the single pattern `agents/*` rather than the five known shapes, because a skill
  directory also carries payload files whose names no constant knows and Spring's
  `ResourcePatternHint#toRegex()` maps `*` to `.*`, crossing separators. `Todo` / `TodoStatus` go
  through Spring's `BindingReflectionHintsRegistrar`; Quartz jobs are declared by binary name through
  `registerTypeIfPresent`, so a class path without `aimon-scheduling-quartz` writes no dangling hint.
  Resource **enumeration** stays unhintable and the registrar says so — see the scope note below.
  `AimonRuntimeHintsTest` verifies the declaration (not an image), and a drift guard runs the real
  `AdaptiveAgentBundleLoader` against a fixture bundle through a recording class loader, so a sixth
  shape added in core fails here rather than in someone's image.
- **A durable `ScheduledTaskRepository` can reach the stack.** `SchedulingSpec.withTaskRepository(...)`,
  passed through `AimonStackBuilder` to the scheduling engine, and the starter picks up a
  `ScheduledTaskRepository` bean. `SchedulingEngineBuilder.taskRepository(...)` had accepted one all
  along; nothing between an application and that builder passed it, so using a durable implementation
  meant hand-building the engine and giving up `AimonStack`'s ordered teardown. The starter takes a
  bean and still declines to offer a property — a property would put a durable-sounding switch over
  machinery that does not exist. No rehydration step is added: under Quartz with a JDBC job store
  there is none to add (`DelegatingJob` stores only the task id and re-reads at fire time), and the
  in-memory scheduler's re-scheduling pass belongs to the scheduler, not to this seam.
- **The approval axis' four stores can be supplied.** `SkillApprovalSpec.withAgentApprovalStore(...)`
  / `withSessionApprovalStore(...)` / `withPendingTurnRegistry(...)` and
  `AimonStackSpec.Builder.messageQueueRepository(...)`, passed through `AimonStackBuilder`, with the
  starter picking up a bean of each. Same gap `withTaskRepository` closed on the scheduling axis: the
  SPIs existed and every distributed implementation of them was unreachable from an assembled stack,
  because the builder constructed the four in-memory ones itself. The queue lands on `AimonStackSpec`
  rather than beside the three approval stores because it is not keyed by a session — `QueuedInput`
  carries an `AgentRuntimeId`, and the ReAct loop, the live session and the subagent manager all read
  it. That is also why sharing the queue is **not** the same move as sharing the three: the drain filters
  on `AgentRuntimeId` alone and a queued entry carries no `SessionId`, so on a shared repository the next
  node to run a turn for that agent runtime takes the input — possibly into another session's turn. All
  four are borrowed: the stack closes none of them.
- **The starter registers the destruction edge Spring does not.** A `@Bean` parameter records "this bean
  depends on that one"; an `ObjectProvider`'s `getIfAvailable()` records nothing, and every optional
  contribution the starter resolves went through the latter. The order was still right — each is created
  while the bean that gathers it is, therefore before the stack — but right by accident, and a store backed
  by a connection would have been closable before the stack still writing to it. `ApplicationBeans` now
  registers the edge on every slice that gathers one: the approval axis, the five session SPIs, the
  filesystem, the scheduling SPIs and the borrowed Quartz `Scheduler`, knowledge and memory. The
  connection-holding ones were never in the first group, and the Quartz branch had written the mistaken
  reason down independently — the helper is what makes "did this get an edge?" answerable at the call site.
  It matches a `FactoryBean`'s **product**, not the factory sitting in the singleton cache: the borrowed
  Quartz `Scheduler` is published by `spring-boot-starter-quartz` through a `SchedulerFactoryBean`, so the
  one entry named as mattering most was the one the first version silently skipped.
- **A `PendingTurnRegistry` the stack cannot reach now fails the context** instead of diverging in silence.
  It is the one type this starter both publishes and accepts, and the two halves are resolved by different
  means, which can disagree: a bean the application names `aimonPendingTurnRegistry` is skipped as the
  re-export while `@ConditionalOnMissingBean` withdraws the real one, so the application injects one
  registry and the stack suspends into another and `/approve` finds nothing. The check is written against
  the disagreement rather than against that cause — *what `getBean(PendingTurnRegistry.class)` returns is
  what the stack suspends into* — so `@Primary` and the refusal to guess stay Spring's answers rather than a
  second copy of them. That paid off immediately: there is a second route in, and it is an
  application-supplied `AimonStackSpec` or `AimonStack` bean (both `@ConditionalOnMissingBean`), where it is
  no longer this starter's spec factory that applies a published registry. The message asks which shape it
  is in before naming a cause, because that one arrives with the re-export's name still free and "rename
  your bean" would be advice about a bean the application does not have. This is the one `@Bean` in the
  starter without `@ConditionalOnMissingBean`: it asserts an invariant about the beans a host supplied
  rather than being a collaborator a host replaces.
- **`distributed-approvals` now names only what is still node-local**, and says nothing when all three
  approval-axis stores were supplied. It had been unconditional on `DeploymentMode.DISTRIBUTED`, which
  was always true while there was no way to supply them and becomes a lie the moment there is. The
  half-configured shapes are named individually because they fail differently: a shared pending-turn
  registry over node-local approval stores finds a suspended turn from another node and then releases
  it into a node with no record of the decision. Narrowing it also retired a claim `ToolApprovalStore`'s
  javadoc had been making — that this degradation reported "the whole category" of approval storage rather
  than repeating it per store. It never covered that store (nothing assembles one) and now visibly counts
  three, so the javadoc says what is true and what an assembly that wires it would owe it.
- **`aimon.agent.runtimes.leased`** — a read-through gauge over the new
  `AgentRuntimeResolver.leasedCount()`, reporting the subset of `trackedCount()` a caller is holding
  right now. The difference between the two is the number of runtimes alive on the idle TTL alone,
  which is what tells "the cap is what to raise" from "the TTL is what to shorten" — two opposite
  situations that `.active` / `.saturated` reported identically. A lease is held for as long as a
  `LiveSession` handle exists, so `.leased` does not mean "running a turn"; the two idle timers are in
  series (cache eviction closes the session, which releases the lease, which starts the runtime's TTL)
  and both default to 30 minutes, so a runtime is not reclaimable until an hour after its last turn.

#### Tools

- **`GenericTool<I, O>`** (`at.aimon.core.agent.tool.generic`) — an opt-in base class beside
  `AbstractTool`. The input is a `record` whose components carry `@ToolParam`; `ToolSchemaGenerator`
  derives the JSON Schema from it (including `additionalProperties: false`, recursively) and
  `ToolInputBinder` binds calls against the same declaration, so schema and extraction cannot
  disagree. Subclasses implement `doExecute(I, ToolContext)` and `render(O)`; `execute` is `final`.
  Wire names are declared, never converted (`Grep` keeps `-i`, `-A`, `-B`).

  **Convention exception**: these input DTOs are the one place the project's "prefer `class` over
  `record`" rule does not apply (`.claude/rules/code-style.md`).

- **Schema validation before the tool runs** (`at.aimon.core.agent.tool.schema`). `DefaultToolExecutor`
  checks four things and no more — `required` presence, declared `type`, `enum` membership, and
  undeclared parameter names — one level into nesting. Ranges (`minimum`, `maxLength`, `minItems`,
  `default`) are deliberately not checked, because a tool may legitimately *clamp* rather than reject
  as `BashTool` does with `timeout`: shape belongs to the gate, ranges belong to the tool.
  Unrecognized constructs (`$ref`, `oneOf`, an unknown type name) pass untouched so no third-party MCP
  schema breaks.

  Ships as `WARN` (log and run); `ENFORCE` returns violations to the model, `OFF` disables.
  `OrcaAgentExecutorFactory.withSchemaValidationMode(ENFORCE)`, or
  `new DefaultToolExecutionManager(mode[, ceiling])`. Unknown-name detection needs the schema to say
  it is closed: every built-in tool now declares `"additionalProperties", false` at top level, pinned
  by `BuiltInToolSchemaArchitectureTest` (no exclusion list, scope `at.aimon.core.tools`, top-level
  map only). `schedule_task` and the memory deriver's loop stay outside the gate on purpose, and both
  descriptions were corrected to stop promising validation that never happened.

- **`DestructiveBehavior`** (`NON_DESTRUCTIVE` / `DESTRUCTIVE`, `at.aimon.core.agent.tool`) with
  `Tool#getDestructiveBehavior()` defaulting to `DESTRUCTIVE`, so no existing tool changes by not
  being edited. Unordered, hence `*Behavior`: deleting a volume is not *more* side-effecting than
  appending a log line, it is *differently* so. Read only when the tool declares `MUTATING`.
  `SideEffectApprovalGate` gains the rule the axis exists for — **a `DESTRUCTIVE` tool is asked about
  regardless of the exemption line**, so no setting disables the gate. Until in-tree tools are
  audited, `exemptAtOrBelow = MUTATING` therefore exempts nothing; the gate is opt-in and nothing in
  production constructs one, so this lands when it is wired.

- **MCP annotations are no longer discarded.** `McpToolAnnotations` (the four hints as sent, each
  absent-able, MCP defaults applied on read), `McpToolSchema#getAnnotations()`, `McpToolTraits` (the
  single place trust is applied), `McpServerConfig.AnnotationTrust` = `IGNORE` (default) or `TRUST`
  per server, and the CLI `McpServerEntry.annotationTrust` YAML key. A malformed hint stays *absent*
  rather than becoming `false`. Default `IGNORE` leaves every MCP tool at `MUTATING` + `DESTRUCTIVE`.

- **`PermissionSubject` / `ToolPermissionSubjectAware`** — a tool declares its permission target as a
  `COMMAND` (matched by `ToolPattern`) or a `PATH` (matched by the new `PathPattern`, a glob where
  `**` crosses directories and `*` does not). The kind cannot be recovered from the spec string, so
  the tool supplies it. `BashTool` takes this path and `BashToolPermissionRule` is deleted; the file
  tools declare `PATH` subjects through `FilePathSubjects`, resolving relatives against the
  `Environment` working directory and normalizing lexically (never resolving symlinks — a pattern
  narrows what was asked for, isolation is the sandbox's job). `CustomToolPermissionAware` remains
  for decisions that are not one value (`BrowserToolPermissionRule`'s `action:url`); a tool
  implementing both is judged by its subject first.

- **`SkillToolDispatcher`** — bound by `OrcaAgentExecutor.executeCommand` under
  `ToolContextKeys.SKILL_TOOL_DISPATCHER_KEY`, backed by the same `SingleToolInvoker` the ReAct loop
  uses.

  ```java
  public interface SkillToolDispatcher {
      List<ToolUseResult> dispatch(ToolRegistry toolRegistry, ToolContext toolContext, List<ToolUse> toolUses,
              List<AllowedTool> allowedTools, int iterationCount);
  }
  ```

#### Session

- **`LiveSession.retryLastTurn(...)`** — takes a turn that ended `INTERRUPTED` back out of the history
  and runs it again. Retrying is not the same as asking again, which is the whole of why this is not
  a one-line resubmission: a stopped turn leaves a trail — the user message, the synthetic context
  blocks injected ahead of it, the assistant output produced before the stop, the tool results filled
  in as skipped — and submitting the same request on top of that would ask the model to redo work in
  a history that says it already half-did it. The trail is kept until someone asks to retry, because
  the user saw it happen, and removed at that point.

  Finding where to cut needed a **turn boundary in the transcript**, because the obvious heuristic is
  wrong here: `checkOnStartHooks` appends its hook advisory as a user message and CTX-06 injects the
  assembled context the same way, so the last user-role message is not the start of the turn. The new
  `SessionRewindPoint` records the message count before the turn began and the `UserInput` that started
  it — the latter held whole rather than looked up by index, for that same reason. It keeps the
  **request**, not the `Message` the executor built from it: that conversion cannot be run backwards
  (an image has no text of its own and reads back as `[Image: image/png, 1024 bytes]`), so a retry that
  recovered its input from the transcript could only ever resubmit a description of the request.

  It lives **inside `SessionTranscript`**, not beside it as a record side field. The count indexes the
  message list, so it must be replaced whenever those messages are; as a side field restored by
  `mergeFromSnapshot` it would survive a compaction and point into a history that no longer exists.
  Living in the transcript also means it rides the existing `SessionSnapshot` → `mergeFromSnapshot`
  path, so no store SPI gained a method and the three distributed backends inherited it through
  `SessionRecordCodec` without a line of change.

  Being persisted is what makes the feature worth having: an interrupt is exactly when a process is
  most likely to go away — a SIGINT, an idle eviction, a node handing the session over — so a retry
  that only worked while the original handle lived would fail precisely when it was wanted. There is
  deliberately **no "can I retry?" predicate**: the answer can change between the check and the act,
  so an empty `Optional` is the answer instead. `SessionRecordView.getRewindPoint()` and
  `SessionTranscript.rewind()` are the pieces underneath, both defaulted or additive.

  Two entry points, because callers differ on the submission rather than on the rewind:
  `retryLastTurn(...)` runs a plain synchronous turn, and `rewindLastTurn()` performs the rewind and
  hands back the input so a caller can submit it its own way. The CLI's new **`/retry`** takes the
  second, because a retried turn needs the streaming listener and — above all — the Ctrl+C handler the
  REPL binds around an ordinary turn. It is the turn the user just stopped, so being unable to stop it
  a second time would lose that at the worst possible moment.

  Two things the rewind point has to lose to. **Compaction wins**: `replaceWith` can leave far fewer
  messages than there were, so the recorded count stops being a position in the transcript and the
  point is dropped with the history it counted. Keeping it would not merely rewind to the wrong place
  — the count is validated where the transcript is rebuilt, so the end-of-turn persist would throw
  into `saveSilently`, which swallows it, and the whole turn's history would vanish without a word.
  **A running turn wins too**: rewinding under one cannot work, because that turn writes its own copy
  back when it ends, so `DefaultLiveSession` refuses rather than performing a rewind that is silently
  undone.

  The JSON snapshot codec writes `rewindPoint` only when there is one, so a session with nothing to
  retry encodes exactly as before, and a document written without the field decodes as not retryable.
  A count that does not fit the messages it arrived with is refused at decode: the pair is written by
  one writer into one document, so a mismatch means corruption, and materialising a snapshot whose
  retry would misbehave later is worse than saying so. The point's input is written under `userInput`
  with its own type tags — `file` and `multimodal` have no content-block counterpart.

  The input half of that pair is treated the opposite way, and the asymmetry is the point. A count that
  does not fit describes the transcript itself, so it means the document is inconsistent. An input this
  build cannot decode — written under an older field name, or tagged with a type a later build added —
  costs exactly one turn's retry, whereas throwing would cost the whole record: every backend turns a
  decode failure into a `SessionRecordStoreException`, so the session could not be opened at all. Such a
  point therefore decodes as **absent**, which is both the smaller answer and the true one. Nesting is
  bounded at 32 levels so a pathological `multimodal` document is refused rather than overflowing the
  stack.

- **`LiveSession` submits `UserInput`, not just `String`.** `submit`, `submitAsync` and `offerAsync`
  gained `UserInput` overloads. Before this, a multimodal turn could not be *started* through the session
  facade at all — `AgentExecutionRequest` has always carried a `UserInput` and the facade was narrowing
  it to text on the way in — which is also why `retryLastTurn` could not replay one.

  The three `String` methods stay **abstract**, and the `UserInput` overloads default on top of them: a
  `TextInput` is unwrapped and handed down, anything else throws `UnsupportedOperationException`. Both
  halves are load-bearing. Making all three default instead would have left `LiveSession` with two
  abstract methods (`getSessionId`, `close`), so a session implementing no submit path at all would
  compile and fail at runtime. And routing text down is what keeps `retryLastTurn` working on a session
  that only implements the `String` overloads — the rewind point is always a `UserInput` now, so without
  it such a session would refuse to retry even its own plain-text turns. What is *not* done is flattening:
  an image submitted as its `asText()` placeholder would be a turn asking about a sentence describing a
  picture. `LiveSessionUserInputTest` pins all three behaviours.

  **The queue stays a text channel, so it can refuse.** A deferred input is replayed as a
  `<system-reminder>` block (`QueuedInput.getInputText()`), which nothing but text fits into. Offering a
  non-text input while a turn is running therefore has no correct answer available — it cannot be
  deferred, and running it would hand two turns the same transcript, which is what the busy flag exists
  to prevent — so it throws `IllegalStateException` rather than picking the quiet wrong one. A caller
  that means to run turns concurrently has `submitAsync`. Nothing in the repository reaches this: the
  REPL runs one turn at a time, and a retry cannot start while a turn is running because the rewind
  refuses first.

  `rewindLastTurn()` returns `Optional<RewoundTurn>` rather than `Optional<String>`, and no longer refuses
  a turn whose request carried no text. This is a source-breaking change against unreleased work only —
  the method was added earlier in this same block.

- **A retry runs under the options the turn was submitted with.** The rewind point keeps the turn's
  `SubmitOptions` beside its input, because a turn is not only what was asked but who asked and in what
  context. Dropping them was the same defect as replaying an image as its placeholder, and quieter: the
  principal reaches tool context (`ToolContextKeys.PRINCIPAL`) and the memory request, so a retry
  submitted as nobody ran the same words as a different caller against differently assembled context.
  The no-argument `retryLastTurn()` now reuses the originals and `retryLastTurn(options)` replaces them,
  which is what that overload is for; `rewindLastTurn()` hands back both halves as a `RewoundTurn` so
  neither can be picked up without the other.

  The options are carried to the rewind point on the request itself (`OrcaAgentExecutionRequest`
  `getSubmitOptions()`), not reconstructed from the fields they were flattened into. By then defaults
  have been applied, so "never named" is indistinguishable from "named with the default" — an
  `llmCallMetadata` that was meant to be re-derived per turn would come back pinned to one component and
  trace id. That field is read by nothing that executes the turn.

  Persisting them reused an encoding that already existed **three times over**: the Redis, Postgres and
  Mongo inbox codecs each hand-map `SubmitOptions`. Rather than write a fourth, the mapping is now
  `SubmitOptionsCodec`, with field names and shapes identical to what those backends already write — so
  nothing on the wire changed and converging the two Jackson-based copies onto it is a deletion. Mongo's
  is BSON and needs a separate decision; both are registered in
  [`docs/backlog/interrupt-open-items.md`](docs/backlog/interrupt-open-items.md).

- **The interrupt work's open items have a register.** `docs/backlog/interrupt-open-items.md` is now the
  authority on what is left, per the rule `docs/backlog/README.md` states — a design document's list is
  the reasoning for deferring, frozen at design time, not the current state. `interrupt.md` §14 says so
  and points at it.


- **`TurnId`** (`at.aimon.core.agent.session`) — addressing for one turn, non-persisted. New
  overloads `LiveSession.submitAsync(TurnId, …)` and `SessionRouter.interrupt(SessionId, TurnId,
  InterruptReason)` (abstract on purpose, not a `default`), `SubmitDisposition.getTurnId()`
  (mandatory), optional `InboundMessage.getTurnId()`, a `turn` key on every `EVENT` signal frame.
  A **missing** turn id keeps its old meaning — interrupt is live-session-scoped, an event is
  delivered session-wide — rather than reading as "unknown → drop", so a rolling upgrade is safe.
- **`SignalKind.TURN_RESULT`** — the holder's terminal answer for a turn it ran on behalf of another
  node, plus `StoredAgentExecutionResult` as its wire projection, a doorbell drain pass on every
  `MESSAGE_ENQUEUED`, and a polling fallback armed for every forwarded submit.
- **`SignalKind.YIELD`** and **`HOLDER_LOST`** — a peer asking the holder to hand a session over, and
  the reason a turn fails when its lease is gone. Holder loss is published to every subscriber, not
  just the loser, and is *not* spelled `EVICT`: eviction is a lifecycle event, holder loss is a
  failure.
- **`SessionStore`** (`at.aimon.core.agent.session.store`) — one door to a session. `claim` performs
  lease election → agent-binding validation → record provisioning *in that order*, so a node that
  loses election never touches the record and no distributed transaction is needed; `acquire` is the
  delete path's variant; `records()` hands back a `SessionRecordStore` view fenced by the lease this
  node holds, so callers do not thread a fencing token through the ReAct call chain. Node-scoped —
  two managers in one JVM need two stores over the same two backends.
- **`SessionRecordStore.setTotalsAndBudgetOverride(...)`** — the single atomic primitive a live
  session uses to write back its two durable side fields. **Absolute values, not deltas**, so a
  duplicate call cannot double-count a turn; a missing record is a no-op.
- **`SessionCheckpointMailbox`** — single-writer persistence for transcript checkpoints.
- **`ExecutionId`** (`at.aimon.core.agent`) — correlation id for a run that has no session
  (subagent fork, skill fork, rewake replay, scheduled routine). Four commitments in its javadoc:
  node-local, never persisted, grants no lease, **never forwarded** — the exact inverse of
  `INVOKING_SESSION_ID`. `of(String)`, `generate()`, `generate(prefix)` → `<prefix>:<uuid>`.
  Companions: `ToolContextKeys.EXECUTION_ID` (string `"executionId"`, new so unfrozen — for
  correlation, deliberately **not** an authorization input), `SkillHookEnv.AIMON_EXECUTION_ID`,
  `executionId` on `OnSessionStartContext` / `OnSessionEndContext` / `PreCompactContext`, and the
  `${AIMON_EXECUTION_ID}` render variable. `AIMON_SESSION_ID` and `AIMON_EXECUTION_ID` are an
  **exclusive pair**: both always present, exactly one carries a value, neither falls back to the
  other.
- **`IdempotencyStore.releaseHolder(key, expectedHolderId, ttl)`** and
  `SessionRouterBuilder.idempotencyForwardTtl(Duration)`.
- **`SessionRouterBuilder.statusHeartbeatInterval(Duration)`** plus a dedicated single-thread lease
  scheduler; `SessionRouterConfig.build()` validates lease timings instead of letting an unrenewable
  lease ship.

#### Hooks — Phase 3 (closed)

- `HookResult.Status` is `ALLOW | ASK | DENY | MODIFY | …`; construct from `HookResult.allow()` /
  `deny(reason)` / `ask(...)` / `modifyInput(...)`. The legacy `success()` / `block()` factories still
  work and map onto the new model. `HookResult.merge(...)` resolves `DENY > ASK > MODIFY > ALLOW`.
- **Dispatch defaults to `PARALLEL`** — hooks depending on an earlier hook's side effects must opt
  into `ExecutionMode.SEQUENTIAL`. `HookExecutionPolicy.stopOnBlocked` now governs whether a parallel
  batch short-circuits on the first `DENY`. Per-hook `timeout` + `TimeoutBehavior(FAIL_OPEN |
  FAIL_CLOSED)`.
- New non-blocking events: `OnPermissionDecisionHook`, `OnSubagentStartHook`, `OnSubagentStopHook`,
  `OnSessionStartHook`, `OnSessionStopHook`, `OnConfigReloadHook`.
- **`hooks.json` hot reload (CLI)** — watches `~/.aimon/hooks.json`, `<project>/.aimon/hooks.json`,
  `<project>/.aimon/hooks.local.json`; SKILL frontmatter is not hot-reloaded. Edit → event ≤ 2 s
  (poll 1 s, debounce 2 s). The swap is transactional and never touches programmatically registered
  hooks. Wiring helper: `at.aimon.core.config.hook.HookHotReloadBootstrap`. No `hooks.json` schema
  change; implementing `Tool` requires no changes.

#### Filesystem

- **A per-file size cap is part of the `VirtualFileSystem` contract, not a `LocalFileSystem` feature.**
  The interface states it (`NO_MAX_FILE_SIZE = -1`, rejection is `InsufficientStorageException`,
  the cap is measured on **bytes actually read** rather than on a declared length) and all three
  configuration objects carry `maxFileSize`: `LocalFileSystemConfig` already did, `GridFSConfig` and
  `S3Config` now do. There is deliberately **no `getMaxFileSize()` on the interface** — the cap is a
  backend's configuration, and the contract is about what a caller observes when a write crosses it.
  `0` is a cap of zero bytes, not "unlimited"; only `-1` disables.

  Both write paths are covered — the bulk `write(...)` and the stream from `openOutputStream(...)` —
  because a cap enforced on one of them is a cap a caller can walk around by choosing the other. The
  cap is checked as `additional > maxBytes - written`, which cannot overflow the way `written +
  additional > maxBytes` can.

  **What survives a refusal differs per backend, and that is documented rather than smoothed over**:
  GridFS aborts the upload so neither chunks nor a file entry remain and the previous revision still
  stands; S3 refuses before any request is sent; `LocalFileSystem`'s bulk path deletes the target,
  while its streaming path leaves the accepted prefix on disk. The shared contract test asserts only
  what all three guarantee — never more than the cap is stored — and each backend's own test pins
  the stronger promise it actually makes.

- **`SizeLimitedOutputStream` moved to `at.aimon.core.filesystem`** (from
  `at.aimon.core.filesystem.impl.local`). It is the single enforcement point for the cap on every
  streaming path, so every backend has to reach it — and `…filesystem.impl..` is precisely the tree
  nothing outside the filesystem packages may import
  (`PackageDependencyArchitectureTest.filesystemImplMustNotLeakOutsideFilesystemTree`). A shared
  enforcement point in a package other backends are forbidden to name would have been three copies
  of the same arithmetic. A subclass hook, `onLimitExceeded()`, lets a backend reclaim what it had
  already started — GridFS aborts its upload there.

- **`VirtualFileSystem.getUsageSummary(String path)`** — usage under one subtree, so a quota can be
  read per workspace rather than per bucket. A `default` that ignores the path and delegates to the
  whole-backend summary, since over-reporting is the safe direction for a quota check; GridFS
  overrides it with a server-side `$group`.

- **`GridFSFileSystem(GridFSConfig, MongoClient)` and `GridFSConfig.forSharedClient(...)`** — the
  backend can now run on a `MongoClient` the host already has. The two constructors differ only in
  `ownsClient`, which is what `close()` consults: a borrowed client is left open. The live client
  stays *out* of the configuration object on purpose — a value object that is compared, hashed and
  printed has no business holding a connection pool.

#### Scheduling

- **A scheduled task's run can now be stopped, and cancelling one actually stops it.** Unscheduling
  only ever governed *future* fires, so `ScheduledTaskManager.cancel` left a routine that was
  mid-step to finish its remaining steps — writing files, calling out to systems — on behalf of a
  task it had just deleted. `RoutineExecutor` now owns a per-run `InterruptCoordinator`, exactly as a
  session's turn does, and `cancel` trips it. The propagation ladder is the framework's existing one
  ([`docs/design/agent-execution/interrupt.md`](docs/design/agent-execution/interrupt.md) §12):
  the **step boundary** stops the run unconditionally, `COOPERATIVE` steps get the signal on their
  `ToolContext` and can return early, and `THREAD_INTERRUPT` / `EXTERNALLY_TERMINATED` steps are
  terminated where they stand. The retry backoff is part of it — it waits on the signal instead of
  sleeping, since a delay configured in minutes is otherwise the difference between a run that stops
  and one that stops eventually. `shutdown()` trips everything in flight before draining the pool,
  for the same reason: a step that has not been told to stop cannot.

  | New | What it is |
  |---|---|
  | `ScheduledTaskManager.interrupt(taskId, principal)` | Stops the run, leaves the schedule alone — the narrower half of `cancel`, and the project's own distinction between 중단 and 취소 |
  | `RoutineExecutor.interrupt(taskId, reason)` / `isRunning(taskId)` | The control plane underneath, node-local |
  | `InterruptReason.TASK_CANCELLED` | Not `PARENT_CANCELLED`: nothing cascaded, the request named this run's own task |
  | `RoutineResult.cancelled(...)` / `isCancelled()` / `getInterruptReason()` | A third way for a run to end |
  | `ScheduledTaskExecutionHistory.Status.CANCELLED` | Read **before** the step counts, so a stopped run is not filed as `PARTIAL` |
  | `TaskInterruptedEvent` + `ScheduledTaskEventListener.onTaskInterrupted` | One *run* stopped — distinct from `TaskCancelledEvent`, which says the *schedule* is gone |

  An interrupt landing inside a step arrives as an ordinary step failure, so the signal is read
  before the failure is: without that, a run somebody stopped would publish `TaskFailedEvent` and put
  a fault on a task that has none. A run on **another node** is covered by the interrupt bus below;
  everything here reaches the JVM it runs in.

- **`ScheduledTaskRepository.updateIfPresent(task)`** — replaces a stored task and does nothing at all
  if it has been deleted meanwhile, atomically. `executeTask` reads its task at fire time and writes
  it back when the run ends, so the previous blind `save` **recreated whatever `cancel` deleted in
  between** — leaving an unscheduled task that never fires again yet is still listed and still found
  by id, with its quota unit already refunded. No ordering inside `cancel` can prevent that (the
  run's write is always later), so the guarantee lives on the write side. Implementations must make
  the check and the write atomic, which is why the method has no `default`: `findById` then `save`
  narrows the window rather than closing it. Stopping a run promptly is what puts that write squarely
  inside the delete's window, so this is a prerequisite for the feature above rather than an aside.
  A history row can still be orphaned in the gap between the guard and the history write — the two
  repositories share no transaction — so `executeTask` sweeps it, since such a row is unreachable
  (`getHistory` authorizes through `getById`).

  **Breaking for out-of-tree implementations of `ScheduledTaskRepository`** — the only in-tree one is
  `InMemoryScheduledTaskRepository`, which backs it with `computeIfPresent`.

- **`ScheduledTaskInterruptBus`** — carries "stop this task's runs" to the other nodes, so cancelling
  on the node a user happens to be talking to stops the run the node that fired is holding. Without
  it `cancel` reaches one JVM, and in a cluster that JVM is usually the wrong one: the run over there
  keeps writing files and calling out to systems on behalf of a task that has just been deleted.
  What crosses the wire is the **event, not the signal** — a `CancellationSignal` stays a per-run
  in-memory object, and the SPI carries a `(ScheduledTaskId, InterruptReason)` pair. It is a new
  interface rather than a reuse of `SessionSignalBus` because the join key is a `ScheduledTaskId`: a
  scheduled routine is an execution with no session, so borrowing that bus would mean minting a
  `SessionId` for something that is not a session. It therefore follows `ScheduledExecutionGuard`
  instead — same package, in-memory implementation, distributed by swapping the implementation.

  Publishing and subscribing are deliberately split between two types. `ScheduledTaskManager.cancel`
  / `.interrupt` publish, because those are the two places a person asked for a stop;
  `SchedulingEngine` subscribes and hands the request to its own executor. Had `RoutineExecutor` done
  both, its `shutdown()` — which stops everything in flight here — would have broadcast that to the
  cluster and stopped runs on nodes that were not shutting down. Delivery is at-least-once and may
  echo to the publisher, which is harmless because re-tripping a tripped signal is a no-op, and a
  publish that fails is logged rather than allowed to abort the cancellation it was part of.

  Two implementations ship: `LOCAL_ONLY` (the default — on one node the caller's own interrupt has
  already reached the only place a run can be) and `InMemoryScheduledTaskInterruptBus` (one JVM, for
  several engines in a process and for testing the contract without a broker). A cluster-wide one is
  written by the application and reaches the engine through `SchedulingEngineBuilder.interruptBus`,
  `SchedulingSpec.withInterruptBus`, or simply a `ScheduledTaskInterruptBus` bean under the starter —
  the last two exist for the same reason `withTaskRepository` does: an implementation with nowhere to
  be passed would leave hand-building the engine as the only route to a feature whose entire audience
  is multi-node deployments.

  **`ScheduledTaskManager.interrupt` now means less by its return value.** `false` reports that
  nothing was running *on the calling node*, not that nothing was stopped — a fan-out has no answer
  to bring back, so a run held elsewhere is stopped without it ever returning true.

- **A distributed `ScheduledExecutionGuard` can now reach an assembled stack** —
  `SchedulingSpec.withExecutionGuard`, plus a `ScheduledExecutionGuard` bean under the starter.
  `SchedulingEngineBuilder` has always taken one, but nothing between an application and that builder
  passed it along, so the seam that decides *which node may start a fire* was reachable only by
  hand-building the engine and giving up the stack's ordered teardown. Same gap, same shape and same
  fix as the interrupt bus above, which guards the opposite end of a run.

- **`ScheduledTaskManager.builder()`** — the manager's collaborators outgrew what a constructor may
  take (Checkstyle stops at seven), and the eighth is the one a cluster has to supply. Rather than
  choose which of the two cluster seams gets to be the last positional argument, both reach the
  manager through the builder, where each defaults to its single-node answer. The existing
  constructors are unchanged and now delegate to it.

#### Memory — a backend seam at service altitude

- **`PeerMemory` and five capability tiers** (`at.aimon.core.memory`) — `MemorySnapshotReader`
  (SNAPSHOT), `MemorySearcher` (SEARCH), the existing `DialecticEngine` (CHAT, adopted unchanged),
  `ObservationRecorder` (OBSERVE) and `MemoryIngestor` (INGEST), each with a request value object.
  This is now the seam a memory backend is replaced at. The storage SPI is **unchanged and still
  supported** — `ObservationStore` / `RepresentationStore` / `WorkspaceStore` keep every signature —
  but it is demoted to the *materials* the default backend is built from, which `StoreBackedPeerMemory`
  does. The demotion is checkable rather than asserted: an ArchUnit rule forbids any tier signature
  from naming a store, so a backend with no store at all is expressible.

  Which capabilities a backend has is **computed** from its tier accessors by
  `MemoryCapabilities.of(...)`, a static utility. `PeerMemory` deliberately has no `capabilities()`
  method and a rule keeps it that way: a declared set is a second source of truth, and the two
  disagree not at assembly but at the first call, after a tool has been registered and offered to
  the model.

  Losses *inside* a tier are separate and each says so on its own —
  `MemorySnapshot.observationsAvailable` / `confidenceAvailable`, `MemoryHit.confidenceAvailable`,
  `MemorySearcher.ranksByScore()`, `MemorySearcher.narrowsBySession()`,
  `ObservationRecorder.storesConfidence()`. The last two of those govern the query's two narrowing
  axes: a backend that cannot score **rejects** a positive `MemorySearchQuery.minScore`, and one that
  cannot confine a search to a session rejects a `MemorySearchQuery.sessionId`, rather than either
  being ignored — a filter that silently did not run reads as one that did.
  `MemorySearchQuery.observer` is deliberately not in that family: it names who is asking rather than
  promising a smaller result, so a backend that does not read it has not failed to keep a promise.

- **`ObservationType` gains `INDUCTIVE` and `CONTRADICTION`**, with base confidences `0.4` and `0.3`.
  Two values collapsed distinctions a memory backend can express — an inference from a pattern and a
  recorded conflict both filed as `DEDUCTIVE`. Nothing in the tree switches exhaustively over this
  enum, so existing code is unaffected.

  **The in-tree producers still emit only the original two, and that is now enforced rather than
  incidental.** All three of them — `ObserveTool`, `DeriverObservationCreateTool` and `LlmDeriver` —
  offer exactly `EXPLICIT` and `DEDUCTIVE` (two in a schema `enum`, one in the extraction prompt) and
  used to read the answer back with `ObservationType.valueOf`. That agreed with the advertisement only
  because the other two names did not exist; widening the enum turned all three into parsers that
  accept what they never offered. The schema gate does not cover it — its default mode is `WARN`,
  which logs the mismatch and runs the tool anyway, and `ReActLlmDeriver` calls its tool directly
  without passing the gate at all. Each parser now reads the accepted set from the same list its
  advertisement is built from, so the two cannot drift again. Refusing a name the tool never offered
  is the same rule that makes built-in schemas declare `additionalProperties: false`.

  **This breaks downgrade.** Once an `INDUCTIVE` or `CONTRADICTION` observation has been written to
  file, Mongo or Postgres, an older jar reading it back throws from `valueOf`. That can only happen
  through a backend that classifies more finely than this tree does — no in-tree producer can put one
  there. Neither mitigation is worth taking: folding the new values down on write gives up the
  distinction the widening exists for, and a lenient `valueOf` would have to be added to the jar that
  is already released.

- **`MemorySpec.peerMemory(...)`** — names the backend directly instead of the stores it would be
  built from. Mutually exclusive with the store setters, which stay and are folded into a
  `StoreBackedPeerMemory` by the assembly, so every existing program-assembled spec is unaffected.
  Two of the spec's invariants widened to cover both paths: "needs at least one store" became "needs
  a `PeerMemory` or at least one store", and "per-caller needs a representation store" became
  "per-caller requires the SNAPSHOT capability" — the same rule, said in the vocabulary that now has
  two ways of naming a memory.

- **`MemoryChatTool` is finally registered by the assembly.** It was previously wired only by the
  CLI's hand-written code and `MemorySpec` had nowhere to put a `DialecticEngine`, so no
  stack-assembled deployment could use it however its memory was configured. Registration by
  capability closes that: wherever the CHAT tier exists, the tool appears; where it does not, a
  `memory-chat` degradation says so. The starter's `in-memory` backend declares no `DialecticEngine`
  bean, so that path takes the degradation rather than the tool.

- **`ExecutionMemorySink`** (`at.aimon.core.memory`) and
  `OrcaAgentExecutorFactory.withExecutionMemorySink(...)` — the write counterpart of
  `MemoryContextProvider`. Until now nothing fed a conversation into memory except the CLI's shutdown
  hook, so a memory backend built around a message stream read an empty memory for the life of the
  process. The seam is fed after the transcript is persisted, is fire-and-forget, and passes the same
  `(sessionId, principal)` identity the read seam gets, resolved through the same
  `MemoryPeerResolver` so the two cannot answer for different peers.

  When it fires is `MemorySpec.ingestMode(...)`: `OFF` (the default, and what every stack-assembled
  deployment does today), `SESSION_END` (the whole transcript once at close — the CLI's existing
  behaviour, and its default via `memory.ingest` in the yaml) or `EXECUTION_END`.

  `EXECUTION_END` needs a delta, and a delta needs a watermark, and `Message` has no stable id — so
  the watermark is a message count, held in `TranscriptBuffer` beside the rewind point and dropped by
  `replaceWith` exactly as that is. An execution whose history was rewritten under it (compaction,
  prompt-size recovery) therefore **sends nothing**: sending the summary would feed a paraphrase in as
  conversation, and sending everything would re-run an extraction the backend has already paid for.

- **`RedactingPeerMemory`** — the assembly wraps every backend in it whenever a `RedactionPolicy` is
  configured, and hands on only the wrapper. Redaction used to be guaranteed by an implementation
  (`InMemoryDerivationQueueManager` masks inside `enqueue`, so no caller could route around it); a
  public `MemoryIngestor` would have downgraded that to a documented precondition an application can
  ignore. It masks the four tiers that carry caller-written text outwards — INGEST, OBSERVE, SEARCH
  and **CHAT**, the last of which had no gate anywhere before this — and deliberately leaves SNAPSHOT
  alone, whose query carries peers, a session, a mode and a budget and no text at all. Adapters
  therefore never implement redaction, which is the property that matters once there is more than one
  of them.

#### Other

- **`TaskResultStore`** (`at.aimon.core.subagent.task`) — the background-task surface's missing half.
  Lifecycle was already durable in `BackgroundTaskStore` and incremental output in `TaskOutputStore`,
  but the **final result** lived in a node-local `CompletableFuture` map, so a task started on another
  node was listable and stoppable yet unreadable, and a restart lost every result. Four pieces, keyed
  by the same `taskId` as the other three stores: `TaskResult` (a projection, not the result object),
  the SPI, `InMemoryTaskResultStore` (LRU, 256) and `VfsTaskResultStore` (`.aimon/task-result`,
  no envelope — unlike the snapshot store there is no owner tag to carry, because authorization stays
  in `ScopedSubagentTaskController`), plus `TaskResultCodec` / `JsonTaskResultCodec` (`FORMAT_VERSION
  = 1`; an unrecognised `CompletionReason` degrades to `COMPLETED`/`ERROR` rather than discarding the
  answer, while a version mismatch is rejected).

  Three things about it are load-bearing. **The result is saved before the terminal state transition**,
  on both write paths — the finalizer and the pool-rejection path, which never reaches the finalizer —
  so observing a terminal state guarantees the result is already readable, and terminal-with-no-result
  unambiguously means the task produced none. `AgentOutput`'s poll therefore reads state first and the
  result second, never the reverse. **`TaskResult` is a projection**: it drops the `SessionSnapshot`
  (already persisted per-`taskId` by `SessionSnapshotStore` — storing it again would repeat the record
  bloat this work exists to avoid) and the cost, keeping success, answer-or-error, `CompletionReason`,
  iteration count, duration, tokens and a `summaryTruncated` flag. **The storage
  cap is wider than the inline cap** — `TaskResult.DEFAULT_MAX_SUMMARY_CHARS` is 128,000 against
  `SubagentResultFormatter.DEFAULT_MAX_CHARS`'s 32,000, tail-keep in both — so persistence never
  discards text the inline path would have shown; a test pins the ordering of the two constants.

  Wiring: `OrcaAgentRuntimeFactory.withTaskResultStoreFactory(..)` / `withDistributedTaskResultStore()`,
  defaulting to in-memory. Not wiring a store is a supported configuration — `AgentOutput` then says
  result retention is not configured rather than reporting an empty result.
- **`/revoke` (`RevokeApprovalsCommand`)** — drops cached skill approvals for the current session;
  `--agent` drops the agent-wide ones too. Registered whenever an approval store is configured.
  Revoking never weakens security: on a cache miss the policy is consulted again.
- **`docs/backlog/`** — where a finished piece of work registers what it deferred, and the authority
  on what is open (`spring-boot-starter-open-items.md` holds B-1…B-34: 34 registered, 4 open, 25
  closed, 5 dissolved). Design documents' P1/P2 and open-issue tables are frozen and point here;
  rebuilding the register from source rather than copying those tables is what caught three drifted
  rows, including one already-closed item. **"Dissolved" is not "closed"** — a closed item was fixed,
  a dissolved one was never there, and collapsing the two would report a problem solved when the
  truth is there was no problem. `README.md` carries the rules the sweep paid for, each one a check
  the previous pass had skipped: a cited line number is not a checked rationale, a true rationale is
  not a checked severity, a right severity is not a checked *scope*, a written prescription is not a
  tested one, and a type's construction sites must be counted before its documented behaviour is
  quoted (two items cited real lines in types nothing constructs).
- **`AgentDefinitionVersion`** (`at.aimon.core.agent`) — a SHA-256 over a canonical rendering of an
  `Agent` (name, max iterations, sampling `LlmModel`, tags, definition variables, system prompt),
  truncated to 16 hex characters, with tags and variables sorted so ordering cannot reach the digest
  and absent optionals rendered as `""` so an absent key cannot collide with an empty value.
  `ScheduledTask.getAgentDefinitionVersion()` carries it (`Optional`, preserved by both `withEnabled`
  and `withLastExecutedAt` — the second runs after every fire, so dropping it there would read as
  "never recorded"), `ScheduleTaskTool.forAgent(manager, agent)` stamps new tasks, and `RoutineExecutor`
  logs the comparison at fire time: `WARN` with both versions when they differ, `DEBUG` when they
  match, nothing when the task carries no version or the runtime is unregistered. `boundRuntimeId` is
  a *binding*, not an identity — it resolves to whatever runtime the registry holds at fire time, and
  the old definition is still deliberately not pinned, because a task quietly running a prompt its
  owner has since rewritten is the worse of the two failures. What was missing was the ability to
  *say* it changed. A **change detector, not a provenance record**: equal versions mean those fields
  are unchanged, not that the same file produced them, and they say nothing about resolved tools.
  `ScheduleTaskTool` refuses to stamp when the bound id names a different agent than the tool holds
  (comparing the agent-name segment alone, so `agent:<name>:<tenant>` still matches) — recording
  nothing is the documented harmless case, recording the wrong thing would report drift on every run.
- **`ResourceTreeListing`** (`at.aimon.core.skill.repository`) — `enumerated(files)` / `empty()` /
  `unsupported(protocol)`, read back through `getFiles()`, `isEnumerated()`, `getUnsupportedProtocol()`.
  It deliberately has **no `isEmpty()`**: that method would be the same conflation under a new name.
- **`close()` on `DefaultHookExecutor` and `DefaultHookExecutionManager`**, plus
  `TeardownPhase.HOOK_EXECUTOR` between `HOOK_HOT_RELOAD` and `SKILL_HOOK_SHELL`. Each releases
  **only** the pool it created itself — an injected executor stays the caller's even when it happens
  to be `AutoCloseable`, since ownership rather than type decides. Hygiene rather than a leak (those
  threads are daemons and a cached pool retires idle workers after 60s); what it buys is the
  scope-model rule that the creator releases what it created, which starts to matter once a host tears
  a whole stack down and rebuilds it.
- **`AimonStack.agentDescriptors()` / the `AimonAgents.list()` bean** and
  **`AgentRuntimeResolver.trackedIds()`** — the two enumerating views over what a deployment holds,
  and they answer different questions: which agents this deployment *has*, versus which runtimes exist
  on this node right now. Both javadocs say so, and `AimonAgents` carries it as a heading.

---

### Changed

#### Breaking

**Every deprecated symbol is removed**

The repository now contains **no `@Deprecated`**. Ten symbols were deleted outright, and one —
`SubagentExecutionManager.getBackgroundTaskManager()` — was first un-deprecated for lack of anywhere
to move, then deleted once it had somewhere (below). Unlike the rest of this section these break
source compatibility against a **published** release (0.2.1), so each is listed with what to call
instead.

| Removed | Replacement |
|---|---|
| `ArtifactCollector.CONTEXT_KEY` | `at.aimon.core.tools.ToolContextKeys.ARTIFACT_COLLECTOR` — typed, so `context.get(key)` needs no cast |
| `OrcaAgentExecutorFactory.create(LlmClient)` and the `createDefaultTranscriptManager()` hook behind it | `create(LlmClient, TranscriptManager)` with a manager over the host's own `SessionRecordStore` |
| `BackendConnectionException(String, Throwable)` | `BackendConnectionException(BackendType, Throwable)` |
| `PostToolContext.getToolUseResult()` | `getCurrentToolUseResult()` / `getOriginalToolUseResult()` |
| `PreToolContext.getToolUse()` | `getCurrentToolUse()` / `getOriginalToolUse()` |
| `ExecutionOptions.getDrainTimeout()` and `Builder.drainTimeout(..)` | `maxCaptureBytes` — see below |
| `SkillHookEnv.AIMON_AGENT_EXECUTION_CONTEXT_ID` | `AIMON_AGENT_RUNTIME_ID` |
| `at.aimon.core.skill.hook.declarative.ToolMatcher` | `ToolInputPredicate` |
| `SkillPreflightScanner.scan(List, AgentRuntimeId, Principal)` | `scan(List, AgentRuntimeId, SessionId, Principal)`, passing `null` where there genuinely is no session |

**`IdempotencyStore` gains an abstract method**

`boolean acquireHolder(String key, String holderId, Duration ttl)` is added without a `default`, so an
implementation outside this repository **stops compiling** until it supplies one. That is deliberate: a
`default` returning `false` would compile everywhere and silently opt every such backend out of
holder-loss detection for forwarded turns, which is the defect the method exists to close — a silent
wrong answer where a compile error is available. What to implement is in the method's javadoc; the four
in-tree backends are worked examples, and the contract is one conditional write (name a holder on a
holderless `IN_FLIGHT` entry, atomically, refusing everything else). See [Fixed](#fixed) for why.

Three of these deserve more than a row.

One further removal was never `@Deprecated` and is listed here because it breaks the same published
surface: **`OrcaToolProviderContext.getDependencies()`**. It returned the whole
`OrcaProviderDependencies` aggregate instead of one collaborator from it — a bypass around the
seventeen typed accessors beside it — and had **no caller in main or test sources**, across
`.getDependencies()` and `::getDependencies` alike. Replacement is the typed accessor for whatever was
actually wanted (`getSubagentRegistry()`, `getCredentialStore()`, …); the composition behind them is
unchanged. `OrcaCommandProviderContext` keeps its identical method deliberately — it lives in
`agent.impl.orca`, which is not part of the promised surface.

- **`create(LlmClient)` did not merely deprecate a signature, it silently lost data.** It substituted
  a factory-private `InMemorySessionRecordStore`, so an application that had configured Mongo,
  Postgres or Redis still discarded every transcript at shutdown, with a WARN as the only signal.
  Removing the overload converts that into a compile error, which is the whole point.
- **`ExecutionOptions.drainTimeout` was inert, not merely superseded.** Since the file-backed capture
  in `LocalShell` (issue #13) the child writes to a temp file read after it exits — there is no pipe
  to drain, so the value was read by nobody. A setting that changes nothing is worse than one that is
  gone. The identically named `SessionSpec.drainTimeout` in `aimon-bootstrap` is **unrelated and
  still live**; do not migrate it.
- **`AIMON_AGENT_EXECUTION_CONTEXT_ID` was the last exported legacy alias**, and its existence made
  the rule ambiguous. `AIMON_SESSION_ID` had already chosen the other policy — the pre-restructure
  `AIMON_CONVERSATION_ID` is *not* exported, so a handler reading it finds it unset rather than
  quietly receiving a value that now means something else. One rule for every name in `SkillHookEnv`
  is better than a rule and an exception.

**`SubagentExecutionManager.getBackgroundTaskManager()` is gone, and so is `BackgroundTaskManager`
itself** (with `BackgroundTaskStatus`). It had been un-deprecated earlier in this cycle because it
was the only way to obtain what a background task produced — `BackgroundTask`, the record
`BackgroundTaskStore` persists, carries lifecycle metadata but no output — and `@Deprecated` means
"move off this" when there is nowhere to move. There is now somewhere: `TaskResultStore` (see
[Added](#other)). With the accessor gone the holder had no readers, and keeping it would have kept a
`ConcurrentHashMap` that retained every completed `SubagentExecutionResult` — each with a full
transcript attached — for the life of the process.

Replacement for a caller that used it to read a result: none is needed at the call site, because
`AgentOutput` no longer takes the manager. A host that wired its own `AgentOutputTool` passes
`SubagentTaskController` + `TaskOutputStore` (+ optionally `TaskResultStore`) instead. Design:
[`docs/design/subagent/background-task-result-persistence.md`](docs/design/subagent/background-task-result-persistence.md).

**Tools**

- `at.aimon.core.agent.tool.ConcurrencyPolicy` → **`ConcurrencyBehavior`**, `Tool#getConcurrencyPolicy()`
  → **`getConcurrencyBehavior()`**. This enum shipped, so grep for the old method name: an override
  carrying `@Override` fails to compile, but one written **without** it compiles clean, stops
  overriding anything, and silently falls back to `SEQUENTIAL`.
- `SideEffectPolicy` → **`SideEffectLevel`**, `Tool#getSideEffectPolicy()` → **`getSideEffectLevel()`**,
  `OrcaAgentExecutorFactory#withMaxSideEffectPolicy(..)` → **`withMaxSideEffectLevel(..)`**. Never
  released; no migration. The suffix now carries the one real distinction: `*Level` is an **ordered**
  trait that is compared, `*Behavior` an **unordered** set of alternatives.
- **`SideEffectLevel.IDEMPOTENT` is gone** — the scale is two rungs, `READ_ONLY < MUTATING`.
  Idempotency is not a *degree* of side effect; ranking it below `MUTATING` made a ceiling set to
  `IDEMPOTENT` wave through idempotent-but-destructive tools (a delete keyed by id is idempotent).
  Nothing declared it. Destructiveness returns as its own axis above; idempotency returns when
  something reads it.
- **`ToolPermissionValidator`** — `validate(String, Map, List, CustomToolPermissionRule)` becomes
  `validate(Tool, ToolInput, ToolContext, List)`, and `validateOrThrow` follows. The name-only check
  (tool listing, skill `allowed-tools` gating) is now `validateByName` / `validateByNameOrThrow`.
- **`CustomToolPermissionRule`** — `isAllowed(Map, List<AllowedTool>)` becomes
  `isAllowed(ToolInput, ToolContext, List<AllowedTool>)`.
- **`SideEffectApprovalGate.denialReason`** — `(Tool, ToolContext)` becomes
  `(Tool, ToolUse, ToolContext)`; callers must pass the `ToolUse` they are about to dispatch.
- **`BashExecutor`, `ProcessBashExecutor`, `VirtualShellBashExecutor` deleted**; `BashTool`'s
  constructors take a `VirtualShell`. A tool provider reaches the configured shell through the new
  `OrcaToolProviderContext.getShell()`.
- **`OrcaAgentExecutorFactory.createDefaultCommandExecutionManager`** takes a second parameter:
  `(LlmClient, ToolExecutionManager)`. The one-arg `DefaultCommandExecutionManager(LlmClient)` still
  exists and still wires an unrestricted manager.

**Session (routing / SPIs)**

- **`at.aimon.core:aimon-session-base` no longer exists** — depend on `aimon-session-routing`. Most
  consumers never name it: `aimon-bootstrap` and `aimon-spring-boot-starter` both `api(...)` it.
- **`SubmitDisposition.Kind.QUEUED` → `FORWARDED`**, `queued(TurnId, CompletionStage<AgentExecutionResult>)`,
  and `getFuture()` is mandatory, returning a bare `CompletionStage` rather than `Optional`.
- **`SubmitDisposition.executedLocally` / `queued` take the `TurnId` first**; `SessionEventRelay`'s
  constructor takes it second.
- **Removed from the record SPI**: `setAgentRef` (→ `provision(id, agentRef)`, which binds only when
  unbound), `updateCompactionFailureCount` (→ `provision(id)`, or read via `load` and write back
  through the lease-fenced `records()`), `save(SessionRecord)`, `setSessionTotals`, `setBudgetOverride`
  (→ the single `setTotalsAndBudgetOverride`).
- **Deleted**: `ConversationStatePersistence`, `PersistedConversationState`,
  `RepositoryConversationStatePersistence`; `ConversationLock`, `InMemoryConversationLock`,
  `ConversationLockException`; `BindingResolver` (135 LOC — once `claim()` returns
  `Acquired(lease, view)` both its callers are satisfied by that return value);
  `at.aimon.core.agent.compact.RepositoryCompactionFailureStore` (no production wiring; a
  multi-instance deployment reimplements it in ~40 lines against `SessionStore.load` +
  `records()` — no atomic primitive needed, since compaction runs inside a turn and the instance
  recording a failure is by construction the session's single writer).
- **`SessionSnapshot` carries the transcript only** — `getCompactionFailureCount()` and the four-arg
  `of(...)` are gone, and `toSession()` yields a record with every side field at its default, which is
  what makes merging rather than overwriting mandatory. The persisted field is untouched and
  preserved by `mergeFromSnapshot`.
- **`DefaultLiveSession`'s and `LiveSessionFactory`'s last constructor parameter is a
  `SessionRecordStore`** (was a `ConversationStatePersistence`), nullable in both.
- All `SessionRecordStore`, `SessionLeaseStore`, `SessionInbox`, `SessionSignalBus`,
  `SessionSnapshotStore` and `SessionSnapshotCodec` implementations outside this repo **must rename
  their types, overrides and imports**. No deprecated aliases; backward compatibility is not
  maintained across this restructure.

**Execution identity**

- **A subagent fork publishes `EXECUTION_ID`, not a fabricated `SESSION_ID`** — breaking for tools
  reading `ToolContextKeys.SESSION_ID` inside a fork. A `SessionId` means a durable record plus a
  cluster-unique lease, and a fork is entitled to neither. What the publication was *for* was
  partitioning, which `subagent:<name>:<uuid>` does just as well; `TodoWriteTool.CONTEXT_ID_KEY` now
  keys on it. A **resumed** fork keeps the identity of the run it continues, derived from the
  snapshot's transcript label — generating a fresh one would split the todo bucket at the
  suspend/resume boundary.
- **`SkillExecutionContext.executionId` is required.** Mandatory rather than optional on purpose: an
  optional field leaves the executor a reason to keep minting one when the caller stays silent.
  `SkillBackedCommandExecutor` generates `skill:<name>:<uuid>` per *invocation*.
- **`OnSessionStartContext.getSessionId()` / `OnSessionEndContext.getSessionId()` return
  `Optional<SessionId>`**; `ToolContextEnrichmentInfo.getSessionId()` likewise, with an
  `Optional<ExecutionId>` beside it. The pair is deliberately **not** cross-validated — rejecting the
  empty pair is exactly what drives a caller to fabricate. Enrichers wanting the user's session read
  `getInvokingSessionId().or(this::getSessionId)`.
- **`PreCompactContext.sessionIdValue` is optional**, defaulting to `""`; it stays a `String` because
  that shape is part of the declarative env contract.
- **`AIMON_SESSION_ID` can now be empty** for `onSessionStart` / `onSessionEnd` / `preCompact` —
  read `AIMON_EXECUTION_ID` in that case. Previously these firings exported a fabricated `rewake:`
  string, so a script could not detect the situation at all.
- **`${AIMON_SESSION_ID}` renders empty inside a subagent fork** and the warning names
  `${AIMON_EXECUTION_ID}` as the replacement.
- **`${AIMON_SESSION_ID}` is reclaimed as a render variable.** It spent one release as a deprecated
  alias of `${AIMON_AGENT_RUNTIME_ID}`; the alias was **withdrawn, not re-pointed**, so a skill body
  that ignored the `WARN` now receives the per-session value the name always promised. This is the
  one rename in this block that changes runtime behaviour rather than only breaking compilation, and
  it is the fix: `/tmp/work/${AIMON_SESSION_ID}` is now correct where it used to collide across
  concurrent sessions of one agent.
- **`AIMON_CONVERSATION_ID` is gone and no alias is exported** — a handler reading it finds it unset
  rather than silently receiving a value that means something else.
- **`InvokingSessionAccess.idToPropagate` reads `SESSION_ID` only when `EXECUTION_ID` is absent.**
  Precedence is unchanged; the guard makes crossing the two senses of a `SessionId` structurally
  impossible. The second read is deliberately **not** deleted: for a session's turn it is the origin
  of every user-initiated reach, and removing it would stop user-granted approvals from reaching forks.
- **`G10 death-spiral guard counts iterations`** — `OrcaAgentExecutor.MAX_CONSECUTIVE_STALLED_TURNS`
  → `MAX_CONSECUTIVE_STALLED_ITERATIONS` (value still 3). The abort message changed with it:
  `"… consecutive tool-only turns made no progress"` → `"… consecutive tool-only iterations made no
  progress"`.
- **`LoopTransitionReason.NEXT_TURN` → `NEXT_ITERATION`** — operator-visible: anything parsing the
  `loop.transition` tracing attribute sees the new string.
- **`PendingTurnRegistry.listByContext(...)` → `listByAgentRuntime(...)`** is an interface method;
  custom implementations must rename the override.
- **`ToolContextKeys.EXECUTION_CONTEXT_ID` → `AGENT_RUNTIME_ID`**, key string
  `"executionContextId"` → `"agentRuntimeId"` (in-process only, never persisted).
- **`SkillPreflightScanner.scan(toolUses, agentRuntimeId, sessionId, principal)`** — the three-arg
  overload remains, `@Deprecated`, delegating with a null session id.

**LLM / skills**

- **`LlmClient.isConfigured()` is removed.** No implementation could return `false`:
  `AnthropicLlmClient` answered a literal `true` with a comment saying why, and `OpenAILlmClient`
  performed `getApiKey() != null && !isBlank()` — **both halves already invariants**, since
  `OpenAIConfig`'s constructor does `requireNonNull` and then throws on `isBlank()`. The second is the
  worse of the two: a live-looking condition tells the next maintainer that `false` is reachable.
  Construction *is* the check — holding a client is the proof its config validated, and whether the
  key works is not knowable from configuration at all; that answer comes back from a call, as an
  `LlmClientException`. There was no production caller: every call site in the tree was a test
  assertion, and `AimonHealthIndicator` never names `LlmClient`. Removed with it: 2 provider
  implementations, 5 decorator delegations (`TracingLlmClient`, `LoggingLlmClient`, `MeteringLlmClient`,
  `TaggingLlmClient`, `BoundMetadataLlmClient`) and 74 test/sample stub overrides — 81 method bodies.
  **Migration**: delete the override. Leaving it with `@Override` is a compile error, leaving it
  without is harmless dead code; nothing calls it either way. There is no replacement — validate in
  your config's constructor and let a failed call report a bad key.
- **`ClasspathResourceTreeWalker.listFiles(...)` is now `list(...)`**, both overloads returning
  `ResourceTreeListing` instead of `List<String>`. The rename is the point: a changed return type
  alone would let every call site keep compiling while quietly changing meaning.

**Filesystem**

- **`SizeLimitedOutputStream` is `at.aimon.core.filesystem.SizeLimitedOutputStream`**, moved out of
  `…filesystem.impl.local`. Import-only for anyone who was reaching into an `impl` package they were
  not supposed to name.
- **GridFS behaves like a filesystem on the three operations where it used to behave like a bucket.**
  Source compatibility is unaffected — every signature is what it was — but the answers changed, and
  they changed towards `LocalFileSystem`, whose behaviour the shared contract test now holds both to:
  - `list(dir)` returns **subdirectories as well as files**. It previously returned only the direct
    file entries, so a caller walking a tree saw nothing below the first level.
  - `list(dir)` / `listRecursive(dir)` on a path that is not a directory now throw —
    `FileNotFoundException` when nothing is there, `InvalidPathException` when a *file* is there.
    Both used to return an empty list, which reads as "an empty directory".
  - `getMetadata(dir)` and `exists(dir)` answer for directories instead of reporting them missing.
  A deployment written against the old answers keeps compiling and starts getting better ones; a
  deployment that *relied* on directories being invisible is the case to check.

**Memory**

- **`RepresentationMemoryContextProvider` is `SnapshotMemoryContextProvider`**, and it takes a
  `MemorySnapshotReader` rather than a `RepresentationStore`. The old name said it read
  `Representation`s; a backend that computes its snapshot on read has no such type, so the name was
  wrong for every backend but one. `SnapshotMemoryContextProvider.readerOver(store)` builds the tier
  over a store for callers assembling the default backend by hand — a second *constructor* was
  rejected because it would be ambiguous for a `null` argument and would have implied the store and
  the tier are interchangeable, which is what the rename denies. Behaviour is unchanged.
- **`ObserveTool`'s input schema now depends on the backend.** When
  `ObservationRecorder.storesConfidence()` is `false`, the `confidence` parameter is removed from the
  schema and omitted from the rendered result, because echoing back a number the backend discarded
  tells the model its value was kept. The default backend stores confidence, so a deployment running
  today sees the schema it saw before.
- **`MemoryAssembly.CAPABILITY_WRITE_PATH` is `CAPABILITY_INGEST`, and its value is `"memory-ingest"`
  rather than `"memory-write-path"`.** The old key named a direction; what is actually missing is a
  capability, and it now has four siblings — `memory-snapshot`, `memory-search`, `memory-chat`,
  `memory-observe` — one per tier the backend does not serve, each with a sentence saying what the
  deployment loses. `memory-tools` and `memory-redaction` keep their names and values. Degradation
  keys are public API because a deployment reads them back with `stack.degradations().has(...)`;
  they are not frozen names, because nothing persists them.
- **`OrcaMemoryToolProvider` takes a `PeerMemory`** and registers by capability. Its store-taking
  constructor is gone rather than kept as a convenience: the class is in an internal package
  (`at.aimon.core.agent.impl.orca.tool`), so it is not part of the published surface and there is no
  out-of-tree source for a compatibility constructor to keep compiling. A caller holding stores writes
  `StoreBackedPeerMemory.builder()`.
- **The three memory tools take a store through a named factory, not a second constructor:**
  `MemoryRecallTool.overStore(representationStore)`, `MemorySearchTool.overStore(observationStore[,
  redaction])` and `ObserveTool.overStore(observationStore[, redaction])` replace the store-taking
  constructors. A store no longer appears in any constructor signature: every constructor left on the
  three takes a tier. Two of them keep their with-and-without-`RedactionPolicy` pair, which was never
  the ambiguous axis. `MemoryChatTool` is untouched — it takes a `DialecticEngine` and never had a
  store constructor to lose, so this is three tools, not the four the memory tool set has.

  Keeping both as constructors would have made a store and a tier overloads of each other: ambiguous
  for any caller passing a literal `null`, and — the part that matters more — reading as a claim that
  the two are interchangeable, which is the one thing this whole seam exists to deny.
  `SnapshotMemoryContextProvider.readerOver(...)` had already made that call for the same reason; the
  tools now follow it instead of contradicting it.
- **`TeardownPhase` moves the memory block from the front of shutdown to after `CHECKPOINTS`, and adds
  `MEMORY_BACKEND` at the end of it.** Declaration order *is* the shutdown order, so this is a behaviour
  change rather than a rename, and it is listed here for a deployment that depends on the old sequence.

  The old placement fitted the only writer that existed: a CLI hook that dumped the whole transcript
  into the derivation queue as the process exited. It does not fit a memory fed as executions end —
  both ingest modes fire while sessions are draining, so a memory block that had already run would
  hand the last of them a closed backend and a stopped queue. The observable change is that session
  drain and checkpoint flush now finish *before* the final derivation, which also makes that
  derivation read a completely written transcript. It can read it at all because the record store is
  application-scoped and `SESSIONS` does not close it — measured in `AimonStackBuilderTest` rather
  than assumed, because the design had it as an unverified premise.

- **`AimonStackSpec` rejects `MemorySpec` + `ExecutorSpec.memoryContextProvider` on the wider test.**
  The guard used to ask whether the spec named a representation store; it now asks whether the spec
  can produce a snapshot at all, which is the question it meant. A spec naming a `PeerMemory` that
  serves SNAPSHOT used to slip past it and end up with two injection providers, one silently dropped.

#### Non-breaking

- **`aimon-scheduling-quartz` now ships its own connection pool, and it is HikariCP.** Quartz 2.5
  moved `com.mchange:c3p0` and `com.zaxxer:HikariCP` from `compile` to `provided`, so a pool no
  longer arrives with the scheduler. Nothing in this repository had ever chosen c3p0 — it was a
  transitive of 2.3.2, named in no build file, no source file and no document — while HikariCP is
  already the pool `aimon-memory-postgres` and `aimon-session-postgres` use. So the module declares
  HikariCP and `QuartzTaskSchedulerBuilder` names the provider (`…dataSource.aimonDS.provider =
  hikaricp`) instead of falling through to Quartz's c3p0 default, which would now fail to build a
  scheduler with a `ClassNotFoundException` naming a library the project never picked.
  **One behaviour changes for callers**: HikariCP loads the JDBC driver class while the pool is
  being configured, where c3p0 deferred it to first use, so `jdbcJobStore(url, driver)` with a
  driver that is not on the classpath now fails in `build()` rather than at the first database
  access. That is stricter, and it caught something immediately — the module's two JDBC job store
  tests named `org.h2.Driver` and `org.postgresql.Driver` with **neither on the test classpath**,
  and had been passing on c3p0's laziness. They now carry both drivers at `testRuntimeOnly`. This is
  the second time that blind spot has been recorded here; the `dataSourceClass` test's own comment
  is the first.

- **The Redis and Postgres inboxes stopped hand-mapping `SubmitOptions`.** Both called
  `SubmitOptionsCodec` instead, which the rewind work had already added and which the Mongo inbox
  cannot use — its currency is a BSON `Document`, not an `ObjectNode`. Three hand-written copies of
  one mapping therefore become one shared codec and one deliberate second representation, and what
  keeps those two honest is that `SubmitOptionsCodec` now publishes its field names
  (`TOP_LEVEL_FIELDS`, `PRINCIPAL_FIELDS`, `LLM_CALL_METADATA_FIELDS`) and the Mongo codec's test
  asserts its key sets against them rather than against literals of its own. The core-side twin
  asserts the same three sets against the declared properties of `SubmitOptions`, `Principal` and
  `LlmCallMetadata`, so a **new** property fails there and handling it in the shared codec alone
  fails in the Mongo test. **Nothing on the wire changed**: the three field name / shape sets were
  already identical, which is what made converging them a deletion rather than a migration.
- **`SubmitOptionsCodec` gained `encode(SubmitOptions, ObjectMapper)` and
  `decode(JsonNode, ObjectMapper)`**; the existing no-mapper forms delegate to its private one, so
  the rewind point is untouched. The parameter is not decoration. `systemPromptVariables` and
  `executionAttributes` are `Map<String, Object>`, so the mapper's configuration is part of what
  reaches the wire, and both inboxes let the application supply one (defaulting to a mapper with
  `JavaTimeModule` registered). Had the convergence above used the codec's private mapper, one
  subtree of a document would have followed different rules from the document around it, for
  temporal values only — invisible to a round-trip test, which puts the same mapper on both sides.
  The one behaviour that does change: a malformed `principal` inside `submitOptions` now fails as
  `SessionSnapshotCodecException` rather than a raw `NullPointerException`. Both are unchecked, both
  fail the decode, and no test pinned the old type.

- **`ToolExecutionManager.getMaxSideEffectLevel()`** is a new interface `default` returning the
  unrestricted ceiling, so no implementation must change. `DefaultSubagentExecutor` and
  `LlmSkillExecutor` now filter their definition lists by it, closing two holes: a fork was shown
  mutating tools the shared manager would refuse (a wasted iteration), and a user-invoked `/slash`
  skill got a `new DefaultToolExecutionManager()` that permitted everything (a real hole — the skill
  runs against the agent's real `ToolRegistry`). The ceiling is read from the manager that would do
  the refusing, never configured twice; a test pins the sharing by **identity**.
- **A `/slash` skill's tool calls take the agent's pipeline.** `LlmSkillExecutor` dispatches through
  `SkillToolDispatcher` instead of calling `ToolExecutionManager.executeAll(...)` directly, so
  permission hooks → approval gate → `PreTool` → execute → `PostTool` all run. A permission violation
  is now one tool's error observation rather than the end of the skill. Embedders driving
  `LlmSkillExecutor` with no agent runtime bind no dispatcher and keep the old behaviour.
  `ReActLlmDeriver` remains the one loop calling `Tool.execute` directly, and its javadoc now says
  why: its tool set is closed and the only side effect reachable is the `ObservationStore`, while
  derivation runs unattended where an `ASK` resolves to deny. **A new deriver tool may write to the
  observation store and nothing else.**
- **The side-effect approval prompt shows the call** — `'Bash(command=rm -rf build)'`, arguments
  sorted by key (`ToolUse.getInput()` is a `Map.copyOf`, so unsorted output would differ between
  runs), whitespace flattened, values cut at 60 characters and the list at 200. The **decision still
  keys on the tool alone**, and the prompt says so: *"Approving covers every 'Bash' call for the rest
  of this session, whatever its arguments."*
- **`BashTool`'s `timeout` now kills the process.** The old SPI released the Java-side wait and left
  the process running; `BashTool` now hands `VirtualShell` an `ExecutionOptions` with the real
  timeout and a `maxCaptureBytes` of 1,000,000, so both limits are enforced where the process is.
  `LocalShell` destroys the process **tree** and keeps partial output on interrupt.
  `ShellExecutionException` / `ShellTimeoutException` carry `stdout`, `stderr`, `outputTruncated`.
  `timeout` is clamped to `[1s, 600s]` and the schema declares the range — the lower clamp matters
  because `VirtualShell` reads a non-positive timeout as "wait forever".
- **A non-zero exit code is a value, not an exception.** `BashTool` renders the output and appends
  `[exit code: N]`, or `[timed out after Nms]` with the partial output. A shell that could not run at
  all is still `Command failed: …`, so the three outcomes are told apart by content. `is_error` is
  unchanged — a non-zero exit still sets it. The old "Consider increasing the timeout parameter"
  advice is gone.
- **A JSON `null` no longer fails the turn.** `ToolUse.of(...)` built its map with `Map.copyOf`, which
  throws on a null *value*, upstream of `ToolInput` and so beyond any `ToolResult.error`. Both types
  now drop null-valued entries. Contract consequence: **a parameter present with a null value reads
  as absent** — `has(...)` is false and the gate reports a missing `required`, not a type violation.
- **`aimon-cli` assembles through `aimon-bootstrap`.** `AgentSetupFactory` keeps only what is bound to
  the terminal; `create()` is 104 lines and `AgentSetup.close()` is `stack.close()`. Two behaviour
  changes: `DefaultLiveSession` now receives the real hook execution manager instead of `null`, so
  **`OnSessionStart` / `OnSessionEnd` fire in the CLI for the first time** (nothing changes for a
  default install, which registers only `PRE_TOOL`, `POST_TOOL` and `SUBAGENT_START`); and bundled
  skills resolve their classpath root from the agent's own name (`agents/<agent name>/skills`) rather
  than the configured one, which is already what `AgentRuntimeId` derives from.
- **`ScheduledTaskManager.executeTask` is now `public`** — it is the callback an external
  `TaskScheduler` fires into, and the documented wiring
  (`.taskExecutor(taskId -> taskManager.executeTask(taskId))`) could not have compiled from another
  package. Pinned by `ExternalSchedulerWiringTest`, which lives in a different package on purpose.
- **`SchedulingEngineBuilder.executionGuard(ScheduledExecutionGuard)`** — there was previously no
  supported path to a distributed guard at all, since the builder used the constructor that
  hardcodes the in-memory one and `SchedulingEngine`'s constructor is package-private. Default
  unchanged (node-local).
- **Scheduled runs carry their agent runtime and owner.** `RoutineExecutor` handed every step an
  empty `ToolContext`, so `ScheduleTask` refused the call and `Task` / `TaskList` / `TaskStop` /
  `AgentOutput` threw or fell back to an unscoped view; both values now come from the task itself and
  survive a cron re-fire. Owner was not merely missing — a routine step scheduling follow-up work
  recorded `Principal.system()`, losing the human one hop in. This widens approval reach on purpose:
  a skill invoked from a routine step now reaches `AgentApprovalStore`, which is what agent scope is
  documented to mean.
- **`RoutineExecutor.buildToolContext` publishes a fresh `ExecutionId` per fire**
  (`routine:<taskId>:<uuid>` — the task id alone would collide across fires and quietly merge two
  runs' per-run state). **A rewake replay** carries `ExecutionId.of("rewake:" + envelopeId)` instead of
  a fabricated `"rewake:<envelopeId>"` session id. `SESSION_ID` / `INVOKING_SESSION_ID` stay unset for
  both.
- **`MemoryToolContextEnricher` omits `memory.sessionId` when there is no session** rather than
  falling back to the run's own id — with no session id, `MemoryRecall(mode=LOCAL)` matches across
  sessions, a superset of what a never-written id could return.
- **`TodoWriteTool.CONTEXT_ID_KEY` is documented as a run identity, not a session id** — the contract
  is the property its two writers share: the id must name **this run and no other**.
- **"turn" now means one thing.** Per `docs/overview/glossary.md` §4: **turn** = one user input,
  **iteration** = one ReAct pass, **execution** = one agent run which may have no session at all.
  `assistant turn` / `user turn` stay — they are LLM message-role vocabulary and the qualifier is what
  disambiguates them. `ExecutionBudget` / `BudgetTracker` are per **execution unit** (turn *or* fork);
  that is exhaustive, not a hedge — main sources construct a `BudgetTracker` in exactly two places.
  `TurnVocabularyArchitectureTest` keeps `Turn` out of identifiers under the trees that run no turn.
- **A suspended turn always has a session** — `PendingTurn.getSessionId()`'s `Optional` was justified
  by callers that cannot exist. Nothing session-less reaches the suspend path. The `Optional` stays
  because the builder does not require the id, so an embedder may omit it; only the justification
  changed. No behaviour change.
- **`SessionRecord` has no append path.** The transcript half is the immutable `SessionTranscript`,
  held by reference so copies share it. `addMessage` / `addUserMessage` / `addAssistantMessage`
  (already `@Deprecated`) are removed — they had **zero** production callers, since every real append
  goes through `TranscriptBuffer`. Never declared on the mutable view, so no interface changed.
  Two `ArchitectureRulesTest` rules hold the split, the second existing because the first can only
  forbid calls to methods that exist.
- **Skill approvals default to the session they were given in.** Answering "y" used to write into a
  store keyed by `AgentRuntimeId`, pre-answering every later session of that agent forever. The chain
  is now consulted **narrow-first**: pending turn → session → agent → configured rules. CLI prompt is
  `Allow skill 'X'? [y/a/N]`; `/approve` and `/deny` default to the session and `--agent` widens
  them; `/revoke` drops the session's, `/revoke --agent` drops both; `/clear` now drops the session's
  approvals along with its history and says so only when a session store was actually wired.
  `SkillApprovalChannel` gains a three-arg `requestApproval(...)` **default** method, so existing
  channels compile and behave as before.
- **A fork inherits the invoking session's decisions, in both directions.** Narrowing the default
  write target broke every fork — a fork shares its parent's `AgentRuntimeId` but has no `SessionId`,
  so it missed both stores and fell to the rule tail's `ASK`, which for a fork means `DENY`. The
  invoking session id is threaded on `ToolContextKeys.INVOKING_SESSION_ID` (read through
  `InvokingSessionAccess`) and on `SubagentExecutionEnvironment` / `SubagentExecutionRequest`, so
  nesting is transitive: a fork spawning a fork hands down the **user's** session. Covers subagent
  forks, skill forks and foreground workflows; background workflows and agent-scoped workflow runners
  inherit nothing, because they outlive the session.
- **The session router drops a session's approvals** on `releaseSession`, on `deleteSession`, and on a
  peer's `EVICT` broadcast (the in-memory store is node-local, so a peer's delete cannot reach this
  node's copy and a later session reusing the id would inherit approvals without asking). Idle-TTL
  eviction and `close()` deliberately do **not** purge — the session survives those, so the answer
  should too. Fail-open. Wired via `SessionRouter.builder().sessionApprovalStore(...)`.
- **MCP startup is bounded by a net rather than by a transport's politeness.** `createClients` waited
  with a bare `future.get()` and `awaitTermination(Long.MAX_VALUE)`, safe only by borrowed luck:
  `StdioMcpTransport` polls `ready()` against a deadline instead of blocking in `readLine()`, so every
  request already returned within `requestTimeout`. Nothing in `createClients` asked for that, and
  `DefaultMcpClientFactory` has `SSE` / `STREAMABLE_HTTP` branches stubbed out waiting to be filled
  in. Every future now shares one deadline of `longest requestTimeout + spawn allowance`, and a worker
  still running when it expires is reported as a failed server rather than waited on. It is a **net,
  not a startup budget** — loose enough that a healthy server cannot trip it, holding no opinion about
  how long startup should take. A *max* rather than a sum because `newCachedThreadPool` has an
  effectively unbounded maximum over a `SynchronousQueue` and `initialize()` sends exactly one
  request: N servers cost one `requestTimeout`, not N of them.
- **The single-server fast path is gone**, so the net covers the most common case. Its one real
  behaviour — rejecting an already-registered name — moved into the parallel path, where it now also
  catches a name repeated *within* one `configs` list; such a duplicate previously overwrote the
  client holding that name and was reported as a success. A server that finishes after being given up
  on is closed rather than left registered.
- **A sampling parameter Anthropic cannot honour is said out loud, once.** `LlmModel` is
  provider-neutral and accepts `temperature` up to `2.0`; Anthropic's range is `0.0`–`1.0` and it has
  no counterpart to `presencePenalty` / `frequencyPenalty` at all, so the client clamped one and
  dropped two — correct behaviour, reported where nobody could see it (the clamp warned on *every*
  request, the penalties left only a `log.debug`). Either way the call **succeeds**, with sampling
  settings other than the ones configured, which is the one failure mode a log line is the only
  defence against. Both paths now go through `reportDivergence`: `WARN`, keyed by parameter **and
  value** (one client serves every agent bound to that provider, so keying on the parameter alone
  would report whichever agent went first and silence the rest), said once rather than once per ReAct
  iteration, bounded at 32 distinct divergences. `LlmModel`'s range check stays where it is — these
  are sanity bounds built at agent-definition load time, so nonsense fails a deployment at startup
  rather than on its first LLM call.
- **`KeyPatternSpanRedactor` normalises the key** (lower-case, then drop `-`, `_`, `.` and spaces)
  instead of enumerating separators. Its fragment list carried `apikey` **and** `api_key` — two
  spellings of one word, having missed the third: `api-key` matched nothing. That is the header Azure
  OpenAI authenticates with and the spelling this project's own property uses. Normalising closes
  `x-api-key` with it and cannot lose a match, since no fragment contains a separator. Over-masking is
  untouched in both directions: `contains` still reads `max-tokens` as a token, which is
  wrong-but-safe, and narrowing it here would drop `headers.x-auth-token`.
- **`FileSystemFactory` constructs the local backend directly.** It reached all three backends through
  `Class.forName`, and the local one's catch clause advised putting `filesystem-local` on the class
  path — an artifact that has never existed. `LocalFileSystem` ships **inside `aimon-core`**, in the
  same module as the factory, so those strings were a compile error postponed to run time with a false
  remedy attached. GridFS and S3 keep their reflection and their hints; those modules really can be
  absent.
- **The `scheduling-durability` degradation is graded rather than unconditional.** No repository says
  the tasks are gone after a restart and a durable scheduler does not change it; a repository over the
  default scheduler says the opposite half is missing — stored tasks survive and nothing is left
  scheduled to fire them, the shape that looks like durability until the hour comes; both halves
  supplied says nothing at all, because whether the supplied implementations are genuinely durable is
  not something the builder can inspect, and it does not guess.
- **`AgentRuntimeExhaustedException` reports both readings.** It carried `entries.size()` and
  `maxEntries` — precisely the pair that reads the same whether every slot is serving someone or none
  is — and asserted *"none of them is idle"*, false in exactly the second case, while its own remedy
  list offered "shorten the idle TTL" one clause later. The message now says `<held> of the <live> are
  held by a caller right now`, and its closing line changed from "as soon as any current holder
  releases" to "or an idle runtime ages out", since the zero-held state has no holder to wait on.
- **The legacy `.aimon/commands/*.md` guard names the workspace root.** `legacyCommandsDirectory` is
  filesystem-relative and therefore identical for every runtime, so on a multi-tenant deployment
  `'.aimon/commands'` alone never said *whose* workspace to clean up; the message now carries
  `fileSystem.getWorkingDirectory()`. "Delete the originals before starting the agent" was false on
  the lazy path, where the agent is being created right then on a request thread, and
  `scripts/migrate-custom-command-to-skill.sh` is a path in the AIMON repository rather than in a
  consumer's deployment. Both now say so. The guard itself stays a hard stop — see the scope note.
- **`PlaywrightLifecycleManager`'s worker thread is a daemon**, via a named `workerThreadFactory(int)`,
  so a Playwright-enabled JVM is no longer held open by it.
- **`gradle/libs.versions.toml` holds one ref per Spring Boot version, not two.** A second pair of keys
  (`spring-boot-plugin`, `dependency-management-plugin`) carried the same two values for `[plugins]`
  alone, with nothing keeping the halves in step, so a Boot bump was two edits that looked like one.
  Collapsed onto `spring-boot` / `spring-dependency-management`; the comment says to split the ref back
  out deliberately if the plugin ever needs to lead or trail the library BOM.

---

### Fixed

- **Cross-node signals reach the holder, not just observers.** Subscriptions were created only inside
  `events(sessionId)`, so a node nobody streamed from received no `INTERRUPT` / `EVICT` / `STATUS`
  for a session it was actively serving — cross-node control worked only when the client happened to
  stream from the node that won the lease. Two user-visible consequences: `interrupt(...)` issued on
  another node did nothing, and `deleteSession(...)` on a peer could not make the holder yield and
  threw after exhausting its retries. Also, a remote `EVICT` now drops the cached
  `sessionId → agentRef` binding, which is positive-only and TTL-less — after a peer's delete nothing
  could ever correct it and every later submit with a different `agentRef` was rejected permanently
  on that node. Subscriptions are released on release / delete / graceful close but deliberately
  **not** on idle eviction, which would reintroduce the second defect.
- **A turn running longer than `idleTtl` no longer closes its own session.** Pinned entries now expire
  through `expireAfter(Expiry)`.
- **A submit that reserved an idempotency key and then lost the session no longer strands the key** —
  `releaseHolder` returns it.
- **Mongo's fencing token survives release.** `release` deleted the lease document, taking the fence
  with it; it now expires the lease in place, with rows removed only by `deleteSession`.
- **`SessionEventRelay` overflow no longer discards the terminal frame.**
- **`closeGracefully` releases the lease of a turn that never started.**
- **Holder loss fails the turn instead of being reported as an eviction**, and reaches every
  subscriber rather than only the node that lost it.
- **A draining node hands the session over** rather than refusing, answering `NOT_HOLDER` so the peer
  can take it.
- **A running turn keeps its session alive** across idle-TTL expiry.
- **A failed lease renewal drops the lease locally in the same call**, and re-proof
  (`requireHeld`) reads the holder rather than extending it. `deleteSession` acquires rather than
  claims, and deletes through the fenced view.
- **The lease is held under the bare `nodeId`, not a per-attempt id** — the idempotency reservation
  keeps its own per-attempt *reserver* id, and the two are no longer conflated
  (`IdempotencyDecision` carries the reserver id; `LeaseRenewer.start(held, touchSlot,
  onExtendFailed)` is the only overload).
- **`submit` takes the node-local turn gate before it touches the store**, and `endTurn` runs before
  `unpin` — the order is load-bearing, because unpinning can evict. A peer's
  `INTERRUPT(SESSION_RELEASED)` now makes the holder yield rather than merely stop.
- **A forward is failed, never abandoned** — `releaseSession` / `deleteSession` complete the pending
  future exceptionally instead of leaving a caller waiting forever. `submit()` subscribes to the
  signal bus before any I/O.
- **A forward whose holder died is retried rather than left to its deadline.** A submission that loses
  the election is queued in the inbox and announced once; every peer that heard that announcement and
  found the session held gave up, on the understanding that the holder re-rings from its lease-return
  path. A holder that *crashed* never runs that path — its lease merely lapses on its TTL — and the
  queued message carries no idempotency holder, so the holder-loss sweeper does not see it either. The
  message therefore waited for the session's next submission, which may never come, while its caller
  waited out the whole `idempotencyForwardTtl` (5 min) for a turn no node was running. The forward
  poll now re-rings the doorbell on every tick where that session's inbox still holds the message,
  which bounds recovery at one poll interval past the lease expiry (~45 s on defaults) and cannot
  disturb a live holder — the retry's `acquire` fails against a lease that is still being renewed.
  An uncollected message is the only thing a drain pass can pick up, which is what the emptiness check
  is for — once some node has taken the message out of the inbox, only that node can produce its
  result. Counted by the new `SessionMetrics#onForwardDoorbellRerung()`.
- **A forwarded turn whose holder dies *after* collecting it is reported as `HOLDER_LOST`.** This is
  the other half of the entry above, and the half a doorbell cannot reach: once a node has taken the
  message out of the at-most-once inbox there is nothing left to re-announce, so recovery had to come
  from the sweeper — which never saw it. `forwardToInbox` clears the reservation's holder so a message
  waiting in the inbox is not mistaken for a live turn, and nothing put a name back on it, while
  `findStaleInFlight` reports only entries that *have* a holder. A node that crashed mid-turn on a
  drained message therefore died anonymously, and its caller was answered by nothing faster than the
  `idempotencyForwardTtl` (5 min) timeout — where the same crash on a locally submitted turn was
  reported in ~45 s. The drain pass now takes the reservation over before running each message
  (`IdempotencyStore#acquireHolder`, new on the SPI and implemented atomically by all four backends:
  a Lua CAS on Redis, a conditional `findOneAndUpdate` on Mongo, `UPDATE ... WHERE holder_id IS NULL`
  on Postgres, `computeIfPresent` in memory), binds it into the lease's touch slot for the length of
  that turn, and hands it back through `markDone` or a holder-matched reset when the turn ends. A
  take-over can lose four ways — a `DONE` entry, one another node holds, one whose TTL has lapsed, or a
  store that throws — and the message runs anyway in all of them, because it is already out of the
  inbox and refusing it would destroy work no successor can recover. What such a turn gives up is
  stated rather than glossed: the sweeper cannot see its node die, **and its result is not written to
  the idempotency cache**. That second half is also a fix in its own right. `markDone` matches on the
  key alone in every backend, so a drained turn used to overwrite whatever entry happened to hold the
  key — including the `DONE` one the take-over had just declined to disturb, replacing an answer a
  client had already been given with one it would never see and making every later replay of that key
  return the wrong one. The caller is still answered over the rail either way; only the durable copy is
  withheld, and a retry then re-executes rather than replaying an answer that belongs to somebody else.
  **Only a refusal withholds it**: a take-over that could not read the store learned nothing about who
  owns the entry, so that path writes exactly as it did before — treating silence as a refusal would
  leave a successful turn's entry `IN_FLIGHT` with no holder for the whole forward TTL, invisible to
  the sweeper, so a node that missed the rail would time out five minutes after that turn succeeded.
  And silence is not the same as *no write*: the ordinary way a remote store throws is with the
  write applied and only the response lost, which leaves the entry naming this node with nothing
  refreshing it — the exact shape the sweeper reads as a death, so a peer declared a live turn's
  holder lost and the client's retry ran the same request a second time. That path therefore binds
  the reservation as well, and binding it when the write did not land costs nothing, because `touch`
  and `compareAndReset` both match on the holder and reserver ids are minted per attempt. Enforcing
  any of this in the store instead would need a holder-matched `markDone` on the SPI, registered in
  the design's §14 rather than done here.

  A refusal is now counted by the new `SessionMetrics#onReservationTakeOverRefused()`, which should
  read zero: it means the store answered that the key belongs to something else, so the message this
  node went on to run is a request the cluster executed twice. Nothing else shows it — the result is
  deliberately withheld, the caller is answered over the rail as usual, and no announcement
  distinguishes it. Like every method on that interface it has a no-op default, so existing
  implementations are unaffected.

  No schema change: every backend already had a nullable holder column. `IdempotencyTouchSlot` holds
  one binding per reservation rather than one in total, because a pass owes refreshes to both the
  submission that opened it and the queued message it is currently running, and a single slot let a
  sibling LLM turn outlast the secondary TTL and get the other swept as lost. One cost is new and
  named in the design doc rather than left implicit: a forwarded turn's reservation used to need no
  touching at all, so it could not be swept by a touch failure; now a drainer whose lease renews but
  whose `touch` fails past the secondary TTL has its live turn swept and its client's retry
  double-execute. That is the regime local keyed turns already lived in, and the symmetry is the
  point of the change, but it is not pure gain.
- **A doorbell notice does not outlive the session it announces.** `releaseSession`, `deleteSession`
  and a peer's `EVICT` all purge the inbox; the node-local marks that say "somebody still has to
  collect this" now go with it, instead of buying an empty drain pass on the next lease return and
  being inherited by a later session that reuses the same `SessionId`.
- **A permission fail-open is closed (security).** The validator's final branch permitted the call, so
  a tool listed *with* a pattern that produced no subject and had no rule was **allowed** — the
  strictest-looking configuration produced the weakest enforcement. That branch now denies: an empty
  subject means "cannot be judged", and cannot-be-judged is a denial whenever a pattern is configured.
  Relatedly, a bare name listed alongside a patterned entry for the same name no longer grants
  everything — a bare name is unlimited only when no entry for that name carries a pattern. And
  `AllowedTool` splits on the **last** `)` rather than the first, rejecting unbalanced or trailing
  text with `InvalidToolSpecException`, so a pattern containing parentheses parses as written.
- **An interrupt can no longer walk past a PreTool block (security).** `DefaultHookExecutor` routed
  the `InterruptedException` from `future.get` through `HookExecutionPolicy.onException`, whose
  availability-first default maps it to `success()`. On a thread whose interrupt flag is already set
  that `get` throws without waiting, so **every hook in the chain reported SUCCESS without having
  run** — a PreTool hook that was about to return BLOCKED was silently downgraded to allow, and the
  same silence covered the permission-request chain, an OnStart veto and an AUTO compaction's. An
  interrupted wait is now BLOCKED regardless of the policy, because the mapper is not asked: it
  answers "what if a hook *fails*", and an interrupt is not a hook failure but the loss of this
  thread's ability to wait for a verdict. No verdict means no permission to proceed, exactly as
  `TimeoutBehavior.FAIL_CLOSED` already decides for an expiry. Gating on `stopOnBlocked` would not
  have worked either — OnStart runs under the never-stop policy and its caller still aborts the turn
  on a blocked result. This is defence in depth behind the ReAct loop's flag hygiene, which keeps a
  stale flag from reaching the executor at all, and it cannot deny anything in a healthy turn: the
  path is reachable only when the thread driving the turn has genuinely been interrupted, which is to
  say when the turn is being cancelled anyway. Work that already finished keeps its verdict.
  Registered as remaining work in `docs/design/agent-execution/interrupt.md` §14; the design note is
  now §8.7.
- **An agent has the same subagents whether it was started from a jar or from a directory.**
  `AdaptiveAgentBundleLoader` chose a loader from the protocol of one URL — the agent's own
  `agent.md` — so an application with its definition unpacked on disk and its skills and subagents in
  dependency jars lost everything the jars shipped, but only when running from a directory: only in
  development, only under `bootRun` and every IDE. Skills survived because
  `BundledSkillMaterializer` runs over the whole class path regardless; subagents had no such second
  pass. The two loaders are now **composed** — class path underneath, working directory on top, merged
  through `CompositeSkillRegistry` / `CompositeSubagentRegistry`, later wins — so a locally edited
  skill still overrides its packaged shadow. `ClasspathAgentBundleLoader.asUnderlay(...)` constructs a
  quiet variant, since the "no index file" warning is a claim only the loader with the last word on a
  directory can make. Verified end to end by a new `@Tag("packaging")` tier that launches the same
  sample from a fat jar and from a directory and compares what the model was shown.
- **Memory recall inside a subagent fork missed every time.** `MemoryToolContextEnricher` stamped the
  run's own id into `memory.sessionId`, but memory is only ever written under a user-facing session,
  so `MemoryRecall(mode=LOCAL)` looked up a session that by construction had never been written — a
  structural 100% miss, silent because a miss and an empty memory are indistinguishable.
- Two file-name/class-name mismatches left by the Stage 5 rename: `SessionIdTest.java` declared
  `class ConversationIdTest`, `OnSessionContextsTest.java` declared
  `class OnAgentEnvironmentSnapshotsTest`. Both compiled; neither could be found by class name.
- **Three YAML frontmatter parsers shared a `Yaml` instance, and it silently swapped documents
  (security).** `SkillContentParser` held a `static final` one across the whole JVM;
  `SubagentContentParser` and `MarkdownAgentDefinitionParser` held fields of their own. All three now
  build one per parse call. snakeyaml 2.2 has two independent hazards here: `loadFromReader` publishes
  each call's fresh `Composer` onto the *shared* `BaseConstructor` and reads it straight back out, and
  `BaseConstructor` carries plain `HashMap`/`HashSet` collections that every concurrent construction
  mutates and whose `finally` clears them mid-flight for everyone else — `SafeConstructor` does
  nothing about the second. Eight threads parsing eight distinct `SKILL.md` files reproduce it within
  a few dozen attempts, and roughly **five in six failures throw nothing at all**: `parse` returns
  success with keys missing or another skill's values in place. That silence is why this is not
  hygiene. A dropped `allowed-tools` makes `SkillMetadata.hasToolRestrictions()` false, and
  `SkillPermissionManager` gates on it at three points that all fail **open**; `DefaultSkillRegistry`
  then caches the degraded skill, so a momentary race is served until the process restarts, with
  nothing in the log. Two class javadocs claimed "Thread-safe and stateless" about the exact opposite.
- **A frontmatter key written with nothing after the colon no longer aborts skill loading.**
  `SkillContentResult`'s defensive `Map.copyOf` rejects null *values*, and YAML gives a null for any
  such key, so `license:` — or `description:`, or any key at all, the defect was in the shared copy —
  threw an undeclared NPE that the one in-tree caller flattened to "Unexpected error during parsing".
  It now copies into a `HashMap` wrapped in `Collections.unmodifiableMap`: still unmodifiable, the
  null survives. A **second** NPE site sat one level in — a nested empty value passes the copy
  untouched and then kills `MarkdownSkillParser.extractMetadata` at `entry.getValue().getClass()`,
  *while building the error message meant to describe that very input*. All five such sites now go
  through a `typeOf` helper that names a null without dereferencing it. Normalising an empty value to
  `""` was rejected on evidence rather than taste: it would make `description:` a valid empty
  description and build the skill, which is the same bad-input-ends-in-a-pass shape as the entry above.
- **`MarkdownSkillParser` no longer overwrites its own exact errors.** `parse` caught
  `IllegalArgumentException` and then `Exception`, and `SkillParseException` is neither — its line is
  `SkillException` → `AimonException` → `RuntimeException` — so one raised *inside* the try was caught
  by the blanket clause and rewrapped as "Unexpected error during parsing". The three it overwrote are
  the commonest authoring mistakes there are: `Missing required field: description`, `Field
  'description' must be a string, got: Integer`, `Skill name mismatch`. Fixed with
  `catch (SkillParseException e) { throw e; }` at the head of the chain. What kept it alive is that
  `hookSetParser` throws `IllegalArgumentException`, so every hook test stayed green and not one test
  anywhere asserted on those messages.
- **`DefaultSkillRegistry` does what its javadoc claimed.** `getSkill` is a `computeIfAbsent`
  (concurrent callers for one name produce one repository read and one parse, not N — the condition
  that made the shared-`Yaml` race a normal path rather than a rare one), `reloadAll` is
  `synchronized` and builds the replacement map in full before a single assignment, and `cache` is
  `volatile` to publish that swap. A miss is still not cached, so a skill that appears later is
  loadable. The rewritten javadoc records what is *not* promised — a `getSkill` overlapping a reload
  may deposit into the map about to be discarded, costing one repeated load — because an unqualified
  "thread-safe" is the exact sentence that opened this item.
- **`OrcaAgentRuntimeManager`'s per-id lock survives its own retirement.** `destroyRuntime` retires
  the per-id monitor while holding it, and must — `contextLocks` is keyed by runtime id, so destroy is
  the only place that map ever shrinks on the tenant axis. But `getLock` was a bare `computeIfAbsent`,
  so the next arrival minted a **different** object for the same id, and two threads on two different
  monitors are not mutually excluded at all. The window is not nanoseconds: a creator queues behind
  the destroyer for however long `close()` takes (MCP shutdown, seconds), so every caller arriving in
  that window got the fresh monitor. The cost was not a duplicate call —
  `DefaultAgentRuntimeRegistry.register` is a plain `put`, so the loser was silently overwritten and
  **never closed**, an `AgentRuntime` holding live MCP clients orphaned by the very method whose job
  is releasing them. Both callers now go through `withRuntimeLock`, which re-validates the monitor
  after acquiring it and retries with the current one. The removal stays inside the lock and must
  remain the **last statement** under the monitor. `destroyRuntime`'s javadoc said it must not run
  concurrently with `getOrCreateRuntime` for the same id; that warning is now false and was rewritten.
- **An agent the stack declared can no longer get a second runtime built behind its back.**
  `AgentRuntimeResolver` builds runtimes on demand for ids the registry does not hold — that is how a
  multi-tenant host gets `agent:ops:acme` — and it read "not in the registry" as "not the stack's",
  with a discriminator as the mark of a tenant. Neither holds: `AgentSpec.Builder.discriminator` is
  public API, so a stack can **declare** `agent:ops:eu`, and by shape that id is indistinguishable
  from a tenant's. The registry is empty between `assemble(spec)` and `startRuntimes()`, so the
  resolver provisioned — and *succeeded*, because `StackAgentRuntimeProvisioner` keys templates by
  agent **name**. `startRuntimes()` then replaced that entry without closing it, leaving a live
  runtime that cron re-fires and session bootstraps can no longer reach. That window is not
  incidental: `assemble` exists as a separate entry point precisely so a host with an inbound port can
  finish wiring before it serves. The resolver now carries the stack's declared ids
  (`AgentRuntimeResolver.Builder.declaredIds(Set)`) and refuses them, checked *before* the
  discriminator rule so the message names the real problem — the agent is configured, the stack is
  simply not serving yet. An atomic register-if-absent was deliberately **not** added: the three
  registrants are separated in time, not racing, and `registerIfAbsent` would have made the resolver's
  second runtime win while turning the stack's own registration into a silent no-op. What was missing
  was not atomicity but **authority**.
- **`aimon.llm.api-key` no longer prints itself to `/actuator/env` (security).** Two deliberate
  opt-ins stand in front of the leak — an operator has to expose `env` or `configprops`, then move
  `show-values` off its `NEVER` default — but past the second the key came out in full, at the one
  moment an operator was most likely to assume Boot's usual discretion about credentials was still in
  effect. It was not: `Sanitizer` masks everything while `show-values` is `NEVER` and then applies
  only the `SanitizingFunction` beans the application published, and **Boot 3.x publishes none**
  (`ifLikelyCredential()` is a helper for writing one, not a default that is already running).
  `AimonObservabilityAutoConfiguration` now publishes `aimonSanitizingFunction` in a nested
  `@ConditionalOnClass(SanitizingFunction.class)` branch. It matches Boot's own word list because the
  two endpoints spell keys differently (`/env` reports the source's name — `aimon.llm.api-key`, or
  `AIMON_LLM_API_KEY` when bound from the environment, which is why the prefix check accepts both
  separators — while `/configprops` qualifies the serialized field, `aimon.llm.apiKey`), matches
  **suffixes** rather than substrings so `aimon.budget.max-tokens` stays readable, and backs off by
  bean *name*: sanitizing functions compose, so a type-level `@ConditionalOnMissingBean` would have
  withdrawn this one the moment an application registered a function for its own properties, un-masking
  the API key as a side effect of an unrelated decision. Scope stops at the `aimon` prefix.
- **"This layout cannot be walked" stops arriving as "this directory is empty."**
  `ClasspathResourceTreeWalker` walks `file:` and `jar:`; anything else — a servlet container's `vfs:`
  or `wsjar:`, a `jlink` image's `jrt:` — it answered with `List.of()`, which is also how it answered
  "this directory really is empty". So an application packaged in an unsupported shape read
  `Bundled skill 'commit' has no files under '…'; skipping` about skills sitting right there in its
  archive. `BundledSkillMaterializer` now branches on the layout before the content and names the
  protocol; the "has no files … skipping" line survives for the case it was always meant for. The
  anchor fallback (fat JARs repackaged without directory entries) had the same defect one step
  further in — it checked `"jar".equals(protocol)` and returned empty for everything else, which is
  **worse**, since the archive demonstrably holds the anchor. A `file:` anchor still yields an
  enumerated empty result, deliberately: on an exploded class path a populated directory resolves
  directly, so nothing was hidden from the walk. `ClasspathAgentBundleLoader.hasBundledContent` keeps
  its behaviour — it is a best-effort probe picking between two log levels, runs only after
  `getResources` found nothing, and the walker has already warned.
- **`AimonDocumentedPropertiesTest`'s walker descended one level into a `Map` and stopped**, so a
  `Map<String, Map<String, String>>` left `aimon.credentials.jira.password` unknown and the guard
  would have reported a real key as a typo — the exact inversion of its purpose. It now descends per
  level.
- **A failed GridFS write no longer destroys the file it was replacing.** `write(...)` deleted the
  existing revisions and *then* uploaded, so any failure in between — a dropped connection, a cap
  refusal, a killed process — left the path with nothing at all. It now uploads first and retires the
  previous revisions only once the new one is durable, and the retirement list is snapshotted
  **before** the upload: taken afterwards it would include the revision just written and delete it.
  Reads resolve newest-first (`uploadDate` descending, `_id` descending as the tiebreak, because
  `uploadDate` is millisecond-granular and two writes can land in the same millisecond), so the
  window between the two steps serves the new content, never a missing file. The bytes are copied
  through an explicitly opened upload stream rather than `uploadFromStream` because that helper wraps
  everything, including our own `InsufficientStorageException`, in `MongoGridFSException`.
- **Listing and usage stopped reading the whole bucket.** Every `list` / `listRecursive` / usage call
  scanned all files and filtered in the JVM — for the root, with no filter at all. Queries are now a
  half-open range on `filename` (`[prefix, prefix-with-last-char-incremented)`), which an index can
  serve, and they project only the fields the caller needs. `getUsageSummary` folds size and count
  **server-side** with `$group` instead of streaming every document back to add them up.
- **The GridFS default database name is `aimon`, not `at/aimon`.** MongoDB rejects `/` in a database
  name, so `FileSystemFactory.createFromEnvironment()`'s GridFS branch failed on every run that had
  not set `FILESYSTEM_MONGO_DATABASE` — the default was not a poor choice, it was unusable. Nothing
  is stranded under the old name for exactly that reason: no database could ever be created with it.
- **GridFS says which kind of thing is at a path instead of failing generically.** A trailing `/` on a
  *file* path is now rejected up front (`InvalidPathException`) because that shape is how a directory
  marker is stored, and reading a directory, writing over one, or listing a file each raise the
  exception that names the mismatch rather than surfacing as a missing file. **A filename ending in
  `/` is reserved by AIMON in a bucket AIMON manages** — the constraint is documented, not enforced
  against a foreign writer, which is why a document of that shape is read back as a directory.

#### Behaviour changes in the five tools migrated to `GenericTool`

Each is a contract that was already written down and is now enforced.

- `Grep` — `-A`/`-B`/`-C`/`head_limit`/`offset` are `integer` rather than `number`, and an
  `output_mode` outside its enum is rejected instead of falling through to `formatFilesWithMatches`.
- `Workflow` — `strategy` and `mode` match their declared enums exactly rather than being lowercased
  first; an explicitly empty `mode` is rejected instead of read as `foreground`.
- `RunSandbox` — each `commands[]` element is a closed object with typed fields, so a misspelled key
  or a non-string `argv` element is rejected with its position. A missing `commands` is a `required`
  violation; the empty-list case still returns "Commands must not be empty".
- `CopyToSandbox` — same shape; a missing `source` names its index (`files[1].source`).
- `Browser` — the schema is closed, and an `action` outside the 14 declared values is rejected at
  binding instead of reaching `UNKNOWN_ACTION`. Per-action required parameters surface unchanged.

#### Known issue, not introduced here

`SkillBackedCommandExecutor` builds its `SkillExecutionRequest` without a `renderContext`, so on the
slash-command path **every** `AIMON_*` variable substitutes `""` with a warning.

---

### Scope notes

Two things the session-first restructure deliberately did **not** do, worth knowing before citing it:

- **Record-backend fencing CAS is out of scope.** Stage 3's re-proof of lease authority through
  `SessionStore.records()` is a *steady-state* guarantee: the sub-millisecond window between the
  re-proof and the delegated write is not closed. Do not cite this work as a complete answer to lease
  expiry or split-brain.
- **`deleteSession` still takes two exclusion devices in sequence** — the node-local turn gate, then
  the backend lease. Confirmed as final rather than provisional: the two have different lifetimes
  (session-spanning lease vs. turn-spanning gate) and different scopes (cross-node authority vs.
  intra-node serialization), and the single writer serializes *record writes* only — two concurrent
  turns on one node would still both run the ReAct loop.

And two from the starter register:

- **Classpath agent bundles support exactly two deployment shapes**, now written down in the embedding
  guide (§2.4) rather than inferred: an executable JAR (`jar:`) and an exploded directory (`file:`).
  A traditional WAR under a servlet container (`vfs:`, `wsjar:`), a `jlink` runtime image (`jrt:`) and
  GraalVM native image are **not** supported — the first three because `ClasspathResourceTreeWalker`
  cannot walk them, native image because the resources are not in the image unless the application
  registers them itself. Spring Boot's own executable WAR *is* fine: it is a `jar:` URL wearing a
  different extension. What an unsupported shape looks like from outside is the log line named in
  Fixed above, so the guide quotes it.
- **The legacy `.aimon/commands/*.md` guard stays a hard stop**, not a warn-and-continue. It fires
  when a directory that once held markdown slash-commands still holds them after the format moved to
  skills; continuing would start an application whose operators believe commands are registered when
  none are. Only the message changed (it now names the file it found and the directory to move it to).

---

### Rename maps

Moved out of this file: **[`docs/migration/rename-maps.md`](docs/migration/rename-maps.md)**.

A changelog entry is written once and never revisited; that table is consulted long after the release
that produced it and grows whenever another rename lands. Leaving it here would have buried it under
a version heading the moment this block shipped.

### Not changed (deliberately frozen)

Moved out of this file: **[`docs/migration/frozen-names.md`](docs/migration/frozen-names.md)**.

Every rename in this release stops at the Java symbol boundary. **No data migration and no
rolling-upgrade coordination is needed** — a node running the new jars interoperates with the stored
state and the live traffic of a node running the old ones. The document lists exactly what that
covers, and it is a standing contract rather than a record of this release.

### New architecture rules

Fifteen rules are now enforced by tests; the complete index is
**[`docs/overview/architecture.md` §9](docs/overview/architecture.md)**. New in this release:
`SessionNamingArchitectureTest`, `SessionRecordSoleWriterArchitectureTest`,
`TurnVocabularyArchitectureTest`, `BuiltInToolSchemaArchitectureTest`, `ExternalSchedulerWiringTest`,
`YamlParserInstanceArchitectureTest`, `AimonDocumentedPropertiesTest`, `ReleaseGateMatchesCiGateTest`,
`PublishedModuleApiScopeTest`, the `at.aimon.core.config.hook` isolation rule and
`PackageDependencyArchitectureTest.noNewTopLevelCorePackageCycles`.

### Build, CI and the release gate

- **`integrationTest` is now gated in both places.** `@Tag("docker")` covers 68 test classes and ran
  in neither CI nor `scripts/release.sh`. For `aimon-filesystem-{gridfs,s3}`,
  `aimon-session-{redis,postgres,mongodb}` and `aimon-memory-{postgres,mongodb}` those are the *only*
  tests there are, so seven published artifacts had never had their sole verification executed by any
  automation. CI gains a parallel `integration` job; the release gate becomes
  `checkAll integrationTest` on one line (`ReleaseGateMatchesCiGateTest` reads the first `$GRADLE`
  invocation after the section marker, so a second line would be invisible to it). **A release now
  requires a running Docker daemon**, checked in pre-flight rather than discovered minutes later, and
  as a hard failure — a gate that skips itself when the daemon is absent is the strictest-looking
  setup with the weakest enforcement.
- **`packagingTest` followed it, on a different argument.** `@Tag("packaging")` is four methods in one
  class and ran nowhere. Unlike the seven backends above it is not the only verification any module has;
  it is the only one that can *see a fat jar*. Packaging turns resource lookup into jar-entry enumeration
  — the code casts a `URLConnection` to `JarURLConnection` — and when that breaks the skill list comes
  back silently short instead of failing, which is a regression this framework has actually shipped.
  Every other test in the build runs off a directory class path, where that path does not exist. It is a
  step in the `build` job rather than a job of its own: a separate job buys a failing check that names the
  tier and costs a second JDK and a second full compile, which is worth paying for a Testcontainers tier
  running for minutes and not for one adding **57 seconds** from a cleaned sample build directory (6 warm).
  The task builds both fat jars itself — Boot's current loader and its classic one — so nothing has to run
  first. The release gate line becomes `checkAll integrationTest packagingTest`.

  This split an open backlog item in half. It had held `playwrightTest` and `packagingTest` together on
  the single ground that both were opt-in, but opt-in is a state rather than a property: one needs browser
  binaries installed and the other needs nothing. The item's own body had written both reasons into one
  sentence, and its three review triggers were already 1:1:1 across the two tiers — a trigger list that
  splits cleanly is a sign the item is two. `playwrightTest` stays outside both gates, now as its own
  item, and its install cost is still unmeasured.
- **`JavaCompile` workers pin their own heap.** A worker daemon inherits `JAVA_TOOL_OPTIONS` from the
  shell, and Gradle's own smaller `-Xmx` on the command line overrides the inherited `-Xmx` but not
  the inherited `-Xms`; `JAVA_TOOL_OPTIONS=-Xmx4g -Xms1g` therefore killed the worker before javac
  started, with `Initial heap size set to a larger value than the maximum heap size` and nothing wrong
  with the source. The `Test` block already pinned against exactly this; the compile side did not.
  Invisible in CI, which has no such variable — it only ever hit a contributor's machine.
- **Two races in `DefaultWorkflowRunnerBackgroundTest`, and a wrong diagnosis of the first one.**
  Running the gate — rather than reading it — turned up `run run:cancel-proof did not reach KILLED (was
  COMPLETED)` on a run that was green the next time, its evidence overwritten by the passing re-run and
  recovered from the Gradle daemon log.

  The first fix was aimed at the wrong thing. The stub's wall-clock escape hatch was 5,000 ms, the same
  budget the test's own state poller uses, so it could fire mid-assertion; that was real, and widening it
  to 60,000 ms is kept. But it was not this failure. The actual cause is that the stub **returned a value**
  when it observed cancellation, giving it two exits where a real cancelled subagent has one, and
  `DefaultWorkflowRunner.finalizeRun` deliberately lets *a normal completion win over a concurrently
  arriving stop* — the handle observably delivered a result. So whenever the returning exit won the race
  against the worker's interrupt, a stopped run settled COMPLETED. The runner was never wrong; the stub
  was. It now unwinds by throwing, which removes the race instead of narrowing it, and an expiring valve
  throws too rather than impersonating a run that finished on its own. Confirmed by forcing the
  cooperative exit deterministically: both original messages reproduce verbatim, on both tests.

  Fixing that exposed a second race in the same test, at `assertThat(runner.stop(id)).isFalse()` — about
  one run in five. `finalizeRun` writes the store's terminal state **before** removing the registry entry,
  deliberately, so that a re-submit arriving in between sees a terminal run rather than a missing one. The
  poller reads the store, so a test that has just watched KILLED appear can still be inside that window,
  where `stop` correctly reports the entry it can still see. What the test means — a finalized run stops
  being stoppable — is eventual, so it now waits for that and re-checks. Twenty consecutive runs clean.

  Both tests carried a byte-identical copy of the stub, so each defect existed twice; they now share one
  helper.
- **A third flaky test, and the pattern the three of them make.**
  `CompactionConcurrencyScenarioHTest` failed on CI with a bare `TimeoutException` at `first.get(2, SECONDS)`
  while every other test in the run passed. The number was the problem: two seconds for work that takes
  milliseconds once unblocked, in a class that forks blocking work onto a cached pool while the rest of the
  suite runs at `maxParallelForks = cores / 2`. The assertion budget is now 10 seconds — generous on purpose,
  because it exists to fail a hung test rather than to measure anything, so a passing run pays nothing.

  This file also had the defect the entry above describes — a different file, the same mistake — in its
  second form: `BlockingEngine`'s own release
  valve was **also** two seconds, so the stub's safety net shared a number with the assertions waiting on it
  and could fire mid-assertion, reporting "blocking engine never released" about a release the test had not
  reached yet. It is now 60 seconds. That is the shape all three flakes share — a safety valve indistinguishable
  from the thing it guards — and it is worth naming, because in each case the failure named the assertion
  rather than the cause and each was green on the next run.

- **The build-script-reading guards now declare their inputs.** `PublishedModuleLoggingBindingTest`
  reads every module and shared build script and had no `inputs` declaration, so it could report
  UP-TO-DATE across exactly the edits it exists to catch. Found by suspecting the new
  `PublishedModuleApiScopeTest` of passing vacuously, deliberately breaking a module, and watching
  the test not run at all. `:aimon-core:test` now takes the module build-script tree, the `buildSrc`
  script plugins and the root build script as inputs.
- **The coverage report reads every test tier, not just `test`.** JaCoCo's default execution data is
  `test.exec` alone, and for seven published modules that described a run their tests were excluded
  from: `aimon-memory-{mongodb,postgres}` measured **0.0%** line, `aimon-session-postgres` 6.2%,
  `aimon-filesystem-gridfs` 11.0%, `s3` 12.9%, `aimon-session-redis` 19.8%, `aimon-session-mongodb`
  28.0% — every one a module whose tests are `@Tag("docker")`. With the docker tier folded in they are
  84.6 / 77.2 / 81.8 / 84.2 / 82.7 / 82.1 / 75.1%. They were not under-covered, they were unmeasured,
  and those were the numbers any coverage floor would have been set against.

  Ordering is `mustRunAfter`, not `dependsOn`: producing a report must not start requiring a Docker
  daemon or a fat jar, so `./gradlew test jacocoTestReport` still works with neither and still says
  0.0% for those modules — correctly, since nothing measured them in that invocation. Gradle 9 fails
  the build if the relationship is left undeclared entirely. One caveat stays in the build script:
  stale `build/jacoco/*.exec` from an earlier run is folded in too.

- **CI builds that report in a third job, because no other job can.** `build` and `integration` run in
  parallel with separate workspaces, so a report generated inside either one sees a single tier — and
  it was generated inside `build`, the `test`-only tier, so the XML CI uploaded carried exactly the
  misleading numbers above rather than the merged ones. Each job now archives its own `.exec` and a
  `coverage` job needing both restores them before running `jacocoTestReport -x test`. The exclusion is
  what keeps this a tail job rather than a third test run: `dependsOn(test)` exists so that reading
  `test.exec` is a declared dependency, and dropping it reuses the data the other two jobs already
  produced, compiling only main classes. A tar rather than the bare glob, because `upload-artifact`
  roots an artifact at the longest common prefix of what it matched — `modules/` with several modules,
  but silently `modules/<one>/build/jacoco/` the day only one matches, which would restore the file to
  the wrong path and lose that module's coverage without failing anything.

  No `if: always()` on the job, deliberately: a coverage number means something only when every tier
  feeding it actually ran, and the floor this job is meant to carry next would otherwise fail with
  "coverage dropped" when the real cause was one red integration test — naming the wrong culprit, which
  is the very thing the two-job split exists to avoid. The price is that a red run produces no coverage
  XML. This was the last thing blocking that floor
  ([`docs/backlog/architecture-review-open-items.md`](docs/backlog/architecture-review-open-items.md)
  R-3), the missing measurement having been settled earlier in this block.

- **Coverage now has a floor, frozen from what CI measured.** JaCoCo produced reports and nothing else: no
  `jacocoTestCoverageVerification` rule existed anywhere in the build, so coverage could fall and nothing
  broke. `gradle/coverage-baselines.properties` now carries a per-module line floor — data rather than code,
  so moving a number is a one-line diff and the whole frozen set is readable on one page. Same shape as
  checkstyle's error budget and `BASELINE_TOP_LEVEL_CYCLES`: nothing here is a target, and raising a value is
  a separate decision from not letting it fall. It runs in the `coverage` job after the report (when the
  floor trips you want the report that explains it, and that upload is `if: always()`), and in the release
  gate, which is not optional — a task that can fail a build cannot sit in `ReleaseGateMatchesCiGateTest`'s
  reporting-only exemption without lying. The gate pays nothing extra: every tier already ran in that one
  workspace.

  **The values are `floor(measured) - 1`, and the -1 came from data rather than caution.** Plain flooring
  left four modules 0.1pp of headroom and three more 0.2pp — while the same commit measured 81.8% locally
  and 81.4% on CI for `aimon-session-postgres`. A floor with less room than the noise is a gate that flakes,
  and a flaking gate gets excluded, which is worse than no gate: exactly what this item was opened to avoid.
  Headroom is now 1.1-2.0pp.

  Checked in three directions rather than assumed: without the docker tier, `filesystem-gridfs`,
  `memory-mongodb` and `memory-postgres` fail loudly (0.10 / 0.00 / 0.00) — the very situation that made the
  old numbers meaningless; with every tier's data, all 23 modules pass; and raising `aimon-core` from 86 to
  88 fails with *"lines covered ratio is 0.87, but expected minimum is 0.88"*. What JaCoCo's message cannot
  say — that a zero means an unrun tier rather than a collapse — is in the task's `description` instead.

- **Three unused dependencies removed from published POMs** — `org.commonmark:commonmark` from
  `aimon-core` (zero imports anywhere, catalog entry deleted with it), `org.yaml:snakeyaml` from
  `aimon-cli`, which had no main-source import and did not even pin the version it named
  (`dependencyInsight` resolves snakeyaml to 2.3, not the declared 2.2, and `jackson-dataformat-yaml`
  brings it transitively regardless), and `jackson-databind` from `aimon-knowledge-opensearch`, which
  is the same shape a third time: no `com.fasterxml` import in the module at all, `opensearch-java`
  brings it through `jackson-bom`, and the catalog's 2.16.1 loses to that 2.17.0 in conflict
  resolution. It was held back on the expectation that `integrationTest` would settle it — that
  module has **zero** docker-tagged tests, so the task runs nothing there and the wait would never
  have ended.

### Documentation

- **This file stopped being two things at once.** It was 1,865 lines, and the diagnosis is not the one
  the size suggests: the three released sections are 23–30 lines each, while `[Unreleased]` alone held
  1,779. What had accumulated in it was not release history but **lookup tables** — text that is
  consulted long after the release that produced it and grows whenever another rename lands. A change
  record is written once and never revisited; the two are on different clocks, which is the same
  criterion `docs/README.md` already uses to separate `design/` from `plan/`. Left here, the first
  release to ship would have buried both tables under a version heading and turned the twelve files
  citing them (eight documents, counting each translation pair once) into "go read the 0.2.0
  section", getting worse with each release. So:
  [`docs/migration/rename-maps.md`](docs/migration/rename-maps.md) (the old ↔ new lookup for both
  refactors) and [`docs/migration/frozen-names.md`](docs/migration/frozen-names.md) (what was
  deliberately *not* renamed, which is a standing contract rather than news). Every citation was
  re-aimed, `MAINTAINERS.md` now requires the mapping in the document rather than here, and this file
  is 1,534 lines with pointer stubs where the tables were.
- **`docs/overview/architecture.md` §9 — the rules the build enforces.** The changelog's "new
  architecture rules" list was a release-shaped slice of something that had no home: fifteen ArchUnit
  and wiring rules exist across three modules and nothing indexed them. Three of the fifteen live
  outside `aimon-core`, so reading `at.aimon.core.architecture` alone misses them — which is the note
  the section leads with.
- **Release bodies stop carrying dead links.** `.github/workflows/release.yml` cuts a Release body
  out of this file, and a relative link in that body resolves against the release page and 404s. The
  workflow already knew this for its fallback pointer but not for the body it extracts; two of the
  three released sections carry such a link and the unreleased block carries ten.
  `scripts/absolutize-release-links.py` rewrites them at the one point where the text leaves the
  repository, so the changelog can keep writing links relative — which is what renders on GitHub and
  what `scripts/check-doc-links.py` can verify.

- **An over-long section stops publishing nothing at all.** GitHub rejects a release body over
  125,000 characters with a 422, which fails the whole `gh release create` call — a worse outcome
  than the *missing* section the workflow already handles, since that one at least falls back to a
  pointer. This section is the case that found it: consolidating everything since `[0.1.11]` (0.2.0
  through 0.2.3 shipped without sections of their own) extracted to 156,902 characters, 32k over.
  `scripts/cap-release-notes.py` truncates on a line boundary, closes a code fence the cut landed
  inside, and appends a pointer to the full section. It runs *after*
  `absolutize-release-links.py`, never before — absolutization only ever grows the text.

- `docs/overview/scope-model.md` — four scopes plus execution units, with **Session** (durable) and
  **live session** (node-local) as separate tiers; the naming rules and the deliberate
  `Session*` / `LiveSession*` asymmetry; the reused `SessionApprovalStore` name; both renames and why.
- `docs/overview/glossary.md` — lifetime table, session-vs-live-session comparison, the five distinct
  meanings of "session", the approval-reach table, the `turn` / `iteration` / `execution` rule, and
  the note that "conversation" is not a retired word.
- **`docs/overview/context.md` and `docs/overview/deployment.md`** — the two views the docs did not
  have, added after weighing C4, ADR and arc42 and adopting **none of them as a framework**. Each
  already has a local equivalent that would be made worse by a second one: the `design/<domain>/`
  documents are ADRs in content but deliberately *living* rather than append-only, and
  `docs/README.md`'s placement table is already the single authority arc42's twelve sections would
  compete with. What the comparison did surface was two empty slots — arc42 §3 (context and scope,
  which is also C4 L1) and §7 (deployment view) — so those were filled directly. `context.md` states
  that the boundary is the **host application** rather than the framework, tables every external
  system with a *without it* column (only the LLM provider is mandatory; leaving the sandbox module
  out removes isolation rather than weakening it), and records why there is no container-level
  diagram: the core is not a deployment unit, and the component level is already enforced by ArchUnit
  rather than drawn. `deployment.md` draws the multi-node topology, the node-local/shared boundary,
  the path one turn takes through a non-holder node, and a ten-row cluster checklist. Diagrams are
  mermaid, which is what `mkdocs.yml` now registers as a `superfences` custom fence — Korean labels
  break ASCII box alignment (Hangul is two columns wide), and GitHub renders the same fences, so one
  source works in both places. `architecture.md` §1 gains a third column, *what it costs instead*:
  a table listing only what was gained is marketing copy, and that column is where arc42's quality
  goals belong. English translations ship in the same commit.
- `docs/getting-started/embedding-agent-in-application.md` now leads with the starter (hand-wiring is
  Appendix A) and covers the property tree, the four scopes, streaming, budgets, multi-agent and
  per-tenant runtimes, multi-instance deployment, two-phase shutdown, health and metrics; a
  line-by-line check against the code it describes fixed ten defects in the draft, five of which named
  API that does not exist. `README.md` points at the same path.
- `quartz-scheduling-web-deployment-guide.md` §6.3 / §7 describe the execution guard as an option an
  operator chooses rather than a defense that does not exist.
- Design records keep their filenames even when their vocabulary moved on
  (`agent-execution-context-rescoping.md`, `conversation-state-persistence-design.md`,
  `web-agent-session-manager-design.md`); `session-first-restructure-design.md` moved from
  `docs/design/backlog/` to `docs/design/implemented/`.
- `docs/migration/*` §5 covers the starter — what the autoconfiguration provides, which beans an
  application overrides and which it must not, and §5.3 the properties whose defaults changed.
- `llm-provider-development-guide.md` drops `isConfigured()` from the provider checklist and states
  what replaces it: a provider that cannot be configured fails at construction.
- Javadoc corrections where the text was wrong rather than merely thin —
  `AgentRuntimeRegistry.register` now names all three callers and states outright that no enumeration
  API exists (the previous wording implied one); `ScheduledTaskRepository.findByEnabledTrue()` says
  which lifecycle phase reads it; `SessionRouterBuilder#maxCachedSessions` no longer describes a
  per-session limit; `FileSystemFactory`'s package docs match what the factory actually constructs.
- `docs/design/filesystem/backend-contract.md` — a new design domain. What the `VirtualFileSystem`
  contract promises about directories, per-file caps and failure, **where the backends legitimately
  differ** (a table, because pretending they agree is how the divergence got there), why the contract
  test is its own module, and the four questions this work closed. Its §11 records what is still not
  true: S3 does not run the shared contract test, S3's streaming path buffers entirely in memory,
  nothing in the tree declares the GridFS indexes the range queries assume, and per-scope caps are
  not expressible through `ScopedVirtualFileSystem`.
- `docs/design/subagent/background-task-result-persistence.md` — the replacement for
  `getBackgroundTaskManager()`. It was registered as backlog first, on the grounds that the store,
  the codec, the meaning of `block=true` and a size policy have to be decided as one set; the
  document now records that set as decided and moves out of `backlog/` accordingly. Its §3 is the
  save-before-terminal-transition ordering contract, §4 the redefinition of `block=true` (a bounded
  poll, with the three behaviour changes that follow from no longer joining a future), §8 what is
  still missing — no Redis/Mongo/Postgres `TaskResultStore`, and an in-memory retention mismatch
  (1000 terminal tasks against 256 results) that can show a task whose result has been evicted.
- **`docs/backlog/architecture-review-open-items.md`** — the 2026-08-31 review's remaining items
  (R-1…R-7), and with it the review's plan document is deleted: a progress tracker is removed when the
  work ends, its reasoning going to `design/` or `project/` and its open items here. What the register
  is actually for is its §0: the plan's "why this was left out" table had **three of six rows wrong**.
  One said no seam existed for injecting an executor (there are seven, just none at the assembly
  layer), one drew the session-testkit duplication at 415 lines when the suites duplicate too and it is
  about 1,520, and one deferred a dependency question until `integrationTest` ran in a module that has
  no docker-tagged tests — a trigger that could never fire. That last one makes `docs/backlog/README.md`
  rule seven say one thing more: a trigger has to be checked for whether the event *passes through this
  item*, not merely whether it happens. Two `@Tag` censuses quoted from string searches were corrected
  the same way (68 docker-tagged classes, not 71; four `@Tag("playwright")` methods in one class, not
  five), and `ReleaseGateMatchesCiGateTest`'s own javadoc still said `integrationTest` was outside both
  gates after this release put it inside them.

---

## [0.1.11] - 2026-06-04

### Parallel tool execution (opt-in)

Independent, mutually-safe tools returned in a single LLM response can run concurrently. Gated by
model intent (multiple `tool_use`s) plus a framework safety check; results and `ToolUseStarted` events
stay in input order. Off by default.

- `Tool#getConcurrencyPolicy()` default method (`SEQUENTIAL`); `Read` / `Grep` / `WebFetch` declare
  `CONCURRENT_SAFE`. *(Renamed to `getConcurrencyBehavior()` in `[0.2.4]`.)*
- `ParallelToolDispatcher` / `DefaultParallelToolDispatcher` (bounded, lazily created daemon pool) +
  `ToolConcurrencyConfig` (disabled by default, `maxConcurrency` 4).
- Wired into `OrcaAgentExecutor` (`OrcaAgentExecutorFactory.withToolConcurrencyConfig`) and
  `DefaultSubagentExecutor` (`withParallelToolDispatcher`); both default to a sequential dispatcher.
- Both executors now inject a thread-safe `READ_FILES_KEY` set, which also activates `EditTool`'s
  read-before-edit guard in production for the first time.

See [docs/features/tool/parallel-tool-execution-guide.md](docs/features/tool/parallel-tool-execution-guide.md).

### Configurable SSRF protection for WebFetch

- `SsrfGuardConfig` (immutable): an `enabled` flag plus a host allow-list. `SsrfGuard` is secure by
  default; `SsrfGuardConfig.disabled()` opts out.
- `WebHttpClientFactory` registers `SsrfRedirectInterceptor` as a *network* interceptor, so DNS
  rebinding is re-validated against the actual connected address on every redirect hop.
- Allow-listed hosts are exempted at both the URL and connection level
  (`SsrfGuard.isAddressCheckExempt`).

---

## [0.1.10] - 2026-06-04

### Subagent executor parity with the main agent

`DefaultSubagentExecutor` was brought to parity with `OrcaAgentExecutor`.

- **Cancellation (bidirectional):** a per-execution `InterruptCoordinator`; the parent
  `CancellationSignal` cascades into it, the ReAct loop checks at the iteration head/tail (clearing
  the thread interrupt flag so pooled threads stay clean), and the signal is injected into the tool
  context. `TaskTool` declares `EXTERNALLY_TERMINATED`, forwards the parent signal, and registers a
  thread-interrupt terminator on the synchronous launch path.
- **ToolContext parity:** subagent tools receive `ENVIRONMENT`, `LLM_CALL_METADATA`,
  `ARTIFACT_COLLECTOR`, todo/current-tool-use ids, the tool-search registry, `PRINCIPAL`,
  `KNOWLEDGE_STORE` / `KNOWLEDGE_SCOPE` (sharing the parent's namespace), and module-supplied
  `ToolContextEnricher` keys.
- **PostTool hook isolation:** a PostTool hook failure no longer discards the real tool result.
- **Robustness:** LLM calls route through `LlmCallGateway` (retry/fallback); optional
  `CompactionGuard` and `ExecutionBudget` bounds are honoured.

Backward compatible — existing constructors are retained and new overloads were added.

---

## [0.1.9] - 2026-06-01

### Session state persistence (restart-durable)

Cumulative totals and the runtime budget override survive a restart as record side fields, alongside
the existing `compactionFailureCount` / `agentRef`. Design:
[docs/design/session/session-model.md](docs/design/session/session-model.md).

- **Two new side fields** — `sessionTotals` and `budgetOverride`. Excluded from the snapshot,
  preserved by `mergeFromSnapshot`, updated via atomic primitives.
- **`SessionStatePersistence` SPI** (+ `PersistedSessionState`, adapter, `NOOP`) through which the
  live session hydrates on open and writes through totals (end of turn) and the budget override
  (`setOptions`), best-effort. *(Deleted in `[0.2.4]`; the session now holds the record store
  directly.)*
- **`clearBudgetOverride()`** — explicit "revert to opener default" that erases the persisted
  override; **`AgentSessionOptions.withBudget(ExecutionBudget)`** budget-only copy helper.
- **Removed `AgentSessionStatus.lastCompletedTurn`** — the only `status()` field that silently reset
  on restart. `status()` fields are now cleanly either restart-durable or genuinely live-only.
- **Known limitations (L1–L4)**: `setOptions` persists only the budget; a single-node mid-turn queue
  is lost on restart (durable via the inbox on multi-node); a turn in flight at crash time must be
  re-submitted; `messageTimestamps` are not persisted.

## Earlier history

Pre-Phase-3 history is captured in `docs/design/*.md` design notes per subsystem. Future module
releases will tag versions here.
