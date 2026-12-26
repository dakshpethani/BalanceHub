# BalanceHub — Development Handbook

**BalanceHub: Collaborative Expense Management System**

## Running Phases 3–6 locally

The existing balancehub_data database on 127.0.0.1:5435 is verified at V10. Start the current API as balancehub_app. Keep synthetic test accounts in disposable PostgreSQL. The following sandbox is separate.

From the repository root in PowerShell with Docker Desktop running Linux containers, use the following command for a temporary demonstration.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-PrivateStack.ps1 -Build -Interactive
```

Wait for the sandbox prompt, then open http://127.0.0.1:5196 and register a synthetic account. Press Enter to end the demonstration. Omit -Interactive for automated smoke testing. Use -Port with an unused loopback port if necessary. No existing passwords are needed. All sandbox records disappear when the database stops.

Use the sandbox for synthetic tests and the local V10 stack for normal development.

## Database security phase

The preserved local database is already on V10. Follow the [cutover instructions](DATABASE_SECURITY.md) only for a fresh installation or a verified V7 database. Store the existing balancehub_app password as SPRING_DATASOURCE_PASSWORD and balancehub_migration password as SPRING_FLYWAY_PASSWORD in ignored .env. Supply only the matching secret to each process. POSTGRES_PASSWORD is for local administration. Normal startup validates the schema with Flyway disabled. Run migrations separately with `--migrate`.


**Owner:** Daksh Pethani  
**Environment:** Windows 11, VS Code + Codex, PowerShell  
**Purpose:** One operational reference for setting up, starting, developing, testing, pausing, and resuming BalanceHub while keeping Planova separate.

> Keep this file at `docs/BalanceHub_Development_Handbook.md` inside the BalanceHub repository. It supplements, not replaces, AGENTS.md, the technical specifications, and the living status/handoff/log. Use the actual project configuration and scripts if they differ from these planned commands. Do not assume scaffolding, database, CI, or cloud deployment is complete. Inspect and verify first.

## Contents

1. [Daily quick reference](#1-daily-quick-reference)
2. [One-time setup](#2-one-time-setup)
3. [Install and open Codex](#3-install-and-open-codex)
4. [First development master prompt](#4-first-development-master-prompt)
5. [Daily start master prompt](#5-daily-start-master-prompt)
6. [Docker and PostgreSQL](#6-docker-and-postgresql)
7. [Backend and frontend commands](#7-backend-and-frontend-commands)
8. [Development and verification prompts](#8-development-and-verification-prompts)
9. [Daily closing master prompt](#9-daily-closing-master-prompt)
10. [Switching between Planova and BalanceHub](#10-switching-between-planova-and-balancehub)
11. [Git checkpoints](#11-git-checkpoints)
12. [Database backup and recovery](#12-database-backup-and-recovery)
13. [Troubleshooting](#13-troubleshooting)
14. [Permanent session memory and entry template](#14-permanent-session-memory-and-entry-template)

---

## 1. Daily quick reference

### Default configuration

| Item | BalanceHub development default |
|---|---|
| Project root | `C:\Users\DELL\BalanceHub` |
| Backend | `backend\` — Java 21, Spring Boot, Maven Wrapper |
| Frontend | `frontend\` — React, TypeScript, Vite |
| PostgreSQL image | `postgres:17` |
| Docker Compose service | `postgres` |
| PostgreSQL container | `balancehub-db` |
| Database / local role | `balancehub` / `balancehub_admin` |
| Host DB address | `127.0.0.1:5435` |
| Docker-internal DB address | `postgres:5432` |
| PostgreSQL volume name | `balancehub_data` |
| Optional pgAdmin | `balancehub-pgadmin`, http://localhost:5050 |
| Local backend | http://localhost:8080 |
| Local frontend | http://localhost:5173 |
| JDBC URL | `jdbc:postgresql://localhost:5435/balancehub` |
| API prefix | `/api/v1` |
| Main package | `com.balancehub` |

### Daily start checklist

- [ ] Pause/finish any active Codex work in Planova; leave its files intact.
- [ ] Open BalanceHub in its own VS Code window; confirm the root and Git branch.
- [ ] Send the **Daily start master prompt** (Section 5). Let Codex reconcile docs, actual code and current task.
- [ ] Start Docker Desktop and the BalanceHub database only if required. Verify health.
- [ ] Start backend and frontend only if scaffolded and today's task needs them.
- [ ] Develop one approved task and run appropriate checks.
- [ ] Send **Daily closing master prompt** (Section 9).
- [ ] Review changed files, test results and handoff. Make a Git checkpoint yourself or explicitly authorize Codex to create one.
- [ ] Stop only BalanceHub's running development processes and containers as needed; do not remove volumes.
- [ ] Resume Planova if desired using its own context.

