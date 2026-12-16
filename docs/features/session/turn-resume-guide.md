# 셧다운으로 끊긴 턴의 재개 — 운영 가이드

서버를 재시작하거나 배포하면, 드레인 시한 안에 끝나지 못한 에이전트 턴은 `SYSTEM_SHUTDOWN` 으로 끊긴다. 턴 재개는 그런 턴을
노드가 다시 뜨거나 다른 노드가 세션을 이어받을 때 **끊긴 자리에서 이어 돌린다.** 이 가이드는 그것을 켜고, 배포에 맞추고, 지켜보는
방법을 다룬다. 설계 근거는 [`turn-resume.md`](../../design/session/turn-resume.md) 에 있다.

> 이 가이드는 [`web-session-deployment-guide.md`](web-session-deployment-guide.md) 의 `SessionRouter` 배포를 전제로 한다. 재개는
> 라우터를 거치는 세션 턴에만 적용된다.

---

## 1. 무엇이 일어나나

```
  노드 A (내려가는 중)                         공유 장부                    노드 A' 또는 B
  ────────────────────                        ──────────                  ────────────────
  closeGracefully(timeout)
   ├─ 시한 안에 끝난 턴 ─▶ 그대로 끝
   └─ 남은 턴 ───────────▶ 항목 기록 ───────▶ [세션, 에이전트, 시각]
        interrupt(SYSTEM_SHUTDOWN)                     │
                                                       │  30초마다 훑는다
                                                       ▼
                                              재개기가 항목을 집고 ──▶ 레코드 확인
                                                                       └▶ 재개 턴 제출
                                                                           (원래 요청자로)
```

- **되감지 않고 이어 한다.** 끊긴 턴의 메시지와 도구 결과는 그대로 남고, 그 위에 재개 알림을 입력으로 새 턴이 열린다. 서비스
  재시작이나 배포처럼 이미 실행한 도구를 모델이 기억하므로 같은 일을 두 번 하지 않는다.
- **셧다운이 끊은 턴만 재개한다.** 사용자가 끊은 턴, 예산이나 쿼터에 걸린 턴은 재개하지 않는다. 사용자가 끊은 턴은 지금처럼
  `retryLastTurn()` 으로 다시 돌린다.
- **롤링 배포에서는 살아 있는 피어가 이어받는다.** 내려간 노드가 다시 뜨기를 기다리지 않는다.

---

## 2. 켜기

재개는 **기본으로 켜져 있지만, 장부를 주어야 동작한다.** 장부는 셧다운하는 노드가 쓰고 다른 노드(또는 재시작한 같은 노드)가 읽으므로
프로세스보다 오래 살아야 한다. 레코드 저장소와 같은 백엔드의 것을 쓴다.

| 백엔드 | 장부 | 준비 |
|--------|------|------|
| Redis | `RedisTurnResumeLedger` | 없음. 키는 `{aimon:resume}:*` (단일 인스턴스 · Sentinel 연결. Redis Cluster 연결은 받지 않는다) |
| PostgreSQL | `PostgresTurnResumeLedger` | `V5__turn_resume_ledger.sql` 적용 (테이블 `turn_resume_ledger`) |
| MongoDB | `MongoTurnResumeLedger` | `init.js` 의 `turn_resume_ledger` 컬렉션과 인덱스 적용 |

장부가 없으면 스택은 재개기를 만들지 않고, 조립 때 INFO 한 줄을 남긴다.

```
Turn resume inactive: no TurnResumeLedger is configured, so turns a shutdown cuts are not continued after a restart
```

### Spring Boot

장부를 빈으로 노출한다. 애플리케이션이 이미 연 연결을 넘긴다.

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

장부는 호스트의 것이다. 스택은 그것을 닫지 않는다. 설정 키는 §6 에 있다.

### `AimonStackSpec`

```java
SessionSpec session = SessionSpec.builder()
        .recordStore(recordStore)
        .turnResumeLedger(new PostgresTurnResumeLedger(dataSource))
        .build();
```

