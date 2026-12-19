# 중단·재시도가 남긴 열린 항목 — 등록 항목 11건 (열림 7 · 닫힘 4)

[`design/agent-execution/interrupt.md`](../design/agent-execution/interrupt.md) 가 `IMPLEMENTED` 로
닫힌 뒤에도 남은 항목들이다. **열림/닫힘의 정본은 이 문서다** — 설계 문서 §14 는 왜 미뤘는지의 근거를
갖고, 무엇이 아직 열려 있는지는 여기가 말한다 ([`README.md`](README.md) 규칙 하나). 6~9번은 LLM 취소의
abort/close 분리 설계(`design/llm/cancellation-abort-close-design.md` §10, 2026-10-20 — 지금은 삭제되었고 원문은
`git show 05b4e424:docs/design/llm/cancellation-abort-close-design.md`)가 "정하지 않고 적어 둔" 질문 중 이 변경 밖에까지 결과가 미치는 넷이다 — 신호가 LLM 호출에 닿는
경로는 [`design/llm/cancellation.md`](../design/llm/cancellation.md) 가 정본이고, 그 문서 §11 이 여기를 가리킨다.

줄 번호는 **마지막 확인 날짜와 함께** 적는다. 드리프트하므로 그 날짜 이후의 인용은 다시 세어야 한다.

---

## 0. 착수하며 정정한 것

### 0.1 1번의 처방은 "순수 삭제"가 아니었다

[`README.md`](README.md) 규칙 다섯의 사례가 하나 더 나왔다. 1번은 근거도 자리도 정확했고
(Redis·Postgres 의 사본은 정말 자구까지 같았다), 무엇이 합쳐지고 무엇이 안 합쳐지는지도 표로
정확히 갈라 두었다. 틀린 것은 **"Redis·Postgres 는 순수 삭제이고"** 한 줄이다.

두 코덱은 `ObjectMapper` 를 **호출자에게서 받는다**. `RedisSessionInbox` 와 `PostgresSessionInbox`
가 각각 그것을 받는 생성자를 공개하고 있고, 기본값은 `JavaTimeModule` 이 등록된 mapper 다.
`SubmitOptionsCodec` 은 자기 `private static` mapper 를 쓴다. 사본을 지우고 그냥 그 클래스를
부르면 — 컴파일되고, 라운드트립하고, 기존 테스트가 전부 통과한다 — `systemPromptVariables` 와
`executionAttributes` 안의 시간 값만 봉투의 나머지와 **다른 규칙을 따르기 시작한다.** 두 필드가
`Map<String, Object>` 라서 mapper 설정이 곧 와이어이기 때문이다.

| 항목 | 문서가 적은 처방 | 실측 |
|------|-----------------|------|
| **1** | Redis·Postgres 는 **순수 삭제** | 삭제만 하면 **문서 한 장 안에서 규칙이 갈린다**. 사본을 지우는 것은 맞지만 `SubmitOptionsCodec` 에 mapper 를 받는 오버로드가 먼저 필요했다. 라운드트립 테스트로는 보이지 않는다 — 같은 mapper 로 넣고 빼면 무엇을 쓰든 같은 값이 나온다 |

`aimon-core` 는 `jackson-databind` 만 의존하므로(`jsr310` 없음) 코어 쪽 테스트는 같은 성질을
`java.util.Date` + `WRITE_DATES_AS_TIMESTAMPS` 로 증명하고, 실제 배선인 `JavaTimeModule` 경로는
그 모듈이 클래스패스에 있는 Redis 테스트가 확인한다.

**Mongo 는 세 선택지 중 "상수 공유 + 명시" 를 골랐다.** `Document ↔ ObjectNode` 변환을 끼우는 안은
기각했다 — 그 변환이 지나가는 스칼라 매핑이 바로 이 코덱이 일부러 쓰지 않는 것이고
(`normalizeBsonMap` 이 존재하는 이유가 그것이다), BSON `Date` 를 JSON 문자열 규칙으로 끌고 가게 된다.
대신 필드 **이름**을 `SubmitOptionsCodec` 이 공개하고 Mongo 가 그것을 쓴다.

다만 이름 공유가 막아 주는 것은 **개명뿐이고 추가는 아니다.** 그래서 규칙 여섯이 요구하는 자리에
테스트를 한 쌍 놓았다 — 코어 쪽은 세 타입의 선언된 필드와 공개된 이름 집합을 대조하고(속성이 늘면
여기서 먼저 깨진다), Mongo 쪽은 자기 BSON 키 집합을 **자기 리터럴이 아니라 그 같은 상수**와 대조한다
(공유 코덱에만 반영하면 여기서 깨진다). 둘이 맞물려야 닫힌다.

### 0.2 2번의 *"인코딩 자체는 이미 있다"* 는 참이지만 재사용 가능하다는 뜻은 아니었다

규칙 둘의 사례이되 조금 다른 종류다. 2번의 **인용**은 전부 참이었다 — 인용한 줄도, 그 줄이 말하는
동작도. `SubmitRequest:81` 은 정말 `String` 을 돌려주고 있었고, `LiveSession` 은 정말 `UserInput` 을
받고 있었고, `JsonSessionSnapshotCodec` 은 정말 5개 타입과 32단계 상한을 갖고 있었다. 규칙 여섯도
통과한다 — `SubmitRequest` 는 스타터의 `DefaultAimonSessions.newRequest` 가 main 소스에서 만들고,
`InboundMessage` 는 `DefaultSessionRouter` 가 두 곳에서 만든다. 테스트 전용 타입이 아니다.

(**심각도**는 참이 아니었다. 이 절의 초판은 여기에 "심각도도" 를 함께 적었는데, 그것이 규칙 셋이 겨누는
바로 그 문장이었다 — §0.3 이 그 정정이다.)

틀린 것은 **"얹기만 하면 되고"** 라는 크기 추정이다. 그 인코딩은 `JsonSessionSnapshotCodec` 의
**private 메서드 셋**(`encodeUserInput` · `decodeUserInput` · `decodeMultimodalInput`)이었다. 인박스 코덱
셋에서 부를 수 있는 것이 아니므로, 실제 순서는 "얹는다" 가 아니라 **꺼내고 → 얹는다** 였다. 그것이 별도
커밋 하나(`UserInputCodec` 추출)가 된 이유이고, 안 꺼냈다면 같은 매핑의 사본이 넷이 되어 **1번이 방금
지운 상황**이 그대로 재현됐을 것이다.

IMPORTANT: 이 절의 초판은 그것을 **"넷"** 이라고 적었고, 같은 수가 `UserInputCodec` 의 공개 javadoc 과
아래 §2 의 표에도 복제되어 있었다 — PR 리뷰가 세어서 잡았다. **셋이 맞고, 어떻게 묶어도 넷이 되는 집합은
없다**(`git show 341b0d9` 의 삭제분이 정확히 그 셋이다). 함께 옮겨간 것처럼 보이는 `requiredText` ·
`encodeBase64` · `decodeBase64` 는 **이동이 아니라 복제**이며 메시지·콘텐츠 블록 코덱이 아직 쓰므로 지금도
양쪽에 있다. 그리고 이 정정은 논거를 **더 정확하게** 만든다 — 클래스가 된 이유는 개수가 아니라
**private 이라 다른 모듈에서 부를 수 없다는 것**이고, 그것이 이 절이 처음부터 하려던 말이다.
숫자가 틀린 경위는 이웃 `SubmitOptionsCodec` 의 같은 문장("not four private methods")을 그대로 본뜨면서
자기 것을 세지 않은 것이다 — 이 문서가 §0.3 에서 *"돌려 볼 필요조차 없었다 — 세어 보기만 하면 됐다"* 고
적은 것과 같은 종류다.

| 항목 | 문서가 적은 것 | 실측 |
|------|---------------|------|
| **2** | 인코딩은 이미 있으니 *"인박스 와이어 포맷에 얹기만 하면"* 된다 | 인코딩은 **`private`** 이었다. 얹기 전에 꺼내야 했고, 안 꺼내면 인박스 코덱 셋이 각자 사본을 갖게 되어 1번이 방금 없앤 상태로 돌아간다 |

그리고 항목이 **적지 않은 것**이 하나 있었는데, 그것이 이 작업에서 제일 조심스러운 부분이었다 —
`IdempotencyEntry.inputHash`. 항목은 "와이어 포맷" 만 말하지만 `DefaultSessionRouter` 는 제출 입력의
sha256 을 **공유 멱등 저장소에 쓴다**. 그것도 노드 간 계약이고, 텍스트 턴의 해시를 바꾸면 롤링 업그레이드
중의 정상 재시도가 전부 `IdempotencyConflictException` 이 된다. 항목의 "어디" 칸이 짚은 두 자리
(`SubmitRequest` · 인박스 코덱) 밖에 있었고, `getUserInput()` 호출자를 세어야 나온다.

### 0.3 2번의 심각도는 "조용한 손실" 이 아니라 **컴파일 벽**이었다 — 그리고 그것이 닫는 근거를 무너뜨렸다

[`README.md`](README.md) 규칙 셋의 사례다. 근거는 읽어서 확인되지만 심각도는 돌려 봐야 나오는데, 이
항목에서는 **돌려 볼 필요조차 없었다** — 세어 보기만 하면 됐다. §0.2 는 크기 추정을 정정하면서 이 축을
그냥 지나쳤고, 착수 리뷰에서 지적을 받고서야 확인했다.

