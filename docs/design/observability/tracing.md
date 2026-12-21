# 실행 트레이싱 (Tracing) 설계

> LangSmith 스타일의 계층형 실행 트레이스를 남겨 LLM 에이전트 실행을 사후 디버깅한다.
>
> 적용 대상: `aimon-core` (`at.aimon.core.tracing`), `aimon-cli`
> Status: **핵심 경로 구현 완료** — TURN→ITERATION→{LLM, TOOL} 트리 + 서브에이전트 중첩
> (TOOL→SUBAGENT→ITERATION→{LLM, TOOL}) + payload 캡처 + 레닥션. 미구현 항목은 §9 에 명시한다.
> 서브에이전트 중첩의 설계와 구현 차이는 [`subagent-trace-nesting.md`](subagent-trace-nesting.md) 에 있다.

---

## 1. 개요

### 1.1 목적

한 번의 **턴**을 계층형 Span 트리로 기록하여 다음을 사후에 재구성한다.

- 어떤 프롬프트로 LLM 을 호출했고 어떤 응답·토큰·지연이 나왔는가
- ReAct 루프가 몇 번 돌았고 각 iteration 에서 무엇을 했는가
- 어떤 도구를 어떤 입력으로 호출했고 무엇을 반환했는가 (성공/실패/지연)
- 서브에이전트가 어떤 목표로 spawn 됐고 내부에서 무엇을 했는가
- 어디서 에러·중단·compaction 이 발생했는가

### 1.2 배경 — 새 메커니즘이 아니라 횡단 소비자

AIMON 에는 이미 관찰·제어에 인접한 메커니즘이 **4종** 있다. 그러나 어느 것도 "한 턴 전체를 부모-자식
Span 트리로 영속화" 하지 못한다 — 특히 **LLM 호출 자체를 관측할 지점이 없다**.

| 메커니즘 | 패키지 | 경계 | 트레이싱 관점의 가치 |
|---|---|---|---|
| `AgentExecutionInterceptor` | `agent.interceptor` | `execute()` 1회 | 턴 root span 경계로 적합하나 ReAct 내부는 못 봄 |
| Hook 시스템 | `hook` | 도구·라이프사이클 | 풍부한 입출력 payload. tool/subagent/compaction span 소스로 검토했으나, 구현은 셋 다 직접 계측이다(§5 · D11 · D12) |
| `AgentExecutionEvent` | `agent.stream` | ReAct 내부 도달점 | iteration 경계를 주는 **유일한** 소스 |
| `LlmCallMetadata` | `llm` | LLM 호출당 | `traceId`/`component`/`parentComponent`/`tags` 보유 → **Span 컨텍스트 캐리어로 재활용** |

> **핵심 인사이트**: 트레이싱은 *새 관찰 메커니즘*이 아니라 *기존 4종을 소비하는 횡단 관심사*다.
> 새로 만드는 것은 ① Span 도메인 모델 ② Span 트리 조립기(`Tracer`) ③ 저장/반출 SPI 셋이고,
> 보강하는 코드 변경은 **LLM Span 캡처(데코레이터) 한 곳**과 **metadata enrich 한 곳**뿐이다.

### 1.3 핵심 설계 원칙

- **Fail-safe** — 트레이싱은 어떤 경우에도 에이전트 실행을 깨뜨리지 않는다. 모든 Span 연산은 격리되고
  실패 시 조용히 drop 한다. 기본값 `Tracer.noop()` 으로 오프 시 제로 오버헤드. 어느 경로가 어떤 장치로 격리되고
  어디가 아직 직접 부르는지는 §4.5 가 적는다.
- **비침투 우선 (OCP)** — 데코레이터 + 기존 `EventEmitter`/Hook 경로를 우선하고, 정확한 중첩이
  필요한 곳만 executor 에 최소 주입점을 둔다.
- **명시적 컨텍스트 전파 (thread-local 금지)** — 병렬 도구 디스패치와 async 스트리밍 때문에
  thread-local 부모 추적은 깨진다. SpanContext 는 **이미 존재하는 캐리어**(`LlmCallMetadata`)에
  명시적으로 싣는다.
- **멀티 인스턴스 대응** — Span 저장은 `TraceSpanStore` 인터페이스로 분리하고 in-memory 기본 구현을
  제공한다. 백엔드 교체는 리팩토링이 아니라 구현체 교체.
- **벤더 중립** — Span 모델을 OpenTelemetry GenAI semantic conventions 에 호환되게 두어 자체 뷰어 대신
  외부 UI(Jaeger / Tempo / Langfuse / Phoenix)로 반출한다.

### 1.4 비목표

- 자체 트레이스 뷰어 UI (외부 OTLP 백엔드로 위임 — §6.5)
- 분산 추적용 W3C `traceparent` 헤더 전파 (HTTP 경계는 범위 밖)
- 프롬프트 평가/회귀 데이터셋(LangSmith 의 evaluation)

### 1.5 용어

| 용어 | 정의 |
|---|---|
| **Session** | 하나의 세션(`SessionId`) 전체. 여러 턴(trace)을 묶는 상위 그룹. 기존 `LlmCallMetadata.traceId` 에 대응 (LangSmith 의 thread/session) |
| **Trace** | 한 **턴**(`LiveSession.submit()` 1회 → `executor.execute()` 1회)에 대응하는 Span 트리 전체. **턴 root span id 로 식별** |
| **Span** | 트레이스 내 단일 작업 단위(turn/iteration/llm/tool/subagent/compaction) |
| **Root Span** | 트레이스 최상위 Span(turn). `parentSpanId == null`. 이 span id 가 곧 traceId |
| **SpanContext** | 자식에게 전파되는 경량 토큰 `(sessionId, traceId, spanId, parentSpanId)` |
| **Tracer** | Span 을 시작·종료하는 SPI. 절대 throw 하지 않음 |
| **Exporter** | 완료 Span 을 외부 시스템(OTLP 등)으로 반출하는 SPI |

> **id 용어 정리**: `LlmCallMetadata.traceId` 필드는 실제로 세션 id 이며 본 설계는 이를 **session id**
> 로 재해석한다(기존 의미·코드 무변경). per-turn **trace** 는 턴 root span id 로 별도 식별하고,
> 그 값을 예약 태그로 metadata 에 함께 싣는다 (§4.3).

---

## 2. 기존 자산과 공백

### 2.1 재사용 자산

**`LlmCallMetadata`** — 트레이싱 백본. `getTraceId()` / `getComponent()` / `getParentComponent()` /
`getTags()` / `withDefaults(defaults)`(비파괴 병합) + `Feature.REACT_LOOP`·`Feature.COMPACTION` 상수.

**`LlmResponse`** — LLM Span 데이터로 충분. `getTextContent()` / `getToolUses()` / `getTokenUsage()`.

**`LlmClient.sendMessage(systemPrompt, messages, tools, modelConfig, metadata)`** — 권위 진입점이자
데코레이터로 감쌀 유일한 지점.

**`AgentExecutionEvent`** (sealed) — `IterationStarted` · `AssistantMessageReceived` · `ToolUseStarted` ·
`ToolResultReady` · `IterationCompleted` · `ExecutionCompleted` · `ExecutionError` · `CompactBoundary` ·
`InterruptedAt`. 각 이벤트가 `timestamp` + `AgentRuntimeId` + `iteration` 보유.

**Hook (`HookEventType`)** — `PRE_TOOL`/`POST_TOOL`, `ON_START`/`ON_STOP`(`ExecutionMetadata`),
`SUBAGENT_START`/`SUBAGENT_STOP`, `PRE_COMPACT`/`POST_COMPACT`, `PERMISSION_*`.

**`SessionRecordStore`** — `TraceSpanStore` 가 그대로 모방할 멀티 인스턴스 저장 패턴.

### 2.2 공백

| 항목 | 문제 |
|---|---|
| **LLM 호출 관측** | Hook/Interceptor 모두 가로채지 못함 → **결정적 공백**. 유일한 길은 `LlmClient` 데코레이터 |
| 부모-자식 연결 | 이벤트는 iteration 번호만 제공. 병렬 도구·subagent 중첩의 부모 결정이 모호 |
| Span 영속화 | 없음 → 사후 디버깅·조회 불가 |
| 민감정보 | 없음 → 프롬프트/도구 입력의 credential·PII 노출 위험 |

### 2.3 기존 부분 구현 — 발명이 아니라 확장

AIMON 에는 이미 **coarse 한 이름 기반 usage-attribution 체인**이 있다. 트레이싱은 이를 대체하지 않고
그 위에 고유 invocation id·정확한 중첩·영속화를 얹는다.

