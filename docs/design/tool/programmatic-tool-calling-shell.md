# 프로그래매틱 도구 호출 — 셸 엔진 (샌드박스)

> **Status**: IMPLEMENTED — `aimon-core` (`at.aimon.core.tools.code.shell`, `at.aimon.core.environment`, `at.aimon.core.shell`).
> 샌드박스 제공자에게 요구하는 것은 [실행 환경](execution-environment.md) §14 가 정본이다. 열린 질문은 §16.

## 1. 목적과 범위

[프로그래매틱 도구 호출](programmatic-tool-calling.md)(이하 PTC 문서)의 두 엔진 가운데 **셸 엔진**을 정한다 — 에이전트의 실행 환경이
샌드박스일 때, 모델이 쓴 Python 코드를 그 샌드박스 안에서 돌리고 코드의 도구 호출을 호스트로 되돌리는 방식이다. 모델이 보는 표면,
호출 가능 집합, 코드 경로 규칙, 엔진 SPI, 관찰, 한도는 PTC 문서가 정한다. 이 문서는 그 위에서 셸 엔진에만 해당하는 것을 정한다.

| 주제 | 절 |
|---|---|
| 설계 결정 | §2 |
| 실행 환경 위의 엔진 — 정적 조건, 탐침과 캐시 | §3 |
| 배치와 실행, PTC 런타임 | §4, §5 |
| 프로토콜 | §6 |
| 프로세스 구조, 정리, 로그 버퍼 | §7 – §9 |
| 지연, 이미지 계약, 실행 상한 | §10 – §12 |
| 같은 uid 의 한계와 도구 범위, 해제 조건 | §13 |
| 제공자에 요구하는 것 | §14 |
| 강제, 열린 질문 | §15, §16 |

정본이 따로 있는 주제:

| 주제 | 정본 |
|---|---|
| `RuntimeFileSystem` · `ExecutionEnvironment.runtimeFileSystem()` · `EnvironmentDescriptor.isolation()` · `runtimes()` 의 SPI 정의 | [실행 환경](execution-environment.md) §3 |
| 샌드박스 제공자와의 계약(이 엔진이 요구하는 행 포함) | [실행 환경](execution-environment.md) §14 |
| `VirtualShell` 의 스트리밍 계약 — 포그라운드의 정의, 줄 상한, `killCause` · `RunDirectory` 의 비밀 파일 표지 | [셸 계약](shell-contract.md) |
| 셸 엔진 `ExecuteCode` 의 등급과 승인 키, 엔진 선택, 설명 문구와 예약 이름의 렌더 규칙 | [PTC 문서](programmatic-tool-calling.md) |
| `[logs]` 에 무엇을 싣는가, `ptc.*` span 속성 | [PTC 문서](programmatic-tool-calling.md) 의 "결과와 관측" 절 |

용어:

| 용어 | 뜻 |
|---|---|
| OpenSandbox / execd | 기본 샌드박스 제공자(`aimon-sandbox`)가 쓰는 업스트림 샌드박스 런타임과, 그 안에서 명령을 실행하는 데몬 |
| PTC 런타임 | 셸 엔진이 샌드박스 안에서 띄우는 Python 프로세스. 모델 코드를 감싸 실행하고 도구 호출을 호스트로 보낸다 |
| 앵커 · 감시자 | PTC 런타임과 함께 도는 두 보조 프로세스. 앵커는 셸의 프로세스 그룹에 남고, 감시자는 런타임의 그룹에서 앵커의 죽음을 기다린다(§7) |
| 공존 프로세스 | 같은 샌드박스 안에서 PTC 런타임과 같은 uid 로 도는 다른 프로세스 (모델의 백그라운드 `Bash`, 고아 프로세스) |
| 전용 uid 모드 | PTC 런타임을 공존 프로세스와 다른 uid 로 띄우는 배치. 업스트림 블로커로 지금은 없다(§13.3) |
| 데이터 도달 범위 (`dataReach`) | 도구가 닿는 데이터·네트워크의 범위. 정의는 [PTC 문서](programmatic-tool-calling.md) 의 "호출 가능 집합" 절 |

---

## 2. 설계 결정

번호는 "셸 결정 N" 으로 가리킨다 — PTC 문서의 결정 번호와 다른 목록이다.

| # | 쟁점 | 결정 | 이유 | 기각한 대안 |
|---|---|---|---|---|
| 1 | 어디서 도는가 | `SANDBOXED` 환경에서만. `ExecutionEnvironment` 가 주는 셸·런타임 파일 시스템·서술자만 쓰고 특정 제공자를 모른다 | 로컬 호스트 프로세스의 셸 엔진은 여러 세션이 같은 OS uid 로 도는 서버에서, 세션 X 의 프로세스가 세션 Y 의 런타임에 요청을 주입해 Y 의 신원·승인·메모리 범위로 호스트 도구를 부르는 confused deputy 가 된다. 로컬에는 GraalJS 엔진이 있다. 제공자를 모르면 특정 제공자를 위한 코드가 코어에 생기지 않는다 | 로컬 셸 엔진: 미룬다. 단일 테넌트 배치를 판별하는 수단과 함께 다시 본다 |
| 2 | 요청 통로 | 실행의 stdout 을 **공개 통로**로 본다. 모든 줄에 하나의 단조 증가 seq 와 HMAC 을 붙인다. 모델 코드와 자식의 stdout·stderr 는 런타임 전용 캡처 파일로 돌린다 | 제공자는 stdout 을 샌드박스 안의 파일로 받을 수 있다 — 기본 제공자의 execd 는 `/tmp` 아래 스풀 파일로 받는다(§6). 그 파일은 같은 uid 프로세스가 읽고 덧붙일 수 있고 실행 뒤에도 남을 수 있다. MAC 과 연속 seq 가 덧붙인 줄을 거절하고 탐지한다 | 비공개 fd + 첫 줄 키 교환: 스풀 때문에 비공개가 아니다. MAC 없는 요청: `O_APPEND` 한 줄로 호스트 도구 호출이 주입된다 |
| 3 | 응답 통로 | 환경의 **런타임 파일 시스템**(`RuntimeFileSystem`, 경로 규칙 밖)에 응답 파일을 `writeNew` 로 쓴다. 응답마다 HMAC. 대상이 이미 있으면 프로토콜 위반 | 기본 제공자에는 도는 프로세스에 쓸 stdin 도, 샌드박스→호스트 연결도 없다. `writeNew` 는 대상이 있으면 실패하는 원자적 게시다(계약은 [실행 환경](execution-environment.md) §3). 무결성은 HMAC 이 지킨다 | `RUN_DIRECTORY` 에 응답: 시작 전에만 바이트를 놓는 계약이다. 임시 이름 + `move(overwrite=false)`: execd 의 move 는 check-then-act 라 원자적이지 않다 |
| 4 | 런타임과 키의 배치 | 런타임, 모델 코드, 설정, 키, 응답 디렉터리 경로를 `RunDirectory` 로 넘긴다. 키는 **비밀 파일** 표지를 달아 셸이 명령 인자에 인라인하지 않고 업로드하게 한다. 런타임은 키와 경로 파일을 읽자마자 지운다 | 다이제스트 검증, 모델 파일 도구 밖, 실행 뒤 삭제를 셸이 보장한다(EE-109). 그런데 기본 제공자는 합계 16 KiB 이하의 실행 파일을 래퍼 스크립트에 base64 로 인라인하고, 그 스크립트가 execd 의 `bash -c` 인자다 — 인라인된 키는 실행 내내 `/proc/<pid>/cmdline` 에 남고, 그것은 dumpable 과 무관하게 hidepid 가 없으면 다른 uid 도 읽는다 | 스테이징 영역: 셸이 쓸 수 있는 곳이라 경계가 아니다. 명령행 인자나 표지 없는 `RunDirectory`: 실행 내내 `ps` 에 보인다 |
| 5 | 코드에 여는 도구의 범위 | 애플리케이션 설정 `shell-engine-tool-scope` (`environment` 기본 / `host` / `unrestricted`)가 **데이터 도달 범위**로 상한을 정한다. 에이전트는 좁히기만 할 수 있다 | 전용 uid 모드가 없는 동안 공존 프로세스는 스크립트가 도는 동안 호출 가능 집합 안의 도구를 대신 부르고 그 결과를 읽는다(§13). `READ_ONLY`·닫힌 세계는 부작용과 상대 도메인의 축이지 기밀성의 축이 아니다 — 호스트 메모리·지식·사내 MCP 같은 닫힌 읽기 도구도 샌드박스가 원래 닿지 못하는 데이터를 들인다 | `READ_ONLY ∧ ¬openWorld`: 호스트 데이터 유출을 묶지 못한다. 앱 전체 단일 값: 신뢰 입력 에이전트 하나를 위해 넓히면 모든 에이전트가 넓어진다 |
| 6 | 같은 uid 문제 | **한계로 두고 진행한다.** 전용 uid 모드는 업스트림 블로커([EE-113](../../backlog/execution-environment-open-items.md))가 풀린 뒤에 둔다. 그동안 위험의 범위는 셸 결정 5 가 묶는다 | 지금 배치에서 모델 명령과 execd 는 같은 uid 라 샌드박스 안 악성 프로세스는 이미 샌드박스 전체에 닿는다. PTC 가 더하는 것은 그 위에서 호스트 도구에 닿는 경로이고, 그것은 범위로 묶을 수 있다. 기본 범위 `environment` 에서 코드에 열리는 내장 도구는 `Read`·`Grep` 정도라 Python 이 직접 할 수 있는 일과 겹친다 — 셸 엔진의 실질적 가치는 `host` 범위와 egress 기본 거부를 함께 둔 배치(메트릭·로그 MCP 팬아웃)에서 생긴다 | 업스트림 해결까지 셸 엔진 보류: 샌드박스에서 PTC 를 쓸 길이 GraalJS 뿐인데, 그것은 호스트 JVM 의 메모리 고갈을 막지 못해 다중 사용자 서버에서 더 나쁜 실패다 |
| 7 | 위반의 처리 | 즉시 실행을 끝내고 `PROTOCOL_VIOLATION`(`notRetryable`), ERROR 로그, span 이벤트, 그 환경 객체에서 셸 엔진 불가 | 이 실패는 버그가 아니라 공존 프로세스가 PTC 를 겨냥했다는 거의 유일한 신호다. 재시도는 공격자에게 기회를 한 번 더 준다 | 일반 `SCRIPT_ERROR`: 관측되지 않고 모델이 다시 시도한다 |
| 8 | 탐침 결과를 얼마나 기억하는가 | 확정된 답 — 가용, `python3` 없음, 3.8 미만, 런타임 FS 로 쓴 파일이 셸에서 보이지 않음 — 만 환경 객체에 붙여 둔다. 셸·파일 시스템 오류로 묻지 못한 경우는 그 호출만 불가로 답한다 | 샌드박스가 잠시 응답하지 않았다고 그 환경 객체에서 셸 엔진을 영영 끄지 않는다 | 모든 탐침 실패를 환경 객체에 붙임: 일시적인 오류 하나가 그 환경 객체의 셸 엔진을 끝까지 끈다 |
| 9 | 응답 쓰기가 실패하면 | 대상이 이미 있으면(선점) 재시도 없이 `PROTOCOL_VIOLATION`. 그 밖의 실패는 세 번 시도한 뒤 실행을 끝내고 `SCRIPT_ERROR` | 선점은 공격 신호이고 I/O 실패는 아니다 | 선점도 재시도: 셸 결정 7 의 이유 — 공격자에게 기회를 한 번 더 준다 |
| 10 | 셸의 종료가 런타임에 닿게 하는 구조 | 셸이 띄운 프로세스가 곧바로 fork 해 **앵커**로 셸의 프로세스 그룹에 남고, 자식이 자기 그룹을 이끄는 **런타임**이 된다. 런타임은 키를 읽기 전에 자기 그룹에 **감시자** 프로세스를 두 번 fork 해서 띄운다. 감시자는 앵커가 쥔 파이프의 읽기 끝만 들고, 앵커가 죽으면 런타임의 그룹을 SIGKILL 한다. 런타임이 어떻게 끝나든 앵커가 그 그룹을 SIGKILL 한다(§7) | 제공자에게 exec 의 프로세스 그룹 종료 이상을 기대할 수 없다 — execd 가 주는 것이 그것뿐이다. 런타임이 셸의 그룹을 떠나면 그룹만 죽이는 제공자의 타임아웃·취소가 런타임에 닿지 않는다. 그런데 런타임이 스스로 실행을 끝낼 때(출력 상한, 위반)는 셸 래퍼를 죽이면 안 되므로 자기 그룹이 필요하다. 앵커가 그 둘을 잇는다. 감시자가 스레드가 아니라 프로세스인 것은 GIL 때문이다 — 스레드는 `killpg` 를 부르기 전에 GIL 을 되찾아야 하는데, GIL 을 쥔 긴 내장 호출(`sum(range(10**12))`, 큰 거듭제곱, 정규식 역추적)은 그 호출이 끝날 때까지 — 경우에 따라 끝없이 — 그것을 막는다. 두 번 fork 하는 것은 프로그램이 `os.wait()` 로 기다릴 자식이 되지 않게 하려는 것이다 | `setpgid` 를 없앰: 자기 종료가 래퍼를 죽이거나 자식을 남긴다(`subprocess.Popen` 을 고쳐 자식을 따로 묶어도 `os.fork`·`os.system`·`pty`·C 확장이 우회한다). 부모 감시(`getppid` 폴링): 지연이 생기고 제공자의 래퍼 모양을 가정한다. 런타임의 `PR_SET_PDEATHSIG`: Linux 전용이고 런타임을 먼저 죽여 자식이 고아가 된다. 제공자 쪽의 더 넓은 종료(세션·cgroup): execd 는 그룹만 끝낸다. 런타임 안의 데몬 스레드 감시자: GIL. 감시자의 `PR_SET_PDEATHSIG` 2차 트리거: 감시자의 부모가 앵커가 아니라 런타임이라 잘못된 사건에 발화한다. 앵커의 SIGTERM 핸들러: SIGKILL 은 못 잡으므로 파이프 EOF 가 어차피 필요하다 — 메커니즘은 하나 |

