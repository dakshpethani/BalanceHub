package com.balancehub;

import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

// All database names, credentials, tools and paths belong to the disposable test container.
final class PilotDatabase {
    private final PostgreSQLContainer pg;

    PilotDatabase(PostgreSQLContainer pg) {
        this.pg = pg;
    }

    private void run(String... command) throws Exception {
        var result = pg.execInContainer(command);
        assertThat(result.getExitCode()).as("%s inside pilot fixture", command[0]).isZero();
    }

    private DriverManagerDataSource freshDatabase(String name) throws Exception {
        run("createdb", "-U", pg.getUsername(), name);
        String url = "jdbc:postgresql://" + pg.getHost() + ":" + pg.getMappedPort(5432) + "/" + name;
        return new DriverManagerDataSource(url, pg.getUsername(), pg.getPassword());
    }

    void upgrade() throws Exception {
        var target = freshDatabase("pilot_upgrade");
        var previous = Flyway.configure().dataSource(target).target("6").load();
        previous.migrate();
        var db = new JdbcTemplate(target);
        var id = UUID.randomUUID();
        db.update("""
                INSERT INTO users(id,email,display_name,password_hash)
                VALUES (?, 'upgrade@example.test', 'Upgrade fixture', 'unusable')
                """, id);
        db.update("""
                INSERT INTO wallet_transactions(id,wallet_id,kind,amount_paise,description)
                VALUES (?,?,'OPENING',10001,'Test opening')
                """, UUID.randomUUID(), id);
        // Historical V6 to V7 case. V7 to V8 ownership transfer runs on the main fixture.
        var current = Flyway.configure().dataSource(target).target("7").load();
        assertThat(current.migrate().migrationsExecuted).isPositive();
        // V8 intentionally remains pending on this historical upgrade fixture.
        assertThat(current.migrate().migrationsExecuted).isZero();
        assertThat(db.queryForObject("SELECT amount_paise FROM wallet_transactions WHERE wallet_id=?", Long.class,id))
                .isEqualTo(10001L);
        assertThat(db.queryForObject("""
                SELECT count(*) FROM pg_indexes WHERE schemaname='public'
                AND indexname IN ('audit_by_actor','notification_inbox')
                """,Integer.class)).isEqualTo(2);
    }

    void restore(JdbcTemplate source) throws Exception {
        var target = freshDatabase("pilot_restore");
        String archive = "/tmp/synthetic-pilot.dump";
        run("pg_dump", "-U", pg.getUsername(), "-Fc", "-f", archive, pg.getDatabaseName());
        run("pg_restore", "--list", archive);
        run("pg_restore", "-U", pg.getUsername(), "-d", "pilot_restore", "--exit-on-error",
                "--single-transaction", archive);
        Flyway.configure().dataSource(target).load().validate();
        JdbcTemplate restored = new JdbcTemplate(target);
        String tables = "SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename";
        var names = source.queryForList(tables,String.class);
        assertThat(names).contains("ledger_entries","wallet_transactions","settlements","notifications","audit_logs");
        assertThat(restored.queryForList(tables,String.class)).isEqualTo(names);
        for (String table : names) {
            assertThat(table).matches("[a-z_]+");
            // Compare every row including JSONB and timestamps without printing account data.
            String sql = "SELECT to_jsonb(t)::text FROM public." + table + " t ORDER BY 1";
            List<String> original = source.queryForList(sql,String.class);
            List<String> copy = restored.queryForList(sql,String.class);
            assertThat(original.equals(copy)).as("restored contents of %s",table).isTrue();
        }
        assertThat(restored.queryForObject("""
                SELECT count(*) FROM pg_trigger WHERE NOT tgisinternal AND tgenabled='O'
                  AND tgname IN ('immutable_ledger','immutable_wallet_transactions','immutable_audit',
                                 'immutable_expenses','immutable_wallets','provision_wallet_after_registration')
                """,Integer.class)).isEqualTo(6);
        System.out.println("MP-013 restore verified all " + names.size() + " public tables and six history/provisioning triggers");
        verifyGuards(restored);
    }

    // Exercise the constraints only on the restored disposable copy.
    private void verifyGuards(JdbcTemplate copy) {
        rejected(copy,"23514","""
                INSERT INTO connections(id,user_low_id,user_high_id,requested_by,status)
                SELECT gen_random_uuid(),id,id,id,'PENDING' FROM users LIMIT 1
                """);
        rejected(copy,"23514","""
                INSERT INTO wallet_transactions(id,wallet_id,kind,amount_paise,description)
                SELECT gen_random_uuid(),user_id,'INVALID',1,'Test' FROM wallets LIMIT 1
                """);
        rejected(copy,"23505","""
                INSERT INTO ledger_entries(id,pair_id,creditor_id,debtor_id,amount_paise,entry_type,expense_share_id)
                SELECT gen_random_uuid(),pair_id,creditor_id,debtor_id,amount_paise,entry_type,expense_share_id
                FROM ledger_entries WHERE entry_type='EXPENSE' LIMIT 1
                """);
        rejected(copy,"P0001","UPDATE ledger_entries SET amount_paise=amount_paise WHERE id=(SELECT id FROM ledger_entries LIMIT 1)");
        rejected(copy,"P0001","UPDATE wallet_transactions SET description=description WHERE id=(SELECT id FROM wallet_transactions LIMIT 1)");
        rejected(copy,"P0001","UPDATE audit_logs SET action=action WHERE id=(SELECT id FROM audit_logs LIMIT 1)");
    }

    private void rejected(JdbcTemplate copy,String expected,String sql) {
        var error=assertThrows(org.springframework.dao.DataAccessException.class,()->copy.update(sql));
        assertThat(error.getMostSpecificCause()).isInstanceOf(java.sql.SQLException.class);
        assertThat(((java.sql.SQLException)error.getMostSpecificCause()).getSQLState()).isEqualTo(expected);
    }
}
