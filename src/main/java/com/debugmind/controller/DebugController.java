package com.debugmind.controller;

import com.debugmind.dto.request.DebugRequest;
import com.debugmind.dto.response.DebugResponse;
import com.debugmind.security.ClerkUserPrincipal;
import com.debugmind.service.DebugService;
import com.debugmind.service.FileUploadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * DebugController — REST endpoints for AI debugging features.
 *
 * All routes require authentication (defined in SecurityConfig).
 * The @AuthenticationPrincipal annotation injects the logged-in user.
 *
 * Endpoints:
 *   POST /api/debug/analyze      — Analyze code/error with AI
 *   POST /api/debug/chat/{id}    — Follow-up message in session
 *   POST /api/debug/github       — Analyze GitHub repo
 *   POST /api/debug/upload       — Upload file
 *   POST /api/debug/share/{id}   — Create share link
 */
@Slf4j
@RestController
@RequestMapping("/api/debug")
@RequiredArgsConstructor
public class DebugController {

    private final DebugService      debugService;
    private final FileUploadService fileUploadService;

    /**
     * POST /api/debug/analyze
     * Main endpoint: analyzes code with AI based on the request parameters.
     *
     * @param request   Validated request body with code, language, mode, etc.
     * @param principal Injected by Spring Security — the logged-in user
     * @return          AI analysis response with sessionId, response text, severity, confidence
     */
    @PostMapping("/analyze")
    public ResponseEntity<DebugResponse> analyze(
            @Valid @RequestBody DebugRequest request,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        log.info("📥 /api/debug/analyze | user={} | lang={} | mode={}",
            principal.getClerkId(), request.getLanguage(), request.getAiMode());

        // Validate: must have code or error message
        if ((request.getCode() == null || request.getCode().isBlank()) &&
            (request.getErrorMessage() == null || request.getErrorMessage().isBlank())) {
            return ResponseEntity.badRequest().build();
        }

        DebugResponse response = debugService.analyze(request, principal.getClerkId());
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/debug/chat/{sessionId}
     * Follow-up message in an existing debug session.
     *
     * @param sessionId  Existing session ID to continue
     * @param body       JSON with "message" field
     * @param principal  Logged-in user
     */
    @PostMapping("/chat/{sessionId}")
    public ResponseEntity<DebugResponse> chat(
            @PathVariable String sessionId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        String message = body.get("message");
        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        DebugResponse response = debugService.chat(sessionId, message, principal.getClerkId());
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/debug/github
     * Analyzes a GitHub repository URL.
     *
     * @param body      JSON with "url" field
     * @param principal Logged-in user
     */
    @PostMapping("/github")
    public ResponseEntity<DebugResponse> analyzeGithub(
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        String url = body.get("url");
        if (url == null || url.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        DebugResponse response = debugService.analyzeGithub(url, principal.getClerkId());
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/debug/upload
     * Upload a file for analysis.
     * Accepts multipart/form-data with "file" field.
     *
     * @param file      The uploaded file
     * @param principal Logged-in user
     * @return          File metadata including fileId for referencing later
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadFile(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                .body(Map.of("error", "No file provided"));
        }

        var uploadResult = fileUploadService.uploadFile(file, principal.getClerkId());

        return ResponseEntity.ok(Map.of(
            "fileId",       uploadResult.getId(),
            "fileName",     uploadResult.getOriginalName(),
            "fileSize",     uploadResult.getFileSize(),
            "message",      "File uploaded successfully"
        ));
    }

    /**
     * POST /api/debug/share/{sessionId}
     * Creates a shareable public link for a debug session.
     */
    @PostMapping("/share/{sessionId}")
    public ResponseEntity<Map<String, String>> shareSession(
            @PathVariable String sessionId,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        String shareToken = debugService.shareSession(sessionId, principal.getClerkId());
        return ResponseEntity.ok(Map.of(
            "shareToken", shareToken,
            "shareUrl",   "/debug/shared/" + shareToken
        ));
    }
}
