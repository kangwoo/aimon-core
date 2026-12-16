package at.aimon.session.mongodb;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.bson.Document;
import org.testcontainers.containers.MongoDBContainer;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.CreateCollectionOptions;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;

import at.aimon.session.mongodb.internal.DocumentKeys;

/**
 * Shared test infrastructure: singleton MongoDB replica-set container, helpers for {@link MongoClient} /
 * {@link MongoDatabase} lifecycle, and a {@code dropAndApplyDdl} hook between tests so each test sees a clean
 * collection state. The DDL applied here mirrors {@code db/mongodb/init.js} — production runtime never executes
 * the JS script (operators apply it once per cluster), but the tests need the schema in place before exercising
 * the SPI.
 */
public final class MongoTestSupport {

    public static final String DATABASE_NAME = "aimon_session_test";

    public static final MongoDBContainer MONGO;

    private static final MongoClient SHARED_CLIENT;

    static {
        // MongoDBContainer auto-runs `rs.initiate()` on startup, giving Change Streams what they need.
        // 6.0 rather than a newer server on purpose: 7.0 accepts an empty subdocument in a pipeline $set where 6.0
        // rejects it, so a 7.0-only suite hid an inbox delivery bug that broke on 6.0 deployments.
        MONGO = new MongoDBContainer("mongo:6.0").withStartupTimeout(java.time.Duration.ofMinutes(2));
        MONGO.start();
        SHARED_CLIENT = MongoClients.create(MONGO.getReplicaSetUrl(DATABASE_NAME));
    }

    private MongoTestSupport() {
    }

    public static String connectionString() {
        return MONGO.getReplicaSetUrl(DATABASE_NAME);
    }

    public static MongoClient newClient() {
        return MongoClients.create(connectionString());
    }

    public static MongoDatabase sharedDatabase() {
        return SHARED_CLIENT.getDatabase(DATABASE_NAME);
    }

    /**
     * Drops any existing collections and reapplies the DDL from {@code init.js} (translated to driver calls). Tests
     * call this in {@code @BeforeEach} so each run starts from a known schema.
     */
    public static void dropAndApplyDdl() {
        final MongoDatabase db = sharedDatabase();
        for (String name : List.of(DocumentKeys.COLL_LOCKS, DocumentKeys.COLL_INBOX, DocumentKeys.COLL_IDEMPOTENCY,
                DocumentKeys.COLL_SIGNALS, DocumentKeys.COLL_BACKGROUND_TASK, DocumentKeys.COLL_SESSION_RECORDS,
                DocumentKeys.COLL_SESSION_LOG_SEGMENTS, DocumentKeys.COLL_SCHEDULED_TASK_INTERRUPTS,
                DocumentKeys.COLL_WAKE_LEDGER, DocumentKeys.COLL_TURN_RESUME_LEDGER, DocumentKeys.COLL_SCHEDULED_TASKS,
                DocumentKeys.COLL_SCHEDULED_EXECUTION_GUARDS)) {
            try {
                db.getCollection(name).drop();
            } catch (RuntimeException ignored) {
                // collection may not exist — drop is best-effort
            }
        }

        db.createCollection(DocumentKeys.COLL_LOCKS);
        db.createCollection(DocumentKeys.COLL_INBOX);
        db.createCollection(DocumentKeys.COLL_IDEMPOTENCY);
        db.createCollection(DocumentKeys.COLL_SIGNALS,
                new CreateCollectionOptions().capped(true).sizeInBytes(64L * 1024L * 1024L));
        db.createCollection(DocumentKeys.COLL_SCHEDULED_TASK_INTERRUPTS,
                new CreateCollectionOptions().capped(true).sizeInBytes(1024L * 1024L));
        db.createCollection(DocumentKeys.COLL_BACKGROUND_TASK);
        // No index: every access is by _id, and listSessionIds is a full scan either way. init.js creates it for the
        // same reason it creates the others — so an operator sees the collection before the first session lands in it.
        db.createCollection(DocumentKeys.COLL_SESSION_RECORDS);
        db.createCollection(DocumentKeys.COLL_SESSION_LOG_SEGMENTS);
        // Spelled out for the same reason as the inbox index below.
        db.getCollection(DocumentKeys.COLL_SESSION_LOG_SEGMENTS).createIndex(Indexes.ascending("sessionId"),
                new IndexOptions().name("by_session"));

        db.createCollection(DocumentKeys.COLL_SCHEDULED_EXECUTION_GUARDS);
        db.createCollection(DocumentKeys.COLL_SCHEDULED_TASKS);
        // Spelled out for the same reason as the inbox index below.
        db.getCollection(DocumentKeys.COLL_SCHEDULED_TASKS).createIndex(Indexes.ascending("owner.type", "owner.id"),
                new IndexOptions().name("by_owner"));
        db.getCollection(DocumentKeys.COLL_SCHEDULED_TASKS).createIndex(Indexes.ascending("enabled"),
                new IndexOptions().name("by_enabled"));

        final MongoCollection<Document> inbox = db.getCollection(DocumentKeys.COLL_INBOX);
        // Spelled out rather than built from DocumentKeys: this index mirrors the one operators applied from init.js,
        // and going through the constant would make it follow a rename of the Java identifier while the deployed index
        // stayed put — the integration tests would keep passing against an index production does not have.
        inbox.createIndex(Indexes.ascending("conversationId", "priority", "deliveredAt"),
                new IndexOptions().name("by_conv_priority_fifo"));

        final MongoCollection<Document> idem = db.getCollection(DocumentKeys.COLL_IDEMPOTENCY);
        idem.createIndex(Indexes.ascending(DocumentKeys.F_EXPIRES_AT),
                new IndexOptions().name("ttl_expires_at").expireAfter(0L, TimeUnit.SECONDS));
        idem.createIndex(Indexes.ascending(DocumentKeys.F_STATUS, DocumentKeys.F_LAST_TOUCHED_AT),
                new IndexOptions().name("by_status_touch"));

        final MongoCollection<Document> tasks = db.getCollection(DocumentKeys.COLL_BACKGROUND_TASK);
        tasks.createIndex(Indexes.ascending(DocumentKeys.F_STATE), new IndexOptions().name("by_state"));
        tasks.createIndex(Indexes.ascending(DocumentKeys.F_CONTEXT_ID), new IndexOptions().name("by_context"));

        // Spelled out for the same reason as the inbox index: it mirrors the one init.js declares.
        db.createCollection(DocumentKeys.COLL_WAKE_LEDGER);
        db.getCollection(DocumentKeys.COLL_WAKE_LEDGER).createIndex(Indexes.ascending("expiresAt"),
                new IndexOptions().name("ttl_expires_at").expireAfter(0L, TimeUnit.SECONDS));

        // Spelled out for the same reason as the inbox index: it mirrors the ones init.js declares.
        db.createCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER);
        db.getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER).createIndex(Indexes.ascending("dueAt"),
                new IndexOptions().name("by_due_at"));
        db.getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER).createIndex(Indexes.ascending("expiresAt"),
                new IndexOptions().name("ttl_expires_at").expireAfter(0L, TimeUnit.SECONDS));
    }
}
