package com.balancehub.auth;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TokensTest {
    @Test
    void verifiesAudienceIssuerExpiryAndIdentity() throws Exception {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        Tokens tokens = new Tokens(Base64.getEncoder().encodeToString(key));
        UUID user = UUID.randomUUID();
        UUID family=UUID.randomUUID();
        assertThat(tokens.verify(tokens.issue(user,family))).isEqualTo(new Tokens.Identity(user,family));
        var claims = new JWTClaimsSet.Builder().issuer("balancehub").audience("balancehub-api")
                .subject(user.toString()).claim("sid",family.toString()).expirationTime(new Date(System.currentTimeMillis()+60000)).build();
        for (var invalid : new JWTClaimsSet[]{
                new JWTClaimsSet.Builder(claims).expirationTime(new Date(0)).build(),
                new JWTClaimsSet.Builder(claims).issuer("other").build(),
                new JWTClaimsSet.Builder(claims).audience("other").build(),
                new JWTClaimsSet.Builder(claims).subject("invalid").build()}) {
            SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), invalid);
            token.sign(new MACSigner(key));
            assertThat(tokens.verify(token.serialize())).isNull();
        }
    }
}
