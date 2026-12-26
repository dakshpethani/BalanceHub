package com.balancehub.expense;

import com.balancehub.auth.Problems.Failure;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import com.balancehub.common.MoneyCommands;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import com.balancehub.wallet.*;

import static com.balancehub.expense.ExpenseCommand.invalid;

@Service
class ExpenseService {
    private final JdbcClient db;
    private final MoneyCommands commands;

    private final WalletService wallets;
    ExpenseService(WalletService wallets,JdbcClient db, MoneyCommands commands) {
        this.wallets=wallets; this.db=db;
        this.commands=commands;
    }

    record Person(UUID id,String displayName) {}
    record Share(UUID id,Person user,String amountPaise,String status,Instant decidedAt,Instant createdAt) {}
    record Expense(UUID id,Person paidBy,String description,String category,LocalDate expenseDate,String currency,
                   @JsonInclude(JsonInclude.Include.NON_NULL) String totalPaise,
                   String splitType,List<Share> shares,Instant createdAt) {}
    record Page(List<Expense> items,String nextCursor) {}

    private void active(UUID actor) {
        if (db.sql("SELECT id FROM users WHERE id=? AND status='ACTIVE'").param(actor)
                .query(UUID.class).optional().isEmpty()) throw new Failure(401,"UNAUTHENTICATED");
    }

    @Transactional
    public JsonNode create(UUID actor, UUID key, JsonNode body) {
        active(actor);
        var choice=WalletChoice.parse(body);
        var command = ExpenseCommand.parse(choice.body(),actor,LocalDate.now(ZoneId.of("Asia/Kolkata")));
        UUID group=null;
        if (choice.body().has("groupId")) {
            if (!choice.body().get("groupId").isString()) throw invalid();
            group=ExpenseCommand.uuid(choice.body().get("groupId").asString());
        }
        final UUID groupId=group;
        Object intent=WalletChoice.intent(command,choice.enabled());
        return commands.once(actor,key,"/api/v1/expenses",group==null?intent:List.of(intent,group),201,()->{
            if (choice.enabled() && command.replacement()!=null) throw new Failure(400,"VALIDATION_ERROR");
            var expense=insertExpense(actor,key,command,groupId);
            if (choice.enabled()) wallets.sharedExpense(actor,expense.id());
            else if (command.shares().containsKey(actor.toString())) wallets.recognizedShare(actor);
            return expense;
        });
    }

    private Expense insertExpense(UUID actor, UUID key, ExpenseCommand command, UUID group) {
        if (command.replacement()!=null && db.sql("SELECT id FROM expenses WHERE id=? AND paid_by=?")
                .params(command.replacement(),actor).query(UUID.class).optional().isEmpty())
            throw new Failure(404,"NOT_FOUND");

        var peers = new ArrayList<>(command.shares().keySet().stream().map(UUID::fromString).toList());
        peers.remove(actor);
        var pairs = db.sql("""
                SELECT c.id,u.id AS peer FROM connections c JOIN users u ON
                    (u.id=c.user_low_id AND c.user_high_id=:actor OR u.id=c.user_high_id AND c.user_low_id=:actor)
                WHERE c.status='ACCEPTED' AND u.status='ACTIVE' AND u.id IN (:peers)
                ORDER BY c.id FOR UPDATE OF c
                """).param("actor",actor).param("peers",peers).query((rs,n) ->
                Map.entry(rs.getObject("peer",UUID.class),rs.getObject("id",UUID.class))).list();
        if (pairs.size()!=peers.size()) throw new Failure(403,"FORBIDDEN");
        if(group!=null && db.sql("""
                SELECT m.user_id FROM group_members m JOIN expense_groups g ON g.id=m.group_id
                WHERE g.owner_id=:owner AND g.id=:group AND m.status='ACCEPTED' AND m.user_id IN (:peers)
                ORDER BY m.user_id FOR UPDATE OF m
                """).param("owner",actor).param("group",group).param("peers",peers).query(UUID.class).list().size()!=peers.size())
            throw new Failure(403,"FORBIDDEN");
        Map<UUID,UUID> byUser = new HashMap<>();
        pairs.forEach(p -> byUser.put(p.getKey(),p.getValue()));

        UUID id=UUID.randomUUID();
        db.sql("""
                INSERT INTO expenses(id,paid_by,total_paise,currency,description,category,expense_date,split_type,replacement_of_id,group_id)
                VALUES (?,?,?,'INR',?,?,?,?,?,?)
                """).params(id,actor,command.total(),command.description(),command.category(),command.date(),
                command.split(),command.replacement(),group).update();
        audit(actor,"EXPENSE_CREATED","EXPENSE",id,key);
        for (var entry : command.shares().entrySet()) {
            UUID user=UUID.fromString(entry.getKey());
            UUID share=UUID.randomUUID();
            boolean self = user.equals(actor);
            db.sql("""
                    INSERT INTO expense_shares(id,expense_id,user_id,pair_id,amount_paise,status) VALUES (?,?,?,?,?,?)
                    """).params(share,id,user,byUser.get(user),entry.getValue(),self?"SELF":"PENDING").update();
            if (!self) {
                UUID event=audit(actor,"SHARE_REQUESTED","SHARE",share,key);
                db.sql("""
                        INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
                        VALUES (?,?,?,'SHARE_REQUESTED','EXPENSE',?,'A new expense share awaits your review.')
                        """).params(UUID.randomUUID(),user,event+":"+user,id).update();
            }
        }
        return detail(actor,id);
    }