---

## 3. 실행 환경 위의 엔진

| 쓰는 것 | 용도 |
|---|---|
| `shell().execute(command, options, ShellLineListener)` | 실행, 요청·결과 수신, `RunDirectory` 로 런타임·코드·설정·키 배치 |
| `runtimeFileSystem()` | 응답 파일 쓰기(`writeNew`), 탐침 파일 쓰기. 호스트가 거기서 **읽는** 것은 탐침 파일뿐이고, 모델 도구에는 주지 않는다 |
| `descriptor()` | `isolation()`, 선언된 런타임 능력(`runtimes()`) |

런타임은 셸의 **isolated 스트리밍** 호출로 돈다 — `background` 도 `hook` 도 아니다. 이 호출이 포그라운드로 취급되지 않는다는 계약은
[셸 계약](shell-contract.md) §7 에 있다.

가용성은 두 단계다. 제안 시점에는 셸 명령이나 파일 쓰기를 하지 않는다 — 샌드박스는 첫 셸·파일 호출에서 프로비저닝되므로, 제안
시점에 탐침하면 모델이 `ExecuteCode` 를 쓰지 않는 턴에도 샌드박스가 뜬다. 그래서 `shell()`·`runtimeFileSystem()` 을 부르는 것 자체가
아무것도 프로비저닝하지 않아야 하고, 그 요구는 [실행 환경](execution-environment.md) §14 의 제공자 계약에 있다.

| 단계 | 조건 |
|---|---|
| 정적 (제안 시점) | `isolation()=SANDBOXED`. 셸이 `STREAMING` · `RUN_DIRECTORY` · `ISOLATED_EXECUTION` 을 선언. 환경이 `runtimeFileSystem()` 을 준다. 서술자가 `python3` 능력을 선언. **`Bash` 를 제약 없이 쓸 수 있다**(아래) |
| 탐침 (환경 객체당 첫 `ExecuteCode`) | `python3` 3.8 이상. 런타임 FS 로 쓴 프로브 파일(`.aimon-ptc/probe-*`)을 셸에서 `test -f` 로 볼 수 있다 |

**`Bash` 를 제약 없이 쓸 수 있다**는 세 가지가 모두 성립한다는 뜻이다.

- 이번 제안 문맥에서 `Bash` 가 제안 자격을 가진다 — 레지스트리에 있고 허용 목록·실링을 통과한다.
- 허용 목록이 `Bash` 를 이름으로 담고, `Bash` 항목이 모두 인자 패턴·경로 패턴 없는 맨 항목이다. 빈 허용 목록("무제한")은 임의 셸을
  주겠다는 결정이 아니므로 통과하지 않는다. 패턴 있는 항목 옆의 맨 항목도 무제한이 아니다. 허용 목록은 각 루프가 자기 실효 목록을
  제안 문맥에 넘긴다 — 메인 루프는 에이전트의 것, 포크는 호출자로 좁힌 것, 슬래시 스킬은 호출자와 교집합한 것이다.
- `Bash` 에 매치될 수 있는 PermissionRequest·PreTool 훅이 없다. 훅이 어느 도구에 작용하는지는 `ToolScopedHook.mayApplyTo` 가 답하고,
  선언형 `preTool` 훅은 매처(`ToolInputPredicate.mayMatchTool`)로 답한다. 이 인터페이스를 구현하지 않은 훅 — 매처가 없는 선언형
  `permissionRequest` 훅 포함 — 은 모든 도구에 매치된다고 본다.

이 조건이 있는 이유: 셸 엔진의 코드는 도구를 거치지 않고 작업 영역을 쓰고 지우고 프로세스를 띄운다 — `Bash` 와 같은 능력이다.
`Bash` 가 없거나 패턴·훅으로 좁혀진 에이전트에 패턴·훅 없는 임의 셸을 주면 안 된다. 같은 이유로 셸 엔진 `ExecuteCode` 의 등급과
승인 키가 `Bash` 와 같다(PTC 결정 10, 11). 훅을 보수적으로 읽는 것도 그래서다 — 그래야 셸 엔진이 `Bash` 를 좁히는 훅을 우회하지 않는다.

`isolation()` 을 선언하지 않은 환경에서는 `auto` 가 엔진을 고르지 않는다(PTC 결정 17).

**탐침과 캐시.** 탐침 결과는 엔진이 환경 객체 정체성에 붙여 둔다(약한 참조). 엔진이 호출을 넘어 드는 상태는 이것뿐이다. 붙여 두는
것은 확정된 답뿐이다(셸 결정 8). 실행 중에 응답 파일 가시성·`python3` 부재가 드러나거나 프로토콜 위반이 탐지되면, 그 호출을 오류로
돌려주고 그 환경 객체에서 셸 엔진을 불가로 표시한다. 다른 언어로 내려가지 않는다. 이유는 확인 필요 — 샌드박스에서 GraalJS 엔진으로 내려가면
셸 결정 6 이 기각한 실패(호스트 JVM 의 게스트 힙 고갈)를 들이게 된다는 것이 후보다.

---

## 4. 배치와 실행