| 자산 | 현재 동작 |
|---|---|
| traceId = sessionId | `OrcaAgentExecutor` 가 `effectiveMetadata = request.metadata.withDefaults(component=agentName, feature="react-loop", traceId=sessionId)` |
| 이름 기반 부모 체인 | `SubagentLlmDefaults.effectiveMetadata` — `component=subagentName`, `parentComponent=부모 component`, `feature="subagent"`, 나머지는 `withDefaults` 로 상속 |
| ToolContext 전파 스파인 | `ToolContextKeys.LLM_CALL_METADATA_KEY` — executor 가 effective metadata 를 주입 → `TaskTool` 등 sub-execution 진입점이 읽어 서브에이전트에 전파 |

| 측면 | 기존 (component 체인) | 트레이싱 (span 트리) |
|---|---|---|
| 식별 단위 | 컴포넌트 **이름** (저카디널리티) | invocation 별 **고유 span id** (고카디널리티) |
| 입도 | 세션 1개가 traceId 공유 | 턴 = trace, 세션 = session |
| 중첩 | 단일 레벨 부모(이름)만 | turn→iteration→llm/tool→subagent 완전 중첩 |
| 동일 컴포넌트 2회 호출 | 구분 불가 | span id 로 구분 |
| 영속·조회 | 없음 | `TraceSpanStore` 로 영속·트리 재구성 |
| 용도 | 토큰 사용량 **집계** | 실행 **디버깅** |

두 체계는 **공존**한다. `component`/`parentComponent` 는 저카디널리티 집계용으로 보존하고, 고유 span
id 는 예약 태그로 분리해 싣는다 (§4.3, §6.3).

---

## 3. 아키텍처

```
┌───────────────────────────────────────────────────────────────────────┐
│  관찰 소스                                                              │
│   Hook           AgentExecutionEvent        TracingLlmClient (신규)      │
│   (tool/subagent  (iteration 경계)          (LLM 호출 데코레이터)         │
│    /compaction)          │                          │                   │
└───────┬──────────────────┬──────────────────────────┬──────────────────┘
        ▼                  ▼                          ▼
┌───────────────────────────────────────────────────────────────────────┐
│  Tracer — Span 시작/종료, 부모-자식 조립, fail-safe                      │
│   startRoot(...) / startChild(parent, ...) ─▶ Span ─▶ close()           │
└───────────────────────────────────┬───────────────────────────────────┘
                                     │  완료된 TraceSpan (불변, 레닥션 후)
                       ┌─────────────┴─────────────┐
                       ▼                           ▼
        ┌──────────────────────────┐   ┌──────────────────────────┐
        │ TraceSpanStore (SPI)     │   │ SpanExporter (SPI)        │
        │  · InMemory (core 기본)   │   │  · noop (기본)            │
        │  · postgres / mongo (외)  │   │  · OTLP / Langfuse (외)   │
        └──────────────────────────┘   └──────────────────────────┘
                       │
                       ▼
              조회 (byTrace = 한 턴, bySession = 한 세션)
```

위 그림은 초기 설계의 관찰 소스 구도다. 구현에서 tool · subagent · compaction span 은 Hook 이 아니라 각각 executor 의
도구 호출 래퍼(`ToolCallTracing`), 서브에이전트 매니저(D11), 엔진 · 가드에 실린 `CompactionObserver`(D12)가 연다.

### 3.1 4계층에서의 위치

인터셉터 설계가 정의한 3계층에 트레이싱을 더한다. 트레이싱은 이들을 **대체하지 않고 소비**한다.

| 계층 | 메커니즘 | 관심사 | 트레이싱과의 관계 |
|---|---|---|---|
| 실행 체인 제어 | Interceptor | 차단·변환 | 턴 root span 경계로 활용 가능 |
| 도구 라이프사이클 | Hook | 도구 제어·감사 | tool/subagent/compaction Span 소스 후보(구현은 직접 계측 — §5) |
| 진행 관찰 | Event | UI·로그 tail | iteration Span **소스** |
| **사후 디버깅** | **Tracing** | **Span 트리 영속화** | 위 3종을 소비 + LLM Span 보강 |

---

## 4. 핵심 설계

### 4.1 도메인 모델

```java
public enum SpanType   { TURN, ITERATION, LLM, TOOL, SUBAGENT, COMPACTION, RETRIEVER, COMMAND, ROUTINE }
public enum SpanStatus { OK, ERROR, INTERRUPTED }
```

`TraceSpan` — 불변 값 객체(빌더, `record` 금지):

| 필드 | 타입 | TURN | ITER | LLM | TOOL | SUBAGENT | 설명 |
|---|---|:--:|:--:|:--:|:--:|:--:|---|
| `sessionId` | String | ● | ● | ● | ● | ● | 세션 단위 그룹 (= 기존 metadata.traceId) |
| `traceId` | String | ● | ● | ● | ● | ● | 턴 식별 (= 턴 root span id) |
| `spanId` | String | ● | ● | ● | ● | ● | Span 식별 |
| `parentSpanId` | String | – | ● | ● | ● | ● | root 는 null |
| `type` / `name` | SpanType / String | ● | ● | ● | ● | ● | 도구명 / 모델명 / `iteration#N` |
| `startTime` / `endTime` | Instant | ● | ● | ● | ● | ● | 지연 계산 (`latencyMillis()`) |
| `status` | SpanStatus | ● | ● | ● | ● | ● | OK / ERROR / INTERRUPTED |
| `inputs` / `outputs` | Object | ● | – | ● | ● | ● | userMessage·프롬프트·도구입력·goal / finalAnswer·응답·도구출력·summary |
| `errorMessage` | String | △ | △ | △ | △ | △ | ERROR 시 |
| `tokenUsage` | TokenUsage | △ | – | ● | – | △ | LLM 필수, turn/subagent 는 합계 |
| `model` | String | – | – | ● | – | – | LLM 한정 |
| `attributes` | Map | ● | ● | ● | ● | ● | agentRuntimeId, sessionId, iteration, principal, invokerType |

(● 필수 / △ 조건부 / – 해당 없음)

`COMMAND` · `COMPACTION` 은 `TOOL` 과, `ROUTINE` 은 `TURN` 과 같은 필드 규칙을 따른다(`ROUTINE` 의 `sessionId` 는
`routine:<taskId>`). `COMPACTION` 은 `tokenUsage` 를 싣지 않는다 — 그 아래 요약 LLM span 이 싣는다. `RETRIEVER` 는
예약 상수이고 지금 만드는 곳이 없다(§5).

> **시각 주의**: 값 객체는 시각을 **받기만** 한다. `Instant.now()` 호출은 `DefaultTracer` 내부 한
> 지점으로 격리하여 고정 `Clock` 주입으로 테스트 가능하게 한다.

### 4.2 `Tracer` SPI

```java
public interface Tracer {

    static Tracer noop();      // 기본값 — 제로 오버헤드

    /** 루트(턴) Span. */
    Span startRoot(String sessionId, SpanType type, String name, Map<String, Object> inputs);

    /** 자식 Span. parent 의 trace/session 을 상속한다. */
    Span startChild(SpanContext parent, SpanType type, String name, Map<String, Object> inputs);

    interface Span extends AutoCloseable {
        SpanContext context();                  // 자식 Span 의 parent 로 전달
        void setOutputs(Object outputs);
        void setTokenUsage(TokenUsage usage);   // LLM Span
        void setModel(String model);            // LLM Span
        void setAttribute(String key, String value);
        void error(Throwable t);
        void error(String message);
        void interrupted();
        @Override void close();                 // endTime 확정 → 레닥션 → store.record() + exporter.export()
    }
}
```

`startRoot` / `startChild` 를 **분리한** 이유는 nullable `parent` 파라미터 하나로 두 의미를 겸하게
하면 호출부에서 "root 를 의도했는지, 부모를 잃어버렸는지" 를 구분할 수 없기 때문이다. 루트는
`sessionId` 를 반드시 요구하고 자식은 `SpanContext` 를 반드시 요구한다 — 타입이 의도를 강제한다.

- **`NoopTracer`** — 모든 메서드 무동작. `start*()` 는 빈 핸들을 반환한다. 트레이싱 오프 시 분기·할당
  최소화.
- **`DefaultTracer`** — `TraceSpanStore` + `SpanExporter` + `SpanRedactor` + `Clock` + id 생성기를
  생성자 주입. `start*()` 에서 `spanId` 생성, `close()` 에서 레닥션 후 store/exporter 로 기록.

### 4.3 SpanContext 전파 — 명시적, thread-local 금지