끄려면 `.turnResume(TurnResumePolicy.disabled())` 를 준다.

---

## 3. 에이전트별로 끄기

에이전트 정의(AGENT.md) frontmatter 의 `resume-on-restart` 로 끈다. 기본값은 `true` 다.

```yaml
---
name: release-operator
resume-on-restart: false
---
```

- 따옴표 없는 불리언만 받는다. `"false"` 처럼 따옴표를 치거나 숫자를 쓰면 정의를 읽을 때 오류다.
- 카멜 표기 `resumeOnRestart` 는 오류다.
- **재개하는 시점의 정의로 판단한다.** 새 배포에서 이 키를 끄면, 그 배포가 뜬 뒤에는 재개하지 않는다.

끌 만한 에이전트: 사람이 단계마다 확인하며 진행해야 하는 에이전트, 짧은 질의응답 에이전트(끊겨도 다시 물으면 된다).

---

## 4. 배포에 맞추기

재개는 **드레인 시한을 넘긴 턴**을 위한 장치다. 드레인 시한 안에 끝나는 턴은 끊기지 않는다. 그래서 먼저 드레인 시한을 넉넉히 잡고,
재개는 그보다 긴 턴을 위한 보험으로 둔다.

| 값 | 설정 | 기본 |
|----|------|------|
| 드레인 시한 | `aimon.session.shutdown-drain-timeout` / `SessionSpec.drainTimeout(...)` | 30초 |
| 프로세스 종료 유예 | k8s `terminationGracePeriodSeconds` | 30초 (k8s 기본) |

**종료 유예는 드레인 시한보다 길어야 한다.** 장부 기록은 드레인 시한이 끝난 **뒤에**, 남은 턴을 끊기 직전에 일어난다. 그 전에
SIGKILL 이 오면 기록이 남지 않아 그 턴은 재개되지 않는다.

```yaml
spec:
  terminationGracePeriodSeconds: 60   # 드레인 시한(예: 40초) + 장부 기록 + 여유
```

**처음 들여오는 배포.** 이 기능이 들어가는 배포 자체에서 끊긴 턴은 재개되지 않는다. 그 배포에서 내려가는 노드는 장부를 모르는 옛
버전이기 때문이다. 재개는 그다음 배포부터 일어난다.

**버전이 섞인 동안.** 롤링 업그레이드 중에 옛 버전 노드가 세션 레코드를 다시 쓰면 재개 기록(`openTurn`)이 빠져, 그 세션은 재개되지
않는다. 대개는 사용자가 그 세션에 다시 말을 건 경우다. 끊긴 흔적과 되감기 지점은 남으므로 사람이 다시 돌릴 수 있다.

---

## 5. 재개된 턴이 하는 일

재개 턴의 입력은 고정된 알림이다. 모델은 이것을 끊긴 턴의 흔적 바로 뒤에서 받는다.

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

끊긴 도구 호출은 결과가 다음 둘 중 하나로 표시된다. 둘 다 "실행됐는지 알 수 없다" 는 뜻이다.

| 표시 | 언제 |
|------|------|
| `Outcome unknown — the process stopped while this tool call was running.` | 프로세스가 도구 실행 중에 죽어 결과가 없다. 다음 턴이 시작할 때 채운다 |
| `[Interrupted by server shutdown while running — the outcome is uncertain; verify before retrying]` | 셧다운 인터럽트를 받은 도구가 오류를 돌려줬다. 그 오류 앞에 붙인다 |

재개 턴은 **원래 턴을 제출한 사용자(principal)로** 돈다. 원래 턴에 principal 이 없으면 세션 소유자로 돌고, 둘 다 없으면 재개하지
않는다. 예산, 사용량 쿼터, 훅, 이벤트는 일반 턴과 똑같이 적용된다.

**세션 턴이 아닌 작업은 이어지지 않는다.** 백그라운드 명령, 모니터, 백그라운드 서브에이전트, 스케줄 루틴은 노드와 함께 끝난다.
알림이 모델에게 그 사실을 알린다.

