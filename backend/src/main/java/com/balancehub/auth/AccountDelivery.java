package com.balancehub.auth;

import jakarta.annotation.PreDestroy;
import jakarta.mail.internet.InternetAddress;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.*;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

interface AccountDelivery {
    void send(String purpose,String email,String code);
    default void dispatch(Runnable task) { task.run(); }
}

@Component
@Profile("local-inbox")
class LocalDelivery implements AccountDelivery {
    private final Path inbox;

    LocalDelivery(@Value("${balancehub.inbox-directory}") String directory) {
        if (directory.isBlank()) throw new IllegalArgumentException("Missing test inbox directory");
        this.inbox=Path.of(directory);
    }

    public void send(String purpose,String email,String code) {
        if(!email.matches("[a-z0-9][a-z0-9._+-]{0,63}@example[.]test")) return;
        try {
            Files.createDirectories(inbox);
            Path tmp=Files.createTempFile(inbox,"delivery-",".tmp");
            Files.writeString(tmp,code);
            Files.move(tmp,inbox.resolve(purpose+"-"+email),StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException ex) {
            throw new Problems.Failure(503,"DELIVERY_UNAVAILABLE");
        }
    }
}

@Component
@Profile("smtp-inbox")
class SmtpDelivery implements AccountDelivery {
    private final JavaMailSenderImpl sender;
    private final String from;
    private final ThreadPoolExecutor queue=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64),Thread.ofPlatform().name("account-mail").daemon().factory(),
            new ThreadPoolExecutor.AbortPolicy());

    SmtpDelivery(@Value("${BH_SMTP_HOST}") String host,
                 @Value("${BH_SMTP_USER}") String user,
                 @Value("${BH_SMTP_PASSWORD}") String password,
                 @Value("${BH_SMTP_FROM}") String from) {
        if (host.isBlank() || user.isBlank() || password.isBlank() || !mailbox(from))
            throw new IllegalArgumentException("Invalid SMTP configuration");
        this.from=from;
        sender=new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(587);
        sender.setUsername(user);
        sender.setPassword(password);
        var properties=sender.getJavaMailProperties();
        properties.setProperty("mail.smtp.auth","true");
        properties.setProperty("mail.smtp.starttls.enable","true");
        properties.setProperty("mail.smtp.starttls.required","true");
        properties.setProperty("mail.smtp.ssl.checkserveridentity","true");
        for(String key:new String[]{"connectiontimeout","timeout","writetimeout"})
            properties.setProperty("mail.smtp."+key,"5000");
    }

    static boolean mailbox(String value) {
        if (value==null || value.chars().anyMatch(Character::isISOControl)) return false;
        try {
            var address=new InternetAddress(value,true);
            address.validate();
            return !address.isGroup() && value.equals(address.getAddress());
        } catch(jakarta.mail.internet.AddressException invalid) {
            return false;
        }
    }

    // Queue the lookup too, so unknown accounts and SMTP failures have the same HTTP response.
    public void dispatch(Runnable task) {
        try {
            queue.execute(()->{
                try { task.run(); }
                catch(RuntimeException failure) {
                    LoggerFactory.getLogger(SmtpDelivery.class).warn("Account delivery failed");
                }
            });
        } catch(RejectedExecutionException full) {
            throw new Problems.Failure(503,"DELIVERY_UNAVAILABLE");
        }
    }

    @PreDestroy
    void stop() { queue.shutdownNow(); }

    public void send(String purpose,String email,String code) {
        sender.send(message(from,purpose,email,code));
    }

    static SimpleMailMessage message(String from,String purpose,String email,String code) {
        if (!mailbox(email)) throw new IllegalArgumentException("Invalid recipient");
        var message=new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        String action=purpose.equals("reset")?"reset your password":"verify your email";
        message.setSubject("BalanceHub - "+action);
        message.setText("Enter this code in BalanceHub to "+action+":\n\n"+code+
                "\n\nIt expires in 15 minutes. Never share this code. If you did not request it, ignore this email.");
        return message;
    }
}
