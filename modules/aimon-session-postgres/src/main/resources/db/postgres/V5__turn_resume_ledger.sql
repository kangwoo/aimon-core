-- aimon-session-postgres V5: the turns a shutdown cut, waiting to be resumed (TurnResumeLedger).
-- Apply once per environment, after V1 to V4, via:
--   psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f V5__turn_resume_ledger.sql
-- See docs/design/session/turn-resume.md §5.1. The runtime never executes DDL; this file is operator-applied.
-- Needed only when cut turns are resumed and the ledger is shared between nodes (PostgresTurnResumeLedger).
--
-- FROZEN from its first deployment on, like V1 to V4 -- PostgresTurnResumeLedgerSchemaFreezeTest pins it.

-- 셧다운이 끊은 턴 하나를 재개할 때까지 들고 있는 행. generation 은 등록마다 새로 만드는 이름으로, 재개기의 모든
-- 변경이 이것을 비교한다. context_discriminator 와 interrupted_by 는 없을 수 있다. reason 은 InterruptReason 의
-- 와이어 이름, state 는 PENDING · SUBMITTED 다. due_at 은 다음에 볼 시각이자 노드의 claim 이 끝나는 시각이라,
-- findDue 는 due_at 인덱스 하나에 대한 범위 질의다. 갱신은 행 잠금(SELECT ... FOR UPDATE) 아래 READ COMMITTED
-- 한 트랜잭션이고, 행이 없으면 아무것도 쓰지 않는다. updated_at 은 관측용이다 — 오래된 행은 재개기의 나이 검증이 지운다.
CREATE TABLE IF NOT EXISTS turn_resume_ledger (
    session_id            text        PRIMARY KEY,
    generation            text        NOT NULL,
    agent_ref             text        NOT NULL,
    context_discriminator text,
    reason                text        NOT NULL,
    interrupted_at        timestamptz NOT NULL,
    interrupted_by        text,
    attempts              integer     NOT NULL,
    state                 text        NOT NULL,
    due_at                timestamptz NOT NULL,
    updated_at            timestamptz NOT NULL
);

CREATE INDEX IF NOT EXISTS turn_resume_ledger_due_at ON turn_resume_ledger (due_at);
