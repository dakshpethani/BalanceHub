package com.balancehub.connection;

import com.balancehub.auth.Problems.Failure;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
class ConnectionService {
    enum Status { PENDING, ACCEPTED, REJECTED, CANCELLED, REMOVED }
    record Peer(UUID id, String displayName) {}
    record Pair(UUID id, Status status, Peer otherUser, boolean requestedByMe, Instant createdAt, Instant updatedAt) {}
    record Page(List<Pair> items, String nextCursor) {}
    record Invitation(Pair pair, boolean created) {}

    private final JdbcClient db;
    private final int inviteLimit;
    private final Cache<UUID, AtomicInteger> attempts = Caffeine.newBuilder()
            .maximumSize(50000).expireAfterWrite(Duration.ofDays(1)).build();

    ConnectionService(JdbcClient db, @Value("${balancehub.limits.invites:20}") int inviteLimit) {
        this.db = db;
        this.inviteLimit = inviteLimit;
    }

    private static final String VISIBLE = """
            SELECT c.*, u.id AS peer, u.display_name, c.requested_by=:actor AS outgoing
            FROM connections c JOIN users u
              ON u.id=CASE WHEN c.user_low_id=:actor THEN c.user_high_id ELSE c.user_low_id END
            WHERE :actor IN (c.user_low_id,c.user_high_id)
            """;

    private static final RowMapper<Pair> MAP = (rs, n) -> new Pair(rs.getObject("id",UUID.class),
            Status.valueOf(rs.getString("status")), new Peer(rs.getObject("peer",UUID.class),
            rs.getString("display_name")), rs.getBoolean("outgoing"),
            rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());

    private boolean isActive(UUID user) {
        return db.sql("SELECT id FROM users WHERE id=? AND status='ACTIVE'").param(user)
                .query(UUID.class).optional().isPresent();
    }

    private void active(UUID actor) {
        if (!isActive(actor)) throw new Failure(401,"UNAUTHENTICATED");
    }

    private Pair find(UUID actor, UUID id, boolean lock) {
        return db.sql(VISIBLE + " AND c.id=:id" + (lock ? " FOR UPDATE OF c" : ""))
                .param("actor",actor).param("id",id).query(MAP).optional()
                .orElseThrow(() -> new Failure(404,"NOT_FOUND"));
    }

    Pair detail(UUID actor, UUID id) {
        active(actor);
        return find(actor,id,false);
    }

    private record Cursor(Instant time, UUID id) {
        static Cursor parse(String encoded) {
            try {
                if (encoded.length()>120) throw new IllegalArgumentException();
                String value = new String(Base64.getUrlDecoder().decode(encoded),StandardCharsets.US_ASCII);
                String[] parts = value.split(",",-1);
                if (parts.length!=2) throw new IllegalArgumentException();
                Instant time = Instant.parse(parts[0]);
                if (time.isBefore(Instant.EPOCH) || time.isAfter(Instant.now().plusSeconds(86400)))
                    throw new IllegalArgumentException();
                return new Cursor(time,UUID.fromString(parts[1]));
            } catch (IllegalArgumentException | DateTimeException invalid) {
                throw new Failure(400,"VALIDATION_ERROR");
            }
        }

        String encode() {
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString((time + "," + id).getBytes(StandardCharsets.US_ASCII));
        }
    }

    Page list(UUID actor, Status status, int limit, String cursor) {
        active(actor);
        if (limit<1 || limit>100) throw new Failure(400,"VALIDATION_ERROR");
        String sql = VISIBLE;
        if (status!=null) sql += " AND c.status=:status";
        if (cursor!=null) sql += " AND (c.created_at,c.id)<(:time,:id)";
        var query = db.sql(sql + " ORDER BY c.created_at DESC,c.id DESC LIMIT :size")
                .param("actor",actor).param("size",limit+1);
        if (status!=null) query.param("status",status.name());
        if (cursor!=null) {
            Cursor after = Cursor.parse(cursor);
            query.param("time",Timestamp.from(after.time())).param("id",after.id());
        }
        var rows = query.query(MAP).list();
        if (rows.size()<=limit) return new Page(rows,null);
        Pair last = rows.get(limit-1);
        return new Page(rows.subList(0,limit),new Cursor(last.createdAt(),last.id()).encode());
    }

