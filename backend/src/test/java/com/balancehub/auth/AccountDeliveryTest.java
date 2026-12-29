package com.balancehub.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;

class AccountDeliveryTest {
    @Test void onlyTrustAnExplicitProxyWithOneAddress() {
        var req=new org.springframework.mock.web.MockHttpServletRequest();
        req.setRemoteAddr("192.0.2.1");
        req.addHeader("X-Forwarded-For","198.51.100.9");
        assertThat(new ClientAddress("").of(req)).isEqualTo("192.0.2.1");
        var trusted=new ClientAddress("192.0.2.1");
        assertThat(trusted.of(req)).isEqualTo("198.51.100.9");
        req.addHeader("X-Forwarded-For","203.0.113.1");
        assertThat(trusted.of(req)).isEqualTo("192.0.2.1");
        req.removeHeader("X-Forwarded-For");
        req.addHeader("X-Forwarded-For","example.test, 192.0.2.1");
        assertThat(trusted.of(req)).isEqualTo("192.0.2.1");
        assertThatThrownBy(()->new ClientAddress("*")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void smtpRequiresVerificationAndCannotUseLocalInbox() {
        var env=new MockEnvironment().withProperty("balancehub.require-verification","false");
        assertThat(new VerificationPolicy(env).deliveryMode()).isEqualTo("disabled");
        env.setActiveProfiles("local-inbox");
        assertThat(new VerificationPolicy(env).deliveryMode()).isEqualTo("test");
        env.setActiveProfiles("smtp-inbox");
        assertThat(new VerificationPolicy(env).deliveryMode()).isEqualTo("email");
        assertThat(new VerificationPolicy(env).required()).isTrue();
        env.setActiveProfiles("smtp-inbox","local-inbox");
        assertThatThrownBy(()->new VerificationPolicy(env)).isInstanceOf(IllegalStateException.class);
    }

    @Test void refusesPlaintextBeforeSendingCredentials() throws Exception {
        var mail=new SmtpDelivery("127.0.0.1","synthetic-user","synthetic-password","sender@example.test");
        // Change only the port, retaining all real SMTP security settings.
        var sender=(org.springframework.mail.javamail.JavaMailSenderImpl)
            org.springframework.test.util.ReflectionTestUtils.getField(mail,"sender");
        try(var server=new java.net.ServerSocket(0,1,java.net.InetAddress.getByName("127.0.0.1"));
            var worker=java.util.concurrent.Executors.newSingleThreadExecutor()) {
            server.setSoTimeout(8000);
            sender.setPort(server.getLocalPort());
            var refused=worker.submit(()->{
                try(var peer=server.accept()) {
                    peer.setSoTimeout(8000);
                    var reader=new java.io.BufferedReader(new java.io.InputStreamReader(peer.getInputStream()));
                    var writer=new java.io.PrintWriter(peer.getOutputStream(),true);
                    writer.print("220 localhost ESMTP ready\r\n");
                    writer.flush();
                    if(!reader.readLine().startsWith("EHLO ")) return false;
                    writer.print("250-localhost\r\n250 AUTH PLAIN LOGIN\r\n");
                    writer.flush();
                    String command=reader.readLine();
                    return command==null || command.equals("QUIT");
                }
            });
            assertThatThrownBy(()->mail.sendEmail("recipient@example.test","Reset","synthetic-code"))
                .isInstanceOf(org.springframework.mail.MailException.class);
            assertThat(refused.get()).isTrue();
        }
    }

    @Test void singleRecipientAndSeparatePurposes() {
        String from="sender@example.test", email="user@example.test";
        var reset=SmtpDelivery.message(from,email,"Reset","synthetic-code");
        assertThatThrownBy(()->SmtpDelivery.message(from,from,"Reset","synthetic-code")).isInstanceOf(IllegalArgumentException.class);
        assertThat(reset.getTo()).containsExactly(email);
        assertThat(reset.getSubject()).doesNotContain("synthetic-code");
        assertThat(reset.getText()).contains("synthetic-code");
        var resend=new ResendDelivery(new tools.jackson.databind.ObjectMapper(),from,"mock-key");
        var request=resend.request(email,"Verify","sample","event-id");
        assertThat(request.uri().toString()).isEqualTo("https://api.resend.com/emails");
        assertThat(request.headers().firstValue("Idempotency-Key")).contains("event-id");
        assertThatThrownBy(()->resend.request(email,"subject\r\nBcc: other","body","key"))
            .isInstanceOf(IllegalArgumentException.class);
        for(String invalid:new String[]{email+","+from,email+"\r\nBcc: "+from,"User <"+email+">"})
            assertThatThrownBy(()->SmtpDelivery.message(from,invalid,"Verify","sample"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new SmtpDelivery("smtp.example.test","user","",from))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