| 무엇 | 어디 |
|---|---|
| `aimon_ptc.py` (런타임), `main.py` (모델 코드를 감싼 진입점), `config.json` (호출 가능 도구 이름, 출력·응답·로그 상한, 벽시계, 스윕 나이), `key` (K, 32바이트), `reply_dir` (응답 디렉터리 경로) | `RunDirectory` — 다이제스트 검증, 모델 파일 도구 밖, 실행 뒤 삭제. 합계 상한(4 MiB)이 곧 코드 크기 상한. `key` 는 **비밀 파일**로 표지한다. `config.json` 은 비밀이 아니지만 다이제스트 검증을 받는다. 런타임은 `key` 와 `reply_dir` 을 읽자마자 지운다 |
| 응답 `r/<seq>` | 런타임 FS 의 `.aimon-ptc/<128비트 무작위>/` |
| 모델 코드의 stdout·stderr 캡처 | 런타임이 `mkdtemp` 로 만든 전용 임시 디렉터리 (작업 영역 밖). 호스트는 읽지 않는다 — 결과는 요청 통로로 온다 |

`config.json` 이 따로 있는 것은 런타임이 도구 함수를 정의하고 감시 스레드가 상한을 알아야 하기 때문이다.

실행 명령은 `python3 -I -u "$AIMON_RUN_DIR/aimon_ptc.py"` 이고, 옵션은 `isolated(true)`, `runDirectory(...)`, 타임아웃(스크립트 벽시계
한도)이다. `background`·`hook` 은 쓰지 않는다 — `background` 는 "호출보다 오래 사는 명령" 이라는 다른 뜻이다. 셸의 `cd`/`export` 상태를
읽지도 남기지도 않는다.

런타임 파일 시스템을 주는 제공자는 경로 규칙으로 `.aimon-ptc/` 를 모델의 **파일 도구**에 `DENY` 한다([실행 환경](execution-environment.md)
§14). 코어 로컬 환경은 런타임 파일 시스템을 주지 않으므로 셸 엔진이 제안되지 않고, 그 경로도 생기지 않는다. 모델의 `Bash` 는 경로
규칙 밖이라 막지 못한다 — 그래서 무결성은 경로를 숨기는 데가 아니라 HMAC 에 기댄다. 디렉터리 권한 비트는 같은 uid 에게 효과가 없으므로
근거로 쓰지 않는다. 겨냥하지 않은 프로세스에 대한 방어는 무작위 이름뿐이다.

---

## 5. PTC 런타임

표면은 Anthropic PTC 와 같다. 도구는 `async` 함수이고 인자는 dict 하나, 반환은 문자열이다. **stdout 이 결과다.** 모델 코드와 그 자식
프로세스가 stdout 에 쓴 것이 관찰이 되고, stderr 는 로그로 간다. 모델이 읽는 설명 문구는 [PTC 문서](programmatic-tool-calling.md) 의
"모델이 보는 표면" 절이 정한다.

**두 관용구를 다 받는다.** 런타임은 프로그램을 최상위 `await` 를 허용하는 플래그로 컴파일해 **이벤트 루프 밖에서** 평가하고, 결과가
코루틴일 때 — 최상위 `await` 를 쓴 프로그램일 때 — 만 `asyncio.run` 으로 돌린다. 그래서 최상위 `await` 가 없는 프로그램은 동기로
돌고, 그 프로그램이 스스로 부르는 `asyncio.run(main())` 도 동작한다. 둘을 섞은 프로그램은 일반 Python 에서처럼 Python 자신의 오류를
받는다. `asyncio` 와 `json` 은 미리 import 되어 있다. 설명 문구만으로는 약한 모델이 최상위 `await` 없이 `asyncio.run` 을 부르거나
import 없이 `asyncio` 를 써서 실패했다. 런타임이 두 관용구를 다 받아들이면 그 실패 유형이 사라진다.
기각한 대안: 설명 문구만 강하게 — 모델과 다투는 것이지 실패 유형을 없애지 않는다. `asyncio.run` 을 현재 루프 안에서 돌리는 shim — 프로그램
이름공간의 표준 모듈을 바꾸고(놀랍다) nest_asyncio 식 재진입이 필요해 취약하다.

**전역과 도구 이름.** 런타임의 전역은 `ToolError`, `call_tool`, `asyncio`, `json` 이다. 이 이름과 같은 도구, 키워드, `__` 로 시작하는
이름의 도구는 함수로 묶이지 않고 `call_tool("name", args)` 로만 부를 수 있다. 설명이 같은 규칙으로 렌더해야 하므로 이 목록은
`ToolApiRenderer.PYTHON_RESERVED` 와 짝이다. 빌트인 이름(`print`, `len`)의 도구는 함수로 묶여 빌트인을 가린다.

**로그에는 프로그램 자신의 프레임만.** 로그는 모델이 `[logs]` 로 읽으므로, 런타임은 잡히지 않은 예외를 **프로그램 자신의 프레임만**
남겨 찍는다 — `<program>` 프레임과 그 코드 줄(소스를 `linecache` 에 등록한다), 그리고 예외 줄. 예외 사슬(`__cause__`·`__context__`)도
같은 규칙으로 따라간다. `<program>` 프레임이 하나도 남지 않으면(프로그램이 await 한 도구 함수 안의 오류 등) 예외 줄만 찍는다. 런타임 자신의
프레임과 실행 디렉터리의 호스트 경로, 인터프리터의 설치 경로는 싣지 않는다. 같은 규칙이 다섯 출력 자리에 다 걸린다: 메인 스레드의
예외, `threading.excepthook`, `sys.unraisablehook`, `asyncio` 로거("Task exception was never retrieved"), `warnings.showwarning`(위치는
`<program>` 일 때만). 도구 함수와 `call_tool` 의 코드 객체는 파일 이름을 `<runtime>` 으로 바꿔, 태스크의 repr 이 정의 위치로 런타임
파일 경로를 싣지 않게 한다. 프로그램이 일부러 stderr 에 쓴 것은 프로그램의 데이터라 손대지 않는다.

이 규칙을 런타임에 두는 이유와 호스트 쪽 경로 정리를 하지 않는 이유는 PTC 결정 25 다 — `[logs]` 는 임의의 프로그램 stderr 라 호스트 쪽
정규식이 데이터와 런타임 프레임을 가르지 못한다. 트레이스백을 통째로 버리지도 않는다 — `<program>` 프레임의 줄 번호와 코드 줄이 모델이
프로그램을 고치는 데 필요한 것이다.

---

## 6. 프로토콜

**원칙: 런타임과 모델 코드는 같은 프로세스다.** 모델 코드는 통로 fd 에 무엇이든 쓸 수 있고, 공존 프로세스는 스풀 파일에 덧붙일 수
있다. 그래서 아래의 모든 줄 규칙은 **호스트가 다시 강제한다.** 런타임 쪽 규칙은 정상 경로를 맞추기 위한 것일 뿐이다.

**통로는 공개다.** 기본 제공자의 execd 는 명령의 stdout 을 파이프가 아니라 샌드박스 안의 스풀 파일로 받아 100 ms 마다 읽어 보낸다.
위치와 수명은 execd 판본마다 다르다 — `release-1.1.0` 이상은 0700 디렉터리 `$TMPDIR/opensandbox-execd/` 에 두고 실행 뒤 스스로 지우며,
`docker/execd/v1.1.0` 은 `$TMPDIR` 바로 아래에 두어 실행 뒤에도 남는다(그때는 제공자가 지운다 — [실행 환경](execution-environment.md)
§14). 어느 쪽이든 그 디렉터리의 소유자는 execd 의 uid 이고 그것이 모델 명령의 uid 와 같으므로, **실행 중에는** 같은 uid 프로세스가 그
파일을 읽고 덧붙일 수 있다. 그래서 통로에는 비밀을 싣지 않고, 모든 줄을 인증한다.

```
 python runtime (sandbox)                              host (JVM)
 ─────────────────────────────────────────────        ──────────────────────────────────────
 K, reply_dir <- RunDirectory (then deleted)            K generated here, sent as a secret file
 await Grep({...})
 line = "CALL 1 {json}"
 write(ch, line + " " + hex(HMAC(K, line)) + "\n") ──▶  verify MAC, require seq == last + 1
                                                         enqueue (listener never blocks)
 poll reply_dir/r/1 (5ms x2 .. 100ms,                     bridge.callAsync -> gates -> result
                     until remaining deadline)           file = hex(HMAC(K, "R" 1 0x00 payload)) "\n" payload
                                         ◀─ runtimeFS ─ writeNew r/1  (exists -> violation)
 open O_NOFOLLOW, regular file only, size-capped read
 verify HMAC on raw bytes; parse; delete
 return text / raise ToolError
 ...
 "OUT 7 <base64>"  + mac  x n            ─ stream ─▶  verify, append (decoded bytes capped)
 "ERR 9 <base64>"  + mac  x n            ─ stream ─▶  stderr tail for logs
 "DONE 10 {json}" + mac; exit            ─ stream ─▶  result complete by status
```

