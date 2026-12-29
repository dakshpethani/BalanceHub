# Local development — Windows 11 and Docker

## Host email restored on 29 December 2026

Normal local startup selects dev and smtp-inbox. The earlier pause ended. On the profile, click **Send verification code** to request mail. Opening the form alone sends nothing. Enter only the newest code for that action within 15 minutes. Recovery and verification codes are separate. A password reset revokes existing sessions and outstanding codes.

## Registered email recovery on Windows

If you already requested a reset, choose **I already have a recovery code** on the recovery page. This opens the reset form without sending another email. Use the newest **Reset your BalanceHub password** message. For account verification use **Welcome to BalanceHub | Verify your email** instead. In a grouped Gmail thread expand the latest message.

Open [password recovery on port 5173](http://127.0.0.1:5173/login/recovery) for accounts in the preserved V15 database. The Docker demonstration at [port 5196](http://127.0.0.1:5196/login/recovery) has separate accounts and a file inbox. It cannot send email. Follow the registered email link there to switch to 5173. The link carries no address or code.

### Local SMTP configuration

For Gmail API use [email configuration](EMAIL_CONFIGURATION.md). The following settings apply only to local SMTP.

Keep the following settings in the existing ignored repository-root `.env`. Edit the individual entries locally. Preserve existing passwords and keys. Host startup takes mail settings from this file. Never copy secrets into `.env.example`, Vite variables or a shell command.

| Setting | Local value |
| --- | --- |
| BH_EMAIL_PROVIDER | `smtp` |
| BH_SMTP_HOST | `smtp.gmail.com` |
| BH_SMTP_USER | Authorized Gmail login |
| BH_SMTP_PASSWORD | Gmail SMTP app password for that login |
| BH_SMTP_FROM | Single authorized sender address |
| SPRING_DATASOURCE_PASSWORD | Existing balancehub_app password |
| BALANCE_HUB_JWT_SECRET | Existing Base64 signing key of at least 32 decoded bytes |

SMTP uses authenticated port 587 with mandatory STARTTLS and server identity checks. There is no recipient setting for the application. The worker resolves the active account's stored email after the request commits. The activity preference has no effect on recovery.

### Start or restart

Use Java 21 and Docker Desktop. Run from the repository root with the existing balancehub-db healthy on 5435. Build after backend changes. The verification suite uses disposable data and simulated delivery.

```powershell
Push-Location backend
.\mvnw.cmd -B -ntp '-Dbrowser=true' verify
Pop-Location
if ($LASTEXITCODE) { throw 'Backend verification failed' }
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Backend.ps1 -SmtpInbox -CheckOnly
if ($LASTEXITCODE) { throw 'Preflight failed' }
```

When replacing a running process, first confirm it belongs to this checkout. Stop only the corresponding frontend and backend in their original consoles with Ctrl+C. For a background API, verify its PID against the startup log, listening socket and BalanceHub jar before stopping it. Never stop PostgreSQL to switch mail modes. Run the following from the root once ports 8080 and 5173 are free.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Backend.ps1 -SmtpInbox -Background
if ($LASTEXITCODE) { throw 'Backend startup failed' }
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Frontend.ps1
```

Run `npm.cmd ci` in frontend first on a fresh checkout. The host API must report `dev,smtp-inbox`. Without a delivery profile the mode is disabled. Never combine local-inbox with smtp-inbox. The old VITE_LOCAL_INBOX and VITE_ACCOUNT_EMAIL flags have no effect. The API profile controls both verification and recovery.

### Check the exact origin without sending mail

Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Frontend.ps1 -CheckOnly` in another terminal, or manually verify the host proxy and direct API. Repeat with the sandbox origin only when it is running.

```powershell
Invoke-RestMethod http://127.0.0.1:8080/actuator/health
$origin='http://127.0.0.1:5173'
$headers=@{Origin=$origin;'X-BalanceHub'='1'}
Invoke-RestMethod -Method Post -Uri "$origin/api/v1/auth/recovery/mode" -Headers $headers
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8080/api/v1/auth/recovery/mode' -Headers $headers
# Optional disposable sandbox
$test='http://127.0.0.1:5196'
Invoke-RestMethod -Method Post -Uri "$test/api/v1/auth/recovery/mode" -Headers @{Origin=$test;'X-BalanceHub'='1'}
```

Expect UP, email, email and optionally test. A 403 indicates an origin or header mismatch. An unavailable mode or missing endpoint warrants checking the deployed jar, proxy target and profiles. If an installed app still opens the test inbox, check its origin and open 5173 directly. Reload open tabs after replacing an old build. The service worker excludes API responses and login forms from its cache.

Use the registered address. A generic 204 acknowledges a request without confirming an account exists. Check Inbox and Spam, use the latest code within 15 minutes and wait for the 60-second resend timer. A 429 requires waiting for the server limit to expire. Check the local API log for sanitized delivery warnings. Never post credentials, codes or raw mail logs.

## 2026-12-29 · Preserved database V15 upgrade

From the repository root with Docker Desktop running, build the backend using Java 21 and .\mvnw.cmd verify from the backend directory. Then use Windows PowerShell:

```powershell
.\scripts\Start-Backend.ps1 -SmtpInbox -CheckOnly
.\scripts\Start-Backend.ps1 -SmtpInbox -Background
```

Use the second command only when 8080 is free. Omit -Background for foreground execution. The launcher checks the local Docker identity and PostgreSQL connection, compares source and packaged migrations with history using the local admin socket, reports missing objects, and checks the application JDBC login with the real runtime guard. It requires the ignored root .env and stops if a required setting is missing. It passes a restricted environment to Java, excluding migration and administration secrets. The dev profile is loopback-only. The smtp-inbox profile enables actual outbound delivery and mandatory verification. Use synthetic test accounts only on disposable databases.

scripts/Update-Database.ps1 is a separate Windows-only tool for the V14 to V15 maintenance path. It requires an idle verified database, performs an encrypted full backup and an isolated restore and upgrade by default. Only explicit owner authorization permits -Apply. The tool refuses other pending sets. For future migrations review and extend the migration plan and comparison checks first. A completed V15 database needs no reapplication. Restore DPAPI archives with the original Windows user profile and machine. Keep the profile recovery material protected. Never enable email on a backup rehearsal.


**BalanceHub: Collaborative Expense Management System**

## Private local Compose preparation · 2026-12-26

compose.private.yml is an **opt-in overlay**, separate from the disposable sandbox. Validate it without applying changes.

```powershell
docker compose -f docker-compose.yml -f compose.private.yml --profile maintenance config --quiet
```

The overlay requires the existing external balancehub_data volume and V14. It resets PostgreSQL port publication, keeps database traffic internal, and publishes only nginx at 127.0.0.1:5196 (BH_WEB_PORT override). The API connects to postgres:5432 as balancehub_app. The explicit maintenance profile contains the migration job. Neither role bootstrap nor a migration runs on ordinary startup. The API, migration and web containers drop all capabilities, run as non-root, disallow privilege escalation and use a read-only root with writable /tmp.

No persistent cutover has been run. Keep the base Compose service on 5435 until a maintenance window is approved. Before switching, verify the volume and a fresh backup restore, pause BalanceHub writers, verify V14 and run the sandbox rehearsal. Use the original Compose project and never mount the PostgreSQL data directory in two running servers. Check authenticated reads, private connectivity and health before accepting the switch. If startup fails, preserve the volume and restore the previous service configuration before restarting the host API. Never run the sandbox role bootstrap on this database.

## Running Phases 3–6 locally

The existing balancehub_data database on 127.0.0.1:5435 is verified at V14. Start the current API as balancehub_app. Keep synthetic test accounts in disposable PostgreSQL. The following sandbox is separate.

From the repository root in PowerShell with Docker Desktop running Linux containers, use the following command for a temporary demonstration.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-PrivateStack.ps1 -Build -Interactive
```

Wait for the sandbox prompt, then open http://127.0.0.1:5196 and register a synthetic account. Press Enter to end the demonstration. Omit -Interactive for automated smoke testing. Use -Port with an unused loopback port if necessary. No existing passwords are needed. All sandbox records disappear when the database stops.

The test script uses a unique project, a generated secret set scoped to its process and compose.sandbox.yml with .env.example. It builds the images and runs PostgreSQL 17 with tmpfs storage, role bootstrap, one-shot migrations, API and frontend. It removes its own containers and networks on exit. Never run the original Compose project's cleanup commands for this sandbox.

Use the host startup instructions below for local V14. Do not rerun ownership preparation.

## Database security phase

The preserved local database is already on V14. Follow the [cutover instructions](DATABASE_SECURITY.md) only for a fresh installation or a verified V7 database. Store the existing balancehub_app password as SPRING_DATASOURCE_PASSWORD and balancehub_migration password as SPRING_FLYWAY_PASSWORD in ignored .env. Supply only the matching secret to each process. POSTGRES_PASSWORD is for local administration. Normal startup validates the schema with Flyway disabled. Run migrations separately with `--migrate`.


Work from C:\Users\DELL\BalanceHub with Docker Desktop running Linux containers. The root Compose file includes PostgreSQL only. Use the existing .env.example with blank secret fields. Set POSTGRES_PASSWORD locally before validation. Leave optional fields empty until needed.

## Project rename safety

BalanceHub is the owner-selected name. If an existing project folder, Compose stack, DB role, database, or Docker volume was created using the earlier project name, inspect its actual state before changing anything. A Compose project rename can select a different named volume; setting POSTGRES_DB/POSTGRES_USER does not rename existing database objects in an initialized volume. Preserve the original volume, back up and verify data, then obtain approval for any migration or renaming of a live database. Do not delete, reset, or overwrite existing records. For a fresh installation use the configuration below.

## Docker PostgreSQL

| Setting | Value |
|---|---|
| Image | postgres:17 (pin digest later for releases) |
| Service / container | postgres / balancehub-db |
| Database | balancehub |
| Local DB role | balancehub_admin |
| Host bind | 127.0.0.1:5435 -> 5432 |
| Persistent volume name | balancehub_data |
| Optional pgAdmin | pgadmin / balancehub-pgadmin, 127.0.0.1:5050 -> 80 |
| Docker network | balancehub-network |
| API local | http://localhost:8080 |
| Frontend local | http://localhost:5173 |

Use root .env.example with placeholders:
```dotenv
POSTGRES_DB=balancehub
POSTGRES_USER=balancehub_admin
POSTGRES_PASSWORD=REPLACE_WITH_YOUR_LOCAL_PASSWORD
PGADMIN_DEFAULT_EMAIL=admin@balancehub.local
PGADMIN_DEFAULT_PASSWORD=REPLACE_WITH_YOUR_LOCAL_PASSWORD
BALANCE_HUB_JWT_SECRET=REPLACE_WITH_RANDOM_SECRET
```
Choose proper local passwords (do not reuse previously shared sample password). Copy to .env; replace secrets manually. A 32-byte random key minimum for HS256, encode/configure consistently. If using passwords with Compose interpolation syntax, quote properly according to dotenv rules. Do not seed real users. Never check in .env; add .env, .env.*, !.env.example, node_modules/, dist/, target/, IDE local files, *.log, backups/ to .gitignore. If .env accidentally tracked, stop, rotate secrets and remove with owner approval.

Reference configuration with an optional pgAdmin extension (absent from the current Compose file). Keep the existing root files for MP-002.
```yaml
services:
  postgres:
    image: postgres:17
    container_name: balancehub-db
    restart: unless-stopped
    environment:
      POSTGRES_DB: ${POSTGRES_DB:?Set POSTGRES_DB}
      POSTGRES_USER: ${POSTGRES_USER:?Set POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD}
    ports:
      - "127.0.0.1:5435:5432"
    volumes:
      - balancehub_data:/var/lib/postgresql/data
    networks: [balancehub-network]
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U \"$$POSTGRES_USER\" -d \"$$POSTGRES_DB\""]
      interval: 10s
      timeout: 5s
      retries: 10
  pgadmin:
    image: dpage/pgadmin4:9
    container_name: balancehub-pgadmin
    profiles: ["tools"]
    restart: unless-stopped
    environment:
      PGADMIN_DEFAULT_EMAIL: ${PGADMIN_DEFAULT_EMAIL:-admin@balancehub.local}
      PGADMIN_DEFAULT_PASSWORD: ${PGADMIN_DEFAULT_PASSWORD:?Set PGADMIN_DEFAULT_PASSWORD}
    ports:
      - "127.0.0.1:5050:80"
    volumes:
      - pgadmin_data:/var/lib/pgadmin
    networks: [balancehub-network]
    depends_on:
      postgres:
        condition: service_healthy
