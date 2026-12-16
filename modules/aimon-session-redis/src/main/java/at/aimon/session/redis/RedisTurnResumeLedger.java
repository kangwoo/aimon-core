package at.aimon.session.redis;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import at.aimon.core.agent.interrupt.InterruptReason;
import at.aimon.core.agent.session.SessionId;
import at.aimon.core.agent.session.resume.TurnResumeEntry;
import at.aimon.core.agent.session.resume.TurnResumeLedger;
import io.lettuce.core.KeyValue;
import io.lettuce.core.RedisException;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;

/**
 * Redis-backed {@link TurnResumeLedger}: the turns a shutdown cut, waiting for any node's resumer (turn-resume design
 * §5.1).
 *
 * <p>
 * <b>Layout.</b> One Redis STRING per session at {@code <keyPrefix>:entry:<sessionId>}, holding the entry as JSON
 * (instants in epoch milliseconds), and one ZSET at {@code <keyPrefix>:due} whose members are session ids scored by
 * their due time in epoch milliseconds — {@link #findDue} is a single {@code ZRANGEBYSCORE}. The default prefix
 * {@value #DEFAULT_KEY_PREFIX} is a hash tag, so every key the ledger touches lands in one Redis Cluster slot and the
 * scripts that write an entry and its ZSET member together never raise {@code CROSSSLOT}. A custom prefix must keep a
 * hash tag for the same reason.
 *
 * <p>
 * <b>Expiry.</b> Every write sets the entry's expiry ({@link #DEFAULT_TTL} unless given) and refreshes the ZSET's to
 * the same, so the ZSET outlives every entry. An entry left that long is past any resume age bound. Its ZSET member
 * stays behind until a {@link #findDue} meets it, sees no entry and removes it.
 *
 * <p>
 * <b>Atomic update.</b> The change is a Java function, so it cannot run inside Redis. {@link #update} reads the entry,
 * applies the change, and writes through a Lua compare-and-set that refuses when the stored value is no longer the one
 * read; then it reads again and retries. The same script keeps the ZSET member in step, or removes both. All backend
 * errors surface as {@link IllegalStateException}.
 */
public final class RedisTurnResumeLedger implements TurnResumeLedger {

    /** Default key prefix — a hash tag, so the entries and the due index share a cluster slot. */
    public static final String DEFAULT_KEY_PREFIX = "{aimon:resume}";

    /** Default expiry of a session's entry after its last write. */
    public static final Duration DEFAULT_TTL = Duration.ofDays(1);

    // Contention on one session is a few nodes claiming it and the router registering a new generation.
    private static final int MAX_CAS_ATTEMPTS = 200;

    // How many times findDue reads the range again after pruning members whose entry expired.
    private static final int MAX_FIND_ROUNDS = 3;

    // KEYS[1]=entry key, KEYS[2]=due key; ARGV[1]=value, ARGV[2]=ttl ms, ARGV[3]=due score, ARGV[4]=session id.
    private static final String REGISTER_SCRIPT = "redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[2]); "
            + "redis.call('ZADD', KEYS[2], ARGV[3], ARGV[4]); " + "redis.call('PEXPIRE', KEYS[2], ARGV[2]); "
            + "return 1;";

    // KEYS as above; ARGV[1]=expected value, ARGV[2]=new value ("" removes), ARGV[3]=ttl ms, ARGV[4]=due score,
    // ARGV[5]=session id. An absent entry never matches: update does not create.
    private static final String CAS_SCRIPT = "local v = redis.call('GET', KEYS[1]); "
            + "if (not v) or v ~= ARGV[1] then return 0 end; " + "if ARGV[2] == '' then "
            + "redis.call('DEL', KEYS[1]); redis.call('ZREM', KEYS[2], ARGV[5]); return 1 end; "
            + "redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3]); " + "redis.call('ZADD', KEYS[2], ARGV[4], ARGV[5]); "
            + "redis.call('PEXPIRE', KEYS[2], ARGV[3]); " + "return 1;";

    // KEYS[1]=due key; ARGV[1]=now in epoch ms, ARGV[2]=limit. Inclusive at now, earliest first.
    private static final String DUE_SCRIPT = "return redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1], "
            + "'LIMIT', 0, ARGV[2]);";

    // KEYS as above; ARGV[1]=session id.
    private static final String REMOVE_SCRIPT = "redis.call('DEL', KEYS[1]); "
            + "redis.call('ZREM', KEYS[2], ARGV[1]); return 1;";