### Quick commands (daily, after setup)

In separate terminals, use these only when the corresponding files exist and configuration is ready:

```powershell
# Terminal 1 — project root / DB
Set-Location C:\Users\DELL\BalanceHub
git status --short
docker compose up -d postgres
docker compose ps
```

```powershell
# Terminal 2 — backend: set required process env first (Section 7)
Set-Location C:\Users\DELL\BalanceHub\backend
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 3 — frontend: dependencies must already be installed
Set-Location C:\Users\DELL\BalanceHub\frontend
npm.cmd run dev
```

To close: send the closing prompt, review and checkpoint changes, stop frontend/backend using Ctrl+C in their own terminals, then:

```powershell
Set-Location C:\Users\DELL\BalanceHub
docker compose --profile tools stop
docker compose --profile tools ps -a
```

Never run `docker compose down -v`, `docker volume prune`, or destructive cleanup as part of the daily workflow.

---

## 2. One-time setup

### CMD versus PowerShell

If the prompt looks like `C:\Users\DELL\BalanceHub>`, you are in CMD. Enter:

```cmd
powershell
```

PowerShell starts with a prompt such as `PS C:\Users\DELL\BalanceHub>`. Use PowerShell for the rest of this handbook. Commands such as Expand-Archive and Get-ChildItem are not CMD commands.

### Verify installed tools

```powershell
git --version
java -version
node --version
npm.cmd --version
docker --version
docker compose version
code --version
```

- Java should be JDK 21 per planned architecture.
- Open Docker Desktop before running Docker engine commands. Verify `docker info`.
- Install missing tools through their official installers; do not install unrelated packages.
- Use `npm.cmd` and `.\mvnw.cmd` on Windows; avoid changing machine-wide PowerShell execution policy.
- The Codex VS Code extension does not require installing the separate Codex CLI.

### Create repository and extract the documentation

If the project already exists, skip creation and inspect the files. Do not re-extract over living docs.

```powershell
Set-Location C:\Users\DELL
if (-not (Test-Path .\BalanceHub)) {
    New-Item -ItemType Directory BalanceHub
}
Set-Location .\BalanceHub

# Fresh project only: run when AGENTS.md / docs are NOT already installed.
$zip = Join-Path $HOME 'Downloads\BalanceHub_Codex_Documentation.zip'
Test-Path $zip
# If True and the destination is fresh:
Expand-Archive -Path $zip -DestinationPath .

# Create missing directories only.
'backend','frontend','database','scripts' | ForEach-Object {
    if (-not (Test-Path $_)) { New-Item -ItemType Directory $_ }
}
Get-ChildItem
Get-ChildItem docs
tree /F
```

Use your actual Downloads path if the ZIP was saved elsewhere. Before initializing Git, confirm you are not accidentally inside the Planova repository.

```powershell
git rev-parse --show-toplevel
# Only for a new directory NOT already in a Git repository:
git init -b main
git status
```

If Git is already initialized, preserve the current branch and history. Do not rename an existing branch, reset, or reinitialize as a daily action.

### Files that Codex must preserve

```text
BalanceHub/
  AGENTS.md
  README.md
  docs/
    PROJECT_STATUS.md
    HANDOFF.md
    DEVELOPMENT_LOG.md
    ROADMAP.md
    DECISIONS.md
    PRODUCT_REQUIREMENTS.md
    BUSINESS_RULES.md
    ARCHITECTURE.md
    DATABASE.md
    API_CONTRACT.md
    FRONTEND_PWA.md
    SECURITY.md
    LOCAL_DEV_DOCKER.md
    TESTING.md
    DEPLOYMENT.md
    DEVELOPMENT_HANDBOOK.md  (this optional reference)
  backend/
  frontend/
  database/
  scripts/
```

The following are created/reconciled by Codex when implementing the related tasks: docker-compose.yml, .env.example, .gitignore, backend Maven wrapper/POM, frontend package.json and lockfile, migrations, test scripts, and eventually CI workflows. An empty folder does not mean the corresponding task is finished.

---

## 3. Install and open Codex

Install the official VS Code extension (publisher **OpenAI**, ID `openai.chatgpt`).

```powershell
code --install-extension openai.chatgpt
```

Alternative: Ctrl+Shift+X, search `@id:openai.chatgpt`, install. Do not install unrelated third-party extensions.

Open a separate window:

```powershell
code -n "C:\Users\DELL\BalanceHub"
```

If the project is in Restricted Mode, inspect it and trust the folder only if it is your own trusted workspace. Press Ctrl+Shift+P and select **Codex: Open Codex Sidebar** if the icon is not visible. Sign in using your existing ChatGPT account. Start a new conversation for BalanceHub, not the Planova conversation.

