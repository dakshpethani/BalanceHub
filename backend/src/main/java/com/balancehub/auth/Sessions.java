package com.balancehub.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

@Service
class Sessions {
    private final JdbcTemplate db;
    private final SecureRandom random = new SecureRandom();

    Sessions(JdbcTemplate db) { this.db = db; }

    record Session(UUID user, UUID family, Instant expiry, String value) {}

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    Session start(UUID user) {
        return insert(user, UUID.randomUUID(), Instant.now().plusSeconds(604800), UUID.randomUUID());
    }

    private Session insert(UUID user, UUID family, Instant expiry, UUID id) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
                INSERT INTO refresh_sessions(id,user_id,token_hash,family_id,expires_at)
                VALUES (?,?,?,?,?)
                """, id, user, hash(value), family, java.sql.Timestamp.from(expiry));
        return new Session(user, family, expiry, value);
    }

    @Transactional
    public Session consume(String value, boolean logout) {
        // Lock the user first, then re-read the session in a fresh READ COMMITTED snapshot.
        // Replaying an ancestor must also revoke a concurrently issued descendant.
        UUID user = db.query("""
                SELECT u.id FROM users u JOIN refresh_sessions r ON r.user_id=u.id
                WHERE r.token_hash=? AND u.status='ACTIVE' FOR UPDATE OF u
                """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, hash(value));
        if (user == null) return null;
        var rows = db.queryForList("""
                SELECT id,family_id,expires_at,revoked_at FROM refresh_sessions
                WHERE user_id=? AND token_hash=? FOR UPDATE
                """, user, hash(value));
        if (rows.isEmpty()) return null;
        var old=rows.getFirst();
        UUID family = (UUID) old.get("family_id");
        Instant expiry = ((java.sql.Timestamp) old.get("expires_at")).toInstant();
        db.update("""
                UPDATE refresh_sessions SET revoked_at=now()
                WHERE user_id=? AND family_id=? AND revoked_at IS NULL
                """, user, family);
        // Return normally so replay revocation commits before the controller emits 401.
        if (logout || old.get("revoked_at") != null || !expiry.isAfter(Instant.now())) return null;
        UUID next = UUID.randomUUID();
        Session result = insert(user, family, expiry, next);
        db.update("UPDATE refresh_sessions SET replaced_by_id=? WHERE id=?", next, old.get("id"));
        return result;
    }
}
