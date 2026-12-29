package com.balancehub;

import java.util.TimeZone;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class BalanceHubApplication {
    public static void main(String[] args) throws Exception {
        // The PostgreSQL driver sends the JVM zone before session settings apply.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        if (args.length == 1 && args[0].equals("--check-runtime")) {
            var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                    required("SPRING_DATASOURCE_URL"), "balancehub_app", required("SPRING_DATASOURCE_PASSWORD"));
            new BalanceHubApplication().runtimeDatabaseGuard(new JdbcTemplate(source)).afterPropertiesSet();
            System.out.println("Restricted application login and runtimeDatabaseGuard passed");
            return;
        }
        if (args.length == 1 && args[0].equals("--migrate")) {
            migrate(required("SPRING_DATASOURCE_URL"),required("SPRING_FLYWAY_PASSWORD"));
            return;
        }
        var app = new SpringApplication(BalanceHubApplication.class);
        app.addInitializers(context -> LocalSettings.install(context.getEnvironment()));
        app.run(args);
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Missing " + name);
        return value;
    }

    static void migrate(String url,String password) {
        var flyway = Flyway.configure().dataSource(url,"balancehub_migration",password)
                .defaultSchema("public").createSchemas(false).cleanDisabled(true).load();
        flyway.migrate();
        flyway.validate();
    }

    @Bean
    InitializingBean runtimeDatabaseGuard(JdbcTemplate db) {
        return () -> {
            Boolean restricted = db.queryForObject("""
                    SELECT current_user='balancehub_app' AND session_user=current_user
                      AND NOT (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls)
                      AND NOT EXISTS (SELECT FROM pg_auth_members WHERE member=pg_roles.oid)
                      AND NOT has_database_privilege(current_database(),'CREATE,TEMPORARY')
                      AND NOT has_schema_privilege('public','CREATE')
                      AND NOT has_table_privilege('public.flyway_schema_history','SELECT,INSERT,UPDATE,DELETE,TRUNCATE')
                      AND NOT has_any_column_privilege('public.flyway_schema_history','SELECT,INSERT,UPDATE')
                      AND NOT EXISTS (
                          SELECT FROM pg_class c
                          WHERE c.relnamespace='public'::regnamespace AND c.relkind IN ('r','p')
                            AND (has_table_privilege(c.oid,'DELETE,TRUNCATE,TRIGGER')
                              OR c.relname IN ('ledger_entries','wallet_transactions','expenses','audit_logs','plan_receipts')
                                 AND has_any_column_privilege(c.oid,'UPDATE'))
                      )
                      AND has_table_privilege('public.account_challenges','INSERT')
                      AND has_table_privilege('public.account_rate_limits','INSERT')
                      AND has_function_privilege('public.prune_account_limits()','EXECUTE')
                      AND has_function_privilege('public.prune_account_records()','EXECUTE')
                      AND has_table_privilege('public.account_delivery','INSERT')
                      AND has_column_privilege('public.users','activity_email_since','UPDATE')
                      AND has_column_privilege('public.notifications','email_due_at','UPDATE')
                      AND has_column_privilege('public.notifications','email_attempts','UPDATE')
                      AND has_column_privilege('public.notifications','emailed_at','UPDATE')
                      AND has_column_privilege('public.account_delivery','next_attempt','UPDATE')
                      AND has_column_privilege('public.account_delivery','delivery_status','UPDATE')
                      AND has_column_privilege('public.account_delivery','accepted_at','UPDATE')
                      AND has_column_privilege('public.account_delivery','failure_reason','UPDATE')
                      AND has_column_privilege('public.notifications','email_status','UPDATE')
                      AND has_column_privilege('public.notifications','email_failure','UPDATE')
                      AND has_column_privilege('public.account_rate_limits','attempts','UPDATE')
                      AND has_column_privilege('public.users','email_verified_at','UPDATE')
                      AND has_table_privilege('public.monthly_limits','SELECT')
                      AND has_table_privilege('public.plan_receipts','INSERT')
                      AND has_column_privilege('public.audit_logs','actor_id','SELECT')
                      AND has_any_column_privilege('public.wallets','UPDATE')
                      AND NOT EXISTS (
                          SELECT FROM (VALUES
                            ('wallets','immutable_wallets'),('ledger_entries','immutable_ledger'),
                            ('wallet_transactions','immutable_wallet_transactions'),('expenses','immutable_expenses'),
                            ('audit_logs','immutable_audit'),('users','provision_wallet_after_registration')
                          ) required(tbl,trg)
                          WHERE NOT EXISTS (
                            SELECT FROM pg_trigger t WHERE t.tgrelid=('public.'||required.tbl)::regclass
                              AND t.tgname=required.trg AND t.tgenabled IN ('O','A')
                              AND t.tgfoid=CASE WHEN required.tbl='users' THEN 'public.provision_wallet()'::regprocedure
                                  ELSE 'public.prevent_history_change()'::regprocedure END
                          )
                      )
                    FROM pg_roles WHERE rolname=current_user
                    """, Boolean.class);
            if (!Boolean.TRUE.equals(restricted))
                throw new IllegalStateException("Expected restricted balancehub_app on a migrated BalanceHub database");
        };
    }
}
