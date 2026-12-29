package com.balancehub.notification;

import com.balancehub.auth.Problems.Failure;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class NotificationService {
    private final JdbcClient db;
    NotificationService(JdbcClient db) { this.db=db; }

    record Preference(boolean enabled) {}

    Preference preference(UUID actor) {
        return db.sql("SELECT activity_email_since IS NOT NULL AS enabled FROM users WHERE id=? AND status='ACTIVE'")
                .param(actor).query(Preference.class).optional().orElseThrow(()->new Failure(401,"UNAUTHENTICATED"));
    }

    @Transactional
    public Preference preference(UUID actor,boolean enabled) {
        active(actor);
        db.sql("""
            UPDATE users SET activity_email_since=CASE WHEN ?
              THEN coalesce(activity_email_since,clock_timestamp()) ELSE NULL END
            WHERE id=? AND status='ACTIVE'
            """).params(enabled,actor).update();
        return preference(actor);
    }

    record Snapshot(long count,String revision) {}
    record Notice(UUID id,String eventType,String resourceType,UUID resourceId,String message,
                  Instant createdAt,Instant readAt,UUID expenseId) {}
    record Page(List<Notice> items,String nextCursor) {}

    // Use one snapshot of append-only streams. Equal unread counts and out-of-order
    // commits cannot hide an incoming event, an action in another tab or a cash entry.
    Snapshot snapshot(UUID actor) {
        return db.sql("""
                SELECT (SELECT count(*) FROM notifications WHERE user_id=u.id AND read_at IS NULL) AS count,
                       concat_ws('.', (SELECT count(*) FROM notifications WHERE user_id=u.id),
                           (SELECT count(*) FROM audit_logs WHERE actor_id=u.id),
                           (SELECT count(*) FROM wallet_transactions WHERE wallet_id=u.id)) AS revision
                FROM users u WHERE u.id=? AND u.status='ACTIVE'
                """).param(actor).query(Snapshot.class).optional().orElseThrow(()->new Failure(401,"UNAUTHENTICATED"));
    }

    private void active(UUID actor) {
        if (db.sql("SELECT id FROM users WHERE id=? AND status='ACTIVE'").param(actor)
                .query(UUID.class).optional().isEmpty()) throw new Failure(401,"UNAUTHENTICATED");
    }

    @Transactional
    public void read(UUID actor,UUID id) {
        active(actor);
        if (id==null) {
            db.sql("UPDATE notifications SET read_at=now() WHERE user_id=? AND read_at IS NULL AND created_at<=now()")
                    .param(actor).update();
        } else if (db.sql("UPDATE notifications SET read_at=coalesce(read_at,now()) WHERE user_id=? AND id=?")
                .params(actor,id).update()!=1) throw new Failure(404,"NOT_FOUND");
    }

    private static Failure invalid() { return new Failure(400,"VALIDATION_ERROR"); }

    Page list(UUID actor,boolean unread,int limit,String cursor) {
        active(actor);
        if (limit<1 || limit>100) throw invalid();
        String filters=unread?" AND n.read_at IS NULL":"";
        Map<String,Object> args=new HashMap<>();
        if (cursor!=null) {
            if (cursor.length()>120) throw invalid();
            try {
                String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.US_ASCII).split(",",-1);
                if (parts.length!=2) throw invalid();
                Instant time=Instant.parse(parts[0]);
                if (time.isBefore(Instant.EPOCH)||time.isAfter(Instant.now().plusSeconds(86400))) throw invalid();
                args.put("time",Timestamp.from(time));
                args.put("last",UUID.fromString(parts[1]));
                filters+=" AND (n.created_at,n.id)<(:time,:last)";
            } catch (IllegalArgumentException | DateTimeException e) { throw invalid(); }
        }
        var rows=db.sql("""
                SELECT n.id,n.event_type,n.resource_type,n.resource_id,n.message,n.created_at,n.read_at,s.expense_id
                FROM notifications n
                LEFT JOIN disputes d ON n.resource_type='DISPUTE' AND n.resource_id=d.id
                LEFT JOIN share_corrections c ON n.resource_type='CORRECTION' AND n.resource_id=c.id
                LEFT JOIN expense_shares s ON s.id=coalesce(d.share_id,c.share_id)
                WHERE n.user_id=:actor
                """+filters+" ORDER BY n.created_at DESC,n.id DESC LIMIT :size")
                .params(args).param("actor",actor).param("size",limit+1).query(Notice.class).list();
        if (rows.size()<=limit) return new Page(rows,null);
        var last=rows.get(limit-1);
        String next=Base64.getUrlEncoder().withoutPadding().encodeToString(
                (last.createdAt+","+last.id).getBytes(StandardCharsets.US_ASCII));
        return new Page(rows.subList(0,limit),next);
    }
}
