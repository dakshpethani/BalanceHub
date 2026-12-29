package com.balancehub.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

import static com.balancehub.auth.Problems.Failure;

@RestController
@RequestMapping("/api/v1")
@Profile({"local-inbox","smtp-inbox"})
class AccountActionController {
    private final AccountActions actions;
    private final AccountDelivery delivery;
    private final DeliveryJobs jobs;
    private final ClientAddress clients;
    private final AccountLimits limits;
    private final Accounts accounts;

    AccountActionController(ClientAddress clients, AccountActions actions, DeliveryJobs jobs, AccountDelivery delivery, AccountLimits limits, Accounts accounts) {
        this.actions=actions;
        this.delivery=delivery;
        this.jobs=jobs;
        this.clients=clients;
        this.limits=limits;
        this.accounts=accounts;
    }

    private void issue(UUID actor,String email,String ip) {
        String purpose=actor==null?"reset":"verify";
        limits.check("request:"+ip,20);
        limits.check(purpose+":"+email,4);
        if(!delivery.accepts(email)) return;
        if(delivery.queued()) jobs.request(actor,email,purpose);
        else {
            String code=actions.issue(actor,email,purpose);
            if(code!=null) delivery.send(purpose,email,code);
        }
    }

    record Request(@NotBlank @Email @Size(max=254) String email) {
        Request { email=AccountController.normalize(email); }
    }
    record Confirmation(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String code) {}
    record Reset(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String code,
                 @NotBlank @Size(max=72) String password) {}

    @PostMapping("/auth/recovery/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void request(@Valid @RequestBody Request form,HttpServletRequest request) {
        issue(null,form.email(),clients.of(request));
    }

    @PostMapping("/auth/recovery/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@Valid @RequestBody Reset form,HttpServletRequest request) {
        AccountController.checkPassword(form.password());
        limits.check("confirm:"+clients.of(request),30);
        actions.confirm(null,form.code(),form.password());
    }

    @PostMapping("/users/me/verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void requestVerification(@AuthenticationPrincipal UUID actor,HttpServletRequest request) {
        issue(actor,accounts.profile(actor).email(),clients.of(request));
    }

    @PostMapping("/users/me/verification/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verify(@AuthenticationPrincipal UUID actor,@Valid @RequestBody Confirmation form,HttpServletRequest request) {
        limits.check("confirm:"+clients.of(request),30);
        actions.confirm(actor,form.code(),null);
    }
}

@Service
@Profile({"local-inbox","smtp-inbox"})
class AccountActions {
    private final JdbcTemplate db;
    private final Accounts accounts;
    private final SecureRandom random=new SecureRandom();

    private final VerificationPolicy policy;
    AccountActions(JdbcTemplate db,Accounts accounts,VerificationPolicy policy) {
        this.db=db;
        this.accounts=accounts;
        this.policy=policy;
    }

    static String digest(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Transactional
    public String issue(UUID actor,String email,String purpose) {
        boolean reset=actor==null;
        List<UUID> ids=db.queryForList("""
                SELECT id FROM users WHERE status='ACTIVE' AND email=?
                AND (? OR email_verified_at IS NULL) FOR UPDATE
                """,UUID.class,email,reset);
        if(ids.isEmpty() || !reset && !ids.getFirst().equals(actor)) return null;
        UUID user=ids.getFirst();
        byte[] bytes=new byte[32];
        random.nextBytes(bytes);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
            INSERT INTO account_challenges(user_id,purpose,token_hash,expires_at)
            VALUES(?,?,?,clock_timestamp()+interval '15 minutes')
            ON CONFLICT(user_id,purpose) DO UPDATE SET
                token_hash=excluded.token_hash,expires_at=excluded.expires_at,used_at=NULL
            """,user,purpose.toUpperCase(Locale.ROOT),digest(code));
        return code;
    }

    @Transactional
    public void confirm(UUID actor,String code,String password) {
        boolean reset=actor==null;
        String purpose=reset?"RESET":"VERIFY";
        String hash=digest(code);
        // Match the user lock order used by login and refresh. Recheck the challenge after waiting.
        var ids=db.queryForList("""
            SELECT u.id FROM users u JOIN account_challenges c ON c.user_id=u.id
            WHERE u.status='ACTIVE' AND c.purpose=? AND c.token_hash=?
            AND c.used_at IS NULL AND c.expires_at>clock_timestamp() FOR UPDATE OF u
            """,UUID.class,purpose,hash);
        if(ids.isEmpty() || !reset && !ids.getFirst().equals(actor)) throw invalid();
        UUID user=ids.getFirst();
        if(db.update("""
            UPDATE account_challenges SET used_at=clock_timestamp()
            WHERE user_id=? AND purpose=? AND token_hash=? AND used_at IS NULL AND expires_at>clock_timestamp()
            """,user,purpose,hash)!=1) throw invalid();
        db.update("""
            UPDATE account_delivery SET next_attempt=NULL,delivery_status='CANCELLED'
            WHERE email_hash=(SELECT encode(sha256(convert_to(email,'UTF8')),'hex') FROM users WHERE id=?)
            AND next_attempt IS NOT NULL AND purpose IN ('verify','reset') AND (? OR purpose='verify')
            """,user,reset);
        if(reset) {
            db.update("UPDATE users SET password_hash=?,updated_at=now() WHERE id=?",accounts.encodePassword(password),user);
            db.update("UPDATE refresh_sessions SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",user);
            db.update("UPDATE account_challenges SET used_at=now() WHERE user_id=? AND used_at IS NULL",user);
            if(policy.deliveryMode().equals("email")) {
                // Commit the security notice with the password change. No activity opt-in is needed.
                db.update("""
                    INSERT INTO account_delivery(email_hash,purpose,actor,request_id,next_attempt)
                    SELECT encode(sha256(convert_to(email,'UTF8')),'hex'),'changed',id,?,clock_timestamp()
                    FROM users WHERE id=?
                    ON CONFLICT(email_hash,purpose) DO UPDATE SET actor=excluded.actor,
                    request_id=excluded.request_id,requested_at=excluded.requested_at,attempts=0,
                    next_attempt=excluded.next_attempt,delivery_status='QUEUED',failure_reason=NULL,accepted_at=NULL
                    """,UUID.randomUUID(),user);
            }
        } else {
            db.update("UPDATE users SET email_verified_at=now(),updated_at=now() WHERE id=?",user);
        }
        db.update("""
            INSERT INTO audit_logs(id,actor_id,action,resource_type,resource_id,request_id)
            VALUES(?,?,?,'USER',?,?)
            """,UUID.randomUUID(),user,reset?"PASSWORD_RESET":"EMAIL_VERIFIED",user,UUID.randomUUID().toString());
    }

    private Failure invalid() { return new Failure(400,"INVALID_OR_EXPIRED_CODE"); }
}