    // KEYS as above; ARGV[1]=session id. Removes the member only while its entry is still gone, so a session
    // registered again between the read and this call keeps its member.
    private static final String PRUNE_SCRIPT = "if redis.call('EXISTS', KEYS[1]) == 0 then "
            + "redis.call('ZREM', KEYS[2], ARGV[1]) end; return 1;";

    private static final String F_SESSION_ID = "sessionId";
    private static final String F_GENERATION = "generation";
    private static final String F_AGENT_REF = "agentRef";
    private static final String F_CONTEXT_DISCRIMINATOR = "contextDiscriminator";
    private static final String F_REASON = "reason";
    private static final String F_INTERRUPTED_AT = "interruptedAt";
    private static final String F_INTERRUPTED_BY = "interruptedBy";
    private static final String F_ATTEMPTS = "attempts";
    private static final String F_STATE = "state";
    private static final String F_DUE_AT = "dueAt";

    private final RedisCommands<String, String> commands;
    private final ObjectMapper mapper;
    private final String keyPrefix;
    private final String dueKey;
    private final Duration ttl;

    /**
     * Creates a ledger with the default key prefix and expiry.
     *
     * @param connection
     *            the Lettuce connection (must not be null; owned by the caller)
     */
    public RedisTurnResumeLedger(StatefulRedisConnection<String, String> connection) {
        this(connection, DEFAULT_KEY_PREFIX, DEFAULT_TTL);
    }