| Shortcut | Action |
|---|---|
| Ctrl+Shift+X | Extensions |
| Ctrl+Shift+P | Command Palette |
| Ctrl+Shift+E | File Explorer |
| Ctrl+` | Terminal |
| Ctrl+C | Stop the foreground process in the selected terminal |

Keep permission scope limited to the correct project. Review approval prompts for commands with broad access, external services, or deletion. Do not paste passwords or tokens into Codex chat.

---

## 4. First development master prompt

Use only on the first actual development session, or when initialization still needs verification. Copy the entire block. If initial tasks are already verified, Codex must not repeat them.

~~~text
You are the development agent for BalanceHub, working in the BalanceHub repository only. Do not access or modify Planova.

Read AGENTS.md, README.md and all existing Markdown files under docs/ (especially PRODUCT_REQUIREMENTS, BUSINESS_RULES, ARCHITECTURE, DATABASE, API_CONTRACT, FRONTEND_PWA, SECURITY, LOCAL_DEV_DOCKER, TESTING, ROADMAP, DECISIONS, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG). Follow AGENTS.md.

Inspect the actual repository, Git status/branch, files, available tools and existing implementation. Preserve existing user changes. Report inconsistencies between planned docs and actual code, with evidence. Never assume previous commands or tests succeeded.

Initialize or reconcile MP-001 and MP-002 (repository/docs integration, then PostgreSQL Docker configuration). Do not overwrite existing configuration, reset an existing DB, or create application tables manually. Create or reconcile .gitignore, .env.example and docker-compose.yml; ask me to fill ignored local .env secrets outside chat. Use PostgreSQL 17, database balancehub, local role balancehub_admin, container balancehub-db, host 5435 -> container 5432, persistent balancehub_data volume, unless actual approved config differs. Use Flyway for app schema later.

Validate Compose quietly (no secret output), verify DB health and the database connection, preserve data, and report exact command results. Do not proceed to backend/frontend feature work until MP-002 is verified or I explicitly authorize a different task.

Before finishing, update docs/PROJECT_STATUS.md, docs/HANDOFF.md and docs/DEVELOPMENT_LOG.md with actual evidence, changed files, failed/unrun tests, current task and the exact next action. Update any affected specification/decision. No commits, pushes, paid services, external deployment, or destructive operations without my explicit request. Stop after the approved scope.
~~~

---

## 5. Daily start master prompt

Use this at the beginning of **every new/resumed BalanceHub session**, including when returning from Planova. It solves the context-loss problem by reading the actual living files, not relying on memory.

~~~text
DAILY START — BALANCEHUB

You are working in BalanceHub only. Do not access or modify Planova or unrelated files. Read AGENTS.md and follow its mandatory startup workflow.

First read README.md, docs/PROJECT_STATUS.md, docs/HANDOFF.md, the latest docs/DEVELOPMENT_LOG.md entries, docs/ROADMAP.md and docs/DECISIONS.md. Read the relevant product, business rules, architecture, database/API, frontend, security, testing and Docker specifications for today's task.

Inspect the actual working directory, repository root, Git branch/status/recent commits, changed files, implemented code, migrations and relevant scripts. Check runtime or service status only as needed. If the handoff is stale, reconcile it with actual evidence; never overwrite user changes, assume tests passed, or rebuild completed features.

Before changing any code, summarize:
1. Last verified milestone and current repository state.
2. Incomplete/blocked task and any leftover changes from the previous session.
3. The next approved task ID and the specific implementation/checks planned.
4. Any decision, permission or missing configuration needed.

Continue the next approved unfinished task from HANDOFF/ROADMAP unless I explicitly provide a different goal. Complete one small, verifiable vertical slice, preserve financial correctness and participant authorization, and run applicable tests. Use exact current implementation scripts, not guessed commands. No secrets in output or code; no destructive database actions, auto-commit, push, deploy, or paid resource creation without explicit authorization.

When stopping, update docs/PROJECT_STATUS.md, docs/HANDOFF.md and docs/DEVELOPMENT_LOG.md, and any affected technical specs. Record actual checks, failures/blocked checks, changed paths, and the exact next task. Do not mark work VERIFIED unless supported by evidence.
~~~

If you want a read-only startup review first, add: **"Stop after the startup summary and plan. Do not edit any files until I approve."**

---

## 6. Docker and PostgreSQL

### First-time database setup (after Codex creates configuration)

The project spec is docs/LOCAL_DEV_DOCKER.md. Check whether the files already exist; do not overwrite .env.

```powershell
Set-Location C:\Users\DELL\BalanceHub
Get-ChildItem -Force
Test-Path docker-compose.yml
Test-Path .env.example
if ((Test-Path .env.example) -and -not (Test-Path .env)) {
    Copy-Item .env.example .env
}
```

Set local values in ignored .env using an editor, not chat. The template uses POSTGRES_DB=balancehub, POSTGRES_USER=balancehub_admin, POSTGRES_PASSWORD; optional PGADMIN_DEFAULT_EMAIL / PGADMIN_DEFAULT_PASSWORD; BALANCE_HUB_JWT_SECRET as specified. Use strong locally generated credentials. Check ignore rules first; never commit .env.

```powershell
git check-ignore .env
docker compose config --quiet
docker compose up -d postgres
docker compose ps
docker compose logs --tail 50 postgres
```

Stop if Compose validation or startup fails. A running container is not necessarily healthy. Verify the actual database:

```powershell
docker exec -it balancehub-db psql -U balancehub_admin -d balancehub
```

Run **inside psql**, not PowerShell:

```sql
SELECT current_database();
SELECT current_user;
SELECT version();
```

```text
\dt
\q
```

No app tables are expected before Flyway. After Flyway is implemented, inspect the migration history:

```sql
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

