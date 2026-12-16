---
translated_from: docs/features/session/turn-resume-guide.md
source_commit: 03f52fb8
---

# Continuing turns a shutdown cut — operations guide

When a server is restarted or redeployed, an agent turn that does not finish within the drain timeout is cut with
`SYSTEM_SHUTDOWN`. Turn resume **continues that turn from where it stopped** once the node is back or another node picks
the session up. This guide covers turning it on, fitting it to a deployment, and watching it. The design rationale is in
[`turn-resume.md`](../../design/session/turn-resume.md).

> This guide assumes the `SessionRouter` deployment of [`web-session-deployment-guide.en.md`](web-session-deployment-guide.en.md).
> Resume applies only to session turns that go through the router.

---

## 1. What happens

```
  node A (going down)                          shared ledger                node A' or B
  ───────────────────                          ─────────────                ────────────
  closeGracefully(timeout)
   ├─ turns done in time ─▶ end as usual
   └─ turns still running ─▶ write entry ────▶ [session, agent, time]
        interrupt(SYSTEM_SHUTDOWN)                     │
                                                       │  swept every 30s
                                                       ▼
                                              a resumer takes the entry ──▶ checks the record
                                                                            └▶ submits the resume turn
                                                                               (as the original caller)
```

- **Continued, not rewound.** The messages and tool results of the cut turn stay, and a new turn opens on top of them with
  a resume notice as its input. The model remembers the tools it already ran — a service restart, a deploy — so it does
  not run them twice.
- **Only turns a shutdown cut.** Turns a user interrupted, and turns stopped by a budget or quota, are not resumed. A turn
  a user interrupted is still retried with `retryLastTurn()`, as before.
- **In a rolling deploy a live peer takes over.** Nothing waits for the node that went down to come back.

---

## 2. Turning it on

Resume is **on by default, but works only with a ledger.** The node shutting down writes the ledger and another node (or
the same node after a restart) reads it, so it must outlive the process. Use the one from the backend your record store
is on.

| Backend | Ledger | Preparation |
|---------|--------|-------------|
| Redis | `RedisTurnResumeLedger` | none. Keys are `{aimon:resume}:*` (standalone or Sentinel connection; a Redis Cluster connection is not accepted) |
| PostgreSQL | `PostgresTurnResumeLedger` | apply `V5__turn_resume_ledger.sql` (table `turn_resume_ledger`) |
| MongoDB | `MongoTurnResumeLedger` | apply the `turn_resume_ledger` collection and indexes in `init.js` |

Without a ledger the stack builds no resumer and logs one INFO line at assembly.

```
Turn resume inactive: no TurnResumeLedger is configured, so turns a shutdown cuts are not continued after a restart
```

### Spring Boot

Expose the ledger as a bean, over a connection the application has already opened.

```java
@Bean
TurnResumeLedger turnResumeLedger(DataSource dataSource) {
    return new PostgresTurnResumeLedger(dataSource);
}
```

```java
@Bean
TurnResumeLedger turnResumeLedger(StatefulRedisConnection<String, String> connection) {
    return new RedisTurnResumeLedger(connection);
}
```

```java
@Bean
TurnResumeLedger turnResumeLedger(MongoClient client) {
    return new MongoTurnResumeLedger(client.getDatabase("aimon"));
}
```

The ledger is the host's; the stack does not close it. The configuration keys are in §6.

### `AimonStackSpec`

```java
SessionSpec session = SessionSpec.builder()
        .recordStore(recordStore)
        .turnResumeLedger(new PostgresTurnResumeLedger(dataSource))
        .build();
```

To turn it off, give `.turnResume(TurnResumePolicy.disabled())`.

---

## 3. Turning it off per agent

Use `resume-on-restart` in the agent definition's (AGENT.md) frontmatter. The default is `true`.

```yaml
---
name: release-operator
resume-on-restart: false
---
```

- Only an unquoted boolean is accepted. A quoted `"false"` or a number is an error when the definition is read.
- The camelCase `resumeOnRestart` is an error.
- **The definition at resume time decides.** If a new deploy turns the key off, nothing is resumed once that deploy is up.

Agents worth turning it off for: agents that need a person to confirm each step, and short question-and-answer agents (a
cut question can simply be asked again).

---

## 4. Fitting it to a deployment

Resume is for **turns that outlast the drain timeout**. A turn that finishes within the drain timeout is never cut. So set
a generous drain timeout first, and keep resume as the insurance for turns longer than that.

| Value | Setting | Default |
|-------|---------|---------|
| Drain timeout | `aimon.session.shutdown-drain-timeout` / `SessionSpec.drainTimeout(...)` | 30 s |
| Process termination grace | k8s `terminationGracePeriodSeconds` | 30 s (k8s default) |

