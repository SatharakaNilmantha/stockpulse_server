package com.notificationservice.notificationservice.config;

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
 * Same approach as order-service / inventory-service:
 *   1. The API Gateway verifies the JWT and adds X-User-Id / X-User-Email / X-User-Roles + X-Gateway-Secret.
 *   2. GatewayHeaderFilter reads those headers and tells Spring Security who the user is
 *      (principal = email, credentials = user id (Long), authorities = ROLE_xxx).
 *   3. Controllers use @PreAuthorize("hasRole('ADMIN')") etc.
 * Requests that do not carry the correct X-Gateway-Secret (direct port access) stay unauthenticated -> 401.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${gateway.secret}")
    private String gatewaySecret;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf().disable()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .authorizeRequests()
                .antMatchers("/actuator/**").permitAll()
                .anyRequest().authenticated()
                .and()
                .exceptionHandling()
                .authenticationEntryPoint((req, res, e) -> res.sendError(HttpStatus.UNAUTHORIZED.value()))
                .and()
                .addFilterBefore(new GatewayHeaderFilter(gatewaySecret), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    static class GatewayHeaderFilter extends OncePerRequestFilter {

        private final byte[] secret;

        GatewayHeaderFilter(String secret) {
            this.secret = secret.getBytes(StandardCharsets.UTF_8);
        }

        private boolean fromGateway(HttpServletRequest request) {
            String given = request.getHeader("X-Gateway-Secret");
            return given != null && MessageDigest.isEqual(secret, given.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String email = request.getHeader("X-User-Email");
            String roles = request.getHeader("X-User-Roles");
            if (fromGateway(request) && email != null && !email.isBlank()) {
                List<SimpleGrantedAuthority> authorities = (roles == null || roles.isBlank())
                        ? List.of()
                        : Arrays.stream(roles.split(","))
                        .map(String::trim)
                        .filter(r -> !r.isEmpty())
                        .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                        .collect(Collectors.toList());
                // user id is kept in "credentials" (Long) - same convention as OrderController.getCurrentUserId()
                Long userId = null;
                String idHeader = request.getHeader("X-User-Id");
                if (idHeader != null) {
                    try {
                        userId = Long.valueOf(idHeader.trim());
                    } catch (NumberFormatException ignored) {
                        // leave null
                    }
                }
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(email, userId, authorities));
            }
            chain.doFilter(request, response);
        }
    }
}