If the history table is absent, migrations may not have run yet; inspect backend logs. Never manually create app tables or rewrite applied migrations to hide an error.

### Optional pgAdmin

```powershell
Set-Location C:\Users\DELL\BalanceHub
docker compose --profile tools up -d
docker compose --profile tools ps
```

Visit http://localhost:5050 and sign in using the local pgAdmin credentials from your ignored config. Register the server with Host `postgres`, Port `5432`, Maintenance database `balancehub`, Username `balancehub_admin`, and the local DB password. If connecting from a native application on Windows instead, use `localhost:5435`.

### Routine Docker commands

| Command (run from BalanceHub root) | Purpose |
|---|---|
| `docker compose up -d postgres` | Create/start only PostgreSQL |
| `docker compose ps` | Inspect project containers |
| `docker compose --profile tools ps -a` | Inspect DB/admin services, including stopped |
| `docker compose logs --tail 100 postgres` | Recent database logs (review privately) |
| `docker compose logs -f postgres` | Follow logs; Ctrl+C stops watching, not DB |
| `docker compose stop postgres` | Stop database safely, preserving data |
| `docker compose --profile tools stop` | Stop project services incl. optional tools |
| `docker compose start postgres` | Start existing stopped DB container |
| `docker compose down` | Remove project containers/network, retain named volumes; not needed for daily work |
| `docker volume ls` | Inspect persistent volumes, don't remove |
| `docker system df` | Inspect Docker storage usage |

Use the specific project root; Compose acts on its project, not every Docker container. If an old differently named project/volume already exists, inspect and back it up before migration; changing env values will not rename an initialized DB.

---

## 7. Backend and frontend commands

### Backend: MP-003 scaffold

Open a separate PowerShell terminal. Ensure PostgreSQL health first.

```powershell
Set-Location C:\Users\DELL\BalanceHub\backend
Test-Path .\mvnw.cmd
Test-Path .\pom.xml
java -version
.\mvnw.cmd -version
```

For the dev profile, set environment variables in this same terminal; Spring Boot does not automatically load the root Compose .env file unless the actual project explicitly configures that. Use the actual approved local values.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5435/balancehub'
$env:SPRING_DATASOURCE_USERNAME = 'balancehub_app'
$env:BALANCE_HUB_ALLOWED_ORIGINS = 'http://127.0.0.1:5173,http://localhost:5173'

# Only if not already securely configured in this process:
# These prompts are masked; do not print the resulting variables.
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

The temporary local key invalidates outstanding access tokens after a restart. Production needs a stable, secret-managed Base64 signing key. Environment variables are still process-readable; this is a local development pattern, not production secret management. Use an existing trusted, ignored startup script if Codex creates one and you have reviewed it. Never paste actual secrets into commands that will be saved in terminal history. Close the terminal to clear these process environment settings after stopping the app.

Health check in a separate terminal after startup:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

MP-003 returns {"status":"UP"} when healthy. Account routes are available under /api/v1. OpenAPI is only usable if implemented/allowed:
- http://localhost:8080/v3/api-docs
- Swagger UI path: confirm actual configuration; common default is /swagger-ui/index.html.

The frontend communicates with the API; it must never access PostgreSQL directly.

### Backend Maven commands

Run within `backend` after the Maven wrapper is present.

```powershell
.\mvnw.cmd clean compile
.\mvnw.cmd test
.\mvnw.cmd verify
.\mvnw.cmd package
```

