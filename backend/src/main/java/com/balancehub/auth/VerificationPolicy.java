package com.balancehub.auth;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class VerificationPolicy {
    private final Environment environment;

    public VerificationPolicy(Environment environment) {
        this.environment=environment;
        if (environment.matchesProfiles("smtp-inbox & local-inbox"))
            throw new IllegalStateException("Select exactly one delivery profile");
    }

    public String deliveryMode() {
        if (environment.matchesProfiles("smtp-inbox")) return "email";
        if (environment.matchesProfiles("local-inbox")) return "test";
        return "disabled";
    }

    public boolean required() {
        return environment.matchesProfiles("smtp-inbox") ||
            (environment.matchesProfiles("local-inbox") &&
             environment.getProperty("balancehub.require-verification",Boolean.class,false));
    }
}