**이미 존재하는 단일 캐리어 `LlmCallMetadata` 에 SpanContext 를 싣는다.** SpanContext 를 나르는 새 `ToolContext`
키는 만들지 않는다 — 전파 스파인(`LLM_CALL_METADATA_KEY`)이 이미 있다 (§2.3). 부모가 아니라 트레이서 객체 · 도구 span
핸들 · 캡처 정책을 나르는 도구 문맥 키는 따로 있다 — 이 절 끝의 "도구 문맥 키".

```java
public final class SpanContext {          // 경량 불변
    public static final String TAG_TRACE_ID       = "aimon.trace_id";
    public static final String TAG_PARENT_SPAN_ID = "aimon.parent_span_id";

    public static SpanContext root(String sessionId, String rootSpanId);   // trace=span=root, parent=null
    public static SpanContext of(String sessionId, String traceId, String spanId, String parentSpanId);
    public SpanContext child(String childSpanId);                          // parent=this.spanId, trace/session 상속

    public LlmCallMetadata writeInto(LlmCallMetadata base);                // 예약 태그로 직렬화
    public static Optional<SpanContext> readFrom(LlmCallMetadata metadata); // 예약 태그에서 복원
}
```

**예약 태그 매핑** — `component`/`parentComponent` 의 기존 저카디널리티 집계 의미를 그대로 두고, 고유
span id 만 태그로 분리한다.

```
metadata.traceId                       = sessionId  (= 기존 값 그대로)
metadata.tags["aimon.trace_id"]        = traceId    (턴 root span id)
metadata.tags["aimon.parent_span_id"]  = spanId     (이 호출의 부모 = 현재 활성 Span)
```

`TracingLlmClient` 는 이 태그를 읽어 LLM Span 을 `parent_span_id` 아래, `trace_id` 트리에 매단다.
`withDefaults()` 가 호출자 metadata 와 병합하므로 기존 호출부는 깨지지 않는다.

**전파 경로**

```
executor: effectiveMetadata 빌드 지점에서 root/iteration SpanContext 를 writeInto
   │  (= 기존 component/feature/traceId enrich 지점에 태그 2개 추가 — 변경 한 곳)
   ├─▶ LLM 호출:  gateway.sendMessage(..., metadata)     → TracingLlmClient 가 readFrom
   └─▶ ToolContext: LLM_CALL_METADATA_KEY = metadata     (iteration span 을 가리킨다)
            └─▶ [R1] executeSingleTool 이 TOOL span 을 열고, 도구에 주는 컨텍스트의 metadata 를
                     TOOL span 으로 회전 (ToolCallTracing.contextUnder)
                   └─▶ TaskTool → SubagentLaunchContext.parentLlmCallMetadata  (TOOL span)
                          └─▶ [R2] DefaultSubagentExecutionManager.runResolvedSubagent 가 SUBAGENT span 을
                                   열고 그 metadata 를 SUBAGENT span 으로 회전한 뒤 실행기에 넘긴다
                                 └─▶ SubagentLlmDefaults.effectiveMetadata(rotated)  — withDefaults 로 상속
                                        └─▶ [R3] DefaultSubagentExecutor 가 iteration 마다 ITERATION span 을
                                                 열고 그 iteration 의 LLM 호출과 도구 컨텍스트를 회전
                                               └─▶ 그 안의 도구 호출이 다시 R1 — 중첩 서브에이전트는 재귀
```

> **`withDefaults` 태그 병합 주의**: `SubagentLlmDefaults.effectiveMetadata` 는
> `builder(...).build().withDefaults(parentMetadata)` 형태이고 `withDefaults` 는 **`this` 가 태그
> 충돌 시 승리**한다. 따라서 회전된 `aimon.parent_span_id` 를 실으려면 그 태그를 `builder(...)` 쪽(=`this`)에
> 쓰거나, **병합 전에 부모 metadata 자체를 회전**해야 한다. 구현은 후자다(R2) — 매니저가
> `subagentSpan.enrich(parent)`(=`withTags`, 기존 값을 덮어씀)로 부모를 먼저 회전시키고, `this` 쪽에는 태그가
> 없으므로 회전된 태그가 그대로 상속된다. 그래서 `SubagentLlmDefaults` 와 code-behavior 경로는 바뀌지 않았다.
> 회전 지점이 이 셋인 이유는 D11 이다.

**도구 문맥 키 — 트레이서 · span 핸들 · 캡처 정책.** 부모는 메타데이터가 나른다. 그러나 도구가 자기 아래에 span 을
열려면(`ExecuteCode` 의 중첩 호출) 트레이서 자체가, 자기 span 에 속성을 달려면 그 span 의 핸들이 필요하다. 이 둘과
캡처 정책을 `ToolContextKeys` 의 세 키로 나른다(D14).

| 키 | 타입 | write-once | 묶는 곳 · 뜻 |
|---|---|:--:|---|
| `TRACER` | `Tracer` | ● | span 을 가리키는 `LLM_CALL_METADATA_KEY` 옆에 묶는다 — 메인 루프의 iteration 문맥, 포크의 iteration 문맥, COMMAND span 이 열린 슬래시 명령 문맥, 루틴 단계 문맥. 없으면 그 실행은 트레이싱되지 않는다. write-once 라 `ToolContextEnricher` 가 아래 호출의 span 을 다른 곳으로 돌릴 수 없다 |
| `TOOL_SPAN` | `SpanAttributes` | – | TOOL span 을 여는 곳마다 `ToolSpans.contextUnder` 가 회전한 메타데이터와 함께 넣는다. 중첩 호출마다 자기 span 으로 돌려야 하므로 write-once 가 아니다. 트레이싱되지 않는 호출에는 없다 |
| `TRACE_PAYLOAD_POLICY` | `TracePayloadPolicy` | ● | `TRACER` 와 같은 자리에 그 실행기의 정책으로 묶는다(§6.1) |

`SpanAttributes` 는 `setAttribute` 하나뿐인 인터페이스이고 `Tracer.Span` 이 그것을 확장한다. 도구는 자기 TOOL span 에
속성을 달 수 있지만 닫거나 오류로 끝내거나 부모를 바꿀 수 없다 — 그것은 span 을 연 루프의 일이다. `ExecuteCode` 가 이
핸들로 자기 span 에 다는 `ptc.*` 속성은 [프로그래매틱 도구 호출](../tool/programmatic-tool-calling.md) 의 "결과와 관측"
절이 정한다.

### 4.4 `TraceSpanStore` / `SpanExporter`

```java
public interface TraceSpanStore {                // application-scoped, thread-safe
    void record(TraceSpan span);
    Optional<TraceSpan> get(String spanId);
    List<TraceSpan> byTrace(String traceId);     // 트리 재구성 — 한 턴 전체
    List<TraceSpan> bySession(String sessionId); // 한 세션의 모든 턴
    void deleteOlderThan(Instant cutoff);        // 보존 정책
}

public interface SpanExporter {
    void export(TraceSpan span);
    default void flush() {}
    static SpanExporter noop();                  // 기본값
}
```

- **`InMemoryTraceSpanStore`**(core 기본) — `ConcurrentHashMap` + traceId/sessionId 보조 인덱스.
  CLI 디버깅용으로 **bounded**(최근 N 트레이스)하여 메모리 상한을 둔다.
- 외부 모듈 — `aimon-tracing-postgres` / `aimon-tracing-mongodb` 가 동일 인터페이스를 구현
  (`aimon-session-*` 구성과 동형).
- **`aimon-tracing-otlp`** — OTel GenAI semantic conventions 로 매핑해 OTLP 반출
  (`SpanType.LLM` → `gen_ai.*`) → Jaeger / Tempo / Phoenix / Langfuse 재사용.

### 4.5 Fail-safe

- `DefaultTracer` 는 기록 단계(`close()` — 레닥션 · store · exporter)의 실패를 내부 try/catch 로 삼키고 WARN 로그만
  남긴다(Hook 격리와 동일 원칙). 나머지 span 연산은 값을 채우기만 한다.
- 레닥터가 throw 하면 `close()` 의 try/catch 가 삼켜 **그 span 만 유실**되고 실행은 안전하다 —
  마스킹 실패 시 원문 저장보다 유실이 보안상 안전한 실패 모드다.

**`Spans` 헬퍼 — 다른 구현의 `Tracer` 와 `Span` 도 실행을 깨지 못하게.** `DefaultTracer` 는 던지지 않지만 `Tracer` 와
`Tracer.Span` 은 SPI 라 다른 구현은 던질 수 있다. 그래서 span 을 여는 일(`startRootSafely` · `startChildSafely` ·
`startChildOf` · `enrichSafely`)과 이미 열린 span 에 기록하는 일(`setAttributeSafely` · `setOutputsSafely` · `errorSafely` ·
`interruptedSafely` · `closeSafely`)을 `tracing.Spans` 의 정적 헬퍼로 감싼다(D13). 던지는 span 이 그것이 기록하는 작업을
실패시키거나, `finally` 에서 그 작업의 진짜 예외를 가리지 못하게 하기 위해서다.

