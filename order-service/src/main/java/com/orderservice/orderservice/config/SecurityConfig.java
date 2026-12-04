package com.orderservice.orderservice.config;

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
 * order-service SECURITY (ALUTHEN ADD KALA)
 * ============================================================================
 * Kalin mekata SecurityConfig ekak thibbe naha. Ekata spring-boot-starter-security default rules
 * wala "okkoma request block" (401) wenawa, @PreAuthorize wadath karanne naha.
 *
 * Dan meka mehema wada karanawa:
 *   1. Token verify karanne Gateway (8080) eka. Me service eka token eka balanne NAHA.
 *   2. Gateway eka verify karapu user ge details X-User-Email / X-User-Roles headers walin yawanawa
 *      (api-gateway eke JwtHeaderFilter eka).
 *   3. Me class eke GatewayHeaderFilter eka e headers kiyawala Spring Security ta kiyanawa
 *      "me request eka ADMIN kenek eken awa" kiyala.
 *   4. ita passe controller eke @PreAuthorize("hasRole('ADMIN')") wage rules wada karanawa.
 *
 * Header eka nathnam (gateway eken nathuwa, ho login nathuwa) -> anyRequest().authenticated() nisa 401.
 *
 * DIRECT PORT PROTECTION: Gateway eka yawana X-Gateway-Secret header eka (gateway.secret) hari nam witharak
 * X-User-* headers trust karanawa. Direct port eken (e.g. localhost:8082) enawa nam secret eka naha,
 * ekanisa X-User-Roles: ADMIN header hadala yawuwath 401 enawa.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // Gateway eke gateway.secret ekama value eka (application.properties)
    @Value("${gateway.secret}")
    private String gatewaySecret;

    /** Security rules: /uploads, /actuator open; anith okkoma ta (gateway eken awapu) authenticated user kenek ona. */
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

    /** Request eke X-User-Email / X-User-Roles headers kiyawala, Spring Security eke "login una user" kenek widiyata set karanawa. */
    static class GatewayHeaderFilter extends OncePerRequestFilter {

        private final byte[] secret;

        GatewayHeaderFilter(String secret) {
            this.secret = secret.getBytes(StandardCharsets.UTF_8);
        }

        /** X-Gateway-Secret eka gateway ekata thiyena eka ekkama da kiyala balanawa (constant-time compare). */
        private boolean fromGateway(HttpServletRequest request) {
            String given = request.getHeader("X-Gateway-Secret");
            return given != null && MessageDigest.isEqual(secret, given.getBytes(StandardCharsets.UTF_8));
        }
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String email = request.getHeader("X-User-Email");
            String roles = request.getHeader("X-User-Roles");
            // Secret eka hari nam witharak X-User-* headers trust karanawa.
            // Direct port eken awa request walata secret naha -> authentication set wenne naha -> 401.
            if (fromGateway(request) && email != null && !email.isBlank()) {
                List<SimpleGrantedAuthority> authorities = (roles == null || roles.isBlank())
                        ? List.of()   // roles nathnam authorities nathi
                        : Arrays.stream(roles.split(","))
                                .map(String::trim)
                                .filter(r -> !r.isEmpty())
                                // "ADMIN" -> "ROLE_ADMIN" (hasRole('ADMIN') wada karanna ROLE_ prefix eka ona)
                                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                                .collect(Collectors.toList());
                // OrderController.getCurrentUserId() reads the user id from getCredentials() (as a Long),
                // so the id from the X-User-Id header must be stored there. (null credentials -> buyerId = null)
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