Prefer `verify` for full backend checks. Docker needs to be running for Testcontainers if configured. Use isolated synthetic test DBs, not owner/pilot data. Do not skip tests to claim verification. The clean lifecycle removes generated build artifacts, not application source.

### Frontend: start after MP-004 is implemented

```powershell
Set-Location C:\Users\DELL\BalanceHub\frontend
Test-Path package.json
Test-Path package-lock.json
```

If both files exist, install reproducible dependencies when first setting up, after a lockfile change, or if node_modules is absent.

```powershell
npm.cmd ci
npm.cmd run dev
```

Do not run npm ci unnecessarily every day; it recreates node_modules. Initially, if package-lock.json does not yet exist, Codex should create the approved scaffold and generate/track the lockfile with the appropriate npm install. Do not scaffold over an existing app.

Open http://127.0.0.1:5173 for the MP-004 preview. Do not silently accept another port if API configuration/CORS depends on the planned one.

### Frontend quality commands

Check the actual script names first:

```powershell
Set-Location C:\Users\DELL\BalanceHub\frontend
npm.cmd run
```

MP-004 scripts (browser tests require Microsoft Edge and free port 5194):

```powershell
npm.cmd run format:check
npm.cmd run typecheck
npm.cmd run lint
npm.cmd run test
npm.cmd run build
npm.cmd run test:e2e
```

If the test script uses a watch mode, use its documented non-watch/CI variant. If a script is missing, document it instead of claiming a pass. E2E tests may require isolated DB setup, backend/frontend servers or Playwright browser installation; inspect the test runner configuration.

### Test and build rules

- Run checks relevant to the edited layer; run all applicable tests before milestone completion.
- Check `$LASTEXITCODE` immediately after native commands (0 generally means success).
- A build is not equivalent to an integration test; record them separately.
- Validate six-user/15-connection behavior, approved shares, opposite pair balances, settlement confirmation, retry/idempotency, unauthorized access, and database constraints as appropriate.
- Do not save real credentials or actual PG-friend personal data in test fixtures.

---

## 8. Development and verification prompts

### Feature implementation prompt

~~~text
Implement only [TASK ID AND FEATURE] for BalanceHub. Read AGENTS.md, the living status/handoff/log, ROADMAP, and relevant specs before editing. Inspect current code and existing tests. Explain the intended change and any dependencies, then implement the smallest correct vertical slice. Preserve accepted-connection consent, exact integer paise, pairwise authorization, atomic/idempotent ledger posting and database migration history. Add tests for the happy path and relevant edge cases. Verify using actual scripts, update affected API/schema docs and living status/handoff/log. List exact changes and remaining blockers. Stop after this task. Do not commit or push without my approval.
~~~

Replace the bracketed task with the actual roadmap ID and title; for example MP-006 — Bidirectional connections.

### Bug fixing prompt

~~~text
Investigate [BUG / ERROR] in the BalanceHub repository only. Reproduce safely with non-sensitive evidence, identify root cause, and propose the minimal fix. Do not reset the DB, delete files, change global security settings, or suppress failing tests. Preserve existing user edits. Implement the fix within scope, add/adjust a regression test, run relevant checks, and report verified results. Update PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG, including anything still failing.
~~~

### Quality review / milestone prompt

~~~text
Review the current BalanceHub milestone against AGENTS.md, BUSINESS_RULES, SECURITY, DATABASE, API_CONTRACT and TESTING. Inspect the actual changes and test coverage. Run the appropriate backend verify and defined frontend checks (typecheck, lint, test, build, e2e when ready), using isolated test data. Check authorization/privacy, money calculations, idempotency, transaction safety, Flyway migrations and error handling. Report passed, failed and not-run checks separately. Fix only approved, scoped issues; do not weaken tests or mark completion without evidence. Update project status, handoff, and log.
~~~

---

## 9. Daily closing master prompt

Use this **before closing VS Code or switching to Planova**. If Codex is performing a sensitive write or migration, let that operation finish safely. Do not forcibly interrupt a database migration. Do not start a new feature during closure.

~~~text
DAILY CLOSE — BALANCEHUB

Finish the current small unit of work safely, or stop at a documented safe checkpoint if incomplete. Do not start any new task. Do not overwrite, revert, delete or silently commit user changes.

Inspect Git status, branch/HEAD, changed files, current task, relevant service/database state and any in-progress operations. Run relevant remaining checks if safe and feasible; record actual commands and outcomes, and clearly distinguish PASS, FAIL and NOT RUN. If a task is partial, mark it IN_PROGRESS or BLOCKED rather than VERIFIED.

