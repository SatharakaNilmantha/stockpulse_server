package com.apigateway.apigateway.config;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtGrantedAuthoritiesConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import reactor.core.publisher.Mono;

/**
 * ============================================================================
 * GATEWAY SECURITY - how the token is checked
 * ============================================================================
 * The gateway is built on WebFlux (reactive), so it uses @EnableWebFluxSecurity
 * (not @EnableWebSecurity like user-service).
 *
 * How it works:
 *   1. A request arrives. /api/auth/**, /uploads/** and /actuator/** need no token (permitAll).
 *   2. Every other request (anyExchange) must carry "Authorization: Bearer <token>".
 *   3. The token is verified by jwtDecoder() (signature, expiry, type=access).
 *   4. If valid, the request continues to JwtHeaderFilter (a GlobalFilter), which adds the
 *        X-User-* headers and forwards the request to the target service.
 *   5. If invalid or missing, jsonEntryPoint() returns {"error":"Unauthorized",...} (HTTP 401).
 *      (This is where the "Unauthorized" JSON for /api/categories comes from.)
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    // Must be the same secret user-service uses to sign tokens (jwt.secret in application.properties)
    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${cors.allowed-origins:http://localhost:3000,http://localhost:5173}")
    private String[] allowedOrigins;

    /** Security rules: which paths require a token and which do not. */
    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        http
                // Stateless REST API with JWT, so CSRF protection, basic auth and form login are not needed
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                // Allow the React frontend (localhost:3000 / 5173); uses the corsConfigurationSource() bean below
                .cors(Customizer.withDefaults())
                .authorizeExchange(ex -> ex
                        // CORS preflight (OPTIONS) requests sent by the browser carry no token, so let them through
                        .pathMatchers(HttpMethod.OPTIONS).permitAll()
                        // Login/register, product images and actuator endpoints are public (no token needed)
                        .pathMatchers("/api/auth/**", "/uploads/**", "/actuator/**").permitAll()
                        // Everything else (e.g. /api/categories) requires a valid token
                        .anyExchange().authenticated())
                // When authentication is missing or fails, return the 401 JSON response
                .exceptionHandling(e -> e.authenticationEntryPoint(jsonEntryPoint()))
                // Enable Bearer-token authentication (the token is verified with the jwtDecoder() bean)
                .oauth2ResourceServer(o -> o
                        .authenticationEntryPoint(jsonEntryPoint())
                        .jwt(j -> j.jwtAuthenticationConverter(jwtAuthConverter())));
        return http.build();
    }

    /** user-service puts roles (e.g. "BUYER", "ADMIN") in the "roles" claim -> ROLE_BUYER, ROLE_ADMIN */
    private ReactiveJwtAuthenticationConverter jwtAuthConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        ReactiveJwtAuthenticationConverter converter = new ReactiveJwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new ReactiveJwtGrantedAuthoritiesConverterAdapter(authorities));
        return converter;
    }

    /** Clean JSON 401 instead of an empty body. */
    private ServerAuthenticationEntryPoint jsonEntryPoint() {
        return (exchange, ex) -> {
            var response = exchange.getResponse();
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            String body = "{\"error\":\"Unauthorized\",\"path\":\""
                    + exchange.getRequest().getPath().value() + "\"}";
            DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
            return response.writeWith(Mono.just(buffer));
        };
    }

    /**
     * Same as user-service JwtService: secret.getBytes(UTF_8), signed with HS256.
     * Only tokens with claim type=access are accepted (refresh tokens are rejected).
     */
    @Bean
    public ReactiveJwtDecoder jwtDecoder() {
        SecretKeySpec key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                .withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        OAuth2TokenValidator<Jwt> accessTokenOnly = jwt ->
                "access".equals(jwt.getClaimAsString("type"))
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Only access tokens are accepted", null));

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), accessTokenOnly));
        return decoder;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.asList(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}