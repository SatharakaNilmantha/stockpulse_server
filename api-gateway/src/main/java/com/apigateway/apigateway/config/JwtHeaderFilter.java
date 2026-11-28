package com.apigateway.apigateway.config;

import java.util.Collection;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * ============================================================================
 * GLOBAL FILTER eka kiyanne mokakda?
 * ============================================================================
 * Gateway ekata enawa request okkomawa (user-service, inventory, order ... route eka mokakwath
 * wenna) meke pass wenawa. "GlobalFilter" kiyanne e okkoma routes walata ekama welawata
 * apply wena filter ekak. Route ekakin ekak wenama filter dala inna ona naha.
 *
 * Apita ona unne: token eka verify unata passe, user ge details (id, email, roles) downstream
 * services (inventory, order) walata yawanna. Eka thamai me filter eka karanne.
 *
 * Pawichchi karana widiya:
 *   1. class eka "implements GlobalFilter"   -> filter(...) method eka liyanna ona
 *   2. @Component dammama Spring ekama eka gateway ekata register karagannawa (wenama config ona naha)
 *   3. "implements Ordered" + getOrder() -> mokak kalin run wenna ona kiyala kiyanawa
 *
 * ============================================================================
 * Request eka yana yata (flow)
 * ============================================================================
 *   Client  --(Authorization: Bearer <token>)-->  [SecurityConfig: token verify]
 *                                                       |  (verify unoth user wa SecurityContext ekata danawa)
 *                                                       |
 *                                                       v
 *                                        [JwtHeaderFilter: me class eka]
 *                                          token eken id/email/roles gaththa
 *                                          X-User-Id / X-User-Email / X-User-Roles headers add karanawa
 *                                                       |
 *                                                       v
 *                                       inventory-service / order-service
 *                                       (e headers balala user wa therum ganna)
 *
 * Header walin yawana user details:
 *   X-User-Id    <- token eke claim "userId"
 *   X-User-Email <- token eke "sub" (user-service eka email eka subject widiyata danne)
 *   X-User-Roles <- token eke claim "roles" (comma walin, e.g. "BUYER" or "ADMIN,BUYER")
 *



/**
 * ============================================================================
 * WHAT IS A GLOBAL FILTER?
 * ============================================================================
 * Every request that reaches the gateway (to user-service, inventory, order, ... whichever
 * route it matches) passes through this class. A "GlobalFilter" is a filter that is applied
 * to ALL routes at once, so there is no need to attach a filter to each route separately.
 *
 * What we need here: after the token has been verified, forward the user's details
 * (id, email, roles) to the downstream services (inventory, order). That is this filter's job.
 *
 * How to use one:
 *   1. Declare the class as "implements GlobalFilter" and write the filter(...) method.
 *   2. Annotate it with @Component. Spring then registers it with the gateway automatically
 *      (no extra configuration needed).
 *   3. "implements Ordered" + getOrder() controls when it runs relative to other filters.
 *
 * ============================================================================
 * Request flow
 * ============================================================================
 *   Client  --(Authorization: Bearer <token>)-->  [SecurityConfig: verifies the token]
 *                                                       |  (if valid, stores the user in the SecurityContext)
 *                                                       |
 *                                                       v
 *                                        [JwtHeaderFilter: this class]
 *                                          reads id/email/roles from the token and adds
 *                                          X-User-Id / X-User-Email / X-User-Roles headers
 *                                          (plus X-Gateway-Secret)
 *                                                       |
 *                                                       v
 *                                       inventory-service / order-service
 *                                       (read those headers to know who the user is)
 *
 * User details forwarded as headers:
 *   X-User-Id    <- token claim "userId"
 *   X-User-Email <- token "sub" (user-service stores the email as the subject)
 *   X-User-Roles <- token claim "roles" (comma separated, e.g. "BUYER" or "ADMIN,BUYER")
 *

 * Anti-spoofing: any X-User-* headers sent by the client are removed first (mutate())
 * h.remove(...) calls in mutate()). Without that, an attacker could send
 * "X-User-Roles: ADMIN" and pretend to be an admin.
 *
 *Anti-spoofing: client yawana X-User-* headers okkoma mulinma ain karanawa (mutate() eke
 *h.remove(...)). Eka nathnam, hacker kenek "X-User-Roles: ADMIN" kiyala header ekak yawala admin wenna puluwan.
 *
 */

@Component   // Tells Spring this is a bean, so the gateway registers it automatically
public class JwtHeaderFilter implements GlobalFilter, Ordered {

    // A shared "secret password" known only to the gateway and the downstream services
    // (gateway.secret in application.properties).
    // The gateway sends it to the services in an X-Gateway-Secret header and the services
    // verify it. Requests without it (e.g. direct calls to port 8082) are not trusted.
    @Value("${gateway.secret}")
    private String gatewaySecret;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        // ReactiveSecurityContextHolder = the reactive (WebFlux) way to ask "who is the logged-in user?"
        // (like SecurityContextHolder in servlet apps, but reactive)
        return ReactiveSecurityContextHolder.getContext()

                .map(SecurityContext::getAuthentication)

                // Only keep requests that were authenticated with a JWT.
                // permitAll requests such as /api/auth/login carry no token, so they are skipped here.

                .filter(auth -> auth instanceof JwtAuthenticationToken)
                .cast(JwtAuthenticationToken.class)

                // Token present: build a new request with the user headers added
                .map(auth -> mutate(exchange, auth.getToken()))

                // No token (e.g. login): just strip any client-sent X-User-* headers (jwt = null)
                .defaultIfEmpty(mutate(exchange, null))

                // Pass the new request on to the next filter / the target service
                .flatMap(chain::filter);
    }

    /** Copies the request and sets the X-User-* headers from scratch. */
    private ServerWebExchange mutate(ServerWebExchange exchange, Jwt jwt) {
        ServerHttpRequest request = exchange.getRequest().mutate().headers(h -> {

            // 1) Remove any X-User-* headers the client sent (anti-spoofing)
            h.remove("X-User-Id");
            h.remove("X-User-Email");
            h.remove("X-User-Roles");

            // Secret header the services use to confirm the request really came from the gateway
            // (if the client sent one too, .set() overwrites it)
            h.set("X-Gateway-Secret", gatewaySecret);

            // 2) Set the real values from the verified token
            if (jwt != null) {
                h.set("X-User-Id", String.valueOf(jwt.getClaims().get("userId")));
                h.set("X-User-Email", String.valueOf(jwt.getSubject()));
                h.set("X-User-Roles", roles(jwt));
            }
        }).build();
        return exchange.mutate().request(request).build();
    }

    /** Converts the "roles" claim (a list) into a comma separated string such as "ADMIN,BUYER". */
    private String roles(Jwt jwt) {
        Object roles = jwt.getClaims().get("roles");
        if (roles instanceof Collection<?> c) {
            return c.stream().map(String::valueOf).collect(Collectors.joining(","));
        }
        return roles != null ? roles.toString() : "";
    }

    /**
     * Filter order. A lower (negative) number runs earlier.
     * -1 makes this run before the gateway's other filters (such as routing).
     * (The token check itself happens even earlier, in the Spring Security WebFilter chain,
     *  so the user is already in the SecurityContext when this filter runs.)
     */
    @Override
    public int getOrder() {
        return -1;
    }
}