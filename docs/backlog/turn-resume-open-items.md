# 셧다운 턴 재개 — 등록 항목 5건 (열림 5 · 닫힘 0)

출처는 [셧다운으로 끊긴 턴의 재개](../design/session/turn-resume.md) §1 · §11 이다. 설계 문서는 현재 설계만 적고, 남은 일은 여기에 둔다.

`README.md` 의 규칙대로 **열림/닫힘의 정본은 이 문서**다.

각 항목의 **어디** 줄은 줄 번호 없이 파일만 가리키며, 모두 2026-12-16 에 확인했다. 경로는 `modules/` 기준이다.

---

## TR-1 — 크래시로 끊긴 턴은 재개되지 않는다 · **열림**

**무엇을.** kill -9 · OOM · `terminationGracePeriod` 를 넘긴 SIGKILL 로 죽은 노드의 턴도 장부에 오르게 한다.

**왜.** 장부에 적는 자리는 `closeGracefully` 가 남은 턴을 끊기 직전 하나뿐이라, 그 자리에 닿지 못하고 죽은 프로세스의 턴은 아무도 적지 않는다. 열린 턴과 실행 중 호출의 기록은 레코드에 남지만(턴 중간 체크포인트), 그 세션을 찾을 색인이 없다. 분산 모드에서는 `HolderLossSweeper` 가 홀더 유실을 감지하는 순간이 적을 자리 후보이고, 단일 노드는 턴 시작 때 적고 끝날 때 지우는 "진행 중 턴" 장부가 후보다 — 턴마다 쓰기 두 번이라는 비용이 있어 따로 설계한다.

**어디.** `aimon-session-routing/.../internal/DefaultSessionRouter.java`(`registerTurnsForResume`), `HolderLossSweeper`.

**언제 다시 볼까.** 운영에서 SIGKILL 로 끊긴 긴 턴이 문제로 보고될 때, 또는 k8s 배포가 grace 를 드레인 시한보다 짧게 잡아야 할 때.

## TR-2 — 세션 턴 밖의 실행은 이어지지 않는다 · **열림**

**무엇을.** 스케줄 루틴 · 백그라운드 서브에이전트 · 워크플로 · 모니터가 셧다운 뒤에 이어지게 할지 정한다.

**왜.** 이들은 세션 턴이 아니라 열린 턴도 장부 항목도 없다. `RoutineExecutor` 는 셧다운 때 `SYSTEM_SHUTDOWN` 으로 끊고 끝이며, Quartz 의 misfire 정책은 놓친 발화만 다룬다. 재개 알림은 모델에게 "백그라운드 작업은 더 이상 돌지 않는다" 고 알릴 뿐이다. 재개 단위(루틴 스텝, 서브에이전트 포크)가 세션 턴과 달라 같은 장치로 덮을 수 없다.

**어디.** `aimon-core/.../scheduling/RoutineExecutor.java`, `aimon-core/.../subagent/`.

**언제 다시 볼까.** 셧다운에 끊긴 루틴이나 백그라운드 서브에이전트가 운영 문제로 보고될 때.

## TR-3 — CLI 는 재개하지 않는다 · **열림**

**무엇을.** REPL 이 다시 뜰 때 끊긴 턴을 이어 할지 묻는다.

**왜.** CLI 스택은 장부를 주지 않아 재개기가 없다. 사용자가 같은 자리에서 `/retry` 할 수 있으므로 자동 재개보다 "이어 할까요?" 를 묻는 쪽이 맞을 수 있다.

**어디.** `aimon-cli/.../repl/ReplSession.java`, `aimon-cli/.../AgentSetupFactory.java`.

**언제 다시 볼까.** CLI 를 장시간 작업에 쓰는 사용자가 재시작 뒤 이어 하기를 요청할 때.

## TR-4 — 노드 로컬 큐의 후속 입력은 셧다운과 함께 사라진다 · **열림**

**무엇을.** 셧다운 때 노드 로컬 메시지 큐에 남아 있던 후속 입력(턴 도중에 들어온 사용자 메시지, 모니터 알림)을 재개 턴이나 다음 턴에 넘긴다.

**왜.** 재개 알림은 "중단 전 마지막 사용자 메시지" 를 이어 하라고 말한다. 그 뒤에 큐로 들어와 아직 주입되지 않은 입력은 큐와 함께 사라지고, 재개 턴은 그것을 모른다.

**어디.** `aimon-core/.../agent/queue/MessageQueueManager.java`.

**언제 다시 볼까.** 턴 도중의 후속 입력을 자주 쓰는 호스트가 재개 뒤 입력 유실을 보고할 때.

## TR-5 — 승인 핸들러와 TURN 스팬이 재개 턴을 구별하지 못한다 · **열림**

**무엇을.** 재개 턴임(`aimon.resume.reason`)을 승인 핸들러와 TURN 스팬이 볼 수 있게 한다.

**왜.** `AskPromptHandler.resolve(String prompt)` 는 프롬프트 문자열만 받으므로, 사람의 응답을 기다리는 대화형 핸들러는 아무도 없는
재개 턴에서도 기다린다 — 그동안 그 세션의 턴 게이트가 묶인다. 지금 호스트가 쓸 수 있는 길은 핸들러 자체의 시한, 그리고 훅 컨텍스트로
실행 속성을 받는 `PreToolHook` 으로 재개 턴의 특정 도구를 막는 것이다. TURN 스팬도 실행 속성을 싣지 않아, 트레이싱에서 재개 턴을
골라낼 수 없다 — 지금은 `SessionMetrics` 콜백과 `TurnResumer` 로그가 관측 수단이다. 첫 설계 문서와 CHANGELOG 는 둘 다 된다고 적었고,
운영 가이드를 쓰며 코드와 대조하다 틀린 것이 드러나 고쳤다.

**어디.** `aimon-core/.../hook/execution/AskPromptHandler.java`, `aimon-core/.../toolinvocation/approval/SideEffectApprovalGate.java`,
`aimon-core/.../agent/impl/orca/OrcaAgentExecutor.java`(`turnInputs`).

**언제 다시 볼까.** 대화형 승인 핸들러를 쓰는 호스트가 재개 턴에서 멈춘 세션을 보고할 때, 또는 트레이싱으로 재개를 추적하려 할 때.
