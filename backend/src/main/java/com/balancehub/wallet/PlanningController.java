package com.balancehub.wallet;

import com.balancehub.auth.Problems.Failure;
import com.balancehub.common.MoneyCommands;
import java.math.BigInteger;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/planning")
class PlanningController {
    private final PlanningService plans;
    PlanningController(PlanningService plans) { this.plans=plans; }

    @GetMapping
    Object report(@AuthenticationPrincipal UUID actor,@RequestParam(required=false) String month) {
        return plans.report(actor,month);
    }
    @PostMapping
    JsonNode save(@AuthenticationPrincipal UUID actor,@RequestHeader(name="Idempotency-Key",required=false) String key,
                  @RequestBody JsonNode body) {
        return plans.save(actor,WalletService.uuid(key),body);
    }
}

@Service
class PlanningService {
    private final JdbcClient db;
    private final MoneyCommands commands;
    private final WalletService wallets;
    private final BudgetAlerts alerts;
    private final ObjectMapper json;
    private static final ZoneId IST=ZoneId.of("Asia/Kolkata");
    private static final Set<String> CATEGORIES=Set.of("FOOD","GROCERIES","RENT","UTILITIES","TRAVEL","ENTERTAINMENT","OTHER");

    PlanningService(JdbcClient db,MoneyCommands commands,WalletService wallets,BudgetAlerts alerts,ObjectMapper json) {
        this.db=db; this.commands=commands; this.wallets=wallets; this.alerts=alerts; this.json=json;
    }

    static BigInteger daily(BigInteger funds,BigInteger remaining,BigInteger reserved,int days) {
        return remaining.min(funds).subtract(reserved).max(BigInteger.ZERO).divide(BigInteger.valueOf(days));
    }

    record Item(UUID id,String label,String category,String amount,String cadence,LocalDate due,boolean recorded) {}
    record Group(UUID id,String name,String ownerName,boolean owner,String status,List<UUID> members) {}

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Object report(UUID actor,String month) {
        LocalDate today=LocalDate.now(IST);
        YearMonth ym=YearMonth.from(today);
        if(month!=null) try {
            ym=YearMonth.parse(month);
            if(ym.getYear()<1900 || ym.getYear()>9998) throw WalletService.invalid();
        } catch(DateTimeException e) {throw WalletService.invalid();}
        LocalDate start=ym.atDay(1), end=start.plusMonths(1);
        var funds=new BigInteger(wallets.summary(actor).balancePaise());
        Map<String,String> limits=new TreeMap<>();
        db.sql("SELECT category,amount FROM monthly_limits WHERE user_id=? AND period=?")
                .params(actor,start).query((r,n)->limits.put(r.getString(1),r.getString(2))).list();
        List<Item> items=db.sql("""
                SELECT p.*,r.item_id IS NOT NULL AS recorded FROM planned_items p
                LEFT JOIN plan_receipts r ON r.item_id=p.id AND r.period=:start
                WHERE p.user_id=:actor AND p.active AND p.starts<:end
                    AND (p.cadence IN ('MONTHLY','TEMPLATE') OR p.starts>=:start)
                ORDER BY p.starts,p.id
                """).param("actor",actor).param("start",start).param("end",end).query((r,n)->
                new Item(r.getObject("id",UUID.class),r.getString("label"),r.getString("category"),r.getString("amount"),
                    r.getString("cadence"),start.withDayOfMonth(Math.min(start.lengthOfMonth(),r.getDate("starts").toLocalDate().getDayOfMonth())),
                    r.getBoolean("recorded"))).list();
        BigInteger reserved=items.stream().filter(i->!i.recorded && !i.cadence.equals("TEMPLATE"))
                .map(i->new BigInteger(i.amount)).reduce(BigInteger.ZERO,BigInteger::add);
        var rows=db.sql("WITH activity AS (" + BudgetActivity.SQL + ") " + """
                SELECT id,kind,amount_paise::text AS amount,description,category,source,day::text AS day
                FROM activity ORDER BY day DESC,created_at DESC,id DESC
                """).param("actor",actor).param("start",start).param("end",end)
                .query().listOfRows();
        BigInteger income=BigInteger.ZERO,spent=BigInteger.ZERO;
        Map<String,BigInteger> categories=new TreeMap<>(),kinds=new TreeMap<>();
        for(var row:rows) {
            var amount=new BigInteger((String)row.get("amount"));
            String kind=(String)row.get("kind");
            kinds.merge(kind,amount,BigInteger::add);
            if(kind.equals("CASH_IN")) income=income.add(amount);
            else {
                spent=spent.add(amount);
                categories.merge((String)row.get("category"),amount,BigInteger::add);
            }
        }
        var remaining=limits.containsKey("TOTAL")?new BigInteger(limits.get("TOTAL")).subtract(spent):null;
        int days=start.lengthOfMonth()-today.getDayOfMonth()+1;
        Map<String,Object> result=new TreeMap<>();
        result.put("month",ym.toString()); result.put("limits",limits); result.put("items",items);
        result.put("rows",rows); result.put("income",income.toString()); result.put("spent",spent.toString());
        result.put("reserved",reserved.toString()); result.put("remaining",remaining==null?null:remaining.toString());
        result.put("daily",ym.equals(YearMonth.from(today))?daily(funds,remaining==null?funds:remaining,reserved,days).toString():null);
        result.put("categories",strings(categories)); result.put("kinds",strings(kinds));
        result.put("pending",db.sql("""
            SELECT coalesce(sum(amount_paise) FILTER(WHERE sender_id=:actor),0)::text AS outgoing,
                   coalesce(sum(amount_paise) FILTER(WHERE receiver_id=:actor),0)::text AS incoming
            FROM settlements WHERE status='PENDING' AND :actor IN(sender_id,receiver_id)
            """).param("actor",actor).query().singleRow());
        result.put("groups",db.sql("""
            SELECT g.id,g.name,u.display_name,g.owner_id=:actor AS owner,
              CASE WHEN g.owner_id=:actor THEN 'OWNER' ELSE mine.status END AS state,
              ARRAY(SELECT user_id FROM group_members WHERE group_id=g.id AND status='ACCEPTED'
                    AND g.owner_id=:actor ORDER BY user_id) AS members
            FROM expense_groups g JOIN users u ON u.id=g.owner_id
            LEFT JOIN group_members mine ON mine.group_id=g.id AND mine.user_id=:actor
            WHERE g.owner_id=:actor OR mine.status IN ('INVITED','ACCEPTED') ORDER BY g.name,g.id
            """).param("actor",actor).query((r,n)->new Group(r.getObject(1,UUID.class),r.getString(2),
                r.getString(3),r.getBoolean(4),r.getString(5),Arrays.asList((UUID[])r.getArray(6).getArray()))).list());
        return result;
    }

