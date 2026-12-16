# 루틴 단계 합성 — 참조는 엄격하게, 흐름은 직선으로

> Status: **IMPLEMENTED**
> 적용 대상: `aimon-core`(`at.aimon.core.scheduling`, `at.aimon.core.tools.scheduling`),
> `aimon-session-mongodb`(`ScheduledTaskDocumentCodec`), `aimon-scheduling-testkit`(저장소 계약 테스트).
> 남은 것은 §9.
> 관련 문서: [`llm-scheduling-agent.md`](llm-scheduling-agent.md)(실행 알고리즘 §5.2 · 템플릿 §5.3 · 재시도 §5.4 ·
> 이력 §5.5 — 이 문서는 그 위의 변경이다), [`routine-interrupt.md`](routine-interrupt.md)(중단 · 취소),
> [`../workflow/workflow.md`](../workflow/workflow.md)(JS 워크플로)

routine 은 등록 시점에 굳힌 **직선형** 단계 목록이다([D1](llm-scheduling-agent.md#8-설계-결정-사항)). 이 문서는 그
모양을 바꾸지 않는다. 바꾸는 것은 두 가지다 — 단계 사이에 값을 넘기는 참조를 **틀리면 실패하는** 문법으로 만들고,
"앞 단계가 실패해도 이 단계는 돈다" 는 단 하나의 제어 흐름을 더한다. 분기 · 반복 · 병렬은 routine 이 아니라 그것을
할 줄 아는 도구에게 맡기고, 그 경로를 모델이 찾을 수 있게 한다. 그 도구가 일을 떼어 내 즉시 반환하는 백그라운드 호출은
단계로 받지 않는다.

---

## 1. 무엇이 문제인가

| # | 현재 | 결과 |
|---|------|------|
| P1 | 풀리지 않은 참조는 **원문 그대로** 남는다. `resolveTemplateString` 이 `stepOutputs.getOrDefault(index, matcher.group(0))` 로 치환한다 | `$step.5.result` 오타 · 범위 밖 · 자기 자신 · 뒤 단계 참조가 Slack 메시지나 명령 인자에 문자 그대로 실려 **성공한다** |
| P2 | 성공했지만 stdout 이 없는 단계는 `stepOutputs` 에 들어가지 않는다(`ifPresent`) | 그 단계를 가리키는 참조도 P1 과 같이 원문으로 남는다 |
| P3 | 참조는 0-based **인덱스**뿐이다. `RoutineStep.id` 는 로그용이다 | 모델이 단계를 하나 끼워 넣으면 뒤의 `$step.N` 이 전부 어긋난다. 어긋나도 P1 때문에 조용하다 |
| P4 | 참조는 stdout **전체**다 | 도구 결과는 대개 JSON 인데 필드 하나를 꺼낼 수 없다. 모델은 꺼내려고 중간 단계를 끼운다 |
| P5 | `tool_params` 가 JSON 인지는 **발화 때** 처음 본다(`buildToolInput`) | 깨진 작업이 등록에 성공하고 매 발화마다 실패한다 |
| P6 | 한 단계가 실패하면 즉시 중단한다 | "점검 → 결과와 상관없이 보고" 같은 흔한 모양을 표현할 수 없다. 보고 단계가 가장 필요한 순간(점검 실패)에 돌지 않는다 |
| P7 | 분기 · 반복이 필요하면 판단하는 도구를 한 단계로 넣으라는 것이 D1 의 답이지만, `schedule_task` 의 설명은 그것을 말하지 않는다 | 모델이 단계를 잘게 쪼개 흉내 내거나 포기한다 |
| P8 | 작업을 떼어 내고 즉시 반환하는 호출(백그라운드 `WorkflowJs` · `Workflow` · `Task` · `Bash`)을 단계로 받는다 | 단계는 "시작했다" 로 `SUCCESS` 가 되고, 실제 일은 인터럽트 · 드레인 · 쿼터 정지 · 이력의 바깥에서 돈다. 뒤 단계의 `$step.N.result` 는 결과가 아니라 시작 메시지다 |

P1 · P2 · P8 이 가장 나쁘다. 실패가 아니라 **틀린 성공**이고, 이력에는 `SUCCESS` 로 남는다.

## 2. 목표와 비목표

**목표**

- 참조가 가리키는 값이 없으면 그 단계는 도구를 부르지 않고 실패한다. 정적으로 알 수 있는 것은 등록 때 거부한다
- 단계를 이름(id)으로 가리키고, JSON 결과의 필드 하나를 꺼낼 수 있다
- 단계 하나가 자기 실패를 견딜 수 있다고 선언할 수 있다. 단, **없는 입력으로 도는 단계는 여전히 없다**
- 분기 · 반복 · 병렬이 필요한 모델이 그 일을 할 도구를 단계로 넣는다
- 일을 떼어 내는 호출은 단계가 되지 못한다. 가능하면 등록 때, 늦어도 도구를 부르기 전에 거부한다

**비목표**

- 병렬 그룹, 조건식(`skipIf`), 반복, routine 안의 변수 대입 — §8 R5 · R6
- 실행 의미의 변경 — 순차 실행, 단계 경계 인터럽트 게이트, 재시도 판정(D12), 중단(D13), 쿼터 처리는 그대로다

---

## 3. 참조 문법

### 3.1 두 형태

| 형태 | 예 | 뜻 |
|------|----|----|
| 맨 형태 | `$step.0.result` · `$step.fetch.result` | 그 단계의 stdout 전체(문자열) |
| 중괄호 형태 | `${step.fetch.result.items[0].name}` · `${step.fetch.result["x.y"]}` | stdout 을 JSON 으로 읽고 경로를 따라간 값 |

- **ref** 는 인덱스(`[0-9]+`) 또는 id(`[A-Za-z_][A-Za-z0-9_-]*`)다. 숫자만으로 된 id 는 등록 때 거부한다 — 인덱스와 구분할 수 없다
- **경로는 중괄호 형태에만 있다.** 맨 형태 뒤의 `.word` 는 경로가 아니라 본문이다. `"결과: $step.0.result.완료"` 가 지금과
  똑같이 읽힌다(§8 R2)
- 경로 문법은 `.name` · `[정수]` · `["임의 키"]` 셋이다. 파싱한 JSON 트리를 세그먼트마다 직접 따라간다 — 어느 세그먼트에서
  멈췄는지를 오류 메시지에 그대로 싣기 위해서다
- `$step.` 이나 `${step.` 으로 시작하는 모든 자리는 참조로 읽혀야 한다. `$step.0.reslt` 처럼 읽히지 않는 자리는 본문이 아니라
  **오류**다(§3.3) — 원문으로 남기던 것이 P1 이었다

### 3.2 무엇으로 치환되는가

치환은 지금처럼 **파싱된 `tool_params` 맵의 문자열 값 안에서** 일어난다.

| 경우 | 결과 |
|------|------|
| 문자열 값 안에 참조가 섞여 있다 | 문자열 이어 붙이기. 경로 끝 값이 문자열이면 그대로, 그 밖(수 · 불리언 · `null` · 객체 · 배열)이면 압축 JSON 텍스트 |
| 문자열 값 **전체가** 중괄호 참조 하나다 (`"count": "${step.a.result.total}"`) | 경로 끝의 **JSON 값 그대로** — `3` 은 수로, 객체는 객체로 들어간다 |
| 성공했지만 stdout 이 없는 단계를 맨 형태로 가리킨다 | 빈 문자열(P2). 단계는 성공했고 참조는 정적으로 옳다 |

전체 일치일 때만 타입을 보존하는 이유는 §8 R3.

### 3.3 참조가 풀리지 않으면

| 원인 | 등록 때 | 발화 때 |
|------|--------|--------|
| 없는 id, 자기 자신, 뒤 단계, 범위 밖 인덱스 | **거부** | 그 단계 실패 |
| 형식 오류 — 경로 문법, 또는 참조로 읽히지 않는 `$step.` · `${step.` | **거부** | 그 단계 실패 |
| 가리킨 단계가 실패했다(§4 의 견딘 실패) | — | 그 단계 실패 |
| 경로를 썼는데 stdout 이 JSON 이 아니거나, 경로 끝에 값이 없다 | — | 그 단계 실패 |

발화 때의 실패는 **도구를 부르기 전에** 나고, **재시도하지 않는다.** 같은 입력으로는 같은 답이 나온다 — 런타임이 늦게
등록되는 경우처럼 기다리면 달라지는 실패가 아니다([§5.4](llm-scheduling-agent.md#54-재시도와-타임아웃) 의 "도구를 찾기
전 실패" 와 다른 칸이다). `StepResult` 의 `errorMessage` 는 `"Unresolved reference ${step.fetch.result.items[0]}: ..."`
처럼 참조 원문과 이유를 싣는다.

발화 때 검사가 남는 이유는 둘이다. 등록 검사(§5) 이전에 저장된 정의가 있고, 값에 기대는 실패(JSON 아님, 경로 끝 없음,
가리킨 단계의 실패)는 발화 전에는 알 수 없다.

### 3.4 `_steps` 는 그대로 둔다

`buildToolInput` 은 지금 `_steps`(인덱스 → stdout 맵)를 매 입력에 싣는다. 이 키는 **바꾸지도 넓히지도 않는다** — id
키를 더하지 않는다. `additionalProperties: false` 를 선언한 도구(`WorkflowJs` 가 그렇다)는 이 키를 받을 이유가 없고,
routine 단계에는 지금 스키마 게이트가 없어서 무사할 뿐이다([§5.2](llm-scheduling-agent.md#52-실행-알고리즘)). 넓히면
그 빚이 커진다. 없애는 것은 §9 의 일이다.

---

## 4. `continue_on_failure`

### 4.1 무엇을 하는가

단계에 `continue_on_failure: true`(기본 `false`)를 두면, 그 단계가 **실패**로 끝났을 때 실행을 끝내지 않고 다음 단계로
간다. `StepFailedEvent` 는 평소대로 나간다.

[§5.2](llm-scheduling-agent.md#52-실행-알고리즘) 는 "이어서 도는 선택지는 없다 — 다음 단계의 입력이 방금 실패한 단계의
출력이므로" 라고 적었다. 그 근거는 그대로 유지된다. 실패한 단계를 참조하는 뒤 단계는 §3.3 에 따라 **도구를 부르지 않고
실패**하므로, 없는 입력으로 도는 단계는 여전히 없다. 달라지는 것은 실패한 단계에 **기대지 않는** 단계가 돈다는 것뿐이다.

### 4.2 견디지 않는 것

| 끝 | `continue_on_failure` 가 있어도 |
|----|-------------------------------|
| 중단(halt, D13) | 실행을 `halted` 로 끝낸다. 도구가 "이 실행 안에서는 끝나지 않는다" 고 말한 것이지 실패가 아니다 |
| 인터럽트 | 실행을 `cancelled` 로 끝낸다. 사람이 멈춘 것이다 |
| 쿼터 정지(`QUOTA_STOP_PREFIX`) | 실행을 `failure` 로 끝낸다. 다음 단계가 포크나 스킬이면 같은 이유로 또 멈추고, 쿼터를 넘긴 채 일을 더 한다 |
| timeout 으로 끝나 결과를 모름(`outcomeUnknown`) | **견딘다.** 그 표시는 단계와 이력에 그대로 남는다 |

### 4.3 결과와 이력 — `PARTIAL` 을 재사용하지 않는다

`ScheduledTaskExecutionHistory.Status.PARTIAL` 은 이미 있고, 뜻은 **"한 단계 이상 성공한 뒤 고장 난 단계에서 멈췄다"**
이다(`fromRoutineResult`). 운영자가 이 상태에서 읽는 것은 "뒤 단계는 돌지 않았다" 다. 견딘 실패로 끝까지 간 실행을
여기에 넣으면 "보고는 나갔는가" 에 대한 답이 사라진다.

그래서 셋을 더한다.

| 자리 | 추가 |
|------|------|
| `RoutineResult` | `degraded(taskId, stepResults, startedAt, completedAt)` 팩토리와 `isDegraded()`. `isSuccess()` 는 **거짓** — 단계 하나가 요청받은 일을 하지 않았다 |
| `ScheduledTaskExecutionHistory.Status` | `DEGRADED`. 판정 순서는 `SUCCESS` → `HALTED` → `CANCELLED` → **`DEGRADED`** → `PARTIAL` → `FAILURE` |
| 이벤트 | 새 이벤트를 만들지 않고 **`TaskFailedEvent`** 를 낸다. 리스너는 `result.isDegraded()` 로 가른다(§8 R7) |

`errorMessage` 는 견딘 실패 가운데 첫 번째의 메시지에 `"(+N more)"` 를 붙인다. enum 이름으로 상태를 저장하는 영속
저장소는 `DEGRADED` 를 받아들여야 한다(`HALTED` 때와 같은 의무).

---

## 5. 등록 때 검사

### 5.1 어디서

`ScheduledTaskManager.register` 가 cron 검사(`validateCronExpression`) 옆에서 `RoutineValidator.validate(routine)` 를
부른다. 도구 경로(`schedule_task`)와 프로그래매틱 API 가 같은 문을 지난다.

`ScheduledTask` 생성자나 `RoutineStep` 빌더에 두지 **않는다.** 저장소가 옛 정의를 디코드할 때도 그 생성자를 지나는데, 새
규칙에 어긋나는 옛 정의 하나가 기동 시 재등록(`rehydrate`)을 통째로 깨뜨리면 안 된다. 옛 정의는 발화 때 검사(§3.3)가
단계 단위로 실패시킨다.

### 5.2 무엇을

- `tool_params` 가 JSON 객체다(P5)
- id 가 서로 다르고, 숫자만으로 되어 있지 않다
- 모든 참조가 자기보다 **앞** 단계를 가리키고, 중괄호 형태의 경로 문법이 옳다
- 도구를 찾을 수 있으면, 그 입력으로 일을 떼어 내지 않는다(§6.3)
- 어긋나면 `IllegalArgumentException` 으로 거부한다. 메시지는 단계 인덱스(id 가 있으면 id)와 참조 원문을 싣는다 —
  모델이 그 메시지를 읽고 고쳐 다시 부른다

---

## 6. 분기 · 반복 · 병렬 — 할 줄 아는 도구를 단계로

### 6.1 이미 되는 것

routine 단계의 `tool` 은 런타임에 등록된 어떤 도구든 될 수 있다. 예약 실행의 도구 컨텍스트는 `AGENT_RUNTIME_ID` 를
싣고([§3.3](llm-scheduling-agent.md#33-그래서-승인-체인은-어떻게-되는가)), `WorkflowJs` 는 그것만 있으면 돈다. 스크립트는
`tool_params.script` 에 인라인으로 들어가 작업 정의와 함께 영속되므로, 등록 때 굳힌다는 D1 과도 맞는다. 스크립트가 부르는
서브에이전트 정의의 드리프트는 D4 와 같이 핀하지 않는다.

### 6.2 바꾸는 것 — 설명 한 단락

`ScheduleTaskTool` 의 설명에 다음 취지를 더한다.

> routine 은 순서대로만 돈다. 분기 · 반복 · 병렬이 필요하면 그것을 할 수 있는 도구(워크플로 · 코드 실행 도구가 있다면
> 그것)를 **단계 하나**로 넣어라. 그런 단계는 오래 걸리므로 `timeout_ms` 를 넉넉히 줘라. 백그라운드 호출은 거부된다.

설명은 안내일 뿐이다. 백그라운드 호출을 막는 것은 §6.3 의 강제다.

`WorkflowJs` 라는 이름은 적지 않는다. `aimon-core` 는 `aimon-graaljs` 를 모르고, 그 도구가 없는 런타임도 있다.

### 6.3 일을 떼어 내는 호출은 단계가 되지 못한다

**무엇이 그런가.** 네 도구가 입력에 따라 일을 떼어 내고 즉시 반환한다.

| 도구 | 그렇게 만드는 입력 |
|------|------------------|
| `WorkflowJs` (`aimon-graaljs`) | `mode: "background"` |
| `Workflow` | `mode: "background"` |
| `Task` | `run_in_background: true` |
| `Bash` | `run_in_background: true` |

단계로 받으면 P8 이 된다. 실행 경계(`ScheduledTaskManager.interrupt` · `cancel`, 노드 드레인, 쿼터 정지)는 떼어 낸 일에
닿지 않고, 세션 없는 실행이라 결과가 돌아올 곳도 없다.

**선언 — `Tool.detachesWork(ToolInput)`.**

```java
/**
 * Whether calling this tool with the given input hands the work off and returns before it is done.
 * A routine refuses such a call: its step would be recorded as done while the work runs outside the run's
 * interrupt, drain, quota and history.
 */
default boolean detachesWork(ToolInput input) {
    return false;
}
```

네 도구가 각자 오버라이드한다. 코어는 도구 이름을 모르고, `WorkflowJs` 는 코어에 의존하는 쪽이라 이 메서드를 구현할 수
있다. 다른 선언(`SideEffectLevel` · `IdempotencyBehavior` · `InterruptBehavior` · `ConcurrencyBehavior`)과 달리 **입력을
받는다** — 백그라운드는 도구의 성질이 아니라 호출마다의 선택이기 때문이다. 같은 이유로 `ToolDescriptor` 에 싣지 않는다.
descriptor 는 입력 없이 만든 정적 스냅샷이다.

**강제 — 두 자리.**

| 자리 | 판정 | 어긋나면 |
|------|------|---------|
| `ScheduledTaskManager.register` (§5) | bound runtime 의 레지스트리에서 도구를 찾아, 파싱한 `tool_params` 로 `detachesWork` | 등록 거부. 메시지가 단계와 이유를 싣고, 모델이 foreground 로 고쳐 다시 부른다 |
| `RoutineExecutor` — 도구 해결 뒤, 호출 전 | 템플릿을 치환한 **뒤의** 입력으로 `detachesWork` | 도구를 부르지 않고 단계 실패, 재시도 없음. `continue_on_failure` 의 대상이다 — 일반 실패와 같다 |

등록 때 판정은 최선 노력이다. bound runtime 이 아직 없거나(`validateBoundRuntime(false)`), 도구가 아직 등록되지 않았거나,
값이 템플릿으로 발화 때 정해지면 등록은 통과하고 발화 때 판정이 잡는다. 발화 때 판정이 **유일하게 빠짐없는** 자리이고,
등록 때 판정은 그것을 앞당기는 장치다.

거부이지 변환이 아니다. 백그라운드 요청을 조용히 foreground 로 돌리면 등록된 정의와 다르게 돌고, 기본 timeout 에
걸려 `outcomeUnknown` 으로 끝나기 쉽다(R12).

**선언이 빠진 도구.** 백그라운드 입력을 갖고도 `detachesWork` 를 오버라이드하지 않은 새 도구는 이 강제를 빠져나간다.
`BuiltInToolSchemaArchitectureTest` 가 `at.aimon.core.tools` 의 모든 도구를 만들어, 입력 스키마에 `run_in_background` 가
있거나 `mode` 의 `enum` 에 `background` 가 있으면 그 입력으로 `detachesWork` 를 **불러 보고** `true` 인지 본다. 오버라이드
여부가 아니라 답을 보므로, 엉뚱한 키를 읽는 오버라이드도 걸린다. 그래도 이름에 기대는 휴리스틱이고, 그 패키지 밖의 도구
(`aimon-graaljs` 의 `WorkflowJs`)는 자기 테스트가 지킨다 — §9.1.

`Tool.detachesWork` 는 던지지 않아야 한다. 도구가 읽지 못할 입력은 어차피 거부될 입력이므로 `false` 를 답한다. 그래도
던지면 등록 때는 "답 없음"(통과), 발화 때는 "떼어 낸다"(거부)로 읽는다 — 발화 때가 마지막 자리이고, 끝나지 않은 일을 끝났다고
적지 않는 쪽으로 기운다.

`timeout` 기본값(5분)은 서브에이전트를 부르는 워크플로에 짧다. 넘기면 timeout 으로 끝나 `outcomeUnknown` 이 된다. 기본값을
도구별로 바꾸지 않고 설명(§6.2)으로 안내한다 — 단계 기본값을 도구 이름에 따라 다르게 두면 routine 이 읽은 그대로 돌지
않는다.

---

## 7. 호환성

| 바뀌는 것 | 전 | 후 |
|-----------|----|----|
| 풀리지 않는 참조 | 원문 그대로 실려 성공 | 단계 실패(옛 정의) · 등록 거부(새 정의) |
| `$step.<id>.result` | 원문 그대로 | id 의 stdout |
| 깨진 `tool_params` JSON | 등록 성공, 매 발화 실패 | 등록 거부 |
| `RoutineStep` | — | `continueOnFailure` 필드, 기본 `false` |
| 이력 상태 | 다섯 | `DEGRADED` 추가 |
| 백그라운드 호출 단계 | 시작 메시지로 성공 | 등록 거부(판정할 수 있을 때) · 단계 실패 |
| `Tool` | — | `detachesWork(ToolInput)`, 기본 `false`. 네 도구가 오버라이드 |

옛 정의 가운데 첫째 줄에 걸리는 것은 **지금 이미 틀린 값을 내보내고 있는** 작업이다. 그것이 실패로 드러나는 것이 이
변경의 목적이다.

영속: `ScheduledTaskDocumentCodec` 은 `continueOnFailure` 를 `false` 일 때 쓰지 않고, 없으면 `false` 로 읽는다. 옛 문서가
그대로 읽히고, 이 필드를 쓰지 않는 작업의 문서는 바이트 단위로 같다. `AbstractScheduledTaskRepositoryContractTest` 에
그 왕복을 더한다.

`schedule_task` 스키마: 단계에 `continue_on_failure`(boolean)를 더하고, `id` 설명을 "참조 이름" 으로, `tool_params` 설명에
id 참조와 중괄호 경로를 적는다.

---

## 8. 설계 결정

| # | 쟁점 | 결정 | 기각한 대안 |
|---|------|------|------------|
| R1 | 풀리지 않는 참조 | 단계 실패, 재시도 없음. 정적으로 알 수 있는 것은 등록 거부 | **원문 유지(현행)** — 틀린 성공. **빈 문자열로 치환** — 원문보다 덜 눈에 띌 뿐 같은 틀린 성공 |
| R2 | 경로를 어디에 허용하는가 | 중괄호 형태에만 | **맨 형태에도** (`$step.0.result.items`) — `"…$step.0.result.완료"` 같은 본문이 경로로 읽혀, 지금 성공하는 작업이 실패로 바뀐다. 끝을 정할 구분자가 없다 |
| R3 | 치환 값의 타입 | 문자열 값 전체가 참조 하나일 때만 JSON 타입 보존, 나머지는 문자열 | **언제나 문자열** — `getInteger` 를 쓰는 도구의 정수 파라미터를 채울 수 없다. **`tool_params` 텍스트 단계에서 치환** — 따옴표 이스케이프를 작성자가 맞춰야 하고, 결과가 JSON 이 아니게 될 수 있다 |
| R4 | 경로 문법 | `.name` · `[n]` · `["key"]`, 트리를 직접 따라간다 | **JSON Pointer 그대로**(`/items/0/name`) — 모델이 덜 익숙하다. **JSONPath** — 필터 · 와일드카드는 이 용도에 넘치고 의존성이 는다 |
| R5 | 조건식 | 두지 않는다 | **`skipIf: "<expr>"`** — 식 언어 하나를 새로 정의하고 검증해야 한다. 같은 일을 `WorkflowJs` 가 이미 진짜 언어로 한다 |
| R6 | 병렬 | 두지 않는다 | **병렬 그룹** — 단계 경계 인터럽트 게이트, `RunQuota`, 재시도 판정, "단계 결과 = 시도한 것" 불변식이 모두 한 번에 한 단계를 전제한다. 얻는 것은 지연 시간인데, 예약 작업에서는 대개 중요하지 않다 |
| R7 | 견딘 실패로 끝난 실행의 이벤트 | `TaskFailedEvent` 에 `isDegraded()` 결과를 싣는다 | **`TaskCompletedEvent`** — "모든 단계 성공" 으로 문서화되어 있어 리스너가 성공으로 읽는다. **새 `TaskDegradedEvent`** — 실패에 경보를 거는 기존 리스너가 조용히 놓친다. 놓치는 쪽보다 한 번 더 울리는 쪽이 낫다 |
| R8 | 견딘 실패의 이력 상태 | 새 `DEGRADED` | **`PARTIAL` 재사용** — "뒤 단계가 돌지 않았다" 는 기존 뜻과 섞인다(§4.3) |
| R9 | 등록 검사의 자리 | `ScheduledTaskManager.register` | **값 객체 생성자** — 옛 정의 디코드가 던져 `rehydrate` 를 깨뜨린다. **`ScheduleTaskRequest` 파싱** — 프로그래매틱 API 가 지나지 않는다 |
| R10 | id 참조의 키 공간 | 인덱스와 id 를 같은 자리에서 받고, 숫자 id 를 금지 | **`$id.fetch.result` 같은 별도 접두사** — 같은 개념에 두 문법. 숫자 id 금지가 더 작다 |
| R11 | 일을 떼어 내는 호출을 어떻게 막는가 | 도구가 `detachesWork(ToolInput)` 로 선언하고, 등록과 발화 때 프레임워크가 판정한다(§6.3) | **`WorkflowJs` 만 막기** — 같은 문제의 도구가 넷이다. **컨텍스트 키 + 도구의 자체 거부**(스킬 가드의 `HookRegistryAccess.backgroundRefusal` 처럼) — 강제가 도구마다 흩어져 확인을 빠뜨린 도구가 조용히 새고, 등록 때 거부할 수 없다. **`ScheduledTaskPolicy` 기본 정책** — 호스트가 바꿀 수 있는 정책이 아니라 실행 모델의 불변식이고, 정책이 도구 이름과 파라미터 이름을 알아야 한다 |
| R12 | 막을 때 거부하는가 바꾸는가 | 거부 | **foreground 로 변환** — 등록된 정의와 다르게 돌고, 기본 timeout 에 걸려 `outcomeUnknown` 이 되기 쉽다. 작성자는 그 변환을 본 적이 없다 |

---

## 9. 남은 것 · 하지 말 것

### 9.1 남은 것

| 항목 | 내용 |
|------|------|
| 선언이 빠진 백그라운드 도구 | §6.3 의 아키텍처 테스트는 파라미터 이름에 기댄다. MCP 도구처럼 이름이 다른 비동기 도구는 잡지 못한다. MCP 쪽은 `McpToolTraits` 에 신호가 생기면 그때 잇는다 |
| 세션 없는 다른 실행 | 스킬 포크 · 서브에이전트 포크 · rewake 리플레이도 떼어 낸 일의 결과를 받을 세션이 없다. 이 설계는 routine 만 막는다. 같은 선언을 그 경로에서 읽을지는 각 경로의 결과 전달 모델을 본 뒤 정한다 |
| `_steps` 제거 | 쓰는 도구가 있는지 확인한 뒤 없앤다(§3.4). routine 단계에 스키마 게이트가 생기면([`tool-call-dispatcher.md`](../tool/tool-call-dispatcher.md)) 그 전에 없애야 한다 |
| 병렬 · 조건 재검토 조건 | `WorkflowJs` 단계로 풀 수 없는 실제 요구가 나오면. 그때도 R6 의 네 전제를 먼저 다시 정한다 |

### 9.2 하지 말 것

- **풀리지 않는 참조를 어떤 값으로든 채우지 말 것.** 원문 · 빈 문자열 · `null` 모두 틀린 성공이다(R1)
- **맨 형태 뒤에 경로를 붙이지 말 것.** 본문과 구분할 끝이 없다(R2)
- **`continue_on_failure` 가 중단 · 인터럽트 · 쿼터 정지를 견디게 하지 말 것**(§4.2)
- **`PARTIAL` 의 뜻을 넓히지 말 것.** "멈췄다" 와 "끝까지 갔다" 는 운영자에게 다른 답이다(R8)
- **routine 에 식 언어를 들이지 말 것.** 들이는 순간 워크플로 엔진을 하나 더 만드는 길에 선다(R5)
- **코어의 설명 · 검사에서 `WorkflowJs` 를 이름으로 부르지 말 것.** 모듈 방향이 거꾸로 선다(§6.2)
- **새 검사를 값 객체 생성자에 두지 말 것.** 옛 정의가 기동을 깨뜨린다(R9)
- **떼어 낸 일을 단계 성공으로 기록하지 말 것.** 시작은 완료가 아니다(R11)
- **`detachesWork` 판정을 치환 전 입력으로 하지 말 것.** 발화 때 판정은 실제로 도구에 들어갈 입력을 본다(§6.3)
- **도구를 감싸는 래퍼가 `detachesWork` 를 빠뜨리지 말 것.** 기본값 `false` 가 백그라운드 호출을 통과시킨다. 감싸는 쪽은
  위임한다
- **백그라운드 요청을 foreground 로 바꿔 돌리지 말 것**(R12)

---

## 부록. 참조 파일 지도

| 절 | 파일 |
|----|------|
| §3 | `modules/aimon-core/src/main/java/at/aimon/core/scheduling/RoutineReferences.java` — 두 형태의 파싱, 치환, 경로 따라가기 |
| §3.3 · §4 · §6.3 | `RoutineExecutor.java` — `prepareInput`(치환 · `_steps` · `detachesWork`), `RunOutputs`(참조 해석), `StepRefusedException`, `degraded` |
| §5 | `modules/aimon-core/src/main/java/at/aimon/core/scheduling/RoutineValidator.java` |
| 테스트 | `RoutineExecutorStepCompositionTest`, `RoutineValidatorTest`, `BuiltInToolSchemaArchitectureTest#backgroundModesAreDeclaredAsDetaching` |
| §3.4 · §6 | `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/GraalJsWorkflowTool.java` — 입력 스키마(`additionalProperties: false`), `mode`, `AGENT_RUNTIME_ID` 요구 |
| §4.2 | `RoutineExecutor.java` — `QUOTA_STOP_PREFIX`, `cancelled` · `halted` 분기 |
| §4.3 | `modules/aimon-core/src/main/java/at/aimon/core/scheduling/RoutineResult.java`, `ScheduledTaskExecutionHistory.java`(`fromRoutineResult`, `Status`) |
| §5 · §6.3 | `modules/aimon-core/src/main/java/at/aimon/core/scheduling/ScheduledTaskManager.java` — `register`, `validateCronExpression`, `validateBoundRuntime` |
| §6.3 | `modules/aimon-core/src/main/java/at/aimon/core/agent/tool/Tool.java`(선언 자리), `ToolDescriptor.java`(싣지 않는 이유), `RoutineExecutor.java`(재시도 판정이 descriptor 를 읽는 자리) |
| §6.3 | 네 도구 — `modules/aimon-core/src/main/java/at/aimon/core/tools/workflow/WorkflowTool.java`, `tools/task/TaskTool.java`, `tools/bash/BashTool.java`, `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/GraalJsWorkflowTool.java` |
| §8 R11 | `modules/aimon-core/src/main/java/at/aimon/core/tools/HookRegistryAccess.java` — 컨텍스트 기반 자체 거부의 선례 |
| §6.2 · §7 | `modules/aimon-core/src/main/java/at/aimon/core/tools/scheduling/ScheduleTaskTool.java`(설명 · 스키마), `ScheduleTaskRequest.java`(파싱) |
| §7 | `modules/aimon-session-mongodb/src/main/java/at/aimon/session/mongodb/internal/ScheduledTaskDocumentCodec.java`, `modules/aimon-scheduling-testkit/src/main/java/at/aimon/scheduling/testkit/AbstractScheduledTaskRepositoryContractTest.java` |

## 관련 문서

- [`llm-scheduling-agent.md`](llm-scheduling-agent.md) — 스케줄 실행 전반. 이 설계가 구현되면 §5.2 · §5.3 · §5.5 · §9.1 을
  이 문서에 맞춰 고친다
- [`routine-interrupt.md`](routine-interrupt.md) — 인터럽트가 `continue_on_failure` 보다 앞서는 이유의 바탕
- [`../workflow/workflow.md`](../workflow/workflow.md) — 분기 · 반복 · 병렬을 맡는 쪽
- [`../tool/side-effect-axes.md`](../tool/side-effect-axes.md) — 재시도 판정의 축
