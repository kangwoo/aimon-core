# 실행 환경 — 등록 항목 121건 (열림 38 · 닫힘 83)

출처는 `ExecutionEnvironment` 구현 작업이다. 설계는 [`../design/tool/execution-environment.md`](../design/tool/execution-environment.md)
이고, 구현 계획(승인본)과 구현이 그 계획에서 벗어난 점은
옛 `execution-environment-implementation.md`(마지막 판본 `a9f92304`, 지금은 [`../design/tool/execution-environment.md`](../design/tool/execution-environment.md)) 에 있었다.
계획의 §9 "Open questions" 는 그 작업이 기본값을 정해 두고 진행한 질문들이고, 설계의 §14 "열린 질문" 은 설계 시점에 남긴
것이다. 그중 **이 변경 밖으로 결과가 번지는 것**만 여기로 올렸다. 각 항목의 "출처" 줄이 원래 자리(계획 §9 의 `Q번호`, 설계
§14, 계획 §10 의 차이 목록)를 가리킨다.

2026-11-02 에 이 설계의 기록을 문서 15개로 다시 쓰고 옛 기록 14개를 지웠다. 이 문서의 `옛 이름.md` 와 그 §번호, `출처` 줄, 날짜 붙은
인용, 닫힌 항목의 `설계 §N` · `계획 §N` · `EE-n 설계 §N` 은 모두 **옛 판본의 번호**다 — 쓴 시점의 기록이므로 고치지 않았다. 읽는 법은
[`../design/README.md`](../design/README.md#4-옛-경로-대응표) §4 표(`git show <커밋>:docs/design/tool/<파일>`)이고, 경로가 그대로인
`execution-environment.md` 의 옛 판은 `ab012834` 다. 링크가 걸린 번호와 열린 항목 본문의 파일 이름이 붙은 번호는 새 판이다.

`README.md` 의 규칙대로 **열림/닫힘의 정본은 이 문서**다. 줄 번호는 **마지막 확인 날짜와 함께** 적는다. EE-1~EE-14 의
인용은 2026-09-28 기준이고, EE-15~EE-25 는 빌드 리뷰 3 의 비차단 지적을 2026-09-29 에 옮긴 것이다(같은 리뷰의 차단 지적과
같은 계열의 지적 셋 — 스테이징 스윕의 심볼릭 링크, `relPath`/`contentKey` 검증, `rg` 의 링크 대상과 timeout — 은 이 변경에서
고쳤으므로 여기 없다). EE-26~EE-34 는 빌드 리뷰 4 의 비차단 지적 가운데 이 변경에서 고치지 않은 것을 2026-09-29 에 옮긴
것이다. 같은 리뷰의 차단 지적(링크된 스킬 디렉터리가 빈 사본으로 스테이징됨)은 링크 규칙(설계 §4.4)으로 고쳤고, 그 규칙이
EE-16 도 닫았다. 테스트 Javadoc 이 낡았다는 지적도 이 변경에서 고쳤다. EE-35~EE-39 는 PR #195 의 리뷰 1 에서 나온 비차단
지적 가운데 고치지 않은 것을 2026-09-29 에 옮긴 것이다. 같은 리뷰의 차단 지적(링크 규칙이 거부한 스킬 하나가 스킬 목록
전체와 `Skill` 도구를 무너뜨림)과 비차단 지적 여덟 건은 고쳤고, 그 내용은 구현 문서 §10 에 있다. 그 리뷰가 EE-27 과
EE-33 의 범위를 넓혔으므로 두 항목의 본문도 고쳤다. EE-40 · EE-41 은 aimon-sandbox 의 워크스페이스 샌드박스 설계를 이 구현에
대조한 리뷰에서 2026-09-29 에 옮긴 것이고, 같은 리뷰가 EE-1 · EE-18 · EE-30 의 본문에 샌드박스 쪽 영향을 더했다. 그
리뷰가 샌드박스 구현 순서의 선행 조건으로 꼽은 셋(EE-18 · EE-40 · EE-41)은 2026-09-29 에 한 변경(PR #196)에서 닫았고,
EE-42 는 그 PR 의 리뷰가 남긴 것이고 2026-09-29 에 닫았다. EE-43~EE-45 는 EE-42 의 승인된 설계
(옛 `execution-environment-ee42-workflow-attributes.md`(마지막 판본 `ab66f15f`, 지금은 [`../design/tool/execution-environment-placement.md`](../design/tool/execution-environment-placement.md)))가
남긴 열린 질문 가운데 이 변경 밖으로 결과가 번지는 것이다. 결정 항목 여섯(EE-6 · EE-7 · EE-8 · EE-12 · EE-13 ·
EE-14)은 2026-09-29 에 메인테이너가 결정했다. 결정은 남은 일을 없애지 않고 확정할 뿐이므로(`README.md` 규칙 넷) 여섯 다 열림으로 센다. 결정 전에 전제를 소스로
확인했고, 그중 셋(EE-7 · EE-12 · EE-13)은 착수 범위가 항목의 서술보다 크다는 것이 드러나 각 결정문에 적었다.
워크플로 격리 브랜치를 다룬 다섯(EE-8 · EE-25 · EE-27 · EE-28 · EE-29)은 2026-09-29 에 한 변경에서 닫았다. 그중 EE-8 이
결정 항목이었으므로 결정됨이되 열린 항목은 이제 다섯이다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `workflow-isolation-hardening.md`(마지막 판본 `a9271037`, 지금은 [`../design/tool/execution-environment-isolation.md`](../design/tool/execution-environment-isolation.md)) 에 있었다. EE-46 · EE-47 는
그 설계의 열린 질문(Q5, Q1 · Q4) 가운데 이 변경 밖으로 결과가 번지는 것을 옮긴 것이다. EE-43~EE-45 는 같은 시기에
EE-42 를 다룬 변경이 먼저 썼으므로 이 둘은 EE-46 부터 번호를 받았다. 프로비저닝 실패 경로의 누수 둘(EE-21 · EE-23)은
2026-09-30 에 한 변경에서 닫았다. 훅을 다룬 둘(EE-9 · EE-12)은 2026-10-03 에 한 변경에서 닫았다. 그중 EE-12 가 결정
항목이었으므로 결정됨이되 열린 항목은 이제 넷이다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `execution-environment-ee9-ee12-hook-environment.md`(마지막 판본 `0f7a0c73`, 지금은 [`../design/hook/hook-environment.md`](../design/hook/hook-environment.md))
에 있었다. EE-48~EE-52 는 그 설계의 §8 과 열린 질문(Q1 · Q2 · Q3) 가운데 이 변경 밖으로 결과가 번지는 것을 옮긴 것이다.
백그라운드 명령의 종료와 수명을 다룬 둘(EE-7 · EE-13)은 2026-10-03 에 한 변경에서 닫았다. 둘 다 결정 항목이었으므로
결정됨이되 열린 항목은 이제 둘(EE-6 · EE-14)이다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `execution-environment-ee13-ee7-background-lifecycle.md`(마지막 판본 `ab012834`, 지금은 [`../design/tool/background-commands.md`](../design/tool/background-commands.md))
에 있었다. EE-53~EE-59 는 그 설계의 §8(EE-53~EE-56), 설계 리뷰(EE-57), 열린 질문(Q4 → EE-58, Q5 · Q1 → EE-59) 가운데 이
변경 밖으로 결과가 번지는 것을 옮긴 것이다. aimon-sandbox 에 미치는 영향은 EE-59 에 모았다. `Environment` 를 없앤
EE-14 는 2026-10-03 에 닫았다. 결정 항목이었으므로 결정됨이되 열린 항목은 이제 하나(EE-6)다. 그 변경의 설계와 구현이
설계에서 벗어난 점은
옛 `execution-environment-ee14-user-locale.md`(마지막 판본 `82bcca30`, 지금은 [`../design/tool/execution-environment.md`](../design/tool/execution-environment.md))
에 있었다. EE-60 · EE-61 은 그 설계가 드러낸 사실(§2.3)과 열린 질문(Q1 → EE-60, Q7 → EE-61) 가운데 이 변경 밖으로 결과가
번지는 것을 옮긴 것이고, 외부 저장소에 미치는 영향은 EE-1 에 더했다. EE-62 는 PR #206 의 리뷰가 짚은, 이 변경 전부터 있던 문서
공백이다. 한 런타임을 나눠 쓰는 실행들 사이의 경계를 다룬 셋(EE-49 · EE-51 · EE-58)은 2026-10-04 에 한 변경에서 닫았다.
EE-51 은 그 변경 직전에 메인테이너가 방향(fail-closed)을 정한 결정 항목이었고, 결정과 닫힘이 한 변경 안에 있어 "결정됨이되
열림" 구간을 지나지 않았다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md`(마지막 판본 `ab012834`, 지금은 [`../design/hook/hook-environment.md`](../design/hook/hook-environment.md))
에 있었다. EE-63~EE-69 는 그 설계의 §8 과 열린 질문(Q8 → EE-63, Q4 → EE-64, Q3 → EE-66, Q5 → EE-67), 설계 리뷰(EE-69) 가운데
이 변경 밖으로 결과가 번지는 것을 옮긴 것이고, 외부 저장소에 미치는 영향은 EE-1 과 EE-59 에 더했다. EE-70 · EE-71 은 같은
변경의 PR(#207) 리뷰가 짚은 것 가운데 사람의 결정이 필요해 고치지 않은 둘이다 — 포크의 `onStart` 결과를 따를지(EE-70), 시작
시 `hooks.json` 파싱 실패로 시작을 멈출지(EE-71). 같은 리뷰의 나머지 지적은 그 PR 에서 고쳤고 설계 노트 §10.7 에 있다.
그 둘은 2026-10-04 에 메인테이너가 **막는 쪽**으로 정했고 같은 날 한 변경에서 닫았다 — EE-51 처럼 결정과 닫힘이 한 변경
안에 있어 "결정됨이되 열림" 구간을 지나지 않았다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `execution-environment-ee70-ee71-fail-closed.md`(마지막 판본 `142dd9ae`, 지금은 [`../design/hook/hook-fail-closed.md`](../design/hook/hook-fail-closed.md))
에 있었다. EE-72~EE-75 는 그 설계의 열린 질문(Q2 → EE-72, Q4 → EE-73, Q3 → EE-74, Q5 · Q6 → EE-75) 가운데 이 변경 밖으로
결과가 번지는 것을 옮긴 것이고, 외부 저장소에 미치는 영향은 EE-1 과 EE-59 에 더했다. EE-59 는 2026-10-04 에 aimon-sandbox
PR #6 이 그쪽 저장소에서 닫았다 — 이 문서의 서술은 추론이었고, 그쪽 소스로 확인하니 여럿이 틀렸다(EE-59 의 닫힘 절). 같은
변경으로 EE-1 의 샌드박스 쪽도 끝났고, 남은 aimon-browser · aimon-ops 쪽은 같은 날 메인테이너가 이 백로그의 범위에서
뺐다 — EE-1 은 그 결정으로 닫혔다.

EE-68 은 2026-10-05 에 닫았다. 항목이 열어 둔 두 갈래("적용되게 한다" · "적용되지 않는다는 것을 계약으로 확정한다") 가운데
앞쪽이다 — 재현해 보니 막는 가드가 슬래시 경로에서 통째로 사라졌고, 사용자가 직접 부르는 경로가 더 느슨한 것을 계약으로
남길 이유가 없었다.

EE-80 은 2026-10-07 에 닫았다 — 2026-10-05 에 절반(신호를 쥔 발화 자리)을 실었고, 나머지 여섯 이벤트를 이번에 이벤트마다 따로
정했다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `hook-shell-cancellation-ee80.md`(마지막 판본 `2a1a59b2`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) 에 있다. EE-93~EE-97 은 그
설계의 열린 질문(Q5 · Q4 → EE-93, Q2 → EE-94, Q6 → EE-95 · EE-96, Q3 → EE-97) 가운데 이 변경 밖으로 결과가 번지는 것을 옮긴
것이다.

그 다섯(EE-93~EE-97)은 2026-10-07 에 한 변경에서 항목마다 따로 결론을 냈다 — 셋(EE-94 · EE-95 · EE-97)은 짓고 닫았고,
EE-93 은 값싼 절반 둘만 짓고 남은 것("도는 슬래시 명령은 멈출 수 없다")으로 좁혀 열어 두었으며, EE-96 은 짓지 않기로 하고
이유를 적었다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) 에
있다. EE-98~EE-100 은 그 설계의 열린 질문(Q1 · Q2 → EE-98)과 설계 리뷰(EE-99 · EE-100) 가운데 이 변경 밖으로 결과가 번지는
것을 옮긴 것이다. EE-98 은 2026-10-08 에 메인테이너가 정했고 같은 변경에서 닫았다 — 기본값을 뒤집고 옵션을 없앴다: 보고
이벤트의 셸 명령은 인터럽트에 멈추지 않는다. 그 결정이 EE-80 과 EE-97 의 닫힘 노트에 적힌 것 일부를 사실이 아니게 했으므로
두 항목에 날짜 붙은 절을 더했다. EE-101 은 그 결정이 짓지 않고 남긴 반대쪽 옵션이다.

EE-102 는 GitHub 이슈 #252 — 실행 환경 제공자가 "이번 실행" 의 호출자 옵션을 볼 수 없다 — 를 2026-10-17 에 한 변경에서
등록하고 닫은 것이다. 그 변경의 설계와 구현이 설계에서 벗어난 점은
옛 `execution-environment-ee102-request-attributes.md`(마지막 판본 `e4b5d91a`, 지금은 [`../design/tool/execution-environment-placement.md`](../design/tool/execution-environment-placement.md))
에 있었다. EE-103~EE-105 는 그 설계의 열린 질문(Q1 · Q5 → EE-103, Q6 → EE-104)과 설계 리뷰(EE-105) 가운데 이 변경 밖으로
결과가 번지는 것을 옮긴 것이고, Q3 은 EE-30 에 한 줄로 더했다.

EE-106~EE-108 은 환경의 알림을 모든 도구 결과에 싣게 한 변경(#254, 2026-10-17)의 승인된 설계
(옛 `execution-environment-notices.md`(마지막 판본 `ac200e6f`, 지금은 [`../design/tool/execution-environment.md`](../design/tool/execution-environment.md)))가 남긴 열린 질문과 그
설계 리뷰 가운데 이 변경 밖으로 결과가 번지는 것을 옮긴 것이다(Q6 → EE-106, Q2 · Q3 · 리뷰 → EE-107, Q4 → EE-108). 그
변경 자체는 백로그 항목이 아니었으므로 여기서 닫힌 항목은 없다.

2026-10-18 에 aimon-sandbox `main`(`80b9998`)을 읽고 이 문서를 그쪽에 맞췄다. EE-43 은 닫았다 — 그쪽의 기본 바인딩이 처음부터
부모의 슬롯을 따르고 있었다. EE-107 은 셋 가운데 둘을 그쪽이 정했고(PR #29 까지), 그쪽이 풀 수 없는 인라인 `/skill`
갈래만 남겨 제목을 좁혔다. 트리거가 샌드박스 제공자에 걸려 있던 다섯(EE-30 · EE-48 · EE-52 · EE-81, 그리고 EE-30 에 매인
EE-63)에는 트리거가 왔다는 날짜 붙은 줄을 더했다. 결정은 하나도 내리지 않았고, 그중 셋(EE-48 · EE-52 · EE-81)은 오늘의
제공자로는 항목이 걱정한 결과가 아직 다 나지 않는다는 것도 함께 적었다.

그 셋(EE-48 · EE-52 · EE-81)은 같은 날 메인테이너의 결정 — 훅은 그 훅이 말하는 실행의 환경에서 돌고, 호스트는 실행이 없을
때만 쓴다 — 으로 한 변경(#273)에서 닫았다. 결정과 닫힘이 한 변경 안에 있어 "결정됨이되 열림" 구간을 지나지 않았다. 그
변경의 설계(승인본, 영어)와 구현이 설계에서 벗어난 점은
옛 `execution-environment-ee48-ee52-ee81-hooks-in-environment.md`(마지막 판본 `56efb5f6`, 지금은 [`../design/hook/hook-environment.md`](../design/hook/hook-environment.md))
에 있었다. EE-109~EE-112 는 그 설계의 실패 모드(F12 → EE-109), 새 항목 후보(§8 → EE-110), aimon-sandbox 후속 작업과 열린 질문
(§8 · Q1 → EE-111, Q3 → EE-112) 가운데 이 변경 밖으로 결과가 번지는 것을 옮긴 것이다.

EE-109 는 2026-10-19 에 한 변경(#275)에서 닫았다. 목표는 메인테이너가 정한 대로 **권한 경계가 아니라 좁히기**였다 — 스테이징
사본은 매 호출 검증하고, 정책 훅의 파일은 바이트로 셸에 넘겨 그 실행만의 디렉터리에 둔다. 같은 변경에서 EE-111 도 닫았다
(aimon-sandbox#31 이 aimon-sandbox#32 로 합쳐졌다 — 정리만 남아 있던 항목이다). 그 변경의 설계(승인본, 영어)와 구현이 설계에서
벗어난 점은
옛 `execution-environment-ee109-hook-tamper-narrowing.md`(마지막 판본 `4be61093`, 지금은 [`../design/hook/hook-tamper-boundary.md`](../design/hook/hook-tamper-boundary.md))
에 있었다. EE-113~EE-116 은 그 설계의 권한 경계 조건(§7 → EE-113), aimon-sandbox 후속 작업과 열린 질문(§8 · Q5 · Q7 · Q8 →
EE-114), 그리고 열린 질문 Q6 → EE-115, Q3 → EE-116 을 옮긴 것이다.

aimon-sandbox 가 실행 디렉터리를 구현하며(aimon-sandbox PR #35) 드러난 코어 쪽 후속 넷(F1–F4)은 2026-10-19 에 한 변경(#283)에서
닫았고, EE-114 아래 "후속" 에 적었다. 그 변경의 설계(승인본, 영어)와 구현이 설계에서 벗어난 점은
옛 `execution-environment-283-run-directory-followups.md`(마지막 판본 `c9a12620`, 지금은 [`../design/hook/hook-tamper-boundary.md`](../design/hook/hook-tamper-boundary.md))
에 있었다. EE-117 · EE-118 은 그 설계의 열린 질문(Q2 → EE-117, Q4 · Q3 → EE-118)을 옮긴 것이다.

---

## EE-1 — 외부 도구 제공자 둘이 컴파일되지 않는다 · **닫힘** *(2026-10-04)*

**무엇을.** aimon-sandbox 의 `OrcaSandboxToolProvider` 와 aimon-browser 의 `OrcaBrowserToolProvider` 를 새 SPI 로 옮긴다.

**왜.** 둘 다 `OrcaToolProviderContext.getFileSystem()`(브라우저는 `getCredentialStore()` 와 함께)을 읽는데, 이 메서드는
삭제되었다(설계 §6). 다음 코어 릴리스를 올리는 순간 두 저장소의 빌드가 깨진다. 샌드박스는 워크스페이스 샌드박스 설계에서
샌드박스 전용 실행 도구가 모두 없어지고(명령·파일은 코어 도구가 샌드박스 환경에서 처리한다) 슬롯 수명을 다루는
오케스트레이터 도구(`SandboxList`·`SandboxStart`·`SandboxStop`)만 남아 실행마다
`EXECUTION_ENVIRONMENT` 에서 바인딩을 꺼내고, 브라우저는 산출 파일을 `env.fileSystem()` 에, artifact 는 §9.3 경로로 보내야 한다.

**`Environment` 삭제(EE-14)도 같은 릴리스에 실린다** *(2026-10-03 추가)*. 두 저장소가 새 코어로 올라올 때 `Environment` /
`getEnvironment()` / `ENVIRONMENT_KEY` 도 `UserLocale` / `getUserLocale()` / `USER_LOCALE` 로 함께 고친다. 로컬 체크아웃에서
확인한 범위에서(aimon-sandbox `bb6c877` 2026-09-30, aimon-browser `d590703` 2026-09-16, aimon-memory `784bfeb` 2026-09-21)
aimon-sandbox 는 테스트 `OrcaRuntimeSandboxE2ETest` 한 곳에서 `Environment.createDefault()` 를 쓰고(main 에는 없다),
aimon-browser 와 aimon-memory 는 쓰지 않는다. aimon-ops(`22576b7a` 2026-07-08)는 테스트 둘
(`RenderPayloadCollectorHookTest`, `SlackTodoStatusHookTest`)에서 쓰지만 aimon-core 0.1.18 에 고정되어 있어, 코어를
올릴 때에야 깨진다. **원격의 최신 상태와 열린 브랜치는 확인하지 못했다.** 그 테스트 한 줄을 누가
언제 고치는지는 이 저장소에서 정할 수 없다. 옛 코어로 빌드된 jar 를 새 코어와 함께 돌리면 `NoClassDefFoundError` /
`NoSuchMethodError` 다.

**격리 경계 묶음(EE-49 · EE-51 · EE-58)도 같은 릴리스에 실린다** *(2026-10-04 추가)*. 외부 저장소가 따라와야 하는 것은
넷이다. (1) **서브에이전트를 스폰하는 도구**(aimon-browser 에 있다면)는 포크의 훅 레지스트리를
`HookRegistryAccess.of(toolContext)` 에서 먼저 얻어야 한다 — 생성자에서 받은 런타임 레지스트리를 넘기면 스킬 포크 안에서
그 스킬의 훅(가드 포함)이 그 하위 트리에서 조용히 꺼진다. 에이전트 범위 러너의 `runInBackground` 를 직접 부르는 도구는
`HookRegistryAccess.activeSkillGuards(toolContext)` 가 비어 있지 않으면 거절해야 한다. (2) `SkillHookActivator` 를 구현했다면
`activate(Skill, ToolContext)` 로 바꾼다. `SkillForkExecutor` 를 구현했다면 컨텍스트의 레지스트리로 포크를 돌려야 한다.
(3) `ShellActionExecutor` 를 구현했다면 `ShellHookOutcome.notObserved()` 가 없어졌으므로 `notRun(cause, detail)` 로 원인을
싣는다. (4) `BackgroundBashManager.start` · `find` · `kill` 을 직접 부르거나 `BackgroundBashStore` 를 구현했다면 EE-59 의
덧붙임을 볼 것. **이 목록은 추론이다** — 구현할 때 두 저장소의 체크아웃을 보지 않았고 코어의 SPI 에서 끌어냈다(규칙 둘).

**EE-70 · EE-71 도 같은 릴리스에 실린다** *(2026-10-04 추가)*. 시그니처는 바뀌지 않았고 따라올 것은 동작 둘이다. (1)
`HookHotReloadBootstrap.start()` 나 `HookRegistryReloader.bootstrap()` 을 부르는 호스트는 깨졌거나 읽을 수 없는 `hooks.json`
에서 **`HookConfigParseException` 을 받는다** — 전에는 WARN 후 파일 훅 없이 떴다. `bootstrap()` 의 `false` 나
`isBootstrapSucceeded()` 를 검사하던 코드는 죽은 분기가 된다(EE-75). (2) 외부 도구가 스폰한 포크도 `onStart` 훅이 막으면
시작하지 않고 실패 결과로 돌아온다 — 실패한 포크를 이미 다루고 있다면 할 일이 없다. 커스텀 `SubagentExecutor` 는 영향이
없다(코어의 `DefaultSubagentExecutor` 만 바뀌었다). 이 덧붙임도 추론이다.

**어디.** 두 외부 저장소. 코어 쪽 SPI 는 `modules/aimon-core/src/main/java/at/aimon/core/agent/orca/tool/OrcaToolProviderContext.java`.

**언제 다시 볼까.** 이 변경이 들어간 코어를 두 저장소가 처음 의존할 때.

**샌드박스 쪽은 끝났다** *(2026-10-04 추가)*. aimon-sandbox PR #6(머지 `2b70370`)이 그쪽을 코어 main `61604b4` 에 맞췄다.
그쪽 소스로 확인한 결과 위 서술의 샌드박스 부분은 대부분 낡은 추론이었다. (1) `OrcaSandboxToolProvider` 는 **아직 구현되지
않았다**(그쪽 설계 §18 5단계) — `getFileSystem()` 을 읽는 코드가 없어 옮길 것이 없고, 새 SPI 에 맞춰 처음부터 쓰게 된다.
(2) `Environment.createDefault()` 는 테스트 `OrcaRuntimeSandboxE2ETest` 한 곳뿐이었고 고쳤다. (3) 격리 경계 묶음의 덧붙임
(서브에이전트 스폰, `SkillHookActivator` · `SkillForkExecutor` · `ShellActionExecutor` 구현, `BackgroundBashManager.start` ·
`find` · `kill` 직접 호출, `BackgroundBashStore` 구현)은 그쪽에 해당하는 코드가 없다 — main 에서는 코어의
`NoOpShellActionExecutor` 를 쓰는 곳 하나뿐이다. (4) EE-70 · EE-71 덧붙임(`HookHotReloadBootstrap` /
`HookRegistryReloader` 호출, 외부 도구가 스폰하는 포크)도 그쪽에 해당하는 코드가 없다.
동작 쪽 결과는 EE-59 에 있다.

출처: 계획 §8 "Public-SPI breaks".

### 닫힘 (2026-10-04)

**샌드박스 쪽은 고쳐서, 나머지는 범위에서 빼서 닫는다.** 샌드박스 쪽은 위 덧붙임대로 aimon-sandbox PR #6 이 끝냈다. 남은
둘 — aimon-browser 를 새 코어로 옮기는 일(`OrcaBrowserToolProvider` 의 `getFileSystem()` · `getCredentialStore()`, 격리 경계와
EE-70 의 덧붙임)과 aimon-ops 의 테스트 두 곳(`RenderPayloadCollectorHookTest` · `SlackTodoStatusHookTest` 의
`Environment.createDefault()`) — 은 메인테이너가 2026-10-04 에 **이 백로그에서 추적하지 않기로** 했다. 코어 릴리스는 그 둘을
기다리지 않는다.

그래서 사실은 그대로 남는다: 이 변경들이 들어간 코어(0.3.1)를 aimon-browser 가 그대로 의존하면 컴파일이 깨지고, 옛 코어로
빌드된 그 jar 를 새 코어와 함께 돌리면 `NoSuchMethodError` / `NoClassDefFoundError` 다. aimon-ops 는 aimon-core 0.1.18 에
고정되어 있어 코어를 올리기 전까지는 영향이 없다. 위 서술(무엇을 바꿔야 하는지)은 그 저장소들이 새 코어로 올라올 때의
참고로 남긴다 — 추론이고, 두 저장소의 소스로 확인하지 않았다. `CHANGELOG.md` `[Unreleased]` 의 외부 저장소 문장도 같은
날 이 결정에 맞췄다.

## EE-2 — 공급 VFS 배치에서 스테이징 사본을 호스트 셸이 못 보고, 사본이 쌓인다 · **열림**

**무엇을.** `FileSystemSpec.supplied` / `.factory`(GridFS·S3) 배치의 스테이징과 셸을 정한다 — 별도 제어 저장소를
요구하거나, 셸을 원격 쪽으로 보내거나, 스테이징 영역을 제공자마다 나눠 스윕한다.

**왜.** 그 배치에서 로컬 제공자는 `.fileSystem(vfs)` 모드로 돈다. 사본은 원격 VFS 의 `/.aimon-staged/…` 에 쓰이므로 파일
도구는 읽지만 호스트 `LocalShell` 은 못 본다 — `bash ${AIMON_SKILL_DIR}/x.sh` 가 실패한다. 이 배치에서 셸 경로가 원래
안 맞던 한계(`execution-environment-staging.md` §1)가 명시된 것이다. 그리고 공유 VFS 는 다른 런타임이 쓰는 중일 수 있어 시작 스윕을 하지 않으므로,
사본은 서로 다른 스킬 버전 수만큼 쌓인다.

**어디.** `modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/assemble/StackAgentRuntimeProvisioner.java` 의
`createStores`, `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalExecutionEnvironmentProvider.java`
의 `sweepStaging` 호출 조건.

**언제 다시 볼까.** 공급 VFS 배치에서 스킬 스크립트를 셸로 돌려야 할 때, 또는 원격 저장소의 `.aimon-staged/` 가 눈에 띄게
커질 때.

출처: 계획 §9 Q11 · Q16.

## EE-3 — 로드 뒤 디스크에서 고친 스킬은 재시작 전까지 스테이징이 실패한다 · **닫힘** *(2026-10-05)*

**무엇을.** 스테이징 중 내용이 달라진 스킬을 **다시 키를 매겨**(복사하며 계산한 해시로) 스테이징하거나, CLI·부트스트랩에
사용자 레이어 스킬 재적재 경로를 둔다.

**왜.** `contentKey` 는 레지스트리가 스킬을 읽을 때 한 번 계산된다(설계 §4.4). `stage()` 는 복사하는 바이트를 다시
해시해 키와 다르면 `StagingException` 을 던진다 — 새 바이트를 옛 키로 저장하지 않으려는 것이다. 그런데 CLI 와 부트스트랩
main 에는 `reloadSkill` / `reloadAll` 을 부르는 경로가 없다. 사용자가 `.aimon/skills/foo/scripts/x.sh` 를 고치면 그 스킬은
프로세스를 재시작할 때까지 호출마다 실패한다. 예전에는 고친 스크립트가 그냥 돌았다. 오류 문구는 "재시작하거나 스킬
레지스트리를 다시 읽으라" 고 할 수 있는 일을 말한다(리뷰 3 의 비차단 지적).

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalStaging.java` 의 `copy` 끝.

**언제 다시 볼까.** 사용자가 이 오류를 처음 보고할 때, 또는 스킬 hot-reload 를 붙일 때.

출처: 계획 §7 "Host skill directory edited without a registry reload" · 리뷰 3.

### 닫힘 (2026-10-05)

적재한 키와 맞지 않는 소스는 실패시키지 않고 **다시 훑어 지금 내용의 키로** 스테이징하고 WARN 을 한 번 남긴다(`e3a34f43`).
항목의 두 처방 가운데 "다시 키를 매긴다" 쪽이다.

- **처방을 그대로 쓰지는 않았다 (규칙 다섯).** "복사하며 계산한 해시로 마무리" 하면 적재 시점의 파일 목록에 새 바이트를 채운
  사본이 된다 — 어떤 재적재도 계산하지 않는 키이고, 추가된 파일을 놓치고, 바뀐 `.stageignore` 를 무시한다. 임시 사본을 버리고
  소스를 다시 훑는다.
- **검사가 지키던 것은 하나였고 그대로 지켜진다.** 바이트는 자기 해시가 아닌 키 아래에 저장되지 않는다. `contentKey` 를 읽는
  곳은 `LocalStaging` 뿐이다.
- **항목보다 좁았다 (규칙 둘).** 스테이징이 실패한 것은 적재된 키의 사본이 **아직 없을 때**뿐이었다. 한 번 쓴 스킬은 옛 사본이
  조용히 제공되고 수정은 보이지 않는다 — 이것은 그대로이며 `editedAfterTheFirstCopyKeepsTheLoadedCopy` 가 고정한다.
- 파싱된 `SKILL.md` 본문은 재적재·재시작 때만 바뀐다. 모델이 옛 본문을 따르며 새 스크립트를 돌릴 수 있다(설계 §4.4 에 적었다).
- EE-26 의 브랜치 경로(`stageCopy`)도 같은 코드를 탄다.

- **다시 훑는 것은 `StagedResource.scan` 이 만든 리소스뿐이다 (리뷰가 잡았다, `a9f92304`).** 첫 구현은 어떤 리소스든 소스
  디렉터리 **전체**를 다시 훑었다. 공개 빌더로 파일 일부만 적어 만든 리소스(`files=[run.sh]`)는 `run.sh` 가 바뀌면 적지 않은
  `credentials.env` 까지 `.aimon-staged/` 로 복사됐다 — 모델의 파일 도구와 셸이 읽는 자리다. 출하되는 조립은 `scan()` 만
  쓰므로 닿지 않았다. 손으로 만든 리소스는 이제 EE-3 이전처럼 거절한다.
- 적재 시점에 크기 상한을 넘은 스킬도 다시 훑는다(`897e9741`). 전에는 오류가 "`.stageignore` 로 큰 파일을 빼라" 고 말하는데
  그렇게 해도 재시작 전까지 같은 오류였다. 거절되는 호출의 비용은 목록 한 번과 파일당 메타데이터 한 번이고 내용은 읽지 않는다.

**남은 것.** 첫 사용 뒤의 수정은 재시작 전까지 보이지 않는다. CLI · 부트스트랩의 재적재 경로는 여전히 없다.

## EE-4 — `.aimon-staged/` 를 `.gitignore` 에 넣는 코드가 없다 · **닫힘** *(2026-10-05)*

**무엇을.** 로컬 제공자가 `.aimon-staged/.gitignore`(`*`)를 쓰거나, CLI 에 프로젝트 초기화를 둔다.

**왜.** 설계 §9.2 는 "CLI 의 프로젝트 초기화가 `.gitignore` 에 넣는다" 고 적지만 그런 초기화는 없다. 지금은 문서가 사용자에게
직접 넣으라고 안내한다. 넣지 않으면 스테이징 사본이 사용자 저장소의 `git status` 에 뜬다.

**어디.** 없음(추가할 자리는 `LocalExecutionEnvironmentProvider` 또는 CLI 조립).

**언제 다시 볼까.** 사용자 저장소에 사본이 커밋되었다는 보고가 있을 때.

출처: 계획 §9 Q4.

### 닫힘 (2026-10-05)

항목이 열어 둔 두 갈래 가운데 앞쪽(로컬 제공자가 쓴다)을 골랐다. 계획 §9 Q4 가 이미 "프로젝트 초기화가 필요 없다" 는
이유로 권장한 쪽이다. `LocalStaging` 이 **처음 복사할 때** `{stagingRoot}/.gitignore` 에 `*` 를 쓴다. 이미 파일이 있으면
건드리지 않고, 쓰기에 실패하면 WARN 만 남기고 스테이징은 계속한다. 복사할 것이 없는 경로(워크스페이스 안 스킬을 그대로
돌려주는 경우)는 스테이징 영역을 만들지 않으므로 이 파일도 만들지 않는다. `*` 는 그 파일 자신도 가리므로 저장소에는
아무것도 남지 않는다. 시작 스윕은 스테이징 루트 바로 아래의 **디렉터리**만 보므로 이 파일을 지우지 않는다.

이름이 `.gitignore` 인 리소스는 이제 거부한다 — 그 이름의 디렉터리가 이 파일과 같은 자리를 다툰다. 스킬 이름 검증
(`SkillValidator`)은 이런 이름을 막지만 `StagedResource` 를 직접 만드는 SPI 코드는 그 검증을 거치지 않는다.

착수해 보니 항목의 서술과 달랐던 것.

1. **근거(규칙 둘)는 참이었다.** main 소스에서 `.gitignore` 를 쓰는 코드는 없었고(`StageIgnore` · `HookConfigSource` 는
   문법이나 문서 언급뿐이다), 스킬 가이드가 사용자에게 직접 넣으라고 안내하고 있었다. 그 문장은 이 변경에서 고쳤다
   (`docs/features/skill/builtin-agent-skill-guide.md` · `.en.md`). 설계 §9.2 의 "CLI 의 프로젝트 초기화" 문장은 설계 시점
   기록이라 그대로 두었다 — 구현 문서 §1 의 9번과 §10.4 가 그 차이를 적고 있고, §10.4 의 "no code writes it" 는 그
   시점의 사실이다.
2. **이 항목은 EE-37 의 전제 하나를 없앤다.** EE-37 은 미리 심어 둔 사본의 출처로 "복제한 저장소" 를 들었고 그 경로가 이
   항목이었다. 다만 `.gitignore` 는 이미 커밋된 사본을 지우지 않고, 셸로 심는 경로는 남는다 — 그래서 EE-37 은 따로 닫았다.

테스트: `LocalExecutionEnvironmentProviderStagingTest` — `stagingAreaIgnoresItself`(첫 복사 뒤 `*` 가 있다),
`existingGitignoreKept`(사용자 파일은 그대로), `gitignoreNameRefused`. 앞의 것과 마지막 것은 고치기 전 코드에서 실패했다.
`markerLastAndSkip` 은 쓰기 횟수를 세므로 이 파일의 쓰기를 빼고 센다.

## EE-5 — stamp 의 etag: GridFS 는 과민하고 로컬은 없다 · **닫힘** *(2026-10-05)*

**무엇을.** GridFS 에 내용 해시 etag 를 두고(드라이버 5.x 에서 `md5` 가 없어졌다), 로컬 파일 시스템에 선택형 내용 해시 etag 를
둘지 정한다.

**왜.** GridFS 의 etag 는 파일 문서의 `ObjectId` 다. 쓸 때마다 바뀌므로 내용이 같아도 "바뀌었다" 로 판정한다 — 안전한
오탐이다. 로컬은 etag 없이 크기+mtime 을 쓴다. APFS/ext4 는 나노초라 괜찮지만 초 단위 mtime 인 파일 시스템(HFS+, 일부 네트워크
마운트)에서는 같은 초, 같은 크기의 재작성을 놓친다.

**어디.** `modules/aimon-filesystem-gridfs/src/main/java/at/aimon/filesystem/core/gridfs/GridFSFileSystem.java` 의
`getMetadata`, `modules/aimon-core/src/main/java/at/aimon/core/environment/FileStamp.java`.

**언제 다시 볼까.** 초 단위 mtime 파일 시스템에서 낡은 쓰기가 통과했다는 보고가 있을 때, 또는 GridFS 에서 "Read it again"
이 불필요하게 잦을 때.

GridFS etag 가 설계 §7 의 "GridFS(md5)" 와 다르다는 점은 빌드 리뷰 3 이 짚었고, 계획 §10.2 에 차이로 적었다.

출처: 계획 §9 Q6 · Q7 · 빌드 리뷰 3.

### 닫힘 (2026-10-05)

GridFS 의 etag 는 업로드 뒤 `metadata.contentSha256` 에 적은 `sha256:<hex>` 다. 그 키가 없는 문서(옛 파일, 롤링 배포 중의 옛
노드, 해시 기록 직전)는 전처럼 `ObjectId` 를 돌려주고 이관은 없다 — 접두어가 달라 두 모양은 같다고 비교되지 않으므로 섞여도
최악은 예전의 안전한 오탐이다. 로컬 파일 시스템에는 선택형 내용 해시 etag 가 생겼다(기본 꺼짐,
`LocalFileSystemConfig.Builder.contentHashEtag`, `ExecutionEnvironmentSpec.Builder.contentHashStamps`) (`a7420e9b`).

- GridFS 통합 테스트는 Docker 로 **실제로 돌렸다**(167건). 고치기 전 `GridFSFileSystemEtagTest` 8건 중 3건이 실패했다.
- **비용은 항목이 적은 것보다 넓다 (규칙 셋).** 해시는 `getMetadata` 에서 계산되므로 stamp 뿐 아니라 `WorktreeMerge` ·
  `ArtifactArchive` 의 조회도 파일 전체를 읽는다.
- 로컬 테스트는 옵션이 생기기 전에는 컴파일되지 않아 실패를 보지 못했다. `defaultHasNoEtagAndMissesTheRewrite` 가 mtime 을
  되돌려 틈을 어느 디스크에서나 재현한다.

**남은 것.** 로컬 옵션은 부트스트랩 스펙으로만 켠다 — 스타터 프로퍼티 · CLI 키는 없다(EE-87).

## EE-6 — 번들 스킬 머티리얼라이저를 은퇴시킬지 · **열림 · 결정됨** *(2026-09-29)*

**무엇을.** 클래스패스 저장소가 직접 스테이징할 수 있게 되었으니, 시작 시 `.aimon/bundled-skills` 로 복사하는
`BundledSkillMaterializer` 를 없앤다.

**왜.** 머티리얼라이즈된 사본은 이제 파일 도구가 읽지 못하는 제어 저장소에 있고, 모델에게는 다시 `.aimon-staged/` 로
복사되어 간다. 스킬 한 버전당 복사가 한 번 더 있는 셈이다. 없애려면 부트스트랩 레이어 구성, `StackPaths`, 스타터의 AOT 힌트
(`AimonRuntimeHints`), 문서화된 디렉터리 배치가 함께 바뀐다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/repository/BundledSkillMaterializer.java`,
`OrcaAgentRuntimeFactory.buildMaterializedSkillRegistry`.

**언제 다시 볼까.** 시작 시간이나 제어 저장소 용량이 문제가 될 때.

출처: 계획 §9 Q17.

**결정 (2026-09-29) — 지금은 은퇴시키지 않는다. 메인테이너가 골랐다.** 비용은 시작할 때 스킬 한 버전당 복사가 한 번 더 있는
것뿐이고, 없애는 쪽은 부트스트랩 레이어 구성 · `StackPaths` · `AimonRuntimeHints` · 문서화된 디렉터리 배치를 함께 바꾼다.
재검토 트리거(시작 시간 · 제어 저장소 용량)는 그대로 둔다 — 결정되었지만 그 트리거를 지키는 자리로 열려 있다.

## EE-7 — 부트스트랩의 제공자는 런타임마다 하나이고, 축출과 함께 닫힌다 · **닫힘** *(2026-10-03)*

**무엇을.** 제공자를 애플리케이션 수명으로 두고 런타임별 축출 훅을 붙일지 정한다.

**왜.** 설계 §4.3 은 제공자를 Application 수명으로 적지만, 부트스트랩은 워크스페이스를 런타임마다 만들므로 제공자도 런타임마다
만들고 그 런타임의 teardown 싱크가 닫는다. 그래서 축출된 테넌트의 백그라운드 `Bash` 작업은 셸을 잃고 `BashOutput` 이 셸이
닫혔다는 오류를 보고한다. 예전에 `ownedShell` 이 런타임과 함께 닫히던 것과 같은 동작이다.

**어디.** `StackAgentRuntimeProvisioner.createProvider`.

**언제 다시 볼까.** 축출이 잦은 멀티테넌트 배포에서 백그라운드 명령이 끊긴다는 보고가 있을 때.

출처: 계획 §9 Q15.

**결정 (2026-09-29) — 제공자를 애플리케이션 수명으로 올리고, 런타임 축출에는 그 런타임 몫만 정리하는 훅을 단다(설계 §4.3
과 맞춘다). 메인테이너가 골랐다.**

**결정 전에 확인한 전제 (규칙 넷).** 둘이 이 항목의 서술보다 크다.

1. 제공자가 런타임마다 생기는 것은 부트스트랩의 선택만이 아니다. `LocalExecutionEnvironmentProvider` 는 워크스페이스 루트
   하나에 묶여 만들어지고(`StackAgentRuntimeProvisioner.createLocalStores` 가 런타임별 `workspaceRoot(workspace)` 를 넘긴다),
   팩토리 배치의 SPI 도 `AgentRuntimeId` 를 받아 제공자를 돌려주는 함수다(`createProvider`, 2026-09-29 기준 301~325행). 제공자
   하나가 여러 런타임을 받으려면 **요청의 런타임으로 워크스페이스를 고르게** 바뀌어야 하고, 팩토리 SPI 의 모양도 바뀐다.
2. 제공자만 올려서는 축출 뒤 백그라운드 명령을 되찾지 못한다. 작업 목록인 `BackgroundBashManager` 는
   `OrcaBashToolProvider`(41행)가 런타임의 `ToolRegistry` 마다 새로 만든다 — agent-scoped 다. 축출된 런타임이 다시 만들어지면
   셸이 살아 있어도 새 `BashOutput` 은 옛 task id 를 모른다. 결정의 목적(축출이 백그라운드 명령을 끊지 않는다)을 이루려면
   작업 목록도 런타임보다 오래 살아야 하고, 멀티 인스턴스 원칙대로라면 저장소를 인터페이스로 분리해야 한다. 다른 노드에서
   다시 열린 세션은 그 프로세스에 닿지 못하므로, 거기서는 "다른 노드에서 도는 작업" 으로 보고하는 것이 한계다.

그래서 착수 범위는 셋이다 — 제공자가 요청에서 런타임별 워크스페이스를 고르기, 축출 훅, 백그라운드 작업 목록의 수명
상향. EE-13 의 종료 도구도 같은 작업 목록에서 작업을 찾으므로 함께 설계한다.

### 닫힘 (2026-10-03)

결정대로 고쳤다. 부트스트랩의 `ExecutionEnvironmentProvider` 는 **스택당 하나**이고 스택이 끝날 때 닫힌다
(`AGENT_RESOURCES` 의 마지막). 런타임 축출이 닫는 것은 제공자가 아니라 그 런타임의 **바인딩**이다.

- **워크스페이스를 요청의 런타임으로 고른다.** 로컬 기본값은 새 `PerRuntimeLocalEnvironmentProvider`
  (`at.aimon.core.environment.impl`) — `request.agentRuntimeId()` 별 슬롯에 `LocalExecutionEnvironmentProvider` 를 하나씩
  둔다. 포크는 부모 환경 그대로다.
- **축출 훅은 핸들이다.** `ExecutionEnvironmentProvider.bindRuntime(AgentRuntimeId)`(기본 `RuntimeBinding.NONE`)를 어셈블리가
  런타임을 만들 때 가장 먼저 부르고, 돌려받은 `RuntimeBinding` 을 그 런타임의 자원으로 올린다(런타임 → 제어 저장소 →
  바인딩 순으로 닫힌다). 계약은 "그 바인딩만의 몫을 놓고, **도는 명령은 멈추지 않는다**" 다. 로컬 슬롯은 바인딩 수가 0 이
  될 때 닫힌다.
- **작업 목록이 런타임보다 오래 산다.** 스택이 `BackgroundBashManager` 를 하나 만들어 모든 런타임의 `Bash` · `BashOutput` ·
  `KillShell` 에 넘긴다(`OrcaBashToolProvider(BackgroundBashManager)`). 저장소는 `BackgroundBashStore`(인터페이스) +
  `InMemoryBackgroundBashStore`(기본)이고 메타데이터만 든다. future · 취소 신호 · 출력은 노드 로컬 핸들이다. 다른 노드의
  작업은 "다른 노드에서 도는 작업" 으로 보고한다(→ EE-53). `ToolSpec.Builder.backgroundBashStore(...)` 와 스타터의
  `BackgroundBashStore` 빈으로 바꿔 끼운다.
- **부트스트랩 SPI 의 모양이 바뀌었다.** `ExecutionEnvironmentSpec.factory(Function<AgentRuntimeId, …>)` 는 **없어졌고**,
  스택이 한 번 불러 얻은 하나를 소유하는 `provider(Supplier)` 가 생겼다. `shared(provider)` 는 그대로이고 이제 `bindRuntime`
  통지도 받는다. EE-21 의 닫힘 절이 정한 계약(코어의 `withExecutionEnvironmentProviderFactory` 는 런타임 전용 제공자를
  돌려준다)은 손대지 않았다 — 부트스트랩은 그 경로를 쓰지 않는다.

착수해 보니 결정문의 전제와 달랐던 것은 넷이다.

1. **이 항목의 "왜" 는 로컬 제공자에서 일어나지 않는다.** "축출된 테넌트의 백그라운드 작업은 셸을 잃고 `BashOutput` 이
   셸이 닫혔다는 오류를 보고한다" 고 적었지만, `LocalShell.close()` 는 본문이 비어 있고 닫힘 상태가 없다. 축출 뒤에도 명령은
   **계속 돈다.** 실제 증상은 둘이었다 — 새 런타임의 `BashOutput` 이 `Shell not found` 를 돌려주고(작업 목록이 사라졌으므로),
   명령은 아무도 추적하지 못한 채 상한까지 남는다. 로컬에서 끊기는 것은 셸이 아니라 **작업 목록**이다. "셸이 닫혔다" 는
   닫힘이 실제 동작인 셸(샌드박스)에서만 참일 수 있다. **읽어서가 아니라 돌려서 확인했다**(규칙 셋): 구현 전 코드에서
   `AimonStackBackgroundBashLifecycleTest.evictedRuntimesTaskIsFoundByItsSuccessor` 는 축출 뒤 pid 가 살아 있다는 단언을
   통과하고 그다음 줄에서 `Shell not found: bash_…` 로 실패했다.
2. **같은 `AgentRuntimeId` 의 런타임 둘이 잠시 함께 살 수 있다.** `AgentRuntimeResolver.invalidate` 는 id 를 즉시 내리고 옛
   런타임은 마지막 보유자가 놓을 때 닫는다. 그 사이의 요청은 새 런타임을 만든다. 그래서 축출 훅을 `onRuntimeEvicted(id)`
   같은 id 콜백으로 만들면 옛 런타임의 늦은 close 가 **새 런타임이 쓰는 몫을 정리한다.** 훅이 핸들인 이유이고, 파일 시스템
   팩토리가 만든 파일 시스템을 런타임의 싱크가 아니라 **슬롯이** 소유하게 된 이유다.
3. **작업 목록을 올리면 암묵적인 격리가 사라진다.** 매니저가 런타임마다 하나였을 때는 다른 런타임의 task id 를 조회할 길이
   없었다. 한 목록을 모든 테넌트가 보게 되었고 task id 는 32비트라 경계가 될 수 없으므로, 작업은 시작한 실행의
   `AGENT_RUNTIME_ID` 를 소유자로 기록하고 도구는 자기 컨텍스트의 id 와 같을 때만 찾는다. 세션으로 좁히지는 않았다(→ EE-58).
4. **올리면 쌓인다.** 끝난 작업은 영영 남되 런타임과 함께 GC 되었다. 이제는 프로세스 수명 동안 쌓이므로 끝난 지 보존
   기간(기본 24시간)이 지난 작업을 `start` 때마다 치운다. 그만큼 **끝난 작업을 조회할 수 있는 기간이 유한해졌다.**

다른 행동 변화. 다른 런타임의 task id 는 `Shell not found` 다. 실행 스레드 풀이 `BashTool` 에서 매니저로 옮겨 갔다
(`BashTool.close()` · `shutdown()` 은 아무것도 하지 않는다). 그리고 스택이 닫힐 때 도는 백그라운드 명령이 **멈춘다** — 새
단계 `TeardownPhase.BACKGROUND_COMMANDS`(`AGENT_RUNTIMES` 뒤, `AGENT_RESOURCES` 앞). 전에는 스택이 닫혀도 남았다.

남긴 것: 부트스트랩을 거치지 않는 조립은 기본이 여전히 agent-scoped 매니저이고 `bindRuntime` 도 스스로 불러야 한다(→
EE-56). 저장소에는 죽은 노드의 레코드를 치울 수단이 없다(→ EE-57). 외부 제공자가 따라와야 하는 것은 → EE-59.

테스트: `AimonStackBackgroundBashLifecycleTest`(★ 축출 뒤 다시 만든 런타임에서 `BashOutput` 과 `KillShell` 이 옛 task id 를
찾는다 / A 를 축출해도 A 의 명령과 B 의 셸·작업·워크스페이스가 그대로이고 A 의 워크스페이스만 놓인다, 그리고 B 는 A 의
작업을 읽지도 멈추지도 못한다 / `invalidate` 로 같은 id 가 겹칠 때 옛 런타임의 close 가 새 런타임의 워크스페이스를 깨지
않는다 / 스택을 닫으면 테넌트의 도는 명령이 죽는다), `PerRuntimeLocalEnvironmentProviderTest`(바인딩 둘 중 하나를 닫아도
슬롯이 남는다, 다른 id 는 영향 없음, 바인딩 없는 `resolve`, 닫힌 뒤 `resolve`, 핸들의 멱등), `BackgroundBashManagerTest`
(소유 범위, id 충돌 재시도, 보존 기간, 다른 노드·잃은 작업·만료된 레코드, 저장소 실패 세 경로, `close()`),
`BackgroundBashStoreContractTest`(추상 계약 — `InMemoryBackgroundBashStoreTest` 가 확장), `AimonStackProvisioningRollbackTest`
(실패한 프로비저닝이 바인딩을 닫는다, `provider(...)` 는 스택이 닫고 `shared(...)` 는 닫지 않는다), `AimonStackBuilderTest`
(계획에 제공자가 하나이고 모든 바인딩 뒤에 닫힌다, `BACKGROUND_COMMANDS` 의 자리).

설계: [`../design/tool/background-commands.md`](../design/tool/background-commands.md) §5 · §10 (옛 `execution-environment-ee13-ee7-background-lifecycle.md`).

## EE-8 — 워크플로 브랜치가 쓴 `.aimon/` 파일은 병합에서 거절된다 · **닫힘** *(2026-09-29)*

**무엇을.** 이 동작을 확정하거나(문서화), 병합 전에 걸러낼지 정한다.

**왜.** 브랜치 안의 `.aimon/x` 는 `.worktrees/{key}/.aimon/x` 로 쓰이고(루트 기준 규칙이라 막히지 않는다), 병합하면 루트
`.aimon/x` 로 올라가다가 `DENY` 에 걸려 fail-fast 로 실패한다. 예전에는 브랜치가 제어 평면에 쓸 수 있었으므로 의도한 방어지만,
사용자에게는 "병합 실패" 로 보인다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/environment/WorktreeMerge.java`.

**언제 다시 볼까.** 스크립트가 브랜치에서 `.aimon/` 을 쓰는 사례가 나올 때.

출처: 계획 §9 Q20.

**결정 (2026-09-29) — 브랜치 안의 `.aimon/` 쓰기를 쓰는 시점에 거절한다. 메인테이너가 골랐다.** 병합 전에 조용히 걸러내는
쪽(쓴 데이터가 말없이 사라진다)과 지금 동작을 문서화만 하는 쪽은 기각했다.

**결정 전에 확인한 전제.** 서술대로다 — `LocalIsolatedEnvironment` 는 부모의 경로 규칙 파일 시스템 위에
`ScopedVirtualFileSystem`(접두어 `.worktrees/{key}`)을 얹으므로, 루트 기준 `.aimon/` 규칙이 브랜치 안의 `.aimon/` 에 닿지
않는다. 그리고 현재 동작은 서술보다 나쁘다. `WorktreeMerge` 의 승격은 fail-fast 이되 **롤백이 없어서**(61~75행 Javadoc)
`.aimon/` 파일을 만나기 전에 승격된 파일은 남는다 — 사용자가 보는 것은 "병합 실패" 가 아니라 "절반 병합" 이다. 쓰는 시점에
거절하면 이것도 없어진다.

구현은 브랜치 파일 시스템에 부모와 같은 경로 규칙을 브랜치 루트 기준으로 한 번 더 거는 것이다. 샌드박스는 git worktree 로
격리하므로 같은 규칙이 코어 밖에서도 필요하다 — EE-41 의 공개 팩토리(`VirtualFileSystems.withPathRules`)로 표현되는지
착수할 때 확인한다.

### 닫힘 (2026-09-29)

결정대로 쓰는 시점에 거절한다. `LocalIsolatedEnvironment` 가 부모의 경로 규칙을 브랜치 루트 기준으로 옮겨
(`.aimon` → `.worktrees/{key}/.aimon`) `VirtualFileSystems.withPathRules` 로 한 번 더 건다 — EE-41 의 팩토리로 표현된다.
규칙은 부모의 것을 옮긴 것이라 규칙을 비운 어셈블리의 브랜치에는 규칙이 없다. 테스트는
`LocalIsolatedEnvironmentTest.branchLocalControlDirectoryIsDenied`·`shellWrittenControlFileIsNeverPromoted`·
`branchRulesFollowTheParent`.

착수해 보니 적힌 것과 달랐던 점이 셋이다. (1) **규칙 층을 어디 두느냐가 처방의 전부였다.** 스코프 **위**에 두면
스코프의 작업 디렉터리가 `"."` 이라 절대 경로(`{ws}/.aimon/x`, `{ws}/.worktrees/k/.aimon/x`)가 규칙을 비껴간다. 그래서
규칙 층은 스코프 **아래**, 브랜치 경로의 표기가 이미 한 위임 경로로 줄어든 자리에 있다. "같은 규칙을 한 번 더 건다" 는
서술만으로는 우회되는 구현이 나온다. **(빌드 리뷰에서 보탬.)** 닫을 때는 "모든 표기가 한 위임 경로로 줄어든다" 고
적었는데 참이 아니었다. 스코프가 브랜치 루트의 호스트 경로를 정규화 전에, 대소문자를 구분해 맞췄으므로
`{ws}/./.worktrees/k/.aimon/x`·`{ws}//.worktrees/k/.aimon/x`·`{ws}/.worktrees/K/.aimon/x` 는
`.worktrees/k/.worktrees/k/.aimon/x` 로 중첩되어 브랜치 규칙을 비껴갔고, 병합이 그것을 브랜치 `k` 자신의 `.aimon/` 으로
올렸다. 같은 변경의 후속 커밋이 정규화한 뒤 대소문자를 무시하고 맞추도록 고쳤다(`execution-environment-isolation.md` §6). 여전히 줄지 않는 표기
— 브랜치 안에서 `.worktrees/` 를 가리키는 경로 — 는 EE-46 이다. (2) 적용되는 것은 "쓰기 거절" 보다 넓은 `DENY` 다 — 브랜치의 `.aimon/` 은 루트의 것처럼 보이지도
않는다. 그래서 셸이 거기 쓴 파일은 목록에 나오지 않아 **승격되지 않고 보고되지도 않은 채** 브랜치 디렉터리에 남는다.
루트 `.aimon/` 에 셸이 쓴 파일과 같은 처지이고, 기각한 "조용히 걸러내기" 와 다른 점은 파일 도구가 그 파일을 모델에게
애초에 보여 주지 않는다는 것이다. (3) 브랜치 파일 시스템으로 브랜치 자신을 `deleteRecursive(".")` 할 수 없게 되었다(보호
디렉터리를 품은 트리) — 브랜치 정리는 부모를 거친다. main 코드에 그렇게 지우는 곳은 없다.

## EE-9 — 훅 컨텍스트 대부분에 실행 환경 서술자가 없다 · **닫힘** *(2026-10-03)*

**무엇을.** `HookContext.getEnvironmentDescriptor()` 를 PreCompact/PostCompact(`CompactionRequest` 경유), OnStart/OnStop,
SubagentStart/Stop, PermissionRequest/Denied 컨텍스트에도 채운다.

**왜.** 이번 변경은 PreTool/PostTool 컨텍스트만 채웠다. 나머지 훅은 `Optional.empty()` 를 받아, "명령이 어디서 도는가" 를
알아야 하는 훅이 여전히 호스트를 가정하게 된다(설계 §10 이 경고한 재발).

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/hook/execution/HookContext.java`, 각 `hook/event/*Context.java`,
`agent/compact/CompactionRequest.java`.

**언제 다시 볼까.** 서술자를 읽는 훅이 처음 생길 때, 또는 샌드박스 제공자를 붙일 때.

출처: 계획 §10 차이 목록.

### 닫힘 (2026-10-03)

EE-12 의 결정문대로 **서술자가 아니라 환경 자체**를 실었다. `HookContext.getExecutionEnvironment()` 가 생겼고
`getEnvironmentDescriptor()` 는 거기서 파생된다 — 컨텍스트는 환경 하나만 들어 출처가 둘이 되지 않는다
(`PreToolContext`/`PostToolContext` 빌더의 `environmentDescriptor(...)` 는 삭제했다). 사용 불가 환경은 빈 값으로 바꾸지 않고
그대로 싣는다.

이벤트별 분류는 소스로 셌다 — main 소스의 `*Context.builder()` 호출 지점 전부다(2026-10-03, 경로는
`modules/aimon-core/src/main/java/at/aimon/core/` 기준). 분류의 단일 출처는 `HookEventType.firesInsideExecution()` 이다.

| 이벤트 | 발화 지점 | 실행 안인가 | 환경의 출처 |
|---|---|---|---|
| `preTool` / `postTool` / `permissionRequest` / `permissionDenied` | `toolinvocation/SingleToolInvoker` | 안 | 그 호출의 `ToolContext` 에 든 `EXECUTION_ENVIRONMENT` — 도구가 쓰는 바로 그 인스턴스. 스킬 커맨드 디스패처(`OrcaAgentExecutor.commandToolDispatcher`)도 이 경로를 탄다. `RoutineExecutor` 는 타지 않는다 — 도구를 직접 부르고(`tool.execute`) 훅을 하나도 발화하지 않는다 |
| `onStart` / `onStop` | `agent/impl/orca/OrcaAgentExecutor`(`invokeOnStart`·`invokeOnStop`), `subagent/execution/DefaultSubagentExecutor`, `command/system/CompactCommand` | 안 | 턴은 `ExecutionScope.executionEnvironment`, 포크는 **포크 자신이** 해석한 환경(`LoopContext.executionEnvironment()`), `/compact` 는 커맨드 `ToolContext` 의 값 |
| `subagentStart` / `subagentStop` | `subagent/DefaultSubagentExecutionManager` | 안 (스폰한 쪽 실행) | `SubagentExecutionEnvironment.getExecutionEnvironment()` — **스폰한 실행의** 환경(→ EE-52). 런타임 수준 러너가 스폰하면 비어 있다 |
| `preCompact` / `postCompact` | `agent/compact/DefaultCompactionEngine` | 안 | `ContextRequest` → `CompactionGuardRequest` → `CompactionRequest` \| `SummaryRequest` 로 흘러온 값 |
| `onSessionStart` / `onSessionEnd` | `agent/session/DefaultLiveSession` | **밖** | 없음. 빌더에 넣을 메서드가 없다 |
| `onConfigReload` | `config/hook/HookRegistryReloader` | **밖** | 없음 |
| rewake 리플레이 | `hook/rewake/impl/DefaultRewakeFireListener` | **밖** | 없음. `preTool`·`preCompact` 의 리플레이도 환경 없이 발화한다 |

착수해 보니 항목의 서술과 달랐던 것은 넷이다.

1. **실행 밖 이벤트는 다섯이 아니라 셋이다.** EE-12 의 결정문은 `OnStart` · `OnStop` 도 실행 밖에서 발화할 수 있다고
   적었지만 두 이벤트의 발화 지점은 전부 실행 스코프를 가진 자리다. 유일하게 의심스러웠던 `CompactCommand` 의 `onStop` 도
   실행기의 커맨드 흐름 안이다.
2. **"실행 안 이벤트" 여도 환경이 없을 수 있다.** rewake 리플레이, 손으로 만든 `ToolContext`, 런타임 수준 러너가 스폰한
   서브에이전트, 그리고 새 요청 객체 진입점을 재정의하지 않은 서드파티 `CompactionGuard`(환경을 떨군다). 그래서
   `firesInsideExecution()` 은 라이브 발화 지점의 **분류**이지 개별 컨텍스트에 대한 보장이 아니고, 읽는 쪽은 빈 값을
   다뤄야 한다.
3. **압축 경로에는 환경이 지나갈 길이 없었다.** 항목은 "`CompactionRequest` 경유" 라고만 적었지만 AUTO 압축은
   `CompactionGuard` 를 거치고, 그 인터페이스는 위치 인자 × 오버로드 넷이었다. 한 축을 더하면 여덟이 되므로 요청 객체
   `CompactionGuardRequest` 와 `maybeCompact(CompactionGuardRequest)` 하나를 더했다(기본 구현은 기존 네 메서드 가운데
   하나로 위임한다). `SummaryRequest`(view 모드)와 `ContextRequest` 에도 같은 필드가 들어갔다.
4. **`agent.compact` 는 `environment` SPI 를 볼 수 없었다.** ArchUnit 의 허용 목록에 `ExecutionEnvironment` 한 타입을
   이름으로 더했다 — compact 는 참조를 훅 컨텍스트로 옮기기만 한다.

테스트: `HookEventTypeTest`(열셋의 분류 고정, 실행 밖 컨텍스트 빌더에는 환경을 넣을 메서드가 없음),
`SingleToolInvokerTest`(네 이벤트가 `ToolContext` 의 환경과 같은 인스턴스, 없으면 빈 값),
`HookFiringIntegrationTest.inExecutionHooksCarryTheTurnsExecutionEnvironment`(실제 턴 하나에서 `onStart`·
`permissionRequest`·`preTool`·`postTool`·`onStop` 이 같은 인스턴스, `onSessionStart` 는 빈 값),
`DefaultSubagentExecutorHookEnvironmentTest`(포크의 `onStart` 와 `onStop` 세 경로가 포크의 환경),
`DefaultSubagentExecutionManagerTest`(`subagentStart`/`Stop` 이 스폰한 쪽 환경, 없으면 빈 값),
`ContextEngineExecutionEnvironmentTest`(AUTO·MANUAL × 제자리·view 모드에서 pre/post 압축 훅),
`RollingContextEngineTest`, `CompactCommandTest`, `DefaultRewakeFireListenerTest`(리플레이는 빈 값),
`DefaultCompactionEngineRunIdentityTest`(위치 메서드만 구현한 가드가 요청 객체 진입점에서도 낮춘 밴드를 유지),
`HookFiringIntegrationTest.onStopOfAFailedTurnCarriesTheTurnsExecutionEnvironment`(예외로 끝난 턴의 `onStop`),
`CompactionTurnIntegrationTest.autoCompactionHooksCarryTheTurnsExecutionEnvironment`(메인 루프 AUTO 압축의
`preCompact`·`postCompact` 가 턴의 환경), `AgentSetupFactoryHookConfigShellTest`(CLI 가 `hooks.json` 에 호스트 셸
실행기를 배선함 — EE-48).

(정정. PR #204 의 첫 판은 위 표에 "`RoutineExecutor` 도 이 경로를 탄다" 고 적었다. 리뷰에서 틀린 것이 드러났다 —
`RoutineExecutor` 는 `timeoutExecutor.submit(() -> tool.execute(input, stepContext))` 로 도구를 직접 부르고
`SingleToolInvoker` 를 거치지 않으므로 루틴의 도구 단계에서는 `preTool`·`postTool` 을 포함해 어떤 훅도 발화하지 않는다.
같은 문장이 설계 문서 §4.2, `TeardownPhase.HOOK_CONFIG_SHELL` 의 Javadoc, `CHANGELOG.md` 에도 들어가 있어 함께 고쳤다.)

## EE-10 — `AgentEnvironmentSnapshot` 이 작업 디렉터리를 여전히 든다 · **닫힘** *(2026-10-05)*

**무엇을.** 스냅숏에서 `workingDirectory` 를 뺀다.

**왜.** 사용자 컨텍스트 블록의 작업 디렉터리는 이제 실행 서술자의 값이 이긴다. 스냅숏 쪽 값은 서술자가 비었을 때(사용 불가 환경)만
쓰이는 죽은 필드에 가깝고, 에이전트 단위로 한 번 모으는 값이 실행마다 다른 사실을 들고 있는 모양이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/AgentEnvironmentSnapshot.java`,
`agent/prompt/UserContextMessageBuilder.java`.

**언제 다시 볼까.** 스냅숏 수집기를 손볼 때.

출처: 계획 §10 차이 목록.

### 닫힘 (2026-10-05)

EE-24 와 한 변경에서 닫았다. `AgentEnvironmentSnapshot` 에서 필드 · `getWorkingDirectory()` · `Builder.workingDirectory(String)` 을
지웠고, `build()` 는 작업 디렉터리가 없다고 던지지 않는다(필수는 `currentDate` 와 `userLocale`). `equals` · `hashCode` ·
`toString` 에서도 빠졌다. 대체물은 스냅숏에 없다 — 실행마다 다른 값은 `ExecutionEnvironment.descriptor().workingDirectory()` 다.
공개 타입에서 지우는 변경이라 CHANGELOG 에 breaking 으로 적었다.

**지우기 전에 읽는 쪽을 셌다 (규칙 여섯).** 모든 모듈과 `samples/` 의 main · test 에서 스냅숏 수신자의 `getWorkingDirectory()`,
스냅숏 빌더의 `.workingDirectory(`, 메서드 참조(`::getWorkingDirectory` · `::workingDirectory`)를 훑었다. main 의 독자는
`UserContextMessageBuilder` 하나였고 EE-24 가 그것을 없앴다. 빌더를 부르는 main 코드는 javadoc 예시 둘뿐이었다. 같은 이름을 가진
다른 타입(`VirtualFileSystem` · `VirtualShell` · `ExecutionOptions`)은 건드리지 않았다.

착수해 보니 항목의 서술과 달랐던 것은 EE-24 의 닫힘에 함께 적었다 — 이 필드는 "죽은 필드에 가깝다" 가 아니라, 출하되는 스택에서는
**스냅숏 자체가 만들어지지 않는다**(EE-78).

테스트: `AgentEnvironmentSnapshotTest.snapshotCarriesNoWorkingDirectory`(필드가 되돌아오면 실패하는 리플렉션 가드). 문서는
`docs/overview/glossary.md` · `architecture.md` 와 두 번역본, 구현 문서의 EE-10 차이 항목을 고쳤다.

> **2026-10-05 (같은 날) — 이 타입과 위 테스트는 이제 없다.** EE-78 이 사용자 컨텍스트 블록을 통째로 걷어내면서
> `AgentEnvironmentSnapshot` 과 `AgentEnvironmentSnapshotTest` 가 함께 지워졌다. 위 닫힘은 그 사이 몇 시간의 기록이다.

## EE-11 — 스케줄 루틴에는 read stamp 가 없다 · **닫힘** *(2026-10-05)*

**무엇을.** 루틴의 `ToolContext` 에 `FILE_STAMPS_KEY` 를 넣을지 정한다.

**왜.** 두 실행기는 실행마다 stamp 맵을 넣지만 루틴은 넣지 않았다. 넣으면 기존 파일을 덮어쓰는 루틴 `Write` 단계가 `Read`
없이는 실패하게 된다 — 이미 배포된 루틴이 깨진다. 지금은 예전과 같다: 루틴의 `Edit` 은 늘 "읽지 않았다" 로 거절되고 `Write` 는
검사하지 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/scheduling/RoutineExecutor.java` 의 `buildToolContext`.

**언제 다시 볼까.** 루틴에서 `Edit` 을 쓰고 싶다는 요청이 있을 때.

출처: 계획 §10 차이 목록.

### 닫힘 (2026-10-05)

**결정 (2026-10-05, 메인테이너): stamp 를 넣는다.** `RoutineExecutor.buildToolContext` 가 발화마다 새 맵을
`ReadTool.FILE_STAMPS_KEY` 로 싣는다(`f09e5093`). 루틴의 `Edit` 은 같은 발화의 `Read` 뒤에 동작하고, **기존 파일을 `Read` 없이
덮어쓰는 `Write` 단계는 거절된다** — 이미 배포된 그런 루틴은 `Read` 단계를 넣어 다시 등록해야 한다(파괴적 변경, 이관 안내는
`../design/scheduling/llm-scheduling-agent.md` §3.2).

- 전제는 전부 참이었다. 두 실행기는 실행마다 새 맵을 만들고(`OrcaAgentExecutor` · `DefaultSubagentExecutor`), 맵은 발화
  단위다 — application-scoped 컴포넌트가 쥐지 않는다. 같은 발화에서 앞서 쓴 파일은 `Read` 없이 고칠 수 있다.
- `RoutineExecutorReadStampTest` 7건 중 5건이 고치기 전에 실패했다.
- 거절 문구(`Read the file before modifying it: <path>`)는 루틴에 `Read` 단계를 더하라고 말하지 않는다. 그 안내는 문서에 있다.

## EE-12 — 스킬 선언 훅의 셸은 여전히 호스트다 · **닫힘** *(2026-10-03)*

**무엇을.** 스킬 파일이 선언한 훅의 셸 액션을 실행 환경의 셸로 보낼지, 호스트에 두고 신뢰된 스킬에만 허용할지 정한다.

**왜.** `AimonStackBuilder` 의 `skillHookShell` 은 호스트 `LocalShell` 이다. 샌드박스를 쓰면 같은 스킬의 스크립트가 `Bash` 로는
샌드박스에서, 훅으로는 호스트에서 돈다 — 스킬 작성자가 호스트 셸을 얻는 통로이기도 하다.

**어디.** `modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/AimonStackBuilder.java` 의 `skillHookShell`.

**언제 다시 볼까.** 샌드박스 제공자를 붙일 때.

출처: 설계 §14 · 계획 §9 Q12.

**결정 (2026-09-29) — 스킬 선언 훅의 셸 액션은 실행 환경의 셸에서 돈다. 실행 환경이 없는 시점에 발화하는 훅은 셸 액션을
쓸 수 없다. 메인테이너가 골랐다.** 신뢰된 스킬에만 호스트 셸을 허용하는 쪽은 기각했다 — 신뢰 모델을 하나 더 들이고, 허용된
스킬은 여전히 샌드박스를 우회한다.

**결정 전에 확인한 전제.** 셋이 서술보다 크다.

1. 갈래가 둘이다. 서술은 `AimonStackBuilder`(265~268행)만 적지만, CLI 의 `AgentSetupFactory`(544~545행)도 따로 호스트
   `LocalShell` 을 만들어 스킬 파서에 넘긴다.
2. 셸은 **파싱할 때** 묶인다. `new SkillHookSetParser(new DefaultShellActionExecutor(skillHookShell))` — 실행기가 스킬을 읽는
   시점에 셸을 쥔다. 실행 환경은 실행마다 고르므로, `ShellActionExecutor` 가 셸을 쥐지 않고 발화 시점의 컨텍스트에서 얻도록
   모양이 바뀐다.
3. 훅 컨텍스트에는 환경이 없다. `HookContext` 는 `getEnvironmentDescriptor()`(서술자, 그것도 PreTool/PostTool 에만 — EE-9)를
   줄 뿐 `ExecutionEnvironment` 자체를 주지 않는다. 그리고 선언형 훅 13종 가운데 `OnConfigReload` · `OnSessionStart` ·
   `OnSessionEnd` · `OnStart` · `OnStop` 은 실행 밖에서 발화할 수 있다. 이벤트마다 실행 안에서 발화하는지는 착수할 때 센다.
   실행 밖 이벤트의 셸 액션은 **파싱 시점에 거부**한다 — 발화 시점의 실패는 조용하기 때문이다(`DefaultShellActionExecutor` 는
   훅이 막히지 않도록 실패를 삼킨다).

그래서 EE-9 가 이 항목의 선행 조건이 된다. 다만 서술자가 아니라 환경을 훅 컨텍스트에 싣는 쪽으로 넓혀야 한다. 실행 밖
이벤트에 셸 액션을 쓴 기존 스킬은 깨진다(0.x 정책상 허용한다).

### 닫힘 (2026-10-03)

결정대로 고쳤다. `ShellActionExecutor.run` 이 발화 컨텍스트를 받고, 스킬 파서가 쓰는 `DefaultShellActionExecutor` 는 **셸을
쥐지 않는다** — 인자 없는 생성자이고, 발화할 때 `HookContext.getExecutionEnvironment()` 의 `shell()` 로 명령을 돌린다.
`AimonStackBuilder` 는 스킬 훅용 셸을 만들지 않고(`skillHookShell` 과 `TeardownPhase.SKILL_HOOK_SHELL` 이 없어졌다), CLI 의
`AgentSetupFactory` 도 스킬 파서에 셸을 넘기지 않는다. 포크 모드 스킬의 훅은 **포크의** 환경에서 돈다 — 활성화 시점이
아니라 발화 시점의 컨텍스트에서 셸을 얻기 때문이다.

착수해 보니 결정문의 전제와 달랐던 것은 다섯이다.

1. **실행 밖 이벤트는 셋뿐이고, 스킬 frontmatter 는 그 셋을 이미 거부하고 있었다.** `onSessionStart` · `onSessionEnd` ·
   `onConfigReload` 는 `SkillHookSet.supportedEvents()` 에 없어 `SkillHookSetParser` 가 "unknown event" 로 던진다 — 셸
   액션만이 아니라 이벤트째로. 그래서 "실행 밖 이벤트의 셸 액션을 파싱 시점에 거부" 는 새 거부 규칙이 아니라 **있던
   화이트리스트를 불변식으로 못 박는 일**이었다: `ShellActionExecutor.canRunOn(HookEventType)` 한 줄을 파서가 셸 액션마다
   검사하고(누가 `supportedEvents()` 에 실행 밖 이벤트를 더하는 순간 막힌다), unknown-event 메시지가 이유를 말한다.
   **"기존 스킬이 깨진다" 던 우려는 실현되지 않았다** — 지금 로드되는 스킬 가운데 이 변경으로 거부되는 것은 없다.
2. **호스트 셸 갈래는 둘이 아니라 셋이었다.** CLI 는 같은 셸을 `hooks.json` 핫리로드에도 넘긴다. `hooks.json` 은 스킬
   선언이 아니라 운영자 설정이고 실행 밖 이벤트 셋을 선언할 수 있는 유일한 자리이므로 **호스트에 남겼다** — 새
   `HostShellActionExecutor(VirtualShell)` 과 `TeardownPhase.HOOK_CONFIG_SHELL` 이다(→ EE-48). 결정의 주어는 "스킬 선언
   훅" 이다.
3. **파싱으로 못 막는 경우가 남는다.** 실행 안 이벤트여도 발화 시점에 환경이 없거나(EE-9 닫힘 절 2번) 사용 불가일 수
   있다. 그때 명령은 **돌지 않고** WARN 이 남으며 결과는 `notObserved()` 다 — 호스트로 되돌아가지 않는다. 가드 훅이면
   fail-open 이다(→ EE-51).
4. **스킬 하나의 파싱 실패가 스킬 목록 전체를 무너뜨리는 구멍이 있었다.** `DefaultSkillRegistry.getAllSkills()` 와
   `reloadAll()` 은 `SkillRepositoryException` 만 잡았는데 파서는 형제 타입 `SkillParseException` 을 던진다. PR #195 가
   고친 것은 링크 규칙 쪽뿐이었다. 두 메서드가 이제 둘 다 잡아 그 스킬만 건너뛴다. 이름으로 지목한
   `getSkill` / `reloadSkill` 은 지금처럼 던진다.
5. **로컬에서도 행동이 바뀐다.** 스킬 훅의 명령은 호스트 JVM 의 cwd 가 아니라 실행 환경의 셸 — 로컬 제공자에서는
   워크스페이스가 cwd 인 셸 — 에서 돈다. 상대 경로로 스크립트를 부르던 스킬 훅은 조용히 다른 곳을 본다(→ EE-50).

다른 행동 변화 둘. 종료할 때 스킬 훅 셸은 환경 제공자의 것이라 `AGENT_RESOURCES` 에서 닫히므로, 그 뒤 단계에서 아직 도는
루틴의 스킬 셸 훅은 닫힌 셸을 만나 WARN 으로 끝난다(도구도 같은 처지다). 그리고 임베더가 환경 실행기를 `hooks.json` 에
물리면 `HookRegistryApplier` 가 실행 밖 이벤트의 셸 핸들러를 WARN 후 건너뛰고, 셸 핸들러의 `asyncRewake` 를 떨군다
(리플레이에는 환경이 없다).

빌드가 강제하는 것: `PackageDependencyArchitectureTest.skillHooksHoldNoShell` — 스킬 훅·스킬 파서 패키지의 어떤 클래스도
`VirtualShell` 을 필드나 생성자 인자로 갖지 못한다(예외는 이름으로 `HostShellActionExecutor` 하나).

테스트: `DefaultShellActionExecutorTest`(컨텍스트의 환경 셸이 명령·env·stdin·timeout 을 받는다, 환경 없음 → 셸 호출 0회 +
`notObserved`, 사용 불가·닫힌 셸 → 던지지 않음, exit 2 → 거부), `HostShellActionExecutorTest`(컨텍스트에 환경이 있어도
고정 셸), `DefaultSubagentExecutorHookEnvironmentTest.aSkillShellHookRunsInTheForksShell`(스폰한 쪽 셸은 건드리지 않는다),
`HookFiringIntegrationTest.aSkillShellHookRunsInTheExecutionEnvironmentsShell`(실제 셸로, 파일이 워크스페이스에 생긴다),
`SkillHookSetParserTest`(세 이벤트가 이유를 담은 메시지로 거부, `requireRunnableOn`), `HookRegistryApplierTest`,
`DefaultSkillRegistryParseIsolationTest`(깨진 스킬 하나 + 멀쩡한 둘), `AimonStackExtensionPointTest`·`AimonStackBuilderTest`
(계획에 셸이 없고 마지막 단계가 `HOOK_EXECUTOR`), `AgentSetupFactorySkillHookShellTest`.

## EE-13 — 백그라운드 명령을 끝낼 수단이 없다 · **닫힘** *(2026-10-03)*

**무엇을.** 백그라운드 `Bash` 를 끝내는 도구를 코어에 둘지, 환경이 상한을 정하게 할지 정한다.

**왜.** 백그라운드 명령의 상한은 24시간(`BACKGROUND_TIMEOUT_MS`)이고 끝내는 도구가 없다. 샌드박스에서는 도는 명령이 idle
판정을 막아 슬롯을 하루 동안 깨워 둔다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BashTool.java`.

**언제 다시 볼까.** 샌드박스 제공자를 붙일 때.

출처: 설계 §14 · 계획 §9 Q12.

**결정 (2026-09-29) — 둘 다 한다. (1) 코어에 백그라운드 `Bash` 를 끝내는 도구를 둔다. (2) 실행 환경이 백그라운드 명령의
상한을 정한다 — 모델이 끝내기를 잊었을 때의 안전장치다. 메인테이너가 골랐다.**

**결정 전에 확인한 전제.** (1) 이 서술보다 크다. 작업 목록(`BackgroundBashManager`)에서 작업을 빼는 것으로는 명령이 멈추지
않는다. 백그라운드 명령은 `CompletableFuture.supplyAsync` 안에서 동기 `VirtualShell.execute(...)` 를 부르는 것이고
(`BashTool.executeInBackground`, 2026-09-29 기준 370~385행), `CompletableFuture.cancel` 은 그 스레드를 인터럽트하지 않는다.
`VirtualShell` SPI 에는 취소 수단이 없다(`execute` 두 개와 `getWorkingDirectory` · `supports` · `close` 뿐). 그래서 종료 도구는
**셸 SPI 에 취소를 들이는 일**이다 — `ExecutionOptions` 에 취소 신호를 싣거나 실행이 핸들을 돌려주게 하는 식으로. 샌드박스
셸도 같은 SPI 를 구현하므로 원격 명령 취소가 계약에 들어간다. `ShellFeature` 로 지원 여부를 알리면 취소를 못 하는 셸에서는
도구가 오류로 답할 수 있다.

(2) 는 실행 환경(또는 서술자)에 백그라운드 상한을 싣고 `BashTool` 이 `BACKGROUND_TIMEOUT_MS`(132행) 대신 그 값을 쓰게 하는
것이다. 환경이 정하지 않으면 지금의 24시간이다. 작업 목록의 수명은 EE-7 의 결정과 얽힌다.

### 닫힘 (2026-10-03)

결정대로 둘 다 했다.

**(1) 끝내는 도구 `KillShell`.** 입력은 `taskId` 하나이고 `BashOutput` 의 짝이다. `OrcaBashToolProvider` 가 `Bash` ·
`BashOutput` 과 함께 등록한다. 셸 SPI 에 취소가 들어갔다 — `ExecutionOptions.getCancellation()`(`ShellCancellation`, 거는
쪽은 `ShellCancellationSource`), `ShellFeature.CANCELLATION`, `ShellCancelledException`. 두 선택지 가운데 **옵션에 신호를
싣는 쪽**을 골랐다: `VirtualShell` 에 메서드가 늘지 않아 옵션을 그대로 넘기는 래퍼는 고칠 것이 없고, 지원하지 않는 셸은
무시하면 된다. `LocalShell` 은 신호가 걸리면 프로세스 트리를 죽이고 `ShellCancelledException` 을 던진다. 취소된 작업은
새 상태 `BashTaskStatus.KILLED` 로 정착하고 죽기 전까지의 출력은 `BashOutput` 으로 읽는다. 취소를 선언하지 않은 셸에서 돈
작업에는 `KillShell` 이 `ToolResult.error` 로 답하고(상한을 말한다), `Bash` 의 시작 응답이 미리 그렇게 알린다.

**(2) 환경이 정하는 상한.** `ExecutionEnvironment.backgroundCommandTimeout()`(기본 비어 있음 → 24시간). 서술자가 아니라
환경에 실었다 — 서술자는 프롬프트에 렌더되고 `equals` 가 프롬프트 캐시에 쓰인다. 값을 채우는 길은
`LocalExecutionEnvironmentProvider.Builder` → `ExecutionEnvironmentSpec.Builder` → 스타터의
`aimon.environment.background-command-timeout` 이다. 환경이 정한 값이면 시작 응답이 모델에게 알린다.

착수해 보니 결정문의 전제와 달랐던 것은 셋이다. 전제 자체(`CompletableFuture.cancel` 은 스레드를 인터럽트하지 않는다,
`VirtualShell` 에 취소가 없다)는 적힌 대로였다.

1. **`LocalShell` 은 프로세스 트리를 죽이는 코드를 이미 갖고 있었다.** timeout 과 스레드 인터럽트 두 경로가
   `destroyForciblyQuietly(Process)` 로 자손 스냅숏 → SIGTERM → 200ms → SIGKILL 을 한다. 종료 도구가 로컬에서 새로 필요로 한
   것은 죽이는 방법이 아니라 **그것을 바깥에서 부를 계약**이었다. 그래서 자손 스냅숏이 경합한다는 기존 한계도 그대로
   물려받았고, timeout 때만 보이던 그 한계가 이제 모델의 요청으로도 보인다(→ EE-55).
2. **"시작 전에 걸린 신호" 와 "끝난 뒤에 걸린 신호" 가 계약에 들어가야 했다.** 신호는 명령과 따로 살기 때문이다. 이미
   걸린 신호로 불리면 명령을 **띄우지 않는다**(띄우고 죽이면 부작용이 있는 명령이 그동안 돈다). 프로세스가 이미 끝난 뒤에
   걸리면 정상 결과다 — 정상 종료한 명령이 `KILLED` 로 보고되지 않는다.
3. **상한은 한 방향이 아니다.** 결정문은 "환경이 정하지 않으면 24시간" 이라고만 했다. 환경의 값이 **양방향으로 이긴다**고
   읽었다(24시간보다 길어도 된다). 그 귀결로 로컬 제공자의 스테이징 스윕 유예(기본 24시간 — 근거가 "백그라운드 명령이 살
   수 있는 가장 긴 시간" 이다)는 상한이 그보다 길면 상한으로 끌어올려진다. 0 이하는 받지 않는다 — 셸이 "무한" 으로 읽는다.

다른 행동 변화. `ShellFeature` 에 상수가 하나 늘었다 — `default` 없는 `switch` 식으로 다루는 외부 코드는 다시 컴파일하면
오류이고 옛 바이너리는 새 상수에서 런타임 오류다. 도구 허용 목록에 `BashOutput` 만 적은 에이전트·스킬은 `KillShell` 을
쓰지 못한다(상한이 안전장치다). 같은 런타임의 어느 세션이든 다른 세션이 띄운 명령을 **멈출 수 있다**(→ EE-58).

남긴 것: 포그라운드 `Bash` 는 여전히 스레드 인터럽트에 기댄다(→ EE-54). 다른 노드의 작업은 멈출 수 없다(→ EE-53).
샌드박스 셸이 취소와 상한을 구현하는 일은 그쪽 저장소의 것이다(→ EE-59) — **그때까지 샌드박스의 백그라운드 명령은
`KillShell` 로 멈출 수 없고, 이 항목의 "왜"(도는 명령이 슬롯을 하루 동안 깨워 둔다)는 그쪽이 상한을 돌려줄 때 풀린다.**

빌드가 강제하는 것: `toolsHoldNoFileSystemOrShellFields` — 백그라운드 작업은 셸을 필드나 생성자 인자로 쥘 수 없다. 셸은
`BackgroundBashManager.start(...)` 의 인자로만 받고 도는 명령이 붙잡는다.

테스트: `LocalShellCancellationTest`(취소하면 `ShellCancelledException` 이고 **부모와 자식 pid 가 모두 죽어 있다**, 죽기 전
출력이 예외에 실린다, 시작 전 취소는 명령을 띄우지 않는다, 끝난 뒤의 취소는 결과를 바꾸지 않는다, 캡처 파일이 남지
않는다), `ShellCancellationSourceTest`, `ExecutionOptionsTest`(**`toBuilder()` 가 신호를 보존한다**),
`LocalIsolatedEnvironmentTest.branchShellHonoursCancellation`(격리 브랜치의 `WorkingDirectoryShell` 을 거친 취소),
`KillShellToolTest`(다섯 답 + 던지지 않는다), `BashToolTest`(환경의 상한이 timeout 으로 간다 / 없으면 24시간 / 0 이하면
24시간 / 시작 응답 문구 / 닫힌 매니저), `BashOutputToolTest`(`Killed` 렌더, 다른 런타임의 작업은 not found, 다른 노드
보고), `BashToolTurnIntegrationTest.backgroundCommandIsStoppedByKillShell`(한 턴에서 `Bash` → `KillShell` → `BashOutput`),
`LocalExecutionEnvironmentProviderStagingTest.sweepGraceFollowsALongerBackgroundCeiling`.

설계: [`../design/tool/background-commands.md`](../design/tool/background-commands.md) §3 (옛 `execution-environment-ee13-ee7-background-lifecycle.md`).

## EE-14 — `Environment` 에는 `timeZone` 만 남았다 · **닫힘** *(2026-10-03)*

**무엇을.** `Environment` 를 `UserLocale` 같은 이름으로 옮기고 없앨지 정한다.

**왜.** 작업 디렉터리·platform·OS 버전은 실행 서술자로 옮겨졌다. 남은 `timeZone` 은 환경이 아니라 사용자·애플리케이션의
속성인데, 이름은 여전히 "환경" 이라 `ExecutionEnvironment` 와 헷갈린다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/Environment.java`.

**언제 다시 볼까.** 다음 공개 SPI 정리 때.

출처: 설계 §14.

**결정 (2026-09-29) — `Environment` 를 없애고 `timeZone` 을 `UserLocale`(이름은 착수할 때 확정)로 옮긴다. EE-1 을 내보내는
코어 릴리스에 함께 넣어, 공개 SPI 의 파괴적 변경을 사용자가 한 번만 겪게 한다. 메인테이너가 골랐다.**

**결정 전에 확인한 전제.** 서술대로다 — `Environment` 의 필드는 `timeZone` 하나다. 다만 파급은 서술이 암시하는 것보다 넓다.
`at.aimon.core.agent.Environment` 를 import 하는 파일이 main 에 46개, 테스트를 포함하면 170개다(2026-09-29). `HookContext` 의
Javadoc 은 아직 `Environment` 를 "working directory, platform, OS version" 으로 적는다(21행) — 옮길 때 같이 고친다.

### 닫힘 (2026-10-03)

결정대로 했다. `at.aimon.core.agent.Environment` 를 지우고 `timeZone` 을 새 타입 **`at.aimon.core.base.UserLocale`** 로 옮겼다
(불변 class + builder, 계약은 그대로 — 널 금지, 기본값 `ZoneId.systemDefault()`, `createDefault()`). 유예용 별칭은 두지 않았다.

착수할 때 확정하기로 한 것 셋.

- **이름은 `UserLocale`.** 결정문과 설계 §14 가 이미 쓰던 이름이라 옛 문서로 찾아오는 사람이 그대로 닿고, "환경" 계열
  단어를 피한다. 알고 고른 약점 둘은 타입 Javadoc 에 적었다 — `java.util.Locale` 과 다르다(그쪽은 시간대를 들지 않는다),
  값의 출처가 JVM 기본 시간대라 다중 사용자 서버에서는 "사용자의" 값이 아니다.
- **패키지는 `at.aimon.core.base`.** `Principal` 과 같은 층이다(둘 다 사용자의 속성이고 `ToolContextKeys` 에서도 나란히
  놓인다). 모든 코어 패키지가 `base` 에 의존할 수 있어 ArchUnit 규칙을 넓힌 곳이 없다.
- **접근자 · 빌더 · 키도 같이 바꿨다.** `getEnvironment()` → `getUserLocale()`, `environment(…)` → `userLocale(…)`,
  `ToolContextKeys.ENVIRONMENT_KEY`(`"environment"`) → `ToolContextKeys.USER_LOCALE`(`"userLocale"`). 혼동이 실제로 일어나던
  자리가 타입 이름보다 `HookContext` 의 `getEnvironment()` / `getExecutionEnvironment()` / `getEnvironmentDescriptor()`
  였기 때문이다. 타입이 사라져 호출부가 어차피 전부 깨지므로 접근자를 남겨도 사용자가 아끼는 것이 없었다.

**동작은 바꾸지 않았다.** 값을 만드는 곳(`OrcaAgentRuntimeFactory.assemble`, CLI `AgentSetupFactory` 의 리로드 훅)과
흘러가는 곳은 그대로다. 설정 키는 하나도 바뀌지 않았다(`aimon.environment.*` 는 실행 환경 설정이고 이 타입과 무관하다).

착수해 보니 항목의 서술과 달랐던 것은 넷이다. 전제 자체(`Environment` 의 필드는 `timeZone` 하나)는 적힌 대로였다.

1. **파급은 47 / 180 이었다**(결정 시점 46 / 170). 그리고 import 로는 세어지지 않는 파일이 더 있었다 — 같은 패키지라
   import 가 없는 것(`AgentEnvironmentSnapshot` 과 테스트 셋)과, 타입 이름 없이 `getEnvironment()` / `.environment(…)` 만
   부르는 여덟(`SingleToolInvoker`, `DefaultLiveSession`, `HookRegistryReloader`, `DefaultSubagentExecutionManager`,
   `DefaultRewakeFireListener`, `OrcaSkillToolProvider`, `RollingContextEngine`, `SubagentBehavior` 의 Javadoc).
2. **`timeZone` 을 읽는 운영 코드가 없다.** `getTimeZone()` 호출은 저장소 전체에서 이 타입의 단위 테스트뿐이다. 프롬프트의
   환경 블록은 `EnvironmentDescriptor` 로 만들어지고 시간대를 싣지 않으며, 사용자 컨텍스트의 `current-date` 는 `Instant` 의
   UTC ISO-8601 문자열이다. 항목은 "남은 값의 이름이 틀렸다" 로 적었지만 더 정확히는 **"소비자가 없는 값이 47개 파일을
   지난다"** 였다. 이름을 고친 것으로 혼동은 사라졌으나 값의 쓸모는 그대로 0 이다(→ EE-60). 그래서 "프롬프트에 시간대를
   싣는 경로의 출력이 바뀌지 않음" 은 확인할 경로가 없었고, 대신 "프롬프트가 시간대에 의존하지 않는다" 를 테스트로 고정했다.
3. **낡은 Javadoc 은 `HookContext` 한 곳이 아니었다.** 같은 "working directory, platform, OS" 서술이
   `ToolContextKeys`(키 Javadoc 이 "작업 디렉터리와 환경 변수에 접근한다" 고 적었다), `agent/package-info.java`,
   `ToolPermissionSubjectAware`(경로 주체를 `Environment` 에 대해 푼다고 적었다 — 실제로는
   `ToolContextKeys.EXECUTION_ENVIRONMENT` 의 서술자가 말하는 작업 디렉터리이고, `FilePathSubjects` 에서 확인했다)에
   있었고, `ToolContext` 계열 Javadoc 넷은 `put("environment", …)` 예제를 싣고 있었다. 같은 문장이 가이드
   (`tool-development-guide.md`)와 설계(옛 `contract-hardening.md`)에도 있어 함께 고쳤다. 가이드의 예제 하나는
   `ExecutionEnvironment` 변수를 `"environment"` 키에 넣는 **전부터 틀린** 예제였다.
4. **와이어 · 영속 포맷에는 나타나지 않는다.** `Environment` 를 필드로 가진 main 타입 가운데 Jackson 이나 `Serializable`
   을 쓰는 것이 없고, 세션 레코드 · 트랜스크립트 · 서브에이전트 태스크 코덱 · 셸 훅 payload 에 참조가 없으며, 설정 · AOT
   힌트 파일에도 없다. 문자열로 새던 것은 `toString()` 뿐이다. 데이터 이행이 아니고 동결 이름
   (`docs/migration/frozen-names.md`)도 바뀌지 않았다. `ToolContext` 키 문자열은 프로세스 안 맵의 키다.

심각도(규칙 셋)는 적힌 것보다 가볍다. 헷갈리는 이름이 **틀린 값을 읽게 만든 사례는 없었다** — 읽는 코드가 없었으므로.
무거운 쪽은 문서였다: 위 3 의 Javadoc 과 가이드는 도구 · 훅 작성자에게 "작업 디렉터리는 여기서 읽는다" 고 말하고 있었다.

다른 행동 변화. `ToolContext` 에서 문자열 `"environment"` 로 값을 꺼내던 외부 도구는 타입을 적지 않았다면 컴파일되고
**조용히 빈 값**을 받는다. 예외 메시지와 `toString()` 의 단어가 바뀌었다(`"UserLocale cannot be null"`, `userLocale=…`).

남긴 것: 값의 공급 경로와 소비자(→ EE-60), 마지막 동음이의 `SubagentExecutionEnvironment`(→ EE-61), 외부 저장소의
사용처(→ EE-1 에 적었다). "EE-1 과 같은 릴리스에 싣는다" 는 결정을 **강제하는 장치는 저장소에 없다** — `CHANGELOG.md` 의
`[0.3.1]` 와 이 문서에 적혀 있을 뿐이다.

빌드가 강제하는 것: 없다(새 규칙을 더하지 않았다). `coreShouldNotDependOnOtherAimonPackages` 가 `base` 의 새 타입이 다른
AIMON 패키지에 기대지 못하게 하는 것은 전부터 있던 규칙이다. Javadoc 의 낡은 `{@link}` 는 빌드가 잡지 못한다
(`Xdoclint:none`) — 잔재는 grep 으로 확인했고 그 패턴은 설계 문서 §8.4 · §11 에 있다.

테스트: `UserLocaleTest`(기본값, 빌더, 널 거부, 동등성, `toString`), `OrcaAgentExecutorUserLocaleTest`(**`UTC` ·
`Asia/Seoul` · `Pacific/Kiritimati` 세 시간대에서 모델에게 보낸 시스템 프롬프트와 메시지가 문자 단위로 같다** — EE-60 이
시간대를 싣기로 하면 의도적으로 깨질 자리다 / 메인 실행의 `ToolContext` 가 런타임의 `UserLocale` 을 `USER_LOCALE` 과
문자열 `"userLocale"` 양쪽으로 싣고 `"environment"` 키는 없다), `DefaultSubagentExecutorTest`(포크 쪽 같은 키).
프롬프트 전문을 단언하던 기존 테스트(`OrcaAgentExecutorSystemPromptTest`, `UserContextMessageBuilderTest`,
`EnvironmentContextProviderTest`)의 기대 문자열은 한 글자도 고치지 않았다.

설계: [`../design/tool/execution-environment.md`](../design/tool/execution-environment.md) §11 · §12 (옛 `execution-environment-ee14-user-locale.md`).

## EE-15 — 스킬 명령 경로는 스테이징 예외 두 종류만 잡는다 · **닫힘** *(2026-10-05)*

**무엇을.** `SkillBackedCommandExecutor` 가 `stage()` 에서 나오는 모든 실패를 `CommandExecutionResult.failure` 로 바꾸게 한다.

**왜.** 지금은 `StagingException | ExecutionEnvironmentUnavailableException` 만 잡는다. `stage()` 는 `InvalidPathException`
(디렉터리 이름에 `:` 가 든 스킬)이나 `LocalStaging` 의 쓰기에서 나온 백엔드 예외도 던질 수 있고, 그것들은 실패 결과가 아니라
예외로 새어 나간다. `SkillTool` 은 바깥 catch 가 막아 준다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/command/execution/skill/SkillBackedCommandExecutor.java` 의 스테이징
호출(2026-09-29 기준 88행).

**언제 다시 볼까.** 슬래시 명령이 스킬 스테이징 중 예외로 끝났다는 보고가 있을 때, 또는 `stage()` 의 예외 계약을 좁힐 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-10-05)

`SkillBackedCommandExecutor` 의 스테이징 catch 가 `StagingException | ExecutionEnvironmentUnavailableException` 에서
`RuntimeException` 으로 넓어졌다. `stage()` 에서 무엇이 나오든 `Failed to stage skill '<name>': …` 실패 결과가 되고, 스킬은
돌지 않는다. `SkillTool` 의 같은 자리도 같은 모양으로 넓혔다(아래 2).

착수해 보니 항목의 서술과 달랐던 것.

1. **근거(규칙 둘)는 참이었다.** `ExecutionEnvironment.stage` 의 계약은 `StagingException` 만 적지만, `LocalStaging.stage` 는
   소스 읽기 실패만 `StagingException` 으로 감싸고, 사본을 쓰는 쪽(`rawFileSystem.write` · `deleteRecursive` · `exists`)의
   실패는 그대로 던진다 — `VirtualFileSystem.write` 가 선언한 것만 해도 `InvalidPathException` · `BackendConnectionException` ·
   `InsufficientStorageException` 이다. 제공자가 만든 환경(샌드박스)의 `stage()` 는 무엇이든 던질 수 있다. 테스트에서는 그런
   예외를 던지는 `stage()` 를 직접 세웠고, 고치기 전 코드에서 둘 다 이 클래스 밖으로 새어 나왔다.
2. **심각도(규칙 셋)는 경로마다 달랐다.** 프레임워크 안의 슬래시 경로에서는 적힌 것보다 가벼웠다 —
   `DefaultCommandExecutionManager.execute` 의 바깥 `catch (Exception)` 이 받아 `Command execution error: …` 실패로 바꾸므로
   예외로 끝나지는 않았다(읽어서 확인했고 돌려 보지는 않았다). 새어 나가는 것은 이 클래스나 `CompositeCommandExecutor` 를
   직접 부르는 임베더에게만이고, 프레임워크 사용자가 보는 차이는 "스테이징 실패" 라는 이름이 빠진 메시지였다. 대신 항목이
   "바깥 catch 가 막아 준다" 고 적은 **`SkillTool` 쪽이 틀렸다.** `InvalidPathException` 은 `IllegalArgumentException` 이라
   바깥 catch 의 첫 갈래에 걸려 `Invalid parameter: …` 로 보고됐다 — 모델의 입력은 멀쩡한데 입력 탓을 하는 오류다. 재현
   테스트로 확인했고 같은 변경에서 고쳤다.
3. **처방(규칙 다섯)은 그대로 들었다.** catch 를 넓힌 자리에서 감싸는 호출은 컨텍스트 읽기와 `stage()` 뿐이라 다른 실패를
   삼킬 범위가 없다.

테스트: `SkillBackedCommandExecutorTest` — `stage()` 가 `InvalidPathException` 을 던지면 명령의 실패 결과가 되고 원인이
보존된다, `BackendConnectionException` 을 던지면 실패 결과가 되고 스킬 실행기는 불리지 않는다. `SkillToolTest` —
`InvalidPathException` 이 `Invalid parameter` 가 아니라 `Failed to stage skill '<name>'` 로 보고된다. 셋 다 고치기 전 코드에서
실패한다.

## EE-16 — 호스트 경로 스킬 안의 심볼릭 링크 파일이 스테이징된다 · **닫힘** *(2026-09-29)*

**무엇을.** `ReadOnlyLocalFileSystem` 이 링크를 따라가지 않게 하거나, 루트 밖을 가리키는 링크를 목록에서 뺀다.

**왜.** `Files.isRegularFile` 은 링크를 따라가므로, 스킬 디렉터리 안의 링크 파일은 그 대상의 내용이 워크스페이스로 복사된다.
입력(호스트 스킬 디렉터리)은 운영자가 정하는 것이라 차단은 아니다. 계획 §3 의 표도 "symlinks are followed, as today" 라고 적었다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/impl/local/ReadOnlyLocalFileSystem.java` 의 목록 필터.

**언제 다시 볼까.** 스킬 디렉터리를 운영자가 아닌 쪽(원격 저장소, 사용자 업로드)에서 받게 될 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-09-29)

빌드 리뷰 4 의 차단 지적을 고치며 링크 규칙(설계 §4.4)이 생겼다. `ReadOnlyLocalFileSystem` 은 링크를 따라가되, 훑거나 읽는
항목의 실제 경로가 스킬 저장소 루트 안이거나 운영자가 명시한 허용 루트(`PathSkillRepository.builder(root).allowedLinkRoot(...)`)
안일 때만 따라간다. 그 밖을 가리키는 링크 파일은 이제 스테이징되지 않고, 링크와 실제 경로를 밝힌 오류로 그 스킬의 적재가
실패한다. 루트 안을 가리키는 링크를 따라가는 것은 의도된 동작이다. 테스트는 `SkillLinkStagingTest` 와
`ReadOnlyLocalFileSystemTest.linkedFileConfined`.

## EE-17 — 스테이징이 프로세스 사이에서 경합한다 · **닫힘** *(2026-10-05)*

**무엇을.** 임시 형제 디렉터리에 복사한 뒤 이름을 바꾸는 방식으로 스테이징을 원자화한다.

**왜.** `LocalStaging` 의 잠금은 JVM 안에서만 유효하다. 같은 워크스페이스를 쓰는 두 프로세스는 한쪽의 `deleteRecursive(target)`
(중단된 복사 정리)와 다른 쪽의 복사를 섞을 수 있다. 설계 원칙의 멀티 인스턴스 요구와 맞지 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalStaging.java` 의 `stage` / `copy`.

**언제 다시 볼까.** 한 워크스페이스를 여러 노드나 프로세스가 공유하는 배치를 지원할 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-10-05)

`LocalStaging` 은 이제 대상 디렉터리에 직접 복사하지 않는다. 파일과 마커를 형제 디렉터리 `{contentKey}.tmp-{hex 32자}` 에 쓰고
거기서 검증한 뒤 한 번에 내놓는다. 실패한 복사는 그 임시 디렉터리만 지운다. 시작 스윕은 유예 기간이 지난 `*.tmp-*` 도 치운다.
마커를 마지막에 쓰는 것, EE-37 의 재해시, EE-4 의 `.gitignore`, 워크스페이스가 곧 소스일 때의 지름길은 그대로다.

착수해 보니 항목의 서술과 달랐던 것.

1. **심각도(규칙 셋)가 적힌 것보다 무거웠다.** 항목은 중단된 복사를 치우는 `deleteRecursive(target)` 만 적었다. 옛 코드에는
   지우는 자리가 하나 더 있었다 — 읽기 실패나 해시 불일치 때의 `discard(target)` 이 **다른 프로세스가 방금 완성해 경로까지
   내준 사본**을 지웠다.
2. **처방(규칙 다섯)은 VFS SPI 로는 적용되지 않는다.** `VirtualFileSystem.move` 는 파일 하나를 옮긴다 — `LocalFileSystem.move`
   는 디렉터리를 "Not a regular file" 로 거절하고, S3 · GridFS 는 복사 후 삭제다. 그래서 보장이 모드마다 다르다.
   - **호스트 디렉터리**(`workspaceRoot` 모드, 또는 작업 디렉터리가 로컬 경로이고 임시 디렉터리가 호스트에서 보이는
     `.fileSystem(vfs)`): `Files.move(…, ATOMIC_MOVE)` 한 번이다. 읽는 쪽은 대상이 없거나 완성된 것만 본다. 경합에서 진 쪽은
     자기 사본을 버리고 이긴 쪽의 것을 손대지 않고 돌려준다. 잘못된 대상이 자리를 차지하고 있으면(이 변경 전의 중단된 복사,
     EE-37 의 심어 둔 사본) 옆으로 옮기고 → 바꿔 넣고 → 지운다. 이름 바꾸기가 두 번이라 그 사이 대상이 **잠깐 없다**(절반만
     있는 일은 없다).
   - **그 밖의 파일 시스템**(S3 · GridFS): 원자적이지 않다. 검증된 파일을 대상에 하나씩 옮기고 마커를 마지막에 옮긴다. 키가
     어긋난 마커는 먼저 지운다. 커밋 지점은 여전히 마커 하나다. 지켜지는 것은 둘이다 — 어떤 스테이저도 대상이나 그 안의
     리소스 파일을 지우지 않고, 검증에 실패한 바이트는 대상에 닿지 않는다.

**닫지 않은 것.** (1) 호스트 모드에서 두 프로세스가 같은 잘못된 대상을 동시에 바꾸면 둘째가 첫째의 새 사본을 밀어낼 수 있다 —
세 번 시도하고 `StagingException` 으로 포기한다. (2) 비호스트 모드에서 진 쪽은 내놓을 때 이긴 쪽의 마커가 있어야 알아차린다.
없으면 같은 바이트를 덮어쓴다. (3) 비호스트 모드는 호스트 루트 없이 `LocalFileSystem` 위에서만 시험했다 — **실제 S3 · GridFS
로는 돌리지 않았다.** (4) 죽은 프로세스가 남긴 임시 디렉터리는 빌려 쓰는 VFS 에서는 치워지지 않는다(스윕이 돌지 않는다, EE-2 와
같은 모양). (5) JVM 둘로 돌린 테스트는 없고 Windows 에서도 해 보지 않았다 — 열린 파일이 있는 디렉터리의 이름 바꾸기는 거기서
실패한다.

테스트(`LocalStagingTest`, 새 파일 — "다른 프로세스" 는 같은 디렉터리 위의 둘째 제공자이고 소스 파일 시스템의 훅에서 움직이므로
타이밍에 기대지 않는다): `targetIsNeverVisibleHalfCopied`, `failingStagerLeavesTheOtherProcessCopy`, `loserAdoptsTheWinnersCopy`. 셋 다
고치기 전 코드에서 실패했다. `interruptedTargetIsReplaced` 는 전에도 통과한 회귀 가드다. 기존
`LocalExecutionEnvironmentProviderStagingTest` 32건은 고치지 않고 통과하고, 거기에 스윕 테스트 하나
(`sweepRemovesAbandonedTemporaryDirectories`)를 더했다.

> **보강 (2026-10-05, PR #227 리뷰).** 위 "닫지 않은 것" (1) 을 닫았다. 리뷰가 재현한 대로, 잘못된 대상이 자리를 차지한 채 두
> 프로세스가 같은 키를 스테이징하면 늦은 쪽이 **먼저 끝낸 쪽의 멀쩡한 사본**을 옆으로 옮기고 지웠다 — "스테이징됐나" 를 묻는
> 것과 "자리에 뭔가 있나" 를 묻는 것이 두 단계라 그 사이에 완성본이 들어올 수 있었다. 바이트는 같아도 이긴 쪽이 이미 경로를
> 내준 디렉터리가 사라진다. 이제 옆으로 옮긴 디렉터리가 그 키의 완성본이면 **되돌려 놓고** 자기 사본을 버린다. 되돌릴 자리가
> 그새 또 찼으면 그 사본만 버리고 다시 시도한다. 테스트 `aValidCopyMovedAsideIsRestored` 는 워크스페이스 파일 시스템의 `exists`
> 에 훅을 걸어 그 순간을 만들고, 대상 디렉터리의 inode 가 이긴 쪽의 것 그대로임을 단언한다(고치기 전에는 다른 inode 였다).
> 남은 틈은 옮겼다가 되돌리는 두 rename 사이에 대상이 잠깐 없다는 것이다.

## EE-18 — 백그라운드 `Bash` 가 사용 불가 환경과 notice 를 다루지 않는다 · **닫힘** *(2026-09-29)*

**무엇을.** 백그라운드 `Bash` 가 사용 불가 환경에서 오류를 내고, `ShellCommandResult.notices()` 를 결과에 싣게 한다.

**왜.** 세 가지다. 사용 불가 환경에서도 "Background task started" 를 보고한다. `BackgroundBashTask` 가 notice 를 버린다. timeout
경로에는 notice 가 아예 없다. 빌드 리뷰 1 부터 열려 있던 지적이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BashTool.java` 의 백그라운드 분기,
`BackgroundBashTask.java`.

**언제 다시 볼까.** 샌드박스 제공자를 붙일 때(notice 를 처음 내는 셸), 또는 EE-13 을 다룰 때. 워크스페이스
샌드박스 설계의 구현 순서 3단계(OpenSandbox 제공자)가 이 항목을 선행 조건으로 둔다 — 샌드박스 셸은 세션 재생성·샌드박스
소실을 notice 로만 알리므로, 백그라운드 경로가 그것을 버리면 모델은 cwd 가 초기화된 것을 모른다.

출처: 빌드 리뷰 1 · 3.

### 닫힘 (2026-09-29)

세 가지를 모두 고쳤다. (1) 백그라운드 분기는 셸을 부르기 전에 환경이 `UnavailableExecutionEnvironment` 인지 보고, 그렇다면
포그라운드와 같은 문구(`UnavailableExecutionEnvironment.message()`)의 오류를 돌려준다 — "Background task started" 를 보고하지
않는다. (2) `BackgroundBashTask` 가 결과의 notice 를 보관하고 `BashOutput` 이 완료·실패 보고의 출력 앞에
`[environment] ...` 줄로 싣는다. 출력과 같은 한 번 읽기 계약이고(`takeNotices()`), `filter` 정규식은 notice 에 적용되지 않는다.
PR #196 의 리뷰가 찾은 경합도 고쳤다 — `BashOutput` 의 대기가 원시 future 에 걸려 있어 완료 핸들러가 결과를
기록하기 전에 깨어나면 exit code·출력·notice 없이 "Failed" 를 보고할 수 있었다. 이제 대기와 상태는 기록된 결과만
보고(`settled`), `BashOutput` 은 상태를 먼저 읽고 출력을 읽는다. (3) timeout·실행 실패 경로에도 notice 가 실리도록 `ShellExecutionException`(과 `ShellTimeoutException`)에 `notices()` 와 그것을
받는 생성자를 더했다. 포그라운드 `Bash` 의 timeout·실패 오류도 이제 notice 를 앞에 싣는다. 셸 구현(샌드박스 셸)이 새 생성자로
notice 를 넘겨야 실제로 보인다. 테스트는 `BashToolTest` 와 `BashOutputToolTest` 의 notice·사용 불가 환경 케이스.

## EE-19 — artifact 보관이 이름 충돌·중복 집계·조용한 실패를 낸다 · **닫힘** *(2026-10-05)*

**무엇을.** 보관 경로에 원본의 상대 경로를 반영하고, 재등록을 한 번만 세고, 크기를 모를 때와 예외가 났을 때 note 를 붙인다.

**왜.** 네 가지다. `a/report.md` 와 `b/report.md` 가 같은 보관 경로로 간다. `Edit` 마다 다시 등록하면서 바이트가 한도에 다시
더해진다. `getMetadata` 가 실패하면 `fallbackSize=0` 이라 한도 검사를 건너뛴다. 바깥 `catch (Exception)` 은 note 를 달지 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/artifact/ArtifactArchive.java` 의 `register`.

**언제 다시 볼까.** artifact 가 덮어써졌거나 한도에 일찍 걸린다는 보고가 있을 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-10-05)

네 결함을 따로 확인하고 따로 고쳤다.

| 결함 | 확인 | 고친 것 |
|------|------|---------|
| 이름 충돌 | 참이고 조용했다 — 둘째 파일이 첫째를 덮고 두 artifact 가 같은 경로를 가리켰다 | 보관 경로가 `artifacts/{key}/{작업 디렉터리 기준 상대 경로}` 다. 기준은 `FileStamps.key` 와 같은 방식으로 고르고, `VfsPaths.resolveUnder` 가 `report.md` · `./report.md` · 절대 경로 표기를 한 경로로 만든다 |
| 중복 집계 | 참 | `ArtifactCollector.totalBytes` 가 경로마다 한 번, 마지막 크기로 센다. 새 `totalBytesExcluding(storage, path)` 로 한도 검사가 덮어쓸 경로를 뺀다 |
| 크기를 모를 때 | **`Edit` 에서만 참**(아래 1) | 음수 `fallbackSize` 가 "모름" 이다. `Edit` 이 `-1` 을 넘기고, 영속되지 않는 환경에서 크기를 모르면 등록하지 않고 note 를 단다 |
| 바깥 `catch` | 참 | `[artifact not registered: registering it failed: <message>]` 를 단다 |

착수해 보니 항목의 서술과 달랐던 것.

1. **셋째 결함은 조건부로 참이었다 (규칙 넷의 "갈래를 센다").** `fallbackSize=0` 을 넘기는 것은 `ArtifactAwareEditTool` 뿐이다.
   `ArtifactAwareWriteTool` 은 자기가 쓴 UTF-8 바이트 수를 넘기고 그 값은 한도에 걸린다 — `fallbackSizeIsHeldToTheLimits` 는
   고치기 전에도 통과했고 가드로 남겼다.
2. **보관 경로를 다시 짜는 독자는 없었다 (규칙 여섯).** `register` 의 호출자는 두 도구뿐이고(`\.register(` 와 `::register` 로
   셌다), main 어디도 보관 경로를 조립하지 않는다 — `FileArtifact.getPath()` 로만 읽는다. 루트에 있는 파일의 경로는 전과 같다.

**닫지 않은 것.** (1) 수집기는 여전히 등록마다 `FileArtifact` 를 하나씩 갖는다 — 같은 경로가 결과에 두 번 나올 수 있다
(`OrcaAgentExecutor` 가 iteration 별 보고에 `sliceFrom` 을 쓰므로 그대로 두었고, 한도만 한 번 센다). (2) 영속되는 환경에서는
크기를 몰라도 0 으로 등록되고 note 가 없다 — 거기에는 한도가 없다. (3) 작업 디렉터리 밖의 파일은 정규화한 전체 경로 아래에
보관되어 워크스페이스 안의 같은 상대 경로와 겹칠 수 있다(`/tmp/a` 대 `<base>/tmp/a`). (4) 경로 세그먼트를 정제하지 않는다
(이름의 `:` 는 로컬 제어 저장소에서 여전히 실패한다). (5) 재등록이 한도에 걸리거나 복사에 실패하면 이전 artifact 항목이 수집기에
남는다 — 그리고 그때 이전 보관본이 지워졌다(EE-79, 같은 날 닫았다).

테스트(고치기 전 코드에서 실패했다): `ArtifactArchiveTest` 의 `sameNameInDifferentDirectoriesDoesNotCollide`,
`reRegistrationIsCountedOnce`, `unknownSizeIsNotArchived`, `unexpectedFailureAddsNote`, `ArtifactAwareEditToolTest` 의
`editingTwiceCountsTheFileOnce`, `unreadableSizeAfterEditAddsNote`. `ArtifactCollectorTest.totalBytesCountsAPathOnce` 는 수정과 함께
더해서 이전 실행이 없다.

## EE-20 — 실행 환경 키가 없는 컨텍스트에서 `Skill` 이 성공한다 · **닫힘** *(2026-10-05)*

**무엇을.** `EXECUTION_ENVIRONMENT` 가 없는 `ToolContext` 에서 `Skill` 이 오류를 돌려주게 한다.

**왜.** 지금은 경고를 남기고 `${AIMON_SKILL_DIR}` 를 비운 채 성공한다. 설계 §3 의 "호스트 폴백 없음" 결정대로라면 오류다. 키가
없는 컨텍스트는 손으로 만든 것뿐이라(모든 실행 경로가 키를 넣는다) 실제 영향은 테스트와 임베더에 한정된다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/SkillRenderContextAccess.java`.

**언제 다시 볼까.** 손으로 만든 컨텍스트로 `Skill` 을 부르는 임베더가 생길 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-10-05)

`SkillRenderContextAccess.builderFor` 가 스테이징할 자원이 있는 스킬에 대해 환경을 `ExecutionEnvironmentAccess.require` 로
꺼낸다. 컨텍스트에 `EXECUTION_ENVIRONMENT` 가 없으면 WARN 대신 `IllegalStateException("No execution environment in tool
context")` 을 던지고, 두 호출처가 그것을 오류로 바꾼다 — `Skill` 도구는 `ToolResult.error("Failed to stage skill '<name>': No
execution environment in tool context")`, 슬래시 명령은 같은 문구의 실패 결과다. 문구와 예외는 환경이 필요한 다른 도구(파일
도구 · `Bash`)가 키가 없을 때 내는 것과 같다. 두 호출처가 그 예외를 오류로 받는 것은 EE-15 가 catch 를 넓힌 덕이다 — 그 전에도
`Skill` 은 바깥 catch 가 `Skill activation failed: …` 로 받았겠지만 슬래시 경로에서는 `SkillBackedCommandExecutor` 밖으로
예외가 새어 나갔을 것이다.

**자원이 없는 스킬은 그대로다.** 손으로 만든 `Skill`(`StagedResource` 없음)은 스테이징할 것이 없으므로 환경을 보지 않고,
`${AIMON_SKILL_DIR}` 를 비운 채 WARN 으로 렌더한다. 환경이 필요한 순간에만 묻는 것은 사용 불가 환경과 같은 선이다 — 사용 불가
환경도 `stage()` 를 부를 때에야 실패하고, 자원 없는 스킬은 사용 불가 환경에서도 성공한다. 키가 없다고 그 스킬까지 막으면 호스트
폴백을 막는 것이 아니라 아무 일도 하지 않을 스킬을 막는 것이다. 그래서 바뀐 것은 정확히 "스테이징이 필요한데 환경이 없는"
한 칸이다.

착수해 보니 항목의 서술과 달랐던 것.

1. **근거(규칙 둘 · 여섯)는 참이었다.** main 소스에서 `ToolContext` 를 조립해 `Skill` 이나 슬래시 명령에 닿는 곳 —
   `OrcaAgentExecutor.createToolContext` 와 `executeCommand`, `DefaultSubagentExecutor`, `RoutineExecutor` — 은 넷 다 키를
   싣는다(제공자가 없거나 실패하면 사용 불가 환경으로라도). `ReActLlmDeriver` 도 컨텍스트를 만들지만 도구가 메모리 관찰 도구뿐이라
   `Skill` 에 닿지 않는다. 그러니 키가 없는 컨텍스트는 정말로 손으로 만든 것뿐이다.
2. **심각도(규칙 셋)는 적힌 대로 테스트와 임베더에 한정됐고, 그 "테스트" 가 실제로 있었다.** 고친 뒤 `aimon-core` 테스트에서
   13건이 깨졌는데(`BuiltinSkillsIntegrationTest` 8건, `BuiltinSkillToolIntegrationTest` 5건), 전부 레지스트리로 적재한 스킬을
   `ToolContext.empty()` 로 부르고 성공을 단언하던 것이었다 — 고치기 전에는 `${AIMON_SKILL_DIR}` 를 빈 문자열로 렌더한 본문을
   성공으로 보고 있었다. 두 클래스에 환경을 실은 컨텍스트를 주었다. 프로덕션 경로에서 깨진 것은 없었다.
3. **처방(규칙 다섯)은 그대로 들었다.**

테스트: `SkillRenderContextAccessTest` — 자원이 있고 환경이 없으면 `NO_ENVIRONMENT_MESSAGE` 로 던진다(이전의 "디렉터리를 비워
둔다" 테스트를 대신한다), 자원도 환경도 없으면 빈 컨텍스트다(그대로). `SkillToolTest` — 환경 없는 컨텍스트에서 스테이징할
스킬을 부르면 오류이고 본문이 `bash /run.sh` 로 렌더되지 않는다. `SkillBackedCommandExecutorTest` — 같은 경우가 명령의 실패
결과이고 스킬 실행기는 불리지 않는다. 셋 다 고치기 전 코드에서 실패한다.

## EE-21 — 제공자 팩토리로 만든 제공자는 소유자가 없다 · **닫힘** *(2026-09-30)*

**무엇을.** `OrcaAgentRuntimeFactory.withExecutionEnvironmentProviderFactory` 로 만든 제공자를 누가 닫는지 정하고 Javadoc 을
고친다.

**왜.** 그렇게 만든 제공자는 아무도 닫지 않고, `doCreate` 가 제공자를 만든 뒤 실패하면 새어 나간다. Javadoc 은 "Bootstrap uses
this" 라고 하지만 부트스트랩은 `withExecutionEnvironmentProvider` 를 쓴다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/OrcaAgentRuntimeFactory.java` 의
`withExecutionEnvironmentProviderFactory` 와 `doCreate`.

**언제 다시 볼까.** 이 팩토리 경로를 쓰는 조립이 처음 생길 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-09-30)

**런타임이 소유한다**(메인테이너 결정). 호출자에게 맡기는 쪽은 처방이 될 수 없었다 — 함수를 넘긴 호출자는 런타임이 닫히는
시점도 `create(...)` 가 실패한 사실도 알 수 없다. 그래서 `withExecutionEnvironmentProviderFactory` 가 돌려준 제공자는
`OrcaAgentRuntime.close()` 가 (다른 자원 뒤에) 닫고, `doCreate` 가 함수의 답을 받은 뒤 실패하면 그 자리에서 닫는다 — 닫기
실패는 원래 예외에 suppressed 로 붙는다. `withExecutionEnvironmentProvider(p)` 로 준 공유 제공자는 계속 빌린다. 둘 중 나중에
부른 것이 소유 여부까지 정한다. 이것은 설계 §4.3 원칙 8("런타임은 아무것도 닫지 않는다")을 좁히는 결정이므로 설계 §4.3 에
예외로 적었다. "Bootstrap uses this" 라는 Javadoc 도 고쳤다 — 부트스트랩은 공유 경로를 쓰고 제공자를 teardown 계획에 올린다.
코드: `OrcaAgentRuntimeFactory`(`doCreate` → `assemble`), `OrcaAgentRuntime.Builder.ownsExecutionEnvironmentProvider`.
테스트는 `OrcaAgentRuntimeFactoryEnvironmentWiringTest` 의 네 행(런타임이 닫음 · 실패한 create 가 닫음 · 닫기 실패는
suppressed · 공유 제공자는 닫지 않음)이며, 앞의 셋은 수정 전 코드에서 실패하는 것을 확인했다.

같은 실패 경로의 누수 하나를 함께 닫았다 — `withWorkflowRunnerEnabled(true)` 면 `doCreate` 가 에이전트 범위
`WorkflowRunner`(자기 풀을 가진다)를 도구 제공자 등록 **전에** 만들므로, 등록이 던지면 그 러너도 닫을 주인이 없었다. 이제
등록 단계가 실패하면 러너를 닫는다. 테스트는 같은 클래스의 `failedCreateClosesWorkflowRunner` 이고, 역시 수정 전에 실패한다.

PR #202 의 리뷰가 둘을 더 찾았다. (1) `OrcaAgentRuntimeManager.getOrCreateInternal` 은 `create(...)` 가 성공한 뒤 훅 등록기나
레지스트리 등록이 던지면 런타임을 닫지 않았다 — 제공자 함수 경로에서는 소유한 제공자까지 샌다. 이제 닫고 다시 던진다.
그 누수를 특성화해 두었던 `OrcaAgentRuntimeManagerTest` 의 행을 `verify(newContext).close()` 로 뒤집었다. (2) 런타임이 바깥
자원(소유한 제공자)을 닫게 되었으므로 `OrcaAgentRuntime.close()` 를 멱등으로 만들었다. `docs/overview/scope-model.md` 의 §2 표와
§3 문단, 시작 가이드의 `close()` 안내(두 문서 모두 한/영)에도 이 예외를 적었다.

## EE-22 — `AimonStack.fileSystem(id)` 가 제어 저장소를 돌려줄 수 있다 · **닫힘** *(2026-10-05)*

**무엇을.** 로컬이 아닌 팩토리나 공유 제공자(Spring 빈) 배치에서도 `fileSystem(id)` 가 워크스페이스를 돌려주게 하거나,
Javadoc 을 실제 동작에 맞춘다.

**왜.** 그 배치에서는 제공자의 파일 시스템을 알 수 없어 제어 저장소를 돌려준다. Javadoc 은 워크스페이스라고 적는다.

**어디.** `modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/assemble/StackAgentRuntimeProvisioner.java`(2026-09-29 기준
295–297행).

**언제 다시 볼까.** 스타터 사용자가 `fileSystem(id)` 로 워크스페이스를 읽으려 할 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-10-05)

항목의 둘째 갈래(Javadoc 을 실제 동작에 맞춘다)다. 동작은 바꾸지 않았다. 호출자의 제공자를 쓰는 배치에서 스택은 그
제공자의 워크스페이스를 모르고, 모르는 것을 돌려줄 방법은 없다 — 첫 갈래는 제공자 SPI 에 "워크스페이스 파일 시스템을
내놓아라" 를 더해야 하는 일이라 이 항목의 크기를 넘는다.

착수해 보니 항목의 서술과 달랐던 것.

1. **절반은 이미 해소되어 있었다.** `AimonStack.fileSystem(id)` 의 Javadoc 은 2026-10-03 에 `a0f0dd6`(#205 리뷰 반영)이
   "`localAt` 과 호출자의 제공자(`ExecutionEnvironmentSpec.provider` · `shared`)에서는 `.aimon/` 제어 저장소를 돌려준다,
   워크스페이스는 제공자에게서 읽어라" 로 이미 고쳐 두었다. 항목이 인용한 파일(`StackAgentRuntimeProvisioner`)의
   `Assembly.getFileSystem()` Javadoc 만 여전히 "the workspace file system the runtime's executions work in" 이라고 적고
   있었다. 그 Javadoc 을 배치 세 갈래(아래)로 고쳤다.
2. **조건(규칙 넷의 "배치 형태를 뭉뚱그린 단어")이 틀렸다.** 항목은 "로컬이 아닌 팩토리나 공유 제공자(Spring 빈) 배치" 라고
   적었다. 갈래를 세어 보니 셋이다. `localAt` + 스택의 제공자 → 워크스페이스(파일 도구가 보는 그대로, `.aimon/` 가림).
   공급 또는 팩토리 파일 시스템 → 그 파일 시스템 자체(워크스페이스이고, 제어 저장소는 그 안의 `.aimon/` 이며 **가려지지
   않는다**). `localAt` + 호출자의 제공자 → **제어 저장소**. 제어 저장소를 돌려주는 것은 항목이 짚은 "로컬이 아닌" 배치가
   아니라 **로컬** 배치였다. 둘째 갈래의 "가려지지 않는다" 는 어느 문서에도 없었으므로 `AimonStack` 의 Javadoc 에도 한 줄
   더했다.

테스트: `ControlRootLayoutTest.callerProviderLeavesFileSystemAtTheControlStore` — `localAt` 과 `ExecutionEnvironmentSpec.shared`
로 세운 스택에서 `fileSystem(id)` 로 쓴 파일이 `{workspace}/.aimon/` 에 떨어지고, 워크스페이스 루트와 제공자의 워크스페이스에는
없으며, 런타임의 제어 저장소에서 보인다. 동작을 바꾸지 않은 항목이므로 이 테스트는 고치기 전에도 통과한다 — Javadoc 이
적는 동작을 고정해 두는 테스트다.

## EE-23 — 프로비저닝이 중간에 실패하면 자원이 샌다 · **닫힘** *(2026-09-30)*

**무엇을.** `createStores` 이후 `createRuntime` 이 던지면 이미 만든 제어 파일 시스템과 제공자(파일 시스템·셸)를 닫는다.

**왜.** 지금은 teardown 싱크에 등록되기 전에 실패하므로 아무도 닫지 않는다.

**어디.** `modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/assemble/StackAgentRuntimeProvisioner.java`(2026-09-29 기준
350행).

**언제 다시 볼까.** 런타임 생성 실패가 반복되는 배포에서 파일 핸들이나 셸 프로세스가 쌓일 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-09-30)

실제 범위는 항목의 서술보다 넓었다. 새는 것은 `createStores` 뒤 `createRuntime` 의 실패만이 아니라, 런타임을 만든 뒤
커스터마이저가 던지는 경우(런타임의 MCP 클라이언트·워크플로 러너까지)도였다. 그리고 두 호출 경로의 사정이 달랐다 —
시작 경로는 싱크가 teardown 계획이라 스택 빌드 실패 때 계획이 이미 닫아 주었고, **새는 것은 테넌트 경로**였다
(`provision()` 의 로컬 목록은 예외와 함께 버려진다). 그래서 `StackAgentRuntimeProvisioner.createRuntime` 이 자원을
로컬에 모았다가 **런타임이 완성된 뒤에야** 싱크에 넘기고, 실패하면 런타임(만들어졌다면)과 자원을 만든 역순으로 닫고
다시 던진다. 싱크는 실패를 전혀 보지 못하므로 시작 경로에서 같은 자원을 두 번 닫지 않는다. 테스트는
`AimonStackProvisioningRollbackTest` — 테넌트 행은 수정 전 코드에서 실패하는 것을 확인했고, 시작 경로 행은 한 번만
닫는다는 것을 고정한다(수정 전에도 통과한다 — 거기서는 누수가 아니었으므로).

## EE-24 — 사용 불가 환경의 사용자 컨텍스트가 호스트 디렉터리를 보여 줄 수 있다 · **닫힘** *(2026-10-05)*

**무엇을.** 서술자의 작업 디렉터리가 비었을 때 스냅숏 값으로 떨어지지 않게 한다.

**왜.** 사용 불가 환경의 서술자는 작업 디렉터리가 비어 있고, `UserContextMessageBuilder` 는 그때 스냅숏의 값을 쓴다. 그 값은
호스트 경로일 수 있어 설계 §5.1 과 어긋난다. EE-10(스냅숏에서 작업 디렉터리를 빼기)을 하면 함께 사라진다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/prompt/UserContextMessageBuilder.java`(호출은
`OrcaAgentExecutor`).

**언제 다시 볼까.** EE-10 을 다룰 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-10-05)

`UserContextMessageBuilder.build(snapshot, executionWorkingDirectory)` 는 이제 실행의 작업 디렉터리만 쓴다. `null` 이나 빈 값이면
`working-directory` 항목을 내지 않는다. 한 인자짜리 `build(snapshot)` 도 그 항목을 내지 않는다. 이어서 EE-10 이 스냅숏의 필드를
지웠다.

착수해 보니 항목의 서술과 달랐던 것.

1. **심각도(규칙 셋 · 여섯)가 적힌 것보다 가볍다 — 출하되는 스택에서는 닿지 않는다.** 이 블록은
   `AgentEnvironmentSnapshotProvider` 가 실행기에 설정되어 있을 때만 주입되는데,
   `OrcaAgentExecutorFactory.withAgentEnvironmentSnapshotProvider` 를 부르는 main 소스가 부트스트랩 · CLI · 스타터 · 샘플 어디에도
   없다(`\.withAgentEnvironmentSnapshotProvider(` 와 타입 이름으로 셌다, 2026-10-05). 결함은 제공자를 직접 꽂은 임베더에게만
   닿았다. 그 사실 자체는 새 항목이다(EE-78).
2. **"그 값은 호스트 경로일 수 있다" 의 출처는 javadoc 예시였다.** `user.dir` 을 넣는 수집기는 main 에 없다 —
   `new DefaultAgentEnvironmentSnapshotProvider(` 와 `AgentEnvironmentSnapshot.builder()` 의 main 호출 지점은 0건이다.
3. **이 빌더에 닿는 경로는 턴 하나다.** 서브에이전트와 스킬 포크는 이 빌더를 쓰지 않고 시스템 프롬프트에
   `EnvironmentBlocks.render(descriptor)` 를 붙이며, 그쪽은 서술자의 작업 디렉터리가 비면 이미 생략한다. 루틴은 사용자 컨텍스트
   메시지를 만들지 않는다.

**닫지 않은 것.** 이 수정 전에 호스트 경로가 `messages[0]` 로 저장된 세션은 다시 열어도 그 메시지를 그대로 갖는다.

테스트(둘 다 고치기 전 코드에서 실패했다): `UserContextMessageBuilderTest.blankExecutionWorkingDirectoryDoesNotFallBackToTheSnapshot`
(빈 문자열 · 공백 · `null`), `OrcaAgentExecutorUserContextInjectionTest.unavailableEnvironmentShowsNoWorkingDirectory`(던지는 환경
제공자). 옛 대체 동작을 고정하던 `UserContextMessageBuilderTest` 의 세 테스트는 실행의 값으로 넘기도록 고쳤다.

> **2026-10-05 (같은 날) — 위 빌더와 두 테스트 클래스는 이제 없다.** EE-78 이 그 블록을 통째로 걷어냈다
> (`UserContextMessageBuilder`, `UserContextMessageBuilderTest`, `OrcaAgentExecutorUserContextInjectionTest`). 호스트 경로가
> 새 세션에 나갈 길 자체가 없어졌고, "닫지 않은 것" — 이미 저장된 `messages[0]` — 은 그대로다.

## EE-25 — 워크플로 격리 오류가 실제 원인을 가린다 · **닫힘** *(2026-09-29)*

**무엇을.** 부모 환경이 사용 불가일 때 그 원인을 오류에 싣는다.

**왜.** 지금은 "does not support isolation" 으로 보고되어, 환경이 왜 사용 불가인지(제공자 없음, 샌드박스 다운)가 사라진다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/workflow/impl/DefaultWorkflowContext.java` 의 `resolveEnv`.

**언제 다시 볼까.** 격리 워크플로가 실패했다는 보고에서 원인을 찾기 어려울 때.

출처: 빌드 리뷰 3.

### 닫힘 (2026-09-29)

`ExecutionEnvironment.isolate` 의 계약에 두 대답을 나눴다 — **빈 값**은 "이런 환경에는 격리가 없다", **던짐**은 "여기서
격리를 거절한다, 메시지가 그 이유다". `UnavailableExecutionEnvironment.isolate` 는 파일 시스템·셸·`stage()` 처럼 자기
`ExecutionEnvironmentUnavailableException`(원인을 담은)을 던진다. `resolveEnv` 는 원래 던짐을 잡아 메시지를 싣고
있었으므로, 바꾼 것은 그 예외를 `WorkflowException` 의 원인으로 잇는 것뿐이다. 이제 오류는 "could not isolate branch
'…': Execution environment unavailable: no ExecutionEnvironmentProvider is configured — refusing to run unscoped (C30)"
처럼 읽힌다. 테스트는 `UnavailableExecutionEnvironmentTest.isolateThrowsWithTheCause`,
`WorkflowPhase4Test.isolateWithoutEnvironmentIsRunFatal`·`isolateOnFailingProviderReportsTheReason`.

**어디가 달랐다.** 항목은 `resolveEnv` 를 가리켰지만 원인이 사라지는 자리는 환경 쪽이었다 — 사용 불가 환경이 원인을
들고 있으면서 `isolate()` 에만 빈 값을 돌려줬다. `resolveEnv` 에서 `instanceof UnavailableExecutionEnvironment` 를 보는
처방은 ArchUnit 의 `workflow` 허용 목록을 넓혀야 했고, `isolate()` 를 부르는 다른 코드는 여전히 빈 값을 받았을 것이다.

## EE-26 — 워크스페이스 안 스킬의 스테이징 경로를 격리 브랜치가 쓸 수 없다 · **닫힘** *(2026-10-05)*

**무엇을.** 소스가 워크스페이스 자체일 때의 지름길이 격리 브랜치에서도 유효한 경로를 돌려주게 하거나, 브랜치에서는
지름길을 쓰지 않고 `.aimon-staged/` 로 복사한다.

**왜.** 지름길은 `absolute(sourceDir)` 를 그대로 돌려주고 `LocalIsolatedEnvironment.stage` 는 그 부모 경로를 통과시킨다.
브랜치 안에서는 `ScopedVirtualFileSystem` 이 그 경로에 `.worktrees/<k>/…` 접두어를 다시 붙이는데, 그 자리에는 아무것도 없다.
브랜치와 공유되는 것은 `.aimon-staged/` 뿐이다. 워크스페이스 파일 시스템 위의 VFS 스킬 저장소에만 해당하고 CLI 의
`.aimon/skills` 는 해당하지 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalStaging.java` 의 `stage` 첫 분기(66행,
2026-09-29), `LocalIsolatedEnvironment.stage`.

**언제 다시 볼까.** 워크스페이스에 둔 VFS 스킬 저장소를 격리 워크플로 단계에서 쓸 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-10-05)

격리 브랜치는 지름길을 쓰지 않고 `.aimon-staged/` 로 복사한다(`LocalStaging.stageCopy`, `421acdfe`). 다른 처방("브랜치에서
유효한 경로를 돌려준다")에는 해가 없다 — 브랜치 파일 시스템이 부모 트리에 닿는 길은 공유 접두어뿐이고 스테이징 루트가 그
유일한 것이다. 부모 환경의 동작은 그대로다.

- **항목보다 좁았다.** 실패한 것은 파일 도구뿐이다. 브랜치의 셸은 절대 경로로 부모의 파일을 열어
  `bash ${AIMON_SKILL_DIR}/x.sh` 는 돌았다.
- **항목보다 넓었다.** 브랜치가 같은 상대 경로에 파일을 써 두면 파일 도구는 브랜치의 수정본을, 셸은 부모의 파일을 봤다 —
  오류 없이 갈라졌다.
- **출하되는 조립은 이 지름길에 닿지 않는다 (규칙 여섯).** CLI 와 부트스트랩은 스킬 저장소를 워크스페이스와 다른 파일 시스템
  인스턴스 위에 만든다. 손으로 조립한 경우에만 생긴다.

**남은 것.** 부모의 지름길은 여전히 검증하지 않은 살아 있는 디렉터리를 돌려준다(설계 §4.4 에 적었다).

## EE-27 — 브랜치의 공유 접두어 검사는 대소문자를 구분한다 · **닫힘** *(2026-09-29)*

**무엇을.** `ScopedVirtualFileSystem` 의 공유 접두어 검사를 경로 규칙과 같은 `VfsPaths.isUnderIgnoreCase` 로 맞춘다.

**왜.** 경로 규칙은 대소문자를 무시하는데 공유 접두어 검사는 구분한다. 브랜치에서 `.AIMON-STAGED/x` 에 쓰면 브랜치 안에서는
허용되고 승격 때 거절되어 병합이 중단된다. 우회되는 것은 없다. EE-8 과 같은 모양이다. PR #195 리뷰 1 이 두 가지를 더
확인했다. 그런 쓰기는 부모의 스테이징 영역이 아니라 브랜치 안의 `.worktrees/<k>/.AIMON-STAGED/x` 에 놓인다(무해하지만
일관되지 않다). 그리고 대소문자를 구분하지 않는 파일 시스템에서는 브랜치 키 `a` 와 `A` 가 한 디렉터리를 나눠 쓴다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/impl/ScopedVirtualFileSystem.java` 의 `sharedPrefixes`
검사.

**언제 다시 볼까.** EE-8 을 다룰 때, 또는 대소문자를 구분하지 않는 파일 시스템에서 병합 중단 보고가 나올 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-09-29)

적힌 처방대로 `VfsPaths.isUnderIgnoreCase` 로 바꿨다. 브랜치의 `.AIMON-STAGED/x` 쓰기는 이제 부모의 스테이징 영역으로
가서 부모의 `READ_ONLY` 규칙(대소문자 무시)에 쓰는 시점에 걸린다 — 브랜치 안에 떨어지지 않고 병합까지 가지 않는다.
테스트는 `ScopedVirtualFileSystemTest.sharedPrefixMatchesIgnoringCase`,
`LocalIsolatedEnvironmentTest.stagingInAnotherCaseIsReadOnly`.

**고치지 않은 것: 브랜치 키 `a` 와 `A` 의 충돌.** 러너가 만드는 키는 구조 경로의 소문자 조각과 인덱스뿐이라 대소문자만
다른 두 키가 나오지 않는다 — 설계 리뷰가 소스로 확인했다. 충돌할 수 있는 것은 키를 직접 고르는 `isolate()` 호출자뿐이고,
막으려면 환경마다 발급한 키를 기억해야 한다(멀티 인스턴스라면 저장소까지). 가설적 호출자에게 그 값은 과하다고 보고
`LocalExecutionEnvironment.isolate` 의 javadoc 에 한계로 적었다. **새로 드러난 전제:** 이 라우팅이 안전한 것은 부모가
스테이징 영역을 `READ_ONLY` 로 지키기 때문이다. 그 규칙을 뺀 어셈블리에서는 어떤 표기로든 브랜치가 루트 스테이징 영역에
그대로 쓴다(정확한 표기로는 이전부터 그랬다). 설계 §9.2 에 적었다.

**빌드 리뷰에서 보탬.** 대소문자를 접은 뒤로 셸이 만든 브랜치 안의 스테이징 디렉터리가 새 틈이 됐다. 브랜치 `k` 의 셸이
`.aimon-staged/x`(또는 `.Aimon-Staged/x`)를 만들면 그 자리의 브랜치 규칙은 `DENY` 가 아니라 `READ_ONLY` 라 목록에는
나오는데, 파일 도구의 모든 표기는 루트 스테이징 영역으로 간다 — 병합이 루트의 파일을 읽거나 없는 것을 찾다 멈추고, 최악에는
루트 `READ_ONLY` 영역에 쓰다 반쯤 된 채 끝난다. 같은 변경의 후속 커밋에서 스코프가 브랜치 접두어 아래에서 공유 접두어에
걸리는 항목을 목록·검색에서 빼도록 고쳤다(설계 §8.4 DV-6, `LocalIsolatedEnvironmentTest.shellWrittenStagingCopyIsNeverPromoted`).

## EE-28 — `WorktreeMerge.promote` 가 브랜치의 소속을 확인하지 않는다 · **닫힘** *(2026-09-29)*

**무엇을.** `promote(parent, branches, policy)` 에 동일성·소유 검사를 둔다 — `parent` 자신이나 다른 부모의 브랜치가
`branches` 에 섞이면 거부한다.

**왜.** 브랜치 키 검사가 빠지고 경계 검사도 없어서, 그런 입력이 오면 파일마다 자기 자신 위로 복사한 뒤 브랜치 쪽 사본을
지운다. 브랜치 안에 셸로 만든 심볼릭 링크가 있으면 `getMetadata` 가 던져 병합이 반쯤 된 채 남는데, 이것은 이 변경 이전부터다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/environment/WorktreeMerge.java` 의 `promote`(76행,
2026-09-29).

**언제 다시 볼까.** `promote` 를 워크플로 엔진 밖에서 부르는 코드가 생길 때, 또는 병합이 반쯤 된 채 남았다는 보고가 나올 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-09-29)

`promote` 가 파일을 읽거나 쓰기 전에 브랜치를 검사해 `IllegalArgumentException` 으로 거부한다 — 부모 자신, 부모의 파일 시스템을
공유하는 환경(자기 위로 복사한 뒤 지우는 데이터 손실의 직접 원인), 두 번 넘긴 같은 브랜치, 새 SPI 메서드
`ExecutionEnvironment.isolatedFrom()` 이 다른 부모를 가리키는 브랜치. 비교는 동일성이다. 계보를 밝히지 않는 브랜치
(외부 제공자)는 나머지 검사만으로 받는다 — 그 느슨함은 EE-47 로 옮겼다. 심볼릭 링크의 반쯤 된 병합도 닫았다 — 올릴
파일의 메타데이터를 먼저 모두 읽어 보고, 하나라도 실패하면 아무것도 올리지 않는다. 테스트는 `WorktreeMergeTest` 의
소속 검사 다섯 건과 `unreadableBranchFileAbortsBeforePromoting`.

**확인한 것.** 항목의 "`getMetadata` 가 던진다" 는 참이다. 실제 심볼릭 링크로 돌려 봤다 — 로컬 `listRecursive` 는 파일을
가리키는 링크를 목록에 넣고(`Files.isRegularFile` 이 링크를 따라간다), `getMetadata` 와 `openInputStream` 은 둘 다
`PathValidator` 의 링크 검사에서 거절한다. `getMetadata` 가 그중 먼저 불리므로 사전 점검은 그것으로 충분하다. 자기 위로
복사한 뒤 지우는 손실은 코드를 읽어 확인했고 돌려 보지는 않았다 — 새 테스트는 거부만 확인한다.

**빌드 리뷰에서 보탬.** 닫을 때 적은 "입출력 전에" 는 로컬 제공자에서만 참이다. 소속 검사도 각 환경의 `fileSystem()` 을
부르는데, 다른 제공자는 그 첫 호출에 프로비저닝할 수 있다(설계 §13). 그래서 문구를 "파일을 읽거나 쓰기 전에" 로 고쳤다.
그리고 메타데이터 사전 점검은 원본을 읽을 수 있는지만 봤지 올릴 곳에 쓸 수 있는지는 보지 않았다 — 셸이 브랜치의
`READ_ONLY` 디렉터리(사용자 규칙의 `vendor/` 같은 것)에 쓴 파일은 여전히 병합을 반쯤 된 채 남겼다. 이제 모든 목적지를
부모의 경로 규칙과 먼저 대조한다. 규칙은 새 중립 접근자 `VirtualFileSystems.pathRules` 로 읽으며(`WorktreeMerge` 는
`filesystem.impl` 을 import 할 수 없다), 가장 바깥 층이 `withPathRules` 로 만든 파일 시스템일 때만 보인다 — 로컬 부모는
그렇고, 다른 것은 예전처럼 쓸 때 거절된다. 테스트는 `WorktreeMergeTest.readOnlyDestinationAbortsBeforePromoting`
(설계 §8.4 DV-8·DV-9).

## EE-29 — 격리 브랜치 안에서 다시 격리할 수 없다 · **닫힘** *(2026-09-29)*

**무엇을.** `LocalIsolatedEnvironment` 가 `isolate()` 를 재정의해 중첩 격리를 지원하거나, 지원하지 않는다는 것을 원인과 함께
보고한다.

**왜.** 재정의가 없어서, 격리 브랜치 안에서 시작한 워크플로에 격리 단계가 있으면 그 실행이 실패한다. EE-25(격리 오류가 실제
원인을 가린다)와 이웃한다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalIsolatedEnvironment.java`.

**언제 다시 볼까.** 중첩 워크플로에서 격리 단계를 쓰려 할 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-09-29)

두 번째 길 — 지원하지 않는다는 것을 원인과 함께 보고한다. `LocalIsolatedEnvironment.isolate` 가 "nested isolation is
not supported: this environment is already the isolated workflow branch 'k' (.worktrees/k); …" 를 담은
`UnsupportedOperationException` 을 던지고, EE-25 의 경로로 러너의 run-fatal 오류에 실린다. 빈 값을 돌려주지 않은 것은
그러면 EE-25 의 증상("does not support isolation")이 그대로 재현되기 때문이다. 테스트는
`LocalIsolatedEnvironmentTest.nestedIsolationIsRefused`, `WorkflowPhase4Test.nestedIsolationIsRunFatalWithTheReason`.

**지원하지 않은 근거**(설계 §1.4). 스코프 위의 스코프는 작업 디렉터리가 `"."` 이라 절대 경로를 잃는다. 바깥 브랜치를
병합하면 안쪽 브랜치의 미병합 디렉터리가 루트의 `.worktrees/` 로, 곧 **다른 브랜치의 디렉터리로** 올라간다. EE-28 의
소속 검사는 계보 사슬이 필요해진다. 샌드박스의 git worktree 안 worktree 는 코어가 시험할 수 없는 약속이다.
**착수해 보니 더 큰 것:** 둘째 위험은 중첩과 무관하게 **지금도** 있다 — 브랜치가 `.worktrees/other/x` 에 쓰면 그것이
병합에서 다른 브랜치의 디렉터리로 올라간다. EE-46 으로 옮겼다.

## EE-30 — 백그라운드 워크플로가 호출자의 실행 환경을 잃는다 · **열림**

**무엇을.** `Workflow` 와 `GraalJsWorkflow` 의 백그라운드 경로가 쓰는 에이전트 범위 러너에 호출한 실행의 부모 환경을 넘긴다.

**왜.** 그 러너는 부모 환경 없이 만들어진다. 그래서 격리 브랜치 안에서 시작한 백그라운드 워크플로는 기본 워크스페이스를
기준으로 환경을 해석한다. 이 변경 이전부터 있던 모양이지만 `execution-environment.md` §8 의 전달 규칙이 이 생성 경로를 덮지 않는다. 리뷰어가
하위 에이전트 보고를 옮긴 것이고 전부를 직접 다시 확인하지는 않았다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/OrcaAgentRuntimeFactory.java` 의 에이전트 범위
`WorkflowRunners.create` 호출(1088~1092행, 2026-09-29).

**언제 다시 볼까.** 격리 브랜치 안에서 백그라운드 워크플로를 돌릴 때, 또는 샌드박스 제공자를 붙일 때. 부모 환경 없이
해석하는 그 요청에는 에이전트 런타임 id 와 주체만 실리고 세션·실행 id·에이전트가 없다. 워크스페이스 샌드박스의 바인딩
정책은 그런 요청으로 워크스페이스를 정할 수 없으므로 사용 불가 환경을 돌려주고, 그 러너의 격리 단계는 C30 으로 실패한다.

*(2026-10-17 더함, EE-102 설계 Q3.)* 이 러너의 요청에는 호출한 턴의 `requestAttributes` 도 실리지 않는다 — EE-102 가 일부러
싣지 않았다. 이 항목을 고칠 때 함께 정한다: 부모 환경을 넘기면 속성은 군더더기이고, 속성으로 새로 해석하면 부모와 다른 답이
나올 수 있다.

*(2026-10-18 — 트리거가 왔다.)* 샌드박스 제공자가 붙었다(aimon-sandbox `main` `80b9998`). 위 문단이 예측한 대로 답한다 —
부모 환경이 없는 포크 요청을 `"this fork has no parent environment, so it cannot share a sandbox workspace (EE-30)"` 로
거부하고(그쪽 `SandboxExecutionEnvironmentProvider.java:128-129`), 그쪽 설계 `workspace-sandbox.md` §8.1 의 요청 표가 이
러너의 단계를 **사용 불가**로 적는다. 코어 쪽은 그대로다 — 에이전트 범위 러너의 `SubagentLaunchContext` 에는 여전히
부모 환경이 없다(`OrcaAgentRuntimeFactory.java` 의 `WorkflowRunners.create` `:1162`, 2026-10-18). 그러니 그 제공자 아래서
`Workflow` · `WorkflowJs` 의 백그라운드 단계는 파일 · 셸 도구를 쓸 수 없다. 정할 것은 이 항목의 "무엇을" 그대로다 —
러너에 호출한 실행의 부모 환경을 넘길지, 넘긴다면 위 `requestAttributes` 를 어떻게 할지. EE-63 과 함께 정한다.

출처: 빌드 리뷰 4.

## EE-31 — 슬래시 커맨드 인라인 스킬에는 read stamp 가 없다 · **닫힘** *(2026-10-05)*

**무엇을.** 스킬 기반 슬래시 커맨드가 만드는 `ToolContext` 에 `FILE_STAMPS_KEY` 를 싣는다.

**왜.** 그 컨텍스트에는 stamp 가 없어서 인라인 스킬의 `Edit` 가 언제나 "읽지 않았다" 로 실패한다. 회귀는 아니고 EE-11(스케줄
루틴에는 read stamp 가 없다)과 같은 종류의 빈틈이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/OrcaAgentExecutor.java` 의 커맨드 컨텍스트
조립(2113행 부근, 2026-09-29).

**언제 다시 볼까.** EE-11 을 다룰 때, 또는 슬래시 커맨드 스킬이 파일을 고쳐야 할 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-10-05)

`OrcaAgentExecutor.executeCommand` 가 명령 툴 컨텍스트에 `ReadTool.FILE_STAMPS_KEY` 를 새 `ConcurrentHashMap` 으로 싣는다.
`PRINCIPAL` · `HOOK_REGISTRY` 처럼 손으로 싣는 키다 — 이 컨텍스트는 `createToolContext` 를 거치지 않는다. 맵은 명령마다 새로
만든다. `createToolContext` 가 실행마다 새로 만드는 것과 같은 선이고, 앞 턴이나 앞 슬래시 명령에서 읽은 파일은 다시 읽어야
고칠 수 있다. 포크 모드 스킬은 바뀌지 않았다 — 포크의 컨텍스트는 `DefaultSubagentExecutor` 가 자기 맵과 함께 만든다. 같은
종류의 빈틈인 EE-11(스케줄 루틴)은 이 변경이 건드리지 않았다.

착수해 보니 항목의 서술과 달랐던 것.

1. **근거(규칙 둘 · 여섯)는 참이었다.** 인라인 스킬의 도구 호출은 `LlmSkillExecutor` → `SKILL_TOOL_DISPATCHER_KEY` 의
   디스패처 → `SingleToolInvoker` 로 가고, 셋 다 받은 컨텍스트에 맵을 더하지 않는다. main 소스에서 맵을 싣는 곳은
   `OrcaAgentExecutor.createToolContext` 와 `DefaultSubagentExecutor` 둘뿐이었다(`FILE_STAMPS_KEY` 의 `put` 호출처를 셌다).
   고치기 전 코드에서 같은 슬래시 호출 안에 `Read` 다음 `Edit` 를 돌리면 `Edit` 가 "Read the file before modifying it" 로
   실패했다.
2. **심각도(규칙 셋)는 적힌 것보다 무거웠다.** 항목은 `Edit` 가 언제나 실패한다고만 적었는데, 같은 원인이 반대 방향으로도
   작동했다. `Write` 는 맵이 없는 컨텍스트에서 낡은 쓰기 검사를 통째로 건너뛰므로(`FileStamps.checkBeforeModify` 의
   `requireTracking=false`), 슬래시 인라인 스킬의 `Write` 는 **읽지 않은 기존 파일을 확인 없이 덮어썼다.** 턴에서는 거부되는
   쓰기다. 재현 테스트가 고치기 전 코드에서 덮어쓰기를 확인했고, 이 변경 뒤로는 거부된다. 운영자가 알아챌 수 있는 동작
   변화라 CHANGELOG 에 적었다.
3. **처방(규칙 다섯)은 그대로 들었다.** 키 하나를 싣는 것으로 두 테스트가 초록이 됐다.

테스트: `SlashSkillToolDispatchE2EIntegrationTest` — 실제 `OrcaAgentExecutor` 슬래시 흐름에서, 인라인 스킬이 `Read` 한 파일을
같은 호출에서 `Edit` 할 수 있다, `Read` 없는 `Edit` 는 여전히 거부된다, 읽지 않은 기존 파일 위의 `Write` 가 거부된다, stamp 는
다음 슬래시 호출로 넘어가지 않는다. 첫째와 셋째는 고치기 전 코드에서 실패한다. 그 테스트의 `ScriptedLlmClient.script` 는
호출 카운터를 되돌리지 않아 한 테스트 안에서 스크립트를 두 번 걸 수 없었으므로 함께 고쳤다.

## EE-32 — `ToolContextKey` 의 한 번만 쓰는 이름 집합이 클래스 초기화에 기댄다 · **닫힘** *(2026-10-05)*

**무엇을.** 한 번만 쓰는 키 이름을 `ToolContextKeys` 의 클래스 초기화와 무관하게 등록한다(예: 이름 집합을 상수로 고정).

**왜.** 이름 집합은 `ToolContextKeys` 가 초기화될 때 채워진다. 그 전에 문자열 키로 넣은 값은 검사되지 않는다. 운영 경로는
모두 상수를 먼저 건드리므로 위험은 이론적이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/tool/ToolContextKey.java` 의 `WRITE_ONCE_NAMES`(42행,
2026-09-29).

**언제 다시 볼까.** 문자열 키로 `ToolContext` 를 채우는 새 경로가 생길 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-10-05)

항목의 예시 그대로다. `ToolContextKey` 가 프레임워크의 한 번만 쓰는 이름 셋(`executionEnvironment`,
`executionEnvironmentProvider`, `hookRegistry`)을 `Set.of` 상수로 갖고, 클래스 초기화 때 레지스트리에 먼저 넣는다.
`writeOnce(...)` 로 다른 곳에서 선언한 키는 지금처럼 그 클래스가 초기화될 때 등록된다.

`ToolContextKey`(`at.aimon.core.agent.tool`)가 `ToolContextKeys`(`at.aimon.core.tools`)의 상수를 직접 참조하면 그 클래스를
초기화하게 되어 처방이 무의미해지고, 패키지 방향도 거꾸로다. 그래서 이름을 문자열로 한 번 더 적었고, 두 목록이 어긋나지
않게 하는 것은 테스트다.

착수해 보니 항목의 서술과 달랐던 것.

1. **근거와 심각도(규칙 둘·셋)는 적힌 그대로였다.** 새 클래스 로더에서 `ToolContextKey` 만 올리고
   `isWriteOnceName("executionEnvironment")` 를 물으니 `false` 였다 — 그 상태의 빌더는 같은 이름의 두 번째 문자열 쓰기를
   받아들인다. 운영 경로는 모두 상수를 먼저 건드리므로 위험이 이론적이라는 서술도 맞다. 다만 같은 JVM 안의 테스트로는
   재현되지 않는다 — 다른 테스트가 이미 `ToolContextKeys` 를 초기화해 두기 때문이다. 재현에 격리된 클래스 로더가 필요했다.

테스트: `ToolContextKeysWriteOnceTest` — 격리된 클래스 로더에서 `ToolContextKeys` 의 모든 write-once 키 이름이
`isWriteOnceName` 으로 참이고, 그 세계의 빌더가 두 번째 `put("hookRegistry", …)` 를 `IllegalStateException` 으로 거절하며,
그동안 `ToolContextKeys` 가 로드되지 않았음을 확인한다. `ToolContextKeys` 에 write-once 키를 더하고 상수 목록을 고치지 않으면
이 테스트가 실패한다. 고치기 전 코드에서 실패했다.

## EE-33 — 경로 규칙이 Windows 의 이름 별칭을 모른다 · **열림**

**무엇을.** Windows 호스트에서 규칙이 맞을 때 NTFS 의 끝 점·공백 별칭(`.aimon.`)과 8.3 짧은 이름 같은 세그먼트를 거부한다.

**왜.** 경로 규칙은 이름을 접어서(대소문자·유니코드) 비교하지만, 그런 별칭은 정규화하지 않는다. Windows 에서는 같은
디렉터리를 다른 이름으로 부를 수 있다.

처음 등록할 때는 대소문자 접기가 ASCII 뿐이라는 것도 이 항목에 들어 있었고, 별칭은 Windows 에만 있다고 적었다. 틀렸다.
PR #195 리뷰 1 이 **macOS 에도 별칭이 있음**을 재현했다 — APFS 는 U+017F `ſ` 를 `s` 로 접으므로, 기본 제공자에서
`.aimon-ſtaged/…` 쓰기가 받아들여져 스테이징된 스크립트가 바뀌었고, `PathRule.deny(".secrets")` 는 `.ſecrets/key` 로
읽혔다. 그 절반은 이 변경에서 고쳤다: `VfsPaths.isUnderIgnoreCase` 가 NFKC → 소문자·대문자·소문자 → NFC 로 접은 이름을
비교한다(`VfsPaths.foldCase`, `execution-environment-files.md` §4). 첫 수정은 대문자·소문자만 거쳐서 U+1E9E `ẞ` 를 `ß` 에서 멈췄고, APFS 에서
`.ẞh/id` 가 `deny(".ssh")` 를 우회했다(PR 리뷰 2). 앞에 소문자화를 한 번 더 두어 `ss` 까지 접히게 고쳤다. 리뷰가 APFS 가
한두 글자 ASCII 이름과 같게 보는 BMP 코드 포인트를 전수 대조해 어긋난 것은 `ẞ` 하나였다 — 짧은 이름에 대해 확인한 것이지
유니코드 전체에 대해 증명한 것은 아니다. 남은 것은 위의 Windows 전용 별칭이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/VfsPaths.java`.

**언제 다시 볼까.** Windows 호스트 배포를 지원 대상으로 삼을 때.

출처: 빌드 리뷰 4.

## EE-34 — 경로 없는 `getUsageSummary()` 가 제어 저장소 크기를 드러낸다 · **닫힘** *(2026-10-05)*

**무엇을.** `PathRuleVirtualFileSystem.getUsageSummary()` 가 규칙이 가린 경로의 사용량을 빼거나, 가린 쪽을 합치지 않는다.

**왜.** 인자 없는 호출은 가드 없이 위임되어 제어 저장소의 크기까지 합친다. 새는 것은 크기뿐이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/impl/PathRuleVirtualFileSystem.java` 의
`getUsageSummary()`(207행, 2026-09-29).

**언제 다시 볼까.** 사용량을 모델이나 외부 사용자에게 보여 주는 도구가 생길 때.

출처: 빌드 리뷰 4.

### 닫힘 (2026-10-05)

항목의 두 갈래 가운데 뒤쪽(가린 쪽을 합치지 않는다)이다. 빼는 쪽은 위임이 경로 단위 합계를 정확히 줄 때만 맞고, 대소문자만
다른 쌍둥이(`.AIMON`)가 대소문자를 구분하는 저장소에 함께 있으면 둘 다 가려야 하는데 하나만 뺀다. 그래서
`PathRuleVirtualFileSystem` 의 두 `getUsageSummary` 는 이제 이렇게 센다 — 물은 디렉터리 아래에 `DENY` 접두어가 없으면
지금처럼 위임의 경로 단위 오버로드에 맡기고, 있으면 그 디렉터리를 `list` 해서 가려지지 않은 항목만 더한다(하위 디렉터리는
같은 규칙으로 내려가고, 파일은 `getMetadata` 의 크기). 접두어로 가는 길에 있는 디렉터리만 펼치므로 나머지는 지금과 같은
한 번의 위임이다.

착수해 보니 항목의 서술과 달랐던 것.

1. **범위(규칙 둘)가 적힌 것보다 넓었다.** 항목은 인자 없는 호출만 짚었지만, `getUsageSummary(".")` 나
   `getUsageSummary({base})` 처럼 **루트를 가리키는 경로**, 그리고 가린 접두어보다 위에 있는 디렉터리(`deny("a/.secrets")`
   에서 `getUsageSummary("a")`)도 `checkRead` 를 통과해 그대로 위임됐다. 재현 테스트에서 셋 다 제어 저장소를 합쳤다.
2. **심각도(규칙 셋)는 적힌 그대로 가볍다.** 새는 것은 크기와 개수뿐이다. 그리고 main 소스에서 `VirtualFileSystem` 의
   `getUsageSummary` 를 부르는 곳은 이 데코레이터와 `ScopedVirtualFileSystem` 의 위임뿐이다(규칙 여섯 — `.getUsageSummary(`
   와 `::getUsageSummary` 둘 다 훑었다). 항목의 재검토 트리거("보여 주는 도구가 생길 때")는 아직 오지 않았고, 이 변경은 그
   트리거를 기다리지 않고 닫은 것이다.
3. **남는 한계.** 접두어 바깥은 여전히 위임의 경로 단위 오버로드에 맡긴다. 그 오버로드를 구현하지 않은 백엔드(기본 구현은
   경로를 무시하고 전체를 돌려준다 — `S3FileSystem` 이 그렇다)를 이 데코레이터로 감싸면 그 부분이 과대 보고되고, 그 과대
   보고에는 가린 쪽이 다시 들어간다. 로컬 제공자의 워크스페이스(`LocalFileSystem`)는 오버로드를 구현하므로 해당하지 않는다.
   Javadoc 에 적었다.

테스트: `PathRuleVirtualFileSystemTest` — `usageLeavesDeniedOut`(인자 없음 · `"."` · 절대 경로 모두 보이는 것만, 가린 경로는
`FileAccessDeniedException`), `usageLeavesNestedDeniedOut`(중첩 접두어). 둘 다 고치기 전 코드에서 실패했다.

> **보강 (2026-10-05, PR #225 리뷰).** 두 가지를 이 닫힘에 더한다. ① 위 셋째 항목이 경로를 무시하는 위임의 예로 든
> `S3FileSystem` 은 같은 날 EE-77 이 고쳤다 — 그 문장은 이 항목을 닫던 시점의 사실이다. ② 리뷰가 **재현한** 회귀가 있었다:
> 숨긴 접두어 위로 내려가는 새 경로는 항목마다 위임에 `isDirectory` · `getMetadata` 를 묻는데, 로컬 위임은 심볼릭 링크를 지나는
> 경로를 거절하므로 워크스페이스 루트에 링크 하나(`CLAUDE.md -> AGENTS.md`)만 있어도 합계 전체가 `InvalidPathException` 으로
> 실패했다. 옛 코드는 위임의 `walkUsage` 를 그대로 썼고 그것은 링크를 따라가지 않고 파일로 센다. 이제 위임이 설명을 거절한
> 항목은 크기 0 인 파일로 센다(`PathRuleVirtualFileSystemTest.usageCountsASymlinkInsteadOfThrowing`, 고치기 전 실패).

## EE-35 — 링크 허용 루트를 설정 파일로 정할 수 없다 · **닫힘** *(2026-10-05)*

**무엇을.** `PathSkillRepository` 의 허용 링크 루트(`allowedLinkRoot(s)`)를 에이전트 번들 로더, CLI, 부트스트랩, 스타터
설정으로 노출한다.

**왜.** 허용 루트는 빌더로만 정할 수 있다. `FileSystemAgentBundleLoader` 는 `new PathSkillRepository(skillsPath)` 로 저장소를
만들고, CLI·부트스트랩·스타터에는 그 값을 넘길 설정이 없다. 그래서 디스크에서 읽는 에이전트는 공유 헬퍼를 링크한 스킬
(`skills/foo -> /opt/shared/foo`)을 허용할 수 없다 — 그 스킬은 적재되지 않는다(이제 그 스킬만 빠진다). 사용자 결정의 "허용
루트는 설정할 수 있게 한다" 는 프로그램으로 조립할 때만 채워졌다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/FileSystemAgentBundleLoader.java` 171행(2026-09-29),
`modules/aimon-core/src/main/java/at/aimon/core/skill/repository/PathSkillRepository.java` 의 `Builder`.

**언제 다시 볼까.** 링크로 설치한 스킬이 적재되지 않는다는 보고가 나올 때, 또는 스타터에 스킬 설정 절이 생길 때.

출처: PR #195 리뷰 1.

### 닫힘 (2026-10-05)

허용 링크 루트를 세 표면에서 정한다 — 스타터 `aimon.skill.allowed-link-roots`, CLI `agent.allowedSkillLinkRoots`, 부트스트랩
`AimonStackSpec.Builder.allowedSkillLinkRoots` (`87d6ad70`). 기본은 빈 목록이다.

- 루트는 절대 경로여야 한다. 상대 경로 · 빈 문자열 · `~` · 파일 시스템 루트(`/` 로 정규화되는 것 포함)는 설정을 읽는 시점에
  키 이름과 함께 거절한다. 없는 루트는 받아들이고 아무것도 맞지 않는다.
- **기존 공개 API 의 동작이 바뀌었다.** `PathSkillRepository.Builder.build()` 와 `VirtualFileSystems.readOnlyLocal(Path,
  Collection)` 이 상대 루트와 `/` 를 거절한다. 전에는 상대 루트를 JVM 작업 디렉터리로 풀었고 `/` 를 받았다. main 호출자는 0건이었다.
- **항목보다 좁았다.** "디스크에서 읽는 에이전트" 는 `agent.md` 가 `file:` 클래스패스 리소스인 번들뿐이다. jar 안의 번들과
  `.aimon/skills` 의 사용자 스킬(`VfsSkillRepository`)에는 이 키가 닿지 않는다.
- 스타터에는 이미 `aimon.skill.*` 절이 있었다 — 항목의 트리거 하나는 등록 시점에 이미 충족되어 있었다.

**남은 것.** EE-82.

## EE-36 — `ReadOnlyLocalFileSystem` 은 읽기와 전체 목록만 실제 경로를 검사한다 · **닫힘** *(2026-10-05)*

**무엇을.** `exists`, `isDirectory`, `getMetadata`, `list` 에도 링크 규칙의 실제 경로 검사를 적용하고, `read` 는 검사한 실제
경로로 파일을 연다.

**왜.** 네 메서드는 검사 없이 링크를 따라가므로 루트 밖 파일의 존재와 크기가 드러난다. `read` 는 실제 경로를 검사한 뒤 링크
경로로 파일을 열어, 검사와 사용 사이에 링크를 바꿀 틈이 있다. 스킬 디렉터리는 운영자가 정하는 것이라 위험은 낮다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/impl/local/ReadOnlyLocalFileSystem.java` 의 `read`(133행),
`exists`(152행), `isDirectory`(157행), `getMetadata`(162행), `list`(180행) (2026-09-29).

**언제 다시 볼까.** 스킬 디렉터리를 운영자가 아닌 쪽에서 받게 될 때(EE-16 의 재검토 조건과 같다).

출처: PR #195 리뷰 1.

### 닫힘 (2026-10-05)

`exists` · `isDirectory` · `getMetadata` · `list` 도 먼저 실제 경로를 가두고(confine) 그 실제 경로에 `NOFOLLOW_LINKS` 로 묻는다.
`read` 는 검사한 실제 경로를 `NOFOLLOW_LINKS` 로 연다. 검사에 걸린 링크에는 네 메서드 모두 `listRecursive` · `read` 와 같은
`InvalidPathException` 으로 답한다.

착수해 보니 항목의 서술과 달랐던 것.

1. **처방(규칙 다섯)이 모자랐다.** `toRealPath` 검사만 붙이면 존재가 여전히 샌다 — 루트 밖을 가리키는 **끊어진** 링크는 "없음",
   살아 있는 링크는 "거절" 로 답이 갈린다. `read` 에도 같은 틈이 있었다(가두기 전에 `isRegularFile` 을 물었다). 그래서
   `requireConfined` 는 존재하지 않는 경로도 끝까지 해석한다 — 끊어진 링크를 따라가고, 없는 꼬리는 부모의 실제 경로에 붙인다
   (40홉 상한).
2. **`exists` 가 `false` 가 아니라 예외인 이유.** `StagedResource.scan` 은 목록을 읽기 전에 `exists(dir) && isDirectory(dir)` 를
   묻는다. `false` 로 답하면 **빈 사본이 조용히 스테이징된다** — 링크 규칙이 막으려는 바로 그 결과다(PR #195 의 차단 지적).
3. **도달 범위(규칙 여섯).** 프로덕션 인스턴스는 하나(`PathSkillRepository`)이고, 거기서 불리는 것은 `exists` · `isDirectory` ·
   `listRecursive` · `read` 다. `getMetadata` 와 `list` 는 트리 안에 프로덕션 호출자가 없고 공개된
   `SkillSource.getFileSystem()` / `StagedResource.getSourceFileSystem()` 을 통해서만 닿는다.

**닫지 않은 것.** 검사한 실제 경로의 **조상 디렉터리**는 검사와 열기 사이에 링크로 바뀔 수 있다 — `java.nio` 에는 디렉터리 기준
열기가 없다(클래스 javadoc 에 적었다). `list` · `getMetadata` · `listRecursive` 의 검사-사용 틈도 그대로다(처방은 `read` 만이었다).
루프를 도는 링크의 `getMetadata` 는 이제 `FileNotFoundException` 이 아니라 `BackendConnectionException` 이다. EE-35 는 건드리지
않았다.

테스트(`ReadOnlyLocalFileSystemTest`, 여섯 다 고치기 전 코드에서 실패했다): `existsConfined`,
`existsIsNoOracleForAMissingOutsideTarget`, `isDirectoryConfined`, `getMetadataConfined`, `listConfined`, `readOpensTheCheckedPath`.
마지막 것은 경합 테스트다 — 한 스레드가 링크를 루트 안팎으로 바꾸는 동안 2만 번 읽고, 옛 코드에서는 13번째 · 31번째 읽기에서
루트 밖 내용이 나왔다.

> **보강 (2026-10-05, PR #227 리뷰).** 위 처방에 구멍이 둘 있었고 둘 다 "루트 밖 대상이 있을 때와 없을 때 답이 같다" 는 약속을
> 깼다. 루트를 벗어나는 것은 아니었다.
>
> 1. **끊어진 링크의 대상을 글자로 정규화했다.** `realParent.resolve(target).normalize()` 는 `x/..` 를 `x` 가 링크인지 보기 전에
>    지운다. `out -> <밖>/dir`, `hop -> out/../probe` 이면 커널은 `<밖>/probe` 로 가는데 이 코드는 루트 안의 `probe` 로 갔다 —
>    밖의 대상이 없으면 `exists("hop")` 이 예외 없이 답했고 `read("hop")` 은 링크가 가리키지 않는 파일을 돌려줬다. 이제 대상을
>    **한 세그먼트씩** 따라간다(`followTarget`).
> 2. **`listRecursive` 가 가두기 전에 물었다.** 시작 디렉터리를 `Files.isDirectory` 로 먼저 보고, 끊어진 링크는 가두지 않고
>    건너뛰었다. 밖을 가리키는 링크는 대상이 없으면 빈 목록(또는 그 파일만 빠진 목록), 있으면 예외였다 — 앞의 것은 링크 규칙이
>    막으려던 "조용히 빈 사본" 그대로다. 이제 시작 디렉터리를 먼저 가두고, 끊어진 링크도 가둔다. 루트 안을 가리키는 끊어진
>    링크는 전처럼 목록에 없다.
>
> 테스트 `danglingLinkThroughALinkIsNotResolvedLexically`, `listRecursiveIsNoOracleForAMissingOutsideTarget` — 둘 다 고치기 전
> 코드에서 실패했다. 같은 리뷰가 본 것 하나는 고치지 않았다: 조상이 보통 파일인 경로(`SKILL.md/x`)의 `read` · `getMetadata` 는
> 이제 `FileNotFoundException` 이 아니라 `BackendConnectionException` 이다. 그것에 기대는 호출자는 없다.

## EE-37 — 스테이징 마커는 있는지만 본다 · **닫힘** *(2026-10-05)*

**무엇을.** `.staged` 마커에 이미 쓰고 있는 `contentKey` 를 읽어, 경로의 키와 같을 때만 "이미 스테이징됨" 으로 본다.

**왜.** 설계 §4.4·§15 대로 마커가 생략을 정하지만, 지금은 마커가 있는지만 검사한다. 키는 결정적이고 예측할 수 있으므로,
미리 심어 둔 `.aimon-staged/<name>/<key>/` 와 `.staged` 는 그대로 제공된다. 그런 사본은 복제한 저장소에서 올 수 있다(EE-4).
마커 내용까지 비교해도 비용은 작다. 다만 셸이 사본을 고칠 수 있다는 전제(§2 비목표)는 그대로라 경계가 되지는 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalStaging.java` 의 마커 검사(95·104행,
2026-09-29).

**언제 다시 볼까.** EE-4 를 다룰 때, 또는 스테이징 영역을 저장소에 커밋한 사례가 나올 때.

출처: PR #195 리뷰 1.

### 닫힘 (2026-10-05)

EE-4 와 한 변경에서 닫았다. `LocalStaging` 은 이제 디스크에 있는 사본을 쓰기 전에 **그 사본이 경로가 가리키는 사본인지**
확인한다 — 마커가 그 키를 담고 있고, 파일 목록이 리소스의 파일(과 마커)과 정확히 같고, 그 파일들이 키로 해시된다. 하나라도
어긋나면 WARN 을 남기고 지운 뒤 다시 복사한다. 확인은 **대상마다 한 번**이다: 이 인스턴스가 직접 복사했거나 한 번 확인한
대상은 기억해 두고, 그다음부터는 지금처럼 마커가 있는지만 묻는다. 그래서 프로세스마다 사본을 한 번 읽는 값이 든다. 마커를
매번 묻는 것은 그대로라, 지워진 사본은 여전히 다시 복사된다(`deletedTargetRecopied`).

착수해 보니 항목의 서술과 달랐던 것.

1. **처방(규칙 다섯)이 듣지 않았다.** 항목은 "마커에 이미 쓰고 있는 `contentKey` 를 읽어 경로의 키와 비교" 하라고 적었다.
   재현 테스트를 먼저 쓰고 그 처방만 적용해 돌렸더니, 잡은 것은 **내용이 빈 마커** 하나였고 항목이 겨눈 경우 — 올바른 경로에
   올바른 키를 담은 마커와 다른 바이트를 심어 둔 사본 — 는 그대로 제공됐다. 이유는 항목 자신이 적어 두었다: 키는 결정적이고
   **경로에 이미 적혀 있다.** 사본을 심을 수 있는 쪽은 마커에 그 키를 적을 수도 있고, 저장소에 커밋된 정직한 사본의 마커도
   그 키를 담고 있다. 마커 내용은 경로가 이미 말한 것을 한 번 더 말할 뿐이었다. 듣는 처방은 **파일을 키에 대고 다시 해시하는
   것**이었고, 마커 비교는 그 안에 한 줄로 들어갔다.
2. **심각도(규칙 셋)는 적힌 그대로였다.** 고치기 전 코드에서 심어 둔 `scripts/run.sh` 가 그대로 제공됐다. 다만 항목이 적은
   한계도 그대로다 — 확인한 뒤에 셸이 사본을 고치는 것은 막지 않는다(§2 비목표). 이것은 경계가 아니라 **우연히 들어온
   사본을 걸러 내는 장치**다.
3. **"있는지만 본다" 를 그대로 두는 이유가 클래스 Javadoc 에 있었다**(규칙 다섯의 둘째 문단). "the target is asked every time,
   never an in-memory record" — 메모리 기록으로 마커 확인을 건너뛰지 말라는 문장이다. 그래서 기억해 두는 것은 "확인했다" 뿐이고
   마커는 지금처럼 매번 묻는다. Javadoc 도 그렇게 고쳤다.

테스트: `LocalExecutionEnvironmentProviderStagingTest` — `plantedCopyWithMatchingMarkerIsReplaced`(키를 담은 마커와 다른 바이트,
덤으로 심은 파일), `intactCopyWithAnExtraFileIsReplaced`(파일은 온전하고 하나가 더 있다), `markerWithoutTheKeyIsNotTrusted`(빈
마커), `intactCopyReusedAndVerifiedOnce`(이전 프로세스가 남긴 온전한 사본은 쓰기 없이 재사용되고, 두 번째부터는 읽지도 않는다).
넷 다 고치기 전 코드에서 실패했고, 항목의 처방만 적용한 코드에서는 `markerWithoutTheKeyIsNotTrusted` 만 통과했다.

> **보강 (2026-10-05, PR #225 리뷰).** 위 처방의 "파일 목록이 정확히 일치해야 한다" 를 고쳤다. 리뷰가 짚은 대로, 스테이징된
> 파이썬 스크립트를 한 번 돌리면 `__pycache__/*.pyc` 가, macOS 는 `.DS_Store` 가 생기고, 그러면 다음 프로세스마다 사본 전체를
> 지우고 다시 복사했다 — 그 사본을 쓰고 있는 다른 프로세스 밑에서. 그렇다고 남는 파일을 무시할 수는 없다: 심은 형제 모듈은
> 스테이징된 스크립트가 import 할 바로 그것이다. 그래서 **자원의 파일이 모두 있고 키로 해시되면, 자원의 파일이 아닌 것만
> 지우고** 사본은 그대로 쓴다. 테스트 `intactCopyWithAnExtraFileLosesTheExtraOnly` 는 남는 파일이 사라지고 원래 파일의 수정
> 시각이 그대로임(재복사가 없었음)을 단언한다. 같은 리뷰가 짚은 EE-4 의 틈 — `.gitignore` 는 복사 경로에서만 써서 이미 사본이
> 있는 워크스페이스는 영영 받지 못한다 — 도 함께 닫았다(`reusedCopyGetsTheGitignore`).

## EE-38 — 대소문자를 구분하는 소스를 구분하지 않는 디스크에 스테이징하면 파일이 합쳐진다 · **닫힘** *(2026-10-05)*

**무엇을.** 스테이징 전에 접은 이름이 겹치는 파일 쌍을 찾아 거부하거나, 복사한 결과를 디스크에서 다시 해시한다.

**왜.** 클래스패스·S3·GridFS 소스에 `RUN.sh` 와 `run.sh` 가 함께 있으면 APFS·NTFS 에서는 한 파일로 합쳐진다. 복사 검증은
소스에서 읽은 바이트를 해시하므로 디스크에 실제로 놓인 것과 달라도 통과한다. 드문 경우다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalStaging.java` 의 `copy`(130행 부근,
2026-09-29).

**언제 다시 볼까.** 스테이징된 스킬 파일이 소스와 다르다는 보고가 나올 때.

출처: PR #195 리뷰 1.

### 닫힘 (2026-10-05)

EE-17 과 같은 파일이라 그 위에서 닫았다. 복사가 끝난 뒤 리소스의 이름 가운데 **접으면 같아지는 쌍**이 있으면, 임시 사본을
워크스페이스에서 다시 읽어 해시한다. 어긋나면 두 경로를 이름으로 적은 `StagingException` 을 던지고 아무것도 내놓지 않는다.
접기는 `VfsPaths.foldCase` 를 그대로 쓴다(그래서 `public` 이 되었고, "접은 이름이 같다" 는 "같은 파일일 **수 있다**" 는 뜻이라고
javadoc 에 적었다).

착수해 보니 항목의 서술과 달랐던 것.

1. **두 처방 가운데 하나를 고르지 않고 겹쳤다 (규칙 다섯).** 항목은 "접은 이름이 겹치면 거부" 와 "디스크에서 다시 해시" 를
   나란히 적었다. 앞의 것만 쓰면 대소문자를 구분하는 Linux 디스크에서 `RUN.sh` 와 `run.sh` 를 함께 가진 멀쩡한 스킬이 깨진다 —
   `foldCase` 는 일부러 넉넉하게 접는다. 그래서 접기는 **언제 다시 읽을지**만 정하고, 거부할지는 디스크가 정한다. 그런 쌍이 없는
   리소스는 추가 I/O 가 없다.
2. **심각도(규칙 셋)는 적힌 그대로다.** 이 머신의 APFS 에서 재현했다 — `RUN.sh` 를 읽으면 `run.sh` 의 내용이 나왔다.

**닫지 않은 것.** 접기가 예측하지 못하는 합쳐짐(Windows 의 끝 점 · 예약 이름, EE-33)은 다시 해시하지 않는다. 디렉터리만 겹치는
경우(`Scripts/a.sh` + `scripts/b.sh`)는 한 디렉터리로 합쳐진 채 스테이징된다 — 내용은 온전하다. 파일과 디렉터리가 겹치는 경우
(`Run` + `run/x.sh`)는 이 메시지가 아니라 VFS 쓰기에서 실패한다. 대소문자를 구분하는 디스크에서 "두 파일 다 온전히 스테이징된다"
쪽 분기는 이 머신에서 돌릴 수 없었다.

테스트(`LocalStagingTest`, 둘 다 고치기 전 코드에서 실패했다): `caseCollisionRefusedOnAFoldingWorkspace`(모든 경로를 소문자로
바꾸는 워크스페이스로 감싸 Linux 에서도 결정적이다), `caseCollisionNeverStagesMergedFiles`(실제 디스크).

## EE-39 — 경로 규칙 파일 시스템의 `search` 가 결과를 덜 돌려줄 수 있다 · **닫힘** *(2026-10-05)*

**무엇을.** `PathRuleVirtualFileSystem.search` 가 위임에 더 많이 요청하거나(over-fetch), 가려진 항목을 걷는 동안 걸러
`maxResults` 를 채운다.

**왜.** 지금은 `maxResults` 를 그대로 위임에 넘긴 뒤 가려진 결과를 뺀다. 그래서 보이는 결과가 더 있어도 그보다 적게 돌아올 수
있다. 가려진 것이 새지는 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/impl/PathRuleVirtualFileSystem.java` 의 `search`(201행,
2026-09-29).

**언제 다시 볼까.** `search` 를 결과 개수에 기대는 도구가 쓰게 될 때.

출처: PR #195 리뷰 1.

### 닫힘 (2026-10-05)

항목의 첫 갈래(더 많이 요청한다)다. 둘째 갈래(걷는 동안 거른다)는 데코레이터가 위임의 걷기를 조종할 수 없어 쓸 수 없다.
`PathRuleVirtualFileSystem.search` 는 이제 위임의 답이 한도에서 잘렸고 그중 일부가 가려졌으면 **한도를 두 배로 늘려 다시
묻는다** — 보이는 결과가 `maxResults` 에 이르거나 위임이 한도보다 적게 돌려줄 때(더 없다)까지. 늘린 한도는
`Integer.MAX_VALUE` 에서 멈춘다. 찾는 디렉터리 아래에 `DENY` 접두어가 없으면 가려질 것이 없으므로 지금처럼 한 번만 묻는다.

착수해 보니 항목의 서술과 달랐던 것.

1. **심각도(규칙 셋)가 "덜" 보다 무거웠다.** 가짜 위임이 아니라 실제 `LocalFileSystem` 의 걷기 순서로 돌려 봤다. `.aimon/`
   에 `*.md` 다섯 개, `src/` 에 두 개를 두고 `search(".", "*.md", 3)` 을 부르자 위임은 `.aimon/` 의 셋을 돌려줬고 데코레이터는
   **빈 목록**을 돌려줬다. 보이는 결과가 있는데 "없다" 고 답한 것이다. 걷기 순서는 파일 시스템이 정하므로 어느 쪽이 먼저
   나올지는 배치마다 다르다.
2. **도달 가능성(규칙 여섯).** main 소스에서 `VirtualFileSystem.search` 를 부르는 곳은 이 데코레이터와
   `ScopedVirtualFileSystem` 의 위임뿐이다 — `GrepTool` 의 `search` 는 `ContentSearch` 이고 VFS 가 아니다. 그래서 이 저장소
   안의 도구가 물리는 결함은 아니었고, 공개 SPI(`VirtualFileSystems.pathRules`, EE-41)로 감싼 파일 시스템을 쓰는 쪽이 물리는
   결함이었다.
3. **값.** 위임이 한도를 존중해 걷기를 멈추는 백엔드에서는 다시 묻는 것이 다시 걷는 것이다. 가린 결과가 많을수록 걷기가
   늘지만 두 배씩이므로 횟수는 로그 단위다.

테스트: `PathRuleVirtualFileSystemTest.searchFillsMaxResults` — 가린 결과를 먼저 돌려주는 위임으로 `maxResults` 1 · 2 · 100
과 하위 디렉터리 검색을 확인한다. 고치기 전 코드에서 실패했다(빈 목록).

> **보강 (2026-10-05, PR #225 최종 리뷰 후속).** 다시 찾는 경로는 결과를 `maxResults` 로 자르므로, 계약의 `maxResults >= 1`
> 검사를 위임에 맡길 수 없다 — 그 검사를 하지 않는 위임 위에서 음수가 `subList` 에 닿았다. 데코레이터가 계약의 예외를 직접
> 던진다(`searchRefusesANonPositiveLimitItself`, 고치기 전 실패).

## EE-40 — 포크의 환경 요청에 포크 자신의 정의가 없고, 에이전트 정의에 임의 속성이 없다 · **닫힘** *(2026-09-29)*

**무엇을.** 두 가지다. (1) `DefaultSubagentExecutor` 가 만드는 `EnvironmentRequest` 에 포크 자신의 정의(서브에이전트 이름과
메타데이터)를 싣는다. (2) `AgentMetadata`·`SubagentMetadata` 에 제공자가 읽을 수 있는 임의 속성 맵(`attributes`,
`Map<String, String>`)을 두고, 에이전트·서브에이전트 정의 파일의 front matter 에서 채운다.

**왜.** 설계 §5.2 는 포크가 어느 샌드박스(슬롯)에서 돌지를 제공자의 바인딩 정책이 정하게 한다. 워크스페이스 샌드박스
설계의 기본 정책은 그 값을 정의의 `sandbox.slot`·`sandbox.profile` 에서 읽는다. 지금은 둘 다 불가능하다 — 포크의 요청에는
`agent` 가 비어 있고(`agentRuntimeId`·`executionId`·`invokingSessionId`·`principal`·`parent` 만 싣는다), 메인 턴의 요청에
실리는 `Agent` 도 메타데이터에 임의 키가 없다(`tags` 는 `Set<String>` 이고 `SubagentMetadata` 에는 그것도 없다). 슬롯이
하나뿐인 동안(워크스페이스 샌드박스 구현 순서 2·3단계)은 필요 없다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/subagent/execution/DefaultSubagentExecutor.java` 의
`resolveExecutionEnvironment`(656~670행, 2026-09-29), `EnvironmentRequest` 에 서브에이전트를 실을 자리,
`agent/AgentMetadata.java`, `subagent/SubagentMetadata.java` 와 두 파서.

**언제 다시 볼까.** 워크스페이스 샌드박스 구현 순서 4단계(멀티 슬롯)를 시작할 때. 그 단계의 선행 조건이다.

출처: 워크스페이스 샌드박스 설계 리뷰(2026-09-29).

### 닫힘 (2026-09-29)

(1) `EnvironmentRequest.fork()` 가 `ForkDefinition`(서브에이전트 이름과 속성)을 싣고, `DefaultSubagentExecutor` 가 포크마다
채운다. 제공자가 읽을 값은 `EnvironmentRequest.definitionAttributes()` 한 곳이다(포크면 포크의 것, 아니면 에이전트의 것). `Subagent` 를 그대로 싣지 않은 것은 `subagent` 패키지가 이미 `environment` 를 의존하기 때문이다 — 반대 방향을 더하면
패키지 순환이 생겨 ArchUnit 의 순환 검사가 막는다. (2) `AgentMetadata`·`SubagentMetadata`(그리고 `AgentDefinition`)에
`getAttributes()`(`Map<String, String>`)를 두었다. 두 정의 파일 모두 front matter 의 `attributes:` 블록에서 채우고, 읽는 규칙은
`at.aimon.core.base.DefinitionAttributes` 한 곳이다 — 중첩 맵은 점 표기 키로 펼친다(`sandbox: {slot: build}` 와
`sandbox.slot: build` 는 같은 속성). 스칼라는 문자열이 되고, 리스트·빈 값·빈 중첩 맵·빈 키, 같은 키를 중첩과 점 표기로
두 번 쓴 것, 값이면서 그룹인 키(`sandbox: x` 와 `sandbox.slot: y`)는 키를 밝힌 파싱 오류다. 같은 수준에서 같은 키를 두 번
쓴 것은 YAML 기본값대로 뒤의 것이 이긴다. 따옴표 없는 값은 YAML 1.1 이 먼저 타입을 입힌다(`010` → `8`) — 평범한 텍스트가
아니면 따옴표로 감싼다. 속성은 `AgentDefinitionVersion` 의 해시에도 들어가(있을 때만 — 없는 정의의 해시는 그대로다)
스케줄된 루틴의 슬롯이 바뀌면 정의 변경으로 보고된다. 코어는 이 값을 싣기만 하고
읽지 않는다 — 키 이름(`sandbox.*`)은 제공자가 정한다. 테스트는 `DefinitionAttributesTest`, 두 파서 테스트,
`DefaultSubagentExecutorTest.environmentRequestCarriesForkDefinition`.

## EE-41 — 경로 규칙 파일 시스템을 코어 밖에서 만들 수 없다 · **닫힘** *(2026-09-29)*

**무엇을.** `VirtualFileSystems` 에 `withPathRules(VirtualFileSystem, List<PathRule>)` 같은 공개 팩토리를 둔다.

**왜.** 설계 §4.4·§13 은 스테이징 영역을 파일 도구에 읽기 전용으로 두라고 **모든 제공자**에게 요구한다. 로컬 제공자는
`PathRuleVirtualFileSystem` 으로 그렇게 하지만, 그 클래스는 `filesystem.impl` 에 있어 외부 제공자(aimon-sandbox)가 쓸
공개 경로가 없다. `PathRule` 은 공개인데 규칙을 적용할 수단이 없는 셈이다. 외부 제공자가 검사를 따로 구현하면 경로
정규화와 대소문자·유니코드 접기(구현 문서 §10.2)가 두 벌이 된다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/filesystem/VirtualFileSystems.java`,
`filesystem/impl/PathRuleVirtualFileSystem.java`.

**언제 다시 볼까.** 워크스페이스 샌드박스 구현 순서 2단계(`SandboxFileSystem`)를 시작할 때. 그 단계의 선행 조건이다.

출처: 워크스페이스 샌드박스 설계 리뷰(2026-09-29).

### 닫힘 (2026-09-29)

`VirtualFileSystems.withPathRules(VirtualFileSystem, List<PathRule>)` 를 더했다. `PathRuleVirtualFileSystem` 을 감싸 돌려줄 뿐이라
경로 정규화와 대소문자·유니코드 접기는 로컬 제공자와 한 벌이다. 로컬 제공자도 이 팩토리를 거치도록 바꿔, 규칙을 적용하는
경로가 코어 안팎에서 하나가 되었다. 결과는 위임 대상을 빌린다(`close()` 가 위임 대상을 닫지 않는다). 테스트는
`VirtualFileSystemsTest`.

## EE-42 — 워크플로 스크립트의 인라인 서브에이전트가 속성을 싣지 못한다 · **닫힘** *(2026-09-29)*

**무엇을.** GraalJS 워크플로의 `agent({...})` 단계와 `WorkflowTool` 의 내장 단계가 만드는 서브에이전트에 속성을 실을 길을
둔다. `agentType` 으로 등록된 서브에이전트를 가리키면 그 정의의 속성을 복사하고, 스크립트가 속성을 직접 줄 수도 있게 한다.

**왜.** EE-40 으로 포크의 요청에 서브에이전트의 속성이 실리지만, 워크플로 단계는 서브에이전트를 등록된 정의에서 가져오지
않고 이름(`graaljs:<agentType>`)부터 새로 만든다. 그래서 속성이 늘 비고, 슬롯을 속성으로 고르는 제공자는 워크플로 단계를
조용히 기본 슬롯에 둔다. `SubagentResolver.resolve` 는 위치 인자를 받는 공개 인터페이스라, 인자를 하나 더하면 구현체가
깨진다 — 작은 서술자 객체를 받도록 바꾸는 편이 낫다.

**어디.** `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/InlineSubagentResolver.java`(37~50행,
2026-09-29), `SubagentResolver.java`, `modules/aimon-core/src/main/java/at/aimon/core/tools/workflow/WorkflowTool.java`
(367~395행).

**언제 다시 볼까.** 워크스페이스 샌드박스 구현 순서 4단계(멀티 슬롯)에서 워크플로 단계를 슬롯에 나눠 둬야 할 때.

출처: PR #196 리뷰(2026-09-29).

### 닫힘 (2026-09-29)

`SubagentResolver.resolve` 는 이제 `SubagentDescriptor`(불변 클래스 + 빌더) 하나를 받는다. 기본 해석기
`SubagentResolver.inline(SubagentRegistry)` 는 `agentType` 과 같은 이름으로 등록된 서브에이전트의 속성을 복사하고,
스크립트가 `agent({..., attributes})` 로 준 속성을 더한다(`DefinitionAttributes.overlay`). 등록된 정의가 정한 키는
**고정된다** — 스크립트가 그 키에 다른 값을 주면 `agentType`·키·두 값을 적은 `JsScriptException` 으로 스크립트가 실패하고,
같은 값이면 아무 일도 없다. 스크립트가 더할 수 있는 것은 등록된 정의가 정하지 않은 키뿐이고, 등록된 키를 지울 수도 없다.
`overlay` 자체는 코어의 일반 규칙(같은 키는 덮는 쪽이 이긴다)으로 남고, 고정 검사는 graaljs 해석기가 `overlay` 를 부르기
전에 한다. 처음 구현은 스크립트가 같은 키를 이기게 했으나, 리뷰에서 모델이 쓴 스크립트가 운영자가 격리 슬롯으로 등록한
서브에이전트를 특권 슬롯으로 옮길 수 있다는 지적을 받아 고쳤다(EE-45 참고). 스크립트의 `attributes` 는 정의 파일의 블록과
같은 규칙으로 읽는다(중첩과 점 표기가 같은 속성, 스칼라는 글자, 리스트·값이 `null` 인 항목·값이면서 그룹인 키·유한하지 않은
수는 스크립트 실패). 등록된 정의에서 가져오는 것은 속성뿐이고
이름(`graaljs:<agentType>`)·프롬프트·도구는 그대로다. `GraalJsWorkflowTool` 은 자기 레지스트리로 이 해석기를 기본으로 쓴다.
내장 `Workflow` 도구의 단계는 역할마다 정해진 이름(`workflow-perspective` · `workflow-synthesizer` · `workflow-candidate` ·
`workflow-judge` · `workflow-skeptic`)으로 등록된 서브에이전트의 속성을, 실행마다 역할당 한 번 조회해 복사한다(팬아웃
도중 레지스트리가 바뀌어도 형제 단계가 서로 다른 슬롯에 가지 않는다). 조회가 실패하면 WARN 을 남기고 그 역할의 단계를
속성 없이(기본 배치로) 돌린다 — 스크립트를 실패시키는 graaljs 와 반대다. **운영자 주의:** 그 이름의 정의는
`Workflow` 에게는 속성만 주지만, 보통의 서브에이전트이기도 해서 모델이 목록에서 보고 `Task` 로 부를 수 있다 — 그때는
정의의 프롬프트가 쓰인다(EE-44). `EnvironmentRequest` 는 바뀌지 않았다. 테스트는 `DefinitionAttributesTest`,
`WorkflowToolAttributesTest`(실제 포크 실행기를 거쳐 `EnvironmentRequest.definitionAttributes()` 까지), `SubagentResolverTest`,
`SubagentDescriptorTest`, `MarshallingUnitTest`, `WorkflowBindingsFanoutTest`, `GraalJsWorkflowToolTest`,
`GraalJsEnvironmentRequestTest`(실제 실행 관리자로 `agent()`·`parallel()`·`pipeline()` 단계의 요청까지). 설계와 구현이 달라진 점은 설계
문서 §8 에 있다.

## EE-43 — 속성이 빈 포크를 제공자가 어디에 두는지 정해지지 않았다 · **닫힘** *(2026-10-18)*

**무엇을.** 속성이 빈 포크(속성을 적지 않은 서브에이전트, 역할 정의가 없는 `Workflow` 단계)에 대해 제공자가 "부모와 같은
샌드박스"(설계 §5.2 의 기본)를 따르는지 "전역 기본 슬롯"을 쓰는지를 워크스페이스 샌드박스 제공자 쪽에서 확정한다. 후자라면
워크플로 단계가 **호출한 실행의 속성을 물려받는** 경로(EE-42 설계의 기각안 C — 메인·포크 실행기가 한 번 쓰기 키로 자기
정의의 속성을 게시)를 다시 검토한다.

**왜.** EE-42 는 단계에 속성을 실을 길만 열었다. 역할 정의나 `attributes` 가 없는 단계는 여전히 빈 속성으로 요청되고, 그때의
배치는 제공자의 바인딩 정책이 정한다. 설계 §5.2 대로 부모를 따르면 문제가 없지만, 부모를 무시하는 정책이면 슬롯 X 의 포크가
부른 `Workflow` 의 단계가 조용히 기본 슬롯으로 간다.

**어디.** aimon-sandbox 의 바인딩 정책. 코어 쪽은 `DefaultSubagentExecutor.resolveExecutionEnvironment`,
`modules/aimon-core/src/main/java/at/aimon/core/tools/workflow/WorkflowTool.java` 의 `roleAttributes`(2026-09-29).

**언제 다시 볼까.** 워크스페이스 샌드박스 구현 순서 4단계(멀티 슬롯)의 바인딩 정책을 정할 때.

출처: EE-42 설계 §7 Q2.

### 닫힘 (2026-10-18)

aimon-sandbox 가 정했다 — **부모를 따른다.** 설계 §5.2 의 기본과 같다. 그쪽 `main` `80b9998` 에서 읽었다.

- 포크의 슬롯은 바인딩 정책의 `forkSlot` 이 정하고, 기본 구현은 `SlotChoice.fromAttributes` 다
  (`SandboxBindingPolicy.java:33-35`). 그 첫 줄이 `attributes.getOrDefault(SLOT_ATTRIBUTE, parent.slot())` 이다
  (`SlotChoice.java:73`). 속성이 빈 포크는 부모의 슬롯에 남고, 그때는 요구 프로파일도 부모의 것을 물려받는다(`:78`).
- 워크스페이스 · owner 는 정책과 무관하게 부모의 바인딩에서 온다 — `bindFork` 가 `parentBinding.toBuilder()` 위에 슬롯만
  얹는다(`SandboxExecutionEnvironmentProvider.java:127` 부터). root 도 같은 슬롯이면 부모의 것이다(`:146`). 그쪽 설계
  `docs/design/workspace-sandbox.md` §8.2 가 같은 규칙을 적는다.

그래서 이 항목이 걱정한 경우 — 슬롯 X 의 포크가 부른 `Workflow` 의 단계가 조용히 기본 슬롯으로 가는 것 — 는 기본 정책에서
일어나지 않고, 기각안 C 를 다시 볼 이유도 생기지 않았다.

**착수해 보니 적힌 것과 달랐던 것.**

1. **이 답은 처음부터 있었다.** 같은 기본 규칙은 이 항목이 등록된 날 aimon-sandbox PR #3(2026-09-29, `88a22db`)으로 이미
   들어가 있었다. 이 항목은 그쪽 체크아웃 없이 쓰였고, 트리거로 잡은 "구현 순서 4단계(멀티 슬롯)" 는 그쪽 번호와도
   맞지 않는다 — 그쪽은 여러 슬롯을 **5단계**로 미뤘다.
2. **지금은 슬롯이 하나뿐이다.** 제공자는 `primary` 가 아닌 슬롯을 거부한다(`SandboxExecutionEnvironmentProvider.java:105`,
   "until more slots arrive (implementation step 5)"). 그래서 오늘은 어느 정책을 꽂아도 포크가 다른 슬롯으로 갈 수 없다.
   애플리케이션이 `forkSlot` 을 재정의해 부모를 무시하게 할 수는 있지만, 그것은 이 항목이 물은 "제공자의 기본값" 이
   아니라 그 애플리케이션의 선택이다.

## EE-44 — `Workflow` 역할 정의가 모델에게 `Task` 서브에이전트로도 보인다 · **닫힘** *(2026-10-05)*

**무엇을.** 내장 단계를 배치하려고 `workflow-judge` 같은 이름으로 정의한 서브에이전트를 모델의 서브에이전트 목록에서 숨길
수단을 둔다 — 레지스트리의 "숨김" 표시, 또는 역할 → 속성을 레지스트리가 아닌 도구 설정(맵)으로 받는 방식.

**왜.** 서브에이전트 레지스트리에는 숨김 표시가 없다. 역할 정의는 `Workflow` 에게 속성만 주려고 만든 것인데, 모델은 그것을
보통의 서브에이전트로 보고 `Task` 로 부를 수 있고, 그때는 아무도 쓸 생각이 없던 정의의 프롬프트로 돈다. 지금은 문서
(`WorkflowTool` Javadoc, 워크플로 CLI 가이드)로만 경고한다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/subagent/SubagentRegistry.java`, `SubagentMetadata`,
`modules/aimon-core/src/main/java/at/aimon/core/tools/workflow/WorkflowTool.java`(2026-09-29).

**언제 다시 볼까.** 운영자가 역할 정의를 실제로 두기 시작할 때, 또는 서브에이전트에 노출 범위 속성을 두는 작업이 생길 때.

출처: EE-42 설계 §7 Q5.

### 닫힘 (2026-10-05)

서브에이전트 정의에 `hidden: true` 를 둔다(`Subagent.Builder.hidden`, `9edefb8d`). `Task` 는 숨긴 정의를 목록에 싣지 않고,
이름을 대도 실행 전에 거절한다. `Workflow` 역할, `WorkflowJs` 의 `agentType`, 포크 스킬의 `agent:` 는 계속 찾는다. `/agents` 는
`[hidden]` 표시와 함께 보여 준다.

- 모델에게 서브에이전트를 이름으로 나열하거나 푸는 자리는 `Task` 하나뿐임을 세어 확인했다.
- `SubagentToolScope.withAllowedTools` 가 플래그를 복사하지 않아 호출자의 상한이 숨김을 풀 뻔했다 — 함께 고쳤다.
- bare YAML boolean 이 아닌 값은 `SubagentParseException` 이다.

**남은 것.** `/agents` 출력은 다른 명령 답처럼 트랜스크립트에 남으므로, 운영자가 실행한 뒤에는 모델이 숨긴 이름을 읽을 수
있다. 보장은 목록에서 빼는 것이 아니라 **거절**이다.

## EE-45 — `WorkflowJs` 스크립트의 `attributes` 로 모델이 배치를 고를 수 있다 · **닫힘** *(2026-10-05)*

**무엇을.** 모델이 쓴 GraalJS 스크립트가 `attributes` 를 아예 쓸 수 있어야 하는지 정한다. 절반은 이미 닫혔다 — 등록된
`agentType` 의 키는 고정되어 스크립트가 덮을 수 없다(EE-42 리뷰 반영). 남은 절반은 **등록되지 않은 `agentType`(또는
`agentType` 없는 단계)** 이다. 거기에는 고정할 키가 없어서 스크립트가 `sandbox.slot` 을 비롯해 아무 속성이나 적을 수 있다.
선택지는 (a) 그대로 둔다, (b) 등록된 `agentType` 에만 `attributes` 를 허용한다(새 키를 더하는 것까지 포함할지도 정한다),
(c) `GraalJsWorkflowTool` 빌더에 허용 키 목록(또는 끄는 스위치)을 둔다.

**왜.** EE-42 설계는 내장 `Workflow` 의 입력에 `attributes` 를 두지 않았다 — 코드가 어디서 돌지는 운영자 정책이지 모델이
고를 일이 아니라는 이유였다(기각안 D). 그런데 `WorkflowJs` 의 스크립트는 모델이 쓴다. 스크립트 `attributes` 는 백로그 항목이
요구한 기능이라 넣었지만, 모델이 `sandbox.slot` 을 적으면 같은 논리가 뚫린다. 운영자가 `untrusted-runner` 를
`sandbox.slot: isolated` 로 등록해도, 스크립트가 `agentType` 을 등록되지 않은 이름으로 바꾸거나 빼고 `privileged` 를 적으면
그 정의를 거치지 않고 특권 슬롯을 요청할 수 있다 — 고정은 등록된 정의를 **덮는** 길만 막는다. 구현은 도구 설명에
`attributes` 를 광고하지 않는 데서 멈췄다(EE-42 설계 §8). 제공자가 슬롯을 속성만 보고 고르지 않고 자기 정책으로 거르면
(예: 허용 목록) 이 틈은 제공자 쪽에서 닫힌다.

**어디.** `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/AgentTaskMarshaller.java`,
`InlineSubagentResolver.java`, `GraalJsWorkflowTool.java`(2026-09-29).

**언제 다시 볼까.** 슬롯마다 권한이나 비용이 다른 제공자가 생길 때.

출처: EE-42 구현(설계 §8 의 차이 목록).

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 선택지 (c), 기본은 닫힘.** `GraalJsWorkflowTool.Builder.scriptAttributeKeys(...)` 가 스크립트가 적어도 되는
속성 키의 목록을 받고 기본은 빈 목록이다(`ab66f15f`). 허용되지 않은 키를 쓴 스크립트는 그 키와 두 처방을 말하며 실패한다.
등록된 키의 고정은 그대로이고 허용 목록이 고정을 풀지 않는다.

- **항목이 열어 둔 절반을 돌려서 확인했다.** 스크립트는 **등록된** `agentType` 에도 새 키를 더할 수 있었다(기존 테스트 둘이
  그것을 고정하고 있었다). 같은 규칙으로 막았다.
- **결정문보다 넓게 닫혔다.** 닫힌 기본값은 기본 리졸버에 있어서 공개 팩토리 `SubagentResolver.inline()` ·
  `inline(registry)` 도 모든 스크립트 속성을 거절한다 — 리졸버는 스크립트를 누가 썼는지 알 수 없다. 호스트가 쓴 스크립트로
  `GraalJsWorkflowScript` 를 직접 구동하는 임베더는 `inline(registry, keys)` 를 쓴다.

**남은 것.** CLI · 스타터에는 허용 목록을 정할 설정 키가 없다(EE-87).

## EE-46 — 격리 브랜치 키가 실행 사이에 공유된다 · **열림**

**무엇을.** 브랜치 안의 `.worktrees/` 를 브랜치 목록에서 빼거나 쓰는 시점에 거절한다.

**왜.** 브랜치 `k` 가 `.worktrees/other/x` 에 쓰면(상대 경로로든 `{ws}/.worktrees/other/x` 로든) `.worktrees/k/.worktrees/other/x`
에 놓이고, 병합은 그것을 루트의 `.worktrees/other/x` — 브랜치 `other` 의 디렉터리 — 로 올린다. 부모의 규칙은 `.worktrees/`
를 지키지 않고, 브랜치 규칙(EE-8)은 부모의 것을 옮긴 것이라 역시 지키지 않는다. 대상이 **브랜치 자신의 디렉터리**일 수도
있다 — 상대 경로로 쓴 `.worktrees/k/…` 는 모든 디스크에서, `.worktrees/K/…` 는 대소문자를 구분하지 않는 디스크에서 병합이
루트의 `.worktrees/k/…` 로 올린다. 그 아래 `.aimon/` 이면(`.worktrees/k/.aimon/x`) 브랜치 규칙이 숨긴 자리에 파일이 놓이고,
아니면 브랜치 `k` 의 파일로 보여서 다음 병합이 루트로 한 번 더 올린다. 그리고 러너가 만드는 키는 실행마다 같으므로(모든
실행의 첫 격리 단계가 `a0`) 동시에 또는 잇달아 도는 두 실행이 `.worktrees/a0` 을 나눠 쓴다 — EE-28 의 소속 검사도 이것은
잡지 못한다.

**달라진 것 (2026-09-29, 빌드 리뷰).** 처음 등록할 때 이 항목은 대소문자만 다른 **절대** 경로(`{ws}/.worktrees/K/.aimon/x`)
도 다뤘다. 그 경로와 `./`·`//` 가 섞인 표기는 같은 변경의 후속 커밋에서 스코프가 정규화한 뒤 대소문자를 무시하고 브랜치
루트를 벗기도록 고쳐 이제 브랜치 자신의 `.aimon/x` 로 가서 거절된다(`execution-environment-isolation.md` §6). 남은 것은 위 세 가지다. 상대 경로의
`.worktrees/k/…` 를 같은 식으로 벗기지 않은 것은 상대 경로가 이미 브랜치 기준이기 때문이다 — 그것을 벗기면 브랜치 안의
`.worktrees/k/` 라는 정당한 디렉터리 이름을 빼앗는다. `other` 로 가는 두 표기(상대·절대), 상대 경로 `k`·`K`, 그리고 그 병합 결과는
임시 테스트로 돌려 확인했고(macOS APFS, 대소문자 비구분), 실행 간 키 공유는 코드를 읽어 확인했다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/environment/impl/LocalIsolatedEnvironment.java` 의 브랜치 규칙
(생성자, 2026-09-29), `filesystem/impl/ScopedVirtualFileSystem.java` 의 `toBranchRelative`·`stripBranchRoot`(2026-09-29),
`workflow/impl/DefaultWorkflowContext.java` 의 `sanitizeBranchKey`.

**언제 다시 볼까.** 중첩 격리를 지원하려 할 때(바깥 브랜치 목록에서 `.worktrees/` 를 숨기는 것이 그 선행 조건이다), 한
워크스페이스에서 격리 워크플로를 동시에 둘 이상 돌릴 때, 또는 병합이 엉뚱한 브랜치 디렉터리에 파일을 남겼다는 보고가 나올
때. 가장 싼 처방 — 브랜치 규칙에 `DENY {branchPrefix}/.worktrees` 를 더하는 것 — 은 "브랜치 규칙은 부모의 것" 이라는
불변식을 깨므로 설계가 기본값으로 고르지 않았다. 셸이 만든 공유 접두어 사본에 쓴 처방(`execution-environment-isolation.md` §6: 스코프가 목록에서
뺀다)이 여기에도 후보다 — 브랜치 접두어 아래의 `.worktrees/` 를 목록에서 빼면 규칙을 건드리지 않고 병합에서 제외된다.
다만 파일 도구로 쓴 것이 조용히 남는다는 점이 다르다(그 사본은 파일 도구로 쓸 수 없다).

출처: 옛 `workflow-isolation-hardening.md` §7 Q5 와 그 설계
리뷰(2026-09-29), §8.4 의 빌드 리뷰(2026-09-29).

> **2026-10-05 — 앞의 둘을 닫았다. 항목은 셋째(실행 간 키 공유)로 열려 있다.** 브랜치는 `.worktrees/` 를 가리킬 수 없다 —
> 스코프가 브랜치 루트의 그 이름을 예약해 모든 연산을 `InvalidPathException` 으로 거절하고 목록에서 뺀다(`a9271037`). 경로 규칙은
> 더하지 않았으므로 "브랜치 규칙은 부모의 것" 은 그대로다. 설계 §1.1 이 "스코프에 거부 접두어 목록을 가르친다" 를 기각한 이유는
> 부모의 규칙이 이미 서술하는 접두어에 대한 것이고, `.worktrees/` 에는 옮길 부모 규칙이 없다(반박은 설계 §8.5). 고치기 전에는
> 브랜치 `k` 의 병합 한 번이 `other` 의 디렉터리에 둘, 자기 디렉터리에 둘을 올렸다.
>
> **항목보다 좁았다 (규칙 여섯).** `WorktreeMerge.promote` 는 main 소스에 호출자가 없다. 이 주입은 그 메서드를 부르는
> 애플리케이션에서만 배포에 닿는다.
>
> **남은 것 — 재현만 했다.** 서로 다른 run id 의 두 러너가 `.worktrees/a0` 하나에 쓰고 병합이 두 파일을 다 올린다
> (`WorkflowPhase4Test.successiveRunsShareTheFirstIsolatedBranch`). 실행별 키로 바꾸지 않은 이유: `run(script)` 은 공유
> `DEFAULT_RUN_ID` 를 쓰고, `isolate` 와 `WorktreeMerge` 는 키로 브랜치를 다시 짓는다고 문서화하며, **프레임워크 안에 브랜치
> 디렉터리를 치우는 것이 없어** 실행별 키는 무한 증가다. 정리 설계가 먼저다 — in-tree 에는 격리 단계의 출력을 병합하는 코드도
> 없다(graaljs 프런트엔드는 `isolate` 를 걸지만 병합을 내놓지 않는다).
>
> **2026-11-02 — 제목을 열린 범위로 좁혔다.** 옛 제목은 "브랜치 안에서 `.worktrees/` 를 가리키는 경로는 병합에서 브랜치 디렉터리로
> 승격된다" 다. 그 위험은 위 2026-10-05 절대로 닫혔고, 항목을 열어 두는 것은 실행 간 키 공유다. 위의 **무엇을** · **왜** 는 등록할 때의 글이다.

## EE-47 — `WorktreeMerge.promote` 는 계보를 밝히지 않는 브랜치를 약한 검사로만 받는다 · **열림**

**무엇을.** 외부 제공자(aimon-sandbox)의 `isolate()` 가 `isolatedFrom()` 으로 부모를 밝히게 한 뒤, `promote` 가 계보를
밝히지 않는 브랜치를 거부할지 정한다. 같은 키로 두 번 `isolate()` 한 서로 다른 두 객체를 한 번에 넘기는 경우도 함께 본다.

**왜.** `promote` 의 소속 검사(EE-28)는 `isolatedFrom()` 이 빈 브랜치를 부모 자신·파일 시스템 공유·중복 검사만으로
받는다 — 지금의 샌드박스 제공자가 계보를 밝힐 수 없고, `execution-environment.md` §14 는 `promote` 가 그 환경에서도 동작하라고 요구하기
때문이다. 그래서 다른 부모의 샌드박스 브랜치는 걸러지지 않는다. 그리고 한 키의 두 객체는 동일성 비교에 걸리지 않아
`FAIL` 정책에서 그 키의 모든 파일을 충돌로 보고한다(데이터 손실은 없다). 지금은 javadoc 에 "각 브랜치를 한 번씩" 이라고만
적혀 있다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/environment/WorktreeMerge.java` 의
`validateBranches`(175행, 2026-09-29), 설계 [`../design/tool/execution-environment.md`](../design/tool/execution-environment.md)
§14 의 권장 행, aimon-sandbox 의 `isolate()` 구현.

**언제 다시 볼까.** aimon-sandbox 가 `isolate()` 를 구현하거나 `isolatedFrom()` 을 밝힐 때, 또는 `promote` 를 워크플로
엔진 밖에서 부르는 코드가 생길 때.

출처: 옛 `workflow-isolation-hardening.md` §7 Q1 · Q4.

## EE-48 — `hooks.json` 선언 훅의 셸은 여전히 호스트다 · **닫힘** *(2026-10-18)*

**무엇을.** 운영자가 `hooks.json` 에 쓴 셸(`command`) 핸들러를 실행 환경의 셸로 보낼지, 호스트에 둘지 정한다. 보낸다면
실행 밖 이벤트(`onSessionStart` · `onSessionEnd` · `onConfigReload`)의 핸들러를 어디서 돌릴지도 함께 정한다.

**왜.** EE-12 의 결정은 "스킬 선언 훅" 을 주어로 했고 그 범위만 고쳤다. CLI 는 `hooks.json` 핫리로드용으로 호스트
`LocalShell` 을 계속 만들어 `HostShellActionExecutor` 로 감싼다. 그래서 샌드박스 제공자를 붙이면 운영자 훅은 호스트에서,
도구와 스킬 훅은 샌드박스에서 도는 비대칭이 남는다 — 운영자 훅이 `preTool` 에서 워크스페이스 파일을 검사하려 해도
호스트에서는 그 파일이 보이지 않는다. 반대로 전부 환경 셸로 옮기면 실행 밖 이벤트의 훅은 돌 곳이 없다.

**어디.** `modules/aimon-cli/src/main/java/at/aimon/cli/factory/AgentSetupFactory.java` 의 `hookConfigShell` 과
`setupHookHotReload`(2026-10-03), `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/declarative/HostShellActionExecutor.java`,
`modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/TeardownPhase.java` 의 `HOOK_CONFIG_SHELL`.

**언제 다시 볼까.** 샌드박스 제공자를 붙일 때.

*(2026-10-18 — 트리거는 왔지만, 출하되는 조립에서는 아직 비대칭이 생기지 않는다.)* 샌드박스 제공자가 붙었다(aimon-sandbox
`main` `80b9998`). 그쪽은 `hooks.json` 의 셸을 건드리지 않는다 — 그쪽 `src/main` 에 `hooks.json` · `HostShellActionExecutor`
를 다루는 코드가 없다. 코어 쪽도 그대로다 — CLI 는 여전히 호스트 `LocalShell` 을 만들어 `hooks.json` 핫리로드에 쓴다
(`AgentSetupFactory.java` 의 `hookConfigShell` `:553`, `setupHookHotReload` `:1096`, 그 셸을 `TeardownPhase.HOOK_CONFIG_SHELL` 로
소유시키는 `:677` — 상수는 `aimon-bootstrap` 의 `TeardownPhase.java:300`, 2026-10-18). 다만 `hooks.json` 을 싣는 조립은
**CLI 하나**이고, CLI 는 실행 환경 제공자를 `LocalExecutionEnvironmentProvider`
로 고정해 둔다(`AgentSetupFactory.java:613`). 부트스트랩과 스타터는 `hooks.json` 을 싣지 않는다. 그래서 위 "왜" 의 비대칭은
**호스트가 `HookHotReloadBootstrap` 과 샌드박스 제공자를 직접 함께 조립할 때만** 생긴다. 정할 것은 이 항목의 "무엇을"
그대로다. 거기에 하나가 붙는다 — 그 결정을 지금 내릴지, `hooks.json` 을 싣는 조립이 샌드박스 제공자를 받게 될 때까지 둘지.

출처: 옛 `execution-environment-ee9-ee12-hook-environment.md`
§3.3 · §9 Q1.

### 닫힘 (2026-10-18)

메인테이너가 정했다 — **실행 안 이벤트의 `hooks.json` 명령은 그 실행의 환경에서, 실행 밖 이벤트는 호스트에서 돈다.**
설계는
[`../design/hook/hook-environment.md`](../design/hook/hook-environment.md) §6 (옛 `execution-environment-ee48-ee52-ee81-hooks-in-environment.md`, #273).

- **배치.** `"shell"` 키가 없는 `command` 핸들러는 실행 안 이벤트(`preTool` · `postTool` 과 나머지)에서 실행 환경의 셸로,
  `onSessionStart` · `onSessionEnd` · `onConfigReload` 에서 호스트로 간다. `"shell": "host"` 는 어느 이벤트에서나 호스트에
  둔다. `"shell": "environment"` 는 환경에만 두고, 실행 밖 이벤트에서는 WARN 과 함께 빠진다. 다른 값과 `command` 가 아닌
  핸들러의 `"shell"` 은 파싱 오류다. `HookRegistryApplier` 가 핸들러마다 실행기를 고른다.
- **실행이 없는 발화는 호스트.** `HookContext.hasExecution()` 이 답한다. 에이전트 단위 러너(백그라운드 `Workflow`)가
  스폰한 포크의 `subagentStart`, 그리고 포크가 환경을 끝내 해석하지 못한 경우의 `subagentStop` 이 그렇다. 실행은 있는데
  환경이 닿지 않은 컨텍스트는 호스트로 가지 않고 `NO_ENVIRONMENT` 다(설계 §15).
- **무결성.** 환경에 놓인 명령은 **격리된 실행**이다 — 새 SPI `ExecutionOptions.isIsolated()` · `ShellFeature.ISOLATED_EXECUTION`.
  에이전트가 남긴 `export` · `cd` 를 읽지 않고, 환경의 루트에서 기본 변수로 시작한다. 그 기능을 선언하지 않은 셸에서는
  돌리지 않는다(`ISOLATION_UNSUPPORTED`, 가드는 막는다). `LocalShell` 은 선언한다. 워크플로 격리 브랜치에서는 브랜치의
  기반 환경(`isolatedFrom()` 의 끝)에서 돌아 로컬 제공자의 cwd 는 워크스페이스 루트다.
- **스크립트.** 명령이 `AIMON_HOOK_DIR` 를 쓰면 그 층의 `hooks/` 디렉터리가 명령을 실제로 돌리는 실행기에서 스테이징된다
  (호스트에서는 호스트 경로 그대로).
- **어느 조립이든.** 환경 쪽 기본 실행기(`IsolatedShellActionExecutor`)는 발화 컨텍스트에서 셸을 받으므로
  `HookHotReloadBootstrap` 과 어떤 제공자의 조합에서도 같다. CLI 의 호스트 셸은 워크스페이스 루트에 놓였다.

**착수해 보니 적힌 것과 달랐던 것.**

1. **"반대로 전부 환경 셸로 옮기면 실행 밖 이벤트의 훅은 돌 곳이 없다"** 는 맞지만 둘 중 하나를 고를 일이 아니었다 —
   이벤트마다 정적으로 나누면 된다. 정적으로 나눌 수 없는 것은 **같은 이벤트가 실행 없이 발화하는 경우**였고(에이전트 단위
   러너의 `subagentStart`), 그것은 컨텍스트가 스스로 말하게 했다.
2. **비대칭은 셸만이 아니었다.** 환경 셸로 옮기기만 하면 샌드박스는 세션의 상태 파일을 읽고 시작하므로(그쪽
   `ShellWrapper`), 에이전트가 `export PATH=…` 로 운영자의 정책 훅을 조종할 수 있다. 그래서 격리된 실행이라는 SPI 가 한 줄
   필요했다.
3. **CLI 의 cwd 가 하나 바뀌었다.** 호스트 셸은 JVM 의 `user.dir` 에서 돌았고 워크스페이스 루트는 jar 디렉터리다. 둘이 다른
   실행(`java -jar …` 을 저장소 루트에서)에서는 이제 모든 `hooks.json` 명령이 워크스페이스 루트에서 돈다. CHANGELOG 의 동작
   변경이다.

**남은 것.** EE-109(스테이징한 훅 스크립트의 무결성, [#275](https://github.com/kangwoo/aimon-core/issues/275), 2026-10-19 닫힘),
EE-111(aimon-sandbox 가 격리된 실행을 선언해야 한다,
[kangwoo/aimon-sandbox#31](https://github.com/kangwoo/aimon-sandbox/issues/31), 2026-10-19 닫힘), EE-112(운영자가 정하는 환경 변수).

## EE-49 — 스킬 훅은 에이전트 단위 레지스트리에 등록되어 다른 실행에서도 발화한다 · **닫힘** *(2026-10-04)*

**무엇을.** 스킬이 활성인 동안 그 스킬의 훅이 어느 실행의 이벤트에 반응해야 하는지 정하고, 활성화한 실행(과 그 포크)으로
좁힌다.

**왜.** `RegistryBackedSkillHookActivator` 는 스킬 훅을 **런타임의** `HookRegistry` 에 등록한다. `AgentRuntime` 은 agent-scoped
이므로 스킬이 활성인 동안 같은 에이전트의 다른 세션이 낸 이벤트도 그 훅을 친다. EE-12 전에는 어느 쪽이든 호스트에서
돌았지만, 이제는 **그 다른 실행의 환경**에서 돈다 — 세션마다 샌드박스가 다른 제공자에서는 세션 A 가 활성화한 스킬의 훅
명령이 세션 B 의 샌드박스에서 실행된다. 결함은 전부터 있었고 EE-12 가 결과를 바꿨다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/RegistryBackedSkillHookActivator.java`,
`modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/tool/OrcaSkillToolProvider.java` 의 활성화 배선(2026-10-03).

**언제 다시 볼까.** 샌드박스 제공자를 붙이기 **전**. 세션마다 환경이 다른 제공자가 생기는 순간 격리 경계를 넘는다.

출처: 옛 `execution-environment-ee9-ee12-hook-environment.md`
§8.

### 닫힘 (2026-10-04)

스킬 훅은 이제 런타임의 `HookRegistry` 에 **등록되지 않는다.** 활성화기(`ScopedSkillHookActivator` — 옛
`RegistryBackedSkillHookActivator`)는 호출한 실행이 쓰는 레지스트리 위에 스킬 훅 층을 얹은 읽기 뷰
(`SkillScopedHookRegistry`)를 만들고, `SkillTool` 이 그것을 **그 스킬의 포크에만** 넘긴다. 훅 디스패치는 발화한 실행이 든
레지스트리를 읽으므로, 뷰를 받은 실행만 스킬 훅을 본다 — 범위는 id 로 거르는 것이 아니라 **누가 그 객체를 쥐었는가**로
정해진다.

- **범위.** 스킬의 포크와 그 포크가 띄운 포크(`Task` · `Workflow` · `WorkflowJs` 전경 · 중첩 스킬). 다른 세션에는 발화하지
  않고, **스킬을 부른 실행 자신에게도 발화하지 않는다**(전에는 FORK 스킬이 도는 동안 부모의 병렬 형제 도구 호출에 우연히
  발화했다). INLINE 스킬은 얹을 포크가 없어 발화하지 않는다.
- **후손에게 잇는 방법.** 실행기가 "이 실행이 디스패치하는 레지스트리" 를 `ToolContextKeys.HOOK_REGISTRY`(write-once)로
  싣고, 스폰 지점 넷이 그 값을 먼저 쓴다(`HookRegistryAccess.of(context)`).
- **수명.** 전과 같다 — `SkillTool` 의 try-with-resources. 닫으면 층이 꺼지고, 뷰를 아직 쥔 실행은 런타임 훅만 본다.
- **백그라운드 워크플로.** 뷰를 물려받을 길이 없다(에이전트 범위 러너). 가드 훅이 활성이면 `Workflow` · `WorkflowJs` 의
  background 모드를 **거절**하고, 관찰 전용 훅만 있으면 WARN 후 실행한다(→ EE-63).
- **멀티 인스턴스.** 활성 상태는 저장소가 아니라 한 실행이 쥔 객체다. 스킬 포크는 띄운 프로세스 안에서만 돌고 재개 경로가
  없으므로 다른 노드가 이 상태를 알아야 할 순간이 없다. 저장소 인터페이스로 뽑지 않았다.

착수해 보니 항목의 서술과 달랐던 것.

1. **"활성화한 실행(과 그 포크)으로 좁힌다" 에서 앞쪽은 좁힐 것이 아니라 없앨 것이었다.** 활성화한 실행에서 스킬 훅이
   발화하던 경우는 하나뿐이다 — FORK 스킬이 도는 동안 같은 응답의 병렬 형제 도구 호출. 범위는 `Skill` 호출 자신의
   `preTool` 뒤에 열리고 `postTool` 앞에 닫히므로 그 호출에도 발화하지 않았다. 문서화된 계약("포크한 에이전트의 도구
   호출을 관찰한다")에 없는 부산물이어서 없앴다. 메인테이너가 뒤집을 수 있는 결정으로 설계 Q1 에 남겼다.
2. **이 항목이 적지 않은 경로가 하나 더 있었다 — 백그라운드 워크플로.** 등록을 없애면 그 서브에이전트들은 스킬이 아직
   활성인데도 가드를 맞지 않게 된다(전에는 런타임 레지스트리에 있어서 우연히 맞았다). 설계 리뷰 1 이 잡았고, 가드를
   신호 없이 잃는 대신 거절로 정했다. 이 항목의 "왜" 가 본 것은 "훅이 남의 실행에 발화한다" 였는데, 고치는 쪽의 위험은
   반대 방향("훅이 자기 하위 트리에서 꺼진다")이었다.
3. **범위의 키는 필요 없었다.** 항목과 과제는 "범위의 키(`ExecutionId`? 세션?)" 를 물었다. `HookContext` 에는 공통
   정체성이 없고 `EXECUTION_ID` 는 포크에 전달되지 않으므로, id 로 거르려면 컨텍스트 타입마다 접근자를 더하고 계보 추적을
   새로 만들어야 했다. 디스패치가 이미 컨텍스트의 레지스트리를 읽고 있었으므로 객체를 따로 주는 것으로 끝났다.

심각도(규칙 셋)는 따로 재지 않았다 — 고치기 전 코드에서 재현을 돌려 보지 않았다. 고친 뒤의 통합 테스트가 같은 모양(세션 A
의 스킬 포크가 도는 동안 세션 B 가 `Bash` 를 부른다)을 돌리고, B 가 그 스킬의 `deny` 훅에 걸리지 않는 것을 단언한다.

남긴 것: 백그라운드 워크플로(→ EE-63), 슬래시 명령 경로는 훅을 활성화하지 않는다(→ EE-68), 스킬이 끝난 뒤에도 도는
백그라운드 서브에이전트(→ EE-69). 사용자 정의 `SkillForkExecutor` 와 스폰 도구가 컨텍스트의 레지스트리를 쓰지 않으면 그
포크에서 스킬 훅이 꺼진다 — 코어가 강제할 수 없어 javadoc 과 CHANGELOG 에 요구 사항으로 적었다(→ EE-1).

테스트: `ScopedSkillHookActivatorTest`(**활성화 뒤에도 런타임 레지스트리가 비어 있다**, 중첩, 닫힌 뒤),
`SkillScopedHookRegistryTest`, `HookRegistryAccessTest`(write-once, 사본이 그 키만 바꾼다, 사슬 판정), `SkillToolTest`(FORK 는
포크만 본다 · INLINE 은 아무 데도 얹지 않는다), 스폰 지점 넷(`SubagentBackedSkillForkExecutorTest` · `TaskToolTest` ·
`WorkflowToolAttributesTest` · `GraalJsWorkflowToolTest`), 백그라운드 거절(`WorkflowToolBackgroundModeTest` ·
`GraalJsWorkflowToolTest`), `IsolationBoundaryIntegrationTest.skillHookStaysInsideTheSkillsFork`(한 런타임의 두 세션 — 스킬
포크와 그 포크의 서브에이전트는 막히고, 같은 시각의 다른 세션과 스킬이 끝난 뒤의 호출 세션은 막히지 않는다).

설계: [`../design/hook/hook-environment.md`](../design/hook/hook-environment.md) §11 · §12 (옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md`).

## EE-50 — 스킬 훅 명령에는 `${AIMON_SKILL_DIR}` 가 없다 · **닫힘** *(2026-10-05)*

**무엇을.** 스킬 훅의 셸 액션이 자기 스킬 디렉터리의 스크립트를 경로로 부를 수 있게, 스테이징된 경로를 훅의 환경 변수로
준다.

**왜.** `SkillHookEnv` 에는 그 변수가 없다. 훅이 호스트에서 돌 때는 호스트 경로를 하드코딩하거나 호스트 cwd 기준 상대
경로로 우회할 수 있었다. EE-12 뒤로 명령은 실행 환경의 셸에서 돌고 cwd 는 워크스페이스다 — 로컬 제공자에서도 상대 경로의
기준이 바뀌었고, 샌드박스에서는 호스트 경로가 아예 없다. 스킬 본문은 `stage()` 를 거친 `${AIMON_SKILL_DIR}` 를 받는데 같은
스킬의 훅은 받지 못한다. 포크가 다른 환경에 놓이면 스테이징 사본도 스폰한 쪽에만 있다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/declarative/SkillHookEnv.java`, 스킬 활성화 경로의
`stage()` 호출(설계 [`../design/tool/execution-environment-staging.md`](../design/tool/execution-environment-staging.md) §4).

**언제 다시 볼까.** 스크립트를 부르는 스킬 훅을 처음 쓸 때, 또는 샌드박스 제공자를 붙일 때.

출처: 옛 `execution-environment-ee9-ee12-hook-environment.md`
§8.

### 닫힘 (2026-10-05)

스킬이 선언한 셸 훅은 `AIMON_SKILL_DIR`(stdin 에는 `skill_dir`)를 받는다 — 훅 명령이 **도는 환경에** 발화 시점에 스테이징한
경로다(`SkillHookDirectory`, `a88a1c2f`).

- 고치기 전에는 `bash "$AIMON_SKILL_DIR/scripts/guard.sh"` 가 `bash "/scripts/guard.sh"` 가 되어 exit 127 로 끝났고, 127 은
  허용으로 읽혀 **가드가 통과했다**(EE-66 이 그 뒤로 닫았다).
- 변수는 `hooks.json` 훅, `StagedResource` 없는 스킬, 환경이 없는 컨텍스트에서 **빈 값이 아니라 없다.**
- 스테이징이 실패하면 명령을 돌리지 않는다(`ShellHookOutcome.Unrun.STAGING_FAILED`). 가드 이벤트는 `failOpen` 이 아닌 한 막는다.
- 훅은 파싱 시점에 만들어져 리소스를 모르므로, 발화하는 훅이 자기 층을 **동일성으로** 찾는다 — 이름이 겹치는 `hooks.json` 훅은
  아무것도 받지 못한다.
- 비용: 발화마다 `stage()` 를 부른다. 로컬은 마커 조회 한 번, 원격 제공자는 왕복 한 번이다.

**남은 것.** EE-81(본문의 `${AIMON_SKILL_DIR}` 는 스폰한 쪽의 경로다).

## EE-51 — 환경이 없거나 사용 불가면 스킬 가드 훅이 통과로 바뀐다 · **닫힘** *(2026-10-04)*

**무엇을.** 스킬의 `preTool` · `onStart` · `preCompact` · `permissionRequest` 셸 훅이 **명령을 돌리지 못했을 때** 통과시킬지
(fail-open, 지금) 막을지(fail-closed) 정한다.

**왜.** 기존 계약은 "종료 코드를 내지 못한 명령은 거부로 읽지 않는다" 이고 timeout 도 그렇게 처리된다. EE-12 는 그 계약을
바꾸지 않았지만 **적용 범위를 넓혔다**: 환경 제공자가 실패하면(`resolveOrUnavailable`) 그 실행의 **모든** 스킬 셸 가드가
돌지 않고 통과로 바뀐다. 그런데 환경을 쓰지 않는 도구(MCP · 웹 · `Task` 등)는 그대로 실행된다. 전에는 호스트 셸이 그
가드를 돌렸다. 지금은 WARN 만 남는다. 가드 용도라면 fail-closed 가 맞을 수 있고, 관찰 용도라면 지금이 맞다 — 훅마다
다를 수 있으므로 선언에 옵션을 두는 쪽도 있다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/declarative/DefaultShellActionExecutor.java` 의 환경 없음
분기와 `ShellActionRunner` 의 `ExecutionEnvironmentUnavailableException` 분기(2026-10-03),
`ShellHookOutcome.notObserved()` 를 읽는 `DeclarativePreToolHook` · `AbstractDeclarativeShellHook`.

**언제 다시 볼까.** 스킬 셸 훅을 보안 가드로 쓰는 배포가 생길 때, 또는 샌드박스 제공자를 붙일 때(환경이 사용 불가가 되는
일이 흔해진다).

출처: 옛 `execution-environment-ee9-ee12-hook-environment.md`
§9 Q2 · 설계 리뷰.

**결정 (2026-10-04) — 막는다(fail-closed). 메인테이너가 골랐다.** 가드는 판단할 수 없을 때 막아야 가드다.

**결정 전에 확인한 전제 (규칙 넷).** 항목의 서술보다 범위가 넓다는 것이 둘 드러났다. (1) 종료 코드를 내지 못하는 경로는
"환경 없음 · 사용 불가" 둘이 아니라 **여섯 군데**다 — 환경 없음, `shell()` 의 사용 불가, `shell()` 의 그 밖의 예외
(`DefaultShellActionExecutor`), timeout · 실행 중 사용 불가 · 실행 실패(`ShellActionRunner`), 그리고
`NoOpShellActionExecutor.run`. 가드 입장에서 이들은 같은 사건("답을 못 들었다")이므로 한 규칙으로 묶었다. (2) 스킬
frontmatter 와 `hooks.json` 은 **같은 훅 클래스**를 쓴다. 규칙을 스킬에만 두려면 "누가 만들었나" 를 클래스에 새로 실어야
하고, 같은 선언이 출처에 따라 반대로 읽힌다.

### 닫힘 (2026-10-04)

결정대로 막는다. 거부 채널이 있는 네 이벤트(`preTool` · `onStart` · `preCompact` 는 block, `permissionRequest` 는 deny)의 셸
훅이 **종료 코드를 얻지 못하면** 그 이벤트의 거부 결과를 낸다. 원인은 가리지 않는다 — timeout 과 실행 실패도 막는다
(timeout 만 통과시키면 느리게 만드는 것으로 가드를 끌 수 있다).

- **원인을 싣는다.** `ShellHookOutcome.notObserved()` 는 **없어졌고** `notRun(Unrun cause, String detail)` 이 생겼다
  (`NO_ENVIRONMENT` · `ENVIRONMENT_UNAVAILABLE` · `SHELL_UNSUPPORTED` · `TIMEOUT` · `EXECUTION_FAILED`). 원인 없는 팩터리를
  남기지 않은 이유: 새 "못 돌림" 분기가 원인 없이 통과 쪽으로 다시 생기지 못하게 컴파일러가 막는다.
- **사유.** `Blocked: guard hook '<skill>' (<event>) could not run its command — <cause>: <detail>. A guard that cannot decide
  blocks (fail-closed).` 명령 문자열은 싣지 않는다(비밀이 들어갈 수 있다). 셸 실패와 예외는 `<detail>` 에 예외의 타입 이름만
  싣는다 — 셸의 실패 메시지가 명령을 인용하기 때문이다(PR #207 리뷰). **푸는 방법도 싣지 않는다** — 그 글을 읽는 것은
  가드를 받는 쪽이다. WARN 로그와 문서에만 있다.
- **던지는 실행기도 막힌다.** 실행기는 던지지 않기로 되어 있지만, 던지면(`LinkageError` 포함) 훅이 그것을 `EXECUTION_FAILED`
  로 읽는다 — 그대로 두면 훅 정책의 기본 예외 매퍼가 가드 이벤트에서 성공을 냈다(PR #207 리뷰).
- **옵션.** 훅별 `failOpen: true`(기본 `false`). 같은 `preTool` 이 가드와 감사 두 용도로 쓰이고 선언만으로는 구별되지 않기
  때문이다. 스킬 frontmatter 는 항목 수준 키(`matcher` · `action` 과 나란히), `hooks.json` 은 핸들러 수준 키다. **불리언
  `true` 만 연다** — `"true"` · `1` 은 스킬에서는 파싱 오류, `hooks.json` 에서는 **`false` 로 읽고** 파일 · 핸들러를 밝힌
  WARN 을 남긴다(핸들러는 닫힌 채 등록된다).
- **종료 코드를 낸 명령은 그대로다.** exit 0 = 허용, exit 2 = 거부, 그 밖 = WARN 후 허용. `failOpen` 은 exit 2 를 약하게 하지
  않는다.
- **관찰 전용 이벤트는 영향이 없다.** 거부 채널이 없으므로(`vetoResult` 가 빈 값) 지금처럼 WARN 후 성공이다.
- **`hooks.json` 에도 같은 규칙이다.** 호스트 실행기는 환경이 필요 없으므로 새로 막히는 것은 timeout 과 셸 실패뿐이다.
  셸을 지원하지 않는 실행기로 `hooks.json` 을 적용하면 `command` 핸들러는 **등록되지 않는다**(WARN) — 그대로 두면 "조용히
  아무 것도 안 함" 이 "걸리는 모든 호출을 막음" 으로 바뀌기 때문이다.

착수해 보니 설계와 달랐던 것.

1. **`hooks.json` 의 잘못된 `failOpen` 을 "그 핸들러만 뺀다" 는 설계는 성립하지 않았다.** 값 검증이 `@JsonCreator` 안에
   있으면 예외는 파일 전체의 파싱 실패가 된다(음수 `timeout` 과 같은 경로). 그리고 핸들러만 빼는 쪽은 `"failOpen": "false"`
   라고 잘못 쓴 진짜 가드를 WARN 한 줄과 함께 없앤다. 처음에는 파일 전체 거절로 정했으나 PR #207 리뷰가 그것도 fail-open
   이라는 것을 짚었다 — 시작 시 파싱 실패는 파일의 훅을 하나도 등록하지 않은 채 넘어간다. 그래서 **`false` 로 읽고 핸들러를
   남긴다**(가드는 닫힌 채). 다른 파싱 오류가 시작 때 같은 결과를 내는 것은 전부터의 동작이라 EE-71 로 올렸다.
2. **셸 미지원 실행기 + `hooks.json` 은 가정이 아니라 코어의 테스트 클래스 넷이 실제로 쓰던 조립이었다.** 그 테스트들은 `command`
   핸들러가 "등록은 되지만 아무 일도 안 한다" 는 데 기대고 있었다.
3. **`aimon-cli` 의 테스트 하나가 옛 fail-open 을 "호스트로 되돌아가지 않았다" 의 증거로 썼다.** `exit 2` 훅이 성공으로
   끝나면 안 돌았다는 뜻이었는데, 이제는 안 돌아도 막힌다. 사유의 원인(`no execution environment`)으로 구별하게 고쳤다.

심각도(규칙 셋). 적힌 것보다 넓었다 — "환경 제공자가 실패하면" 뿐 아니라 **가드 스크립트가 timeout 안에 끝나지 않는 것만으로**
가드가 꺼졌다. 옛 테스트가 그 동작을 고정하고 있었고(timeout → 성공), 지금은 런타임 통합 테스트(`sleep 20`, timeout 300ms)
에서 도구가 실행되지 않고 사유가 모델의 관찰로 간다.

**`onStart` 는 포크 안에서 막지 못한다 (PR #207 리뷰 뒤 정정).** 위의 "네 이벤트" 는 훅이 내는 결과의 이야기다. 스킬 훅은
포크에서만 발화하는데, 포크가 도는 `DefaultSubagentExecutor` 는 `onStart` 결과를 `HookFeedback.collectAdvisory` 로만 읽어
block 을 버린다(메인 실행의 `OrcaAgentExecutor` 는 따른다). 그래서 **스킬의 `onStart` 가드는 지금 막지 못한다** — exit 2 도,
명령을 돌리지 못한 것도. 포크의 동작은 바꾸지 않았고(→ EE-70) 문서를 사실대로 고쳤으며, `onStart` 를 `SkillHookSet`
의 가드 이벤트에서 빼 `onStart` 만 있는 스킬이 백그라운드 워크플로를 거절하게 하지 않는다.

*(2026-10-04, EE-70 이 닫힌 뒤 정정.)* 위 문단은 이제 이력이다. 포크도 `onStart` 의 block 을 따르고(그 포크가 시작하지
않는다), `onStart` 는 다시 `SkillHookSet` 의 가드 이벤트다. "네 이벤트" 가 포크 안에서도 넷이다.

남긴 것: 훅 실행기 수준 timeout 의 `FAIL_OPEN`(→ EE-64), `http` · `mcp` 액션(→ EE-65), exit 126/127(→ EE-66), 포크의 `onStart`
(→ EE-70, 닫힘), 시작 시 `hooks.json` 파싱 실패(→ EE-71, 닫힘). 샌드박스에서는 일시적 사용 불가가 "가드 걸린 도구가 전부 막힘" 으로
보인다(→ EE-59).

테스트: `ShellHookOutcomeTest`, `ShellActionRunnerTest`(신규) · `DefaultShellActionExecutorTest` · `HostShellActionExecutorTest` ·
`NoOpShellActionExecutorTest`(분기별 원인), `DeclarativeShellHookBindingTest`(**모든 이벤트 × 모든 원인** — 가드 이벤트 셋은
막고 사유에 원인 · 스킬 · 이벤트가 있고 `failOpen` 이라는 글자가 없다, 나머지는 성공; `failOpen` 이면 전부 성공),
`DeclarativePreToolHookTest`(같은 것 + exit 0/1/126/127 은 허용 + `failOpen` 이 exit 2 를 약하게 하지 않는다),
`SkillHookSetParserTest` · `JacksonHookConfigParserTest` · `HookConfigLoaderTest`(불리언 아닌 값 — `hooks.json` 은 `false` 와
WARN), `HookRegistryApplierTest`(셸 미지원 실행기 · 옵션 전달), `AgentSetupFactorySkillHookShellTest`(YAML 에서 끝까지),
`IsolationBoundaryIntegrationTest`(런타임에서 도구가 막히고 사유가 실린다 / `failOpen` 이면 돈다 / 스킬 포크의 제공자가
실패하면 스킬의 셸 가드가 원인과 함께 막는다). PR #207 리뷰 뒤: `DeclarativePreToolHookTest` · `DeclarativeOnStartHookTest`
(던지는 실행기 · `NoSuchMethodError` 를 던지는 셸 → 막음, `failOpen` 이면 통과), `ShellActionRunnerTest`(실제 `LocalShell`
의 시작 실패 사유에 명령이 없다).

설계: [`../design/hook/hook-fail-closed.md`](../design/hook/hook-fail-closed.md) §2 · §3 (옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md`).

## EE-52 — `subagentStart` / `subagentStop` 훅은 스폰한 쪽의 환경을 싣는다 · **닫힘** *(2026-10-18)*

**무엇을.** 두 서브에이전트 훅이 싣는 환경을 스폰한 실행의 것으로 둘지, `subagentStop` 만이라도 포크의 것으로 바꿀지 정한다.

**왜.** 두 훅은 스폰한 실행의 레지스트리에서 발화하고, `subagentStart` 시점에는 포크의 환경이 아직 해석되지 않았다. 그래서
둘 다 `SubagentExecutionEnvironment.getExecutionEnvironment()` — 스폰한 쪽 환경 — 을 싣는다. 로컬 제공자에서는 두 환경이
같아 차이가 없다. 포크마다 다른 샌드박스를 주는 제공자에서는 "서브에이전트가 끝난 뒤 그 결과물을 검사" 하려는
`subagentStop` 셸 훅이 포크의 워크스페이스가 아니라 스폰한 쪽의 것을 본다. 포크 **안에서** 발화하는 `onStart` / `onStop` 은
포크의 환경을 싣는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/subagent/DefaultSubagentExecutionManager.java` 의
`fireSubagentStart` · `fireSubagentStop`(2026-10-03), 포크의 환경을 해석하는
`subagent/execution/DefaultSubagentExecutor.java` 의 `resolveExecutionEnvironment`.

**언제 다시 볼까.** 포크에 부모와 다른 환경을 주는 제공자가 생길 때.

*(2026-10-18 — 트리거가 왔다. 다만 이 항목이 걱정한 결과는 아직 절반만 난다.)* aimon-sandbox(`main` `80b9998`)는 포크마다
**새 환경 인스턴스**를 만든다 — `bindFork` 가 부모의 바인딩을 복사하고 셸 키를 `exec:{executionId}` 로 바꾼다(그쪽
`SandboxExecutionEnvironmentProvider.java:127` · `:159`). 그래서 `subagentStop` 의 셸 훅은 포크의 셸이 아니라 스폰한 쪽의
셸(메인 턴이면 `session:{sessionId}`)에서 돌고, 포크가 남긴 cwd · export 한 변수를 보지 못한다. 반면 **파일은 같다** —
슬롯이 같으면 워크스페이스도 root 도 부모의 것이고(`:146`), 제공자는 지금 `primary` 가 아닌 슬롯을 거부한다(`:105`). "포크의
워크스페이스가 아니라 스폰한 쪽의 것을 본다" 는 여러 슬롯이 들어오기 전까지 일어나지 않는다. 코어 쪽은 그대로다
(`DefaultSubagentExecutionManager.java` 의 `fireSubagentStart` `:1023` · `fireSubagentStop` `:1041`, 2026-10-18). 정할 것은 이
항목의 "무엇을" 그대로다 — EE-81 과 같은 트리거이므로 함께 본다.

출처: 옛 `execution-environment-ee9-ee12-hook-environment.md`
§9 Q3.

### 닫힘 (2026-10-18)

메인테이너가 정했다 — **`subagentStop` 은 포크의 환경을 싣고 거기서 돈다. `subagentStart` 는 스폰한 쪽의 환경이다**(포크의
환경이 아직 해석되지 않았다). 설계는
[`../design/hook/hook-environment.md`](../design/hook/hook-environment.md) §13 (옛 `execution-environment-ee48-ee52-ee81-hooks-in-environment.md` §2.2, #273).

- `DefaultSubagentExecutor` 는 실행 id 를 찍던 자리에서 포크의 환경도 결과에 찍는다
  (`SubagentExecutionResult.withExecutionEnvironment` · `getExecutionEnvironment`). 살아 있는 핸들이라 값의 일부가 아니다
  — `equals` · `hashCode` · `toString` · `TaskResult` 에 들어가지 않는다.
- `fireSubagentStop` 은 결과의 환경을, 없으면 스폰한 쪽의 것을 싣는다. 환경을 해석하지 않은 경로(코드 behavior, 없는
  서브에이전트, 호출자 상한 거절, 예외, 풀 거절)는 스폰한 쪽의 것이다. 둘 다 없으면 실행이 없는 발화
  (`spawnedOutsideExecution`)로 표시되고, `"shell"` 이 없는 `hooks.json` 명령은 호스트에서 돈다.
- **해체 순서.** 코어는 포크의 환경을 닫지 않는다(`ExecutionEnvironmentProvider` 에는 반환 메서드가 없다).
  `subagentStop` 은 `execute(...)` 가 돌아온 직후, `Task` · `SkillTool` · 워크플로 브랜치로 제어가 돌아가기 전에 발화한다.
  샌드박스 쪽 `exec:{id}` 셸 디렉터리는 유휴 스윕만 지운다. 그래서 훅이 발화할 때 환경은 열려 있다.

**착수해 보니 적힌 것과 달랐던 것.** 2026-10-18 줄이 적은 대로, 오늘의 샌드박스에서 포크의 환경과 부모의 것은 `exec:{id}`
셸 상태만 다르다. `hooks.json` 의 `subagentStop` 명령은 이제 격리된 실행이라 어느 쪽 상태도 읽지 않으므로 **보이는 차이가
없다.** 차이가 보이는 것은 스킬이 선언한 `subagentStop` 훅뿐이다 — 격리되지 않으므로 포크의 `exec:` 상태에서 시작한다.
`hooks.json` 훅에서 변화를 기대하지 말 것.

**남은 것.** EE-110(`subagentStart` 가 포크의 환경을 실을 일이 생기면).

## EE-53 — 백그라운드 `Bash` 를 다른 노드에서 읽거나 멈출 수 없다 · **열림**

**무엇을.** 다른 노드에서 도는 백그라운드 명령의 출력을 읽고 멈출 수단을 둔다 — 종료는 노드 사이의 신호 SPI 로(서브에이전트의
`TaskStopSignal` 같은 것), 출력은 공유 저장소로 보내거나 그 노드에 물어서.

**왜.** EE-7 은 작업 목록의 **메타데이터**만 저장소(`BackgroundBashStore`)로 갈랐다. 프로세스 · 취소 신호 · 출력 버퍼는
명령을 띄운 노드의 메모리에 있다. 그래서 세션이 다른 노드에서 다시 열리면 `BashOutput` 과 `KillShell` 은 "다른 노드에서 도는
작업" 이라고 답할 뿐이다 — 모델은 명령이 돈다는 것만 알고 결과를 읽지도 멈추지도 못한다. 그 명령은 상한에 끝난다. 공유
저장소를 꽂지 않은 배포(기본 in-memory)에서는 그 보고조차 없이 `Shell not found` 다. 출력을 저장소에 넣지 않은 이유는
스트림당 최대 1MB 이고 한 번 읽기 커서가 원자적 "가져가기" 를 요구하기 때문이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BackgroundBashManager.java` 의 `find` · `kill`(`ELSEWHERE`
분기), `BackgroundBashStore.java`(2026-10-03). 선례: `at.aimon.core.subagent` 의 `BackgroundTaskStore` + `TaskStopSignal`.

**언제 다시 볼까.** 세션이 노드를 옮겨 다니는 배포에서 백그라운드 `Bash` 를 쓸 때.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` §3.4 · §8.

## EE-54 — 포그라운드 `Bash` 는 여전히 스레드 인터럽트에 기댄다 · **닫힘** *(2026-10-05)*

**무엇을.** 포그라운드 `Bash` 의 중단도 셸의 취소 신호(`ExecutionOptions.getCancellation()`)로 보낸다.

**왜.** EE-13 이 들인 취소 신호를 싣는 호출자는 백그라운드 `Bash` 뿐이다. 포그라운드 경로는 전처럼
`InterruptBehavior.THREAD_INTERRUPT` — 코디네이터가 도구 스레드를 인터럽트하고 셸이 그 인터럽트에 반응해 프로세스를
죽인다 — 에 기댄다. `LocalShell` 은 반응한다. 원격 셸의 블로킹 호출은 인터럽트에 반응한다는 보장이 없고, 반응해도 원격
명령은 계속 돈다. 그 셸에서는 사용자가 턴을 중단해도 명령이 남는다. 계약은 이미 포그라운드에도 실을 수 있게 적혀 있다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BashTool.java` 의 `foregroundOptions` 와
`getInterruptBehavior`(2026-10-03), 실행 단위 신호와 잇는 자리는 `at.aimon.core.agent.tool.InterruptAccess`.

**언제 다시 볼까.** 인터럽트에 반응하지 않는 셸(샌드박스)을 붙일 때.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` §3.1 · §8.

### 닫힘 (2026-10-05)

`BashTool` 은 포그라운드 호출마다 `ShellCancellationSource` 를 만들고, 실행의 `CancellationSignal`
(`InterruptAccess.signalOf(context)`)에 `onCancel(stop::cancel)` 을 건 뒤 그 토큰을 `ExecutionOptions` 에 싣는다. 리스너는
`shell.execute` 직전에 걸고 `finally` 에서 뗀다 — 실행의 신호는 명령보다 오래 살기 때문이다. `ShellCancelledException` 은 스레드
인터럽트와 **같은 결과**(`Bash command interrupted: <reason>`)로 돌려준다. 백그라운드 경로는 그대로다 — 그 신호는 실행의 것이
아니라 작업의 것이다.

착수하기 전에 확인한 것 (규칙 다섯).

1. **새 배관이 필요 없었다.** 실행의 신호는 이미 세 실행기(`OrcaAgentExecutor` · `DefaultSubagentExecutor` · `RoutineExecutor`)가
   도구 컨텍스트에 싣고 있고, `CancellationSignal.onCancel` 의 `Registration` javadoc 이 바로 이 쓰임(오래 사는 신호 위의 짧은
   리스너)을 적어 두었다. 공개 SPI 는 넓어지지 않았다.
2. **`getInterruptBehavior` 는 `THREAD_INTERRUPT` 그대로다.** 그 값은 이 도구를 병렬 워커 풀 밖에 두고
   (`DefaultParallelToolDispatcher`, [`interrupt-open-items.md`](interrupt-open-items.md) 4번의 전제), 취소를 모르는 셸을 깨우는
   유일한 수단이기도 하다. 설계 §3.1 도 포그라운드의 인터럽트 경로는 "그대로다" 라고 적는다. 그래서 바꾸지 않고 **나란히** 보낸다.

착수해 보니 달라진 것.

1. **`LocalShell` 의 내부 경로가 바뀌었다.** 코디네이터가 스레드를 인터럽트하기 전에 신호를 먼저 발화하므로, 보통의 포그라운드
   명령은 이제 `InterruptedException` 이 아니라 취소 리스너로 끝난다. 보이는 결과는 같다 — 두 순서를 20번 돌려 문구가 같고
   도구가 돌아올 때 인터럽트 플래그가 서 있음을 확인했다.
2. **`requestInterrupt` 가 이제 200ms 쯤 막힐 수 있다.** 종료가 인터럽트를 **요청한 스레드**에서 돈다. SIGTERM 을 무시하는
   명령에서 200~210ms, 보통 명령에서 0~1ms 를 쟀다. `ShellCancellationSource.cancel()` 의 javadoc 이 이미 받아들인 값이지만
   포그라운드 인터럽트에는 새것이고, 부모 → 자식 취소 사슬에서는 차례로 쌓인다.
3. **이미 발화한 신호에서는 명령이 시작되지 않는다.** 전에는 `LocalShell` 이 프로세스를 띄우고 곧바로 죽였다. 문구는 같다.
4. **항목의 "원격 셸" 은 그 셸이 하는 만큼만 나아진다.** 셸이 `CANCELLATION` 을 선언하고 구현해야 한다. 이 변경은 신호를
   **전달**할 뿐이다.

**닫지 않은 것.** 포그라운드로 `VirtualShell.execute` 를 부르면서 취소를 싣지 않는 호출자가 main 에 하나 더 있다 — 훅의 셸
액션이다(EE-80).

테스트(`BashToolInterruptTest`, 앞의 셋은 고치기 전 코드에서 실패했다): `interruptReachesAShellThatIgnoresThreadInterrupts`(스레드
인터럽트를 무시하는 가짜 셸 — 전에는 3초 timeout), `alreadyTrippedSignalArrivesCancelled`, `listenerDoesNotOutliveTheCommand`,
`localShellInterruptOutcomeIsUnchanged`(실제 `LocalShell`, pid 가 죽었는지 확인 — 전후 모두 통과). 설계 문서는 동결된 본문 대신
머리말에 "덧붙임 (2026-10-05, EE-54)" 을 달았고, 살아 있는 명세(옛 판 `execution-environment.md` §5.3 · §13, 지금은 [`../design/tool/shell-contract.md`](../design/tool/shell-contract.md) §4 ·
[`../design/tool/execution-environment.md`](../design/tool/execution-environment.md) §14)를 고쳤다.

## EE-55 — `LocalShell` 의 트리 종료는 스냅숏 뒤에 태어난 손자를 놓친다 · **열림**

**무엇을.** 명령을 프로세스 그룹으로 띄우고 그룹째 죽인다(`setsid` + `kill(-pgid)`), 또는 죽인 뒤 자손을 다시 훑는다.

**왜.** `destroyForciblyQuietly` 는 자손을 한 번 스냅숏해서 죽인다. 스냅숏 뒤에 태어난 손자는 열거되지 않아 남는다 —
Javadoc 이 전부터 적어 둔 한계다. 전에는 timeout 과 인터럽트 때만 드러났는데, `KillShell` 과 스택 종료가 같은 코드를 타게
되어 **모델이 "멈췄다" 는 답을 받은 뒤에도 프로세스가 남는** 경우가 생겼다. 스냅숏에 든 프로세스는 이제 확실히 죽는다 —
PR #205 의 리뷰 뒤로 유예가 끝났을 때 살아 있는 핸들은 부모의 생사와 상관없이 하나하나 SIGKILL 한다(전에는 부모가 유예를
넘겼을 때만 올렸으므로 SIGTERM 을 무시하는 자식이 남았다). 남은 틈은 스냅숏 뒤에 태어났거나 트리를 벗어난(`nohup` ·
`setsid` · 이중 fork) 프로세스뿐이다. `KillShell` 의 답("the command and the processes it was running were terminated")도
그만큼만 말한다. 프로세스 그룹은 플랫폼에 따라 다르고 `ProcessBuilder` 로는 닿지 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/shell/impl/local/LocalShell.java` 의 `destroyForciblyQuietly` ·
`snapshotDescendants`(2026-10-03).

**언제 다시 볼까.** `KillShell` 뒤에 포트나 파일을 쥔 프로세스가 남았다는 보고가 있을 때.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` §2-2 · §6 · §8.

> **2026-10-05 — 좁혔다. 닫지 않았다.** 유예가 끝날 때 살아 있는 부모와 스냅숏의 살아 있는 핸들에서 자손을 **한 번 더** 열거해
> 늘어난 집합을 SIGKILL 한다(`13effde0`). 유예 중에 태어난 프로세스(TERM 트랩이 fork 한 것, 살아남은 자식 아래에서 태어난 것)가
> 함께 죽는다 — 고치기 전 실패하던 테스트 셋이 통과한다.
>
> **이 항목의 문장 하나가 틀렸다 (규칙 둘).** `nohup` · `setsid` 는 그것만으로 트리를 벗어나지 않는다. `descendants()` 는 부모
> pid 로 걷고, macOS 에서 `nohup sleep` 과 `setsid()` 한 자식은 부모가 사는 동안 열거됐다. 빠진 것은 pid 1 로 재부모된
> `(sleep &)` 뿐이다(Linux 는 돌려 보지 않았다).
>
> **여전히 빠져나가는 것.** (1) 부모가 이미 죽은 프로세스 — 이중 fork, `( cmd & )`, 데몬. (2) 마지막 열거와 kill 사이의 fork.
> TERM 을 무시하며 계속 fork 하는 명령으로 재면 100회 중 2(50ms 간격) ~ 11(1ms)회 남는다(고치기 전 20/20). 그래서 연속 fork 는
> 테스트가 고정하지 않는다. 여러 번 도는 고정점 루프는 재 보니 더 나빴다(열거 사이에 테이블을 더 읽을 뿐이다). 프로세스 그룹은
> 쓰지 않았다 — macOS 에 `setsid` 가 없고 모든 명령의 실행 방식이 바뀐다. `KillShell` 의 답과 도구 설명은 이제 분리된
> 프로세스가 남을 수 있다고 말한다.

## EE-56 — 부트스트랩을 거치지 않는 조립은 작업 목록과 바인딩을 스스로 챙겨야 한다 · **열림**

**무엇을.** `OrcaAgentRuntimeManager` 나 `OrcaAgentRuntimeFactory` 를 직접 쓰는 조립에서도 백그라운드 작업 목록이 런타임보다
오래 살고 런타임 소멸이 제공자에 통지되게 할지 정한다 — 팩토리에 매니저를 받는 자리를 두거나, 런타임이 스스로 바인딩하게
하거나, 문서로 남기거나.

**왜.** EE-7 의 배선은 부트스트랩(`StackAgentRuntimeProvisioner`)에 있다. 코어만 쓰는 조립의 기본 도구 제공자는 인자 없는
`OrcaBashToolProvider()` 이고, 이것은 전처럼 **도구 레지스트리마다** `BackgroundBashManager` 를 만든다 — 런타임을 다시 만들면
옛 task id 를 잃는다. 매니저를 직접 나눠 쓰게 하는 조립은 도구 컨텍스트에 `AGENT_RUNTIME_ID` 를 실어야 한다 — 없으면
작업에 소유자가 없고, 같은 처지의 모든 호출자가 그 작업을 보고 멈춘다(Orca 실행기는 싣는다). `bindRuntime` 도 어셈블리가 부르는 것이므로 그 조립은 직접 불러야 한다. 런타임이 스스로 바인딩하게
하지 않은 이유는 부트스트랩이 런타임을 만들기 **전에** 슬롯이 필요하고(제어 저장소), "런타임은 아무것도 닫지 않는다" 는
원칙(`execution-environment.md` §4)에 예외가 하나 더 생기기 때문이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/OrcaAgentRuntimeFactory.java` 의
`defaultToolProviders`, `agent/impl/orca/tool/OrcaBashToolProvider.java`(2026-10-03).

**언제 다시 볼까.** 부트스트랩 없이 여러 런타임을 만들고 없애는 임베더가 생길 때.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` §3.3 · §3.4 · §8.

## EE-57 — `BackgroundBashStore` 에는 레코드를 열거하거나 만료시킬 수단이 없다 · **열림**

**무엇을.** 저장소 SPI 에 만료된 레코드를 치우는 길을 둔다 — `removeExpired(Instant)` 같은 메서드, 또는 구현이 TTL 로
스스로 치운다는 계약.

**왜.** SPI 는 `putIfAbsent` · `find` · `settle` · `remove` 넷이다. 레코드가 지워지는 경로는 둘뿐이다 — 그 작업을 띄운 노드가
보존 기간 뒤에 치우거나, 누군가 그 task id 를 `expiresAt` 뒤에 **조회**하거나. 노드가 죽으면 첫째는 없고, 아무도 조회하지
않으면 둘째도 없다. in-memory 기본값에서는 프로세스와 함께 사라지므로 문제가 없지만, 영속 저장소에서는 그 행이 영영
쌓인다. 메서드를 나중에 더하면 SPI 변경이다 — 멀티 인스턴스 원칙이 피하려는 것이다. 지금 넣지 않은 이유는 소비자(영속
구현)가 없어 모양을 추측해야 하기 때문이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BackgroundBashStore.java`,
`BackgroundBashManager.java` 의 `sweepFinished` 와 `find` 의 만료 분기(2026-10-03).

**언제 다시 볼까.** `BackgroundBashStore` 의 영속 구현을 처음 만들 때.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` 의 설계 리뷰 · §10.3.

## EE-58 — 백그라운드 작업의 가시 범위가 런타임이라 다른 세션의 명령을 멈출 수 있다 · **닫힘** *(2026-10-04)*

**무엇을.** 백그라운드 작업을 읽고 멈출 수 있는 범위를 런타임으로 둘지 세션으로 좁힐지 정한다. 좁힌다면 세션이 없는
실행(포크 · 루틴 · rewake 리플레이)이 띄운 작업의 주인을 정한다.

**왜.** 작업은 시작한 실행의 `AGENT_RUNTIME_ID` 만 소유자로 기록한다. 전에도 같은 런타임의 어느 세션이든 task id 를 알면
출력을 읽을 수 있었다 — 그 범위를 그대로 유지했다. 그런데 `KillShell` 이 그 범위를 **파괴적**으로 만들었다: 한 테넌트
런타임 안의 다른 사용자가 32비트 id 를 알면(또는 맞히면) 남의 명령을 멈춘다. `TaskStop` 은 같은 이유로
`ScopedSubagentTaskController` 로 좁힌다. 세션으로 좁히면 포크가 띄운 작업을 부모 세션이 읽지 못하게 되는 쪽의 문제가
생기므로(`INVOKING_SESSION_ID` 로 이을지) 한 줄로 끝나지 않는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BackgroundBashManager.java` 의 `find`(소유자 비교),
`BashTool.executeInBackground` 의 소유자 기록, `BackgroundBashRecord.ownerRuntimeId`(2026-10-03).

**언제 다시 볼까.** 한 런타임을 서로 신뢰하지 않는 여러 사용자가 나눠 쓰는 배포에서 Bash 를 켤 때.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` §9 Q4 · 설계 리뷰.

### 닫힘 (2026-10-04)

세션으로 좁혔다. 작업의 소유자는 런타임 하나가 아니라 **(런타임, 세션 또는 실행)** 이고(`BackgroundTaskOwner`), `find` 와
`kill` 은 호출자의 소유자가 작업의 소유자와 **전부 같을 때만** 찾는다. 다르면 `NOT_FOUND` — 없는 id 와 글자까지 같은
응답이다.

소유자는 작업을 띄운 호출의 `ToolContext` 에서 한 곳(`BackgroundTaskOwner.of(context)`)이 정한다:

1. `SESSION_ID` 가 있으면 그 세션 — 세션의 턴.
2. 없고 `INVOKING_SESSION_ID` 가 있으면 호출한 세션 — 포크. 부모 세션이 포크의 작업을 읽고 멈추고, 그 반대도 된다. 같은
   세션의 형제 포크끼리도 보인다.
3. 둘 다 없고 `EXECUTION_ID` 가 있으면 그 실행 — 스케줄 루틴, 호출자 없는 포크. 발화가 끝나면 아무도 그 작업에 닿지
   못하고, 작업은 환경의 상한과 `TeardownPhase.BACKGROUND_COMMANDS` 로 끝난다(→ EE-67).
4. 아무 것도 없으면 런타임만 — Orca 밖 임베딩과 단위 테스트의 전 동작.

`SideEffectApprovalGate.scopeKeyOf` 가 이미 쓰던 순서("자기 세션, 없으면 호출한 세션")와 같다. rewake 리플레이는 도구를
실행하지 않으므로 작업을 띄우지 않는다.

- **스키마.** `BackgroundBashRecord` 에 `ownerSessionId` · `ownerExecutionId`(선택값)가 더해졌고 `owner()` 가 셋을 조립한다.
  세션과 실행 id 가 함께 들어온 레코드는 던지지 않고 세션 소유로 읽는다. `BackgroundBashStore` 의 메서드는 그대로이고 계약
  문장이 하나 늘었다 — 저장소는 소유 필드 셋을 그대로 돌려줘야 하고, 하나라도 잃으면 그 작업은 누구에게도 보이지 않는다.
- **다른 노드.** `find` 는 저장소 레코드의 소유자를 `ELSEWHERE` 판정 **전에** 비교한다. 같은 세션이 다른 노드에서 다시
  열리면 "다른 노드에서 도는 작업" 을 듣고, 다른 세션은 어느 노드에서든 "없음" 을 듣는다.
- **옛 레코드.** 범위 필드가 없는 레코드는 "런타임만" 으로 읽혀 세션을 가진 호출자와 일치하지 않는다 → "없음". 레코드
  수명이 보존 기간(기본 24시간) 안이라 이관 절차를 두지 않았다. 업그레이드 시점에 돌던 백그라운드 명령은 상한까지 돈다.
- **옛 오버로드를 남기지 않았다.** `start` · `find` · `kill` 의 `AgentRuntimeId` 인자는 `BackgroundTaskOwner` 로 바뀌었다.
  런타임만 받는 오버로드가 곧 닫으려는 구멍이기 때문이다.

착수해 보니 항목의 서술과 달랐던 것.

1. **"`TaskStop` 은 같은 이유로 `ScopedSubagentTaskController` 로 좁힌다" 는 선례가 아니다 — 그 범위 키는 세션이 아니라
   `AgentRuntimeId` 다.** 즉 `TaskStop` 은 이 항목이 닫으려는 것과 **같은 넓이**(런타임)로 좁혀져 있다. 따를 수 있었던 것은
   키가 아니라 형태(범위 밖은 "없음" 과 같은 답, 동작 전에 인가)였다. 키의 선례는 `SideEffectApprovalGate.scopeKeyOf`
   에서 가져왔다. 백그라운드 서브에이전트 작업(`Task` · `AgentOutput` · `TaskStop`)의 가시 범위는 여전히 런타임이다 — 이
   변경이 건드리지 않았고, 같은 질문이 그쪽에 그대로 남아 있다.
2. **"세션으로 좁히면 포크가 띄운 작업을 부모 세션이 읽지 못하게 된다" 는 `INVOKING_SESSION_ID` 로 풀렸지만, 그 키의
   javadoc 은 "상태 분할 키로 쓰지 말라" 고 적는다.** 이유가 "포크의 상태가 부모와 합쳐진다" 인데, 여기서는 그 합쳐짐이
   요구 사항이다. 인가 질문("이 실행은 어느 세션을 대신하는가")이라는 그 키의 본래 용도에 해당한다고 읽었다.

남긴 것: 호출자 없는 포크의 작업(→ EE-67), 다른 노드의 작업은 여전히 읽거나 멈출 수 없다(→ EE-53), 저장소에 열거 · 만료가
없다(→ EE-57), id 추측의 시간 차는 다루지 않았다(범위 밖 요청은 저장소 조회 뒤 같은 문구로 답한다).

테스트: `BackgroundTaskOwnerTest`(네 규칙, 포크 = 부모, 둘 다 있으면 세션), `BackgroundBashManagerTest` 의 "Session scope"
(같은 런타임 · 다른 세션은 찾지도 멈추지도 못한다 — **취소 신호가 걸리지 않았다**, 포크 ↔ 부모, 루틴 발화끼리 격리, 다른
노드, 옛 레코드), `BackgroundBashStoreContractTest.ownershipFieldsRoundTrip`(왕복과 `settle` 뒤), `BashOutputToolTest` ·
`KillShellToolTest`(다른 세션의 응답이 없는 id 의 응답과 글자까지 같다, 다른 노드의 레코드도 다른 세션에는 "없음"),
`IsolationBoundaryIntegrationTest`(한 런타임의 두 세션 / 포크가 띄운 명령을 부모 턴이 멈춘다).

설계: [`../design/tool/background-commands.md`](../design/tool/background-commands.md) §8 (옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md`).

## EE-59 — aimon-sandbox 가 취소 · 상한 · 바인딩을 구현해야 한다 · **닫힘** *(2026-10-04)*

**무엇을.** aimon-sandbox 의 셸과 제공자를 EE-13 · EE-7 의 계약에 맞춘다 — 셸이 `ShellFeature.CANCELLATION` 을 선언하고 원격
명령 종료와 `ShellCancelledException` 을 구현한다, 환경이 `backgroundCommandTimeout()` 을 돌려준다, 런타임별 자원을 쥔다면
`bindRuntime` 을 구현한다. 그리고 그쪽 문서 · 예제가 `ExecutionEnvironmentSpec.factory` 를 쓰는지 확인해 `provider` 또는
`shared` 로 옮긴다.

**왜.** 새 SPI 는 모두 기본 메서드이거나 옵션의 새 필드라 **그대로 두어도 컴파일된다.** 예외는 `ShellFeature` 를 `default`
없이 `switch` 하는 코드와 `factory` 를 부르는 코드다. 그런데 그대로 두면 EE-13 이 풀려던 문제가 샌드박스에서는 풀리지
않는다 — 샌드박스의 백그라운드 명령은 `KillShell` 이 오류로 답하고, 도는 명령은 전처럼 슬롯을 하루 동안 깨워 둔다. 코어는
이제 환경이 돌려준 상한을 **쓰지만** 돌려주는 것은 그쪽의 일이다. 바인딩 계약의 요점은 "핸들이 닫혀도 도는 명령은 멈추지
않는다" 이고, 이것을 어기면 `TeardownPhase.BACKGROUND_COMMANDS` 가 이미 사라진 셸에 신호를 건다. 명세 §13 의 계약 표에 세
행이 더해졌으므로 그쪽 설계 문서 §7 도 따라와야 한다.

**격리 경계 묶음(EE-49 · EE-51 · EE-58)이 더한 것** *(2026-10-04 추가)*. 환경 제공자 SPI(`ExecutionEnvironment` ·
`VirtualShell`)는 그 변경에서 바뀌지 않았다. 따라와야 하는 것은 둘이다. (1) 샌드박스가 `BackgroundBashStore` 를 구현하거나
레코드를 직렬화한다면 `BackgroundBashRecord` 의 새 필드 둘(`ownerSessionId` · `ownerExecutionId`)을 **그대로 저장하고
돌려줘야** 한다 — 하나라도 잃으면 그 작업은 주인을 포함해 누구에게도 보이지 않는다. `BackgroundBashManager.start` · `find`
· `kill` 을 직접 부른다면 소유자 인자가 `BackgroundTaskOwner` 다. (2) **행동이 달라져 그쪽 문서에 적을 값**: 샌드박스의
`shell()` 이나 `execute` 가 `ExecutionEnvironmentUnavailableException` 을 던지는 순간, 그 실행에서 `preTool` 셸 가드가 걸린
도구 호출은 전부 사유와 함께 **막힌다**(전에는 통과했다). 환경이 일시적으로 사용 불가인 동안 "가드 걸린 도구가 전부 실패"
로 보인다는 뜻이다 — 관찰 용도의 훅이라면 `failOpen: true` 를 권하는 문장이 그쪽 가이드에 있어야 한다. 이 덧붙임도 아래와
같이 추론이다.

**EE-70 이 더한 것** *(2026-10-04 추가)*. 같은 문장이 `onStart` 에도 선다: 포크의 환경 제공자가 실패한 실행에서 스킬
frontmatter 의 `onStart` 셸 가드는 **그 포크를 시작하지 않는다**(전에는 포크가 그대로 돌았다). 샌드박스가 일시적으로 사용
불가인 동안 `onStart` 가드가 있는 스킬은 전부 `Skill fork failed … OnStart …` 로 끝난다. `hooks.json` 의 `onStart` 는 호스트
셸에서 돌므로 샌드박스의 가용성과 무관하다. 추론이다.

**이 항목은 추론이다.** 구현할 때 aimon-sandbox 의 체크아웃이 없었다. 위 목록은 코어의 SPI 에서 끌어낸 것이고 그쪽 소스로
확인한 것이 아니다(규칙 둘). `factory` 를 없앤 결정(설계 Q1)도 그쪽이 그것을 쓰는지 모르는 채 내렸다 — 쓴다면 0.x 정책상
허용되는 깨짐이지만, 릴리스 전에 확인할 값이다.

**어디.** 외부 저장소. 코어 쪽 계약은 `modules/aimon-core/src/main/java/at/aimon/core/shell/VirtualShell.java`(취소 절),
`environment/ExecutionEnvironment.java` · `ExecutionEnvironmentProvider.java` · `RuntimeBinding.java`,
[`../design/tool/execution-environment.md`](../design/tool/execution-environment.md) §14.

**언제 다시 볼까.** 이 변경이 들어간 코어를 aimon-sandbox 가 처음 의존할 때 — EE-1 과 같은 시점이다.

출처: 옛 `execution-environment-ee13-ee7-background-lifecycle.md` §8 · §9 Q1 · Q5.

### 닫힘 (2026-10-04)

aimon-sandbox PR #6(머지 `2b70370`)이 그쪽 저장소에서 닫았다 — 코어 main `61604b4`(PR #204~#208)를 `~/.m2` 의
`0.3.1-SNAPSHOT` 으로 놓고 빌드했다. 설계와 그쪽 계약 표는 aimon-sandbox 의 `docs/design/workspace-sandbox-core-031.md` 와
`docs/design/workspace-sandbox.md` §7 · §15 · §20 에 있다.

- **취소.** `SandboxShell` 이 `ShellFeature.CANCELLATION` 을 선언하고 포그라운드 · 백그라운드 모두 신호를 지킨다. 이미
  걸린 신호는 아무것도 프로비저닝하지 않고, 프로비저닝이나 셸 락을 기다리는 동안 걸린 신호는 명령을 시작하지 않으며,
  실행 중에 걸린 신호는 기존 `RunningCommand.kill()`(OpenSandbox `DELETE /command`)
  로 exec 의 프로세스 그룹을 끝내고 그때까지의 출력과 함께 `ShellCancelledException` 을 낸다. 취소 뒤에 인터럽트가 와도
  `ShellCancelledException` 이다 — 그래서 `BackgroundBashManager.close()` 의 "취소 후 5초 뒤 인터럽트" 에서도 작업은 `KILLED`
  로 남는다(PR #6 리뷰에서 고쳤다).
- **상한.** `SandboxProfile.backgroundCommandTimeout`(기본 `backgroundHeartbeatLimit`, 1시간)을 환경이
  `backgroundCommandTimeout()` 으로 돌려준다. 전에는 다른 활동이 슬롯을 깨워 두는 동안 24시간까지 돌 수 있었다 — 그쪽의
  관찰 가능한 동작 변경이며 CHANGELOG 에 있다.
- **바인딩.** 제공자가 런타임별 자원을 쥐지 않으므로 `bindRuntime` 을 재정의하지 않는다(`RuntimeBinding.NONE`). 이유와 닫는
  순서는 그쪽 javadoc · README · 설계 §7 에 있고 테스트가 계약을 고정한다.
- **fail-closed 안내.** 샌드박스가 사용 불가일 때 `preTool` 셸 가드가 걸린 도구 호출과 `onStart` 가드가 있는 스킬 포크가
  막힌다는 것, 관찰 용도 훅에는 `failOpen: true` 를 권한다는 것이 그쪽 README 에 있다.

**근거가 달랐던 점(규칙 둘).** 이 항목은 그쪽 체크아웃 없이 코어 SPI 에서 끌어낸 추론이었고, 여럿이 틀렸다.

- "도는 명령이 슬롯을 하루 동안 깨워 둔다" — **틀렸다.** keep-awake 는 그쪽 3단계부터 `backgroundHeartbeatLimit`(1시간)으로
  막혀 있었다. 없던 것은 명령과 코어 작업 기록의 끝이었고, 상한이 그것을 준다.
- "원격 명령 종료를 구현한다" — **이미 있었다.** `RunningCommand.kill()` 은 그쪽 프로바이더 SPI 에서 필수다. 빠져 있던 것은
  셸이 `CANCELLATION` 을 선언하고 신호를 지키며 결과를 분류하는 일이었다.
- "런타임별 자원을 쥔다면 `bindRuntime`" — 쥐지 않는다(그쪽 `src/main` 에 런타임 id 로 키를 잡은 상태가 없다).
- "`factory` 를 쓰는지 확인" — 쓰는 곳이 없다(코드 · 테스트 · 문서). 그쪽은 `aimon-core` 에만 의존하고 `aimon-bootstrap` 에는 의존하지 않는다.
  설계 Q1(`factory` 를 deprecated 없이 없앤 결정)은 그쪽을 깨지 않았다.
- `default` 없는 `ShellFeature` switch, `BackgroundBashRecord` 의 소유자 필드 보존 — 해당하는 코드가 없다.

남긴 것(그쪽에서 결정 대기): 취소는 exec 의 **프로세스 그룹**까지만 닿는다 — 그룹을 떠난 작업(`setsid` · `set -m`)은 샌드박스가
사라질 때까지 남는다. 나중에 태어난 손자는 그룹에 속하므로 잡힌다는 점에서 `LocalShell` 의 한계(EE-55)와 모양이 다르다.

## EE-60 — `UserLocale.timeZone` 은 공급 경로도 소비자도 없다 · **닫힘** *(2026-10-05)*

**무엇을.** 시간대를 프롬프트(또는 다른 소비자)에 실을지 정하고, 싣는다면 값의 출처를 정한다 — 에이전트 정의, 스타터
속성, `Principal` 별. 싣지 않기로 하면 값과 그 배관을 지운다.

**왜.** 값은 언제나 JVM 기본 시간대다 — 만드는 곳이 `UserLocale.createDefault()` 둘뿐이고(`OrcaAgentRuntimeFactory.assemble`,
CLI `AgentSetupFactory` 의 리로드 훅) 설정으로 줄 길이 없다. 그리고 읽는 곳이 없다: `getTimeZone()` 호출은 단위 테스트뿐이다.
모델이 받는 날짜는 사용자 컨텍스트의 `current-date` 하나이고 그것은 `Instant` 의 UTC ISO-8601 문자열이다
(`UserContextMessageBuilder`). 그래서 서울의 사용자가 오전 8시에 "오늘" 을 물으면 모델은 UTC 의 전날 23시를 받는다. 한편
값은 훅 컨텍스트 열셋, 도구 컨텍스트, 압축 요청, 서브에이전트 실행 컨텍스트를 지나 main 47개 파일의 시그니처에 실려 있다 —
아무도 읽지 않는 값의 유지 비용이다. 다중 사용자 서버에서는 이름과 달리 "사용자의" 값도 아니다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/base/UserLocale.java`,
`agent/impl/orca/OrcaAgentRuntimeFactory.java` 914행 · `modules/aimon-cli/src/main/java/at/aimon/cli/factory/AgentSetupFactory.java`
1044행(2026-10-03), `agent/prompt/UserContextMessageBuilder.java`. 지금의 동작을 고정한 테스트는
`OrcaAgentExecutorUserLocaleTest.promptDoesNotDependOnTheTimeZone` 이다 — 시간대를 싣기로 하면 이 테스트를 고친다.

**언제 다시 볼까.** 날짜 · 시각을 사용자의 시간대로 말해야 한다는 요구가 처음 나올 때, 또는 다음 공개 SPI 정리 때.

출처: 옛 `execution-environment-ee14-user-locale.md` §2.3 · §10 Q1.

> **2026-10-05 — 이 항목의 전제 하나가 출하되는 스택에서는 성립하지 않는다 (EE-78).** 위 "왜" 는 *"모델이 받는 날짜는 사용자
> 컨텍스트의 `current-date` 하나"* 라고 적는다. 그 블록은 `AgentEnvironmentSnapshotProvider` 가 설정된 실행기에서만 주입되고,
> 부트스트랩 · CLI · 스타터는 그것을 설정하지 않는다. 그러니 시간대를 실을지 정하기 전에 **그 블록이 실리는가**가 먼저다.
> 결정문을 쓸 때 두 항목을 함께 본다(규칙 넷).

> **2026-10-05 (같은 날, EE-78 을 닫으며) — 그 블록은 없어졌다.** 프레임워크는 날짜를 프롬프트에 넣지 않기로 했고, 날짜가 필요한
> 배포는 자기 시간대로 계산한 값을 시스템 프롬프트 변수로 건넨다. 그래서 이 항목의 두 갈래 가운데 "시간대를 프롬프트에
> 싣는다" 쪽은 소비자가 사라졌고, 남은 질문은 하나다 — **읽는 곳이 없는 `UserLocale.timeZone` 과 그 배관(main 47개 파일의
> 시그니처)을 지울 것인가.** 위 "언제 다시 볼까" 의 "다음 공개 SPI 정리 때" 가 그 자리다.
> `OrcaAgentExecutorUserLocaleTest.promptDoesNotDependOnTheTimeZone` 은 이제 메시지가 사용자 입력 하나뿐임을 단언한다.

### 닫힘 (2026-10-05)

**결정 (2026-10-05, 메인테이너): 지운다.** 다시 세어 보니 `UserLocale` 의 필드는 `timeZone` 하나였고 main 소스에 읽는 곳이
없었다. 그래서 필드가 아니라 **타입과 그것만 나르던 배관 전부**를 지웠다(`ff0e6ff2`, 파일 237개).

- 없어진 공개 표면: `at.aimon.core.base.UserLocale`, `HookContext` 와 이벤트 컨텍스트 열셋 · 도구 · 압축 · 서브에이전트
  컨텍스트의 `getUserLocale()` / `userLocale(...)`, `ToolContextKeys.USER_LOCALE`, `CompactionGuard` 두 메서드와 `TaskTool` ·
  `WorkflowTool` · `CompactCommand` · `ReloadInvoker` · `SubagentBackedSkillForkExecutor` 생성자의 인자,
  `GraalJsWorkflowTool.Builder.userLocale`. 이관은 [`../migration/rename-maps.md`](../migration/rename-maps.md).
- 값은 세션 레코드 · 트랜스크립트 · 노드 간 프레임 어디에도 실린 적이 없다. 호환 처리는 없다.
- 값을 **본** 코드는 "없으면 기능을 끈다" 분기 다섯뿐이었다(`/compact` 등록 조건 둘, 스킬 포크 리졸버, 두 context engine).
  출하되는 두 조립은 언제나 값을 주었으므로 관측되는 차이는 없다.
- 항목의 "main 47개 파일" 은 손댄 수로는 64개다.

**저장소 밖.** aimon-sandbox 의 테스트가 `.userLocale(...)` 을 부르고 있으면 그 호출을 지워야 한다. 여기서는 확인할 수 없다.

## EE-61 — `SubagentExecutionEnvironment` 는 실행 환경이 아니다 · **닫힘** *(2026-10-05)*

**무엇을.** `SubagentExecutionEnvironment` 의 이름을 그것이 실제로 무엇인지 말하는 이름으로 바꿀지 정한다.

**왜.** 이 타입은 서브에이전트를 띄울 때 필요한 협력자 묶음(런타임 id, 레지스트리 셋, `UserLocale`, 기본 모델, 실행 속성,
부모 `ExecutionEnvironment` 와 제공자 …)인데 이름이 `ExecutionEnvironment` 를 통째로 포함한다. 한 클래스 안에
`SubagentExecutionEnvironment` 와 그것이 든 `getParentExecutionEnvironment()` 가 함께 나오고, 코드 주석은 둘 다 "the
environment" 라고 부른다(`DefaultSubagentExecutionManager`, `TaskTool`). `Environment` 가 사라진 뒤 남은 마지막 동음이의다.
관측 가능한 잘못은 아직 없다 — 타입이 달라 컴파일러가 섞이는 것을 막는다. 비용은 읽는 쪽에 있다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/subagent/SubagentExecutionEnvironment.java`(2026-10-03). 공개 SPI 다 —
`SubagentExecutionManager` 의 메서드 인자이고 `aimon-graaljs` 와 CLI 가 빌더를 부른다.

**언제 다시 볼까.** 서브에이전트 SPI 를 다음에 깨뜨릴 때.

출처: 옛 `execution-environment-ee14-user-locale.md` §3.4 · §10 Q7.

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 지금 개명한다.** `SubagentExecutionEnvironment` → `SubagentLaunchContext`(`82bcca30`, 파일 55개). 설계에
기록된 후보가 없어 이 이름을 골랐다 — 호출자가 서브에이전트를 띄우려고 매니저에 건네는 묶음이고, `SubagentExecutionContext`
(매니저가 실행기에 건네는 것)와 구분된다. 도구는 호출마다 하나를 만들고, 워크플로 러너만 틀로 하나를 쥐고 `toBuilder()` 로
실행별 · 단계별 인스턴스를 만든다. 접근자와 빌더 메서드 이름은 그대로다.

- **항목이 인용한 `getParentExecutionEnvironment()` 는 있었던 적이 없다 (규칙 둘).** 접근자는 `getExecutionEnvironment()` 이고
  이름은 그대로 두었다 — 진짜 `ExecutionEnvironment` 를 돌려준다.
- 매핑은 [`../migration/rename-maps.md`](../migration/rename-maps.md) 에 있다. 승인된 설계 기록의 본문은 옛 이름 그대로다.

## EE-62 — 지식 저장소 가이드의 런타임 예제에 실행 환경 제공자가 없다 · **닫힘** *(2026-10-05)*

**무엇을.** `opensearch-knowledge-store-guide.md` 의 `OrcaAgentRuntime.builder()` 예제에
`.executionEnvironmentProvider(…)` 를 넣거나, 그 예제가 일부만 보여 준다는 것을 적는다. 번역본
`opensearch-knowledge-store-guide.en.md` 도 함께 고친다.

**왜.** 예제는 `controlFileSystem` · `userLocale` · `knowledgeStore` 까지 채우지만 `executionEnvironmentProvider` 는 부르지 않는다.
빌더는 그것을 nullable 로 받고, 없으면 모든 실행이 사용 불가 환경을 받는다(`OrcaAgentRuntime.Builder.executionEnvironmentProvider`
Javadoc). 예제를 그대로 옮긴 사용자는 빌드는 되지만 셸 · 파일 도구가 실행마다 실패하는 런타임을 얻는다. 이 공백은 EE-14 가
아니라 실행 환경 도입 때부터 있던 것이다 — EE-14 는 같은 예제의 `.environment(…)` 를 `.userLocale(…)` 로 바꾸기만 했다.

**어디.** `docs/features/knowledge/opensearch-knowledge-store-guide.md` 264–275행, `.en.md` 269–279행(2026-10-03).

**언제 다시 볼까.** 지식 저장소 가이드를 다음에 고칠 때, 또는 기능 가이드의 런타임 조립 예제를 한꺼번에 점검할 때.

출처: PR #206 리뷰.

### 닫힘 (2026-10-05)

항목이 연 두 갈래("예제에 넣는다" · "일부만 보여 준다고 적는다") 가운데 앞쪽을 골랐고, 뒤쪽도 함께 적었다. 예제는 이제
`LocalExecutionEnvironmentProvider.builder().workspaceRoot(workspaceRoot).build()` 로 제공자를 만들어
`.executionEnvironmentProvider(environmentProvider)` 로 넘긴다. 예제 바로 아래 문단이 세 가지를 말한다 — 빌더가 그 값을
요구하지 않아 빠뜨려도 빌드된다는 것과 그때 무엇이 실패하는지, 런타임은 제공자를 닫지 않으니(`ownsExecutionEnvironmentProvider(true)`
가 아니면) 만든 쪽이 닫는다는 것, 나머지 조립은 `embedding-agent-in-application.md` 를 따른다는 것. 번역본
`opensearch-knowledge-store-guide.en.md` 도 같은 커밋에서 고쳤고 `source_commit` 은 이 수정 직전의 정본 커밋(`93a4909`)이다.
제목(`ExecutionContext에 KnowledgeStore 주입`)은 옛 타입 이름을 담고 있지만 앵커가 바뀌므로 이 항목에서는 두었다.

착수해 보니 항목의 서술과 달랐던 것.

1. **근거(규칙 둘)는 참이었다.** 예제의 빌더 호출에 `executionEnvironmentProvider` 가 없고, 빌더 Javadoc 이 그것을 nullable
   로 적으며, 없으면 `ExecutionEnvironments.resolveOrUnavailable` 이 `no ExecutionEnvironmentProvider is configured` 를 원인으로
   단 사용 불가 환경을 돌려준다. 줄 번호는 정본 264–275행, 번역본 269–279행 그대로였다.
2. **심각도(규칙 셋)는 적힌 대로였다 — 돌려서 확인했다.** 예제의 빌더 호출을 그대로(지식 저장소만 빼고) 옮긴 런타임으로 실제
   `OrcaAgentExecutor` 턴을 돌려 `Read` 를 부르게 하자, 도구 결과가 "Execution environment unavailable: no
   ExecutionEnvironmentProvider is configured" 였다. 빌드와 런타임 생성은 아무 경고 없이 통과한다. 이 확인은 일회성 프로브
   테스트로 했고 커밋하지 않았다 — 문서 예제를 컴파일하거나 실행하는 장치는 이 저장소에 없다.
3. **처방(규칙 다섯)에는 빠진 것이 하나 있었다.** 제공자를 예제에 넣으면 그 제공자를 **누가 닫는가**가 새로 생긴다.
   `LocalExecutionEnvironmentProvider` 는 `workspaceRoot` 모드에서 파일 시스템과 셸을 소유하는 `AutoCloseable` 이고, 런타임은
   기본값에서 그것을 닫지 않는다. 그래서 닫는 책임을 같은 문단에 적었다.

검증: `python3 scripts/check-doc-links.py`(깨진 링크 0), `python3 scripts/check-translation-structure.py`(32쌍 모두 구조 일치),
`python3 scripts/check-translation-staleness.py`(낡은 번역 0).

## EE-63 — 백그라운드 워크플로는 호출 컨텍스트의 스킬 훅을 물려받지 못한다 · **열림**

**무엇을.** 스킬 포크 안에서 시작한 백그라운드 워크플로(`Workflow` · `WorkflowJs` 의 `mode: background`)의 서브에이전트에
그 스킬의 훅을 잇는다 — 또는 지금의 처리(가드는 거절, 관찰은 손실)를 최종 답으로 확정한다.

**왜.** 백그라운드 모드는 호출 컨텍스트에서 아무 것도 물려받지 않는다. 에이전트 범위 러너의 `runInBackground(script,
runId)` 를 부르고, 그 러너의 기반 환경은 런타임을 조립할 때 **런타임 레지스트리로 한 번** 만들어진다. EE-49 가 스킬 훅을
런타임 레지스트리에서 뺐으므로 그 서브에이전트들은 스킬 훅을 볼 길이 없다. 그래서 지금은 (1) 가드 훅(`onStart` · `preTool` ·
`preCompact` · `permissionRequest` — `onStart` 는 EE-70 이 닫히며 되돌아왔다)이 활성이면 background 모드를 **거절**하고 — 훅을 선언한 FORK 스킬 안에서
백그라운드 워크플로를 쓰던 사용자에게는 기능 축소다 — (2) 관찰 전용 훅만 있으면 실행하되 그 하위 트리에서 발화하지
않는다(WARN). 뷰를 실어 보내는 것이 한 줄로 안 끝나는 이유는 셋이다: 러너 SPI 에 호출별 환경을 받는 자리가 없고,
`RunId` 가 요청 내용에서 나와 같은 요청이 진행 중이면 **다른 호출자의 실행에 합류**하므로 "누구의 스킬 훅" 인지 정할 수
없고, 실행이 스킬보다 오래 살아 스킬이 끝나면 어차피 층이 꺼진다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/workflow/WorkflowTool.java` 의 `runInBackground`,
`modules/aimon-graaljs/src/main/java/at/aimon/graaljs/workflow/GraalJsWorkflowTool.java` 의 `runBackground`,
`modules/aimon-core/src/main/java/at/aimon/core/tools/HookRegistryAccess.java`(판정과 거절 문구),
`agent/impl/orca/OrcaAgentRuntimeFactory.java` 의 에이전트 범위 `WorkflowRunners.create`(2026-10-04).

**같은 모양의 둘째 경로 — `ScheduleTask` (PR #207 리뷰).** 가드 스킬의 포크가 루틴을 예약하면 루틴은 나중에 런타임
레지스트리 위에서 발화해 스킬의 가드를 맞지 않는다. 같은 이유로 그 경우도 거절한다(`ScheduleTaskTool`,
`HookRegistryAccess.scheduleRefusal`). 이 항목을 풀 때 함께 풀린다 — 실행이 호출자의 뷰를 싣지 못하는 것이 같은 원인이다.

**언제 다시 볼까.** EE-30(백그라운드 워크플로가 호출자의 실행 환경을 잃는다)을 고칠 때 — 같은 러너, 같은 원인이라 함께
풀어야 한다. 또는 가드 스킬 안에서 백그라운드 워크플로가 필요하다는 요청이 올 때. 감사 훅을 가드만큼 무겁게 보는 배포가
생기면 관찰 전용도 거절로 바꾼다(판정 한 줄).

*(2026-10-18.)* 이 항목 자신의 트리거(EE-30 을 고칠 때)는 오지 않았다 — EE-30 은 열려 있다. 그러나 EE-30 의 트리거가
왔으므로(샌드박스 제공자가 붙었다, EE-30 의 2026-10-18 줄) 그 결정이 열리면 이 항목도 같은 자리에서 열린다. 같은 러너가
부모 환경도 스킬 훅의 뷰도 받지 못한다는 원인은 그대로다(`OrcaAgentRuntimeFactory.java` `:1162`, 2026-10-18).

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §3.1 · §8 · §9 Q8 · 설계 리뷰 1.

## EE-64 — 훅 실행기 수준 timeout 의 `FAIL_OPEN` 이 선언 가드의 fail-closed 를 우회한다 · **닫힘** *(2026-10-05)*

**무엇을.** 선언 셸 가드가 자기 timeout 을 지키지 못해 훅 실행기의 바깥 그물이 먼저 터지는 경우에도 막게 한다.

**왜.** EE-51 이 닫은 것은 **셸이 timeout 을 보고한** 경우다(`ShellTimeoutException` → `TIMEOUT` → 거부). 훅 실행기에는
그것과 별개의 timeout 이 있고(`HookExecutionPolicy.timeoutFor` = 선언 예산 + 5초 grace), `preTool` 기본 정책의
`TimeoutBehavior` 는 `FAIL_OPEN` 이다. 셸이 자기 timeout 을 지키지 않으면 — 취소를 구현하지 않은 원격 셸, 멈춘 I/O —
바깥 그물이 먼저 터지고 그 훅은 **통과**로 처리된다. 로컬 셸은 timeout 에 프로세스를 죽이므로 닿지 않지만, 샌드박스 셸의
동작은 그쪽 구현에 달렸다. 정책 기본값을 `FAIL_CLOSED` 로 바꾸면 프로그램으로 등록한 모든 훅의 동작이 바뀌므로 EE-51 의
범위 밖에 뒀다. **이 경로를 재현해 보지는 않았다** — 정책 기본값과 grace 는 설계 리뷰가 소스로 확인했고, "통과한다" 는 그
둘에서 끌어낸 것이다(규칙 셋).

**`onStart` 에도 같은 틈이 있다** *(2026-10-04 추가, EE-70)*. `onStart` 의 정책은 `continueOnExceptionAndNeverStop` 이라
프로그램으로 등록한 `OnStartHook` 이 **던지거나** 실행기 수준 timeout 이 터지면 성공으로 읽힌다 — 메인 턴도 포크도 그대로
시작한다. 선언 셸 훅은 닿지 않는다(던지는 실행기를 훅이 `EXECUTION_FAILED` 로 읽는다). EE-70 은 이 정책을 건드리지 않았다.
정책을 소스로 읽은 것이고 재현하지는 않았다(규칙 셋).

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/hook/execution/HookExecutionPolicy.java`,
`hook/DefaultHookExecutionManager.java` 의 기본 정책(2026-10-04).

**언제 다시 볼까.** 샌드박스 셸이 timeout 을 어떻게 지키는지 확인될 때(EE-59), 또는 `preTool` 정책 기본값을 다시 볼 때.
선언 훅에만 `FAIL_CLOSED` 를 거는 길(훅이 자기 timeout 동작을 선언한다)도 있다.

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §6 F5 · §9 Q4.

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 정책 기본값은 두고, 훅이 자기 timeout 동작을 선언한다.** `ExecutionHook#getTimeoutBehavior()` 가 생겼고
네 가드 이벤트의 선언 훅은 `FAIL_CLOSED` 를 선언한다(`9aa1f006`). 실행기의 바깥 그물이 먼저 터져도 막는다.

- **항목보다 넓었다 (규칙 셋 — 이번에는 돌렸다).** "선언 셸 훅은 닿지 않는다" 는 던지는 경우에만 참이었다. 바깥 timeout 으로는
  선언 `onStart` · `preCompact` · `permissionRequest` 가드와 MCP 가드도 통과하고 있었다(`DeclarativeGuardOuterTimeoutTest`
  9건 중 6건이 고치기 전에 실패).
- `failOpen` 훅은 `FAIL_OPEN` 을 선언하지 않고 **아무것도 선언하지 않는다** — `failOpen` 이 호스트가 설정한 더 엄격한 정책을
  풀지 못하게 하려는 것이다.
- 같은 선언이 이후 "아예 돌리지 못함" 까지 덮게 되었다(`b24f2356`): 풀이 포화되거나 닫혀 거절된 훅, 자기 `try` 밖에서 던진
  훅(예: matcher 술어). 후자는 모델이 닿을 수 있었다 — 깊게 중첩된 `$(` 가 `BashSubcommandPredicate.tokenize` 에서
  `StackOverflowError` 를 내고 `Bash(rm *)` 가드를 통과시켰다.

**의식적으로 둔 것 (테스트가 고정한다).** 아무것도 선언하지 않은 프로그램 등록 `PreToolHook` · `OnStartHook` 은 바깥 그물에
잘리거나 던져도 여전히 통과한다. `FAIL_CLOSED` 를 선언한 프로그램 훅은 이제 던지거나 거절되어도 막는다.

## EE-65 — `preTool` 의 `http` · `mcp` 액션은 실행기가 없으면 통과한다 · **닫힘** *(2026-10-05)*

**무엇을.** `preTool` 선언 훅의 `http` · `mcp` 액션에도 "판단하지 못한 가드는 막는다" 를 적용할지 정한다.

**왜.** EE-51 은 셸 액션만 다뤘다. `DeclarativePreToolHook` 은 `HttpAction` 인데 `HttpActionExecutor` 가 배선되지 않았으면
WARN 후 성공("degrading to success")이고 `McpToolAction` 도 같다. 정책 서버로 가드를 거는 배포에서 그 서버에 닿지 못할 때
어떻게 되는지는 각 실행기에 달렸다 — EE-51 과 같은 질문의 셸 아닌 판본이다. `failOpen` 키는 지금 셸 액션에만 읽히고 다른
액션에 쓰면 WARN 후 무시된다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/declarative/DeclarativePreToolHook.java` 의 `HttpAction` ·
`McpToolAction` 분기, `HttpActionExecutor.java`, `McpActionExecutor.java`(2026-10-04). **`DeclarativePreToolHook` 의 "실행기
미배선" 분기만 읽고 적었다** — 두 실행기가 호출 실패와 timeout 을 무엇으로 돌려주는지는 확인하지 않았다(규칙 둘). 착수할
때 먼저 볼 값이다.

**언제 다시 볼까.** `http` 또는 `mcp` 액션을 가드로 쓰는 배포가 생길 때.

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §8.

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 셸 가드와 같은 규칙.** `preTool` 의 `http` · `mcp` 액션은 판정을 받지 못하면 막고, `failOpen` 을 이 두
액션에서도 읽는다(`9573a048`).

- **실행기를 읽으니 미배선 분기만이 아니었다 (규칙 둘 — 항목이 착수할 때 먼저 보라고 한 값).** 두 실행기는 연결 실패,
  `InterruptedException`, non-2xx, 깨진 JSON, 모르는 `decision`, MCP 의 미등록 서버 · `isError` · 전송 예외를 **전부
  `HookResult.success()`** 로 돌려주고 있었다. Claude Code 철자 `{"decision":"block"}` 도 허용으로 읽혔다.
- 판정인 것: 읽을 수 있는 2xx / 오류 아닌 MCP 결과(`deny` 는 `failOpen` 이어도 막는다). 판정이 아닌 것: 연결 · 전송 실패,
  timeout, **모든 non-2xx**, 파싱되지 않는 JSON, 모르는 `decision`, 미배선.
- `http` · `mcp` 는 `preTool` · `postTool` 에만 있으므로 "가드 이벤트 전부" 는 `preTool` 이다. `postTool` 은 전처럼 WARN 후 진행한다.
- **in-tree 조립은 두 실행기를 배선한 적이 없었다 (규칙 여섯).** CLI 에서 이 핸들러들은 등록되고 한 번도 호출되지 않았다.
  CLI 는 이후 배선했다(`ceeafdc7` — `hooks.json` 과 스킬 프론트매터 둘 다, `mcp` 는 MCP 서버가 설정되어 있을 때만). 그때
  `HttpActionExecutor.createDefault()` 의 결함 둘도 고쳤다: 리다이렉트를 따라가며 env 템플릿 헤더를 다른 호스트로 보냈고(이제
  `Redirect.NEVER`), 응답 본문을 무제한으로 읽었다(이제 1 MiB).
- `mcp` 액션의 `timeout` 은 강제되지 않았다 — 이제 호출을 끝내고 `TIMEOUT` 으로 읽는다(`28b1e3bc`). 서버의 `requestTimeout`
  과는 작은 쪽이 이긴다.

- **리뷰가 이 결정 안에서 넷을 더 잡았다.** `hooks.json` 의 `deny` 핸들러에 `failOpen: true` 를 쓰면 "무시한다" 고 WARN 을 찍고는
  적용해서, matcher 가 던지거나 풀이 거절하면 그 deny 가 통과했다(`b8d8dd53`). Claude Code 형식의 거부
  (`hookSpecificOutput.permissionDecision: "deny"`, `continue: false`)는 **허용**으로 읽혔다 — 이제 `decision: "block"` 과 함께
  판정으로 읽고, 필드가 엇갈리면 엄격한 쪽이 이긴다(`95937b75`). `mcp` 호출이 `Error` 를 던지면 timeout 타이머가 풀리지 않아
  나중에 다른 일을 하는 풀 스레드를 인터럽트했다(`1c49d8cc`). `http` 액션의 `timeout` 은 헤더까지만 제한했다 — 이제 본문까지
  교환 전체를 제한하고 요청을 취소한다(`43302523`).
- **그 수정을 한 번 더 리뷰했더니 다섯이 더 나왔다 — 전부 Claude Code 철자를 읽게 한 그 커밋에서.** `updatedInput` 은 최상위에서만
  읽어 Claude Code 가 두는 자리(`hookSpecificOutput` 안)의 재작성을 버렸다. 거부 이유에 `decision: allow` 옆의 `reason` 이
  실렸다. 객체가 아닌 `hookSpecificOutput` 은 허용이 됐다. 그리고 그 철자들을 `mcp` 결과에서도 읽어, `continue` 라는 필드를 가진
  페이지네이션 응답이 거부가 됐다 — 이제 Claude Code 철자는 `http` 에서만 읽는다. `postTool` 의 `ask` 는 이미 돈 도구에 대한
  확인 문구를 모델에게 보냈다(`88dd5612`). **고친 것을 고칠 때도 같은 규칙이다**: 처방이 표면을 넓히면(읽는 필드가 늘었다) 넓어진
  표면 전체가 새 항목이다.

**남은 것.** EE-84(부트스트랩 · 스타터 미배선, HTTP 훅의 판단 항목들). `postTool` 에서 거부 응답이 오면 문서의 `feedback` 이
버려진다(`downgradeBlock`). CLI 테스트 스무 개 남짓이 개발자의 실제 `~/.aimon/hooks.json` 을 읽는다 — EE-72 로 그 파일이 기동을
멈추는 범위가 넓어졌으므로, 그런 파일을 둔 개발자 PC 에서는 CI 에서 통과하는 테스트가 실패할 수 있다.

## EE-66 — 가드 명령이 없어서 나는 exit 126/127 은 통과다 · **닫힘** *(2026-10-05)*

**무엇을.** 셸이 "명령을 찾지 못했다"(127) · "실행할 수 없다"(126)로 끝난 가드 훅을 "돌리지 못함" 으로 읽을지 정한다.

**왜.** EE-51 의 규칙은 **종료 코드가 없을 때**만 막는다. 샌드박스에 가드 스크립트가 없으면 셸은 127 을 종료 코드로
돌려주고, 기존 계약("0 · 2 가 아니면 스크립트 오작동 → 허용")이 그것을 통과시킨다. 사실상 "돌리지 못함" 인데 스크립트
자신이 127 을 낼 수도 있어 구별되지 않고, 계약을 바꾸면 exit 1 을 내는 기존 훅 전부에 영향이 간다. EE-50(훅 명령에
`${AIMON_SKILL_DIR}` 가 없다)이 이 경로를 실제로 밟게 만든다 — 스킬 디렉터리의 스크립트를 상대 경로로 부르는 가드는
워크스페이스에서 그 파일을 못 찾는다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/declarative/ShellHookOutcome.java` 의 종료 코드 계약,
`DeclarativePreToolHook` · `AbstractDeclarativeShellHook`(2026-10-04). 126/127 이 허용으로 읽히는 것은 테스트가 고정한다
(`DeclarativePreToolHookTest.execute_exitCodesOtherThanTwo_stillAllow`, `ShellActionRunnerTest`).

**언제 다시 볼까.** EE-50 을 고칠 때(스크립트 경로가 안정되면 127 의 의미가 좁아진다), 또는 샌드박스에서 가드 스크립트가
누락된 채 통과했다는 보고가 있을 때.

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §9 Q3.

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 가드 이벤트에서 exit 126 · 127 은 "돌리지 못함" 이고 `failOpen` 이 아닌 한 막는다.** 다른 0 아닌 코드는
그대로다 — exit 1 은 여전히 허용이다(`84802ba0`). 스크립트가 스스로 126 · 127 을 내도 막힌다. 그것은 받아들인 값이다.

- 러너는 코드를 관측한 대로 보고하고, 읽기를 바꾸는 것은 `ShellHookVerdicts.guard` 뿐이다. 관찰 이벤트는 기록만 한다.
- 막는 이유에는 셸의 stderr(명령줄을 인용한다)를 싣지 않는다.
- EE-50 이 닫힌 뒤로 127 은 스크립트 경로가 불안정해서가 아니라 이름이 틀렸거나 인터프리터가 없을 때만 난다.
- 고정하던 테스트 셋을 고쳤다(`execute_exitCodesOtherThanTwo_stillAllow` 의 목록에서 126 · 127 을 뺐다).

## EE-67 — 호출자 없는 포크가 띄운 백그라운드 작업은 그 포크만 본다 · **열림**

**무엇을.** 세션 없는 실행(스케줄 루틴, 턴보다 오래 사는 백그라운드 워크플로)이 띄운 포크의 백그라운드 `Bash` 작업을 그
실행이 읽고 멈출 수 있게 잇는다.

**왜.** EE-58 의 소유자 규칙에서 세션이 없는 실행은 자기 `ExecutionId` 가 소유자다. 그런데 `EXECUTION_ID` 는 포크에 전달되지
않으므로, 루틴이 포크를 띄우고 그 포크가 백그라운드 명령을 띄우면 **루틴은 그 작업을 읽지도 멈추지도 못한다.** 다음 발화도
이전 발화의 작업에 닿지 못한다. 작업은 환경의 상한(`backgroundCommandTimeout`, 기본 24시간)과 teardown 으로만 끝난다. 세션이
있는 쪽은 `INVOKING_SESSION_ID` 가 이어 주지만, 세션 없는 계보에는 전달되는 정체성이 없다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/bash/BackgroundTaskOwner.java` 의 `of(ToolContext)`,
`subagent/execution/DefaultSubagentExecutor.createToolContext`(포크의 `EXECUTION_ID`), `scheduling/RoutineExecutor.buildToolContext`
(2026-10-04).

**언제 다시 볼까.** 루틴이 포크를 통해 백그라운드 명령을 띄우는 구성이 생길 때, 또는 계보를 잇는 "루트 실행" 정체성이 다른
이유로 필요해질 때(id 가족에 하나를 더하는 일이라 이 항목만으로는 과하다).

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §3.3 · §9 Q5.

## EE-68 — 슬래시 명령으로 부른 스킬은 훅을 활성화하지 않는다 · **닫힘** *(2026-10-05)*

**무엇을.** `/my-skill` 경로에서도 스킬 frontmatter 의 훅이 그 스킬의 포크에 적용되게 한다 — 또는 적용되지 않는다는 것을
문서의 계약으로 확정한다.

**왜.** `SkillHookActivator.activate` 의 호출처는 `SkillTool.execute` 하나다. 사용자가 슬래시 명령으로 부른 스킬은
`LlmSkillExecutor` 와 `ToolContextKeys.SKILL_FORK_EXECUTOR_KEY` 로 포크되고 그 경로는 활성화기를 거치지 않는다. 같은 스킬이
모델이 `Skill` 도구로 부르면 가드가 걸리고 사용자가 직접 부르면 걸리지 않는다. EE-49 전부터 그랬고 EE-49 가 고치지
않았다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/tools/skill/SkillTool.java` 의 활성화 호출,
`agent/impl/orca/OrcaAgentExecutor.java` 의 슬래시 명령 컨텍스트 조립(`SKILL_FORK_EXECUTOR_KEY` 를 싣는 곳, 2026-10-04).
**슬래시 경로를 끝까지 따라가 확인하지는 않았다** — main 소스에서 `activate(` 호출처가 `SkillTool` 하나라는 것만 확인했다
(규칙 여섯). 슬래시로 부른 스킬에서 훅이 정말 발화하지 않는지는 돌려 보지 않았다.

**언제 다시 볼까.** 스킬 훅을 보안 가드로 쓰는 배포가 생길 때 — 사용자가 직접 부르는 경로가 더 느슨해서는 안 된다.

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §8.

### 닫힘 (2026-10-05)

슬래시 명령으로 부른 fork 모드 스킬도 이제 자기 훅을 그 포크에 얹는다. 두 군데를 고쳤다.

- **`LlmSkillExecutor.executeFork`** 가 포크 앞뒤를 `SkillHookScope` 로 감싼다 — 툴 컨텍스트의
  `ToolContextKeys.SKILL_HOOK_ACTIVATOR_KEY`(새 키) 활성화기로 스킬 훅 층을 얹고, 그 뷰를 실은 컨텍스트를 포크 실행기에
  넘기고, 포크가 끝나면(던져도) 닫는다. `SkillTool` 의 FORK 분기와 같은 모양이다. 키가 없으면 아무것도 활성화하지 않는다.
- **`OrcaAgentExecutor.executeCommand`** 가 명령 툴 컨텍스트에 그 활성화기와 `ToolContextKeys.HOOK_REGISTRY` 를 싣는다. 이
  컨텍스트는 손으로 조립되므로(`PRINCIPAL` · `CALLER_ALLOWED_TOOLS` 와 같은 이유) 싣지 않으면 활성화도, 얹을 레지스트리도 없다.
  활성화기는 `SkillTool` 과 같은 `OrcaSkillHookActivatorResolver` 로 고른다 — 레지스트리가 있으면 `ScopedSkillHookActivator`,
  없으면 `NoOpSkillHookActivator`. 포크 실행기를 `OrcaSkillForkExecutorResolver` 로 공유하는 것과 같은 방식이다.

INLINE 스킬은 바뀌지 않았다 — `Skill` 도구로 부르든 슬래시로 부르든 얹을 포크가 없어 발화하지 않는다. 활성화는 여전히 어디에도
등록하지 않으므로(EE-49) 런타임 레지스트리는 비어 있다.

착수해 보니 항목의 서술과 달랐던 것.

1. **근거(규칙 여섯)는 참이었다.** 항목은 "끝까지 따라가 확인하지는 않았다" 고 적었다. 따라가 보니 `LlmSkillExecutor.executeFork`
   는 활성화기를 거치지 않았고, 명령 컨텍스트에는 `HOOK_REGISTRY` 도 없어 포크는 `SubagentBackedSkillForkExecutor` 의 생성자
   값(런타임 레지스트리)으로 떨어졌다. EE-49 설계 노트 §10.2 가 "슬래시 명령 컨텍스트에는 `HOOK_REGISTRY` 를 싣지 않았다" 고
   이미 적어 두었던 그 자리다.
2. **심각도(규칙 셋)는 "적용되지 않는다" 보다 무거웠다.** 고치기 전 코드에서 재현을 먼저 돌렸다. 스킬의 `onStart` 훅은 슬래시
   포크에서 **한 번도** 발화하지 않았고, `block` 을 돌려주는 가드를 단 스킬도 슬래시로 부르면 포크가 끝까지 돌아 **성공**을
   돌려줬다. 같은 스킬을 모델이 `Skill` 로 부르면 포크가 시작 전에 멈춘다(EE-70). 가드가 느슨해진 것이 아니라 없었다.
3. **처방(규칙 다섯)은 반쪽이면 듣지 않는다.** 활성화만 더하면 컨텍스트에 레지스트리가 없어 얹을 곳이 없고, 레지스트리만
   실으면 포크가 런타임 훅만 본다. 재현 테스트가 둘 다 있어야 초록이 된다.
4. **첫 구현은 활성화기를 `LlmSkillExecutor` 안에 박아 넣었다**(`new ScopedSkillHookActivator`). PR #218 리뷰가 짚었다 —
   `SkillTool` 은 활성화기를 주입받는데 슬래시 경로만 고정이면 두 경로의 판단이 따로 논다. 공용 resolver 와 컨텍스트 키로
   바꿨다. 남은 비대칭 하나: 슬래시 경로의 활성화기는 런타임에서 고르므로, 직접 등록한 `SkillTool` 에 `NoOpSkillHookActivator`
   를 준 호스트도 `/skill` 에서는 훅이 켜진다. 포크 실행기도 이미 그렇게 고르고 있어 같은 선에 맞췄고 CHANGELOG 에 적었다.

테스트: `SlashSkillForkE2EIntegrationTest` — 실제 `OrcaAgentExecutor` 명령 흐름을 통해 스킬의 `onStart` 훅이 슬래시 포크에서
발화한다, 막는 `onStart` 가드가 포크를 첫 LLM 호출 전에 멈추고 `Skill fork failed for '<skill>'` 로 실패한다, `preTool` 가드가
포크 안의 도구 호출을 막는다, 슬래시 경로를 지난 뒤에도 런타임 레지스트리에 스킬 훅이 없다. 앞의 셋은 활성화기를 싣지 않은
코드에서 실패한다. `LlmSkillExecutorTest` — 포크가 도는 동안 `HookRegistryAccess.activeSkillGuards` 가 그 스킬을 돌려준다
(백그라운드 `Workflow` · `WorkflowJs` 와 `ScheduleTask` 가 거절 전에 읽는 값), 포크가 끝나거나 던지면 층이 꺼진다, 키가
없으면 포크가 호출자의 컨텍스트를 그대로 받는다.

## EE-69 — 스킬 포크가 띄운 백그라운드 서브에이전트는 스킬이 끝난 뒤 가드 없이 돈다 · **닫힘** *(2026-10-05)*

**무엇을.** 가드 훅이 걸린 스킬의 포크가 `Task` 를 `run_in_background` 로 띄웠을 때, 스킬이 반환한 뒤에도 도는 그
서브에이전트를 어떻게 다룰지 정한다 — 가드를 유지할지, 띄우는 것을 거절할지, 지금처럼 둘지.

**왜.** 스킬 훅의 범위는 `SkillTool` 의 try-with-resources 이고 닫히면 층이 꺼진다. 포크가 백그라운드 `Task` 를 띄우고 답을
돌려주면 스킬은 끝나지만 그 서브에이전트는 계속 돌고, 그때부터는 런타임 훅만 본다. EE-49 전에도 같았다(닫을 때 훅을
등록 해제했다) — 회귀가 아니다. 다만 EE-63 이 백그라운드 워크플로를 거절하는 이유 가운데 하나("실행이 스킬 수명을
넘는다")가 여기에도 그대로 해당한다. 다르게 다룬 근거는 백그라운드 `Task` 는 스킬이 활성인 **동안은** 가드를 맞는다는
것뿐이다. 처음부터 가드를 맞지 않는 `ScheduleTask` 의 루틴은 PR #207 리뷰 뒤로 백그라운드 워크플로처럼 거절한다(EE-63) —
백그라운드 `Task` 는 이 항목의 결정을 기다린다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/SkillScopedHookRegistry.java` 의 `deactivate`,
`tools/skill/SkillTool.java` 의 범위, `tools/task/TaskTool.java` 의 백그라운드 경로(2026-10-04). 층이 꺼진 뒤 뷰가 기반만
돌려주는 것은 단위 테스트가 고정한다. 백그라운드 `Task` 를 끝까지 돌려 본 테스트는 없다.

**언제 다시 볼까.** EE-63 을 다시 볼 때 함께. 스킬 가드를 "그 스킬이 시작한 모든 일" 에 대한 보장으로 읽는 배포가 생기면
거절 쪽이 맞다.

출처: 옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` 의 설계 리뷰 2(§10.3).

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 거절한다.** 가드 훅이 활성인 스킬의 포크 안에서 `Task` 의 `run_in_background` 는 백그라운드 워크플로 ·
`ScheduleTask` 와 같은 판정(`HookRegistryAccess.activeSkillGuards`)으로 거절된다. 관찰 전용 훅만 있으면 WARN 후 띄운다.
포그라운드 `Task` 는 그대로다(`7a3e25ea`).

- **항목이 없다고 적은 테스트를 썼다.** `SkillGuardBackgroundTaskIntegrationTest` — 고치기 전에는 백그라운드 서브에이전트가
  스킬이 반환한 뒤 **그 스킬의 가드가 막는 Bash 를 실제로 실행했다.**

**남은 것.** `SkillScopedHookRegistry` 를 감싼 데코레이터는 네 거절을 모두 끈다(기존의 문서화된 한계). EE-63 은 그대로 열려 있다.

## EE-70 — 포크는 `onStart` 의 block 을 버린다 · **닫힘** *(2026-10-04)*

**무엇을.** 포크(스킬 포크 · `Task` · 워크플로 서브에이전트)에서 `onStart` 훅이 block 을 내면 그 포크를 멈출지 정한다 —
멈추게 하든지, advisory 로 남기고 그것을 계약으로 확정하든지.

**왜.** `DefaultSubagentExecutor.fireOnStart` 는 `onStart` 결과를 `HookFeedback.collectAdvisory` 로만 읽는다 — block 은 버려지고
advisory 피드백만 대화에 붙는다. 메인 실행(`OrcaAgentExecutor`)은 block 을 따라 턴을 끝낸다. 스킬 훅은 포크에서만 발화하므로
(EE-49) **스킬 frontmatter 의 `onStart` 가드는 지금 막지 못한다** — exit 2 도, EE-51 의 "명령을 돌리지 못함" 도. `hooks.json`
의 `onStart` 핸들러도 포크 안에서는 같다(모든 포크). PR #207 은 문서가 "스킬의 `onStart` 는 막는다" 고 적었던 것을 고쳤고,
`onStart` 를 `SkillHookSet` 의 가드 이벤트에서 빼 `onStart` 만 있는 스킬이 백그라운드 워크플로 · `ScheduleTask` 를 거절하게
하지 않는다. 포크의 동작은 바꾸지 않았다 — 운영자의 `hooks.json` `onStart` 가 모든 포크를 멈추기 시작하는 동작 변경이라 사람이
정할 일이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/subagent/execution/DefaultSubagentExecutor.java` 의 `fireOnStart`,
`agent/impl/orca/OrcaAgentExecutor.java` 의 `onStart` 처리(비교 대상), `skill/hook/SkillHookSet.java` 의 `GUARD_EVENTS`
(2026-10-04).

**언제 다시 볼까.** 스킬 `onStart` 를 가드로 쓰려는 요청이 올 때, 또는 `hooks.json` 의 `onStart` 가 포크에서도 막아야 한다는
배포가 생길 때. 고치면 `GUARD_EVENTS` 에 `onStart` 를 되돌린다.

출처: PR #207 리뷰 S3 (옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §10.7).

### 닫힘 (2026-10-04)

결정(메인테이너, 2026-10-04): **막는다.** EE-51 의 "판단하지 못한 가드는 막아야 가드다" 를 포크의 `onStart` 까지 잇는다.

- **포크는 시작하지 않는다.** `DefaultSubagentExecutor.checkOnStartHooks`(옛 `fireOnStart`)가 메인 실행의 같은 이름 메서드와
  같은 모양이 되었다 — block 이 있으면 `ExecutionBlockedByHookException(SUBAGENT, <이름>, "OnStart", 사유)` 를 던지고,
  `runReActLoop` 의 전용 catch 가 그것을 결과로 바꾼다. LLM 호출도 도구도 없다.
- **부모가 받는 것.** `SubagentExecutionResult.failure` — `CompletionReason.ERROR`, iteration 0, 토큰 0, 메시지
  `Execution blocked by OnStart hook [SUBAGENT/<이름>]: <사유>`. 새 전달 경로는 없다: `Task` 는 `Status: FAILURE`, 스킬 포크는
  `Skill fork failed for '<스킬>': …`, 백그라운드 `Task` 는 `FAILED`, 워크플로 단계는 실패. 새 `CompletionReason` 은 두지
  않았다(→ EE-75).
- **`onStop` 은 발화하지 않는다** — 메인 실행이 `onStart` block 에서 `onStop` 을 발화하지 않는 것과 맞췄다. 스폰한 쪽의
  `subagentStop` 은 `success=false` 와 사유로 발화한다(`subagentStart` 가 이미 나갔다).
- **EE-51 의 "돌리지 못함" 도 같은 통로로 막힌다.** 추가 코드가 없다 — `DeclarativeOnStartHook` 은 전부터 block 을 냈고
  버려지던 곳이 실행기 하나였다. `failOpen: true` 면 훅이 성공을 내므로 통과한다.
- **`hooks.json` 의 `onStart` 도 모든 포크에 걸린다.** 운영자의 기존 설정이 밟을 수 있는 동작 변경이다 — 사용자 입력을
  검사하던 훅이 포크의 goal 에도 걸린다. 메인 턴만 겨누려면 스크립트에서 `AIMON_INVOKER_TYPE` 로 가른다(`failOpen` 은 그
  스위치가 아니다: exit 2 는 그대로 막는다). CHANGELOG 와 훅 가이드에 적었다.
- **`SkillHookSet.GUARD_EVENTS` 에 `ON_START` 가 돌아왔다.** `onStart` 만 선언한 스킬도 그 포크 안에서 백그라운드
  `Workflow` · `WorkflowJs` 와 `ScheduleTask` 를 거절한다(판정 코드는 그대로). 스킬 frontmatter 의 `onStart` 항목에 쓴
  `failOpen` 은 더 이상 "막을 수 없는 이벤트" WARN 을 내지 않는다.

심각도(규칙 셋). 적힌 대로였다 — 재현 테스트에서 수정 전에는 block 을 낸 포크가 LLM 을 부르고 정상 완료했다.

남긴 것: 코드 behavior 서브에이전트는 `onStart` 를 아예 발화하지 않는다(→ EE-73). 프로그램 훅이 던지면 성공으로 읽히는
정책(→ EE-64 의 덧붙임).

테스트: `DefaultSubagentExecutorOnStartBlockTest`(신규 — LLM 호출 0, `ERROR`, iteration 0, 사유, `onStop` 미발화, 종료 표지;
여럿 중 하나만 block; advisory 는 그대로 붙음; 막힌 재개 뒤의 재개; `hooks.json` 핸들러와 스킬 frontmatter 각각; 돌리지 못함
과 `failOpen`), `IsolationBoundaryIntegrationTest`(환경 제공자가 실패한 포크의 스킬 `onStart` 가드 · `failOpen` · 런타임
레지스트리의 block 이 `Task` 포크를 멈추고 `subagentStop(success=false)` · 백그라운드 `Task` 는 `FAILURE`), `SkillHookSetTest`,
`WorkflowToolBackgroundModeTest` · `ScheduleTaskToolTest` · `GraalJsWorkflowToolTest`(`onStart` 만 있는 스킬 아래에서 거절). 새
테스트는 프로덕션 수정을 되돌려 실패하는 것을 확인했다.

설계: [`../design/hook/hook-fail-closed.md`](../design/hook/hook-fail-closed.md) §6 (옛 `execution-environment-ee70-ee71-fail-closed.md`).

## EE-71 — 시작 때 `hooks.json` 파싱이 실패하면 파일 가드가 하나도 없다 · **닫힘** *(2026-10-04)*

**무엇을.** 시작(부트스트랩) 시 `hooks.json` 의 파싱이 실패하면 시작을 멈출지, 지금처럼 WARN 후 파일 훅 없이 계속할지 정한다.

**왜.** `HookConfigLoader.load()` 는 파일 하나라도 파싱에 실패하면 `HookConfigParseException` 을 던지고,
`HookHotReloadBootstrap` 은 그것을 WARN 한 줄로 받아 넘긴다 — 레지스트리에는 **어느 계층의** 파일 훅도 없다(한 계층의 오류가
다른 계층까지 비운다). 가드 입장에서 fail-open 이다: 알 수 없는 `type`, 음수 `timeout`, 깨진 JSON 하나로 운영자의 모든 `preTool`
가드가 꺼진 채 에이전트가 돈다. 핫 리로드의 실패는 이전 설정을 그대로 두므로 문제가 시작 때뿐이다. EE-51 결정("판단하지 못한
가드는 막는다")을 따르면 시작을 멈추는 쪽이지만, 그것은 오타 하나로 CLI 가 뜨지 않게 만드는 동작 변경이라 이 변경에서
하지 않았다. PR #207 리뷰는 불리언 아닌 `failOpen` 이 이 경로를 타던 것(첫 구현)만 고쳤다 — 지금은 `false` 로 읽힌다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/config/hook/HookConfigLoader.java` 의 `load`,
`HookHotReloadBootstrap.java` 의 시작 경로, `HookRegistryReloader.java` 의 첫 적용(2026-10-04).

**언제 다시 볼까.** `hooks.json` 을 보안 가드로 쓰는 배포가 생길 때. 중단이 너무 무겁다면 그 사이의 선택지 — 실패한 계층만
빼고 나머지는 적용, 또는 모든 가드 이벤트를 막는 "닫힌" 상태로 시작 — 도 같이 볼 것.

출처: PR #207 리뷰 B1 (옛 `execution-environment-ee49-ee51-ee58-isolation-boundary.md` §10.7).

### 닫힘 (2026-10-04)

결정(메인테이너, 2026-10-04): **시작을 멈춘다.** 핫 리로드의 실패는 그대로다(이전 설정 유지).

- **예외가 전파된다.** `HookRegistryReloader.bootstrap()` 이 예외를 삼키지 않고, `HookHotReloadBootstrap.start()` 가 그대로
  내보낸다. 레지스트리에는 아무 것도 등록되지 않고 감시자도 시작되지 않는다. 시그니처는 그대로다 — `bootstrap()` 의
  `boolean` 과 `Started.isBootstrapSucceeded()` 는 이제 항상 참이다(→ EE-75).
- **메시지에 파일 · 계층 · 원인.** `HookConfigLoader` 가 붙인다: `hooks config <절대경로> (<USER|PROJECT|LOCAL> layer) is
  invalid: <파서 메시지 — line/column 포함>`. 로더에서 붙였으므로 리로드의 `failureReason` 에도 경로가 실린다.
- **있지만 읽을 수 없는 파일도 같은 실패다.** 읽기 권한 없는 파일, 그 자리의 디렉터리, 검색할 수 없는 `.aimon` 디렉터리는
  전에는 WARN 후 "없음" 이었고("intentional fail-soft"), 이제 `… could not be read: …` 로 로드를 실패시킨다. `chmod 000` 한
  번으로 그 계층의 가드가 꺼지는 것은 이 항목과 같은 실패다. 리로드에서는 "그 계층이 조용히 빠진다" 가 "리로드 실패, 이전
  설정 유지" 로 바뀌었다. **없는** 파일은 전처럼 정상이다(`Files.notExists` 로 "없음" 과 "알 수 없음" 을 가른다).
- **CLI.** `AgentSetupFactory` 가 `ConfigurationException` 으로 바꿔 던지고 `AimonCli` 가 `Configuration error: …` 를 내고
  종료 코드 1 로 끝난다. 던지기 전에 스택을 닫는다 — 전에는 `decorate` 가 던지면 정리가 없었다. 메모리 큐는 그 시점에 스택
  소유가 아니어서(등록이 그 뒤다) 따로 멈춘다.
- **`aimon-bootstrap` · `aimon-spring-boot-starter` 는 바뀌지 않았다.** 둘 다 `hooks.json` 을 배선하지 않는다 — 항목이 말한
  "각 경로" 가운데 둘은 호스트가 부르는 `start()` 로만 존재한다. Spring 호스트의 `@Bean` 이 `start()` 를 부르면 그 빈이
  실패해 컨텍스트가 뜨지 않는다(테스트로 고정).
- **탈출구는 두지 않았다.** 설정 스위치는 이 항목이 닫는 상태(모든 계층의 가드가 꺼진 채 실행)를 한 줄로 되살린다.
  탈출구는 파일을 고치거나 치우는 것이고, 임베딩 호스트는 예외를 코드에서 명시적으로 잡을 수 있다(→ EE-74).
- **항목이 든 중간 선택지 둘은 기각했다.** 실패한 계층만 빼는 것은 여전히 fail-open 이고(빠진 계층이 가드를 가진 계층일 수
  있다), "닫힌 상태로 시작" 은 원인이 기동 오류 한 줄보다 찾기 어렵고 새 상태를 만든다.

심각도(규칙 셋). 적힌 것보다 넓었다 — 파싱 실패뿐 아니라 **읽지 못한 파일**도 같은 결과(가드 없이 실행)를 냈고, 그쪽은
WARN 한 줄조차 "의도된 동작" 으로 문서화되어 있었다.

남긴 것: 적용 단계의 WARN-후-건너뛰기(잘못된 핸들러 · 모르는 이벤트 이름, → EE-72).

테스트: `HookConfigLoaderTest`(세 계층 × 세 원인의 메시지, 디렉터리, 읽기 권한 없는 파일, 검색할 수 없는 디렉터리),
`HookRegistryReloaderTest`(부트스트랩이 던지고 레지스트리가 비어 있다 — 멀쩡한 다른 계층의 훅도 없다; 리로드는 이전 설정
유지, 사유에 경로; 읽을 수 없게 된 파일의 리로드), `HookHotReloadBootstrapTest`(깨진 파일 셋으로 `start()` 가 던지고 감시자
스레드가 없다), `AgentSetupFactoryBrokenHookConfigTest`(신규 — `ConfigurationException`, 스택 teardown, 큐 정지; 파일 없으면
정상 기동), `HookHotReloadStartupFailureTest`(신규, 스타터 — 호스트 빈 패턴). 새 테스트는 프로덕션 수정을 되돌려 실패하는
것을 확인했다. `AimonCli` 수준(stderr · 종료 코드)의 테스트는 없다 — `call()` 이 실제 설정 파일을 읽어 테스트 이음매가 없다.

설계: [`../design/hook/hook-fail-closed.md`](../design/hook/hook-fail-closed.md) §7 (옛 `execution-environment-ee70-ee71-fail-closed.md`).

## EE-72 — 적용 단계에서 잘못된 `hooks.json` 핸들러는 WARN 후 조용히 빠진다 · **닫힘** *(2026-10-05)*

**무엇을.** 파싱은 통과했지만 적용할 수 없는 `hooks.json` 항목 — `command` 없는 `command` 핸들러, `preTool` 밖의 `deny`,
잘못된 URL, 모르는 이벤트 이름(`preTol`) — 을 시작 실패로 볼지, 지금처럼 WARN 후 건너뛸지 정한다.

**왜.** EE-71 이 닫은 것은 **파일 단위**의 실패다. 그 아래에 **항목 단위**의 누락이 남아 있다: `HookRegistryApplier.applyEntry`
는 잘못된 핸들러와 인식하지 못한 이벤트를, `HookConfigMerger` 는 모르는 이벤트 이름을 WARN 후 건너뛴다. 같은
`applyEntry` 는 셸 실행기가 셸을 지원하지 않으면(`ShellActionExecutor.isShellSupported()` 가 `false`) `command` 핸들러를
— `onStart` · `preTool` 가드라도 — WARN 하나만 남기고 뺀다. 등록하면 "실행할 수 없음" 이 block 으로 읽혀 매번 막히기
때문이지만, 결과는 가드 하나가 빠진 채 뜨는 것이다. 운영자가
`"preTol"` 이라고 쓴 가드는 등록되지 않고 에이전트는 뜬다 — 가드 하나가 조용히 빠지는 같은 계열이다. 한꺼번에 막지 않은
이유는 경계가 정해져 있지 않아서다: 미지원 이벤트(`HookEventName.isUnsupported` — `Notification` 등)는 Claude Code 설정을
그대로 가져올 수 있게 **일부러** 허용하고, 모르는 최상위 필드도 새 설정을 옛 바이너리가 읽을 수 있게 무시한다. "오타" 와
"아직 모르는 것" 을 가르는 규칙이 먼저 있어야 한다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/config/hook/HookRegistryApplier.java` 의 `applyEntry`(셸 미지원
`command` 건너뛰기 포함), `HookConfigMerger.java`, `HookEventName.java` 의 미지원 목록(2026-10-04).

**언제 다시 볼까.** `hooks.json` 을 보안 가드로 쓰는 배포가 생길 때, 또는 오타로 가드가 빠진 사례가 보고될 때. 가드 이벤트
(`preTool` · `onStart` · `preCompact` · `permissionRequest`)의 항목만 엄격하게 보는 길이 있다.

출처: 옛 `execution-environment-ee70-ee71-fail-closed.md` §9 Q2.

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 가드 이벤트의 항목만 엄격하게 본다.** 가드 이벤트 아래의 적용 불가 항목은 `HookConfigParseException`
(파일 · 이벤트 · 항목 · 핸들러 번호)으로 시작을 멈춘다 — EE-71 과 같은 채널이고, 리로드는 이전 설정을 유지한다. 비가드
이벤트는 WARN 후 건너뛴다. 모르는 이벤트 이름은 WARN 을 유지하되 가까운 이름을 제안하고, **가드 이벤트에서 두 글자 이내로
틀린 이름**(`preTol`)은 시작을 멈춘다(`74087572`).

- 항목의 예보다 넓게 셌다: 핸들러 없는 항목, 파싱되지 않는 `preTool` matcher, `onStart` · `preCompact` · `permissionRequest`
  의 비`command` 핸들러, 실행기가 배선되지 않은 `preTool` 의 `http` · `mcp`. `failOpen: true` 인데 여기서 못 도는 핸들러는
  예전 처리 그대로다.
- **스킬 선언 훅은 같은 경로가 아니고 이미 엄격했다.** `SkillHookSetParser` 는 이 경우들에 전부 던진다.

**이 결정이 못 잡는 것 — 그리고 그것이 문서에 있었다.** EE-72 는 **파싱되지 않는** matcher 만 잡는다. 훅 가이드가 문서화한 세
형태(`mcp__.*`, `Bash(command=^…)`, `Bash & input.command~…`)는 전부 **파싱되고, 등록되고, 한 번도 발화하지 않는다.** 가이드의
예제 가드 셋(rm, force push, prod apply)이 그렇게 적혀 있었다. 문서를 파서에 맞췄다(`bf312499`). 파싱되지만 아무것도 맞출 수
없는 matcher 를 거절하는 일은 EE-85 다.

## EE-73 — 코드 behavior 서브에이전트는 `onStart` 를 발화하지 않는다 · **닫힘** *(2026-10-05)*

**무엇을.** 이름에 `SubagentBehavior` 가 등록된 서브에이전트에도 `onStart`(와 그 block)를 적용할지 정한다.

**왜.** `DefaultSubagentExecutionManager.runResolvedSubagent` 는 behavior 가 등록된 이름이면 `DefaultSubagentExecutor` 대신
`subagentBehaviorRunner.run` 으로 간다. 그 경로는 ReAct 루프를 대체하며 `onStart` 를 발화하지 않는다(`OnStartContext.builder()`
의 사용처는 `OrcaAgentExecutor` 와 `DefaultSubagentExecutor` 둘뿐이다). 그래서 EE-70 뒤에도 운영자의 `hooks.json` `onStart`
가드는 그 포크에 닿지 않는다 — "모든 포크" 가 아니라 "`DefaultSubagentExecutor` 를 거치는 모든 포크" 다. behavior 는 코드라
LLM 을 부르지 않을 수도 있고, 그 안에서 다시 스폰한 포크는 각자 `onStart` 를 맞는다. 훅 가이드에 한계로 적었다.
`subagentStart` 는 그 경로에서도 발화한다. 발화처는 소스로 확인했고, behavior 경로를 돌려 보지는 않았다(규칙 셋).

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/subagent/DefaultSubagentExecutionManager.java` 의
`runResolvedSubagent`(2026-10-04).

**언제 다시 볼까.** `hooks.json` 의 `onStart` 를 "어떤 포크도 이것 없이 시작하지 않는다" 는 보장으로 읽는 배포가 생길 때,
또는 behavior 서브에이전트가 번들 밖에서 쓰이기 시작할 때.

출처: 옛 `execution-environment-ee70-ee71-fail-closed.md` §2 전제 5 · §9 Q4.

### 닫힘 (2026-10-05)

**결정 (2026-10-05): 발화한다.** behavior 포크도 ReAct 포크와 같은 `onStart` 게이트(`SubagentOnStartGate`)를 지나고, 막히면
같은 실패 결과로 끝난다(`ca68a220`).

- **돌려 보니 항목이 읽어서 적은 대로였다 (규칙 셋).** 막는 훅 아래에서 behavior 가 실행됐다(`SubagentBehaviorOnStartTest`
  6건 중 4건이 고치기 전에 실패).
- behavior 포크는 자기 환경을 해석하지 않으므로 훅은 **스폰한 실행의** 환경을 본다. 막지 않는 피드백은 붙일 대화가 없어 버린다.
- 서브에이전트 가이드에 적혀 있던 이유("피드백 주입에 대화 루프가 필요하다")는 피드백에는 여전히 참이지만, `onStart` 가
  가드가 된 뒤로는 발화하지 않을 이유가 아니다(규칙 다섯).

## EE-74 — 깨진 `hooks.json` 으로도 띄우는 탈출구가 없다 · **열림** *(트리거 대기)*

**무엇을.** 운영자가 "깨진 파일이 있어도 띄우겠다" 고 명시할 수단(빌더 옵션 · CLI 플래그)을 둘지 정한다.

**왜.** EE-71 은 탈출구를 두지 않았다 — 설정 스위치는 닫으려는 상태를 한 줄로 되살리고 한번 켜지면 남는다. 탈출구는 오류
메시지가 가리키는 파일을 고치거나 치우는 것이고, `start()` 를 부르는 호스트는 예외를 코드에서 잡을 수 있다. 그것으로 모자란
배포가 있을 수 있다: `hooks.json` 을 컨테이너 이미지에 구워 넣어 **그 자리에서 고칠 수 없는** 경우, 깨진 파일은 재배포
전까지 기동 불가다. 그런 요구가 지금 있는지는 알 수 없다. 나중에 빌더 옵션을 **더하는** 것은 호환 변경이다.

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/config/hook/HookHotReloadBootstrap.java` 의 `Builder`,
`modules/aimon-cli/src/main/java/at/aimon/cli/factory/AgentSetupFactory.java` 의 `startHookHotReload`(2026-10-04).

**언제 다시 볼까.** 파일을 바로 고칠 수 없는 배포에서 기동 불가가 보고될 때. 넣는다면 기본은 막는 쪽이고, 켜졌다는 사실이
기동 로그에 매번 남아야 한다.

출처: 옛 `execution-environment-ee70-ee71-fail-closed.md` §3.2 · §9 Q3.

## EE-75 — EE-70 · EE-71 이 시그니처를 그대로 두느라 남긴 표면 · **닫힘** *(2026-10-05)*

**무엇을.** 다음 SPI 정리 때 둘을 본다. (1) `HookRegistryReloader.bootstrap()` 의 `boolean` 과
`HookHotReloadBootstrap.Started.isBootstrapSucceeded()` — 이제 항상 참이다. `@Deprecated` 로 표시하거나 없앤다. (2) `onStart`
가 막은 포크의 `CompletionReason` — 지금은 `ERROR` 이고 "훅이 막았다" 는 메시지로만 구별된다.

**왜.** 두 변경 모두 릴리스 직전이라 공개 표면을 넓히거나 좁히지 않았다. (1) 은 호출자에게 죽은 분기를 남긴다 — `false`
를 검사하는 코드는 컴파일되지만 닿지 않는다. (2) `CompletionReason.BLOCKED` 는 공개 enum 에 값을 더하는 일이고
`JsonTaskResultCodec` 이 이름으로 직렬화하므로 외부의 망라 `switch` 와 옛 노드의 역직렬화가 깨질 수 있다. 지금은 그 값으로
분기할 독자가 없다(부모 모델은 메시지를 읽는다 — stalled guard 가 `ERROR` 를 쓴 것과 같은 판단).

**어디.** `modules/aimon-core/src/main/java/at/aimon/core/config/hook/HookRegistryReloader.java` · `HookHotReloadBootstrap.java`,
`subagent/execution/DefaultSubagentExecutor.java` 의 `createBlockedResult`, `agent/budget/CompletionReason.java`(2026-10-04).

**언제 다시 볼까.** 다음 SPI 정리(0.x 의 breaking 묶음) 때, 또는 부모가 "훅이 막았다" 를 프로그램으로 구분해야 하는 독자
(워크플로의 재시도 정책, 대시보드)가 나올 때.

출처: 옛 `execution-environment-ee70-ee71-fail-closed.md` §9 Q5 · Q6.

### 닫힘 (2026-10-05)

(1) `HookRegistryReloader.bootstrap()` 과 `HookHotReloadBootstrap.Started.isBootstrapSucceeded()` 에 `@Deprecated` 를 달았고
대체로 `loadInitial()` 을 두었다. 지우지는 않았다 — 다음 breaking 묶음의 일이다. (2) 훅이 막은 포크는
`CompletionReason.BLOCKED` 로 끝난다(`c5e516e4`).

- `JsonTaskResultCodec` 은 이미 관대했다 — **옛 노드는 `BLOCKED` 를 `ERROR` 로 읽는다**, 곧 전에 보던 값이다.
- in-tree 의 독자를 전부 봤다. 완료 사유로 재시도를 가르는 정책은 없다(`WorkflowPatterns` 는 `isSuccess()` ·
  `isComplete()` 만 본다). 세션 합계 · 예산 · CLI 포매터는 이 값을 만나지 않는다 — 막힌 **턴**은 결과 없이 던진다.
- `api-stability.md` §5 의 "`@Deprecated` 0건" 은 이미 거짓이었다(트리에 7건). 고치고, enum 추가는 옛 노드가 무엇을 읽는지와
  함께 breaking 으로 적는다는 규칙을 더했다.

**남은 것.** EE-83(턴 쪽 디코더는 관대하지 않다).

---

## EE-76 — `Edit` 은 고치지 않은 줄의 줄바꿈까지 다시 쓴다 · **닫힘** *(2026-10-05)*

*(2026-10-05 등록하고 같은 날 닫았다. 출처는 EE-31 착수 — 그 재현 테스트가 이 결함을 피하려고 끝 줄바꿈 없는 파일을 썼다.)*

**무엇을.** `EditTool` 이 `old_string` 이 가리킨 부분만 바꾸고, 나머지 바이트는 그대로 둔다.

**왜.** `readFileContent` 가 파일을 `BufferedReader.readLine` 으로 한 줄씩 읽어 `\n` 으로 다시 이었고, 끝의 `\n` 하나를 지웠다.
관측 가능한 결과는 둘이다 — 편집할 때마다 **끝 줄바꿈 하나가 사라지고**, CRLF 파일은 **전체가 LF 로 바뀐다.** 한 줄을 고친 diff 가
파일 전체를 바꾼 diff 가 된다.

**어디** *(2026-10-05)* — `modules/aimon-core/src/main/java/at/aimon/core/tools/file/EditTool.java` 의 `readFileContent`.

### 닫힘 (2026-10-05)

**파일을 저장된 바이트 그대로 읽는다.** 그러면 끝 줄바꿈 문제는 사라지지만, 한 줄씩 읽기가 덤으로 해 주던 일이 하나 있었다 —
모델은 `old_string` 을 `\n` 으로 쓰므로 CRLF 파일에서도 여러 줄 `old_string` 이 맞았다. 그것을 잃지 않으려고 **모든 줄이 CRLF 인
파일**은 LF 로 맞춰 찾고 바꾼 뒤 CRLF 로 되돌려 쓴다. 편집이 더하는 줄도 그 파일의 줄바꿈을 따른다. 그 밖의 파일(LF, 섞인 파일,
줄바꿈 없는 파일)은 바이트 그대로 편집한다. 섞인 파일에서 LF 로 쓴 여러 줄 `old_string` 이 CRLF 구간에 맞지 않는 것은 받아들였다 —
"찾지 못함" 오류가 줄바꿈을 확인하라고 이미 말하고, 섞인 파일을 한쪽으로 정규화하는 것은 이 결함을 반대로 되풀이하는 일이다.

**처방은 실패하는 테스트로 먼저 확인했다 (규칙 다섯).** `EditToolTest` 의 다섯 건 — 끝 줄바꿈 하나, 끝 빈 줄 여럿, CRLF 유지,
LF 로 쓴 여러 줄 `old_string` 이 CRLF 파일에 맞고 CRLF 로 쓰임, 섞인 파일의 편집 밖 줄 유지 — 이 옛 코드에서 모두 실패했다.

> **보강 (2026-10-05, PR #225 리뷰).** 위 처방("모든 줄이 CRLF 인 파일만 LF 로 맞춰 찾고, 나머지는 바이트 그대로") 은
> 절반만 맞았다. `Read` 는 CRLF · LF · 홀로 선 CR 을 가리지 않고 줄로 나누므로 모델은 줄바꿈 종류를 볼 수 없고, 여러 줄
> `old_string` 을 언제나 `\n` 으로 잇는다. 그러니 섞인 파일이나 CR 만 쓰는 파일에서 여러 줄 편집이 "찾지 못함" 이 되었다 — 옛
> 코드에서는 되던 편집이다. 이제 **모든 줄바꿈을 `\n` 으로 접은 보기**에서 찾고, 그 보기의 위치마다 원래 바이트 위치를 기억해
> 바꿀 구간만 원본에 끼워 넣는다. 구간 밖은 줄바꿈까지 그대로이고, 편집이 더하는 줄은 파일에서 가장 많은 줄바꿈을 따른다. 같은
> 리뷰의 두 가지도 막았다: 줄바꿈만 다른 `old_string` · `new_string` 은 아무것도 바꾸지 않으면서 성공을 보고했고, 빈
> `old_string` 은 `countOccurrences` 를 끝없이 돌렸다(그 무한 루프는 이 PR 이전부터 있었다). 테스트: 섞인 파일의 여러 줄 편집,
> CR 파일, 줄바꿈만 다른 편집 거절, 빈 `old_string` 거절, CRLF 파일의 `replace_all`.

> **보강 (2026-10-05, PR #225 최종 리뷰 후속).** 접은 보기에서 끼워 넣는 방식에도 틈이 하나 있었다. 홀로 선 CR 과 LF 가
> 이어 붙으면 CRLF 하나로 읽히므로, 그 둘 사이를 지우거나(`a\rb\nc` 에서 `b` 삭제) 그 옆에 줄바꿈을 끼우면 줄 하나가
> 사라졌다. 조각이 만나는 자리에서 왼쪽이 CR 이고 오른쪽이 LF 로 시작하면 그 사이에 LF 를 넣는다 — CR 이 CRLF 가 되어
> 여전히 줄바꿈 하나이고, 오른쪽 LF 는 제 줄바꿈으로 남는다. 테스트 셋이 고치기 전에 실패했고, 셋 다 결과를 다시 접은 보기가
> 기대한 줄 수와 같은지 본다.

---

## EE-77 — S3 는 경로별 사용량을 셀 줄 몰라서, 감싼 VFS 의 합계가 버킷 전체를 센다 · **닫힘** *(2026-10-05)*

*(2026-10-05 등록하고 같은 날 닫았다. 출처는 EE-34 착수.)*

**무엇을.** `S3FileSystem` 이 `getUsageSummary(String path)` 를 구현한다.

**왜.** S3 는 인자 없는 `getUsageSummary()` 만 구현했고, 경로판은 `VirtualFileSystem` 의 기본 구현 — **경로를 무시하고 전체를 보고** —
을 탔다. EE-34 이후 `PathRuleVirtualFileSystem` 은 보이는 디렉터리마다 `delegate.getUsageSummary(directory)` 를 더하므로, S3 를 감싸면
디렉터리마다 버킷 전체가 더해지고 컨트롤 스토어도 다시 들어간다. 접두어로 테넌트를 나누는 `ScopedVirtualFileSystem` 도 한 테넌트의
사용량을 모든 테넌트의 것으로 보고한다. 로컬 워크스페이스는 영향이 없다.

**어디** *(2026-10-05)* — `modules/aimon-filesystem-s3/src/main/java/at/aimon/filesystem/core/s3/S3FileSystem.java`.

### 닫힘 (2026-10-05)

GridFS 와 같은 모양이다 — 경로를 검증·정규화하고, 디렉터리인지 확인한 뒤(`isDirectory` 와 같은 규칙: 그 이름의 객체가 있으면
`InvalidPathException`, 접두어 아래 키가 하나도 없으면 `FileNotFoundException`), 공유 헬퍼 `usageUnder(prefix)` 가
`ListObjectsV2` 의 `prefix` 로 센다. 인자 없는 판도 `usageUnder("")` 가 되었다. 요청한 디렉터리 자신과 그 마커는 세지 않고,
`dir/` 과 `dir2/` 는 서로 섞이지 않는다.

**루트의 셈이 한 가지 바뀌었다.** `createDirectory` 로 만든 빈 디렉터리(마커만 있는 것)가 이제 디렉터리로 센다. 전에는 파일 경로에서
추론한 디렉터리만 셌다. 루트와 경로판이 같은 규칙을 쓰게 하려는 것이고, GridFS 도 마커를 그렇게 센다. CHANGELOG 에 적었다.

**처방은 실패하는 테스트로 먼저 확인했다 (규칙 다섯).** `S3FileSystemGetUsageSummaryTest`(`@Tag("docker")`, LocalStack)의 열다섯 건 중
여섯이 옛 코드에서 기본 구현 때문에 실패했다(예: 2 · 1 을 기대한 자리에 4 · 3). 수정 뒤 `:aimon-filesystem-s3:integrationTest` 142건이
초록이다. S3 는 여전히 공유 VFS 계약 스위트(`AbstractVirtualFileSystemContractTest`)를 쓰지 않는다 — 다른 디렉터리 목록 경우를
만족하는지 재지 않았으므로 이 항목에서 붙이지 않았다.

---

## EE-78 — 사용자 컨텍스트 블록은 출하되는 어떤 스택에서도 주입되지 않는다 · **닫힘** *(2026-10-05)*

*(2026-10-05 등록. 출처는 EE-24 · EE-10 착수.)*

**무엇을.** `AgentEnvironmentSnapshotProvider` 를 부트스트랩이 배선할지, 아니면 그 표면(CTX-06 의 `messages[0]` 주입)을 걷어낼지
정한다.

**왜.** `OrcaAgentExecutor.maybeInjectUserContextMessage` 는 제공자가 없으면 곧바로 돌아온다. 그리고
`OrcaAgentExecutorFactory.withAgentEnvironmentSnapshotProvider` 를 부르는 main 소스가 없다 — `AimonStackBuilder` 는 그것 없이
팩토리를 만들고 CLI 와 스타터는 부트스트랩을 거친다. 그래서 `AimonStack` 으로 조립한 에이전트의 모델은 `current-date` 도
`extensions` 도 받지 않는다. 관측 가능한 결과는 **모델이 오늘 날짜를 모른다**는 것이다(시스템 프롬프트가 따로 날짜를 싣는지는
이 항목에서 확인하지 않았다 — 착수할 때 먼저 볼 값이다). EE-60 은 "모델이 받는 날짜는 사용자 컨텍스트의 `current-date` 하나" 라는
전제 위에 시간대를 논하는데, 그 전제는 출하되는 스택에서 성립하지 않는다.

**어디** *(2026-10-05)* — `modules/aimon-core/src/main/java/at/aimon/core/agent/impl/orca/OrcaAgentExecutorFactory.java` 의
`withAgentEnvironmentSnapshotProvider`(232행), `OrcaAgentExecutor.maybeInjectUserContextMessage`,
`modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/AimonStackBuilder.java` 의 팩토리 생성(386행). 호출자는
`withAgentEnvironmentSnapshotProvider` 와 타입 이름 `AgentEnvironmentSnapshotProvider` 로 모든 모듈의 main 과 `samples/` 를 훑어
셌다 — 걸리는 것은 `OrcaAgentExecutor` · `OrcaAgentExecutorFactory` 자신과 `package-info` 뿐이다.

**언제 다시 볼까.** EE-60(시간대)을 결정할 때 — 두 항목은 같은 블록을 두고 묻는다. 또는 모델이 날짜를 틀리게 말한다는 보고가
있을 때. 배선하기로 하면 수집기가 무엇을 모으는지(날짜를 실행마다 새로 읽는가, 프롬프트 캐시를 깨는가)가 함께 정해져야 한다.

### 닫힘 (2026-10-05)

**결정 — 배선하지 않고 걷어낸다. 메인테이너가 골랐다.** 날짜를 프레임워크가 넣지 않기로 하자 그 블록에 남는 것이 없었다:
`working-directory` 는 메인 턴의 시스템 프롬프트가 환경 블록으로 이미 싣고(`SystemPromptRenderer`), `extensions` 는 채우는
main 코드가 없고, 스냅숏의 `userLocale` 은 블록을 만드는 쪽이 읽지 않았다. 그래서 날짜 한 줄이 아니라 표면 전체를 지웠다.

지운 것 — `AgentEnvironmentSnapshot` · `AgentEnvironmentSnapshotProvider` · `DefaultAgentEnvironmentSnapshotProvider` ·
`UserContextMessageBuilder`, `OrcaAgentExecutorFactory.withAgentEnvironmentSnapshotProvider` 와 실행기 빌더의 같은 자리,
`OrcaAgentExecutionRequest` 의 `userContextInjection` / `isUserContextInjectionEnabled()`, `SubmitOptions` 의
`userContextInjection` / `getUserContextInjection()`. 공개 타입에서 지우는 변경이라 CHANGELOG 에 breaking 으로 적었다.

착수해 보니 항목의 서술보다 넓었던 것 (규칙 여섯 — 지우기 전에 센다).

1. **끄는 옵션이 저장 형식에 있었다.** 항목은 "제공자를 배선하지 않는다" 만 적었는데, 블록을 턴 단위로 끄는
   `userContextInjection` 이 `SubmitOptions` 를 타고 세션 스냅숏과 세 인박스(Redis · Postgres · MongoDB)의 문서에 필드로
   실린다. 그 필드는 **쓰기를 멈추고 이름을 은퇴시켰다** — 디코더는 필드를 이름으로 읽으므로 옛 문서의 그 필드는 지나친다
   (`SubmitOptionsCodecTest.theRetiredUserContextInjectionFieldIsPassedOver`). 롤링 업그레이드 중 옛 노드가 새 노드의 문서를
   읽으면 "설정 안 됨" 으로 읽는데, 그것이 옛 기본값이다. 이름은 다른 뜻으로 다시 쓰지 않는다(`SubmitOptionsCodec` 에 주석).
2. **"시스템 프롬프트가 따로 날짜를 싣는지" 를 확인했다 — 싣지 않는다.** 시스템 프롬프트 조립, 번들 에이전트 정의,
   `ContextAssembler` 경로 어디에도 날짜가 없고, `ContextAssembler` 도 부트스트랩 · CLI · 스타터에서 배선되지 않는다. 그러니
   이 변경 전에도 뒤에도 출하되는 스택의 모델은 날짜를 받지 않는다. **동작은 바뀌지 않았다.**
3. **"제공자를 직접 꽂은 임베더" 는 기능을 잃는다.** 저장소 안에는 없고 밖은 셀 수 없다. 대체 경로를 임베딩 가이드 §6.2.2 에
   적었다 — 에이전트 정의의 시스템 프롬프트에 `{{currentDate}}` 를 두고 제출할 때
   `SubmitOptions.systemPromptVariable` 로 채운다. 시간대와 정밀도는 값을 아는 앱이 정한다.

**닫지 않은 것.** `TranscriptBuffer.hasConversation()` · `SessionLogState.hasConversation()` 은 그 블록이 "재개된 세션인가" 를
묻던 메서드이고 이제 main 에 호출자가 없다. 공개 메서드라 이 변경에서 지우지 않았다. `UserLocale.timeZone` 은 여전히 읽는
곳이 없다(EE-60).

## EE-79 — 재등록의 복사가 실패하면 이전 보관본까지 지워진다 · **닫힘** *(2026-10-05)*

*(2026-10-05 등록. 출처는 EE-19 착수.)*

**무엇을.** `ArtifactArchive` 가 복사에 실패했을 때 **이번 시도가 쓴 것만** 치우게 한다 — 임시 이름에 쓰고 바꿔 넣거나, 이전
보관본이 있었으면 지우지 않는다.

**왜.** `archive` 의 `catch` 는 `discard` 로 보관 경로를 지운다. 그 경로에 이전 등록의 멀쩡한 사본이 있었다면 함께 사라지고,
수집기에는 그것을 가리키는 `FileArtifact` 가 남는다 — 사용자가 받는 artifact 목록에 열리지 않는 항목이 생긴다. 이 변경 전부터
있던 모양이지만, EE-19 가 보관 경로에 상대 경로를 반영하면서 같은 파일의 재등록(`Edit` 을 두 번)이 같은 경로를 덮어쓰는 것이
**보통의 경우**가 되었다. 코드를 읽어 적었고 재현하지는 않았다(규칙 셋).

**어디** *(2026-10-05)* — `modules/aimon-core/src/main/java/at/aimon/core/tools/artifact/ArtifactArchive.java` 의 `archive` 와
`discard`.

**언제 다시 볼까.** `ArtifactArchive` 를 다음에 손볼 때, 또는 artifact 가 목록에는 있는데 열리지 않는다는 보고가 있을 때.

### 닫힘 (2026-10-05)

등록한 날 PR #227 의 리뷰가 같은 자리를 다시 짚어 그 PR 에서 닫았다. `ArtifactArchive` 는 이제 보관 경로 옆의
`{보관 경로}.part-{hex 32자}` 에 복사하고 성공하면 보관 경로 위로 옮긴다. 실패하면 그 부분 사본만 지운다 — 보관 경로는 건드리지
않는다. 이전 등록이 수집기에 남는 것은 그대로이고, 이제 그것이 가리키는 파일도 남는다.

**심각도(규칙 셋)는 적은 것보다 한 칸 무거웠다.** 항목은 "실패하면 지운다" 만 적었는데, 리뷰가 짚은 대로 `LocalFileSystem.write`
는 제자리에서 잘라 쓰므로 로컬 제어 저장소에서는 실패를 **알아차리기 전에** 이전 사본이 이미 망가져 있었다. 지우지 않는
것만으로는 모자랐고, 옆에 쓰고 옮기는 쪽이 듣는 처방이었다(규칙 다섯).

**닫지 않은 것.** S3 · GridFS 의 `move` 는 복사 후 삭제라 옮기는 도중의 실패는 여전히 보관 경로를 건드릴 수 있다.

테스트: `ArtifactArchiveTest.failedReRegistrationKeepsTheEarlierCopy` — 복사 도중 끊기는 소스로 재등록하고, 첫 보관본의 내용이
그대로이고 옆에 부분 사본이 남지 않음을 단언한다. 고치기 전에는 보관본이 없었다.

## EE-80 — 훅의 셸 액션은 취소 신호를 싣지 않는다 · **닫힘** *(2026-10-07)*

*(2026-10-05 등록. 출처는 EE-54 착수.)*

**무엇을.** 선언 훅의 셸 명령(스킬 훅과 `hooks.json`)에도 실행의 취소 신호를 실을지 정한다.

**왜.** EE-54 뒤로 포그라운드 `Bash` 는 실행의 신호를 셸에 넘긴다. main 에서 포그라운드로 `VirtualShell.execute` 를 부르는 다른
호출자는 `ShellActionRunner` 하나이고, 그것은 timeout 과 `hook(true)` 만 실은 옵션으로 부른다. 그래서 훅 명령이 도는 동안
사용자가 실행을 중단하면 그 명령은 자기 timeout 까지 돈다 — 스레드 인터럽트에 반응하는 `LocalShell` 에서는 지금도 멈추고,
반응하지 않는 셸에서는 EE-54 가 `Bash` 에서 닫은 그 틈이 그대로다. 훅은 실행 밖 이벤트(`onSessionStart` 등)에서도 발화하므로
"어느 신호" 인지가 이벤트마다 다르다.

**어디** *(2026-10-05)* — `modules/aimon-core/src/main/java/at/aimon/core/skill/hook/declarative/ShellActionRunner.java`(56~60행).
`\.execute(` 로 main 의 `VirtualShell` 호출자를 세었다. 셸 SPI 밖에서 `ProcessBuilder` 를 직접 쓰는 것은
`RipgrepContentSearch` 와 `StdioMcpTransport` 다.

**언제 다시 볼까.** 인터럽트에 반응하지 않는 셸(샌드박스)을 붙일 때 — EE-48(운영자 훅의 셸을 어디서 돌리는가)과 함께.

> **2026-10-05 — 신호를 쥔 발화 자리에는 실었다. 나머지로 열려 있다.** `HookContext#getExecutionCancellation()` 이 생겼고
> `ShellActionRunner` 가 명령을 그 신호에 묶는다(`2f89df94`). 취소된 명령은 `Unrun.CANCELLED` 이고 가드 이벤트에서는
> **`failOpen` 과 무관하게** 막는다 — 실행이 취소되는 중이므로 "허용하고 계속" 으로 읽히면 안 된다.
>
> 닿는 곳: `preTool` · `permissionRequest`(언제나), 포크의 `onStart`, 아직 취소되지 않은 실행의 `postTool` ·
> `permissionDenied`. **닿지 않는 곳:** 메인 턴의 `onStart`(코디네이터가 만들어지기 전에 발화한다), `onStop`(취소된 포크에서는
> 신호가 이미 서 있어 명령이 아예 시작되지 않게 된다), `preCompact` · `postCompact`(압축 요청 타입이 신호를 싣지 않는다),
> `subagentStart` · `subagentStop`. 이 이벤트들에서는 인터럽트에 반응하지 않는 셸에서 틈이 그대로다.

### 닫힘 (2026-10-07)

**트리거(샌드박스 셸을 붙일 때)를 기다리지 않았다.** 위의 노트가 남긴 여섯 이벤트를 하나의 규칙이 아니라 이벤트마다 따로
정했다. 설계(승인본)와 구현이 거기서 벗어난 점은
옛 `hook-shell-cancellation-ee80.md`(마지막 판본 `2a1a59b2`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) 에 있다.

| 이벤트 | 결정 | 어느 신호 |
|--------|------|-----------|
| 메인 턴의 `onStart` | **싣는다, 항상** (가드) | 턴의 것 — 코디네이터를 `onStart` 앞에서 만들고 공개한다 |
| `onStop` — ReAct 턴 · 포크 | **싣는다, 서기 전까지만** (보고) | 그 실행의 것 |
| `preCompact` — AUTO | **싣는다, 항상** (가드) | 압축하는 실행의 것 — 요청 타입 넷이 필드를 얻었다 |
| `postCompact` — AUTO | **싣는다, 서기 전까지만** (보고) | 같다 |
| `subagentStart` · `subagentStop` | **싣는다, 서기 전까지만** (보고) | 포크를 다스리는 것 — 포그라운드는 스폰한 쪽의 것, 백그라운드는 태스크의 것 |
| `onStop` — 슬래시 명령 턴, `/compact` 의 `preCompact` · `postCompact` · `onStop` | **싣지 않는다** | 설 수 있는 신호가 없다 — 명령은 인터럽트할 수 없다(EE-93) |
| rewake 리플레이가 다시 만든 `preCompact` | **싣지 않는다** | 발화한 실행 밖에서 다시 만든다 |
| `onSessionStart` · `onSessionEnd` · `onConfigReload` | **싣지 않는다** | 실행 밖이다 |

"서기 전까지만" 이 노트가 걱정한 것의 답이다: 취소된 포크의 `onStop` 은 선 신호를 받지 않으므로 명령이 시작되고, 돌던 명령만
인터럽트에 멈춘다. 규칙은 발화 지점이 아니라 컨텍스트의 getter 에 있다(`CancellationSignals.liveOrEmpty`,
`hook/event/OnStopContext.java:100` 과 같은 모양의 다섯 — 2026-10-07).

**근거가 달랐던 것 (규칙 둘).** 노트는 메인 턴의 `onStart` 를 "코디네이터가 만들어지기 전에 발화한다" 고 적었다. 맞지만 절반이다
— 그 구간에서는 신호가 명령에 묶이지 않은 것이 아니라 **인터럽트 자체가 버려졌다.** `DefaultLiveSession.interrupt` 는 공개된
코디네이터가 없으면 디버그 로그만 남기고 돌아왔고, 턴은 훅이 끝난 뒤 그대로 진행했다. 그래서 묶을 신호를 주려면 코디네이터를
앞으로 올려야 했고, 그것이 `LiveSession.interrupt` · NOW 우선순위 선점 · `close()` 의 동작을 바꾼다(`onStart` 가 도는 동안의
인터럽트가 이제 턴을 `INTERRUPTED` 로 끝낸다). `postTool` · `permissionDenied` 도 노트가 적은 대로("아직 취소되지 않은 실행의")
가 아니었다 — 거르는 일을 체인마다 한 번, 컨텍스트를 만들 때 했으므로, 첫 훅이 도는 동안 인터럽트가 오면 둘째 훅이 선 신호를
받아 시작조차 못 했다. 이번에 훅마다 적용되게 고쳤다.

**적힌 것보다 무거웠나 (규칙 셋).** 인터럽트에 반응하지 않는 셸을 흉내 낸 테스트 셸로 이벤트마다 돌려 봤다 — 고치기 전에는
새 컨텍스트 필드가 없어 컴파일되지 않는 테스트들이다. 실제 원격 셸에서는 돌리지 않았다. 턴 수준의 결과 하나는 항목에 없던
것이다: 취소된 AUTO `preCompact` 가 압축을 건너뛰게 하고 뷰가 차단 한도를 넘으면 실행이 창 초과 오류로 끝났을 것이다. 두
실행기가 그 자리에서 신호를 읽어 인터럽트로 끝낸다.

**메인테이너가 정할 것 — 기본값대로 지었다.** (1) `onStart` 중의 인터럽트를 받는 것(임베더에게 보이는 변화다). 아니라면 메인
`onStart` 를 묶지 않은 채로 두고 "루프 진입 전에는 인터럽트가 전달되지 않아 묶을 신호가 없다" 로 적으며, 나머지는 그대로
선다. (2) 돌고 있는 `onStop` 명령이 인터럽트에 멈추는 것(EE-97). (3) 이 항목을 닫는 것 — 남은 것은 "신호가 있는데 싣지
않는다" 가 아니라 "신호가 없다" 이므로 닫았고, 그 가운데 바꿀 수 있는 것은 EE-93 으로 따로 세웠다.

**리뷰 뒤에 고친 것 (2026-10-07).** 풀이 거절한 백그라운드 태스크의 `subagentStop` 은 위 표대로 태스크의 신호를 받았지만,
코디네이터를 닫고 스폰한 쪽 신호의 캐스케이드를 뗀 **뒤에** 발화했으므로 그 신호는 더는 설 수 없었다 — 스폰한 턴을
인터럽트해도 명령이 멈추지 않았다. 발화를 둘 앞으로 옮겼다(`subagent/DefaultSubagentExecutionManager.java:881`). 고치기 전에
실패하는 테스트가 붙었고, 테스트는 "명령이 일찍 돌아왔다" 가 아니라 "테스트 셸이 취소를 봤다" 로 증명하게 바꿨다.

**확인하지 않은 것.** docker 계층(`integrationTest`)은 돌리지 않았다. 자체 `ContextEngine` · `CompactionEngine` 을 가진 외부
구현이 새 필드를 넘기지 않으면 그 압축 훅은 전처럼 신호 없이 돈다 — 조용하고, 이 변경 전과 같다.

### 2026-10-08 — 보고 이벤트의 절반은 EE-98 이 뒤집었다

위 표의 **"싣는다, 서기 전까지만 (보고)"** 네 줄은 이제 **컨텍스트의 getter 가 코드로 쓴 훅에게 주는 답**만 말한다. 선언 훅의
**셸 명령**은 보고 이벤트(`onStop` · `postCompact` · `subagentStart` · `subagentStop` · `postTool` · `permissionDenied`)에서
신호를 받지 않고, 인터럽트에 멈추지 않는다 — 먼저 왔든 도는 중에 왔든. 그래서 위에서 사실이 아니게 된 문장은 넷이다.
(1) "돌던 명령만 인터럽트에 멈춘다" — 멈추지 않는다. (2) 2026-10-05 노트의 "닿는 곳: … 아직 취소되지 않은 실행의 `postTool` ·
`permissionDenied`" — 그 둘도 이제 닿지 않는다. (3) "메인테이너가 정할 것 (2) 돌고 있는 `onStop` 명령이 인터럽트에 멈추는 것" —
멈추지 않는 쪽으로 정해졌다. (4) "리뷰 뒤에 고친 것" 의 "스폰한 턴을 인터럽트해도 명령이 멈추지 않았다" — 발화 순서를 옮긴
것은 그대로이고(그 자리의 컨텍스트가 코드 훅에게 아직 설 수 있는 신호를 준다), 그것을 고정하던 테스트는 이제 그 명령이
끝까지 도는 것을 본다. 가드 쪽(메인 턴의 `onStart`, AUTO `preCompact`)과 "어느 신호" 열, 신호가 없는 자리의 목록은 그대로다.
항목의 "왜" 가 겨눈 것 — 인터럽트에 반응하지 않는 셸에서 훅 명령이 자기 timeout 까지 도는 틈 — 은 가드 이벤트에서만 닫혀 있고,
보고 이벤트에서는 **알고 연 것**이다. 결정과 이유는 EE-98.

---

## EE-81 — 포크가 다른 환경에 놓이면 스킬 본문의 `${AIMON_SKILL_DIR}` 는 스폰한 쪽의 경로다 · **닫힘** *(2026-10-18)*

*(2026-10-05 등록. 출처는 EE-50 착수.)*

**무엇을.** 포크 모드 스킬의 본문을 포크의 환경에 스테이징한 경로로 렌더한다.

**왜.** EE-50 뒤로 스킬의 **훅**은 훅이 도는 환경에 스테이징한 경로를 받는다. 본문은 스폰한 쪽에서 렌더된다. 포크를 둘째 로컬
워크스페이스에 둔 임시 프로브에서 본문은 `<spawner>/.aimon-staged/…`, 훅은 `<fork>/.aimon-staged/…` 를 받았다. 오늘의
`LocalExecutionEnvironmentProvider.resolve` 는 `request.parent()` 를 돌려주므로 둘이 같다 — 관측이지 결함이 아니다(규칙 여섯).

**어디** *(2026-10-05)* — `at.aimon.core.tools.SkillRenderContextAccess`, `LocalExecutionEnvironmentProvider.resolve`.

**언제 다시 볼까.** 포크에 부모와 다른 환경을 주는 제공자를 붙일 때(EE-52 와 같은 트리거).

*(2026-10-18 — 트리거는 왔지만 이 항목의 관측은 아직 나지 않는다.)* aimon-sandbox(`main` `80b9998`)는 포크마다 새 환경
인스턴스를 만든다(EE-52 의 같은 날 줄). 그러나 스테이징 경로는 인스턴스가 아니라 워크스페이스에 매여 있다 — 언제나
`/workspace/.aimon-staged/{name}/{contentKey}/` 다(그쪽 `SandboxStaging.java:57`). 슬롯이 하나뿐인 지금은 부모와 포크가 같은
샌드박스의 같은 경로를 받으므로 본문과 훅의 `${AIMON_SKILL_DIR}` 는 같다. 둘이 갈리는 것은 포크가 다른 슬롯(다른 샌드박스)에
놓일 때이고, 그쪽은 그것을 구현 5단계로 미뤘다(`SandboxExecutionEnvironmentProvider.java:105`). 정할 것은 이 항목의
"무엇을" 그대로이고, 오늘의 제공자로는 재현할 수 없다.

### 닫힘 (2026-10-18)

포크 모드 스킬의 본문이 `${AIMON_SKILL_DIR}` 를 쓰면, 포크가 스폰한 쪽과 다른 환경에 놓였을 때 **포크의 환경에서 다시
렌더된다.** 설계는
[`../design/tool/execution-environment-staging.md`](../design/tool/execution-environment-staging.md) §12 (옛 `execution-environment-ee48-ee52-ee81-hooks-in-environment.md` §2.3, #273).

- 렌더는 포크의 환경이 존재하는 유일한 자리로 미뤘다 — `DefaultSubagentExecutor.execute` 가 환경을 해석한 직후. 스폰한 쪽은
  `ForkGoalRenderer` 를 넘긴다(`SubagentLaunchContext` → `SubagentExecutionRequest`). 포크의 환경이 부모와 **같은 인스턴스**면
  (로컬 제공자) 부르지 않는다 — 다시 렌더하지도 스테이징하지도 않는다.
- 두 진입점(`SkillTool` 과 슬래시 경로의 `LlmSkillExecutor`)이 `SkillForkExecutor` 의 새 4인자 `fork` 를 부른다. 기본 구현은
  3인자로 넘기므로, 그것을 재정의하지 않은 사용자 정의 실행기는 지금처럼 스폰한 쪽의 경로를 쓴다.
- 포크에서 스테이징이 실패하면 포크는 `onStart` 전에 실패 결과로 끝난다. `onStop` 은 발화하지 않고 `subagentStop` 은 발화한다.
- `subagentStart` 의 goal, SUBAGENT 스팬의 입력, 코드 behavior 는 스폰한 쪽에서 렌더한 글을 그대로 쓴다.

**착수해 보니 적힌 것과 달랐던 것.** 설계는 포크 모드 스킬마다 렌더러를 넘기게 했다. 그러나 다시 렌더하면 스킬이 포크의
환경에 스테이징되고, `${AIMON_SKILL_DIR}` 를 쓰지 않는 본문은 어디서 렌더해도 같다. 그렇게 지었더니 포크의 환경이 아무것도
스테이징할 수 없는 기존 테스트 둘(EE-50 의 `maxStagedBytes(1)` 경우)이 깨졌다 — 포크가 목표를 만들다 끝나서, 테스트가 겨눈
훅까지 가지 못했다. 그래서 본문이 변수를 쓸 때만 넘긴다(`SkillRenderContextAccess.rendersSkillDir`). 설계 기록 §10.2 의 4.

## EE-82 — 허용 루트로 적재된 링크 스킬은 머티리얼라이즈되지 않고, 번들의 `agents/` 에는 링크 규칙이 없다 · **열림**

*(2026-10-05 등록. 출처는 EE-35 착수.)*

**무엇을.** (1) 허용 링크 루트 아래의 링크 스킬을 `BundledSkillMaterializer` 가 건너뛰는 것이 의도인지 정한다. (2) 번들의
`agents/` 디렉터리(`PathSubagentRepository`)에 스킬과 같은 링크 규칙을 둘지 정한다.

**왜.** (1) 루트를 설정하면 링크 스킬은 번들 층에서 제공되지만 `.aimon/bundled-skills` 로는 복사되지 않는다 — 프로브로 확인했다.
그 차이가 어디서 보이는지는 재지 않았다. (2) 는 **들여다보지 않았다** — 스킬의 링크 규칙이 서브에이전트 정의에는 없다는 것만
읽었다(규칙 둘: 착수할 때 먼저 볼 값이다).

**어디** *(2026-10-05)* — `skill/repository/BundledSkillMaterializer.java`, `subagent/**/PathSubagentRepository.java`.

**언제 다시 볼까.** 링크로 설치한 번들 스킬을 실제로 쓰는 배포가 생길 때.

## EE-83 — 턴 쪽 디코더 다섯은 모르는 `CompletionReason` 이름에 던진다 · **닫힘** *(2026-10-06)*

*(2026-10-05 등록. 출처는 EE-75 착수.)*

**무엇을.** 턴 결과를 읽는 디코더가 모르는 완료 사유 이름을 관대하게 읽게 한다(`JsonTaskResultCodec` 이 하는 것처럼).

**왜.** `CompletionReason.valueOf` 를 폴백 없이 부르는 곳이 다섯이다 — `TurnResultPayload`, `AgentExecutionEventPayload`(둘),
그리고 redis · postgres · mongodb 의 `IdempotencyEntry*Codec`. `BLOCKED` 는 여기 닿지 않는다(막힌 턴은 결과 없이 던진다). 그러나
다음에 **턴 수준** 값을 더하면 롤링 업그레이드 중의 옛 노드가 그 프레임과 그 멱등성 항목을 읽지 못한다.

**어디** *(2026-10-05)* — `TurnResultPayload.java:197`, `AgentExecutionEventPayload.java:349,363`, 세 백엔드의
`IdempotencyEntry*Codec`(redis `:135`, postgres `:68`, mongodb `:98`).

**언제 다시 볼까.** `CompletionReason` 에 턴이 가질 수 있는 값을 더할 때 — 그 변경보다 **먼저 한 릴리스 앞서** 나가야 한다.

### 닫힘 (2026-10-06)

**트리거를 기다리지 않았다 — 트리거가 "먼저 한 릴리스 앞서" 를 요구하기 때문이다.** 다섯 디코더가
`CompletionReason.fromWireName(name, success)` 로 읽는다(`70d05c3f`). 아는 이름은 그대로, 모르거나 없는 이름은 성공이면
`COMPLETED`, 아니면 `ERROR` 다 — `JsonTaskResultCodec` 이 혼자 하던 것을 enum 으로 올렸고 그 코덱도 이제 그것을 부른다.
성공 플래그가 없는 종료 이벤트 둘(`ExecutionCompleted` · `ExecutionError`)은 `ERROR` 로 읽는다. 모르는 이름은 보존하지도 로그로
남기지도 않는다(선례와 같다): 결과를 읽어 다시 쓰는 경로가 없고, 프레임마다 WARN 은 롤링 업그레이드 내내 턴마다 찍힌다.
고치기 전에 실패하던 테스트는 열이다 — 라우팅 넷, redis · mongodb · postgres 각 둘.

**"던진다" 는 절반만 맞았다 (규칙 둘).** 라우팅의 둘(`TurnResultPayload` · `AgentExecutionEventPayload`)은 던지지 않았다 —
`fromPayload` 가 `RuntimeException` 을 잡아 WARN 하고 **프레임을 버렸다.** 그 버림을 고정하던 단언
(`TurnResultPayloadTest.malformedPayloadIsDiscarded` 의 `"NOT_A_REASON"`)이 있었고 지웠다. 던지는 것은 세 백엔드 코덱이다.
`valueOf` 는 다섯 클래스에 여섯이다(항목의 "다섯" 은 클래스 수다).

**적힌 것보다 무거웠다 — 읽어서 본 것이고 돌려 보지는 않았다 (규칙 셋).** (1) `SessionEventRelay` 의 javadoc 대로면 종료
이벤트를 잃은 구독자는 끝나지 않는다. (2) `RedisIdempotencyStore.findStaleInFlight` 는 키스페이스를 훑으며 모든 항목을
디코드하고 `RedisException` 만 잡는다 — 모르는 사유를 가진 `DONE` 항목 하나가 그 TTL 동안 옛 노드의 스윕을 매 틱 던지게 했을
것이다. mongodb 는 서버에서 `IN_FLIGHT` 로 거르므로 해당 없다.

**확인하지 않은 것.** docker 계층(`integrationTest`)은 돌리지 않았다. 옛 CLI 는 새 노드의 인터럽트류 사유를 `[Interrupted]` 가
아니라 오류 배너로 그린다(모양의 손실이다). 같은 모양의 엄격한 디코더가 남았다 — EE-91.

## EE-84 — `http` · `mcp` 훅 실행기는 CLI 에만 배선되어 있고, HTTP 훅의 기본값에 정하지 않은 것이 남았다 · **열림**

*(2026-10-05 등록. 출처는 EE-65 와 그 후속 `ceeafdc7`.)*

**무엇을.** (1) 부트스트랩과 스타터에서 `http` · `mcp` 훅 핸들러를 돌릴지, 돌린다면 어떻게 배선할지 정한다. (2) HTTP 훅의 아래
기본값들을 정한다.

**왜.** (1) 부트스트랩은 스킬 훅에 셸만 배선하고 `hooks.json` 은 아예 읽지 않으며, 스타터는 둘 다 배선하지 않는다. CLI 와 같은
작은 변경이 아니다 — 스택은 런타임을 여럿 가질 수 있고 각자 `McpClientManager` 를 갖는데 실행기는 어느 런타임이 발화했는지
받지 못한다. 그리고 스킬의 http 액션은 **호스트 JVM 에서 호스트의 env 와 네트워크로** 돈다 — 환경 제공자가 샌드박스인 곳에서는
그 경계를 넘는다(CLI 에는 이 틈이 없다: 스킬의 셸 훅이 이미 호스트에서 돈다). (2) 정하지 않고 가이드에 적어만 둔 것:
템플릿 값은 escape 되지 않는다(JSON `body` 의 `"${tool_input.command}"` 에 따옴표가 들면 깨진 JSON 이 나가고, 서버가 4xx 로
답하면 `failOpen` 감사 훅은 그 호출을 기록 없이 통과시킨다 — 모델이 요청 필드를 주입할 수도 있다), 평문 `http://` 를 받는다,
`allowedEnvVars` 는 그것을 쓰는 같은 파일이 선언한다, 실패 시 URL 이 쿼리 문자열째 WARN 에
찍힌다, 1 MiB 상한은 상수다. `mcp` 호출에는 인터럽트가 닿지 않는 대기가 둘 남는다 — 다른 요청이 쥔 `synchronized sendRequest`
모니터와 부분 줄의 `readLine()` (EE-88). Claude Code 의 `permissionDecision: "defer"` 와 폐기된
`decision: "approve"` 는 "판정 없음" 으로 읽는다 — 앞의 것은 "애플리케이션이 재개할 때까지 보류" 라 여기서 할 수 있는 것이 없다.

**어디** *(2026-10-05)* — `aimon-cli/.../factory/HookActionExecutors.java`, `HttpActionExecutor.java`, `TemplateRenderer.java`,
이음매는 `AimonStackSpec#skillParser` 와 `HookHotReloadBootstrap.Builder`.

**언제 다시 볼까.** 스타터나 부트스트랩 배포가 정책 서버를 훅으로 붙이려 할 때, 또는 `hooks.json` 의 http 훅을 감사에 쓰는
배포가 생길 때(escape 가 그때 급해진다).

## EE-85 — 파싱되지만 아무것도 맞출 수 없는 matcher 는 거절되지 않는다 · **닫힘** *(2026-10-06)*

*(2026-10-05 등록. 출처는 EE-72 의 후속 `bf312499`.)*

**무엇을.** 어떤 도구 이름도 가질 수 없는 문자(공백, `&`, `~`, `^`, `=`, `.*`)가 든 bare term 을 가드 이벤트에서 거절하는
lint 를 둘지 정한다.

**왜.** `PredicateParser` 는 괄호 없는 term 을 통째로 도구 이름으로, 괄호 안을 통째로 glob 으로 받는다. 그래서 정규식 · 입력 필드 ·
`&` 로 적은 matcher 는 **파싱되고 등록되고 한 번도 발화하지 않는다** — EE-72 의 기동 실패는 파싱되지 않는 matcher 만 잡는다.
훅 가이드가 그 세 형태를 문서화하고 있었고 예제 가드 셋이 그렇게 적혀 있었다(고쳤다). 권한 철자(`"Bash(git:*)"`,
`"Edit(**/*.java)"`)도 matcher 에서는 조용히 빗나간다. in-tree 설정에는 없다. 사용자의 `hooks.json` 은 셀 수 없다.

곁가지 (같은 자리, 고치지 않았다): `BashSubcommandPredicate.tokenize` 의 재귀는 모델이 조종한다 — 가드는 이제 막지만
`failOpen` · `postTool` 훅은 거기서 죽고 입력은 O(n²) 부분 문자열 복사를 치른다. `PathGlobPredicate` 는 in-tree 도구가 아닌
`Glob` · `LS` · `MultiEdit` · `NotebookEdit` 를 받는다. `docs/references/aimon-skill-extensions.md` 는 손댄 곳 밖에서도 낡았다
("지원 이벤트: preTool, postTool, onStart, onStop").

**어디** *(2026-10-05)* — `skill/hook/declarative/predicate/PredicateParser.java`, `BashSubcommandPredicate.java`.

**언제 다시 볼까.** 발화하지 않는 가드가 보고될 때. 또는 matcher 문법을 넓히자는 논의가 생길 때 — lint 와 문법은 같은 자리다.

### 닫힘 (2026-10-06)

**결정: lint 를 둔다. 파서에 두었다** (`bb3b9f2a`). 괄호 없는 term 은 `[A-Za-z0-9_.-]` 와 `*` 만 가질 수 있고, `mcp__` 로
시작하면 서버 자리에 `[a-z0-9-]` 만 온다. 어기면 `PredicateParser` 가 던지므로 "파싱되지 않는 matcher" 가 되어 EE-72 의 경로를
새 분기 없이 탄다 — `hooks.json` 의 `preTool` 은 기동 실패(리로드는 이전 설정 유지), 다른 이벤트는 WARN, 스킬 프론트매터는
`preTool` · `postTool` 모두 적재 실패. 가드 이벤트 가운데 matcher 를 읽는 것은 `preTool` 하나다. 호환을 깨는 변경이다.

**문자 집합은 지어내지 않았지만 in-tree 규칙에서 온 것도 아니다 (규칙 다섯).** 도구 이름을 검증하는 코드는 트리에 없다 —
`DefaultToolRegistry.register` 는 null 아닌 문자열을 다 받는다. 집합은 이름의 **출처들의 합집합**이다: `TOOL_NAME` 상수 37개
(`.` 포함 — `deriver.memory.search`), `McpTool.formatToolName` 과 `McpServerConfig.NAME_PATTERN`. MCP 스펙과 두 벤더의 도구 이름
형식은 트리 밖 사실이라 확인하지 않았다. 그 집합 밖의 이름으로 등록한 임베더 도구는 그 문자 자리에 `*` 를 써서 맞춘다.

**항목이 한 줄로 묶은 형태들은 한 종류가 아니었다 (규칙 둘).**

- `.*` 는 문자로 거절할 수 없다. `.` 이 도구 이름 문자라 `Bash.*` 는 `deriver.*` 와 구별되지 않는다. 거절하는 것은 `mcp__.*`
  뿐이고(서버 자리 규칙), `Bash.*` · `mcp__github__.*` 는 여전히 등록되고 발화하지 않는다 — 무엇에 맞는지 말하는 WARN 만 있고
  그 WARN 에는 테스트가 없다
- 권한 철자 `Bash(git:*)` 는 거절할 수 없다 — `npm run deploy:prod` 에 발화하는 `Bash(npm run deploy:*)` 와 같은 모양이다. 괄호
  안은 검사하지 않고, 테스트가 그것을 고정한다
- `Edit(**/*.java)` 는 "조용히 빗나가지" 않았다. `**` 는 별 둘이고 디렉터리가 있는 경로에 발화한다. 가이드가 `**` 를 리터럴이라고
  적고 있었고 두 언어에서 고쳤다
- 항목이 적지 않은 것도 걸린다 — `Bash,Edit` · `Bash Edit` · `Rea?` · `[Bb]ash` · `tool:Bash` · 대문자 서버(`mcp__GitHub__x`).
  마지막은 판단이다: `mcp__Foo__x` 라는 이름의 비-MCP 도구는 이제 `*` 가 필요하다

**닫으면서 낸 회귀 하나를 리뷰가 재현했다 (규칙 다섯).** 거절은 `postTool` 에서 옆의 항까지 죽였다. `Bash|mcp__.*` 는 거절이
생기기 전에 `Bash` 에 발화하던 OR 였는데, applier 가 문자열 전체를 이름으로 보는 fallback 으로 떨어뜨려 **등록되고 아무것에도
발화하지 않는** 훅이 되었다 — 업그레이드에서도 핫 리로드에서도. 그것을 지키던 테스트는 `hasSize(1)` 만 단언했고 죽은 훅으로도
통과했다. `postTool` 은 막을 수 없으므로 거절된 항만 빼고 나머지를 지킨다(`95eba66e`). 같은 커밋이 매처를 읽지 않는 이벤트의
매처를 더는 해석하지 않는다 — `subagentStop` 의 에이전트 타입 매처(`my-plugin:reviewer`)에 거짓 WARN 이 나고 있었다.
위 "44개" 도 리뷰가 세어 37개로 고쳤다 — 세지 않고 옮겨 적은 숫자였다.

**남은 것.** `mcp__<server>__.*` 는 서버 자리가 멀쩡해 통과하고 발화하지 않는다 — 가져온 설정에서 가장 흔한 철자다. `.*` WARN 은
정당한 `deriver.*` 에도 나고 어느 파일의 매처인지 말하지 않는다. 대소문자가 틀린 이름(`bash`)과 없는 도구의 이름은 여전히 등록되고 발화하지 않는다 — 이름이 "있을 수 있는가" 까지만
본다. `HookRegistryApplier.parseMatcher` 는 matcher 를 읽지 않는 이벤트에서도 돌아, 거기 적힌 남의 문법은 "name-only 로 폴백"
WARN 을 낸다(해롭지 않고 조금 오도한다). `docs/references/aimon-skill-extensions.md` 는 이벤트 목록(넷 → 열)을 고쳤지만 135 · 142 ·
179행은 낡은 채다. `.claude/rules/hook-development.md` 의 "파싱되지 않는 `preTool` matcher" 는 이제 이 형태들을 포함한다는 말이 없다.
곁가지의 `tokenize` 재귀는 프로브로 재현되어 EE-90 이 되었다. `PathGlobPredicate` 의 도구 목록은 보지 않았다.

## EE-86 — 서브에이전트 요청의 `max tokens 4096` 은 아무도 적지 않은 값이다 · **닫힘** *(2026-10-06)*

*(2026-10-05 등록. 출처는 서브에이전트의 `temperature 0.7` 을 없앤 `fc539d3b`.)*

**무엇을.** 띄운 에이전트가 max tokens 를 정하지 않았을 때 `SubagentLlmDefaults.resolveModel` 이 `4096` 을 명시로 싣는 것을
둘지 정한다.

**왜.** 같은 날 없앤 `0.7` 과 같은 모양이다 — 지어낸 명시값이 배포와 클라이언트의 기본값을 이긴다. 다만 이 값은 응답 길이를
직접 정하고, Anthropic 은 `max_tokens` 가 필수라 "싣지 않는다" 가 곧 클라이언트 기본값이다. 그 기본값이 무엇이고 4096 과
어떻게 다른지는 **재지 않았다**(규칙 다섯: 값을 바꾸기 전에 그 값이 왜 그 값인지부터).

**어디** *(2026-10-05)* — `subagent/execution/SubagentLlmDefaults.java` 의 `DEFAULT_MAX_TOKENS`.

**언제 다시 볼까.** 서브에이전트의 답이 4096 에서 잘린다는 보고가 있을 때(L-23 · L-25 가 그 잘림의 뒤처리다).

### 닫힘 (2026-10-06)

**없앴다.** 띄운 에이전트가 max tokens 를 정하지 않으면 포크의 `LlmModel` 에도 값이 없고, 클라이언트가 자기 config 의
`maxTokens` 를 쓴다(`d8b24946`). 고치기 전에 실패하는 테스트는 `SubagentLlmDefaultsTest.anUnsetParentMaxTokensStaysUnset` 이다.

**재지 않았던 값을 쟀다 (규칙 다섯).** "싣지 않는다" 의 뜻은 두 in-tree 클라이언트에서 같다 —
`modelConfig.getMaxTokens().orElse(config.getMaxTokens())`(`AnthropicLlmClient:377`, `OpenAILlmClient:403`,
`OpenAIResponsesRequestFactory:129`, 2026-10-06). 그 config 의 기본값도 4096 이고, **어느 설정 표면도 그 값을 정하지 못한다**
(`LlmClientFactory:112` 와 `AimonLlmAutoConfiguration:256` 의 주석이 그렇게 적고 있고, main 에서 config 빌더의 `maxTokens(` 를
부르는 곳은 0건이다 — `\.maxTokens(` 와 `::maxTokens` 로 셌다).

**그래서 항목보다 좁았다 (규칙 셋).** CLI 와 스타터 배포는 고치기 전에도 뒤에도 4096 을 보낸다. 상수가 이기던 것은
`AnthropicConfig` · `OpenAIConfig` 를 손으로 조립해 `maxTokens` 를 바꾼 임베더의 값과, 자기 기본값을 가진 외부 `LlmClient` 구현의
값이다 — 그 배포에서 메인 요청은 설정한 한도로, 포크는 4096 으로 나갔다. 그 상수에 근거를 적은 주석 · 설계 문장 · `.claude/rules/`
항목은 없었다(`request-parameters.md` §8 이 "남은 것" 으로만 적어 두었다).

**확인하지 않은 것.** 라이브 요청으로 보지 않았다 — 클라이언트의 폴백은 소스에서 읽었다. 트리거로 적혀 있던 "4096 에서 잘린다" 는
CLI · 스타터에서 이 변경으로 달라지지 않는다. 그 값을 설정 표면에 열지는 이 항목의 일이 아니다.

## EE-87 — 이번에 생긴 조립 옵션 둘에는 설정 키가 없다 · **열림** *(트리거 대기)*

*(2026-10-05 등록. 출처는 EE-5 · EE-45.)*

**무엇을.** `GraalJsWorkflowTool.Builder.scriptAttributeKeys`(EE-45)와 로컬 내용 해시 etag
(`ExecutionEnvironmentSpec.Builder.contentHashStamps`, EE-5)를 CLI · 스타터 설정으로 내릴지 정한다.

**왜.** 둘 다 프로그램으로 조립할 때만 정할 수 있다. CLI 에서 워크플로 단계에 속성을 주는 길은 등록된 정의뿐이고 가이드가
그렇게 말한다. `contentSearch` 도 스펙 전용이라 선례는 "스펙에 둔다" 쪽이다.

**언제 다시 볼까.** 초 단위 mtime 파일 시스템 위의 CLI · 스타터 배포가 생길 때, 또는 CLI 에서 스크립트 속성이 필요하다는 요청이
올 때.

## EE-88 — `StdioMcpTransport` 의 대기 둘은 `requestTimeout` 이 세지 않는다 · **닫힘** *(2026-10-06)*

*(2026-10-05 등록. 출처는 `mcp` 훅 timeout 작업 `28b1e3bc`.)*

**무엇을.** stdio MCP 요청이 `requestTimeout` 안에 반드시 돌아오게 한다.

**왜.** [`spring-boot-starter-open-items.md`](spring-boot-starter-open-items.md) 의 B-6 은 *"모든 `sendRequest` 는
`requestTimeout` 안에 돌아온다"* 를 근거로 닫혔다. 그 문장은 적힌 것보다 좁다: 전송은 `ready()` 를 폴링한 뒤 **블로킹
`readLine()`** 을 부르므로 부분 줄을 쓴 서버는 무기한 막고, `synchronized sendRequest` 모니터를 기다리는 시간은 세지 않는다.
소스를 읽은 것이고 부분 줄 서버로 돌려 보지는 않았다(규칙 셋). 훅 경로에서는 바깥 그물이 끝내고 가드는 막는다. 도구 호출
경로에서 무엇이 끝내는지는 보지 않았다.

**어디** *(2026-10-05)* — `mcp/**/StdioMcpTransport.java` 의 응답 읽기와 `sendRequest`.

**언제 다시 볼까.** MCP 서버가 멈춘 채 도구 호출이 돌아오지 않는다는 보고가 있을 때, 또는 B-6 의 결론을 다른 결정의 근거로
인용하려 할 때.

### 닫힘 (2026-10-06)

**두 대기 모두 `requestTimeout` 이 센다** (`e8e6b4dd`). 읽기는 `available()` 이 말한 바이트만 읽고 `0x0A` 에서 자른 뒤 UTF-8 로
푼다 — `Reader` 는 반쯤 온 멀티바이트 문자에서도 막을 수 있어 바이트 단에서 했다. `synchronized` 는 시한 있는 `tryLock` 이
되었다. 락을 기다리다 끝난 요청은 "never sent" 라고 말한다. 두 대기는 이제 인터럽트에도 끝난다
— 그래서 `mcp` 훅의 `timeout` 이 그것을 끊는다(가이드 두 언어와 `McpActionExecutor` javadoc 이 반대로 적고 있었다).

**줄 중간에서 timeout 난 뒤.** 부분 줄 버퍼는 요청이 아니라 전송의 것으로 두었다. 늦게 온 나머지는 버려진 프레임을 완성하고 다음
요청이 id 불일치로 버린다. timeout 에서 버퍼를 비웠다면 그 나머지가 한 줄로 파싱됐을 것이다 — 테스트가 고정한다.

**읽은 것을 돌려 봤다 (규칙 셋).** 재현 테스트 다섯이 고치기 전 전부 실패했다(`StdioMcpTransportRequestTimeoutTest`). 전제는
적힌 대로 참이었고 셋이 더 넓었다.

- **항목이 "보지 않았다" 고 적은 도구 호출 경로에서는 아무것도 끝내지 않는다.** `McpTool` 은 `getInterruptBehavior()` 를 덮지
  않아 `NON_INTERRUPTIBLE` 이고, `DefaultToolExecutor.execute` 는 시한 없이 동기로 부른다. 사용자 취소는 `requestTimeout` 을
  끝까지 기다린다. 자기 시한을 가진 것은 `RoutineExecutor` 뿐인데 그 `cancel(true)` 도 옛 대기에는 닿지 않았다
- **`NON_INTERRUPTIBLE` 은 병렬화 대상이다.** 멈춘 서버 하나로 가는 병렬 호출 N 개는 정확히 그 모니터에서 기다렸고, 고치기 전
  N × `requestTimeout` 이 걸렸다(지금은 많아야 2 ×)
- **셋째 대기가 있다 — 요청의 write.** 고치지 않았다(EE-89)

**동작이 바뀐 자리.** 전송을 기다리는 시간에 상한이 생겼다 — `requestTimeout` 하나다. 느리지만 멀쩡한 서버에서, 앞선 요청들이
그보다 오래 걸리면 전에는 늦게 성공하던 병렬 호출이 "never sent" 로 실패한다. 쓰인 요청은 전과 같이 시한 전체를 갖는다.

**닫으면서 낸 회귀 하나를 리뷰가 재현했다 (규칙 다섯).** 첫 수정은 두 대기를 **호출 시점부터의 한 예산**으로 셌다. 400ms 걸리는
서버 · 시한 1초 · 호출자 넷에서, 전에는 넷이 다 성공했는데 둘이 실패했고 그중 하나는 **쓰이고 서버가 실행한 뒤** 평범한 timeout 으로
보고됐다 — 호출자는 그것을 "쓰이지 않았다" 와 구별할 수 없고, 다시 시도하면 부작용이 두 번 난다. 재현 테스트 다섯은 전부 **멈춘
서버**를 썼고, 느리지만 답하는 서버에는 하나도 닿지 않았다. 두 대기를 따로 세도록 고쳤다(`c0be3fa8`,
`aRequestThatWaitedItsTurnStillHasAWholeRequestTimeoutToBeAnsweredIn`). 같은 리뷰가 하나 더 찾았다: 292년을 넘는 `requestTimeout`
은 `Duration.toNanos()` 가 `try` 밖에서 `ArithmeticException` 을 던졌다 — CLI 는 그 값을 `Duration.ofSeconds(n)` 으로 만든다. 포화시켰다.

**확인하지 않은 것.** macOS 에서만 돌렸다(테스트는 Windows 에서 꺼져 있다) — `available()` 의 파이프 동작은 플랫폼마다 다를 수
있다. 요청 도중 죽은 프로세스는 여전히 timeout 을 끝까지 기다린다(`available()` 은 EOF 를 말하지 않는다. 유계이고 전과 같다).

---

## EE-89 — stdio MCP 요청의 write 는 `requestTimeout` 이 세지 않고, 멈춘 MCP 도구 호출은 취소할 수 없다 · **닫힘** *(2026-10-06)*

*(2026-10-06 등록. 출처는 EE-88 착수.)*

**무엇을.** (1) 요청 프레임을 쓰는 `stdin.write` 를 `requestTimeout` 아래에 둔다. (2) `McpTool` 의 인터럽트 동작을 정한다.

**왜.** (1) 그 write 는 블로킹 파이프 쓰기다. 임시 프로브에서 `sleep` 만 하는 서버에 2 MB 요청을 보내니 `requestTimeout` 300ms 에
5초 뒤에도 막혀 있었다 — 파이프 버퍼보다 큰 프레임을 stdin 을 읽지 않는 서버에 보낼 때다.
[`spring-boot-starter-open-items.md`](spring-boot-starter-open-items.md) 의 B-6 이 기대는 *"모든 `sendRequest` 는 `requestTimeout`
안에 돌아온다"* 는 EE-88 뒤에도 이만큼 좁다. (2) EE-88 뒤로 전송의 대기는 인터럽트에 끝나지만 `McpTool` 은 `NON_INTERRUPTIBLE`
이라 아무도 인터럽트하지 않는다 — 사용자 취소는 `requestTimeout` 까지 기다린다. `THREAD_INTERRUPT` 로 선언하면 취소는 듣지만
MCP 도구가 병렬화에서 빠진다(`DefaultParallelToolDispatcher.isParallelizableInterrupt`,
[`interrupt-open-items.md`](interrupt-open-items.md) 4번의 전제).

**처방은 적지 않는다 (규칙 다섯).** (1) 은 쓰는 스레드가 필요하고, 반쯤 쓴 프레임이 스트림을 망치므로 timeout 에서 프로세스를
죽일지도 함께 정해야 한다. 적용해 보지 않았다.

**어디** *(2026-10-06)* — `modules/aimon-core/src/main/java/at/aimon/core/mcp/transport/StdioMcpTransport.java` 의 `:186` · `:304`,
`mcp/**/McpTool.java`. 클래스 javadoc 과 `docs/design/integration/mcp-tool.md` §7.1 이 (1) 을 적어 두었다.

**언제 다시 볼까.** 큰 인자를 받는 MCP 도구가 멈춘 서버에서 돌아오지 않는다는 보고가 있을 때, 멈춘 MCP 호출을 취소할 수 없다는
보고가 있을 때, 또는 B-6 의 결론을 다른 결정의 근거로 인용하려 할 때.

### 닫힘 (2026-10-06)

**(1) write 는 쓰기 스레드가 하고, 요청은 그것을 `requestTimeout` 까지 기다린다.** 세 대기(전송 · write · 응답)를 따로 센다 —
EE-88 이 값을 치르고 배운 것(쓰인 요청은 시한 전체를 갖는다)을 그대로 두었다. 그래서 호출 하나의 상한은 시한의 **세 배**이고,
서버가 프레임을 곧바로 읽는 보통의 경우에는 EE-88 이 적은 두 배다. write 의 대기도 인터럽트에 끝난다.

**항목이 함께 정하라고 한 것 — timeout 에서 프로세스를 죽이는가 — 의 답은 "죽이지 않는다" 다.** 항목은 *"반쯤 쓴 프레임이
스트림을 망치므로"* 라고 적었고, 그것은 쓰기를 **끊을 때**만 참이다. 끊지 않았다: 그 프레임은 EE-88 의 부분 줄 버퍼와 같이
요청이 아니라 전송의 것이 되어 쓰기 스레드에서 마저 쓰이고, 전송은 그때까지 잡혀 있다(뒤의 요청은 "never sent"). 그러려면
전송의 잠금을 **잡은 스레드가 아닌 쪽이 풀 수 있어야** 해서 `ReentrantLock` 이 세마포어가 되었다. 서버가 다시 읽으면 프레임은
온전히 도착한다 — 그래서 write 에서 끝난 요청은 "쓰이지 않았다" 고 말하지 않는다. 죽이는 쪽을 버린 이유는 느린 서버다:
앞 요청이 timeout 나고도 일하고 있는 서버는 stdin 을 읽지 않고 있을 뿐 멀쩡하다.

**읽은 것을 돌려 봤다 (규칙 셋 · 다섯).** `StdioMcpTransportWriteTimeoutTest` 의 일곱 가운데 여섯이 고치기 전에 실패했다.
일곱째는 **통과해야 하는 쪽**이다 — 파이프보다 큰 프레임을 읽는 서버에 보내는, 조이기 전에 되던 입력(2026-10-06 배치가
규칙 다섯에 붙인 줄). 고친 뒤 전부 초록이고 EE-88 의 여덟도 그대로 초록이다.

**돌려 보니 하나가 더 있었다 — `close()` 도 돌아오지 않았다.** 프로세스의 stdin 은 `BufferedOutputStream` 이고 멈춘 write 가
그 모니터를 쥐고 있어, `close()` 의 `stdin.close()` 가 그 뒤에 줄을 서고 `process.destroy()` 에 닿지 못했다. 멈춘 MCP
서버 하나가 런타임의 종료를 붙든다. 항목 어디에도 없던 것이고, 재현 테스트의 `finally` 가 돌아오지 않아서 나왔다
(`closeEndsAStalledWriteInsteadOfQueueingBehindIt`). 이제 write 가 떠 있으면 프로세스를 먼저 끝내고 stdin 은 그 뒤에 닫는다.

**(2) `McpTool` 은 `COOPERATIVE` 를 선언하고 신호를 직접 듣는다.** 항목이 본 갈림(취소를 듣지 못하거나, 병렬화에서 빠지거나)
에는 셋째가 있었다. 호출이 떠 있는 동안 실행의 `CancellationSignal` 에 리스너를 걸고, 신호가 서면 **자기 스레드를
인터럽트**한다 — `McpActionExecutor` 의 `CallDeadline` 과 같은 모양이다(보내는 쪽과 거두는 쪽이 배타적이고, 자기가 세운
플래그는 돌려주기 전에 지운다). 신호는 세 실행 경로 모두에서
`ToolContext` 에 있다(`OrcaAgentExecutor` · `DefaultSubagentExecutor` · `RoutineExecutor` — `InterruptToolKeys.CANCELLATION_SIGNAL`
을 넣는 자리를 셌다). `McpToolInterruptTest` 의 여섯 가운데 셋이 고치기 전에 실패했다.

[`interrupt-open-items.md`](interrupt-open-items.md) 4번의 전제 — 워커에서 보이는 인터럽트 플래그는 그 워커에 대한 실제
인터럽트뿐이다 — 는 이 변경이 **건드리는** 전제다. 깨지지 않는다고 본 근거와 그 한계는 그 항목에 적었다.

**동작이 바뀐 자리.** 큰 요청을, `requestTimeout` 보다 오래 stdin 을 읽지 않는 서버에 보내면 전에는 서버가 돌아올 때까지
기다렸다가 성공했고 이제는 시한에서 실패한다(프레임은 마저 쓰이고 서버는 그것을 받는다). 취소된 실행의 MCP 호출은
`MCP tool interrupted: <사유>` 로 끝난다. stdio 서버마다 스레드가 하나 는다(첫 프레임에서 뜬다).

**이 항목과 EE-88 이 함께 틀린 전제 하나 (규칙 둘 · 여섯) — MCP 도구는 병렬로 돌지 않는다.** EE-88 은 *"`NON_INTERRUPTIBLE` 은
병렬화 대상이다"* 라고 적었고, 이 항목은 *"`THREAD_INTERRUPT` 로 선언하면 MCP 도구가 병렬화에서 빠진다"* 를 갈림으로 삼았고,
나는 그 위에 "`COOPERATIVE` 라서 병렬 디스패치에 남는다" 를 얹어 javadoc · 설계 문서 · CHANGELOG · PR 본문에 적었다. 셋 다
`isParallelizableInterrupt` **한 조건만** 읽은 것이다. 게이트의 다른 조건은 `ConcurrencyBehavior.CONCURRENT_SAFE` 이고
`McpTool` 은 그것을 선언하지 않는다(기본값 `SEQUENTIAL`; main 소스에서 `CONCURRENT_SAFE` 를 돌려주는 도구는 다섯이고 MCP 는
없다). 종단 테스트를 병렬 디스패처에 올리려다 알았다 — 올릴 수가 없었다. 같은 서버로 가는 **동시** 호출은 있다(세션과
포크가 런타임의 클라이언트를 함께 쓴다). 그것은 병렬 디스패치가 아니고, EE-88 의 N × 계산은 그 경로에 대해서는 맞다.
선언은 `COOPERATIVE` 로 둔다 — 오늘은 `THREAD_INTERRUPT` 와 차이가 없고, 이유는 설계 문서 §3 에 고쳐 적었다.

**종단 테스트를 더했다 (2026-10-06).** `McpToolCancellationEndToEndTest` 가 `McpTool` → `DefaultMcpClient` → `StdioMcpTransport`
를 실제 프로세스 위에서 잇는다: 답하지 않는 도구 호출이 신호에 끝나고, 스레드에 플래그가 남지 않고, 같은 전송으로 가는
다음 호출이 답을 받는다. `main` 의 `McpTool` 로 바꿔 돌리면 실패한다(20초 시한을 기다린다).

**B-6 의 문장은 이제 이렇게 읽는다.** *"모든 `sendRequest` 는 `requestTimeout` 안에 돌아온다"* 가 아니라 **세 배 안에**
돌아온다. 그 결론을 인용하려면 이 숫자로 한다.

**확인하지 않은 것.** macOS 에서만 돌렸다(테스트는 Windows 에서 꺼져 있다). 테스트의 프레임(256 KB)은 Linux 의 기본 파이프
버퍼(64 KB)보다 크지만 거기서 돌려 보지는 않았다(PR 의 CI 가 Linux 에서 돈다). 서버의 **자식**이 파이프를 물고 있으면 프로세스를 끝내도 멈춘 write 는 끝나지 않는다 — `close()` 는
돌아오지만 데몬 쓰기 스레드 하나가 남는다. 멀쩡한 write 가 떠 있는 바로 그 순간의 `close()` 는 서버를 우아하게가 아니라
강제로 끝낸다(창은 write 한 번의 길이다). *(머지 전 리뷰에서 닫았다: `close()` 는 떠 있는 write 를 200ms 까지 기다려 보고,
그래도 끝나지 않은 것만 멈춘 것으로 본다. 경합을 재현하는 테스트는 없다 — 창이 write 한 번이라 결정적으로 만들 수 없었다.)*

**독립 리뷰 (2026-10-06, 착수한 쪽이 아닌 눈으로).** permit 의 회계(모든 출구에서 정확히 한 번)와 `McpTool` 의 리스너 ·
플래그는 흠을 찾지 못했다. 둘이 나왔다. (1) `close()` 가 `writeInFlight` 를 본 **뒤에** 시작된 write 가 멈추면 `close()` 는
여전히 그 뒤에 줄을 섰다 — 재현하지는 못했고 읽은 것이다. 이제 stdin 은 언제나 쓰기 스레드에서 닫는다. 둘째 리뷰가 그
변경의 값을 짚었다: 닫힘이 쓰기 스레드로 가면서 입력의 끝이 종료 신호보다 **뒤에** 갈 수 있게 됐다(`main` 은 닫고 나서
보냈다 — 기다리지는 않았으므로 유예는 그때도 없었다). `close()` 는 이제 그 닫힘을 200ms 까지 기다린 뒤 신호를 보낸다. (2) 설계 문서가
*"신호가 아닌 인터럽트는 지우지 않는다"* 를 조건 없이 적었는데, 신호가 선 호출 도중의 것은 지운다. 문장을 고쳤다.

## EE-90 — `BashSubcommandPredicate.tokenize` 의 재귀는 모델이 고른 깊이만큼 내려간다 · **닫힘** *(2026-10-06)*

*(2026-10-06 등록. 출처는 EE-85 의 곁가지를 프로브로 돌린 것.)*

**무엇을.** `preTool` · `postTool` 의 `Bash(…)` matcher 가 명령을 토큰화할 때 중첩 깊이와 입력 길이에 상한을 둔다.

**왜.** matcher `Bash(rm -rf*)`, 기본 스택의 스레드, macOS aarch64 · JDK 17 에서 쟀다(임시 프로브).

| 모양 | 크기 | 결과 |
|---|---|---|
| 중첩 `$(` × 12,000 | 36 KB | 통과, 273ms |
| 중첩 `$(` × 14,000 | 42 KB | `StackOverflowError` |
| 평평한 반복(`$(x) `) | 256 KB | 약 5ms |
| 중첩 × 4,000, 단계마다 100자 | 412 KB | 통과, 1.1초 |
| 중첩 × 8,000, 같은 패딩 | 824 KB | `OutOfMemoryError`(테스트 힙 2 GB) |

**`BashTool.MAX_COMMAND_LENGTH`(32,768)는 이것을 막지 않는다** — 그 검사는 `execute()` 안에 있고(`BashTool:265`) `preTool` 훅은 그
앞에서 돈다. 그러니 도구 호출 하나로 닿는다. 가드는 막는 쪽으로 실패한다고 EE-85 가 적었는데, **그 끝은 다시 돌려 보지 않았다** —
프로브가 본 것은 predicate 가 던지는 것까지다(규칙 셋). `Error` 가 훅 실행기의 어느 catch 에 닿는지가 착수할 때 먼저 볼 값이다.
제곱 복사는 모델 출력이 닿을 크기에서 1초 아래다.

**어디** *(2026-10-06)* — `skill/hook/declarative/predicate/BashSubcommandPredicate.java` 의 `tokenize`(`:124` 가 진입점).

**언제 다시 볼까.** 스레드 스택이 더 작은 플랫폼(Linux 기본값은 재지 않았다)에 배포할 때, 또는 `failOpen` · `postTool` 훅을 감사에
쓰는 배포가 생길 때 — 그 훅이 죽으면 그 호출은 기록 없이 지나간다.

### 닫힘 (2026-10-06)

**먼저 볼 값 — `Error` 가 닿는 곳.** `DefaultHookExecutor.awaitHook` 의 `ExecutionException` 분기이고 `onThrown` 이 받는다.
`FAIL_CLOSED` 를 선언한 훅은 BLOCKED, 나머지는 `policy.onException` — 출하 정책에서는 성공(WARN)이다. EE-85 가 적은 대로였다.
가드 쪽은 읽기만 한 것이 아니다: `DeclarativeGuardNotRunTest` 와 `DenyGuardFailOpenTest` 가 **실제 overflow** 를 256 KB 스택의
풀로 실행기까지 태우고 있었다(고치기 전 초록). `postTool` 쪽은 그 분기를 읽었고, 태운 것은 훅 본문까지다.

**상한은 둘이다.** 64단계보다 깊거나 65,536자를 넘는 명령은 나누지 않는다. 깊이는 `$(` 만이 아니라 큰따옴표와 백틱의 재귀도
센다. 길이는 `Bash` 가 실행하는 최대(32,768)의 두 배로 잡았다 — 실행될 수 있는 명령은 전부 여전히 나뉜다(짝 없는 따옴표의 읽기는 EE-92 가 바꿨다). 상한 안의 최악
(64단계 × 64 K)은 2초 아래로 고정했다 — **분할기의** 시간이다. 조각을 글롭에 대는 시간은 따로였고 묶여 있지 않았다(EE-92 의
닫힘에 적었다).

**처방에는 절반이 빠져 있었다 (규칙 다섯) — 넘었을 때 무엇이라고 답하는가.** 후보는 셋이었고 둘은 처방을 적용한 채로
결함을 남긴다.

| 답 | 결과 |
|---|---|
| 맞지 않는다 (기존 폴백처럼 전체를 한 조각으로) | `$(` 를 65번 겹친 `rm -rf` 가 모든 `Bash(…)` 가드를 비켜 간다. 셸은 그 명령을 실행한다. **고치기 전보다 나쁘다** — 전에는 `Error` 가 가드를 닫았다 |
| 던진다 (`Error` 대신 예외) | 가드는 전과 같이 막는다. `postTool` · `failOpen` 은 전과 같이 기록 없이 지나간다 — 이 항목이 트리거로 적은 그 결과가 남는다 |
| **맞는다** | 훅에게 묻는다. `deny` 는 막고, `command` handler 는 전체 명령을 받아 정하고, `postTool` 감사는 돈다 |

셋째로 했다. 매처 문법에는 부정이 없어 매처가 정하는 것은 "이 훅에게 물을지" 뿐이므로, 볼 수 없을 때 묻는 쪽은 훅을 **더**
돌릴 뿐 어떤 판정도 대신하지 않는다. 미종결 따옴표의 폴백은 건드리지 않았다(아래 EE-92).

**재현 테스트.** `BashSubcommandPredicateTest` 에 일곱을 더했고 넷이 고치기 전에 실패했다(256 KB 스택에서 20,000단계 —
`StackOverflowError`). 나머지 셋은 통과해야 하는 쪽이다: 상한까지는 여전히 **나뉜다**(맞지 않는 글롭은 여전히 맞지 않는다).
`DeclarativePostToolHookTest` 에 감사 명령이 도는 것을 더했다.

**실제 overflow 에 기대던 테스트 넷을 다시 겨눴다.** 그 입력은 이제 overflow 하지 않는다. `DeclarativeGuardNotRunTest` 는
`Error` 를 던지는 술어로 실행기의 분기를 계속 붙들고, 같은 입력이 이제 가드의 액션까지 간다는 테스트를 옆에 두었다.
`DenyGuardFailOpenTest` 의 셋은 같은 명령이 `deny` 자신에게 거절되는 것을 단언한다.

**재지 않은 것.** 표의 `OutOfMemoryError`(824 KB)는 재현하지 않았다 — 길이 상한이 그 크기에 닿지 않게 한다는 것은 읽은
것이다. Linux 의 스택 깊이는 여전히 재지 않았고, 64단계에서는 물을 필요가 없어졌다. `Bash` 라는 이름으로 등록된 **다른**
도구(샌드박스 제공자의 것)가 65,536자보다 긴 명령을 실행한다면 그 명령은 언제나 매치된다 — 그런 도구가 있는지는 보지 않았다.

**착수하다 나온 것.** 폴백을 읽으려고 돌린 프로브에서 가드를 비켜 가는 평범한 입력이 나왔다 — EE-92.

## EE-91 — 롤링 업그레이드에서 모르는 enum 이름에 엄격한 디코더가 더 있다 · **열림** *(트리거 대기)*

*(2026-10-06 등록. 출처는 EE-83 착수.)*

**무엇을.** 아래 디코더들이 모르는 이름을 어떻게 읽을지 각각 정한다.

**왜.** EE-83 은 `CompletionReason` 만 고쳤다. 같은 모양이 남아 있다 — 값을 더한 새 노드의 프레임을 옛 노드가 읽지 못한다.

- `AgentExecutionEventPayload` 의 `InterruptReason.valueOf` · `RejectReason.valueOf` — 종료 프레임 `InterruptedAt` · `RejectedAt`
  이 버려진다(EE-83 이 적은 "종료 이벤트를 잃은 구독자" 와 같은 결과다)
- `IdempotencyEntry.Status.valueOf` — redis · mongodb 코덱과 `PostgresIdempotencyStore:348`(리뷰가 셋째를 찾았다)
- `SignalKind.valueOf`(`TurnResultPayload` javadoc 이 이미 적어 두었다)
- `StepOutcomeCodec:108` 의 `CompletionReason.valueOf` — **의도적으로 엄격하다.** 잡아서 이름을 넣어 다시 던지고, 깎아 읽을
  성공 플래그가 없다. `BLOCKED` 는 enum 의 첫 릴리스 뒤에 생긴 포크 사유이므로 노출은 실제로 있었다. 반박할 것은 코드가 아니라
  그 엄격함의 이유다(규칙 다섯)

호출자와 소비자는 세지 않았다 — 이름을 읽은 것이다(규칙 여섯: 착수할 때 먼저 센다).

**덧붙임 (2026-10-06, 착수하려다 멈췄다).** 같은 파일에 목록에 없는 것이 하나 더 있다 —
`AgentExecutionEventPayload` 의 `SubagentTaskCompleted.Outcome.valueOf`(`:395`). 그리고 이 항목은 "한 줄씩 느슨하게"
로 끝나지 않는다. EE-83 이 쓸 수 있었던 **거친 값**(`COMPLETED` / `ERROR`)이 여기 enum 들에는 없다:
`InterruptReason` 에는 "모름" 에 해당하는 값이 없어 어느 것을 골라도 구독자에게 거짓 사유를 말하게 되고,
`IdempotencyEntry.Status` 는 두 값의 뜻이 반대라(`IN_FLIGHT` ↔ `DONE`) 틀린 쪽으로 읽으면 턴이 중복 실행되거나
영영 기다린다 — 엄격한 것이 맞을 수 있다. 그래서 결정 항목이다(규칙 넷). 같은 날 생긴
`ScheduledTaskInterruptCodec`(Mongo)은 처음부터 느슨하게 읽는다 — 거기서는 사유가 라벨일 뿐이라 거친 값
(`TASK_CANCELLED`)이 있었다.

**어디** *(2026-10-06)* — `aimon-session-routing` 의 `internal/AgentExecutionEventPayload.java`, redis · mongodb 의
`IdempotencyEntryCodec`, `aimon-core` 의 `StepOutcomeCodec.java:108`.

**언제 다시 볼까.** 그 enum 들 가운데 하나에 값을 더할 때 — EE-83 과 같이 그 변경보다 **한 릴리스 앞서** 나가야 한다.

### 일부 착수 (2026-10-06) — `InterruptReason` 은 새 값으로 읽는다

`InterruptedAt` 의 사유만 고쳤다. `InterruptReason.UNKNOWN` 과 `InterruptReason.fromWireName(String)` 을 들였고,
`AgentExecutionEventPayload` 가 그것으로 읽는다. 고치기 전에는 테스트
(`interruptedAtWithAnUnknownReasonIsStillDelivered`)가 `No value present` 로 실패했다 — 프레임이 통째로 버려졌다.

**왜 기존 값이 아니라 새 값인가.** `CompletionReason` 에는 거친 값(`ERROR`)이 있었다. 여기에는 없다 — 아홉 값이
전부 "무슨 일이 있었다" 를 말하므로 어느 것을 골라도 구독자에게 거짓 사유가 간다.

**새 값이 스스로 이 항목의 모양이 되지 않는 이유.** `UNKNOWN` 도 옛 노드가 모르는 이름이다. 그런데 **아무도
`UNKNOWN` 을 사유로 줄 수 없으므로** 그 이름은 와이어에 실리지 않는다. 이것은 처음에 javadoc 의 한 문단으로만
지켜졌고, 리뷰가 그 자리를 짚었다(아래). 지금은 호출자가 사유를 고르는 진입점 — `LiveSession.interrupt` 와
`SessionRouter.interrupt` — 이 `InterruptReason.requireGivable` 로 거절한다.

읽은 사유를 다시 내보내는 경로는 **없다.** EVENT 수신자도 EVICT 수신자도 디코드한 프레임을 노드 로컬 publisher 에만
넘기고, 버스로 릴레이되는 것은 턴 자신의 리스너에서 나온 프레임뿐이다. 사유를 영속하는 코덱도 없다. 이름이 와이어에
닿는 길은 호출자가 그것을 `interrupt` 에 넘기는 것 하나였고, 그 길을 막았다.

호출자를 셌다(규칙 여섯). `InterruptReason` 값으로 분기하는 곳은 둘이다 — `DefaultSessionRouter` 의
`reason == InterruptReason.SESSION_RELEASED` 와, `src/main` 에 있는 testkit 의 계약 테스트 하나
(`AbstractMultiNodeSessionContractTest` 의 `== HOLDER_LOST`). 전수 `switch` · `EnumMap` · `values()` 소비자는 없어서
값을 더해도 컴파일이 깨지는 곳이 없다.

#### 독립 리뷰가 찾은 것 (2026-10-06)

심각한 것은 없었고 변이 여섯은 전부 잡혔다. 다섯 건 가운데 무게가 있는 것은 하나다.

1. **안전 논거가 강제되지 않는 전제 위에 있었다.** "아무도 `UNKNOWN` 으로 끊지 않는다" 는 주석이었고, 이 커밋이
   함께 들인 공개 `fromWireName` 은 그 전제를 실수로 깨기에 딱 좋은 도구였다 — `valueOf(param)` 이 던지던 자리에
   "너그러운 대체물" 로 넣으면 오타 하나가 `UNKNOWN` 인터럽트가 되고, 옛 노드는 그 종료 프레임을 버린다. **이 항목이
   없애려던 바로 그 실패를, 고치기 전보다 나쁘게.** 진입점 둘에서 `IllegalArgumentException` 으로 거절한다.
   코디네이터에서는 거절하지 않았다 — 거기는 원격에서 온 사유도 지나가므로, 거절은 곧 **인터럽트를 버리는 것**이 된다.
   같은 이유로 `parseReason` 은 와이어에서 온 문자열 `"UNKNOWN"` 을 읽지 못하는 이름과 같이 읽는다.
2. 이 기록의 두 문장이 틀려 있었다 — 재발행 경로가 있다고 적었고(없다), 분기하는 곳을 하나로 셌다(둘). 위에 고쳤다.
3. 리더의 "이름 없음 → `UNKNOWN`" 분기는 유일한 호출자에서 닿지 않는다. 사유 필드가 **아예 없는** `InterruptedAt` 은
   여전히 깨진 프레임으로 버려진다. 디코더 주석에 적었고 동작은 그대로다.
4. 도구 셋(`BashTool` · `GrepTool` · `WebFetchTool`)은 신호에 사유가 **없을 때** `"UNKNOWN"` 이라는 글자를 찍는다.
   enum 상수와 글자가 같아졌다. 진입점이 막혀 있어 두 뜻이 만날 길은 없지만, 고치지 않았다.

**손대지 않은 것.**

- `DefaultSessionRouter.parseReason` — INTERRUPT · EVICT 신호의 사유를 읽고, 모르는 이름을 **`USER_SIGINT`** 로 읽는다.
  이 항목이 피하려던 "거짓 사유" 가 이미 거기 있다. `SessionRouterEvictSignalTest` 가 그 값을 고정하고 있어
  (*"EVICT with unparseable payload reason falls back to USER_SIGINT"*) 바꾸면 관측되는 이벤트가 바뀐다. 결정이 먼저다.
  보이는 결과가 하나 있다: 새 사유가 두 레일로 함께 오면 새 노드의 구독자는 같은 중지에 대해 종료 프레임을 **둘** 볼
  수 있고 사유가 서로 다르다 — 릴레이된 EVENT 는 `UNKNOWN`, EVICT 가 합성한 것은 `USER_SIGINT`.
- `RejectReason.valueOf` · `SubagentTaskCompleted.Outcome.valueOf` — 여전히 엄격하다. 프레임이 버려진다.
- `IdempotencyEntry.Status` · `SignalKind` · `StepOutcomeCodec` — 위에 적힌 그대로다.

## EE-92 — 큰따옴표 안의 아포스트로피 하나가 뒤따르는 명령을 `Bash(…)` 매처에게서 가린다 · **닫힘** *(2026-10-06)*

*(2026-10-06 등록. 출처는 EE-90 착수.)*

**무엇을.** 분할기가 명령을 토큰화하지 못했을 때 전체를 한 조각으로 보는 폴백이, 셸이 실행할 뒤 명령을 가리지 않게 한다.

**왜.** matcher `Bash(rm -rf*)` 로 쟀다(임시 프로브, macOS · JDK 21).

| 명령 | 조각 수 | 매치 |
|---|---|---|
| `echo ok; rm -rf /tmp/x` | 2 | 맞는다 |
| `echo "it's"; rm -rf /tmp/x` | 1 | **맞지 않는다** |
| `echo "it's" && rm -rf /tmp/x` | 1 | **맞지 않는다** |
| `true # don't` ⏎ `rm -rf /tmp/x` | 1 | **맞지 않는다** |

같은 모양(`rm -rf` 자리에 `echo REACHED`)을 `sh -c` 로 돌리면 둘째와 넷째 모두 뒤 명령이 실행된다 — 셋째는 돌리지 않았다.
`tokenize` 는 큰따옴표의 본문을 다시 토큰화하는데, 셸에서 큰따옴표 안의 `'` 는 글자이지만 거기서는 작은따옴표의 시작이다.
닫는 짝이 없으면 `TokenizeFailure` 이고 `splitSubcommands` 는 **명령 전체**를 한 조각으로 돌려준다. 주석(`#`)은 읽지 않는다.
그래서 `rm -rf` 로 시작하는 조각이 멀쩡히 있는데 매처가 보지 못한다.

[훅 가이드](../features/hook/hook-config-guide.md)는 *"우회를 막아야 하는 가드라면 글롭에 기대지 말라"* 고 이미 적는다.
그 문장이 예로 드는 것은 **표기**다(`sudo git push`, 공백 두 칸) — 적힌 글롭과 글자가 다른 명령이다. 이것은 글롭과 글자가
같은 조각이 가려지는 것이고, 모델이 일부러 고를 필요도 없다: 영어 문장을 `echo` 하면 된다. `deny` · `preTool` 가드에서는
막을 것이 지나가고, `postTool` 감사에서는 기록이 빠진다.

**처방은 적지 않는다 (규칙 다섯).** EE-90 이 상한에 쓴 답("볼 수 없으면 맞는다")을 여기 옮기면 `echo "it's fine"` 같은 흔한
명령이 모든 `Bash(…)` `deny` 에 걸린다 — 그 명령도 오늘 같은 폴백을 탄다. 본문의 실패를 그 본문에 가두는 것, 큰따옴표
안에서 `'` 를 글자로 읽는 것, 주석을 읽는 것이 후보이고 어느 것도 적용해 보지 않았다. `test_unterminatedQuote_fallsBackToSingleSegment`
가 지금의 폴백을 고정하고 있다.

**어디** *(2026-10-06)* — `skill/hook/declarative/predicate/BashSubcommandPredicate.java` 의 `tokenize`(큰따옴표 분기)와
`splitSubcommands` 의 `catch`.

**언제 다시 볼까.** 지금 착수할 수 있다. 트리거를 기다리는 항목이 아니다 — `Bash(…)` `deny` 를 차단으로 쓰는 배포가 이미
가이드의 예제(`Bash(rm -rf /*)`)를 따라 있을 수 있다.

### 닫힘 (2026-10-06)

등록한 날 닫았다 — 같은 파일을 고치고 있었고, 트리거를 기다릴 항목이 아니었다.

**짝 없는 따옴표 · 백틱 · `$(` 는 글자로 읽고 계속 나눈다.** 그만두는 폴백(`TokenizeFailure`)은 없어졌다. 위에 적은 세 후보
가운데 어느 하나가 아니라 그 아래의 것을 고쳤다: 실패를 본문에 가두는 것도 `'` 를 큰따옴표 안에서만 글자로 읽는 것도
**어디서 실패했는지**에 답을 맡기는데, 주석과 here-document 의 아포스트로피는 최상위에서 실패한다.

**덜 맞추는 쪽으로는 틀리지 않게 했다 (2026-10-06 배치가 규칙 다섯에 붙인 줄 — 조이기 전에 통과하던 입력).** 가드에게
"통과하던 입력" 은 **맞던** 명령이다. 둘을 두었다. (1) 짝이 안 맞은 명령은 조각들과 함께 **전체도** 한 조각으로 둔다 — 전에
전체로 맞던 글롭(연산자를 건너 적은 것 포함)은 그대로 맞는다. (2) 주석은 따옴표와 치환을 읽지 않게 할 뿐 연산자에서는
여전히 나눈다. 처음에는 주석의 글을 버리게 썼고, 그 테스트(`echo hi # ; rm -rf x` 는 맞지 않는다)가 **고치기 전에 반대로
실패해서** 알았다: 오늘 그 명령은 맞는다. 버리면 분할기가 주석으로 읽고 셸은 그러지 않는 `#` 하나가 뒤 명령을 가린다.

**재현 테스트.** 위 표의 넷과 here-document · 닫히지 않은 `$(` · 백틱 — 다섯 테스트가 고치기 전에 실패했다. 통과해야 하는
쪽도 함께 있다: `echo "it's fine"` 은 여전히 `rm -rf*` 에 맞지 않고, 낱말 안의 `#` 는 주석을 열지 않는다. 훅 테스트 전체가
초록이다.

**처방이 연 것 하나를 닫았다.** 짝 없는 여는 표지마다 명령 끝까지 훑어야 짝이 없다는 것을 안다. 전에는 첫 실패에서
그만두었으므로 한 번이었고, 이제는 `$(` 를 32,000개 늘어놓으면 제곱이다. 그래서 상한이 셋이 되었다 — 짝 없는 것이 64개를
넘으면 EE-90 의 둘과 같이 나누지 않고 맞는다고 답한다(2초 아래로 고정).

**닫으면서 회귀를 하나 냈고, 독립 리뷰가 재현했다 (규칙 다섯).** 위의 (2)는 처음에 주석 읽기를 **하나뿐인** 읽기로 두었다.
주석 안에서는 `$(…)` 와 백틱도 읽지 않으므로, 분할기가 주석으로 읽고 셸은 그러지 않는 `#` 뒤의 치환이 사라졌다 —
`echo "x # $(rm -rf /)"` 는 `main` 에서 `rm -rf*` 에 맞고 그 구현에서는 맞지 않았다. 셸은 그 `rm` 을 실행한다. 리뷰어는
`main` 의 클래스와 작업 트리의 클래스를 나란히 놓고 생성한 명령 300만 개 × 글롭 12개(3,560만 쌍)를 돌려 1,727건을 찾았고,
전부 `#` 가 있었다. 내 테스트는 주석의 **결함 모양**(최상위 주석의 아포스트로피)만 썼다 — 직전 배치가 적은 바로 그 모양이다.
그리고 "덜 맞추지 않는다" 는 불변식을 문서 다섯 곳에 적어 놓고 **그 불변식을 재는 것은 하나도 돌리지 않았다.** 이제 주석
읽기는 첫 읽기에 **더해진다**(두 번 나누고 조각을 합친다). 같은 프로브를 고친 코드로 다시 돌려 0건이다. 불변식을 문장으로
적었으면 그것을 재는 도구가 있어야 한다 — 여기서는 옛 구현이 그 도구였다.

**같은 리뷰가 찾은 선재 결함 — 글롭의 역추적.** `*` 를 `.*` 로 옮긴 정규식은 `*a*b` 대 `a` 65,536자에 5초, `*a*a*b` 대 8,000자에
100초를 넘겼다(`main` 도 같다). 상한 안의 명령과 `*` 가 둘 이상인 글롭이면 닿는다. `NameOnlyPredicate.compileGlob` 이 두 `*`
사이의 리터럴을 첫 출현에 고정하게 했다. 의미가 같다는 것은 작은 알파벳의 글롭 363개 × 글 127개를 옛 번역과 전수 비교해
고정했고, 위의 프로브도 새 글롭으로 돌렸다.

**here-document 도 읽는다 (2026-10-06, 같은 날 뒤에).** 처음 닫을 때는 남겨 두었다: 본문의 아포스트로피가 뒤의 것과 짝지어져
그 사이의 줄을 인용으로 읽는다(`cat <<EOF` ⏎ `it's` ⏎ `EOF` ⏎ `rm -rf x` ⏎ `echo it's`). 그때는 읽기만 했고, 이번에 `sh` 로
돌려 뒤 명령이 실행되는 것을 봤다. 주석과 같은 자리에 넣었다 — 둘째 읽기가 `<<WORD` 다음 줄부터 `WORD` 인 줄까지를 글로
읽는다(`<<-` · 따옴표 친 낱말 · 한 줄에 연 여러 문서 포함, `<<<` 는 제외). **더하는** 읽기이므로 문서가 아닌 `<<` 를 문서로
잘못 읽어도 잃는 매치가 없다. 테스트 하나가 고치기 전에 실패했고, 차등 프로브는 생성기에 here-document 조각을 더해 다시
돌려 0건이다(3,550만 쌍).

**머지 앞의 둘째 리뷰 (2026-10-07) — 회귀는 없었고, 내가 넣은 상한이 평범한 스크립트를 막고 있었다.** 리뷰어는 `main` 대비
7,190만 쌍에서 0건을 다시 확인했다. 찾은 것은 반대 방향이다: "짝 없는 것 64개" 라는 셋째 상한은 `echo "it's line N"` **65줄**에서
넘었고, 그 스크립트는 모든 `Bash(…)` 글롭에 매치됐다 — `deny` 가드가 있는 배포에서는 아포스트로피가 든 문장을 65번 찍는
스크립트가 통째로 막힌다. `main` 에서는 맞지 않던 명령이다. 불변식("덜 맞추지 않는다")은 지켰고, 그 불변식만 쟀다:
**더 맞추는 쪽에도 값이 있다**는 것을 재는 것은 없었다. 상한이 막으려던 것은 개수가 아니라 짝을 찾아 훑는 일이었으므로 그것을
센다(`MAX_UNPAIRED_SCAN`, 읽기 한 번에 약 100만 자). 큰따옴표 안의 아포스트로피는 그 문자열 길이만큼만 들고, 닫히지 않은
`$(` 는 명령의 나머지만큼 든다. 500줄짜리 스크립트와 500줄 here-document 가 나뉘는 것을 테스트가 고정한다.

같은 리뷰가 "고쳤다" 고 적은 세 계열 안에서 여전히 가려지는 모양을 `sh` · `dash` · `zsh` 로 돌려 찾았다: 괄호 바로 뒤의 주석
(`(#it's` ⏎ `rm -rf x)`), 이스케이프된 공백 뒤의 `#` 가 뒤의 `<<` 를 끄는 것, 공백이나 `;` 가 든 따옴표 친 구분자(`<<'E F'`),
빈 구분자(`<<''`), 그리고 `$'it\'s'`. 다섯 다 고쳤고 테스트 넷이 고치기 전에 실패했다. 전부 **더하는** 둘째 읽기 안의 변경이라
차등 프로브는 그 조각들을 생성기에 넣고 다시 돌려 0건이다. 가이드의 문장은 "가리지 않는다" 에서 "가리지 않게 읽는다(셸 문법
전체를 아는 것은 아니다)" 로 낮췄다 — 찾아낸 다섯을 고친 것이지 그런 모양이 더 없다고 보인 것이 아니다.

**남은 것 — 고치지 않았다.** 표기를 바꾸는 우회(`sudo`, `/bin/rm`, 변수 대입 접두)는 가이드가 적은 대로 그대로다. 글롭은 셸
파서가 아니다.

## EE-93 — 도는 슬래시 명령은 인터럽트할 수 없다 · **열림** *(트리거 대기)*

*(2026-10-07 등록. 출처는 EE-80 설계 Q5 · Q4 와 그 리뷰.)*

**무엇을.** (1) 슬래시 명령을 인터럽트할 수 있게 할지 정한다. (2) 턴이 `onStart` 훅에 닿기 전 구간의 인터럽트를 받을지 정한다.

**왜.** EE-80 뒤로 턴의 코디네이터는 `onStart` 앞에서 공개된다. 슬래시 명령 턴은 그 `onStart` 에서만 그 신호를 읽고, 명령
자체는 `executeCommand` 가 따로 만든 코디네이터(아무도 세우지 않는다)로 돈다. 그래서 (a) 명령이 도는 동안의
`LiveSession.interrupt` 는 아무도 읽지 않는 신호를 세울 뿐이고, (b) 그동안 `LiveSessionStatus#isInterruptible` 은 `true` 다 —
이 값은 노드 사이로도 실린다(`StatusSnapshotPayload`). (c) 그 턴의 `onStop` 과 `/compact` 의 압축 훅은 신호를 받지 않는다.
둘째로, 실행기가 프롬프트를 렌더하고 전사를 여는 동안(`onStart` 앞)의 인터럽트는 전처럼 버려진다.

올린 코디네이터를 명령 흐름에도 쓰면 (a)~(c)가 한 번에 풀리지만 인라인 스킬의 도구가 선 신호를 보게 된다 — 그 자체로 정할
일이라 EE-80 에서는 하지 않았다.

**어디** *(2026-10-07)* — `agent/impl/orca/OrcaAgentExecutor.java`(`runTurn` 의 코디네이터 생성 `:1194`,
`executeCommand` `:2076`), `agent/session/DefaultLiveSession.java:461`(`interruptible`), `:879`(버려지는 인터럽트).

**언제 다시 볼까.** 오래 도는 슬래시 명령(포크 모드 스킬, `/compact`)을 사용자가 멈추지 못한다는 보고가 올 때, 또는
`isInterruptible` 을 제어 판단에 쓰는 호스트가 생길 때.

> **2026-10-07 — 값싼 절반 둘은 지었다. 명령을 인터럽트할 수 있게 하는 일은 하지 않았고, 항목은 그것으로 좁혀 남는다.**
> 제목도 그에 맞게 바꿨다(옛 제목: "슬래시 명령 턴은 `onStart` 뒤로 인터럽트할 수 없고, 턴은 `onStart` 앞에서도 닿지
> 않는다"). 설계와 그 뒤의 차이는 옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §7 · §13.
>
> **지은 것 하나 — 플래그가 사실을 말한다 ((b) 가 닫혔다).** `InterruptCoordinator#isClosed()` 가 생겼고(기본 구현은 `false`),
> `runTurn` 은 명령 흐름에 들어가기 전에 턴의 코디네이터를 닫는다 — 명령 흐름은 그 코디네이터에서 아무것도 읽지 않는다.
> `LiveSessionStatus#isInterruptible` 은 "코디네이터가 있고 아직 닫히지 않았다" 가 됐다. 그래서 명령 턴은 `onStart` 훅이
> 도는 동안만 `true` 이고, 명령이 도는 동안의 `interrupt` 는 아무도 읽지 않는 신호를 세우는 대신 닫힌 코디네이터의 no-op 이
> 된다. 덤으로 ReAct 턴이 일을 마치고 저장되는 짧은 구간도 `false` 가 됐다(전에는 닫힌 코디네이터를 들고 `true` 였다).
> 와이어 모양은 그대로다(`StatusSnapshotPayload` 의 `interruptible`, 같은 키 · 같은 타입) — 섞인 클러스터에서 옛 노드와 새
> 노드가 그 두 구간의 **값**만 다르게 말한다. 그 값을 읽는 프로덕션 코드는 여전히 없다(`isInterruptible` 로 main 을 셌다,
> 2026-10-07).
>
> **지은 것 둘 — `onStart` 앞의 인터럽트를 받는다 ((2) 가 닫혔다).** 코디네이터가 공개되기 전에 온 인터럽트의 이유를 턴이
> 쥐고 있다가(먼저 온 것이 이긴다) 실행기가 코디네이터를 공개하는 순간 넘긴다. 턴은 `onStart` 에서 선 신호를 만나 EE-80 이
> 만든 길로 끝난다 — `onStart` 훅은 종류를 가리지 않고 하나도 돌지 않고(실행기가 체인을 내보내기 **전에** 신호를 읽는다 —
> 처음에는 셸 가드의 명령만 시작되지 않았고, 그 앞의 프로그래매틱 · `http` · `mcp` 훅은 끝까지 돌았다. 코드 리뷰가 짚어
> 고쳤다), `INTERRUPTED`, `onStop(success=false)`, LLM 호출 없음. 슬래시 명령
> 턴이면 명령이 돌지 않는다. `interrupt` · `close()` · NOW 우선순위 선점이 한 메서드를 지나므로 셋 다 바뀐다. 실제 실행기와
> 세션을 붙여 돌려 봤다(`DefaultLiveSessionInterruptBeforeOnStartTest` — 고치기 전에는 턴이 `COMPLETED` 로 끝난다). 공개와
> 인터럽트가 겹치는 순서는 양쪽 다, 그리고 300번 맞붙여 봤다. 그 구간의 플래그는 `false` 다 — 코디네이터를 끝내 공개하지
> 않을 수도 있는 실행기를 두고 전달을 약속하지 않으려는 것이고, 턴이 `onStart` 에 닿기 전에 던지면 쥐고 있던 이유는 턴과
> 함께 사라진다.
>
> **NOW 선점에서 달라지는 것 (리뷰가 따라가 보라고 한 것).** 큐의 `ENQUEUED` 통지는 `enqueue` 안에서 동기로 나가므로, NOW
> 입력은 넣는 그 순간에 활성인 턴을 겨눈다 — 나중에 설치된 턴에 늦게 도착하지 않는다. 달라지는 경우는 하나다: 그 순간의
> 턴이 아직 준비 중일 때. 전에는 인터럽트가 버려져 턴이 그대로 돌았고, 루프의 턴 중간 주입(NOW 도 NEXT 이하로 걷어 간다)이
> 그 입력을 **선점하려던 바로 그 턴** 안으로 넣을 수 있었다. 이제 그 턴은 LLM 호출 없이 `INTERRUPTED` 로 끝나고 입력은 큐에
> 남는다. 남은 입력을 누가 가져가는가는 턴 중간에 선점된 경우와 같다 — CLI 는 턴 뒤에 큐를 비워 새 턴으로 돌리고
> (`ReplSession.drainQueueAfterTurn`), 그 밖의 호스트에서는 다음 턴의 주입이나 호스트 자신의 처리까지 큐에 있다. main 에서
> NOW 로 넣는 코드는 없다(외부가 `enqueueMidTurnInput` 으로 넣는다).
>
> **짓지 않은 것 — 이 항목에 남은 것.** (1) 과 (a) · (c): 명령이 도는 동안은 멈출 수 없고, 그 턴의 `onStop` 과 `/compact`
> 의 압축 훅은 신호를 받지 않는다. 트리거는 오지 않았다 — 멈추지 못했다는 보고가 없고 플래그를 읽는 호스트도 없다. 그리고
> 한 가지 변경이 아니다. 명령에 턴의 신호를 넘기려면 넷을 정해야 한다: 인라인 스킬의 루프가 선 신호에서 무엇을 하는가,
> 인터럽트된 명령이 전사에 무엇을 남기는가, `CommandExecutionResult` 가 "인터럽트됨" 을 어떻게 말하는가, MANUAL `preCompact`
> 의 block(지금은 경고로 낮춘다)이 취소된 가드의 것일 때 무엇을 뜻하는가. 트리거가 오면 이 넷이 할 일의 목록이다. 그때
> `/compact` 의 요약 호출은 이미 멈출 수 있다 — EE-95 뒤로 요청이 신호를 실어 오기만 하면 된다.
>
> **어디** *(2026-10-07)* — `agent/impl/orca/OrcaAgentExecutor.java`(`runTurn` `:1199`, 명령 앞의 `close()` `:1220`,
> `executeCommand` `:2087`), `agent/session/DefaultLiveSession.java`(`interruptible` `:465`, `ActiveTurn.publish` `:1119`,
> `interruptOrKeep` `:1132`), `agent/interrupt/InterruptCoordinator.java:80`.
>
> **메인테이너가 정할 것.** `isClosed()` 는 공개 인터페이스에 더한 메서드이고, 둘째는 `interrupt` · `close()` · NOW 선점의
> 동작을 바꾼다. 둘은 서로 기대지 않으므로 하나만 뺄 수 있다.

## EE-94 — `onStart` 중에 인터럽트된 포크는 `BLOCKED` 로, 턴은 `INTERRUPTED` 로 끝난다 · **닫힘** *(2026-10-07)*

*(2026-10-07 등록. 출처는 EE-80 설계 Q2.)*

**무엇을.** 포크도 `onStart` 체인 뒤에 신호를 한 번 읽어, 섰으면 block 여부를 보기 전에 인터럽트된 결과로 끝내게 할지 정한다.

**왜.** 같은 일에 두 실행기가 다른 답을 낸다. 메인 턴은 EE-80 뒤로 `INTERRUPTED` 로 끝난다(사용자가 멈춘 것이지 가드가 거절한
것이 아니다). 포크는 취소된 셸 가드의 block 을 그대로 읽어 `CompletionReason.BLOCKED` 와 "execution cancelled" 사유로 끝난다 —
그리고 돌던 훅이 프로그램 훅이었다면 block 이 없으므로 루프의 첫 체크포인트에서 `INTERRUPTED` 가 된다. 결과가 훅의 종류에
달려 있다. EE-80 은 이미 나간 결과를 바꾸지 않으려고 포크를 건드리지 않았다. 부모 모델이 읽는 사유 문자열이 달라진다는 것
말고 어디서 차이가 보이는지는 재지 않았다.

**어디** *(2026-10-07)* — `subagent/execution/DefaultSubagentExecutor.java:632`(`checkOnStartHooks`),
`subagent/execution/SubagentOnStartGate.java`. 턴 쪽의 모양은 `OrcaAgentExecutor.java:1485`.

**언제 다시 볼까.** 포크의 `BLOCKED` 를 가드의 거절로 세거나 알리는 독자가 생길 때.

### 닫힘 (2026-10-07)

**트리거를 기다리지 않았다.** 고치는 것이 몇 줄이고, 옛 답에 기대는 독자가 없었다 — `CompletionReason.BLOCKED` 로 갈리는
프로덕션 코드는 없다(main 을 `BLOCKED` 로 셌다). 설계와 그 뒤의 차이는 옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §6 · §13.

**지은 것.** ReAct 포크는 `onStart` 체인이 돌아오거나 block 을 던진 **직후에**, 어느 쪽인지 보기 전에 취소를 한 번 읽는다
(`startFork`). 섰으면 `INTERRUPTED` 와 "Execution interrupted" 로 끝나고, 다른 모든 인터럽트된 포크처럼
`onStop(success=false)` 가 발화한다. 돌던 훅이 셸 가드였든 프로그램 훅이었든, 취소가 신호로 왔든 태스크 핸들로(신호 +
스레드 인터럽트) 왔든 같다.

**정한 것 하나 — 무엇을 돌려주는가.** 목표를 넣기 **전의** 전사다(`beforeGoal`), `BLOCKED` 결과가 그러하듯. 포크의 목표는 부모
모델이 쓰고, 같은 모델이 백그라운드 포크를 멈추고(`Task.stop`) 나중에 이어 갈 수 있다. 살아 있는 버퍼를 돌려주면 가드가 답하기
전에 끊긴 목표가 저장되어 다음 resume 에서 모델에게 대화 이력으로 되돌아온다 — 그때 `onStart` 는 새 목표만 본다. "판정
없음, 저장 안 함" 을 지켰다. 그래서 루프의 첫 체크포인트에서 끝나던 경우(프로그램 훅)도 답이 바뀌었다: 이유는 전과 같이
`INTERRUPTED` 인데 스냅샷에 목표가 없다.

**근거가 달랐던 것 (규칙 둘).** 항목은 차이를 "block 을 그대로 읽어서" 로만 적었다. 태스크 핸들로 멈춘 포크에는 한 겹이 더
있었다: 훅 실행기가 스레드 인터럽트에 block 으로 답하면서 **플래그를 다시 세워 둔다.** 그 플래그를 치우지 않고 `onStop` 을
발화하면 모든 `onStop` 훅의 대기가 즉시 끊긴다. 그래서 읽는 것은 맨 신호가 아니라 루프의 체크포인트 술어
(`isCancelledOrInterrupted`)이고, 테스트는 `onStop` 훅의 **몸통이 돌았는지**로 확인한다.

**적힌 것보다 무거웠나 (규칙 셋).** 가볍지도 무겁지도 않았다 — 부모 모델이 읽는 문자열과 이유, 그리고 `onStop` 의 발화가
달라진다. 다섯 경우를 돌렸다(`DefaultSubagentExecutorOnStartInterruptTest`): 셸 가드 · 프로그램 훅 · 막으면서 동시에 취소 ·
resume · 태스크 핸들. 고치기 전에는 넷이 `BLOCKED` 이거나 스냅샷에 목표가 남는다. resume 뒤의 재생은 `createBlockedResult`
의 javadoc 과 테스트(`aBlockedResumeDoesNotBreakALaterOne`)로 읽었고, 실제 저장소를 낀 백그라운드 resume 으로는 돌려 보지
않았다.

**남긴 것.** 코드 비헤이비어 포크(`SubagentBehaviorRunner`)는 그대로다 — 그 게이트에는 신호가 없고 돌려줄 인터럽트 결과도
없다. EE-99 로 따로 세웠다. 새 enum 상수는 없으므로 롤링 업그레이드에서 걸릴 것이 없다(EE-83).

**어디** *(2026-10-07)* — `subagent/execution/DefaultSubagentExecutor.java`(`startFork` `:608`,
`createInterruptedBeforeStartResult` `:1217`).

## EE-95 — AUTO 압축의 요약 LLM 호출은 실행의 취소 신호에 묶이지 않는다 · **닫힘** *(2026-10-07)*

*(2026-10-07 등록. 출처는 EE-80 설계 Q6(a). 읽어서 본 것이고 돌려 보지 않았다.)*

**무엇을.** 압축 엔진의 요약 호출에 실행의 신호를 `LlmCancellation` 으로 넘긴다.

**왜.** 루프의 LLM 호출은 `SignalBackedLlmCancellation` 으로 진행 중에 끊기지만, 압축의 요약 호출은 취소 토큰 없이
`llmClient.sendMessage` 를 부른다. AUTO 압축이 도는 동안 인터럽트하면 그 호출이 끝날 때까지 기다린 뒤에야 루프의 다음
체크포인트가 읽는다. EE-80 뒤로 요청 타입 넷이 신호를 싣고 있으므로 재료는 엔진까지 와 있다.

**어디** *(2026-10-07)* — `agent/compact/DefaultCompactionEngine.java:403`. 롤링 engine 의 요약 요청도 같은
`CompactionEngine.summarize` 를 지난다.

**언제 다시 볼까.** 압축 중의 인터럽트가 늦다는 보고가 올 때. 착수할 때 먼저 잴 값은 요약 호출의 길이다.

### 닫힘 (2026-10-07)

**트리거를 기다리지 않았고, 먼저 재라고 한 값은 재지 않았다.** 요약 호출의 길이는 **측정하지 않았다** — 압력 리그의
기준선([`context-engine-pressure-rig-open-items.md`](context-engine-pressure-rig-open-items.md))에도 그 숫자는 없다. 변경은 그
숫자에 기대지 않는다: 호출이 길든 짧든 인터럽트가 그것을 기다리지 않게 될 뿐이다. 그 숫자가 필요한 것은 "이것이 얼마나
아팠는가" 이고, 그것은 여전히 모른다. 설계와 그 뒤의 차이는 옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §5 · §13.

**지은 것.** `DefaultCompactionEngine` 은 요청이 신호를 실어 오면 요약 호출을 취소 토큰과 함께 부른다
(`SignalBackedLlmCancellation` — 그 호출 하나만큼만 살고, 끝나면 신호에서 리스너를 뗀다). 이미 선 신호면 호출하지 않는다.
취소된 요약은 `LlmCallCancelledException` 을 실은 **실패 결과**로 돌아가고(던지지 않는다), 두 회로 차단기는 그것을 세지 않는다
— 훅의 block 을 세지 않는 것과 같은 이유다. 롤링 engine 은 같은 `CompactionEngine.summarize` 를 지나므로 따로 고칠 것이
없었다. 실행을 끝내는 데 새로 필요한 것도 없었다: 차단 한도 위에서는 가드가 `BLOCK` 으로 답하고 두 실행기가 그 자리에서
신호를 읽으며(EE-80), 그 아래에서는 루프가 자기 LLM 호출로 가는데 선 토큰 앞에서 호출되지 않는다. 신호가 없는 요청
(`/compact`, 신호를 넘기지 않는 자체 engine)은 전과 **같은 오버로드**로 불린다.

**임베더에게 보이는 것.** 신호가 있는 동안 요약 호출은 프로바이더의 **스트리밍 전송**을 탄다 — 살아 있는 토큰을 받은
프로바이더는 블로킹 호출을 스트리밍으로 돌려 중간에 끊을 수 있게 한다(루프의 논스트리밍 호출이 이미 그렇게 돈다).
모델에게 가는 요청은 같다: Anthropic 은 두 길의 요청이 같고, OpenAI Chat Completions 는 스트리밍 쪽에 `stream_options` 만
더 붙는다 — 두 프로바이더 모듈의 테스트가 요청을 나란히 놓고 비교한다. 취소 오버로드를 재정의하지 않은 자체 `LlmClient` 는
전과 같이 호출을 끝까지 기다린다.

**리뷰가 짚어 고친 것.** 차단기가 그 예외를 **타입으로** 면제하면, 신호가 살아 있는데 "취소됐다" 를 던지는 클라이언트는
차단기를 영영 움직이지 못하고 매 iteration 마다 압축이 다시 시도된다. 엔진이 그 경우를 평범한 실패
(`LlmClientException`, 원인은 그 예외)로 바꿔 돌려주므로 차단기가 센다. 요청한 적 없는 취소는 취소가 아니라 고장이다.

**코드 리뷰가 짚어 고친 것 — 끊긴 호출이 "성공" 으로 돌아왔다.** 처음 실은 것은 프로바이더 클라이언트가 끊긴 호출을
`LlmCallCancelledException` 으로 알린다는 전제 위에 있었고, 그 전제는 목(mock) 으로만 확인된 것이었다. 실제 전송 위에서
SDK(anthropic-java 2.65.0, openai-java 4.69.2)는 `StreamResponse.close()` 뒤에 던지지 않고 스트림을 **조용히 끝낸다**.
클라이언트는 그것을 답의 끝으로 읽어, 그때까지 온 조각을 정상 응답으로 돌려주었다. 그래서 요약 도중의 인터럽트는 반 문장짜리
요약을 전사 위에 **설치**했고(`success=true`), 글자가 오기 전이면 "Compaction summary was empty" 로 실패해 두 차단기가
**셌다** — 고치려던 것의 반대다. 두 겹으로 고쳤다. (1) 세 경로(Anthropic · OpenAI Chat Completions · OpenAI Responses)의
스트림 매퍼는 종료 이벤트(`message_stop` · `finish_reason` · `response.completed`) 없이 끝난 스트림을 토큰이 선 상태에서
만나면 `LlmCallCancelledException` 을 던지고 `STREAM_END` 를 내지 않는다. (2) 엔진은 클라이언트를 믿지 않는다: 신호가 선
뒤에 호출이 **돌아오든 던지든** 취소된 실패로 돌려준다 — 돌아온 요약은 설치하지 않고, 어떤 종류의 실패도 차단기가 세지
않는다. 설계의 "끝난 일은 버리지 않는다" 를 뒤집은 것이다(설계 §13.1 DV-8): 엔진에게 "끝난 요약" 과 "반 문장" 은 구별되지
않는다. 값은 신호가 서는 순간 실제로 완성돼 있던 요약 하나이고, 다음 실행이 다시 압축한다.

**같은 결함이 루프의 호출에도 있었고, 같이 고쳐졌다.** 클라이언트는 ReAct 루프와 공유된다. 호출 도중 인터럽트된 턴은
`INTERRUPTED` 가 아니라 `COMPLETED` 로, 그때까지 스트리밍된 앞부분(또는 빈 문자열)을 최종 답으로 삼아 끝났다 — 이 변경
전부터의 동작이다. 클라이언트가 이제 취소를 던지므로 루프는 이미 갖고 있던 가지로 간다: 앞부분을 assistant 메시지로
남기고, `interrupted` 완료 이벤트를 내고, `INTERRUPTED` 로 끝난다. 종료 이벤트까지 온 스트림은 토큰이 서 있어도 전과 같이
돌려준다. 세 경로 모두 로컬 `HttpServer`(스트림의 앞머리만 보내고 멈춘다) 위에서 클라이언트 · AUTO 압축(가드 아래, 차단기
카운트 포함) · 턴 세 층으로 고정했다(`AnthropicStreamAbortTest`, `OpenAIStreamAbortTest`) — 글자가 온 뒤와 오기 전 둘 다.

**확인하지 않은 것.** 실제 프로바이더에서 요약 호출이 끊기는 것(라이브 계층)은 돌리지 않았다 — 끊는 지렛대는 루프의 호출이
쓰는 것과 같은 것이고, 위의 테스트는 실제 SDK 와 소켓 위에서 돌지만 상대는 로컬 서버다. 포크의 호출은 같은 클라이언트
경로를 타지만 전송 위에서 돌려 보지 않았다. OpenAI **Responses** 엔드포인트의 요청 동등성은 비교하지 않았다(Chat Completions 만). 그리고
차단 한도 **아래**에서 인터럽트된 턴은 실패한 압축 시도 하나를 결과에 싣는다 — 테스트로 고정했고, 그것이 원하는
것인지는 EE-100 으로 세웠다.

**어디** *(2026-10-07)* — `agent/compact/DefaultCompactionEngine.java:448`(`callSummaryModel`),
`agent/compact/DefaultCompactionGuard.java:474`, `agent/context/RollingContextEngine.java:658`,
`agent/interrupt/SignalBackedLlmCancellation.java:68`(`close`).

## EE-96 — 스레드 인터럽트로만 온 취소는 인터럽트에 반응하지 않는 셸의 훅 명령을 멈추지 못한다 · **열림** *(트리거 대기)*

*(2026-10-07 등록. 출처는 EE-80 설계 Q6(b) · 발견 9. 읽어서 본 것이다.)*

**무엇을.** 발화 스레드가 받은 스레드 인터럽트를, 훅 명령이 묶인 취소 신호로도 옮길지 정한다.

**왜.** `DefaultHookExecutor.awaitHook` 은 발화 스레드의 인터럽트에 `future.cancel(true)` 와 block 으로 답한다. 그것은 훅의 풀
태스크를 인터럽트할 뿐 실행의 신호를 세우지 않는다. 신호가 아니라 스레드 인터럽트로만 취소가 오는 경로(임베더가 턴을 돌리는
스레드를 인터럽트하는 경우)에서는, 인터럽트에 반응하지 않는 셸의 명령이 어느 이벤트에서든 자기 timeout 까지 돈다. EE-80 이
닫은 것은 신호의 길이고 이것은 다른 길이다.

**어디** *(2026-10-07)* — `hook/execution/DefaultHookExecutor.java:343`.

**언제 다시 볼까.** 인터럽트에 반응하지 않는 셸을 붙인 배포에서, 턴을 스레드 인터럽트로 취소하는 호스트가 생길 때.

> **2026-10-07 — 짓지 않기로 했다. 트리거 대기로 남는다.** 이유는 셋이다. 설계는
> 옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §8.
>
> **(1) 트리거에 조건이 둘 필요하고, 저장소 안에서는 둘째가 성립하지 않는다.** 인터럽트에 반응하지 않는 셸 **그리고**
> `Thread.interrupt()` 만으로 취소하는 호스트. 실행의 스레드를 인터럽트하는 main 의 코드는 둘이고
> (`subagent/task/RunningTaskHandle.java:121`, `workflow/impl/RunControl.java:62` — `.interrupt()` 로 `modules/*/src/main` 을
> 셌다, 2026-10-07; 나머지는 도구 스레드 · 기한 감시 · 리스너 스레드를 겨눈다), 둘 다 신호를 **먼저** 세운다. 그래서 그 명령은
> 이미 신호의 길로 멈춘다. 스레드 인터럽트만 오는 취소는 임베더에게서만 올 수 있다.
>
> **(2) 노출이 묶여 있다.** 그 명령은 자기 timeout 까지만 돈다. 그리고 루프의 체크포인트는 맨 스레드 인터럽트를 이미 신호로
> 올린다(`OrcaAgentExecutor.isInterrupted`) — 빠지는 것은 훅 명령이 도는 동안뿐이다.
>
> **(3) 고칠 자리가 훅 실행기가 아니고, 고쳐도 절반이다.** 훅 실행기는 읽기 전용 신호만 쥐고 있어 세울 수 없다. 세울 수 있는
> 것은 코디네이터를 가진 발화 자리다 — 체인이 스레드 플래그가 선 채로 돌아오면 `requestInterrupt` 로 올리고, 그러면 아직
> 등록되어 있는 그 명령의 리스너에 닿는다. 그것은 `onStart` 와 `onStop` 을 덮지만 도구 범위 이벤트(신호만 쥔 자리에서
> 발화한다)와 압축은 덮지 못한다. 오지 않은 트리거를 위해 취소의 길을 하나 더, 그것도 절반만 놓지는 않는다. 트리거가 오면
> 이 스케치에서 시작한다.
>
> **다른 항목이 이 항목에 바꿔 놓은 것.** EE-94 뒤로, 이렇게 인터럽트된 **포크**는 `onStart` 에서 `INTERRUPTED` 로 끝난다(전에는
> `BLOCKED`). **턴**은 여전히 `ExecutionBlockedByHookException` 으로 끝난다 — 턴은 신호만 읽는다. 그리고 `ignoreInterrupt` 를
> 선언한 훅(EE-97)은 어느 길로도 멈추지 않는다 — 그것은 이 항목의 틈이 아니라 그 옵션의 뜻이다.
>
> **2026-10-08 — 이 항목은 가드 명령의 것으로 좁아졌다.** EE-98 뒤로 옵션은 없고, 보고 이벤트의 셸 명령은 어느 길로도 멈추지
> 않는 것이 규칙이다. 그래서 "왜" 의 "어느 이벤트에서든" 은 "가드 이벤트에서" 로 읽는다 — 스레드 인터럽트만으로 온 취소가
> 멈추지 못해서 틈인 것은 가드 명령뿐이다.

## EE-97 — 끝까지 돌아야 하는 `onStop` 명령에 인터럽트를 피할 방법이 없다 · **닫힘** *(2026-10-07)*

*(2026-10-07 등록. 출처는 EE-80 설계 Q3.)*

**무엇을.** 보고 이벤트의 훅이 "실행의 신호에 묶지 말 것" 을 선언할 수 있게 할지 정한다(`failOpen` 처럼 훅별 옵션).

**왜.** EE-80 뒤로 돌고 있는 `onStop` · `subagentStop` · `postCompact` 명령은 인터럽트에 멈춘다 — 모든 셸에서. 그 전에는 그
자리에 인터럽트를 전달하는 것이 없었으므로 로컬 셸의 `onStop` 정리 명령은 끝까지 돌았다. 실행이 **이미** 취소된 뒤에 발화한
명령은 신호 없이 시작해 끝까지 돌지만, 정상 종료한 턴의 `onStop` 이 도는 도중에 사용자가 인터럽트하면(다음 입력을 급히
넣으려고) 정리가 반쯤 된 채 멈춘다. 지금은 훅 작성자가 그것을 끌 방법이 없다. 그 반쪽 정리가 실제로 무엇을 남기는지는 명령에
달려 있어 재지 않았다.

**어디** *(2026-10-07)* — `skill/hook/declarative/DeclarativeHookOptions.java`(옵션이 설 자리),
`hook/event/OnStopContext.java:100`(규칙이 있는 자리).

**언제 다시 볼까.** 인터럽트로 정리 훅이 중간에 끊겼다는 보고가 올 때.

### 닫힘 (2026-10-07)

**트리거를 기다리지 않았다.** EE-80 이 아직 릴리스되지 않은 채 `main` 에 있고, 그 상태에서는 정상 종료한 턴의 `onStop` 정리
명령이 다음 입력의 선점(NOW 우선순위)에 반쯤 돈 채 끊긴다 — 모든 셸에서, 끌 방법 없이. 보고를 기다릴 일이 아니었다.
설계와 그 뒤의 차이는 옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §4 · §13.

**지은 것.** 훅별 옵션 `ignoreInterrupt` — `hooks.json` 에서는 핸들러 키, SKILL.md 에서는 항목 키, 불리언, 기본 `false`.
보고 이벤트(`onStop` · `subagentStop` · `postCompact` · `postTool` · `permissionDenied` · `subagentStart`)의 **셸 명령**에서만
듣는다. 그 훅의 명령은 실행의 인터럽트에 멈추지 않고 자기 `timeout` 까지 돈다. 기본값은 그대로다 — 옵션이 없으면 돌고 있는
보고 명령은 EE-80 의 규칙대로 멈춘다. 가드 규칙도 그대로다: 가드 이벤트에서는 적재할 때 WARN 과 함께 버리고, 가드 훅
클래스는 받아도 읽지 않으므로 취소된 가드는 `failOpen` 과 무관하게 막는다.

**근거가 달랐던 것 (규칙 둘) — 길이 둘이었다.** 항목은 "실행의 신호에 묶지 말 것" 이라고 적었고, 그것만 했다면 옵션은
**정확히 그것이 필요한 훅에서** 듣지 않았을 것이다. 백그라운드 포크를 멈추는 것(`Task.stop`)은 신호를 세우면서 **워커
스레드도 인터럽트한다.** 훅 실행기는 그 인터럽트에 훅의 풀 태스크를 취소하는 것으로 답하고, `LocalShell` 은 그것에 반응한다.
그래서 옵션은 둘을 한다. 신호의 길: 훅이 실행기에게 신호 없는 컨텍스트 뷰를 넘긴다(공개 SPI `ShellActionExecutor.run` 의
시그니처는 그대로다). 스레드의 길: 훅이 `ExecutionHook#ignoresInterrupt()` 를 선언하고, 훅 실행기는 그런 훅을 기다리다
인터럽트를 받으면 태스크를 취소하지 않고 남은 예산만큼 마저 기다린 뒤 스레드의 플래그를 다시 세워 돌려준다.

**적힌 것보다 무거웠나 (규칙 셋).** 두 길을 각각 돌렸다. 턴: 끝난 턴의 `onStop` 명령이 도는 동안 공개된 코디네이터로
인터럽트 — 옵션이 없으면 테스트 셸이 취소를 보고, 있으면 명령이 끝까지 돈다. 백그라운드 포크: 스레드 인터럽트에 반응하는
테스트 셸에서 `subagentStop` 명령이 도는 동안 `Task.stop` — 같은 쌍. 멈춤과 안 멈춤은 셸이 본 것으로 읽었고 걸린 시간으로
읽지 않았다. 실제 `LocalShell` 과 원격 셸에서는 돌리지 않았다. 반쪽 정리가 무엇을 남기는지는 여전히 명령에 달려 있다.

**옵션이 하지 않는 것 — 가이드에 적었다.** `timeout` 은 그대로 명령을 끝낸다(옵션은 아무것도 늘리지 않는다). 훅 풀의
teardown 과 프로세스 종료도 끝낸다. 그리고 실행의 스레드가 그 명령을 **기다린다** — 다음 입력도 그만큼 기다리므로 timeout 을
짧게 잡으라고 적었다.

**리뷰가 짚어 정한 것 둘.** (1) `ignoresInterrupt()` 는 공개 SPI 이고 훅 실행기는 이벤트를 모른다. 프로그램으로 등록한
가드 훅이 그것을 선언하면 그대로 듣는다 — 인터럽트를 통과로 바꾸지는 못하고(기다린 끝에 나오는 것은 훅 자신의 판정이나
timeout 이다) 인터럽트된 실행이 그 가드를 기다리게 될 뿐이다. 그렇게 **정했고**, javadoc · 개발 가이드 · 테스트에 적었다.
(2) 옵션을 선언한 훅의 셸 실행기는 이벤트 자신의 컨텍스트 타입이 아니라 **뷰**를 받는다. 컨텍스트를 `OnStopContext` 로
내려받는 저장소 밖 실행기는 그 훅에서만 `ClassCastException` 을 낸다(저장소 안에는 그런 실행기가 없다). SPI javadoc 과
CHANGELOG 에 "`HookContext` 로만 쓸 것" 을 적었다.

**메인테이너가 정할 것.** 이름(`ignoreInterrupt`)과 기본값(보고 명령을 묶어 두고 끄는 쪽을 옵션으로)은 지은 대로이고, 둘 다
EE-80 이 릴리스되기 전에만 호환성 값 없이 바꿀 수 있다 — EE-98.

**어디** *(2026-10-07)* — `skill/hook/declarative/DeclarativeHookOptions.java`,
`skill/hook/declarative/SignalDetachedHookContext.java`, `skill/hook/declarative/AbstractDeclarativeShellHook.java:121`,
`hook/execution/ExecutionHook.java:150`, `hook/execution/DefaultHookExecutor.java:337`(`awaitHook`),
`config/hook/HookRegistryApplier.java:287`, `skill/parser/SkillHookSetParser.java:282`,
`skill/hook/SkillHookSet.java:127`(`reportEvents`).

### 2026-10-08 — 옵션은 없어졌고, 옵션이 켜던 것이 규칙이 됐다 (EE-98)

이 항목이 원한 것 — 끝까지 돌아야 하는 `onStop` 명령이 인터럽트에 끊기지 않는 것 — 은 그대로 성립한다. 달라진 것은 **방법**이다:
`ignoreInterrupt` 는 릴리스되지 않은 채 제거됐고, 보고 이벤트의 셸 명령은 선언 없이 언제나 그렇게 돈다. 위에서 사실이 아니게
된 것을 적는다.

- **"지은 것"** — 훅별 옵션은 없다. 키, `DeclarativeHookOptions` · `HookHandlerSpec` 의 필드, 두 파서의 WARN 이 모두 없다.
  "기본값은 그대로다 — 옵션이 없으면 돌고 있는 보고 명령은 EE-80 의 규칙대로 멈춘다" 는 뒤집혔다. "가드 이벤트에서는 적재할
  때 WARN 과 함께 버리고" 는 버릴 키가 없으므로 해당이 없다 — 가드 규칙 자체(취소된 가드는 `failOpen` 과 무관하게 막는다)는
  그대로다.
- **"근거가 달랐던 것 — 길이 둘이었다"** — 길이 둘이라는 것과 둘을 막는 방식은 그대로 남았다. 신호의 길은 여전히 신호 없는
  컨텍스트 뷰(`SignalDetachedHookContext`)이고, 스레드의 길은 여전히 `ExecutionHook#ignoresInterrupt()` 다. 둘을 켜는 것이
  옵션이 아니라 **이벤트**가 됐을 뿐이다.
- **"적힌 것보다 무거웠나"** 의 두 쌍("옵션이 없으면 … 취소를 보고, 있으면 … 끝까지 돈다")은 한쪽씩만 남았다 — 끝까지 도는 쪽.
- **"옵션이 하지 않는 것"** — 옵션은 없지만 세 문장은 규칙의 것으로 그대로 참이다: `timeout` 이 명령을 끝내고, 훅 풀의
  teardown 과 프로세스 종료도 끝내고, 실행의 스레드는 그 명령을 기다린다.
- **"리뷰가 짚어 정한 것"** (1) 은 그대로다 — 코드로 등록한 훅의 `ignoresInterrupt()` 는 기본 `false` 이고, 선언하면 어느
  이벤트에서든 듣는다. (2) 는 **넓어졌다**: 셸 실행기는 옵션을 선언한 훅에서만이 아니라 **보고 이벤트의 모든 발화에서** 뷰를
  받는다. 컨텍스트를 이벤트 타입으로 내려받는 저장소 밖 실행기는 이제 여섯 보고 이벤트 전부에서 `ClassCastException` 을
  낸다(저장소 안에는 여전히 그런 실행기가 없다).
- **"메인테이너가 정할 것"** — 정해졌다(EE-98).
- **"어디"** — `DeclarativeHookOptions.java`, `HookRegistryApplier.java:287`, `SkillHookSetParser.java:282` 에는 이제 이 항목의
  것이 없다. 남은 자리는 EE-98 의 "어디" 에 있다.

## EE-98 — `ignoreInterrupt` 의 이름과, 돌고 있는 보고 명령을 인터럽트에 멈추는 기본값은 릴리스 전에만 값없이 바뀐다 · **닫힘** *(2026-10-08)*

*(2026-10-07 등록. 출처는 EE-93~EE-97 설계 Q1 · Q2.)*

**무엇을.** 다음 릴리스 전에 둘을 정한다. (1) 옵션의 이름. (2) 기본값의 방향 — 돌고 있는 보고 명령을 인터럽트에 멈추고
끄는 쪽을 옵션으로 둘지(지금), 멈추지 않고 멈추는 쪽을 옵션으로 둘지.

**왜.** 둘 다 설정 표면이라 릴리스에 실리면 바꾸는 값이 붙는다. 지금은 붙지 않는다 — EE-80 과 EE-97 모두 `CHANGELOG.md` 의
`[Unreleased]` 아래에 있다. (1) `ignoreInterrupt` 는 지은 이름이고, 견준 것은 `runToCompletion`(timeout 이 여전히 끝내므로
과한 약속이다)과 `uninterruptible` 이다. (2) 지금의 기본값은 EE-80 의 Q3 을 그대로 둔 것이다. 반대쪽을 고르면 로컬 셸의
`onStop` 정리 명령은 EE-80 전처럼 끝까지 돌고, 대신 인터럽트에 반응하지 않는 셸의 `onStop` 명령은 인터럽트 뒤에도 자기
timeout 까지 돈다 — EE-80 이 닫으려던 것의 일부가 기본값에서 다시 열린다. 어느 쪽이 더 흔한 훅인지는 재지 않았다: 저장소
안에 `onStop` 셸 훅을 쓰는 설정이 없다.

**어디** *(2026-10-07)* — `config/hook/HookHandlerSpec.java`(`ignoreInterrupt`), `skill/parser/SkillHookSetParser.java:282`,
`hook/event/OnStopContext.java`(보고 규칙이 있는 자리), `CHANGELOG.md` 의 `[Unreleased]`.

**언제 다시 볼까.** EE-80 을 싣는 릴리스를 자르기 전. 그 뒤로는 이 항목이 "이름을 바꾸는 값" 을 재는 항목이 된다.

### 닫힘 (2026-10-08)

**메인테이너가 정했다 — 기본값을 뒤집고 옵션을 없앤다.** 릴리스 전이라 값이 붙지 않는다. (2) 가 (1) 을 지웠다: 이름을 고를
옵션이 남지 않았다.

**규칙.** 선언 훅의 셸 명령은, 보고 이벤트(`onStop` · `subagentStop` · `postCompact` · `postTool` · `permissionDenied` ·
`subagentStart`)에서는 실행의 인터럽트에 **결코 멈추지 않는다** — 취소 신호로도, EE-97 이 다룬 스레드 인터럽트의 길
(`DefaultHookExecutor.awaitHook`, 백그라운드 포크의 `Task.stop`)로도. 끝나거나 자기 `timeout` 이 끝낼 때까지 돈다. 훅 풀의
teardown 과 프로세스 종료는 여전히 끝낸다. 가드 이벤트(`onStart` · `preCompact` · `preTool` · `permissionRequest`)는 그대로다:
언제나 신호에 묶이고, 취소된 가드는 `failOpen` 과 무관하게 막는다. 한 문장이 된다 — **가드 명령은 인터럽트에 언제나 멈추고
보고 명령은 결코 멈추지 않는다.**

**이유.** (1) **경합.** 고치기 전에는 정리가 끝나는지가 순서에 달려 있었다 — 인터럽트보다 조금 먼저 시작한 보고 명령은 반쯤
돌다 끊기고, 조금 늦게 시작한 같은 명령은 끝까지 돌았다. (2) **조용한 실패와 보이는 지연.** 반쯤 된 정리는 아무 데도
보고되지 않는다. 끝까지 도는 명령이 치르는 것은 `timeout` 으로 묶인, 기다리는 쪽에 보이는 지연이다. (3) **릴리스된 `onStop`
동작이 깨지지 않는다.** EE-80 전에는 턴의 `onStop` 명령에 인터럽트를 전하는 것이 없었고, 그 명령은 끝까지 돌았다.

**값.** 중단된 실행과 그 뒤에 선 다음 입력이 보고 명령을 기다린다. 결정문은 그 값을 "스레드 인터럽트에 반응하지 않는
셸에서" 로 적었는데, 지어 보니 **셸을 가리지 않는다** — 두 길을 다 막았으므로 `LocalShell` 의 명령에도 닿는 것이 없다.
그리고 "보고 명령 하나의 남은 `timeout`" 이 아니다(리뷰): 체인은 훅을 차례로 돌리고, 아직 시작하지 않은 보고 명령도 시작해서
끝까지 돌며, 실행이 풀리는 동안 이어지는 체인(`postTool` → `onStop` → `subagentStop`)이 각자의 것을 더한다. 기본 30초인 `onStop`
핸들러 셋이면 다음 입력은 90초까지 기다린다. 훅 하나의 상한은 `min(timeout, 10분) + 5초` 다
(`hook/execution/HookExecutionPolicy.java` 의 `timeoutFor`). 가이드에는 그렇게 적었고, 보고 훅의 `timeout` 을 짧게 잡으라고 적었다.
"훅 풀의 teardown 이 여전히 끝낸다" 에도 조건이 둘 붙는다: 스택이 그 풀을 소유할 것(`DefaultHookExecutor.close()` 는 주입된
풀을 닫지 않는다), 그리고 셸이 스레드 인터럽트에 반응할 것 — 원격 셸의 보고 명령은 취소 토큰을 싣지 않으므로 자기 timeout
까지 그쪽에서 돈다.

**근거가 달랐던 것 (규칙 둘) — (3) 은 신호의 길에서만 참이다.** 릴리스된 훅 실행기(`v0.3.1` 의 `DefaultHookExecutor`)는 발화
스레드의 **어떤** 인터럽트에든 훅의 태스크를 취소하는 것으로 답했고, `LocalShell` 은 그것에 반응한다. 보고 훅은 이제 누가
보냈든 그 인터럽트를 넘긴다. 그러니 릴리스 대비 바뀌는 것은 `Task.stop` 하나가 아니다(리뷰가 짚었다 — 처음에는 그렇게 적었다).
발화 스레드에 닿는 인터럽트를 보내는 자리는 넷이고 모두 `v0.3.1` 에 있었다: 백그라운드 포크의 `Task.stop`
(`subagent/task/RunningTaskHandle.java:121`), 워크플로 정지(`workflow/impl/RunControl.java:62`), `DefaultSessionRouter.close()` 의
`turnExecutor.shutdownNow()`(`aimon-session-routing`, `DefaultSessionRouter.java:3030`), `DefaultSubagentExecutionManager.close()` 의
`shutdownNow()`(`:1272`) — 줄 번호는 2026-10-08. 이벤트도 `onStop` · `subagentStop` 만이 아니라 보고 이벤트 여섯 전부다: 멈춘
포크는 대개 루프 안에 있으므로 그때 돌던 것은 흔히 `postTool` 명령이다. 결과는 둘이다. 멈춘 태스크와 워크플로가 보고 명령이
도는 만큼 늦게 끝난다. 그리고 **종료가 기다린다**: 턴의 `onStop`(또는 `postTool`) 명령이 도는 동안 라우터를 닫으면, 릴리스에서는
`shutdownNow()` 의 인터럽트가 그 명령을 끝냈지만 이제 턴의 스레드는 라우터의 2초 `awaitTermination` 을 넘겨 — 세션 캐시와 이벤트
publisher 가 닫힌 뒤에도 — 명령이 끝나거나 timeout 이 되거나 `HOOK_EXECUTOR` teardown 단계가 닿을 때까지 기다린다. "턴의 `onStop`
은 릴리스된 대로다" 는 그래서 신호의 길(`LiveSession.interrupt`, 선점하는 입력)에서만 참이다. 결정이 스레드의 길을 명시해
포함했으므로 그대로 지었고, CHANGELOG 에 릴리스 대비 바뀌는 동작으로 — 운영자가 읽을 종료 문장과 함께 — 적었다. 릴리스된
소스는 읽어서 봤고 그 버전에서 돌려 보지 않았다.

**지운 것.** 설정 키 `ignoreInterrupt`(`hooks.json` 의 핸들러 키, SKILL.md 의 항목 키), `DeclarativeHookOptions` ·
`HookHandlerSpec` 의 필드와 빌더 메서드, 두 파서의 읽기와 WARN, 로더의 불리언 아님 WARN, `HookEventName.isReport`.
`HookHandlerSpec.fromJson` 은 EE-97 전의 시그니처 하나로 돌아갔다. 사용 중단 경로는 두지 않았다 — 키가 릴리스된 적이 없다.
그 키를 아직 담은 설정은 모르는 키가 받는 대접을 받는다: `hooks.json` 은 읽고 지나가고(핸들러는 모르는 필드를 허용한다),
frontmatter 도 읽고 지나간다(항목 키를 검사하지 않는다). 둘 다 테스트로 고정했다.

**남긴 것, 그리고 이유.**

- `ExecutionHook#ignoresInterrupt()` — 훅 실행기가 "이 훅의 태스크는 인터럽트에 취소하지 말 것" 을 아는 유일한 통로다. 이제
  설정이 아니라 **이벤트**가 답한다: 선언 셸 훅은 보고 이벤트에서 `true`, 그 밖에서 `false`(`postTool` 은 셸 액션일 때만).
  코드로 등록한 훅은 기본 `false` 그대로다 — 보고 이벤트의 프로그래매틱 훅이 조용히 멈출 수 없게 되지 않았다.
- `SignalDetachedHookContext` — 지우지 못했다. 지우려면 보고 컨텍스트의 getter 가 비어 있다고 답해야 하는데, 그러면 코드로 쓴
  훅이 지금 받는 신호를 잃고, EE-80 이 보고 이벤트 여섯에 놓은 배관(빌더, 발화 지점, 포크를 다스리는 신호의 선택)이 읽는
  쪽 없이 남는다 — EE-101 이 오면 다시 놓아야 할 것이다. 그래서 뷰는 남고, 옵션을 선언한 훅에서만이 아니라 보고 이벤트의
  모든 발화에서 실행기에게 간다. **이것이 임베더에게 보이는 값이다**: 컨텍스트를 이벤트 타입으로 내려받는 저장소 밖
  `ShellActionExecutor` 는 여섯 보고 이벤트에서 `ClassCastException` 을 낸다. 저장소 안의 테스트 하나
  (`DeclarativePostToolHookTest`)가 "실행기는 그 컨텍스트 자체를 받는다" 고 단정하고 있었고, 그것을 고쳐야 했다. SPI javadoc 과
  CHANGELOG 의 경고는 지우지 않고 넓혀 적었다.
- `CancellationSignals.liveOrEmpty` 와 보고 컨텍스트의 "서기 전까지만" getter — 그대로다. 셸 명령은 더는 읽지 않는다.
  `HookContext#getExecutionCancellation()` 이 보고 이벤트에서 **코드로 쓴 훅**에게 주는 답은 `main` 과 같다: 신호가 서기
  전에는 그 신호, 선 뒤에는 비어 있음.

**적힌 것보다 무거웠나 (규칙 셋).** 뒤집은 테스트와 새 테스트마다 옛 규칙을 되돌려 놓고(두 훅 클래스가 `ignoresInterrupt()`
에 `false` 로 답하고 실행기에게 컨텍스트 자체를 넘기게 해서) 실패하는 것을 봤다: 보고 이벤트 여섯의 신호 길과 스레드 길,
`postTool` 두 훅 체인(`DeclarativeReportHookInterruptTest`), 끝난 턴의 `onStop`(`OrcaAgentExecutorHookCancellationTest`),
백그라운드 포크의 셋 — 스폰한 쪽 인터럽트 아래의 `subagentStart`, 풀이 거절한 태스크의 `subagentStop`, `Task.stop` 아래의
`subagentStop`(`DefaultSubagentExecutionManagerTest`). 멈춤과 안 멈춤은 테스트 셸이 본 것으로 읽었고 걸린 시간으로 읽지
않았다. "이미 취소된 실행에서 발화한 보고 명령은 시작된다" 와 가드 테스트는 옛 규칙에서도 통과한다 — 바뀌지 않은 절반이다.

**확인하지 않은 것.** 실제 `LocalShell` 과 원격 셸에서 보고 명령을 돌리지 않았다(테스트 셸은 두 종류를 흉내 낸다). docker
계층은 돌리지 않았다. 종료(shutdown) 순서에서 보고 명령을 기다리는 실행이 teardown 을 얼마나 늦추는지는 재지 않았다 —
훅 풀의 teardown 이 그 명령을 끝내지만 그 단계는 세션과 런타임 뒤에 온다. 설계 문서 둘에는 승인본을 고치지 않고 절을
더했다(옛 `hook-shell-cancellation-ee80.md`(마지막 판본 `2a1a59b2`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §12,
옛 `hook-cancellation-followups-ee93-ee97.md`(마지막 판본 `8613c51b`, 지금은 [`../design/hook/hook-cancellation.md`](../design/hook/hook-cancellation.md)) §14).

**어디** *(2026-10-08)* — `skill/hook/declarative/AbstractDeclarativeShellHook.java`(`ignoresInterrupt`, `runShell`),
`skill/hook/declarative/DeclarativePostToolHook.java`, `skill/hook/declarative/SignalDetachedHookContext.java`,
`skill/hook/SkillHookSet.java`(`reportEvents`), `hook/execution/ExecutionHook.java`(`ignoresInterrupt`),
`hook/execution/HookContext.java`(`getExecutionCancellation`).

## EE-99 — 코드 비헤이비어 포크는 `onStart` 중의 인터럽트에 여전히 `BLOCKED` 로 끝난다 · **열림** *(트리거 대기)*

*(2026-10-07 등록. 출처는 EE-93~EE-97 설계 리뷰. 읽어서 본 것이고 돌려 보지 않았다.)*

**무엇을.** `SubagentBehaviorRunner` 도 `onStart` 체인 뒤에 취소를 읽어 인터럽트된 결과로 끝내게 할지 정한다.

**왜.** EE-94 는 ReAct 포크만 고쳤다. 코드 비헤이비어 포크의 `onStart` 게이트에는 신호가 가지 않는다
(`SubagentOnStartGate.context` 의 신호 없는 오버로드). 그래서 그 훅의 명령은 신호로는 멈추지 않고, 백그라운드로 돌던 그
포크를 `Task.stop` 으로 멈추면 워커의 스레드 인터럽트에 훅 실행기가 block 으로 답해 포크가 `BLOCKED` 와 "interrupted before
the hook returned a verdict" 사유로 끝난다. 같은 정지가 ReAct 포크에서는 `INTERRUPTED` 다. 비헤이비어는 전사도 `onStop` 도
없으므로 차이는 부모 모델이 읽는 이유와 문자열뿐이다.

**어디** *(2026-10-07)* — `subagent/behavior/SubagentBehaviorRunner.java:168`(`checkOnStartHooks`),
`subagent/execution/SubagentOnStartGate.java`.

**언제 다시 볼까.** 코드 비헤이비어 서브에이전트에 `onStart` 훅을 걸고 백그라운드로 돌리는 배포가 생길 때.

## EE-100 — 압축 중에 인터럽트된 턴은 실패한 압축 시도를 결과와 `CompactBoundary` 로 보고한다 · **열림**

*(2026-10-07 등록. 출처는 EE-93~EE-97 설계 리뷰. 결과의 `compactionEvents` 는 테스트로 봤고, `CompactBoundary` 와 전사 봉인은
읽어서 봤다.)*

**무엇을.** 요약이 취소되어 실패한 압축을, 그 턴의 `compactionEvents` · `CompactBoundary` 이벤트 · 전사 봉인에서 뺄지 정한다.

**왜.** EE-95 뒤로 AUTO 요약 호출은 인터럽트에 끊기고, 차단 한도 **아래**에서 가드는 그것을 "시도했으나 실패한 압축" 으로
돌려준다(`COMPACT` + 실패 결과). 턴의 루프는 `COMPACT` 가지에서 성공 여부를 보지 않고 메타데이터를 `compactionEvents` 에
더하고, `CompactBoundary` 를 내고, 전사를 봉인한 뒤에야 자기 LLM 호출에서 인터럽트로 끝난다. 그래서 인터럽트된 턴의 결과에
일어나지 않은 압축의 기록이 하나 실리고, 스트림을 듣는 쪽은 압축 경계를 본다. 실패한 압축이 그렇게 보고되는 것은 이 변경
전부터의 동작이다(프로바이더 오류로 실패한 요약도 같다) — 새로운 것은 인터럽트가 그 경로를 만든다는 것뿐이다. 차단 한도
위에서는 `BLOCK` 가지가 먼저 끝내므로 실리지 않는다. 포크는 `compactionEvents` 를 싣지 않는다.

**어디** *(2026-10-07)* — `agent/impl/orca/OrcaAgentExecutor.java`(루프의 `case COMPACT`),
`OrcaAgentExecutorHookCancellationTest.reactTurn_interruptDuringTheSummaryCall_inTheAutoBand_endsTheTurnInterrupted`(지금의 답을
고정한 테스트).

**언제 다시 볼까.** `CompactBoundary` 나 `compactionEvents` 를 사용자에게 "압축됨" 으로 보여 주는 호스트가 실패한 시도를
구분하지 못한다는 보고가 올 때.

## EE-101 — 보고 이벤트의 셸 명령을 인터럽트에 멈추게 하는 옵션이 없다 · **열림** *(트리거 대기)*

*(2026-10-08 등록. 출처는 EE-98 의 결정.)*

**무엇을.** 보고 이벤트의 훅이 "실행이 인터럽트되면 이 명령을 멈출 것" 을 선언할 수 있게 할지 정한다(`failOpen` 처럼 훅별
옵션, 기본은 지금대로 멈추지 않음).

**왜.** EE-98 뒤로 보고 이벤트의 셸 명령은 인터럽트에 멈추지 않고, 그것을 바꿀 설정이 없다. 대부분의 보고 훅(정리 · 감사)에는
그것이 맞지만, 끝까지 돌 이유가 없는 긴 보고 명령 — 실행이 살아 있을 때만 뜻이 있는 알림이나 동기화 — 을 가진 배포에서는
중단된 실행과 다음 입력이 그 명령의 남은 `timeout` 만큼 기다린다. 지금 줄 수 있는 답은 "`timeout` 을 짧게" 뿐이다. 요청이
없는데 옵션을 먼저 두지 않기로 했다 — 방금 걷어 낸 것이 요청 없이 둔 옵션이었다.

**어디** *(2026-10-08)* — 지을 때 쓸 것은 남아 있다. 보고 컨텍스트는 여전히 신호를 싣고(`hook/event/OnStopContext.java` 와 같은
모양의 다섯, `CancellationSignals.liveOrEmpty`), 발화 지점은 여전히 그것을 넘긴다. 옵션이 할 일은 둘이다 — 그 훅이 셸
실행기에게 뷰(`skill/hook/declarative/SignalDetachedHookContext.java`) 대신 컨텍스트를 넘기고, `ignoresInterrupt()` 에 `false`
로 답하는 것(`skill/hook/declarative/AbstractDeclarativeShellHook.java`, `DeclarativePostToolHook.java`). 그렇게 지으면 EE-80 의
보고 규칙이 그 훅에서만 돌아온다: 돌던 명령은 멈추고, 이미 취소된 실행에서 발화한 명령은 끝까지 돈다 — EE-98 이 없앤 경합이
그 훅에 다시 생긴다는 것을 옵션의 문서에 적어야 한다.

**언제 다시 볼까.** 보고 훅 때문에 인터럽트 뒤의 다음 입력이 늦는다는 보고가, `timeout` 을 줄여서는 풀리지 않는 형태로 올 때.

## EE-102 — 실행 환경 제공자가 "이번 실행" 의 호출자 옵션을 볼 수 없다 · **닫힘** *(2026-10-17)*

*(2026-10-17 등록. 출처는 GitHub 이슈 #252 — aimon-sandbox 의 워크스페이스 관리(kangwoo/aimon-sandbox#25) 설계가 짚었다.)*

**무엇을.** `EnvironmentRequest` 에 호출자가 이번 실행에 붙인 값을 싣는다. 제공자는 정의(`definitionAttributes()`)나 세션으로만
배치를 정할 수 있었고, "이번 실행은 워크스페이스 X 에서", "붙은 것이 없으면 거절" 같은 실행별 옵션은 호스트가 실행 전에 따로
쓰는 세션별 저장소가 되거나(턴마다 저장소 읽기 하나), 실행 id 를 미리 알 수 없는 루틴에서는 아예 표현할 수 없었다.

### 닫힘 (2026-10-17)

`EnvironmentRequest.requestAttributes(): Map<String, String>` 을 더했다. 기본은 빈 맵이고, 제공자 SPI 에는 메서드를 더하지 않았다.

- **무엇이 실리나.** 실행 속성 가운데 `environment.` 로 시작하는 것만, 접두사를 떼고. 규칙은 `EnvironmentRequestAttributes.extract`
  한 곳에 있다. 값은 `String` 만 받는다 — 다른 타입(그리고 `null`)이나 접두사뿐인 키는 그 실행의 환경을 사용 불가로 만들고
  제공자를 부르지 않는다. 버리거나 `toString` 으로 바꾸지 않는 것은, 배치 입력이 조용히 사라지면 "붙은 것이 없으면 거절" 이
  열려 버리기 때문이다. 오류 메시지와 `EnvironmentRequest.toString()` 은 키 이름만 찍고 값은 찍지 않는다.
- **어느 경로가.** 메인 턴(슬래시 · rewake 리플레이 포함)은 `SubmitOptions` 의 실행 속성에서. 스케줄 루틴은 호스트가 주는 새
  해석기 `RoutineExecutionAttributes` 에서 — 실행 id 를 만든 뒤 실행마다 한 번 묻고, 그 답 전체를 단계의 `ToolContext` 에도
  `EXECUTION_ATTRIBUTES_KEY` 로 싣는다. 해석기는 `SchedulingEngineBuilder.routineExecutionAttributes` ·
  `SchedulingSpec.withRoutineExecutionAttributes` · 스타터의 `RoutineExecutionAttributes` 빈으로 닿는다(엔진을 만들지 않는
  백엔드에서 빈을 정의하면 시작이 실패한다). 해석기가 던지거나 `null` 을 주면 실행은 멈추지 않고 환경이 사용 불가가 된다.
- **어느 경로가 아닌가.** 포크 · 스킬 포크 · 워크플로 단계 · 워크플로 러너 · CLI 부트스트랩 탐색. 포크의 배치는 `parent` 의
  몫이다. 부모 턴의 `environment.*` 속성은 포크의 도구에는 여전히 보인다.
- **신뢰.** 실행 속성은 호스트가 채운다. 루틴의 값을 `ScheduledTask` 필드가 아니라 해석기에서 받는 것은, 태스크를 모델이
  만들기 때문이다(`ScheduleTaskTool`).

**운영자에게 보이는 변화.** `environment.` 는 이제 예약된 접두사다. 그 아래에 `String` 이 아닌 값을 이미 싣던 호스트의 턴은
파일 · 셸 도구가 실패한다. `CHANGELOG.md` 의 `[Unreleased]` 에 적었다.

**테스트.** `EnvironmentRequestAttributesTest`, `EnvironmentRequestTest`, `ExecutionEnvironmentsTest`(새 오버로드),
`OrcaAgentExecutorRequestAttributesTest`(`DefaultLiveSession.submit` 부터 제공자까지, 비문자열 값, enricher 가 바꿀 수 없음),
`DefaultSubagentExecutorTest.environmentRequestOmitsParentRequestAttributes`, `WorkflowToolAttributesTest.stepsCarryNoRequestAttributes`,
`GraalJsEnvironmentRequestTest.stepsCarryNoRequestAttributes`, `RoutineExecutorExecutionAttributesTest`,
`SchedulingEngineBuilderTest.routineExecutionAttributesReachTheRoutineExecutor`,
`AimonStackBuilderTest.suppliedRoutineExecutionAttributesReachTheEnvironmentRequest`,
`AimonSpecSliceTest.routineExecutionAttributesBean`.

**어디** *(2026-10-17)* — `environment/EnvironmentRequest.java`, `environment/EnvironmentRequestAttributes.java`,
`environment/ExecutionEnvironments.java`(세 인자 오버로드), `agent/impl/orca/OrcaAgentExecutor.java`(`execute` 의 해석 자리),
`scheduling/RoutineExecutionAttributes.java`, `scheduling/RoutineExecutor.java`(`resolveExecutionAttributes`),
`scheduling/SchedulingEngineBuilder.java`, `aimon-bootstrap` 의 `spec/SchedulingSpec.java` · `AimonStackBuilder.java`,
`aimon-spring-boot-starter` 의 `AimonSchedulingAutoConfiguration.java`.

## EE-103 — 실행별 환경 속성의 통로 모양은 릴리스 전에만 값없이 바뀐다 · **닫힘** *(2026-10-17)*

*(2026-10-17 등록. 출처는 EE-102 설계 Q1 · Q5.)*

**무엇을.** 다음 릴리스 전에 둘을 정한다. (1) 접두사의 철자 — 지금의 `environment.` 냐, 호스트 키와 덜 부딪힐
`aimon.environment.` 냐. (2) 통로 — `executionAttributes` 안의 접두사냐, 따로 타입을 가진 `SubmitOptions.environmentAttributes(Map<String, String>)`
냐.

**왜.** 둘 다 공개 계약이고, aimon-sandbox 의 워크스페이스 관리가 그 위에 지어진다. 릴리스에 실리면 바꾸는 값이 붙는다 — 지금은
`CHANGELOG.md` 의 `[Unreleased]` 에 있어 붙지 않는다. (1) `environment.` 는 이슈의 예를 따른 것이고, 그 아래에 비문자열 값을 이미
싣던 호스트의 턴은 이 변경으로 환경을 잃는다(EE-102 의 "운영자에게 보이는 변화"). 접두사가 길수록 그런 호스트가 줄어든다. (2) 타입
필드는 더 엄격하지만(문자열 규칙을 컴파일러가 지킨다) 세션 인박스 코덱 셋(Mongo · Postgres · Redis)과 `SubmitOptionsCodec` 에 새
필드가 들어가고, 실행 속성 옆에 둘째 통로가 생긴다.

**어디** *(2026-10-17)* — `environment/EnvironmentRequestAttributes.java`(`PREFIX`), `agent/SubmitOptions.java`,
`CHANGELOG.md` 의 `[Unreleased]`.

**언제 다시 볼까.** EE-102 를 싣는 릴리스를 자르기 전, 또는 aimon-sandbox 가 이 통로로 워크스페이스 옵션을 지을 때 — 둘 중
먼저 오는 쪽.

### 닫힘 (2026-10-17)

지금 모양 그대로 확정했다 — 통로는 `executionAttributes` 안의 접두사, 철자는 `environment.`. 코드는 바뀌지 않는다.

- **철자.** 이슈 #252 가 든 예와 같고, `definitionAttributes()` 가 쓰는 키와 접두사를 뗀 뒤의 모양이 맞는다. 비문자열 값을 이미
  싣던 호스트가 환경을 잃는 변화는 `CHANGELOG.md` 의 "Operator-visible" 항목이 알린다.
- **통로.** 타입 필드는 세션 인박스 코덱 셋과 `SubmitOptionsCodec` 에 새 필드를 들이고 실행 속성 옆에 둘째 통로를 만든다. 문자열
  규칙은 지금도 `EnvironmentRequestAttributes.extract` 한 곳이 실행마다 지킨다.

이 결정은 다음 릴리스부터 공개 계약이다. 바꾸려면 새 항목을 연다.

## EE-104 — 포크가 실행별 환경 속성을 명시적으로 받을 길이 없다 · **열림** *(트리거 대기)*

*(2026-10-17 등록. 출처는 EE-102 설계 Q6.)*

**무엇을.** 호스트가 켜는 옵트인으로, 포크(서브에이전트 · 스킬 포크 · 워크플로 단계)의 요청에도 부모 실행의 `requestAttributes`
를 실을지 정한다.

**왜.** EE-102 는 이슈가 말한 대로 포크가 암묵적으로 물려받지 않게 했다 — 포크의 배치는 `parent` 의 몫이고, 물려받으면 포크가
부모와 다른 격리 단위를 청할 수 있다(`execution-environment.md` §8 "포크는 부모의 격리 단위 밖으로 나가지 않는다"). 이슈는 명시적인 길에 대해서는
말하지 않았다. 부모와 같은 격리 단위 안에서 슬롯만 다르게 고르는 제공자라면 실행별 값이 포크에도 쓸모 있을 수 있다.

**어디** *(2026-10-17)* — `subagent/execution/DefaultSubagentExecutor.java`(`resolveExecutionEnvironment`).

**언제 다시 볼까.** 포크의 배치를 실행별 값으로 정해야 하는 제공자가 생길 때.

## EE-105 — 메인 턴의 환경 요청에는 실행 id 가 없다 · **열림**

*(2026-10-17 등록. 출처는 EE-102 설계 리뷰 2. 이 변경 전부터 있던 모양이다.)*

**무엇을.** 메인 턴의 `EnvironmentRequest` 에도 그 실행을 가리키는 값(`executionId()` 또는 턴 id)을 실을지 정한다.

**왜.** 메인 턴의 요청은 `sessionId` 만 싣고 `executionId()` 는 비어 있다(포크와 루틴만 싣는다). 그래서 EE-102 의
`requestAttributes()` 로 "이번 실행" 의 옵션을 받은 제공자도, 그 옵션을 같은 턴의 다른 관측(로그, 자기 저장소의 기록)과 맞출 키는
세션밖에 없다. aimon-sandbox #25 가 원한 것이 실행별 배치였으므로 그 쪽에서 먼저 부딪힐 것이다. 실행 id 는 세션 없는 실행에만
발급한다는 규칙(`docs/overview/glossary.md` §4)이 있어, 턴에 무엇을 실을지는 그 규칙과 함께 정해야 한다.

**어디** *(2026-10-17)* — `agent/impl/orca/OrcaAgentExecutor.java`(`execute` 의 해석 자리), `environment/EnvironmentRequest.java`
(`executionId` 의 javadoc: "session-less execution").

**언제 다시 볼까.** 제공자가 턴 단위로 상태를 맞춰야 한다고 보고할 때.

## EE-106 — 도구를 부르지 않는 턴은 환경의 알림을 듣지 못한다 · **열림** *(트리거 대기)*

*(2026-10-17 등록. 출처는 환경 알림 설계 §7 Q6 과 그 설계 리뷰. 읽어서 본 것이고 돌려 보지 않았다.)*

**무엇을.** 제공자가 첫 도구 호출 전에 이미 아는 환경의 사실 — `resolve()` 에서 정한 "이 세션은 이제 다른 워크스페이스에서
돈다" 같은 것 — 을 턴 시작에 한 번 비워 모델에게 보일지 정한다. 같은 `drainNotices()` 를 첫 LLM 호출 전에 부르고
`<system-reminder>` 로 렌더하면 된다. 그것을 "훅 결과" 로 볼지(이슈는 훅 결과에는 싣지 말라고 했다)가 함께 정할 것이다.

**왜.** #254 는 모델에게 가는 **도구 결과**에만 싣는다. 모델이 도구를 부르지 않고 답하는 턴은 아무것도 비우지 않으므로,
제공자가 알고 있는 사실도 그 턴에는 전해지지 않고 다음 도구 호출까지 남는다. 게으른 프로비저닝에서 재생성은 첫 도구
호출에서야 드러나므로 이슈가 겨눈 경우에는 문제가 없지만, aimon-sandbox 는 "다른 워크스페이스로 옮겨 갔다" 를 도구 호출
전에 알리는 데 이 경로를 기댈 수 없다.

**어디** *(2026-10-17)* — `core/environment/ExecutionEnvironment.java`(`drainNotices`),
`core/agent/impl/orca/OrcaAgentExecutor.java`(턴의 첫 LLM 호출 전 컨텍스트 조립).

**언제 다시 볼까.** 제공자가 `resolve()` 시점의 사실을 도구 호출 없는 턴에도 알려야 한다고 요청할 때.

## EE-107 — 사용자가 친 인라인 `/skill` 은 메인 턴의 환경 알림을 자기 스크래치 루프로 비운다 · **열림**

*(2026-10-17 등록. 출처는 환경 알림 설계 §7 Q2 · Q3 과 그 설계 리뷰. 읽어서 본 것이고 돌려 보지 않았다.)*

**무엇을.** aimon-sandbox 가 `drainNotices()` 를 구현할 때 큐의 범위와 수신 확인을 어떻게 둘지 그쪽 저장소에서 정한다. 코어의
계약(`execution-environment.md` §10.3 · §14, `ExecutionEnvironment.drainNotices` javadoc)은 "큐는 환경 인스턴스마다, 포크와 공유하지 않는다" 와
"돌려준 것이 곧 전달한 것" 이다.

**왜.** 셋이다. (1) 로컬 제공자처럼 포크에 부모의 인스턴스를 그대로 주는 제공자라면 포크의 첫 `Read` 가 "샌드박스가
재생성되었다" 를 가져가 포크의 모델만 듣는다. 부모의 `Task` 결과는 그 뒤에 비워지므로 부모는 비워진 트리를 모른 채 고친다 —
이슈가 막으려던 실패 그대로다. (2) 같은 일이 사용자가 친 `/skill` 에서도 일어난다. 그 루프의 도구 호출은 `SingleToolInvoker`
를 지나므로 비우지만, 결과는 스킬의 스크래치 루프로 가고 그 전사는 끝나면 버려진다. 메인 에이전트의 다음 턴은 듣지 못한다.
(3) 코어는 최대 한 번이다. 도구가 돌아온 뒤 결과가 기록되기 전에 실행이 버려지면 notice 도 사라지는데, 샌드박스가
`lastWorkspaceId` 같은 장부를 "비워졌다" 에 맞춰 옮기면 다음 턴은 그 사실을 다시 듣지 못한다. 엿보기/확인의 두 단계
SPI 는 설계에서 기각했다(`execution-environment.md` §2) — 창이 작고, 다음 재생성이 새 notice 를 만든다는 이유다.

**어디** *(2026-10-17)* — `core/subagent/execution/DefaultSubagentExecutor.java`(포크의 `EnvironmentRequest`, 부모 인스턴스를
그대로 받는 로컬 제공자의 주석), `core/agent/impl/orca/OrcaAgentExecutor.java`(슬래시 스킬 디스패처),
`core/tools/EnvironmentNotices.java`. aimon-sandbox 쪽은 `PendingNotices` 와 kangwoo/aimon-sandbox#25.

**언제 다시 볼까.** aimon-sandbox 가 `PendingNotices` 를 `drainNotices()` 로 옮길 때. 포크나 슬래시 스킬 뒤에 부모가 재생성을
모른다는 보고가 오면 바로.

> **2026-10-18 — (1) 과 (3) 은 aimon-sandbox 가 정했다. (2) 는 그쪽에서 풀 수 없어 남고, 항목은 그것으로 좁혀 열려 있다.**
> 제목도 그에 맞게 바꿨다(옛 제목: "환경 알림의 큐를 포크와 나누면 부모가 듣지 못하고, 받은 순간 확정이라 취소된 결과와
> 함께 사라진다"). 트리거는 왔다 — aimon-sandbox 가 `PendingNotices` 를 `drainNotices()` 로 옮겼다
> (`SandboxExecutionEnvironment.java:144`). 아래는 그쪽 `main` `80b9998` 에서 읽은 것이다. 그쪽의 설계는
> `docs/design/workspace-sandbox-core-033.md` §6.4 · §6.5 · §10, 미전달 초기화는 `docs/design/workspace-sandbox-unannounced-reset.md`
> (aimon-sandbox PR #29, 2026-10-18) 다.
>
> **(1) 은 닫혔다 — 큐는 인스턴스마다 하나이고, 포크가 만든 재생성은 부모의 다음 접속이 알린다.** 제공자는 루트든 포크든
> 요청마다 새 환경과 새 `PendingNotices` 를 만든다(`PendingNotices.java:31`). 큐를 나누지 않으니 포크가 부모의 notice 를
> 가져가지 못한다. 반대 방향 — 포크의 첫 접속이 샌드박스를 다시 만들어 그 notice 가 포크의 큐로 가는 것 — 은 인스턴스가
> 마지막으로 접속한 슬롯의 `(incarnation, generation)` 을 기억해 막는다. 부모의 다음 접속이 더 새 세대를 보고 자기 접속이
> 초기화를 보고하지 않았으면 "the sandbox was re-created since this execution last used it" 를 쌓는다
> (`PendingNotices.java:180-189`). 그래서 부모의 다음 도구 결과가 그것을 싣는다.
>
> **(3) 은 그쪽이 받아들였다 — 최대 한 번 그대로다.** 꺼낸 것이 곧 전달한 것이고, `drain()` 이 그 자리에서 장부를 옮긴다
> (`PendingNotices.java:316-340`). 결과가 기록되기 전에 버려진 drain 의 notice 는 사라진다 — 그쪽 설계 §6.4 가
> "Accepted, as core recommends" 로 적었다. PR #29 가 세션 레코드에 남기는 `unannouncedReset` 은 이 창을 덮지 않는다. 그것은
> **코어가 비우지 않는 경로**(훅 · 워크플로 단계 · 스테이징)에서 난 초기화를 위한 것이고, drain 이 그 notice 를 돌려주는
> 순간 지운다. 이 항목이 물은 것("수신 확인을 어떻게 둘지 그쪽에서 정한다")에는 답이 났으므로 닫힌 것으로 센다.
>
> **(2) 는 남는다 — 그리고 이제 코어의 일이다.** 다시 읽었다(2026-10-18). `OrcaAgentExecutor.executeCommand`(`:2147`)는 명령
> 컨텍스트에 **턴의 환경 인스턴스를 그대로** 싣고(`putExecutionEnvironment(commandContextBuilder, scope)`, `:2171`), 인라인
> 스킬의 도구 호출은 `SKILL_TOOL_DISPATCHER_KEY`(`:2211`) → `SingleToolInvoker`(`:152`, `EnvironmentNotices.deliver`) 로 그
> 인스턴스를 비운다. 결과는 스킬의 스크래치 루프로 가고 그 전사는 끝나면 버려진다. 포크 모드 스킬은 해당하지 않는다 —
> 포크 요청은 제공자에게서 자기 환경을 받는다. 그쪽은 이것을 코어의 빈틈으로 적었다 — *"The sandbox cannot tell a scratch
> loop from the main loop"*, *"only core can route or re-queue"*(그쪽 설계 §6.5 · §10 의 2). 그리고 PR #29 의 지속 기록도
> 여기서는 도움이 되지 않는다. 스크래치 루프의 drain 도 drain 이므로 레코드를 함께 지운다(`PendingNotices.java:335-337`).
> 그 notice 가 재생성이 아니라 워크스페이스 전환이나 세대 notice 였어도 결과는 같다.
>
> **정할 것(정하지 않았다).** 코어가 인라인 `/skill` 의 루프에서 비운 notice 를 메인 에이전트의 다음 턴에 다시 실을지,
> 그 루프에서는 아예 비우지 않을지, 지금 모양을 계약으로 적을지. **언제 다시 볼까** 는 그대로 둔다 — 슬래시 스킬 뒤에
> 부모가 재생성을 모른다는 보고가 오면 바로.

> **2026-11-06 — 경로의 이름이 바뀌었고 (2) 는 그대로다.** 위 노트가 짚은 `SKILL_TOOL_DISPATCHER_KEY` · `SkillToolDispatcher` 와
> `EnvironmentNotices.deliver` 경유는 [도구 호출 디스패처](../design/tool/tool-call-dispatcher.md) 로 대체되었다. 지금 인라인
> 스킬의 도구 호출은 명령 컨텍스트의 `ToolContextKeys.TOOL_CALL_DISPATCHER` 를 `narrow` 한 `DefaultToolCallDispatcher` →
> `SingleToolInvoker` 로 가고, 거기서 턴의 환경 인스턴스를 비운다(`EnvironmentNotices.drain`). 비운 notice 는
> `ToolDispatchResult` 옆 목록으로 나와 `LlmSkillExecutor` 가 스크래치 전사에 넣을 때 붙인다(`ToolDispatchResults.toToolUseResult`).
> 명령 컨텍스트가 턴의 환경 인스턴스를 그대로 싣는 것도 바뀌지 않았으므로, 메인 에이전트의 다음 턴이 그 notice 를 듣지 못한다는
> (2) 는 그대로 열려 있다.

## EE-108 — 훅이 `drainNotices()` 를 부르는 것을 막는 것은 문서뿐이다 · **열림** *(트리거 대기)*

*(2026-10-17 등록. 출처는 환경 알림 설계 §7 Q4.)*

**무엇을.** 훅 컨텍스트가 내주는 환경을 `drainNotices()` 만 빈 목록으로 답하는 뷰로 감쌀지 정한다.

**왜.** `HookContext.getExecutionEnvironment()` 는 날 환경을 준다. Java 훅이 거기서 `drainNotices()` 를 부르면 그 notice 는
모델에게 가지 않고 사라진다. 지금은 javadoc 이 "도구와 훅은 부르지 말 것" 이라고 적을 뿐 강제하지 않는다. 감싸는 뷰는
나머지 메서드를 모두 넘겨야 하고, 훅의 셸 액션이 도구와 **같은 인스턴스**의 셸에서 돈다는 성질(EE-9)을 깨지 않아야 한다 —
`isolatedFrom()` 의 동일성 비교도 걸린다.

**어디** *(2026-10-17)* — `core/hook/execution/HookContext.java`(`getExecutionEnvironment`, 이벤트 컨텍스트 열 곳이 같은 모양),
`core/toolinvocation/SingleToolInvoker.java`(`environmentOf`).

**언제 다시 볼까.** 훅이 notice 를 비우는 것이 실제로 발견될 때.

## EE-109 — 스테이징한 `hooks.json` 스크립트를 에이전트가 고칠 수 있다 · **닫힘** *(2026-10-19)*

*(2026-10-18 등록. 출처는 #273 설계의 실패 모드 F12. GitHub 이슈는 [#275](https://github.com/kangwoo/aimon-core/issues/275) 다 —
두 제공자에 걸친 설계 변경이라 #273 에서는 고치지 않는다.)*

**무엇을.** `AIMON_HOOK_DIR` 로 스테이징한 운영자 훅 스크립트를, 첫 확인 뒤에 에이전트가 고친 사본이 그대로 돌지 않게 한다.

**왜.** 스테이징 계층은 내용 키 하나당 사본의 **마커를 첫 확인 뒤로 믿는다**(`LocalStaging`). 사본은 에이전트가 쓸 수 있는
워크스페이스(`.aimon-staged/`)에 있다. 그래서 에이전트가 셸로 사본의 `guard.sh` 를 고치면 다음 발화도 그 고친 사본을 돌린다.
발화마다 다시 스캔하는 것은 **원본**의 수정을 잡을 뿐 사본의 수정은 잡지 못한다. 스킬 훅도 같은 노출이지만(EE-37 · EE-50),
운영자의 정책 훅이라 걸린 것이 더 크다. 사용자 층의 `~/.aimon/hooks/` 를 스테이징하면 그 사본을 모델이 파일 도구로 읽을 수도
있다. 지금 변조를 막는 배치는 `"shell": "host"` 하나다(가이드에 적었다).

**어디** *(2026-10-18)* — `core/skill/hook/declarative/ConfigHookDirectory.java`(`exportStaged`),
`core/environment/impl/LocalStaging.java`(마커 확인), 샌드박스 쪽 `SandboxStaging`.

**언제 다시 볼까.** 에이전트가 쓸 수 없는 자리에 스테이징하는 제공자가 생길 때, 또는 `hooks.json` 가드를 샌드박스에서
운영하기 시작할 때.

### 닫힘 (2026-10-19)

#275 에서 코어 쪽을 다 고쳤다. 목표는 **좁히기**다 — 사본이 첫 확인 뒤로 신뢰받는 *지속* 창과, 확인한 파일을 경로로 다시 여는
*파일 경합* 창을 닫았다. 같은 uid 의 에이전트가 **실행 중인** 훅 프로세스에 끼어드는 것은 막지 않으며, 그 조건은 EE-113 이다.

- **스테이징은 매 호출 검증한다.** `ExecutionEnvironment.stage()` 계약에 "기존 사본은 호출마다 내용 키에 대조하고, 앞선 호출이
  확인했다는 이유로 내주지 않는다" 를 적었다. `LocalStaging` 의 `verified` 집합을 없앴다 — 이 인스턴스가 만든 사본도 매번
  목록 · 해시를 확인하고, 다르면 다시 복사한다(나머지 파일 제거도 매번). 비용은 호출당 사본 목록 하나와 해시 하나다. 샌드박스의
  `SandboxStaging` 은 이미 매 호출 검증하고 있었다(#275 본문과 다르다 — 설계 §1).
- **정책 훅은 스테이징 사본에서 돌지 않는다.** 새 셸 SPI `RunDirectory` · `ShellFeature.RUN_DIRECTORY` ·
  `ExecutionOptions.getRunDirectory()` 로, 코어가 읽고 확인한 바이트를 명령과 함께 셸에 넘기고 셸이 그 실행만의 새 디렉터리에
  둔 뒤 끝나면 지운다. `hooks.json` 의 `AIMON_HOOK_DIR` 은 발화마다 원본을 읽어 그 디렉터리로 주고, 기능이 없는 셸에서는 돌리지
  않는다(`RUN_DIRECTORY_UNSUPPORTED`). 스킬 훅의 `AIMON_SKILL_DIR` 은 로드한 버전의 바이트(메모리 캐시)로 주고, 기능이 없는 셸에서는
  매 호출 검증하는 스테이징으로 물러선다. 셸이 둔 파일이 받은 바이트와 다르면 `HOOK_FILES_TAMPERED` 이고, 가드는 `failOpen` 과
  상관없이 막는다.
- **훅 명령의 입출력이 이름 있는 파일을 지나지 않는다(로컬).** `LocalShell` 은 훅 · 격리 명령에서 캡처 파일을 시작 직후 지우고
  열어 둔 채널로 읽으며, stdin 은 파이프로 준다.

샌드박스 쪽(`SandboxShell` 의 `RUN_DIRECTORY` 와 훅 · 격리 모드의 샌드박스 래퍼의 입출력 파일(`run-*`) — kangwoo/aimon-sandbox#33)은 EE-114 로 옮겼다.
그전까지 샌드박스에서 `AIMON_HOOK_DIR` 을 쓰는 `hooks.json` 핸들러는 돌지 않는다(가드는 막는다). 운영자에게 보이는 변화는
`CHANGELOG.md` 의 `[Unreleased]` 와 훅 설정 가이드에 적었다.

**테스트.** `LocalStagingTest`(EE-109 절), `LocalExecutionEnvironmentProviderStagingTest`(EE-37 이 매 호출로),
`RunDirectoryTest`, `LocalShellRunDirectoryTest`, `LocalShellHookIoTest`, `IsolatedShellActionExecutorTest`,
`SkillHookRunDirectoryTest`, `RunDirectoryUploadContractTest`(에이전트가 쓸 수 있는 업로드를 거치는 두 번째 제공자),
`DeclarativePreToolHookTest` · `DeclarativeShellHookBindingTest`(`HOOK_FILES_TAMPERED`), 그리고 두 통합 테스트
`HooksJsonExecutionEnvironmentIntegrationTest` · `SkillHookSkillDirIntegrationTest`.

**어디** *(2026-10-19)* — `core/environment/ExecutionEnvironment.java`(`stage` 계약), `core/environment/impl/LocalStaging.java`,
`core/shell/RunDirectory.java`, `core/shell/ShellFeature.java`, `core/shell/ExecutionOptions.java`,
`core/shell/exception/RunDirectoryIntegrityException.java`, `core/shell/impl/local/LocalShell.java`,
`core/skill/hook/declarative/HookRunFiles.java` · `ConfigHookDirectory.java` · `SkillHookDirectory.java` ·
`IsolatedShellActionExecutor.java` · `DefaultShellActionExecutor.java` · `ShellActionExecutor.java` · `ShellActionRunner.java` ·
`ShellHookOutcome.java` · `ShellHookVerdicts.java`.

## EE-110 — `subagentStart` 는 포크의 환경을 싣지 않는다 · **열림** *(트리거 대기)*

*(2026-10-18 등록. 출처는 #273 설계 §8.)*

**무엇을.** `subagentStart` 가 포크의 환경을 실어야 할 쓰임이 생기면, 포크의 환경을 그 훅보다 먼저 해석한다.

**왜.** EE-52 는 `subagentStop` 만 포크의 환경으로 옮겼다. `subagentStart` 시점에는 포크의 환경이 아직 없고, 먼저 해석하려면
포크의 `ExecutionId` 를 일찍 발급해야 하며(샌드박스는 셸을 `exec:{id}` 로 키를 단다) 해석 자리가 하나에서 둘로 나뉜다. 지금은
스폰한 쪽의 환경을 싣는 것이 문서화된 계약이다.

**어디** *(2026-10-18)* — `core/subagent/DefaultSubagentExecutionManager.java`(`fireSubagentStart`),
`core/subagent/execution/DefaultSubagentExecutor.java`(`resolveExecutionEnvironment`).

**언제 다시 볼까.** 포크의 워크스페이스를 시작 전에 준비하려는 `subagentStart` 훅의 요구가 실제로 올 때.

## EE-111 — aimon-sandbox 가 격리된 실행을 선언해야 한다 · **닫힘** *(2026-10-19)*

*(2026-10-18 등록. 출처는 #273 설계 §8 과 §9 Q1.)*

**무엇을.** aimon-sandbox 의 셸이 `ShellFeature.ISOLATED_EXECUTION` 을 선언하고 `ExecutionOptions.isIsolated()` 를 지키게 한다
— 상태 파일을 읽지도 저장하지도 않고, 세션 잠금 없이, 샌드박스 루트에서 프로파일의 기본 환경으로 시작한다. 그전까지 코어가
막을지(지금) 격리 없이 돌릴지(Q1)는 메인테이너가 다시 정할 수 있다.

**왜.** #273 뒤로 `hooks.json` 의 실행 안 명령은 실행 환경에서 **격리된 실행**으로만 돈다. 그 기능을 선언하지 않은 셸에서는
돌리지 않으므로(`ISOLATION_UNSUPPORTED`), 오늘의 샌드박스(`main` `80b9998`)에 `hooks.json` 을 함께 조립하면 `preTool` 가드가
일치하는 모든 도구 호출을 막는다(`failOpen` 이면 그냥 지나간다). 출하되는 조립 가운데 그 조합은 아직 없다. 우회는 핸들러마다
`"shell": "host"` 다.

**어디.** aimon-sandbox 의 `SandboxShell.supports` · `execute`, `ShellWrapper.INNER`(그쪽 `docs/design/workspace-sandbox.md` §9).
코어 쪽은 `core/skill/hook/declarative/IsolatedShellActionExecutor.java`. aimon-sandbox 쪽 이슈는 [kangwoo/aimon-sandbox#31](https://github.com/kangwoo/aimon-sandbox/issues/31) 다(2026-10-18 등록, #273
빌드의 초안 `sandbox-followup.md` 를 옮긴 것).

**언제 다시 볼까.** aimon-sandbox 가 이 기능을 담은 릴리스를 낼 때(닫는다), 또는 `hooks.json` 과 샌드박스 제공자를 함께 조립하는 호스트가
생길 때.

### 닫힘 (2026-10-19)

aimon-sandbox 가 내보냈다. [kangwoo/aimon-sandbox#31](https://github.com/kangwoo/aimon-sandbox/issues/31) 이
aimon-sandbox#32 로 합쳐졌고, `main` `553be78` 의 `SandboxShell.supports` 가 `ISOLATED_EXECUTION` 을 선언한다(`SandboxShell.java:609-611`,
2026-10-19 확인). 코어 쪽에서 바뀐 것은 없다 — 정리만 남아 있던 항목을 EE-109 의 변경(#275)에서 닫는다. Q1(그전까지 막을지)은
답할 필요가 없어졌다. 다만 같은 조합의 다음 조건이 새로 생겼다: `AIMON_HOOK_DIR` 을 쓰는 핸들러는 이제 `RUN_DIRECTORY` 도
필요하다(EE-114).

## EE-112 — 격리된 훅 실행의 환경 변수를 운영자가 정할 수 없다 · **열림** *(트리거 대기)*

*(2026-10-18 등록. 출처는 #273 설계 §9 Q3.)*

**무엇을.** `hooks.json` 의 격리된 실행이 받는 `PATH` 와 환경 변수를, 제공자의 기본값 밖에서 운영자가 정할 수 있게 할지 정한다.
가장 작은 모양은 `HookHotReloadBootstrap.Builder.commandEnvironment(Map<String,String>)` 다(조립 코드이지 `hooks.json` 이
아니다).

**왜.** 지금 격리된 실행은 환경의 **기본** 변수에 훅의 `AIMON_*` 만 더한다 — 로컬 제공자는 JVM 의 환경, 샌드박스는 프로파일의
환경이다. 에이전트는 그것을 바꿀 수 없으므로 무결성은 지켜지지만, 운영자가 훅에만 다른 `PATH` 를 주고 싶을 때 길이 없다.
`hooks.json` 의 프로젝트 층은 로컬 제공자에서 에이전트가 쓸 수 있는 경우가 많아, 거기에 키를 두면 기본 `PATH` 보다 강하지 않다.

**어디** *(2026-10-18)* — `core/skill/hook/declarative/IsolatedShellActionExecutor.java`, `core/config/hook/HookHotReloadBootstrap.java`.

**언제 다시 볼까.** 훅 전용 `PATH` 나 비밀이 필요하다는 운영 요구가 올 때.

## EE-113 — 에이전트와 실행 환경 안 정책 훅 사이에 권한 경계가 없다 · **열림** *(상류 블로커 대기)*

*(2026-10-19 등록. 출처는 EE-109 설계 §7. aimon-sandbox 쪽 짝은
[kangwoo/aimon-sandbox#34](https://github.com/kangwoo/aimon-sandbox/issues/34) "Run policy-hook execs under a separate uid (core
EE-113)" 다 — `sandbox-followup` 초안의 본문을 옮긴 것. 셸 SPI 제안은
[kangwoo/aimon-core#287](https://github.com/kangwoo/aimon-core/issues/287).)*

**무엇을.** `hooks.json` 의 실행 안 명령을 에이전트와 **다른 uid** 로 돌려, 같은 uid 라서 남는 위험을 경계로 바꾼다. EE-109 는
좁히기였고 이것은 경계다.

**왜.** 샌드박스 안의 모든 명령은 execd 의 uid 로 돌고, 에이전트의 셸도 같은 uid 다. 그래서 EE-109 뒤에도 에이전트는 **실행 중인**
훅에 끼어들 수 있다 — 실행 디렉터리를 쓰고, `/proc/<pid>/fd` 로 입출력에 끼어들고, 트레일러 nonce 를 읽고, `ptrace` 하거나
신호를 보낸다(`TIMEOUT` · `EXECUTION_FAILED` → `failOpen` 가드는 통과). 로컬 제공자에서는 에이전트의 `Bash` 가 JVM 의 uid 라
`"shell": "host"` 도 지켜지지 않는다.

**경계가 서는 조건**(`hook-tamper-boundary.md` §10, 전부 성립해야 한다):

1. 에이전트 uid A 가 root 가 아니고 H 나 root 가 될 수 없다 — `runAsNonRoot`, no-new-privileges, `CAP_SETUID` ·
   `CAP_DAC_OVERRIDE` · `CAP_FOWNER` · `CAP_SYS_PTRACE` · `CAP_KILL` 없음, H 에 닿는 setuid 바이너리 없음.
2. 훅 exec 가 H ≠ A 로 돈다. OpenSandbox `/command` 의 uid 인자를 쓰려면 execd 가 uid 를 바꿀 수 있어야 하고, 그 권한이 A 의
   프로세스에서 닿지 않아야 한다.
3. 훅 파일, 실행 디렉터리, 샌드박스 래퍼의 입출력 파일(`run-*`), 그 **부모 디렉터리**가 H 소유이고 A 가 쓸 수 없다. A 가 `/workspace` 를 가지므로 그 아래의 자리는 이름을
   바꿔 치울 수 있다 — H 의 자리는 A 가 쓸 수 있는 트리 밖(`/opt/aimon/hooks`, `/run/aimon`)이어야 한다.
4. 파일 도구의 소유자 불일치(aimon-sandbox `workspace-sandbox.md` §13.3)를 푼다 — files API 가 A 로 쓰고, 코어의 실행 디렉터리
   업로드는 H 로 써야 한다.
5. H 의 프로세스가 A 에서 닿지 않는다(`ptrace_scope` ≥ 1 이거나 uid 가 다르다). 훅의 출력 파이프는 파일이 아니라 execd 로 간다.
6. 이미지가 사용자 H, H 소유 디렉터리, `sha256sum` · `base64` 를 준다. 시드가 uid 1000 을 확인하듯 H 와 그 디렉터리를 확인한다.
7. 로컬 제공자에서는 에이전트의 `Bash` 가 JVM 과 다른 OS 사용자(또는 컨테이너)여야 한다 — `LocalShell` 안에서는 할 수 없다.
8. 훅이 들여다보는 워크스페이스는 언제나 A 가 쓸 수 있다 — 정책은 워크스페이스 파일을 믿지 않는다.

**진행** *(2026-10-19)*. 두 트리거 중 하나(OpenSandbox files API 의 uid 인자)가 왔다 — `release-1.1.1` 의
`/v1/filesystem/{uid}/{gid}/...`(opensandbox-group/OpenSandbox#2070)로 조건 4(파일 도구는 A, 실행 디렉터리 업로드는 H)가 풀린다.
`/command` 는 전부터 `uid`/`gid` 를 받되 execd 가 root(`CAP_SETUID`·`CAP_SETGID`, 그리고 프로세스 그룹 kill 에 `CAP_KILL`)여야
한다. 셸 SPI 는 #287 로 제안했다(`ShellFeature.HOOK_IDENTITY` / `ExecutionOptions.isHookIdentity()`, 기능이 없으면 오늘처럼 같은
uid 로 돌되 운영자가 opt-in 으로 필수화하면 `HOOK_IDENTITY_UNSUPPORTED` 로 막는다).

**남은 블로커는 상류다(조건 1).** execd 를 root 로 두면 에이전트 uid(A)가 localhost 로 execd 의 root API 에 닿고, 그 API 가 uid 0
명령까지 돌린다. HEAD(`0548e18f`)와 로컬 실행에서 토큰을 우회하는 두 경로를 확인했다 — 재실행 가능한 `/internal/init`(인증 앞단),
그리고 hardening launcher 가 꺼진 기본 상태에서 `EXECD_ACCESS_TOKEN` 을 env 로 받으면 `/command` 자식이 그 토큰을 상속한다. 둘 다
OpenSandbox 쪽 수정이 필요하며 그쪽 비공개 보안 채널로 올릴 사안이다. 분석과 이미지 계약·seed 초안은 aimon-sandbox
[`workspace-sandbox-hook-identity.md`](https://github.com/kangwoo/aimon-sandbox/blob/main/docs/design/workspace-sandbox-hook-identity.md)
(PR #37, 머지됨) 에 있다.

**어디** *(2026-10-19)* — 코어: `core/skill/hook/declarative/IsolatedShellActionExecutor.java`, 셸 SPI(`ExecutionOptions` 의 "환경의
훅 신원으로 실행" 표지나 `ShellFeature.HOOK_IDENTITY` — #287), `core/environment/impl/LocalStaging.java`. aimon-sandbox: `SandboxShell`,
`SandboxStaging`, 이미지 계약.

**같은 블로커에 걸린 설계** *(2026-11-06)*. 프로그래매틱 도구 호출의 셸 엔진 설계([`programmatic-tool-calling-shell.md`](../design/tool/programmatic-tool-calling-shell.md)
§13, PROPOSED)의 "전용 uid 모드" — PTC 런타임을 에이전트와 다른 uid 로 띄우는 것 — 도 조건 1 에 막혀 있다. 그 설계는 이 블로커가
있는 동안 같은 uid 를 한계로 두도록 되어 있다. 그 설계 §13.3 은 셸 SPI 의 실행 주체를 훅 전용이 아니라 일반 실행 주체로 요구하므로,
위 #287 의 `HOOK_IDENTITY` 제안은 착수 전에 그 요구와 함께 다시 본다. 또 그 설계가 찾은 사실 하나가 이 항목의 조건 5 에 닿는다 —
execd 는 명령 출력을 샌드박스 `$TMPDIR/opensandbox-execd/<id>.{stdout,stderr}` 에 스풀하고 지우지 않으므로, "훅의 출력 파이프는 execd
로 간다" 는 지금 배치에서 A 가 읽을 수 있는 파일을 지난다.

**언제 다시 볼까.** 다른 트리거(운영자가 신뢰하지 않는 에이전트를 상대로 샌드박스에서 `hooks.json` 가드를 돌리려 할 때)가 오거나,
위 상류 블로커(조건 1)가 OpenSandbox 에서 닫힐 때, 또는 운영자가 PTC 셸 엔진에서 `shell-engine-tool-scope` 를 넓히지 않고 호스트
도구를 코드에 열려 할 때.

## EE-114 — aimon-sandbox 가 실행 디렉터리를 선언하고, 훅 · 격리 명령의 입출력 파일(`run-*`)을 없애야 한다 · **열림**

*(2026-10-19 등록. 출처는 EE-109 설계 §8 과 §10 Q5 · Q7 · Q8. aimon-sandbox 쪽 이슈는
[kangwoo/aimon-sandbox#33](https://github.com/kangwoo/aimon-sandbox/issues/33) 이며, #275 빌드의 `sandbox-followup.md` 로 그 범위를
넓힌다. 구현은 [kangwoo/aimon-sandbox PR #35](https://github.com/kangwoo/aimon-sandbox/pull/35) 다 — 2026-10-19 확인 때 열려 있다.)*

**무엇을.** 두 가지다. (1) `SandboxShell` 이 `ShellFeature.RUN_DIRECTORY` 를 선언한다 — 실행 디렉터리의 파일을 exec 인자에
싣거나(작으면) 업로드한 뒤, 인자에 실은 SHA-256 다이제스트로 놓인 파일을 확인하고 나서 명령을 시작한다(규칙 3). 다르면
`RunDirectoryIntegrityException`. (2) `HOOK` · `ISOLATED` 모드에서 명령 · stdin · 출력이 `/workspace/.aimon-shell/<h>/run-*` 파일을
지나지 않게 한다(#33).

**왜.** EE-109 뒤로 `AIMON_HOOK_DIR` 을 쓰는 `hooks.json` 핸들러는 `RUN_DIRECTORY` 가 없는 셸에서 돌지 않는다
(`RUN_DIRECTORY_UNSUPPORTED`). 그래서 오늘의 샌드박스(`553be78`)에서는 그런 `preTool` 가드가 일치하는 모든 도구 호출을 막는다
(`failOpen` 이면 지나간다). 우회는 핸들러마다 `"shell": "host"` 다. 스킬 훅은 매 호출 검증하는 스테이징으로 물러서므로 돌지만,
확인과 인터프리터가 여는 사이의 경합은 남는다. 샌드박스 래퍼의 입출력 파일(`run-*.cmd|.out|.err`)은 백그라운드 루프가 명령이나 판정을 위조할 수
있는 자리다.

**정할 것.** Q8 하나 — 트레일러가 오면 훅의 백그라운드 자식을 끝낼지(샌드박스 쪽 동작 변화). 구현은 트레일러가 오고 약 0.5초 뒤 그
exec 의 프로세스 그룹을 끝낸다(`TRAILER_KILL_GRACE`, 샌드박스 #35) — 코어 문서는 #283 F4 가 맞췄다. 메인테이너의 확인은 샌드박스 쪽에서
아직 기다린다(EE-118).

> **2026-11-02 — 구현은 합쳐졌고 릴리스가 남았다. 항목은 그 하나로 열려 있다.** PR #35 는 2026-10-19 에 머지되었고 이슈 #33 은 닫혔다.
> 태그와 Central 에는 `at.aimon.sandbox:aimon-sandbox` 0.1.0(2026-10-05)뿐이고 이것은 #35 보다 앞선다. 그쪽 `main` 은 `0.1.1-SNAPSHOT` 이고
> 코어 `0.3.4-SNAPSHOT` 에 핀되어 있어 코어 0.3.4 릴리스 전에는 그쪽 릴리스도 막혀 있다. **닫는 조건은 #35 를 담은 aimon-sandbox 릴리스 하나다.**
> `main` 에서 처분된 둘: Q5 — 비공개 실행 디렉터리는 `/workspace/.aimon-shell/.run.`(`ShellWrapper.PRIVATE_PREFIX`). Q7 — 64 KiB 를 넘는
> 훅 명령은 거절한다. 그쪽 설계 `workspace-sandbox-run-directory.md` 가 Q5 · Q7 decided, Q8 pending 으로 적는다.

**어디** *(2026-10-19)* — aimon-sandbox 의 `SandboxShell.supports`(`:609-611`) · `execute`, `ShellWrapper`(`INNER`,
`INLINE_*_LIMIT`), `SandboxStaging`(주석과 테스트만). 코어 쪽은 끝났다(`IsolatedShellActionExecutor`, `DefaultShellActionExecutor`).

**언제 다시 볼까.** aimon-sandbox 가 이 기능을 담은 릴리스를 낼 때(닫는다), 또는 `hooks.json` 과 샌드박스 제공자를 함께 조립하는 호스트가
`AIMON_HOOK_DIR` 을 쓰려 할 때.

### 후속 — 코어 #283 (F1–F4) · 닫힘 (2026-10-19)

aimon-sandbox 가 실행 디렉터리를 구현하며([kangwoo/aimon-sandbox#33](https://github.com/kangwoo/aimon-sandbox/issues/33),
[PR #35](https://github.com/kangwoo/aimon-sandbox/pull/35)) 코어의 계약이 셸이 지켜야 할 것보다 느슨하거나, 셸이 알리는 것보다
덜 정확한 자리 넷이 나왔다. 코어 쪽은 [#283](https://github.com/kangwoo/aimon-core/issues/283) 에서 닫았다. EE-114 자체는 그 구현을 담은
aimon-sandbox 릴리스까지 **열림**이다. 설계는 [`../design/hook/hook-tamper-boundary.md`](../design/hook/hook-tamper-boundary.md) §3 · §4 · §7 (옛 `execution-environment-283-run-directory-followups.md`).

- **F1** — `RunDirectory.Builder.file` 이 둘 수 없는 경로를 미리 거절한다: 제어 문자(`Character.isISOControl` — U+0000–U+001F ·
  U+007F · U+0080–U+009F)가 든 경로와, 파일이면서 다른 경로의 부모 디렉터리인 경로(어느 순서로 더하든). 훅에서는
  `STAGING_FAILED` · `HOOK_DIR_STAGING_FAILED` 로 끝나고(가드는 `failOpen` 이 아니면 막는다), 변조(`HOOK_FILES_TAMPERED`)가
  아니며 스킬은 스테이징으로 물러나지 않는다.
- **F2** — `RunDirectoryIntegrityException` 과 `HOOK_FILES_TAMPERED` 의 말을 훅의 파일**이나 입력**(업로드한 stdin)으로 넓혔다.
  종류 enum 은 두지 않았다.
- **F3** — 실행 디렉터리 상한을 공개했다: `RunDirectory.MAX_TOTAL_BYTES`(4 MiB, 빌더가 강제). `HookRunFiles.MAX_BYTES` 는 없어졌다.
  샌드박스는 자기 8 MiB 추정 대신 이 상수를 따르면 된다.
- **F4** — `ExecutionOptions.isHook()` · `isIsolated()` 와 hook 가이드(ko/en)가, 실행 환경이 훅이 끝날 때 훅이 남긴 백그라운드
  작업을 끝낼 수 있다고 말한다. 로컬 제공자는 그런 작업을 두고 간다(실행 디렉터리는 곧바로 지운다).
- F5 는 샌드박스 쪽에서 #35 로 풀렸고 코어 변경이 필요 없다.

## EE-115 — 코어가 인터프리터에 직접 넘기는 `"script"` 핸들러 필드가 없다 · **열림** *(트리거 대기)*

*(2026-10-19 등록. 출처는 EE-109 설계 §10 Q6.)*

**무엇을.** `hooks.json` 의 `command` 핸들러에 `"script"` 필드(진입 파일 하나)를 더해, 코어가 그 바이트를 인터프리터에 직접
넘기게 할지 정한다. 한 파일짜리 훅에서는 "확인한 바이트가 곧 도는 바이트" 가 경로를 다시 여는 일 없이 성립한다.

**왜.** 명령은 운영자의 임의 텍스트라 코어가 그 안에서 "스크립트" 를 찾을 수 없다. 그래서 EE-109 는 확인을 실행 디렉터리로
옮겼고, 셸의 확인과 인터프리터가 파일을 여는 사이의 창은 실행마다 남는다. `"script"` 는 그 창을 진입 파일에 대해서만 없앤다 —
형제 파일의 `source` · `import` 는 여전히 경로로 연다. stdin 은 이미 JSON 페이로드가 쓴다.

**어디** *(2026-10-19)* — `core/config/hook/HookRegistryApplier.java`, `core/skill/hook/action/ShellAction.java`,
`core/skill/hook/declarative/IsolatedShellActionExecutor.java`.

**언제 다시 볼까.** 실행 중 창(EE-113 의 R1 가운데 파일 쪽)을 한 파일 훅에서라도 없애 달라는 요구가 올 때.

## EE-116 — 훅 실행 디렉터리의 두 한도가 상수다 · **열림** *(트리거 대기)*

*(2026-10-19 등록. 출처는 EE-109 설계 §10 Q3.)*

**무엇을.** `RunDirectory.MAX_TOTAL_BYTES`(실행 디렉터리 한 개, 4 MiB — #283 뒤로 공개 상수이고 빌더가 강제한다)와
`HookRunFiles.MAX_CACHED_BYTES`(스킬 바이트 캐시, 32 MiB)를 설정으로 열지 정한다(`AimonProperties` 나 `ExecutionEnvironmentSpec`).
설정으로 연 훅 한도는 이제 그 상수를 **낮출** 수만 있다. 올리는 것은 셸 SPI 의 변경이라, 상한을 확인하는 모든 셸이 새 값으로 다시
빌드되어 배포된 뒤에야 할 수 있다(#283 설계 Q6).

**왜.** 두 값 모두 근거 있는 측정 없이 정한 값이다. `hooks.json` 의 `hooks/` 가 4 MiB 를 넘으면 그 핸들러는 돌지 않고(가드는
막는다, 사유에 `.stageignore` 가 나온다), 스킬이 넘으면 스테이징으로 물러선다. 캐시가 넘치면 가장 오래 안 쓴 스킬부터 버리고 다음
발화에 원본을 다시 읽는다.

**어디** *(2026-10-19)* — `core/skill/hook/declarative/HookRunFiles.java`, `core/shell/RunDirectory.java`.

**언제 다시 볼까.** 누군가 한도에 걸렸다고 알려 올 때.

## EE-117 — 실행 디렉터리의 파일 이름이 유니코드 서식 문자를 실을 수 있다 · **열림** *(트리거 대기)*

*(2026-10-19 등록. 출처는 #283 설계 §7 Q2.)*

**무엇을.** `RunDirectory.Builder` (또는 스킬 적재)가 제어 문자 말고도 유니코드 서식 문자(`Cf` — 양방향 재정의 U+202A–U+202E ·
U+2066–U+2069, ZWJ)와 줄 · 문단 구분자(U+2028 · U+2029)가 든 파일 이름을 거절할지 정한다.

**왜.** #283 F1 은 **둘 수 있는가**를 기준으로 `Character.isISOControl` 만 거절했다. 위 문자들은 `sha256sum -c` 도, 바이트 단위
배치도 깨지 않는다. 다만 로그와 거부 사유에서 이름을 다르게 보이게 할 수 있다(`gaurd.sh` 처럼 보이는 `guard\u202e…`). 거절하면
배치의 문제가 아니라 이름 위조에 대한 정책이 되므로, 그 정책을 어디에 둘지(빌더, 스킬 적재, 로그의 이스케이프)부터 정해야 한다.
`RunDirectoryTest.nonControlCharactersAreAccepted` 가 지금의 결정(받는다)을 고정한다.

**어디** *(2026-10-19)* — `core/shell/RunDirectory.java`, 스킬 적재(`core/skill/repository`).

**언제 다시 볼까.** 서식 문자가 든 스킬 파일 이름으로 운영자를 속인 사례나 요구가 나올 때.

## EE-118 — 훅이 남긴 백그라운드 작업을 끝내는지 셸이 밝히지 않는다 · **열림** *(트리거 대기)*

*(2026-10-19 등록. 출처는 #283 설계 §7 Q4 · Q3.)*

**무엇을.** "명령이 끝나면 그 명령이 남긴 것을 끝낸다" 를 `ShellFeature` 로 선언하게 할지(Q4), 그리고 훅보다 오래 가야 하는
작업의 길로 hook 가이드가 `setsid` · `nohup` 을 안내할지(Q3) 정한다.

**왜.** #283 F4 는 `ExecutionOptions.isHook()` 에 "셸은 끝낼 수 **있다**" 고만 적었다. aimon-sandbox(#35)는 끝내고 `LocalShell` 은
두고 간다. 지금은 그 차이로 갈라지는 호출자가 없고, 가이드의 권고(훅의 프로세스가 아닌 곳에 넘긴다)는 어느 쪽에서도 맞다.
`setsid` 는 제공자가 고른 동작을 제공자마다 다르게 비켜 가는 길이라 안내하지 않았다 — 샌드박스 쪽 Q8 의 메인테이너 확인과 함께 다시
본다(EE-114).

**어디** *(2026-10-19)* — `core/shell/ShellFeature.java`, `core/shell/ExecutionOptions.java`, `docs/features/hook/hook-config-guide.md`.

**언제 다시 볼까.** 호스트가 셸마다 그 동작을 알아야 할 때, 또는 메인테이너가 샌드박스 #35 의 Q8 을 다르게 정할 때.

## EE-119 — `failOpen` 훅만 있는 스킬도 끊기는 경로의 도구를 거절당한다 · **열림** *(트리거 대기)*

*(2026-11-02 등록. 출처는 설계 문서 재구성의 충돌 D-8. 읽어서 본 것이고 돌려 보지 않았다.)*

**무엇을.** 활성 스킬이 있을 때 백그라운드 `Workflow` · `WorkflowJs` · `Task` 와 `ScheduleTask` 를 거절하는 판정에서 `failOpen` 훅을 뺄지 정한다.

**왜.** 판정이 이벤트 기준이다. `SkillHookSet.hasGuards` 는 가드 이벤트와 선언된 이벤트만 보고 `failOpen` 을 보지 않으므로, `failOpen: true`
인 감사용 `preTool` 훅만 가진 스킬도 위 도구를 거절당한다. 같은 훅이 `hooks.json` 에서는 가드가 아니다(`HookRegistryApplier` 의
`guard = guardEvent && !failOpen`). 과하게 닫히는 쪽이라 지금 위험은 없고, 비용은 감사 훅을 단 스킬이 백그라운드 일을 시작하지 못하는 것이다.
지금의 동작과 낱말(가드 이벤트 · 가드 훅)은 [`../design/hook/hook-environment.md`](../design/hook/hook-environment.md) §12 와
[`../design/hook/hook-fail-closed.md`](../design/hook/hook-fail-closed.md) §1 에 있다. 관찰 전용 스킬 훅의 WARN 은 `Workflow` · `WorkflowJs` · `Task` 에만
있고 `ScheduleTask` 에는 없다 — 좁힐 때 함께 본다.

**어디** *(2026-11-02)* — `core/skill/hook/SkillHookSet.java`, `core/skill/hook/SkillScopedHookRegistry.java`(`activeGuardSkills`),
`core/config/hook/HookRegistryApplier.java`, `core/tools/HookRegistryAccess.java`, `core/tools/scheduling/ScheduleTaskTool.java`.

**언제 다시 볼까.** 감사용 스킬 훅을 달고 백그라운드 도구를 쓰려는 배치가 나올 때.

## EE-120 — 셸 엔진의 stdin 통로와 업로드된 비밀의 창 · **열림** *(상류 블로커 대기)*

*(2026-12-21 등록. 출처는 도구 설계 문서 2차 재구성 — 옛 `programmatic-tool-calling-shell.md` §15 열린 질문 1 · 2.)*

**무엇을.** PTC 셸 엔진의 응답 파일·폴링을 실행 중 stdin 통로로 바꾸고, 비밀 파일이 업로드되어 런타임이 지우기까지의 창을 줄인다.

**왜.** 지금 호스트는 응답을 샌드박스 안 파일로 쓰고 런타임이 그것을 폴링하며, 키는 실행 디렉터리의 비밀 파일로 업로드된다. 두 가지 모두
OpenSandbox execd 가 실행 중인 명령에 stdin 을 넘기지 못해서다. 우리 API 를 바꿔도 풀리지 않는 업스트림 제약이다. stdin 이 열리면 키도
파일 대신 그쪽으로 옮긴다. [EE-113](#ee-113--에이전트와-실행-환경-안-정책-훅-사이에-권한-경계가-없다--열림-상류-블로커-대기) 과 함께 같은
uid 의 한계를 줄이는 일이다.

**어디** *(2026-12-21)* — `core/tools/code/shell/ShellCodeExecutionEngine.java`, `core/shell/RunDirectory.java`, aimon-sandbox `SandboxShell`.

**언제 다시 볼까.** OpenSandbox execd 가 실행 중 stdin 을 받게 될 때.

## EE-121 — 스캔과 머티리얼라이저가 읽지 못한 파일을 다르게 다룬다 · **열림**

*(2026-12-21 등록. 출처는 도구 설계 문서 2차 재구성의 결정 G3 ⑦.)*

**무엇을.** 스킬 디렉터리의 읽지 못한 파일을 스캔(실패)과 머티리얼라이저(건너뜀)가 같은 규칙으로 다루게 한다.

**왜.** 같은 자원이 클래스패스 소스로는 거부되고 머티리얼라이즈 사본으로는 파일이 빠진 채 쓰일 수 있다
([`../design/tool/execution-environment-staging.md`](../design/tool/execution-environment-staging.md) §10). 이것을 풀 길이었던 EE-6 은
머티리얼라이저를 유지하기로 닫혀 다른 해소 경로가 없다.

**어디** *(2026-12-21)* — `core/skill/repository/BundledSkillMaterializer.java`, `core/environment/impl/LocalStaging.java`.

**언제 다시 볼까.** 머티리얼라이저를 손보거나 빠진 파일로 스킬이 오동작한 보고가 나올 때.
