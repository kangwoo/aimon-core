# 도구 호출의 단일 입구와 천장 — `ToolCallDispatcher`

> **Status**: IMPLEMENTED — `aimon-core` (`at.aimon.core.agent.tool`, `at.aimon.core.toolinvocation`, `at.aimon.core.skill.execution`,
> `at.aimon.core.tools.skill`, `at.aimon.core.workflow`, `at.aimon.core.hook.event`, `at.aimon.core.skill.hook.declarative`),
> `aimon-graaljs` (`WorkflowJs` 의 백그라운드 제출). 열린 항목은 없다. 받아들인 한계는 §5.6, 의도적으로 제외한 것은 §7 이다.

## 1. 목적과 범위

모델이 고른 도구 호출은 관문을 지나야 한다. 관문 앞에 서는 루프는 셋이다 — 메인 루프, 포크 루프, 사용자가 친 슬래시 명령의
스킬 루프. 모델이 쓴 코드(`ExecuteCode`)가 부르는 도구도 같은 관문을 지난다. 이 문서는 두 가지의 정본이다.

- **단일 입구.** 세 루프와 코드 경로가 관문에 닿는 입구를 `ToolCallDispatcher` 하나로 둔다. 입구가 없을 때 관문 없이 실행하는 길은
  두지 않는다. 호출이 어떤 경로로 왔는지(`ToolCallOrigin`)는 훅이 볼 수 있다.
- **천장.** 한 실행이 쓸 수 있는 도구의 상한, 곧 허용 목록과 programmatic 설정이 포크 · 슬래시 스킬 · 모델이 부른 인라인 스킬 ·
  백그라운드 `Workflow` 로 어떻게 물려지고 좁혀지는가. 천장은 디스패처의 API 인 `narrow` 가 나르고, PTC 없이 허용 목록만으로도
  성립한다.