- 잡는 것은 `RuntimeException` 뿐이다. `Error` 는 통과시킨다.
- 연산마다 첫 실패만 WARN, 이후는 DEBUG 로 남긴다 — 아주 깨진 트레이서가 호출마다 로그를 채우지 않게.
- `setAttributeQuietly` 는 DEBUG 만 남기는 변형이다. `TracingLlmClient` 가 LLM span 의 보조 속성(`ttftMs` · `streaming` ·
  `feature`)에 쓴다.

**지금의 적용 범위.** span 을 여는 일은 모든 계측 지점에서 실패해도 실행을 막지 않는다 — 대부분 위의 시작 헬퍼를 지나고,
TURN root 는 실행기 자신의 try/catch 가 감싼다. 이미 열린 span 의 기록이 헬퍼를 지나는 곳은 TOOL span 경로(루프의
`ToolCallTracing` 과 그것이 위임하는 `ToolSpans`, `ExecuteCode` 의 브리지와 속성 기록), 슬래시 스킬 루프의 ITERATION ·
TOOL span(§5), `TracingLlmClient` 의 보조 속성이다. 메인 · 포크 루프의 ITERATION · TURN span, SUBAGENT · COMMAND · ROUTINE
span, LLM span 의 본 기록은 아직 `Span` 메서드를 직접 부른다 — [TC-34](../../backlog/tool-contract-open-items.md).
COMPACTION 은 `CompactionObserver.failSafe` 가 관찰자 단위로 감싼다.

---

## 5. 계측 지점

| Span | 소스 | 시작 → 종료 | 비고 |
|---|---|---|---|
| **TURN** (root) | `execute()` 진입/`finally` | userMessage → `finalAnswerChars`(내용 캡처 정책이면 `finalAnswer` 도) + `ExecutionMetadata` | `traceId` 발급 지점. 백그라운드 완료 알림을 전달받은 턴이면 `subagent.received.taskIds`, 읽지 못하고 끝났으면 `subagent.received.unreadTaskIds` |
| **ITERATION** | `executeReActLoop` 의 step try/finally. 포크 루프(R3)와 슬래시 스킬 루프(`LlmSkillExecutor`)도 iteration 마다 연다 | ReAct step 경계 | iteration 번호 보유. 재진입이면 `loop.transition*`, 직전 꼬리에서 백그라운드 완료 알림을 받았으면 `subagent.received.taskIds`. 슬래시 스킬 루프의 것은 아래 "슬래시 스킬 루프" |
| **LLM** | `TracingLlmClient` 데코레이터 | `sendMessage` 진입 → 응답 | **유일한 LLM 캡처 경로**. 프롬프트·토큰·모델·지연 · `stopReason`. 스트리밍이면 `streaming=true` · `ttftMs`. 요청된 취소(토큰이 취소된 `LlmCallCancelledException`)는 `INTERRUPTED` |
| **TOOL** | 세 루프(메인 · 포크 · 슬래시 스킬)의 도구 호출 래퍼(`toolinvocation.ToolCallTracing` — 일반 절반은 `tools.ToolSpans` 에 위임) | 도구 입력 → 출력 | Event 보다 payload 가 풍부. 도구가 받는 컨텍스트의 metadata 를 TOOL span 으로 회전(R1)하고 `TOOL_SPAN` 을 넣는다(§4.3). `tool.path` 가 호출 경로를 말한다 — 루프가 연 span 은 `direct`, `ExecuteCode` 의 프로그램이 낸 중첩 호출은 `code`. 중첩 호출의 span 은 브리지가 `ExecuteCode` 의 TOOL span 아래 열고, 그 `ptc.*` 속성은 [프로그래매틱 도구 호출](../tool/programmatic-tool-calling.md) 의 "결과와 관측" 절이 정한다. 루틴 단계의 TOOL span 은 `tool.path` 대신 `invoker=ROUTINE` 을 단다(ROUTINE 행) |
| **SUBAGENT** | `DefaultSubagentExecutionManager.runResolvedSubagent` | goal → 결과·completionReason·토큰 합계 | 서브에이전트 실행당 1개. 포크의 ITERATION/TOOL/LLM 은 그 아래(R2·R3). 해석 실패·천장 거부도 ERROR span 으로 남는다 |
| **COMMAND** | `OrcaAgentExecutor.executeCommand`(`CommandTrace`) | 명령 이름·인자 길이 → 성공 여부·응답 길이 | 슬래시 명령 턴마다 1개, TURN 아래. 명령 도구 컨텍스트의 metadata 를 이 span 으로 회전 — 포크 스킬의 SUBAGENT 가 그 아래 붙는다 |
| **ROUTINE** (root) | `RoutineExecutor.execute` | taskId·단계 수 → 성공 여부·완료 단계 수 | 예약 루틴 실행(발화)마다 1개. 단계 **시도**마다 `TOOL` 자식(`invoker=ROUTINE`, `stepIndex`, `attempt`)을 열고 그 도구 컨텍스트를 회전 |
| **COMPACTION** | 컨텍스트 엔진·가드 안의 시도 지점(`agent.compact.CompactionObserver`, 트레이싱 구현은 `toolinvocation.TracingCompactionObserver`) | `trigger`·`strategy`(`in-place`/`view`/`rolling`)·`blockingForced`·`messagesBefore` → `outcome`·`kind`·전후 토큰·`summaryCalls`·`summaryChars` 등 | 압축 **시도**마다 1개. 요약 LLM span(`feature=compaction`)은 그 아래. AUTO 는 런 루트(TURN, 포크는 SUBAGENT) 아래 — 막는 ITERATION 의 앞 형제이고 `iteration=N` 속성, `/compact` 는 COMMAND 아래. 요약이 설치된 뒤 닫으므로 `postTokens` 는 보내는 뷰의 크기. 결과 없이 닫히면(엔진이 throw) ERROR, 신호가 선 채 그 취소 때문에 실패하면(원인에 `LlmCallCancelledException` · `CancelledExecutionException`, 또는 취소된 PreCompact 의 차단) INTERRUPTED — 취소와 겹쳤을 뿐인 다른 실패는 ERROR, PreCompact 차단은 OK(`outcome=blocked`). **압축하지 않은 판단**(NONE·WARN·차단기·잠금 경합·요약할 것 없음·합법 컷 없음)은 span 을 남기지 않는다 |

**턴 root 발급 시점** — `OrcaAgentExecutor.execute()` 는 **턴당 정확히 1회** 호출된다
(`DefaultLiveSession` 이 "Submitting turn" 과 함께 호출하고, `execute()` 가 `SessionId` 로 전사를
resume 하며, `OnStart`/`OnStop` 도 턴 단위로 bracket 된다). 따라서 턴 root span 은 `execute()` 진입에서
mint 하고 **기존 `try/finally` 에서 close** 한다 — OnStart 차단·에러를 포함한 모든 경로에서 정확히
닫히며 Hook 에 의존하지 않는다. metadata enrich 도 root mint 직후라 같은 위치에 응집된다.

**슬래시 스킬 루프** — 슬래시 명령이 인라인 스킬을 돌리면 그 루프(`LlmSkillExecutor`)가 호출자 문맥의 메타데이터가
가리키는 span — 슬래시 명령에서는 COMMAND span — 아래에 자기 span 을 연다. 호출자 문맥에 `TRACER` 와 span 을 가리키는
메타데이터가 둘 다 있을 때만 열고, 없으면 할당도 하지 않는다.

- LLM 호출 k 마다(0 부터) ITERATION span `iteration#k` 를 연다. 속성은 `iteration`, `invokerType=MAIN_AGENT`,
  `skill=<이름>`, 그리고 `ptc.unavailable_reason` 이다 — 마지막 것은 그 시점의 제안에서 읽으며 뜻은 PTC 문서의 "결과와
  관측" 절이 정한다. 그 응답의 도구 호출마다 그 아래 TOOL span(`tool.path=direct`, `skill`)을 연다.
- 스킬의 도구가 띄운 포크나 `ExecuteCode` 의 중첩 호출은 **그 호출의 TOOL span 아래**에 붙는다 — COMMAND span 아래가
  아니다. 도구에 주는 문맥이 그 TOOL span 으로 회전되기 때문이다.