| 규칙 | 내용 |
|---|---|
| 줄 형식 | `<TYPE> <seq> <payload> <hex(HMAC-SHA256(K, "<TYPE> <seq> <payload>"))>`. TYPE 은 `CALL` · `OUT` · `ERR` · `DONE`. 모든 줄이 **하나의** seq 를 공유하며 1 부터 1 씩 증가한다 |
| 페이로드 | `CALL` 과 `DONE` 은 JSON(`json.dumps(ensure_ascii=True)`), `OUT`·`ERR` 는 base64 라 모든 페이로드가 개행 없는 ASCII 다(execd 는 `\n` 과 `\r` 을 모두 줄바꿈으로 다룬다). `DONE` 은 `{"status", "error"}` 이고 `status` 는 `completed` · `error` · `output_limit` · `violation` 이다 — 호스트가 완료·스크립트 오류·출력 상한을 구분해야 한다 |
| 검증 | 호스트는 MAC 이 맞고 `seq == last + 1` 인 줄만 받는다. MAC 불일치, 중복·역행·건너뛴 seq, 모르는 TYPE, `DONE` 뒤의 줄은 **프로토콜 위반**이다. 런타임이 seq 를 락 아래에서 단조 증가시키며 한 줄씩 쓰므로, 이 규칙에 어긋나는 줄은 두 번째 작성자가 있다는 증거다 |
| 줄 길이 | 접두어와 MAC 을 포함한 **UTF-8 바이트**로 64 KiB 미만. 셸의 줄 전달(`StreamLines`)이 64 KiB 에서 줄을 자르므로, 그보다 긴 줄은 호스트에 두 조각으로 도착하고 어느 조각도 MAC 검증을 통과하지 못해 위반이 된다. 인자가 이 크기를 넘으면 런타임이 "argument too large; write it to a file and pass the path" 로 오류를 낸다. 제공자는 훨씬 긴 한 줄(기본 제공자는 256 KiB)에서 명령을 끝내고 `killCause` 에 `LINE_LIMIT_EXCEEDED` 를 싣는다. 셸 엔진은 그것을 `PROTOCOL_VIOLATION` 으로 분류한다 — 통로를 넘치게 한 것과 실패한 명령을 가르는 근거가 그 원인 필드다 |
| 응답 파일 | `hex(HMAC-SHA256(K, "R" ‖ seq ‖ 0x00 ‖ payload))` + `\n` + payload 원본 바이트. payload 는 `{"text":..., "is_error":..., "retryable":...}`. 런타임은 원본 바이트로 검증한 **뒤에** 파싱한다. 크기 상한 1 MiB (넘으면 잘라서 표시) |
| 응답 쓰기 | `RuntimeFileSystem.writeNew(path, bytes)` 한 번. 대상이 이미 있으면 누군가 선점한 것이다. 실패의 처리는 셸 결정 9 |
| 응답 읽기 | 런타임은 `O_NOFOLLOW` 로 열고 regular file 인지, 크기가 상한 이하인지 확인한 뒤 읽는다. 검증에 실패하면 `DONE{"status":"violation"}` 으로 알리고 끝난다. 호스트는 그것도 `PROTOCOL_VIOLATION` 으로 다룬다 |
| 결과 | 런타임이 끝에 stdout 캡처를 `OUT` 줄들로, stderr 캡처의 꼬리(4,000자 분량)를 `ERR` 줄들로 — 둘 다 원본 32 KiB 단위로, 그래서 한 줄이 64 KiB 를 넘지 않는다 — 보내고 `DONE` 을 보낸다. 출력 상한은 **디코딩 후** 바이트로 센다. 호스트가 `ERR` 바이트를 모으고 디코딩하는 규칙은 §9 |
| 리스너 | 셸 스레드(샌드박스의 SSE 스레드) 위에서 돈다. 파싱·검증과 큐 삽입만 하고 블록하지 않는다. 큐는 상한이 있다. 위반은 리스너가 던지는 방식이 아니라 브리지 상태를 바꾸는 방식으로 처리한다 — `StreamLines` 는 리스너 예외를 삼키고 줄을 버리기 때문이다 |
| 다이제스트 | `RunDirectory` 의 다이제스트 검증 실패도 `PROTOCOL_VIOLATION` 이다 — 런타임 파일을 검증과 실행 사이에 바꾼 두 번째 작성자의 신호다(§13.1 R5) |
| 종료 | `DONE` 없이 0 이 아닌 종료면 `SCRIPT_ERROR` 와 받은 `ERR` 꼬리. 받은 것이 없으면 셸 자신의 stderr 꼬리를 쓴다 — 호스트 로그와 모델에게 각각 무엇을 싣는지는 [PTC 문서](programmatic-tool-calling.md) 의 "결과와 관측" 절이 정한다 |
| 위반 처리 | 셸 결정 7. 위반 전에 이미 디스패치된 호출은 기록에서 "unattributed" 로 표시한다 — 브리지가 기록의 모든 중첩 호출에 `unattributed: true` 를 붙인다(`ToolCallBridge.markUnattributed`, 기록은 브리지가 든다) |

---

## 7. 프로세스 구조

셸이 명령을 끝내는 방식은 둘이다 — 제공자는 명령의 프로세스 그룹을 죽이고, `LocalShell` 은 프로세스 트리를 훑어 죽인다. 런타임과
프로그램의 자식은 둘 어느 쪽에서도 남지 않아야 한다. 한편 런타임이 스스로 실행을 끝낼 때(출력 상한, 위반)는 셸 래퍼가 살아 종료 상태와
실행 디렉터리 정리를 마무리해야 한다. 이 둘을 함께 지키는 구조가 셸 결정 10 이다. 코드 주석은 이 보장 — 런타임이 셸의 종료를 벗어나지
않는다 — 을 Q-C4 라 부른다.

```
 shell's process group (the one the provider kills)        runtime's own group
 ───────────────────────────────────────────────────      ──────────────────────────────────────────
 wrapper (bash -c ...)                                     runtime  (child of the anchor; leads the group)
   └─ python3 -I -u aimon_ptc.py   == ANCHOR  ──fork──▶       reads key, runs main.py, channel on its own fd
        holds write end of pipe P                              ├─ WATCHDOG (double-forked before key/program;
        reads no secret, runs no program                       │    holds only P's read end; on EOF:
        waits for the runtime, then SIGKILLs                   │    killpg(runtime group, SIGKILL))
        the runtime's group, exits with its status             └─ program's subprocesses (inherit the group)
```

구조가 지키는 제약은 둘이다. 제공자에게 exec 프로세스 그룹 종료 이상을 기대하지 않는다. 그리고 키는 그것이 필요 없는 프로세스가
갖지 않는다 — 앵커는 키·`reply_dir`·`config.json`·`main.py` 를 읽지 않고, 감시자는 키를 읽기 전에 fork 된다. 앵커와 감시자는 모델 코드를
돌리지 않으므로 GIL 논증이 그 둘에는 걸리지 않는다.

시작 단계:

1. **fork.** 부모(앵커)는 셸의 그룹에 남아 파이프의 쓰기 끝을 쥔다(PEP 446 로 상속되지 않아 `exec` 된 프로세스는 받지 않는다). 자식은
   `setpgid(0, 0)` 으로 자기 그룹을 만들고 런타임이 된다. 앵커도 `setpgid(child, child)` 를 불러 경합을 닫고(`OSError` 무시), 바로 뒤
   `getpgid(child) == child` 로 자식이 그룹을 이끄는지 확인해 둔다. 런타임은 자기가 그룹 리더인지를 자기 호출이 던졌는지가 아니라 결과
   (`getpgrp() == getpid()`)로 정한다 — 앵커의 호출이 먼저 성공했을 수 있다.
2. **감시자.** 키를 읽기 전에 런타임은 중간 프로세스를 fork 하고, 그것이 감시자를 fork 한 뒤 끝난다. 런타임은 중간 프로세스를 거둔다.
   감시자는 런타임의 그룹에 남고 fd 0–2 를 `/dev/null` 로 돌리며 파이프의 읽기 끝 말고는 모두 닫는다. 앵커가 살아 있는 동안에는 EOF 가 오지
   않는다 — 앵커는 쓰기 끝을 끝날 때까지 쥐고, 죽임을 당하지 않는 한 런타임이 끝난 뒤에야 끝난다. 앵커가 죽으면(셸의 종료가 명령에 닿으면) 커널이 쓰기 끝을 닫고, 감시자가 런타임의 그룹 —
   프로그램의 자식들과 자기 자신 포함 — 을 SIGKILL 한다. 프로그램이 무엇을 하든, GIL 을 쥔 내장 호출 중이어도 스케줄링 한 번 안에 일어난다.
3. `prctl(PR_SET_DUMPABLE, 0)` (Linux, 실패해도 계속) — 같은 uid 의 비특권 프로세스가 `/proc/<pid>/fd`·`environ`·`mem` 을 열지 못하게
   한다. 경계가 아니라 비용 상승이다(§13).
4. `key`·`reply_dir` 을 읽고 지운다. 오래된 실행 디렉터리를 치우는 스윕 스레드를 띄운다(§8).
5. 원래 stdout(실행의 stdout = 통로)을 런타임 전용 fd 로 옮기고(CLOEXEC), fd 1·2 를 캡처 파일로 돌린다.
6. 캡처 파일 크기를 100 ms 마다 보는 감시 스레드를 띄운다(§12).

**끝.** 런타임이 끝나면 — 어떻게 끝났든 — 앵커가 런타임의 그룹을 SIGKILL 하고(감시자와 프로그램이 남긴 프로세스), 런타임의 종료 상태
(신호로 끝났으면 `128 + 신호`)로 끝난다. 런타임이 스스로 끝낼 때는 `DONE` 을 먼저 보내고 **자기** 그룹만 끝내므로 앵커와 셸 래퍼는 살아
결과를 마무리한다.

**두 종료 방식.** 그룹 종료는 앵커에 닿고, 파이프 EOF 로 감시자가 나머지를 끝낸다. 트리 종료는 앵커·런타임·프로그램의 자식에 직접
닿는다. 감시자는 두 번 fork 되어 init 으로 재부모화되었으므로 트리 종료가 직접 닿지 않지만, 앵커의 죽음이 파이프를 닫아 감시자가 자기
그룹을 끝낸다. 트리 종료만으로는 그룹을 떠난 런타임이 드러나지 않으므로, 코어는 그룹만 죽이는 셸 위에서도 이 보장을 시험한다(§15).