    private static Map<String,String> strings(Map<String,BigInteger> input) {
        var map=new TreeMap<String,String>();
        input.forEach((k,v)->map.put(k,v.toString()));
        return map;
    }

    private static String field(JsonNode body,String name) {
        if(!body.has(name)||!body.get(name).isString()) throw WalletService.invalid();
        String value=body.get(name).asString().strip();
        if(value.isBlank()||value.length()>100||value.codePoints().anyMatch(Character::isISOControl)) throw WalletService.invalid();
        return value;
    }

    private static long amount(JsonNode body) {
        String value=field(body,"amount");
        if(!value.matches("0|[1-9][0-9]{0,8}")||Long.parseLong(value)>100000000) throw WalletService.invalid();
        return Long.parseLong(value);
    }

    @Transactional
    public JsonNode save(UUID actor,UUID key,JsonNode body) {
        String action=field(body,"action");
        wallets.summary(actor);
        return commands.once(actor,key,"/api/v1/planning",body,200,()->{
            LocalDate today=LocalDate.now(IST),period=today.withDayOfMonth(1);
            UUID id=UUID.randomUUID();
            switch(action) {
                case "LIMIT" -> {
                    String category=field(body,"category");
                    if(body.size()!=4 || !period.toString().substring(0,7).equals(field(body,"month")) ||
                       !(CATEGORIES.contains(category)||Set.of("TOTAL","LOW","ALLOWANCE").contains(category))) throw WalletService.invalid();
                    db.sql("SELECT user_id FROM wallets WHERE user_id=? FOR UPDATE").param(actor).query(UUID.class).single();
                    db.sql("""
                        INSERT INTO monthly_limits(user_id,period,category,amount) VALUES(?,?,?,?)
                        ON CONFLICT(user_id,period,category) DO UPDATE SET amount=excluded.amount
                        """).params(actor,period,category,amount(body)).update();
                    alerts.check(actor);
                }
                case "PLAN" -> {
                    String category=field(body,"category"),cadence=field(body,"cadence");
                    LocalDate starts;
                    try {starts=LocalDate.parse(field(body,"starts"));} catch(DateTimeException ex){throw WalletService.invalid();}
                    if(body.size()!=6||starts.isBefore(today)||starts.isAfter(today.plusYears(10))||amount(body)==0||
                       !CATEGORIES.contains(category)||!Set.of("MONTHLY","ONCE","TEMPLATE").contains(cadence)) throw WalletService.invalid();
                    db.sql("INSERT INTO planned_items(id,user_id,label,category,amount,starts,cadence) VALUES(?,?,?,?,?,?,?)")
                      .params(id,actor,field(body,"label"),category,amount(body),starts,cadence).update();
                }
                case "STOP" -> {
                    id=WalletService.uuid(field(body,"id"));
                    if(body.size()!=2||db.sql("UPDATE planned_items SET active=false WHERE id=? AND user_id=? AND active")
                       .params(id,actor).update()!=1) throw new Failure(404,"NOT_FOUND");
                }
                case "RECORD" -> {
                    id=WalletService.uuid(field(body,"id"));
                    if(body.size()!=4||!period.toString().substring(0,7).equals(field(body,"month"))) throw WalletService.invalid();
                    var row=db.sql("""
                        SELECT * FROM planned_items WHERE id=? AND user_id=? AND active AND starts<?
                        AND (cadence<>'ONCE' OR starts>=?) FOR UPDATE
                        """).params(id,actor,period.plusMonths(1),period).query().listOfRows().stream().findFirst()
                            .orElseThrow(()->new Failure(404,"NOT_FOUND"));
                    boolean repeat=!"TEMPLATE".equals(row.get("cadence"));
                    if(repeat && db.sql("SELECT count(*) FROM plan_receipts WHERE item_id=? AND period=?")
                       .params(id,period).query(Integer.class).single()!=0) throw new Failure(409,"ALREADY_RECORDED");
                    var entry=wallets.record(actor,UUID.randomUUID(),json.valueToTree(Map.of("kind","PERSONAL_EXPENSE",
                        "currency","INR","description",row.get("label"),"category",row.get("category"),
                        "amountPaise",row.get("amount").toString(),"fundSource",field(body,"fundSource"))));
                    if(repeat) db.sql("INSERT INTO plan_receipts VALUES(?,?,?)")
                        .params(id,period,UUID.fromString(entry.get("id").asString())).update();
                }
                case "GROUP" -> {
                    String name=field(body,"name");
                    if(body.size()!=3||name.length()>60||!body.has("members")||!body.get("members").isArray()
                            ||body.get("members").isEmpty()||body.get("members").size()>50) throw WalletService.invalid();
                    db.sql("INSERT INTO expense_groups VALUES(?,?,?)").params(id,actor,name).update();
                    Set<UUID> invited=new TreeSet<>();
                    for(var value:body.get("members")) {
                        if(!value.isString() || !invited.add(WalletService.uuid(value.asString()))) throw WalletService.invalid();
                    }
                    for(UUID peer:invited) {
                        if(db.sql("""
                            SELECT id FROM connections WHERE status='ACCEPTED' AND user_low_id=least(?::uuid,?::uuid)
                            AND user_high_id=greatest(?::uuid,?::uuid) FOR UPDATE
                            """).params(actor,peer,actor,peer).query(UUID.class).optional().isEmpty()) throw new Failure(403,"FORBIDDEN");
                        db.sql("INSERT INTO group_members VALUES(?,?,'INVITED')").params(id,peer).update();
                        notify(peer,"invite:"+id,"GROUP_INVITATION","Group invitation: "+name,id);
                    }
                }
                case "ACCEPT","DECLINE","LEAVE","REMOVE" -> {
                    id=WalletService.uuid(field(body,"id"));
                    boolean remove=action.equals("REMOVE");
                    if(body.size()!=(remove?3:2)) throw WalletService.invalid();
                    UUID member=remove?WalletService.uuid(field(body,"member")):actor;
                    String state=switch(action){case "ACCEPT" -> "ACCEPTED";case "DECLINE" -> "DECLINED";
                        case "LEAVE" -> "LEFT";default -> "REMOVED";};
                    UUID owner=db.sql("""
                        UPDATE group_members m SET status=? FROM expense_groups g WHERE m.group_id=g.id
                        AND g.id=? AND m.user_id=? AND m.status=? AND (NOT ? OR g.owner_id=?) RETURNING g.owner_id
                        """).params(state,id,member,remove||action.equals("LEAVE")?"ACCEPTED":"INVITED",remove,actor)
                        .query(UUID.class).optional().orElseThrow(()->new Failure(404,"NOT_FOUND"));
                    notify(remove?member:owner,state+":"+id+":"+member,"GROUP_CHANGE","Group membership "+state.toLowerCase(Locale.ROOT)+".",id);
                }
                case "REMIND" -> {
                    id=WalletService.uuid(field(body,"id"));
                    if(body.size()!=2) throw WalletService.invalid();
                    UUID receiver=db.sql("SELECT receiver_id FROM settlements WHERE id=? AND sender_id=? AND status='PENDING' FOR UPDATE")
                        .params(id,actor).query(UUID.class).optional().orElseThrow(()->new Failure(404,"NOT_FOUND"));
                    notify(receiver,"review:"+id+":"+today,"SETTLEMENT_REMINDER","Please review a pending payment record.",id);
                }
                default -> throw WalletService.invalid();
            }
            db.sql("INSERT INTO audit_logs(id,actor_id,action,resource_type,resource_id,request_id) VALUES(?,?,?,'PLANNING',?,?)")
                .params(UUID.randomUUID(),actor,"PLAN_"+action,id,key.toString()).update();
            return Map.of("id",id);
        });
    }

    private void notify(UUID user,String key,String event,String message,UUID id) {
        db.sql("""
            INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
            VALUES(?,?,?,?,?,?,?) ON CONFLICT(user_id,event_key) DO NOTHING
            """).params(UUID.randomUUID(),user,key,event,event.startsWith("GROUP")?"GROUP":"SETTLEMENT",id,message).update();
    }
}
