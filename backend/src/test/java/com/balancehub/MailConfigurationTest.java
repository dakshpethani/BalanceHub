package com.balancehub;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class MailConfigurationTest {
    @Test void productionRequiresApiAndRejectsTestProfiles() {
        var env=new MockEnvironment();
        env.setActiveProfiles("prod","smtp-inbox");
        assertThrows(IllegalStateException.class,()->LocalSettings.install(env));
        env.setProperty("BH_EMAIL_PROVIDER","smtp");
        env.setProperty("balancehub.mail.provider","smtp");
        assertThrows(IllegalStateException.class,()->LocalSettings.install(env));
        env.setProperty("BH_EMAIL_PROVIDER","gmail-api");
        env.setProperty("balancehub.mail.provider","gmail-api");
        LocalSettings.install(env);
        env.setActiveProfiles("prod","smtp-inbox","local-inbox");
        assertThrows(IllegalStateException.class,()->LocalSettings.install(env));
    }

    @Test void localApiNeedsNoSmtp(@TempDir Path root) throws Exception {
        Files.createFile(root.resolve("AGENTS.md"));
        Path backend=Files.createDirectory(root.resolve("backend"));
        Path file=root.resolve(".env");
        Files.writeString(file,"""
            BH_EMAIL_PROVIDER=gmail-api
            BH_GMAIL_CLIENT_ID=client
            BH_GMAIL_CLIENT_SECRET=secret
            BH_GMAIL_FROM=sender@example.org
            SPRING_DATASOURCE_PASSWORD=test
            BALANCE_HUB_JWT_SECRET=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
            """);
        assertThrows(IllegalStateException.class,()->LocalSettings.read(backend));
        Files.writeString(file,"BH_GMAIL_REFRESH_TOKEN=refresh",StandardOpenOption.APPEND);
        assertEquals("gmail-api",LocalSettings.read(backend).get("balancehub.mail.provider"));
    }
}
