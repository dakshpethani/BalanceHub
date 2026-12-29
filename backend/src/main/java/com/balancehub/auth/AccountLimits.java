package com.balancehub.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile({"local-inbox","smtp-inbox"})
class AccountLimits {
    private final JdbcTemplate db;
    AccountLimits(JdbcTemplate db) { this.db=db; }

    // Independent commits count rejected attempts even when confirmation rolls back.
    void check(String key,int maximum) {
        db.execute("SELECT public.prune_account_limits()");
        int attempts=db.queryForObject("""
            INSERT INTO account_rate_limits AS l(key_hash,expires_at,attempts)
            VALUES (?,statement_timestamp()+interval '15 minutes',1)
            ON CONFLICT (key_hash) DO UPDATE SET
              attempts=CASE WHEN l.expires_at<=statement_timestamp() THEN 1 ELSE LEAST(l.attempts+1,?) END,
              expires_at=CASE WHEN l.expires_at<=statement_timestamp() THEN excluded.expires_at ELSE l.expires_at END
            RETURNING attempts
            """,Integer.class,AccountActions.digest(key),maximum+1);
        if(attempts>maximum) throw new Problems.Failure(429,"RATE_LIMITED");
    }
}
