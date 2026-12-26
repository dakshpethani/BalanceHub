-- Only for a dedicated BalanceHub PostgreSQL 17 database. No password changes.
-- Run once before V8, or before V1 on an empty database. Stop on errors.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL search_path = pg_catalog, public;
DO $prepare$
DECLARE
    obj text;
BEGIN
    IF current_database() <> 'balancehub' OR current_user <> 'balancehub_admin'
       OR NOT EXISTS (SELECT FROM pg_database WHERE datname=current_database()
                      AND datdba=current_user::regrole) THEN
        RAISE EXCEPTION 'Expected dedicated local BalanceHub database and owner';
    END IF;
    IF (SELECT count(*) FROM pg_roles WHERE rolname IN ('balancehub_migration','balancehub_app')
        AND rolcanlogin AND NOT (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls)) <> 2
       OR EXISTS (SELECT FROM pg_auth_members WHERE member IN
           ('balancehub_app'::regrole,'balancehub_migration'::regrole)) THEN
        RAISE EXCEPTION 'Check both restricted logins and memberships before proceeding';
    END IF;
    IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
        IF (SELECT array_agg(version ORDER BY installed_rank) FROM public.flyway_schema_history
            WHERE success AND type='SQL')::text[] IS DISTINCT FROM ARRAY['1','2','3','4','5','6','7']
           OR EXISTS (SELECT FROM public.flyway_schema_history WHERE NOT success) THEN
            RAISE EXCEPTION 'Expected successful V1 through V7 only';
        END IF;
    ELSIF EXISTS (SELECT FROM pg_class WHERE relnamespace='public'::regnamespace AND relkind IN ('r','p','S')) THEN
        RAISE EXCEPTION 'Expected empty database or verified V7 history';
    END IF;
    REVOKE CREATE, TEMPORARY, CONNECT ON DATABASE balancehub FROM PUBLIC, balancehub_app, balancehub_migration;
    GRANT CONNECT ON DATABASE balancehub TO balancehub_app, balancehub_migration;
    REVOKE ALL ON SCHEMA public FROM PUBLIC, balancehub_app, balancehub_migration;
    GRANT USAGE, CREATE ON SCHEMA public TO balancehub_migration;
    GRANT USAGE ON SCHEMA public TO balancehub_app;
    ALTER DEFAULT PRIVILEGES FOR ROLE balancehub_migration REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;
    IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
        FOREACH obj IN ARRAY ARRAY['flyway_schema_history','users','refresh_sessions','connections',
            'audit_logs','expenses','expense_shares','settlements','disputes','share_corrections',
            'ledger_entries','notifications','idempotency_keys','wallets','wallet_transactions']
        LOOP
            IF NOT EXISTS (SELECT FROM pg_class WHERE relnamespace='public'::regnamespace
                       AND relname=obj AND relowner IN ('balancehub_admin'::regrole,'balancehub_migration'::regrole)) THEN
                RAISE EXCEPTION 'Missing table or unexpected owner for %',obj;
            END IF;
            EXECUTE format('ALTER TABLE public.%I OWNER TO balancehub_migration',obj);
        END LOOP;
        ALTER FUNCTION public.prevent_history_change() OWNER TO balancehub_migration;
        ALTER FUNCTION public.provision_wallet() OWNER TO balancehub_migration;
    END IF;
END
$prepare$;
COMMIT;