volumes:
  balancehub_data:
    name: balancehub_data
  pgadmin_data:
networks:
  balancehub-network:
    driver: bridge
```
For real production do not use development superuser/pgAdmin compose. A prior example referenced database/init.sql; do not mount app DDL there: Flyway handles migrations and runs on existing as well as new databases. Docker entrypoint scripts only initialize new volumes.

```powershell
cd C:\Users\DELL\BalanceHub
git status
docker --version
docker compose version
java -version
node --version
npm.cmd --version
Copy-Item .env.example .env # only if .env does NOT already exist
# Edit .env placeholders before startup.
docker compose config --quiet
docker compose up -d postgres
docker compose ps
docker compose logs --tail 50 postgres
docker exec -it balancehub-db psql -U balancehub_admin -d balancehub
```
Inside psql: SELECT current_database(); SELECT version(); then \dt and \q. Before Flyway, no app tables expected. Only if the optional pgAdmin service has been added and configured, start tools with docker compose --profile tools up -d. pgAdmin http://localhost:5050, local email/password from .env; register server host postgres, port 5432, DB balancehub, username balancehub_admin, local DB password. A native host SQL client uses localhost:5435 instead. 

## Backend configuration

Use the [registered email startup instructions](#registered-email-recovery-on-windows) above for local development. The Windows launcher reads ignored .env, checks the runtime role and restricts the environment passed to Java. Direct Maven startup with only the dev profile leaves code delivery disabled. Local Spring binds to 127.0.0.1:8080. The prod profile requires explicit datasource variables, BALANCE_HUB_ALLOWED_ORIGINS and BALANCE_HUB_JWT_SECRET. Inside the private Compose network the JDBC target is jdbc:postgresql://postgres:5432/balancehub. For future production use managed private DNS with TLS.

## Frontend preview

```powershell
cd C:\Users\DELL\BalanceHub\frontend
npm.cmd ci
npm.cmd run dev
```
Open http://127.0.0.1:5173. Vite requires this port to be free and proxies /api/ to http://127.0.0.1:8080. The browser attempts cookie refresh at startup. Keep the default backend port free or set BALANCEHUB_API_TARGET to the matching BalanceHub backend URL before starting Vite. Run npm.cmd ci on first checkout or lockfile changes. See TESTING.md for checks.

## Operational commands

- docker compose stop: stop safely; docker compose start: restart existing containers.
- docker compose down: remove containers/network but named volumes remain. **Never add -v without explicit approval.**
- docker volume ls, docker system df: inspect storage. No aggressive prune. Owner has limited C drive space; avoid redundant images/volumes; inspect before cleaning.
## BalanceHub backup and recovery

From the repository root on Windows, run the schema-only rehearsal below. The script verifies the existing container, loopback binding and ignored destination. It streams pg_dump binary output into a unique UTC-stamped file and checks pg_restore can decode the archive before marking it complete. No credentials are passed as arguments.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Backup-BalanceHub.ps1
```

