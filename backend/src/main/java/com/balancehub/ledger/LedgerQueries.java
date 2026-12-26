package com.balancehub.ledger;

import com.balancehub.auth.Problems.Failure;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import com.balancehub.wallet.*;

@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
class LedgerQueries {
    private final JdbcClient db;
    private final WalletService wallets;
    LedgerQueries(WalletService wallets,JdbcClient db) { this.wallets=wallets; this.db=db; }

    record Person(UUID id,String displayName) {}
    record Preview(UUID connectionId,Person otherUser,String balancePaise) {}
    record Balance(UUID connectionId,String balancePaise,String receivablePaise,String payablePaise,
                   String currency,String pendingIncomingPaise,String pendingOutgoingPaise,long pendingSettlementCount) {}
    record Dashboard(WalletService.Summary wallet,String currency,String receivablePaise,String payablePaise,String netPaise,
                     String pendingIncomingPaise,String pendingOutgoingPaise,long pendingSettlementCount,
                     long unreadNotifications,List<Preview> connections) {}
    record Activity(UUID id,String type,Instant occurredAt,UUID connectionId,UUID resourceId,
                    Person actor,String description,String amountPaise,String status) {}
    record Page(List<Activity> items,String nextCursor) {}

    private void active(UUID actor) {
        if (db.sql("SELECT id FROM users WHERE id=? AND status='ACTIVE'").param(actor)
                .query(UUID.class).optional().isEmpty()) throw new Failure(401,"UNAUTHENTICATED");
    }

    // Aggregate each source separately to avoid multiplying entries by the number of shares.
    private record Pair(UUID id,Person peer,BigInteger net,BigInteger incoming,BigInteger outgoing,long reservations) {}

    private List<Pair> pairs(UUID actor,UUID id) {
        String scope = id==null ? " AND c.status='ACCEPTED'" : " AND c.id=:id";
        var sql=db.sql("""
                SELECT c.id,u.id AS peer,u.display_name,l.net,s.incoming,s.outgoing,t.reservations
                FROM connections c
                JOIN users u ON u.id=CASE WHEN c.user_low_id=:actor THEN c.user_high_id ELSE c.user_low_id END
                CROSS JOIN LATERAL (
                    SELECT coalesce(sum(CASE WHEN creditor_id=:actor THEN amount_paise ELSE -amount_paise END),0) net,
                        max(created_at) latest FROM ledger_entries WHERE pair_id=c.id
                ) l
                CROSS JOIN LATERAL (
                    SELECT coalesce(sum(amount_paise) FILTER (WHERE status='PENDING' AND user_id<>:actor),0) incoming,
                        coalesce(sum(amount_paise) FILTER (WHERE status='PENDING' AND user_id=:actor),0) outgoing,
                        max(updated_at) latest FROM expense_shares WHERE pair_id=c.id
                ) s
                CROSS JOIN LATERAL (
                    SELECT count(*) FILTER (WHERE status='PENDING') reservations,max(updated_at) latest
                    FROM settlements WHERE pair_id=c.id
                ) t
                WHERE :actor IN (c.user_low_id,c.user_high_id)
                """ + scope + " ORDER BY greatest(c.updated_at,l.latest,s.latest,t.latest) DESC,c.id DESC")
                .param("actor",actor);
        if (id!=null) sql.param("id",id);
        return sql.query((rs,n)->new Pair(rs.getObject("id",UUID.class),
                new Person(rs.getObject("peer",UUID.class),rs.getString("display_name")),
                rs.getBigDecimal("net").toBigIntegerExact(),rs.getBigDecimal("incoming").toBigIntegerExact(),
                rs.getBigDecimal("outgoing").toBigIntegerExact(),rs.getLong("reservations"))).list();
    }

    public Balance balance(UUID actor,UUID id) {
        active(actor);
        var rows=pairs(actor,id);
        if (rows.isEmpty()) throw new Failure(404,"NOT_FOUND");
        Pair p=rows.getFirst();
        return new Balance(id,p.net.toString(),p.net.max(BigInteger.ZERO).toString(),
                p.net.negate().max(BigInteger.ZERO).toString(),"INR",p.incoming.toString(),
                p.outgoing.toString(),p.reservations);
    }

    public Dashboard dashboard(UUID actor) {
        active(actor);
        BigInteger due=BigInteger.ZERO,owed=BigInteger.ZERO,in=BigInteger.ZERO,out=BigInteger.ZERO;
        long pending=0;
        List<Preview> recent=new ArrayList<>();
        for (Pair p:pairs(actor,null)) {
            if (recent.size()<10) recent.add(new Preview(p.id,p.peer,p.net.toString()));
            due=due.add(p.net.max(BigInteger.ZERO));
            owed=owed.add(p.net.negate().max(BigInteger.ZERO));
            in=in.add(p.incoming);
            out=out.add(p.outgoing);
            pending=Math.addExact(pending,p.reservations);
        }
        long unread=db.sql("SELECT count(*) FROM notifications WHERE user_id=? AND read_at IS NULL")
                .param(actor).query(Long.class).single();
        return new Dashboard(wallets.summary(actor),"INR",due.toString(),owed.toString(),due.subtract(owed).toString(),
                in.toString(),out.toString(),pending,unread,recent);
    }

