package com.balancehub.auth;

import jakarta.mail.internet.InternetAddress;
import com.balancehub.notification.OutboundMail;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.io.IOException;
import java.nio.file.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

public interface AccountDelivery {
    void send(String purpose,String email,String code);
    default boolean queued() { return false; }
    default boolean accepts(String email) { return true; }
}

@Component
@Profile("local-inbox")
class LocalDelivery implements AccountDelivery {
    private final Path inbox;

    LocalDelivery(@Value("${balancehub.inbox-directory}") String directory) {
        if (directory.isBlank()) throw new IllegalArgumentException("Missing test inbox directory");
        this.inbox=Path.of(directory);
    }

    public boolean accepts(String email) {
        return email.matches("[a-z0-9][a-z0-9._+-]{0,63}@example[.]test");
    }

    public void send(String purpose,String email,String code) {
        if(!accepts(email)) return;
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
class AccountMailer implements AccountDelivery {
    private final OutboundMail mail;
    AccountMailer(OutboundMail mail) { this.mail=mail; }
    public boolean queued() { return true; }

    public void send(String purpose,String email,String code) {
        if(purpose.equals("changed")) {
            mail.sendEmail(email,"BalanceHub | Your password was changed",
                "BalanceHub account security\n\nYour password has been changed and previous sessions have been signed out."+
                "\n\nIf you did not make this change, secure your email account and reset your BalanceHub password immediately."+
                "\n\nNever share passwords or account codes.");
            return;
        }
        boolean reset=purpose.equals("reset");
        String subject=reset?"Reset your BalanceHub password":"Welcome to BalanceHub | Verify your email";
        String instruction=reset?"Use this code to reset your password.":"Use this code to verify your email and finish setting up your account.";
        mail.sendEmail(email,subject,"BalanceHub\n\n"+instruction+"\n\n"+code+
            "\n\nThis code expires in 15 minutes. Never share it with anyone."+
            "\nIf you did not request this email, you can ignore it.\n\nBalanceHub account security");
    }
}

@Component
@Profile("smtp-inbox")
@ConditionalOnProperty(name="balancehub.mail.provider",havingValue="smtp")
class SmtpDelivery implements OutboundMail {
    private final JavaMailSenderImpl sender;
    private final String from;
    SmtpDelivery(@Value("${BH_SMTP_HOST}") String host,
                 @Value("${BH_SMTP_USER}") String user,
                 @Value("${BH_SMTP_PASSWORD}") String password,
                 @Value("${BH_SMTP_FROM}") String from) {
        if (host.isBlank()) throw new IllegalArgumentException("Invalid BH_SMTP_HOST");
        if (user.isBlank()) throw new IllegalArgumentException("Invalid BH_SMTP_USER");
        if (password.isBlank()) throw new IllegalArgumentException("Invalid BH_SMTP_PASSWORD");
        if (!mailbox(from)) throw new IllegalArgumentException("Invalid BH_SMTP_FROM");
        if (host.equalsIgnoreCase("smtp.gmail.com") && !user.equalsIgnoreCase(from))
            throw new IllegalArgumentException("Invalid BH_SMTP_USER or BH_SMTP_FROM");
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

    public void sendEmail(String recipient,String subject,String body,String key) {
        sender.send(message(from,recipient,subject,body));
    }

    void checkConnection() throws jakarta.mail.MessagingException {
        sender.testConnection();
    }

    static SimpleMailMessage message(String from,String recipient,String subject,String body) {
        if (!mailbox(recipient) || from.equalsIgnoreCase(recipient) || subject.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid mail header");
        var message=new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        return message;
    }
}