| 항목·닫는 글이 적은 것 | 실측 (`main` 기준) |
|---|---|
| 스케일아웃하는 순간 멀티모달이 **조용히 사라진다**. 요청은 성공하고 턴은 돌고 모델은 `[Image: …]` 를 받는다 | 그 상태를 **만들 수 없다.** `main` 의 `SubmitRequest` 는 `userInput(String)` 하나뿐이고 필드도 initial commit 이래 계속 `String` 이다. `aimon-session-routing`·`aimon-spring-boot-starter` 의 main 소스에 `asText()` 호출이 **0건**이라 `UserInput` 을 받아 납작하게 만드는 프레임워크 경로가 없고, 두 봉투를 만드는 main 소스 전부가 이미 `String` 인 값을 그대로 나른다. `QueuedInput` 도 `String inputText` 단일 필드다 |

즉 `main` 의 상태는 **컴파일 벽**이다. `[Image: …]` 를 만들 수 있는 유일한 주체는 `image.asText()` 를
직접 적은 호출자이며, 그것은 프레임워크의 침묵이 아니라 호출자의 명시적 행위다.

**이것이 문구 문제로 끝나지 않는 이유**는 그 심각도가 §2 를 **소비자 트리거 없이 닫은 유일한 근거**였기
때문이다. 손실이 컴파일 에러라면 트리거는 이 자리를 지나가고, 그러면 3번을 열어 둔 기준과 같은 기준을
두 항목에 다르게 적용한 것이 된다. 정정 후의 닫는 근거는 §2 에 다시 썼다 — 요약하면 **트리거는 멀쩡했고,
이 항목은 그 앞에서 처리되었다.**

그리고 이 문장은 **사용자 문서 여섯 자리로 복제되어 있었다**(배포 모듈의 공개 javadoc · CHANGELOG ·
임베딩 가이드 정본과 번역본 · 라우팅 설계 문서 · 테스트 javadoc 둘). 규칙 일곱이 파생 뷰에 대해 말하는
것이 여기서도 그대로다 — **일치는 검증이 아니라 복제다.** 여섯이 서로 맞았던 이유는 여섯이 같은 한
문장에서 나왔기 때문이지 그 문장이 맞아서가 아니었다.

### 0.4 "인박스 항목은 아무도 못 돌린다" 는 원칙을 **새로 만든 사이드카에는 적용하지 않았다**

[`README.md`](README.md) 규칙 다섯의 변형이다. 처방이 틀린 것이 아니라, **처방이 세운 원칙을 처방 자신이
만든 새 경로에 적용하지 않았다.**

와이어 설계는 옛 노드가 새 항목을 읽는 방향을 공들여 막았고, 그 근거로 코덱 javadoc 에 *"an inbox entry
nobody can decode is a turn nobody runs"* 를 적었다. 그런데 **거울상** — 이 빌드가 새 노드의 항목을 읽는
방향 — 은 `UserInputCodec.decode` 를 무조건 부르고 있었다. 여섯 번째 `InputType` 이 생기는 다음 릴리스에
정확히 그 경로가 열린다.

대가가 큰 이유는 세 백엔드가 전부 **디코드 전에 저장소에서 지우기** 때문이다.

| 백엔드 | 지우는 시점 | 디코드 실패의 결과 |
|---|---|---|
| Redis | collect 스크립트가 Lua 안에서 배치 전체를 `XDEL` 한 뒤 반환 | 못 읽은 것 **앞뒤 가릴 것 없이 그 배치 전부** 소실 |
| Postgres | `DELETE … RETURNING` 을 `commit()` 한 뒤 디코드 루프 | 같음 |
| MongoDB | `findOneAndDelete` 를 배치 크기만큼 **반복**하며 `out` 에 모은다 | 못 읽은 것 **과 그 앞에 이미 지워진 정상 항목 전부** 소실. 아직 안 닿은 것은 저장소에 남는다 |

**이 표의 Mongo 행은 처음에 "그 항목 소실" 로 적혀 있었고 그것은 과소평가였다.** `MongoSessionInbox.collect`
는 `findOneAndDelete` 를 루프로 돌면서 결과를 `out` 에 쌓으므로, 가운데에서 던지면 앞서 지워진 정상 항목이
`out` 과 함께 버려진다 — 2차 리뷰가 실컨테이너에서 3건 중 가운데를 깨뜨려 재현했다(`docs-left=1`,
생존자는 뒤쪽 하나, 앞쪽 정상 항목은 **저장소에서도 사라지고 아무에게도 전달되지 않음**). 같은 브랜치의
`decodeOrText` javadoc 과 `frozen-names.md` 는 처음부터 *"every message that call collected"* 로 정확히
적고 있었으므로, 틀린 것은 이 표 하나였다 — 같은 사실에 대한 세 서술 중 하나만 어긋난, 규칙 일곱의 모양.

인박스 코덱의 `catch` 는 `IOException` 뿐이고 `SessionSnapshotCodecException` 은 `RuntimeException` 이라
그대로 빠져나간다. 게다가 **바로 옆 옛 키에 멀쩡한 문자열이 있다** — 옛 노드가 돌렸을 바로 그 렌더다.

고친 방법과 그 비대칭(스냅샷은 거절, 인박스는 저하)의 근거는 `UserInputCodec.decodeOrText` 의 javadoc 에
있다. 저하는 **WARN 으로 관측 가능**하다 — 조용히 텍스트로 떨어지면 이 항목이 없애려던 실패 모드가 그대로
재현되기 때문이다.

| 가드 | 넣어 본 결함 | 결과 |
|------|-------------|------|
| 백엔드 3종의 `unreadableSidecarDegradesToText` | 저하를 없애고 다시 거절 | 셋 다 FAILED |
| `UserInputCodecTest` — 저하가 WARN 을 남기는가 | `degrade` 에서 로그만 제거 | FAILED (저하 자체는 여전히 통과) |
| 같은 클래스 — `decode` 는 여전히 거절하는가 | — | 비대칭이 의도임을 고정 |

**선재 여부**: 배치 소실 자체는 이 브랜치가 만든 것이 아니다. `main` 에서도 깨진 `initiator` 나 알 수 없는
`priority` 가 같은 자리에서 던진다. 이 브랜치가 더한 것은 **정상 업그레이드에서 예상되는** 트리거다 —
앞의 것들은 손상된 문서를 뜻하지만, 알 수 없는 입력 타입은 **더 새로운 빌드가 쓴 멀쩡한 문서**를 뜻한다.
그래서 **입력 필드 한 자리만** 저하시킨다: 손상 신호는 그대로 던져야 한다. 남아 있는 선재 동작은
5번으로 등록했다.

IMPORTANT: 이 절의 초판은 그 한정을 *"`catch` 를 넓히지 않고"* 로 적었는데, **그 표현이 곧 다음 정정을
불렀다** — 경계를 예외 타입으로 그으면 값 객체가 던지는 `IllegalArgumentException` 이 그대로 새어 나간다.
§0.5 가 그것이고, 지금의 `catch` 는 실제로 넓다. 경계는 타입이 아니라 **필드**다.

### 0.5 §0.4 의 저하 게이트를 **예외 타입**으로 그었더니 절반이 새어 나갔다

[`README.md`](README.md) 의 *"방금 고친 것의 옆자리"* 항목(B-33)과 같은 모양이다 — 새 결함이 아니라
**방금 쓴 처방의 경계가 잘못 그어진 것**이고, 2차 리뷰가 실컨테이너로 잡았다.

§0.4 의 `decodeOrText` 는 `SessionSnapshotCodecException` **만** 잡았다. 그런데 `decodeAt` 은 값 객체
팩토리를 직접 부르고 `ImageInput.of`·`AudioInput.of` 는 MIME 접두어가 안 맞으면 **`IllegalArgumentException`**
을 던진다. 그 예외는 `catch` 를 그냥 통과해 `collect` 밖으로 나갔다 — 즉 §0.4 가 없앴다고 적은 배치 소실이
**한 축에서는 그대로 살아 있었다.**

| 문서·처방이 약속한 경계 | 코드가 실제로 그은 경계 |
|---|---|
| "더 새로운 문서인가 vs 손상된 문서인가" | "이 코덱의 예외 타입인가 vs 아닌가" |

2차 리뷰의 실측(Redis 컨테이너, 정상 2 + `{"type":"image","mimeType":"video/mp4"}` 1):
알 수 없는 태그는 `collected=3` 으로 **살아났고**(설계대로), 나쁜 MIME 은
`IllegalArgumentException` 이 나가고 `entries-left-in-stream=0` — **3건 전부 소실**.

**틀렸다는 증거가 같은 파일 안에 있었다.** `decodeBase64` 는 JDK 의 `IllegalArgumentException` 을 잡아
코덱 예외로 정규화하고 있었고, 그 테스트 이름이 이유까지 적고 있었다 — *"invalid base64 is refused as a
codec failure, not as an IllegalArgumentException from the JDK"*. 같은 규칙을 MIME 축에 적용하지 않았을
뿐이다.

**그리고 약속했던 경계 자체가 구현 불가능했다.** 디코더는 *더 새로운 문서*와 *손상된 문서*를 구별할 수
없다 — `{"type":"video"}` 는 양쪽으로 똑같이 읽힌다. 그래서 그을 수 있는 경계로 바꿔 적었다:
**입력 필드를 읽다 나온 것은 전부 저하하고, 봉투의 나머지는 그대로 거절한다.** 필드가 경계다.

