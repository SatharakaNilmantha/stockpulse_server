package com.userservice.userservice.controller;

import com.userservice.userservice.dto.UserContactDto;
import com.userservice.userservice.entity.User;
import com.userservice.userservice.repository.UserReository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service-to-service endpoints used by notification-service (to get e-mail addresses / the managers).
 *
 * The API Gateway does NOT route /internal/**, so browsers/clients can never reach these through port 8080.
 * They are also protected by the X-Internal-Secret header (internal.secret in application.properties),
 * so direct calls to port 8081 without the secret get 403.
 */
@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    @Autowired
    private UserReository userReository;

    @Value("${internal.secret}")
    private String internalSecret;

    private boolean authorized(String given) {
        return given != null && MessageDigest.isEqual(
                internalSecret.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }

    // GET /internal/users/{id}
    @GetMapping("/{id}")
    public ResponseEntity<?> getContact(@PathVariable Long id,
                                        @RequestHeader(value = "X-Internal-Secret", required = false) String secret) {
        if (!authorized(secret)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        User user = userReository.findById(id).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found");
        }
        return ResponseEntity.ok(toContact(user));
    }

    // GET /internal/users/by-role/MANAGER  -> all ACTIVE users that have that role
    @GetMapping("/by-role/{role}")
    public ResponseEntity<?> getByRole(@PathVariable String role, @RequestHeader(value = "X-Internal-Secret", required = false) String secret) {
        if (!authorized(secret)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        List<UserContactDto> users = userReository.findActiveByRoleName(role.toUpperCase()).stream()
                .map(this::toContact)
                .collect(Collectors.toList());
        return ResponseEntity.ok(users);
    }

    private UserContactDto toContact(User u) {
        return new UserContactDto(u.getId(), u.getEmail(), u.getFullName());
    }
}
