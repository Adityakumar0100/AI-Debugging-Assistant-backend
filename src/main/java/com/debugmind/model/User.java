package com.debugmind.model;

import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * User — MongoDB document for application users.
 *
 * Created/updated when a user logs in for the first time
 * via our /api/users/sync endpoint.
 *
 * We store the Clerk user ID as the primary identifier —
 * we never handle passwords or auth ourselves.
 *
 * Collection: users
 */
@Document(collection = "users")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    private String id;

    /** Clerk's unique user ID (format: "user_2XYZ...") */
    @Indexed(unique = true)
    private String clerkId;

    /** User's email (from Clerk) */
    @Indexed
    private String email;

    private String firstName;
    private String lastName;
    private String imageUrl;

    /** Subscription plan: free, pro, team */
    @Builder.Default
    private String plan = "free";

    /** Total debug sessions created */
    @Builder.Default
    private int totalSessions = 0;

    /** Total bugs fixed (sessions where AI found an issue) */
    @Builder.Default
    private int bugsFixed = 0;

    /** User's language preferences and settings */
    @Builder.Default
    private UserSettings settings = new UserSettings();

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    /** Last time this user made an AI request (for rate limiting) */
    private Instant lastActivityAt;

    // ── Inner class: UserSettings ──────────────────────────────
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserSettings {
        @Builder.Default private String aiProvider    = "openai";
        @Builder.Default private String defaultMode   = "debug";
        @Builder.Default private String defaultLang   = "javascript";
        @Builder.Default private boolean notifications = true;
        @Builder.Default private String theme         = "dark";
    }
}
