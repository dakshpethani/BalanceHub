package com.balancehub.config;

import com.balancehub.auth.Problems;
import com.balancehub.auth.Tokens;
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
    SecurityFilterChain securityFilterChain(HttpSecurity http, Tokens tokens, ObjectMapper json,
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
                    UUID user = tokens.verify(header.substring(7));
                    if (user != null) SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(user,null,List.of()));
                }
                chain.doFilter(req,res);
            }
        };
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(bearer, AnonymousAuthenticationFilter.class)
                // Auth POSTs use the origin + custom header policy. Other writes require bearer tokens.
                .csrf(csrf -> csrf.ignoringRequestMatchers(issueWrites).ignoringRequestMatchers(plan, auth, me, inbox+"/*/read",inbox+"/read-all", pairs + "/**", expenses,
                        transactions,payments,payments+"/*/confirm",payments+"/*/dispute",payments+"/*/reject",payments+"/*/cancel",
                        shares+"approve",shares+"reject",shares+"cancel"))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((req,res,ex) -> {
                            boolean account = req.getRequestURI().equals(plan) || req.getRequestURI().equals(inbox) || req.getRequestURI().startsWith(inbox+"/") || req.getRequestURI().startsWith(issues) || req.getRequestURI().startsWith(disputes)
                                    || req.getRequestURI().startsWith(corrections) || req.getRequestURI().equals(me) || req.getRequestURI().equals(pairs)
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
                        .requestMatchers(HttpMethod.GET,plan).authenticated()
                        .requestMatchers(HttpMethod.POST,plan).authenticated()
                        .requestMatchers(HttpMethod.GET,wallet,transactions).authenticated()
                        .requestMatchers(HttpMethod.POST,transactions).authenticated()
                        .requestMatchers(HttpMethod.GET,issues+"*/disputes",issues+"*/corrections").authenticated()
                        .requestMatchers(HttpMethod.POST,issueWrites).authenticated()
                        .requestMatchers(HttpMethod.GET,inbox,inbox+"/unread-count").authenticated()
                        .requestMatchers(HttpMethod.PATCH,inbox+"/*/read").authenticated()
                        .requestMatchers(HttpMethod.POST,inbox+"/read-all").authenticated()
                        .requestMatchers(HttpMethod.GET,me).authenticated()
                        .requestMatchers(HttpMethod.PATCH,me).authenticated()
                        .requestMatchers(HttpMethod.GET,pairs,pairs+"/*").authenticated()
                        .requestMatchers(HttpMethod.GET,expenses,expenses+"/*").authenticated()
                        .requestMatchers(HttpMethod.GET,payments,payments+"/*").authenticated()
                        .requestMatchers(HttpMethod.POST,payments,payments+"/*/confirm",payments+"/*/dispute",payments+"/*/reject",
                                payments+"/*/cancel").authenticated()
                        .requestMatchers(HttpMethod.GET,dashboard,activity,pairs+"/*/balance",pairs+"/*/activity").authenticated()
                        .requestMatchers(HttpMethod.POST,expenses,shares+"approve",shares+"reject",shares+"cancel").authenticated()
                        .requestMatchers(HttpMethod.POST,pairs+"/requests",pairs+"/*/accept",pairs+"/*/reject",
                                pairs+"/*/cancel",pairs+"/*/remove").authenticated()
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
