package com.notificationservice.notificationservice.services.serviceIMP;

import com.notificationservice.notificationservice.dto.UserContact;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Calls user-service's internal endpoints (/internal/users/**).
 * These paths are NOT routed by the API Gateway; they are protected by the X-Internal-Secret header.
 */
@Component
public class UserClient {

    private final RestTemplate restTemplate;

    @Value("${user-service.url:http://userservice}")
    private String baseUrl;

    @Value("${internal.secret}")
    private String internalSecret;

    public UserClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    private HttpEntity<Void> withSecret() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Internal-Secret", internalSecret);
        return new HttpEntity<>(headers);
    }

    /** One user (to find the e-mail address). Empty when user-service says 404. Other errors are thrown. */
    public Optional<UserContact> findById(Long userId) {
        try {
            UserContact user = restTemplate.exchange(baseUrl + "/internal/users/" + userId,
                    HttpMethod.GET, withSecret(), UserContact.class).getBody();
            return Optional.ofNullable(user);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /** All ACTIVE users with the given role (e.g. MANAGER). Errors are thrown so Kafka can retry. */
    public List<UserContact> findByRole(String role) {
        UserContact[] users = restTemplate.exchange(baseUrl + "/internal/users/by-role/" + role,
                HttpMethod.GET, withSecret(), UserContact[].class).getBody();
        return users == null ? List.of() : Arrays.asList(users);
    }
}