**그룹 id 재사용.** POSIX 는 그 id 의 프로세스 그룹이 있는 동안 pid 를 재사용하지 않는다. `os.waitid` 가 있으면(Linux, 샌드박스) 앵커는
`waitid(P_PID, pid, WEXITED | WNOWAIT)` 로 기다린 뒤 `killpg` 하고 거둔다 — 거두지 않은 좀비가 id 를 붙잡아 다른 그룹에 닿지 않는다.
`os.waitid` 가 없으면(macOS CPython) 먼저 거두고 `killpg` 한다. 정상 완료라면 감시자가 아직 그룹에 살아 있어 id 가 남아 있다. 런타임이
SIGKILL 로 죽었다면 — 스스로 그룹을 끝냈거나, 바깥의 그룹·트리 종료가 그룹의 다른 구성원에도 닿았다 — 쓸어 낼 것이 없으므로 앵커는 거둔 뒤의
`killpg` 를 건너뛴다. 이미 풀렸을 수 있는 id 에 신호를 보내지 않기 위한 규칙이다.

실패의 처리:

| 경우 | 동작 |
|---|---|
| 첫 fork(앵커/런타임 분리) 실패 | `setpgid` 없이 한 프로세스로 돈다. 셸의 그룹에 남으므로 셸의 종료는 닿지만, 스스로 끝낼 때는 이 프로세스만 끝내므로 자식이 남을 수 있다. 메모는 리다이렉트 뒤 프로그램 로그(`ERR` 꼬리)에 쓴다 |
| 런타임의 `setpgid` 실패 | 그룹 리더가 아니므로 감시자가 없다. 런타임과 자식이 셸의 그룹에 남아 셸의 종료가 모두에 직접 닿는다. 스스로 끝낼 때는 래퍼를 죽이지 않으려고 자기만 끝낸다. 앵커는 fork 직후의 확인 결과로 그룹 스윕을 건너뛴다 |
| 감시자 fork 실패 | 런타임은 **프로그램을 돌리지 않는다.** 통로가 준비될 때까지의 준비(키·`reply_dir` 읽고 지우기, 통로 옮기기, fd 1·2 돌리기)는 마치고 `DONE{"status":"error"}` 로 원인(두 번째 fork 실패면 중간 프로세스의 종료 코드가 나른 errno)을 알린 뒤 끝난다. 호스트는 `SCRIPT_ERROR` 로 분류한다. 감시자 없이 돌면 GIL 을 쥔 코드에서 셸의 종료가 다시 닿지 않고, 두 번째 fork 를 거절하는 pid 한도는 운영자가 봐야 하는 일이다. 통로가 생기기 전에 끝나면 호스트는 "끝내지 못한 런타임" 만 본다 |
| 감시자가 `read` 에 닿기 전에 앵커가 죽음 | 파이프의 EOF 는 남아 있으므로 첫 `read` 가 곧 EOF 를 받고 그룹을 끝낸다. 셸 호출은 이미 끝났으므로 맞는 동작이다 |
| 프로그램이 감시자를 죽임 | 같은 uid 라 경계가 아니다(§13). 셸 종료 때의 정리만 잃고, 앵커가 살아 있으면 끝의 그룹 스윕은 돈다 |
| 프로그램의 자식이 `setsid`·`setpgid` 로 그룹을 떠남 | 닿지 않는다. best-effort 다 |

---

## 8. 정리

**응답 관문 닫기와 드레인.** 실행이 끝나면(성공·실패·취소 모두) 엔진은 먼저 실행의 응답 쓰기 관문을 닫고 — 이미 시작한 쓰기는 끝날
때까지(상한 2 초) 기다린다 — 그 **뒤에** `.aimon-ptc/<run>/` 을 지운다. 지키는 불변식은 "실행 디렉터리를 지운 뒤에는 샌드박스에 아무것도
쓰지 않는다" 이다. 샌드박스에 쓰는 것은 실행의 응답 관문 하나이므로, 그 관문을 삭제 전에 닫으면 충분하다.

엔진은 받은 브리지를 닫지 않는다. 브리지는 `ExecuteCode` 가 만들고 소유하며, 엔진이 돌아온 뒤 `CLOSED` 로 둔다 — 중첩 호출을 남은
벽시계만큼 기다리고 아직 도는 도구 이름을 관찰에 싣는 것도 그 소유자의 일이다([PTC 문서](programmatic-tool-calling.md) 의
"한도·취소·예산" 절). 응답 관문과 브리지 사이에 끝난 중첩 호출의 결과는 실행이 이미 닫혀 있으므로 응답 파일로 쓰이지 않는다.

기다리는 것은 진행 중인 쓰기마다 **시도 한 번**이고, 그것들은 나란히 돈다 — 재시도와 그 사이의 대기는 관문이 닫힌 뒤 시작하지 않는다.
그래서 상한은 가장 느린 백엔드에서의 응답 쓰기 한 번에 넉넉한 값이고, 그 값을 넘긴 쓰기는 느린 것이 아니라 멈춘 것이다. 비용이 비대칭이라
2 초다: 상한을 넘기면 WARN 하나와 지워질 실행 디렉터리의 파일 하나(다음 스윕이 지운다)이고, 너무 길면 멈춘 샌드박스에서 모든
`ExecuteCode` 결과가 그만큼 늦는다. 상한은 로컬과 모사한 원격 지연(50 ms · 250 ms · p99 ≈ 1 s 꼬리)에서 잰 값으로 정했다 — 닫힐 때의 대기는
그 계열에서 가장 느린 쓰기 한 번을 넘지 않았고, 2 초는 250 ms 원격 쓰기의 8배 이상, 꼬리 p99 의 약 2배다. 실측은
[TC-20](../../backlog/tool-contract-open-items.md) 의 닫힘 기록에 있다. 실제 원격 샌드박스의 쓰기 지연은 이 저장소에서
잴 수 없으므로, 운영 중에 보이는 드레인 초과 WARN 이 다시 볼 계기다. 기각한 대안: 설정 가능한 값 — 자릿수마다 맞는 값이
하나뿐인 정리 대기에 새 설정면이 생긴다. `maxWallClock` 에서 유도 — 무관한 양이다.

**멈춘 뒤에 도착한 줄.** 실행이 멈추는 중이면 — 엔진이 스스로 멈췄거나(위반, 출력 상한, 응답 실패), 실행이 취소되었거나, 벽시계가 다
되었으면 — 그 뒤에 도착한 `CALL` 줄은 MAC·seq 만 검증하고 브리지에 넘기지 않으며 응답도 쓰지 않는다. 위반은 여전히 잡힌다. `OUT`·`ERR`·
`DONE` 은 그대로 처리해 멈추기 전의 출력을 보존한다. 런타임이 죽는 것은 비동기다 — 스풀에 이미 든 줄이 멈춘 뒤에도 도착하고, 그것이 도구를
돌리면 호스트에서 "멈춤" 이 멈춤이 아니다. 취소 리스너는 셸 취소보다 먼저 멈춤 표시를 세운다.

**오래된 실행 디렉터리의 스윕.** 이 디렉터리를 치우는 다른 스윕은 없으므로, 실행마다 런타임이 시작할 때 **응답 디렉터리의 부모**
`.aimon-ptc/` 에서 그 실행의 설정이 정한 나이 `max(2 × maxWallClock, 20 분)` 보다 오래된 항목을 지운다. 실행의 벽시계는 `maxWallClock` 을
넘지 않으므로 같은 설정의 살아 있는 실행은 그만큼 오래되지 않는다. 고정된 나이는 `maxWallClock` 이 그보다 긴 살아 있는 실행을 지운다.
20 분 바닥은 작게 설정한 한도가, 다른 실행이 써 두고 느린 샌드박스에서 아직 시작하지 않은 실행 디렉터리를 지우지 않게 한다.

- 스윕 루트는 `reply_dir` 에서 읽은 값의 부모뿐이다. 실행 디렉터리(`RunDirectory`)나 작업 디렉터리에서 얻지 않는다 — 실행 디렉터리의
  부모는 시스템 임시 디렉터리일 수 있다.
- 그 부모의 이름이 정확히 `.aimon-ptc` 이고, 링크가 아닌 디렉터리이고, 거기에 자기 항목이 있을 때만 돈다. 하나라도 어긋나면 아무것도
  지우지 않는다. `config.json` 에 나이가 없어도 돌지 않는다.
- 자기 항목과 `probe-*` 는 건너뛴다. 프로브 파일은 탐침의 `writeNew` 와 `test -f` 사이에만 살고, 거기서 지우면 탐침이 "파일이 보이지
  않음" 이라는 확정된 답(셸 결정 8)을 남긴다.
- 링크는 따라가지 않고 링크 자체를 지운다. 디렉터리는 링크를 따라가지 않는 트리 삭제로 지운다. 오류는 무시한다 — 정리 작업이다.

스윕이 탐침이 아니라 런타임에 있는 이유: `RuntimeFileSystem` 에는 목록 연산이 없어 호스트가 아니라 샌드박스 안에서 지워야 하고, 탐침
SPI 는 실행의 한도를 모르므로 나이를 그 실행 자신의 설정에서 얻으려면 런타임이어야 한다. 그러면 환경 객체마다 호스트
상태가 늘지 않고 셸 exec 도 늘지 않는다. 기각한 대안: 탐침에 한도를 넘김 — SPI 서명이 바뀐다. 엔진이 본 가장 큰 벽시계를
기억 — 새 프로세스의 첫 탐침은 여전히 기본값을 쓴다. 호스트가 `execute` 에서 스윕 — 환경마다 셸 exec 하나와 새 상태가
는다. heartbeat(런타임이 자기 디렉터리를 주기적으로 갱신하고 나이를 상수로) — 한도 의존은 사라지지만, 멈춘 갱신이 살아
있는 실행을 지우는 자기 실패 모드를 들인다. 남는 한계: `maxWallClock` 이 다르고 10 분을 넘는 두 프로세스(다른 설정의
노드)가 한 샌드박스를 나눠 쓰면 짧은 쪽이 긴 쪽의 실행을 지울 수
있다([TC-18](../../backlog/tool-contract-open-items.md)).

