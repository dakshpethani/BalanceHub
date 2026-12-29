package com.balancehub.auth;

import com.balancehub.notification.OutboundMail;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("smtp-inbox")
@ConditionalOnProperty(name="balancehub.mail.provider",havingValue="resend")
class ResendDelivery implements OutboundMail {
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json;
    private final String from;
    private final String apiKey;

    ResendDelivery(ObjectMapper json,@Value("${BH_SMTP_FROM}") String from,
                   @Value("${BH_RESEND_API_KEY}") String apiKey) {
        if(!SmtpDelivery.mailbox(from) || apiKey.isBlank()) throw new IllegalArgumentException("Invalid mail settings");
        this.from=from;
        this.apiKey=apiKey;
        this.json=json;
    }

    HttpRequest request(String recipient,String subject,String body,String key) {
        var mail=SmtpDelivery.message(from,recipient,subject,body);
        var payload=Map.of("from",from,"to",mail.getTo(),"subject",subject,"text",body);
        return HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type","application/json")
                .header("Authorization","Bearer "+apiKey).header("Idempotency-Key",key)
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
    }

    public void sendEmail(String recipient,String subject,String body,String key) {
        try {
            int status=client.send(request(recipient,subject,body,key),HttpResponse.BodyHandlers.discarding()).statusCode();
            if(status>=200 && status<300) return;
        } catch(InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch(IOException unavailable) {
            // Never include provider diagnostics or request contents in logs.
        }
        throw new IllegalStateException("Email service unavailable");
    }
}
