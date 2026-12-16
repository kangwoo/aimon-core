# 셧다운으로 끊긴 턴의 재개 (Turn Resume)

> Status: **IMPLEMENTED**
>
> 적용 대상: `aimon-core` — `agent.session.transcript`(`SessionOpenTurn` — 턴 토큰 · 옵션 · 중단 사유 · 실행 중 도구 호출), `agent.impl.orca`(사유와 실행 중 호출의 기록, 흔적 메우기, 재개 턴의 전제 확인), `agent.session`(`LiveSession.currentInterruptReason`),
> `agent.session.resume`(`TurnResumeLedger` SPI · `TurnResumeEntry` · `InMemoryTurnResumeLedger`), `agent` · `agent.definition`
> (`resume-on-restart`) · `aimon-session-routing` — `DefaultSessionRouter` · `LiveSessionCache`(셧다운 때 등록),
> `at.aimon.session.routing.resume`(`TurnResumer` · `TurnResumePolicy`), `metrics.SessionMetrics` · `aimon-session-{redis,postgres,mongodb}` —
> 공유 장부 · `aimon-session-testkit` — `AbstractTurnResumeLedgerContractTest` · `aimon-bootstrap` — `SessionSpec` 조립과 teardown ·
> `aimon-spring-boot-starter` — `aimon.session.turn-resume.*`.
>
> 남은 일은 [`backlog/turn-resume-open-items.md`](../../backlog/turn-resume-open-items.md) 가 정본이다.
> 관련 문서: [`turn-retry.md`](turn-retry.md)(되감기 지점 — 이 문서가 그 위에 얹는다),
> [`../agent-execution/interrupt.md`](../agent-execution/interrupt.md)(턴을 끊는 메커니즘), [`routing.md`](routing.md) §8.2 C · §8.4
> (셧다운과 드레인), [`idle-wake.md`](idle-wake.md)(라우터 클라이언트로 턴을 여는 선례), [`idempotency.md`](idempotency.md)

이 문서에서 **재개(resume)** 는 "셧다운이 끊은 세션 턴을, 그 흔적 위에서 새 턴으로 이어 하는 것" 만 뜻한다. 축출된 세션을 다시 여는
것(glossary 의 "세션 재오픈"), 서브에이전트 태스크의 `resume=<taskId>`, 스킬 승인 뒤의 `SUSPENDED` 턴 재개와는 다른 기능이다.

---

## 1. 문제

