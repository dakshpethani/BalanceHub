package com.balancehub.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

// Explicit connectivity probe only. No recipient, envelope or email content.
@EnabledIfSystemProperty(named="balancehub.gmailProbe",matches="true")
class GmailConnectionIT {
    @Test void authenticateOverRequiredTls() {
        var env=System.getenv();
        if(!"smtp.gmail.com".equals(env.get("BH_SMTP_HOST"))) throw new AssertionError("Invalid BH_SMTP_HOST");
        var smtp=new SmtpDelivery(env.get("BH_SMTP_HOST"),env.get("BH_SMTP_USER"),
                env.get("BH_SMTP_PASSWORD"),env.get("BH_SMTP_FROM"));
        try {
            smtp.checkConnection();
        } catch(Exception failure) {
            throw new AssertionError("Gmail probe failed: "+com.balancehub.notification.MailFailure.reason(failure)+
                    ". Check BH_SMTP_HOST, BH_SMTP_USER and BH_SMTP_PASSWORD");
        }
    }
}
