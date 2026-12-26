CREATE TABLE account_rate_limits (
    key_hash char(64) PRIMARY KEY,
    expires_at timestamptz NOT NULL,
    attempts integer NOT NULL CHECK (attempts > 0)
);
CREATE INDEX account_rate_limits_expiry ON account_rate_limits(expires_at);
GRANT SELECT, INSERT ON account_rate_limits TO balancehub_app;

CREATE FUNCTION public.prune_account_limits() RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = pg_catalog
AS $$
    DELETE FROM public.account_rate_limits WHERE key_hash IN (
        SELECT key_hash FROM public.account_rate_limits
        WHERE expires_at <= statement_timestamp()
        ORDER BY expires_at LIMIT 32 FOR UPDATE SKIP LOCKED
    );
$$;
REVOKE ALL ON FUNCTION public.prune_account_limits() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.prune_account_limits() TO balancehub_app;
GRANT UPDATE (expires_at, attempts) ON account_rate_limits TO balancehub_app;
