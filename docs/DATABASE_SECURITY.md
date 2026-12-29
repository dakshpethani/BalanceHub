# Database security and V8 cutover

## 2026-12-27 · Registered email delivery

The runtime role gets column UPDATE on users.activity_email_since and three notification delivery fields only. Existing grants and restrictions on identity, amounts and notification ownership are unchanged. The startup guard checks these four V14 grants. Keep delivery disabled on restored databases until pending jobs have been reviewed.

## 2026-12-27 · Account security

V13 grants SELECT, INSERT and specific UPDATE columns on account_delivery. The restricted application role can execute public.prune_account_records() but has no direct DELETE permission. The migration-owned function pins the search path to pg_catalog, uses qualified tables and skips locked records. PUBLIC has no execute permission. The startup guard checks the function and queue grants. Do not run this branch on V10.

## 2026-12-26 · Verification and recovery

V12 grants SELECT, INSERT and column UPDATE for attempts and expires_at on account_rate_limits. Direct DELETE remains prohibited. The migration role owns public.prune_account_limits(), a SECURITY DEFINER function with fixed pg_catalog search path and qualified table names. PUBLIC has no execute grant. The app can only invoke bounded cleanup of expired rows. Preserve the original guard and migration role separation.

## 2026-12-26 · Account recovery development branch

V11 requires the migration role to alter users and create account_challenges. Runtime receives SELECT and INSERT on challenges, UPDATE on token_hash, expires_at and used_at, and UPDATE on users.email_verified_at and password_hash. The runtime guard also checks challenge insertion and verification timestamp updates. No role changes on the preserved database.

**BalanceHub: Collaborative Expense Management System**

## V10 local upgrade and isolated execution

The owner authorized the existing V8 database upgrade to V10. It passed restore rehearsal and Flyway validation. See PROJECT_STATUS.md for the protected backup path and verification. The new runtime also checks monthly_limits and plan_receipts privileges. The subsequent V11 to V14 upgrade is recorded in PROJECT_STATUS.md. Testcontainers upgrades the V7 fixture as migration after administrator preparation. The Compose sandbox instead starts empty with temporary roles and applies V1 through V14. Neither path requires privileged runtime access. Further upgrades require separate authorization.

The 2026-12-26 signed-in gate passed in disposable PostgreSQL under balancehub_app as directed. The local cutover evidence below predates that test. No new accounts were added to the preserved database.

## Local V8 applied 2026-12-26

The procedure below is historical for this volume. Skip preparation on V8. Normal startup uses balancehub_app. The pre-cutover full archive is in ignored backups/balancehub-v7-20261226085009.dump.dpapi. This archive uses Windows DPAPI CurrentUser with null optional entropy and requires the original Windows profile and keys. It is not a portable disaster recovery copy. The standard backup script produces a different, unencrypted archive.

Recovery was rehearsed by reading the encrypted bytes, invoking System.Security.Cryptography.ProtectedData.Unprotect with CurrentUser and null entropy and piping binary data via StandardInput.BaseStream to pg_restore -1 on an isolated PostgreSQL 17 instance with matching database and roles. Compare table counts, owners, trigger states, history and monetary sums before proceeding. Never restore onto the live volume. A V7 copy requires the V8 upgrade before current API startup.


## Local evidence on 2026-12-26

Read-only inspection of balancehub-db found PostgreSQL 17.12, balancehub on 127.0.0.1:5435 and balancehub_data intact. All 12 observed sessions including inspection used the admin superuser. Admin owned all 15 public tables including Flyway history and two trigger functions. V1 through V7 succeeded as admin. Five history/provisioning triggers were enabled.