### 사람 없이 도는 턴

재개 턴은 아무도 지켜보지 않는다. 결과는 전사에 남지만, 그 순간 이벤트를 구독한 클라이언트가 없으면 아무도 받지 않는다.

**승인.** 부수효과 도구의 승인(`SideEffectApprovalGate`)은 사람이 없으면 기본 핸들러에서 거부된다. 셧다운 전에 받은 승인은 승인
저장소가 영속되지 않으면 재시작과 함께 사라지므로, 재개 턴은 같은 승인을 다시 묻고 거부받는다. 알림은 그때 멈추고 남은 일을 보고하라고
모델에게 말한다.

`AskPromptHandler` 는 프롬프트 문자열만 받으므로 그것이 재개 턴인지 알 수 없다. 사람의 응답을 기다리는 대화형 핸들러를 쓴다면 핸들러
자체에 시한을 둔다 — 기다리는 동안 그 세션의 턴이 묶인다.

**재개 턴에서 위험한 도구를 막기.** 재개 턴은 실행 속성 `TurnResumeAttributes.REASON`(`aimon.resume.reason`)을 갖고, 이 속성은
훅 컨텍스트로 전달된다. `PreToolHook` 으로 재개 턴에서만 특정 도구를 막을 수 있다.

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

막힌 이유는 도구 오류로 모델에게 간다. 알림이 "거부되면 멈추고 보고하라" 고 말하므로 모델은 남은 일을 정리해 답한다.

---

## 6. 설정

| Spring 키 | `TurnResumePolicy` | 기본 | 뜻 |
|-----------|--------------------|------|----|
| `aimon.session.turn-resume.enabled` | `disabled()` | `true` | 재개를 쓸지 |
| `aimon.session.turn-resume.max-age` | `maxAge` | `30m` | 이보다 오래전에 끊긴 턴은 재개하지 않는다. 최대 12시간 |
| `aimon.session.turn-resume.max-chain` | `maxChain` | `2` | 재개 턴이 또 끊겨 재개되는 연쇄의 상한 |
| `aimon.session.turn-resume.max-attempts` | `maxAttempts` | `5` | 한 항목의 재개 제출 시도 상한 |
| `aimon.session.turn-resume.sweep-interval` | `sweepInterval` | `30s` | 장부를 훑는 주기 |
| — | `initialDelay` | 5초 | 기동 후 첫 훑기까지 |
| — | `retryDelay` | 30초 | 미루거나 거절된 항목을 다시 볼 때까지 |
| — | `claimTtl` | 2분 | 한 노드가 항목을 붙잡는 시간. 그 노드가 죽으면 이 시간 뒤 다른 노드가 집는다 |
| — | `batchSize` | 50 | 한 번에 보는 항목 수 |

`—` 인 값은 `SessionSpec.turnResume(TurnResumePolicy.builder()...build())` 로만 바꾼다.

```yaml
aimon:
  session:
    turn-resume:
      max-age: 15m
      max-chain: 1
```

---

## 7. 지켜보기

**메트릭.** `SessionMetrics` 의 콜백이다. 기본은 아무것도 하지 않으므로, 라우터에 넘기는 `SessionMetrics` 구현에서 받아 메트릭
시스템으로 보낸다.

| 콜백 | 언제 |
|------|------|
| `onTurnResumeRegistered()` | 셧다운하는 노드가 항목을 적었다 |
| `onTurnResumeRegisterFailed()` | 적지 못했다 (셧다운은 계속된다) |
| `onTurnResumeSubmitted(sessionId)` | 재개 턴을 제출했다 |
| `onTurnResumeDeferred()` | 미뤘다 — 세션이 아직 잡혀 있거나, 제출이 거절됐거나, 턴이 돌지 않았음이 확인됐다 |
| `onTurnResumeDropped(reason)` | 재개하지 않고 버렸다 (아래 표) |
| `onTurnResumeSettled(sessionId, completionReason)` | 재개 턴이 끝났다 |

