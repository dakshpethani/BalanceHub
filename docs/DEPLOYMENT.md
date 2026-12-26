# Deployment and DevOps plan

## 2026-12-26 · Verification and recovery

Keep smtp-inbox disabled until approved for a controlled test. Use a disposable V12 database and an approved sender and recipient. Set BH_SMTP_HOST, BH_SMTP_USER, BH_SMTP_PASSWORD and BH_SMTP_FROM in the backend environment only. Select smtp-inbox alongside the normal runtime profile. Never combine with local-inbox. Build the frontend with VITE_ACCOUNT_EMAIL=true and VITE_LOCAL_INBOX=false. No mail credentials go into Vite.

SMTP submission requires outbound TCP 587, authenticated STARTTLS and server identity checks. Connect, read and write timeouts are five seconds each. Check hosting egress and provider policies before rollout. One in-memory worker accepts 64 waiting jobs per instance. Restart loses queued requests and failed deliveries need a fresh request. No durable retry service is configured.

Before rollout, test receipt, delivery delays, invalid credentials, expired codes, existing accounts, access before and after verification, and password reset session revocation. Ensure existing users can access their registered inboxes. Plan support for inaccessible addresses before requiring verification. Never enable synthetic delivery to bypass verification.

**BalanceHub: Collaborative Expense Management System**

For private local Docker preparation see [the Compose overlay runbook](LOCAL_DEV_DOCKER.md). It is configuration-validated only. The independent sandbox is the runtime verification target.

Phase 6 is local only. See [sandbox runbook](LOCAL_DEV_DOCKER.md) for compose.sandbox.yml. The frontend and backend each have an allowlisted build context and multi-stage Dockerfile. The test frontend uses nginx and loopback HTTP. Vercel and Render are future targets. Do not deploy the sandbox, its HTTP cookie setting or its temporary storage.

Follow the phase order in ROADMAP.md. Keep local development, disposable tests, Minikube staging and the public demonstration on separate databases. No AWS account is needed. No cloud services, publication, pilot or spending are authorized by this plan.

## Request and data paths

- Development uses Compose PostgreSQL 17 on 127.0.0.1:5435 with the existing balancehub_data volume. See [database cutover](DATABASE_SECURITY.md).
- Serve the React + Vite PWA on Vercel over HTTPS. Plan a same-origin /api/* rewrite to the Render web service before the SPA fallback. Test JWT authorization, refresh cookies, X-BalanceHub, exact frontend origin checks and private no-store responses through the proxy. Never place a secret in a VITE variable.
- Build Spring Boot with Java 21 in a multi-stage Dockerfile. Pin verified base images, exclude secrets and build output, use a non-root runtime and bind the Render port. Only the API receives application credentials.
- Use [Render Postgres internal networking](https://render.com/docs/postgresql-creating-connecting) in the same account and region. Immediately after provisioning clear **all** external access CIDRs including 0.0.0.0/0. Verify internal access and failed external connectivity before loading any records. Keep administration and migration inside the private network. Verify database transport security and certificate settings with the selected provider before release.

## Free evaluation limits

[Render free services](https://render.com/docs/free) are suitable only for disposable synthetic evaluation. A free web service sleeps after 15 minutes without inbound traffic. The next request can take about a minute, exceeding the client timeout. Show recovery status, reconcile ambiguous writes and reuse the same idempotency key on retry. The filesystem is ephemeral and the workspace shares 750 free instance hours per month.

Free PostgreSQL has 1 GB capacity and expires after 30 days. It becomes inaccessible at expiry and Render deletes it after a 14-day paid upgrade grace period. There are no provider backups on this tier. Schedule independent encrypted exports and isolated restore tests well before expiry. Block durable deployment until retention, private migration execution, recovery and operating costs have owner approval.

## Release path (future)

GitHub Actions runs Maven verification with PostgreSQL Testcontainers and frontend npm ci, typecheck, lint, tests, build and isolated browser checks. Use synthetic secrets. Scan the backend image with Trivy and review findings before authorized publication to GitHub Container Registry (GHCR). Record the commit and immutable digest.

Argo CD reconciles approved manifests to local Minikube staging only. Use synthetic data and independent credentials. Prometheus and Grafana track latency, errors, pool saturation, storage and backup age without personal labels. Restrict metrics access. Verify monitoring connectivity before enabling it on managed services.

After explicit approval, protected Actions environments coordinate Vercel and Render releases. Verify a backup restore first, run one private migration job, then release compatible images by digest. Never open PostgreSQL for a hosted runner. Stop if the selected plan lacks a private execution path. Roll back application versions only with compatible schema. Preserve ledger history.

## Env and checks

Runtime env SPRING_PROFILES_ACTIVE=prod, PORT, SPRING_DATASOURCE_URL (TLS as appropriate), SPRING_DATASOURCE_USERNAME/PASSWORD, BALANCE_HUB_JWT_SECRET, BALANCE_HUB_ALLOWED_ORIGINS, configured issuer/audience and cookie flags. Separate migration credentials; no credentials in VITE variables or image layer. Use HTTPS and proper cookie domain/path. Readiness includes DB; restrict /actuator to safe health only publicly. Set timeouts, pool limits, max upload/body, request rate limits.

Before deployment: verify unit/integration/e2e, Flyway plan against previous schema, backups and isolated restore rehearsal, config/secret rotation, TLS and public access review, migration one controlled runner, release record with commit/image/DB version/verification. After deployment: smoke register/login two synthetic accounts, invite, approve sample expense, record and confirm settlement, check history and logs, check no public DB/admin. Clean test records only through supported flows. Monitor error rate/latency, DB connections/storage, login and financial conflict rate; alert on backup failures.  

## Wallet migration readiness

Back up existing data before deployment. Apply V6 with Flyway using privileges to create tables, functions and triggers. Verify provisioning and the missing-wallet query in LOCAL_DEV_DOCKER before enabling wallet controls. Never synthesize historical cash from shared ledger entries. Preserve both histories and replay records during recovery.

## MP-011 release checks

Apply Flyway V7 before enabling synchronization. Verify both indexes, authenticated polling latency and inbox isolation at representative account history sizes. Check that reverse proxies never cache private API responses. Update settlement clients to send useWallet explicitly before upgrading because the default now records actual cash.

## MP-012 static hosting

Serve frontend/dist at the HTTPS origin root. Serve sw.js as JavaScript with revalidation, the web manifest as application/manifest+json, and the exact offline files before SPA routing. Support a credential-free HEAD / for recovery. Route /api directly to the backend. Keep /sw.js, the manifest and app HTML out of immutable CDN caches. When changing an offline asset bump the version in public/sw.js and release the corresponding files together. Close prior tabs to allow the waiting worker to activate. Verify standalone launch and offline recovery on target devices.
