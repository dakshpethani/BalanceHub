package com.balancehub.auth;

import java.util.List;
import com.balancehub.notification.MailFailure;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile({"smtp-inbox","local-inbox"})
public class DeliveryJobs {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final AccountActions actions;

    DeliveryJobs(JdbcTemplate db,TransactionTemplate tx,AccountActions actions) {
        this.db=db;
        this.tx=tx;
        this.actions=actions;
    }

    // Persist the same work for known and unknown addresses. Never store plaintext codes.
    @org.springframework.transaction.annotation.Transactional
    public void enqueue(UUID actor,String email,String purpose) {
        enqueue(actor,email,purpose,false);
    }

    @org.springframework.transaction.annotation.Transactional
    public void request(UUID actor,String email,String purpose) {
        enqueue(actor,email,purpose,true);
    }

    private void enqueue(UUID actor,String email,String purpose,boolean cooldown) {
        // Serialize admission only, preserving the existing 64-job overload response across replicas.
        db.execute("SELECT pg_advisory_xact_lock(130013, 1)");
        String digest=AccountActions.digest(email);
        // Preserve the first request during cooldown, even for an unknown address.
        if(cooldown && Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT FROM account_delivery WHERE email_hash=? AND purpose=?
                AND requested_at>clock_timestamp()-interval '60 seconds')
            """,Boolean.class,digest,purpose))) return;
        if (db.queryForObject("""
            SELECT count(*) FROM account_delivery WHERE next_attempt IS NOT NULL
              AND requested_at>clock_timestamp()-interval '15 minutes'
            """,Integer.class)>=64) throw new Problems.Failure(503,"DELIVERY_UNAVAILABLE");
        db.update("""
            INSERT INTO account_delivery(email_hash,purpose,actor,request_id,next_attempt)
            VALUES (?,?,?,?,clock_timestamp())
            ON CONFLICT(email_hash,purpose) DO UPDATE SET actor=excluded.actor,
              request_id=excluded.request_id,requested_at=excluded.requested_at,
              next_attempt=excluded.next_attempt,attempts=0,delivery_status='QUEUED',failure_reason=NULL,accepted_at=NULL
            """,digest,purpose,actor,UUID.randomUUID());
    }

    private static final class Attempt {
        String email, purpose, code;
        int number;
    }

    private Attempt claim(UUID request) {
        // Use the same lock order as confirmation. A stale worker cannot replace a newer code.
        List<String> recipients=db.queryForList("""
            SELECT u.email FROM users u JOIN account_delivery j
              ON j.email_hash=encode(sha256(convert_to(u.email,'UTF8')),'hex')
            WHERE j.request_id=? AND u.status='ACTIVE' AND u.created_at<=j.requested_at
              AND (j.actor IS NULL OR j.actor=u.id)
            FOR UPDATE OF u
            """,String.class,request);
        var jobs=db.queryForList("""
            SELECT actor,purpose,attempts FROM account_delivery WHERE request_id=?
            AND next_attempt<=clock_timestamp() AND attempts<3
            AND requested_at>clock_timestamp()-interval '15 minutes'
            FOR UPDATE SKIP LOCKED
            """,request);
        if(jobs.isEmpty()) return null;
        var job=jobs.getFirst();
        Attempt work=new Attempt();
        work.purpose=(String)job.get("purpose");
        work.number=((Number)job.get("attempts")).intValue()+1;
        if(!recipients.isEmpty()) {
            work.email=recipients.getFirst();
            if(!work.purpose.equals("changed"))
                work.code=actions.issue((UUID)job.get("actor"),work.email,work.purpose);
        }
        // Lease before contacting SMTP. A crash leaves a bounded retry, without an open transaction.
        boolean ready=work.email!=null && (work.purpose.equals("changed") || work.code!=null);
        db.update("""
            UPDATE account_delivery SET attempts=?,delivery_status=?,failure_reason=NULL,next_attempt=CASE WHEN ?
                THEN clock_timestamp()+interval '2 minutes' ELSE NULL END WHERE request_id=?
            """,work.number,ready?"PROCESSING":"SKIPPED",ready,request);
        return ready ? work : null;
    }

    public void drain(AccountDelivery delivery) {
        db.update("""
            UPDATE account_delivery SET delivery_status='FAILED',failure_reason='INTERRUPTED',next_attempt=NULL
            WHERE delivery_status='PROCESSING' AND attempts>=3 AND next_attempt<=clock_timestamp()
            """);
        List<UUID> requests=db.queryForList("""
            SELECT request_id FROM account_delivery WHERE next_attempt<=clock_timestamp()
              AND requested_at>clock_timestamp()-interval '15 minutes'
            ORDER BY next_attempt LIMIT 8
            """,UUID.class);
        for(UUID request:requests) {
            Attempt work=tx.execute(status->claim(request));
            if(work==null) continue;
            if(!Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT FROM account_delivery WHERE request_id=? AND attempts=?
                    AND delivery_status='PROCESSING' AND requested_at>clock_timestamp()-interval '15 minutes')
                """,Boolean.class,request,work.number))) continue;
            String reason=null;
            boolean retry=false;
            try {
                delivery.send(work.purpose,work.email,work.code);
            } catch(RuntimeException failure) {
                reason=MailFailure.reason(failure);
                retry=work.number<3 && MailFailure.retryable(failure);
            }
            String outcome=reason==null?"ACCEPTED":retry?"QUEUED":"FAILED";
            db.update("""
                UPDATE account_delivery SET delivery_status=?,failure_reason=?,
                  accepted_at=CASE WHEN ? THEN clock_timestamp() ELSE NULL END,
                  next_attempt=CASE WHEN ?
                  THEN clock_timestamp()+? * interval '1 second' ELSE NULL END
                WHERE request_id=? AND attempts=? AND delivery_status='PROCESSING'
                """,outcome,reason,reason==null,retry,30 << (work.number-1),request,work.number);
            if(reason!=null) LoggerFactory.getLogger(DeliveryJobs.class)
                .warn("Account mail {} attempt {} {} {}",work.purpose,work.number,outcome,reason);
        }
    }
}

@Component
@Profile("smtp-inbox")
class SmtpWorker {
    private final DeliveryJobs jobs;
    private final AccountDelivery delivery;

    SmtpWorker(DeliveryJobs jobs,AccountDelivery delivery) {
        this.jobs=jobs;
        this.delivery=delivery;
    }

    @Scheduled(fixedDelay=2000)
    void poll() { jobs.drain(delivery); }
}
