package com.balancehub.settlement;

import com.balancehub.auth.Problems.Failure;
import com.balancehub.common.MoneyCommands;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import com.balancehub.wallet.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import static com.balancehub.settlement.SettlementCommand.invalid;

@Service
class SettlementService {
    private final JdbcClient db;
    private final MoneyCommands commands;
    private static final String ROUTE="/api/v1/settlements";
    private static final Set<String> STATES=Set.of("PENDING","CONFIRMED","REJECTED","CANCELLED");

    private final WalletService wallets;
    SettlementService(WalletService wallets,JdbcClient db,MoneyCommands commands) {
        this.wallets=wallets; this.db=db;
        this.commands=commands;
    }

    record Person(UUID id,String displayName) {}
    record Payment(UUID id,UUID connectionId,Person sender,Person receiver,String amountPaise,
                   String currency,String method,String note,String reference,boolean disputed,String decisionReason,String status,Instant createdAt,Instant decidedAt) {}
    record Page(List<Payment> items,String nextCursor) {}

    private static final String VISIBLE="""
            SELECT s.*,a.display_name AS sender,b.display_name AS receiver
            FROM settlements s JOIN users a ON a.id=s.sender_id JOIN users b ON b.id=s.receiver_id
            WHERE :actor IN (s.sender_id,s.receiver_id)
            """;
    private static final RowMapper<Payment> MAP=(rs,n)->{
        Timestamp decided=rs.getTimestamp("decided_at");
        return new Payment(rs.getObject("id",UUID.class),rs.getObject("pair_id",UUID.class),
                new Person(rs.getObject("sender_id",UUID.class),rs.getString("sender")),
                new Person(rs.getObject("receiver_id",UUID.class),rs.getString("receiver")),
                rs.getString("amount_paise"),"INR",rs.getString("method"),rs.getString("note"),rs.getString("payment_reference"),rs.getBoolean("disputed"),rs.getString("decision_reason"),
                rs.getString("status"),rs.getTimestamp("created_at").toInstant(),
                decided==null?null:decided.toInstant());
    };

    private void active(UUID actor) {
        if (db.sql("SELECT id FROM users WHERE id=? AND status='ACTIVE'").param(actor)
                .query(UUID.class).optional().isEmpty()) throw new Failure(401,"UNAUTHENTICATED");
    }

    private Payment find(UUID actor,UUID id,boolean lock) {
        return db.sql(VISIBLE+" AND s.id=:id"+(lock?" FOR UPDATE OF s":""))
                .param("actor",actor).param("id",id).query(MAP).optional()
                .orElseThrow(()->new Failure(404,"NOT_FOUND"));
    }

    Payment detail(UUID actor,UUID id) {
        active(actor);
        return find(actor,id,false);
    }