| 자리 | 무엇을 했나 |
|---|---|
| `UserInputCodec.decodeAt` | 값 객체가 선언한 실패(`IllegalArgumentException`·`NullPointerException`)를 코덱 예외로 정규화 — `decodeBase64` 가 이미 하던 것. `decode()` 의 계약이 참이 되고, 덤으로 되감기 지점 하나가 스냅샷 **전체**를 못 읽게 만들던 선재 경로도 닫힌다 |
| `UserInputCodec.decodeOrText` | `catch` 를 `RuntimeException` 으로 넓힘. 정규화가 있으면 오늘은 도달하지 않는다 — 그 사실을 javadoc 에 적었다 |
| 세 인박스 코덱 | 저하 경고에 **세션 id** 를 함께 넘긴다. 어느 세션의 턴이 텍스트로 떨어졌는지 못 말하면 "관측 가능" 이 "어딘가 줄이 하나 있다" 가 된다 |

| 가드 | 넣어 본 결함 | 결과 |
|------|-------------|------|
| `valueObjectRefusalIsNormalized` · `valueObjectRefusalDegradesAsWell` | 정규화 제거(넓은 catch 유지) | 앞의 것만 FAILED — 넓은 catch 가 뒤를 받아 낸다 |
| 같은 둘 | catch 를 다시 좁힘(정규화 유지) | **둘 다 PASSED** — 넓은 catch 는 오늘 도달 불가 |
| 같은 둘 | 둘 다 제거 | **둘 다 FAILED** |
| `unreadableEncodingDegradesAudibly` | — | 경고에 세션 id 가 들어가는지까지 검사 |

가운데 줄을 그대로 적어 두는 이유는 [`README.md`](README.md) 규칙 다섯의 마지막 문단이다 — 오늘 도달하지
않는 방어는 **왜 거기 있는지 적혀 있을 때만** 결함이 아니라 결정이다.

**이 정규화는 저장된 스냅샷을 읽는 동작도 바꾼다 — 그리고 §2 의 표는 한동안 "안 바뀐다" 고 적고 있었다.**
`{"type":"image","mimeType":"video/mp4"}` 를 든 되감기 지점이 이미 저장되어 있으면, `main` 에서는 그
`IllegalArgumentException` 이 `decodeRewindPoint` 의 좁은 catch 를 지나 `decode` 의 blanket handler 에
잡혀 **스냅샷 전체**가 실패한다. 지금은 지점만 드롭되고 전사는 살아 나온다 — 개선이지만 "안 바뀐다" 로
적으면 그 개선을 아무도 모른다. PR 리뷰가 `main` 의 코덱을 따로 얹어 실측했고, 트리 안에서는
`JsonSessionSnapshotCodecTest.aRewindPointWithAnUnreadableInputDropsThePointRatherThanTheSnapshot` 이
그것을 고정한다 — 정규화를 되돌리면 그 테스트가 `main` 과 똑같은 문구
(`Failed to decode session snapshot: MIME type must start with 'image/', …`)로 빨개진다.

---

## 1. `SubmitOptions` 매핑이 네 곳에 흩어져 있다 — **닫힘** *(2026-08-28)*

**무엇이었나** — Redis·Postgres 인박스 코덱의 `encodeSubmitOptions`/`decodeSubmitOptions` 를 지우고
`SubmitOptionsCodec` 에 합친다.

**왜** — 같은 매핑이 넷이면 **넷이 일치하는 것은 우연**이다. 필드 하나를 `SubmitOptions` 에 추가하면
네 곳을 고쳐야 하고, 셋만 고친 배포는 노드마다 다른 것을 저장한다 — 인박스로 넘어온 턴이 그 노드에서만
principal 을 잃는 식으로, 조용히.

**한 것**

| 사본 | 결과 |
|------|------|
| 공용 `subagent/task/codec/SubmitOptionsCodec.java` | `encode(SubmitOptions, ObjectMapper)` · `decode(JsonNode, ObjectMapper)` 오버로드 추가. 무인자 형태는 기존 `private static` mapper 에 위임하므로 되감기 지점의 동작은 그대로다. 필드 이름 상수와 세 개의 이름 집합(`TOP_LEVEL_FIELDS` · `PRINCIPAL_FIELDS` · `LLM_CALL_METADATA_FIELDS`)을 공개 |
| Redis `internal/InboundMessageCodec.java` | 사본 삭제, 자기 mapper 를 넘겨 공용 코덱 호출 |
| Postgres `internal/InboundMessageRowCodec.java` | 같음 |
| Mongo `internal/InboundMessageCodec.java` | **합치지 않음.** BSON `Document` 라 통화가 다르다. 대신 리터럴을 공용 상수로 바꾸고, 클래스 javadoc 에 "두 번째 표현이며 그대로 둘 것" 과 그 이유를 명시 |

**와이어는 바뀌지 않았다.** 셋의 필드 이름·모양이 이미 같았고 오버로드가 호출자의 mapper 를 그대로
쓰므로, 스트림·테이블에 이미 들어 있는 항목의 해석이 달라지는 곳은 없다. 동작 차이는 하나뿐이다 —
`submitOptions` 안의 principal 이 깨져 있을 때 raw `NullPointerException` 대신
`SessionSnapshotCodecException` 이 나온다. 둘 다 unchecked 이고 둘 다 디코드를 실패시키며, 어느
테스트도 옛 타입을 고정하고 있지 않았다.

**남긴 가드, 그리고 각각이 실제로 빨개지는 것을 본 뮤테이션** — 넷 다 통과하는 것만으로는 아무것도
증명되지 않으므로(규칙 다섯), 하나씩 겨눈 결함을 넣어 보고 **그 하나만** 빨개지는 것을 확인했다.

| 가드 | 겨눈 것 | 넣어 본 결함 | 결과 |
|------|---------|-------------|------|
| `SubmitOptionsCodecTest` — 선언된 필드 ↔ 공개 이름 집합 | `SubmitOptions` 에 속성이 늘었는데 코덱이 모른다 | `TOP_LEVEL_FIELDS` 에서 `FIELD_EXECUTION_ATTRIBUTES` 제거 | FAILED |
| `SubmitOptionsCodecTest` — 완전 채운 인스턴스가 쓰는 키 집합 | 이름은 등록됐는데 인코더가 안 쓴다 | 같음 | FAILED |
| Mongo `InboundMessageCodecTest` — BSON 키 집합 ↔ 같은 상수 | 공유 코덱에만 반영되고 Mongo 가 빠진다 | `TOP_LEVEL_FIELDS` 에 이름 하나 추가 | FAILED — **같은 클래스의 라운드트립 테스트는 PASSED** |
| Redis `InboundMessageCodecTest` — 주입 mapper 가 subtree 까지 도달하는지 | §0.1 의 그 함정, 즉 무인자 오버로드로 수렴 | `encode(options, mapper)` → `encode(options)` | FAILED — 나머지 9건 전부 PASSED |

셋째 줄이 이 쌍을 만든 이유 그 자체다. 공유 코덱의 모양이 한 칸 늘었을 때 Mongo 의 라운드트립은
**초록인 채로 남는다** — 자기가 모르는 필드는 넣지도 빼지도 않으므로 픽스처와 여전히 같기 때문이다.
빨개지는 것은 자기 리터럴이 아니라 남의 상수와 대조하는 그 한 건뿐이다.

**정정** — 처방의 "순수 삭제" 부분이 틀렸다. §0.1 참조.

---

## 2. 크로스 노드 제출은 아직 텍스트다 — **닫힘** *(2026-09-05)*

**무엇이었나** — `SubmitRequest` 가 `UserInput` 을 나르게 하고, 인박스 와이어 포맷에 입력 인코딩을
얹는다.

**왜** — `LiveSession` 은 이제 이미지·문서·멀티모달 턴을 받지만, 라우터를 거쳐 다른 노드로 가는 제출은
`String` 이었다. 즉 **멀티모달은 핸들을 직접 쥔 호스트만의 것**이고, 같은 애플리케이션이 스케일아웃하면
그 기능을 포기해야 했다.

IMPORTANT: **원래 항목은 여기에 "조용히 사라진다" 고 적었고 그것은 틀렸다.** `main` 에는 `UserInput` 을
받아 납작하게 만드는 프레임워크 경로가 없다 — 손실은 런타임 침묵이 아니라 **컴파일 벽**이었다.
근거와 그 오류가 이 항목의 닫는 근거까지 끌고 들어간 경위는 §0.3.

**항목의 마지막 문장은 이 항목이 아니다** — *"라우터는 재시도를 노출하지도 않는다"* 는 여전히 참이고
(`SessionRouter` 에 `retryLastTurn` 대응물이 없다) 여기서 손대지 않았다. 두 문장이 한 항목에 있었던
것은 둘 다 "핸들을 직접 쥔 호스트만의 것" 이라는 같은 관찰에서 나왔기 때문이지, 같은 변경이어서가
아니다. 재시도는 `RewoundTurn` 을 크로스 노드로 나르는 것이 아니라 **어느 노드가 되감을 자격이 있는지**
를 정하는 문제이고(되감기는 홀더의 전사를 고쳐 쓴다), 그 판단은 리스와 얽힌다. 별개 항목으로 등록할
만하지만, 아직 등록하지 않는다 — 이 작업 중에 그 설계를 실제로 해 보지 않았으므로 규칙 다섯이 요구하는
처방을 적을 수 없고, 검증되지 않은 처방을 적어 두는 것이 그 규칙이 막으려는 것이다.

