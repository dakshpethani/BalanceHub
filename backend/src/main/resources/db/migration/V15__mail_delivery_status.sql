-- Preserve pre-upgrade records. A completed V14 job has no reliable transport outcome.
ALTER TABLE public.account_delivery
    DROP CONSTRAINT account_delivery_purpose_check,
    DROP CONSTRAINT account_delivery_check,
    ADD CHECK (purpose IN ('verify','reset','changed')),
    ADD CHECK ((purpose='reset') = (actor IS NULL)),
    ADD COLUMN delivery_status text NOT NULL DEFAULT 'UNKNOWN'
        CHECK (delivery_status IN ('UNKNOWN','QUEUED','PROCESSING','ACCEPTED','FAILED','EXPIRED','SKIPPED','CANCELLED')),
    ADD COLUMN failure_reason text CHECK (failure_reason IN ('AUTH','TLS','TIMEOUT','CONNECTION','ADDRESS','TRANSPORT','INTERRUPTED')),
    ADD COLUMN accepted_at timestamptz;
UPDATE public.account_delivery SET delivery_status='QUEUED' WHERE next_attempt IS NOT NULL;
ALTER TABLE public.account_delivery ALTER COLUMN delivery_status SET DEFAULT 'QUEUED';
ALTER TABLE public.notifications
    ADD COLUMN email_status text CHECK (email_status IN ('QUEUED','PROCESSING','ACCEPTED','FAILED','EXPIRED','SKIPPED')),
    ADD COLUMN email_failure text CHECK (email_failure IN ('AUTH','TLS','TIMEOUT','CONNECTION','ADDRESS','TRANSPORT','INTERRUPTED'));
ALTER TABLE public.notifications ALTER COLUMN email_status SET DEFAULT 'QUEUED';
GRANT UPDATE(delivery_status,failure_reason,accepted_at) ON public.account_delivery TO balancehub_app;
GRANT UPDATE(email_status,email_failure) ON public.notifications TO balancehub_app;

-- Retain the last outcome for a day. Never extend the 15-minute sending window.
CREATE OR REPLACE FUNCTION public.prune_account_records() RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = pg_catalog
AS $$
    DELETE FROM public.refresh_sessions WHERE id IN (
        SELECT r.id FROM public.refresh_sessions r
        JOIN public.users u ON u.id=r.user_id
        WHERE r.expires_at <= statement_timestamp()
          AND NOT EXISTS (SELECT FROM public.refresh_sessions p WHERE p.replaced_by_id=r.id)
        ORDER BY r.expires_at LIMIT 250 FOR UPDATE OF u,r SKIP LOCKED
    );
    UPDATE public.account_delivery SET delivery_status='EXPIRED', next_attempt=NULL
        WHERE next_attempt IS NOT NULL AND requested_at<=statement_timestamp()-interval '15 minutes';
    DELETE FROM public.account_delivery WHERE (email_hash,purpose) IN (
        SELECT email_hash,purpose FROM public.account_delivery
        WHERE requested_at < statement_timestamp()-interval '24 hours'
        ORDER BY requested_at LIMIT 250 FOR UPDATE SKIP LOCKED
    );
$$;
REVOKE ALL ON FUNCTION public.prune_account_records() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.prune_account_records() TO balancehub_app;