**The termination grace must be longer than the drain timeout.** The ledger is written **after** the drain timeout runs
out, just before the surviving turns are cut. A SIGKILL before that leaves no entry, and that turn is not resumed.

```yaml
spec:
  terminationGracePeriodSeconds: 60   # drain timeout (e.g. 40s) + the ledger write + headroom
```

**The deploy that introduces it.** Turns cut by the deploy that brings this feature in are not resumed: the nodes going
down in that deploy are the old build, which knows no ledger. Resumes start with the deploy after it.

**While versions are mixed.** During a rolling upgrade, an old node that rewrites a session record drops its resume record
(`openTurn`), and that session is not resumed. Usually this is a session the user has spoken to again. The cut trail and
the rewind point stay, so a person can still run it again.

---

## 5. What a resumed turn does

The resume turn's input is a fixed notice. The model receives it right after the cut turn's trail.

```xml
<system-reminder key="turn-resume">
The previous turn was stopped by a server shutdown at 2026-12-16T09:12:03Z before it finished.
The messages and tool results above are what happened before the stop.
- A tool result marked "outcome unknown" or "interrupted by server shutdown" may or may not have taken effect.
  Check the current state before repeating any action that changes something.
- Background commands, monitors and subagents started before the stop are no longer running.
- If an action needs approval and is refused, stop and report what is left instead of retrying.
Continue the request in the last user message before the stop. If that work is already complete, say so briefly.
Answer in the language the user wrote in.
</system-reminder>
```

A cut tool call carries one of two markers as its result. Both mean "whether it took effect is unknown".

| Marker | When |
|--------|------|
| `Outcome unknown — the process stopped while this tool call was running.` | The process died while the tool ran and there is no result. Filled in when the next turn starts |
| `[Interrupted by server shutdown while running — the outcome is uncertain; verify before retrying]` | A tool returned an error after the shutdown interrupt reached it. Put in front of that error |

The resume turn runs **as the user (principal) who submitted the original turn**. If the original turn had no principal it
runs as the session owner, and with neither it is not resumed. Budgets, usage quotas, hooks and events apply exactly as to
any turn.

**Work that is not a session turn does not carry on.** Background commands, monitors, background subagents and scheduled
routines end with the node. The notice tells the model so.

### A turn nobody is watching

Nobody watches a resume turn. Its result stays in the transcript, but if no client is subscribed to its events at that
moment, nobody receives them.

**Approvals.** The approval of side-effecting tools (`SideEffectApprovalGate`) is denied by the default handler when
nobody is there. Approvals given before the shutdown are lost with the restart unless the approval store is durable, so the
resume turn asks again and is denied. The notice tells the model to stop and report what is left when that happens.

An `AskPromptHandler` receives only the prompt text, so it cannot tell a resume turn. If you use an interactive handler
that waits for a person, give the handler its own deadline — while it waits, that session's turn is held.

**Blocking risky tools in resume turns.** A resume turn carries the execution attribute `TurnResumeAttributes.REASON`
(`aimon.resume.reason`), and that attribute reaches hook contexts. A `PreToolHook` can block chosen tools in resume turns
only.

```java
@Bean
AimonAgentCustomizer blockDeploysOnResume() {
    return new AimonAgentCustomizer() {
        @Override
        public boolean supports(AgentDescriptor agent) {
            return true;
        }

        @Override
        public void registerHooks(AgentDescriptor agent, HookRegistry hooks) {
            hooks.register(HookEventType.PRE_TOOL, (PreToolHook) context -> {
                final boolean resumed = context.getExecutionAttributes().containsKey(TurnResumeAttributes.REASON);
                final String tool = context.getCurrentToolUse().getName();
                return resumed && Set.of("Deploy", "Rollback").contains(tool)
                        ? HookResult.block(tool + " is not run unattended after a restart; ask the user to confirm")
                        : HookResult.success();
            });
        }
    };
}
```

The block reason reaches the model as a tool error. Since the notice says "stop and report if refused", the model sums up
what is left and answers.

---

## 6. Configuration