- LLM 호출에는 span 위치만 실은 메타데이터(`Spans.traceCarrier` — 그룹 키 `traceId` 와 예약 태그 둘)를 넘긴다. 이 루프의
  호출은 귀속 필드 없이 나가므로 사용량 귀속이 바뀌지 않고, 예약 span 태그는 사용량 차원으로 읽히지 않는다(D15). 스킬의
  `LlmClient` 가 `TracingLlmClient` 일 때 LLM span 이 ITERATION 아래 생긴다 — CLI 와 Spring Boot 스타터는 둘 다 그것을
  넘긴다. 감싸지 않은 클라이언트면 LLM span 만 빠진다.
- 최대 반복과 정체는 열린 span 을 오류로 닫는다. 쿼터 검사는 다음 span 을 열기 전에 돌므로, 쿼터에 닿으면 마지막으로 돈
  직전 iteration 의 span 이 오류로 닫힌다. 루프의 예외도 열린 span 을 오류로 닫고, 모든 출구가 열린 span 을 닫는다.
- 열린 span 의 기록은 모두 `Spans.*Safely` 를 지난다(§4.5). TOOL span 의 내용 기록은 호출자 문맥의 `TRACE_PAYLOAD_POLICY`
  를 따른다(§6.1).

### 5.1 트리 조립 예시 (한 턴)

```
TURN  "turn:ops-bot"                               [traceId=T1]
├─ ITERATION #1
│  ├─ LLM  anthropic/claude   (prompt=..., tokens=1.2k/340, 1.4s)
│  └─ TOOL Read  (file_path=/etc/app.conf)         OK   38ms
├─ ITERATION #2
│  ├─ LLM  anthropic/claude   (tokens=1.5k/210, 1.1s)
│  ├─ TOOL Grep  (pattern=ERROR)   ┐ 병렬(CONCURRENT_SAFE)
│  └─ TOOL Read  (file_path=...)   ┘  ← SpanContext 로 부모 정확히 연결
└─ ITERATION #3
   ├─ LLM  anthropic/claude   (tokens=1.8k/512, 1.9s)
   ├─ TOOL Task  (prompt="200줄 로그 요약")
   │  └─ SUBAGENT "subagent:log-analyzer"  (taskId, goal, tokens=Σ, success)
   │     ├─ ITERATION #1
   │     │  ├─ LLM ...
   │     │  └─ TOOL Grep ...              (invokerType=SUBAGENT)
   │     └─ ITERATION #2 └─ LLM ...
   └─ TOOL Task  (run_in_background)       ← 즉시 close
      └─ SUBAGENT "subagent:indexer"  background=true, queuedMs   ← 부모 close 뒤 시작·종료, parentSpanId 는 유지
```

압축은 그것이 막는 iteration 의 **앞 형제**다 — 게이트가 ITERATION span 을 열기 전에 돌기 때문이다. 요약 LLM 호출은
그 아래에 붙고, 블로킹 한계의 두 번 요약 패스는 COMPACTION 하나에 LLM 자식 둘이다:

```
TURN ─┬ COMPACTION "compaction:auto"  (iteration=3, invokerType=MAIN_AGENT)
      │  └─ LLM  (feature=compaction)
      └ ITERATION #3 ─ LLM, TOOL …
SUBAGENT ─┬ COMPACTION "compaction:auto"  (iteration=2, invokerType=SUBAGENT, executionId)
          │  └─ LLM  (feature=compaction)
          └ ITERATION #2 …
COMMAND "command:/compact" ─ COMPACTION "compaction:manual" ─ LLM  (component=compact-command)
```

도구 호출을 거치지 않는 두 모양 — 슬래시 명령 턴과 예약 루틴 실행:

```
TURN "turn:ops-bot"
└─ COMMAND "command:/triage"           (command=triage, argsChars)
   └─ SUBAGENT "subagent:triage" → ITERATION → {LLM, TOOL}

ROUTINE "routine:<taskId>"             [sessionId=routine:<taskId>]
├─ TOOL Bash  (stepIndex=0, attempt=1)  OK
├─ TOOL Task  (stepIndex=1, attempt=1)  ERROR (timed out)
└─ TOOL Task  (stepIndex=1, attempt=2)  OK
   └─ SUBAGENT "subagent:reporter" → ITERATION → {LLM, TOOL}
```

인라인 스킬의 슬래시 명령은 COMMAND 아래에서 스킬 루프가 돈다(§5 "슬래시 스킬 루프"). 스킬의 `ExecuteCode` 가 낸 중첩
호출은 그 `ExecuteCode` TOOL span 아래에 붙는다:

```
TURN "turn:ops-bot"
└─ COMMAND "command:/review"             (command=review)
   ├─ ITERATION "iteration#0"            (invokerType=MAIN_AGENT, skill=review)
   │  ├─ LLM ...
   │  ├─ TOOL Read         (tool.path=direct, skill=review)
   │  └─ TOOL ExecuteCode  (tool.path=direct, skill=review, ptc.language=...)
   │     └─ TOOL Grep      (tool.path=code)
   └─ ITERATION "iteration#1" └─ LLM ...
```

**중첩 배선** — `ExecutionScope.activeSpan`(volatile)을 통해 LLM 은 `invokeGatewayOnce` 에서,
TOOL 은 `executeToolUses` 의 per-iteration `ToolContext` 재구성으로 iteration 아래에 매달린다.
Span 시작은 `tracing.Spans.startChildSafely` 로 감싸 fail-safe 를 유지한다(열린 span 의 기록이 어디까지 헬퍼를
지나는지는 §4.5). 서브에이전트 쪽은 §4.3 의 R1 ~ R3 이다. 백그라운드 서브에이전트의 SUBAGENT span 은 worker 에서
열리므로 시작 시각에 큐 대기 시간을 포함하지 않고, 그 대기는 `queuedMs` 속성(pool 에 넘긴 순간 → worker 시작)으로
남는다. 부모(TOOL · ITERATION · TURN)가 이미 닫힌 뒤 시작할 수 있다 — 부모-자식은 id 로만 이어진다. pool 이 거부한
백그라운드 작업도 `rejected=true` 인 ERROR SUBAGENT span 을 남긴다. 포크의 `ExecutionId` 는 `executionId` 속성이다(ReAct
경로만 — 코드 behavior 와 실행 전 실패에는 없다). 그 완료 알림이 턴 도중에 drain 되면 알림을 처음 읽는 ITERATION 이
`subagent.received.taskIds` 에 task id 를 남겨 SUBAGENT span 의 `taskId` 와 이어진다. 턴이 그 drain 직후 멈추면 TURN 이
`subagent.received.unreadTaskIds` 에, 부모가 쉬는 동안 도착해 호출자의 턴 사이 drain 이 새 턴으로 전달한 알림은 그 TURN
이 `subagent.received.taskIds` 에 남긴다(호출자가 execution attribute `aimon.subagent.received_task_id` 를 실을 때 — CLI
는 싣는다. 백로그 ST-12).

SUBAGENT span 의 상태는 TURN 과 같은 규칙이다 — 취소는 `INTERRUPTED`, 예산 · iteration 상한 · 쿼터로 멈춘 실행은
`OK`(이유는 outputs 의 `completionReason`), 그 밖의 실패만 `ERROR`. `tokenUsage` 는 포크 루프가 이미 누적한 합계다.

### 5.2 상관키 규약

모든 Span 은 `attributes` 에 `agentRuntimeId`, `iteration`, `invokerType`(MAIN_AGENT/SUBAGENT),
`principal` 을 태깅한다. 슬래시 스킬 루프의 span 은 `invokerType=MAIN_AGENT` 에 `skill` 을 더한다(D15).
**`sessionId` 는 `LlmCallMetadata.traceId` 에서 오고**, **`traceId` 는 턴
시작 시 root span id 로 발급**되어 예약 태그 `aimon.trace_id` 로 하위 호출에 전파된다. 한 세션의 N개
턴은 같은 `sessionId` 아래 N개 trace 로 묶인다.

예약 루틴은 세션이 없다. 그 trace 의 그룹 키는 `routine:<ScheduledTaskId>` 이고 — 문자열 그룹 키일 뿐 `SessionId` 가
아니다 — 루틴 root 가 그 값을 `traceId` 로 실은 metadata 를 회전해 단계에 넘기므로 하위 span 전부가 같은 키에 묶인다. 한
작업의 N번 발화는 같은 키 아래 N개 trace 이고, 발화마다 새로 발급되는 `ExecutionId` 는 root 의 `executionId` 속성이다.

---

## 6. Payload 캡처와 레닥션

초기 구현에서 span 의 입출력 캡처는 **비대칭**이었다.

| Span | 입력 | 출력 |
|---|---|---|
| `TOOL` | **원문 전체** (`toolUse.getInput()`) | `{isError, contentChars}` — 길이·에러 플래그만 |
| `LLM` | `{messages, tools, model}` 카운트 | `{textChars, toolUses, totalTokens}` 카운트 |