**스윕을 기다리는 자리.** 스윕은 프로그램 **전에** 시작해 프로그램과 겹치므로 대개 지연을 더하지 않는다. 런타임은 `DONE` 을 보내기 전에
스윕 스레드를 기다린다(최대 2 초) — `DONE` 뒤의 `os._exit` 가 짧은 프로그램의 스윕을 끊지 않게 한다. 기다리는 것은 실행이 아직 끝나지
않았고 부르는 쪽이 스윕 스레드 자신이 아닐 때뿐이다. 기다리지 않는 자리가 둘 있다: 출력 상한(§12)과 프로토콜 위반. 그 둘에서는 기다리는
동안에도 프로그램이 돌며 계속 쓰거나 벽시계를 넘겨 종료될 수 있으므로, 즉시 멈추는 것이 스윕보다 중요하다. 거기서, 또는 바깥의 종료로
끊긴 스윕은 다음 실행이 잇는다. 상한 2 초는 병적인 `.aimon-ptc`(거대한 디렉터리, 느린 파일 시스템)가 결과를 그 이상 늦추지 않게 한다.
기각한 대안: 프로그램 전의 동기 스윕 — 매 실행에 스윕 전체의 지연이 붙는다. 기다리는 상한을 낮춤 — 기다리는 것이 옳은 경로까지 짧아진다.

`config.json` 의 테스트 전용 키(`sweep_trace`, `sweep_test_delay_seconds`)는 런타임을 직접 돌리는 테스트만 쓴다. `config.json` 은 호스트가
쓰고 다이제스트로 검증되므로 모델 프로그램이 이 키를 넣을 수 없고, 엔진의 writer 는 이 키를 내보내지 않는다. 환경 변수로 받지 않는 것은
`LocalShell` 이 호스트 환경을 넘기므로 엔진 밖에서 조종할 수 있기 때문이다. 스윕 결과를 `DONE` 페이로드에 싣지 않는 것은 테스트 관심사로
프로토콜을 바꾸는 일이기 때문이고, stderr 에 쓰지 않는 것은 그것이 모델이 보는 `[logs]` 로 가기 때문이다.

**프로세스 보장.** 프로세스 구조(§7)가 정리에 주는 것은 둘이다.

- **셸의 종료는 런타임의 그룹 전체에 닿는다.** 셸이 명령의 프로세스 그룹을 죽이든(제공자) 트리를 훑어 죽이든(`LocalShell`), 앵커가
  죽으면 감시자가 런타임과 그 자식들을 죽인다.
- **실행이 끝나면 앵커가 런타임의 그룹을 죽인다.** 정상 완료도 포함한다 — 프로그램이 띄우고 기다리지 않은 백그라운드 프로세스는
  `ExecuteCode` 보다 오래 살지 않는다. 스크립트의 모든 태스크가 끝에서 멈춘다는 규칙([PTC 문서](programmatic-tool-calling.md) 의
  "한도·취소·예산" 절)과 같은 뜻이고, 남은 프로세스가 관찰이 끝난 뒤 작업 공간에 쓸 수 있기 때문이다. 오래 살 프로세스는 `Bash` 의
  `run_in_background` 로 띄운다.

남는 것은 best-effort 다: 프로그램의 자식이 `setsid`·`setpgid` 로 그룹을 떠나면 닿지 않는다. 같은 uid 의 프로그램이 감시자를 죽이는
것도 막지 못한다 — 경계가 아니다(§13). 그래도 앵커가 살아 있으면 끝의 그룹 스윕은 돈다.

---

## 9. 로그 버퍼

호스트는 `ERR` 줄들의 디코딩한 **바이트**를 앞에서 잘라 내는 버퍼에 모으고, 다 모은 뒤 한 번 디코딩해 마지막 `maxLogChars` 자를 남긴다.
그래서 두 `ERR` 줄에 걸쳐 갈라진 다중 바이트 문자도 바르게 디코딩된다.

- **상한.** `4 × maxLogChars + 4` 바이트이고 가장 큰 배열 크기로 클램프한다. 출력 상한으로 클램프하지 않는다 — 출력 상한이
  `4 × maxLogChars` 바이트보다 작으면 로그가 `maxLogChars` 아래로 잘린다. 큰 `maxLogChars` 가 산술을 넘치게 하지 않도록 곱은 `long` 으로
  센다.
- **선형.** 버퍼는 마지막 `capacity` 바이트만 쥐는 링 버퍼(`ByteTail`)다. 8 KiB 에서 `capacity` 까지 배로 늘고 첫 wrap 뒤에는 다시
  할당하지 않아, 덧붙이기는 분할상환 선형이고 큰 상한을 미리 잡지 않는다. 한 번에 상한 이상이 오면 그 끝만 남긴다.
  기각한 대안: 상한의 두 배를 넘으면 자르는 `ByteArrayOutputStream` — 선형이지만 상한의 두 배를 쥔다. 청크 `Deque` — 청크마다 잘라야 하고
  경계 사례가 많다.
- **UTF-8 경계.** 앞에서 잘라 남은 UTF-8 연속 바이트를 건너뛰고, 끝의 불완전한 시퀀스는 버린다(`Utf8Cut`). 서로게이트 쌍을 가르지 않는다.
  같은 규칙이 stdout 에도 걸린다 — 바이트 상한에서 자른 자리가 문자 가운데여도 U+FFFD 가 생기지 않는다. 규칙은 디코딩 시점에 버퍼 전체에
  걸리므로 누가 어디서 잘랐는지 알 필요가 없다. 프로그램이 끝에 정말로 잘못된 UTF-8 을 쓰면 최대 3 바이트를 잃는다 — 관찰에는 받아들일 만한
  손실이다. 런타임도 stderr 꼬리를 읽을 때 앞의 연속 바이트를 버린다.

---

## 10. 지연 시간

호출 하나의 비용:
- 요청 줄 전달: 기본 제공자의 execd 가 스풀을 100 ms 주기로 읽으므로 평균 약 50 ms, 최대 약 100 ms
- 응답 쓰기: 기본 제공자에서 업로드 한 번 + 링크를 위한 명령 한 번 (HTTP 두 번과 프로세스 하나)
- 런타임의 폴링

병렬 호출은 이 비용을 나눠 갖지만, **순차 호출 20개는 수 초**가 된다. 순차 패턴에서는 PTC 가 LLM 왕복보다 크게 싸지 않을 수 있어,
설명 지침이 병렬을 권하고 [PTC 문서](programmatic-tool-calling.md) 의 "평가" 절에서 잰다.

---

## 11. 이미지 계약

셸 엔진은 `python3` 3.8 이상을 요구한다. 서술자가 `runtimes()` 에 `python3` 을 선언한 샌드박스에서만 제안되고, 선언하지 않은 샌드박스에서
`auto` 는 `ExecuteCode` 를 내지 않고 그 이유를 운영자에게 알린다. 선언했는데 없거나 오래된 판본이면 탐침이 확정된 답으로 잡는다(§3).
선언이 이미지와 맞아야 한다는 제공자 의무는 [실행 환경](execution-environment.md) §14 에 있다. 기본 제공자의 이미지 계약은 Python 을
필수로 두지 않으므로(필수는 `bash`, coreutils, `flock`, `git`, `rg`) `python3` 은 선택 항목이다.

---

## 12. 실행 상한

런타임의 감시 스레드가 stdout·stderr 캡처 파일의 합계를 100 ms 마다 보고, 상한(4 MiB)을 넘으면 실행을 끝낸다. 모델 코드는 fd 1·2 에 직접
쓸 수 있어 쓰기 래퍼로는 막을 수 없기 때문이다.

끝내는 순서: 상한까지의 출력, `ERR` 꼬리, `DONE{"status":"output_limit"}` 을 **먼저** 보내고 — 스윕을 기다리지 않는다(§8) — 런타임의
프로세스 그룹을 끝낸다. 그 그룹에는 런타임 자신도 있어 그 뒤에는 보낼 이가 없고, 보내지 않으면 호스트는 `DONE` 없는 종료를 `SCRIPT_ERROR`
로 읽는다. 끝내는 그룹은 셸의 그룹이 아니라 런타임의 그룹이므로 앵커와 셸 래퍼는 살아 결과를 마무리한다(§7). 호스트는 받은 `OUT` 의 디코딩
바이트로 백스톱을 건다.

---

## 13. 같은 uid 의 한계와 도구 범위

### 13.1 무엇이 남는가

지금 배치에서는 모델의 명령과 execd 가 같은 uid 로 돈다(Docker 기본은 root, 하드닝한 Kubernetes 템플릿은 1000). 그래서 같은 샌드박스의
악성 프로세스는 PTC 와 무관하게 이미 샌드박스 안의 모든 것에 닿는다. **같은 uid 경계의 부재는 PTC 가 만든 것이 아니다. PTC 가 더하는
것은 그 부재 위에서 호스트 도구에 닿는 경로다.**

능동적으로 PTC 를 겨냥하는 공존 프로세스는 키가 업로드되어 런타임이 읽고 지우기까지의 창(실행 시작 직후의 짧은 구간)에 키를 읽거나,
런타임 파일을 검증과 실행 사이에 바꾸거나, dumpable 이 꺼지기 전의 짧은 창에서 `/proc` 로 닿을 수 있다. HMAC·연속 seq·
`PR_SET_DUMPABLE`·비밀 파일 표지·무작위 이름은 **비용을 올리되 막지 못한다.**

