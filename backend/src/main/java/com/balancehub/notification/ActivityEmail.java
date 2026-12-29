package com.balancehub.notification;

import java.util.*;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Notifications are the outbox. No network calls or extra writes in a financial transaction. */
@Component
@Profile("smtp-inbox")
public class ActivityEmail {
    private final JdbcTemplate db;
    private final OutboundMail mail;

    public ActivityEmail(JdbcTemplate db,OutboundMail mail) {
        this.db=db;
        this.mail=mail;
    }

    private static final Map<String,String> EVENTS=Map.ofEntries(
        Map.entry("CONNECTION_REQUESTED","You have a new connection request."),
        Map.entry("SHARE_REQUESTED","A shared expense is ready for your review."),
        Map.entry("SHARE_APPROVED","An expense share was approved."),
        Map.entry("SHARE_REJECTED","An expense share was declined."),
        Map.entry("SHARE_CANCELLED","An expense share was cancelled."),
        Map.entry("SETTLEMENT_REQUESTED","A settlement record is ready for your review."),
        Map.entry("SETTLEMENT_CONFIRMED","Your settlement record was confirmed."),
        Map.entry("SETTLEMENT_REMINDER","A settlement record still needs your review."),
        Map.entry("BUDGET_LIMIT","You have reached a budget limit."),
        Map.entry("LOW_FUNDS","Your tracked funds have reached your alert threshold.")
    );

    private record Claim(UUID id,int attempt) {}

    // Keep all identity and consent checks on the database side. No event message or
    // user-entered description is copied to email.
    private static final String ELIGIBLE="""
        u.id=n.user_id AND u.status='ACTIVE' AND u.email_verified_at<=n.created_at
        AND u.activity_email_since<=n.created_at AND n.read_at IS NULL AND n.emailed_at IS NULL
        AND n.created_at>clock_timestamp()-interval '24 hours'
        AND CASE
          WHEN n.event_type='CONNECTION_REQUESTED' THEN EXISTS
            (SELECT FROM connections c WHERE c.id=n.resource_id AND c.status='PENDING'
             AND n.user_id IN(c.user_low_id,c.user_high_id) AND c.requested_by<>n.user_id)
          WHEN n.event_type='SHARE_REQUESTED' THEN EXISTS
            (SELECT FROM expense_shares s WHERE s.expense_id=n.resource_id AND s.user_id=n.user_id AND s.status='PENDING')
          WHEN n.event_type IN ('SETTLEMENT_REQUESTED','SETTLEMENT_REMINDER') THEN EXISTS
            (SELECT FROM settlements s WHERE s.id=n.resource_id AND s.receiver_id=n.user_id AND s.status='PENDING')
          WHEN n.event_type='SETTLEMENT_CONFIRMED' THEN EXISTS
            (SELECT FROM settlements s WHERE s.id=n.resource_id AND s.sender_id=n.user_id AND s.status='CONFIRMED')
          WHEN n.event_type IN ('BUDGET_LIMIT','LOW_FUNDS') THEN n.resource_id=n.user_id
          ELSE EXISTS (SELECT FROM expenses e WHERE e.id=n.resource_id AND e.paid_by=n.user_id)
        END
        """;

    @Scheduled(fixedDelay=5000)
    @Transactional(propagation=Propagation.NEVER)
    public void drain() {
        // Close stale jobs without touching notification contents or financial records.
        db.update("""
            UPDATE notifications n SET email_due_at=NULL,
                email_status=CASE WHEN created_at<=clock_timestamp()-interval '24 hours' THEN 'EXPIRED'
                    WHEN email_attempts>=3 THEN 'FAILED' ELSE 'SKIPPED' END,
                email_failure=CASE WHEN email_attempts>=3 THEN 'INTERRUPTED' ELSE email_failure END
            WHERE n.email_due_at<=clock_timestamp() AND n.emailed_at IS NULL
              AND (email_attempts>=3 OR NOT (n.event_type=ANY(?)) OR NOT EXISTS (
                  SELECT FROM users u WHERE
            """+ELIGIBLE+") )",(Object)EVENTS.keySet().toArray(String[]::new));
        for(int i=0;i<8;i++) {
            var claims=db.query("""
                WITH due AS (
                    SELECT n.id FROM notifications n JOIN users u ON u.id=n.user_id
                    WHERE n.email_due_at IS NOT NULL AND n.email_due_at<=clock_timestamp()
                    AND n.email_attempts<3 AND n.event_type=ANY(?)
                    AND
                    """+ELIGIBLE+"""
                    ORDER BY n.created_at,n.id LIMIT 1 FOR UPDATE OF n SKIP LOCKED
                )
                UPDATE notifications n SET email_attempts=email_attempts+1,email_status='PROCESSING',email_failure=NULL,
                    email_due_at=clock_timestamp()+interval '2 minutes'
                FROM due WHERE n.id=due.id RETURNING n.id,n.email_attempts
                """,(rs,row)->new Claim(rs.getObject(1,UUID.class),rs.getInt(2)),
                (Object)EVENTS.keySet().toArray(String[]::new));
            if(claims.isEmpty()) return;
            var claim=claims.getFirst();
            var recipients=db.queryForList("""
                SELECT u.email,n.event_type FROM notifications n JOIN users u ON u.id=n.user_id
                WHERE n.id=? AND n.email_attempts=? AND
                """+ELIGIBLE,claim.id(),claim.attempt());
            if(recipients.isEmpty()) {
                db.update("""
                    UPDATE notifications SET email_due_at=NULL,email_status='SKIPPED'
                    WHERE id=? AND email_attempts=? AND email_status='PROCESSING'
                    """,claim.id(),claim.attempt());
                continue;
            }
            var recipient=recipients.getFirst();
            String summary=EVENTS.get(recipient.get("event_type"));
            try {
                mail.sendEmail((String)recipient.get("email"),"BalanceHub | Account activity",
                    "BalanceHub\n\n"+summary+"\n\nOpen Notifications in BalanceHub to see the details."+
                    "\n\nYou can turn off activity emails in Notifications.\nBalanceHub",
                    "notification/"+claim.id());
            } catch(RuntimeException failure) {
                String reason=MailFailure.reason(failure);
                boolean retry=claim.attempt()<3 && MailFailure.retryable(failure);
                db.update("""
                    UPDATE notifications SET email_status=?,email_failure=?,email_due_at=CASE WHEN ?
                        THEN clock_timestamp()+? * interval '1 second' ELSE NULL END
                    WHERE id=? AND email_attempts=? AND email_status='PROCESSING'
                    """,retry?"QUEUED":"FAILED",reason,retry,30 << (claim.attempt()-1),claim.id(),claim.attempt());
                LoggerFactory.getLogger(ActivityEmail.class).warn("Activity email attempt {} failed: {}",claim.attempt(),reason);
                continue;
            }
            db.update("""
                UPDATE notifications SET emailed_at=clock_timestamp(),email_due_at=NULL,email_status='ACCEPTED'
                WHERE id=? AND email_attempts=? AND email_status='PROCESSING'
                """,claim.id(),claim.attempt());
        }
    }
}
