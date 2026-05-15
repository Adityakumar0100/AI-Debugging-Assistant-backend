package com.debugmind.security;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.security.Principal;
import java.util.Map;

/**
 * ClerkUserPrincipal — Represents an authenticated Clerk user.
 *
 * Stored in Spring's SecurityContext after JWT validation.
 * Can be injected into controllers via @AuthenticationPrincipal.
 *
 * Usage in controller:
 *   @GetMapping("/profile")
 *   public ResponseEntity<?> getProfile(@AuthenticationPrincipal ClerkUserPrincipal principal) {
 *       String userId = principal.getClerkId(); // e.g. "user_2abc123"
 *   }
 */
@Getter
@AllArgsConstructor
public class ClerkUserPrincipal implements Principal {

    /** Clerk's unique user ID. Format: "user_2XYZ..." */
    private final String clerkId;

    /** User's email address (may be null if not in JWT) */
    private final String email;

    /** All JWT claims — contains metadata like name, image URL, etc. */
    private final Map<String, Object> claims;

    @Override
    public String getName() {
        return clerkId;
    }

    /** Extracts user's first name from JWT claims if available */
    public String getFirstName() {
        return (String) claims.getOrDefault("first_name", null);
    }

    /** Extracts user's last name from JWT claims if available */
    public String getLastName() {
        return (String) claims.getOrDefault("last_name", null);
    }
}
