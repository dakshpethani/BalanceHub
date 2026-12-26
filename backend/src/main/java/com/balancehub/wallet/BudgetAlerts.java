package com.balancehub.wallet;

import java.util.UUID;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class BudgetAlerts {
    private final JdbcClient db;
    BudgetAlerts(JdbcClient db) { this.db=db; }

    void check(UUID actor) {
        var start=LocalDate.now(ZoneId.of("Asia/Kolkata")).withDayOfMonth(1);
        db.sql("WITH activity AS (" + BudgetActivity.SQL + "), " + """
            current_limits AS (
              SELECT * FROM monthly_limits WHERE user_id=:actor AND amount>0 AND category<>'ALLOWANCE'
                AND period=:start
            ), exceeded AS (
              SELECT l.* FROM current_limits l WHERE CASE WHEN l.category='LOW' THEN
                (SELECT coalesce(sum(CASE WHEN kind IN ('OPENING','CASH_IN','SETTLEMENT_RECEIVED')
                 THEN amount_paise ELSE -amount_paise END),0) FROM wallet_transactions WHERE wallet_id=:actor)<=l.amount
              ELSE (SELECT coalesce(sum(amount_paise),0) FROM activity a
                WHERE a.kind<>'CASH_IN' AND (l.category='TOTAL' OR a.category=l.category))>=l.amount END
            )
            INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
            SELECT gen_random_uuid(),user_id,'budget:'||period||':'||category,
              CASE WHEN category='LOW' THEN 'LOW_FUNDS' ELSE 'BUDGET_LIMIT' END,'BUDGET',user_id,
              CASE WHEN category='LOW' THEN 'Tracked funds are low.' ELSE 'Monthly limit reached: '||category END
            FROM exceeded ON CONFLICT(user_id,event_key) DO NOTHING
            """).param("actor",actor).param("start",start).param("end",start.plusMonths(1)).update();
    }
}