Both restricted logins existed with no memberships or privileged role flags. Both inherited CONNECT and TEMP via PUBLIC. Migration had schema CREATE but lacked history SELECT and table ownership. App had broad UPDATE on nine tables yet could only insert audit rows. NotificationService and LedgerQueries also read audit fields. Wallet locking requires [UPDATE on at least one column](https://www.postgresql.org/docs/17/sql-select.html). The existing grants lacked it. No default ACLs were recorded. This is the pre-cutover snapshot.

## Target permissions

| Login | Responsibility |
| --- | --- |
| balancehub_admin | Local database owner, controlled provisioning, backup and recovery only. Never run the API with this login. |
| balancehub_migration | CONNECT, public USAGE and CREATE, ownership of Flyway history, application tables and trigger functions. Supply credentials only to the one-shot job. |
| balancehub_app | CONNECT and public USAGE. Explicit business reads and inserts, only named workflow columns mutable. No memberships, TEMP, schema creation, history access, DELETE or TRUNCATE. |

V8 grants audit reads only for id, actor, action, resource identifiers and time. Expenses, ledger and wallet transactions receive SELECT and INSERT only. Wallet insertion is limited to user_id. UPDATE on created_at permits row locks while immutable_wallets blocks actual changes. Existing history triggers stay enabled. Role separation cannot enforce row privacy by itself. Retain authenticated participant checks, receiver confirmation, integer paise, transactional posting, replay protection and append-only corrections.

## Local procedure from the repository root

1. Confirm Compose identity, volume, loopback binding, admin ownership, memberships and successful V7 history again. Verify both existing passwords separately using a host PostgreSQL client with masked prompts. Run each command with the matching role. Never reset an existing login. On a brand-new dedicated cluster only, an administrator must first create the two restricted LOGIN roles without elevated attributes or memberships and set distinct passwords interactively with psql `\password`.

   ```powershell
   psql -X -W -h 127.0.0.1 -p 5435 -d balancehub -U balancehub_app -c 'SELECT current_database(), current_user'
   psql -X -W -h 127.0.0.1 -p 5435 -d balancehub -U balancehub_migration -c 'SELECT current_database(), current_user'
   ```

2. Schedule downtime and quiesce only the verified BalanceHub API. Run `./scripts/Backup-BalanceHub.ps1 -IncludeData` on protected storage. Encrypt and restrict the dump. Rehearse pg_restore into a separate isolated PostgreSQL 17 instance with matching roles. Compare table counts, owners, triggers, ledger totals and Flyway history. A readable dump alone is insufficient. Never restore over the original. Stop on any failure.
3. Build with Java 21 and Docker. Apply local ownership preparation once on V7 or an empty dedicated database. It commits separately from Flyway. If interrupted keep the API offline, inspect ownership and history and fix forward. Never edit checksums or clean the schema.

   ```powershell
   Push-Location backend
   .\mvnw.cmd -B -ntp verify
   $result = $LASTEXITCODE
   Pop-Location
   if ($result) { throw 'Build failed' }
   Get-Content -Raw database/prepare-local-roles.sql | docker compose exec -T postgres psql -Xw -v ON_ERROR_STOP=1 -U balancehub_admin -d balancehub
   if ($LASTEXITCODE) { throw 'Preparation failed' }
   ```

4. In a separate clean PowerShell process provide only the migration secret. Spring does not load the root .env automatically. Use a trusted secret injector or this masked prompt.

   ```powershell
   $env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5435/balancehub'
   $pw = Read-Host 'balancehub_migration password' -AsSecureString
   $env:SPRING_FLYWAY_PASSWORD = [Net.NetworkCredential]::new('', $pw).Password
   try {
       java -jar backend/target/balancehub-0.0.1-SNAPSHOT.jar --migrate
       if ($LASTEXITCODE) { throw 'Migration or validation failed' }
   } finally { Remove-Item Env:SPRING_FLYWAY_PASSWORD; Remove-Variable pw }
   ```

5. Check V8 success and installed_by as admin. Verify 15 table and two function owners, six enabled business triggers, schema and database ACLs, default function privileges and effective column permissions against V8. Re-run the migration job to verify no pending work. Follow [local startup](LOCAL_DEV_DOCKER.md) in a fresh shell with only the app database password. Confirm health, app session identity and authorized synthetic dashboard, notification and wallet reads. Rehearse forbidden writes only on a disposable copy. Record evidence before closing this phase.

## Managed database gate

Render is unverified. Inspect actual administrative capabilities, role creation, ownership transfer, schema ACLs, internal connectivity and backup options on the selected plan before any rollout. Do not run the local superuser script on managed PostgreSQL. Require equivalent restricted identities and a private migration path. Document a provider-specific procedure and test a clean install and restore with role grants before deployment. Block release if those requirements cannot be met.
