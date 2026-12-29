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

@Testcontainers
@ActiveProfiles({"test","smtp-inbox"})
@org.springframework.test.annotation.DirtiesContext
@SpringBootTest(properties="balancehub.mail.provider=mock",webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    useMainMethod=SpringBootTest.UseMainMethod.ALWAYS)
class RegisteredMailTest {
    @Container static final PostgreSQLContainer postgres=BalanceHubApplicationTest.postgres;
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) throws Exception {
        BalanceHubApplicationTest.database(properties);
    }

    @TestConfiguration
    static class Capture {
        @Bean
        OutboundMail mailbox() {
            return (recipient,subject,body,key)->{
                if(subject.contains("password was changed")) {
                    if(java.util.regex.Pattern.compile("(?m)^[A-Za-z0-9_-]{43}$").matcher(body).find())
                        throw new AssertionError("Confirmation contained a code");
                    messages.add(new Notice(recipient,subject,""));
                    return;
                }
                var matcher=java.util.regex.Pattern.compile("(?m)^[A-Za-z0-9_-]{43}$").matcher(body);
                if(!matcher.find()) throw new AssertionError("Expected an account code");
                messages.add(new Notice(recipient,subject,matcher.group()));
            };
        }
    }

    private record Notice(String recipient,String subject,String code) {
        @Override public String toString(){return "Redacted";}
    }
    private static final BlockingQueue<Notice> messages=new LinkedBlockingQueue<>();
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    private String call(String route,Map<String,String> body,String bearer,int status) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+route))
            .header("Origin","http://127.0.0.1:5173").header("X-BalanceHub","1")
            .header("Content-Type","application/json");
        if (body!=null) request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (bearer!=null) request.header("Authorization","Bearer "+bearer);
        var response=HttpClient.newHttpClient().send(request.build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(status,response.statusCode(),route);
        return response.body();
    }

    private String submittedCode(String recipient,String subject) throws Exception {
        Notice notice=messages.poll(20,TimeUnit.SECONDS);
        assertNotNull(notice);
        assertEquals(recipient,notice.recipient());
        assertTrue(notice.subject().contains(subject));
        return notice.code();
    }

    @Test void registeredAddressesOnly() throws Exception {
        assertEquals("{\"mode\":\"email\"}",call("auth/recovery/mode",Map.of(),null,200));
        assertEquals("",call("auth/recovery/request",Map.of("email","unknown@example.org"),null,204));
        var recipients=List.of("one@example.test","two+registered@example.org","three@example.net");
        var passwords=new HashMap<String,String>();
        var verification=new HashMap<String,String>();
        for(String recipient:recipients) {
            String password=UUID.randomUUID().toString();
            passwords.put(recipient,password);
            call("auth/register",Map.of("email",recipient,"password",password,"displayName","Member"),null,201);
        }
        for(int i=0;i<recipients.size();i++) {
            Notice notice=messages.poll(20,TimeUnit.SECONDS);
            assertNotNull(notice);
            assertTrue(notice.subject().contains("Verify"));
            assertTrue(recipients.contains(notice.recipient()));
            assertTrue(verification.put(notice.recipient(),notice.code())==null);
        }
        String other=recipients.get(1);
        var otherLogin=Map.of("email",other,"password",passwords.get(other));
        String otherToken=json.readTree(call("auth/login",otherLogin,null,200)).get("accessToken").asString();
        call("users/me/verification/confirm",Map.of("code",verification.get(recipients.getFirst())),otherToken,400);
        call("wallet",null,otherToken,403);
        for(String recipient:recipients) {
            String password=passwords.get(recipient),replacement=UUID.randomUUID().toString();
            var login=Map.of("email",recipient,"password",password);
            String token=json.readTree(call("auth/login",login,null,200)).get("accessToken").asString();
            call("wallet",null,token,403);
            call("users/me/verification/confirm",Map.of("code",verification.get(recipient)),token,204);
            call("wallet",null,token,200);
            assertEquals("",call("auth/recovery/request",Map.of("email"," "+recipient.toUpperCase(Locale.ROOT)+" "),null,204));
            String reset=submittedCode(recipient,"Reset");
            assertEquals("",call("auth/recovery/request",Map.of("email",recipient),null,204));
            call("auth/recovery/confirm",Map.of("code",reset,"password",replacement),null,204);
            if(recipient.equals(recipients.getFirst())) {
                call("auth/login",Map.of("email",other,"password",replacement),null,401);
                call("auth/login",otherLogin,null,200);
            }
            call("auth/recovery/confirm",Map.of("code",reset,"password",replacement),null,400);
            assertEquals("",submittedCode(recipient,"password was changed"));
            assertEquals(1,db.queryForObject("""
                SELECT count(*) FROM account_delivery WHERE purpose='reset' AND attempts=1 AND accepted_at IS NOT NULL
                    AND delivery_status='ACCEPTED' AND email_hash=encode(sha256(convert_to(?,'UTF8')),'hex')
                """,Integer.class,recipient));
            call("wallet",null,token,401);
            call("auth/login",login,null,401);
            call("auth/login",Map.of("email",recipient,"password",replacement),null,200);
        }
        assertTrue(messages.isEmpty());
    }
}