배포나 재시작으로 노드를 내리면 드레인 시한(`awaitIdle(grace)`) 안에 끝나지 못한 턴은 `closeGracefully` 가
`interrupt(SYSTEM_SHUTDOWN)` 으로 끊는다([`routing.md` §8.2 C](routing.md#82-종료--넷)). 흔적과 되감기 지점은 레코드에 남으므로
`retryLastTurn()` 으로 다시 돌릴 수는 있지만 그것을 부를 주체가 없다. IT 운영 에이전트의 턴은 길다 — 로그를 뒤지고, 명령을 돌리고,
결과를 기다린다. 배포 한 번에 그런 턴이 조용히 멈추고, 사용자가 돌아와 다시 시키기 전까지 아무 일도 일어나지 않는다.

필요한 것: **시스템이 끊은 턴은, 노드가 다시 뜨거나 다른 노드가 세션을 이어받을 때 이어서 돈다.**

**하지 않는 것** (이 단계):

- **사용자가 끊은 턴은 재개하지 않는다.** abort 인지 retry 인지 모호하다는 [`interrupt.md` §13](../agent-execution/interrupt.md#13-의도적으로-제외한-것)의
  근거는 그대로 맞다. 이 문서는 그 근거가 성립하지 않는 사유 — 의도를 가진 사람이 없는 `SYSTEM_SHUTDOWN` — 만 다룬다(§3)
- **크래시(kill -9, OOM, `terminationGracePeriod` 초과 SIGKILL)는 다루지 않는다.** 끊긴 순간에 장부에 적어 줄 주체가 없다.
  다음 단계다([backlog TR-1](../../backlog/turn-resume-open-items.md))
- **스케줄 루틴, 백그라운드 서브에이전트, 워크플로, 모니터는 이어지지 않는다.** 세션 턴이 아니고, 노드와 함께 죽는다. 재개 알림이
  그 사실을 모델에게 알린다(§4.1)
- **CLI 는 다루지 않는다.** 라우터를 거치지만 사용자가 같은 자리에서 `/retry` 할 수 있다. CLI 스택은 재개기를 만들지 않는다(§8.2)

---

## 2. 결정 요약

| # | 결정 | 근거 절 |
|---|------|--------|
| R1 | 재개 대상은 **`SYSTEM_SHUTDOWN` 으로 끊긴 세션 턴**뿐이다 | §3 |
| R2 | 재개는 **이어 하기** 다 — 흔적을 남긴 채 재개 알림을 입력으로 새 턴을 연다. 되감고 같은 요청을 다시 내지 않는다 | §4 |
| R3 | 완료되지 않은 턴은 되감기 지점과 따로 **`SessionOpenTurn`** 으로 기록한다 — 턴 토큰 · 옵션 · 중단 사유 · 실행 중인 도구 호출. V1 압축은 지점만 버리고 열린 턴은 남긴다 | §3.1, §3.2 |
| R4 | 흔적은 턴을 시작할 때 **메운다** — 실행 중이던 호출을 복원하고 답 없는 `tool_use` 에 "결과 불명" 을 단다 | §4.2 |
| R5 | 재개할 세션은 **`TurnResumeLedger`** 에 적는다. 적는 것은 라우터 — `closeGracefully` 가 남은 턴을 끊기 직전에 | §5 |
| R6 | 재개하는 것은 라우터 클라이언트인 **`TurnResumer`** 다. 기동 때와 주기적으로 장부를 훑어 롤링 배포에서는 피어가 이어받는다 | §6 |
| R7 | 재개 턴은 **조건부로 실행**된다 — 실행기가 턴 게이트 안에서 열린 턴의 토큰을 확인하고, 다르면 아무것도 하지 않는다 | §6.3 |
| R8 | 장부의 모든 변경은 **세대 토큰 조건부**다. claim 은 `dueAt` 을 미루는 것으로 표현한다 | §5.1, §6.2 |
| R9 | 재개 턴은 **원래 턴의 `SubmitOptions`**(열린 턴이 든다)로 돈다 | §6.4 |
| R10 | 재개는 **기본으로 켜진다** — 에이전트별 `resume-on-restart`(기본 `true`), 스택은 영속 장부가 주어지면 자동으로 동작 | §8 |

---

## 3. 무엇이 재개 대상인가

| 열린 턴의 중단 사유 | 재개 | 이유 |
|-----------------|------|------|
| `SYSTEM_SHUTDOWN` | **한다** | 끊은 것은 배포다. 사용자는 그 턴이 끝나기를 기다리고 있었다 |
| `USER_SIGINT`, `NOW_PRIORITY_INPUT` | 안 한다 | 사용자의 뜻이다. 재시도는 사용자가 고른다([`turn-retry.md` §1](turn-retry.md#1-흔적과-재시도)) |
| `BUDGET_EXCEEDED` | 안 한다 | 다시 돌면 같은 예산에 다시 걸린다 |
| `PARENT_CANCELLED`, `TASK_CANCELLED`, `SESSION_RELEASED` | 안 한다 | 누군가 그 일을 그만두라고 했다 |
| `LEASE_LOST` | 안 한다 | 다른 노드가 이미 그 세션을 쥐었다 |
| `HOLDER_LOST` | 안 한다 | 크래시 경로다(TR-1) |
| `UNKNOWN` | 안 한다 | 이 빌드가 모르는 사유다. 무엇이 끊었는지 모르면 재개할 근거가 없다 |
| 없음 | 장부와 리스로 판단(§6.2) | 턴이 아직 돌고 있거나, 셧다운이 끊었으나 `finally` 에 닿지 못하고 죽었다 |

### 3.1 열린 턴 — `SessionOpenTurn`

재개에 필요한 것은 "시작했지만 완료되지 않은 턴" 의 기록이다. 되감기 지점이 그것과 비슷해 보이지만 그 위에 얹지 않는다.

- **지점은 되감기의 주소다.** 지점의 모든 소비자(`rewindLastTurn`, `SessionRecord.rewind`, `SessionTranscript`)는 "있음 = 그 seq 로
  자를 수 있음" 으로 읽고, 코덱은 지점의 위치를 디코드 **전에** 검증한다. seq 없는 지점을 같은 필드에 쓰면 옛 빌드는 레코드 전체를
  열지 못하고(롤링 업그레이드 중 세션을 잃는다), 새 빌드의 되감기는 `truncateFrom(-1)` 을 부른다.
- **수명이 다르다.** in-place 압축(V1 쓰기 모드, 기본값)은 지점을 버린다 — 가리키던 항목이 사라지므로 맞다
  ([`turn-retry.md` §6.1](turn-retry.md#61-in-place-경로는-지점을-버린다)). 그러나 긴 운영 턴은 도중에 압축되기 쉽고, 그 턴이 끊겼다는
  사실은 압축과 무관하다.

그래서 **`SessionOpenTurn`**(`agent.session.transcript`, 영속 값이므로 `Session*`)을 따로 둔다. `SessionLogState` 의 별도 선택 필드이고,
코덱은 별도 JSON 필드 `openTurn` 으로 쓴다 — 옛 빌드는 모르는 필드를 무시한다.

| 필드 | 뜻 |
|------|----|
| `getTurnToken()` | `beginTurn` 이 만드는 무작위 문자열. **이 기록을 이 턴의 것으로 지목하는 이름**이다. seq 는 되감은 뒤 같은 자리에서 시작한 턴과 겹치고, 입력은 같은 말을 두 번 하면 겹친다 |
| `getSubmitOptions()` | 그 턴을 제출한 `SubmitOptions` — 재개 턴의 정체성(§6.4) |
| `getInterruptReason()` | 턴이 `INTERRUPTED` 로 끝날 때의 `CancellationSignal.getReason()`. 턴이 도는 동안은 비어 있다 |
| `getInFlightToolUses()` | 지금 실행 중인 iteration 의 도구 호출(§3.2) |

| 시점 | 열린 턴 | 지점 |
|------|---------|------|
| 턴 시작 (`beginTurn`) | 새로 만든다(토큰, 옵션) | 찍는다 |
| 턴 종료, `INTERRUPTED` 아님 (`endTurn`) | 지운다 | 지운다 |
| 턴 종료, `INTERRUPTED` | 사유를 적는다(`markInterrupted`) | 남긴다 |
| `replaceWith` (in-place 압축) | **남긴다** | 버린다 |
| `rewindLastTurn` / `retryLastTurn` 의 되감기 | 지운다 — 그 턴은 걷혔다 | 지운다 |

- **사유는 실행기의 `finally` 에서**, `saveSilently` 앞에서 적는다 — 지점을 지우는 자리와 같은 이유다([`turn-retry.md` §4](turn-retry.md#4-표시와-지우기)).
  셧다운 신호가 트립된 턴이 결과 없이 던지며 끝나도(`turnResult == null`) 지우지 않고 사유를 적는다 — 셧다운이 만든 예외로 재개를 잃지
  않게. 다른 사유의 던짐은 지금처럼 지운다.
- **사유 기록은 best-effort 다.** 셧다운은 인터럽트 뒤 최대 500ms 만 기다리고(`close()` 는 사실상 기다리지 않는다), 그 뒤의 `finally` 는
  체크포인트 메일박스가 닫힌 뒤에 돌 수 있다. 사유는 판단을 빠르게 하는 값이고, 재개의 주 경로는 장부 + 리스다(§6.2).
- 새 턴이 열린 턴을 덮으면 옛 턴의 사유는 사라진다. 옛 사유가 새 턴에 붙는 일은 없다.

### 3.2 실행 중인 도구 호출

실행기는 **도구를 먼저 실행하고**, 끝난 뒤에 assistant 메시지(`tool_use`)와 결과 메시지를 연달아 커밋한다 — 도구가 만든 산출물을
assistant 메시지에 붙여야 하기 때문이다. 그래서 프로세스가 도구 실행 중에 죽으면, 마지막 체크포인트에는 **이미 부수효과를 낸 그
iteration 이 통째로 없다.** 그 이력 위에서 이어 하면 모델은 그 일을 모르고 다시 한다 — 이어 하기(§4)를 고른 이유가 가장 필요한 경우에
무너진다.

커밋 순서를 바꾸는 대신 **실행 직전에 기록한다.**

| 시점 | 하는 일 |
|------|---------|
| `executeToolUses` 직전 | `TranscriptBuffer.markToolsInFlight(toolUses)` — 열린 턴에 적고 **dirty 를 알린다**(체크포인트가 뜬다) |
| assistant · 결과 메시지 커밋 직후 | `clearToolsInFlight()` — 지우고 **dirty 를 알린다** |

- 지우기도 알린다. 메일박스 writer 는 대기 표시를 내린 뒤 스냅샷을 뜨므로, 커밋과 지우기 사이에 뜬 스냅샷은 "메시지도 있고 실행 중
  기록도 있는" 상태를 영속한다. 지우기가 알리지 않으면 그 상태가 다음 LLM 호출이 끝날 때까지 남는다.
- 그래도 그 상태가 영속된 채 죽을 수 있으므로, 메우기(§4.2)는 이력에 이미 있는 `tool_use` id 를 건너뛴다.
- 체크포인트는 비동기다. 도구가 시작하기 전에 기록이 영속된다는 보장은 없고, 창을 **좁힐** 뿐이다.

## 4. 이어 하기 — 되감지 않는다

[`turn-retry.md`](turn-retry.md) 의 재시도는 흔적을 걷고 같은 요청을 다시 낸다. 사용자가 고른 재시도에는 맞지만 자동 재개에는 틀린다.
운영 에이전트의 도구는 부수효과를 가진다 — 서비스를 재시작하고, 설정을 바꾸고, 배포를 건다. 흔적을 걷으면 모델은 그 일을 이미 했다는
사실을 잃고 같은 일을 한 번 더 한다. 사람이 없는 자리에서 두 번 하는 것은 한 번 하다 멈춘 것보다 나쁘다.

그래서 재개는 흔적을 그대로 두고(§4.2 로 메운 뒤), 그 위에 **재개 알림**을 입력으로 새 턴을 연다.

### 4.1 재개 알림

```xml
<system-reminder key="turn-resume">
The previous turn was stopped by a server shutdown at 2026-12-16T09:12:03Z before it finished.
The messages and tool results above are what happened before the stop.
- A tool result marked "outcome unknown" or "interrupted by shutdown" may or may not have taken effect.
  Check the current state before repeating any action that changes something.
- Background commands, monitors and subagents started before the stop are no longer running.
- If an action needs approval and is refused, stop and report what is left instead of retrying.
Continue the request in the last user message before the stop. If that work is already complete, say so briefly.
Answer in the language the user wrote in.
</system-reminder>
```

- 본문은 고정 문자열이고 끼워 넣는 값은 항목의 `interruptedAt` 하나다. **외부 입력을 끼워 넣지 않는다.** 그리고 같은 항목에 대해
  언제나 같은 문자열이어야 한다 — 같은 멱등 키로 다른 입력을 내면 라우터가 충돌로 거절한다([`idempotency.md` §2](idempotency.md#2-매트릭스)).
- `SystemReminderFormatter.wrap("turn-resume", …)` 로 감싼다(깨우기의 `background-wake` 와 같은 모양). 원래 요청은 다시 싣지 않는다 —
  흔적 안에 있다.
- 재개 턴은 **평범한 턴**이다. 자기 지점을 찍고(입력은 재개 알림), 예산 · 훅 · 이벤트 · 인터럽트 · 쿼터를 그대로 탄다. 그 턴이 또
  셧다운에 끊기면 또 재개된다 — 연쇄 상한(§7)까지. 재개 턴이 시작된 뒤의 `retryLastTurn()` 은 재개 턴을 걷는다.

### 4.2 흔적 메우기

실행기는 **턴을 시작할 때**, 전사를 연 직후이자 새 턴의 지점과 열린 턴을 찍기 **전에** 이전 턴의 흔적을 본다. 메운 것은 앞 턴의 것이므로 새
지점 앞에 둔다 — 뒤에 두면 새 턴을 되감을 때 함께 걷혀 다시 짝이 깨진다.

1. **이전 열린 턴에 실행 중 호출이 남아 있으면**(§3.2) — 그 iteration 은 커밋되지 못했다. 이력에 아직 없는 id 의 호출만 골라
   assistant 메시지(텍스트 없음, 그 `ToolUse` 들)와 호출마다 오류 결과 하나씩을 담은 결과 메시지를 붙인다.
2. **이력의 마지막 메시지가 결과 없는 `tool_use` 를 가진 assistant 메시지이면** — 두 `addMessage` 사이의 짧은 창에서 죽었다. 결과
   메시지를 붙인다. 도구 결과는 한 메시지로 들어가므로 마지막 메시지만 보면 된다.

```
Outcome unknown — the process stopped while this tool call was running. It may or may not have taken effect.
```

실행 중 기록은 셧다운이 아닌 중단에서도 남을 수 있다 — 사용자가 도구 실행 중에 끊어 그 iteration 이 커밋되지 않으면, 재시도가
아닌 다음 턴은 그 호출들을 "결과 불명" 으로 복원해 받는다. 그 일이 실제로 벌어졌으므로 맞는 이력이다.

이것은 재개만의 문제가 아니다. 결과 없는 `tool_use` 로 LLM 을 부르면 공급자가 요청을 거절한다(Anthropic · OpenAI 모두 짝을 요구한다)
— 오늘도 그런 세션에 사용자가 다음 말을 걸면 같은 거절을 받는다. 그래서 메우기는 **모든 턴**에서 한다. 메울 것이 없으면 아무것도 하지
않는다.

### 4.3 셧다운이 실행 중에 끊은 도구

`finally` 에 닿는 정상 셧다운에서, 시작하지 못한 호출은 `INTERRUPTED_TOOL_SKIP_MESSAGE` 를 받지만 **실행 중이던 호출**은 스레드
인터럽트를 받고 그 도구의 평범한 오류(`Command failed: …`, 부분 출력)를 돌려준다. 모델은 그것을 확정된 실패로 읽고 다시 건다. 원격
쪽(k8s, 클라우드 API)은 클라이언트가 죽어도 계속 진행되므로 결과는 이중 실행이다.

그래서 결과를 커밋할 때 턴의 신호가 `SYSTEM_SHUTDOWN` 으로 트립되어 있으면, skip 메시지가 아닌 결과마다 머리말을 붙인다.

```
[Interrupted by server shutdown while running — the outcome is uncertain; verify before retrying]
```

---

## 5. 장부 — `TurnResumeLedger`

### 5.1 SPI

재개할 세션을 찾으려고 기동 때 레코드를 모두 훑는 것은 세션 수에 비례하는 전체 스캔이고, 인박스는 세션을 나열할 수 없다. 그래서 끊는
순간 적는 작은 장부를 둔다. 멀티 인스턴스 규칙대로 SPI 뒤에 두고, `WakeLedger` 와 같은 이유로 `aimon-core` 의
`at.aimon.core.agent.session.resume` 에 둔다 — 공유 구현을 내는 백엔드 모듈은 라우팅 모듈에 의존하지 않는다.

```java
public interface TurnResumeLedger {
    /** 항목을 적는다. 같은 세션의 항목이 있으면 바꾼다 — 더 나중의 셧다운이 이긴다. */
    void register(TurnResumeEntry entry);

    /** dueAt <= now 인 항목, dueAt 오름차순, 최대 limit 개. 읽기만 한다 — dueAt 하나에 대한 범위 질의. */
    List<TurnResumeEntry> findDue(Instant now, int limit);

    /**
     * 있는 항목을 원자적으로 바꾼다. 없으면 아무것도 하지 않고 빈 값을 돌려준다 — 만들지 않는다.
     * 함수가 null 을 돌려주면 지운다. 함수는 경합 때 여러 번 불릴 수 있으므로 부수효과가 없어야 한다.
     */
    Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change);

    /** 조건 없이 지운다. 세션 삭제에만 쓴다. */
    void remove(SessionId sessionId);
}
```

`TurnResumeEntry`(불변, 빌더):

| 필드 | 뜻 |
|------|----|
| `sessionId` | 세션 |
| `generation` | `register` 할 때 만드는 무작위 문자열. 재개기의 모든 변경은 이것이 같을 때만 적용한다(§6.2) |
| `agentRef`, `contextDiscriminator` | 끊긴 턴이 돌던 런타임. 레코드는 discriminator 를 들지 않으므로 여기서 나른다 |
| `reason` | 끊은 사유 (이 단계는 언제나 `SYSTEM_SHUTDOWN`) |
| `interruptedAt` | 끊은 시각. 나이 상한, 재개 알림, 멱등 키의 재료 |
| `interruptedBy` | 끊은 노드 id. 관측용 |
| `attempts` | 재개 제출을 시도한 횟수 |
| `state` | `PENDING`(재개를 기다림) · `SUBMITTED`(재개 턴을 냈고 결과를 기다림). 이 빌드가 모르는 상태는 `SUBMITTED` 로 읽는다 — 다시 내지 않고 나이 상한에서 지워지는 쪽이 안전하고, 항목 하나가 `findDue` 전체를 막지 않는다 |
| `dueAt` | 다음에 볼 시각. **claim 도 이것으로 표현한다**(visibility timeout) |

**claim 을 따로 두지 않는 이유.** claim 을 별도 필드로 두면 `findDue` 가 "due 이고 claim 이 없거나 만료" 라는 두 조건 질의가 되어 색인
하나로 답할 수 없고, claim 중인 항목이 `limit` 칸을 차지한다. 그래서 claim 은 `dueAt = now + claimTtl` 로 미루는 `update` 다 — 그동안
다른 노드의 `findDue` 에 보이지 않고, 처리하던 노드가 죽으면 시한 뒤 다시 보인다.

**세대가 필요한 이유.** 재개 턴이 또 셧다운에 끊기면, 라우터는 같은 세션에 새 항목을 적는다(`register` 는 바꾼다). 그다음 끊긴 재개
턴의 future 가 완료되어 재개기가 "끝났으니 지운다" 를 조건 없이 하면 **방금 적힌 항목**을 지운다. 그래서 재개기의 지우기 · 미루기는
`update(id, e -> generationOf(e) == mine ? … : e)` 이다. 조건 없는 `remove` 는 세션 삭제에만 쓴다.

**시계.** `dueAt` 은 그것을 쓴 노드의 시계로 적히고 다른 노드의 시계로 비교된다. 시계 차가 claim TTL 을 넘으면 claim 을 가로챌 수 있지만,
같은 시도는 같은 멱등 키를 쓰므로(§6.4) 가로챈 쪽의 제출은 진행 중인 턴에 붙거나 완료 캐시로 끝난다. 피해는 검증 비용 한 번이다.

| 공유 구현 | 저장 | 원자적 `update` | `findDue` 색인 | 정리 |
|-----------|------|-----------------|----------------|------|
| `RedisTurnResumeLedger` | 세션당 STRING(JSON) `{aimon:resume}:entry:<id>` + ZSET `{aimon:resume}:due` | 항목과 ZSET 을 한 Lua 로 CAS. 해시태그로 같은 슬롯에 둔다 | ZSET score = `dueAt` | 쓸 때마다 만료 1일 |
| `PostgresTurnResumeLedger` | `turn_resume_ledger` 테이블 (`V5__turn_resume_ledger.sql`) | `SELECT … FOR UPDATE` 후 쓴다. 없으면 아무것도 안 한다 | `due_at` 인덱스 | 만료가 없다. 나이 상한(`interruptedAt + maxAge`)을 넘긴 행은 재개기가 다음에 볼 때 지운다 |
| `MongoTurnResumeLedger` | `turn_resume_ledger` 컬렉션 | `version` 과 `generation` 필드 CAS — 지우고 다시 등록하면 version 이 1부터 다시 시작하므로 세대도 본다 | `dueAt` 인덱스 | `expiresAt` TTL 인덱스, 쓸 때마다 1일 |

계약은 `aimon-session-testkit` 의 `AbstractTurnResumeLedgerContractTest` 가 고정한다 — 원자성(여러 스레드의 `update` 가 셈을 잃지
않음), `update` 가 만들지 않음, `register` 가 바꿈, `findDue` 의 순서와 경계, null 반환이 지움.

### 5.2 적는 자리 — 라우터의 셧다운

`DefaultSessionRouter.closeGracefully` 가 시한 안에 비지 않았을 때, `shutdownForced.set(true)` 와 `interruptAllActiveSessions(SYSTEM_SHUTDOWN)`
**사이**에서 `turnSessions` 의 세션마다 항목 하나를 적는다. 장부가 꽂혀 있지 않으면 아무것도 하지 않는다.

- **끊기 전에 적는다.** 끊은 턴의 `finally` 가 끝나기 전에 프로세스가 내려갈 수 있다. 끊는 쪽이 먼저 적어야 그 경우에도 남는다.
  `turnSessions.put` 은 드레인 루프의 `shutdownForced` 검사보다 앞서므로, 이 자리에서 뜬 목록은 빠짐이 없다.
- **이미 다른 사유로 끊긴 턴은 적지 않는다.** 인터럽트는 먼저 트립한 쪽이 이긴다. 사용자가 방금 `USER_SIGINT` 로 끊었고 그 턴의
  `finally` 가 아직 도는 중이면, 셧다운의 인터럽트는 아무것도 바꾸지 못하고 그 턴은 사용자가 끊은 턴이다. 라우터는
  `LiveSession.currentInterruptReason()`(진행 중인 턴의 신호가 트립되어 있으면 그 사유, 기본 구현은 빈 값)이 `SYSTEM_SHUTDOWN` 이 아닌
  값이면 건너뛴다.
- **런타임은 캐시 항목에서 읽는다.** 캐시 hit 은 요청한 런타임을 무시하고 이미 열린 세션을 주므로, "턴을 열 때 요청한 id" 는 실제
  세션의 런타임과 다를 수 있다. 그래서 `LiveSessionCache` 가 세션을 **열 때 쓴** `AgentRuntimeId` 를 항목에 기억하고, 라우터는 그것을
  읽는다.
- **실패는 삼킨다.** 장부 쓰기 실패는 WARN 하나로 남기고 셧다운을 계속한다. 셧다운을 막는 재개 기능은 없느니만 못하다. 장부 쓰기는
  세션마다 한 번이고 끊기 전에 끝나야 하므로, 백엔드 지연만큼 셧다운이 길어진다 — `terminationGracePeriod` 는 드레인 시한에 그만큼을
  더해 잡는다.
- **드레인은 바뀌지 않는다.** `beginDrain` → `awaitIdle` 동안 끝난 턴은 적히지 않는다. 시한이 지나 끊는 턴만 적힌다.

---

## 6. 재개 — `TurnResumer`

`aimon-session-routing` 의 `at.aimon.session.routing.resume.TurnResumer`. [`IdleSessionWaker`](idle-wake.md) 처럼 **라우터의
클라이언트**다 — 재개 턴은 `SessionRouter.submit` 으로 들어가므로 축출된 세션 재오픈, 세션당 직렬화, 다른 노드로의 전달, 이벤트 릴레이를
라우터가 그대로 한다. Application 수명이고 스레드 하나짜리 스케줄러를 가진다.

### 6.1 언제 훑나

- **기동 직후 한 번** — `initialDelay`(기본 5초) 뒤. 스택이 선언된 런타임을 등록한(`startRuntimes()`) 뒤다.
- **그 뒤로 주기적으로** — `sweepInterval`(기본 30초). 롤링 배포에서 A 가 내려가며 적은 항목을, 이미 떠 있는 B 가 다음 주기에 집어 간다.
- **라우터가 드레인 중이거나 닫히는 중이면 훑지 않는다.** 내려가는 노드가 재개를 집어 가면 곧바로 다시 끊긴다. `isDraining()` 은
  드레인 플래그만 보므로, 재개기는 자기 `close()` 가 시작되면 멈추고, 이 노드 상태 때문에 거절된 제출(`NodeDrainingException`, 라우터
  종료)은 항목의 시도로 세지 않는다.

### 6.2 한 항목의 처리

```
findDue(now, batch) 의 각 항목 e (세대 g):
  1. claim — update: 세대가 g 이고 dueAt <= now 이면 dueAt = now + claimTtl. 아니면 건너뜀
  2. 버릴지 판단 (버리면 세대 g 일 때만 지움, 이유를 메트릭과 로그로)
       - e.state == SUBMITTED                               → 재개 턴의 결과를 받기 전에 그 노드가 죽었다. 아래 "SUBMITTED" 참고
       - e.interruptedAt + maxAge < now                     → 너무 오래됨
       - e.attempts >= maxAttempts                          → 제출 시도 상한
       - 레코드 없음 / 바인딩 없음 / 바인딩 ≠ e.agentRef      → 세션이 사라졌거나 바뀜
       - 에이전트 정의 없음 / resume-on-restart = false       → 에이전트가 원하지 않음 (§8.1)
       - 열린 턴 없음                                       → 턴이 끝났거나 되감혔다
       - 열린 턴의 사유가 있고 ≠ SYSTEM_SHUTDOWN              → 그 뒤에 다른 일이 있었다 (사용자가 끊음 등)
       - 연쇄 상한 초과 (§7)                                 → 재개가 재개를 계속 부름
  3. 열린 턴의 사유가 없으면: 지금 누가 그 턴을 돌리고 있거나, 끊긴 턴이 finally 에 닿지 못하고 죽었다
       - 리스가 잡혀 있음 (SessionLeaseStore.findHolder)     → 미룬다: dueAt = now + retryDelay
       - 리스가 비어 있음                                    → 재개한다
     사유가 SYSTEM_SHUTDOWN 이면 리스와 무관하게 재개한다 — 끊긴 턴은 이미 끝났고, 그 뒤에 시작한 턴과의 경합은 §6.3 이 막는다
  4. SessionRouter.submit(재개 알림, 옵션, 멱등 키) — 열린 턴의 토큰을 전제로 싣는다 (§6.3)
       - 동기 실패 (이 노드 상태 탓이 아님)                   → attempts+1, dueAt = now + retryDelay
       - 수락                                               → state = SUBMITTED, dueAt = interruptedAt + maxAge, future 에 콜백
     (4 의 변경은 세대 g · state = PENDING · attempts = n 일 때만)
  5. future 완료 (세대 g · state = SUBMITTED · attempts = n 일 때만)
       - TurnNotRunException (돌지 않았음이 증명됨)            → state = PENDING, attempts+1, dueAt = now + retryDelay
       - 그 밖 (완료, 전제가 달라 건너뜀, 턴 안의 실패, 증명 없는 실패)  → 지운다
```

- **세대 조건.** 1·2·4·5 의 모든 변경은 세대가 g 일 때만 적용된다. 그사이 같은 세션에 새 셧다운 항목이 적혔으면(재개 턴이 또 끊김)
  재개기는 그것을 건드리지 않는다. 4·5 는 상태와 시도 번호까지 본다 — 시계 차로 claim 을 빼앗긴 두 노드 중 하나가 수락받고
  `SUBMITTED` 를 쓴 뒤, 다른 하나의 동기 실패가 그것을 `PENDING` 으로 되돌려 새 키로 다시 내지 않게.
- **SUBMITTED.** 수락 뒤 결과를 받기 전에 재개한 노드가 죽으면, 항목은 `maxAge` 가 지날 때 다시 보이고 2 의 나이 검증에 걸려 지워진다.
  그 재개 턴이 돌았는지 모르는 채로 다시 내지 않는다 — 돌았다면 두 번이 된다. 그 재개 턴마저 셧다운에 끊겼다면, 그 노드의 라우터가
  새 세대를 이미 적었다.
- **증명이 있을 때만 다시 시도한다**(5). 전달된 제출의 실패만으로는 턴이 돌지 않았다는 것을 알 수 없다. [`idle-wake.md` §5](idle-wake.md#5-실패)
  의 W-3 과 같은 규칙이다.

### 6.3 조건부 실행 — 검증과 실행 사이

2 의 검증과 실제 실행 사이에는 틈이 있다. 그사이 사용자가 새 턴을 내거나 `rewindLastTurn` 으로 흔적을 걷으면, 재개 알림 턴은 이미
없는 일을 이어 하라고 말하게 된다. 리스 확인으로는 이 틈을 닫을 수 없다 — 사용자의 제출이 재개기의 확인 직후에 리스를 잡으면 라우터의
턴 게이트는 두 턴을 겹치지 않고 **줄 세울** 뿐이다.

그래서 재개 턴은 전제를 싣는다. 실행 속성 `aimon.resume.expect` 에 재개기가 검증한 열린 턴의 **턴 토큰**을 넣는다. 실행기는 턴
게이트 안에서 전사를 연 직후, 메우기와 지점 찍기 **전에** 지금 열린 턴의 토큰과 비교한다.

- **같으면** 평범하게 진행한다.
- **다르거나 열린 턴이 없으면** 아무것도 하지 않고 끝낸다 — 메시지를 더하지 않고, LLM 을 부르지 않고, 지점과 열린 턴을 건드리지 않는다. 결과는
  `CompletionReason.ABORTED`(프레임워크가 시작한 중단)이고 최종 답은 그 이유를 말한다. 재개기는 이것을 "그 밖" 으로 받아 항목을 지운다. 건너뛴 턴은 TURN 스팬과 완료 이벤트를 내지 않지만, 라이브 세션의 턴
  하나로는 세어진다(`turnCount`).

턴 게이트 안의 확인이므로 라우터를 거친 턴과는 경합하지 않는다. (게이트 밖에서 도는 `rewindLastTurn` 은 진행 중인 턴만 확인하므로
기존의 좁은 창이 그대로 남는다.) §6.2 의 3("사유 없음 + 리스 비어 있음")이 틀린 경우 — 그 사이 새 턴이
시작해 열린 턴을 덮었다 — 도 여기서 걸린다. 남는 경우는 "사유 없는 열린 턴의 바로 그 턴이 실은 정상으로 끝났지만 저장에 실패했다" 뿐이고,
그때 재개 턴은 "이미 끝났으면 짧게 말하라" 는 알림대로 답한다.

### 6.4 누구로, 무엇으로

| 항목 | 값 |
|------|----|
| `SubmitRequest.sessionId` · `agentRef` · `contextDiscriminator` | 항목에서 |
| `SubmitRequest.userInput` | 재개 알림(§4.1) |
| `SubmitOptions` | **열린 턴의 원래 `SubmitOptions`** 위에 재개 속성 셋을 더한다 |
| principal | 원래 옵션의 principal. 없으면 세션 소유자(`loadOwner`). 둘 다 없으면 버린다 — 비용을 매길 사람이 없는 턴은 열지 않는다([`idle-wake.md` §4.2](idle-wake.md#42-누구로-무엇에-잡히는가)) |
| `SubmitRequest.initiator` | `Principal.system()` |
| `SubmitRequest.idempotencyKey` | `resume:<sessionId>:<generation>:<attempts>` — 시도마다 다르고, 같은 시도는 어느 노드에서나 같다 |
| 재오픈 옵션 | 스택의 `WakeRequestCustomizer` 를 같이 쓴다. 호스트가 자기 제출에 싣는 값을 채우는 같은 일이다 |

| 실행 속성 | 값 |
|-----------|----|
| `aimon.resume.reason` | `SYSTEM_SHUTDOWN` — 훅(`HookContext.getExecutionAttributes()`)과 도구(`ToolContextKeys.EXECUTION_ATTRIBUTES_KEY`)가 재개 턴을 구별한다 |
| `aimon.resume.chain` | 몇 번째 연쇄인지(문자열). 원래 옵션에 이미 있으면 거기에 1 을 더한다 |
| `aimon.resume.expect` | 전제가 되는 턴 토큰(§6.3) |

원래 옵션을 쓰는 이유는 [`turn-retry.md` §8](turn-retry.md#8-옵션-보존과-코덱) 과 같다 — 같은 일을 다른 정체성으로 이어 하면 도구는
요청자를 못 보고 메모리는 다른 사람 것으로 조립된다. 옵션 안의 값은 최대 `maxAge` 전의 것이다. 요청 단위 자격 증명처럼 금방 낡는 값을
`SubmitOptions` 에 싣는 호스트는 `WakeRequestCustomizer` 에서 새로 채운다.

### 6.5 사람이 없는 턴

재개 턴은 깨운 턴 · 스케줄 루틴과 같이 **아무도 지켜보지 않는 턴**이다.

- **승인.** `SideEffectApprovalGate` 와 스킬 승인은 사람이 없으면 기본 핸들러에서 거부한다(fail-safe, `toolinvocation.approval`
  package-info "Runs with nobody to ask"). 셧다운 전에 받은 세션 단위 승인은 승인 저장소가 영속되지 않으면 재시작과 함께 사라지므로, 재개
  턴은 같은 승인을 다시 묻고 거부받는다. 알림은 그때 다시 시도하지 말고 멈추어 남은 일을 보고하라고 말한다. `AskPromptHandler` 는
  프롬프트 문자열만 받으므로 재개 턴을 구별하지 못한다 — 사람의 응답을 기다리는 대화형 핸들러는 자체 시한을 둔다. 기다리는 동안 그
  세션의 턴 게이트가 묶인다. 재개 턴에서 특정 도구를 아예 막으려면 `PreToolHook` 이 `aimon.resume.reason` 을 보고 `block` 한다
  (TR-5).
- **결과.** 재개 턴의 이벤트는 그 순간 구독자가 없으면 아무도 받지 않는다. 결과는 전사에 남는다. 호스트는 `SessionMetrics` 의 재개
  콜백(§9)으로 알림(Slack 등)을 건다.

---

## 7. 폭주와 중복

| 장치 | 기본값 | 무엇을 막나 |
|------|-------|-----------|
| 연쇄 상한 `maxChain` | 2 | 재개 턴이 또 끊기고 또 재개되는 고리(롤백이 반복되는 배포). 연쇄 수는 열린 턴의 옵션 안 `aimon.resume.chain` 으로 나르므로 저장소가 따로 필요 없다 |
| 나이 상한 `maxAge` | 30분 | 배포가 길게 멈춘 뒤 맥락이 낡은 일을 사람 없이 다시 시작하는 것 |
| 제출 시도 상한 `maxAttempts` | 5 | 되풀이되는 거절(읽지 못하는 피어, agent 충돌)의 끝없는 재시도 |
| 재시도 지연 `retryDelay` | 30초 | 거절 직후의 빠른 되풀이 |
| claim TTL `claimTtl` | 2분 | 두 노드가 같은 항목을 동시에 처리. 처리 중 죽은 노드의 항목은 TTL 뒤 다시 보인다 |
| 멱등 키 | 시도마다 | 같은 시도의 중복 제출. 실패한 키는 라우터가 몇 분 진행 중으로 들고 있으므로 다음 시도는 새 키를 쓴다 |
| 조건부 실행 | — | 검증 뒤에 바뀐 세션 위의 재개(§6.3) |

상한에 걸린 세션은 재개하지 않고 WARN 을 남긴다 — 흔적과 지점은 그대로이므로 사용자가 돌아와 재시도할 수 있다.

재개 턴도 `SessionTotals.turnCount` 를 늘리므로, 깨우기의 연속 횟수([`idle-wake.md` §4.3](idle-wake.md#43-폭주-방지))는 재개 턴을
"다른 턴" 으로 보고 0 으로 돌린다. 의도한 것이다 — 재개 턴은 사용자가 요청한 일의 연속이다.

---

## 8. 설정

### 8.1 에이전트 — `resume-on-restart`

에이전트 정의 frontmatter 의 불리언 키. **기본값 `true`.**

```yaml
---
name: deploy-operator
resume-on-restart: false   # 이 에이전트의 턴은 셧다운 뒤 자동으로 이어 하지 않는다
---
```

- 파서가 `AgentDefinition` 에 담고 `AgentMetadata.isResumeOnRestart()` 로 읽는다.
- 에이전트 frontmatter 의 첫 불리언 키다. YAML 불리언(`true`/`false`)만 받고, 따옴표 친 문자열 · 숫자 · 빈 값은 오류다(값이 있는데 쓸 수
  없으면 던진다는 [frontmatter 엄격성 규칙](../integration/config-value-expansion-and-frontmatter-strictness.md)).
- 철자는 `context-engine` · `allowed-tools` 처럼 kebab-case 다. 모르는 키는 조용히 무시되므로, `resumeOnRestart` 는 `contextEngine` 처럼
  이름을 집어 거절한다.
- 이름의 "restart" 는 프로세스 재시작만이 아니라 롤링 배포에서 피어가 이어받는 경우도 포함한다 — 둘 다 "이 프로세스가 내려간 뒤" 다.
- **재개 시점의 정의로 판단한다**(§6.2 의 2). 새 배포가 이 키를 꺼서 내보냈다면 그 배포가 뜬 뒤의 재개는 일어나지 않는다. 라우터는 에이전트
  정의를 모르므로 스택이 `Predicate<String>`(agentRef → 재개 허용)을 `TurnResumer` 에 넘긴다.
- 끌 이유: 사람이 단계마다 확인하며 진행해야 하는 에이전트, 짧은 질의응답 에이전트(끊겨도 다시 물으면 된다).

### 8.2 스택 — `SessionSpec.turnResume(...)`

| 설정 | 뜻 |
|------|----|
| `SessionSpec.turnResume(TurnResumePolicy)` | 정책. 기본 `TurnResumePolicy.defaults()`(켜짐). `TurnResumePolicy.disabled()` 로 끈다 |
| `SessionSpec.turnResumeLedger(TurnResumeLedger)` | 장부(`@ExternallyManaged`) |

**장부가 있어야 동작한다.** in-memory 장부는 셧다운하는 프로세스와 함께 사라지고, 같은 프로세스의 재개기는 라우터보다 먼저 닫히므로
in-memory 장부로는 **어떤 재개도 일어나지 않는다.** 그래서 스택은 정책이 켜져 있고 장부가 주어졌을 때만 재개기를 만들고 라우터에 장부를
꽂는다. 장부가 없으면 아무것도 만들지 않고 조립 때 INFO 하나("turn resume inactive: no TurnResumeLedger")를 남긴다. "기본 켜짐" 은
**영속 장부를 주면 따로 켜지 않아도 동작한다**는 뜻이다. `InMemoryTurnResumeLedger` 는 테스트와 계약 스위트를 위해 있다.

CLI 스택(`AgentSetupFactory`)은 장부를 주지 않으므로 재개기가 없다.

| 정책 | 기본값 |
|------|-------|
| `initialDelay` | 5초 |
| `sweepInterval` | 30초 |
| `batchSize` | 50 |
| `maxChain` · `maxAge` · `maxAttempts` · `retryDelay` · `claimTtl` | §7. `maxAge` 는 12시간을 넘을 수 없다 — 공유 장부는 항목을 마지막 쓰기 하루 뒤에 만료시키므로, 그보다 긴 나이 상한은 백엔드마다 다른 결과를 낸다 |

`WakePolicy` 는 `enabled` 필드 없이 Optional 이 비어 있으면 꺼짐이다. 재개 정책이 `disabled()` 를 따로 갖는 것은 기본이 켜짐이라 "명시적으로
끔" 을 표현할 값이 필요하기 때문이다.

Spring Boot: `aimon.session.turn-resume.enabled`(기본 `true`), `max-age`, `max-chain`, `max-attempts`, `sweep-interval`. 나머지 정책 값은 `SessionSpec` 으로만 바꾼다. `TurnResumeLedger` 빈이 있으면 그것을 쓴다. `DISTRIBUTED`
에서 다른 공유 SPI 가 빠지면 기동이 실패하지만, 장부는 선택 기능이므로 빠져도 실패하지 않고 위의 INFO 만 남긴다.

### 8.3 기본 켜짐의 근거

[`idle-wake.md`](idle-wake.md) 는 같은 종류의 기능(사용자 입력 없는 LLM 턴)을 기본으로 끈다. 재개를 다르게 두는 이유: 깨우기가 여는 턴은
**사용자가 요청한 적 없는** 새 일이지만, 재개가 여는 턴은 사용자가 이미 요청했고 **끝나기를 기다리던** 일이다. 사람 없이 부수효과 도구를
이어 실행한다는 위험은 이어 하기(§4) · 흔적 메우기(§4.2) · 셧다운 머리말(§4.3) · 승인 fail-safe(§6.5) · 조건부 실행(§6.3)으로 줄이고,
남는 판단은 에이전트 단위(§8.1)로 끈다. 그리고 영속 장부를 명시적으로 주지 않은 스택에서는 재개가 일어나지 않으므로(§8.2), 업그레이드만으로 사람 없는 턴이
생기는 호스트는 없다. 장부와 무관하게 바뀌는 것은 영속 형식(`openTurn` 필드)과 체크포인트 빈도(실행 중 호출의 기록과
지우기), 그리고 흔적 메우기(§4.2)다.

---

## 9. 관측

| `SessionMetrics` 콜백 (기본 no-op) | 언제 |
|-----------------------------------|------|
| `onTurnResumeRegistered()` | 라우터가 셧다운 때 항목을 적었다 |
| `onTurnResumeRegisterFailed()` | 적지 못했다 |
| `onTurnResumeSubmitted(SessionId)` | 재개 턴을 냈다 |
| `onTurnResumeDropped(TurnResumeDropReason)` | 버렸다 — `TOO_OLD` · `MAX_ATTEMPTS` · `MAX_CHAIN` · `NO_RECORD` · `AGENT_OPTED_OUT` · `TURN_FINISHED` · `SUPERSEDED` · `NO_PRINCIPAL` |
| `onTurnResumeDeferred()` | 미뤘다(리스가 잡혀 있음, 제출 거절, 돌지 않음이 증명됨) |
| `onTurnResumeSettled(SessionId, CompletionReason)` | 재개 턴이 끝났다. 전제가 달라 건너뛴 턴은 `ABORTED` |

로그는 항목마다 세션 id, `interruptedAt`, `interruptedBy` 를 남겨 원래 턴과 재개 턴을 잇는다. TURN 스팬은 실행 속성을 싣지 않으므로
재개 턴을 스팬에서 구별할 수는 없다(TR-5). 운영자를 위한 안내는 [`turn-resume-guide.md`](../../features/session/turn-resume-guide.md) 다.

---

## 10. 수명

| 구성 요소 | 수명 | 소유·종료 |
|-----------|------|-----------|
| `TurnResumeLedger` | Application | 호스트가 준다(`@ExternallyManaged`, 호스트가 닫는다) |
| `TurnResumer` | Application | 스택이 라우터 뒤에 만든다. teardown 은 `TeardownPhase.SESSIONS` 안에서 라우터 **다음에 등록** — 같은 단계는 역순으로 닫히므로 재개기가 라우터보다 먼저 닫힌다. 닫을 때 스케줄러를 멈추고 진행 중인 처리를 짧게 기다린다. 이미 단 future 콜백은 닫힌 뒤에도 돌 수 있고, 세대 조건(§6.2) 덕분에 그사이 라우터가 적은 새 항목을 건드리지 않는다 |
| 라우터의 장부 참조 | 라우터와 같음 | 라우터는 장부를 닫지 않는다. `SESSIONS` 는 첫 단계이므로 라우터가 쓰는 시점에 호스트 소유 장부는 열려 있다 |

세션이 삭제되면(`SessionLifecycleListener`) 그 세션의 항목을 지운다. 다른 노드에서의 삭제는 재개 직전 레코드 검증(§6.2)이 막는다.

**버전이 섞인 동안 (롤링 업그레이드).** 두 가지는 막을 수 없고, 알려진 한계로 둔다.

- **이 기능을 들여오는 배포 자체에서 끊긴 턴은 재개되지 않는다.** 장부에 적는 것은 셧다운하는 노드의 라우터이고(§5.2), 그 배포에서
  내려가는 노드는 장부를 모르는 옛 빌드다. 재개는 그다음 배포부터 일어난다.
- **옛 노드가 레코드를 다시 쓰면 열린 턴이 사라진다.** 옛 코덱은 `openTurn` 필드를 모르므로 다시 쓸 때 빠뜨리고, 재개기는 그 세션을
  `TURN_FINISHED` 로 버린다. 옛 노드가 그 세션을 쓴다는 것은 대개 사용자가 다시 말을 걸었다는 뜻이라 잃는 것은 작다 — 흔적과 되감기
  지점은 그대로 남는다.

---

## 11. 설계 결정

| 쟁점 | 결정 | 기각한 대안 |
|------|------|------------|
| 무엇을 재개하나 | `SYSTEM_SHUTDOWN` 으로 끊긴 세션 턴(§3) | 모든 중단: 사용자의 abort 를 덮는다. 크래시까지: 끊는 순간 적을 주체가 없다(TR-1) |
| 재개 방식 | 이어 하기 — 흔적 위에 재개 알림 턴(§4) | 되감고 재제출: 이미 한 부수효과를 모델이 잊고 다시 한다 |
| 커밋 전에 죽은 iteration | 실행 직전에 호출을 열린 턴에 적고 메운다(§3.2, §4.2) | assistant 메시지를 실행 전에 커밋: 산출물을 그 메시지에 붙이는 구조를 바꿔야 한다. 그대로 둠: 이어 하기가 가장 필요한 경우에 부수효과를 잊는다 |
| 재개 상태의 자리 | 지점과 따로 `SessionOpenTurn`, 별도 JSON 필드(§3.1) | 지점에 필드를 더하고 V1 압축 때 seq 만 버림: 옛 빌드가 seq 없는 지점에서 레코드 전체를 못 읽고, 되감기 소비자가 `truncateFrom(-1)` 을 부른다. 지점을 따라 버림: 압축된 긴 턴의 재개가 조용히 사라진다 |
| 재개할 세션 찾기 | 끊는 순간 장부에 적는다(§5.1) | 기동 때 레코드 전체 스캔: 세션 수에 비례. 인박스에 "resume" 메시지: 나열할 수 없고 collect 가 검증 전에 꺼낸다 |
| 적는 자리 | 라우터, 끊기 직전(§5.2) | 실행기의 `finally`: 셧다운 뒤 거기 닿는다는 보장이 없다. `LiveSession.close()`: 축출 · 릴리스도 부른다 |
| 런타임 id | 캐시 항목이 연 id(§5.2) | 턴 요청의 id: 캐시 hit 은 요청을 무시한다 |
| claim | `dueAt` 을 미룬다(§5.1) | 별도 claim 필드: 색인 하나로 `findDue` 를 답하지 못하고 claim 중인 항목이 칸을 차지한다 |
| 항목 변경 | 세대 조건부(§5.1) | 조건 없는 지우기: 재개 턴이 또 끊겨 적힌 새 항목을 지운다 |
| 검증과 실행 사이 | 턴 토큰을 전제로 싣고 실행기가 턴 게이트 안에서 확인(§6.3) | 리스 확인만: 줄 선 사용자 턴 뒤에 낡은 재개가 돈다 |
| 수락 뒤 노드가 죽음 | `SUBMITTED` 로 두고 나이 상한에서 지운다(§6.2) | 다시 낸다: 돌았는지 모르는 턴을 두 번 돌린다 |
| 연쇄 수 | 열린 턴의 옵션 안 실행 속성(§6.4) | 장부에 센다: 재개 턴이 끊기면 새 항목이 적혀 옛 셈이 사라진다 |
| 재개 턴의 정체성 | 원래 `SubmitOptions`, 없으면 소유자(§6.4) | 소유자만: 원래 요청자와 다른 정체성으로 돈다 |
| 기본값 | 켜짐 — 에이전트 `true`, 스택은 장부가 있으면 동작(§8) | 꺼짐: 사용자가 기다리던 일이다. in-memory 장부로 켬: 아무 일도 하지 않으면서 켜진 것처럼 보인다 |

---

## 하지 말 것

- **흔적을 걷고 재제출하지 말 것.** 재개는 이어 하기다(§4). 걷는 것은 사용자가 고른 재시도뿐이다
- **메운 결과를 새 턴의 지점 뒤에 두지 말 것.** 새 턴을 되감을 때 함께 걷혀 다시 짝이 깨진다(§4.2)
- **끊은 뒤에 적지 말 것.** 끊긴 턴의 `finally` 와 프로세스 종료가 경합한다(§5.2)
- **장부 쓰기 실패로 셧다운을 막지 말 것**(§5.2)
- **세대를 확인하지 않고 항목을 지우거나 미루지 말 것.** 조건 없는 `remove` 는 세션 삭제 전용이다(§5.1)
- **돌지 않았다는 증명 없이 재개를 다시 내지 말 것.** `TurnNotRunException` 만이 증명이다(§6.2)
- **재개 알림에 외부 입력이나 시각 `now` 를 끼워 넣지 말 것.** 같은 시도는 같은 입력이어야 하고, 흔적 밖의 텍스트는 주입 경로다(§4.1)
- **in-memory 장부로 재개를 켰다고 보지 말 것.** 어떤 재개도 일어나지 않는다(§8.2)

---

## 남은 것

정본은 [`backlog/turn-resume-open-items.md`](../../backlog/turn-resume-open-items.md) 다 — 크래시 재개(TR-1), 세션 턴 밖 실행의
재개(TR-2), CLI(TR-3), 노드 로컬 큐의 후속 입력(TR-4), 승인 핸들러와 TURN 스팬이 재개 턴을 구별하지 못함(TR-5).

---

## 참조 파일 지도

| 주제 | 파일 |
|------|------|
| 열린 턴 | `aimon-core/.../agent/session/transcript/SessionOpenTurn.java`, `TranscriptBuffer.java`, `SessionLogState.java` |
| 코덱 | `aimon-core/.../subagent/task/codec/JsonSessionSnapshotCodec.java` |
| 실행기 | `aimon-core/.../agent/impl/orca/OrcaAgentExecutor.java` |
| 장부 SPI | `aimon-core/.../agent/session/resume/` |
| 라우터 | `aimon-session-routing/.../internal/DefaultSessionRouter.java`, `LiveSessionCache.java` |
| 재개기 | `aimon-session-routing/.../resume/TurnResumer.java`, `TurnResumePolicy.java` |
| 공유 장부 | `aimon-session-{redis,postgres,mongodb}/.../*TurnResumeLedger.java` |
| 계약 | `aimon-session-testkit/.../AbstractTurnResumeLedgerContractTest.java`, 다중 노드 시나리오는 `AbstractMultiNodeSessionContractTest`(셧다운 노드 → 생존 노드 재개, 리스 만료 대기, 재개기 경합) |
| 조립 | `aimon-bootstrap/.../spec/SessionSpec.java`, `AimonStackBuilder.java` |
| 에이전트 키 | `aimon-core/.../agent/definition/parser/MarkdownAgentDefinitionParser.java`, `AgentMetadata.java` |

---

## 관련 문서

- [`turn-retry.md`](turn-retry.md) — 되감기 지점과 사용자가 고르는 재시도
- [`../agent-execution/interrupt.md`](../agent-execution/interrupt.md) — 턴을 끊는 메커니즘
- [`routing.md`](routing.md) — 셧다운(§8.2 C), 드레인(§8.4), 돌지 않았다는 증명(§11.3)
- [`idle-wake.md`](idle-wake.md) — 라우터 클라이언트로 턴을 여는 선례
- [`idempotency.md`](idempotency.md) — 멱등 키와 홀더 유실
