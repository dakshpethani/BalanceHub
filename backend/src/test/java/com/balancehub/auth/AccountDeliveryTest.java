package com.balancehub.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;

class AccountDeliveryTest {
    @Test void smtpRequiresVerificationAndCannotUseLocalInbox() {
        var env=new MockEnvironment().withProperty("balancehub.require-verification","false");
        env.setActiveProfiles("smtp-inbox");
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
            assertThatThrownBy(()->mail.send("reset","recipient@example.test","synthetic-code"))
                .isInstanceOf(org.springframework.mail.MailException.class);
            assertThat(refused.get()).isTrue();
        } finally { mail.stop(); }
    }

    @Test void singleRecipientAndSeparatePurposes() {
        String from="sender@example.test", email="user@example.test";
        var reset=SmtpDelivery.message(from,"reset",email,"synthetic-code");
        assertThat(reset.getTo()).containsExactly(email);
        assertThat(reset.getSubject()).doesNotContain("synthetic-code");
        assertThat(reset.getText()).contains("reset your password","synthetic-code","15 minutes");
        assertThat(SmtpDelivery.message(from,"verify",email,"sample").getText()).contains("verify your email");
        for(String invalid:new String[]{email+","+from,email+"\r\nBcc: "+from,"User <"+email+">"})
            assertThatThrownBy(()->SmtpDelivery.message(from,"verify",invalid,"sample"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new SmtpDelivery("smtp.example.test","user","",from))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