| # | 잔여 위험 | 무게 |
|---|---|---|
| R1 | 호스트 도구 대신 부르기 — 동결된 집합 안의 도구를 임의 인자로. 관문과 코드 경로 규칙은 그대로 지난다 | **실질적인 권한 확대.** PTC 가 없으면 샌드박스 프로세스는 호스트 도구에 닿지 못한다. 도구 범위가 묶는 대상 |
| R2 | 호스트 도구 결과 읽기 — 응답 파일로 샌드박스에 들어온 결과 | 허용된 egress 로 내보낼 수 있다. 도구 범위가 결과의 출처를 묶는다 |
| R3 | 가짜 결과 넣기 — 코드에 위조된 도구 결과 | 작업 파일을 조작하는 것과 같은 무게다. 모델은 이미 작업 파일을 믿지 않는다 |
| R4 | 수동 노출 — 스풀의 요청 인자와 스크립트 출력. 겨냥할 필요가 없다 | 실행 중에는 남는다. 실행 뒤에는 스풀을 지우는 제공자 의무([실행 환경](execution-environment.md) §14)가 묶는다 |
| R5 | 런타임 바꿔치기 — 검증 뒤 교체로 런타임 전체(키 포함)를 쥔다 | R1–R4 를 모두 낳는다. `RunDirectory` 자체가 "좁히기이지 권한 경계가 아니다"(기본 제공자 `SandboxShell` 의 문서). 다이제스트 검증 실패는 위반이다(§6) |
| R6 | 감사 오귀속·상한 소모 — 탐지 전에 디스패치된 주입 호출이 모델의 `ExecuteCode` 호출로 기록되고 상한을 먹는다 | 연속 seq 위반으로 첫 주입에서 실행이 끝나고 "unattributed" 로 표시된다. MAC 을 맞춘 주입은 탐지되지 않는다 |
| R7 | 실행 방해 — 응답 선점, 통로 오염으로 실행을 끝내게 만들기 | DoS. 탐지되어 `PROTOCOL_VIOLATION` 으로 보인다 |

### 13.2 도구 범위 — `shell-engine-tool-scope`

셸 엔진이 전용 uid 모드 없이 돌 때, 코드에 여는 도구를 **데이터 도달 범위**로 묶는다. [PTC 문서](programmatic-tool-calling.md) 의
"호출 가능 집합" 절이 정한 계산의 마지막 단계다. 어느 엔진에 이 범위가 걸리는지는 엔진 SPI(`CodeExecutionEngine.isToolScopeBound()`)가
말한다.

| 값 | 호출 가능 집합에 남는 도구 | R1·R2 |
|---|---|---|
| `environment` (기본) | `dataReach = ENVIRONMENT` 만 | 공존 프로세스가 대신 부를 수 있는 것이 그 프로세스가 원래 닿던 것뿐이다. **샌드박스 프로세스가 이미 닿던 것 이상은 새지 않는다** |
| `host` | `ENVIRONMENT` + `HOST` | 호스트 메모리·지식·사내 시스템의 데이터가 샌드박스로 들어온다. 이를 막는 것은 샌드박스의 egress 정책뿐이다. 이 값을 쓰면 egress 기본 거부를 함께 둔다 |
| `unrestricted` | `programmatic-tools` 그대로 | 외부 요청 도구까지 대신 불린다. 시작 시 경고한다 |

- **애플리케이션 값이 상한이고 에이전트는 좁히기만 한다.** 넓히는 값은 무시하고 경고한다. 애플리케이션 값은 엔진이 아니라
  `ExecuteCode` 도구(`ExecuteCodeTool`/`ExecuteCodeToolProvider`)가 받는다 — `ServiceLoader` 의 엔진 팩토리는 인자가 없어 설정을 받을 수
  없다(한도와 같은 길). 키 이름과 계층별 위치는 PTC 문서의 "설정 표면" 절에 있다.
- **적용 시점은 제안 시점이다.** 범위 밖 도구는 그 실행의 호출 가능 집합에서 빠지고, 에이전트·환경마다 한 번 경고한다.
- 범위에 묶인 엔진의 실행마다 `ExecuteCode` span 에 실효 `ptc.tool_scope` 를 남긴다(PTC 문서의 "결과와 관측" 절).
- 운영 에이전트의 핵심 용도인 메트릭·로그 MCP 팬아웃은 `HOST` 도구이므로 `host` 가 필요하다. 그것은 운영자가 egress 정책과 함께 내리는
  판단이다.

### 13.3 해제 조건 — 전용 uid 모드

업스트림이 풀리면 이 한계를 경계로 바꾼다. 다음이 모두 성립해야 하고, 하나라도 빠지면 보장이 없다. 서술자가 이 모드를 선언하는 것은
제공자가 이 조건을 보장한다는 뜻이고, 그때 `shell-engine-tool-scope` 는 적용되지 않는다.