The default file contains schema only and cannot recover records. A failed check may leave an incomplete .partial file. Never use it for recovery. When explicitly authorized for real data, add -IncludeData for a full database dump. PostgreSQL custom archives are unencrypted. Restrict the directory and use encrypted storage with an approved off-host copy and retention policy. Git ignore and Docker persistence alone do not protect against data loss.

For today's synthetic scope, run the browser-enabled Maven verification in TESTING.md. PilotDatabase restores only into a new database inside the disposable test container. It compares all public rows and verifies constraints and triggers. For future authorized recovery, provision a fresh, isolated PostgreSQL 17 instance with matching roles, copy a verified archive there and inspect pg_restore --list. Restore into an empty database with --exit-on-error --single-transaction. Verify migrations, table contents, triggers and financial reconciliation before any cutover. Keep application traffic and notifications disconnected. Do not restore over balancehub, use --clean or reuse production sessions.

Troubleshoot: Docker Desktop running; inspect container logs and health; check Get-NetTCPConnection -LocalPort 5435 or 5050; do not kill unidentified service. New password in .env does not automatically change role password in existing volume; use authorized ALTER ROLE via secure procedure instead of deleting volume. If port changes update API config/status. If backend can't connect, distinguish host vs Docker hostnames. If Flyway checksum mismatch inspect migration history and never blindly repair. Test connection from relevant runtime before proceeding.

