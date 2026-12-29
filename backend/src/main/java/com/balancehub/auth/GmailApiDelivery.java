package com.balancehub.auth;

import com.balancehub.notification.MailFailure;
import com.balancehub.notification.OutboundMail;
import jakarta.mail.Session;
import jakarta.mail.internet.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import static java.nio.charset.StandardCharsets.UTF_8;

@Component
@Profile("smtp-inbox")
@ConditionalOnProperty(name="balancehub.mail.provider",havingValue="gmail-api")
final class GmailApiDelivery implements OutboundMail {
    private static final URI TOKEN=URI.create("https://oauth2.googleapis.com/token");
    private static final URI SEND=URI.create("https://gmail.googleapis.com/gmail/v1/users/me/messages/send");
    private static final String SCOPE="https://www.googleapis.com/auth/gmail.send";
    private final String from, form;
    private final ObjectMapper json;
    private final HttpClient client;
    private final Clock clock;
    private String token;
    private Instant expires=Instant.MIN;

    @Autowired
    GmailApiDelivery(ObjectMapper json,@Value("${BH_GMAIL_CLIENT_ID:}") String id,
            @Value("${BH_GMAIL_CLIENT_SECRET:}") String secret,@Value("${BH_GMAIL_REFRESH_TOKEN:}") String refresh,
            @Value("${BH_GMAIL_FROM:}") String from) {
        this(json,id,secret,refresh,from,HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build(),Clock.systemUTC());
    }

    GmailApiDelivery(ObjectMapper json,String id,String secret,String refresh,String from,HttpClient client,Clock clock) {
        if(id.isBlank() || secret.isBlank() || refresh.isBlank() || !SmtpDelivery.mailbox(from))
            throw new IllegalArgumentException("Missing or invalid Gmail API configuration");
        this.from=from;
        this.json=json;
        this.client=client;
        this.clock=clock;
        form="grant_type=refresh_token&client_id="+URLEncoder.encode(id,UTF_8)
                +"&client_secret="+URLEncoder.encode(secret,UTF_8)+"&refresh_token="+URLEncoder.encode(refresh,UTF_8);
    }

    private HttpResponse<String> post(URI uri,String type,String body,String bearer) {
        var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12))
                .header("Content-Type",type).POST(HttpRequest.BodyPublishers.ofString(body));
        if(bearer!=null) request.header("Authorization","Bearer "+bearer);
        try {
            return client.send(request.build(),HttpResponse.BodyHandlers.ofString(UTF_8));
        } catch(InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new MailFailure.Provider("INTERRUPTED",false);
        } catch(IOException failure) {
            // A lost send response may mean Gmail already accepted the message.
            throw new MailFailure.Provider(MailFailure.reason(failure),uri.equals(TOKEN) || failure instanceof ConnectException);
        }
    }

    private void check(HttpResponse<String> response,boolean oauth) {
        int status=response.statusCode();
        if(status==200) return;
        if(status==403 && !oauth) {
            String reason=json.readTree(response.body()).path("error").path("errors").path(0).path("reason").asString("");
            if(reason.equals("rateLimitExceeded") || reason.equals("userRateLimitExceeded"))
                throw new MailFailure.Provider("TRANSPORT",true);
        }
        if(status==429 || status>=500) throw new MailFailure.Provider("TRANSPORT",true);
        if(oauth || status==401 || status==403) throw new MailFailure.Provider("AUTH",false);
        throw new MailFailure.Provider("TRANSPORT",false);
    }

    private synchronized String access(String rejected) {
        if(token!=null && !token.equals(rejected) && clock.instant().isBefore(expires)) return token;
        token=null;
        var now=clock.instant();
        var response=post(TOKEN,"application/x-www-form-urlencoded",form,null);
        check(response,true);
        var data=json.readTree(response.body());
        String value=data.path("access_token").asString("");
        long seconds=data.path("expires_in").asLong(0);
        if(!value.matches("[A-Za-z0-9._~+/=-]+") || seconds<=0 ||
                (data.has("scope") && !SCOPE.equals(data.path("scope").asString(""))))
            throw new MailFailure.Provider("AUTH",false);
        expires=now.plusSeconds(Math.min(seconds,3600)-60);
        token=value;
        return value;
    }

    private String raw(String to,String subject,String text) throws Exception {
        var message=new MimeMessage(Session.getInstance(new Properties()));
        message.setFrom(new InternetAddress(from,true));
        message.setRecipient(jakarta.mail.Message.RecipientType.TO,new InternetAddress(to,true));
        message.setSubject(subject,"UTF-8");
        message.setText(text,"UTF-8");
        var bytes=new ByteArrayOutputStream();
        message.writeTo(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    @Override public void sendEmail(String recipient,String subject,String body,String key) {
        SmtpDelivery.message(from,recipient,subject,body);
        try {
            var payload=json.writeValueAsString(Map.of("raw",raw(recipient,subject,body)));
            String bearer=access(null);
            var response=post(SEND,"application/json",payload,bearer);
            if(response.statusCode()==401) response=post(SEND,"application/json",payload,access(bearer));
            check(response,false);
            if(json.readTree(response.body()).path("id").asString("").isBlank())
                throw new MailFailure.Provider("TRANSPORT",false);
        } catch(MailFailure.Provider failure) {
            throw failure;
        } catch(Exception ignored) {
            // Never propagate parser context, authorization headers or MIME content.
            throw new MailFailure.Provider("TRANSPORT",false);
        }
    }
}