| 조건 | 이유 |
|---|---|
| ① 모델의 명령(`Bash` 와 그 자손)은 **비특권 작업 uid A** 로 돈다. root 가 아니고, uid B 로 전환할 setuid·sudo·capability 경로가 없으며, execd 의 API 에 닿지 못한다 | 전용 uid 모드에는 uid 를 바꿀 수 있는 root execd 가 필요한데, 지금의 OpenSandbox 에서는 그 API 가 에이전트 uid 에서 닿아 uid 0 명령까지 돌린다(`aimon-sandbox` 의 [`workspace-sandbox-hook-identity.md`](https://github.com/kangwoo/aimon-sandbox/blob/main/docs/design/workspace-sandbox-hook-identity.md) §5 Q1). 이것이 업스트림 블로커다 |
| ② PTC 런타임은 execd 가 **처음부터 uid B 로** 띄운다 | 런타임이 root 로 시작해 내려가려면 런타임을 띄우는 셸이 root 여야 하고, 그러면 같은 셸로 도는 모델 명령도 root 다 |
| ③ 응답 디렉터리는 uid B 소유 0700. 호스트는 files API 의 uid 경로(`/v1/filesystem/{uid}/{gid}/...`, execd `release-1.1.1` 이상)로 B 로서 쓴다 | A 는 디렉터리에 닿지 못하고, B 는 호스트가 쓴 파일을 읽고 지울 수 있어야 한다 |
| ④ `RunDirectory` 는 인라인 없이 B 로 업로드되어 B 소유이고, 비밀은 어떤 프로세스의 argv 로도 가지 않는다 | R5 와 키 노출을 막는다(훅 신원 설계의 "run-directory uploads as H" 와 같다). argv 는 다른 uid 도 `/proc` 로 읽는다 |
| ⑤ execd 의 출력 스풀은 A 가 읽거나 쓸 수 없다 (B 소유 0600 이거나 uid 별 `TMPDIR`) | R4 와 통로 주입을 막는다 |

그때 깨질 API: 셸 SPI 에 명령별 실행 주체(`ExecutionOptions.runAs(WORKLOAD | CODE_RUNTIME)`), 제공자 `ExecSpec` 의 uid, `aimon-sandbox`
의 "`/command` 에 uid 를 넘기지 않는다" 결정 변경. 훅 신원([EE-113](../../backlog/execution-environment-open-items.md))과 메커니즘이 같으므로
셸 SPI 의 실행 주체는 "훅 전용" 이 아니라 일반 실행 주체로 함께 설계한다.

---

## 14. 제공자에 요구하는 것

샌드박스 제공자가 이 엔진을 위해 지켜야 하는 것 — 호출만으로 프로비저닝하지 않는 `shell()`·`runtimeFileSystem()`, 서술자의
`isolation()=SANDBOXED` 와 런타임 능력, `RuntimeFileSystem` 구현, isolated 스트리밍과 물질화 전 줄 상한, `killCause`, 비밀 파일 표지 준수,
`.aimon-ptc/` 의 경로 규칙 `DENY`, 스풀 정리, 선언과 맞는 이미지 — 의 정본은 [실행 환경](execution-environment.md) §14 다. 이 문서는 각
요구가 엔진의 어느 결정에서 나오는지만 갖는다.

| 요구 | 엔진 쪽 이유 |
|---|---|
| 호출만으로 프로비저닝하지 않음 | 제안이 iteration 마다 정적 사실을 읽는다(§3) |
| `isolation()` · `runtimes()` 선언 | 정적 가용성 조건(§3, §11), 셸 결정 1 |
| `RuntimeFileSystem` — 원자적 `writeNew`, 링크를 따라가지 않는 `read` | 응답 통로(셸 결정 3), 선점 탐지(셸 결정 9) |
| isolated 스트리밍, 물질화 전 줄 상한과 `killCause` | 런타임의 실행 방식(§3), 줄 길이 규칙과 위반 분류(§6) |
| 비밀 파일을 인라인하지 않음 | 키의 배치(셸 결정 4) |
| `.aimon-ptc/` 를 파일 도구에 `DENY` | 응답 디렉터리를 모델 파일 도구에서 떼어 둠(§4). 무결성은 이것이 아니라 HMAC 에 기댄다 |
| 실행 뒤 스풀 정리 | 잔여 위험 R4 가 실행 뒤에 남지 않는다는 주장(§13.1) |

---

## 15. 강제

설계의 규칙 가운데 빌드가 지켜야 하는 것과, 그것을 지킬 장치에 대한 요구다. 테스트 목록이 아니다. 장치를 이루는 클래스는 §18 에 있다.

| 규칙 | 지킬 장치 |
|---|---|
| 셸 엔진도 PTC 문서의 엔진 계약을 지킨다 | 엔진 계약 스위트(`aimon-code-engine-testkit`). 코어는 `LocalShell` 위에서와 그룹만 죽이는 셸 위에서 돌린다. 샌드박스 제공자도 자기 환경 위에서 같은 스위트를 돌린다 — testkit 이 배포 대상인 이유다 |
| 통로의 줄 규칙과 응답 규칙은 호스트가 다시 강제하고, 어긋나면 `PROTOCOL_VIOLATION` 이다(§6, 셸 결정 2·3·7·9) | 호스트 쪽 프로토콜 계약 테스트. 정상 런타임이 아니라 **두 번째 작성자**를 흉내 내어 위조 MAC·중복·건너뛴 seq·모르는 TYPE·`DONE` 뒤의 줄·선점된 응답·줄 상한 종료를 일으켜야 한다 — 런타임 쪽 규칙은 정상 경로를 맞추기 위한 것일 뿐이라 정상 런타임으로는 호스트의 검증이 시험되지 않는다 |
| 키는 어떤 프로세스의 명령행에도 나타나지 않는다(셸 결정 4) | 코어 쪽: 명령이 상수이고 키가 `RunDirectory` 의 비밀 파일임을 확인하는 검사. 제공자 쪽 몫은 [실행 환경](execution-environment.md) §14 |
| 제안 시점에는 셸 명령이나 파일 쓰기를 하지 않고, `Bash` 를 제약 없이 쓸 수 없는 에이전트에는 셸 엔진 `ExecuteCode` 를 제안하지 않는다(§3) | 제안 경로의 계약 테스트 |
| 도구 범위는 애플리케이션 값이 상한이고 에이전트는 좁히기만 한다(§13.2, 셸 결정 5) | 호출 가능 집합 계산의 계약 테스트 |
| 셸의 종료(그룹 종료든 트리 종료든)와 실행의 끝은 런타임·감시자·앵커·프로그램의 자식을 하나도 남기지 않는다(§7, §8) | 그룹만 죽이는 셸 위의 프로세스 정리 검사 — 벽시계·취소(GIL 을 쥔 내장 호출 포함)·브리지 한도·출력 상한·정상 완료 뒤 모든 프로세스가 죽었고, 감시자가 프로그램의 자식이 아님을 확인한다 |
| 감시자 fork 실패 → 프로그램 미실행, `DONE{"status":"error"}`(§7) | 자동 장치 없음 — 두 번째·세 번째 fork 만 실패시키는 것을 이식 가능한 방법으로 일으킬 수 없다. 코드를 읽어 확인한다 |

전용 uid 모드의 보장(§13.3)은 그 모드가 생길 때 같은 방식으로 강제할 장치를 정한다.

---

## 16. 열린 질문

| 질문 | 항목 |
|---|---|
| 응답 파일·폴링을 실행 중 stdin 통로로 바꾸고, 업로드된 비밀의 창을 줄이는 일 — execd 가 실행 중 stdin 을 받지 않는 업스트림 제약에 걸려 있다 | [EE-120](../../backlog/execution-environment-open-items.md) |
| 전용 uid 모드(§13.3) | [EE-113](../../backlog/execution-environment-open-items.md) |
| 설정이 다른 노드가 한 샌드박스를 나눠 쓸 때의 스윕(§8) | [TC-18](../../backlog/tool-contract-open-items.md) |
| 제공자 쪽에서 프로세스 구조(§7)를 쓰는 후속 | [TC-19](../../backlog/tool-contract-open-items.md) |

---

## 17. 하지 말 것

- **런타임 쪽 규칙을 근거로 호스트의 검증을 줄이지 말 것.** 런타임과 모델 코드는 같은 프로세스다(§6).
- **위반을 재시도하거나 `SCRIPT_ERROR` 로 낮추지 말 것.** 공존 프로세스가 PTC 를 겨냥했다는 거의 유일한 신호다(셸 결정 7, 9).
- **응답을 `writeNew` 말고 다른 방법(임시 이름 + move, `RUN_DIRECTORY`)으로 쓰지 말 것.** 원자적 게시와 선점 탐지가 함께 사라진다(셸 결정 3).
- **키를 명령행 인자나 표지 없는 `RunDirectory` 파일로 넘기지 말 것.** 실행 내내 `/proc/<pid>/cmdline` 에 남는다(셸 결정 4).
- **통로에 비밀을 싣지 말 것.** 통로는 공개다(§6).
- **제안 시점에 셸 명령이나 파일 쓰기를 하지 말 것.** 모델이 `ExecuteCode` 를 쓰지 않는 턴에도 샌드박스가 뜬다(§3).
- **빈 허용 목록이나 패턴 있는 `Bash` 항목을 "제약 없음" 으로 읽지 말 것. 도구를 밝히지 않은 훅을 무시하지 말 것.** 셸 엔진이 `Bash` 를
  좁히는 설정을 우회한다(§3).
- **리스너에서 블록하거나 예외를 던져 위반을 알리지 말 것.** 리스너는 셸 스레드 위에서 돌고, `StreamLines` 는 리스너 예외를 삼키고 줄을
  버린다(§6).
- **감시자를 스레드로 바꾸지 말 것.** GIL 을 쥔 내장 호출이 그것을 세운다(셸 결정 10).
- **앵커나 감시자가 키를 읽게 하지 말 것. 런타임이 셸의 그룹을 끝내게 하지 말 것.** 앞의 것은 키를 필요 없는 프로세스에 두고, 뒤의 것은
  셸 래퍼를 죽인다(§7).
- **실행 디렉터리를 지운 뒤 샌드박스에 쓰지 말 것. 엔진이 받은 브리지를 닫지 말 것.** 응답 관문을 삭제 전에 닫는 것으로 충분하고, 브리지의
  대기와 보고는 그 소유자의 일이다(§8).
- **스윕 루트를 실행 디렉터리나 작업 디렉터리에서 얻지 말 것. 가드가 어긋날 때 지우지 말 것.** 다른 디렉터리의 항목을 지운다(§8).
- **테스트 전용 `config.json` 키를 엔진의 writer 가 내보내게 하거나 환경 변수로 받지 말 것.** 엔진 밖에서 런타임을 조종하게 된다(§8).
- **`[logs]` 의 경로를 호스트 쪽 정규식으로 지우지 말 것.** 데이터와 런타임 프레임을 가르지 못한다 — 런타임이 출처에서 막는다(§5,
  PTC 결정 25).
- **경로 숨기기나 디렉터리 권한 비트를 무결성의 근거로 쓰지 말 것.** 같은 uid 에게 효과가 없다(§4).
- **에이전트가 `shell-engine-tool-scope` 를 넓히게 하지 말 것.** 애플리케이션 값이 상한이다(셸 결정 5).

---

## 18. 참조 파일 지도

| 무엇 | 어디 |
|---|---|
| 엔진 — 정적 가용성, 탐침과 캐시, 배치, 정리 순서, 결과 분류 | `modules/aimon-core/src/main/java/at/aimon/core/tools/code/shell/ShellCodeExecutionEngine.java` |
| 실행 하나 — 리스너, 줄 검증, 응답 쓰기·재시도·드레인, 멈춤, 로그 | `.../tools/code/shell/ShellProgramRun.java` |
| 줄 형식과 MAC | `.../tools/code/shell/PtcProtocol.java` |
| 로그 버퍼, UTF-8 경계 | `.../tools/code/shell/ByteTail.java`, `.../tools/code/shell/Utf8Cut.java` |
| `ServiceLoader` 등록 | `.../tools/code/shell/ShellCodeEngineFactory.java` |
| PTC 런타임 — 프로세스 구조, 이벤트 루프, 트레이스백, 스윕 | `modules/aimon-core/src/main/resources/at/aimon/core/tools/code/shell/aimon_ptc.py` |
| 정적 조건 — 환경 사실, `Bash` 무제약 판정, 훅 매치 | `.../tools/code/CodeOfferKeys.java`, `.../programmatic/OfferFacts.java`, `.../hook/event/ToolScopedHook.java` |
| 예약 이름 | `.../tools/code/ToolApiRenderer.java` (`PYTHON_RESERVED`) |
| 도구 범위 | `.../agent/tool/ShellEngineToolScope.java`, `.../tools/code/ExecuteCodeToolProvider.java` |
| unattributed 표시 | `.../programmatic/ToolCallBridge.java`, `.../tools/code/DefaultToolCallBridge.java` |
| 환경 SPI 와 로컬 런타임 파일 시스템(`O_EXCL` 임시 파일 + `link(2)`) | `.../environment/RuntimeFileSystem.java`, `.../environment/impl/LocalRuntimeFileSystem.java`, `.../environment/ExecutionEnvironment.java`, `.../environment/EnvironmentDescriptor.java` |
| 셸 SPI 쪽 — 비밀 파일, 원인 필드, 스트리밍 | `.../shell/RunDirectory.java`, `.../shell/ShellCommandResult.java`, `.../shell/ShellKillCause.java`, `.../shell/VirtualShell.java` |
| 강제 — 엔진 계약 | `modules/aimon-code-engine-testkit` (`PythonPrograms`), `.../tools/code/shell/ShellCodeEngineContractTest.java`, `ShellCodeEngineGroupKillContractTest.java` |
| 강제 — 프로토콜(두 번째 작성자) | `.../tools/code/shell/ShellEngineProtocolTest.java` |
| 강제 — 프로세스 정리 | `.../tools/code/shell/ShellEngineProcessCleanupTest.java`, `ProcessGroupKillShell.java` |
| 강제 — 제안 경로, 도구 범위 | `.../tools/code/ExecuteCodeShellOfferTest.java` |
| 런타임 동작 — 스윕 가드, 프로그램 모양과 트레이스백, 출력 상한 | `.../tools/code/shell/ShellRuntimeSweepTest.java`, `ShellRuntimeProgramTest.java`, `ShellRuntimeOutputTest.java` |
| 드레인 상한의 측정(수동, 기본 빌드에서 돌지 않음) | `.../tools/code/shell/ShellReplyDrainMeasurementTest.java` |

`...` 는 `modules/aimon-core/src/main/java/at/aimon/core` (테스트는 `src/test/java/at/aimon/core`) 다.