    public Page activity(UUID actor,UUID pair,String type,int limit,String cursor) {
        active(actor);
        if (limit<1 || limit>100) throw new Failure(400,"VALIDATION_ERROR");
        if (pair!=null && db.sql("SELECT id FROM connections WHERE id=? AND ? IN (user_low_id,user_high_id)")
                .params(pair,actor).query(UUID.class).optional().isEmpty()) throw new Failure(404,"NOT_FOUND");
        String filters="";
        Map<String,Object> args=new HashMap<>();
        if (pair!=null) {filters+=" AND c.id=:pair"; args.put("pair",pair);}
        if (type!=null) {filters+=" AND a.action=:type"; args.put("type",type);}
        if (cursor!=null) {
            try {
                if (cursor.length()>120) throw new IllegalArgumentException();
                String value=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.US_ASCII);
                String[] parts=value.split(",",-1);
                if (parts.length!=2) throw new IllegalArgumentException();
                Instant time=Instant.parse(parts[0]);
                if (time.isBefore(Instant.EPOCH)||time.isAfter(Instant.now().plusSeconds(86400)))
                    throw new IllegalArgumentException();
                args.put("time",Timestamp.from(time));
                args.put("last",UUID.fromString(parts[1]));
                filters+=" AND (a.created_at,a.id)<(:time,:last)";
            } catch (IllegalArgumentException | DateTimeException invalid) {
                throw new Failure(400,"VALIDATION_ERROR");
            }
        }
        var rows=db.sql("""
                SELECT a.id,a.action,a.created_at,c.id AS pair,a.resource_id,a.actor_id,u.display_name,
                       coalesce(e.description,'Settlement') description,coalesce(s.amount_paise,t.amount_paise) amount_paise
                FROM audit_logs a
                LEFT JOIN disputes d ON a.resource_type='DISPUTE' AND d.id=a.resource_id
                LEFT JOIN share_corrections r ON a.resource_type='CORRECTION' AND r.id=a.resource_id
                LEFT JOIN expense_shares s ON s.id=coalesce(d.share_id,r.share_id,
                    CASE WHEN a.resource_type='SHARE' THEN a.resource_id END)
                LEFT JOIN expenses e ON e.id=s.expense_id
                LEFT JOIN settlements t ON a.resource_type='SETTLEMENT' AND a.resource_id=t.id
                JOIN connections c ON c.id=coalesce(s.pair_id,t.pair_id)
                JOIN users u ON u.id=a.actor_id
                WHERE :actor IN (c.user_low_id,c.user_high_id) AND (
                    (:actor IN (s.user_id,e.paid_by) AND a.action IN
                        ('SHARE_REQUESTED','SHARE_APPROVED','SHARE_REJECTED','SHARE_CANCELLED',
                         'DISPUTE_OPENED','DISPUTE_DISMISSAL_REQUESTED','DISPUTE_DISMISSAL_REJECTED','DISPUTE_RESOLVED',
                         'CORRECTION_REQUESTED','CORRECTION_APPROVED','CORRECTION_REJECTED','CORRECTION_CANCELLED'))
                    OR (:actor IN (t.sender_id,t.receiver_id) AND a.action IN
                        ('SETTLEMENT_REQUESTED','SETTLEMENT_CONFIRMED','SETTLEMENT_REJECTED','SETTLEMENT_DISPUTED','SETTLEMENT_CANCELLED')))
                """+filters+" ORDER BY a.created_at DESC,a.id DESC LIMIT :size")
                .params(args).param("actor",actor).param("size",limit+1).query((rs,n)->{
                    String action=rs.getString("action");
                    String status=action.endsWith("_REQUESTED")?"PENDING":action.substring(action.indexOf('_')+1);
                    return new Activity(rs.getObject("id",UUID.class),action,rs.getTimestamp("created_at").toInstant(),
                            rs.getObject("pair",UUID.class),rs.getObject("resource_id",UUID.class),
                            new Person(rs.getObject("actor_id",UUID.class),rs.getString("display_name")),
                            rs.getString("description"),rs.getString("amount_paise"),status);
                }).list();
        if (rows.size()<=limit) return new Page(rows,null);
        var last=rows.get(limit-1);
        return new Page(rows.subList(0,limit),Base64.getUrlEncoder().withoutPadding()
                .encodeToString((last.occurredAt+","+last.id).getBytes(StandardCharsets.US_ASCII)));
    }
}