즉 **도구가 무엇을 돌려줬는지**(파일 내용, 명령 출력, 검색 결과)가 길이로만 남아 "에이전트가 왜 이
판단을 했는가" 를 재구성할 수 없었다. 디버깅·리플레이·평가 모두에서 결과 본문이 핵심 신호다.

### 6.1 캡처 정책은 값 객체 — `TracePayloadPolicy`

```java
public final class TracePayloadPolicy {
    public enum Mode { SUMMARY, FULL }          // 기본 SUMMARY
    public static final int DEFAULT_MAX_CHARS = 8192;

    public static TracePayloadPolicy summaryOnly();
    public static TracePayloadPolicy full();
    public static TracePayloadPolicy full(int maxChars);

    public boolean capturesContent();           // Mode.FULL?
    public int getMaxChars();
    public String truncate(String text);        // 초과 시 절단 마커 부착, null-safe
}
```

캡처 여부와 상한은 **캡처 지점**(요약을 만드는 곳)의 관심사다. 본문에 접근하는 곳은
`TracingLlmClient.outputsSummary`(LLM 응답), `ToolSpans.recordOutcome`(TOOL 결과 — 루프는 `ToolCallTracing` 을 거쳐,
중첩 호출은 브리지가 부른다), `OrcaAgentExecutor` 의 TURN 입출력(시스템 프롬프트 · 최종 답변),
`DefaultSubagentExecutionManager` 의 SUBAGENT 입출력(goal · 최종 답변), 그리고 COMMAND · ROUTINE 단계 입력이며, 정책은
`TracingLlmClient` 와 실행기 · 매니저 · 루틴 실행기에 주입한다. `ToolConcurrencyConfig` 처럼 작은 불변 값 객체로 옵션을
표현하는 기존 패턴과 동형이며, enum 한 단계 + 상한이라 향후 확장(예: `INPUTS_ALSO`)도 열려 있다.

**요약은 유지한다** — FULL 에서도 `contentChars`/`textChars`/`finalAnswerChars` 같은 요약 필드는 남긴다(절단
**전** 원본 길이를 알 수 있어 디버깅에 유용). FULL 은 거기에 `content`/`text`/`finalAnswer` 같은 절단본을 **추가**한다.

**도구가 여는 span 의 정책 — `TRACE_PAYLOAD_POLICY`.** 루프가 아니라 도구가 여는 span(`ExecuteCode` 의 중첩 호출)과 호출자의
문맥을 받아 도는 슬래시 스킬 루프는 실행기의 정책 필드에 닿지 않는다. 그래서 `TRACER` 를 묶는 모든 자리(메인 루프 ·
슬래시 명령 · 포크 · 루틴)가 그 실행기의 정책을 write-once 키 `TRACE_PAYLOAD_POLICY` 로 함께 묶고(§4.3), 그런 span 을
기록하는 쪽이 그것을 읽는다. 키가 없으면 요약만이다 — `TRACER` 만 묶는 임베더에게는 아무것도 바뀌지 않는다. 중첩 호출
전용 정책은 두지 않는다(D16).

### 6.2 마스킹은 close() 직전 SPI — `SpanRedactor`

```java
public interface SpanRedactor {
    Object redact(Object payload);            // inputs/outputs 를 받아 마스킹된 사본 반환, 비파괴
    static SpanRedactor noop();               // 기본값
    static SpanRedactor defaultRedactor();    // KeyPatternSpanRedactor
}
```

`DefaultTracer.close()` 직전에 `inputs`/`outputs` **양쪽**에 적용한다. `KeyPatternSpanRedactor` 는 Map 을
**재귀 순회**하며 키가 민감 패턴(`*token*`, `*secret*`, `*password*`, `*credential*`,
`*apikey*`/`*api_key*`, `*authorization*`)에 매칭되면 값을 `"***REDACTED***"` 로 치환한다. 중첩
Map/List 도 처리한다.

도구 입력은 처음부터 **원문**이 들어가므로(`Bash(token=...)` 등) 캡처 모드와 무관하게 마스킹이
필요하다. 그래서 캡처 정책이 아니라 tracer 파이프라인에 두고, 한 곳(close)에서 일괄 적용해 모든 span
타입을 균일하게 보호한다.

**의도적 한계** — 키 기반이므로 자유 텍스트 본문(예: 파일 내용에 박힌 비밀번호)은 잡지 못한다. SPI 라
구현체 교체만으로 강화할 수 있다.

### 6.3 책임 분리

```
캡처 (무엇을 담을지)   →  TracePayloadPolicy  →  TracingLlmClient / OrcaAgentExecutor
마스킹 (무엇을 가릴지) →  SpanRedactor        →  DefaultTracer.close()
```

두 관심사를 분리해 **캡처를 끈 채 마스킹만 켤 수 있고**(원문 도구 입력 보호) 그 반대도 가능하다.

---

## 7. 설계 결정