Persist project context for the next session:
1. Update docs/PROJECT_STATUS.md with actual task status, environment/versions, completed and unfinished features, migration/build/test evidence and blockers. Do not invent a result.
2. Rewrite docs/HANDOFF.md with the current working directory/branch/HEAD if known, exact task ID, changed paths, what was verified, unresolved issues, any required owner decision, exact NEXT step and relevant files/commands. Replace stale handoff information.
3. Append a dated entry (Asia/Kolkata) to docs/DEVELOPMENT_LOG.md with scope, implementation, test results, blockers, and next action. Preserve previous entries.
4. Update relevant technical specs, API contracts, database schema documentation and DECISIONS.md if an approved decision or implementation changed.
5. Confirm no secrets, real personal data, or credentials were added to docs/history/logs. Preserve database records, volumes and user edits.

Return a final session report containing: task ID/name; completed changes; pending work; test results (actual); changed files; current Git status; exact next session starting action; and which development processes/services are still running. Explicitly state that the documentation was updated, or explain any blocker.

Do not run destructive resets, docker compose down -v, force push, broad cleanup, or paid/deployment actions. Do not commit or push without my explicit permission. End the coding task now; wait for my next session.
~~~

### After receiving the closing report

Review the changed files and handoff; make a Git checkpoint if desired (Section 11). Stop frontend and backend with Ctrl+C in their respective terminals **only after** tests and active writes have ended.

```powershell
Set-Location C:\Users\DELL\BalanceHub
docker compose --profile tools stop
docker compose --profile tools ps -a
git status --short
```

Close the BalanceHub window if desired. No need to uninstall Codex or log out.

### If Codex stops unexpectedly

In a new conversation use:

~~~text
The previous BalanceHub session was interrupted and may not have updated the docs. Follow AGENTS.md, read PROJECT_STATUS, HANDOFF, DEVELOPMENT_LOG and ROADMAP, then inspect actual Git status, diffs, migration history and relevant processes. Preserve changes and data. Reconstruct what was actually completed versus unfinished using evidence. Reconcile the living docs and record the interruption in the log. Report the safe next action before resuming implementation. Do not re-scaffold or repeat a completed operation blindly.
~~~

---

## 10. Switching between Planova and BalanceHub

Use one active development session at a time as preferred by the owner. Both projects can have their own windows/conversations and separate source trees. **Switching windows itself does not pause a running Codex task, stop servers, or stop Docker containers.**

| Direction | First | Then |
|---|---|---|
| Planova → BalanceHub | Finish/pause Planova safely, persist its own docs, stop its development services if needed | Open BalanceHub, start master prompt, then services needed for next task |
| BalanceHub → Planova | BalanceHub closing prompt, review handoff/checkpoint, stop its dev services if needed | Open Planova, give its own resume prompt |

Open windows explicitly:

```powershell
code -n "C:\Users\DELL\BalanceHub"
code -n "C:\Users\DELL\Planova"
```

Use an existing window if it is already open; don't create unnecessary duplicate windows. Check the project path before every terminal command. Both may use the same ports 8080, 5173, 5435 or 5050; inspect actual bindings first. If Planova has its own startup/shutdown scripts, use those after verifying what they do. Planova's exact current script names, ports, database and documentation paths are not verified in this handbook. Never use BalanceHub's container names or environment variables against Planova.

### Generic closing prompt for Planova

~~~text
Finish the current Planova task safely or stop at a documented checkpoint. Do not start new work. Read Planova's own AGENTS.md/instructions and project memory documents; update the actual project status/handoff/log using their existing paths and structure. Record changes, task status, tests passed/failed/not run, blockers, Git state and exact next action. If handoff documentation is missing, identify the appropriate file and create a concise handoff with my approval. Do not touch BalanceHub, commit/push, delete data, or start paid actions without permission. Tell me which Planova dev processes/containers are running so I can stop them safely. End the task.
~~~

### Generic start prompt for Planova

~~~text
Resume Planova only. Read its own project instructions, README, actual status/handoff/development log and relevant specs. Inspect the real code, Git status/branch and recent commits, and verify the previous session's unfinished work. Summarize the last verified milestone and exact next task. Continue the next approved task without overwriting changes or repeating completed work. Use Planova's actual commands/configuration, not BalanceHub's. Update Planova's project memory before closing.
~~~

Usage allowance is shared by the account; using separate windows does not create separate allowances. On a resource-constrained laptop, pause the other project's dev servers and unused containers, not the entire Docker engine if another service needs it.

---

## 11. Git checkpoints

Git preserves actual source history; documentation preserves context. Both are needed.

Before starting:

```powershell
Set-Location C:\Users\DELL\BalanceHub
git status
git branch --show-current
git log -5 --oneline
git diff --stat
git diff --staged --stat
```

If there is no initial commit, git log may report no commits. Do not treat that as application failure.

