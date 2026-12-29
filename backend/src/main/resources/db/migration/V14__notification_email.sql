-- Existing accounts and notifications are not opted in or backfilled.
ALTER TABLE public.users ADD COLUMN activity_email_since timestamptz;
ALTER TABLE public.notifications
    ADD COLUMN email_due_at timestamptz,
    ADD COLUMN email_attempts smallint NOT NULL DEFAULT 0 CHECK (email_attempts BETWEEN 0 AND 3),
    ADD COLUMN emailed_at timestamptz;
ALTER TABLE public.notifications ALTER COLUMN email_due_at SET DEFAULT clock_timestamp();
CREATE INDEX notification_email_pending ON public.notifications(created_at DESC)
    WHERE email_due_at IS NOT NULL AND read_at IS NULL AND email_attempts < 3;
GRANT UPDATE(activity_email_since) ON public.users TO balancehub_app;
GRANT UPDATE(email_due_at,email_attempts,emailed_at) ON public.notifications TO balancehub_app;
