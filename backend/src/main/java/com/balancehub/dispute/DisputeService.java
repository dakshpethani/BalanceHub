package com.balancehub.dispute;

import com.balancehub.auth.Problems.Failure;
import com.balancehub.common.MoneyCommands;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
class DisputeService {
    private final JdbcClient db;
    private final MoneyCommands commands;
    DisputeService(JdbcClient db,MoneyCommands commands) { this.db=db; this.commands=commands; }

    record Dispute(UUID id,UUID shareId,UUID openedById,String reason,String status,
                   UUID dismissalRequestedById,Instant resolvedAt,Instant createdAt) {}
    record Correction(UUID id,UUID shareId,UUID requestedById,String reason,String status,
                      Instant decidedAt,Instant createdAt) {}
    record Share(UUID id,UUID pairId,UUID paidBy,UUID userId,String status,String connectionStatus) {
        UUID other(UUID actor) { return actor.equals(paidBy)?userId:paidBy; }
    }

    private static Failure missing() { return new Failure(404,"NOT_FOUND"); }
    private static Failure conflict() { return new Failure(409,"INVALID_STATE"); }

    private void active(UUID actor) {
        if (db.sql("SELECT id FROM users WHERE id=? AND status='ACTIVE'").param(actor)
                .query(UUID.class).optional().isEmpty()) throw new Failure(401,"UNAUTHENTICATED");
    }

    private Share share(UUID actor,UUID id,boolean lock) {
        // Lock the canonical pair before reading mutable state in a fresh statement.
        String from="""
                 FROM expense_shares s JOIN expenses e ON e.id=s.expense_id
                 JOIN connections c ON c.id=s.pair_id AND c.user_low_id=least(e.paid_by,s.user_id)
                    AND c.user_high_id=greatest(e.paid_by,s.user_id)
                 WHERE s.id=? AND ? IN (e.paid_by,s.user_id)
                """;
        if (lock) db.sql("SELECT c.id"+from+" FOR UPDATE OF c").params(id,actor)
                .query(UUID.class).optional().orElseThrow(DisputeService::missing);
        Share row=db.sql("SELECT s.id,s.pair_id,e.paid_by,s.user_id,s.status,c.status AS connection_status"+from+
                (lock?" FOR UPDATE OF s":"")).params(id,actor).query(Share.class).optional()
                .orElseThrow(DisputeService::missing);
        if (lock && (!row.connectionStatus.equals("ACCEPTED") || !row.status.equals("APPROVED"))) throw conflict();
        return row;
    }

    private static final String DISPUTES="""
            SELECT id,share_id,opened_by AS opened_by_id,reason,status,
                   dismissal_requested_by AS dismissal_requested_by_id,resolved_at,created_at FROM disputes
            """;
    private static final String CORRECTIONS="""
            SELECT id,share_id,requested_by AS requested_by_id,reason,status,decided_at,created_at FROM share_corrections
            """;

    List<?> history(UUID actor,UUID id,String kind) {
        active(actor);
        share(actor,id,false);
        String filter=" WHERE share_id=? ORDER BY created_at DESC,id DESC";
        return kind.equals("disputes") ? db.sql(DISPUTES+filter).param(id).query(Dispute.class).list()
                : db.sql(CORRECTIONS+filter).param(id).query(Correction.class).list();
    }

    @Transactional
    public JsonNode open(UUID actor,UUID key,UUID shareId,String kind,String reason) {
        active(actor);
        return commands.once(actor,key,"/api/v1/shares/"+shareId+"/"+kind,Map.of("reason",reason),201,()->{
            Share s=share(actor,shareId,true);
            UUID id=UUID.randomUUID();
            boolean dispute=kind.equals("disputes");
            String sql=dispute ?
                "INSERT INTO disputes(id,share_id,opened_by,reason,status) VALUES (?,?,?,?,'OPEN') ON CONFLICT DO NOTHING" :
                "INSERT INTO share_corrections(id,share_id,requested_by,reason,status) VALUES (?,?,?,?,'PENDING') ON CONFLICT DO NOTHING";
            if (db.sql(sql).params(id,shareId,actor,reason).update()!=1) throw conflict();
            event(actor,s.other(actor),key,id,dispute?"DISPUTE_OPENED":"CORRECTION_REQUESTED");
            return result(id,dispute);
        });
    }

    private Object result(UUID id,boolean dispute) {
        return dispute ? db.sql(DISPUTES+" WHERE id=?").param(id).query(Dispute.class).single()
                : db.sql(CORRECTIONS+" WHERE id=?").param(id).query(Correction.class).single();
    }