Before a checkpoint, inspect changes and make sure .env, secrets, node_modules, target, dist and backups are ignored. Do not use broad staging blindly.

```powershell
git check-ignore .env
git status --short
git diff
git diff --staged
```

These diffs may contain sensitive data if a mistake occurred. Review locally; do not paste raw secrets into chat. For a normal checkpoint, stage only approved changed files. Example for the living docs:

```powershell
git add -- docs/PROJECT_STATUS.md docs/HANDOFF.md docs/DEVELOPMENT_LOG.md
# Also selectively stage the source/config files you reviewed and approved.
# git add -- <actual-approved-paths>
git diff --cached --stat
git diff --cached
git commit -m "MP-XXX: concise description of verified or partial work"
git status
```

Replace MP-XXX and description with the real task. A commit may represent partial work if clearly labeled; do not equate committing with passing tests. If you prefer a WIP handoff rather than a commit, leave uncommitted changes intact and document them. A local commit does not publish anything.

Only after inspecting/configuring the intended authorized remote and deciding to upload:

```powershell
git remote -v
git branch --show-current
# Push explicitly to the intended repository/branch when authorized.
# Example only if origin and current branch are correct:
# git push -u origin main
```

Do not force push, run git reset --hard, or discard someone else's work. If a secret was committed, treat it as exposed: stop, rotate it, and ask for a safe remediation plan rather than assuming deletion from a file fixes history.

---

## 12. Database backup and recovery

Named Docker volumes retain data across normal stops; they are not backups. Before risky schema changes or important pilot work, make an authorized backup. Use a timestamped filename and check each operation. Store it outside Git, protect access and do not upload real records.

This example assumes a running BalanceHub DB and the local role configured in Section 1; inspect actual names before executing.

```powershell
Set-Location C:\Users\DELL\BalanceHub
if (-not (Test-Path backups)) { New-Item -ItemType Directory backups | Out-Null }
# Ensure backups/ is ignored before copying any database contents.
git check-ignore backups/
if ($LASTEXITCODE -ne 0) { throw 'Make backups/ ignored before copying data.' }
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$remoteDump = "/tmp/balancehub-$stamp.dump"
$localDump = "backups\balancehub-$stamp.dump"
docker exec balancehub-db pg_dump -U balancehub_admin -d balancehub -Fc -f $remoteDump
if ($LASTEXITCODE -ne 0) { throw 'pg_dump failed; stop and inspect.' }
docker exec balancehub-db pg_restore --list $remoteDump
if ($LASTEXITCODE -ne 0) { throw 'Archive listing failed; stop and inspect.' }
docker cp "balancehub-db:$remoteDump" $localDump
if ($LASTEXITCODE -ne 0) { throw 'Backup copy failed; temporary archive retained for recovery.' }
Get-Item $localDump
Get-FileHash $localDump -Algorithm SHA256
# Remove only the specific temporary dump after checking the copied file exists.
if (Test-Path $localDump) { docker exec balancehub-db rm $remoteDump }
```

Listing the archive is a basic check, not proof of a complete restore. Test restoration into a separate authorized test database before relying on the backup. Do not restore over the running BalanceHub database or drop its schema. Ask Codex to design a non-destructive restore rehearsal with isolated names and explain the plan before executing.

---

## 13. Troubleshooting

### A. Command not recognized

| Error | Safe response |
|---|---|
| Expand-Archive / Get-ChildItem not recognized | You are in CMD; type powershell; then rerun |
| npm.ps1 execution policy error | Use npm.cmd instead of weakening policy |
| code not recognized | Open VS Code normally or repair its PATH entry via official installer |
| mvnw.cmd not found | Confirm backend root and scaffold exists |
| docker engine unreachable | Start Docker Desktop; run docker info; don't reset Docker |
| Git: not a repository | Confirm path, initialize only if truly new; don't init inside another repo |

### B. Ports in use

```powershell
Get-NetTCPConnection -State Listen -LocalPort 5435,5050,8080,5173 -ErrorAction SilentlyContinue |
    Select-Object LocalAddress, LocalPort, OwningProcess
docker ps
```

Use `Get-Process -Id <observed PID>` to identify the process (replace placeholder). Stop only the verified project service gracefully; do not kill an unidentified process. If you approve a different port for BalanceHub, update relevant Compose, API/frontend proxy, origin/URL configuration and docs consistently.

### C. DB unhealthy / connection refused

```powershell
Set-Location C:\Users\DELL\BalanceHub
docker compose config --quiet
docker compose ps -a
docker compose logs --tail 100 postgres
docker exec balancehub-db pg_isready -U balancehub_admin -d balancehub
```