## Both connection routes return 403

A running JVM retains the security matchers and controllers loaded at startup. Rebuild and restart the BalanceHub backend after changing routes. Check which process is serving port 8080 before replacing it. A separate successful smoke test on a random port does not update this process. From the repository root run .\scripts\Test-ConnectionRoutes.ps1 -IncludeVite to check both ports (omit the switch for backend only). Expected response for the deliberately invalid bearer is 401 UNAUTHENTICATED. If only the proxy differs, check BALANCEHUB_API_TARGET and restart Vite. Reload the browser after a dev key change to refresh the session. Sign in again if needed.
## Wallet upgrade

Start the current backend with the existing BalanceHub PostgreSQL 17 configuration on 5435. Flyway V6 creates empty wallets for existing users automatically. Keep the existing volume. Verify zero missing wallets with SELECT count(*) FROM users u LEFT JOIN wallets w ON w.user_id=u.id WHERE w.user_id IS NULL. Sign in again after any temporary signing key rotation.

## MP-011 upgrade

Start the backend against the existing balancehub volume on 5435. Check Flyway history through V14 including V14__notification_email.sql. Start Vite on 127.0.0.1:5173. Anonymous requests to /api/v1/notifications/unread-count and /api/v1/settlements?status=PENDING&incomingOnly=true should return 401 directly and through Vite. Use the isolated browser suite for financial tests.
