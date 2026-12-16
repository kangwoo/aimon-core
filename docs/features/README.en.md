---
translated_from: docs/features/README.md
source_commit: 05b4e424
---

# Feature Documentation (Features)

This is where you come in when you have to go deep on one feature. Each directory corresponds to **one feature area**, and that area's usage guide, development guide and operations guide sit together in the one folder (the split is by **feature**, not by reader role).

- To skim what exists first → [`../overview/features.en.md`](../overview/features.en.md) (the feature catalogue)
- For why it was designed that way → the **design rationale** links in each section

---

## `agent-execution/` — agent execution

The ReAct loop, turn handling, interruption, the input queue.

| Document | Contents |
|------|------|
| [`command-queue-guide.en.md`](agent-execution/command-queue-guide.en.md) | How user input that arrives mid-turn is queued and handled |
| [`interruptible-tools-guide.en.md`](agent-execution/interruptible-tools-guide.en.md) | External interruption — Ctrl+C, NOW priority input — and `InterruptBehavior` |
| [`system-reminder-convention.en.md`](agent-execution/system-reminder-convention.en.md) | The convention for injecting `<system-reminder>` synthetic context |
| [`context-engine-guide.en.md`](agent-execution/context-engine-guide.en.md) | Choosing the engine that shrinks a long conversation's context — `default` / `rolling`, the `SessionHistory` tool |
| [`usage-quota-guide.en.md`](agent-execution/usage-quota-guide.en.md) | Cumulative token and cost limits per session, user, tenant and day — turning them on, fork accounting, the soft limit's overshoot bound |

Design rationale: [`agent-runtime-scope.md`](../design/agent-execution/agent-runtime-scope.md) ·
[`orca-executor.md`](../design/agent-execution/orca-executor.md) ·
[`interceptor.md`](../design/agent-execution/interceptor.md) ·
[`interrupt.md`](../design/agent-execution/interrupt.md) ·
[`compaction.md`](../design/agent-execution/compaction.md) ·
[`context-engine.md`](../design/agent-execution/context-engine.md) ·
[`artifact.md`](../design/agent-execution/artifact.md) ·
[`usage-quota.md`](../design/agent-execution/usage-quota.md)

## `session/` — sessions

Conversation persistence, the live session handle, multi-node deployment.

| Document | Contents |
|------|------|
| [`agent-session-tutorial.en.md`](session/agent-session-tutorial.en.md) | Attaching a session for the first time — starting from the smallest example |
| [`agent-session-guide.en.md`](session/agent-session-guide.en.md) | The `LiveSession` API reference and event streaming |
| [`web-session-deployment-guide.en.md`](session/web-session-deployment-guide.en.md) | `SessionRouter` single-node / multi-node deployment |
| [`turn-resume-guide.en.md`](session/turn-resume-guide.en.md) | Continuing turns a restart or deploy cut — turning it on, deployment settings, watching it, troubleshooting |

IMPORTANT: read the difference between a session (`SessionRecord`) and a live session (`LiveSession`) first —
[`../overview/scope-model.en.md` §3](../overview/scope-model.en.md).

Design rationale: [`session-model.md`](../design/session/session-model.md) ·
[`session-model.md`](../design/session/session-model.md) ·
[`routing.md`](../design/session/routing.md) ·
[`backends.md`](../design/session/backends.md) ·
[`backends.md`](../design/session/backends.md) ·
[`turn-resume.md`](../design/session/turn-resume.md)

## `tool/` — tools

The unit through which an agent interacts with the outside world.

