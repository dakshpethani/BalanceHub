package com.balancehub.config;

import com.balancehub.auth.Problems;
import com.balancehub.auth.Tokens;
import com.balancehub.auth.VerificationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, Tokens tokens, VerificationPolicy policy, ObjectMapper json, org.springframework.jdbc.core.JdbcTemplate db,
            @Value("${BALANCE_HUB_ALLOWED_ORIGINS}") Set<String> origins) throws Exception {
        if (origins.isEmpty() || origins.contains("*") || origins.contains("null"))
            throw new IllegalArgumentException("Explicit origins required");
        String me = "/api/v1/users/me";
        String pairs = "/api/v1/connections";
        String expenses = "/api/v1/expenses";
        String wallet="/api/v1/wallet", transactions=wallet+"/transactions";
        String payments = "/api/v1/settlements";
        String shares = expenses + "/*/shares/*/";
        String disputes="/api/v1/disputes/", corrections="/api/v1/corrections/", issues="/api/v1/shares/";
        String[] issueWrites={issues+"*/disputes",issues+"*/corrections",disputes+"*/request-dismissal",
                disputes+"*/accept-dismissal",disputes+"*/reject-dismissal",corrections+"*/approve",
                corrections+"*/reject",corrections+"*/cancel"};
        String inbox="/api/v1/notifications";
        String plan="/api/v1/planning";
        String dashboard = "/api/v1/dashboard";
        String activity = "/api/v1/activity";
        String auth = "/api/v1/auth/**";
        var bearer = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                String header = req.getHeader("Authorization");
                if (header != null && header.startsWith("Bearer ")) {
                    var identity = tokens.verify(header.substring(7));
                    if (identity != null) {
                        Boolean verified=db.queryForObject("""
                            SELECT bool_or(u.email_verified_at IS NOT NULL) FROM refresh_sessions r JOIN users u ON u.id=r.user_id
                                WHERE r.user_id=? AND r.family_id=? AND r.revoked_at IS NULL
                                  AND r.expires_at>now() AND u.status='ACTIVE'
                            """,Boolean.class,identity.user(),identity.family());
                        if (verified!=null) {
                            var authorities=verified || !policy.required()
                                ? List.of(new SimpleGrantedAuthority("APP_ACCESS"))
                                : List.<SimpleGrantedAuthority>of();
                            SecurityContextHolder.getContext().setAuthentication(
                                UsernamePasswordAuthenticationToken.authenticated(identity.user(),null,authorities));
                        }
                    }
                }
                chain.doFilter(req,res);
            }
        };
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(bearer, AnonymousAuthenticationFilter.class)
                // Auth POSTs use the origin + custom header policy. Other writes require bearer tokens.
                .csrf(csrf -> csrf.ignoringRequestMatchers(issueWrites).ignoringRequestMatchers(plan, auth, me, me+"/verification", me+"/verification/confirm", inbox+"/*/read",inbox+"/email-preferences",inbox+"/read-all", pairs + "/**", expenses,
                        transactions,payments,payments+"/*/confirm",payments+"/*/dispute",payments+"/*/reject",payments+"/*/cancel",
                        shares+"approve",shares+"reject",shares+"cancel"))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((req,res,ex) -> {
                            boolean account = req.getRequestURI().equals(plan) || req.getRequestURI().equals(inbox) || req.getRequestURI().startsWith(inbox+"/") || req.getRequestURI().startsWith(issues) || req.getRequestURI().startsWith(disputes)
                                    || req.getRequestURI().startsWith(corrections) || req.getRequestURI().startsWith(me+"/verification") || req.getRequestURI().equals(me) || req.getRequestURI().equals(pairs)
                                    || req.getRequestURI().equals(wallet) || req.getRequestURI().equals(transactions) || req.getRequestURI().equals(payments) || req.getRequestURI().startsWith(payments+"/")
                                    || req.getRequestURI().equals(dashboard) || req.getRequestURI().equals(activity)
                                    || req.getRequestURI().startsWith(pairs + "/")
                                    || req.getRequestURI().equals(expenses) || req.getRequestURI().startsWith(expenses + "/");
                            reject(json,res,account ? 401 : 403);
                        })
                        .accessDeniedHandler((req,res,ex) -> reject(json,res,403)))
                .authorizeHttpRequests(access -> access
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, auth).access((principal, context) -> {
                            var req = context.getRequest();
                            String origin = req.getHeader("Origin");
                            return new AuthorizationDecision(origin != null && origins.contains(origin)
                                    && "1".equals(req.getHeader("X-BalanceHub")));
                        })
                        .requestMatchers(HttpMethod.GET,plan).hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,plan).hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.GET,wallet,transactions).hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,transactions).hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.GET,issues+"*/disputes",issues+"*/corrections").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,issueWrites).hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.GET,inbox,inbox+"/email-preferences",inbox+"/unread-count").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.PATCH,inbox+"/email-preferences",inbox+"/*/read").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,inbox+"/read-all").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,me+"/verification",me+"/verification/confirm").authenticated()
                        .requestMatchers(HttpMethod.GET,me).authenticated()
                        .requestMatchers(HttpMethod.PATCH,me).authenticated()
                        .requestMatchers(HttpMethod.GET,pairs,pairs+"/*").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.GET,expenses,expenses+"/*").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.GET,payments,payments+"/*").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,payments,payments+"/*/confirm",payments+"/*/dispute",payments+"/*/reject",
                                payments+"/*/cancel").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.GET,dashboard,activity,pairs+"/*/balance",pairs+"/*/activity").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,expenses,shares+"approve",shares+"reject",shares+"cancel").hasAuthority("APP_ACCESS")
                        .requestMatchers(HttpMethod.POST,pairs+"/requests",pairs+"/*/accept",pairs+"/*/reject",
                                pairs+"/*/cancel",pairs+"/*/remove").hasAuthority("APP_ACCESS")
                        .anyRequest().denyAll())
                .build();
    }

    private void reject(ObjectMapper json, HttpServletResponse res, int status) throws IOException {
        res.setStatus(status);
        res.setContentType("application/problem+json");
        json.writeValue(res.getOutputStream(), Problems.body(status,
                status == 401 ? "UNAUTHENTICATED" : "FORBIDDEN",List.of()));
    }
}
