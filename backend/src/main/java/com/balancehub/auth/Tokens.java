package com.balancehub.auth;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Component
public class Tokens {
    static final int TTL = 900;
    private final MACSigner signer;
    private final MACVerifier verifier;

    Tokens(@Value("${BALANCE_HUB_JWT_SECRET}") String secret) throws JOSEException {
        byte[] key = Base64.getDecoder().decode(secret);
        signer = new MACSigner(key);
        verifier = new MACVerifier(key);
    }

    String issue(UUID user) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder().issuer("balancehub").audience("balancehub-api")
                .subject(user.toString()).issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(TTL))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(signer);
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Signing unavailable");
        }
    }

    public UUID verify(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) return null;
            var claims = jwt.getJWTClaimsSet();
            if (!"balancehub".equals(claims.getIssuer()) || !claims.getAudience().contains("balancehub-api")
                    || claims.getExpirationTime() == null || !claims.getExpirationTime().after(new Date())
                    || claims.getSubject() == null) return null;
            return UUID.fromString(claims.getSubject());
        } catch (ParseException | JOSEException | IllegalArgumentException ignored) {
            return null;
        }
    }
}
