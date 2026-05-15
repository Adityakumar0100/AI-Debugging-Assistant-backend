package com.debugmind.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DebugRequest — DTO for incoming AI analysis requests.
 *
 * Sent from frontend when user submits code for analysis.
 * Validated with Bean Validation annotations.
 */
@Data
public class DebugRequest {

    /** The code to analyze. Can be empty if only errorMessage provided. */
    @Size(max = 100_000, message = "Code too large (max 100KB)")
    private String code;

    /** Error message / stack trace */
    @Size(max = 10_000, message = "Error message too long (max 10KB)")
    private String errorMessage;

    /** Programming language (e.g., "java", "python") */
    @NotBlank(message = "Language is required")
    @Size(max = 50)
    private String language;

    /** AI mode: debug, optimize, security, explain, refactor, tests */
    @NotBlank(message = "AI mode is required")
    private String aiMode;

    /** Explanation level: beginner, intermediate, advanced */
    private String explainLevel = "intermediate";

    /** Existing session ID for follow-up messages */
    private String sessionId;

    /** File names of uploaded files to include in context */
    private java.util.List<String> fileNames;

    /** GitHub URL for repo analysis */
    private String githubUrl;
}
