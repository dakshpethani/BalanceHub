package com.balancehub;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/** Only the local dev profile reads the root file. Do not import arbitrary Spring settings. */
final class LocalSettings {
    private static final Set<String> KEYS = Set.of("BH_SMTP_HOST","BH_SMTP_USER","BH_SMTP_FROM",
            "BH_SMTP_PASSWORD","BH_MAIL_PROVIDER","BH_EMAIL_PROVIDER","BH_GMAIL_CLIENT_ID","BH_GMAIL_CLIENT_SECRET",
            "BH_GMAIL_REFRESH_TOKEN","BH_GMAIL_FROM","BALANCE_HUB_JWT_SECRET","SPRING_DATASOURCE_PASSWORD");

    static Map<String,Object> read(Path backend) {
        Path root=Files.isRegularFile(backend.resolve("backend/pom.xml")) ? backend : backend.getParent();
        if(root==null || !Files.isRegularFile(root.resolve("AGENTS.md")) || !Files.isRegularFile(root.resolve(".env")))
            throw new IllegalStateException("Missing BalanceHub root .env");
        Map<String,Object> settings=new HashMap<>();
        try {
            for(String line:Files.readAllLines(root.resolve(".env"))) {
                int pos=line.indexOf('=');
                if(pos<1) continue;
                String name=line.substring(0,pos).strip();
                if(!KEYS.contains(name)) continue;
                String value=line.substring(pos+1).strip();
                if(value.startsWith("\"") || value.startsWith("'")) {
                    if(value.length()<2 || !value.endsWith(value.substring(0,1))) throw invalid(name);
                    value=value.substring(1,value.length()-1);
                }
                if(settings.putIfAbsent(name,value)!=null) throw invalid(name);
            }
        } catch(IOException ignored) { throw new IllegalStateException("Cannot read BalanceHub root .env"); }
        var provider=settings.getOrDefault("BH_EMAIL_PROVIDER",settings.getOrDefault("BH_MAIL_PROVIDER","smtp"));
        var prefix=switch(provider.toString()) {
            case "smtp" -> "BH_SMTP_";
            case "gmail-api" -> "BH_GMAIL_";
            default -> throw invalid("BH_EMAIL_PROVIDER");
        };
        for(String name:KEYS) if((name.startsWith(prefix) || name.equals("BALANCE_HUB_JWT_SECRET")
                || name.equals("SPRING_DATASOURCE_PASSWORD")) && settings.getOrDefault(name,"").toString().isBlank())
            throw invalid(name);
        if("smtp".equals(provider)) {
            if(!"smtp.gmail.com".equals(settings.get("BH_SMTP_HOST"))) throw invalid("BH_SMTP_HOST");
            if(!settings.get("BH_SMTP_USER").equals(settings.get("BH_SMTP_FROM"))) throw invalid("BH_SMTP_USER / BH_SMTP_FROM");
        }
        try {
            if(Base64.getDecoder().decode((String)settings.get("BALANCE_HUB_JWT_SECRET")).length<32)
                throw invalid("BALANCE_HUB_JWT_SECRET");
        } catch(IllegalArgumentException bad) { throw invalid("BALANCE_HUB_JWT_SECRET"); }
        settings.put("balancehub.mail.provider",provider);
        settings.put("spring.datasource.username","balancehub_app");
        settings.put("spring.datasource.url","jdbc:postgresql://127.0.0.1:5435/balancehub");
        settings.put("spring.datasource.password",settings.get("SPRING_DATASOURCE_PASSWORD"));
        settings.put("server.address","127.0.0.1");
        return settings;
    }

    static void install(ConfigurableEnvironment env) {
        if(env.matchesProfiles("prod") && (env.matchesProfiles("dev | test | local-inbox") ||
                !env.matchesProfiles("smtp-inbox") || !"gmail-api".equals(env.getProperty("BH_EMAIL_PROVIDER")) ||
                !"gmail-api".equals(env.getProperty("balancehub.mail.provider"))))
            throw new IllegalStateException("Production requires BH_EMAIL_PROVIDER=gmail-api with real email only");
        if(!env.matchesProfiles("dev")) return;
        if(env.matchesProfiles("prod | local-inbox | test") || !env.matchesProfiles("smtp-inbox"))
            throw new IllegalStateException("Local dev requires smtp-inbox only");
        env.getPropertySources().addFirst(new MapPropertySource("BalanceHub local",read(Path.of("").toAbsolutePath())));
    }

    private static IllegalStateException invalid(String key) {
        return new IllegalStateException("Missing or invalid "+key+" in root .env");
    }
}
