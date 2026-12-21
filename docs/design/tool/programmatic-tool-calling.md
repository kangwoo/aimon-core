# 프로그래매틱 도구 호출 — 모델이 쓴 코드가 도구를 부르는 실행 경로

> **Status**: IMPLEMENTED — `aimon-core` (`at.aimon.core.agent.tool`, `at.aimon.core.programmatic`, `at.aimon.core.tools.code`,
> `at.aimon.core.tools.code.shell`), `aimon-graaljs` (`at.aimon.graaljs.code`), `aimon-code-engine-testkit`. 셸 엔진은
> [셸 엔진 문서](programmatic-tool-calling-shell.md), 관문의 입구와 천장은 [도구 호출의 단일 입구](tool-call-dispatcher.md)가 정한다.
> 열린 질문은 §18.

## 1. 목적과 범위

ReAct 루프에서는 도구 호출 하나가 LLM 왕복 한 번이고, 그 결과가 전부 컨텍스트에 쌓인다. 스무 개 호스트의 상태를 읽어 이상한
셋만 고르는 작업은 스무 번의 왕복과 스무 개의 관찰을 남긴다. 그 관찰 대부분은 다음 호출에 값을 옮겨 적는 데만 쓰인다.

**프로그래매틱 도구 호출**(programmatic tool calling, 이하 PTC)은 모델이 그 반복을 코드로 쓰게 한다. 코드가 도구를 함수로 부르고,
루프·조건·필터·집계는 코드 안에서 끝나며, **코드의 출력만** 관찰로 돌아간다. 중간 도구 결과의 본문은 트랜스크립트에 들어가지
않는다. 모델에게 가야 하는 환경 알림과 훅 피드백은 따로 모아 돌려준다(§11.1).

**코드는 AIMON 쪽에서 돈다.** 로컬 JVM 안의 GraalJS isolate 이거나, 에이전트의 `ExecutionEnvironment` 가 샌드박스일 때 그 안의
Python 이다. LLM 제공자가 호스팅하는 실행 컨테이너는 쓰지 않는다(§14).

세 문서의 나눔:

| 문서 | 정하는 것 | 이 문서 없이 성립하는가 |
|---|---|---|
| [도구 호출의 단일 입구](tool-call-dispatcher.md) | `ToolCallDispatcher`, `ToolCallOrigin`, 천장(허용 목록 + programmatic 설정의 상한)의 상속과 좁히기 | 성립한다 |
| 이 문서 | 모델이 보는 표면, 엔진 선택, 호출 가능 집합, 코드 경로 규칙, 엔진 SPI, GraalJS 엔진, 관찰·한도·보안 모델 | 단일 입구에 기댄다 |
| [셸 엔진](programmatic-tool-calling-shell.md) | 샌드박스 안 Python 실행, 프로토콜, 프로세스 구조, 같은 uid 의 한계와 도구 범위 | 이 문서에 기댄다. 제공자에 요구하는 것은 [실행 환경](execution-environment.md) §14 |

정본이 따로 있는 주제:

| 주제 | 정본 |
|---|---|
| 도구 호출 관문의 순서(이하 "관문"), 스키마 검증 | [도구 계약](tool-contract.md) |
| 관문의 입구, 호출 경로, 천장의 상속(포크·슬래시 스킬·모델이 부른 인라인 스킬·백그라운드 `Workflow`) | [도구 호출의 단일 입구](tool-call-dispatcher.md) |
| 부작용 축, 실링(부작용 등급의 상한), 승인 관문의 동작 | [부작용 축](side-effect-axes.md) |
| 셸 SPI, 스트리밍, 취소, `RUN_DIRECTORY` | [셸 계약](shell-contract.md) |
| 환경의 타입·수명, write-once 도구 문맥 키, `[environment]` 알림의 통로, 샌드박스 제공자 계약 | [실행 환경](execution-environment.md) |
| 엔진·엔진 홀더의 수명 | [`scope-model.md`](../../overview/scope-model.md) 의 Application 표 |
| 병렬 실행 게이트 | [병렬 실행](parallel-execution.md) |
| deferred 도구 | [도구 검색](tool-search.md) |
| MCP 도구의 축 매핑, `annotationTrust` | [MCP 도구 통합](../integration/mcp-tool.md) |
| GraalJS 샌드박스 정책과 그 한계의 일반론 | [워크플로](../workflow/workflow.md) §7.3 |
| 도구 문맥의 트레이서, `tool.path`, fail-safe span 기록, 중첩 span 의 페이로드 정책, 슬래시 스킬 루프의 span | [트레이싱](../observability/tracing.md) |

용어:

| 용어 | 뜻 |
|---|---|
| 데이터 도달 범위 (`dataReach`) | 도구가 닿는 데이터·네트워크가 어디까지인가 — `ENVIRONMENT` / `HOST` / `EXTERNAL` (§6.1) |
| 엔진 고유 등급 | 코드가 도구를 거치지 않고 엔진 안에서 직접 할 수 있는 일의 부작용·파괴성·도달 범위 (결정 10) |
| 코드 경로 규칙 | 코드가 부른 도구에만, 관문 설정과 무관하게 브리지가 거는 규칙 (결정 12). 파일 도구의 경로 규칙(`PathRule`)과는 무관하다 |
| 실링 / 천장 | 실링은 부작용 등급의 상한([부작용 축](side-effect-axes.md)), 천장은 허용 목록과 programmatic 설정의 상한([단일 입구](tool-call-dispatcher.md)) |
| 격리 종류 | 환경 서술자의 `isolation()` — `HOST` / `SANDBOXED`. 엔진 선택의 입력이다(§5.2) |
| 셸 엔진의 용어(OpenSandbox, execd, PTC 런타임, 공존 프로세스, 전용 uid 모드) | [셸 엔진](programmatic-tool-calling-shell.md) 의 "목적과 범위" 절 |

---

## 2. 근거 — 외부 사례와 두 원칙

조사한 구현은 모두 같은 관찰에서 출발한다. **모델은 도구 호출 JSON 보다 코드를 훨씬 많이 보고 배웠고, 연쇄 호출에서 중간 결과를
모델에게 거쳐 보낼 이유가 없다.**

| 사례 | 이 설계가 가져온 것 |
|---|---|
| Anthropic PTC (`code_execution_20260120`, 도구별 `allowed_callers`) | opt-in(§6), 호출 경로 표시, 문자열 결과, Python 표면, `print` 가 결과 |
| Anthropic "Code execution with MCP" | 도구가 많을 때의 점진 노출(§17 의 판정 기준) |
| Cloudflare Code Mode (V8 isolate, 바인딩 RPC, 자격 증명은 감독자만) | 인프로세스 isolate 엔진(§9), "샌드박스의 출구는 바인딩뿐", 표준 출력 = 관찰 |
| smolagents `CodeAgent` / CodeAct | 엔진을 갈아 끼우는 구조(§8) |

공개된 수치는 팬아웃이 큰 과제에서 이득이고(75개 도구 벤치마크에서 청구 입력 토큰 약 −38%, 정확도 동일) 턴마다 순차 호출이
한두 번인 과제에서는 손해다(τ²-bench 비용 약 **+8%** — 스크립트 작성과 선언 노출의 고정 비용). 잘 맞는 경우는 많은 항목에 대한
팬아웃, 걸러 낼 수 있는 큰 결과, 반복 질의형 검색이고, 맞지 않는 경우는 순차·소량 호출, 호출 사이에 사용자 확인이 필요한 도구다.

여기서 두 원칙이 나온다. **PTC 는 기본값이 아니라 선택지다**(결정 1). **고정 비용을 최소로 한다** — 선언은 opt-in 한 도구에만,
언어는 하나만(결정 4, 5).

수치는 모두 Anthropic 컨테이너와 Claude 기준이다. 이 설계의 GraalJS·OpenAI 경로에 대한 근거가 아니며, 자체 평가(§17)로 확인한다.

Anthropic 문서가 꼽은 두 대안은 이 설계에서 다음과 같다. 앱이 코드를 로컬에서 직접 실행하는 형태는 GraalJS isolate(§9)이고,
호스트 프로세스로 임의 코드를 돌리는 형태는 미룬다(§14). 샌드박스에서 실행하고 도구 호출을 샌드박스 밖으로 돌리는 형태는
[셸 엔진](programmatic-tool-calling-shell.md)이다.

참고:

