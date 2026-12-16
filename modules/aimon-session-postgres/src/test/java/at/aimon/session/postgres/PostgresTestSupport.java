package at.aimon.session.postgres;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Properties;

import javax.sql.DataSource;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Shared test infrastructure: singleton Postgres container, helpers for HikariCP {@link DataSource} construction, and
 * {@code TRUNCATE} between tests so each test sees a clean schema.
 *
 * <p>
 * The DDL in {@code src/main/resources/db/postgres/} ({@code V1__init.sql}, then {@code V2__session_log_segment.sql},
 * then {@code V3__session_record_owner.sql}, then {@code V4__wake_ledger.sql}, then {@code V5__turn_resume_ledger.sql},
 * in the order operators apply them) is applied here — and only here — at static-init time via plain JDBC. Production
 * code never executes DDL.
 */
public final class PostgresTestSupport {

    public static final PostgreSQLContainer<?> PG;

    private static final HikariDataSource SHARED;

    static {
        PG = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));
        PG.start();
        applySchema(PG, "/db/postgres/V1__init.sql");
        applySchema(PG, "/db/postgres/V2__session_log_segment.sql");
        applySchema(PG, "/db/postgres/V3__session_record_owner.sql");
        applySchema(PG, "/db/postgres/V4__wake_ledger.sql");
        applySchema(PG, "/db/postgres/V5__turn_resume_ledger.sql");
        SHARED = buildHikari(PG, 8);
    }

    private PostgresTestSupport() {
    }

    public static DataSource dataSource() {
        return SHARED;
    }

    public static HikariDataSource isolatedDataSource(int maxPoolSize) {
        return buildHikari(PG, maxPoolSize);
    }

    public static String jdbcUrl() {
        return PG.getJdbcUrl();
    }

    public static Properties listenConnectionProps() {
        final Properties p = new Properties();
        p.setProperty("user", PG.getUsername());
        p.setProperty("password", PG.getPassword());
        p.setProperty("ApplicationName", "aimon-session-postgres-test-listen");
        return p;
    }

    /** Wipes every table this module owns. Call from {@code @BeforeEach} so tests are isolated. */
    public static void truncateAll() {
        try (Connection c = SHARED.getConnection(); Statement s = c.createStatement()) {
            s.execute("TRUNCATE conversation_lock, conversation_lock_fence, conversation_signal, "
                    + "conversation_inbox, idempotency_entry, background_task, session_record, "
                    + "session_log_segment, wake_ledger, turn_resume_ledger RESTART IDENTITY");
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to truncate test tables", e);
        }
    }

    private static HikariDataSource buildHikari(PostgreSQLContainer<?> pg, int maxPoolSize) {
        final HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(pg.getJdbcUrl());
        cfg.setUsername(pg.getUsername());
        cfg.setPassword(pg.getPassword());
        cfg.setMaximumPoolSize(maxPoolSize);
        cfg.setMinimumIdle(1);
        cfg.setConnectionTimeout(5_000L);
        cfg.setPoolName("aimon-test-" + System.identityHashCode(pg) + "-" + maxPoolSize);
        return new HikariDataSource(cfg);
    }

    private static void applySchema(PostgreSQLContainer<?> pg, String resource) {
        final String sql = readResource(resource);
        try (Connection c = java.sql.DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
                Statement s = c.createStatement()) {
            s.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to apply schema " + resource, e);
        }
    }

    private static String readResource(String resource) {
        try (InputStream in = PostgresTestSupport.class.getResourceAsStream(resource)) {
            Objects.requireNonNull(in, "resource not on classpath: " + resource);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + resource, e);
        }
    }
}
