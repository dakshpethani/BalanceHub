package com.balancehub.wallet;

import com.balancehub.auth.Problems.Failure;
import com.balancehub.common.MoneyCommands;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

@Service
public class WalletService {
    private final JdbcClient db;
    private final MoneyCommands commands;

    private final BudgetAlerts alerts;
    WalletService(JdbcClient db,MoneyCommands commands,BudgetAlerts alerts) {
        this.alerts=alerts;
        this.db=db;
        this.commands=commands;
    }

    public record Summary(String currency,String balancePaise,String openingPaise,String incomePaise,
                          String expenditurePaise) {}
    record Entry(UUID id,String kind,String amountPaise,String description,UUID expenseId,UUID settlementId,
                 Instant createdAt,String category,String fundSource) {}
    record Page(List<Entry> items,String nextCursor) {}
    private record Manual(String kind,long amount,String description) {}

    private static final RowMapper<Entry> ROW=(rs,n)->new Entry(rs.getObject("id",UUID.class),
            rs.getString("kind"),rs.getString("amount_paise"),rs.getString("description"),
            rs.getObject("expense_id",UUID.class),rs.getObject("settlement_id",UUID.class),
            rs.getTimestamp("created_at").toInstant(),rs.getString("category"),rs.getString("fund_source"));

    static Failure invalid() { return new Failure(400,"VALIDATION_ERROR"); }

    static UUID uuid(String input) {
        if (input==null || input.length()!=36) throw invalid();
        try {
            UUID value=UUID.fromString(input);
            if (!value.toString().equalsIgnoreCase(input)) throw invalid();
            return value;
        } catch (IllegalArgumentException ex) { throw invalid(); }
    }

    private void checkOwner(UUID actor,boolean lock) {
        if (db.sql("""
                SELECT w.user_id FROM wallets w JOIN users u ON u.id=w.user_id
                WHERE w.user_id=? AND u.status='ACTIVE'
                """+(lock?" FOR UPDATE OF w":"")).param(actor).query(UUID.class).optional().isEmpty())
            throw new Failure(401,"UNAUTHENTICATED");
    }

    public Summary summary(UUID actor) {
        checkOwner(actor,false);
        return totals(actor);
    }

    private Summary totals(UUID actor) {
        return db.sql("""
                SELECT coalesce(sum(amount_paise) FILTER (WHERE kind='OPENING'),0) AS opening,
                    coalesce(sum(amount_paise) FILTER (WHERE kind IN ('CASH_IN','SETTLEMENT_RECEIVED')),0) AS income,
                    coalesce(sum(amount_paise) FILTER (WHERE kind IN
                    ('CASH_OUT','PERSONAL_EXPENSE','SHARED_EXPENSE','SETTLEMENT_SENT')),0) AS spending
                FROM wallet_transactions WHERE wallet_id=?
                """).param(actor).query((rs,n)->{
            BigInteger opening=rs.getBigDecimal("opening").toBigIntegerExact();
            BigInteger income=rs.getBigDecimal("income").toBigIntegerExact();
            BigInteger spending=rs.getBigDecimal("spending").toBigIntegerExact();
            return new Summary("INR",opening.add(income).subtract(spending).toString(),
                    opening.toString(),income.toString(),spending.toString());
        }).single();
    }

