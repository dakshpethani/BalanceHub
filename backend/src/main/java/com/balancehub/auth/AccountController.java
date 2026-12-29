package com.balancehub.auth;

import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static com.balancehub.auth.Problems.Failure;

@RestController
@RequestMapping("/api/v1")
class AccountController {
    private final Accounts accounts;
    private final Sessions sessions;
    private final Tokens tokens;
    private final boolean secure;
    private final ClientAddress clients;
    private final org.springframework.beans.factory.ObjectProvider<DeliveryJobs> jobs;
    private final VerificationPolicy policy;

    AccountController(Accounts accounts, Sessions sessions, Tokens tokens, ClientAddress clients,
                      org.springframework.beans.factory.ObjectProvider<DeliveryJobs> jobs,
                      VerificationPolicy policy,
                      @Value("${balancehub.secure-cookie:true}") boolean secure) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.tokens = tokens;
        this.secure = secure;
        this.clients = clients;
        this.jobs=jobs;
        this.policy=policy;
    }

    @PostMapping("/auth/recovery/mode")
    ResponseEntity<Map<String,String>> recoveryMode() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("mode",policy.deliveryMode()));
    }

    record Registration(@Email @NotBlank @Size(max=254) String email,
                        @NotBlank @Size(max=80) String displayName, @NotBlank String password) {
        Registration {
            email = normalize(email);
            displayName = displayName == null ? null : displayName.strip();
        }
    }
    record Login(@Email @NotBlank @Size(max=254) String email, @NotBlank String password) {
        Login { email = normalize(email); }
    }
    record Rename(@NotBlank @Size(max=80) String displayName) {}
    record Grant(String accessToken, String tokenType, int expiresIn, Accounts.User user) {}

    static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    static void checkPassword(String password) {
        if (password.codePointCount(0,password.length()) < 12 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new Failure(400, "VALIDATION_ERROR");
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    @org.springframework.transaction.annotation.Transactional
    public Accounts.User register(@Valid @RequestBody Registration form, HttpServletRequest request) {
        checkPassword(form.password());
        if (!SmtpDelivery.mailbox(form.email())) throw new Failure(400,"INVALID_EMAIL");
        var user=accounts.register(clients.of(request),form.email(),form.displayName(),form.password());
        if(policy.deliveryMode().equals("email")) jobs.getObject().enqueue(user.id(),user.email(),"verify");
        return user;
    }

    @PostMapping("/auth/login")
    Grant login(@Valid @RequestBody Login form, HttpServletRequest request, HttpServletResponse response) {
        checkPassword(form.password());
        return grant(accounts.login(clients.of(request),form.email(),form.password()),response);
    }

    @PostMapping("/auth/refresh")
    Grant refresh(@CookieValue(name="bh_refresh",defaultValue="") String value, HttpServletResponse response) {
        var session = sessions.consume(value,false);
        if (session == null) throw new Failure(401,"UNAUTHENTICATED");
        return grant(session,response);
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@CookieValue(name="bh_refresh",defaultValue="") String value, HttpServletResponse response) {
        sessions.consume(value,true);
        cookie(response,"",Duration.ZERO);
    }

    private Grant grant(Sessions.Session session, HttpServletResponse response) {
        var user = accounts.profile(session.user()).user();
        String access = tokens.issue(user.id(),session.family());
        cookie(response,session.value(),Duration.between(Instant.now(),session.expiry()));
        return new Grant(access,"Bearer",Tokens.TTL,user);
    }

    private void cookie(HttpServletResponse response, String value, Duration ttl) {
        response.addHeader(HttpHeaders.SET_COOKIE,ResponseCookie.from("bh_refresh",value)
                .httpOnly(true).secure(secure).sameSite("Lax").path("/api/v1/auth").maxAge(ttl).build().toString());
    }

    @GetMapping("/users/me")
    Accounts.Profile me(@AuthenticationPrincipal UUID actor) {
        return accounts.profile(actor);
    }

    @PatchMapping("/users/me")
    Accounts.Profile rename(@AuthenticationPrincipal UUID actor, @Valid @RequestBody Rename form) {
        return accounts.rename(actor,form.displayName().strip());
    }
}
