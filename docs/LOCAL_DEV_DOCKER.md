# Local development — Windows 11 and Docker

**BalanceHub: Collaborative Expense Management System**

## Private local Compose preparation · 2026-12-26

compose.private.yml is an **opt-in overlay**, separate from the disposable sandbox. Validate it without applying changes.

```powershell
docker compose -f docker-compose.yml -f compose.private.yml --profile maintenance config --quiet
```

The overlay requires the existing external balancehub_data volume and V10. It resets PostgreSQL port publication, keeps database traffic internal, and publishes only nginx at 127.0.0.1:5196 (BH_WEB_PORT override). The API connects to postgres:5432 as balancehub_app. The explicit maintenance profile contains the migration job. Neither role bootstrap nor a migration runs on ordinary startup. The API, migration and web containers drop all capabilities, run as non-root, disallow privilege escalation and use a read-only root with writable /tmp.

No persistent cutover has been run. Keep the base Compose service on 5435 until a maintenance window is approved. Before switching, verify the volume and a fresh backup restore, pause BalanceHub writers, verify V10 and run the sandbox rehearsal. Use the original Compose project and never mount the PostgreSQL data directory in two running servers. Check authenticated reads, private connectivity and health before accepting the switch. If startup fails, preserve the volume and restore the previous service configuration before restarting the host API. Never run the sandbox role bootstrap on this database.

## Running Phases 3–6 locally

The existing balancehub_data database on 127.0.0.1:5435 is verified at V10. Start the current API as balancehub_app. Keep synthetic test accounts in disposable PostgreSQL. The following sandbox is separate.

From the repository root in PowerShell with Docker Desktop running Linux containers, use the following command for a temporary demonstration.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-PrivateStack.ps1 -Build -Interactive
```

Wait for the sandbox prompt, then open http://127.0.0.1:5196 and register a synthetic account. Press Enter to end the demonstration. Omit -Interactive for automated smoke testing. Use -Port with an unused loopback port if necessary. No existing passwords are needed. All sandbox records disappear when the database stops.

The test script uses a unique project, a generated secret set scoped to its process and compose.sandbox.yml with .env.example. It builds the images and runs PostgreSQL 17 with tmpfs storage, role bootstrap, one-shot migrations, API and frontend. It removes its own containers and networks on exit. Never run the original Compose project's cleanup commands for this sandbox.

Use the host startup instructions below for local V10. Do not rerun ownership preparation.

## Database security phase

The preserved local database is already on V10. Follow the [cutover instructions](DATABASE_SECURITY.md) only for a fresh installation or a verified V7 database. Store the existing balancehub_app password as SPRING_DATASOURCE_PASSWORD and balancehub_migration password as SPRING_FLYWAY_PASSWORD in ignored .env. Supply only the matching secret to each process. POSTGRES_PASSWORD is for local administration. Normal startup validates the schema with Flyway disabled. Run migrations separately with `--migrate`.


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

MP-003 uses Java 21 with Maven Wrapper 3.9.11. The dev profile binds to 127.0.0.1 and defaults to port 8080. Set PORT to another available port if occupied. GET /actuator/health returns status alone. Auth and profile routes follow API_CONTRACT. The prod profile requires all three datasource variables. Production also requires BALANCE_HUB_ALLOWED_ORIGINS and BALANCE_HUB_JWT_SECRET (standard Base64 encoding of at least 32 secure random bytes). The temporary local key below changes on restart.

Spring Boot doesn't automatically import root .env as process env; Docker Compose interpolation and Spring are separate. For local manual start, assign values explicitly to PowerShell process env (never paste real secrets into repo). Example:
```powershell
cd C:\Users\DELL\BalanceHub\backend
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5435/balancehub'
$env:SPRING_DATASOURCE_USERNAME = 'balancehub_app'
$pw = Read-Host 'balancehub_app password' -AsSecureString
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $pw).Password
Remove-Variable pw
# Local dev only. Generate a new signing key for this process.
$bytes = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$env:BALANCE_HUB_JWT_SECRET = [Convert]::ToBase64String($bytes)
Remove-Variable bytes
.\mvnw.cmd spring-boot:run
```
Use the dev profile only on loopback. For account workflows start the backend first, then the frontend at http://127.0.0.1:5173.
When Spring itself is in Docker network, use jdbc:postgresql://postgres:5432/balancehub. In future production use managed private DNS with TLS.

After start: Invoke-RestMethod http://localhost:8080/actuator/health. Check Flyway history through pgAdmin/psql, no manual table creation. For backend verification use .\mvnw.cmd verify (Docker needed for Testcontainers).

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

Start the backend against the existing balancehub volume on 5435. Check Flyway history through V10 including V10__planning.sql. Start Vite on 127.0.0.1:5173. Anonymous requests to /api/v1/notifications/unread-count and /api/v1/settlements?status=PENDING&incomingOnly=true should return 401 directly and through Vite. Use the isolated browser suite for financial tests.
