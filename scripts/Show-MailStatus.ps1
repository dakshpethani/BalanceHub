# Local administrator diagnostics. No addresses, IDs, codes or digests in output.
. "$PSScriptRoot\BalanceHub-Local.ps1"
$target=Confirm-BalanceTarget
$rows=Invoke-BalanceQuery $target @'
WITH jobs AS (
    SELECT dense_rank() OVER (ORDER BY first_seen,email_hash) AS mailbox, j.*
    FROM (SELECT d.*, min(requested_at) OVER (PARTITION BY email_hash) AS first_seen
          FROM account_delivery d) j
)
SELECT j.mailbox, to_char(j.requested_at AT TIME ZONE 'Asia/Kolkata','DD Mon HH24:MI:SS'),
       j.purpose, j.delivery_status, j.attempts, j.failure_reason,
       CASE WHEN u.id IS NULL THEN 'No match'
            WHEN u.created_at>j.requested_at THEN 'Before registration'
            WHEN u.status<>'ACTIVE' THEN 'Inactive'
            WHEN j.actor IS NOT NULL AND j.actor<>u.id THEN 'Actor mismatch'
            ELSE 'Matched' END,
       CASE WHEN j.purpose='changed' THEN '-'
            WHEN c.user_id IS NULL THEN 'None'
            WHEN c.used_at IS NOT NULL THEN 'Consumed'
            WHEN c.expires_at<=now() THEN 'Expired'
            ELSE 'Unused' END,
       CASE WHEN j.accepted_at IS NOT NULL THEN to_char(j.accepted_at AT TIME ZONE 'Asia/Kolkata','HH24:MI:SS') END
FROM jobs j LEFT JOIN users u ON j.email_hash=encode(sha256(convert_to(u.email,'UTF8')),'hex')
LEFT JOIN account_challenges c ON c.user_id=u.id AND c.purpose=upper(j.purpose)
ORDER BY j.requested_at;
'@
if(!$rows){Write-Host 'No retained account mail jobs.';return}
$rows | ConvertFrom-Csv -Delimiter '|' -Header Mailbox,RequestedIST,Purpose,Status,Attempts,Failure,Lookup,Challenge,AcceptedIST |
    Format-Table -AutoSize -Wrap