    Page list(UUID actor,UUID pair,String status,int limit,String cursor,boolean incomingOnly) {
        active(actor);
        if (limit<1 || limit>100 || status!=null && !STATES.contains(status)) throw invalid();
        String filters=incomingOnly?" AND s.receiver_id=:actor":"";
        Map<String,Object> args=new HashMap<>();
        if (pair!=null) { filters+=" AND s.pair_id=:pair"; args.put("pair",pair); }
        if (status!=null) { filters+=" AND s.status=:status"; args.put("status",status); }
        if (cursor!=null) {
            if (cursor.length()>120) throw invalid();
            try {
                String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.US_ASCII).split(",",-1);
                if (parts.length!=2) throw invalid();
                Instant time=Instant.parse(parts[0]);
                if (time.isBefore(Instant.EPOCH)||time.isAfter(Instant.now().plusSeconds(86400))) throw invalid();
                filters+=" AND (s.created_at,s.id)<(:time,:last)";
                args.put("time",Timestamp.from(time));
                args.put("last",SettlementCommand.uuid(parts[1]));
            } catch (IllegalArgumentException | DateTimeException ex) { throw invalid(); }
        }
        var rows=db.sql(VISIBLE+filters+" ORDER BY s.created_at DESC,s.id DESC LIMIT :size")
                .params(args).param("actor",actor).param("size",limit+1).query(MAP).list();
        if (rows.size()<=limit) return new Page(rows,null);
        var last=rows.get(limit-1);
        String next=Base64.getUrlEncoder().withoutPadding().encodeToString(
                (last.createdAt+","+last.id).getBytes(StandardCharsets.US_ASCII));
        return new Page(rows.subList(0,limit),next);
    }

    // Acquire the same connection lock as expense creation, approval and removal.
    // Read aggregates in separate statements so a waiting writer sees the previous commit.
    private UUID lockPair(UUID actor,UUID pair) {
        return db.sql("""
                SELECT user_low_id,user_high_id,status FROM connections
                WHERE id=? AND ? IN (user_low_id,user_high_id) FOR UPDATE
                """).params(pair,actor).query((rs,n)->{
            if (!"ACCEPTED".equals(rs.getString("status"))) throw new Failure(409,"INVALID_STATE");
            UUID low=rs.getObject("user_low_id",UUID.class);
            return low.equals(actor)?rs.getObject("user_high_id",UUID.class):low;
        }).optional().orElseThrow(()->new Failure(404,"NOT_FOUND"));
    }

    private BigInteger owed(UUID pair,UUID sender) {
        return db.sql("""
                SELECT coalesce(sum(CASE WHEN debtor_id=? THEN amount_paise ELSE -amount_paise END),0)
                FROM ledger_entries WHERE pair_id=?
                """).params(sender,pair).query(java.math.BigDecimal.class).single().toBigIntegerExact();
    }

    @Transactional
    public JsonNode create(UUID actor,UUID key,SettlementCommand command,String reference,boolean useWallet) {
        active(actor);
        Object intent=WalletChoice.intent(command,useWallet);
        return commands.once(actor,key,ROUTE,reference.isEmpty()?intent:List.of(intent,reference),201,()->{
            UUID pair=command.connectionId();
            UUID receiver=lockPair(actor,pair);
            var reserved=db.sql("""
                    SELECT coalesce(sum(amount_paise),0) FROM settlements
                    WHERE pair_id=? AND sender_id=? AND receiver_id=? AND status='PENDING'
                    """).params(pair,actor,receiver).query(java.math.BigDecimal.class).single().toBigIntegerExact();
            if (owed(pair,actor).subtract(reserved).compareTo(BigInteger.valueOf(command.amount()))<0)
                throw new Failure(409,"INSUFFICIENT_BALANCE");
            UUID id=UUID.randomUUID();
            db.sql("""
                    INSERT INTO settlements(id,pair_id,sender_id,receiver_id,amount_paise,method,note,status,payment_reference)
                    VALUES (?,?,?,?,?,?,nullif(?,''),'PENDING',nullif(?,''))
                    """).params(id,pair,actor,receiver,command.amount(),command.method(),command.note(),reference).update();
            if (useWallet) wallets.payment(actor,id);
            event(actor,receiver,id,key,"REQUESTED","");
            return find(actor,id,false);
        });
    }

    @Transactional
    public JsonNode decide(UUID actor,UUID id,String action,UUID key,String reason,boolean useWallet) {
        active(actor);
        boolean disputed=action.equals("dispute");
        if(disputed && reason.isBlank()) throw invalid();
        String status=switch(action) {
            case "confirm" -> "CONFIRMED";
            case "reject","dispute" -> "REJECTED";
            case "cancel" -> "CANCELLED";
            default -> throw invalid();
        };
        return commands.once(actor,key,ROUTE+"/"+id+"/"+action,WalletChoice.intent(Map.of("reason",reason),useWallet),200,()->{
            UUID pair=db.sql("SELECT pair_id FROM settlements WHERE id=? AND ? IN (sender_id,receiver_id)")
                    .params(id,actor).query(UUID.class).optional().orElseThrow(()->new Failure(404,"NOT_FOUND"));
            UUID other=lockPair(actor,pair);
            Payment payment=find(actor,id,true);
            boolean cancel=status.equals("CANCELLED");
            UUID sender=payment.sender.id, receiver=payment.receiver.id;
            if (!actor.equals(cancel?sender:receiver)) throw new Failure(403,"FORBIDDEN");
            if (!other.equals(cancel?receiver:sender) || !pair.equals(payment.connectionId) ||
                    !payment.status.equals("PENDING")) throw new Failure(409,"INVALID_STATE");
            if (status.equals("CONFIRMED")) {
                long amount=Long.parseLong(payment.amountPaise);
                if (owed(pair,sender).compareTo(BigInteger.valueOf(amount))<0)
                    throw new Failure(409,"SETTLEMENT_BALANCE_CHANGED");
                // The external payment offsets the sender's debt, it never transfers money.
                db.sql("""
                        INSERT INTO ledger_entries(id,pair_id,creditor_id,debtor_id,amount_paise,entry_type,settlement_id)
                        VALUES (?,?,?,?,?,'SETTLEMENT',?)
                        """).params(UUID.randomUUID(),pair,sender,receiver,amount,id).update();
            }
            db.sql("UPDATE settlements SET status=?,disputed=?,decision_reason=nullif(?,''),decided_at=clock_timestamp(),updated_at=clock_timestamp() WHERE id=?")
                    .params(status,disputed,reason,id).update();
            if (useWallet) wallets.payment(actor,id);
            event(actor,other,id,key,disputed?"DISPUTED":status,reason);
            return find(actor,id,false);
        });
    }

    private void event(UUID actor,UUID recipient,UUID id,UUID key,String state,String reason) {
        UUID event=UUID.randomUUID();
        String type="SETTLEMENT_"+state;
        db.sql("""
                INSERT INTO audit_logs(id,actor_id,action,resource_type,resource_id,request_id)
                VALUES (?,?,?,'SETTLEMENT',?,?)
                """).params(event,actor,type,id,key.toString()).update();
        String message="Settlement "+state.toLowerCase(Locale.ROOT)+".";
        if (!reason.isEmpty()) message+=" Reason: "+reason;
        db.sql("""
                INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
                VALUES (?,?,?,?,'SETTLEMENT',?,?)
                """).params(UUID.randomUUID(),recipient,event+":"+recipient,type,id,message).update();
    }
}