- Anthropic, [Programmatic tool calling](https://platform.claude.com/docs/en/agents-and-tools/tool-use/programmatic-tool-calling)
- Anthropic Engineering, [Introducing advanced tool use](https://www.anthropic.com/engineering/advanced-tool-use)
- Anthropic Engineering, [Code execution with MCP](https://www.anthropic.com/engineering/code-execution-with-mcp)
- Cloudflare, [Code Mode: the better way to use MCP](https://blog.cloudflare.com/code-mode/)
- [replicate/replicate-mcp-code-mode](https://github.com/replicate/replicate-mcp-code-mode)
- Wang et al., *Executable Code Actions Elicit Better LLM Agents* (CodeAct, 2024)

---

## 3. 설계 결정

| # | 쟁점 | 결정 | 이유 | 기각한 대안 |
|---|---|---|---|---|
| 1 | 직접 호출과의 관계 | 직접 호출은 그대로 두고 코드 실행 도구 `ExecuteCode` 를 하나 더한다 | §2: 순차 작업에서는 PTC 가 더 비싸다. 모델이 경우에 따라 고른다 | 모든 호출을 코드로만 받기 (Code Mode 의 단일 도구): 순차 작업이 손해를 본다 |
| 2 | 코드가 도는 곳 | AIMON 쪽. 엔진 SPI 뒤에 GraalJS(JVM 안)와 셸 엔진(샌드박스 안 Python) | 요구가 로컬 또는 샌드박스 실행이다. 제공자 중립이라 OpenAI 경로도 같다. 데이터가 제공자 컨테이너에 남지 않는다 | Anthropic `code_execution_20260120`: §14 |
| 3 | 코드가 부른 도구의 경로 | [단일 입구](tool-call-dispatcher.md) `ToolCallDispatcher` 를 `CODE` 경로로 지난다 — 직접 호출과 **같은** 관문. 그 위에 관문 설정과 무관한 **코드 경로 규칙**(결정 12)을 더한다 | 코드 경로가 관문을 우회하면 PTC 가 권한 우회 수단이 된다. 승인 관문은 opt-in 이라(출하되는 조립 어디에도 배선되어 있지 않다 — §13) 관문에만 기대면 기본 배치에서 아무것도 막지 않는다 | 관문만으로: 승인 관문이 없는 배치에서 코드 경로 제한이 사라진다 |
| 4 | 코드에서 부를 수 있는 도구 | **명시적 opt-in 만.** 에이전트 설정 `programmatic-tools` 에 이름을 적은 도구 중 도구 쪽 상한(`codeCallable`)과 코드 경로 규칙을 통과한 것. 생략하면 `ExecuteCode` 자체가 없다 | 고정 비용(§2)이 opt-in 한 만큼만 생긴다. 무엇을 코드에 여는지는 조립하는 쪽이 정한다 | 기본 "`READ_ONLY` 전부": 선언이 직접 목록과 겹쳐 매 iteration 토큰이 두 번 실리고, 외부로 나가는 도구가 자동으로 딸려 온다 |
| 5 | 언어 | **실행마다 하나.** 제안 시점에 격리 종류로 고른다(§5.2). 입력에 `language` 가 없다. 고른 엔진을 쓸 수 없으면 다른 언어로 내려가지 않고 `ExecuteCode` 를 내지 않는다 | 두 언어를 함께 노출하면 선언이 두 배다. 대화 도중 언어가 바뀌면 트랜스크립트의 이전 코드 패턴을 따라 쓴 코드가 실패하고 도구 블록 캐시가 깨진다 | `language` 입력: 토큰 두 배. 실패 시 자동 강등: 샌드박스에서 GraalJS 로 내려가 호스트 JVM 메모리 위험을 다중 사용자 서버에 들인다 |
| 6 | 코드가 받는 결과 | **언제나 문자열** — PostTool 훅을 지난 텍스트 결과 | Anthropic 표면과 같아 `json.loads(await f(...))` 습관이 통한다. 기존 마스킹 훅이 코드 경로에도 그대로 효력을 갖는다 | 구조화 값 전달: 텍스트에 없는 정보(잘린 출력, MCP 의 독립된 `structuredContent`)가 훅을 비껴 코드로 간다. 미룬다(§14) |
| 7 | 관찰 | **표준 출력이 관찰이다** — Python `print`, JS `console.log`. JS 의 반환값이 `undefined` 가 아니면 출력 뒤에 붙인다. 표준 오류(`console.error`, stderr)는 로그 | 두 엔진에서 같은 모양의 프로그램이 같은 관찰을 낸다. 모델은 스크립트 끝에서 결과를 출력하는 습관이 강하다(Anthropic·Code Mode 모두 출력이 결과) | JS 는 반환값만: `console.log` 로 찍은 결과가 로그 꼬리로 밀려 잘린다 |
| 8 | 중간 결과의 기록 | 트랜스크립트에는 넣지 않는다. TOOL span, PostTool 훅, `renderPayload` 에 남긴다. 환경 알림·훅 피드백은 브리지가 `ToolDispatchResult` 에서 모아 관찰 끝에 붙인다 | 감사와 UI 는 중간 호출을 봐야 하고 모델은 보지 않아야 한다. 알림을 중첩 결과에 붙이면 코드에 흡수되어 사라진다 | 숨김 메시지로 기록: 압축·재생 경로가 모두 그것을 알아야 한다 |
| 9 | 제안 문맥 | iteration 마다 `ToolOfferContext` 를 만들어 iteration 컨텍스트에 싣는다(슬래시 스킬 루프는 실행당 한 번 — §4). 제안 필터, 실링, 승인이 그 문맥의 `describe` 를 읽는다. 제안이 없는 호출자는 `ToolOfferContext.none()` | `ExecuteCode` 의 등급은 엔진과 호출 가능 집합에 달려 있다. 제안·실링·승인이 서로 다른 값을 보면 안 된다 | `Tool` 의 상수 getter 유지: `ExecuteCode` 의 등급을 정직하게 말할 수 없다 |
| 10 | `ExecuteCode` 의 등급 | `max(엔진 고유 등급, 호출 가능 집합 등급)`. GraalJS 의 고유 등급은 `READ_ONLY`·`NON_DESTRUCTIVE`·`ENVIRONMENT` 이고 `approvalDelegated=true` — 승인 관문은 `ExecuteCode` 를 묻지 않고 중첩 호출마다 판정한다. 셸 엔진의 고유 등급은 그 환경의 `Bash` 와 같고(`MUTATING`·`DESTRUCTIVE`), `ExecuteCode` 자체가 `Bash` 처럼 승인 대상이다 | 셸 엔진의 코드는 도구를 거치지 않고 작업 영역을 쓰고 지우고 프로세스를 띄운다 — `Bash` 와 같은 능력이다. 그것을 호출 가능 집합 등급으로만 서술하면 `READ_ONLY` 실링 아래에서 `Bash` 와 같은 능력이 `READ_ONLY` 로 제안되고, `Bash` 에 승인을 요구하는 배치에서 무승인 임의 실행 경로가 된다 | 호출 가능 집합 등급만: 위의 실링·승인 우회. 이름 특례로 승인 생략: 선언과 실제가 다른 도구 |
| 11 | 셸 엔진 `ExecuteCode` 의 승인 키 | **`Bash` 와 같은 키를 쓴다.** `ToolDescriptor.approvalKey()` 를 두고(기본값은 도구 이름), 셸 엔진 `ExecuteCode` 는 `Bash` 를 돌려준다. 저장된 허용과 거절이 양쪽으로 공유된다. 질의 문구는 키와 경로를 밝힌다 — `'Bash' — via ExecuteCode (Python), 'ExecuteCode(code=…)'`. 경로의 이름은 서술자의 `approvalVia` 가 싣는다. GraalJS `ExecuteCode` 는 승인을 위임하므로(결정 10) 키가 쓰이지 않는다 | 두 도구는 같은 능력이다 — `Bash` 의 저장된 허용은 이미 "이 세션에서 임의 셸" 이다. 키를 나누면 사용자가 `Bash` 를 **거절해도** 모델이 `ExecuteCode` 로 같은 일을 다시 묻게 되고, 거기서 한 번 허용하면 `Bash` 거절이 무너진다. 같은 능력에 두 번 묻는 것은 승인 피로를 늘려 무심한 허용을 부른다. 관문은 서술자만 보므로 경로의 이름도 서술자에 실려야 한다 | 별도 이름 `ExecuteCode`: 거절 우회와 이중 질의. 기억하지 않음(매번 질의): 스크립트마다 묻는 피로가 같은 결과를 낳는다. 승인 관문 쪽 이름 특례: 선언 축이 아닌 이름에 정책을 묻는다 |
| 12 | 코드 경로 규칙 | 관문 설정과 무관하게 브리지가 강제한다. ① `MUTATING` 이면서 `DESTRUCTIVE` 인 도구는 호출 가능 집합에서 뺀다(`READ_ONLY` 도구의 파괴성 축은 읽지 않는다 — `Tool#getDestructiveBehavior` 의 계약). ② `MUTATING` 호출은 스크립트당 도구별 상한(기본 20)을 센다. ③ 코드 경로는 **묻지 않는다** — 승인 관문은 저장된 승인이 있으면 통과, 없으면 거절하고, PermissionRequest 훅과 PreTool 훅의 `ASK` 는 거절로 읽는다. ④ `MUTATING` 이상 도구는 `programmatic-only` 에 넣을 수 없다(위반의 처리는 결정 19) | 승인 관문은 opt-in 이고 임계값도 바뀐다. 묻으면 스크립트가 사람을 기다린다 — 이것은 훅 종류를 가리지 않는다(PreTool 의 `ASK` 도 프롬프트를 띄운다). 기억된 승인을 무제한으로 타면 승인 한 번이 N 회 반복으로 증폭된다. `programmatic-only` 도구는 직접 호출이 없어 승인을 저장할 길이 없다 | 관문 위에만 짓기: 관문이 없는 배치(출하되는 모든 조립)에서 공집합이 된다 |
| 13 | 호출 가능 집합의 시점 | `ExecuteCode` 가 시작할 때 동결한다. 활성화되지 않은 deferred 도구는 제안 자격이 없어 집합에 들지 않는다(경고). `ToolSearch` 와 `ExecuteCode` 는 deferred 불가 | 스크립트 안에서 deferred 도구를 활성화해 집합을 넓히면 결정 4·10 이 무너진다. 코드는 `ToolSearch` 를 부를 수 없고, 직접 활성화하면 직접 목록에 나타나 `programmatic-only` 와 모순된다 | 실행 중 갱신: 동결이 깨져 위의 결정이 무너진다. `programmatic-tools` 도구를 `EAGER` 로 강제: 활성화 전에는 어차피 제안 자격이 없어 얻는 것이 없다 |
| 14 | 포크의 도구 호출 상한 | 상한을 스레드 안전한 공개 `ToolCallQuota` 로 꺼내 컨텍스트에 싣고, 브리지가 중첩 호출마다 `admit(1)` 한다 | 포크의 상한이 루프가 내는 호출만 세면 `ExecuteCode` 하나가 1회로 세어져 상한을 우회한다. 중첩 호출은 다른 스레드의 브리지가 내므로 쿼터는 스레드 안전해야 한다 | `ExecuteCode` 를 N 회로 사후 정산: 상한을 넘은 뒤에야 안다 |
| 15 | 재귀와 모델 호출 | LLM 을 부르거나 포크를 일으키는 도구, 도구 집합을 바꾸는 도구, 사용자 입력을 기다리는 도구는 `codeCallable=false` 다. 해당하는 것: `ExecuteCode`, `Task`, `Skill`, `WorkflowJs`, `Workflow`, `ToolSearch`, `MemoryChat`, `Wiki*`, 대화형 도구. ArchUnit 이 클래스 그래프로 검사한다(§16) | 중첩 실행·LLM 호출이 스크립트 한도와 예산 밖에서 자라고, 집합 동결(결정 13)이 깨진다. 이름 목록은 새 도구가 생길 때 빠진다 | 깊이 제한으로 허용: 예산 산정이 서브에이전트 계층과 겹친다 |
| 16 | JS 엔진의 모듈 | GraalJS 를 쓰는 두 기능(`WorkflowJs`, `ExecuteCode` 의 엔진)을 한 모듈 `aimon-graaljs` 에 둔다(옛 이름 `aimon-workflow-graaljs` — 매핑은 [`rename-maps.md`](../../migration/rename-maps.md)). 엔진 홀더와 설정은 공개 패키지, 컨텍스트 팩토리·워치독·마샬링은 `internal` | GraalJS 샌드박스 기반이 두 기능의 공통 부분이고, GraalJS 의존은 모듈 하나에만 둔다. 엔진 홀더는 CLI·부트스트랩이 조립하므로 공개여야 한다 | 기존 모듈에 끼워 넣기: 이름이 내용과 어긋난다. 엔진 홀더까지 `internal`: `InternalPackageBoundaryTest` 가 조립 코드를 막는다 |
| 17 | 격리 종류를 선언하지 않은 환경 | `EnvironmentDescriptor.isolation()` 은 `Optional` 이고, 선언하지 않으면 "모름" 이다. `auto` 는 그 환경에서 엔진을 고르지 않는다(명시적 `javascript` 는 동작한다) | `auto` 규칙(§5.2)은 이 값 없이 성립하지 않는다. 미선언을 `HOST` 로 읽으면 아직 선언하지 않은 샌드박스 제공자에서 `auto` 가 GraalJS 를 골라 §13 의 메모리 위험을 다중 사용자 서버에 들인다 | 기본값 `HOST`: 위의 위험 |
| 18 | `programmatic-only` 의 효력 | 같은 제안에서 `ExecuteCode` 가 제안되고 그 호출 가능 집합이 그 도구를 담을 때만 직접 제안에서 빼고 직접 호출을 거절한다. 아니면 항목을 무시해 도구는 직접 제안·호출된다 | 엔진이 없거나(조립 꺼짐, 고른 언어 없음, 격리 미선언) 집합에서 빠진 도구가 에이전트에게서 조용히 사라지지 않게 한다. 제안 필터와 직접 경로의 거절은 여전히 같은 출처(그 제안 문맥)를 읽는다 | 무조건 직접 제안에서 빼기: 코드 경로가 없을 때 그 도구는 어디에도 나오지 않는다 |
| 19 | 결정 12 ④ 위반의 검사와 처리 | 검사는 제안 시점에 한다. `programmatic-only` 의 `READ_ONLY` 아닌 도구는 코드 전용으로 빼지 않고 직접 제안에 남기며, 에이전트·도구마다 한 번 경고한다 | 제안 문맥이 도구의 축을 아는 첫 지점이 제안 시점이다 — MCP 도구의 축은 서버에 연결한 뒤에야 안다. 위반한 도구를 빼면 그 도구가 어디에도 나오지 않는다 | 위반한 도구를 빼기: 위와 같다. 도구 등록 시점 검사: 축을 아직 모르는 도구가 있다 |
| 20 | GraalJS 엔진을 켜는 조건 | 부트스트랩은 `ToolSpec.programmaticEnabled(true)`, 스타터는 `aimon.programmatic.enabled=true` 일 때만 클래스패스의 엔진을 만든다(기본 꺼짐). CLI 는 `programmatic.enableJs` | 의존을 더하는 것만으로 게스트 힙 한도가 없는 엔진(§9.3)이 켜지지 않게 한다 | `aimon-graaljs` 의존만으로 켜기: 한도 없는 엔진이 운영자 모르게 켜진다 |
| 21 | `ExecuteCode` 의 등록과 엔진의 소유 | 모든 조립에서 스택 하나가 `ExecuteCodeToolProvider` 를 등록한다. 호출자가 만든 엔진은 `ToolSpec.codeExecutionEngines(...)` 로 넘기고 호출자가 소유한다. 넘기지 않으면 `programmaticEnabled` 일 때 스택이 클래스패스에서 찾아 소유한다. 다른 경로로 제공자를 더하면 거절한다 | 제공자가 둘이면 `ExecuteCode` 가 두 번 등록되거나, 엔진이 있는데도 엔진 없는 제공자가 "no engine assembled" 를 경고한다. 엔진은 Application 수명이라 만든 쪽이 닫아야 한다 | 제공자를 조립마다 여럿 허용: 이중 등록과 잘못된 경고 |
| 22 | GraalJS 의 반환값 변환 | 문자열은 그대로, 그 밖의 값은 `JSON.stringify`(실패하면 `String(v)`) 한 뒤 게스트 안에서 자른다. `console.log` 의 인자도 같다 | `String({a:1})` 은 `[object Object]` 라 모델에게 쓸모가 없다 | `String(v)`: 위와 같다 |
| 23 | 직전 언어를 어디서 읽는가 | 세션 필드 없이, 그 iteration 이 모델에게 보내는 대화에서 읽는다(§11.3) | 모델을 오도하는 것은 매번 최신인 설명이 아니라 대화에 남은 자기 이력이다. 그래서 대화가 맞는 상태이자 맞는 조건이다. 대화는 이미 레코드 쪽에 영속된다 | `SessionRecord` 필드: 문자열 하나를 위해 코덱과 세 백엔드에 걸친 스키마 변경을 하고, 대화가 이미 증명하는 것을 중복한다. `LiveSession` 필드: 노드 이동·축출에서 사라져 알림을 조용히 놓친다. `renderPayload` 에서 읽기: 영속되지 않는다. `drainNotices()` 큐에 넣기: 제공자가 소유한 큐라 코어 알림을 넣으면 소유가 역전된다 |
| 24 | 하위 실행의 PTC 설정 | 포크와 슬래시 스킬의 실효 설정은 자기 선언을 호출자의 실효 설정으로 좁힌 것이다 — `ProgrammaticToolSettings.narrowedBy` (§6.3). PTC 가 없는 호출자의 설정은 "아무것도 없음" 이다. 상속 규칙은 [단일 입구](tool-call-dispatcher.md) 의 "천장" 절 | 에이전트는 좁히기만 한다. 그대로 물려주면 정의가 opt-in 하지 않은 도구가 생기고, 자기 정의만 보면 PTC 를 켜지 않은 운영자 아래에서 코드가 돈다 | 호출자 설정을 그대로 물려주기, 자기 정의만 보기: 위와 같다 |
| 25 | `[logs]` 의 호스트 경로 | Python 런타임이 잡히지 않은 예외를 프로그램 자신의 프레임만으로 찍어 출처에서 런타임 프레임과 호스트 경로를 없앤다. 호스트는 `[logs]` 를 정규식으로 다시 쓰지 않는다. 예외 하나 — 런타임이 `DONE` 을 보내기 전에 끝나 셸이 쓴 stderr 는 호스트가 경로를 바꿔 싣는다(§11.2) | `[logs]` 는 임의의 프로그램 stderr 라 정규식이 데이터(일부러 출력한 파일 목록)와 런타임 프레임을 가르지 못한다. `DONE` 전 셸 stderr 는 프로그램 출력이 아니므로 다시 써도 데이터가 사라지지 않는다 | 호스트 쪽 경로 정리기: 프로그램 데이터를 지운다. traceback 을 통째로 버리고 예외 줄만: 모델이 프로그램을 고치는 데 필요한 줄 번호와 코드 줄이 사라진다 |

---

## 4. 구조

```
 LLM ── tool_use: ExecuteCode{ code } ──▶ execution loop (main / fork / slash-skill)
                                              │ ToolCallDispatcher (path = DIRECT)
                                              ▼
                                        ExecuteCodeTool
                                              │ engine chosen at offer time
                         ┌────────────────────┴─────────────────────┐
                         ▼                                          ▼
            GraalJsCodeExecutionEngine                  ShellCodeExecutionEngine
            (in-JVM isolate, JavaScript)                (python3 in the sandbox; shell doc)
                         │ tools.X(args)                            │ authenticated lines / replies
                         └──────────────────┬───────────────────────┘
                                            ▼
                                      ToolCallBridge
                    (frozen callable set, code-path rules, quota, lanes,
                     child cancel, CLOSED state, notice/feedback collection, call record)
                                            │ ToolCallDispatcher (path = CODE)
                                            ▼
            gates (order: tool-contract): PermissionRequest, approval (never asks),
                   PreTool, allow-list, side-effect ceiling, schema,
                   execute, PostTool (rewrites the text the code gets)
```

| 타입 | 패키지 |
|---|---|
| `ToolDescriptor`, `ToolOfferContext`, `OfferKey`, `DataReach`, `ToolCallQuota`, `ProgrammaticToolSettings` | `at.aimon.core.agent.tool` |
| `CodeExecutionEngine`, `CodeExecutionEngineFactory`, `CodeExecutionEngines`, `CodeExecutionRequest`, `CodeExecutionOutcome`, `EngineAvailability`, `OfferFacts`, `ToolGrade`, `ToolCallBridge` | `at.aimon.core.programmatic` (중립 SPI) |
| `ExecuteCodeTool`, `ExecuteCodeToolProvider`, `ToolApiRenderer`, 제안 문맥의 환경 키(`CodeOfferKeys`) | `at.aimon.core.tools.code` |
| `ShellCodeExecutionEngine` | `at.aimon.core.tools.code.shell` ([셸 엔진](programmatic-tool-calling-shell.md)) |
| `GraalJsCodeExecutionEngine` | `at.aimon.graaljs.code` |
| `GraalJsEngineHolder`, `JsSandboxConfig` | `at.aimon.graaljs` (공개) |
| `JsContextFactory`, 워치독, 마샬링, 이벤트 루프 | `at.aimon.graaljs.internal` (`InternalPackageBoundaryTest` 로 `at.aimon.graaljs..` 안에서만) |

`ToolCallDispatcher`, `ToolDispatchResult`, `ToolCallOrigin` 은 [단일 입구](tool-call-dispatcher.md) 문서의 타입이다. 제안 문맥은
iteration 하나, 브리지는 `ExecuteCode` 호출 하나, 쿼터는 실행 하나의 수명을 갖는다. 엔진과 엔진 홀더의 수명은
[`scope-model.md`](../../overview/scope-model.md) 의 Application 표가 정한다.

**도구가 서술하는 것.** `Tool.describe(ToolOfferContext)` 는 default 메서드로, 기존 getter 와 `getDefinition()` 을 조합해
`ToolDescriptor` 를 만들고 문맥은 무시한다. `describe` 를 재정의하는 도구는 `ExecuteCode` 하나다. `getDefinition()` 은 정적 스키마를
돌려주고 동적 설명은 `describe` 만 준다 — 검색 카탈로그·권한 검사기는 정적 정의를 그대로 읽는다. `ToolDescriptor` 는 기존 축에
`codeCallable`, `dataReach`, `approvalDelegated`, `approvalKey`(기본 도구 이름), `approvalVia`, 문맥이 반영된 `ToolDefinition`, 제안
가능 여부(`isOfferable()`)를 더한다. "엔진이 없다" · "부를 도구가 없다" 는 실링으로 표현되지 않으므로 `isOfferable()` 이 따로 있다 —
최대 등급만으로 서술하면 실링이 `MUTATING` 인 제안에서 `ExecuteCode` 가 나타난다. `ToolOfferContext.none()` 문맥에서 `ExecuteCode` 는
제안 불가로 답한다.

**`describe` 는 null 을 돌려주지 않는다.** null 은 계약 위반이며, 제안은 도구 이름을 담은 `NullPointerException` 으로 실패한다.
null 을 "제안 불가" 나 기본 서술자로 읽지 않는다 — 깨진 재정의를 숨기고, 같은 서술자를 읽는 다른 독자(실링·승인 관문)와 어긋나기
때문이다.

**제안 문맥이 싣는 것.** 환경의 사실(서술자, 셸 기능, 런타임 파일 시스템 유무, `Bash` 의 무제약 여부)은 `ToolContext` 처럼 타입
키로 싣는다(`<T> Optional<T> get(OfferKey<T>)`, 키는 `tools.code` 가 정의한다). 제안 자격의 입력 — 레지스트리, 허용 목록, 실링,
에이전트의 programmatic 설정(`programmatic(...)`) — 은 일급 필드로 싣는다. `offer()` 가 "허용 목록 → `describe` → 실링" 을 한 번에
적용하고, 그 결과(`eligible(names)`)가 호출 가능 집합 계산의 1단계(§6.4)다. 세 루프의 제안 필터가 같은 계산을 한 곳에서 하므로
제안 불가 서술자는 어느 루프에서도 나오지 않는다. `offer()` 는 코드 전용 판정(`isCodeOnly(...)`)과 `ExecuteCode` 를 제안하지 못한
이유(`getUnavailableReasons()`, §11.4)도 모은다.

**제안 문맥의 수명.** 메인·포크 루프는 iteration 마다 짓는다. 슬래시 스킬 루프는 실행당 한 번 짓고 iteration 컨텍스트마다 싣는다 —
스킬의 도구 목록은 실행 중 바뀌지 않고, 호출자 컨텍스트의 제안 문맥을 그대로 복사하면 write-once 키가 두 번 쓰이므로 스킬의
것으로 바꾼다. 제안 문맥은 write-once 도구 문맥 키에 실린다. iteration 마다 턴 컨텍스트를 복사하고 그 키를 더해 iteration
컨텍스트를 짓는다 — 턴 컨텍스트에는 그 키를 넣지 않는다. 키의 정의는 `ToolOfferContext.CONTEXT_KEY` 이고
`ToolContextKeys.TOOL_OFFER_CONTEXT` 는 같은 키다. 실링 거절을 하는 `DefaultToolExecutionManager` 가 `agent.tool` 에 있어 `tools`
를 볼 수 없기 때문이다. 읽는 쪽은 `ToolOfferContext.of(ToolContext)` (없으면 `none()`) 를 쓴다. write-once 키의 목록은
[실행 환경](execution-environment.md) §6.3 이 갖는다.

**패키지 규칙.** `PackageDependencyArchitectureTest` 는 `at.aimon.core.agent..` 가 `environment`·`tools`·`hook` 에 의존하는 것을 막는다.
그래서 제안 문맥은 환경을 직접 들지 않고 타입 키로 싣는다. 엔진 SPI 는 `agent..` 밖의 `at.aimon.core.programmatic` 에 두고
`aimon-graaljs` 는 그 패키지에만 의존한다.

`ExecuteCode` 실행은 도구 호출 하나 안에서 끝나고 노드를 넘어 살아남을 상태가 없다. 엔진이 들고 있는 것은 환경 객체에 붙인 탐침
결과뿐이다(약한 참조). 멀티 인스턴스 원칙과 충돌하지 않는다.

---

## 5. 모델이 보는 표면

### 5.1 도구

| 필드 | 값 |
|---|---|
| 이름 | `ExecuteCode` |
| 입력 | `code` (문자열), `timeout_seconds` (선택, 상한 이하) |
| 부작용·파괴성·데이터 도달 범위 | 결정 10 — `max(엔진 고유 등급, 호출 가능 집합 등급)` |
| 승인 | GraalJS: 위임. 셸 엔진: `Bash` 와 같은 키(결정 11) |
| 코드에서 호출 / deferred | 불가 / 불가 |
| 동시성 / 인터럽트 | `SEQUENTIAL` / `COOPERATIVE` (§12.2) |

`programmatic-tools` 에 통과한 도구가 하나도 없거나, 이번 환경에서 쓸 엔진이 없으면 `ExecuteCode` 는 제안되지 않는다. 그 이유는 운영자에게
보인다(§11.4, §11.5).

### 5.2 엔진 선택

제안 시점에 `ToolOfferContext` 가 환경의 정적 정보를 알므로 거기서 고른다. **제안 시점에는 셸 명령이나 파일 쓰기를 하지 않는다**
(샌드박스가 프로비저닝되지 않게 — 환경 쪽 요구는 [실행 환경](execution-environment.md) §14).

| `programmatic-engine` | 고르는 규칙 |
|---|---|
| `auto` (기본) | 격리 종류가 `HOST` 이면 `javascript`, `SANDBOXED` 이면 `python`. 선언하지 않았으면 고르지 않는다(결정 17). 고른 엔진의 정적 조건을 못 맞추면 `ExecuteCode` 없음 |
| `javascript` | GraalJS 엔진만. 샌드박스 환경에서도 쓸 수 있다 — 코드는 호스트 JVM 에서 돌고 도구는 샌드박스 환경으로 간다. 다중 사용자 서버에서는 §13 의 메모리 위험을 받아들이는 선택이다 |
| `python` | 셸 엔진만. `SANDBOXED` 환경에서만 |

`auto` 의 근거는 §13 이다. 샌드박스에서는 Python 이 샌드박스 자원 한도 안에서 돈다. 로컬에서는 isolate 가 호스트 프로세스보다 낫다.

정적 조건: GraalJS 는 엔진이 조립되었을 것. 셸 엔진의 정적 조건과 탐침은 [셸 엔진](programmatic-tool-calling-shell.md) 의 "실행 환경
위의 엔진" 절이 정한다 — 그중 하나가 "`Bash` 를 제약 없이 쓸 수 있다" 이다(결정 10, 11 과 같은 이유). 이 조건은 제안 문맥의 허용
목록으로 계산하므로, 모델이 부른 인라인 스킬이 `Bash` 를 패턴으로 좁히면 다음 iteration 부터 셸 엔진이 꺼진다.

언어는 격리 종류가 바뀌지 않는 한 바뀌지 않는다. 같은 세션이 실행마다 다른 종류의 환경에서 돌면 언어가 바뀔 수 있고, 그때는
모델에게 알린다(§11.3).

### 5.3 설명

`ExecuteCode` 의 설명은 `describe` 가 실행마다 계산한다(`DynamicToolDefinitionProvider` 는 인자 없는 Supplier 라 문맥을 볼 수 없다).

1. **사용 지침.**
   - 언제 쓰고 언제 쓰지 말지 (§2 를 줄인 것)
   - 결과는 문자열이고, 반환 형식은 각 함수 설명에 적혀 있다는 것. JSON 문자열은 `json.loads` / `JSON.parse` 로 직접 파싱하라는 것
   - **표준 출력이 관찰이다** (`print` / `console.log`), 표준 오류는 로그
   - 관찰 상한(§11.1)과 잘림 표식
   - 팬아웃에는 `Promise.allSettled` / `asyncio.gather(..., return_exceptions=True)` 를 쓰라는 것. 서로 의존하지 않는 호출은 병렬로 —
     셸 엔진은 호출당 고정 지연이 있다
   - 쓰기 도구는 스크립트당 도구별 20회까지라는 것, 승인이 필요한 도구는 직접 호출로 쓰라는 것
   - 도구 결과를 코드로 실행하지 말라는 것
   - Python 에서는: 함수는 이미 정의된 전역이라 import 하지 않는다는 것, 최상위 `await` 를 쓰라는 것(최상위 `await` 가 없는
     프로그램은 스스로 `asyncio.run(main())` 을 불러도 된다), `asyncio` 와 `json` 은 이미 import 되어 있다는 것. 런타임이 두
     관용구를 어떻게 받는지는 [셸 엔진](programmatic-tool-calling-shell.md) 의 "PTC 런타임" 절
2. **함수 선언.** `ToolApiRenderer` 가 `inputSchema` 와 도구 설명에서 생성한다. 도구 이름 순으로 정렬해 결정론적으로 만든다.
   목록 머리말은 "Functions (already defined; do not import them):" 다.

```ts
// JavaScript — 생성 결과의 모양
/** Search file contents with a regular expression. Returns matching lines as "path:line:text". */
tools.Grep(args: { pattern: string; path?: string; glob?: string }): Promise<string>
```

```python
# Python — 생성 결과의 모양
async def Grep(args: dict) -> str:
    """Search file contents with a regular expression. Returns matching lines as "path:line:text".

    args:
      pattern (str): regular expression
      path (str, optional): directory to search
      glob (str, optional): file filter
    """
```

이름이 식별자가 될 수 없으면(`mcp__server__tool` 의 하이픈 등) `tools["..."]` / `call_tool("...", args)` 로 부른다. Python 에서는
런타임이 함수로 묶지 않는 이름 — 런타임 자신의 전역(`ToolError`, `call_tool`, `asyncio`, `json`; `ToolApiRenderer.PYTHON_RESERVED`),
키워드, `__` 로 시작하는 이름 — 도 `call_tool` 꼴로 낸다. 내장 함수 이름(`print`, `len`)의 도구는 여전히 함수로 묶여 그 내장을 가린다.

**토큰.** `programmatic-only` 로 직접 목록에서 빠진 도구는 스키마가 한 번만 실린다. 직접 목록에도 남는 도구는 코드 쪽에
시그니처 한 줄과 "인자는 직접 도구 `Grep` 과 같다" 만 렌더한다. 설명 크기와 그에 따른 판정은 §17.

---

## 6. 호출 가능 집합

### 6.1 도구 쪽 선언

- `isCodeCallable()` — 기본 `true` (`DEDICATED_THREAD` 도구는 `false`). 결정 15 의 성질을 가진 도구는 `false` 로 재정의한다.
  "이 도구를 코드에서 부르면 계약이 깨진다" 는 선언이지 정책이 아니다.
- `dataReach()` — 도구가 닿는 데이터·네트워크의 범위. 기본 `EXTERNAL` — 다른 축의 보수적 기본값(`MUTATING`, `DESTRUCTIVE`)과 같은
  방향이다.

| 값 | 뜻 | 예 |
|---|---|---|
| `ENVIRONMENT` | 실행 환경 안에서 돌고, 환경이 원래 닿는 것 이상에 닿지 않는다 | `Read`, `Grep`, `Write`, `Edit`, `Bash`, `BashOutput` |
| `HOST` | 호스트 쪽 데이터 저장소나 호스트의 자격 증명으로 닿는 닫힌 시스템 | `MemorySearch`, `MemoryRecall`, `KnowledgeSearch`, `SessionHistory`, `TaskList`, 신뢰한 사내 MCP 읽기 도구 |
| `EXTERNAL` (기본) | 열린 외부 세계 | `WebFetch`, `WebSearch`, 신뢰하지 않은 MCP 도구 |

내장 도구는 모두 `dataReach()` 를 명시적으로 선언한다(§16 이 검사한다). 위 예에 없는 내장 도구의 값: `KillShell`·`MonitorStop` 과
아티팩트 래퍼 `Edit`·`Write` 는 `ENVIRONMENT`. 스케줄·태스크 조회·`TodoWrite`·`ToolSearch`·`ConsoleOutput`·`Observe`·`MemoryChat`·`Wiki*`·
메모리 deriver 도구는 `HOST`. `Monitor`(`ws`·등록 소스가 임의 엔드포인트에 닿는다)와 포크를 일으키는 `Task`·`Workflow`·`WorkflowJs`·`Skill`
(포크가 허용 목록 안의 어떤 도구든 쓸 수 있다)은 `EXTERNAL`.

MCP 도구는 원격 서버에서 돌므로 `ENVIRONMENT` 가 될 수 없다. 어노테이션에서 `HOST`·`EXTERNAL` 을 정하는 규칙은
[MCP 도구 통합](../integration/mcp-tool.md) D13 이 정한다.

### 6.2 에이전트 설정

| 키 | 뜻 | 제약 |
|---|---|---|
| `programmatic-tools` | 코드에서 부를 수 있는 도구. 생략하면 PTC 가 없다(`ExecuteCode` 를 내지 않는다) | 정확한 이름. 와일드카드 없음 |
| `programmatic-only` | 직접 제안에서 빼고 코드에서만 부르는 도구. 효력은 코드 경로가 실제로 있을 때만이다(결정 18) | `programmatic-tools` 의 부분집합. `MUTATING` 이상 도구는 담을 수 없다(결정 12 ④ — 위반은 결정 19) |
| `programmatic-engine` | 엔진 선택 규칙(§5.2) | `auto`(기본) · `javascript` · `python` |
| `shell-engine-tool-scope` | 셸 엔진이 전용 uid 모드 없이 돌 때 코드에 여는 도구의 범위. 뜻은 [셸 엔진](programmatic-tool-calling-shell.md) 의 "같은 uid 의 한계와 도구 범위" 절 | 애플리케이션 값보다 좁게만 |

키는 에이전트 frontmatter 의 kebab-case 관례(`allowed-tools`)를 따르고, `Agent` 빌더도 같은 설정을 받는다. 이름은 정확히 일치해야
한다 — `AllowedTool` 의 매칭이 정확 일치이고, 와일드카드는 MCP 서버가 도구를 더할 때 PTC 집합이 몰래 넓어지게 만든다.
에이전트·서브에이전트·스킬의 파서는 같은 파서(`ProgrammaticFrontmatter.parse`)로 같은 검증을 하고, 실패는 각 파서의 예외로 감싼다.

MCP 도구를 코드에 열려면 그 서버에 `annotationTrust: TRUST` 가 설정되고 도구가 `readOnlyHint: true`, `openWorldHint: false` 를
선언해야 한다. 기본 신뢰(`IGNORE`)에서 MCP 도구는 `MUTATING`·`DESTRUCTIVE`·`EXTERNAL` 로 서술되므로 코드 경로 규칙에서 빠지고
`programmatic-only` 에도 넣을 수 없다.

**검사 시점.** frontmatter 를 파싱할 때 알 수 있는 것(부분집합, 이름 형식)은 로딩 시점에 거절한다. 도구의 축은 레지스트리 등록 뒤에야
알 수 있다 — MCP 도구는 서버에 연결해 `tools/list` 를 받은 뒤다. 그래서 축에 기대는 검사(④, 범위 밖 도구)는 제안 시점에 하고,
에이전트·도구마다 한 번 경고한다(결정 19).

**결과적으로 코드에서 쓸 수 있는 내장 도구.** 내장 도구 중 `NON_DESTRUCTIVE` 를 선언한 것은 없다. 그래서 결정 12 ① 에 따라
코드 경로에서는 `READ_ONLY` 도구만 쓸 수 있다(파괴성 축은 `MUTATING` 일 때만 읽히므로 `Read`·`Grep` 은 남는다). 쓰기 도구를 코드에
열려면 그 도구의 파괴성을 감사해 `NON_DESTRUCTIVE` 를 선언해야 한다([TC-7](../../backlog/tool-contract-open-items.md) 의 인트리 도구
감사와 같은 작업).

### 6.3 하위 실행의 설정 — `narrowedBy`

서브에이전트 정의(frontmatter, `Subagent` 빌더)와 스킬 frontmatter 도 같은 네 키를 받는다. 포크나 슬래시 스킬이 실제로 쓰는 설정은
**자기 선언을 호출자의 실효 설정으로 좁힌 것**이다(결정 24). 호출자가 누구인지, 포크 모드 스킬과 인라인 스킬이 어떻게 다른지,
모델이 부른 인라인 스킬과 백그라운드 `Workflow` 가 어떤 천장을 받는지는 [단일 입구](tool-call-dispatcher.md) 의 "천장" 절이 정한다.
여기는 두 설정을 좁히는 계산만 정한다.

| 필드 | 좁히기 |
|---|---|
| `programmatic-tools` | 자기 ∩ 호출자, 자기 순서. 비면 PTC 없음 |
| `programmatic-only` | (자기 ∪ 호출자) ∩ 위 결과. 호출자가 직접 호출에서 뺀 도구는 포크에서도 빠진다 — 허용 목록은 "부를 수 있지만 코드로만" 을 말하지 못하므로, 합집합이 없으면 포크가 코드 전용 도구를 직접 사용으로 되찾는다 |
| `programmatic-engine` | `auto` 는 상대를 따른다. 같으면 그 값, 서로 다른 명시 값(`javascript` 대 `python`)이면 PTC 없음 |
| `shell-engine-tool-scope` | 둘 중 좁은 쪽. 애플리케이션 값은 그 뒤에 따로 적용된다 |

PTC 가 없는 호출자는 "아무것도 없음" 이라는 천장이라, 그 아래 포크는 자기 정의가 무엇을 열든 `ExecuteCode` 를 받지 못한다 — 빈
허용 목록이 "제한 없음" 인 것과 반대로 닫힌 쪽이다. `narrowedBy` 는 순수한 값 메서드이고 멱등이다
(`x.narrowedBy(c).narrowedBy(c) = x.narrowedBy(c)`). 그래서 같은 호출자로 두 번 좁혀도 결과가 같다. 좁히기의 경고(호출자 천장,
엔진 충돌)는 `narrowedBy` 가 아니라 실행 관리자가 낸다.

### 6.4 계산 순서와 동결

다음 순서로 계산한다.

| 순서 | 거르는 것 | 출처 |
|---|---|---|
| 1 | 제안 자격 — 허용 목록, 실링. `programmatic-only` 를 직접 목록에서 빼기 **전에** 계산한다 | `ToolOfferContext.eligible` (§4) |
| 2 | `isCodeCallable()` | §6.1 |
| 3 | `programmatic-tools` | §6.2 |
| 4 | 코드 경로 규칙 ① — `MUTATING` ∧ `DESTRUCTIVE` 제외 | 결정 12 |
| 5 | `shell-engine-tool-scope` — 범위에 묶인 엔진(`isToolScopeBound()`)이 전용 uid 모드 없이 돌 때만 | [셸 엔진](programmatic-tool-calling-shell.md) 의 "같은 uid 의 한계와 도구 범위" 절 |

활성화되지 않은 deferred 도구와 포크 허용 목록 밖의 도구는 1단계에서 빠진다. 집합은 `ExecuteCode` 시작 시 동결된다(결정 13).
계산 순서는 "다른 도구의 `describe` → 호출 가능 집합 → `ExecuteCode.describe`" 이고, `ExecuteCode` 는 자기 자신을 집합에서 뺀다.
역방향 의존은 없다.

같은 제안에서 `ExecuteCode` 가 제안되고 그 집합이 `programmatic-only` 도구를 담으면, 그 도구는 직접 목록에서 빠지고 모델이 직접
부르면(설명에 이름이 보이므로 가능하다) 디스패처가 `DIRECT` 경로에서 거절한다(`ToolDescriptor.getCodeHostedTools()`,
`ToolOfferContext.isCodeOnly`). 제안 필터와 같은 출처를 읽는다 — 필터와 거절이 같은 값을 봐야 한다는 메인 루프의 원칙과 같다.
`ExecuteCode` 를 제안할 수 없으면 항목을 무시한다(결정 18).

---

## 7. 코드가 부른 도구의 경로

### 7.1 입구와 결과

코드의 도구 호출은 [단일 입구](tool-call-dispatcher.md) 의 `ToolCallDispatcher.dispatch(toolUse, ToolCallOrigin.code(parentId, language), context)`
를 지난다. 디스패처는 그 루프의 것이다 — 브리지는 `ExecuteCode` 를 부른 루프가 묶어 둔 디스패처를 쓴다. 브리지는 결과
`ToolDispatchResult` 에서 `text`·`isError` 를 엔진에 넘기고, `notices`·`hookFeedback` 은 모아 관찰 끝에 붙인다(결정 8). 직접 경로처럼
결과 텍스트에 붙이지 않는다.

### 7.2 중첩 호출의 정체성

| 항목 | 값 |
|---|---|
| tool use id | `<ExecuteCode 의 tool use id>#<순번>` |
| 컨텍스트 | 부모 컨텍스트를 그대로 물려받고 write-once 가 아닌 키(`CURRENT_TOOL_USE_ID_KEY`, `CALLER_ALLOWED_TOOLS`, 취소 신호)만 덮는다 — 직접 경로의 `SingleToolInvoker` 와 같은 방식이다. 취소 신호는 브리지의 자식 신호(§12.2) |
| 허용 목록 | 동결된 집합은 브리지가 이름으로 검사하고, 부모의 허용 목록(인자 패턴 포함)은 바인딩된 디스패처가 그대로 건다. 호출은 둘 다 지나야 한다 — 효과는 교집합과 같다. 디스패처를 동결된 집합으로 좁히지 않는 것은 `narrow` 가 레지스트리 부분집합을 요구해 `ExecuteCode` 가 그 레지스트리를 알아야 하기 때문이다 |

### 7.3 코드 경로 규칙

브리지가 dispatch 전에 강제한다. 관문이 있든 없든 같다(결정 12).

| 규칙 | 동작 |
|---|---|
| `MUTATING` ∧ `DESTRUCTIVE` 제외 | 호출 가능 집합 계산에서 뺀다. 설명에 나오지 않고, 이름으로 불러도 거절된다. `READ_ONLY` 도구는 파괴성 축이 기본값이어도 남는다 |
| `MUTATING` 상한 | 스크립트당 도구별로 센다(기본 20). 넘으면 그 도구의 이후 호출을 "limit 20 per script for <tool>; 20 already applied" 로 거절하고, 관찰 요약에 거절 수를 싣는다. 이 거절은 실행을 멈추지 않는다 — 거절을 잡은 프로그램은 끝까지 돌아 완료된다 |
| 묻지 않음 | PermissionRequest 훅과 PreTool 훅의 `ASK` 는 관문 설정과 무관하게 거절로 해석한다(`DefaultHookExecutionManager`). 승인 관문이 있으면 저장된 승인으로만 통과시키고, 없으면 "직접 호출로 먼저 승인받으라" 로 거절한다. 기억은 `approvalKey()` 로 찾는다. 승인 관문 쪽 동작의 목록은 [부작용 축](side-effect-axes.md) 이 갖고, 이유는 결정 10–12 다 |

### 7.4 포크 쿼터

중첩 호출마다 `ToolCallQuota.admit(1)` 한다(결정 14). 포크가 부른 `ExecuteCode` 도 포크의 쿼터를 지나고, 그 중첩 span 은 포크의
`ExecuteCode` span 아래 붙는다. 쿼터는 write-once 도구 문맥 키(`TOOL_CALL_QUOTA`)에 실린다 — enricher 가 무제한 쿼터로 바꿔 끼우지
못하게 하기 위해서다.

`admit` 이 거절되면 스크립트당 호출 상한을 넘었을 때와 똑같이 **즉시** 실행을 멈추고 `LIMIT_EXCEEDED` 로 끝낸다(§12.1). 쿼터에 초과를
표시하므로 포크는 다음 iteration 에서 `TOOL_CALL_BUDGET_EXCEEDED` 로 끝난다.

---

## 8. 엔진 SPI

### 8.1 계약

`at.aimon.core.programmatic` 의 중립 SPI 다. `CodeExecutionEngine` 은 `AutoCloseable` 이다.

| 메서드 | 계약 |
|---|---|
| `language()` | `CodeExecutionEngine.JAVASCRIPT` 또는 `PYTHON` |
| `staticAvailability(OfferFacts)` | 제안 시점. 정적 사실만 본다 — 셸 명령도 파일 쓰기도 하지 않는다(§5.2) |
| `probe(ExecutionEnvironment)` | 환경 객체마다 첫 실행에서. 명령을 돌려도 되고, 엔진이 객체의 정체성으로 캐시한다. 기본은 보지 않고 가용으로 답한다 |
| `intrinsicGrade()` | 호출 가능 집합을 접기 전의 엔진 고유 등급(결정 10) |
| `isToolScopeBound()` | 이 엔진의 코드가 `shell-engine-tool-scope` 로 묶이는가. 기본 `false` — 출구가 브리지뿐인 호스트 JVM 엔진. 셸 엔진은 `true` |
| `execute(CodeExecutionRequest, ToolCallBridge, ToolContext)` | 스크립트 오류로는 던지지 않고 결과에 싣는다. 호스트가 고장 났을 때만 던진다 |
| `close()` | 엔진이 쥔 것(공유 언어 엔진, 스레드)을 놓는다. 종료 때 한 번. 기본 no-op. 엔진은 Application 수명이라 조립이 닫는다 |

| 타입 | 담는 것 |
|---|---|
| `OfferFacts` | 서술자의 격리 종류·런타임 능력, 셸 기능, 런타임 파일 시스템 유무, `Bash` 를 제약 없이 쓸 수 있는가 |
| `EngineAvailability` | 가용 여부와 불가 이유. 정적 불가는 제안에서 빠지고 운영자에게 간다(§11.4, §11.5). 탐침 불가는 그 `ExecuteCode` 호출의 오류로 한 번 모델에게 간다 |
| `ToolGrade` | 부작용·파괴성·데이터 도달 범위·`approvalDelegated`·`approvalKey` |
| `CodeExecutionRequest` | 코드, 동결된 호출 가능 집합의 `ToolDefinition`, 한도(§12.1), 취소 신호 |
| `ToolCallBridge` | `callAsync(name, Map<String,Object> input) -> CompletableFuture<ToolDispatchResult>` (스레드 안전). `limitExceeded()` — 브리지가 건 한도로 프로그램을 멈췄다면 그 이유. 엔진은 자식 취소 신호를 보았을 때 이것으로 실행 취소와 한도를 구분해 `CANCELLED` / `LIMIT_EXCEEDED` 를 고른다. `markUnattributed()` — 엔진이 통로에서 두 번째 작성자를 찾았을 때 부른다. 기록의 모든 중첩 호출에 `unattributed: true` 가 붙는다 |
| `CodeExecutionOutcome` | 상태(`COMPLETED` / `SCRIPT_ERROR` / `TIMED_OUT` / `CANCELLED` / `LIMIT_EXCEEDED` / `PROTOCOL_VIOLATION`), 표준 출력, 로그, 반환값, 오류 메시지 |

### 8.2 브리지가 소유하는 것

브리지가 엔진과 무관한 공통 부분을 소유한다 — 동결된 집합 검사, 코드 경로 규칙, 쿼터, 동시성 차선(§12.1), 순번, 자식 취소 신호,
`CLOSED` 상태(§12.2), 디스패처 호출, 알림·피드백 수집, 중첩 호출의 기록. 엔진은 "언어 런타임 안의 함수 호출을 `bridge.callAsync` 로
옮기는 일" 만 한다. 기록을 결과가 아니라 브리지가 드는 것은 기록이 엔진과 무관하기 때문이다 — 엔진마다 같은 기록을 다시 옮기지
않는다. 브리지는 `ExecuteCode` 가 만들고 소유하며, 엔진이 돌아온 뒤 `ExecuteCode` 가 닫는다.

### 8.3 조립과 소유

엔진은 `OrcaToolProvider` 로 등록되지 않는다. `ExecuteCodeTool` 이 생성자로 엔진 목록을 받는다. 모듈은 엔진 팩토리
(`CodeExecutionEngineFactory.create()`)를 `ServiceLoader` 로 내고, 조립 쪽은 `CodeExecutionEngines.discover` / `createAll` 로 찾는다 —
`aimon-graaljs` 가 JavaScript, `aimon-core` 가 Python 엔진을 낸다. 그래서 `aimon-bootstrap` 과 스타터는 GraalJS 를 직접 참조하지 않고
`at.aimon.core.programmatic` SPI 만 본다.

| 조립 | `ExecuteCode` 의 엔진 | 소유 |
|---|---|---|
| 부트스트랩 스택 · 스타터 | 호출자가 `ToolSpec.codeExecutionEngines(...)` 로 넘긴 엔진. 넘기지 않으면 `programmaticEnabled` 일 때 클래스패스의 모든 엔진(결정 20) | 넘긴 엔진은 호출자, 찾은 엔진은 스택 |
| CLI | `programmatic.enableJs` 면 `WorkflowJs` 와 공유하는 홀더 위의 GraalJS 엔진, `programmatic.enablePython` 이면 셸 엔진 — 둘 다 스택에 넘긴다 | CLI. 스택 종료(`SCRIPT_ENGINES` 단계)와 스택 생성 실패 경로 모두에서 닫힌다 |

호출자가 엔진을 넘기면 스택은 클래스패스 발견을 하지 않는다. `ExecuteCodeToolProvider` 는 스택 하나가 등록하고,
`ToolSpec.addProvider` 나 에이전트 커스터마이저가 그것을 더하면 거절한다(결정 21). 엔진이 하나도 없을 때의 "no engine assembled"
경고는 에이전트마다 한 번이다. Python 엔진은 샌드박스 환경에서만 정적으로 가용하므로 늘 조립되어도 호스트 환경에는 아무것도
바꾸지 않는다.

`shell-engine-tool-scope` 의 애플리케이션 값과 한도(`CodeExecutionLimits`)는 엔진이 아니라 `ExecuteCodeTool` / `ExecuteCodeToolProvider`
가 받는다. `ServiceLoader` 의 엔진 팩토리는 인자가 없어 설정을 받을 수 없기 때문이다. 범위를 어느 엔진에 적용할지는
`isToolScopeBound()` 가 말한다.

---

## 9. GraalJS 엔진 — 로컬 JVM

### 9.1 샌드박스

`WorkflowJs` 와 같은 컨텍스트 팩토리(`JsContextFactory`)의 정책을 쓴다 — 정책의 목록과 그 한계의 일반론은
[워크플로](../workflow/workflow.md) §7.3. 공유 `Engine` 을 쓰고, 취소와 마감은 워치독이 건다.

**내장 출력은 끈다.** 내장 `print` · `console` 은 상한 없이 JVM `System.out` 으로 가기 때문이다. 그래서 `js.print=false`,
`js.console=false` 로 끄고, 상한 있는 `out` · `err` 싱크와 자체 `console` 을 둔다 — `console.log` 는 관찰 버퍼로, `console.error` 는
로그 버퍼로 간다.

**샌드박스의 출구는 `tools` 바인딩과 두 버퍼뿐이다.**

### 9.2 바인딩과 이벤트 루프

`tools` 는 `ProxyObject` 이고 각 멤버는 `ProxyExecutable` 이다. 부르면 JS `Promise` 를 돌려준다.

- **인자 복사는 예산을 들고 걷는다.** 깊이만 보는 복사는 `new Array(2**31-1)` 하나나 공유 참조 DAG(깊이 100 에 노드 2¹⁰⁰)로 호스트
  힙을 고갈시킨다. 그래서 노드 수와 누적 바이트 예산(1 MiB)을 들고 깊이 우선으로 복사하고, 배열은 할당 **전에** `getArraySize()` 를
  예산과 비교한다. 넘으면 즉시 `ToolError`. 같은 마샬링을 `WorkflowJs` 의 결과 복사도 지나며, 거기에는 16 MiB / 100만 노드 예산을 건다.
- 호출은 `bridge.callAsync` 로 넘어가고, 완료는 소유 스레드의 이벤트 큐에 들어간다. 소유 스레드는 `poll(timeout)` 으로 큐를 기다리며
  매번 취소 신호와 마감을 확인한다. 워치독이 컨텍스트를 닫는 것만으로는 큐에서 블록된 소유 스레드를 깨우지 못하기 때문이다.
- 진행 중인 호출이 없고 큐가 비었는데 프로그램이 끝나지 않으면 `SCRIPT_ERROR` "the program awaits a promise that never settles" 로
  끝낸다. 그 상태로는 벽시계까지 기다릴 이유가 없다.
- 결과는 JS 문자열이다. 호스트 객체가 샌드박스로 들어가지 않는다. 오류 결과는 `ToolError` 로 reject 된다.
- 반환값은 문자열이면 그대로, 아니면 `JSON.stringify`(실패하면 `String(v)`) 한 뒤 게스트 안에서 먼저 자른다(결정 22) — 거대한
  문자열을 호스트로 통째로 복사한 뒤 자르지 않는다. `console.log` 의 인자도 같은 규칙이다.
- 스크립트 하나가 isolate 로 들이는 도구 결과의 누적 크기에 상한(16 MiB)을 둔다.

### 9.3 한계

CE 에서는 **게스트 힙**과 CPU 시간에 하드 한도가 없다([워크플로](../workflow/workflow.md) §7.3). PTC 의 작성자는 모델이고, 모델은
도구 결과에 섞인 인젝션의 영향을 받을 수 있다. 이 엔진은 **권한 상승과 호스트 쪽 복사로 인한 고갈은 막고, 게스트 힙 고갈로 노드를
쓰러뜨리는 것은 막지 못한다**(§13). 워크플로가 정한 규칙대로, 이 엔진이 조립되면 시작 시 "하드 메모리 한도 없음" 을 경고로 남긴다.
게스트 힙·CPU 한도를 선택적으로 지원할지는 [TC-33](../../backlog/tool-contract-open-items.md) 이다.

---

## 10. 셸 엔진 요약

[셸 엔진](programmatic-tool-calling-shell.md) 이 정본이다. 이 문서의 결정과 닿는 점만 적는다.

| 항목 | 요약 | 셸 엔진 문서의 절 |
|---|---|---|
| 도는 곳 | `SANDBOXED` 환경 안의 `python3`. 로컬 호스트 프로세스의 셸 엔진은 미룬다 | "설계 결정" (결정 1) |
| 등급과 승인 | `Bash` 와 같다(결정 10, 11). `Bash` 를 제약 없이 쓸 수 있는 에이전트에만 제안된다 | "실행 환경 위의 엔진" |
| 통로 | 표준 출력은 공개 통로로 보고 모든 줄을 HMAC·연속 seq 로 인증한다. 응답은 런타임 파일 시스템에 쓴 HMAC 파일 | "프로토콜" |
| 정지 | 셸 취소로 명령을 끝내고, 런타임의 감시자 프로세스가 런타임의 프로세스 그룹을 끝낸다 | "프로세스 구조" |
| 한계 | 같은 uid 공존 프로세스를 막지 못한다. 코드에 여는 도구의 범위를 `shell-engine-tool-scope`(기본 `environment`)로 묶는다 | "같은 uid 의 한계와 도구 범위" |
| 위반 | `PROTOCOL_VIOLATION`(`notRetryable`) | "프로토콜" |

---

## 11. 결과와 관측

### 11.1 관찰

```
<stdout, cut at max-result-chars (default 20,000) with "[truncated N chars]">
<JS only: return value, if not undefined>

[environment]               # notices collected from nested calls, deduplicated
...
[hook feedback]             # feedback collected from nested calls, deduplicated, capped
...
[logs]                      # only when there were logs; last 4,000 chars
...
[ExecuteCode (Python): 14 tool calls (Read x12, Grep x2), 1 error, 2 refused by write cap, 3.2s]
```

요약 줄은 성공·오류 결과 모두의 마지막 줄이고 프로그램의 언어를 밝힌다. 언어 변경 알림(§11.3)이 읽는, 영속된 표지다. 언어를
영속시키는 다른 길은 세션 레코드의 스키마 변경뿐이라 요약 줄에 싣는다 — 프롬프트 캐시가 보는 텍스트는 새 결과에서만 조금 바뀐다.
프로그램이 출력한 같은 모양의 줄은 언제나 진짜 요약 **앞**에 있으므로 표지를 위조하지 못한다.

상태가 `COMPLETED` 가 아니면 `ToolResult.error` 로 돌려준다. 메시지에는 상태, 스크립트 오류 줄(§11.2), 그때까지의 로그 꼬리, 호출
요약을 싣는다. `TIMED_OUT` · `LIMIT_EXCEEDED` 는 재시도할 수 있다 — 모델이 더 작게 나눠 다시 쓸 수 있다. `PROTOCOL_VIOLATION` 은
`notRetryable` 이다.

`TIMED_OUT` · `LIMIT_EXCEEDED` 의 메시지는 멈추기 전까지 프로그램이 쓴 표준 출력도 `[output before the stop]` 아래에 싣는다 —
`COMPLETED` 와 같은 상한(`maxObservationChars`)으로 자른다. 그 프로그램은 고장 난 것이 아니라 바깥에서 멈춘 것이라, 출력이 어디까지
했는지를 말한다. 모델은 그것으로 남은 일을 나누고, 이미 효과가 난 호출을 다시 하지 않는다. 나머지 상태는 출력을 싣지 않는다 —
`SCRIPT_ERROR` 에서 고칠 것은 코드이고 고친 프로그램은 처음부터 다시 돌며, `CANCELLED` 는 실행이 끝나는 중이라 읽을 이가 없고,
`PROTOCOL_VIOLATION` 의 출력은 믿을 수 없다.

### 11.2 스크립트 오류와 `[logs]`

**스크립트 오류 줄.** 기본은 엔진 오류 메시지의 마지막 줄이다 — 엔진이 그 메시지에 긴 텍스트(호스트 예외의 메시지)를 넣을 수
있어서다. 마지막 줄이 캐럿 줄(`^`, `~` 와 공백)이고 세 줄 이상이면 — GraalJS 의 구문 오류처럼 "메시지 줄, 소스 줄, 캐럿" 순이면 —
마지막 줄 대신 첫 줄(메시지 줄)을 싣고, 그 아래에 소스 줄과 캐럿을 두 칸 들여 캐럿이 가리키는 열을 지킨 채 붙인다. 소스 줄이
200 자를 넘으면(압축된 코드) 메시지 줄만 싣는다. 규칙은 코어에 있고 엔진을 가리지 않는다. 메시지 전체를 싣는 대안은 위의 긴
텍스트를 들이고, GraalJS 엔진에서 메시지를 다시 쓰는 대안은 엔진 하나만 고치고 다음 엔진에서 규칙이 다시 틀린다.

**`[logs]` 에는 런타임 프레임과 호스트 경로가 실리지 않는다.** Python 런타임이 잡히지 않은 예외를 프로그램 자신의 프레임만으로
찍기 때문이다([셸 엔진](programmatic-tool-calling-shell.md) 의 "PTC 런타임" 절). 호스트는 `[logs]` 를 다시 쓰지 않는다(결정 25).

**`DONE` 없이 끝난 실행.** 런타임이 `DONE` 을 보내기 전에 죽어 보낸 로그도 없으면 셸 자신의 stderr 가 남는다. 그 꼬리 전체는 호스트
로그(WARN)에만 남고, `[logs]` 에는 마지막 비어 있지 않은 줄만 절대 경로를 `<host path>` 로 바꿔 싣는다
([TC-31](../../backlog/tool-contract-open-items.md)). 출력기를 설치하기 전에 난 traceback 은 런타임 프레임뿐이고, 원인은 마지막 줄
(예외 줄이나 `python3` 의 메시지)이 말한다. 경로 치환은 엔진이 아는 디렉터리(작업 디렉터리, JVM 임시 루트)를 먼저 글자 그대로
지운다 — 경로에 공백이 있어도 통째로. 따옴표 안의 절대 경로는 닫는 따옴표까지 지우고, 알려진 루트 밖의 따옴표 없는 공백 꼬리는
경로와 문장을 가를 단서가 없어 그대로 둔다. 이 텍스트는 프로그램 출력이 아니라 런타임이 시작하기 전(또는 주변)에 셸이 쓴 것이라,
다시 써도 프로그램 데이터가 사라지지 않는다.

### 11.3 언어 변경 알림

**판정.** 직전 언어는 세션 필드가 아니라 그 iteration 이 모델에게 보내는 대화(컨텍스트 엔진의 view)에서 읽는다(결정 23). 입력은 그
iteration 이 실제로 보내는 view 이고 — 생략·요약·드롭이 반영된 것이다 — 로그 전체가 아니다. 본문은 append-only 로그에서 다시
읽을 수 있다. view 연산(본문 생략·요약·드롭)은 로그를 다시 쓰지 않기 때문이다.

조건은 과거의 **결과**가 아니라 과거의 **프로그램**에 걸린다. 압축은 결과 본문만 지우고 `tool_use` 와 그 `code` 입력을 남기므로,
모델은 옛 언어의 코드를 여전히 본다. 그것이 알림이 있는 이유다.

view 를 뒤에서부터 훑어 처음 만나는 **읽을 수 있는** 표지의 언어를 지금 제안하는 언어와 비교한다. 표지는 둘이다.

- 요약 줄을 view 나(본문이 생략되었으면) 로그에서 읽을 수 있는 `ExecuteCode` 프로그램. 결과 끝의 훅 피드백 블록을 잘라 낸 뒤
  마지막 줄이 요약이어야 한다 — 프로그램이 출력한 가짜 줄은 언제나 그 앞에 있다.
- 이미 실린 알림 — 머리 줄이 `[environment] ExecuteCode now runs …` 인 도구 결과. 본문이 view 와 로그에서 다르면 로그에서 읽는다.

요약 줄 없는 **오류** 결과는 프로그램이 돌기 전에 만들어진 것(도구의 조기 반환, 권한·훅·승인·스키마 거절)이므로 건너뛴다. view 의
`isError` 가 권위다 — 생략은 내용을 바꾸지 오류 표지를 바꾸지 않는다. 요약을 어디서도 읽을 수 없는 그 밖의 프로그램은 "읽을 수
없음" 으로 기억하고 계속 훑는다. 거절에 요약을 붙이는 대안은 도구 자신의 거절만 덮고(권한·훅·승인 거절은 `ExecuteCode` 를 모르는
파이프라인이 만든다), 돌지 않은 호출에 "0 tool calls" 라는 틀린 관찰을 단다.

| 훑은 결과 | 알림 |
|---|---|
| 읽을 수 있는 표지가 같은 언어 | 없음 |
| 읽을 수 있는 표지가 다른 언어 | `ExecuteCode now runs <New> (was <Old>)` |
| 읽을 수 있는 표지는 없고 읽을 수 없는 프로그램이 있다 | 보수적 알림 `ExecuteCode now runs <New>; earlier ExecuteCode programs in this conversation may be in another language` 를 한 번. 실린 뒤에는 그 알림이 표지가 되어 되풀이하지 않는다 |
| view 에 `ExecuteCode` 프로그램도 알림도 없다 | 없음 — 쓴 적이 없거나, 전체 압축이 프로그램을 요약으로 바꿔 따라 쓸 옛 코드가 view 에 없다 |

이 판정이 기대는 불변식: 모든 언어 변경은 새 언어의 첫 `ExecuteCode` 결과보다 늦지 않게 알림을 받는다. 그래서 표지를 읽을 수 없는
프로그램은 그보다 앞선 가장 새로운 읽을 수 있는 표지의 언어로 돌았다. 판정은 `ExecuteCode` 가 그 iteration 에 제안될 때만 돌고,
view 를 한 번 훑으며, 로그는 iteration 당 한 번 게으르게 읽는다.

**배달.** 알림은 그 iteration 의 `tool_use` 순서로 첫 도구 결과의 머리에 `[environment]` 줄로 붙는다 — 결과가 발행되는 모든 지점
(스트리밍 선발행 포함)과 루프가 돌려주는 목록에. 병렬 디스패치에서도 결정적이다. 도구 호출이 없는 iteration 과 `max_tokens` 로 잘린
응답은 싣지 않는다 — 조건이 대화에서 나오므로 다음 기회에 다시 성립한다. 알림은 환경의 사실이 아니므로 `drainNotices()` 에 싣지
않는다. `[environment]` 알림의 통로와 생산자 목록은 [실행 환경](execution-environment.md) §10 이 갖는다.

**메인 루프만 한다.** 포크와 슬래시 스킬의 대화는 실행 안에 있고 한 실행의 환경은 바뀌지 않는다.

**실패 양상.** 모두 알림 한 줄의 문제이고 권한에 영향이 없다.

- 다른 도구 결과(조작된 파일의 `Read` 등) 머리에 가짜 알림 줄이 있으면 알림 한 줄을 억누르거나 일으킬 수 있다. 프로그램 표지는
  `ExecuteCode` 의 `tool_use` 에 속해야 하므로 위조는 알림 줄로 한정된다.
- 로그 사본까지 사라진 프로그램(봉인, 또는 로그를 다시 쓰는 폐기된 압축 부품 `TimeBasedMicrocompact` 를 임베더가 직접 배선한 경우)은 건너뛰고, 더 오래된 표지가 없으면
  보수적 알림을 한 번 싣는다. 모델이 경고 없이 옛 언어의 코드를 보는 일은 없다.
- 요약을 지우는 PostTool 훅, `engine.execute` 밖으로 나온 `Error`, 턴 인터럽트가 합성한 결과는 오류 결과에 요약이 없어 "돌지 않음" 으로
  읽힌다. 언어 변경과 더 오래된 표지의 부재가 겹치면 알림 한 줄을 놓친다.
- 실린 알림의 본문이 view 와 로그에서 모두 사라지면 그 표지를 잃어 알림이 한 번 더 실릴 수 있다. 압축 횟수로 한정된다.
- 전체 압축의 요약문이 언어를 말할 수 있다. 받아들인다.

### 11.4 트레이스

도구 문맥의 트레이서(`TRACER`), 도구가 자기 span 에 속성을 다는 핸들(`TOOL_SPAN`), `tool.path`(`direct` / `code`)의 정의, fail-safe
span 기록은 [트레이싱](../observability/tracing.md) 의 SpanContext 전파 · fail-safe · 계측 지점 절이 정한다. 이 절은 PTC 가 더하는 span 과 `ptc.*` 속성만 정한다.

| span | 무엇이 남는가 |
|---|---|
| 중첩 호출의 TOOL span | 브리지가 디스패치를 감싸 연다. 부모는 `ExecuteCode` 의 TOOL span, 입력은 `{toolUseId: "<parent>#n", input}`, 속성은 `tool.path=code`·`ptc.parent_tool_use_id`·`ptc.language`·`iteration`. 출력은 요약(`isError`·`contentChars`)에 더해, 실행기의 페이로드 정책이 내용 기록을 켰으면 잘린 결과 내용 — 정책의 전달은 [트레이싱](../observability/tracing.md) 의 페이로드 캡처 절 |
| 거절된 중첩 호출 | 브리지가 디스패처 앞에서 거절한 호출(닫힘, 호출 상한, 호출 불가, 인자 크기, 쓰기 상한, 쿼터)과 돌기 전에 취소된 호출도 길이 0 의 TOOL span(`tool.path=code`, `ptc.refused=<거절 종류>`, 오류)을 받는다 — trace 가 `renderPayload` 와 같은 호출 목록을 갖게 하기 위해서다 |
| 브리지가 닫힌 뒤 도착한 결과 | 엔진에 넘기지 않지만 span 에는 기록한다(§12.2) |
| `ExecuteCode` 의 TOOL span | `ptc.language` 는 언제나. 범위에 묶인 엔진이면 실행마다 실효 `ptc.tool_scope` — `unrestricted` 만 싣는 것보다 넓어 `environment`·`host` 로 좁힌 실행도 trace 에서 보인다. 속성은 `ExecuteCode` span 자체에 단다 |
| iteration span | `programmatic-tools` 를 둔 에이전트에서 `ExecuteCode` 를 제안하지 못했으면 그 이유 `ptc.unavailable_reason`. 메인·포크·슬래시 스킬 루프 모두 |

`describe()` 는 iteration 마다 여러 번 돌고 그 이유를 밖으로 내지 않으므로, 제안 계산(`ToolOfferContext.offer()`)이 이유를 모으고
루프가 iteration span 에 단다. PTC 를 켜지 않은 에이전트는 속성을 받지 않는다(§11.5 의 WARN 과 같은 조건). 포크는 유예 iteration
을 포함해 제안마다 단다.

PTC 가 "없음" 으로 좁혀진 경우도 이유를 싣는다.

- **호출자 천장이 포크의 opt-in 을 비웠을 때.** 포크의 설정은 이미 좁혀진 `none()` 으로 도착해 opt-in 하지 않은 에이전트와 구별되지
  않는다. 그래서 실행 관리자가 그 이유를 실행 문맥으로 넘기고(`SubagentExecutionContext.getProgrammaticCeilingReason()`), 포크의
  제안 문맥이 그것을 `ExecuteCode` 의 이유로 보고한다. 운영자 WARN 은 관리자의 것 하나다.
- **모델이 부른 인라인 스킬이 비웠을 때.** 스킬이 무엇을 선언했고 그 전에 무엇이 있었는지는 좁히는 순간에만 함께 보인다. 그래서
  `InlineSkillCeiling.narrow` 가 비운 순간의 이유를 스냅숏에 두고(`Snapshot.getProgrammaticReason()`), 세 루프가 그것을 제안 문맥의
  이유로 싣는다.

슬래시 스킬 루프의 `ExecuteCode` 중첩 호출은 그 호출의 TOOL span 아래에 붙는다 — 슬래시 스킬 루프의 span 은
[트레이싱](../observability/tracing.md) 의 계측 지점 절이 정한다.

### 11.5 기록과 운영자 신호

| 대상 | 무엇이 남는가 |
|---|---|
| 훅 | 중첩 호출마다 PreTool/PostTool (경로 포함) |
| UI | `ExecuteCode` 결과의 `renderPayload` — 코드, 중첩 호출 목록(이름, 입력 요약, 결과 길이, 오류 여부, 위반 뒤면 `unattributed`), 관찰이 자르기 전의 표준 출력(`stdout`), 있으면 반환값(`returnValue`). LLM 으로 직렬화되지 않는다 |
| 트랜스크립트 | `ExecuteCode` 의 tool_use(코드 포함)와 §11.1 의 관찰 |
| 로그 (WARN, 한 번씩) | 런타임 등록 시 `programmatic-tools` 가 있는데 조립된 엔진이 없음 · 에이전트·환경마다 엔진 정적 불가 이유 · 범위·코드 경로 규칙으로 빠진 도구 · `programmatic-only` 의 위반 항목(결정 19) · 에이전트가 애플리케이션 범위를 넓히려 함 · 호출자 천장이 포크의 PTC 를 비우거나 엔진이 충돌함(서브에이전트마다) |
| 로그 (WARN, 시작 시) | GraalJS 하드 메모리 한도 없음 · `shell-engine-tool-scope=unrestricted` |
| 로그 (ERROR) | `PROTOCOL_VIOLATION` |

span 속성이 생긴 뒤에도 WARN 은 운영자 로그로 남는다 — trace 를 보지 않는 운영자의 신호다.

**모델 유래 문자열을 로그에 남기기 전에 제어 문자를 이스케이프한다**(`\p{Cc}` → `\xNN`, 줄당 상한, 실행당 줄 수 상한). 스크립트 로그,
오류 메시지, 중첩 호출 입력 요약이 모두 대상이다. 로그가 터미널로 가는 CLI 에서 ANSI 이스케이프로 화면을 위조하거나 가짜 로그 줄을
만들지 못하게 한다.

압축은 `ExecuteCode` 결과를 다른 도구 결과와 똑같이 다룬다. 본문을 view 에서 생략해도 로그에는 남으므로 언어 변경 알림은 로그에서
요약을 읽는다(§11.3).

---

## 12. 한도·취소·예산

### 12.1 한도

| 한도 | 기본값 | 넘으면 |
|---|---|---|
| 벽시계 | 120초, 설정 상한 600초. `EXECUTION_DEADLINE` 이 더 가까우면 그것 | `TIMED_OUT`, 엔진 정지 |
| 중첩 호출 수 | 200 | **즉시** 실행 정지, `LIMIT_EXCEEDED` |
| 포크 쿼터 | 포크의 도구 호출 상한 | **즉시** 실행 정지, `LIMIT_EXCEEDED` (§7.4) |
| `MUTATING` 호출 | 스크립트당 도구별 20 | 그 도구의 이후 호출 거절. 실행은 계속된다 (§7.3) |
| 동시 중첩 호출 | 8 | 대기 (브리지 큐) |
| JS 문장 수 | 10M | `LIMIT_EXCEEDED` |
| 인자 / 응답 크기 | GraalJS 1 MiB, 셸 엔진 64 KiB 줄 / 1 MiB | 인자는 거절, 응답은 잘라서 표시 |
| isolate 로 들어오는 누적 결과 (GraalJS) | 16 MiB | `LIMIT_EXCEEDED` |
| 스크립트 출력 (stdout + stderr) | 4 MiB | 실행 정지. 셸 엔진은 런타임 감시 스레드, GraalJS 는 상한 있는 버퍼 |
| 관찰 결과 / 로그 | 20,000 / 4,000 문자 | 자르고 표시 |

GraalJS 엔진은 바이트로 이름 붙인 상한을 문자 수로 센다 — 게스트와 호스트 사이에 오가는 것이 문자열이라 바이트로 다시 인코딩해
세지 않는다.

브리지 한도(중첩 호출 수, 포크 쿼터)가 실행을 세우면, 프로그램이 거절을 잡고 끝까지 돌아도 결과는 `LIMIT_EXCEEDED` 다. 단, 프로토콜
위반은 그대로 `PROTOCOL_VIOLATION` 이다 — 덮으면 재시도할 수 있는 한도로 읽혀 위반의 ERROR 로그와 재시도 불가 표시를 잃는다.

**동시성 차선**: 브리지는 도구의 `ConcurrencyBehavior` 를 따른다. `CONCURRENT_SAFE` 도구만 동시에 돌고, `SEQUENTIAL` 도구는 한
차선으로 줄을 선다. [병렬 실행](parallel-execution.md) 의 "모델 의도" 가 여기서는 `Promise.all` · `asyncio.gather` 이고, "프레임워크
안전성" 은 같다.

### 12.2 취소

브리지는 부모 취소 신호에 연결된 **자식 취소 소스**를 갖는다. 중첩 호출에는 부모 신호가 아니라 이 자식 신호가 간다.

| 일 | 결과 |
|---|---|
| 부모 취소 | 자식이 함께 걸린다. 엔진 정지, 결과 `CANCELLED` |
| 어떤 이유로든 스크립트가 끝남 (완료, 오류, 타임아웃, await 하지 않은 Promise·태스크) | 자식 신호를 걸고, **모든** 중첩 호출이 끝날 때까지 기다린다(상한 = 남은 벽시계). 직접 경로의 `SEQUENTIAL` 도구가 끝날 때까지 루프를 막는 것과 같은 의미다. 상한을 넘으면 관찰에 "still running when the script ended: <도구 이름들>" 을 적는다 |
| 브리지 `CLOSED` | 실행이 끝나면 먼저 닫는다. 그 뒤 도착한 결과는 엔진에 넘기지 않고 기록·span 에만 남긴다 — 셸 엔진에서 읽을 런타임이 없는 호스트 결과가 샌드박스에 남지 않게. 셸 엔진에서는 실행 자신의 응답 쓰기 관문이 브리지보다 먼저, 엔진 안에서 닫힌다([셸 엔진](programmatic-tool-calling-shell.md) 의 "정리" 절) |
| 엔진 정지 | GraalJS 는 워치독이 컨텍스트를 닫고 이벤트 루프의 `poll` 이 신호를 본다. 셸 엔진은 [셸 엔진](programmatic-tool-calling-shell.md) 의 "프로세스 구조" 절 |

### 12.3 예산·쿼터

- 중첩 호출은 iteration 이 아니다. `BudgetTracker.recordIteration` 을 부르지 않는다.
- 포크의 도구 호출 상한은 중첩 호출을 센다(결정 14, §7.4).
- LLM 을 부르는 도구는 `codeCallable=false` 이므로(결정 15, ArchUnit 검사) 중첩 호출이 토큰·비용 예산을 쓰는 경로는 없다.
- `StalledIterationGuard` 는 `ExecuteCode` 를 평범한 도구 하나로 본다.
- 백그라운드 `Workflow` 실행이 그것을 띄운 루프의 천장을 넘지 못하는 규칙은 [단일 입구](tool-call-dispatcher.md) 의 "천장" 절이다.

---

## 13. 보안 모델

**원칙: 코드는 모델이 직접 할 수 있는 일 이상을 할 수 없어야 한다.** 도구 권한은 §7 과 단일 입구가, 엔진 자체의 능력은 결정 10 의
고유 등급이 보장한다. 남는 것은 결과가 코드를 거치며 생기는 새 경로다.

| 위협 | GraalJS (로컬 JVM) | 셸 엔진 + 샌드박스 제공자 |
|---|---|---|
| 도구 관문 우회 | 막음 — 출구는 `tools` 와 두 버퍼 | 막음 — 출구는 인증된 요청 통로 |
| 엔진 자체의 능력으로 실링·승인 우회 | 해당 없음 — 고유 등급 `READ_ONLY` | 막음 — `ExecuteCode` 가 `Bash` 와 같은 등급·승인 키를 받고, `Bash` 를 제약 없이 쓸 수 있는 에이전트에만 제안된다(결정 10, 11) |
| 호스트 파일·네트워크·프로세스 | 막음 (`IOAccess.NONE`, `HostAccess.NONE`) | 샌드박스 정책을 따른다 |
| 호스트 출력(터미널·로그) 주입 | 막음 — 내장 출력 끄기(§9.1)와 로그 이스케이프(§11.5) | 막음 — 로그 이스케이프 |
| 공존 프로세스 | 해당 없음 | **한계**. 비용을 올리고 탐지하되 막지 못한다. 범위는 `shell-engine-tool-scope` 가 묶는다([셸 엔진](programmatic-tool-calling-shell.md) 의 "같은 uid 의 한계와 도구 범위" 절) |
| 바인딩을 통한 egress | `EXTERNAL` 도구를 opt-in 하면 코드가 루프로 증폭할 수 있다. 엔진 격리와 무관 — 그 도구는 호스트에서 돈다 | 같음 |
| 승인 증폭 | 제한함 — 관문 설정과 무관하게 `MUTATING` ∧ `DESTRUCTIVE` 제외, `MUTATING` 스크립트당 상한(결정 12) | 같음 |
| 메모리 고갈 | 호스트 쪽 복사는 막음(§9.2). **게스트 힙은 막지 못함** — 시작 시 경고 | 샌드박스 자원 한도 |
| CPU·출력 독점 | 문장 한도, 벽시계, 출력 상한 | 셸 타임아웃, 출력 상한, 감시 스레드 |

**기본 조립에는 승인 관문이 없다.** 부트스트랩 스택·스타터·CLI 어느 조립도 승인 관문(`SideEffectApprovalGate`)을 배선하지 않는다 —
관문은 임베더가 실행기 팩토리에 직접 넣을 때만 있다(`OrcaAgentExecutorFactory.withApprovalGate`). 기본 스택은 PTC 자체가 꺼져
있지만(결정 20), 엔진을 켠 스택에서 셸 엔진의 정적 조건을 맞춘 에이전트 — 허용 목록이 `Bash` 를 패턴 없는 이름으로 담고 `Bash` 에
매치될 수 있는 PermissionRequest·PreTool 훅이 없는 에이전트 — 는 셸 엔진 `ExecuteCode` 를 사람의 승인 없이 제안받고 실행한다. `Bash`
도 마찬가지다. 그 경우 둘을 막는 것은 실링뿐이다. 조건 하나라도 어긋나면(빈 허용 목록 포함) 셸 엔진은 아예 제안되지 않는다 — 정적
조건의 정의는 [셸 엔진](programmatic-tool-calling-shell.md) 의 "실행 환경 위의 엔진" 절. 코드 경로 규칙(결정 12)은 관문이 없어도 걸린다.

위 표에서 나오는 결론:

- 위 표의 보장이 가장 넓은 배치는 샌드박스 환경에 `shell-engine-tool-scope=environment` 이다. 신뢰할 수 없는 입력(웹 페이지·티켓
  본문·외부 로그)을 읽는 에이전트에 `host` 를 쓰면, 공존 프로세스가 호스트 도구에 닿는 한계를 샌드박스 egress 의 기본 거부로
  메워야 한다.
- `EXTERNAL` 도구를 `programmatic-tools` 에 넣는 것은 바인딩 egress 의 증폭을 받아들이는 선택이다.
- 샌드박스 환경에서 GraalJS 엔진을 명시하는 것(`programmatic-engine: javascript`)은 게스트 힙 고갈을 받아들이는 선택이다.
- 도구 결과는 코드가 다루는 문자열이다. 코드가 그것을 `eval` 하면 인젝션이 코드가 된다. 그래도 그 코드가 할 수 있는 일은 위 표의
  범위 안이다.

---

## 14. 제외하거나 미룬 것

| 항목 | 상태 | 이유 |
|---|---|---|
| 제공자 호스팅 PTC (Anthropic `code_execution_20260120` + `allowed_callers`) | 제외 | 요구가 로컬·샌드박스 실행이다. ZDR 대상이 아니고 컨테이너 데이터가 30일까지 남는다. OpenAI 경로에는 같은 기능이 없다. `aimon-llm-anthropic` 은 서버 도구 블록(`server_tool_use`, `container`, `caller`)을 모델링하지 않고 모르는 블록을 버린다. [도구 검색](tool-search.md) §8 이 provider 전용 프로토콜을 provider 모듈의 일로 둔 것과 같은 판단이다 |
| 로컬 호스트 프로세스의 셸 엔진 | 미룸 | [셸 엔진](programmatic-tool-calling-shell.md) 의 "설계 결정" 1 — 같은 uid 로 도는 다중 세션 서버에서 confused deputy 가 된다 |
| 구조화 결과 (`outputSchema`, `ToolResult.structured`, 구조화 값을 다루는 훅) | 미룸 | 엔진은 텍스트만으로 동작한다. 구조화 값은 텍스트에 없는 정보를 담을 수 있어 마스킹 훅을 비껴가므로, "텍스트와 같은 정보" 불변식을 지킬 도구 이전(`Read`·`Bash` 의 `GenericTool` 화, `Grep` 의 출력 DTO)과 MCP `structuredContent` 처리를 별도 설계로 정한다 |
| 큰 인자 파일 | 미룸 | 64 KiB 를 넘는 인자는 셸 엔진에서 오류로 돌려준다. IT 운영 용례(호스트 이름·질의 문자열)는 거의 다 덮인다 |
| 상태를 유지하는 REPL | 제외 | `ExecuteCode` 호출 사이에 변수를 남기면 실행 단위를 넘는 노드 로컬 엔진 상태가 생긴다. 호출 사이의 값은 작업 환경의 파일로 넘긴다 |
| 스크립트 안의 사람 승인 대기 | 제외 | 결정 12 |
| 코드에서 LLM·서브에이전트 호출 | 제외 | `WorkflowJs` 의 일이다(결정 15) |
| 다중 언어 동시 노출, 실패 시 언어 강등 | 제외 | 결정 5 |

---

## 15. 설정 표면

| 설정 | 에이전트 frontmatter | `AimonStack` / 스타터 `aimon.programmatic.*` | CLI | 기본값 |
|---|---|---|---|---|
| `programmatic-tools` | ✓ (`Agent` 빌더 포함). 서브에이전트·스킬 frontmatter 도 — 자기 선언을 호출자로 좁힌다(§6.3) | — | — | 없음 (PTC 꺼짐) |
| `programmatic-only` | ✓ | — | — | 없음 |
| `programmatic-engine` | ✓ | — | — | `auto` |
| `shell-engine-tool-scope` | 좁히기만 | `ToolSpec.shellEngineToolScope` / `shell-engine-tool-scope` | `programmatic.shellEngineToolScope` | `environment` |
| 한도 (§12.1), 관찰 상한 | — | `limits.*` | `programmatic.limits.*` — 단위를 이름에 넣는다(`wallClockSeconds`) | §12.1 |
| GraalJS 엔진 조립 | — | `ToolSpec.programmaticEnabled(true)` / `aimon.programmatic.enabled=true` 이고 `aimon-graaljs` 가 클래스패스에 있을 때 | `programmatic.enableJs` | 꺼짐 |
| 셸(Python) 엔진 조립 | — | 같은 스위치. `aimon-core` 가 엔진을 등록한다 | `programmatic.enablePython` | 꺼짐 |

CLI 설정은 기존 관례(`enableWorkflowJs`)대로 camelCase 다. 잘못된 `shellEngineToolScope` 값은 키 이름과 함께 설정 로딩에서 실패한다.

에이전트 단위 설정은 "무엇을 코드에 열 것인가", 애플리케이션 단위 설정은 "이 배치가 무엇을 허용하는가" 다. 에이전트 값은 애플리케이션
값을 넓힐 수 없다.

CLI 의 실행 환경은 언제나 `HOST` 라 Python 엔진은 CLI 에서 돌 수 없다. 그래도 `enablePython` 으로 조립하는 것은
`programmatic-engine: python` 에이전트가 "엔진이 조립되지 않았다" 대신 "여기서는 돌 수 없다" 는 정확한 이유를 받고, 샌드박스 환경이
생겨도 조립을 바꾸지 않기 위해서다. 늘 조립하지 않는 것은 로컬에서 돌 수 없는 엔진에 응답 스레드가 생기기 때문이며, `enableJs` 와 같은
opt-in 관례다.

---

## 16. 강제

설계의 규칙 가운데 빌드가 지켜야 하는 것과, 그것을 지키는 장치의 종류다. 장치의 클래스는 §20 의 참조 파일 지도에 있다.

| 규칙 | 장치 |
|---|---|
| 두 엔진이 같은 계약을 지킨다 — 같은 모양의 프로그램이 같은 관찰을 내고(결정 7), 한도·취소(§12)가 같은 의미다 | 엔진 계약 스위트 `aimon-code-engine-testkit` (언어별 프로그램 모음 + 공통 계약 테스트). 두 엔진 모두 통과한다. `aimon-core` 에는 `java-test-fixtures` 를 쓸 수 없고 샌드박스 제공자 저장소도 이 스위트를 돌려야 하므로 별도 모듈이고 배포된다 |
| LLM 을 부르거나 포크를 일으키는 도구는 코드에서 불릴 수 없다(결정 15) | ArchUnit — `at.aimon.core.tools..` 의 도구 중 클래스 그래프가 `LlmClient`·`LlmCallGateway`·`DialecticEngine`·`WikiKnowledgeBase`·`SubagentExecutionManager` 에 닿는 것은 `isCodeCallable()` 을 재정의해야 한다. `aimon-graaljs` 의 워크플로 도구는 그 모듈의 테스트가 확인한다 |
| 결정 15 의 그래프 탐색 범위 | 탐색은 두 클래스에서 멈춘다. `ToolContextKeys` 는 키 상수 레지스트리라, 키 하나를 읽는 것이 그 레지스트리가 이름 붙인 모든 타입에 닿는 것은 아니다. `StoreBackedPeerMemory` 는 대화용 `DialecticEngine` 을 들지만 메모리 읽기·쓰기 도구는 검색·회상·관찰 쪽만 쓴다. 멈추지 않으면 클래스 그래프가 거의 모든 도구가 `WikiKnowledgeBase`·`DialecticEngine` 에 닿는다고 읽어 규칙이 모든 도구에 `false` 를 요구하게 된다 |
| 코드의 도구 호출은 단일 입구만 지난다(결정 3) | ArchUnit — `tools.code..` 는 `Tool#execute`·`ToolExecutionManager` 를 부르지 않고 `toolinvocation..`·`agent.tool.execution..` 에 의존하지 않는다. `at.aimon.core.programmatic` 은 `tools..`·`impl..` 에 의존하지 않는다. `aimon-graaljs` 는 같은 규칙을 `at.aimon.graaljs.code..`·`internal..` 에 대해 그 모듈의 아키텍처 테스트에 둔다 — 코어 테스트 클래스패스는 그 클래스를 보지 못한다. 입구 규칙 자체는 [단일 입구](tool-call-dispatcher.md) |
| 내장 도구는 `dataReach()` 를 명시적으로 선언한다(§6.1) | 내장 도구 전체(`at.aimon.core.tools..`, 메모리 deriver 도구, `McpTool`)에 대한 선언 검사. 재정의하지 않은 내장 도구가 있으면 빌드가 실패한다 |
| 셸 엔진의 규칙 | [셸 엔진](programmatic-tool-calling-shell.md) 의 "강제" 절 |

---

## 17. 평가

### 17.1 측정

§2 의 수치는 이 설계의 근거가 아니다. 기본값(한도, 설명 문구, `auto` 규칙)은 잠정값이고, 아래 측정의 판정이 그것을 정한다.

| 측정 | 판정 |
|---|---|
| 토큰·정확도 — 대표 IT 운영 과제에서 직접 호출 대비, 제공자별·엔진별 | PTC 가 손해인 과제 유형을 설명 지침에 "쓰지 마라" 로 넣는다 |
| 설명 크기 — opt-in 도구 수에 따른 `ExecuteCode` 설명 토큰 | 선언이 정해 둔 토큰 예산을 넘는 도구 수부터는 선언 대신 `tools.describe(name)` 지연 노출로 바꾼다 |
| 프롬프트 캐시 — PTC 를 켠 세션과 끈 세션의 캐시 적중률 | 적중률이 떨어지면 설명이 바뀌는 원인(활성화, 격리 종류 변화)을 줄인다 |
| 실패 유형 — 스크립트 오류 중 결과 파싱·도구 이름·인자 형식의 비율, 선언 표기별 | 비율이 큰 쪽의 렌더링을 바꾼다 |
| 지연 — 샌드박스에서 중첩 호출 하나와 응답 쓰기 하나의 p50/p99, 순차 N 호출의 총 시간 | 폴링 간격과 설명 지침의 병렬 권고 강도 |

### 17.2 실모델 하네스

실모델 하네스는 실제 모델로 `ExecuteCode` 를 돌려 "실패 유형" 을 손으로 확인하는 opt-in 수동 검사이고, 위 측정을 더할 자리다.
모델이 보는 문구(설명 지침, 오류 텍스트)를 바꾸면 이 하네스로 전후를 잰다. 하네스가 찾은 실패 유형의 예는 JSON 문자열 결과를 객체로
읽기, 함수 모듈이나 `asyncio.run` 을 추측하기다 — §5.3 의 지침과 셸 런타임이 두 관용구를 다 받는 것은 그 결과다. 실행 방법은
[`CONTRIBUTING.md`](../../../CONTRIBUTING.md) 에 있다.

**위치와 게이트.** 하네스는 `aimon-cli` 의 테스트에 있다. 코어·부트스트랩·`aimon-graaljs`·두 LLM 클라이언트가 함께 테스트
클래스패스에 있는 모듈이 그것뿐이다. 실모델 호출은 과금되고 비결정적이므로 `test`·`checkAll`·CI·릴리스 게이트 밖에 있어야 한다. 그래서
게이트가 둘이다 — 전용 태스크만 넣는 시스템 속성으로 클래스를 켜고, 그 안에서 제공자별 키가 있을 때만 그 제공자를 돈다. 클래스
수준 조건이 먼저 평가되므로 일반 `test` 는 키 해석에 닿지도 않는다.

| 기각한 게이트 | 이유 |
|---|---|
| 테스트 태그로 `test` 에서 빼기 | 모든 태그가 CI 가 도는 게이트 태스크에 대응해야 한다는 릴리스 게이트 검사를 깨고, 그 검사에 예외를 두면 "어떤 테스트 계층도 CI 밖에 조용히 있지 않다" 는 가드가 약해진다 |
| 새 모듈 | 테스트 클래스 하나를 위해 BOM·배포 제외·테스트 클래스패스 판본 검사·릴리스 게이트 모듈 목록이 모두 흔들린다 |
| 키만으로 게이트 | 키를 내보낸 개발자의 `test`·`checkAll` 안에서 과금되는 비결정적 실행이 돈다 |

**키를 드러내지 않는다.** 키는 출력·로그·커밋에 나오지 않는다. 키는 클라이언트 빌더로 곧바로 가고, 실패 진단은 대화·`renderPayload`·span
트리만 찍으며 그 어디에도 키가 없다. 빌드 스크립트는 키를 복사하지 않는다. 설정되었는데 읽을 수 없는 키 파일은 건너뛰지 않고
실패한다 — 오타가 "아무것도 돌지 않은 녹색" 을 가리지 않게.

**픽스처.** 결정적인 호스트 도구 둘을 `programmatic-only` 로 두어 답에 닿는 길이 `ExecuteCode` 하나뿐이게 한다. 셸 변형은
`shell-engine-tool-scope=host` 와 패턴 없는 `Bash` 허용으로 엔진의 정적 조건을 맞춘다 — 도구를 `ENVIRONMENT` 로 거짓 선언하는 대안은
도구가 모델링하는 것을 틀리게 말하고 범위 설정을 검사하지 않아 기각했다. 같은 픽스처를 각본 모델로 돌리는 오프라인 검사가 일반
`test` 에서 돌아, 검증되지 않은 픽스처로 과금 실행을 돌리지 않는다.

**단언.** 기계적으로 확인할 수 있는 것만 단언한다.

- 한 프로그램이 두 도구를 모두 덮는, 오류 없이 답을 받은 중첩 호출을 둘 이상 했고, 그 프로그램 id 아래의 code 경로 TOOL span 이
  그것을 교차 확인한다.
- 직접 `tool_use` 로 호스트 도구를 부르지 않았다.
- 모든 `ExecuteCode` 결과의 요약 줄이 엔진의 언어를 밝힌다(§11.3 의 표지 읽기와 같은 함수).
- 결과에 돌아온 원시 표지는 프로그램이 출력하거나 반환한 것뿐이다(크기 상한 포함).

답의 정확성은 기록만 하고 단언하지 않는다 — 모델 품질 때문에 하네스가 흔들리지 않게.

**기본 모델은 약한 모델이다.** 강한 기본값은 하네스가 찾으려는 실패 유형을 가린다. 통과가 필요한 실행은 환경 변수로 모델을 바꾼다.

**고아 프로세스 검사 (셸 변형).** 하네스는 실행이 끝난 뒤 PTC 런타임 프로세스가 남지 않았는지 확인한다. 런타임의 명령줄에는 실행
디렉터리가 들어 있으므로, 중첩 호출에 답하는 동안(런타임이 응답을 기다리며 살아 있을 때) 살아 있는 자손 프로세스에서 실제로 돈
실행 디렉터리와 PID 를 기록한다. 앵커·감시자도 같은 Python 프로세스의 fork 라 같이 잡힌다. 중첩 호출이 있었는데 기록이 비면
실패한다 — 아무것도 잡지 못하는 패턴이 통과로 끝나지 않게. 스택을 닫은 뒤 기록한 디렉터리마다 명령줄로 프로세스를 찾고(부모를 잃고
`init` 에 입양된 런타임도 명령줄로는 찾힌다) 기록한 PID 가 모두 죽었는지 본다. 실행 디렉터리 이름은 재사용되지 않아 다른 실행의
런타임과 섞이지 않는다.

**한계.** 프로그램이 스스로 `exec` 한 하위 프로세스(예: `subprocess.run(["sleep", "60"])`)는 자기 명령줄을 가져 잡히지 않는다. 그것은
런타임의 프로세스 그룹 종료가 끝내고, 실행 수준 검사만 덮는다.

**셸 변형은 개발자 호스트에서 모델이 쓴 코드를 돈다.** 셸 변형은 로컬 셸 위에 샌드박스를 흉내 낸 환경을 쓰므로 모델의 Python 이
개발자 호스트에서 돌고, 모델은 `Bash` 도 직접 부를 수 있다. opt-in 로컬 검사로서 받아들인다.

---

## 18. 열린 질문

열린 질문과 남은 일은 등록부가 갖는다.

- [TC-33](../../backlog/tool-contract-open-items.md) — GraalJS 엔진의 게스트 힙·CPU 한도(Oracle GraalVM `SandboxPolicy.UNTRUSTED`).
- [TC-7](../../backlog/tool-contract-open-items.md) — 인트리 도구의 `NON_DESTRUCTIVE` 감사. 끝나면 쓰기 도구를 코드에 열 수 있다(§6.2).
- 셸 엔진의 열린 질문은 [셸 엔진](programmatic-tool-calling-shell.md) 의 "열린 질문" 절.

---

## 19. 하지 말 것

- **코드 경로에서 디스패처를 건너뛰지 않는다.** 브리지 밖에서 `Tool#execute` 나 `ToolExecutionManager` 를 부르면 PTC 가 권한 우회
  수단이 된다(결정 3).
- **코드 경로 규칙을 승인 관문에 맡기지 않는다.** 출하되는 조립에는 관문이 없다. 규칙은 브리지가 관문 설정과 무관하게 건다(결정 12).
- **코드 경로에서 사람에게 묻지 않는다.** `ASK` 는 훅 종류를 가리지 않고 거절이다. 스크립트가 사람을 기다리게 하지 않는다(결정 12 ③).
- **축을 `Tool` 의 상수 getter 에서 읽지 않는다.** 제안·실링·승인은 같은 제안 문맥의 `describe` 를 읽어야 한다(결정 9).
- **`describe` 의 null 을 "제안 불가" 로 읽지 않는다.** 계약 위반은 도구 이름을 담은 예외로 드러낸다(§4).
- **LLM·포크·도구 집합 변경·사용자 대기를 일으키는 도구를 `codeCallable` 로 두지 않는다**(결정 15).
- **호출 가능 집합을 실행 중에 넓히지 않는다**(결정 13).
- **`programmatic-tools` 에 와일드카드를 받지 않는다.** MCP 서버가 도구를 더할 때 집합이 몰래 넓어진다(§6.2).
- **언어를 입력으로 받거나, 고른 엔진이 없을 때 다른 언어로 내려가지 않는다**(결정 5).
- **격리 종류의 미선언을 `HOST` 로 읽지 않는다**(결정 17).
- **직전 언어를 세션 필드나 `drainNotices()` 에 두지 않는다**(결정 23).
- **`[logs]` 를 호스트 쪽 정규식으로 다시 쓰지 않는다**(결정 25).
- **`ExecuteCodeToolProvider` 를 스택 밖에서 더 등록하지 않는다**(결정 21). **의존 추가만으로 GraalJS 엔진을 켜지 않는다**(결정 20).
- **에이전트 설정이 애플리케이션의 `shell-engine-tool-scope` 를 넓히게 두지 않는다**(§15).
- **구조화 값을 코드에 넘기지 않는다.** 텍스트에 없는 정보가 마스킹 훅을 비껴간다(결정 6).

---

## 20. 참조 파일 지도

경로의 `modules/aimon-core/src/main/java/at/aimon/core/` 는 `core/`, 같은 모듈의 테스트 루트는 `coreT/` 로 줄였다.

| 절 | 파일 |
|---|---|
| §4 구조, 제안 문맥 | `core/agent/tool/Tool.java`, `ToolDescriptor.java`, `ToolOfferContext.java`, `OfferKey.java`, `core/tools/code/CodeOfferKeys.java` |
| §5 표면, 엔진 선택, 설명 | `core/tools/code/ExecuteCodeTool.java`, `ExecuteCodePlan.java`, `ExecuteCodeDescription.java`, `ToolApiRenderer.java`, `core/agent/tool/ProgrammaticEngineChoice.java`, `core/environment/EnvironmentIsolation.java` |
| §6 호출 가능 집합 | `core/agent/tool/DataReach.java`, `ProgrammaticToolSettings.java`, `ProgrammaticFrontmatter.java`, `ShellEngineToolScope.java` |
| §7 코드가 부른 도구의 경로 | `core/tools/code/DefaultToolCallBridge.java`, `NestedToolCall.java`, `core/agent/tool/ToolCallQuota.java`, `core/hook/DefaultHookExecutionManager.java`, `core/toolinvocation/approval/SideEffectApprovalGate.java` |
| §8 엔진 SPI, 조립 | `core/programmatic/*`, `core/tools/code/ExecuteCodeToolProvider.java`, `modules/aimon-bootstrap/src/main/java/at/aimon/bootstrap/AimonStackBuilder.java`, `…/bootstrap/spec/ToolSpec.java`, `modules/aimon-cli/src/main/java/at/aimon/cli/factory/AgentSetupFactory.java` |
| §9 GraalJS 엔진 | `modules/aimon-graaljs/src/main/java/at/aimon/graaljs/code/GraalJsCodeExecutionEngine.java`, `GraalJsCodeEngineFactory.java`, `…/graaljs/internal/JsContextFactory.java`, `JsProgramRun.java`, `JsMarshalling.java`, `CancellationWatchdog.java` |
| §11 결과와 관측 | `core/tools/code/ExecuteCodeObservation.java`, `ExecuteCodeLanguageNotice.java`, `CodeSpanAttributes.java`, `ModelText.java`, `core/tools/ToolSpans.java`, `core/agent/tool/InlineSkillCeiling.java` |
| §12 한도 | `core/programmatic/CodeExecutionLimits.java`, `CodeExecutionStatus.java` |
| §15 설정 표면 | `modules/aimon-spring-boot-starter/src/main/java/at/aimon/spring/boot/autoconfigure/AimonProperties.java`, `modules/aimon-cli/src/main/java/at/aimon/cli/config/ProgrammaticConfig.java` |
| §16 강제 | `modules/aimon-code-engine-testkit/`, `coreT/architecture/ProgrammaticToolArchitectureTest.java`, `coreT/architecture/ProgrammaticToolDeclarationArchitectureTest.java`, `modules/aimon-graaljs/src/test/java/at/aimon/graaljs/GraalJsModuleArchitectureTest.java` |
| §17 실모델 하네스 | `modules/aimon-cli/src/test/java/at/aimon/cli/e2e/` (`ExecuteCodeJsLiveE2ETest`, `ExecuteCodeShellLiveE2ETest`, `ExecuteCodeLiveFixtures`, `ExecuteCodeLiveFixtureTest`), `modules/aimon-cli/build.gradle.kts` (`llmTest`) |
