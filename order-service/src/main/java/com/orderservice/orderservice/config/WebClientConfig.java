package com.orderservice.orderservice.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

import javax.servlet.http.HttpServletRequest;

@Configuration
public class WebClientConfig {

    @Bean
    @LoadBalanced
    public WebClient.Builder webClientBuilder() {
        return WebClient.builder();
    }

    /**
     * Calls to the inventory service go THROUGH the API gateway (lb://apigateway via Eureka).
     *
     * Two things are needed for that to work:
     *  1. The base URL must be "http://apigateway" (NOT ".../api"). The paths used in OrderService
     *     already start with "/api/...", so ".../api" produced "/api/api/products/1" (no such route).
     *  2. The gateway rejects requests without a token (401). So the caller's own
     *     "Authorization: Bearer ..." header is forwarded on every inventory call.
     */
    @Bean
    public WebClient inventoryWebClient() {
        return webClientBuilder()
                .baseUrl("http://apigateway")
                .filter(forwardAuthorizationHeader())
                .build();
    }

    /** Copies the Authorization header of the request currently being handled onto the outgoing call. */
    private ExchangeFilterFunction forwardAuthorizationHeader() {
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes) {
                HttpServletRequest current = ((ServletRequestAttributes) attrs).getRequest();
                String auth = current.getHeader(HttpHeaders.AUTHORIZATION);
                if (auth != null) {
                    return reactor.core.publisher.Mono.just(
                            ClientRequest.from(request).header(HttpHeaders.AUTHORIZATION, auth).build());
                }
            }
            return reactor.core.publisher.Mono.just(request);
        });
    }
}
