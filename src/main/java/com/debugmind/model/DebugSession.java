package com.debugmind.model;

import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * DebugSession — MongoDB document representing one AI debug session.
 *
 * A session is created when a user submits code/error for analysis.
 * Follow-up messages are stored in the messages list.
 *
 * Collection: debug_sessions
 */
@Document(collection = "debug_sessions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DebugSession {

    /** MongoDB auto-generated ID */
    @Id
    private String id;

    /** Clerk user ID who owns this session */
    @Indexed
    private String userId;

    /** One-line summary of the issue (AI-generated) */
    private String summary;

    /** Programming language of the analyzed code */
    @Indexed
    private String language;

    /** AI mode used: debug, optimize, security, explain, refactor, tests */
    private String aiMode;

    /** Explanation level: beginner, intermediate, advanced */
    private String explainLevel;

    /** The original code submitted by the user */
    private String code;

    /** Error message or stack trace (if provided) */
    private String errorMessage;

    /** GitHub URL (if analyzing a repo) */
    private String githubUrl;

    /** Full conversation: alternating user and AI messages */
    @Builder.Default
    private List<Message> messages = new ArrayList<>();

    /** IDs of uploaded files associated with this session */
    @Builder.Default
    private List<String> fileIds = new ArrayList<>();

    /** Is this session pinned by the user? */
    @Builder.Default
    private boolean pinned = false;

    /** Bug severity: low, medium, high, critical */
    private String severity;

    /** AI confidence score (0-100) */
    private Integer confidenceScore;

    /** Is this session shared publicly (via share link)? */
    @Builder.Default
    private boolean shared = false;

    /** Share token (used in share URL) */
    private String shareToken;

    /** Auto-set by @EnableMongoAuditing when document is created */
    @CreatedDate
    private Instant createdAt;

    /** Auto-set by @EnableMongoAuditing when document is updated */
    @LastModifiedDate
    private Instant updatedAt;

    // ──────────────────────────────────────────────────────────
    //  Inner Class: Message
    //  Represents a single turn in the conversation
    // ──────────────────────────────────────────────────────────

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Message {

        /** "user" or "assistant" */
        private String role;

        /** The message text (may include markdown) */
        private String content;

        /** AI mode for this specific message */
        private String aiMode;

        /** When this message was sent */
        @Builder.Default
        private Instant timestamp = Instant.now();

        /** AI confidence for this specific response */
        private Integer confidence;

        /** Detected severity for this response */
        private String severity;
    }
}
