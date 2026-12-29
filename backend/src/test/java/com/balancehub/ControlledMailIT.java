package com.balancehub;

import com.balancehub.notification.OutboundMail;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.test.context.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

// Never run in normal verification. Requires explicit per-run authorization and an isolated database.
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="balancehub.controlledMail",matches="approved|recovery-only|security-only")
@Testcontainers
@ActiveProfiles({"test","smtp-inbox"})
@org.springframework.test.annotation.DirtiesContext
@SpringBootTest(properties="balancehub.mail.provider=smtp",webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    useMainMethod=SpringBootTest.UseMainMethod.ALWAYS)
class ControlledMailIT {
    @Container static final PostgreSQLContainer postgres=BalanceHubApplicationTest.postgres;
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) throws Exception {
        BalanceHubApplicationTest.database(properties);
    }

    @TestConfiguration
    static class Capture {
        @Bean @Primary
        OutboundMail fencedMail(@Qualifier("smtpDelivery") OutboundMail smtp) {
            var sent=ConcurrentHashMap.<String>newKeySet();
            return (recipient,subject,body,key)->{
                String kind=subject.contains("Verify")?"verify":subject.contains("Reset")?"reset":
                        subject.equals("BalanceHub | Your password was changed")?"changed":
                        subject.endsWith("Account activity")?"activity":"unknown";
                if(!recipient.equals(approved) || kind.equals("unknown") ||
                        (securityOnly && kind.equals("activity")) || (!securityOnly && kind.equals("changed")) ||
                        (recoveryOnly && !subject.equals("Reset your BalanceHub password")) || !sent.add(kind))
                    throw new IllegalStateException("Recipient, subject or duplicate blocked");
                try {
                    smtp.sendEmail(recipient,subject,body,key);
                } catch(RuntimeException failed) {
                    System.out.println("Transport failed: "+failed.getClass().getSimpleName());
                    throw failed;
                }
                System.out.println("Provider accepted "+kind);
                if(kind.equals("changed")) { changed.countDown(); return; }
                if(kind.equals("activity")) { activity.countDown(); return; }
                var matcher=java.util.regex.Pattern.compile("(?m)^[A-Za-z0-9_-]{43}$").matcher(body);
                if(!matcher.find()) throw new AssertionError("Expected an account code");
                messages.add(new Notice(recipient,subject,matcher.group()));
            };
        }
    }

    private static final String approved=System.getenv("BH_TEST_RECIPIENT");
    private static final boolean securityOnly="security-only".equals(System.getProperty("balancehub.controlledMail"));
    private static final CountDownLatch changed=new CountDownLatch(1);
    private static final boolean recoveryOnly="recovery-only".equals(System.getProperty("balancehub.controlledMail"));
    private static final CountDownLatch activity=new CountDownLatch(1);
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    private record Notice(String recipient,String subject,String code) {
        @Override public String toString() { return "Redacted"; }
    }
    private static final BlockingQueue<Notice> messages=new LinkedBlockingQueue<>();
    @LocalServerPort int port;
    @Autowired ObjectMapper json;

    private String call(String route,Map<String,?> body,String bearer,int status) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+route))
            .header("Origin","http://127.0.0.1:5173").header("X-BalanceHub","1")
            .header("Content-Type","application/json");
        if (body!=null) request.method(route.endsWith("email-preferences")?"PATCH":"POST",HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (bearer!=null) request.header("Authorization","Bearer "+bearer);
        var response=HttpClient.newHttpClient().send(request.build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(status,response.statusCode(),route);
        return response.body();
    }

    private String submittedCode(String recipient,String subject) throws Exception {
        Notice notice=messages.poll(45,TimeUnit.SECONDS);
        assertNotNull(notice);
        assertTrue(recipient.equals(notice.recipient()));
        assertTrue(notice.subject().contains(subject));
        return notice.code();
    }

    @Test void registeredAddressesOnly() throws Exception {
        assertNotNull(approved);
        assertFalse(approved.equalsIgnoreCase(System.getenv("BH_SMTP_FROM")));
        assertTrue(postgres.isRunning() && postgres.getMappedPort(5432)!=5435);
        assertEquals(0,db.queryForObject("select count(*) from users",Integer.class));
        assertEquals("{\"mode\":\"email\"}",call("auth/recovery/mode",Map.of(),null,200));
        String recipient=approved;
        {
            String password=UUID.randomUUID().toString(),replacement=UUID.randomUUID().toString();
            if(recoveryOnly) {
                // Simulate an existing account without queuing a welcome or verification message.
                var hash=new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12).encode(password);
                assertEquals(1,db.update("""
                    INSERT INTO users(id,email,display_name,password_hash,email_verified_at)
                    VALUES(gen_random_uuid(),?,'Member',?,now())
                    """,recipient,hash));
            } else {
                call("auth/register",Map.of("email",recipient,"password",password,"displayName","Member"),null,201);
            }
            var login=Map.of("email",recipient,"password",password);
            String token=json.readTree(call("auth/login",login,null,200)).get("accessToken").asString();
            if(!recoveryOnly) verifyAndSendActivity(recipient,token);
            call("wallet",null,token,200);
            assertTrue(call("auth/recovery/request",Map.of("email",recipient),null,204).isEmpty());
            var form=Map.of("code",submittedCode(recipient,"Reset"),"password",replacement);
            call("auth/recovery/confirm",form,null,204);
            call("auth/recovery/confirm",form,null,400);
            if(securityOnly) assertTrue(changed.await(45,TimeUnit.SECONDS));
            call("wallet",null,token,401);
            call("auth/login",login,null,401);
            call("auth/login",Map.of("email",recipient,"password",replacement),null,200);
        }
        assertTrue(messages.isEmpty());
    }

    private void verifyAndSendActivity(String recipient,String token) throws Exception {
        call("wallet",null,token,403);
        call("users/me/verification/confirm",Map.of("code",submittedCode(recipient,"Verify")),token,204);
        if(securityOnly) return;
        call("notifications/email-preferences",Map.of("enabled",true),token,200);
        assertEquals(1,db.update("""
                INSERT INTO notifications(id,user_id,event_key,event_type,resource_type,resource_id,message)
                SELECT gen_random_uuid(),id,'controlled-test','BUDGET_LIMIT','BUDGET',id,'Synthetic test'
                FROM users WHERE email=?
                """,recipient));
        assertTrue(activity.await(45,TimeUnit.SECONDS));
    }
}