**트리거는 멀쩡했다. 이 항목은 그 앞에서 처리되었다.** 처음 닫으면서 적었던 근거 — *"손실이 조용하므로
트리거가 이 자리를 지나가지 않는다"* — 는 **철회한다**(§0.3). 컴파일 벽 위에서는 그 논증이 성립하지
않는다: 멀티모달을 요구하는 소비자는 `newRequest(id, image)` 가 컴파일되지 않는 순간 알게 되고, 그것은
3번을 열어 둔 기준(*"취소가 안 듣는 것은 곧바로 보인다"*)과 **같은 성질**이다. 즉 같은 기준을 두 항목에
다르게 적용했었다.

그러므로 이 항목이 닫힌 이유는 **트리거가 결함이어서가 아니라 일이 끝났기 때문**이다. 지시받아 착수한
작업이고, 트리거를 기다리지 않았다. 그 사실을 적어 두는 이유는 다음 사람이 "닫힘" 을 "급했다" 로 읽지
않게 하기 위해서다 — 이 자리는 급하지 않았다. 3번은 그대로 열려 있고, 그 트리거도 그대로 유효하다.

**일찍 한 대가가 하나 있고, 그것이 §0.4 를 낳았다.** 이 항목 전까지 알 수 없는 입력 타입 태그를 만날 수
있는 곳은 저장된 스냅샷 하나뿐이었고, 거기서는 `decodeRewindPoint` 가 이미 저하시키고 있었다. 인박스에
같은 인코딩을 실으면서 두 번째 자리가 생겼는데, 그쪽은 **저하가 아니라 거절**이었다 — 그리고 인박스의
거절은 배치 전체의 소실이다. 트리거를 기다렸다면 여섯 번째 `InputType` 이 무엇인지 아는 상태에서 한 번에
정할 수 있었을 문제를, 미리 만들어 놓고 뒤늦게 닫은 셈이다.

**한 것**

| 자리 | 결과 |
|------|------|
| `at.aimon.core.subagent.task.codec.UserInputCodec` | `JsonSessionSnapshotCodec` 의 private 메서드 **셋**(§0.2)을 **그대로** 꺼냈다. **저장 포맷**은 그대로다 — 필드 이름·타입 태그·32단계 상한 동일. 다만 *읽는 동작*은 뒤에 한 번 바뀐다(§0.5): 값 객체가 거절하는 되감기 지점이 스냅샷 **전체**를 실패시키던 것이 이제 그 지점만 드롭한다. 노드 형태(`ObjectNode`)와 텍스트 형태(`String`)를 둘 다 낸다 |
| `SubmitRequest` · `InboundMessage` | `getUserInput()` 이 `UserInput` 을 돌려준다. 빌더는 `userInput(String)` 을 **유지**하므로(=`TextInput.of` 설탕) 생산자 호출부는 한 곳도 안 바뀐다 |
| `DefaultSessionRouter` | 두 이음매(`runTurnLoop` 의 self-message, `deliverToInbox`)가 입력을 그대로 넘긴다. 드레인은 `submitAsync(TurnId, UserInput, …)` 로 붙는다 |
| Redis · Postgres · Mongo 인박스 코덱 | `userInput` 은 **키도 타입도 그대로**(이제 `asText()`), 비텍스트만 `userInputEncoded` 사이드카를 더한다. 디코드는 셋 다 `UserInputCodec.decodeOrText` 하나를 지난다 — 사이드카 우선, 없거나 **읽을 수 없으면** 옆의 문자열로 저하하고 세션 id 를 실은 WARN 을 남긴다(§0.4·§0.5) |
| `AimonSessions.newRequest(SessionId, UserInput)` | 추가. 스타터가 스케일아웃 형태이므로, 이 기능이 닿는 문이 `newRequest(id, "")` + `.userInput(image)` 여서는 안 된다 |
| `AbstractMultiNodeSessionContractTest` | 멀티모달 forward 시나리오 추가 — 이미지가 견뎌야 하는 것은 **각 백엔드의 직렬화**이므로 in-memory 테스트로는 볼 수 없다 |

**와이어는 양방향으로 읽힌다.** 인박스는 **아직 안 된 일**을 담으므로 업그레이드 시점에 스트림·테이블·
컬렉션에 상대 빌드가 쓴 항목이 남아 있고, 그것이 이 모양을 정했다.

| 읽는 쪽 | 결과 |
|---|---|
| 새 빌드가 옛 항목을 | 사이드카 없음 = 텍스트. 원래 그랬던 그대로 |
| 옛 빌드가 새 빌드의 **텍스트** 항목을 | 한 바이트도 안 바뀌었다 |
| 옛 빌드가 새 빌드의 **멀티모달** 항목을 | 옛 키에서 `asText()` 렌더를 읽는다. 이미지를 돌릴 방법은 어차피 없고, 대안은 더 나쁘다 — 키를 객체로 바꾸면 `JsonNode.asText()` 가 `""` 를 주고 **조용히 빈 턴**이 돌며(Mongo 는 `getString` 이라 던진다), 키를 빼면 항목이 디코드 불가가 되어 **아무도 안 돌린다** |
| 새 빌드가 **더 새로운** 빌드의 항목을 | 위의 거울상이고, 이 형식이 새로 만든 방향이다. 그 필드를 읽다 나온 것은 **무엇이든** 같은 `asText()` 렌더로 저하하고 WARN 을 남긴다 — 거절하면 배치가 통째로 사라지기 때문이다(§0.4·§0.5) |

근거는 [`frozen-names.md`](../migration/frozen-names.md) 에 적었다.

**항목이 적지 않았던 세 번째 계약** — `IdempotencyEntry.inputHash` 도 노드 간 계약이다. §0.2 참조.
텍스트 턴은 여전히 `sha256(bare text)` 로 해싱한다.

**남긴 가드, 그리고 각각이 실제로 빨개지는 것을 본 뮤테이션** — 넷 다 통과하는 것만으로는 아무것도
증명되지 않으므로(규칙 다섯), 하나씩 겨눈 결함을 넣어 보고 **그 하나만** 빨개지는 것을 확인했다.

| 가드 | 겨눈 것 | 넣어 본 결함 | 결과 |
|------|---------|-------------|------|
| `SessionRouterMultimodalSubmitTest` — 로컬·forward 두 홉 | 라우터가 입력을 평탄화한다 | `.userInput(request.getUserInput().asText())` | 둘 다 FAILED |
| 같은 클래스 — 텍스트 멱등 해시 | 해시 규칙이 버전 경계를 깬다 | 항상 인코딩으로 해싱 | FAILED |
| Redis `InboundMessageCodecTest` — 텍스트가 옛 모양으로 써지는가 | 텍스트에도 사이드카가 붙는다 | 조건 제거 | FAILED — **같은 클래스의 라운드트립은 PASSED** |
| 같은 클래스 — 옛 키가 읽히는가 | `userInput` 이 객체가 된다 | `put` → `set(…, encode(…))` | FAILED — 라운드트립은 여전히 PASSED |
| `UserInputCodecTest` — 저장 포맷 리터럴 | 필드 이름이 드리프트한다 | `FIELD_TEXT` → `"txt"` | FAILED — 라운드트립은 PASSED |
| 백엔드 3종 `unreadableSidecarDegradesToText` | 더 새로운 빌드의 항목이 배치를 통째로 잃게 한다 | 저하를 없애고 다시 거절 | 셋 다 FAILED |
| `UserInputCodecTest` — 저하가 WARN 을 남기는가 | 조용한 저하 = 이 항목이 없애려던 실패 모드 | `degrade` 에서 로그만 제거 | FAILED — 저하 자체는 통과 |
| `UserInputCodecTest` — 값 객체의 거절도 저하하는가 (§0.5) | 경계가 예외 타입으로 그어진다 | 정규화·넓은 catch 를 둘 다 제거 | 둘 다 FAILED |

마지막 세 줄이 왜 리터럴로 적었는지 그 자체다. 인코더와 디코더가 상수를 공유하므로 **한 코덱 안의
라운드트립은 호환성 파괴를 구조적으로 볼 수 없다** — 1번이 Mongo 키 집합에서 배운 것과 같은 성질이,
이번에는 이름이 아니라 **타입**에 대해 나타난 것이다.

**검증** — `./gradlew checkAll` 초록. `integrationTest` 는 Docker 로 216건 전부 통과했고, 멀티모달
forward 시나리오가 Redis·Postgres·MongoDB **셋 다에서** 실제로 돌았다.

**정정** — 넷이다. *"인코딩 자체는 이미 있다"* 는 참이지만 재사용 가능하다는 뜻은 아니었고(§0.2),
*"조용히 사라진다"* 는 심각도는 틀렸으며 그것이 닫는 근거까지 끌고 갔고(§0.3), 이 변경이 세운 원칙을
이 변경이 만든 새 경로에 적용하지 않았고(§0.4), 그 처방의 경계를 **예외 타입**으로 그어 절반이 새어
나갔다(§0.5).

