package at.aimon.session.mongodb;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

import org.bson.Document;
import org.bson.conversions.Bson;

import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import at.aimon.session.mongodb.internal.DocumentKeys;

/**
 * MongoDB-backed {@link TurnResumeLedger}: the turns a shutdown cut, waiting for any node's resumer (turn-resume design
 * §5.1).
 *
 * <p>
 * One document per session in {@code turn_resume_ledger}, keyed by the session id. {@link #findDue} is one range query
 * on the {@code by_due_at} index declared in {@code init.js}. {@link #register} is an upsert that replaces every field
 * and increments a {@code version} field. {@link #update} is an optimistic compare-and-set on that version: it reads
 * the document, applies the change in Java and replaces (or deletes) the document only while its version is still the
 * one it read; a refused write reads again and retries. It never inserts — with no document it returns at once.
 *
 * <p>
 * Every write sets {@code expiresAt} to the write time plus the expiry ({@link #DEFAULT_TTL} unless given), and the
 * {@code ttl_expires_at} index declared in {@code init.js} removes the document after it — an entry left that long is
 * past any resume age bound. Instants are stored as BSON dates, so they keep millisecond precision. All backend errors
 * surface as {@link IllegalStateException}.
 */
public final class MongoTurnResumeLedger implements TurnResumeLedger {

    /** Default expiry of a session's document after its last write. */
    public static final Duration DEFAULT_TTL = Duration.ofDays(1);

    static final String F_GENERATION = "generation";
    static final String F_AGENT_REF = "agentRef";
    static final String F_CONTEXT_DISCRIMINATOR = "contextDiscriminator";
    static final String F_REASON = "reason";
    static final String F_INTERRUPTED_AT = "interruptedAt";
    static final String F_INTERRUPTED_BY = "interruptedBy";
    static final String F_ATTEMPTS = "attempts";
    static final String F_STATE = "state";
    static final String F_DUE_AT = "dueAt";
    static final String F_VERSION = "version";
    static final String F_EXPIRES_AT = "expiresAt";

    // Contention on one session is a few nodes claiming it and the router registering a new generation.
    private static final int MAX_CAS_ATTEMPTS = 200;

    private final MongoCollection<Document> collection;
    private final Duration ttl;
    private final Clock clock;

    /**
     * Creates a ledger over {@code turn_resume_ledger} with the default expiry and the system UTC clock.
     *
     * @param database
     *            the database (must not be null; its client is owned by the caller)
     */
    public MongoTurnResumeLedger(MongoDatabase database) {
        this(database, DEFAULT_TTL, Clock.systemUTC());
    }

    /**
     * Creates a ledger with an explicit expiry and clock.
     *
     * @param database
     *            the database (must not be null; its client is owned by the caller)
     * @param ttl
     *            how long a session's document outlives its last write (must be positive)
     * @param clock
     *            the clock that stamps {@code expiresAt} (must not be null)
     */
    public MongoTurnResumeLedger(MongoDatabase database, Duration ttl, Clock clock) {
        this.collection = Objects.requireNonNull(database, "database must not be null")
                .getCollection(DocumentKeys.COLL_TURN_RESUME_LEDGER);
        this.ttl = Objects.requireNonNull(ttl, "ttl must not be null");
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive: " + ttl);
        }
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void register(TurnResumeEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        final Document fields = fields(entry);
        final List<Bson> sets = new ArrayList<>();
        fields.forEach((name, value) -> sets.add(Updates.set(name, value)));
        sets.add(Updates.inc(F_VERSION, 1L));
        try {
            // $inc on the version makes a concurrent update's compare-and-set fail, so it re-reads this entry.
            collection.updateOne(Filters.eq(DocumentKeys.F_ID, entry.getSessionId().value()), Updates.combine(sets),
                    new UpdateOptions().upsert(true));
        } catch (MongoException e) {
            throw new IllegalStateException(
                    "MongoDB error registering the turn-resume entry of " + entry.getSessionId(), e);
        }
    }

    @Override
    public List<TurnResumeEntry> findDue(Instant now, int limit) {
        Objects.requireNonNull(now, "now must not be null");
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        try {
            final List<TurnResumeEntry> found = new ArrayList<>();
            for (Document doc : collection.find(Filters.lte(F_DUE_AT, Date.from(now)))
                    .sort(Sorts.ascending(F_DUE_AT, DocumentKeys.F_ID)).limit(limit)) {
                found.add(decode(doc));
            }
            return found;
        } catch (MongoException e) {
            throw new IllegalStateException("MongoDB error listing due turn-resume entries", e);
        }
    }