| # | 결정 | 근거 / 기각 대안 |
|---|---|---|
| D1 | **명시적 SpanContext 전파** (`LlmCallMetadata` 태그) | ThreadLocal 부모 스택은 `ParallelToolDispatcher` 워커와 async sink 에서 부모가 오염된다. OpenTelemetry `Context`(Scope)는 동일 thread-local 문제 + 무거운 의존성을 코어에 끌어들이므로 기각 — OTel 은 반출 단계에서만 쓴다 |
| D2 | LLM Span 은 **`LlmClient` 데코레이터**로 캡처 | Hook·Interceptor 어느 것도 LLM 호출을 가로채지 못한다. 데코레이터는 ReAct 루프를 한 줄도 건드리지 않고 프롬프트·응답·토큰·모델·지연을 통째로 캡처한다 |
| D3 | `component` 의미를 **오버로드하지 않는다** — span id 는 예약 태그로 분리 | `component` 는 `"orca-agent"`·서브에이전트 이름 같은 **저카디널리티** 분류값으로 토큰 집계에 쓰인다. 고유 spanId 를 넣으면 집계가 깨지고, 같은 컴포넌트의 두 invocation 도 구분되지 않는다 |
| D4 | metadata enrich 를 **첫 단계에 포함** ("완전 비침투" 폐기) | enrich 없이는 데코레이터가 아는 게 sessionId 뿐이라 **어느 턴·어느 iteration 의 호출인지 알 수 없다** → iteration Span 과 LLM Span 을 timestamp 로 추측 매칭해야 하는 취약한 구조가 된다. enrich 는 기존 `effectiveMetadata` 빌드 지점에 태그 2개를 얹는 한 줄 수준 변경이다 |
| D5 | 트레이싱 실패는 **실행에 영향 없음** | 도구 `never throw`·Hook 격리와 동일한 프레임워크 철학. 관찰성이 가용성을 위협해서는 안 된다 |
| D6 | **자체 뷰어를 만들지 않는다** — OTel 호환 + 외부 반출 | 성숙한 LLM 트레이싱 UI 를 무료로 활용하고 코어를 경량으로 유지한다. 자체 웹 뷰어는 UI 유지보수 비용 대비 본질 가치가 낮아 기각. in-memory store 는 CLI 디버깅 보조로만 |
| D7 | Trace 입도 = **세션(session) + 턴(trace) 2층** | LangSmith thread/session 매핑과 일치하고, 턴별 독립 트리이면서 세션 전체 조회도 가능하며, 기존 `traceId` 의미가 무변경이다. `trace = 세션`(턴이 형제 root)은 단일 root 가 없어 턴 경계가 흐려지고, `traceId` 를 턴별로 재정의하는 것은 기존 사용량 집계를 회귀시켜 둘 다 기각 |
| D8 | 캡처(`TracePayloadPolicy`)와 마스킹(`SpanRedactor`)을 **분리** | 캡처는 요약을 만드는 두 지점의 관심사이고 마스킹은 모든 span 에 균일해야 한다. 분리하면 캡처를 끈 채 마스킹만 켤 수 있다 |
| D9 | `startRoot` / `startChild` **분리** (nullable parent 금지) | nullable 하나로 겸하면 "root 의도" 와 "부모 유실" 을 호출부에서 구분할 수 없다 |
| D10 | 패키지는 **top-level `at.aimon.core.tracing`** | 트레이싱은 `agent` 뿐 아니라 `llm`(데코레이터)·`subagent`·`knowledge`(retriever)를 가로지른다. `agent.tracing` 하위로 넣으면 의존 방향이 뒤틀린다. `observability` umbrella 는 메트릭 체계가 없는 현재로선 `tracing` 이 더 정확하며, 메트릭이 생기면 `observability.tracing` 승격은 순수 이동 리팩터로 가능하다 |
| D11 | 서브에이전트 회전은 **세 경계**(도구 컨텍스트 · 매니저 · 포크 iteration)에서만, SUBAGENT span 은 **매니저**에 | 매니저의 `runResolvedSubagent` 는 모든 서브에이전트 실행(포그라운드/백그라운드, ReAct/code behavior, Task/Workflow/포크 스킬)이 지나는 유일한 지점이다. `SubagentStart`/`SubagentStop` Hook 은 metadata 를 받지 못해 부모를 모르고, 회전된 metadata 를 실행에 되돌려줄 수 없으며, start/stop 을 짝짓는 `taskId → Span` 상태가 필요해 기각. 실행기에 SUBAGENT span 을 두면 code behavior 경로와 해석 실패가 빠져 기각. 새 `ToolContextKey` 는 네 sub-execution 진입점을 모두 고쳐야 해 기각 — 기존 키의 값만 TOOL span 으로 바꾼다 |
| D12 | COMPACTION span 은 **요청에 실린 관찰자**(`CompactionObserver`)가 엔진·가드 **안에서** 연다 | 시작 시각 인자가 없는 `startChild` 로 요약 LLM span 을 그 아래 두려면 span 이 요약 호출 **전**에 열려 있어야 하고, 압축을 시도할지는 엔진 안에서만 정해지며, `postTokens` 는 요약이 설치된 뒤에야 있다 — 셋을 다 만족하는 곳은 엔진 안의 시도 지점뿐이다. 실행기는 `ContextRequest`/`CompactionGuardRequest` 에 관찰자를 싣고, 엔진은 호출자 metadata 를 받아 예약 태그만 회전해 요약 호출에 넘긴다(`DefaultCompactionEngine` 무변경). 실행기가 싣는 호출자 metadata 는 호출 지점(`component`·`parentComponent`·`feature`)을 뺀 나머지 전부다(`LlmCallMetadata.withoutCallSite()`). 기각: ① 게이트 전에 열고 아무 일 없으면 `Span.discard()` — `Tracer` SPI 를 바꾸고 "연 span 은 기록된다" 를 깨며, BLOCK 이 "요약 실패" 인지 "시도 안 함" 인지 모호하고, LLM 을 부르고 WARN 을 답하는 커스텀 엔진은 고아 자식을 남긴다. ② PreCompact/PostCompact 에 `TracingHookAdapter` — `PreCompactContext` 에 span 위치가 없고 Hook 이 회전한 metadata 를 요약 호출에 돌려줄 길이 없으며, AUTO Hook 차단 · 요약 실패에는 PostCompact 가 오지 않아 span 이 닫히지 않고, 두 번 요약 패스는 두 번 오며, 롤링 PRUNE 은 둘 다 오지 않는다. ③ 엔진에 `Tracer` 주입 — 엔진은 agent-scoped 이고 tracer 가 없는 `OrcaAgentRuntimeFactory` 가 만들며, 임베더 엔진은 조용히 빠지고, 실행기의 tracer 는 volatile 이다. ④ `TracingCompactionEngine` 데코레이터 — 설치 전에 닫혀 뷰·롤링의 `postTokens` 가 없고, 두 번 요약은 span 둘, PRUNE 은 0, `getCompactionEngine()` 정체성이 바뀐다. ⑤ 명령 이름이 `compact` 일 때 실행기가 연다 — 이름에 기대고, "압축할 것 없음" 조기 반환에 빈 span 이 남는다 |
| D13 | 이미 열린 span 의 기록은 **`Spans` 의 정적 헬퍼**로 감싼다 — `RuntimeException` 만 잡고, 연산마다 첫 실패만 WARN | `Tracer.Span` 은 SPI 라 구현이 던질 수 있고, 던지면 기록하던 작업이 실패하거나 `finally` 가 진짜 예외를 가린다. 기각: ① `startChildSafely` 가 fail-safe 데코레이터 span 을 돌려준다 — 모든 지점을 한 번에 덮지만 트레이서가 내주는 span 의 정체성이 바뀌고, `enrich` 는 span 자신의 문맥에 기댄다. ② `Throwable` 을 잡는다 — `Spans` 는 `Error` 를 통과시킨다는 규칙 하나를 지킨다. 지금 적용 범위는 §4.5 |
| D14 | 도구에게 트레이서는 **도구 문맥 키**(`TRACER`)로, 자기 span 은 **속성만 다는 핸들**(`TOOL_SPAN`, `SpanAttributes`)로 준다 | 기각: 도구 생성 시 트레이서 주입 — 실행기의 트레이서는 조립 뒤에 설정되는 필드이고 도구 제공자는 스택이 그보다 먼저 만든다. 트레이서의 두 번째 진실 원천이 된다. 도구에 `Tracer.Span` 을 그대로 주지 않는 것은 span 을 닫고 끝내는 책임이 연 루프에 있기 때문이다. 부모 전파에는 여전히 새 키를 두지 않는다(§4.3, D11) |
| D15 | 슬래시 스킬 루프의 span 은 **새 `InvokerType` 없이** `invokerType=MAIN_AGENT` + `skill` 속성으로 구분하고, 그 LLM 호출에는 **span 위치만** 싣는다 | 기각: ① `InvokerType.SKILL` — 사용량 · 트레이스 소비자가 읽는 귀속 enum 이라 모든 분기와 저장된 귀속에 번지는데, 슬래시 스킬은 실제로 메인 턴 안에서 돈다. 구분은 `skill` 속성으로 충분하다. ② LLM 호출에 턴 메타데이터 전체를 넘긴다 — 귀속 필드 없이 나가던 호출의 비용 귀속이 조용히 바뀐다 |
| D16 | 중첩 호출 span 의 내용 기록은 **실행기 정책 하나**(`TRACE_PAYLOAD_POLICY`)를 따른다 | 내용 기록을 켠 운영자는 같은 도구의 결과를 직접 경로에서 이미 받고, 분량은 같은 `truncate` 로 묶인다. 기각: ① 중첩 호출은 언제나 요약만 — 내용 기록을 켠 배포에서 코드 경로의 호출만 내용이 비어 같은 디버깅이 경로에 따라 끊긴다. ② 중첩 전용 정책 — 요청자 없는 두 번째 설정이다 |

`TracingLlmClient` 를 `tracing.impl` 에 두는 것도 D10 의 따름정리다 — `LlmClient`(llm 도메인 인터페이스)를
구현하지만 본질이 트레이싱 데코레이터이고 `tracing` SPI 에 의존한다. `OpenAiLlmClient` 가 별도 모듈에
사는 것과 같은 논리(인터페이스는 `llm`, 구현은 구현자 네임스페이스)다.

D12 의 두 조각이 사는 곳도 같은 논리다. 관찰자 SPI(`CompactionObserver` · `CompactionStart`)는 압축 도메인인
`agent.compact` 에 두고 트레이싱에 의존하지 않는다. 트레이싱 구현 `TracingCompactionObserver` 는 `ToolCallTracing` 옆
`toolinvocation` 에 둔다 — `agent..` 아래 어느 패키지도 `tracing` 에 의존할 수 없고(ArchUnit
`PackageDependencyArchitectureTest`), `agent.impl.orca` 와 `subagent.execution` 양쪽에서 닿아야 하기 때문이다. 그래서
`tracing` 은 여전히 `llm` 에만 의존한다.

---

## 8. 패키지 구조