    @Transactional
    public JsonNode record(UUID actor,UUID key,JsonNode body) {
        checkOwner(actor,false);
        if (!body.isObject()) throw invalid();
        if (body.size()==1 && body.has("settlementId")) {
            UUID id=uuid(text(body,"settlementId"));
            return commands.once(actor,key,"/api/v1/wallet/transactions",Map.of("settlementId",id),201,
                    ()->settlement(actor,id,true));
        }
        if (!Set.of("kind","amountPaise","description","currency","category","fundSource").containsAll(body.propertyNames())) throw invalid();
        String kind=text(body,"kind");
        String amount=text(body,"amountPaise");
        if (!Set.of("OPENING","CASH_IN","CASH_OUT","PERSONAL_EXPENSE").contains(kind) ||
                !"INR".equals(text(body,"currency")) || !amount.matches("[1-9][0-9]{0,8}") ||
                Long.parseLong(amount)>100_000_000) throw invalid();
        String description=body.has("description")?text(body,"description").strip():kind.replace('_',' ');
        if (description.isEmpty() || description.length()>200 ||
                description.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        var command=new Manual(kind,Long.parseLong(amount),description);
        String category=body.has("category")?text(body,"category"):"OTHER";
        String source=body.has("fundSource")?text(body,"fundSource"):"UNSPECIFIED";
        if (!Set.of("FOOD","GROCERIES","RENT","UTILITIES","TRAVEL","ENTERTAINMENT","OTHER").contains(category)
                || !Set.of("BANK","CASH","UNSPECIFIED").contains(source)) throw invalid();
        Object intent=body.has("category")||body.has("fundSource")?List.of(command,category,source):command;
        return commands.once(actor,key,"/api/v1/wallet/transactions",intent,201,
                ()->append(actor,kind,command.amount,description,null,null,category,source));
    }

    private static String text(JsonNode body,String name) {
        if (!body.has(name) || !body.get(name).isString()) throw invalid();
        return body.get(name).asString();
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void recognizedShare(UUID actor) {
        // Serialize threshold checks with concurrent wallet writes and other approvals.
        checkOwner(actor,true);
        alerts.check(actor);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void sharedExpense(UUID actor,UUID id) {
        var expense=db.sql("SELECT total_paise,description,category FROM expenses WHERE id=? AND paid_by=?")
                .params(id,actor).query().listOfRows().stream().findFirst().orElseThrow(()->new Failure(404,"NOT_FOUND"));
        append(actor,"SHARED_EXPENSE",(Long)expense.get("total_paise"),(String)expense.get("description"),id,null,(String)expense.get("category"),"UNSPECIFIED");
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void payment(UUID actor,UUID id) { settlement(actor,id,false); }

    private Entry settlement(UUID actor,UUID id,boolean requireConfirmed) {
        var payment=db.sql("""
                SELECT sender_id,amount_paise,status FROM settlements
                WHERE id=? AND ? IN (sender_id,receiver_id)
                """).params(id,actor).query().listOfRows().stream().findFirst().orElseThrow(()->new Failure(404,"NOT_FOUND"));
        boolean sent=actor.equals(payment.get("sender_id"));
        if ((requireConfirmed || !sent) && !"CONFIRMED".equals(payment.get("status")))
            throw new Failure(409,"INVALID_STATE");
        return append(actor,sent?"SETTLEMENT_SENT":"SETTLEMENT_RECEIVED",(Long)payment.get("amount_paise"),
                sent?"Settlement paid":"Settlement received",null,id,"OTHER","UNSPECIFIED");
    }

    // Shared workflows lock their pair(s) first. No wallet writer takes a pair lock after this point.
    private Entry append(UUID actor,String kind,long amount,String description,UUID expense,UUID settlement,String category,String source) {
        checkOwner(actor,true);
        Summary current=totals(actor);
        if (kind.equals("OPENING") && !current.openingPaise.equals("0"))
            throw new Failure(409,"OPENING_ALREADY_SET");
        if (settlement!=null && db.sql("SELECT id FROM wallet_transactions WHERE wallet_id=? AND settlement_id=?")
                .params(actor,settlement).query(UUID.class).optional().isPresent())
            throw new Failure(409,"ALREADY_RECORDED");
        if (Set.of("CASH_OUT","PERSONAL_EXPENSE","SHARED_EXPENSE","SETTLEMENT_SENT").contains(kind)
                && new BigInteger(current.balancePaise).compareTo(BigInteger.valueOf(amount))<0)
            throw new Failure(409,"INSUFFICIENT_WALLET_BALANCE");
        Entry result=db.sql("""
                INSERT INTO wallet_transactions(id,wallet_id,kind,amount_paise,description,expense_id,settlement_id,category,fund_source)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING *
                """).params(UUID.randomUUID(),actor,kind,amount,description,expense,settlement,category,source).query(ROW).single();
        alerts.check(actor);
        return result;
    }

    Page history(UUID actor,int limit,String cursor,UUID settlement) {
        checkOwner(actor,false);
        if (limit<1 || limit>100) throw invalid();
        String filters="";
        Map<String,Object> args=new HashMap<>();
        if (settlement!=null) {filters+=" AND settlement_id=:settlement";args.put("settlement",settlement);}
        if (cursor!=null) {
            if (cursor.length()>120) throw invalid();
            try {
                String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.US_ASCII).split(",",-1);
                if (parts.length!=2) throw invalid();
                Instant time=Instant.parse(parts[0]);
                if (time.isBefore(Instant.EPOCH)||time.isAfter(Instant.now().plusSeconds(86400))) throw invalid();
                filters+=" AND (created_at,id)<(:time,:last)";
                args.put("time",Timestamp.from(time));
                args.put("last",uuid(parts[1]));
            } catch (IllegalArgumentException | DateTimeException ex) { throw invalid(); }
        }
        var items=db.sql("SELECT * FROM wallet_transactions WHERE wallet_id=:actor"+filters+
                " ORDER BY created_at DESC,id DESC LIMIT :size")
                .params(args).param("actor",actor).param("size",limit+1).query(ROW).list();
        if (items.size()<=limit) return new Page(items,null);
        Entry last=items.get(limit-1);
        String next=Base64.getUrlEncoder().withoutPadding().encodeToString(
                (last.createdAt+","+last.id).getBytes(StandardCharsets.US_ASCII));
        return new Page(items.subList(0,limit),next);
    }
}
