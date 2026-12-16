package at.aimon.session.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Freezes {@code db/postgres/V5__turn_resume_ledger.sql} the way {@link PostgresWakeLedgerSchemaFreezeTest} freezes
 * V4: the whole file is written out as a literal, so a rename that moves the DDL and the SQL constants of
 * {@link PostgresTurnResumeLedger} together still fails here instead of leaving deployed databases behind.
 */
@DisplayName("V5__turn_resume_ledger.sql — schema identifiers frozen")
class PostgresTurnResumeLedgerSchemaFreezeTest {

    private static final String DDL_RESOURCE = "/db/postgres/V5__turn_resume_ledger.sql";

    @Test
    @DisplayName("the turn_resume_ledger table, its columns, its key and its index are frozen")
    void turnResumeLedgerTableIsFrozen() throws IOException {
        final String ddl;
        try (InputStream in = getClass().getResourceAsStream(DDL_RESOURCE)) {
            Objects.requireNonNull(in, "resource not on classpath: " + DDL_RESOURCE);
            ddl = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        final String flattened = ddl.replaceAll("--[^\\n]*", "").replaceAll("\\s+", " ").toLowerCase(Locale.ROOT)
                .trim();
        assertThat(flattened).isEqualTo("create table if not exists turn_resume_ledger ( session_id text primary key,"
                + " generation text not null, agent_ref text not null, context_discriminator text,"
                + " reason text not null, interrupted_at timestamptz not null, interrupted_by text,"
                + " attempts integer not null, state text not null, due_at timestamptz not null,"
                + " updated_at timestamptz not null ); create index if not exists turn_resume_ledger_due_at"
                + " on turn_resume_ledger (due_at);");
    }
}
