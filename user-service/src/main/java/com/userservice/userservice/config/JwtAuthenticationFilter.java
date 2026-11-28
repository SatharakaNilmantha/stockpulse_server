package com.userservice.userservice.config;

import com.userservice.userservice.entity.Role;
import com.userservice.userservice.entity.User;
import com.userservice.userservice.repository.UserReository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

@Component  // Makes this a Spring bean
@RequiredArgsConstructor  // Creates constructor for final fields
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    // Injected dependencies
    @Autowired
    private final JwtService jwtService;  // For JWT operations

    @Autowired
    private final UserReository userReository;  // For database operations

    // ============ STEP 1: OVERRIDE FILTER METHOD ============
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {

        // ============ STEP 2: EXTRACT AUTHORIZATION HEADER ============

        // Get the Authorization header from the request
        final String authHeader = request.getHeader("Authorization");
        // Example: "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."


        // ============ STEP 3: CHECK IF HEADER EXISTS AND IS VALID ============
        // If no header or doesn't start with "Bearer ", continue to next filter
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;  // Exit - no token to process
        }


        // ============ STEP 4: EXTRACT JWT TOKEN ============
        // Remove "Bearer " prefix (7 characters) to get the actual token
        final String jwt = authHeader.substring(7);
        // Example: "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."


        // ============ STEP 5: EXTRACT EMAIL FROM TOKEN ============
        // Get email from the JWT token (stored in 'sub' field)
        final String email = jwtService.extractEmail(jwt);
        // Example: "john.doe@example.com"


        // ============ STEP 6: CHECK IF USER IS NOT ALREADY AUTHENTICATED ============
        // If email exists and user is not already authenticated
        if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {

            // ============ STEP 7: LOAD USER FROM DATABASE ============
            // Find user by email in database
            User user = userReository.findByEmail(email).orElse(null);

            // ============ STEP 8: VALIDATE TOKEN ============
            // Check if user exists and token is valid (not expired)
            if (user != null && jwtService.isTokenValid(jwt)) {

                // ============ STEP 9: CREATE AUTHORITIES ============
                // Convert user role to Spring Security authority
                // Role USER -> ROLE_USER (Spring Security convention)
                // ADD "ROLE_" PREFIX HERE
                List<SimpleGrantedAuthority> authorities = user.getRoles().stream()
                        .map(Role::getName)
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))  // Adds "ROLE_ADMIN"
                        .collect(Collectors.toList());

                // Example: ROLE_USER or ROLE_ADMIN

                // ============ STEP 10: CREATE AUTHENTICATION TOKEN ============
                // Create authentication object with user details
                // Parameters: principal (email), credentials (null), authorities
                UsernamePasswordAuthenticationToken authToken =
                        new UsernamePasswordAuthenticationToken(
                                user.getEmail(),  // Principal (user identifier)
                                user.getId(),     // Credentials (password - not needed)
                                authorities       // Granted authorities (roles)
                        );

                // ============ STEP 11: SET AUTHENTICATION IN CONTEXT ============
                // This makes the user authenticated for the current request
                SecurityContextHolder.getContext().setAuthentication(authToken);
                // Now the user is authenticated and can access protected resources
            }
        }


        // ============ STEP 12: CONTINUE FILTER CHAIN ============
        // Pass request to next filter or controller
        filterChain.doFilter(request, response);
    }
}