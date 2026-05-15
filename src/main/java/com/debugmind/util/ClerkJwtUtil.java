package com.debugmind.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * ClerkJwtUtil — Validates JWT tokens issued by Clerk.
 *
 * How Clerk JWT validation works:
 *   1. Clerk signs JWTs with RSA private keys
 *   2. The matching public keys are available at Clerk's JWKS endpoint
 *   3. We fetch these public keys once (and cache them)
 *   4. We verify each incoming JWT signature against these public keys
 *
 * This is the industry-standard "asymmetric JWT" validation pattern.
 * We NEVER need Clerk's secret key — only the public keys.
 */
@Slf4j
@Component
public class ClerkJwtUtil {

    @Value("${CLERK_JWKS_URL}")
    private String clerkJwksUrl;

    @Value("${CLERK_ISSUER}")
    private String clerkIssuer;

    // Cache of publicKey by kid (key ID from JWT header)
    // Using ConcurrentHashMap for thread safety
    private final Map<String, PublicKey> publicKeyCache = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    /**
     * Called once after Spring creates this bean.
     * Pre-loads Clerk's public keys into memory.
     */
    @PostConstruct
    public void init() {
        try {
            refreshPublicKeys();
            log.info("✅ Clerk JWKS keys loaded successfully from {}", clerkJwksUrl);
        } catch (Exception e) {
            log.error("❌ Failed to load Clerk JWKS keys: {}", e.getMessage());
            log.error("   Check CLERK_JWKS_URL in secrets.properties");
        }
    }

    /**
     * Validates a JWT token and returns its claims if valid.
     *
     * @param  token   Raw JWT string (without "Bearer " prefix)
     * @return Claims  Map of JWT payload claims, or null if invalid
     */
    public Map<String, Object> validateAndGetClaims(String token) {
        try {
            // Extract the 'kid' (Key ID) from the JWT header
            // This tells us WHICH public key was used to sign this JWT
            String kid = extractKid(token);

            // Get the matching public key from cache
            PublicKey publicKey = publicKeyCache.get(kid);

            // If key not in cache, refresh (Clerk rotates keys occasionally)
            if (publicKey == null) {
                log.debug("Key '{}' not in cache, refreshing JWKS...", kid);
                refreshPublicKeys();
                publicKey = publicKeyCache.get(kid);
            }

            if (publicKey == null) {
                log.warn("No matching public key found for kid: {}", kid);
                return null;
            }

            // Verify the JWT signature and parse claims
            Jws<Claims> jws = Jwts.parser()
                .verifyWith(publicKey)           // Verify RSA signature
                .requireIssuer(clerkIssuer)      // Verify 'iss' matches Clerk issuer
                .build()
                .parseSignedClaims(token);

            // Return all claims as a Map
            return new HashMap<>(jws.getPayload());

        } catch (JwtException e) {
            log.debug("JWT validation failed: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            log.warn("Unexpected error validating JWT: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Fetches Clerk's public keys from the JWKS endpoint and caches them.
     *
     * JWKS (JSON Web Key Set) is a standard format for publishing public keys.
     * Clerk's JWKS URL is typically: https://your-app.clerk.accounts.dev/.well-known/jwks.json
     */
    private void refreshPublicKeys() throws IOException, InterruptedException {
        // Fetch JWKS JSON from Clerk
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(clerkJwksUrl))
            .timeout(Duration.ofSeconds(10))
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("JWKS endpoint returned: " + response.statusCode());
        }

        // Parse the JWKS JSON
        JsonNode jwks = objectMapper.readTree(response.body());
        JsonNode keys = jwks.get("keys");

        if (keys == null || !keys.isArray()) {
            throw new IOException("Invalid JWKS format: missing 'keys' array");
        }

        // Clear old keys and load new ones
        publicKeyCache.clear();

        for (JsonNode keyNode : keys) {
            try {
                String kid = keyNode.get("kid").asText();    // Key ID
                String kty = keyNode.get("kty").asText();    // Key type (should be "RSA")
                String n   = keyNode.get("n").asText();      // RSA modulus (base64url)
                String e   = keyNode.get("e").asText();      // RSA exponent (base64url)

                if (!"RSA".equals(kty)) {
                    log.warn("Skipping non-RSA key: {}", kid);
                    continue;
                }

                // Convert base64url-encoded values to BigIntegers
                BigInteger modulus  = new BigInteger(1, Base64.getUrlDecoder().decode(n));
                BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(e));

                // Build RSA public key
                RSAPublicKeySpec spec = new RSAPublicKeySpec(modulus, exponent);
                PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(spec);

                publicKeyCache.put(kid, publicKey);
                log.debug("Loaded public key: {}", kid);

            } catch (Exception ex) {
                log.warn("Failed to parse JWKS key: {}", ex.getMessage());
            }
        }

        log.info("Loaded {} Clerk public key(s)", publicKeyCache.size());
    }

    /**
     * Extracts the 'kid' (Key ID) from a JWT's header without full validation.
     * This tells us which public key to use for verification.
     */
    private String extractKid(String token) {
        // JWT format: header.payload.signature
        // Header is base64url-encoded JSON
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new JwtException("Invalid JWT format");
        }

        try {
            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode header = objectMapper.readTree(headerBytes);
            JsonNode kidNode = header.get("kid");
            if (kidNode == null) {
                throw new JwtException("JWT header missing 'kid' field");
            }
            return kidNode.asText();
        } catch (IOException e) {
            throw new JwtException("Failed to parse JWT header: " + e.getMessage());
        }
    }
}