| Document | Contents |
|------|------|
| [`tool-development-guide.en.md`](tool/tool-development-guide.en.md) | **The canonical text for building a new tool** — the `Tool` contract, schemas, error handling, permissions |
| [`parallel-tool-execution-guide.en.md`](tool/parallel-tool-execution-guide.en.md) | Running tools in parallel within one batch (`ConcurrencyBehavior`) |
| [`monitor-guide.en.md`](tool/monitor-guide.en.md) | Background monitors — turning them on, how the agent uses them, when events arrive, writing a host source, permissions and limits |
| [`tool-search-guide.en.md`](tool/tool-search-guide.en.md) | Tool search — when to use it, turning it on (hand assembly), how the agent uses it, how long activation lasts, permissions, troubleshooting |
| [`browser-tool-guide.en.md`](https://github.com/kangwoo/aimon-browser/blob/main/docs/browser-tool-guide.en.md) | Configuring and using the Playwright-backed `Browser` tool. **Not in this repository** — it moved to [aimon-browser](https://github.com/kangwoo/aimon-browser) with the module |

Design rationale: [`parallel-execution.md`](../design/tool/parallel-execution.md) ·
[`tool-search.md`](../design/tool/tool-search.md) ·
[`monitor.md`](../design/tool/monitor.md)

## `skill/` — skills

A declarative capability package bundling prompts, tools and hooks.

| Document | Contents |
|------|------|
| [`builtin-agent-skill-guide.en.md`](skill/builtin-agent-skill-guide.en.md) | The built-in Agent/Skill system and user-defined overrides |

The standard specification: [`agentskills-specification.md`](../references/agentskills-specification.md) ·
[`aimon-skill-extensions.md`](../references/aimon-skill-extensions.md)

Design rationale: [`command-unification.md`](../design/skill/command-unification.md) ·
[`approval-scope.md`](../design/skill/approval-scope.md)

Migration: [`custom-command-to-skill.md`](../migration/custom-command-to-skill.md)

## `hook/` — hooks

Intervening at thirteen points in the lifecycle.

| Document | Contents |
|------|------|
| [`hook-development-guide.en.md`](hook/hook-development-guide.en.md) | Writing a hook — the event types, `HookFeedback` |
| [`hook-config-guide.en.md`](hook/hook-config-guide.en.md) | File-based hook configuration, hot reload, layered merging |

The parity boundary: [`hooks-specification.md`](../references/hooks-specification.md)

Design rationale: [`hook-system.md`](../design/hook/hook-system.md) ·
[`async-rewake.md`](../design/hook/async-rewake.md)

## `subagent/` — subagents

A sub-agent running in an isolated context.

| Document | Contents |
|------|------|
| [`subagent-development-guide.en.md`](subagent/subagent-development-guide.en.md) | Defining and registering a subagent in code (Java) with `Subagent.builder()` |

Design rationale: [`code-defined-registration.md`](../design/subagent/code-defined-registration.md) ·
[`execution.md`](../design/subagent/execution.md)

## `workflow/` — workflows

Deterministic orchestration of several subagents.

| Document | Contents |
|------|------|
| [`workflow-cli-guide.en.md`](workflow/workflow-cli-guide.en.md) | The `Workflow`/`WorkflowJs` tools and the `/runs` command from the CLI |
| [`workflow-usage-guide.en.md`](workflow/workflow-usage-guide.en.md) | Assembling, running, backgrounding and resuming in code |

Design rationale: [`workflow.md`](../design/workflow/workflow.md) and
phase [3](../design/workflow/workflow.md) ·
[4](../design/workflow/workflow.md) ·
[5](../design/workflow/workflow.md)

## `llm/` — LLM integration

The provider abstraction and its instrumentation.

| Document | Contents |
|------|------|
| [`llm-provider-development-guide.en.md`](llm/llm-provider-development-guide.en.md) | Implementing a new `LlmClient` |
| [`llm-usage-metering.en.md`](llm/llm-usage-metering.en.md) | Token and cost metering |

Design rationale: [`streaming.md`](../design/llm/streaming.md) ·
[`multimodal-content.md`](../design/llm/multimodal-content.md) ·
[`cancellation.md`](../design/llm/cancellation.md)

## `memory/` — memory

Long-term memory that persists across sessions.

| Document | Contents |
|------|------|
| [`memory-usage-guide.en.md`](memory/memory-usage-guide.en.md) | From recording an observation through to recall |

Design rationale: [`peer-memory.md`](../design/memory/peer-memory.md)

## `knowledge/` — knowledge / wiki

Indexing and searching documents fed in from outside.

| Document | Contents |
|------|------|
| [`opensearch-knowledge-store-guide.en.md`](knowledge/opensearch-knowledge-store-guide.en.md) | The OpenSearch RAG Knowledge Store |

A reference pattern: [`llm-wiki.md`](../references/llm-wiki.md)

Design rationale: [`knowledge-and-rag.md`](../design/knowledge/knowledge-and-rag.md) (the interface + keyword search) ·
[`knowledge-and-rag.md`](../design/knowledge/knowledge-and-rag.md) (vector/RAG — supersedes the Phase 2 proposal of the previous document)

## `scheduling/` — scheduling

Cron and one-shot scheduled execution, and routines.

| Document | Contents |
|------|------|
| [`quartz-scheduling-web-deployment-guide.en.md`](scheduling/quartz-scheduling-web-deployment-guide.en.md) | Deploying the Quartz cluster scheduler |

Design rationale: [`llm-scheduling-agent.md`](../design/scheduling/llm-scheduling-agent.md)

## `observability/` — observability

| Document | Contents |
|------|------|
| [`execution-tracing-guide.en.md`](observability/execution-tracing-guide.en.md) | Configuring, querying and redacting execution traces |

Design rationale: [`tracing.md`](../design/observability/tracing.md) ·
[`tracing.md`](../design/observability/tracing.md)

---

## Areas without a dedicated guide yet

Features that are in the catalogue but have no separate guide document. For now **the design documents and the Javadoc are canonical**.

| Area | Where to look for now |
|------|-----------|
| MCP integration | [`mcp-tool.md`](../design/integration/mcp-tool.md) |
| Sandboxes | [the aimon-sandbox repository](https://github.com/kangwoo/aimon-sandbox) — the design document (`docs/design/sandbox.md`) and the module READMEs moved there |
| Filesystem / shell | the `package-info.java` of `at.aimon.core.filesystem` · `at.aimon.core.shell` |
| Commands (`/compact` and the rest) | [`command-unification.md`](../design/skill/command-unification.md) |
| Permissions / credentials | [`tool-development-guide.en.md` › the permission system](tool/tool-development-guide.en.md) |

## When adding a new document here

- Put it in the feature-area directory. Create one if it does not exist (name the directory after the area name in the catalogue).
- Add one line to the matching section of this index.
- If that feature is not in the [`../overview/features.en.md`](../overview/features.en.md) catalogue, add it there too.
- **Design rationale does not go here** — put it under [`../design/`](../design/README.md) and link to it.
