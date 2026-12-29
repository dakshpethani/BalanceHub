package com.balancehub.auth;

import com.balancehub.notification.MailFailure;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import java.io.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.*;
import java.util.*;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GmailApiDeliveryTest {
    private final ObjectMapper json=new ObjectMapper();
    private final List<HttpRequest> requests=new ArrayList<>();
    private final Queue<HttpResponse<String>> replies=new ArrayDeque<>();
    private final Clock clock=mock(Clock.class);
    private static final String FROM="sender@example.org";
    private static final String TOKEN="{\"access_token\":\"first\",\"expires_in\":3600}";
    private static final String OK="{\"id\":\"message\"}";

    private GmailApiDelivery delivery() throws Exception {
        HttpClient http=mock(HttpClient.class);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
            .thenAnswer(call->{ requests.add(call.getArgument(0)); return replies.remove(); });
        return new GmailApiDelivery(json,"client","secret","refresh",FROM,http,clock);
    }

    @SuppressWarnings("unchecked")
    private void reply(int status,String body) {
        HttpResponse<String> response=mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        replies.add(response);
    }

    private String body(HttpRequest request) {
        var out=new ByteArrayOutputStream();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription sub){sub.request(Long.MAX_VALUE);}
            public void onNext(ByteBuffer buffer){
                byte[] bytes=new byte[buffer.remaining()];
                buffer.get(bytes);
                out.writeBytes(bytes);
            }
            public void onError(Throwable error){fail("Cannot read synthetic request");}
            public void onComplete(){}
        });
        return out.toString(UTF_8);
    }

    @Test void separateMimeRecipientsAndExpiry() throws Exception {
        var mail=delivery();
        reply(200,TOKEN);
        reply(200,OK);
        reply(200,OK);
        reply(200,TOKEN);
        reply(200,OK);
        int i=0;
        for(String to:List.of("a@example.org","b+tag@example.net","c@example.com")) {
            if(++i==3) when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(3601));
            mail.sendEmail(to,"BalanceHub","Synthetic message "+i,"test");
            var request=requests.getLast();
            assertEquals("https://gmail.googleapis.com/gmail/v1/users/me/messages/send",request.uri().toString());
            assertEquals("POST",request.method());
            assertTrue(request.timeout().isPresent());
            var raw=json.readTree(body(request)).get("raw").asString();
            var mime=new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(Base64.getUrlDecoder().decode(raw)));
            assertEquals(FROM,mime.getFrom()[0].toString());
            assertEquals(1,mime.getAllRecipients().length);
            assertEquals(to,mime.getAllRecipients()[0].toString());
            assertEquals("Synthetic message "+i,mime.getContent().toString().strip());
        }
        assertEquals(5,requests.size());
        assertEquals("https://oauth2.googleapis.com/token",requests.getFirst().uri().toString());
        assertTrue(body(requests.getFirst()).contains("grant_type=refresh_token"));
        assertFalse(body(requests.get(1)).contains("refresh_token"));
        assertThrows(IllegalArgumentException.class,()->mail.sendEmail("a@example.org","x\r\nBcc: b@example.org","x","x"));
        assertThrows(IllegalArgumentException.class,()->new GmailApiDelivery(json,"id","secret","",FROM));
    }

    @Test void refreshOnceOnUnauthorized() throws Exception {
        var mail=delivery();
        reply(200,TOKEN);
        reply(401,"");
        reply(200,TOKEN.replace("first","second"));
        reply(200,OK);
        mail.sendEmail("a@example.org","Subject","text","key");
        assertEquals(4,requests.size());
        assertEquals("Bearer second",requests.getLast().headers().firstValue("Authorization").orElseThrow());
        assertEquals(body(requests.get(1)),body(requests.getLast()));
    }

    @Test void revokedAndRateLimitedAndFailed() throws Exception {
        var mail=delivery();
        reply(400,"{\"error\":\"invalid_grant\",\"detail\":\"private\"}");
        var failure=assertThrows(MailFailure.Provider.class,()->mail.sendEmail("a@example.org","Subject","text","k"));
        assertEquals("AUTH",failure.getMessage());
        assertFalse(MailFailure.retryable(failure));
        assertNull(failure.getCause());
        assertEquals(1,requests.size());
        reply(200,TOKEN);
        for(int status:List.of(429,503,400,403,200)) {
            reply(status,status==403?"{\"error\":{}}":"private");
            var error=assertThrows(MailFailure.Provider.class,()->mail.sendEmail("a@example.org","Subject","text","k"));
            assertEquals(status==429 || status==503,MailFailure.retryable(error));
            assertFalse(error.toString().contains("private"));
        }
        reply(200,OK);
        mail.sendEmail("a@example.org","Subject","text","k");
        assertEquals(8,requests.size());
        reply(403,"{\"error\":{\"errors\":[{\"reason\":\"userRateLimitExceeded\"}]}}");
        assertTrue(MailFailure.retryable(assertThrows(MailFailure.Provider.class,
            ()->mail.sendEmail("a@example.org","Subject","text","k"))));
    }

    @Test void exactlyOneProductionTransport() {
        try(var app=new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            var env=new org.springframework.mock.env.MockEnvironment()
                .withProperty("balancehub.mail.provider","gmail-api")
                .withProperty("BH_GMAIL_CLIENT_ID","client").withProperty("BH_GMAIL_CLIENT_SECRET","secret")
                .withProperty("BH_GMAIL_REFRESH_TOKEN","refresh").withProperty("BH_GMAIL_FROM",FROM);
            env.setActiveProfiles("prod","smtp-inbox");
            app.setEnvironment(env);
            app.registerBean(ObjectMapper.class,()->json);
            app.register(GmailApiDelivery.class,SmtpDelivery.class,ResendDelivery.class,LocalDelivery.class,AccountMailer.class);
            app.refresh();
            assertInstanceOf(GmailApiDelivery.class,app.getBean(com.balancehub.notification.OutboundMail.class));
            assertInstanceOf(AccountMailer.class,app.getBean(AccountDelivery.class));
        }
    }
}