    @Override
    public Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        Objects.requireNonNull(change, "change must not be null");
        final String id = sessionId.value();
        try {
            for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
                final Document stored = collection.find(Filters.eq(DocumentKeys.F_ID, id)).first();
                if (stored == null) {
                    return Optional.empty();
                }
                final TurnResumeEntry next = change.apply(decode(stored));
                if (next != null && !next.getSessionId().equals(sessionId)) {
                    throw new IllegalArgumentException(
                            "change returned an entry for " + next.getSessionId() + " while updating " + sessionId);
                }
                // A document without a version (written by hand) is version 0.
                final Number storedVersion = stored.get(F_VERSION, Number.class);
                final long version = storedVersion == null ? 0L : storedVersion.longValue();
                // The generation too: a deleted and re-registered entry restarts its version at 1, so a write prepared
                // against the old generation's version 1 would otherwise land on the new one (ABA).
                final Bson sameVersion = Filters.and(Filters.eq(DocumentKeys.F_ID, id),
                        Filters.eq(F_GENERATION, stored.getString(F_GENERATION)),
                        storedVersion == null ? Filters.exists(F_VERSION, false) : Filters.eq(F_VERSION, version));
                if (next == null) {
                    if (collection.deleteOne(sameVersion).getDeletedCount() == 1) {
                        return Optional.empty();
                    }
                    continue;
                }
                final Document replacement = new Document(DocumentKeys.F_ID, id).append(F_VERSION, version + 1);
                replacement.putAll(fields(next));
                if (collection.replaceOne(sameVersion, replacement).getMatchedCount() == 1) {
                    return Optional.of(next);
                }
            }
        } catch (MongoException e) {
            throw new IllegalStateException("MongoDB error updating the turn-resume entry of " + sessionId, e);
        }
        throw new IllegalStateException(
                "Turn-resume entry of " + sessionId + " changed under every one of " + MAX_CAS_ATTEMPTS + " attempts");
    }

    @Override
    public void remove(SessionId sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        try {
            collection.deleteOne(Filters.eq(DocumentKeys.F_ID, sessionId.value()));
        } catch (MongoException e) {
            throw new IllegalStateException("MongoDB error removing the turn-resume entry of " + sessionId, e);
        }
    }

    /** Every stored field but {@code _id} and {@code version}, the optional ones as null when absent. */
    private Document fields(TurnResumeEntry entry) {
        return new Document(F_GENERATION, entry.getGeneration()).append(F_AGENT_REF, entry.getAgentRef())
                .append(F_CONTEXT_DISCRIMINATOR, entry.getContextDiscriminator().orElse(null))
                .append(F_REASON, entry.getReason().name())
                .append(F_INTERRUPTED_AT, Date.from(entry.getInterruptedAt()))
                .append(F_INTERRUPTED_BY, entry.getInterruptedBy().orElse(null)).append(F_ATTEMPTS, entry.getAttempts())
                .append(F_STATE, entry.getState().name()).append(F_DUE_AT, Date.from(entry.getDueAt()))
                .append(F_EXPIRES_AT, Date.from(clock.instant().plus(ttl)));
    }

    private static TurnResumeEntry decode(Document doc) {
        try {
            final Number attempts = doc.get(F_ATTEMPTS, Number.class);
            return TurnResumeEntry.builder().sessionId(SessionId.of(doc.getString(DocumentKeys.F_ID)))
                    .generation(doc.getString(F_GENERATION)).agentRef(doc.getString(F_AGENT_REF))
                    .contextDiscriminator(doc.getString(F_CONTEXT_DISCRIMINATOR))
                    .reason(InterruptReason.fromWireName(doc.getString(F_REASON)))
                    .interruptedAt(doc.getDate(F_INTERRUPTED_AT).toInstant())
                    .interruptedBy(doc.getString(F_INTERRUPTED_BY))
                    .attempts(attempts == null ? 0 : Math.max(0, attempts.intValue()))
                    .state(TurnResumeEntry.State.fromWireName(doc.getString(F_STATE)))
                    .dueAt(doc.getDate(F_DUE_AT).toInstant()).build();
        } catch (IllegalArgumentException | NullPointerException | ClassCastException e) {
            throw new IllegalStateException("Unreadable turn_resume_ledger document: " + e.getMessage(), e);
        }
    }
}
