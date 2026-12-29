# Deployment and DevOps plan

## Production Gmail API

### Render and Vercel preparation

1. Use a separate, disposable demonstration database in the same region as the backend. Rehearse restoration and migration through V15 with the migration role. Never attach the preserved developer database to a public service.
2. For the Render web service select Docker, root directory `backend`, Dockerfile `./Dockerfile`, build context `.` and health path `/actuator/health`. Set the production mail variables below, `SPRING_DATASOURCE_URL` (private PostgreSQL JDBC URL), `SPRING_DATASOURCE_USERNAME=balancehub_app`, `SPRING_DATASOURCE_PASSWORD`, `BALANCE_HUB_JWT_SECRET` and `BALANCE_HUB_ALLOWED_ORIGINS` (exact approved HTTPS frontend origin). Do not set a fixed port or disable Secure cookies.
3. For Vercel select root directory `frontend`, Vite, install command `npm ci`, build command `npm run build` and output `dist`. After the Render hostname is assigned, replace the reserved .invalid host in [the inactive template](vercel.json.example) and place the result at `frontend/vercel.json` for the approved release. Verify the [external rewrite](https://vercel.com/docs/rewrites) precedes the SPA fallback. Do not put Gmail or database settings in Vercel.
4. Before public access, check direct navigation to /login/recovery, service worker updates and manifest assets. Through the deployed origin confirm POST /api/v1/auth/recovery/mode with X-BalanceHub returns email, an untrusted origin is denied, API responses are never cached, anonymous financial reads return 401, and the HttpOnly Secure refresh cookie rotates at /api/v1/auth. Repeat live mailbox acceptance and receipt checks with explicit authorization.
5. Verify the OAuth audience and grant lifetime in the actual production project. A seven-day Testing grant is unsuitable for unattended operation. Keep automatic deploys off until release approval. Monitor cold starts and delayed worker jobs.

Complete [sender authorization](GMAIL_API_SETUP.md) and [local tests](EMAIL_CONFIGURATION.md) before any rollout. [Render Free](https://render.com/docs/free) blocks outbound SMTP ports. Set SPRING_PROFILES_ACTIVE=prod and BH_EMAIL_PROVIDER=gmail-api on the backend service. Add BH_GMAIL_CLIENT_ID, BH_GMAIL_CLIENT_SECRET, BH_GMAIL_REFRESH_TOKEN and BH_GMAIL_FROM as backend-only settings. Use the existing restricted runtime database settings, JWT secret and exact trusted frontend origin. Leave migration credentials outside the service. Keep Secure cookies and the trusted same-origin API proxy. Render supplies PORT. Permit outbound HTTPS on 443 to oauth2.googleapis.com and gmail.googleapis.com. Never copy a local .env into the image.

The prod group activates real delivery. Missing provider selection or credentials must prevent startup. Check health, the protected recovery mode probe, then an authorized live submission and independent receipt. A sleeping free service cannot run scheduled work until awake. Monitor delayed jobs and expired codes. The private Compose overlay uses the same production mail variables. It is a cutover candidate, not a test harness.

## Verification and recovery

PostgreSQL holds up to 64 pending account jobs. Workers poll every two seconds in batches of eight. Retryable failures use 30 and 60 second delays within the 15-minute window. Interrupted leases can recover after two minutes. Provider acceptance before a crash may cause duplicate messages. The latest issued code replaces earlier ones. Use only the sandbox profile with local-inbox for synthetic delivery.

Set BH_TRUSTED_PROXIES only to verified direct reverse proxy IPs, separated by commas. Leave it empty for direct access. The sandbox nginx overwrites X-Forwarded-For with the peer address. Check which address is actually visible through NAT. Never assume the client can supply a trustworthy IP. Keep smtp-inbox off in restore tests to avoid replaying deliveries.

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
