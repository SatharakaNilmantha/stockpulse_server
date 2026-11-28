package com.userservice.userservice.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service  // Marks this class as a Spring service (bean)
public class JwtService {

    // ============ STEP 1: INJECT PROPERTIES ============
    // Reads jwt.secret from application.properties
    @Value("${jwt.secret}")
    private String secretKey;  // Secret key used to sign JWT tokens

    // Reads jwt.expiration from application.properties
    @Value("${jwt.expiration}")
    private long jwtExpiration;  // Token expiry time in milliseconds (24 hours = 86400000)

    @Value("${jwt.refresh-expiration:604800000}")   // default 7 days
    private long refreshExpiration;

    // ============ STEP 2: CREATE SIGNING KEY ============
    private Key getSignInKey() {
        // Convert secret string to bytes using UTF-8 encoding
        byte[] keyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
        // Create HMAC-SHA key from bytes
        return Keys.hmacShaKeyFor(keyBytes);
    }


    // ============ STEP 3: EXTRACT EMAIL FROM TOKEN ============
    public String extractEmail(String token) {
        // Claims::getSubject gets the 'sub' field (which stores email)
        return extractClaim(token, Claims::getSubject);
    }


    // ============ EXTRACT USER ID ============
    public Long extractUserId(String token) {
        return extractClaim(token, claims -> {
            Object v = claims.get("userId");
            return v == null ? null : Long.valueOf(v.toString());
        });
    }

    // ============ EXTRACT ROLES ============
    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        return extractClaim(token, claims -> (List<String>) claims.get("roles"));
    }

    // ============ STEP 4: GENERIC CLAIM EXTRACTION ============
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        // Get all claims from token
        final Claims claims = extractAllClaims(token);
        // Apply the resolver function to get specific claim
        return claimsResolver.apply(claims);
    }


    // ============ STEP 5: GENERATE TOKEN (SIMPLE) ============
    public String generateAccessToken(Long userId, String email, List<String> roles) {
        // Create empty claims map
        Map<String, Object> claims = new HashMap<>();

        // Create token with custom claims: userId, roles, and type
        claims.put("userId", userId);
        claims.put("roles", roles);
        claims.put("type", "access");
        return createToken(claims, email, jwtExpiration);
    }


    // ============ GENERATE REFRESH TOKEN ============
    public String generateRefreshToken(String email) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("type", "refresh");
        return createToken(claims, email, refreshExpiration);
    }

    // ============ LEGACY SIMPLE (kept for compatibility) ============
    public String generateToken(String email) {
        return createToken(new HashMap<>(), email, jwtExpiration);
    }


    // ============ STEP 6: CREATE TOKEN (CORE METHOD) ============
    private String createToken(Map<String, Object> claims, String subject ,long duration) {
        return Jwts.builder()
                // Step 1: Add custom claims (extra data)
                .setClaims(claims)

                // Step 2: Set subject (usually email/username)
                .setSubject(subject)

                // Step 3: Set issued time (current time)
                .setIssuedAt(new Date(System.currentTimeMillis()))

                // Step 4: Set expiration time (current + configured duration)
                .setExpiration(new Date(System.currentTimeMillis() + duration))

                // Step 5: Sign the token with secret key using HS256 algorithm
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)

                // Step 6: Build and return the compact token string
                .compact();
    }


    // ============ STEP 7: VALIDATE TOKEN ============
    public boolean isTokenValid(String token) {
        try {
            // Token is valid if it's not expired
            return !isTokenExpired(token);
        } catch (Exception e) {
            // Any exception means token is invalid
            return false;
        }
    }


    // ============ STEP 8: CHECK IF TOKEN IS EXPIRED ============
    private boolean isTokenExpired(String token) {
        // Compare expiration date with current time
        return extractExpiration(token).before(new Date());
    }


    // ============ STEP 9: EXTRACT EXPIRATION DATE ============
    private Date extractExpiration(String token) {
        // Use Claims::getExpiration to get 'exp' field
        return extractClaim(token, Claims::getExpiration);
    }


    // ============ STEP 10: EXTRACT ALL CLAIMS ============
    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                // Step 1: Set signing key for verification
                .setSigningKey(getSignInKey())
                // Step 2: Build the parser
                .build()
                // Step 3: Parse the token
                .parseClaimsJws(token)
                // Step 4: Get the payload (claims)
                .getBody();
    }
}