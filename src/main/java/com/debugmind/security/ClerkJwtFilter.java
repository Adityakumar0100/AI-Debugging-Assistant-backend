package com.debugmind.security;

import com.debugmind.util.ClerkJwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * ClerkJwtFilter — Validates Clerk JWT tokens on every HTTP request.
 *
 * Flow:
 *   1. Extract "Bearer <token>" from Authorization header
 *   2. Parse and validate the JWT using Clerk's public JWKS keys
 *   3. Extract userId (Clerk user ID) and email from token claims
 *   4. Set the authenticated user in Spring's SecurityContext
 *   5. Continue the filter chain
 *
 * If the token is missing or invalid:
 *   - For protected routes: SecurityConfig will return 401
 *   - For public routes: the request continues without auth
 *
 * Extends OncePerRequestFilter: runs exactly once per request (not per dispatch)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClerkJwtFilter extends OncePerRequestFilter {

    private final ClerkJwtUtil clerkJwtUtil;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        try {
            // ── Step 1: Extract JWT from header ─────────────────────────
            String token = extractTokenFromHeader(request);

            if (token != null) {
                // ── Step 2: Validate and parse the JWT ──────────────────
                Map<String, Object> claims = clerkJwtUtil.validateAndGetClaims(token);

                if (claims != null) {
                    // ── Step 3: Extract user information from claims ─────
                    // Clerk stores the user ID in the 'sub' claim
                    String clerkUserId = (String) claims.get("sub");
                    // Email may be in different claim locations depending on Clerk config
                    String email = extractEmail(claims);

                    // ── Step 4: Create Spring Security Authentication object
                    // We store both clerkUserId and email as the principal
                    ClerkUserPrincipal principal = new ClerkUserPrincipal(clerkUserId, email, claims);

                    // Grant ROLE_USER to all authenticated users
                    UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                            principal,
                            null, // No credentials needed (JWT is the proof)
                            List.of(new SimpleGrantedAuthority("ROLE_USER"))
                        );

                    // Attach request details (IP, session ID) to the auth object
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                    // ── Step 5: Set in SecurityContext ───────────────────
                    // This tells Spring Security "this request is authenticated"
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    log.debug("✅ Authenticated user: {} | path: {}", clerkUserId, request.getRequestURI());
                }
            }

        } catch (Exception e) {
            // Don't stop the filter chain — SecurityConfig will handle 401 for protected routes
            log.warn("JWT validation failed for path {}: {}", request.getRequestURI(), e.getMessage());
            // Clear any partial auth state
            SecurityContextHolder.clearContext();
        }

        // ── Always continue the filter chain ────────────────────────────
        filterChain.doFilter(request, response);
    }

    /**
     * Extracts the JWT from the "Authorization: Bearer <token>" header.
     * Returns null if the header is missing or malformed.
     */
    private String extractTokenFromHeader(HttpServletRequest request) {
        String headerValue = request.getHeader("Authorization");

        // Check if header exists and starts with "Bearer "
        if (StringUtils.hasText(headerValue) && headerValue.startsWith("Bearer ")) {
            return headerValue.substring(7); // Remove "Bearer " prefix (7 chars)
        }

        return null;
    }

    /**
     * Extracts email from JWT claims.
     * Clerk puts email in different places depending on configuration.
     */
    @SuppressWarnings("unchecked")
    private String extractEmail(Map<String, Object> claims) {
        // Try direct email claim
        if (claims.containsKey("email")) {
            return (String) claims.get("email");
        }
        // Try nested in email_address claim
        if (claims.containsKey("email_address")) {
            return (String) claims.get("email_address");
        }
        return null;
    }

    /**
     * Skip JWT validation for these paths (they're public).
     * Optimization: don't even try to parse the JWT for public endpoints.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/actuator/")
            || path.equals("/")
            || path.startsWith("/api/public/");
    }
}