**넷째가 늦게 붙은 것 자체가 규칙 일곱의 세 번째 사례다.** §0.5 는 새로 열렸는데 이 줄은 "셋" 인 채
남아 있었고, 이 문서에서 항목이 자기 정정 절을 열거하는 유일한 자리가 여기다 — 즉 §0.5 를 가리키는
문장이 문서 전체에 **없었다**. 앞의 두 사례(§0.4 의 Mongo 행, 색인의 문단)와 같은 모양이고, 셋 다
**본문을 고치면서 그것을 세는 자리를 안 고친 것**이다. 그래서 이 절을 하나 늘릴 때 함께 세야 하는 자리를
못박아 둔다 — 이 "정정" 줄, `## 0.` 아래의 절 목록, 제목의 집계, [`README.md`](README.md) 의 표.

---

## 3. 크로스 노드 스케줄 취소의 분산 구현 — **열림 (Mongo 는 났다 · Redis · Postgres 는 소비자 대기)**

**무엇** — `ScheduledTaskInterruptBus` 의 브로커 기반 구현.

**왜** — 스케일아웃에서 사용자가 취소를 넣는 노드는 대개 cron 이 발화한 노드가 아니다. 코어가 싣는
것은 노드 하나(`LOCAL_ONLY`)와 JVM 하나(`InMemoryScheduledTaskInterruptBus`)뿐이라, 클러스터에서는
저쪽 실행이 **방금 삭제된 태스크를 위해 남은 스텝을 끝까지 돈다** — 파일을 쓰고 외부 시스템을
호출하면서. 애플리케이션이 직접 구현을 주입하지 않는 한 그렇다.

**어디** *(2026-08-28 확인)* — SPI 는
`aimon-core/.../scheduling/ScheduledTaskInterruptBus.java`. 배선 지점은 `SchedulingSpec` 과
`AimonSchedulingAutoConfiguration` 둘. `aimon-session-{redis,postgres,mongodb}` 중 이 타입을 참조하는
파일은 **하나도 없다**.

**언제 다시 볼까** — 클러스터 배포에서 스케줄 루틴 취소가 실제로 요구될 때. 모양은 정해져 있다 —
`SessionSignalBus` 에 대해 그 세 모듈이 하는 것과 같은 백엔드.

### Mongo 구현 (2026-10-06) — 트리거를 기다리지 않고, IT 를 소비자로 세웠다

소비자는 여전히 없다. 그래도 착수한 근거는 이 항목 자신의 문장이다 — *"모양은 정해져 있다"*. 모양을
추측해야 해서 미룬 항목(EE-57 · M-2)과 달리 여기서 빠져 있던 것은 **환경**뿐이었고, 환경은 Testcontainers 가
대신한다. 소비자를 IT 가 대신한 것은 아니다 — 그 구분은 아래 "확인하지 못한 것" 에 남긴다.

- **구현** — `aimon-session-mongodb` 의 `MongoScheduledTaskInterruptBus`. capped 컬렉션
  `scheduled_task_interrupts`(1 MiB, `init.js`) 위의 change stream 이고, `MongoSessionSignalBus` 와 같은 구조다.
  `MongoSessionBackends` 에는 넣지 않았다 — 그 집합체는 세션 SPI 의 것이고, 선례인 `MongoBackgroundTaskStore` 도
  밖에 있다.
- **계약** — `aimon-session-testkit` 의 `AbstractScheduledTaskInterruptBusContractTest` 여섯 건. 버스 단위 다섯
  (건너감 · 모든 사유 · 던지는 리스너 · 구독 해제 · 두 번 닫기)과 엔진 단위 하나(노드 B 에서 `interrupt` → 노드 A 의 실행이
  `CANCELLED` 로 끝난다). in-memory 구현이 daemon 없이 같은 여섯을 통과한다. Redis · Postgres 구현이 생기면
  상속만 하면 된다.
- **Mongo 고유** — 자기 요청은 origin 으로 걸러진다, 모르는 사유 이름도 중지 요청으로 읽는다, 읽을 수 없는
  문서가 watcher 를 멈추지 않는다. 리뷰 뒤에 복구 경로 넷이 더해졌다(아래).

착수해 보니 달랐던 것.

1. **에코는 계약이 아니었다.** in-memory 버스는 발행 노드에도 돌려주고 코어의
   `ScheduledTaskCrossNodeInterruptTest` 는 그 에코를 "일부러 둔다" 고 적는다. SPI 는 에코를 **허용**할 뿐이라
   Mongo 는 origin 으로 거른다(호출자가 발행 전에 로컬 실행을 이미 끊는다). 그래서 계약 스위트는 발행 노드가
   듣는지를 단언하지 않는다 — 단언했다면 두 구현 중 하나가 틀린 것이 된다.
2. **EE-91 의 모양을 처음부터 피했다.** 이 컬렉션은 한 릴리스 뒤처진 노드도 읽으므로, 코덱은
   `InterruptReason.valueOf` 를 쓰지 않는다. 모르는 이름은 `TASK_CANCELLED` 로 읽고 **중지는 진행한다** — 사유는
   기록의 문구를 고를 뿐이고, 버려지면 안 되는 것은 요청이다.
3. **`subscribe` 는 스트림이 붙기 전에 돌아온다.** `MongoSessionSignalBus` 와 같은 성질이다. 기동 직후 그 창에 들어온 중지 요청은 그 노드에 닿지 않는다. 계약 스위트에는
   `awaitSubscriptionsLive()` 훅으로 드러나 있다.

확인하지 못한 것.

- **실제 소비자의 요구.** IT 가 증명한 것은 "이 구현이 SPI 의 계약을 지킨다" 이지 "이 계약이 클러스터 운영에
  충분하다" 가 아니다. 예컨대 중지 요청이 **유실**된 것을 운영자가 알 길이 고르지 않다 — watcher 가 처음부터 다시
  여는 두 경우(토큰 거절 · 커서 닫힘)는 WARN 이 남고, 기동 직후의 창(위 3)은 아무것도 남기지 않는다. 그리고 놓친
  노드의 실행은 **멈추지 않는다**(아래 리뷰 3).
- **init.js 를 다시 돌리지 않은 클러스터.** 컬렉션이 없으면 첫 `insertOne` 이 capped 가 아닌 컬렉션을 만든다 —
  동작은 하고 영원히 자란다. 런타임은 DDL 을 실행하지 않는다는 이 모듈의 규칙을 따랐고, javadoc 과 CHANGELOG 에
  적었다. 기동 시 검사는 없다.
- **replica set 장애 조치 중의 동작.** IT 는 단일 노드 replica set 이다.

### 독립 리뷰가 찾은 것 (2026-10-06) — 정상 경로는 맞았고, 복구 경로가 전부 비어 있었다

PR 을 올리기 전에 착수한 사람이 아닌 눈으로, 재현을 요구해서 리뷰를 받았다. 여섯 건이 나왔고 넷은 재현됐다.
변이 23개 가운데 일곱이 초록으로 살아남았는데, 살아남은 자리가 한곳이었다 — `close()`, 닫힌 뒤의 사용, 재연결.
결함 둘이 정확히 거기 있었다.

1. **서버가 거절한 resume token 을 영영 다시 썼다.** 토큰을 지우는 분기는 `MongoChangeStreamException` 을 잡는데,
   서버의 거절은 `MongoCommandException` 으로 온다. 그 분기는 이 목적으로는 죽은 코드였고, watcher 는 같은 토큰으로
   0.5초마다 재시도하며 **스레드는 살아 있는 채로** 아무것도 듣지 못했다. 토큰이 배달될 때만 전진했으므로(중지 요청은
   드물다) 저장된 토큰은 으레 oplog 보다 오래됐다. 이제 그 예외에서 토큰을 버리고 다시 열고, 유휴 폴링에서도 토큰을
   전진시킨다.
2. **컬렉션을 drop 하고 다시 만들면 모든 watcher 가 로그 없이 죽었다.** `$match: insert` 가 invalidate 이벤트를 걸러
   내고, 서버가 닫은 커서의 `tryNext()` 는 예외 없이 영원히 `null` 이다. 이것은 **이 변경의 문서가 스스로 안내한 복구
   절차**(init.js 를 늦게 돌린 클러스터)였다. 이제 서버 커서가 사라지면 다시 연다.
3. **"놓친 실행은 다음 스텝 경계에서 멈춘다" 는 거짓이었다.** javadoc · CHANGELOG, 그리고 이 변경 **이전부터** 있던
   `ScheduledTaskManager.broadcastStop` 의 주석과 로그 문구가 그렇게 말했다. `RoutineExecutor` 의 스텝 경계는 실행
   자신의 신호만 보고 저장소를 다시 읽지 않는다 — 놓친 실행은 남은 스텝을 **전부** 돈다. 문구를 고쳤고 동작은 그대로다.
   best-effort 배달이 괜찮게 들리던 근거가 이 문장이었다(규칙 넷 — 결론으로 인용되는 전제).
4. **`Error` 를 던지는 리스너가 watcher 를 끝냈다.** 그 스레드를 다시 띄우는 것은 없다.
5. **구독 하나를 두 번 닫으면 같은 리스너의 다른 구독까지 사라졌다** — in-memory 버스도 같았고(거기서 옮겨 온 줄이다),
   계약 스위트는 같은 리스너를 두 번 구독하지 않아 보지 못했다. 양쪽을 고치고 계약에 한 건을 더했다.
6. 문서의 작은 어긋남 넷.

