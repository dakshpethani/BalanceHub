# Email configuration

| Environment | Profile | Provider |
| --- | --- | --- |
| Render or production container | prod | BH_EMAIL_PROVIDER=gmail-api required |
| Local host | dev,smtp-inbox | gmail-api or smtp |
| Disposable tests | sandbox,local-inbox or test,local-inbox | synthetic file inbox |

The legacy smtp-inbox profile activates account and activity workers for real mail. It does not select a network protocol. The prod group enables these workers automatically. The production guard rejects SMTP, mixed profiles and missing provider selection. The existing Resend implementation remains separate and is not a production fallback.

## Backend settings

Complete [OAuth setup](GMAIL_API_SETUP.md). Edit only the ignored root .env locally. On Render use service environment secrets. Never put these values in a Vite setting, Dockerfile, build argument or frontend environment.

```dotenv
BH_EMAIL_PROVIDER=gmail-api
BH_GMAIL_CLIENT_ID=
BH_GMAIL_CLIENT_SECRET=
BH_GMAIL_REFRESH_TOKEN=
BH_GMAIL_FROM=
```

Fill all four fields privately. The From value must match the consenting sender. Production reads its environment directly. No SMTP keys are required. Locally BH_EMAIL_PROVIDER takes precedence over legacy BH_MAIL_PROVIDER. An older local file with no selector continues to use SMTP. Explicitly choose smtp to use the existing local Gmail STARTTLS setup. Invalid API credentials never trigger fallback.

## Check settings without sending mail

Run these from the repository root. The first command checks the ignored file offline. The second contacts only the Google token endpoint and requires a returned gmail.send scope. The token check reports the access lifetime and an estimated UTC refresh grant expiry when Google supplies it. An omitted expiry does not imply a permanent grant. Neither command starts a worker or submits mail. A valid grant does not prove sender identity or inbox delivery.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-GmailApi.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-GmailApi.ps1 -CheckToken
```

## Start from the repository root

```powershell
Push-Location backend
.\mvnw.cmd -B -ntp verify
Pop-Location
if ($LASTEXITCODE) { throw 'Backend verification failed' }
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Backend.ps1 -CheckOnly
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Backend.ps1 -Background
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Frontend.ps1
```

Use free ports 8080 and 5173. Restart the identified host API after editing the file. Preflight validates required settings and database access. It does not contact Google. In another terminal use the following checks.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Frontend.ps1 -CheckOnly
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Show-MailStatus.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-PrivateStack.ps1 -Build -GmailStartup
```

The final check boots the production provider with fake settings and an empty disposable database. It sends nothing. Omit -GmailStartup for synthetic inbox tests. Never run the private cutover compose file against a running host stack.

## Delivery behavior

The account worker resolves an eligible user from PostgreSQL. Activity notifications require opt-in, verified ownership and a still-relevant event. Each [Gmail send](https://developers.google.com/workspace/gmail/api/guides/sending) contains one MIME recipient. Password changes send a separate notice. No public delivery lookup or recipient override exists.

The sender refreshes an in-memory token before expiry and retries one explicit 401 with fresh authorization. Revocation and permission failures stop the job. Rate limits and server errors use the existing queue, with at most three attempts and 30 then 60 seconds of delay. A lost send response is ambiguous and does not trigger an immediate resend. Gmail provides no exactly-once guarantee, including after a worker crash. See [Gmail error handling](https://developers.google.com/workspace/gmail/api/guides/handle-errors). Only the newest issued code for a purpose is usable. Check sanitized queue outcomes before requesting a new code.