    @Transactional
    public Invitation invite(UUID actor, String email) {
        active(actor);
        if (attempts.get(actor,k -> new AtomicInteger()).incrementAndGet()>inviteLimit)
            throw new Failure(429,"RATE_LIMITED",86400);
        UUID peer = db.sql("SELECT id FROM users WHERE email=? AND status='ACTIVE'").param(email)
                .query(UUID.class).optional().orElseThrow(() -> new Failure(404,"NOT_FOUND"));
        if (peer.equals(actor)) throw new Failure(400,"VALIDATION_ERROR");
        // UUID.compareTo uses signed longs. PostgreSQL orders the bytes unsigned.
        boolean first = actor.toString().compareTo(peer.toString())<0;
        UUID low = first ? actor : peer;
        UUID high = first ? peer : actor;
        UUID id = UUID.randomUUID();
        int inserted = db.sql("""
                INSERT INTO connections(id,user_low_id,user_high_id,requested_by,status)
                VALUES (?,?,?,?,'PENDING') ON CONFLICT (user_low_id,user_high_id) DO NOTHING
                """).params(id,low,high,actor).update();
        if (inserted==0) {
            id = db.sql("SELECT id FROM connections WHERE user_low_id=? AND user_high_id=? FOR UPDATE")
                    .params(low,high).query(UUID.class).single();
            Pair pair = find(actor,id,false);
            if (pair.status()==Status.PENDING) return new Invitation(pair,false);
            if (pair.status()==Status.ACCEPTED) throw new Failure(409,"CONNECTION_EXISTS");
            db.sql("UPDATE connections SET requested_by=?,status='PENDING',updated_at=clock_timestamp() WHERE id=?")
                    .params(actor,id).update();
        }
        audit(actor,id,Status.PENDING);
        return new Invitation(find(actor,id,false),true);
    }

    @Transactional
    public Pair decide(UUID actor, UUID id, Status target) {
        active(actor);
        Pair pair = find(actor,id,true);
        if (target==Status.REMOVED) {
            if (pair.status()!=Status.ACCEPTED) throw new Failure(409,"INVALID_STATE");
            checkRemoval(id,actor);
        } else {
            if (pair.status()!=Status.PENDING) throw new Failure(409,"INVALID_STATE");
            if (pair.requestedByMe()!=(target==Status.CANCELLED)) throw new Failure(403,"FORBIDDEN");
            if (target==Status.ACCEPTED && !isActive(pair.otherUser().id()))
                throw new Failure(409,"INVALID_STATE");
        }
        db.sql("UPDATE connections SET status=?,updated_at=clock_timestamp() WHERE id=?")
                .params(target.name(),id).update();
        audit(actor,id,target);
        return find(actor,id,false);
    }

    private void checkRemoval(UUID id, UUID actor) {
        // The connection row is already locked. All new financial writes lock it first.
        if (db.sql("""
                SELECT EXISTS (SELECT FROM expense_shares s WHERE pair_id=:pair AND (
                    s.status='PENDING'
                    OR EXISTS (SELECT FROM disputes WHERE share_id=s.id AND status IN ('OPEN','DISMISS_PENDING'))
                    OR EXISTS (SELECT FROM share_corrections WHERE share_id=s.id AND status='PENDING')))
                OR EXISTS (SELECT FROM settlements WHERE pair_id=:pair AND status='PENDING')
                OR (SELECT coalesce(sum(CASE WHEN creditor_id=:actor THEN amount_paise ELSE -amount_paise END),0)
                    FROM ledger_entries WHERE pair_id=:pair) <> 0
                """).param("pair",id).param("actor",actor).query(Boolean.class).single())
            throw new Failure(409,"CONNECTION_HAS_OPEN_ITEMS");
    }

    private void audit(UUID actor, UUID id, Status status) {
        UUID event=UUID.randomUUID();
        db.sql("""
                INSERT INTO audit_logs(id,actor_id,action,resource_type,resource_id,request_id)
                VALUES (?,?,?,'CONNECTION',?,?)
                """).params(event,actor,"CONNECTION_"+status,id,UUID.randomUUID().toString()).update();
        String action=status==Status.PENDING?"REQUESTED":status.name();
        db.sql("""
                INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
                SELECT ?,CASE WHEN user_low_id=? THEN user_high_id ELSE user_low_id END,
                       ?,?,'CONNECTION',id,?
                FROM connections WHERE id=? AND ? IN (user_low_id,user_high_id)
                """).params(UUID.randomUUID(),actor,event.toString(),"CONNECTION_"+action,
                        "Connection "+action.toLowerCase(java.util.Locale.ROOT)+".",id,actor).update();
    }
}