    @Transactional
    public JsonNode decide(UUID actor, UUID expense, UUID share, String action, UUID key, JsonNode body) {
        active(actor);
        String target = switch (action) {
            case "approve" -> "APPROVED";
            case "reject" -> "REJECTED";
            case "cancel" -> "CANCELLED";
            default -> throw invalid();
        };
        if (body!=null && (!body.isObject() || !body.isEmpty() &&
                (!action.equals("reject") || body.size()!=1 || !body.has("reason") || !body.get("reason").isString())))
            throw invalid();
        String reason = body!=null && body.has("reason") ? body.get("reason").asString().strip() : "";
        if (reason.length()>200 || reason.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        String route = "/api/v1/expenses/"+expense+"/shares/"+share+"/"+action;
        return commands.once(actor,key,route,Map.of("reason",reason),200,
                () -> postDecision(actor,expense,share,target,key,reason));
    }

    private record Participants(UUID pair, UUID payer, UUID recipient, String status) {}

    private Share postDecision(UUID actor, UUID expense, UUID share, String target, UUID key, String reason) {
        // Lock only the pair here. Read the share again after waiting for concurrent decisions.
        var parties = db.sql("""
                SELECT c.id,e.paid_by,s.user_id,c.status
                FROM expense_shares s JOIN expenses e ON e.id=s.expense_id
                JOIN connections c ON c.id=s.pair_id AND c.user_low_id=least(e.paid_by,s.user_id)
                    AND c.user_high_id=greatest(e.paid_by,s.user_id)
                WHERE e.id=? AND s.id=? AND ? IN (e.paid_by,s.user_id)
                FOR UPDATE OF c
                """).params(expense,share,actor).query((rs,n)->new Participants(rs.getObject(1,UUID.class),
                rs.getObject(2,UUID.class),rs.getObject(3,UUID.class),rs.getString(4))).optional()
                .orElseThrow(()->new Failure(404,"NOT_FOUND"));
        boolean cancel = target.equals("CANCELLED");
        if (!actor.equals(cancel ? parties.payer() : parties.recipient())) throw new Failure(403,"FORBIDDEN");
        if (!parties.status().equals("ACCEPTED")) throw new Failure(409,"INVALID_STATE");

        // The conditional UPDATE takes the share lock; only the winning transition returns a row.
        Share result = db.sql("""
                UPDATE expense_shares s SET status=?,decided_at=clock_timestamp(),updated_at=clock_timestamp()
                FROM users u WHERE s.id=? AND s.expense_id=? AND s.pair_id=? AND s.user_id=?
                    AND s.status='PENDING' AND u.id=s.user_id
                RETURNING s.amount_paise,s.decided_at,s.created_at,u.display_name
                """).params(target,share,expense,parties.pair(),parties.recipient()).query((rs,n)->
                new Share(share,new Person(parties.recipient(),rs.getString("display_name")),
                        rs.getString("amount_paise"),target,rs.getTimestamp("decided_at").toInstant(),
                        rs.getTimestamp("created_at").toInstant())).optional()
                .orElseThrow(()->new Failure(409,"INVALID_STATE"));
        if (target.equals("APPROVED")) {
            db.sql("""
                    INSERT INTO ledger_entries(id,pair_id,creditor_id,debtor_id,amount_paise,entry_type,expense_share_id)
                    VALUES (?,?,?,?,?,'EXPENSE',?)
                    """).params(UUID.randomUUID(),parties.pair(),parties.payer(),parties.recipient(),
                    Long.parseLong(result.amountPaise()),share).update();
            wallets.recognizedShare(actor);
        }
        UUID recipient = cancel ? parties.recipient() : parties.payer();
        String type = "SHARE_"+target;
        UUID event = audit(actor,type,"SHARE",share,key);
        String message = "An expense share was "+target.toLowerCase(Locale.ROOT)+".";
        if (!reason.isEmpty()) message+=" Reason: "+reason;
        db.sql("""
                INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
                VALUES (?,?,?,?,'EXPENSE',?,?)
                """).params(UUID.randomUUID(),recipient,event+":"+recipient,type,expense,message).update();
        return result;
    }

    private UUID audit(UUID actor,String action,String type,UUID resource,UUID key) {
        UUID event=UUID.randomUUID();
        db.sql("""
                INSERT INTO audit_logs(id,actor_id,action,resource_type,resource_id,request_id) VALUES(?,?,?,?,?,?)
                """).params(event,actor,action,type,resource,key.toString()).update();
        return event;
    }

    Expense detail(UUID actor,UUID id) {
        active(actor);
        return read(actor," AND e.id=:id",Map.of("id",id),1).stream().findFirst()
                .orElseThrow(()->new Failure(404,"NOT_FOUND"));
    }

    Page list(UUID actor,String role,String category,LocalDate from,LocalDate to,int limit,String cursor) {
        active(actor);
        if (limit<1 || limit>100 || (from!=null && to!=null && from.isAfter(to))) throw invalid();
        var args = new HashMap<String,Object>();
        String filters="";
        if (role!=null) filters+=switch (role) {
            case "PAID" -> " AND e.paid_by=:actor";
            case "SHARED" -> " AND e.paid_by<>:actor";
            default -> throw invalid();
        };
        if (category!=null) {
            if (!ExpenseCommand.CATEGORIES.contains(category)) throw invalid();
            filters+=" AND e.category=:category";
            args.put("category",category);
        }
        if (from!=null) { filters+=" AND e.expense_date>=:fromDate"; args.put("fromDate",from); }
        if (to!=null) { filters+=" AND e.expense_date<=:toDate"; args.put("toDate",to); }
        if (cursor!=null) {
            if (cursor.length()>120) throw invalid();
            try {
                String decoded=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.US_ASCII);
                String[] parts=decoded.split(",",-1);
                if (parts.length!=2) throw invalid();
                Instant time=Instant.parse(parts[0]);
                if (time.isBefore(Instant.EPOCH) || time.isAfter(Instant.now().plusSeconds(86400))) throw invalid();
                args.put("time",Timestamp.from(time));
                args.put("last",ExpenseCommand.uuid(parts[1]));
                filters+=" AND (e.created_at,e.id)<(:time,:last)";
            } catch (DateTimeException | IllegalArgumentException ex) { throw invalid(); }
        }
        var rows=read(actor,filters,args,limit+1);
        if (rows.size()<=limit) return new Page(rows,null);
        var last=rows.get(limit-1);
        return new Page(rows.subList(0,limit),Base64.getUrlEncoder().withoutPadding()
                .encodeToString((last.createdAt()+","+last.id()).getBytes(StandardCharsets.US_ASCII)));
    }

