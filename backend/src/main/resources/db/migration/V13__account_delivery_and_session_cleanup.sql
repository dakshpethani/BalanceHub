CREATE TABLE public.account_delivery (
    email_hash char(64) NOT NULL,
    purpose text NOT NULL CHECK (purpose IN ('reset','verify')),
    actor uuid REFERENCES public.users(id),
    request_id uuid NOT NULL UNIQUE,
    requested_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    next_attempt timestamptz,
    attempts smallint NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 3),
    PRIMARY KEY (email_hash,purpose),
    CHECK ((purpose = 'verify') = (actor IS NOT NULL))
);
CREATE INDEX account_delivery_due ON public.account_delivery(next_attempt) WHERE next_attempt IS NOT NULL;
CREATE INDEX account_delivery_age ON public.account_delivery(requested_at);
GRANT SELECT, INSERT ON public.account_delivery TO balancehub_app;
GRANT UPDATE (actor,request_id,requested_at,next_attempt,attempts) ON public.account_delivery TO balancehub_app;

CREATE INDEX refresh_expiry ON public.refresh_sessions(expires_at);
CREATE INDEX refresh_predecessor ON public.refresh_sessions(replaced_by_id) WHERE replaced_by_id IS NOT NULL;

-- Remove expired chain heads only. Never orphan a predecessor or remove live replay evidence.
CREATE FUNCTION public.prune_account_records() RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = pg_catalog
AS $$
    DELETE FROM public.refresh_sessions WHERE id IN (
        SELECT r.id FROM public.refresh_sessions r
        JOIN public.users u ON u.id=r.user_id
        WHERE r.expires_at <= statement_timestamp()
          AND NOT EXISTS (SELECT FROM public.refresh_sessions p WHERE p.replaced_by_id=r.id)
        ORDER BY r.expires_at LIMIT 250 FOR UPDATE OF u,r SKIP LOCKED
    );
    DELETE FROM public.account_delivery WHERE (email_hash,purpose) IN (
        SELECT email_hash,purpose FROM public.account_delivery
        WHERE requested_at < statement_timestamp()-interval '15 minutes'
        ORDER BY requested_at LIMIT 250 FOR UPDATE SKIP LOCKED
    );
$$;
REVOKE ALL ON FUNCTION public.prune_account_records() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.prune_account_records() TO balancehub_app;