디스패처를 지난 호출은 관문 전체를 지난다. 관문의 순서와 그 이유는 [도구 계약](tool-contract.md#2-호출-경로와-관문-순서) 이 정한다.

**천장**은 허용 목록과 programmatic 설정이 함께 이루는 상한이다. 부작용 등급의 상한인 **실링**([부작용 축](side-effect-axes.md))과는
다른 것이다.

| 주제 | 정본 |
|---|---|
| 관문의 순서, 코드 전용 도구의 직접 호출 거절, 스키마 검증, 관문 밖 호출 지점 | [도구 계약](tool-contract.md) |
| 부작용 축, 실링, 승인 관문 | [부작용 축](side-effect-axes.md) |
| 병렬 실행 게이트 | [병렬 실행](parallel-execution.md) |
| 훅 이벤트와 컨텍스트. 단 훅 컨텍스트의 호출 경로 필드와 셸 훅 변수는 이 문서 §4.4 | [훅 시스템](../hook/hook-system.md) |
| programmatic 설정의 교집합(`narrowedBy`), 코드가 부른 도구의 정체성·규칙·쿼터, `ptc.unavailable_reason` | [PTC](programmatic-tool-calling.md) 의 "호출 가능 집합" · "코드가 부른 도구의 경로" · "결과와 관측" 절 |
| 환경 알림의 드레인과 렌더링 | [실행 환경](execution-environment.md) §10 |
| 슬래시 스킬 루프의 span | [트레이싱](../observability/tracing.md) |
| 백그라운드 실행의 쿼터 가드 | [사용량 쿼터](../agent-execution/usage-quota.md) |
| 워크플로 실행기, run 제어 평면, 멱등 재제출 | [워크플로](../workflow/workflow.md) |

---

## 2. 입구가 하나인 이유

세 루프가 저마다 `ToolInvocationSpec` 을 조립하면 관문의 뜻이 루프마다 갈라진다. 조립은 디스패처 구현 하나에 모인다(결정 1).
같은 이유로 천장을 나르는 값도 디스패처에 있다 — 스펙을 짓는 곳이 `DefaultToolCallDispatcher.dispatch` 하나뿐이므로, 디스패처에
없는 값은 어느 호출에도 실리지 않는다(결정 5a).

**묶이지 않았으면 거절한다.** 디스패처가 없는 문맥에서 소비자는 관문 없는 실행으로 내려가지 않는다. 관문 없는 실행이 필요한
테스트와 임베더는 이름에 그 사실이 드러나는 `ToolCallDispatchers.ungated` 를 고른다. `ungated` 는 허용 목록 · 실행 관리자의 실링 ·
스키마 검증을 거치고 환경 알림을 비운다. 훅은 하나도 발화하지 않고, 승인을 묻지 않으며, 코드 전용 도구의 직접 호출 거절도 하지
않는다. 그 거절은 "제안에서 뺀 도구를 모델이 직접 부르는 것" 을 막는 장치라 iteration 의 제안 문맥이 있는 루프에서만 뜻이 있는데,
`ungated` 는 제안 문맥이 없는 자리에서 "관문 없음" 을 이름으로 고르는 길이기 때문이다(결정 2).

**빌드가 강제한다.** 관문을 지키는 ArchUnit 규칙은 둘이다. 스키마 관문 규칙(`Tool#execute` 는 `DefaultToolExecutor` 와 기록된 예외만
부른다)은 `ToolExecutionManager` 를 직접 부르는 호출자를 보지 못한다. 그 호출자는 스키마 검증은 지나지만 훅과 승인을 모두 건너뛴다.
그래서 입구 규칙이 그 아래를 막는다 — `ToolExecutionManager.execute` · `executeAll` 은 `at.aimon.core.toolinvocation..` 에서만
부른다(결정 8).

---

## 3. 세 루프와 코드 경로

### 3.1 경로

| 경로 | 입구 | 호출 경로 |
|---|---|---|
| 메인 루프 (`OrcaAgentExecutor`) | `ParallelToolDispatcher` 가 배치를 나눈 뒤 호출마다 iteration 문맥의 디스패처 | `DIRECT` |
| 포크 루프 (`DefaultSubagentExecutor`) | 포크 자신의 문맥에 묶은 디스패처 | `DIRECT` |
| 슬래시 명령의 스킬 루프 (`LlmSkillExecutor`) | 커맨드 문맥의 디스패처를 스킬로 `narrow` 한 것 | `SKILL(스킬 이름)` |
| 코드 경로 (`ExecuteCode` → `DefaultToolCallBridge`) | `ExecuteCode` 호출의 문맥에 묶인 디스패처, 곧 그 호출을 돌린 루프의 것 | `CODE(부모 tool use id, 언어)` |
| rewake 리플레이 (`DefaultRewakeFireListener`) | 디스패처를 부르지 않는다. 기록된 호출의 PreTool 훅만 다시 발화한다 | `REPLAY` |

`Tool#execute` 를 직접 부르는 기록된 예외(관문 밖 호출 지점)는 디스패처를 묶지 않는다. 목록과 근거는
[도구 계약](tool-contract.md#5-관문-밖-호출-지점) 이 정한다.

모델이 부르는 `Skill` 도구는 `LlmSkillExecutor` 를 쓰지 않는다. 인라인은 지시문 주입이고 포크는 서브에이전트다. 스킬 루프는
사용자가 친 `/my-skill` 에서만 돈다. 그래서 스킬 루프 위에는 그것을 감싸는 도구 호출도, ReAct 루프가 묶은 디스패처도 없다.
에이전트 실행기가 커맨드 문맥을 손으로 지으면서 디스패처를 넣는다.

코드 경로는 바인딩을 따로 만들지 않는다. `ExecuteCode` 가 자기 문맥의 디스패처를 브리지에 넘기고, 브리지가 중첩 호출마다 `CODE` 로
부른다. 그래서 코드가 부른 도구는 `ExecuteCode` 를 부른 루프의 천장 아래에서 돈다 — 인라인 스킬이 좁힌 iteration 이면 좁힌
디스패처다(§5.3). 묶인 디스패처가 없으면 `ExecuteCode` 는 실행을 거절한다.

### 3.2 경로별 동작과 실패

| 경로 | 동작 |
|---|---|
| 메인 루프 | iteration 문맥에서 디스패처를 꺼내 `DIRECT` 로 부르고 결과를 변환한다. 문맥에 없으면 그 호출이 거절 오류 결과를 받는다. 턴은 언제나 디스패처를 묶으므로 손으로 지은 문맥에서만 닿는다 |
| 포크 루프 | 같다. 거절 문구도 메인 루프와 같다 |
| 슬래시 명령의 스킬 루프 | 좁힌 디스패처만 `SKILL(스킬 이름)` 으로 부른다. 커맨드 문맥에 디스패처가 없으면 첫 LLM 호출 전에 스킬이 실패하고 도구는 돌지 않는다. `narrow` 가 거절해도 같은 실패다 — 레지스트리가 넓어지거나(원래 레지스트리에 없는 도구, 같은 이름의 다른 도구), 허용 목록이 서로소라 교집합이 비는 경우(§5.1). 허용 목록 밖 호출과 권한 위반은 그 호출 하나가 오류 결과를 받고 스킬은 계속한다. 에이전트 자신의 루프와 같은 뜻이다 |
| 코드 경로 | 브리지가 `ToolDispatchResult` 의 `text` · `isError` 를 엔진에 넘기고 알림 · 피드백은 모아 관찰 끝에 붙인다 |
| rewake 리플레이 | 도구를 실행하지 않고 PreTool 컨텍스트를 `REPLAY` 로 지어 훅만 발화한다 |

---

## 4. 인터페이스

```java
public interface ToolCallDispatcher {
    /** Never throws. Denials, unknown tools and failures come back as error results. */
    ToolDispatchResult dispatch(ToolUse toolUse, ToolCallOrigin origin, ToolContext context);

    /**
     * Can only do less: every tool in the new registry must exist in this one; the allow-list is intersected, and so
     * are the programmatic settings published to every call (CALLER_PROGRAMMATIC) — an empty result is none().
     */
    ToolCallDispatcher narrow(ToolRegistry registry, List<AllowedTool> allowedTools,
            ProgrammaticToolSettings programmatic);
}
```

`dispatch` 는 던지지 않는다. 거절, 모르는 도구, 실패는 모두 오류 결과로 돌아온다. 인터페이스는 `agent.tool` 에, 관문을 지나는 구현
`DefaultToolCallDispatcher` 는 `toolinvocation` 에 있다.

### 4.1 바인딩과 호출 인자

디스패처는 실행 루프가 만들어 도구 문맥 키 `ToolContextKeys.TOOL_CALL_DISPATCHER` 에 묶는 바인딩이다. 루프마다 다른 것은 만들 때
고정한다 — 도구 레지스트리, 실행 레지스트리, 허용 목록, programmatic 설정, `SingleToolInvoker`, 훅 레지스트리, 실행 속성, 인터럽트
코디네이터, `InvokerType` 과 이름. 호출마다 받는 것은 `ToolUse`, 호출 경로, 문맥뿐이다. 턴 안에서 바뀌는 iteration 번호는 write-once
가 아닌 키 `ToolContextKeys.ITERATION_COUNT` 로 싣고, 없으면 `0` 으로 읽는다.

실행 레지스트리(코드 이름 `getSessionRegistry` — [TC-11](../../backlog/tool-contract-open-items.md))는 실행 하나 동안 호출 대상
도구를 찾는 레지스트리다. 도구 검색이 켜지면 도구 레지스트리와 별개의 레지스트리가 된다. 무엇이 활성화되는지는
[도구 검색](tool-search.md) 이 정한다.

| 지점 | 디스패처 |
|---|---|
| 메인 루프 | 턴 문맥을 지을 때 넣는다. 에이전트의 도구 레지스트리 · 허용 목록 · programmatic 설정, 턴의 실행 레지스트리, `MAIN_AGENT` |
| 포크 | 문맥을 새 빌더로 지을 때 자기 것을 넣는다. 서브에이전트 레지스트리 · 허용 목록, 호출자로 좁힌 실효 programmatic 설정, `SUBAGENT`. 부모의 것은 물려받지 않는다 |
| 슬래시 명령의 커맨드 문맥 | 에이전트 실행기가 에이전트의 관문으로 넣는다(`MAIN_AGENT`). 턴 밖이라 실행 레지스트리 자리에 에이전트 레지스트리가 들어간다. 스킬 루프가 그것을 좁히는 방식은 §5.2 |

**write-once 와 바꿔 넣기.** `TOOL_CALL_DISPATCHER` 는 write-once 키이고, 메인 · 포크 루프는 그것을 `ToolContextEnricher` 보다 먼저
넣는다. 그래서 enricher 는 관문을 바꿔 끼우지 못한다. 키의 값을 바꿔 넣는 것은 루프 코드뿐이고, 넣는 값은 언제나 그 루프
디스패처를 `narrow` 한 것이다. 그런 자리는 둘이다 — 인라인 스킬이 천장을 좁힌 뒤의 iteration 문맥(메인 · 포크 루프, §5.3)과 슬래시
스킬 루프가 도구에 건네는 문맥(§5.2). 키가 write-once 이므로 두 자리 모두 키를 **뺀** 문맥 사본에 좁힌 디스패처를 새로 넣는다.
enricher 도 도구도 관문을 넓히거나 바꿔 끼우지 못한다.

### 4.2 배치와 스트리밍은 루프에

메인 루프의 스트리밍 선실행(`StreamingToolScheduler`)과 harvest, 포크의 배치 전 쿼터 승인, 병렬 게이트는 디스패처 밖 루프에 남는다.
셋은 루프마다 뜻이 다르다. 루프는 배치를 나눈 뒤 호출마다 `dispatch` 를 부른다(결정 4).

### 4.3 `ToolDispatchResult`

| 필드 | 내용 |
|---|---|
| `toolUseId` | 원래 호출의 id. `ToolUseResult` 로 바꿀 때 쓴다 |
| `text` | 텍스트 결과. PostTool 훅이 고치는 값 |
| `notices`, `hookFeedback` | 문자열 목록. 직접 경로에서는 루프가 `ToolDispatchResults.toToolUseResult` 로 바꿀 때 알림은 앞에 `[environment]` 줄로, 피드백은 뒤에 `<system-reminder>` 블록으로 붙인다. 코드 경로는 따로 모은다 |
| `isError`, `retryable`, `renderPayload` | `ToolUseResult` 의 같은 이름 값. 변환에서 그대로 옮긴다 |

### 4.4 `ToolCallOrigin` · `ToolCallPath`

```java
public enum ToolCallPath { DIRECT, CODE, SKILL, REPLAY;  public String wireName(); }   // "direct", "code", ...

public final class ToolCallOrigin {   // 정적 팩토리 — ToolResult 선례. 경로마다 하나라 경로와 맞지 않는 부모를 짝지을 수 없다
    public static ToolCallOrigin direct();
    public static ToolCallOrigin code(String parentToolUseId, String language);
    public static ToolCallOrigin skill(String skillName);
    public static ToolCallOrigin replay();   // DefaultRewakeFireListener 의 rewake 리플레이
    public ToolCallPath getPath();
    public Optional<String> getParentToolUseId();   // CODE 에서만
    public Optional<String> getLanguage();          // CODE 에서만
    public Optional<String> getSkillName();         // SKILL 에서만
}
```

호출 경로는 PermissionRequest · PreTool · PostTool 훅 컨텍스트에 실린다. `PermissionDeniedContext` 에는 싣지 않는다. 셸 훅(preTool,
postTool, permissionRequest)에는 `AIMON_TOOL_PATH`(`ToolCallPath.wireName()`)와 `AIMON_TOOL_PARENT_ID` 를 넘긴다.
`AIMON_TOOL_PARENT_ID` 는 `code` 가 아닌 경로에서 비우지 않고 빈 문자열로 넘겨, 스크립트가 어느 경로에서든 같은 방식으로 읽는다.

---

## 5. 천장 — 상속과 좁히기

포크 · 슬래시 스킬 · 모델이 부른 인라인 스킬 · 백그라운드 `Workflow` 는 자기를 띄운 실행의 천장 아래에서만 돈다. 천장은 좁혀질 뿐
넓어지지 않는다. PTC 가 없는 호출자의 programmatic 천장은 "아무것도 없음" 이다.

천장은 디스패처가 나른다. 모든 `dispatch` 는 그 디스패처의 허용 목록과 programmatic 설정을 호출 문맥의 `CALLER_ALLOWED_TOOLS` ·
`CALLER_PROGRAMMATIC` 으로 싣는다. 호출이 띄우는 포크와 백그라운드 실행은 그 값을 자기 천장으로 읽는다. 실리는 값은 **그 호출을
게이트한 루프의 설정**이다 — 메인 루프에서는 메인 에이전트의 것, 포크에서는 포크의 실효 설정, 슬래시 스킬 루프에서는 스킬의 실효
설정이다. 두 키는 write-once 가 아니고 게이트가 호출마다 덮어쓰므로, 호출자가 미리 넣은 값은 남지 않는다.

### 5.1 `narrow` 와 빈 허용 목록

`narrow(registry, allowedTools, programmatic)` 은 받은 디스패처보다 적게만 할 수 있는 디스패처를 돌려준다.

- **레지스트리.** 새 레지스트리의 모든 도구가 원래 레지스트리에 같은 이름의 같은(`equals`) 도구로 있어야 한다. 원래 허용 목록이
  비어 "제한 없음" 이어도 레지스트리는 넓어지지 않는다. 같은 이름의 다른 구현은 원래 없던 도구다. 좁힌 디스패처는 새
  레지스트리에서 인터럽트 동작도 읽는다. 새 레지스트리가 원래 레지스트리와 같은 인스턴스면 원래 실행 레지스트리를 그대로 둔다.
- **허용 목록.** `AllowedTools.intersect` 다. 교집합이 비면(서로소) `IllegalArgumentException` 으로 거절한다.
- **programmatic 설정.** 좁힌 디스패처가 싣는 값은 `programmatic.narrowedBy(이 디스패처의 설정)` 이다. 인자를 그대로 쓰지 않고
  교집합하므로 `narrow` 는 넓히지 못한다. 디스패처의 설정과 임베더가 손으로 실은 키가 어긋나면 좁은 쪽이 이긴다. `narrowedBy` 의
  필드별 규칙은 [PTC](programmatic-tool-calling.md) 의 "호출 가능 집합" 절이 정한다.

빈 값의 뜻이 두 축에서 반대다. 그래서 교집합이 비었을 때의 처리도 반대다.

| | 허용 목록 | programmatic 설정 |
|---|---|---|
| 비었거나 없을 때의 뜻 | 제한 없음 | 아무것도 없음 (`none()`) |
| 교집합이 비면 | `narrow` 가 거절한다 — 빈 목록으로 두면 가장 엄격한 짝이 가장 느슨한 것으로 뒤집힌다 | `none()`. 오류가 아니다 |
| 호출 문맥 키 (없을 때) | `CALLER_ALLOWED_TOOLS` (제한 없음) | `CALLER_PROGRAMMATIC` (`none()`) |

`ungated` 디스패처도 같은 레지스트리 · 허용 목록 검사(`ToolCallNarrowing`)와 같은 programmatic 교집합을 쓴다.

### 5.2 포크와 슬래시 스킬

포크와 슬래시 스킬이 실제로 쓰는 설정은 **자기 선언을 호출자의 실효 설정으로 좁힌 것**이다. 허용 목록은 호출자의 것과 교집합이고,
programmatic 설정은 `자기.narrowedBy(호출자)` 다. 호출자는 메인 에이전트, 중첩 포크라면 부모 포크, 스킬 안에서 띄운 포크라면 그
스킬이다. 따라서 포크가 `ExecuteCode` 를 받으려면 자기 정의가 `programmatic-tools` 로 opt-in 하고, 호출자의 programmatic 설정이
그것을 허용하고, 호출자의 허용 목록도 `ExecuteCode` 를 허용해야 한다. 스킬의 허용 목록은 그 스킬이 띄우는 포크의 허용 목록 천장이기도
하다.

- **포크.** 실행 관리자(`DefaultSubagentExecutionManager`)가 호출자 천장을 적용한 서브에이전트를 만들고, 포크 디스패처는 그
  서브에이전트의 허용 목록과 programmatic 설정으로 지어진다. programmatic 좁히기는 빈 허용 목록 천장의 조기 반환보다 **앞에서**
  한다. 빈 허용 목록 천장은 "제한 없음" 이지만 없는 programmatic 천장은 `none()` 이라, 순서가 뒤집히면 허용 목록이 없는 호출자가
  포크의 PTC 를 좁히지 않은 채 넘긴다. 호출자 천장이 포크의 opt-in 을 비우거나 엔진 선택이 충돌하면 관리자가 서브에이전트마다 한 번
  WARN 을 남긴다(`hasEngineConflict` 로 둘을 가른다). `narrowedBy` 는 값만 계산하고 로그를 남기지 않는다. 포크가 PTC 를 받지 못한
  이유는 iteration span 에도 실린다 — [PTC](programmatic-tool-calling.md) 의 "결과와 관측" 절.
- **포크 모드 스킬**(`execution: {mode: fork, agent: X}`). 대상 서브에이전트 `X` 의 선언을 쓰고, 스킬이 programmatic 키를 선언했으면
  그것으로 한 번 더 좁힌 뒤 호출자 천장을 적용한다. 포크 모드에서는 스킬이 곧 포크이기 때문이다. 반면 인라인 스킬은 키를 선언하지
  않으면 그 스킬이 띄우는 포크에게 "아무것도 없음" 이다. 이 비대칭은 의도다.
- **슬래시 스킬 루프.** 스킬의 실효 설정을 **한 번** 계산해 두 소비자에 같은 값을 넘긴다 — 커맨드 문맥 디스패처의
  `narrow(스킬 레지스트리, 스킬 allowed-tools ∩ 호출자 허용 목록, 스킬의 programmatic 설정 ∩ 호출자)` 와 스킬의 제안 문맥. 그래서
  스킬이 제안받는 것과 스킬이 띄우는 포크를 묶는 것이 어긋날 수 없다. 스킬의 `allowed-tools` 는 제안 필터에 그치지 않고 실행
  시점에도 강제된다. 루프가 도구에 건네는 문맥은 호출자 문맥에서 `TOOL_CALL_DISPATCHER` · `TOOL_OFFER_CONTEXT` ·
  `INLINE_SKILL_CEILING` 을 빼고 복사한 사본이고, 좁힌 디스패처와 스킬 자신의 인라인 스킬 천장(§5.3)을 새로 넣는다. 더 디스패치하는
  도구(`ExecuteCode`, `Task`)도 스킬의 범위에 묶인다. `LlmSkillExecutor` 는 `SingleToolInvoker` 를 모른다. 이 루프는 도구 검색 뷰를
  만들지 않는다([TC-36](../../backlog/tool-contract-open-items.md)).

### 5.3 모델이 부른 인라인 스킬

모델이 `Skill` 로 인라인 스킬을 부르면 스킬 루프는 없고 지시문이 대화에 들어갈 뿐이다. 그래도 그 스킬의 `allowed-tools` 와
programmatic 키는 슬래시 경로에서와 같은 뜻을 갖는다 — 그것을 부른 실행(턴, 포크, 슬래시 스킬)의 **남은 부분**을 좁힌다.

**천장 값.** 세 루프는 실행마다 `InlineSkillCeiling` 하나를 write-once 키 `ToolContextKeys.INLINE_SKILL_CEILING` 으로 묶는다. 시작 값은
메인 루프가 턴마다 에이전트의 값, 포크가 실행마다 자기 실효 범위, 슬래시 스킬 루프가 실행마다 스킬의 실효 값이다. `SkillTool` 의
인라인 분기는 정책 · 스테이징 · 렌더링이 성공한 뒤 지시문을 돌려주기 전에 천장을 좁힌다. 허용 목록은 교집합이고, programmatic
설정은 스킬의 선언을 현재 값으로 좁힌 것이다. 그래서 programmatic 키가 없는 스킬은 `none()` 을 남긴다 — 한 스킬은 어느 경로로
불려도 같은 뜻이어야 하고, 슬래시 경로가 이미 그렇다. 좁힐 것이 없는 스킬(허용 목록이 비고 programmatic 설정이 현재 값과 같다)은
버전을 올리지 않아 루프가 아무것도 다시 짓지 않는다. 키가 없는 문맥(세 루프 밖에서 `SkillTool` 을 쓰는 임베더)에서는 좁히지 않고
DEBUG 한 줄만 남긴다.

**루프가 적용하는 방식.** 세 루프는 다음 iteration 경계에서 스냅숏을 읽어 iteration 을 다시 짓는다. 규칙은 `InlineSkillNarrowing`
한 곳에 있다.

- 제안은 루프 자신의 필터와 스냅숏의 허용 목록이 함께 허용하는 것만 받고, `ExecuteCode` 는 스냅숏의 programmatic 설정으로 자신을
  서술한다.
- 환경 사실은 스냅숏의 허용 목록으로 다시 계산한다. 그래서 `Bash` 를 패턴(`Bash(git:*)`)으로 좁힌 스킬 뒤에는 셸 엔진이 꺼진다. 셸
  엔진의 프로그램은 제한 없는 `python3` 프로세스라, 그대로 두면 스킬의 패턴을 우회한다. 셸 엔진의 정적 조건은
  [셸 엔진](programmatic-tool-calling-shell.md) 이 정한다.
- 호출은 루프 디스패처의 `narrow(같은 레지스트리, 스냅숏의 허용 목록, 스냅숏의 programmatic 설정)` 로 돈다. 버전마다 한 번 짓는다.
  레지스트리는 루프 디스패처가 지어진 그 레지스트리다(메인 루프는 에이전트의 도구 레지스트리). 실행 레지스트리는 쓰지 않는다 —
  도구 검색이 켜지면 별개의 레지스트리라 `narrow` 의 부분집합 검사를 통과하지 못한다. 같은 레지스트리를 넘기므로 좁힌 디스패처는
  원래 실행 레지스트리를 그대로 쓴다.
- 좁힌 디스패처는 iteration 문맥에 들어간다. 키가 write-once 라 턴 문맥에서 그 키를 뺀 사본에 넣는다(§4.1). 메인 루프의 스트리밍
  선실행과 병렬 경로도 이 iteration 문맥의 디스패처를 읽는다.
- 슬래시 스킬 루프는 버전이 바뀌면 제안 문맥과 디스패처에 더해 제안하는 도구 정의와 시스템 프롬프트의 도구 목록까지 다시
  만든다. 디스패처가 거절할 도구를 제안하거나 서술하지 않기 위해서다. `ptc.unavailable_reason` 도 현재 버전의 제안에서 읽는다.

좁힌 디스패처가 좁힌 `CALLER_*` 를 싣기 때문에, 그 뒤에 띄운 포크와 백그라운드 실행(§5.4)도 스킬의 천장 아래에서 돈다.

**시점.** 좁히기는 다음 iteration 부터다. `Skill` 호출과 같은 응답에 든 호출은 모델이 스킬을 읽기 전에 골랐으므로 그 응답이
제안받은 천장 아래에서 돈다(PTC 결정 13 의 동결). 병렬 디스패치에서도 결과가 결정적이다.

**범위.** 실행이 끝날 때까지다. 한 실행 안의 인라인 스킬 여럿은 누적해 교집합을 만들고 넓히지 않는다. 천장은 영속하지 않는다 —
다음 턴은 에이전트의 값에서 시작한다. 실행보다 고운 경계는 런타임이 볼 수 없다.

**거절과 모델에게 알리기.** 허용 목록이 현재 천장과 겹치지 않는 스킬은 지시문을 넣지 않고 도구 오류로 거절하며 천장도 바꾸지 않는다.
좁히기가 성공하면 스킬 결과에 한 줄이 붙는다("For the rest of this turn only these tools are available.", 켜져 있던 programmatic 설정이
`none()` 이 되었으면 "ExecuteCode is not available for the rest of this turn."). 결과의 "Allowed Tools:" 목록은 스킬이 선언한 목록이
아니라 천장으로 좁힌 목록이다(천장이 묶이지 않은 곳은 선언 그대로). "only these tools" 바로 위의 목록이 거절될 도구를 보이면 모델이
그것을 부르고 거절을 겪기 때문이다. 스킬이 programmatic 설정을 `none()` 으로 비우면 `InlineSkillCeiling` 이 그 순간의 이유를 스냅숏에
두고(`Snapshot.getProgrammaticReason()`), 세 루프가 그것을 제안 문맥의 이유로 싣는다. 무엇이 있었고 스킬이 무엇을 선언했는지는 좁히는
순간에만 함께 보이기 때문이다. 이유가 span 에 실리는 방식은 [PTC](programmatic-tool-calling.md) 의 "결과와 관측" 절이 정한다. 스킬의
허용 목록에 `Skill` 이 없으면 그 실행에서는 다른 스킬을 부를 수 없다.

**승인이 필요한 스킬.** 인라인 스킬이 좁힌 메인 루프 턴은 승인 대기로 멈추지 않는다(SK-11.4). 멈춘 실행을 이어 가는 것은 같은
세션의 다음 실행일 뿐이고 그 실행은 에이전트의 천장에서 시작하므로, 멈추면 스킬의 지시문이 대화에 남은 채 좁히기만 사라진다.
그래서 천장이 좁혀진 뒤에는 사전 검사기를 부르지 않고(응답에 `Skill` 호출이 있을 때만 INFO 한 줄을 남긴다) 응답을 그대로
디스패치하며, 승인이 필요한 `Skill` 호출은 `SkillTool` 의 fail-closed 경로(`ASK` → 도구 오류)로 닫힌다. 오류 문구는 둘이다.
`InlineSkillCeiling.isApprovalInNewTurn()` 이 참이고 천장이 좁혀졌으면 "새 턴에서 다시 요청하라"(`ask for it again in a new turn`)를
쓰고, 아니면 "승인 채널이 없다"(`no approval channel is available`)를 쓴다. 앞의 조언은 승인 채널이 있는 메인 루프 턴에만 준다. 포크 ·
슬래시 스킬 루프 · 헤드리스 턴에는 어느 턴에도 승인 채널이 없어, 다시 물으라는 조언은 오지 않을 승인을 쫓게 한다. 좁히기 전의
중단은 그대로다 — 아무것도 확정되지 않았고, 이어지는 실행이 에이전트의 값에서 시작하는 것이 맞다. `Skill(A)` 와 승인이 필요한
`Skill(B)` 가 한 응답에 오면 사전 검사가 디스패치 전에 돌아 버전이 아직 0 이므로 응답 전체가 확정 없이 멈춘다. 좁혀진 턴 중간에는
`ASK` 스킬을 대화형으로 승인받을 수 없다. 이 비용은 받아들인다.

### 5.4 백그라운드 `Workflow`

에이전트 단위 실행기에서 도는 백그라운드 실행도 그것을 띄운 루프의 천장을 넘지 못한다.

- **제출이 천장을 싣는다.** `Workflow` 와 `WorkflowJs` 는 호출 문맥에서 `BackgroundSubmission` 을 짓는다
  (`BackgroundSubmissions.of(ToolContext)` — 쿼터 가드, 호출자의 허용 목록, 호출자의 programmatic 설정. 없는 값은 실행기 기본 문맥의
  것). 제출은 `WorkflowRunner.runInBackground(script, runId, BackgroundSubmission)` 이다. 기본 메서드는 2-인자 형에 위임하며,
  서브에이전트를 띄우지 않는 실행기에만 맞다.
- **점유 전에 좁힌다.** `DefaultWorkflowRunner` 는 실행을 점유하기 **전에** 기본 런치 문맥을 제출로 좁힌다. 허용 목록은 교집합,
  programmatic 설정은 `제출값.narrowedBy(기본값)` 이다. 점유 뒤에 던지면 종료되지 않은 저장소 항목만 남아, 같은 id 의 이후 제출이 모두
  "이 노드에 없다" 로 실패한다.
- **겹치지 않으면 거절한다.** 두 허용 목록이 서로소면 `BackgroundRunRefusedException`(`WorkflowException`)으로 거절하고 메시지에 두
  목록을 적는다. 두 도구는 그것을 거절로 보고한다. `IllegalArgumentException` 이면 `GraalJsWorkflowTool` 을 거쳐 `Invalid parameter: …`
  로 모델에게 가는데, 잘못된 매개변수는 없다.
- **천장을 넘어 합류하지 않는다.** 실행 id 는 요청에서 유도된다. 두 도구는 id 판별자에 좁히기 전 제출값의 천장
  다이제스트(`ceilingDigest()` — 정규화한 허용 목록과 programmatic 설정의 SHA-256 접두)를 붙인다. 같은 요청이라도 더 좁은 호출자는
  더 넓은 실행에 합류해 자신이 시작하지 않은 작업의 핸들을 얻지 못한다. 같은 요청과 같은 천장은 여전히 멱등으로 합류한다.

**지금 효력이 있는 것은 허용 목록 쪽이다.** 워크플로 서브에이전트는 programmatic 설정을 싣지 않으므로(`InlineSubagentResolver` 가
복사하지 않는다) programmatic 쪽은 아직 효력이 없다. 그 쪽은 워크플로 서브에이전트가 설정을 싣게 되는 변경이 이 구멍을 다시 열지
못하도록 미리 이어 둔 것이다.

### 5.5 서브에이전트는 스스로 PTC 를 열지 않는다

호출자에게 PTC 가 없을 때 서브에이전트 · 스킬 정의가 스스로 `ExecuteCode` 를 여는 선언은 두지 않는다 — 서브에이전트 쪽의
`programmatic-tools: inherit` 같은 표지도, 운영자가 허용하는 "자기 선언만" 모드도. 그래서 코드로만 일하도록 만든 서브에이전트를
PTC 를 켜지 않은 메인 에이전트 아래에서 쓰려면, 운영자는 메인 에이전트에 `programmatic-tools` 와 허용 목록의 `ExecuteCode` 를 함께
연다. 이유는 셋이다.

- **모든 천장은 "에이전트는 좁히기만" 위에 서 있다.** 허용 목록, 실링, programmatic 설정, 인라인 스킬 천장, 백그라운드 실행의
  천장은 루트 에이전트의 운영자가 정한 것이 그 아래 전부를 묶는다고 가정한다. 스스로 여는 자식 하나가 다른 모든 천장을 "자식
  정의를 다 읽어 봐야 아는 것" 으로 만든다.
- **그 허가는 이미 있고 루트에 있다.** 메인 에이전트에 `programmatic-tools` 를 여는 것이 운영자 수준의 허가다. 자식 쪽의 두 번째
  손잡이는 같은 허가를 루트가 아닌 곳에 두어, 에이전트 파일 하나를 읽고 천장을 아는 감사 경로를 약하게 한다.
- **서브에이전트 정의는 사용자 계층에서 온다.** 사용자 `agents/*.md` 와 스킬 frontmatter 는 운영자가 아닌 사람이 쓸 수 있다. 넓히는
  키는 그 파일을 코드 경로의 데이터 범위(`DataReach`)를 여는 길로 만든다.

### 5.6 받아들인 한계

- **다이제스트 형식이 바뀌는 업그레이드.** 천장 다이제스트에는 형식 버전이 없다. 다이제스트를 계산하는 방식이 바뀌는 업그레이드를
  넘으면 같은 요청이 진행 중인 실행에 합류하지 않고 새 실행을 시작해, 그 일이 두 번 돈다. 노드가 run store 를 나눠 쓰는 구성에서도
  같다. 형식을 바꾸는 일은 드물고, 바꾸는 변경이 이 결과를 함께 진다.

---

## 6. 설계 결정

| # | 쟁점 | 결정 | 이유 | 기각한 대안 |
|---|---|---|---|---|
| 1 | 입구 | `ToolCallDispatcher` — 실행 루프가 만들어 `ToolContext` 에 묶는 바인딩. 인터페이스는 `agent.tool`, 관문을 지나는 구현 `DefaultToolCallDispatcher` 는 `toolinvocation`. 메인 · 포크 루프, 슬래시 명령의 스킬 루프, 코드 경로가 이것을 부른다 | 루프마다의 `ToolInvocationSpec` 조립이 구현 하나에 모인다. 구현이 훅 · `ToolContextKeys` 에 의존하므로 `SingleToolInvoker` 와 같은 이유로 `agent..` 밖에 둔다(`PackageDependencyArchitectureTest`) | 선택 키 하나 더(스킬 루프 전용 디스패처 키): "없으면 관문 없이" 라는 폴백이 또 하나의 우회로가 된다 |
| 2 | 묶이지 않았을 때 | 소비자는 거절한다(fail-closed). 스킬 루프는 첫 LLM 호출 전에 스킬을 실패시키고, 메인 · 포크 루프는 그 호출에 같은 문구의 오류 결과를 준다. 관문 없는 실행은 `ToolCallDispatchers.ungated(executionManager, registry[, programmatic])` 를 명시적으로 고른다. `ungated` 는 허용 목록 · 실링 · 스키마 검증을 거치고 환경 알림을 비운다. 훅 · 승인 · 코드 전용 도구의 직접 호출 거절은 없다 | 관문 없는 실행은 선택이어야 하지 기본값이면 안 된다. 실행 관리자 하나만으로는 레지스트리를 알 수 없으므로 `ungated` 는 레지스트리를 함께 받는다. 직접 호출 거절은 제안 문맥을 가진 루프에서만 뜻이 있다(§2) | 매니저 직행 폴백 유지: 슬래시를 치는 것이 에이전트라면 물었을 도구를 묻지 않고 실행하는 길이 된다 |
| 3 | 바인딩에 고정하는 것 | 도구 레지스트리, 실행 레지스트리(`getSessionRegistry` — TC-11), 허용 목록, programmatic 설정, `SingleToolInvoker`, 훅 레지스트리, 실행 속성, 인터럽트 코디네이터, `InvokerType` · 이름. 호출마다 받는 것은 `ToolUse`, 호출 경로, 문맥. iteration 번호는 write-once 가 아닌 키 `ITERATION_COUNT` (없으면 `0`) | 루프마다 다른 것은 만들 때 정해지고, 호출마다 다른 것만 인자로 남는다. PreTool/PostTool 훅은 iteration 번호를 받아야 하는데, 인자로 올리면 코드 경로처럼 iteration 이 없는 소비자도 값을 지어내야 한다 | 모든 것을 호출마다: `ToolInvocationSpec` 을 그대로 SPI 로 올리는 것이다 |
| 4 | 배치와 스트리밍 | 디스패처 밖, 루프에 남긴다 — 메인 루프의 스트리밍 선실행 · harvest, 포크의 배치 전 쿼터 승인, 병렬 게이트 | 루프마다 뜻이 다르다. 루프는 배치를 나눈 뒤 호출마다 `dispatch` 를 부른다 | `dispatchAll`: 세 루프의 차이를 옵션으로 흡수해야 한다 |
| 5 | 좁히기 | `narrow` — 새 레지스트리는 원래 레지스트리의 부분집합(같은 이름의 `equals` 도구), 허용 목록은 `AllowedTools.intersect`, 서로소면 `IllegalArgumentException`. `ungated` 도 같은 검사를 공유한다(`ToolCallNarrowing`). 규칙 전체는 §5.1 | 슬래시 스킬 루프와 인라인 스킬 천장이 루프 디스패처를 좁힌다. 원래 허용 목록이 비어 "제한 없음" 이어도 레지스트리가 넓어지면 안 된다. 같은 이름의 다른 구현은 원래 없던 도구다 | 레지스트리 교체 허용: 원래 없던 도구가 실행된다. 빈 교집합을 빈 목록으로: 가장 엄격한 짝이 가장 느슨한 것으로 뒤집힌다 |
| 5a | 좁히기는 programmatic 설정도 나른다 | `narrow(registry, allowedTools, programmatic)` — 좁힌 디스패처가 호출마다 `CALLER_PROGRAMMATIC` 으로 싣는 값은 `programmatic.narrowedBy(이 디스패처의 설정)`. 결과가 비면 `none()` 이고 오류가 아니다. 2-인자 `narrow` 는 없다. `DefaultToolCallDispatcher.Builder.programmatic` 은 기본값 없는 필수다. 2-인자 `ungated` 는 남고 `none()` 을 싣는다 | 슬래시 스킬 루프는 스펙도 디스패처도 짓지 않고 호출자의 디스패처를 좁혀 쓴다. 값이 디스패처에 없으면 스킬의 모든 호출이 메인 에이전트의 설정을 싣고, PTC 없는 스킬이 띄운 포크가 에이전트의 PTC 를 받는다. 빌더가 필수인 것은 빼먹은 빌드 지점이 조용히 `none()` 을 싣지 않고 크게 실패하게 하기 위해서다. `ungated` 는 기본값이 누수나 동작 변화를 만들지 않으므로 2-인자 형을 남긴다 — 게이트 없는 임베더는 말하지 않으면 코드 실행 포크를 얻지 못한다 | 호출자의 설정을 그대로 둔다: PTC 없는 스킬이 포크에게 호출자의 PTC 를 준다. 스킬이 문맥 키를 따로 싣는다: 디스패처가 이미 가진 값에 두 번째 출처가 생기고 아무 도구나 그 키를 실을 수 있다. 2-인자 `narrow` 를 기본 메서드로 남긴다: 이 디스패처의 설정을 남기면 위 누수, `none()` 을 넣으면 기존 호출자의 포크가 조용히 바뀐다 |
| 6 | 호출 경로 | `ToolCallOrigin` (`DIRECT` / `CODE` / `SKILL` / `REPLAY`)을 호출마다 받아 PermissionRequest · PreTool · PostTool 훅 컨텍스트에 싣는다. `PermissionDeniedContext` 에는 싣지 않는다. `InvokerType` 과는 직교한다 | 훅이 "코드에서 온 `Bash` 는 막는다" 같은 정책을 쓸 수 있어야 하고, 슬래시 명령의 스킬 경로는 `InvokerType` 만으로는 `MAIN_AGENT` 와 구분되지 않는다. `InvokerType` 은 누가, 경로는 어떤 경로로다. PermissionDenied 는 결정이 끝난 뒤의 알림 체인이라 경로에 따라 갈라질 정책이 없다 | `InvokerType` 확장: 두 축이 섞인다. 바인딩에 고정: 한 바인딩이 여러 경로를 섬긴다(포크의 디스패처는 포크 루프와 그 루프가 돌리는 코드 둘 다) |
| 7 | 결과 | `ToolDispatchResult` — 원래 호출의 `toolUseId`, 텍스트, 알림 · 훅 피드백(문자열 목록), 오류 · 재시도 · 렌더 페이로드. `ToolUseResult` 로의 변환(`ToolDispatchResults.toToolUseResult`)은 루프가 트랜스크립트에 넣을 때 한 번 | 알림 · 피드백을 결과 텍스트에 붙이는 것은 결과를 모델에게 넘기는 루프의 몫이다. 다른 소비자(코드 경로)는 그것을 따로 모은다 | `ToolUseResult` 반환: 붙인 뒤에는 떼어 낼 수 없다 |
| 8 | 강제 | ArchUnit — `ToolExecutionManager.execute` · `executeAll` 의 호출과 메서드 참조는 `at.aimon.core.toolinvocation..` 에서만. 호출 지점 허용 목록은 없다. `ToolExecutionManager` 구현 클래스는 자기 오버로드끼리 위임하므로 면제한다 | 스키마 관문 규칙이 잡지 못하는 우회를 잡는다. 허용 목록을 두면 다음 예외가 한 줄로 들어온다 | 규약만으로: 다음 우회가 조용히 생긴다 |
| 9 | 포크 · 슬래시 스킬의 천장 | 실효 = 자기 선언을 호출자의 실효 설정으로 좁힌 것. 호출자는 메인 에이전트 · 부모 포크 · 포크를 띄운 스킬. PTC 없는 호출자는 "아무것도 없음". programmatic 좁히기는 빈 허용 목록 조기 반환 앞에서(§5.2) | "에이전트는 좁히기만" 과 맞는 가장 좁은 규칙이다 | 부모 설정을 그대로 물려준다: 정의가 opt-in 하지 않은 도구가 생긴다. 자기 정의만 본다: PTC 를 켜지 않은 운영자 아래에서 코드가 돈다 |
| 10 | 모델이 부른 인라인 스킬의 천장 | 실행 단위 `InlineSkillCeiling` 을 `SkillTool` 이 좁히고, 세 루프가 다음 iteration 경계에서 제안 · 환경 사실 · 디스패처를 스냅숏으로 다시 짓는다(`InlineSkillNarrowing`). 실행이 끝날 때까지, 누적 교집합, 영속하지 않음. 키 없는 스킬은 programmatic `none()` (§5.3) | 한 스킬은 어느 경로로 불려도 같은 뜻이어야 한다. iteration 경계에서 적용하면 같은 응답의 호출이 그 응답이 제안받은 천장으로 돌아 병렬 디스패치에서도 결정적이다 | `LlmSkillExecutor` 루프로 돌린다: "인라인" 이 자기 대화를 가진 중첩 서브에이전트가 되고, 활성화마다 LLM 왕복이 늘고, 포크 모드와 겹친다. 디스패치 시점에 살아 있는 천장으로 거른다: 같은 병렬 묶음이 좁히기와 경주하고, 모델이 본 제안과 거절이 어긋난다. 포크만 좁힌다: 반쪽 규칙이다 — 허용 목록은 직접 호출을 다스린다. 턴을 넘어 영속한다: 인라인 스킬에는 끝 표지가 없고, 턴이 런타임이 볼 수 있는 가장 굵은 경계다 |
| 11 | 좁혀진 턴의 승인 필요 스킬 | 좁혀진 메인 루프 턴은 멈추지 않는다. 사전 검사기를 부르지 않고, 승인 필요 `Skill` 은 도구 오류로 닫는다. "새 턴에서 다시 요청하라" 는 `isApprovalInNewTurn()` 인 턴에만 | 멈춘 실행을 이어 가는 다음 실행은 에이전트의 천장에서 시작해, 지시문은 남고 좁히기만 사라진다. 승인 채널이 없는 루프에 다시 물으라고 하면 오지 않을 승인을 쫓게 한다 | `PendingTurn` 에 스냅숏을 싣고 재개 때 그것에서 시작한다: 재개는 `/approve` 가 지우는 `PendingTurn` 과 이어지지 않고, 이으려면 코덱과 세 백엔드에 걸친 세션 레코드 스키마 변경과 그 천장의 만료 규칙이 필요하다. 재개 때 트랜스크립트의 인라인 `Skill` 활성화로 천장을 다시 짓는다: 재개와 새 턴을 구별할 수 없어, 모든 활성화로 지으면 이후 모든 턴이 영영 좁혀진다 |
| 12 | 백그라운드 `Workflow` 의 천장 | 제출(`BackgroundSubmission`)이 호출자의 쿼터 가드 · 허용 목록 · programmatic 설정을 싣고, 실행기가 점유 전에 기본 런치 문맥을 그것으로 좁힌다. 서로소면 `BackgroundRunRefusedException`. 실행 id 에 좁히기 전 제출값의 천장 다이제스트(§5.4) | 실행은 호출보다 오래 살아야 하고 풀과 재개 캐시는 에이전트 단위라, 실행기를 바꾸지 않고 값을 싣는다. 점유 뒤에 던지면 같은 id 의 제출이 모두 실패한다. 다이제스트가 없으면 좁은 호출자가 넓은 실행에 합류한다 | 호출마다 실행기를 짓는다: 실행이 호출과 함께 끝나고 에이전트 단위 풀 · 재개 캐시를 잃는다. 스킬 · 포크 안에서 백그라운드 모드를 막는다: 값 하나를 잇지 않으려고 기능을 뺀다. `IllegalArgumentException` 으로 거절한다: 모델에게 틀린 매개변수처럼 보인다 |
| 13 | 서브에이전트가 스스로 PTC 를 여는 선언 | 두지 않는다(§5.5) | 모든 천장이 "에이전트는 좁히기만" 위에 서 있고, 그 허가는 이미 루트의 `programmatic-tools` 로 있으며, 사용자 계층의 정의 파일이 코드 경로의 데이터 범위를 여는 길이 된다 | 서브에이전트 쪽 `programmatic-tools: inherit` 표지: 자식 정의를 다 읽어야 천장을 안다. 운영자가 허용하는 "자기 선언만" 모드: 같은 허가의 두 번째 손잡이가 루트가 아닌 곳에 생긴다 |

---

## 7. 의도적으로 제외한 것

- **루틴 단계 · 메모리 deriver 를 디스패처로 옮기기.** 무인 실행이라 승인 질의를 받을 사람이 없고, 관문 밖 호출 지점의 기록된
  예외로 관리된다. 바꾸려면 무인 실행의 승인 뜻부터 정해야 한다.
- **`ParallelToolDispatcher` 시그니처 변경.** 병렬 게이트는 동시성 · 인터럽트 축만 읽으므로 입구와 무관하다.
- **`PermissionDeniedContext` 의 호출 경로.** 결정 6. 경로에 따라 갈라질 정책이 생기면 그때 싣는다.
- **"자식에게만 PTC".** 루트 자신의 모델은 `ExecuteCode` 를 받지 않고 포크만 받게 하는 것은 지금 표현할 수 없다. 필요해지면
  불변식을 지키는 모양은 자식 쪽 허가가 아니라 루트 쪽 설정(예: 천장으로는 싣되 제안하지는 않는 루트의 `programmatic-tools`)이다.

---

## 8. 하지 말 것

- **디스패처가 없다고 `ToolExecutionManager` 로 내려가지 않는다.** 거절한다. 관문 없는 실행이 필요하면 `ToolCallDispatchers.ungated`
  를 이름으로 고른다.
- **`TOOL_CALL_DISPATCHER` 를 enricher 뒤에 넣지 않는다.** write-once 키를 먼저 넣어야 enricher 가 관문을 바꿔 끼우지 못한다.
- **write-once 키를 덮어쓰려 하지 않고, 넓히는 값을 넣지 않는다.** 디스패처를 바꿔 넣을 때는 키를 뺀 문맥 사본에 그 루프
  디스패처를 `narrow` 한 값을 넣는다.
- **`narrow` 를 우회해 다른 레지스트리로 새 디스패처를 짓지 않는다.** 소비자가 받은 디스패처보다 더 할 수 있는 길은 없어야 한다.
  인라인 스킬의 좁힌 디스패처를 실행 레지스트리로 짓지 않는다 — 루프 디스패처가 지어진 레지스트리를 넘긴다.
- **`ToolCallOrigin` 을 모델 입력에서 짓지 않는다.** 경로는 디스패처를 부르는 코드가 정하는 사실이다. 모델이나 도구 입력이 정하게
  하면 훅의 경로 정책이 무의미해진다.
- **알림 · 피드백을 디스패처 안에서 텍스트에 붙이지 않는다.** 붙이는 것은 결과를 트랜스크립트에 넣는 루프의 몫이다(결정 7).
- **programmatic 좁히기를 빈 허용 목록 천장의 조기 반환 뒤에 두지 않는다.** 허용 목록이 없는 호출자가 포크의 PTC 를 그대로 넘긴다.
- **인라인 스킬의 좁히기를 디스패치 시점에 적용하지 않는다.** 다음 iteration 경계에서 적용한다. 메인 루프의 스트리밍 선실행과 병렬
  경로도 필드가 아니라 iteration 문맥의 디스패처를 읽는다.
- **스냅숏 뒤의 환경 사실을 루프 자신의 허용 목록으로 계산하지 않는다.** `Bash` 를 패턴으로 좁힌 스킬 뒤에 셸 엔진이 남아 패턴을
  우회한다.
- **백그라운드 실행을 점유한 뒤에 거절하지 않고, 실행 id 에서 천장 다이제스트를 빼지 않는다.**

---

## 9. 참조 파일 지도

경로는 `modules/aimon-core/src/main/java/at/aimon/core/` 기준이다.

| 무엇 | 파일 |
|---|---|
| SPI 와 값 타입 | `agent/tool/ToolCallDispatcher.java`, `agent/tool/ToolCallOrigin.java`, `agent/tool/ToolCallPath.java`, `agent/tool/ToolDispatchResult.java` |
| 구현 | `toolinvocation/DefaultToolCallDispatcher.java`, `toolinvocation/ToolCallDispatchers.java`, `toolinvocation/ToolCallNarrowing.java`, `toolinvocation/ToolDispatchResults.java` |
| 관문 파이프라인 | `toolinvocation/SingleToolInvoker.java`, `toolinvocation/ToolInvocationSpec.java` |
| 문맥 키 | `tools/ToolContextKeys.java` (`TOOL_CALL_DISPATCHER`, `ITERATION_COUNT`, `CALLER_PROGRAMMATIC`, `INLINE_SKILL_CEILING`), `agent/tool/ToolContextKey.java`, `tools/CallerAllowedTools.java`, `tools/CallerProgrammatic.java` |
| 루프 | `agent/impl/orca/OrcaAgentExecutor.java`, `subagent/execution/DefaultSubagentExecutor.java`, `skill/execution/llm/LlmSkillExecutor.java` |
| 코드 경로 | `tools/code/ExecuteCodeTool.java`, `tools/code/DefaultToolCallBridge.java` |
| 천장 — 포크 · 스킬 | `subagent/DefaultSubagentExecutionManager.java` (`applyCallerCeiling`, `applyProgrammaticCeiling`), `skill/fork/SubagentBackedSkillForkExecutor.java`, `agent/tool/ProgrammaticToolSettings.java` |
| 천장 — 인라인 스킬 | `agent/tool/InlineSkillCeiling.java`, `toolinvocation/InlineSkillNarrowing.java`, `tools/skill/SkillTool.java` |
| 천장 — 백그라운드 `Workflow` | `workflow/BackgroundSubmission.java`, `workflow/WorkflowRunner.java`, `workflow/impl/DefaultWorkflowRunner.java`, `workflow/exception/BackgroundRunRefusedException.java`, `tools/workflow/BackgroundSubmissions.java`, `tools/workflow/WorkflowTool.java`, `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/GraalJsWorkflowTool.java`, `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/InlineSubagentResolver.java` |
| 훅 컨텍스트와 셸 환경 | `hook/event/PreToolContext.java`, `hook/event/PostToolContext.java`, `hook/event/PermissionRequestContext.java`, `skill/hook/declarative/SkillHookEnv.java`, `hook/rewake/impl/DefaultRewakeFireListener.java` |
| 강제 | `modules/aimon-core/src/test/java/at/aimon/core/architecture/ToolExecutionGateArchitectureTest.java` (입구 규칙), `modules/aimon-core/src/test/java/at/aimon/core/tools/ToolContextKeysWriteOnceTest.java` (write-once 키) |
