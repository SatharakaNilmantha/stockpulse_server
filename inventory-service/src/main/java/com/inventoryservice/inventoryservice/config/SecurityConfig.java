package com.inventoryservice.inventoryservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * ============================================================================
 * inventory-service SECURITY
 * ============================================================================
 *
 * How it works now:
 *   1. The Gateway (8080) verifies the token. This service does NOT verify tokens itself.
 *   2. The gateway forwards the verified user's details in X-User-Email / X-User-Roles headers
 *      (see JwtHeaderFilter in api-gateway).
 *   3. GatewayHeaderFilter (in this class) reads those headers and tells Spring Security
 *      "this request comes from a user with these roles".
 *   4. After that, rules such as @PreAuthorize("hasRole('ADMIN')") on the controllers work.
 *
 * If there is no header (request did not come through the gateway, or no login)
 * -> anyRequest().authenticated() returns 401.
 *
 * DIRECT PORT PROTECTION: the X-User-* headers are trusted only when the X-Gateway-Secret header
 * (gateway.secret) matches. A request sent straight to this service's port (e.g. localhost:8082)
 * does not have the secret, so even a forged "X-User-Roles: ADMIN" header gets a 401.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // Must be the same value as gateway.secret in the api-gateway (application.properties)
    @Value("${gateway.secret}")
    private String gatewaySecret;

    /** Security rules: /uploads and /actuator are open; everything else needs an authenticated user (set from the gateway headers). */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf().disable()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .authorizeRequests()
                .antMatchers("/uploads/**", "/actuator/**").permitAll()
                .anyRequest().authenticated()
                .and()
                .exceptionHandling()
                .authenticationEntryPoint((req, res, e) -> res.sendError(HttpStatus.UNAUTHORIZED.value()))
                .and()
                .addFilterBefore(new GatewayHeaderFilter(gatewaySecret), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** Reads the X-User-Email / X-User-Roles headers and sets them in Spring Security as the logged-in user. */
    static class GatewayHeaderFilter extends OncePerRequestFilter {

        private final byte[] secret;

        GatewayHeaderFilter(String secret) {
            this.secret = secret.getBytes(StandardCharsets.UTF_8);
        }

        /** Checks that X-Gateway-Secret equals the gateway's secret (constant-time comparison). */
        private boolean fromGateway(HttpServletRequest request) {
            String given = request.getHeader("X-Gateway-Secret");
            return given != null && MessageDigest.isEqual(secret, given.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String email = request.getHeader("X-User-Email");
            String roles = request.getHeader("X-User-Roles");

            // Trust the X-User-* headers only if the secret is correct.
            // Requests sent straight to this port have no secret -> no authentication is set -> 401. (not directly accessible localhost//8082)
            if (fromGateway(request) && email != null && !email.isBlank()) {
                List<SimpleGrantedAuthority> authorities = (roles == null || roles.isBlank())
                        ? List.of()   // no roles -> no authorities
                        : Arrays.stream(roles.split(","))
                        .map(String::trim)
                        .filter(r -> !r.isEmpty())
                        // "ADMIN" -> "ROLE_ADMIN" (hasRole('ADMIN') needs the ROLE_ prefix)
                        .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                        .collect(Collectors.toList());
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(email, null, authorities));
            }
            chain.doFilter(request, response);
        }
    }
}