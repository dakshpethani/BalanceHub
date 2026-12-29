package com.balancehub;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@ActiveProfiles({"test","local-inbox"})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
class BalanceHubApplicationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("balancehub").withUsername("balancehub_admin");
    private static final String appPassword=java.util.UUID.randomUUID().toString();
    private static final String migrationPassword=java.util.UUID.randomUUID().toString();

    private static JdbcTemplate fixtureAdmin() {
        return new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
                postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword()));
    }

    private static volatile boolean requireVerification;
    private static final java.nio.file.Path INBOX=java.nio.file.Path.of("target","inbox-"+java.util.UUID.randomUUID()).toAbsolutePath();

    @DynamicPropertySource
    static synchronized void database(DynamicPropertyRegistry properties) throws Exception {
        var admin=fixtureAdmin();
        if (!admin.queryForObject("SELECT EXISTS(SELECT FROM pg_roles WHERE rolname='balancehub_app')",Boolean.class)) {
            // Rehearse the existing admin-owned V7 installation before switching the whole API to restricted permissions.
            org.flywaydb.core.Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword()).target("7").load().migrate();
            admin.execute("CREATE ROLE balancehub_app LOGIN PASSWORD '"+appPassword+"'");
            admin.execute("CREATE ROLE balancehub_migration LOGIN PASSWORD '"+migrationPassword+"'");
            admin.execute(java.nio.file.Files.readString(java.nio.file.Path.of("..","database","prepare-local-roles.sql")));
            BalanceHubApplication.migrate(postgres.getJdbcUrl(),migrationPassword);
        }
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        properties.add("balancehub.require-verification",()->requireVerification);
        properties.add("balancehub.inbox-directory",INBOX::toString);
        properties.add("BALANCE_HUB_JWT_SECRET", () -> java.util.Base64.getEncoder().encodeToString(key));
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", ()->"balancehub_app");
        properties.add("spring.datasource.password", ()->appPassword);
    }

    @LocalServerPort
    int port;

    @Test
    void upgradeFromWalletSchemaPreservesExistingData() throws Exception {
        new PilotDatabase(postgres).upgrade();
    }

    @Test
    void flywayInitializesPostgres17(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("show timezone", String.class)).isEqualTo("UTC");
        assertThat(jdbc.queryForObject("show server_version_num", Integer.class))
                .isBetween(170000, 179999);
        assertThat(jdbc.queryForObject("select current_user",String.class)).isEqualTo("balancehub_app");
        assertThat(fixtureAdmin().queryForObject("select count(*) from flyway_schema_history where not success",
                Long.class)).isZero();
        assertThat(fixtureAdmin().queryForObject("select installed_by from flyway_schema_history where version='8'",
                String.class)).isEqualTo("balancehub_migration");
        for (String sql:java.util.List.of("SELECT * FROM flyway_schema_history","CREATE TABLE forbidden(id int)",
                "CREATE TEMP TABLE forbidden(id int)","UPDATE users SET status=status WHERE false",
                "UPDATE settlements SET amount_paise=amount_paise WHERE false",
                "UPDATE audit_logs SET action=action WHERE false","DELETE FROM ledger_entries WHERE false",
                "UPDATE ledger_entries SET amount_paise=amount_paise WHERE false",
                "UPDATE plan_receipts SET period=period WHERE false","DELETE FROM monthly_limits WHERE false",
                "UPDATE expenses SET total_paise=total_paise WHERE false","UPDATE wallets SET user_id=user_id WHERE false",
                "UPDATE wallet_transactions SET amount_paise=amount_paise WHERE false",
                "SET ROLE balancehub_migration","SET ROLE balancehub_admin")) {
            var error=org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataAccessException.class,
                    ()->jdbc.execute(sql));
            assertThat(((java.sql.SQLException)error.getMostSpecificCause()).getSQLState()).as(sql).isEqualTo("42501");
        }
    }

    @Test
    void healthShowsOnlyStatus() throws Exception {
        var response = get("/actuator/health");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
    }

    @Test
    void otherRoutesAreClosed() throws Exception {
        for (String path : new String[]{"/actuator/env", "/actuator/health/db", "/api/v1/me"}) {
            assertThat(get(path).statusCode()).as(path).isEqualTo(403);
        }
    }

    private static final String ORIGIN = "http://127.0.0.1:5173";
    private static final String LOGIN = """
            {"email":"demo@example.test","password":"synthetic-test-password"}
            """;

    private HttpResponse<String> call(String route, String body, String credential, String origin) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/" + route))
                .header("Content-Type","application/json").header("Origin",origin);
        if (!origin.isEmpty()) builder.header("X-BalanceHub","1");
        if (credential != null) builder.header(credential.startsWith("Bearer ") ? "Authorization" : "Cookie",credential);
        if (body != null) builder.method((route.equals("users/me") || route.equals("notifications/email-preferences")) ? "PATCH" : "POST",
                HttpRequest.BodyPublishers.ofString(body));
        return HttpClient.newHttpClient().send(builder.build(),HttpResponse.BodyHandlers.ofString());
    }

    private String cookie(HttpResponse<String> response) {
        return response.headers().firstValue("set-cookie").orElseThrow().split(";")[0];
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="browser",matches="true")
    void browserFlow() throws Exception {
        String npm = System.getProperty("os.name").startsWith("Windows") ? "npm.cmd" : "npm";
        var process = new ProcessBuilder(npm,"run","test:e2e")
                .directory(new java.io.File("../frontend")).redirectErrorStream(true)
                .redirectOutput(new java.io.File("target/browser-test.log"));
        process.environment().put("BALANCEHUB_API_TARGET","http://127.0.0.1:" + port);
        process.environment().put("BALANCEHUB_ISOLATED_TEST","true");
        process.environment().put("BALANCEHUB_TEST_INBOX",INBOX.toString());
        assertThat(process.start().waitFor()).as("See target/browser-test.log").isZero();
    }

    @Test
    void boundaries() throws Exception {
        var noHeader = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/logout"))
                .header("Origin",ORIGIN).POST(HttpRequest.BodyPublishers.noBody()).build();
        assertThat(HttpClient.newHttpClient().send(noHeader,HttpResponse.BodyHandlers.discarding()).statusCode())
                .isEqualTo(403);
        assertThat(call("users/me",null,null,ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("users/me",null,"Bearer invalid",ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("auth/login",LOGIN,null,"https://other.example").statusCode()).isEqualTo(403);
        assertThat(call("auth/logout","",null,"").statusCode()).isEqualTo(403);
        for (String bad : new String[]{"short","€".repeat(25)}) {
            assertThat(call("auth/login",LOGIN.replace("synthetic-test-password",bad),null,ORIGIN)
                    .statusCode()).isEqualTo(400);
        }
    }

    @Test
    void accountLifecycle(@Autowired tools.jackson.databind.ObjectMapper json)
            throws Exception {
        var db=fixtureAdmin();
        String registration = """
                {"email":" DEMO@example.test ","displayName":"Demo","password":"synthetic-test-password"}
                """;
        var registered = call("auth/register",registration,null,ORIGIN);
        assertThat(registered.statusCode()).isEqualTo(201);
        assertThat(registered.body()).contains("demo@example.test").doesNotContain("password","Token");
        assertThat(db.queryForObject("select password_hash from users where email='demo@example.test'",String.class))
                .startsWith("$2").doesNotContain("synthetic");
        assertThat(call("auth/register",registration,null,ORIGIN).statusCode()).isEqualTo(409);
        assertThat(call("auth/login",LOGIN.replace("synthetic","incorrect"),null,ORIGIN).body())
                .contains("INVALID_CREDENTIALS");
        var login = call("auth/login",LOGIN,null,ORIGIN);
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(login.headers().firstValue("set-cookie").orElseThrow())
                .contains("HttpOnly","Secure","SameSite=Lax","Path=/api/v1/auth");
        String bearer = "Bearer " + json.readTree(login.body()).get("accessToken").asString();
        assertThat(call("users/me",null,cookie(login),ORIGIN).statusCode()).isEqualTo(401);
        var profile = call("users/me","{\"displayName\":\"Updated\",\"email\":\"other@example.test\"}",bearer,ORIGIN);
        assertThat(profile.body()).contains("Updated","demo@example.test").doesNotContain("other@example.test");
        assertThat(call("users/me",null,bearer,ORIGIN).body()).contains("Updated","createdAt");
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<HttpResponse<String>> rotate =
                    () -> call("auth/refresh","",cookie(login),ORIGIN);
            var a = pool.submit(rotate);
            var b = pool.submit(rotate);
            assertThat(java.util.List.of(a.get().statusCode(), b.get().statusCode())).containsExactlyInAnyOrder(200,401);
            String next = cookie(a.get().statusCode()==200 ? a.get() : b.get());
            assertThat(next).isNotEqualTo(cookie(login));
            assertThat(call("auth/refresh","",next,ORIGIN).statusCode()).isEqualTo(401);
        }
        String second = cookie(call("auth/login",LOGIN,null,ORIGIN));
        var logout = call("auth/logout","",second,ORIGIN);
        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(logout.headers().firstValue("set-cookie").orElseThrow()).contains("Max-Age=0");
        assertThat(call("auth/refresh","",second,ORIGIN).statusCode()).isEqualTo(401);
        db.update("update users set status='DEACTIVATED' where email='demo@example.test'");
        assertThat(call("users/me",null,bearer,ORIGIN).statusCode()).isEqualTo(401);
    }

    @Test
    void recoveryModeIsOriginProtectedAndTestDeliveryIsRestricted() throws Exception {
        String mode="auth/recovery/mode";
        var response=call(mode,"",null,ORIGIN);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"mode\":\"test\"}");
        assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(call(mode,"",null,"https://other.example").statusCode()).isEqualTo(403);
        var noHeader=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+mode))
                .header("Origin",ORIGIN).POST(HttpRequest.BodyPublishers.noBody()).build();
        assertThat(HttpClient.newHttpClient().send(noHeader,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        String email="local-only@example.org";
        var registration=LOGIN.replace("demo@example.test",email).replace("{","{\"displayName\":\"Test\",");
        assertThat(call("auth/register",registration,null,ORIGIN).statusCode()).isEqualTo(201);
        var request=call("auth/recovery/request","{\"email\":\""+email+"\"}",null,ORIGIN);
        assertThat(request.statusCode()).isEqualTo(204);
        assertThat(request.body()).isEmpty();
        assertThat(INBOX.resolve("reset-"+email)).doesNotExist();
        assertThat(fixtureAdmin().queryForObject("""
            SELECT count(*) FROM account_challenges c JOIN users u ON c.user_id=u.id WHERE u.email=?
            """,Integer.class,email)).isZero();
    }

    @Test
    void accountRecovery(@Autowired tools.jackson.databind.ObjectMapper json) throws Exception {
        requireVerification=true;
        try {
            checkRecovery(json);
        } finally {
            requireVerification=false;
        }
    }

    private void checkRecovery(tools.jackson.databind.ObjectMapper json) throws Exception {
        String email="recover@example.test", loginBody=LOGIN.replace("demo@example.test",email);
        String verify="users/me/verification", request="auth/recovery/request", confirm="auth/recovery/confirm";
        String address=json.writeValueAsString(java.util.Map.of("email",email));
        assertThat(call(request,address,null,"https://other.example").statusCode()).isEqualTo(403);
        assertThat(call(request,address,null,ORIGIN).statusCode()).isEqualTo(204);
        assertThat(call("auth/register",loginBody.replace("{","{\"displayName\":\"Recovery\","),null,ORIGIN).statusCode()).isEqualTo(201);
        var login=call("auth/login",loginBody,null,ORIGIN);
        String bearer="Bearer "+json.readTree(login.body()).get("accessToken").asString();
        assertThat(json.readTree(login.body()).at("/user/verificationRequired").asBoolean()).isTrue();
        assertThat(call("users/me",null,bearer,ORIGIN).statusCode()).isEqualTo(200);
        for (String route : java.util.List.of("wallet","dashboard","expenses","planning","notifications","connections","settlements"))
            assertThat(call(route,null,bearer,ORIGIN).statusCode()).as(route).isEqualTo(403);
        assertThat(call("wallet/transactions","{}",bearer,ORIGIN).statusCode()).isEqualTo(403);
        assertThat(call(verify,"{}",null,ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call(verify,"{}",bearer,ORIGIN).statusCode()).isEqualTo(204);
        String code=java.nio.file.Files.readString(INBOX.resolve("verify-"+email));
        String verification=json.writeValueAsString(java.util.Map.of("code",code));
        String other=loginBody.replace("recover@","different@");
        assertThat(call("auth/register",other.replace("{","{\"displayName\":\"Different\","),null,ORIGIN).statusCode()).isEqualTo(201);
        String outsider="Bearer "+json.readTree(call("auth/login",other,null,ORIGIN).body()).get("accessToken").asString();
        assertThat(call(verify+"/confirm",verification,outsider,ORIGIN).statusCode()).isEqualTo(400);
        assertThat(call(confirm,json.writeValueAsString(java.util.Map.of("code",code,"password","changed-test-password")),null,ORIGIN).statusCode()).isEqualTo(400);
        assertThat(call(verify+"/confirm",verification,bearer,ORIGIN).statusCode()).isEqualTo(204);
        assertThat(call(verify+"/confirm",verification,bearer,ORIGIN).statusCode()).isEqualTo(400);
        assertThat(json.readTree(call("users/me",null,bearer,ORIGIN).body()).get("emailVerified").asBoolean()).isTrue();
        assertThat(call("wallet",null,bearer,ORIGIN).statusCode()).isEqualTo(200);
        assertThat(call("wallet",null,outsider,ORIGIN).statusCode()).isEqualTo(403);
        var file=INBOX.resolve("reset-"+email);
        String prior=null;
        for(int i=0;i<3;i++){
            assertThat(call(request,address,null,ORIGIN).statusCode()).isEqualTo(204);
            if(prior!=null) assertThat(call(confirm,prior,null,ORIGIN).statusCode()).isEqualTo(400);
            prior=json.writeValueAsString(java.util.Map.of("code",java.nio.file.Files.readString(file),"password","changed-test-password"));
            if(i==0){
                fixtureAdmin().update("UPDATE account_challenges SET expires_at=now() WHERE user_id=(SELECT id FROM users WHERE email=?)",email);
                assertThat(call(confirm,prior,null,ORIGIN).statusCode()).isEqualTo(400);
            }
        }
        assertThat(call(request,address,null,ORIGIN).statusCode()).isEqualTo(429);
        String reset=prior;
        assertThat(call(confirm,reset.replace("changed-test-password","weak"),null,ORIGIN).statusCode()).isEqualTo(400);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
            java.util.concurrent.Callable<Integer> submit=()->call(confirm,reset,null,ORIGIN).statusCode();
            var a=pool.submit(submit);
            var b=pool.submit(submit);
            assertThat(java.util.List.of(a.get(),b.get())).containsExactlyInAnyOrder(204,400);
        }
        assertThat(call("users/me",null,bearer,ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("auth/refresh","{}",cookie(login),ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("auth/login",loginBody,null,ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("auth/login",loginBody.replace("synthetic","changed"),null,ORIGIN).statusCode()).isEqualTo(200);
    }

    @Test
    void sharedRecoveryThrottle() throws Exception {
        String request="auth/recovery/request", body="{\"email\":\"throttle@example.test\"}";
        String expired="a".repeat(64);
        fixtureAdmin().update("INSERT INTO account_rate_limits VALUES (?,now()-interval '1 hour',4)",expired);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(6)){
            java.util.List<java.util.concurrent.Future<Integer>> replies=new java.util.ArrayList<>();
            for(int i=0;i<6;i++) replies.add(pool.submit(()->call(request,body,null,ORIGIN).statusCode()));
            java.util.List<Integer> statuses=new java.util.ArrayList<>();
            for(var reply:replies) statuses.add(reply.get());
            assertThat(statuses).containsExactlyInAnyOrder(204,204,204,204,429,429);
        }
        assertThat(fixtureAdmin().queryForObject("SELECT count(*) FROM account_rate_limits WHERE key_hash=?",Integer.class,expired)).isZero();
    }

    @Test
    void durableDeliveryAndSessionPruning(@Autowired com.balancehub.auth.DeliveryJobs jobs,
                                           @Autowired JdbcTemplate runtime) throws Exception {
        String email="delivery@example.test";
        var login=LOGIN.replace("demo@example.test",email);
        String registration=login.replace("{","{\"displayName\":\"Delivery\",");
        assertThat(call("auth/register",registration,null,ORIGIN).statusCode()).isEqualTo(201);
        var db=fixtureAdmin();
        var user=db.queryForObject("SELECT id FROM users WHERE email=?",java.util.UUID.class,email);
        var first=cookie(call("auth/login",login,null,ORIGIN));
        var second=cookie(call("auth/refresh","{}",first,ORIGIN));
        db.update("""
            UPDATE refresh_sessions SET created_at=now()-interval '10 days',expires_at=now()-interval '1 day'
            WHERE user_id=?
            """,user);
        String active=cookie(call("auth/login",login,null,ORIGIN));
        runtime.execute("SELECT public.prune_account_records()");
        runtime.execute("SELECT public.prune_account_records()");
        assertThat(db.queryForObject("SELECT count(*) FROM refresh_sessions WHERE user_id=?",Integer.class,user)).isOne();
        assertThat(call("auth/refresh","{}",second,ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("auth/refresh","{}",active,ORIGIN).statusCode()).isEqualTo(200);

        jobs.enqueue(null,"unknown-delivery@example.test","reset");
        jobs.enqueue(null,email,"reset");
        var sends=new java.util.concurrent.atomic.AtomicInteger();
        var code=new java.util.concurrent.atomic.AtomicReference<String>();
        jobs.drain((purpose,to,value)->{
            assertThat(to).isEqualTo(email);
            sends.incrementAndGet();
            code.set(value);
            throw new IllegalStateException("Simulated outage");
        });
        jobs.drain((p,to,c)->{throw new AssertionError("Premature retry");});
        assertThat(sends.get()).isOne();
        String previous=code.get();
        assertThat(db.update("UPDATE account_delivery SET next_attempt=now() WHERE next_attempt IS NOT NULL")).isOne();
        com.balancehub.auth.AccountDelivery capture=(p,to,c)->{sends.incrementAndGet();code.set(c);};
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
            var a=pool.submit(()->jobs.drain(capture));
            var b=pool.submit(()->jobs.drain(capture));
            a.get(); b.get();
        }
        assertThat(sends.get()).isEqualTo(2);
        assertThat(previous.equals(code.get())).isFalse();
        String reset="{\"password\":\"replacement-test-password\",\"code\":\"CODE\"}";
        String route="auth/recovery/confirm";
        assertThat(call(route,reset.replace("CODE",previous),null,ORIGIN).statusCode()).isEqualTo(400);
        jobs.enqueue(null,email,"reset");
        assertThat(call(route,reset.replace("CODE",code.get()),null,ORIGIN).statusCode()).isEqualTo(204);
        jobs.drain((p,to,c)->{throw new AssertionError("Reset left a pending job");});
        jobs.enqueue(user,email,"verify");
        // Simulate the process exiting after the database claim commits but before SMTP acknowledges.
        class InterruptedWorker extends Error {}
        org.assertj.core.api.Assertions.assertThatThrownBy(()->jobs.drain((p,to,c)->{throw new InterruptedWorker();}))
                .isInstanceOf(InterruptedWorker.class);
        jobs.drain((p,to,c)->{throw new AssertionError("Claim still leased");});
        assertThat(db.update("UPDATE account_delivery SET next_attempt=now() WHERE actor=? AND next_attempt IS NOT NULL",user)).isOne();
        var recovered=new java.util.concurrent.atomic.AtomicInteger();
        jobs.drain((p,to,c)->recovered.incrementAndGet());
        assertThat(recovered.get()).isOne();
        jobs.enqueue(user,email,"verify");
        jobs.enqueue(user,email,"verify");
        for(int i=0;i<4;i++) {
            db.update("UPDATE account_delivery SET next_attempt=now() WHERE next_attempt IS NOT NULL");
            jobs.drain((p,to,c)->{sends.incrementAndGet();throw new IllegalStateException("Offline");});
        }
        assertThat(sends.get()).isEqualTo(5);
        assertThat(db.queryForObject("SELECT delivery_status FROM account_delivery WHERE actor=?",String.class,user)).isEqualTo("FAILED");
        assertThat(db.queryForObject("SELECT failure_reason FROM account_delivery WHERE actor=?",String.class,user)).isEqualTo("TRANSPORT");
        jobs.enqueue(user,email,"verify");
        db.update("UPDATE account_delivery SET requested_at=now()-interval '16 minutes' WHERE actor=?",user);
        jobs.drain((p,to,c)->{throw new AssertionError("Expired request sent");});
        runtime.execute("SELECT public.prune_account_records()");
        assertThat(db.queryForObject("SELECT delivery_status FROM account_delivery WHERE actor=?",String.class,user)).isEqualTo("EXPIRED");
        db.update("UPDATE account_delivery SET requested_at=now()-interval '25 hours' WHERE actor=?",user);
        runtime.execute("SELECT public.prune_account_records()");
        assertThat(db.queryForObject("SELECT count(*) FROM account_delivery WHERE actor=?",Integer.class,user)).isZero();
    }

    @Test
    void rateLimit() throws Exception {
        String missing = LOGIN.replace("demo@", "missing@");
        for (int i=0;i<5;i++) assertThat(call("auth/login",missing,null,ORIGIN).statusCode()).isEqualTo(401);
        assertThat(call("auth/login",missing,null,ORIGIN).statusCode()).isEqualTo(429);
    }

    @org.junit.jupiter.api.Nested
    class Connections {
        @Autowired tools.jackson.databind.ObjectMapper json;
        final JdbcTemplate db=fixtureAdmin();

        String account(int index) throws Exception {
            String email = "pair" + index + "@example.test";
            String credentials = LOGIN.replace("demo@example.test",email);
            var registration = credentials.replace("{","{\"displayName\":\"Member " + index + "\",");
            assertThat(call("auth/register",registration,null,ORIGIN).statusCode()).isEqualTo(201);
            var response = call("auth/login",credentials,null,ORIGIN);
            assertThat(response.statusCode()).as("synthetic account login").isEqualTo(200);
            return "Bearer " + json.readTree(response.body()).get("accessToken").asString();
        }

        HttpResponse<String> invite(String token, int index) throws Exception {
            return call("connections/requests","{\"email\":\" Pair"+index+"@example.test \"}",token,ORIGIN);
        }

        tools.jackson.databind.JsonNode route(String token, String path, int status) throws Exception {
            String body = path.matches(".*/(accept|reject|cancel|remove)") ? "" : null;
            var response = call("connections"+path,body,token,ORIGIN);
            assertThat(response.statusCode()).as(path).isEqualTo(status);
            assertThat(response.body()).doesNotContain("@example.test","password");
            return json.readTree(response.body());
        }

        @Test
        void monthlyDraftsRequireConsentAndNeverPostTwice() throws Exception {
            String a=account(9910),b=account(9911),p="planning",tx="wallet/transactions";
            var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
            String month=today.toString().substring(0,7);
            assertThat(call(p,null,null,ORIGIN).statusCode()).isEqualTo(401);
            assertThat(command(a,nextKey(),funds("OPENING","500000"),tx).statusCode()).isEqualTo(201);
            String limit="{\"action\":\"LIMIT\",\"month\":\""+month+"\",\"category\":\"TOTAL\",\"amount\":\"60000\"}";
            assertThat(command(a,nextKey(),limit,p).statusCode()).isEqualTo(200);
            assertThat(command(a,nextKey(),limit.replace("TOTAL","ALLOWANCE"),p).statusCode()).isEqualTo(200);
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("500000");
            assertThat(command(a,nextKey(),limit.replace("TOTAL","LOW").replace("60000","440000"),p).statusCode()).isEqualTo(200);
            String draft="""
                {"action":"PLAN","label":"Rent","cadence":"MONTHLY","amount":"60000","starts":"%s","category":"RENT"}
                """.formatted(today);
            String key=nextKey();
            var created=command(a,key,draft,p);
            assertThat(created.statusCode()).isEqualTo(200);
            assertThat(json.readTree(command(a,key,draft,p).body())).isEqualTo(json.readTree(created.body()));
            String id=json.readTree(created.body()).get("id").asString();
            assertThat(read(a,p).get("daily").asString()).isEqualTo("0");
            assertThat(read(b,p).get("items").size()).isZero();
            var later=today.plusMonths(2).withDayOfMonth(1);
            String template=draft.replace("MONTHLY","TEMPLATE").replace(today.toString(),later.toString());
            assertThat(command(a,nextKey(),template,p).statusCode()).isEqualTo(200);
            assertThat(read(a,p).get("items").size()).isOne();
            assertThat(read(a,p+"?month="+java.time.YearMonth.from(later)).get("items").size()).isEqualTo(2);
            String save="""
                {"action":"RECORD","month":"%s","id":"%s","fundSource":"BANK"}
                """.formatted(month,id);
            assertThat(command(b,nextKey(),save,p).statusCode()).isEqualTo(404);
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                java.util.concurrent.Callable<Integer> job=()->command(a,nextKey(),save,p).statusCode();
                var first=pool.submit(job);
                var second=pool.submit(job);
                assertThat(java.util.List.of(first.get(),second.get())).containsExactlyInAnyOrder(200,409);
            }
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("440000");
            assertThat(read(a,p).at("/categories/RENT").asString()).isEqualTo("60000");
            assertThat(read(a,p).get("reserved").asString()).isEqualTo("0");
            assertThat(read(a,p+"?month="+java.time.YearMonth.from(today).plusMonths(1)).get("reserved").asString()).isEqualTo("60000");
            assertThat(read(a,tx).at("/items/0/fundSource").asString()).isEqualTo("BANK");
            assertThat(read(a,"notifications/unread-count").get("count").asInt()).isEqualTo(2);
            assertThat(command(a,nextKey(),limit,p).statusCode()).isEqualTo(200);
            assertThat(read(a,"notifications/unread-count").get("count").asInt()).isEqualTo(2);
        }

        @Test
        void groupPercentageAndDisputedReceipt() throws Exception {
            String a=account(9920),b=account(9921),p="planning";
            String pair=json.readTree(invite(a,9921).body()).get("id").asString();
            route(b,"/"+pair+"/accept",200);
            String self=read(a,"users/me").get("id").asString(),other=read(b,"users/me").get("id").asString();
            String group=json.readTree(command(a,nextKey(),"{\"action\":\"GROUP\",\"name\":\"Home\",\"members\":[\""+other+"\"]}",p).body()).get("id").asString();
            String meal="""
                {"description":"Lunch","expenseDate":"2025-01-01","category":"FOOD","currency":"INR",
                 "totalPaise":"60000","useWallet":true,"groupId":"%s","splitType":"PERCENT",
                 "shares":[{"userId":"%s","basisPoints":"2500"},{"userId":"%s","basisPoints":"7500"}]}
                """.formatted(group,self,other);
            assertThat(command(a,nextKey(),funds("OPENING","500000"),"wallet/transactions").statusCode()).isEqualTo(201);
            assertThat(expense(a,nextKey(),meal).statusCode()).isEqualTo(403);
            assertThat(command(b,nextKey(),"{\"action\":\"ACCEPT\",\"id\":\""+group+"\"}",p).statusCode()).isEqualTo(200);
            assertThat(read(a,p).at("/groups/0/members/0").asString()).isEqualTo(other);
            assertThat(expense(a,nextKey(),meal.replace("7500","7501")).statusCode()).isEqualTo(400);
            String billId=json.readTree(expense(a,nextKey(),meal).body()).get("id").asString();
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("440000");
            assertThat(command(b,nextKey(),"",decisionPath(b,billId)+"approve").statusCode()).isEqualTo(200);
            var receipt=command(b,nextKey(),declaration(pair,"20000").replace("\"note\"","\"reference\":\"ABC-1\",\"note\""),"settlements");
            String path="settlements/"+json.readTree(receipt.body()).get("id").asString();
            assertThat(read(a,path).get("reference").asString()).isEqualTo("ABC-1");
            String reminder="{\"action\":\"REMIND\",\"id\":\""+path.split("/")[1]+"\"}";
            int count=read(a,"notifications/unread-count").get("count").asInt();
            assertThat(command(a,nextKey(),reminder,p).statusCode()).isEqualTo(404);
            for(int i=0;i<2;i++) assertThat(command(b,nextKey(),reminder,p).statusCode()).isEqualTo(200);
            assertThat(read(a,"notifications/unread-count").get("count").asInt()).isEqualTo(count+1);
            String reason="{\"reason\":\"Not received\"}";
            assertThat(command(b,nextKey(),reason,path+"/dispute").statusCode()).isEqualTo(403);
            assertThat(command(a,nextKey(),reason,path+"/dispute").statusCode()).isEqualTo(200);
            assertThat(read(a,path).get("disputed").asBoolean()).isTrue();
            for (String participant:java.util.List.of(a,b)) {
                var events=read(participant,"activity?type=SETTLEMENT_DISPUTED").get("items");
                assertThat(events.size()).isOne();
                assertThat(events.get(0).get("status").asString()).isEqualTo("DISPUTED");
                assertThat(read(participant,"connections/"+pair+"/activity?type=SETTLEMENT_DISPUTED")
                        .get("items")).isEqualTo(events);
            }
            assertThat(read(a,"dashboard").get("receivablePaise").asString()).isEqualTo("45000");
            String retry=json.readTree(command(b,nextKey(),declaration(pair,"20000"),"settlements").body()).get("id").asString();
            String key=nextKey();
            for(int i=0;i<2;i++) assertThat(command(a,key,"","settlements/"+retry+"/confirm").statusCode()).isEqualTo(200);
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("460000");
            assertThat(read(b,"dashboard").get("payablePaise").asString()).isEqualTo("25000");
        }

        @Test
        void restrictedRuntimeServesSignedInAccount(@Autowired JdbcTemplate db) throws Exception {
            assertThat(db.queryForObject("SELECT current_user",String.class)).isEqualTo("balancehub_app");
            String token = account(9901);
            assertThat(read(token,"dashboard").get("netPaise").asString()).isEqualTo("0");
            assertThat(read(token,"wallet").get("balancePaise").asString()).isEqualTo("0");
            assertThat(read(token,"wallet/transactions").get("items").size()).isZero();
            assertThat(read(token,"notifications/unread-count").get("count").asInt()).isZero();
        }

        @Test
        void browserHeadersAuthenticateBothRoutesAndEnforceRecipientConsent() throws Exception {
            // Same Origin and X-BalanceHub headers as Vite, with independent login tokens.
            String sender = account(9);
            String recipient = account(10);
            for (String credential : new String[]{null, "Bearer invalid", "bh_refresh=invalid"}) {
                for (var response : java.util.List.of(
                        call("connections", null, credential, ORIGIN), invite(credential, 10))) {
                    assertThat(response.statusCode()).isEqualTo(401);
                    assertThat(json.readTree(response.body()).get("code").asString())
                            .isEqualTo("UNAUTHENTICATED");
                }
            }
            assertThat(route(sender, "", 200).get("items").size()).isZero();
            var request = invite(sender, 10);
            assertThat(request.statusCode()).isEqualTo(201);
            var sent = json.readTree(request.body());
            String path = "/" + sent.get("id").asString();
            assertThat(sent.get("requestedByMe").asBoolean()).isTrue();
            var incoming = route(recipient, "?status=PENDING", 200).get("items").get(0);
            assertThat(incoming.get("id")).isEqualTo(sent.get("id"));
            assertThat(incoming.get("requestedByMe").asBoolean()).isFalse();
            for (String decision : new String[]{"/accept", "/reject"}) {
                assertThat(route(sender, path + decision, 403).get("code").asString()).isEqualTo("FORBIDDEN");
            }
            assertThat(route(recipient, path + "/reject", 200).get("status").asString()).isEqualTo("REJECTED");
            assertThat(invite(recipient, 9).statusCode()).isEqualTo(201);
            assertThat(route(sender, path + "/accept", 200).get("status").asString()).isEqualTo("ACCEPTED");
            for (String token : java.util.List.of(sender, recipient)) {
                var accepted = route(token, "?status=ACCEPTED", 200).get("items");
                assertThat(accepted.size()).isOne();
                assertThat(accepted.get(0).get("id")).isEqualTo(sent.get("id"));
            }
        }

        String nextKey() { return java.util.UUID.randomUUID().toString(); }

        tools.jackson.databind.JsonNode read(String actor,String path) throws Exception {
            var response=call(path,null,actor,ORIGIN);
            assertThat(response.statusCode()).as(path+" "+response.body()).isEqualTo(200);
            return json.readTree(response.body());
        }

        String bill(String payer, String total, java.util.List<String> participants) throws Exception {
            String payload="""
                    {"description":"Meal","expenseDate":"2025-01-01","category":"FOOD","currency":"INR",
                    "totalPaise":"%s","splitType":"EQUAL","participantIds":%s}
                    """.formatted(total,json.writeValueAsString(participants));
            var response=expense(payer,nextKey(),payload);
            assertThat(response.statusCode()).isEqualTo(201);
            return json.readTree(response.body()).get("id").asString();
        }

        String decisionPath(String actor,String expense) throws Exception {
            var share=read(actor,"expenses/"+expense).get("shares").get(0);
            return "expenses/"+expense+"/shares/"+share.get("id").asString()+"/";
        }

        @Test
        void postingConsentRacesPrivacyAndSixPersonTotals() throws Exception {
            String payer=account(20), outsider=account(26);
            var ids=new java.util.ArrayList<String>();
            ids.add(read(payer,"users/me").get("id").asString());
            String[] peers=new String[5];
            String[] pairs=new String[5];
            for(int i=0;i<5;i++) {
                peers[i]=account(21+i);
                var invitation=json.readTree(invite(payer,21+i).body());
                pairs[i]=invitation.get("id").asString();
                ids.add(invitation.get("otherUser").get("id").asString());
                route(peers[i],"/"+pairs[i]+"/accept",200);
            }
            String lunch=bill(payer,"60000",ids);
            var pending=read(payer,"dashboard");
            assertThat(pending.get("netPaise").asString()).isEqualTo("0");
            assertThat(pending.get("pendingIncomingPaise").asString()).isEqualTo("50000");
            String pair="connections/"+pairs[0];
            assertThat(call(pair+"/balance",null,outsider,ORIGIN).statusCode()).isEqualTo(404);
            assertThat(call(pair+"/activity",null,outsider,ORIGIN).statusCode()).isEqualTo(404);
            assertThat(call("dashboard",null,null,ORIGIN).statusCode()).isEqualTo(401);
            String path=decisionPath(peers[0],lunch);
            assertThat(command(outsider,nextKey(),"",path+"approve").statusCode()).isEqualTo(404);
            assertThat(command(peers[1],nextKey(),"",path+"approve").statusCode()).isEqualTo(404);
            assertThat(command(payer,nextKey(),"",path+"approve").statusCode()).isEqualTo(403);
            assertThat(command(peers[0],nextKey(),"",path+"cancel").statusCode()).isEqualTo(403);
            assertThat(command(peers[0],null,"",path+"approve").statusCode()).isEqualTo(400);
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                for(int i=0;i<5;i++) {
                    String actor=peers[i], approve=decisionPath(actor,lunch)+"approve";
                    String key=nextKey(),otherKey=i==0?key:nextKey();
                    var a=pool.submit(()->command(actor,key,"",approve));
                    var b=pool.submit(()->command(actor,otherKey,"",approve));
                    var results=java.util.List.of(a.get().statusCode(),b.get().statusCode());
                    assertThat(results).as(approve+" "+a.get().body()).containsExactlyInAnyOrder(200,i==0?200:409);
                    if (i==0) assertThat(json.readTree(a.get().body())).isEqualTo(json.readTree(b.get().body()));
                    assertThat(read(actor,"dashboard").get("payablePaise").asString()).isEqualTo("10000");
                }
            }
            assertThat(read(payer,"dashboard").get("receivablePaise").asString()).isEqualTo("50000");
            assertThat(db.queryForObject("""
                    SELECT count(*) FROM ledger_entries l JOIN expense_shares s ON l.expense_share_id=s.id
                    WHERE s.expense_id=?
                    """,Integer.class,java.util.UUID.fromString(lunch))).isEqualTo(5);
            String dinner=bill(peers[0],"30000",ids.subList(0,2));
            assertThat(command(payer,nextKey(),"",decisionPath(payer,dinner)+"approve").statusCode()).isEqualTo(200);
            var dashboard=read(payer,"dashboard");
            assertThat(dashboard.get("receivablePaise").asString()).isEqualTo("40000");
            assertThat(dashboard.get("payablePaise").asString()).isEqualTo("5000");
            assertThat(dashboard.get("netPaise").asString()).isEqualTo("35000");
            assertThat(read(payer,pair+"/balance").get("balancePaise").asString()).isEqualTo("-5000");
            assertThat(read(peers[0],pair+"/balance").get("balancePaise").asString()).isEqualTo("5000");
            assertThat(read(peers[0],"activity").get("items").size()).isEqualTo(4);
            assertThat(read(outsider,"activity").get("items").size()).isZero();
            var page=read(payer,pair+"/activity?limit=1");
            assertThat(read(payer,pair+"/activity?cursor="+page.get("nextCursor").asString())
                    .get("items").size()).isEqualTo(3);
            String another=bill(payer,"200",ids.subList(0,2));
            String reject=decisionPath(peers[0],another)+"reject";
            String key=nextKey();
            assertThat(command(peers[0],key,"{\"reason\":\"Incorrect\"}",reject).statusCode()).isEqualTo(200);
            assertThat(command(peers[0],key,"{}",reject).statusCode()).isEqualTo(409);
            String last=bill(payer,"500",ids.subList(0,2));
            assertThat(command(payer,nextKey(),"",decisionPath(peers[0],last)+"cancel").statusCode()).isEqualTo(200);
            assertThat(read(payer,"dashboard").get("netPaise").asString()).isEqualTo("35000");
            assertThat(read(payer,"dashboard").get("pendingIncomingPaise").asString()).isEqualTo("0");
        }

        @Test
        void failedNotificationRollsBackApprovalAndReplayReservation() throws Exception {
            String payer=account(30), recipient=account(31);
            var invitation=json.readTree(invite(payer,31).body());
            route(recipient,"/"+invitation.get("id").asString()+"/accept",200);
            String peer=invitation.get("otherUser").get("id").asString();
            String expense=bill(payer,"123",java.util.List.of(peer));
            String path=decisionPath(recipient,expense)+"approve";
            String key=nextKey();
            // Inject a write failure for this one synthetic bill in the disposable test database.
            // The constraint cannot affect other fixtures or the real Flyway schema.
            var id=java.util.UUID.fromString(expense);
            db.execute("ALTER TABLE notifications ADD CONSTRAINT fail_fixture_approval CHECK " +
                    "(resource_id <> '"+id+"'::uuid OR event_type <> 'SHARE_APPROVED')");
            assertThat(command(recipient,key,"",path).statusCode()).isEqualTo(500);
            assertThat(read(recipient,"expenses/"+expense).get("shares").get(0).get("status").asString())
                    .isEqualTo("PENDING");
            assertThat(read(payer,"dashboard").get("netPaise").asString()).isEqualTo("0");
            assertThat(db.queryForObject("SELECT count(*) FROM audit_logs WHERE request_id=?",Integer.class,key)).isZero();
            assertThat(db.queryForObject("SELECT count(*) FROM idempotency_keys WHERE key=?",
                    Integer.class,java.util.UUID.fromString(key))).isZero();
            assertThat(db.queryForObject("""
                    SELECT count(*) FROM ledger_entries l JOIN expense_shares s ON s.id=l.expense_share_id
                    WHERE s.expense_id=?
                    """,Integer.class,id)).isZero();
        }

        @Test
        void mutualDisputeResolutionAndExactlyOneReversalAfterSettlement() throws Exception {
            String a=account(55),b=account(56),other=account(57);
            String pair=json.readTree(invite(a,56).body()).get("id").asString();
            route(b,"/"+pair+"/accept",200);
            String bill=bill(a,"1234",java.util.List.of(read(b,"users/me").get("id").asString()));
            String share=read(b,"expenses/"+bill).at("/shares/0/id").asString();
            String disputes="shares/"+share+"/disputes", corrections="shares/"+share+"/corrections";
            String reason="{\"reason\":\"Duplicate lunch\"}";
            assertThat(call(disputes,null,null,ORIGIN).statusCode()).isEqualTo(401);
            assertThat(command(a,nextKey(),reason,disputes).statusCode()).isEqualTo(409);
            assertThat(command(b,nextKey(),"",decisionPath(b,bill)+"approve").statusCode()).isEqualTo(200);
            assertThat(command(other,nextKey(),reason,corrections).statusCode()).isEqualTo(404);
            assertThat(command(a,nextKey(),"{}",disputes).statusCode()).isEqualTo(400);
            var opened=command(b,nextKey(),reason,disputes);
            assertThat(opened.statusCode()).isEqualTo(201);
            String d="disputes/"+json.readTree(opened.body()).get("id").asString()+"/";
            assertThat(read(b,"planning?month=2025-01").get("spent").asString()).isEqualTo("1234");
            assertThat(call(disputes,null,other,ORIGIN).statusCode()).isEqualTo(404);
            assertThat(command(a,nextKey(),reason,disputes).statusCode()).isEqualTo(409);
            assertThat(command(a,nextKey(),"",d+"request-dismissal").statusCode()).isEqualTo(200);
            assertThat(command(a,nextKey(),"",d+"accept-dismissal").statusCode()).isEqualTo(403);
            assertThat(command(b,nextKey(),"",d+"reject-dismissal").body()).contains("OPEN");
            assertThat(command(b,nextKey(),"",d+"request-dismissal").statusCode()).isEqualTo(200);
            assertThat(command(a,nextKey(),"",d+"accept-dismissal").body()).contains("DISMISSED");
            assertThat(read(a,"dashboard").get("netPaise").asString()).isEqualTo("1234");
            String sid=json.readTree(command(b,nextKey(),declaration(pair,"1234"),"settlements").body()).get("id").asString();
            assertThat(command(a,nextKey(),"{\"useWallet\":true}","settlements/"+sid+"/confirm").statusCode()).isEqualTo(200);
            var cash=read(a,"wallet/transactions");
            assertThat(command(b,nextKey(),reason,disputes).statusCode()).isEqualTo(201);
            route(a,"/"+pair+"/remove",409);
            for(String action:java.util.List.of("reject","cancel","approve")) {
                var created=command(a,nextKey(),reason,corrections);
                assertThat(created.statusCode()).isEqualTo(201);
                String path="corrections/"+json.readTree(created.body()).get("id").asString()+"/"+action;
                assertThat(command(a,nextKey(),reason,corrections).statusCode()).isEqualTo(409);
                assertThat(command(other,nextKey(),"",path).statusCode()).isEqualTo(404);
                boolean cancel=action.equals("cancel");
                assertThat(command(cancel?b:a,nextKey(),"",path).statusCode()).isEqualTo(403);
                if (!action.equals("approve")) {
                    assertThat(command(cancel?a:b,nextKey(),"",path).statusCode()).isEqualTo(200);
                    assertThat(read(a,disputes).at("/0/status").asString()).isEqualTo("OPEN");
                    continue;
                }
                String key=nextKey();
                try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                    var first=pool.submit(()->command(b,key,"",path));
                    var second=pool.submit(()->command(b,key,"",path));
                    assertThat(first.get().statusCode()).isEqualTo(200);
                    assertThat(json.readTree(first.get().body())).isEqualTo(json.readTree(second.get().body()));
                }
                assertThat(command(b,nextKey(),"",path).statusCode()).isEqualTo(409);
            }
            assertThat(read(a,disputes).at("/0/status").asString()).isEqualTo("REVERSED");
            assertThat(read(b,corrections).size()).isEqualTo(3);
            assertThat(read(a,"dashboard").get("netPaise").asString()).isEqualTo("-1234");
            assertThat(read(b,"dashboard").get("netPaise").asString()).isEqualTo("1234");
            assertThat(read(a,"wallet/transactions")).isEqualTo(cash);
            assertThat(read(b,"wallet/transactions").get("items").size()).isZero();
            assertThat(read(b,"planning?month=2025-01").get("spent").asString()).isEqualTo("0");
            assertThat(read(a,"activity?type=CORRECTION_APPROVED").get("items").size()).isOne();
            assertThat(read(other,"activity").get("items").size()).isZero();
            assertThat(read(a,"settlements/"+sid).get("status").asString()).isEqualTo("CONFIRMED");
        }

        @Test
        void failedCorrectionRollsBackAndPendingCorrectionBlocksRemoval() throws Exception {
            String a=account(58),b=account(59);
            String pair=json.readTree(invite(a,59).body()).get("id").asString();
            route(b,"/"+pair+"/accept",200);
            String bill=bill(a,"800",java.util.List.of(read(b,"users/me").get("id").asString()));
            String share=read(b,"expenses/"+bill).at("/shares/0/id").asString();
            assertThat(command(b,nextKey(),"",decisionPath(b,bill)+"approve").statusCode()).isEqualTo(200);
            approveBill(b,a,"800");
            String path="shares/"+share+"/corrections";
            var request=command(b,nextKey(),"{\"reason\":\"Wrong receipt\"}",path);
            var id=java.util.UUID.fromString(json.readTree(request.body()).get("id").asString());
            route(b,"/"+pair+"/remove",409);
            // Only the synthetic request in the disposable PostgreSQL test database is affected.
            db.execute("ALTER TABLE notifications ADD CONSTRAINT fail_fixture_correction CHECK " +
                    "(resource_id <> '"+id+"'::uuid OR event_type <> 'CORRECTION_APPROVED')");
            String key=nextKey();
            assertThat(command(a,key,"","corrections/"+id+"/approve").statusCode()).isEqualTo(500);
            assertThat(read(a,path).at("/0/status").asString()).isEqualTo("PENDING");
            assertThat(read(b,"expenses/"+bill).at("/shares/0/status").asString()).isEqualTo("APPROVED");
            assertThat(read(a,"dashboard").get("netPaise").asString()).isEqualTo("0");
            assertThat(db.queryForObject("SELECT count(*) FROM audit_logs WHERE request_id=?",Integer.class,key)).isZero();
            assertThat(db.queryForObject("SELECT count(*) FROM idempotency_keys WHERE key=?",
                    Integer.class,java.util.UUID.fromString(key))).isZero();
            assertThat(command(b,nextKey(),"","corrections/"+id+"/cancel").statusCode()).isEqualTo(200);
            route(a,"/"+pair+"/remove",200);
            assertThat(read(a,path).at("/0/status").asString()).isEqualTo("CANCELLED");
        }

        String funds(String kind,String amount) {
            return "{\"kind\":\""+kind+"\",\"currency\":\"INR\",\"amountPaise\":\""+amount+"\"}";
        }

        long budgetAlerts(String token) throws Exception {
            long count=0;
            for(var item:read(token,"notifications").get("items"))
                if("BUDGET_LIMIT".equals(item.get("eventType").asString())) count++;
            return count;
        }

        @Test
        void budgetCountsOnlyRecognizedPersonalShares() throws Exception {
            String a=account(9930),b=account(9931),tx="wallet/transactions";
            String pair=json.readTree(invite(a,9931).body()).get("id").asString();
            route(b,"/"+pair+"/accept",200);
            String payer=read(a,"users/me").get("id").asString(),peer=read(b,"users/me").get("id").asString();
            var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
            String limit="""
                    {"action":"LIMIT","category":"ENTERTAINMENT","amount":"50000","month":"%s"}
                    """.formatted(java.time.YearMonth.from(today));
            for(String user:java.util.List.of(a,b))
                assertThat(command(user,nextKey(),funds("OPENING","500000"),tx).statusCode()).isEqualTo(201);
            assertThat(command(a,nextKey(),limit,"planning").statusCode()).isEqualTo(200);
            assertThat(command(a,nextKey(),limit.replace("ENTERTAINMENT","TOTAL").replace("50000","100000"),"planning").statusCode()).isEqualTo(200);
            assertThat(command(b,nextKey(),limit.replace("50000","20000"),"planning").statusCode()).isEqualTo(200);
            assertThat(command(a,nextKey(),funds("PERSONAL_EXPENSE","50000"),tx).statusCode()).isEqualTo(201);
            assertThat(read(a,"planning").get("spent").asString()).isEqualTo("50000");
            String movie="""
                    {"description":"Tickets","category":"ENTERTAINMENT","expenseDate":"%s","currency":"INR",
                     "totalPaise":"100000","useWallet":true,"splitType":"EXACT",
                     "shares":[{"userId":"%s","amountPaise":"40000"},{"userId":"%s","amountPaise":"60000"}]}
                    """.formatted(today,payer,peer);
            String first=json.readTree(expense(a,nextKey(),movie).body()).get("id").asString();
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("350000");
            var report=read(a,"planning");
            assertThat(report.at("/categories/ENTERTAINMENT").asString()).isEqualTo("40000");
            assertThat(report.get("spent").asString()).isEqualTo("90000");
            assertThat(report.get("remaining").asString()).isEqualTo("10000");
            assertThat(budgetAlerts(a)).isZero();
            assertThat(read(b,"planning").get("spent").asString()).isEqualTo("0");
            String otherOnly="""
                    {"description":"Ticket","category":"ENTERTAINMENT","expenseDate":"%s","currency":"INR",
                     "totalPaise":"20000","useWallet":true,"splitType":"EQUAL","participantIds":["%s"]}
                    """.formatted(today,peer);
            String second=json.readTree(expense(a,nextKey(),otherOnly).body()).get("id").asString();
            assertThat(read(a,"planning").get("spent").asString()).isEqualTo("90000");
            assertThat(command(b,nextKey(),"",decisionPath(b,second)+"approve").statusCode()).isEqualTo(200);
            assertThat(read(b,"planning").at("/categories/ENTERTAINMENT").asString()).isEqualTo("20000");
            assertThat(budgetAlerts(b)).isOne();
            assertThat(command(b,nextKey(),"",decisionPath(b,first)+"approve").statusCode()).isEqualTo(200);
            assertThat(budgetAlerts(b)).isOne();
            for(String amount:java.util.List.of("30000","50000")) {
                var request=command(b,nextKey(),declaration(pair,amount).replace("false","true"),"settlements");
                String path="settlements/"+json.readTree(request.body()).get("id").asString()+"/confirm";
                assertThat(read(b,"planning").get("spent").asString()).isEqualTo("80000");
                assertThat(command(a,nextKey(),"",path).statusCode()).isEqualTo(200);
                assertThat(read(a,"planning").get("income").asString()).isEqualTo("0");
                assertThat(read(a,"planning").get("spent").asString()).isEqualTo("90000");
                assertThat(read(b,"planning").get("spent").asString()).isEqualTo("80000");
            }
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("410000");
            assertThat(read(b,"wallet").get("balancePaise").asString()).isEqualTo("420000");
            assertThat(read(a,"dashboard").get("netPaise").asString()).isEqualTo("0");
            assertThat(budgetAlerts(a)).isZero();
            for (String decision:java.util.List.of("cancel","reject")) {
                String id=json.readTree(expense(a,nextKey(),otherOnly.replace("true","false")).body()).get("id").asString();
                assertThat(command(decision.equals("cancel")?a:b,nextKey(),"",decisionPath(b,id)+decision).statusCode()).isEqualTo(200);
                assertThat(read(b,"planning").get("spent").asString()).isEqualTo("80000");
                assertThat(read(a,"planning").get("spent").asString()).isEqualTo("90000");
            }
            String outside=json.readTree(expense(a,nextKey(),movie.replace("true","false")).body()).get("id").asString();
            assertThat(read(a,"planning").at("/categories/ENTERTAINMENT").asString()).isEqualTo("80000");
            assertThat(budgetAlerts(a)).isEqualTo(2);
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("410000");
            assertThat(command(a,nextKey(),"",decisionPath(b,outside)+"cancel").statusCode()).isEqualTo(200);
        }

        @Test
        void privateCashAndSharedDebtRemainIndependent() throws Exception {
            String payer=account(50),friend=account(51),other=account(52),tx="wallet/transactions";
            String pair=json.readTree(invite(payer,51).body()).get("id").asString();
            route(friend,"/"+pair+"/accept",200);
            assertThat(call("wallet",null,null,ORIGIN).statusCode()).isEqualTo(401);
            String opening=funds("OPENING","500000"),key=nextKey();
            var first=command(payer,key,opening,tx);
            assertThat(first.statusCode()).isEqualTo(201);
            assertThat(json.readTree(command(payer,key,opening,tx).body())).isEqualTo(json.readTree(first.body()));
            assertThat(command(payer,nextKey(),opening,tx).statusCode()).isEqualTo(409);
            assertThat(command(payer,key,funds("CASH_IN","5"),tx).statusCode()).isEqualTo(409);
            for(String bad:java.util.List.of(funds("CASH_IN","0"),funds("CASH_IN","1.2"),
                    funds("SETTLEMENT_RECEIVED","1"),opening.replace("{","{\"walletId\":1,")))
                assertThat(command(friend,nextKey(),bad,tx).statusCode()).isEqualTo(400);
            String lunch="""
                    {"description":"Lunch","expenseDate":"2025-01-01","category":"FOOD","currency":"INR",
                    "totalPaise":"60000","splitType":"EQUAL","participantIds":["%s","%s"],"useWallet":true}
                    """.formatted(read(payer,"users/me").get("id").asString(),read(friend,"users/me").get("id").asString());
            assertThat(expense(friend,nextKey(),lunch).statusCode()).isEqualTo(409);
            assertThat(read(friend,"expenses").get("items").size()).isZero();
            key=nextKey();
            var bill=expense(payer,key,lunch);
            assertThat(bill.statusCode()).isEqualTo(201);
            assertThat(json.readTree(expense(payer,key,lunch).body())).isEqualTo(json.readTree(bill.body()));
            assertThat(expense(payer,key,lunch.replace("true","false")).statusCode()).isEqualTo(409);
            var dashboard=read(payer,"dashboard");
            assertThat(dashboard.at("/wallet/balancePaise").asString()).isEqualTo("440000");
            assertThat(dashboard.get("netPaise").asString()).isEqualTo("0");
            assertThat(read(friend,tx).get("items").size()).isZero();
            String id=json.readTree(bill.body()).get("id").asString();
            assertThat(command(friend,nextKey(),"",decisionPath(friend,id)+"approve").statusCode()).isEqualTo(200);
            assertThat(read(payer,"dashboard").get("netPaise").asString()).isEqualTo("30000");
            assertThat(read(friend,"dashboard").get("netPaise").asString()).isEqualTo("-30000");
            assertThat(command(friend,nextKey(),funds("CASH_IN","30000"),tx).statusCode()).isEqualTo(201);
            String payment=declaration(pair,"30000").replace("false","true");
            var paid=command(friend,nextKey(),payment,"settlements");
            assertThat(paid.statusCode()).isEqualTo(201);
            String sid=json.readTree(paid.body()).get("id").asString(),link="{\"settlementId\":\""+sid+"\"}";
            assertThat(command(payer,nextKey(),link,tx).statusCode()).isEqualTo(409);
            assertThat(read(friend,"wallet").get("balancePaise").asString()).isEqualTo("0");
            assertThat(command(payer,nextKey(),"{\"useWallet\":true}","settlements/"+sid+"/confirm").statusCode()).isEqualTo(200);
            for(String actor:java.util.List.of(friend,payer))
                assertThat(command(actor,nextKey(),link,tx).statusCode()).isEqualTo(409);
            assertThat(command(other,nextKey(),link,tx).statusCode()).isEqualTo(404);
            assertThat(read(other,tx+"?settlementId="+sid).get("items").size()).isZero();
            assertThat(read(payer,"wallet").get("balancePaise").asString()).isEqualTo("470000");
            assertThat(command(payer,nextKey(),funds("PERSONAL_EXPENSE","1"),tx).statusCode()).isEqualTo(201);
            assertThat(read(payer,"dashboard").get("netPaise").asString()).isEqualTo("0");
            var page=read(payer,tx+"?limit=2");
            assertThat(page.at("/items/0/kind").asString()).isEqualTo("PERSONAL_EXPENSE");
            assertThat(read(payer,tx+"?cursor="+page.get("nextCursor").asString()).get("items").size()).isEqualTo(2);
        }

        @Test
        void concurrentWithdrawalsAndDelayedSettlementImport() throws Exception {
            String a=account(53),b=account(54),tx="wallet/transactions";
            String pair=json.readTree(invite(a,54).body()).get("id").asString();
            route(b,"/"+pair+"/accept",200);
            approveBill(a,b,"200");
            String id=json.readTree(command(b,nextKey(),declaration(pair,"200"),"settlements").body()).get("id").asString();
            assertThat(command(a,nextKey(),"{\"useWallet\":false}","settlements/"+id+"/confirm").statusCode()).isEqualTo(200);
            assertThat(read(a,tx).get("items").size()).isZero();
            assertThat(command(a,nextKey(),"{\"settlementId\":\""+id+"\"}",tx).statusCode()).isEqualTo(201);
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                java.util.concurrent.Callable<Integer> withdraw=()->command(a,nextKey(),funds("CASH_OUT","150"),tx).statusCode();
                var one=pool.submit(withdraw);
                var two=pool.submit(withdraw);
                assertThat(java.util.List.of(one.get(),two.get())).containsExactlyInAnyOrder(201,409);
            }
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("50");
        }

        int markRead(String actor,String id) throws Exception {
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/notifications/"+id+"/read"))
                    .header("Origin",ORIGIN).header("X-BalanceHub","1").header("Authorization",actor)
                    .method("PATCH",HttpRequest.BodyPublishers.noBody()).build();
            return HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofString()).statusCode();
        }

        @Test
        void activityEmailsFollowCommittedRecipients(@Autowired JdbcTemplate runtime,
                @Autowired org.springframework.transaction.support.TransactionTemplate tx) throws Exception {
            String a=account(9980),b=account(9981),prefs="notifications/email-preferences";
            String yes="{\"enabled\":true}",no="{\"enabled\":false}";
            String alice="pair9980@example.test",bob="pair9981@example.test";
            db.update("UPDATE users SET email_verified_at=now() WHERE email IN (?,?)",alice,bob);
            assertThat(call(prefs,null,null,ORIGIN).statusCode()).isEqualTo(401);
            assertThat(call(prefs,"{\"enabled\":true,\"recipient\":\"outside@example.test\"}",a,ORIGIN).statusCode()).isEqualTo(400);
            assertThat(call(prefs,yes,a,ORIGIN).statusCode()).isEqualTo(200);
            assertThat(read(b,prefs).get("enabled").asBoolean()).isFalse();
            assertThat(call(prefs,yes,b,ORIGIN).statusCode()).isEqualTo(200);
            var sent=new java.util.concurrent.CopyOnWriteArrayList<String>();
            var worker=new com.balancehub.notification.ActivityEmail(runtime,(to,subject,body,key)->{
                assertThat(body).doesNotContain("Meal","Test note","20000","UPI","@example.test");
                sent.add(to+" "+body);
            });
            tx.executeWithoutResult(status->{
                runtime.update("""
                    INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
                    SELECT gen_random_uuid(),id,'rollback','BUDGET_LIMIT','BUDGET',id,'Private' FROM users WHERE email=?
                    """,alice);
                java.util.concurrent.CompletableFuture.runAsync(worker::drain).join();
                status.setRollbackOnly();
            });
            worker.drain();
            assertThat(sent).isEmpty();
            String pair=json.readTree(invite(a,9981).body()).get("id").asString();
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
                var first=pool.submit(worker::drain);
                var second=pool.submit(worker::drain);
                first.get(); second.get();
            }
            assertThat(sent).hasSize(1);
            assertThat(sent.getFirst()).startsWith(bob).contains("connection request");
            route(b,"/"+pair+"/accept",200);
            var expense=bill(a,"50000",java.util.List.of(read(b,"users/me").get("id").asString()));
            worker.drain();
            assertThat(sent.getLast()).startsWith(bob).contains("shared expense");
            assertThat(command(b,nextKey(),"",decisionPath(b,expense)+"approve").statusCode()).isEqualTo(200);
            worker.drain();
            assertThat(sent.getLast()).startsWith(alice).contains("share was approved");
            String key=nextKey();
            var payment=command(b,key,declaration(pair,"20000"),"settlements");
            assertThat(payment.statusCode()).isEqualTo(201);
            assertThat(command(b,key,declaration(pair,"20000"),"settlements").statusCode()).isEqualTo(201);
            String id=json.readTree(payment.body()).get("id").asString();
            new com.balancehub.notification.ActivityEmail(runtime,(t,s,m,k)->{throw new IllegalStateException();}).drain();
            assertThat(db.queryForObject("SELECT email_status FROM notifications WHERE resource_id=?::uuid AND event_type='SETTLEMENT_REQUESTED'",String.class,id)).isEqualTo("QUEUED");
            assertThat(read(a,"dashboard").get("receivablePaise").asString()).isEqualTo("50000");
            db.update("UPDATE notifications SET email_due_at=now() WHERE resource_id=?::uuid",id);
            worker.drain();
            assertThat(sent.getLast()).startsWith(alice).contains("settlement record is ready");
            for(int i=0;i<2;i++) assertThat(command(b,nextKey(),"{\"action\":\"REMIND\",\"id\":\""+id+"\"}","planning").statusCode()).isEqualTo(200);
            worker.drain();
            assertThat(sent.getLast()).startsWith(alice).contains("still needs");
            assertThat(command(a,nextKey(),"","settlements/"+id+"/confirm").statusCode()).isEqualTo(200);
            worker.drain();
            assertThat(sent.getLast()).startsWith(bob).contains("record was confirmed");
            assertThat(sent).hasSize(6);
            String limit="{\"action\":\"LIMIT\",\"category\":\"TOTAL\",\"amount\":\"100\",\"month\":\""+
                java.time.YearMonth.now(java.time.ZoneId.of("Asia/Kolkata"))+"\"}";
            assertThat(command(a,nextKey(),limit,"planning").statusCode()).isEqualTo(200);
            assertThat(command(a,nextKey(),funds("PERSONAL_EXPENSE","500"),"wallet/transactions").statusCode()).isEqualTo(201);
            worker.drain();
            assertThat(sent.getLast()).startsWith(alice).contains("budget limit");
            assertThat(call(prefs,no,b,ORIGIN).statusCode()).isEqualTo(200);
            bill(a,"50000",java.util.List.of(read(b,"users/me").get("id").asString()));
            worker.drain();
            assertThat(call(prefs,yes,b,ORIGIN).statusCode()).isEqualTo(200);
            worker.drain();
            assertThat(sent).hasSize(7);
        }

        @Test
        void paymentInboxCashAndDebtSynchronizeAcrossParticipants() throws Exception {
            String a=account(60),b=account(61),outsider=account(62);
            String count="notifications/unread-count",inbox="notifications",tx="wallet/transactions";
            assertThat(call(inbox,null,null,ORIGIN).statusCode()).isEqualTo(401);
            String pair=json.readTree(invite(a,61).body()).get("id").asString();
            assertThat(read(b,inbox).at("/items/0/eventType").asString()).isEqualTo("CONNECTION_REQUESTED");
            route(b,"/"+pair+"/accept",200);
            approveBill(b,a,"50000");
            assertThat(command(a,nextKey(),funds("OPENING","100000"),tx).statusCode()).isEqualTo(201);
            assertThat(command(b,nextKey(),"",inbox+"/read-all").statusCode()).isEqualTo(204);
            var before=read(b,count);
            assertThat(before.get("count").asInt()).isZero();
            String payment=declaration(pair,"20000").replace(",\"useWallet\":false","");
            String key=nextKey(),pending="settlements?status=PENDING&incomingOnly=true";
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var one=pool.submit(()->command(a,key,payment,"settlements"));
                var two=pool.submit(()->command(a,key,payment,"settlements"));
                assertThat(one.get().statusCode()).isEqualTo(201);
                assertThat(json.readTree(one.get().body())).isEqualTo(json.readTree(two.get().body()));
            }
            assertThat(read(b,count).get("revision")).isNotEqualTo(before.get("revision"));
            assertThat(read(b,count).get("count").asInt()).isOne();
            assertThat(read(a,pending).get("items").size()).isZero();
            assertThat(read(b,pending).get("items").size()).isOne();
            var n=read(b,inbox+"?unreadOnly=true").at("/items/0");
            assertThat(n.get("eventType").asString()).isEqualTo("SETTLEMENT_REQUESTED");
            String id=n.get("id").asString(),path="settlements/"+n.get("resourceId").asString();
            assertThat(markRead(a,id)).isEqualTo(404);
            assertThat(markRead(b,id)).isEqualTo(204);
            assertThat(markRead(b,id)).isEqualTo(204);
            assertThat(read(b,count).get("count").asInt()).isZero();
            var cursor=read(b,inbox+"?limit=1").get("nextCursor").asString();
            assertThat(read(b,inbox+"?cursor="+cursor).at("/items/0/id").asString()).isNotEqualTo(id);
            assertThat(read(outsider,inbox).get("items").size()).isZero();
            assertThat(read(a,"dashboard").get("payablePaise").asString()).isEqualTo("50000");
            assertThat(read(b,"dashboard").get("receivablePaise").asString()).isEqualTo("50000");
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("80000");
            assertThat(read(b,"wallet").get("balancePaise").asString()).isEqualTo("0");
            assertThat(command(a,nextKey(),"",path+"/reject").statusCode()).isEqualTo(403);
            assertThat(command(outsider,nextKey(),"",path+"/confirm").statusCode()).isEqualTo(404);
            String confirm=nextKey();
            for(int i=0;i<2;i++) assertThat(command(b,confirm,"",path+"/confirm").statusCode()).isEqualTo(200);
            assertThat(read(a,"dashboard").get("payablePaise").asString()).isEqualTo("30000");
            assertThat(read(b,"dashboard").get("receivablePaise").asString()).isEqualTo("30000");
            assertThat(read(a,inbox).at("/items/0/eventType").asString()).isEqualTo("SETTLEMENT_CONFIRMED");
            assertThat(read(b,pending).get("items").size()).isZero();
            for(String action:java.util.List.of("reject","cancel")) {
                String next=json.readTree(command(a,nextKey(),payment,"settlements").body()).get("id").asString();
                String route="settlements/"+next;
                assertThat(command(action.equals("reject")?b:a,nextKey(),"",route+"/"+action).statusCode()).isEqualTo(200);
                assertThat(read(b,route).get("status").asString()).isEqualTo(action.equals("reject")?"REJECTED":"CANCELLED");
            }
            assertThat(read(a,"wallet").get("balancePaise").asString()).isEqualTo("40000");
            assertThat(read(b,"wallet").get("balancePaise").asString()).isEqualTo("20000");
            assertThat(read(a,"dashboard").get("netPaise").asString()).isEqualTo("-30000");
            assertThat(read(b,"dashboard").get("netPaise").asString()).isEqualTo("30000");
        }

        String declaration(String pair,String amount) {
            return """
                    {"connectionId":"%s","amountPaise":"%s","currency":"INR","method":"UPI","note":"Test note","useWallet":false}
                    """.formatted(pair,amount);
        }

        void approveBill(String payer,String debtor,String amount) throws Exception {
            String peer=read(debtor,"users/me").get("id").asString();
            var id=bill(payer,amount,java.util.List.of(peer));
            var approved=command(debtor,nextKey(),"",decisionPath(debtor,id)+"approve");
            assertThat(approved.statusCode()).isEqualTo(200);
        }

        @Test
        void settlementConsentReservationsAndExactPosting() throws Exception {
            String sender=account(40),receiver=account(41),outsider=account(42);
            String pair=json.readTree(invite(sender,41).body()).get("id").asString();
            String balance="connections/"+pair+"/balance";
            String payload=declaration(pair,"5000");
            route(receiver,"/"+pair+"/accept",200);
            assertThat(call("settlements",null,null,ORIGIN).statusCode()).isEqualTo(401);
            assertThat(command(sender,nextKey(),payload,"settlements").statusCode()).isEqualTo(409);
            approveBill(receiver,sender,"5000");
            for(String invalid:new String[]{declaration(pair,"0"),declaration(pair,"100000001"),
                    declaration(pair,"2.50"),payload.replace("\"5000\"","5000"),payload.replace("INR","USD"),
                    payload.replace("UPI","UNKNOWN"),payload.replace("{","{\"receiverId\":\"invalid\",")})
                assertThat(command(sender,nextKey(),invalid,"settlements").statusCode()).isEqualTo(400);
            assertThat(command(sender,null,payload,"settlements").statusCode()).isEqualTo(400);
            assertThat(command(receiver,nextKey(),payload,"settlements").statusCode()).isEqualTo(409);
            assertThat(command(outsider,nextKey(),payload,"settlements").statusCode()).isEqualTo(404);
            String key=nextKey();
            var created=command(sender,key,payload,"settlements");
            assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
            var payment=json.readTree(created.body());
            String id=payment.get("id").asString(),path="settlements/"+id;
            assertThat(payment.get("receiver").get("id")).isEqualTo(read(receiver,"users/me").get("id"));
            assertThat(command(sender,key,declaration(pair,"100"),"settlements").body()).contains("IDEMPOTENCY_CONFLICT");
            assertThat(read(sender,balance).get("balancePaise").asString()).isEqualTo("-5000");
            assertThat(read(receiver,"dashboard").get("pendingSettlementCount").asInt()).isOne();
            assertThat(call(path,null,outsider,ORIGIN).statusCode()).isEqualTo(404);
            assertThat(read(outsider,"settlements?connectionId="+pair).get("items").size()).isZero();
            assertThat(command(outsider,nextKey(),"",path+"/confirm").statusCode()).isEqualTo(404);
            assertThat(command(sender,nextKey(),"",path+"/confirm").statusCode()).isEqualTo(403);
            assertThat(command(sender,nextKey(),"",path+"/reject").statusCode()).isEqualTo(403);
            assertThat(command(receiver,nextKey(),"",path+"/cancel").statusCode()).isEqualTo(403);
            String confirm=nextKey();
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var first=pool.submit(()->command(receiver,confirm,"",path+"/confirm"));
                var second=pool.submit(()->command(receiver,confirm,"",path+"/confirm"));
                assertThat(first.get().statusCode()).isEqualTo(200);
                assertThat(json.readTree(second.get().body())).isEqualTo(json.readTree(first.get().body()));
            }
            assertThat(command(receiver,nextKey(),"",path+"/confirm").statusCode()).isEqualTo(409);
            assertThat(json.readTree(command(sender,key,payload,"settlements").body())).isEqualTo(payment);
            assertThat(read(receiver,path).get("status").asString()).isEqualTo("CONFIRMED");
            assertThat(db.queryForObject("SELECT count(*) FROM ledger_entries WHERE settlement_id=?",
                    Integer.class,java.util.UUID.fromString(id))).isOne();
            for(String token:new String[]{sender,receiver}) {
                assertThat(read(token,balance).get("balancePaise").asString()).isEqualTo("0");
                assertThat(read(token,"dashboard").get("pendingSettlementCount").asInt()).isZero();
                var history=read(token,"activity?type=SETTLEMENT_CONFIRMED").get("items");
                assertThat(history.size()).isOne();
                assertThat(history.get(0).get("resourceId").asString()).isEqualTo(id);
                assertThat(history.toString()).doesNotContain("Test note");
            }
            route(sender,"/"+pair+"/remove",200);
            assertThat(read(receiver,path).get("amountPaise").asString()).isEqualTo("5000");
        }

        @Test
        void concurrentDeclarationsAndChangedDebt() throws Exception {
            String sender=account(43),receiver=account(44);
            String pair=json.readTree(invite(sender,44).body()).get("id").asString();
            route(receiver,"/"+pair+"/accept",200);
            approveBill(receiver,sender,"10000");
            String payload=declaration(pair,"6000");
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var first=pool.submit(()->command(sender,nextKey(),payload,"settlements"));
                var second=pool.submit(()->command(sender,nextKey(),payload,"settlements"));
                assertThat(java.util.List.of(first.get().statusCode(),second.get().statusCode()))
                        .containsExactlyInAnyOrder(201,409);
            }
            var another=command(sender,nextKey(),declaration(pair,"4000"),"settlements");
            assertThat(another.statusCode()).isEqualTo(201);
            var page=read(sender,"settlements?status=PENDING&limit=1&connectionId="+pair);
            var next=read(sender,"settlements?cursor="+page.get("nextCursor").asString());
            String path="settlements/"+next.get("items").get(0).get("id").asString();
            String smaller="settlements/"+json.readTree(another.body()).get("id").asString();
            assertThat(command(sender,nextKey(),"",smaller+"/cancel").statusCode()).isEqualTo(200);
            approveBill(sender,receiver,"5000");
            assertThat(command(receiver,nextKey(),"",path+"/confirm").body()).contains("SETTLEMENT_BALANCE_CHANGED");
            approveBill(sender,receiver,"6000");
            var changed=command(receiver,nextKey(),"",path+"/confirm");
            assertThat(changed.statusCode()).isEqualTo(409);
            assertThat(changed.body()).contains("SETTLEMENT_BALANCE_CHANGED");
            assertThat(read(sender,path).get("status").asString()).isEqualTo("PENDING");
            assertThat(command(receiver,nextKey(),"{\"reason\":\"Not received\"}",path+"/reject").statusCode())
                    .isEqualTo(200);
            assertThat(read(sender,"dashboard").get("netPaise").asString()).isEqualTo("1000");
            assertThat(db.queryForObject("SELECT count(*) FROM ledger_entries WHERE pair_id=? AND entry_type='SETTLEMENT'",
                    Integer.class,java.util.UUID.fromString(pair))).isZero();
        }

        @Test
        void failedSettlementNotificationRollsBackConfirmation() throws Exception {
            String sender=account(45),receiver=account(46);
            String pair=json.readTree(invite(sender,46).body()).get("id").asString();
            route(receiver,"/"+pair+"/accept",200);
            approveBill(receiver,sender,"1234");
            String created=command(sender,nextKey(),declaration(pair,"234"),"settlements").body();
            var id=java.util.UUID.fromString(json.readTree(created).get("id").asString());
            // Disposable PostgreSQL only. Target this fixture, leaving other notifications unaffected.
            db.execute("ALTER TABLE notifications ADD CONSTRAINT fail_fixture_settlement CHECK " +
                    "(resource_id <> '"+id+"'::uuid OR event_type <> 'SETTLEMENT_CONFIRMED')");
            String key=nextKey();
            var response=command(receiver,key,"{\"useWallet\":true}","settlements/"+id+"/confirm");
            assertThat(read(receiver,"wallet/transactions").get("items").size()).isZero();
            assertThat(response.statusCode()).isEqualTo(500);
            assertThat(read(receiver,"settlements/"+id).get("status").asString()).isEqualTo("PENDING");
            assertThat(read(sender,"dashboard").get("netPaise").asString()).isEqualTo("-1234");
            assertThat(read(sender,"dashboard").get("pendingSettlementCount").asInt()).isOne();
            assertThat(db.queryForObject("SELECT count(*) FROM ledger_entries WHERE settlement_id=?",
                    Integer.class,id)).isZero();
            assertThat(db.queryForObject("SELECT count(*) FROM audit_logs WHERE request_id=?",Integer.class,key)).isZero();
            assertThat(db.queryForObject("SELECT count(*) FROM idempotency_keys WHERE key=?",
                    Integer.class,java.util.UUID.fromString(key))).isZero();
            assertThat(command(sender,nextKey(),"","settlements/"+id+"/cancel").statusCode()).isEqualTo(200);
            var partial=command(sender,nextKey(),declaration(pair,"234"),"settlements");
            String confirm="settlements/"+json.readTree(partial.body()).get("id").asString()+"/confirm";
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var a=pool.submit(()->command(receiver,nextKey(),"",confirm));
                var b=pool.submit(()->command(receiver,nextKey(),"",confirm));
                assertThat(java.util.List.of(a.get().statusCode(),b.get().statusCode())).containsExactlyInAnyOrder(200,409);
            }
            assertThat(read(sender,"dashboard").get("netPaise").asString()).isEqualTo("-1000");
            assertThat(read(receiver,"dashboard").get("netPaise").asString()).isEqualTo("1000");
        }

        HttpResponse<String> expense(String token, String key, String payload) throws Exception {
            return command(token,key,payload,"expenses");
        }

        HttpResponse<String> command(String token, String key, String payload,String path) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path))
                    .header("Content-Type","application/json").header("Origin",ORIGIN)
                    .header("X-BalanceHub","1").header("Authorization",token);
            if (key!=null) request.header("Idempotency-Key",key);
            return HttpClient.newHttpClient().send(request.POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build(),HttpResponse.BodyHandlers.ofString());
        }

        @Test
        void expenseCreationIsPrivateAtomicAndIdempotent() throws Exception {
            String payer=account(11), one=account(12), two=account(13), outsider=account(14);
            String first=json.readTree(invite(payer,12).body()).get("id").asString();
            String second=json.readTree(invite(payer,13).body()).get("id").asString();
            route(one,"/"+first+"/accept",200);
            String self=json.readTree(call("users/me",null,payer,ORIGIN).body()).get("id").asString();
            String a=json.readTree(call("users/me",null,one,ORIGIN).body()).get("id").asString();
            String b=json.readTree(call("users/me",null,two,ORIGIN).body()).get("id").asString();
            String payload="""
                    {"description":"Dinner","expenseDate":"2025-01-01","category":"FOOD","currency":"INR",
                     "totalPaise":"10001","splitType":"EQUAL","participantIds":["%s","%s","%s"]}
                    """.formatted(a,self,b);
            String key=java.util.UUID.randomUUID().toString();
            assertThat(expense(payer,null,payload).statusCode()).isEqualTo(400);
            for (String bad : new String[]{payload.replace("10001","2"),payload.replace("10001","100000001"),
                    payload.replace("10001","-1"),payload.replace("\"10001\"","10001"),payload.replace(a,b),
                    payload.replace("2025","2999"),payload.replace("INR","USD")})
                assertThat(expense(payer,key,bad).statusCode()).isEqualTo(400);
            assertThat(expense(payer,key,payload).statusCode()).isEqualTo(403);
            assertThat(db.queryForObject("select count(*) from idempotency_keys where key=?",
                    Integer.class,java.util.UUID.fromString(key))).isZero();
            route(two,"/"+second+"/accept",200);
            String id;
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var left=pool.submit(()->expense(payer,key,payload));
                var right=pool.submit(()->expense(payer,key,payload));
                var response=left.get();
                assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
                var body=json.readTree(response.body());
                assertThat(right.get().statusCode()).isEqualTo(201);
                assertThat(json.readTree(right.get().body())).isEqualTo(body);
                id=body.get("id").asString();
                assertThat(body.get("totalPaise").asString()).isEqualTo("10001");
                var shares=body.get("shares");
                assertThat(shares.size()).isEqualTo(3);
                for(int i=0;i<3;i++){
                    var share=shares.get(i);
                    assertThat(share.get("amountPaise").asString()).isEqualTo(i<2?"3334":"3333");
                    boolean own=share.get("user").get("id").asString().equals(self);
                    assertThat(share.get("status").asString()).isEqualTo(own?"SELF":"PENDING");
                }
            }
            assertThat(expense(payer,key,payload.replace("Dinner","Lunch")).statusCode()).isEqualTo(409);
            assertThat(db.queryForObject("select count(*) from notifications where resource_id=?",
                    Integer.class,java.util.UUID.fromString(id))).isEqualTo(2);
            assertThat(db.queryForObject("select count(*) from audit_logs where request_id=?",Integer.class,key)).isEqualTo(3);
            assertThat(db.queryForObject("""
                    select count(*) from ledger_entries where pair_id in (?,?)
                    """,Integer.class,java.util.UUID.fromString(first),java.util.UUID.fromString(second))).isZero();
            route(payer,"/"+first+"/remove",409);
            assertThat(call("expenses/"+id,null,outsider,ORIGIN).statusCode()).isEqualTo(404);
            for(String path:new String[]{"expenses/"+id,"expenses?role=SHARED&category=FOOD"}){
                var view=call(path,null,one,ORIGIN);
                assertThat(view.statusCode()).isEqualTo(200);
                assertThat(view.body()).contains(a).doesNotContain(b,"totalPaise","Member 13");
            }
            String exact="""
                    {"description":"Taxi","expenseDate":"2025-01-02","category":"TRAVEL","currency":"INR",
                     "totalPaise":"500","splitType":"EXACT","shares":[{"userId":"%s","amountPaise":"500"}]}
                    """.formatted(a);
            String key2=java.util.UUID.randomUUID().toString();
            assertThat(expense(payer,key2,exact.replace("Paise\":\"500\"}","Paise\":\"501\"}")).statusCode()).isEqualTo(400);
            assertThat(expense(payer,key2,exact).statusCode()).isEqualTo(201);
            var page=json.readTree(call("expenses?role=PAID&limit=1",null,payer,ORIGIN).body());
            String cursor=page.get("nextCursor").asString();
            assertThat(call("expenses?cursor="+cursor,null,payer,ORIGIN).body()).contains(id).doesNotContain("Taxi");
        }

        @Test
        void financialRemovalGuardsUseOnlyTheLockedPair() throws Exception {
            String payer=account(15), recipient=account(16);
            var invite=json.readTree(invite(payer,16).body());
            var pair=java.util.UUID.fromString(invite.get("id").asString());
            var peer=java.util.UUID.fromString(invite.get("otherUser").get("id").asString());
            var owner=java.util.UUID.fromString(json.readTree(call("users/me",null,payer,ORIGIN).body()).get("id").asString());
            route(recipient,"/"+pair+"/accept",200);
            String remove="/"+pair+"/remove";
            // Synthetic later-milestone states, only inside the disposable PostgreSQL container.
            var bill=java.util.UUID.randomUUID();
            var share=java.util.UUID.randomUUID();
            var payment=java.util.UUID.randomUUID();
            var entry=java.util.UUID.randomUUID();
            db.update("""
                    INSERT INTO expenses(id,paid_by,total_paise,currency,description,category,expense_date,split_type)
                    VALUES (?,?,100,'INR','Fixture','OTHER',current_date,'EQUAL')
                    """,bill,owner);
            db.update("""
                    INSERT INTO expense_shares(id,expense_id,user_id,pair_id,amount_paise,status)
                    VALUES (?,?,?,?,100,'APPROVED')
                    """,share,bill,peer,pair);
            db.update("""
                    INSERT INTO ledger_entries(id,pair_id,creditor_id,debtor_id,amount_paise,entry_type,expense_share_id)
                    VALUES (?,?,?,?,100,'EXPENSE',?)
                    """,entry,pair,owner,peer,share);
            route(payer,remove,409);
            route(recipient,remove,409);
            db.update("""
                    INSERT INTO settlements(id,pair_id,sender_id,receiver_id,amount_paise,method,status)
                    VALUES (?,?,?,?,100,'CASH','CONFIRMED')
                    """,payment,pair,peer,owner);
            db.update("""
                    INSERT INTO ledger_entries(id,pair_id,creditor_id,debtor_id,amount_paise,entry_type,settlement_id)
                    VALUES (?,?,?,?,100,'SETTLEMENT',?)
                    """,java.util.UUID.randomUUID(),pair,peer,owner,payment);
            db.update("""
                    INSERT INTO disputes(id,share_id,opened_by,reason,status)
                    VALUES (?,?,?,'Fixture','OPEN')
                    """,java.util.UUID.randomUUID(),share,peer);
            route(payer,remove,409);
            db.update("UPDATE disputes SET status='DISMISSED' WHERE share_id=?",share);
            db.update("""
                    INSERT INTO share_corrections(id,share_id,requested_by,reason,status)
                    VALUES (?,?,?,'Fixture','PENDING')
                    """,java.util.UUID.randomUUID(),share,owner);
            route(payer,remove,409);
            db.update("UPDATE share_corrections SET status='CANCELLED' WHERE share_id=?",share);
            db.update("""
                    INSERT INTO settlements(id,pair_id,sender_id,receiver_id,amount_paise,method,status)
                    VALUES (?,?,?,?,100,'CASH','PENDING')
                    """,java.util.UUID.randomUUID(),pair,peer,owner);
            route(payer,remove,409);
            db.update("UPDATE settlements SET status='CANCELLED' WHERE pair_id=? AND status='PENDING'",pair);
            route(payer,remove,200);
            assertThat(call("expenses/"+bill,null,recipient,ORIGIN).statusCode()).isEqualTo(200);
        }

        @Test
        void meshIsolationAndSixPersonPilot() throws Exception {
            String[] users = new String[7];
            for (int i=0;i<7;i++) users[i]=account(i);
            var ids = new java.util.HashSet<String>();
            for (int i=0;i<6;i++) {
                for (int j=i+1;j<6;j++) {
                    var response = invite(users[i],j);
                    assertThat(response.statusCode()).isEqualTo(201);
                    String id = json.readTree(response.body()).get("id").asString();
                    ids.add(id);
                    assertThat(route(users[j],"/"+id+"/accept",200).get("status").asString()).isEqualTo("ACCEPTED");
                }
            }
            assertThat(ids).hasSize(15);
            for (int i=0;i<6;i++) {
                var page = route(users[i],"?status=ACCEPTED",200);
                assertThat(page.get("items").size()).isEqualTo(5);
                var first = route(users[i],"?limit=2",200);
                var second = route(users[i],"?cursor="+first.get("nextCursor").asString(),200);
                assertThat(second.get("items").size()).isEqualTo(3);
                assertThat(second.get("items").get(0)).isEqualTo(page.get("items").get(2));
            }
            assertThat(route(users[6],"",200).get("items").size()).isZero();
            String hidden = "/"+ids.iterator().next();
            route(users[6],hidden,404);
            route(users[6],hidden+"/remove",404);
            route(null,"",401);
            route(users[0],"?limit=101",400);
            route(users[0],"?cursor=bad",400);
            route(users[0],"?status=UNKNOWN",400);
            assertThat(invite(users[0],1).statusCode()).isEqualTo(409);
            assertThat(invite(users[0],0).statusCode()).isEqualTo(400);
            for(int i=0;i<20;i++) assertThat(invite(users[6],99).statusCode()).isEqualTo(404);
            assertThat(invite(users[6],99).statusCode()).isEqualTo(429);
            reconcilePilot(java.util.Arrays.copyOf(users,6),users[6]);
        }

        private String paidBill(String token, String total, java.util.List<String> ids) throws Exception {
            String payload="""
                    {"description":"Pilot meal","expenseDate":"2026-01-01","category":"FOOD","currency":"INR",
                    "totalPaise":"%s","splitType":"EQUAL","participantIds":%s,"useWallet":true}
                    """.formatted(total,json.writeValueAsString(ids));
            var response=expense(token,nextKey(),payload);
            assertThat(response.statusCode()).isEqualTo(201);
            return json.readTree(response.body()).get("id").asString();
        }

        private void reconcilePilot(String[] people,String outsider) throws Exception {
            String payer=people[0], friend=people[1], tx="wallet/transactions";
            var ids=new java.util.ArrayList<String>();
            for(String member:people) ids.add(read(member,"users/me").get("id").asString());
            assertThat(command(payer,nextKey(),funds("OPENING","500000"),tx).statusCode()).isEqualTo(201);
            assertThat(command(friend,nextKey(),funds("OPENING","100000"),tx).statusCode()).isEqualTo(201);
            String lunch=paidBill(payer,"60000",ids);
            var pending=read(payer,"dashboard");
            assertThat(pending.at("/wallet/balancePaise").asString()).isEqualTo("440000");
            assertThat(pending.get("pendingIncomingPaise").asString()).isEqualTo("50000");
            assertThat(pending.get("netPaise").asString()).isEqualTo("0");
            for(int i=1;i<6;i++) {
                var detail=read(people[i],"expenses/"+lunch);
                assertThat(detail.get("shares").size()).isOne();
                assertThat(detail.at("/shares/0/amountPaise").asString()).isEqualTo("10000");
                assertThat(detail.at("/shares/0/status").asString()).isEqualTo("PENDING");
                assertThat(read(people[i],"notifications").at("/items/0/resourceId").asString()).isEqualTo(lunch);
                assertThat(command(people[i],nextKey(),"",decisionPath(people[i],lunch)+"approve").statusCode()).isEqualTo(200);
            }
            checkMesh(people,10000);
            String dinner=paidBill(friend,"30000",ids.subList(0,2));
            assertThat(command(payer,nextKey(),"",decisionPath(payer,dinner)+"approve").statusCode()).isEqualTo(200);
            checkMesh(people,-5000);
            String pair=null;
            for(var connection:read(payer,"dashboard").get("connections")) {
                if(connection.at("/otherUser/id").asString().equals(ids.get(1)))
                    pair=connection.get("connectionId").asString();
            }
            assertThat(pair).isNotNull();
            String payment=declaration(pair,"5000").replace("false","true");
            var sent=command(payer,nextKey(),payment,"settlements");
            assertThat(sent.statusCode()).isEqualTo(201);
            String path="settlements/"+json.readTree(sent.body()).get("id").asString();
            checkMesh(people,-5000);
            assertThat(read(payer,"wallet").get("balancePaise").asString()).isEqualTo("435000");
            assertThat(read(friend,"wallet").get("balancePaise").asString()).isEqualTo("70000");
            for(int i=2;i<6;i++) {
                assertThat(call(path,null,people[i],ORIGIN).statusCode()).isEqualTo(404);
                assertThat(call("expenses/"+dinner,null,people[i],ORIGIN).statusCode()).isEqualTo(404);
                assertThat(read(people[i],"settlements").get("items").size()).isZero();
                assertThat(read(people[i],tx).get("items").size()).isZero();
            }
            String key=nextKey();
            for(int i=0;i<2;i++)
                assertThat(command(friend,key,"",path+"/confirm").statusCode()).isEqualTo(200);
            checkMesh(people,0);
            for(String member:java.util.List.of(payer,friend)) {
                assertThat(read(member,"expenses").get("items").size()).isEqualTo(2);
                assertThat(read(member,"settlements").at("/items/0/status").asString()).isEqualTo("CONFIRMED");
                assertThat(read(member,tx).get("items").size()).isEqualTo(3);
                assertThat(read(member,"dashboard").get("pendingSettlementCount").asInt()).isZero();
            }
            assertThat(read(payer,"wallet").get("balancePaise").asString()).isEqualTo("435000");
            assertThat(read(friend,"wallet").get("balancePaise").asString()).isEqualTo("75000");
            assertThat(read(outsider,"activity").get("items").size()).isZero();
            assertThat(read(outsider,"notifications").get("items").size()).isZero();
            assertThat(call("expenses/"+lunch,null,outsider,ORIGIN).statusCode()).isEqualTo(404);
            PilotReads.measure(port,people);
            verifyTiedNotificationPages(payer,java.util.UUID.fromString(ids.getFirst()));
            new PilotDatabase(postgres).restore(db);
        }

        private void verifyTiedNotificationPages(String token,java.util.UUID actor) throws Exception {
            // Same timestamp for every row in this statement, across multiple page boundaries.
            db.update("""
                    INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message,created_at)
                    SELECT gen_random_uuid(),?,gen_random_uuid()::text,'CONNECTION_ACCEPTED','CONNECTION',
                           id,'Test inbox',statement_timestamp()
                    FROM connections WHERE ? IN (user_low_id,user_high_id)
                    """,actor,actor);
            var expected=read(token,"notifications?limit=100").get("items");
            assertThat(expected.size()).isGreaterThanOrEqualTo(5);
            assertThat(expected.get(0).get("createdAt")).isEqualTo(expected.get(4).get("createdAt"));
            int position=0;
            String path="notifications?limit=2";
            while(true) {
                var page=read(token,path);
                assertThat(page.get("items").size()).isBetween(1,2);
                for(var item:page.get("items")) {
                    assertThat(item.get("id")).isEqualTo(expected.get(position++).get("id"));
                }
                if(page.get("nextCursor")==null || page.get("nextCursor").isNull()) break;
                path="notifications?limit=2&cursor="+page.get("nextCursor").asString();
            }
            assertThat(position).isEqualTo(expected.size());
            assertThat(call("notifications?cursor=bad",null,token,ORIGIN).statusCode()).isEqualTo(400);
        }

        private void checkMesh(String[] people,long firstPair) throws Exception {
            long[] expected={40000+firstPair,-firstPair,-10000,-10000,-10000,-10000};
            var balances=new java.util.HashMap<String,java.util.List<Long>>();
            long net=0;
            for(int i=0;i<6;i++) {
                var dashboard=read(people[i],"dashboard");
                var pairs=dashboard.get("connections");
                assertThat(pairs.size()).isEqualTo(5);
                long due=0,owed=0;
                for(var pair:pairs) {
                    long value=Long.parseLong(pair.get("balancePaise").asString());
                    due=Math.addExact(due,Math.max(value,0));
                    owed=Math.addExact(owed,Math.max(Math.negateExact(value),0));
                    balances.computeIfAbsent(pair.get("connectionId").asString(),
                            unused->new java.util.ArrayList<>()).add(value);
                }
                assertThat(dashboard.get("receivablePaise").asString()).isEqualTo(String.valueOf(due));
                assertThat(dashboard.get("payablePaise").asString()).isEqualTo(String.valueOf(owed));
                assertThat(dashboard.get("netPaise").asString()).isEqualTo(String.valueOf(expected[i]));
                assertThat(Math.subtractExact(due,owed)).isEqualTo(expected[i]);
                net=Math.addExact(net,Math.subtractExact(due,owed));
            }
            assertThat(net).isZero();
            assertThat(balances).hasSize(15);
            for(var values:balances.values()) {
                assertThat(values).hasSize(2);
                assertThat(Math.addExact(values.getFirst(),values.getLast())).isZero();
            }
        }

        @Test
        void crossedInvitesAndTransitions() throws Exception {
            String a=account(7), b=account(8);
            try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var left = executor.submit(() -> invite(a,8));
                var right = executor.submit(() -> invite(b,7));
                boolean leftFirst = left.get().statusCode()==201;
                assertThat(java.util.List.of(left.get().statusCode(), right.get().statusCode()))
                        .containsExactlyInAnyOrder(200,201);
                var pair = json.readTree(left.get().body());
                assertThat(pair.get("status").asString()).isEqualTo("PENDING");
                assertThat(pair.get("requestedByMe").asBoolean()).isEqualTo(leftFirst);
                String id = pair.get("id").asString();
                assertThat(json.readTree(right.get().body()).get("id").asString()).isEqualTo(id);
                String path="/"+id;
                String from=leftFirst?a:b, to=leftFirst?b:a;
                route(from,path+"/accept",403);
                route(from,path+"/reject",403);
                route(to,path+"/cancel",403);
                route(to,path+"/remove",409);
                route(to,path+"/reject",200);
                route(to,path+"/accept",409);
                assertThat(json.readTree(invite(b,7).body()).get("id").asString()).isEqualTo(id);
                route(b,path+"/cancel",200);
                invite(a,8);
                route(b,path+"/accept",200);
                route(a,path+"/remove",200);
                assertThat(route(b,path,200).get("status").asString()).isEqualTo("REMOVED");
                assertThat(json.readTree(invite(b,7).body()).get("id").asString()).isEqualTo(id);
                assertThat(db.queryForObject("select count(*) from audit_logs where resource_id=?",
                        Integer.class,java.util.UUID.fromString(id))).isEqualTo(8);
            }
        }
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
