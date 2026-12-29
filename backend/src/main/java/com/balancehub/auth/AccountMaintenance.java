package com.balancehub.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
class AccountMaintenance {
    private final JdbcTemplate db;
    AccountMaintenance(JdbcTemplate db) { this.db=db; }

    @Scheduled(initialDelay=60000, fixedDelay=60000)
    void prune() {
        db.execute("SELECT public.prune_account_records()");
        db.execute("SELECT public.prune_account_limits()");
    }
}