    /**
     * Creates a ledger with an explicit key prefix and expiry.
     *
     * @param connection
     *            the Lettuce connection (must not be null; owned by the caller)
     * @param keyPrefix
     *            the key prefix (must not be null; on Redis Cluster it must contain a hash tag)
     * @param ttl
     *            how long a session's entry outlives its last write (must be positive)
     */
    public RedisTurnResumeLedger(StatefulRedisConnection<String, String> connection, String keyPrefix, Duration ttl) {
        this.commands = Objects.requireNonNull(connection, "connection must not be null").sync();
        this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix must not be null");
        this.dueKey = keyPrefix + ":due";
        this.ttl = Objects.requireNonNull(ttl, "ttl must not be null");
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive: " + ttl);
        }
        this.mapper = new ObjectMapper();
    }

    @Override
    public void register(TurnResumeEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        final SessionId sessionId = entry.getSessionId();
        try {
            commands.eval(REGISTER_SCRIPT, ScriptOutputType.INTEGER, new String[]{entryKey(sessionId), dueKey},
                    encode(entry), Long.toString(ttl.toMillis()), Long.toString(entry.getDueAt().toEpochMilli()),
                    sessionId.value());
        } catch (RedisException e) {
            throw new IllegalStateException("Redis error registering the turn-resume entry of " + sessionId, e);
        }
    }

    @Override
    public List<TurnResumeEntry> findDue(Instant now, int limit) {
        Objects.requireNonNull(now, "now must not be null");
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        final String nowMillis = Long.toString(now.toEpochMilli());
        try {
            // A member whose entry expired takes a slot without yielding an entry. It is pruned when met, and the
            // range read again so the slot it took goes to the next due entry; a later sweep finds whatever a last
            // round still missed.
            List<TurnResumeEntry> found = List.of();
            for (int round = 0; round < MAX_FIND_ROUNDS; round++) {
                final List<String> members = commands.eval(DUE_SCRIPT, ScriptOutputType.MULTI, new String[]{dueKey},
                        nowMillis, Integer.toString(limit));
                if (members.isEmpty()) {
                    return List.of();
                }
                final String[] keys = members.stream().map(m -> entryKey(SessionId.of(m))).toArray(String[]::new);
                final List<KeyValue<String, String>> values = commands.mget(keys);
                final List<TurnResumeEntry> entries = new ArrayList<>(members.size());
                boolean pruned = false;
                for (int i = 0; i < members.size(); i++) {
                    final KeyValue<String, String> value = values.get(i);
                    if (value == null || !value.hasValue()) {
                        prune(members.get(i));
                        pruned = true;
                        continue;
                    }
                    final TurnResumeEntry entry = decode(value.getValue());
                    // Re-registered with a later due time between the two reads: not due after all.
                    if (!entry.getDueAt().isAfter(now)) {
                        entries.add(entry);
                    }
                }
                found = entries;
                if (!pruned || members.size() < limit) {
                    break;
                }
            }
            return found;
        } catch (RedisException e) {
            throw new IllegalStateException("Redis error listing due turn-resume entries", e);
        }
    }

    @Override
    public Optional<TurnResumeEntry> update(SessionId sessionId, UnaryOperator<TurnResumeEntry> change) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        Objects.requireNonNull(change, "change must not be null");
        final String key = entryKey(sessionId);
        try {
            for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
                final String stored = commands.get(key);
                if (stored == null) {
                    return Optional.empty();
                }
                final TurnResumeEntry next = change.apply(decode(stored));
                if (next != null && !next.getSessionId().equals(sessionId)) {
                    throw new IllegalArgumentException(
                            "change returned an entry for " + next.getSessionId() + " while updating " + sessionId);
                }
                final Long applied = commands.eval(CAS_SCRIPT, ScriptOutputType.INTEGER, new String[]{key, dueKey},
                        stored, next == null ? "" : encode(next), Long.toString(ttl.toMillis()),
                        next == null ? "0" : Long.toString(next.getDueAt().toEpochMilli()), sessionId.value());
                if (applied != null && applied == 1L) {
                    return Optional.ofNullable(next);
                }
            }
        } catch (RedisException e) {
            throw new IllegalStateException("Redis error updating the turn-resume entry of " + sessionId, e);
        }
        throw new IllegalStateException(
                "Turn-resume entry of " + sessionId + " changed under every one of " + MAX_CAS_ATTEMPTS + " attempts");
    }

    @Override
    public void remove(SessionId sessionId) {
        Objects.requireNonNull(sessionId, "sessionId must not be null");
        try {
            commands.eval(REMOVE_SCRIPT, ScriptOutputType.INTEGER, new String[]{entryKey(sessionId), dueKey},
                    sessionId.value());
        } catch (RedisException e) {
            throw new IllegalStateException("Redis error removing the turn-resume entry of " + sessionId, e);
        }
    }

    /** @return the key of a session's entry; package-private for the key-layout freeze test */
    String entryKey(SessionId sessionId) {
        return keyPrefix + ":entry:" + sessionId.value();
    }

    /** @return the key of the due index; package-private for the key-layout freeze test */
    String dueKey() {
        return dueKey;
    }

    private void prune(String member) {
        commands.eval(PRUNE_SCRIPT, ScriptOutputType.INTEGER, new String[]{entryKey(SessionId.of(member)), dueKey},
                member);
    }

    private String encode(TurnResumeEntry entry) {
        final ObjectNode node = mapper.createObjectNode();
        node.put(F_SESSION_ID, entry.getSessionId().value());
        node.put(F_GENERATION, entry.getGeneration());
        node.put(F_AGENT_REF, entry.getAgentRef());
        entry.getContextDiscriminator().ifPresent(v -> node.put(F_CONTEXT_DISCRIMINATOR, v));
        node.put(F_REASON, entry.getReason().name());
        node.put(F_INTERRUPTED_AT, entry.getInterruptedAt().toEpochMilli());
        entry.getInterruptedBy().ifPresent(v -> node.put(F_INTERRUPTED_BY, v));
        node.put(F_ATTEMPTS, entry.getAttempts());
        node.put(F_STATE, entry.getState().name());
        node.put(F_DUE_AT, entry.getDueAt().toEpochMilli());
        return node.toString();
    }

    private TurnResumeEntry decode(String json) {
        final JsonNode node;
        try {
            node = mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unreadable turn-resume entry: " + e.getOriginalMessage(), e);
        }
        try {
            return TurnResumeEntry.builder().sessionId(SessionId.of(node.path(F_SESSION_ID).asText()))
                    .generation(node.path(F_GENERATION).asText()).agentRef(node.path(F_AGENT_REF).asText())
                    .contextDiscriminator(textOrNull(node, F_CONTEXT_DISCRIMINATOR))
                    .reason(InterruptReason.fromWireName(textOrNull(node, F_REASON)))
                    .interruptedAt(Instant.ofEpochMilli(node.path(F_INTERRUPTED_AT).asLong()))
                    .interruptedBy(textOrNull(node, F_INTERRUPTED_BY)).attempts(node.path(F_ATTEMPTS).asInt())
                    .state(TurnResumeEntry.State.fromWireName(node.path(F_STATE).asText()))
                    .dueAt(Instant.ofEpochMilli(node.path(F_DUE_AT).asLong())).build();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalStateException("Unreadable turn-resume entry: " + e.getMessage(), e);
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        final JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