배포 직후 `Registered` 와 `Submitted` 의 수가 비슷하면 정상이다. `RegisterFailed` 가 보이면 장부 백엔드 연결을, `Dropped` 가 많으면
사유를 본다.

**로그.** 재개 하나는 이런 줄들로 남는다.

```
WARN  DefaultSessionRouter -- closeGracefully: 1 in-flight turn(s) did not drain within PT30S; interrupting and forcing close
INFO  TurnResumer -- Resuming session s-42: its turn was cut by SYSTEM_SHUTDOWN at 2026-12-16T09:12:03Z on node-a (resume 1 in a row)
```

버린 항목은 `Not resuming session <id>: <이유>` 로 남는다. 사용자에게 알릴 필요가 있는 이유(나이·시도·연쇄 상한 등)는 WARN, 턴이 이미
끝났거나 다른 턴이 그 뒤에 돈 경우는 INFO 다.

---

## 8. 재개되지 않을 때

| 증상 · 사유 | 원인 | 할 일 |
|-------------|------|-------|
| 아무 일도 없다, 기동 로그에 `Turn resume inactive` | 장부가 없다 | §2 |
| 배포 로그에 `did not drain` 이 없다 | 모든 턴이 드레인 시한 안에 끝났다 | 정상 |
| `did not drain` 은 있는데 `Registered` 가 없다 | 장부가 라우터에 연결되지 않았거나, 종료 유예가 짧아 그 전에 SIGKILL 됐다 | §2, §4 |
| `Dropped(TURN_FINISHED)` | 끊기기 직전에 턴이 끝났거나, 사용자가 그 턴을 되감았다. 옛 노드가 레코드를 다시 쓴 경우도 여기 온다 | 정상 (§4 버전 혼재) |
| `Dropped(SUPERSEDED)` | 그 뒤에 사용자가 그 턴을 끊었다 | 정상 |
| `Dropped(AGENT_OPTED_OUT)` | 에이전트가 `resume-on-restart: false` 이거나, 이 노드가 그 에이전트를 선언하지 않는다 | §3 |
| `Dropped(NO_PRINCIPAL)` | 원래 턴에도 세션에도 사용자가 기록되지 않았다 | 첫 제출에 `SubmitRequest.owner` 를 준다 |
| `Dropped(TOO_OLD)` | `max-age` 를 넘겼다 — 모든 노드가 오래 내려가 있었다 | §6 |
| `Dropped(MAX_CHAIN)` | 재개 턴이 배포마다 계속 끊겼다 | 드레인 시한을 늘린다 |
| `Dropped(MAX_ATTEMPTS)` | 제출이 계속 거절됐다 | 그 세션의 에이전트 바인딩, 피어 상태를 본다 |
| 재개 턴이 바로 `ABORTED` 로 끝난다 | 재개 직전에 그 세션에서 다른 턴이 시작됐다 | 정상 — 낡은 재개를 막은 것이다 |

**재개되지 않는 경우들** — 크래시(kill -9, OOM, 종료 유예를 넘긴 SIGKILL), 세션 턴이 아닌 작업, CLI. 남은 일은
[`backlog/turn-resume-open-items.md`](../../backlog/turn-resume-open-items.md) 에 있다.

재개되지 않은 턴도 흔적과 되감기 지점은 남는다. 사용자가 돌아와 `retryLastTurn()` 으로 다시 돌릴 수 있다.

---

## 관련 문서

- [`turn-resume.md`](../../design/session/turn-resume.md) — 설계와 결정
- [`web-session-deployment-guide.md`](web-session-deployment-guide.md) — `SessionRouter` 배포, 우아한 종료
- [`agent-session-guide.md`](agent-session-guide.md) — `LiveSession` 과 `retryLastTurn()`
- [`hook-development-guide.md`](../hook/hook-development-guide.md) — `PreToolHook` 작성