    // Page parents before joining shares. Both redactions happen in SQL for list and detail.
    private List<Expense> read(UUID actor,String filters,Map<String,?> args,int size) {
        String sql="""
                WITH page AS (
                    SELECT e.* FROM expenses e WHERE (e.paid_by=:actor OR EXISTS
                        (SELECT FROM expense_shares s WHERE s.expense_id=e.id AND s.user_id=:actor))
                """ + filters + """
                    ORDER BY e.created_at DESC,e.id DESC LIMIT :size
                )
                SELECT p.id,p.paid_by,p.description,p.category,p.expense_date,p.created_at,p.split_type,
                    CASE WHEN p.paid_by=:actor THEN p.total_paise END AS total,
                    payer.display_name AS payer_name,s.id AS share_id,s.user_id,u.display_name,
                    s.amount_paise,s.status,s.decided_at,s.created_at AS shared_at
                FROM page p JOIN users payer ON payer.id=p.paid_by
                JOIN expense_shares s ON s.expense_id=p.id AND (p.paid_by=:actor OR s.user_id=:actor)
                JOIN users u ON u.id=s.user_id
                ORDER BY p.created_at DESC,p.id DESC,s.user_id
                """;
        return db.sql(sql).params(args).param("actor",actor).param("size",size).query(rs -> {
            var result=new ArrayList<Expense>();
            while(rs.next()) {
                UUID id=rs.getObject("id",UUID.class);
                if (result.isEmpty() || !result.getLast().id().equals(id)) {
                    Person payer=new Person(rs.getObject("paid_by",UUID.class),rs.getString("payer_name"));
                    result.add(new Expense(id,payer,rs.getString("description"),rs.getString("category"),
                            rs.getObject("expense_date",LocalDate.class),"INR",rs.getString("total"),
                            rs.getString("split_type"),new ArrayList<>(),rs.getTimestamp("created_at").toInstant()));
                }
                var decided=rs.getTimestamp("decided_at");
                result.getLast().shares().add(new Share(rs.getObject("share_id",UUID.class),
                        new Person(rs.getObject("user_id",UUID.class),rs.getString("display_name")),
                        rs.getString("amount_paise"),rs.getString("status"),
                        decided==null?null:decided.toInstant(),rs.getTimestamp("shared_at").toInstant()));
            }
            return result;
        });
    }
}
