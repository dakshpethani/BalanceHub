-- Roles and database/schema permissions are prepared out of band by the administrator.
DO $$
BEGIN
    IF current_user <> 'balancehub_migration' THEN
        RAISE EXCEPTION 'Use the dedicated BalanceHub migration login';
    END IF;
END $$;

REVOKE ALL PRIVILEGES ON TABLE public.flyway_schema_history, public.users, public.refresh_sessions,
    public.connections, public.audit_logs, public.expenses, public.expense_shares, public.settlements,
    public.disputes, public.share_corrections, public.ledger_entries, public.notifications,
    public.idempotency_keys, public.wallets, public.wallet_transactions FROM PUBLIC, balancehub_app;
REVOKE EXECUTE ON FUNCTION public.prevent_history_change(), public.provision_wallet() FROM PUBLIC, balancehub_app;
ALTER FUNCTION public.provision_wallet() SET search_path = pg_catalog, public;
ALTER FUNCTION public.prevent_history_change() SET search_path = pg_catalog, public;

GRANT SELECT, INSERT ON public.users, public.refresh_sessions, public.connections, public.expenses,
    public.expense_shares, public.settlements, public.disputes, public.share_corrections,
    public.ledger_entries, public.notifications, public.idempotency_keys, public.wallet_transactions
    TO balancehub_app;
GRANT INSERT, SELECT (id,actor_id,action,resource_type,resource_id,created_at)
    ON public.audit_logs TO balancehub_app;
GRANT UPDATE (display_name,updated_at) ON public.users TO balancehub_app;
GRANT UPDATE (revoked_at,replaced_by_id) ON public.refresh_sessions TO balancehub_app;
GRANT UPDATE (requested_by,status,updated_at) ON public.connections TO balancehub_app;
GRANT UPDATE (status,decided_at,updated_at) ON public.expense_shares, public.settlements,
    public.share_corrections TO balancehub_app;
GRANT UPDATE (status,dismissal_requested_by,resolved_at,updated_at) ON public.disputes TO balancehub_app;
GRANT UPDATE (read_at) ON public.notifications TO balancehub_app;
GRANT UPDATE (response_status,response_body) ON public.idempotency_keys TO balancehub_app;

-- PostgreSQL requires UPDATE on at least one column for SELECT FOR UPDATE.
-- Allow the wallet row lock, but reject actual writes to the wallet identity/timestamp.
CREATE TRIGGER immutable_wallets BEFORE UPDATE OR DELETE ON public.wallets
    FOR EACH ROW EXECUTE FUNCTION public.prevent_history_change();
GRANT SELECT, INSERT (user_id), UPDATE (created_at) ON public.wallets TO balancehub_app;
