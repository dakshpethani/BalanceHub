package com.balancehub.auth;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Cache;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.balancehub.auth.Problems.Failure;

@Service
class Accounts {
    record User(UUID id, String email, String displayName, boolean emailVerified, boolean verificationRequired) {}
    record Profile(UUID id, String email, String displayName, Instant createdAt, boolean emailVerified, boolean verificationRequired) {
        User user() { return new User(id,email,displayName,emailVerified,verificationRequired); }
    }

    private final JdbcTemplate db;
    private final Sessions sessions;
    private final VerificationPolicy policy;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String dummy = encoder.encode(UUID.randomUUID().toString());
    private final Cache<String, AtomicInteger> attempts = Caffeine.newBuilder()
            .maximumSize(50000).expireAfterWrite(Duration.ofMinutes(15)).build();

    private final int registrations, logins, failures;

    Accounts(JdbcTemplate db, Sessions sessions, VerificationPolicy policy, @Value("${balancehub.limits.registrations:20}") int registrations,
             @Value("${balancehub.limits.logins:60}") int logins,
             @Value("${balancehub.limits.failures:5}") int failures) {
        this.db = db;
        this.sessions = sessions;
        this.policy = policy;
        this.registrations = registrations;
        this.logins = logins;
        this.failures = failures;
    }

    private void limit(String key, int max) {
        if (attempts.get(key, k -> new AtomicInteger()).incrementAndGet() > max)
            throw new Failure(429, "RATE_LIMITED");
    }

    User register(String ip, String email, String name, String password) {
        limit("register:" + ip, registrations);
        UUID id = UUID.randomUUID();
        int added = db.update("""
                INSERT INTO users(id,email,display_name,password_hash) VALUES (?,?,?,?)
                ON CONFLICT (email) DO NOTHING
                """, id, email, name, encoder.encode(password));
        if (added == 0) throw new Failure(409, "EMAIL_IN_USE");
        return new User(id,email,name,false,policy.required());
    }

    String encodePassword(String password) { return encoder.encode(password); }

    @org.springframework.transaction.annotation.Transactional
    public Sessions.Session login(String ip, String email, String password) {
        limit("login:" + ip, logins);
        String key = "account:" + email;
        limit(key, failures);
        var rows = db.queryForList("SELECT id,password_hash FROM users WHERE email=? AND status='ACTIVE'", email);
        String hash = rows.isEmpty() ? dummy : (String) rows.getFirst().get("password_hash");
        if (!encoder.matches(password,hash) || rows.isEmpty()) throw new Failure(401,"INVALID_CREDENTIALS");
        // Recheck after hashing under the same row lock as password reset.
        UUID id=(UUID) rows.getFirst().get("id");
        if (db.queryForList("SELECT id FROM users WHERE id=? AND status='ACTIVE' AND password_hash=? FOR UPDATE",
                UUID.class,id,hash).isEmpty()) throw new Failure(401,"INVALID_CREDENTIALS");
        attempts.invalidate(key);
        return sessions.start(id);
    }

    Profile profile(UUID actor) {
        return db.query("""
                SELECT id,email,display_name,created_at,email_verified_at IS NOT NULL FROM users WHERE id=? AND status='ACTIVE'
                """, (rs,i) -> new Profile(actor,rs.getString("email"),rs.getString("display_name"),
                rs.getTimestamp("created_at").toInstant(),rs.getBoolean(5),policy.required()), actor).stream().findFirst()
                .orElseThrow(() -> new Failure(401,"UNAUTHENTICATED"));
    }

    Profile rename(UUID actor, String name) {
        db.update("UPDATE users SET display_name=?, updated_at=now() WHERE id=? AND status='ACTIVE'", name, actor);
        return profile(actor);
    }
}