    @Transactional
    public JsonNode decide(UUID actor,UUID key,UUID id,String kind,String action) {
        active(actor);
        boolean dispute=kind.equals("disputes");
        return commands.once(actor,key,"/api/v1/"+kind+"/"+id+"/"+action,Map.of(),200,()->{
            String table=dispute?"disputes":"share_corrections";
            UUID shareId=db.sql("SELECT share_id FROM "+table+" WHERE id=?").param(id)
                    .query(UUID.class).optional().orElseThrow(DisputeService::missing);
            Share s=share(actor,shareId,true);
            String event=dispute?dismiss(actor,(Dispute)result(id,true),action)
                    :correct(actor,(Correction)result(id,false),action,s);
            event(actor,s.other(actor),key,id,event);
            return result(id,dispute);
        });
    }

    private String dismiss(UUID actor,Dispute d,String action) {
        boolean request=action.equals("request-dismissal"), accept=action.equals("accept-dismissal");
        if (!d.status.equals(request?"OPEN":"DISMISS_PENDING")) throw conflict();
        if (!request && actor.equals(d.dismissalRequestedById)) throw new Failure(403,"FORBIDDEN");
        db.sql("""
                UPDATE disputes SET status=?, dismissal_requested_by=?,
                    resolved_at=CASE WHEN ? THEN clock_timestamp() END,updated_at=clock_timestamp() WHERE id=?
                """).params(request?"DISMISS_PENDING":accept?"DISMISSED":"OPEN",
                    request?actor:accept?d.dismissalRequestedById:null,accept,d.id).update();
        return request?"DISPUTE_DISMISSAL_REQUESTED":accept?"DISPUTE_RESOLVED":"DISPUTE_DISMISSAL_REJECTED";
    }

    private String correct(UUID actor,Correction c,String action,Share s) {
        if (!c.status.equals("PENDING")) throw conflict();
        if (actor.equals(c.requestedById)!=action.equals("cancel")) throw new Failure(403,"FORBIDDEN");
        String status=switch(action) {
            case "approve" -> "APPROVED";
            case "reject" -> "REJECTED";
            case "cancel" -> "CANCELLED";
            default -> throw new Failure(400,"VALIDATION_ERROR");
        };
        db.sql("UPDATE share_corrections SET status=?,decided_at=clock_timestamp(),updated_at=clock_timestamp() WHERE id=?")
                .params(status,c.id).update();
        if (status.equals("APPROVED")) {
            int count=db.sql("""
                    INSERT INTO ledger_entries(id,pair_id,creditor_id,debtor_id,amount_paise,entry_type,correction_id,reverses_entry_id)
                    SELECT ?,l.pair_id,l.debtor_id,l.creditor_id,l.amount_paise,'SHARE_REVERSAL',?,l.id
                    FROM ledger_entries l JOIN expense_shares s ON s.id=l.expense_share_id
                    WHERE l.entry_type='EXPENSE' AND s.id=? AND l.pair_id=? AND l.creditor_id=? AND l.debtor_id=?
                      AND l.amount_paise=s.amount_paise
                    """).params(UUID.randomUUID(),c.id,s.id,s.pairId,s.paidBy,s.userId).update();
            if (count!=1) throw conflict();
            db.sql("UPDATE expense_shares SET status='REVERSED',updated_at=clock_timestamp() WHERE id=?").param(s.id).update();
            db.sql("""
                    UPDATE disputes SET status='REVERSED',resolved_at=clock_timestamp(),updated_at=clock_timestamp()
                    WHERE share_id=? AND status IN ('OPEN','DISMISS_PENDING')
                    """).param(s.id).update();
        }
        return "CORRECTION_"+status;
    }

    private void event(UUID actor,UUID peer,UUID key,UUID id,String type) {
        String resource=type.startsWith("DISPUTE")?"DISPUTE":"CORRECTION";
        UUID event=UUID.randomUUID();
        db.sql("INSERT INTO audit_logs(id,actor_id,action,resource_type,resource_id,request_id) VALUES (?,?,?,?,?,?)")
                .params(event,actor,type,resource,id,key.toString()).update();
        db.sql("INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message) VALUES (?,?,?,?,?,?,?)")
                .params(UUID.randomUUID(),peer,event+":"+peer,type,resource,id,
                        type.replace('_',' ').toLowerCase(Locale.ROOT)).update();
    }
}