| Spring key | `TurnResumePolicy` | Default | Meaning |
|------------|--------------------|---------|---------|
| `aimon.session.turn-resume.enabled` | `disabled()` | `true` | Whether to resume at all |
| `aimon.session.turn-resume.max-age` | `maxAge` | `30m` | A turn cut longer ago than this is not resumed. At most 12 hours |
| `aimon.session.turn-resume.max-chain` | `maxChain` | `2` | Cap on a resume turn being cut and resumed again in a row |
| `aimon.session.turn-resume.max-attempts` | `maxAttempts` | `5` | Cap on submission attempts for one entry |
| `aimon.session.turn-resume.sweep-interval` | `sweepInterval` | `30s` | How often the ledger is swept |
| — | `initialDelay` | 5 s | Until the first sweep after start |
| — | `retryDelay` | 30 s | Until a postponed or refused entry is looked at again |
| — | `claimTtl` | 2 min | How long one node holds an entry. If that node dies, another takes it after this |
| — | `batchSize` | 50 | Entries looked at per sweep |

Values marked `—` are changed only through `SessionSpec.turnResume(TurnResumePolicy.builder()...build())`.

```yaml
aimon:
  session:
    turn-resume:
      max-age: 15m
      max-chain: 1
```

---

## 7. Watching it

**Metrics.** These are `SessionMetrics` callbacks. They do nothing by default, so receive them in the `SessionMetrics`
implementation you give the router and forward them to your metrics system.

| Callback | When |
|----------|------|
| `onTurnResumeRegistered()` | The node shutting down wrote an entry |
| `onTurnResumeRegisterFailed()` | It could not (the shutdown goes on) |
| `onTurnResumeSubmitted(sessionId)` | A resume turn was submitted |
| `onTurnResumeDeferred()` | Postponed — the session is still held, the submit was refused, or the turn is known not to have run |
| `onTurnResumeDropped(reason)` | Given up without resuming (table below) |
| `onTurnResumeSettled(sessionId, completionReason)` | The resume turn ended |

Right after a deploy, similar counts of `Registered` and `Submitted` are healthy. On `RegisterFailed` look at the ledger
backend's connection; on many `Dropped`, look at the reasons.

**Logs.** One resume leaves lines like these.

```
WARN  DefaultSessionRouter -- closeGracefully: 1 in-flight turn(s) did not drain within PT30S; interrupting and forcing close
INFO  TurnResumer -- Resuming session s-42: its turn was cut by SYSTEM_SHUTDOWN at 2026-12-16T09:12:03Z on node-a (resume 1 in a row)
```

A dropped entry is logged as `Not resuming session <id>: <reason>`. Reasons a user may need to hear of (age, attempt and
chain caps, …) are WARN; a turn that had already finished, or another turn having run since, is INFO.

---

## 8. When nothing is resumed

| Symptom · reason | Cause | What to do |
|------------------|-------|------------|
| Nothing happens, `Turn resume inactive` in the startup log | No ledger | §2 |
| No `did not drain` in the deploy log | Every turn finished within the drain timeout | Healthy |
| `did not drain` but no `Registered` | The ledger is not wired to the router, or a short termination grace SIGKILLed first | §2, §4 |
| `Dropped(TURN_FINISHED)` | The turn finished just before the cut, or the user rewound it. An old node rewriting the record lands here too | Healthy (§4, mixed versions) |
| `Dropped(SUPERSEDED)` | The user interrupted that turn afterwards | Healthy |
| `Dropped(AGENT_OPTED_OUT)` | The agent has `resume-on-restart: false`, or this node does not declare that agent | §3 |
| `Dropped(NO_PRINCIPAL)` | Neither the original turn nor the session recorded a user | Give `SubmitRequest.owner` on the first submit |
| `Dropped(TOO_OLD)` | Past `max-age` — every node was down a long time | §6 |
| `Dropped(MAX_CHAIN)` | The resume turn kept being cut, deploy after deploy | Raise the drain timeout |
| `Dropped(MAX_ATTEMPTS)` | The submit kept being refused | Check that session's agent binding and the peers' state |
| The resume turn ends `ABORTED` at once | Another turn started on that session just before the resume | Healthy — a stale resume was stopped |

**Cases that are not resumed** — crashes (kill -9, OOM, a SIGKILL past the termination grace), work that is not a session
turn, the CLI. What is left is in [`backlog/turn-resume-open-items.md`](../../backlog/turn-resume-open-items.md).

A turn that is not resumed still keeps its trail and rewind point. The user can come back and run it again with
`retryLastTurn()`.

---

## Related documents

- [`turn-resume.md`](../../design/session/turn-resume.md) — the design and its decisions
- [`web-session-deployment-guide.en.md`](web-session-deployment-guide.en.md) — `SessionRouter` deployment, graceful shutdown
- [`agent-session-guide.en.md`](agent-session-guide.en.md) — `LiveSession` and `retryLastTurn()`
- [`hook-development-guide.en.md`](../hook/hook-development-guide.en.md) — writing a `PreToolHook`
