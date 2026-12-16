// init.js — apply with: mongosh "<connection-uri>" db/mongodb/init.js
//
// Creates collections and indexes for aimon-session-mongodb. Idempotent. The runtime
// never executes this script; ops applies it once per cluster (and re-runs after schema bumps).
//
// All names are configurable via the manager builder; if you override them, edit this script
// to match before applying.

const dbName = "aimon_session";
const target = db.getSiblingDB(dbName);

// --- collections -------------------------------------------------------------
//
// db.createCollection is idempotent in mongosh as long as the options match;
// wrap each in a defensive listCollections check so re-runs are clean.

const ensureCollection = (name, opts) => {
    const exists = target.getCollectionInfos({ name: name }).length > 0;
    if (!exists) {
        target.createCollection(name, opts || {});
    }
};

ensureCollection("conversation_locks");
ensureCollection("conversation_inbox");
ensureCollection("idempotency_entries");
ensureCollection("conversation_signals", { capped: true, size: 64 * 1024 * 1024 });
ensureCollection("background_task");

// wake_ledger holds the idle-session waker's caps (MongoWakeLedger), one document per session. Needed only
// when idle-session waking is on with a shared ledger. A document expires a day after its last write
// (expiresAt, set by the ledger): by then its hour window is empty and only its streak is forgotten.
ensureCollection("wake_ledger");
target.wake_ledger.createIndex(
    { expiresAt: 1 },
    { name: "ttl_expires_at", expireAfterSeconds: 0 }
);

// turn_resume_ledger holds the turns a shutdown cut, one document per session, until a node resumes them
// (MongoTurnResumeLedger). Needed only when cut turns are resumed with a shared ledger. by_due_at answers
// findDue as one range query; a document expires a day after its last write (expiresAt, set by the ledger),
// by which time it is past any resume age bound.
ensureCollection("turn_resume_ledger");
target.turn_resume_ledger.createIndex(
    { dueAt: 1 },
    { name: "by_due_at" }
);
target.turn_resume_ledger.createIndex(
    { expiresAt: 1 },
    { name: "ttl_expires_at", expireAfterSeconds: 0 }
);

// scheduled_task_interrupts is the change-stream channel for MongoScheduledTaskInterruptBus: one tiny
// document per stop request. Capped so it never needs sweeping; nodes read the requests from the change
// stream, not from the collection, so the size bounds storage only (1 MiB is several thousand requests).
// Create it BEFORE the first publish — an insert into a missing collection creates an uncapped one that
// grows without bound. Dropping and recreating it while nodes run is safe: each watcher reopens.
ensureCollection("scheduled_task_interrupts", { capped: true, size: 1024 * 1024 });

// session_records is the one collection named for the session rather than the conversation. The
// "conversation_*" spellings above are contracts with documents already on disk; this collection
// had none when it was added, so it got the name the code uses. It is frozen from here on all the
// same — MongoSchemaFreezeTest pins it, because from the first deployment there is data behind it.
ensureCollection("session_records");

// session_log_segments holds the sealed ranges of session logs, one document per segment. Named for the
// session for the same reason as session_records, and frozen from its first deployment on.
ensureCollection("session_log_segments");

// scheduled_tasks holds one document per scheduled task (MongoScheduledTaskRepository), keyed by task id.
ensureCollection("scheduled_tasks");

// scheduled_execution_guards holds one document per task that ever fired (MongoScheduledExecutionGuard): the live
// lease, and the last slot that began. Do NOT add a TTL index: losing a document forgets the slot, and a late fire of
// an occurrence that already ran would run it again. Every access is by _id, so it needs no index either.
ensureCollection("scheduled_execution_guards");

// --- indexes -----------------------------------------------------------------
//
// createIndex is idempotent when the spec + name match; we always pass an explicit
// name so a future bump is an explicit drop+recreate rather than silent rename.

target.conversation_inbox.createIndex(
    { conversationId: 1, priority: 1, deliveredAt: 1 },
    { name: "by_conv_priority_fifo" }
);

target.idempotency_entries.createIndex(
    { expiresAt: 1 },
    { name: "ttl_expires_at", expireAfterSeconds: 0 }
);

target.idempotency_entries.createIndex(
    { status: 1, lastTouchedAt: 1 },
    { name: "by_status_touch" }
);

// background_task: Task.list scans the whole collection and filters in the store, but the
// state / contextId indexes keep the common scoped listings (by state, by owning context) cheap.

target.background_task.createIndex(
    { state: 1 },
    { name: "by_state" }
);

target.background_task.createIndex(
    { contextId: 1 },
    { name: "by_context" }
);

// session_log_segments: every read, list and delete is scoped by sessionId.

target.session_log_segments.createIndex(
    { sessionId: 1 },
    { name: "by_session" }
);

// scheduled_tasks: listings are per owner, and the engine reads every enabled task once at start.

target.scheduled_tasks.createIndex(
    { "owner.type": 1, "owner.id": 1 },
    { name: "by_owner" }
);

target.scheduled_tasks.createIndex(
    { enabled: 1 },
    { name: "by_enabled" }
);

// --- replica-set sanity check -----------------------------------------------
//
// Change Streams (signal bus, scheduled-task interrupt bus) need a replica set. Print a clear error if the
// admin forgot to rs.initiate(); the script itself does not initiate.

try {
    const status = db.adminCommand({ replSetGetStatus: 1 });
    if (status.ok !== 1) {
        print("WARNING: not a replica set — aimon-session-mongodb signal bus will fail.");
        print("  Run: rs.initiate() (single-node) or configure a real replica set.");
    }
} catch (e) {
    print("WARNING: replSetGetStatus failed (" + e.message + ") — change streams require a replica set.");
    print("  Run: rs.initiate() (single-node) or configure a real replica set.");
}

print("aimon-session-mongodb init.js applied to '" + dbName + "'.");