고치기 전에 넷 다 빨간 테스트로 먼저 세웠다(계약 1건 + Mongo IT 4건). `awaitSubscriptionsLive()` 는 500ms 잠 대신
커서가 붙었는지를 묻는다.

**그 고침이 낸 회귀 (같은 날, 두 번째 리뷰).** 1번의 고침은 `MongoCommandException` 이면 토큰을 버렸다. 죽은 getMore ·
step-down · 권한 오류도 그 예외이고 토큰과는 무관하다 — 토큰을 버리면 "지금" 부터 다시 열려, 고치기 전에는 재개해서
되받던 요청을 잃는다. 같은 고침을 받은 `MongoSessionSignalBus` 의 리뷰(#232)가 찾았고, watcher 의 getMore 를 서버에서
죽이는 테스트로 여기서도 재현됐다(80건 중 일부 유실). 이제 서버가 `NonResumableChangeStreamError` 라벨을 붙인
오류(또는 `InvalidResumeToken`)에서만 버린다. **처방이 조건을 넓히면, 넓히기 전에 그 분기를 지나가지 않던 입력이 이제
무엇을 겪는지 본다** — 재현 테스트는 겨눈 결함(거절된 토큰)만 넣었다.

**고치지 않은 것.** 1 · 2 는 `MongoSessionSignalBus` 에 **같은 코드로** 있었다(이 변경의 본보기였다). 그쪽은 #232 가
고친다 — 세션 신호 쪽은 영향이 더 크다(인터럽트 · 축출 · 이벤트 릴레이가 그 채널이다). 살아남은 변이 가운데
`publish` 의 예외 감싸기와 insert 전용 `$match` 는 여전히 고정되어 있지 않다.

**남은 것** — Redis · Postgres. 트리거는 그대로다(그 저장소로 클러스터를 꾸리는 소비자).

---

## 4. 병렬화 대상이 넓어지면 인터럽트 승격 규칙을 다시 봐야 한다 — **열림 (트리거 대기)**

작업이 아니라 **조건부 재검토**다. 지금 할 일은 없고, 아래 전제가 깨지는 변경을 하는 사람이 §8.2 를
함께 열어야 한다는 사실만 남긴다.

**왜** — 배치 게이트 콜백은 병렬 디스패치 시 워커 스레드에서 돈다. 거기서 관측되는 인터럽트 플래그가
**그 워커에 대한 실제 인터럽트뿐**이라는 것이 §8.2 승격 규칙의 전제이고, 그 전제는
`DefaultParallelToolDispatcher` 가 `NON_INTERRUPTIBLE`·`COOPERATIVE` 도구만 병렬화하기 때문에
성립한다. `THREAD_INTERRUPT`/`EXTERNALLY_TERMINATED` 도구가 워커 풀에 들어가면 남의 플래그를 자기
것으로 읽고 턴 신호로 **승격**시킨다 — 즉 인터럽트되지 않은 턴이 인터럽트된 것으로 끝난다.

**어디** *(2026-08-28 확인)* —
`aimon-core/.../agent/tool/DefaultParallelToolDispatcher.java:316-321`
(`isParallelizableInterrupt`), 승격 쪽은 `CancellationSignals.isInterrupted(coordinator)`.

**언제 다시 볼까** — `isParallelizableInterrupt` 가 허용하는 `InterruptBehavior` 집합이 넓어질 때.
그 메서드 javadoc 이 전제를 적어 두고 있으므로, 고치는 사람이 읽게 되어 있다.

**덧붙임 (2026-10-06, EE-89).** 집합은 넓어지지 않았고, 전제에 **닿을 수 있는** 변경이 하나 생겼다. `McpTool` 은
`COOPERATIVE` 를 선언하고, 실행의 신호가 서면 **호출 중인 자기 스레드를 인터럽트**한다. 오늘은 병렬 워커에 오르지 않는다 —
`ConcurrencyBehavior` 가 기본값 `SEQUENTIAL` 이라 MCP 도구가 든 배치는 순차로 돈다(처음에는 "병렬 워커에 그대로 오른다" 고
적었고 틀렸다). MCP 도구를 `CONCURRENT_SAFE` 로 선언하는 날 이 문단이 살아난다: 그때 그 인터럽트는 "워커의 플래그는 그
워커에 대한 실제 인터럽트뿐" 이라는 문장을 글자 그대로는 깬다. 승격이 틀리지 않는다고 본 근거는 둘이다: 그 인터럽트는 **신호가 이미 선
뒤에만** 오므로 플래그를 신호로 승격해도 서 있는 신호를 다시 세울 뿐이고, 도구는 `execute` 가 돌아오기 전에 리스너를 떼고
자기가 세운 플래그를 지운다(보내는 쪽과 거두는 쪽이 배타적이라, 거둔 뒤에 워커가 다음 작업으로 그 플래그를 들고 가지
않는다). 읽은 것과 `McpToolInterruptTest`(호출 뒤에 선 신호는 스레드를 인터럽트하지 않는다)까지이고, **배치 게이트 콜백이
도는 병렬 디스패치 위에서는 돌릴 수 없었다** — 그 선언이 생길 때 함께 돌린다. 같은 방식으로 취소를 듣는 도구가 더 생기면 이 문단이 아니라 전제 쪽을
다시 쓴다.

**덧붙임 (2026-10-20, 포그라운드 Task 병렬 실행).** `EXTERNALLY_TERMINATED` 도구(`Task`)가 처음으로 **동시에** 돌게 되었지만
집합은 이번에도 넓어지지 않았다 — `isParallelizableInterrupt` 는 그대로이고 `Task` 는 공유 워커 풀에 오르지 않는다. 대신
`ConcurrencyBehavior.DEDICATED_THREAD` 를 선언하고, `DedicatedThreadDispatcher` 가 호출마다 **새로 만들고 다시 쓰지 않는**
스레드에서 돌린다. 늦게 도착한 terminator 의 interrupt 는 그 스레드와 함께 사라지므로 "워커에서 관측되는 플래그는 그 워커에
대한 실제 인터럽트뿐" 이라는 전제가 지켜진다. 허가가 없어 호출 스레드에서 inline 으로 도는 호출은 오늘과 같은 경로라 오늘의
흡수가 그대로 적용된다. 근거와 테스트는
[`../design/subagent/parallel-foreground-task.md`](../design/subagent/parallel-foreground-task.md) §2.3 · §6.7 이고, 그 변경이 남긴
늦은 interrupt 창(오늘도 있는 것)은 [`parallel-foreground-task-open-items.md`](parallel-foreground-task-open-items.md) PF-3 이다.

---

## 5. 한 항목을 못 읽으면 같은 `collect` 의 정상 항목까지 사라진다 — **닫힘** *(2026-09-06)*

2번을 닫으면서 나온 것이고, **선재 동작**이다([`README.md`](README.md) — *"항목은 착수하지 않아도 모양이
바뀐다"*). 2번이 좁힌 것은 입력 필드 하나이고, 아래는 그 옆에 그대로 남아 있다.

**무엇** — 인박스의 `collect` 가 한 항목의 디코드 실패로 배치 전체를 버리지 않게 한다. 어떤 모양이어야
하는지는 **정하지 않는다** — 아래 참조.

**왜** — 세 백엔드 전부 **디코드하기 전에** 저장소에서 지운다(§0.4 의 표). 그래서 손상된 항목 하나가
그 호출이 이미 지운 **정상 항목들까지** 데려간다 — 저장소에도 없고 아무에게도 전달되지 않는다. 제출자
입장에서는 약속받은 턴이 조용히 사라진 것이고, 재시도할 근거도 남지 않는다. 2차 리뷰가 MongoDB
실컨테이너에서 3건 중 가운데의 `initiator.type` 을 깨뜨려 재현했다 — `docs-left-in-storage=1`,
생존자는 뒤쪽 하나, 앞쪽 정상 항목은 소실.

트리거는 손상된 문서이므로 흔하지 않다. 다만 **2번이 그 확률을 낮췄지 없애지는 않았다** — 입력 필드는
이제 저하하지만 `initiator` · ~~`priority`~~ · `deliveredAt` 은 계속 던지고, 그것이 맞다(그 값들에는
옆에 놓인 대체물이 없다).

IMPORTANT: **`priority` 는 여기 있으면 안 된다** *(2026-09-06 정정)*. 코덱이 던지는 것은 맞지만
**세 백엔드가 디코드 전에 우선순위로 거르므로 어휘 밖의 값이 그 호출까지 도달하지 못한다** — Redis 는
티어가 곧 키이고, Postgres 는 `WHERE priority <= ?`, Mongo 는 `Filters.lte`. Mongo 에 `priority: 9`
문서를 심어 측정했다(`returned 2` · `docs-left-in-storage=1` — 디코드되지 않고 남았다). 그러므로 새
우선순위 티어가 만드는 것은 이 항목의 배치 소실이 아니라 **"옛 노드가 그 항목을 영원히 수집하지
않는다"** 는 별개의 조용한 고장이고, 아래 설계 문서 §9 가 범위 밖으로 내보낸다. 이 줄을 지우지 않고
취소선으로 두는 이유는 [`README.md`](README.md) 규칙 둘이다.

**어디** *(2026-09-05 확인)* — `RedisSessionInbox.collectTier` (Lua 가 배치 전체를 `XDEL` 한 뒤 디코드) ·
`PostgresSessionInbox.collect` (`commit()` 뒤 디코드 루프) · `MongoSessionInbox.collect`
(`findOneAndDelete` 를 반복하며 `out` 에 축적). 세 곳 다 `catch` 는 백엔드 예외(`RedisException` /
`SQLException` / `MongoException`)뿐이고 코덱의 `RuntimeException` 은 통과한다.

~~**처방을 적지 않는 이유**~~ — **처방이 정해졌고 들어갔다** *(2026-09-06)*.
옛 `design/session/inbox-collect-durability.md`(지금은 [`design/session/inbox.md`](../design/session/inbox.md)) 가 후보
셋을 백엔드 셋에 각각 대고 평가해 **(a) 항목 단위 격리**를 골랐고, (b)·(c) 의 기각 사유를 적었다.
남은 처방 하나(dead-letter)는 기각이 아니라 **보류**이고 재검토 트리거는 그 문서 §9 에 있다.

**무엇이 들어갔나** — 세 백엔드의 디코드가 항목 단위 `catch (RuntimeException)` 로 감싸이고, 못 읽은
항목은 `CollectedBatch.getUnreadable()` 로 돌아와 `DefaultSessionRouter.collectPending` 이
`announceTurnFailure(… UNREADABLE …)` 로 제출자에게 알린다. 드롭은 세션 id 를 실은 WARN 을 남긴다.
계약은 `aimon-session-testkit` 의 `AbstractSessionInboxDurabilityContractTest`(세 백엔드 × 5 케이스)와
`SessionRouterUnreadableEntryTest`(3 케이스)가 갖는다. `SessionInbox.collect` 의 반환 타입 변경은
공개 SPI 의 깨지는 변경이라 `CHANGELOG.md` 에 있다(`rename-maps.md` 가 아니다 — 이름은 계속 resolve
된다).

### 착수해서 알게 된 것 — 규칙 둘·셋

**① 진단은 옳았고 오히려 좁아졌다.** 이 항목이 "세 필드가 계속 던진다" 로 적은 셋 중 `priority` 는
**디코드에 닿지 않는다** — 세 백엔드가 디코드 **전에** 우선순위로 거른다. 위 취소선이 그 정정이고,
새 티어가 만드는 것은 배치 소실이 아니라 "옛 노드가 영원히 수집하지 않는" 별개의 조용한 고장이다.

**② 심각도는 이 항목이 적은 것보다 한 겹 깊었다.** 항목은 "제출자에게 전달되지 않는다" 까지 적었는데,
착수해 보니 **라우터에는 알릴 레일이 이미 있었고 못 쓴 이유는 봉투가 `collect` 안에서 파괴되기
때문**이었다(`runDrainOnly` 의 `failUndrained` 가 빈 덱을 돈다). 그래서 처방이 두 조각이 되었다 —
격리만으로는 그 레일이 여전히 비어 있다.

**③ 설계 문서 자신이 두 번 틀렸고 둘 다 측정으로 잡혔다.** 초판은 Mongo 에 "영구 head-of-line 차단" 이
있다고 적었지만 `findOneAndDelete` 가 디코드보다 앞이라 그런 차단은 없었다(그래서 (b) 기각 근거가
반대 부호로 적혀 있었다). 그리고 A2 의 주소를 검증하는 `TurnId` 로 실으려 했는데, 그것은 이 설계가
§1 에서 세운 규칙("경계는 예외 타입이 아니라 항목")을 스스로 어기는 것이었다. 둘 다 설계 문서에
정정과 함께 남아 있다.

**④ 구현이 새로 알려 준 함정 하나.** 공유 계약 스위트에서 로그 캡처를 `@BeforeEach` 에 두면 안 된다 —
JUnit 이 상위 클래스의 것을 먼저 돌리므로 그 시점에 서브클래스는 컨테이너를 아직 배선하지 않았다.

**남은 것** — 못 읽은 항목의 **바이트**는 복구되지 않는다. 그것이 (c) 이고 보류다. 재검토 트리거:
운영에서 인박스 디코드 실패가 **반복** 관측될 때, 또는 dead-letter 를 읽는 소비자가 실제로 생길 때.

---

## 6. openai-java 의 응답 body close 는 아직 reader 와 경합한다 — 업스트림에 올릴 것인가 — **열림 (결정 대기)**

**무엇을** — openai-java 에, anthropic-java 어댑터의 `ResponseBodyInputStream`(read 가 진행 중이면 body 대신
`Call` 을 취소하고 아니면 body 를 닫는 race-safe close)에 해당하는 수정을 이슈나 PR 로 올릴지 정한다. 들어가면
`OpenAIAbortableHttpClient` 는 자체 OkHttp 전송을 버리고 Anthropic 과 같은 데코레이터 모양으로 줄어든다.

**왜** — `aimon-llm-openai` 가 자체 전송을 들고 있는 유일한 이유다. SDK 어댑터는 응답 `close()` 가 `body!!.close()`
라 소비 스레드의 read 아래에서 소켓을 읽고(`Unbalanced enter/exit`), `okhttp3.Call` 을 밖에 내놓지 않는다. 복제한
전송은 SDK 를 올릴 때마다 어댑터의 변경(타임아웃 헤더 · 리다이렉트 · 프록시 · Azure 인터셉터)을 다시 대조해야
하는 표면이다. 2026-10-20 의 최신 4.86.0(2026-10-19 배포)에도 같은 수정은 없다. 저장소 밖의 일이라 누군가 맡아야
한다.

**어디** *(2026-10-20 확인)* — `modules/aimon-llm-openai/.../OpenAIAbortableHttpClient.java` 클래스 javadoc,
[`design/llm/cancellation.md`](../design/llm/cancellation.md#47-근거-사실--sdk-와-okhttp-에서-확인한-것) §4.7 (b) · §9.

**언제 다시 볼까** — openai-java 를 올릴 때마다 `openai-java-client-okhttp` 의 `OkHttpClient.kt` 에서
`Response.toHttpResponse()` 의 `close()` 가 여전히 `body!!.close()` 인지 본다. 아니게 되는 날 자체 전송을 지운다. 같은 자리에서
자체 전송이 복제한 목록([`design/llm/cancellation.md`](../design/llm/cancellation.md#47-근거-사실--sdk-와-okhttp-에서-확인한-것) §4.7 (e))도 어댑터와 다시 대조한다.

**재확인 (2026-12-19).** openai-java 4.101.0 의 `OkHttpClientKt$toHttpResponse$1.close()` 도 여전히 `body!!.close()` 다
(바이트코드로 확인). 자체 전송은 그대로 둔다.

---

## 7. SDK 의 backoff sleep 중에 온 취소는 sleep 이 끝나야 돌아온다 — **열림 (트리거 대기)**

**무엇을** — 결정 항목이다. Anthropic 배포에서 `Retry-After` 대기 중의 즉시 취소가 필요한지, 필요하면 SDK
`maxRetries(0)` + 게이트웨이 재시도(이미 문서화된 권고)로 갈지 아니면 호출별 상관 설계를 갖춘 wakeable `Sleeper` 를
만들지 정한다.

**왜** — 5xx/429/`IOException` 뒤 SDK 의 `RetryingHttpClient` 는 동기 `Sleeper.sleep()` 으로 쉰다. 그동안 도착한
취소는 전송 훅이 **다음 시도**를 거부하는 것으로 관측되므로 요청은 나가지 않지만, 호출은 backoff 가 끝나야
돌아온다 — OpenAI 는 최대 8초(`MAX_RETRY_DELAY`), Anthropic 은 `Retry-After` 가 말하는 만큼. `Sleeper` 에는 요청
맥락이 없어 어느 호출의 취소인지 모르고, 클라이언트 전체를 깨우면 다른 호출의 `Retry-After` 대기까지 짧아진다.
드물다(실패한 시도 뒤에만) — 그래서 받아들였다.

**어디** *(2026-10-20 확인)* — [`design/llm/cancellation.md`](../design/llm/cancellation.md) §4.4.

**언제 다시 볼까** — 운영에서 취소 뒤 수 초의 지연이 `Retry-After` 대기와 겹쳐 관측될 때.

---

## 8. 자체 OpenAI 전송은 Azure 의 cross-origin `api-key` 리다이렉트를 복제하지 않았다 — **닫힘** *(2026-12-19)*

**무엇을** — Azure OpenAI 가 지원 배포인지 확인한다. 그렇다면 SDK 어댑터의 `apiKeyRedirectInterceptor`(cross-origin
리다이렉트에서 `api-key` 헤더를 떼는 네트워크 인터셉터)와 같은 것을 `OpenAIAbortableHttpClient` 에 넣는다. 아니면
"지원하지 않는다" 를 적고 닫는다.

**왜** — 그 인터셉터는 SDK 의 Kotlin `internal` 이라 재사용할 수 없고, `OpenAIConfig` 에 Azure 표면이 없어
도달 불가로 보고 복제하지 않았다. OkHttp 는 cross-origin 리다이렉트에서 `Authorization` 만 벗기고 `api-key` 는
자격 증명으로 알지 못하므로, Azure 배포가 생기면 키가 리다이렉트를 따라가는 쪽이 문제다. 이 차이는 취소 경로만의
것이 아니다 — `LlmCancellation.none()` 으로 부른 비취소 호출도 이 전송을 지나므로, 이 모듈의 설정에서 SDK 어댑터와
동작이 같을 뿐 같은 코드는 아니고, 어댑터에 들어오는 수정을 SDK 업그레이드로 물려받지도 못한다.

**어디** *(2026-10-20 확인)* — `OpenAIAbortableHttpClient` 클래스 javadoc, [`design/llm/cancellation.md`](../design/llm/cancellation.md#47-근거-사실--sdk-와-okhttp-에서-확인한-것) §4.4 · §4.7 (e).

**언제 다시 볼까** — `OpenAIConfig` 에 Azure 설정이 들어오거나 `baseUrl` 이 Azure 를 가리키는 배포가 생길 때.
그리고 openai-java 를 올릴 때마다 — `openai-java-client-okhttp` 의 `OkHttpClient.kt` 를 이 전송과 다시 대조한다
(인터셉터 · 타임아웃 헤더 · 리다이렉트 · 오류 래핑). 6번의 점검과 같은 자리다.

**재대조 (2026-12-19).** openai-java 4.101.0 의 어댑터(`OkHttpClient` · `OkHttpClientKt`)를 바이트코드로 이 전송과 대조했다.
같다 — `retryOnConnectionFailure(false)`, 리다이렉트, 네 timeout 과 요청별 덮어쓰기, per-host 한도, 두
`X-Stainless-*-Timeout` 헤더(이미 있으면 넣지 않음), `IOException` → `OpenAIIoException("Request failed")`, 닫을 때 풀 비우기와
캐시 닫기. 4.78.1 이후 어댑터에 생긴 것은 셋이고 모두 `OpenAIConfig` 가 노출하지 않는 표면이다 — 프록시 인증
(`Proxy-Authorization` 보존 · CONNECT 가드), mTLS(X.509) 전송, `RequestOptions.disableTelemetry`(참이면 timeout 헤더를 뺀다.
이 모듈은 설정하지 않는다). Azure `api-key` 인터셉터(`addNetworkInterceptor`)는 그대로 있고 여기는 여전히 복제하지 않았다 —
이 항목의 결정은 그대로 열려 있다. 목록은 [`design/llm/cancellation.md`](../design/llm/cancellation.md#47-근거-사실--sdk-와-okhttp-에서-확인한-것) §4.7 (e).


**닫음 (2026-12-19).** 결정(메인테이너): 인터셉터를 넣는다. `OpenAIAbortableHttpClient` 가 어댑터와 같은 규칙의 네트워크
인터셉터(`dropKeysAcrossOrigins`)를 단다 — 현재 요청의 scheme · host · port 가 호출을 시작한 요청과 다르면 `Authorization` 과
`api-key` 를 뗀다. 어댑터의 프록시 자격 증명 처리는 이 모듈에 프록시 설정이 없어 옮기지 않았다.
`OpenAIAbortableHttpClientRedirectTest` 가 두 로컬 서버 사이의 307 로 고정한다 — 다른 origin 으로는 두 헤더가 가지 않고 같은
origin 안에서는 둘 다 간다. 인터셉터를 빼면 다른 origin 쪽에 `api-key` 가 그대로 도착해 테스트가 실패하는 것도 확인했다(OkHttp 는
`Authorization` 만 뗀다). 어댑터와의 재대조는 6번의 점검과 함께 계속한다 — 목록은
[`design/llm/cancellation.md`](../design/llm/cancellation.md#47-근거-사실--sdk-와-okhttp-에서-확인한-것) §4.7 (e).
---

## 9. Chat Completions 의 `finish_reason` 뒤 끊김은 usage 없는 정상 응답이다 — **열림 (결정됨이되 재검토 트리거 대기)**

**무엇을** — 토큰이 살아 있는데 `finish_reason` 청크와 usage 청크 사이에서 전송이 끊기면 지금은 텍스트를 온전한
답으로 돌려주고 usage 는 비운다(WARN). 설계 리뷰가 제안한 좁은 규칙 — 토큰이 살아 있는 동안은 usage 청크(또는
`[DONE]`)까지를 terminal 로 보고, 그 전의 끊김은 전처럼 provider 실패로 두어 게이트웨이가 재시도하게 한다 — 로
바꿀지 정한다.

**왜** — 두 성질이 맞선다. 지금 규칙은 온전한 답을 재시도하지 않는다(두 번째 전체 응답은 두 번째 과금이다). 좁은
규칙은 미터링을 지키되 그 경로에서 게이트웨이가 온전한 답을 다시 받는다. 세 매퍼의 규칙을 하나로 두려고 — 종료
이벤트가 정하고 토큰은 정하지 않는다 — 전자를 택했다. usage 가 비는 폴백 자체는 [`design/llm/cancellation.md`](../design/llm/cancellation.md)
§4.3 이 라우팅 경로에 이미 받아들인 것이고, 그것을 취소 없는 전송 실패로 넓힌 것이 이 결정이다.

**어디** *(2026-10-20 확인)* — `OpenAIStreamingMapper.consume`, [`design/llm/cancellation.md`](../design/llm/cancellation.md)
§4.1.

**언제 다시 볼까** — 취소되지 않은 호출에서 usage 가 빈 응답이 운영에서 관측되고 그것이 과금 정합성 문제로 번질
때. 그때 바꾸는 것은 `OpenAIStreamingMapper` 의 terminal 판정 한 줄과 `cancellation.md` §4.1 의 Chat 문단이다.

---

## 10. 중단 설명(detail)은 세션 경로에만 실린다 — 스케줄 취소와 cascade 는 싣지 않는다 — **열림 (트리거 대기)**

**무엇을** — 2026-11-17 에 중단 요청에 자유 텍스트 설명(`detail`)을 붙일 수 있게 했다
([`design/agent-execution/interrupt.md`](../design/agent-execution/interrupt.md) §3.1). 실린 경로는
`InterruptCoordinator` · `LiveSession` · `SessionRouter`(노드 간 `INTERRUPT` 신호 포함) · `AimonSessions` 와 종단 이벤트
`ExecutionCompleted` 다. 싣지 않은 경로가 둘이고, 실행 결과에도 실리지 않는다.

- **스케줄 취소** — `ScheduledTaskManager.cancel*` · `RoutineExecutor.interrupt` · `ScheduledTaskInterruptBus`(Mongo 코덱 포함) ·
  `TaskInterruptedEvent` · `RoutineResult`. 취소 tombstone 과 노드 간 버스 레코드까지 필드가 늘어야 한다.
- **cascade** — 부모 실행이 끊길 때 자식 coordinator 는 `PARENT_CANCELLED` 만 받는다(서브에이전트, 워크플로, `ExecuteCode`
  브리지, GraalJS). 부모의 설명은 자식으로 내려가지 않는다.
- **실행 결과** — `AgentExecutionResult` 는 여전히 `CompletionReason.INTERRUPTED` 만 말한다. 동기 호출자(`LiveSession.submit`,
  CLI)가 이유와 설명을 알려면 `ExecutionCompleted` 이벤트를 구독해야 한다.

**왜** — 관측용 첫 판의 범위를 사용자가 직접 거는 중단으로 좁혔다. 스케줄 취소는 오늘 요청자가 이유를 말할 진입점 자체가
없고(`cancel(taskId)` 는 `TASK_CANCELLED` 고정), cascade 는 자식의 종단 이벤트가 부모의 것과 따로 관측될 때에야 설명이 필요하다.
둘 다 소비자가 없는 필드를 와이어에 먼저 넣는 일이 된다.

**어디** *(2026-11-17 확인)* — `ScheduledTaskManager.java:552` · `:585` · `:645`(`TASK_CANCELLED` 고정),
`ScheduledTaskInterruptCodec.encode`, `DefaultSubagentExecutor.java:551` · `RunControl.java:59`(`PARENT_CANCELLED`).

**언제 다시 볼까** — 스케줄 태스크 취소 API 에 사유 입력을 받자는 요구가 생기거나, 자식 실행(서브에이전트·워크플로)의 종단
이벤트를 부모와 따로 렌더하는 소비자가 생기거나, 이벤트를 구독하지 않는 동기 호출자가 중단 이유를 보여 줘야 할 때.

---

## 11. `LlmCancellation.onCancel` 은 등록을 뗄 수 없다 — **열림 (트리거 대기)**

**무엇을** — `CancellationSignal.onCancel` 처럼 `LlmCancellation.onCancel` 도 `Registration` 을 돌려주게 할지 정한다. 공개 SPI
변경이다.

**왜** — 지금은 필요가 없다. 실행기의 브릿지는 실행당 리스너 하나가 호출마다 레버를 바꿔 끼우고, abort 객체는 자기 호출의
레버만 쥐므로 늦은 abort 가 다음 호출을 끊지 않는다([`design/llm/cancellation.md`](../design/llm/cancellation.md) §4.5 · §6).
짧게 사는 등록을 토큰에 직접 거는 호출자가 생기면 그 등록이 토큰만큼 산다. abort/close 분리 계획(지금은 삭제 — 원문은
`git show 41b08e84:docs/design/llm/cancellation-abort-close.md` §3)이 후속으로 미뤘고 어디에도 등록되지 않았던 것을 2026-12-19
에 올렸다.

**어디** *(2026-12-19 확인)* — `LlmCancellation#onCancel`(반환형 `void`), `SignalBackedLlmCancellation`,
[`design/llm/cancellation.md`](../design/llm/cancellation.md) §11.

**언제 다시 볼까** — 실행기 브릿지 밖에서 `LlmCancellation` 에 호출 단위 리스너를 거는 코드가 생길 때.