```
at.aimon.core.tracing/
├── TraceSpan.java            # 불변 Span 값 객체 (빌더)
├── SpanType.java             # TURN, ITERATION, LLM, TOOL, SUBAGENT, COMPACTION, RETRIEVER, COMMAND, ROUTINE
├── SpanStatus.java           # OK, ERROR, INTERRUPTED
├── SpanContext.java          # (sessionId, traceId, spanId, parentSpanId) 전파 토큰 + 예약 태그 상수
├── Tracer.java               # startRoot/startChild SPI (+ Tracer.Span)
├── TraceSpanStore.java       # 저장/조회 SPI
├── SpanExporter.java         # 외부 반출 SPI
├── SpanRedactor.java         # 민감정보 마스킹 SPI
├── TracePayloadPolicy.java   # 본문 캡처 정책 값 객체
├── SpanAttributes.java       # setAttribute 하나뿐인 span 뷰 — Tracer.Span 이 확장, 도구에 주는 TOOL_SPAN 의 타입
├── Spans.java                # fail-safe 시작 · metadata 회전 · 열린 span 기록(*Safely, setAttributeQuietly) 정적 헬퍼
└── impl/
    ├── NoopTracer.java             # 기본값 (제로 오버헤드)
    ├── DefaultTracer.java          # Clock·idGen·redactor 주입, fail-safe close
    ├── InMemoryTraceSpanStore.java # bounded, traceId/sessionId 인덱스
    ├── KeyPatternSpanRedactor.java
    └── TracingLlmClient.java       # LlmClient 데코레이터 → LLM Span

at.aimon.core.tools/
└── ToolSpans.java                  # TOOL span 의 일반 절반 — tracerOf · currentSpan · openTool · contextUnder · recordOutcome ·
                                    #   recordFailure, tool.path 상수. ToolContextKeys(TRACER · TOOL_SPAN · TRACE_PAYLOAD_POLICY) 옆

at.aimon.core.toolinvocation/
├── ToolCallTracing.java            # 세 루프 공용 TOOL span — open(tool.path=direct) · contextUnder(R1) · recordOutcome, ToolSpans 에 위임
└── TracingCompactionObserver.java  # 두 executor · /compact 공용 COMPACTION span (D12)

at.aimon.core.agent.compact/        # 트레이싱 의존 없음
├── CompactionObserver.java         # 압축 시도 관찰 SPI — begin · Attempt.enrich/record/close, none() · failSafe()
└── CompactionStart.java            # 시도 시작 값 객체 (trigger · strategy · blockingForced · messagesBefore)

(외부 모듈, 미구현)
aimon-tracing-otlp/      # SpanExporter → OpenTelemetry OTLP
aimon-tracing-postgres/  # TraceSpanStore → PostgreSQL
```

도구 span 헬퍼 `ToolSpans` 는 `at.aimon.core.tools` 에 둔다. `ToolContextKeys` 가 `Tracer` · `SpanAttributes` 를 이름으로
갖기 때문에 `tracing` 에 두면 `tools ↔ tracing` 순환이 생기고, `agent.tool` 에 두면 `agent → tools` 의존이 필요하다.
`ToolCallTracing` 에 남기지 못하는 것은 `ExecuteCode` 의 패키지(`tools.code`)가 `toolinvocation` 에 의존할 수 없어서다.
`tools` 는 브리지(`tools.code`)와 루프 쪽 `ToolCallTracing`(`toolinvocation`)이 모두 의존할 수 있는 자리다. 중첩 호출에
고유한 반쪽(중첩 span 열기, 거절 span, `ptc.*` 속성)은 `tools.code.CodeSpanAttributes` 의 패키지 전용 객체에 둔다 — PTC 의
몫이다.

### 8.1 배선

```java
OrcaAgentExecutor executor = new OrcaAgentExecutorFactory()
        .withTracer(new DefaultTracer(store, SpanExporter.noop(), SpanRedactor.defaultRedactor()))
        .withTracePayloadPolicy(TracePayloadPolicy.full(4096))
        .create(new TracingLlmClient(llmClient, tracer), transcriptManager);
```

CLI 는 `cli.tracing: true` 일 때 store + tracer + `TracingLlmClient` 를 배선하고 `/trace` 명령으로 최근
턴의 span 트리를 렌더한다. 본문 캡처는 `tracingCaptureContent`(기본 false) /
`tracingMaxPayloadChars`(기본 8192)로 제어한다.

### 8.2 하위 호환성

- 모든 신규 옵션의 기본값이 **현재 동작**이다: `Tracer.noop()` + `TracePayloadPolicy.summaryOnly()` +
  `SpanRedactor.noop()` + `SpanExporter.noop()`. 아무것도 주입하지 않으면 실행은 무회귀다.
- 이벤트 리스너 미등록 시 `EventEmitter.isEmpty()` 가드로 발행 비용이 0 이다.
- `LlmCallMetadata` / `ToolContextKeys` **시그니처 무변경** — 예약 태그·`traceId`·`withDefaults` 를
  있는 그대로 활용하므로 기존 호출부와 서브에이전트 전파에 영향이 없다. `ToolContextKeys` 에 더한 트레이싱 키 셋(§4.3)은
  없으면 "트레이싱 없음" · "요약만" 이라, 묶지 않는 임베더에게는 아무것도 바뀌지 않는다.
- `DefaultTracer` / `TracingLlmClient` 는 기존 생성자를 보존하고 오버로드를 추가했다.

---

## 9. 남은 작업

| 항목 | 상태 | 비고 |
|---|---|---|
| 서브에이전트 span "회전" | **구현** (2026-10-17) | §4.3 R1 ~ R3, D11. 그 뒤 백로그 처리(2026-10-17)로 슬래시 명령(`COMMAND`) · 예약 루틴(`ROUTINE`) · 공장 밖 매니저 · 큐 대기와 거부 · 포크 `ExecutionId` 가 닫혔다. 남은 갈래(직접 호출 `WorkflowRunner`, 외부 뷰어 렌더링 …)는 백로그 [`subagent-tracing-open-items.md`](../../backlog/subagent-tracing-open-items.md) |
| COMPACTION span | **구현** (2026-10-20) | Hook 어댑터가 아니라 요청에 실린 `CompactionObserver` 로(D12). 요약 LLM span 은 COMPACTION 아래로 옮겨졌고, 포크의 압축 게이트는 ITERATION span 앞으로 옮겨졌다(백로그 ST-5). tool span 은 일찍이 executor 직접 계측으로 대체되어 `TracingHookAdapter` 는 만들 이유가 남지 않았다 |
| `TraceSampler` (트레이스 단위 샘플링) | 미구현 | 운영에서 100% 저장은 비현실적 — head 샘플링 vs tail 중 **에러 trace 100% 보존**을 권장 |
| 비차단 워커 (bounded queue + 손실 카운터) | 미구현 | `record()`/`export()` 를 fire-and-forget 으로. 큐 포화 시 가장 오래된 것을 drop 하고 카운터 증가(관측 가능한 손실). 직렬화·레닥션도 워커 스레드로 옮겨 호출 경로를 막지 않게 한다 |
| `aimon-tracing-otlp` / `aimon-tracing-postgres` | 미구현 | 외부 모듈. 보존 정책(`deleteOlderThan`) 스케줄링 포함 |

### 9.1 미해결 질문

- ~~**스케줄 재발화의 세션 입도**~~ — **해소** (2026-10-17): 루틴 trace 의 그룹 키는 발화마다 바뀌지 않는
  `routine:<ScheduledTaskId>` 다(§5.2). 발화별 `ExecutionId` 를 키로 삼는 대안은
  [`subagent-tracing-backlog.md`](subagent-tracing-backlog.md) OQ-1.
- ~~**스트리밍 LLM Span**~~ — **해소** (2026-10-20): span 은 완료 응답 기준 1개이고, 스트리밍 호출은
  `streaming=true` 와 `ttftMs`(호출 시작 → 이 클라이언트가 받은 sink 에 건넨 첫 내용 chunk — text · reasoning · 준비된 tool_use,
  끝 표시는 세지 않는다) 속성을 갖는다. 한 호출 안에서 delegate 가 재시도해 스트림을 다시 시작해도
  첫 chunk 는 처음 한 번만 잰다(그 위의 재시도는 호출이 따로라 span 도 따로다).
  `LlmCallGateway` 아래에서 그 sink 는 gateway 의 시도별 sink 이므로, 값은 그 시도의 provider 지연이지 버퍼링 뒤의
  최종 사용자가 본 지연이 아니다.
- **토큰 합산** — turn Span 의 `tokenUsage` 는 자식 LLM Span 의 합이다. close 시점 집계 책임의
  위치를 정해야 한다. (SUBAGENT 는 해소 — 포크 루프가 누적한 결과의 합계를 매니저가 싣는다. 자식 LLM span 을
  다시 더하지 않는다.)
- **MCP 도구 호출** — 원격 MCP 도구도 tool Span 으로 자연히 잡히나, 원격 측 트레이스와의 연결
  (W3C `traceparent`)은 범위 밖이다 (§1.4).

---

## 관련 문서

- [`../../features/observability/execution-tracing-guide.md`](../../features/observability/execution-tracing-guide.md) — 사용·배선·범위
- [`subagent-trace-nesting.md`](subagent-trace-nesting.md) — 서브에이전트 중첩(R1 ~ R3)의 승인 설계와 구현 차이
- [`subagent-tracing-backlog.md`](subagent-tracing-backlog.md) — 그 백로그(ST-1 ~ ST-6) 처리의 승인 설계와 구현 차이
- [`../agent-execution/interceptor.md`](../agent-execution/interceptor.md) — 4계층 관계 (§3.1)
- [`../tool/parallel-execution.md`](../tool/parallel-execution.md) — SpanContext 명시 전파의 근거
- [`../../overview/glossary.md`](../../overview/glossary.md) — 턴·iteration·실행 어휘
- [`../../project/solid-principles.md`](../../project/solid-principles.md)