Check local port, database role, name, host context and exact password outside chat. From Windows connect localhost:5435; from another container on the same Docker network connect postgres:5432. pg_isready indicates server readiness, not a full authentication test; confirm via an authorized app/SQL connection. Updating POSTGRES_PASSWORD in .env does not automatically update the existing initialized database role. Never solve auth failure by deleting a volume.

### D. Backend startup / Flyway error

```powershell
Set-Location C:\Users\DELL\BalanceHub\backend
java -version
.\mvnw.cmd -version
.\mvnw.cmd verify
```

Inspect backend's earlier logs and migration history. Keep configuration secrets private. Never blindly edit applied migrations, use Flyway repair or change Hibernate to create/drop. Diagnose before any corrective migration.

### E. Frontend does not start or API fails

```powershell
Set-Location C:\Users\DELL\BalanceHub\frontend
node --version
npm.cmd --version
npm.cmd run
```

Check expected script, lockfile/dependencies, backend health, browser Network tab, Vite proxy, authentication/cookie configuration and actual frontend port. Do not disable security to silence a CORS or auth error. Record the failing command and sanitized error in handoff.

### F. Storage full / Docker resources

```powershell
Get-PSDrive C
docker system df
docker ps -a
docker volume ls
```

Inspect usage first. Don't aggressively prune Docker, remove PostgreSQL volumes, delete project directories, or run global cleanup to reclaim space. Decide explicitly which unused assets are safe to remove.

---

## 14. Permanent session memory and entry template

| File | Update rule |
|---|---|
| AGENTS.md | Permanent agent instructions; change only with approved workflow/spec changes |
| docs/PROJECT_STATUS.md | Current task statuses, verified environment, evidence, blockers |
| docs/HANDOFF.md | Replace old next-session plan with exact current checkpoint |
| docs/DEVELOPMENT_LOG.md | Append a dated entry for each coding session; preserve history |
| docs/ROADMAP.md | Stable MP-001 through MP-019 task IDs and dependencies; revise only if approved |
| docs/DECISIONS.md | Approved decisions and changed assumptions |
| Other technical docs | Update when actual contract/spec changes, not as a substitute for implementation |

### Handoff entry checklist

```text
Date / time (Asia/Kolkata):
Project path:
Branch / HEAD (if observed):
Current task ID and status:
Scope and files changed:
Commands actually run:
Checks passed:
Checks failed:
Checks not run and why:
Current runtime/DB state (only if verified):
Uncommitted changes:
Known blockers or decisions requested:
Exact next task ID and first command/action:
Relevant files to read:
Safety notes / data to preserve:
```

### One rule to remember

**Start = Read and reconcile project memory.  
Work = Implement and verify one approved task.  
Close = Update status, handoff and log, then stop services safely.**

Codex can resume using these files across new conversations as long as the latest working copy is accessible. It cannot guarantee continuity if documents are missing, uncommitted changes are discarded, or a different repository/branch is opened.

---

**Verification note:** This handbook uses the BalanceHub technical documentation and your Windows workflow. It is a command/reference guide, not evidence that the application, Docker containers, Git remote, credentials, tests or deployment already exist. Confirm actual scripts and environment on your PC. Do not execute whole sections blindly; run each relevant command and inspect results.

## MP-W01 — wallet tracking

Run the current backend against BalanceHub on port 5435. Flyway V6 provisions one private wallet per user. Sign in and add initial funds on the overview. Use Cash In or Cash Out for standalone movements and Personal expense for private purchases. Select the wallet checkbox on a shared bill to deduct its entire cost immediately. Settlement cash tracking starts enabled. Clear the checkbox for outside funds. Open a confirmed settlement to record an untracked payment once. Verify wallet history separately from Net shared balance. See BUSINESS_RULES and API_CONTRACT for exact amounts and retry behavior.

## MP-011 notifications and approvals

Use two independent browser sessions. Check Notifications for events since the last visit and select an item to open the related record. Review incoming payments under Pending approval. Approve only money actually received. Rejection keeps posted debt and payment history intact and creates no refund. Foreground tabs check for changes every three seconds.

## MP-012 installation and offline checks

Use Install app when the browser offers it. For Safari on iOS, check Share → Add to Home Screen on a secure site. Loopback on the development PC does not provide an HTTPS address to another device. The recovery page is intentionally public. Reconnect before reviewing balances or submitting transactions. See TESTING for device and worker update checks.

## MP-013 synthetic rehearsal

Follow [PILOT_CHECKLIST.md](PILOT_CHECKLIST.md) for expected wallet and shared balance changes, pilot prerequisites and stop conditions. Run full verification with disposable accounts only. The local schema check and the full synthetic restore serve different purposes. See [LOCAL_DEV_DOCKER.md](LOCAL_DEV_DOCKER.md#balancehub-backup-and-recovery).
