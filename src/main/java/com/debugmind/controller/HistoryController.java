package com.debugmind.controller;

import com.debugmind.dto.response.HistoryResponse;
import com.debugmind.model.DebugSession;
import com.debugmind.repository.DebugSessionRepository;
import com.debugmind.security.ClerkUserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * HistoryController — Debug session history API.
 *
 * GET    /api/history            — Get paginated session history
 * GET    /api/history/{id}       — Get single session
 * DELETE /api/history/{id}       — Delete a session
 * PATCH  /api/history/{id}/pin   — Toggle pin/unpin
 * GET    /api/history/search     — Search sessions
 */
@Slf4j
@RestController
@RequestMapping("/api/history")
@RequiredArgsConstructor
public class HistoryController {

    private final DebugSessionRepository sessionRepository;

    @GetMapping
    public ResponseEntity<Page<HistoryResponse>> getHistory(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<DebugSession> sessions = sessionRepository
            .findByUserIdOrderByCreatedAtDesc(principal.getClerkId(), pageable);

        Page<HistoryResponse> response = sessions.map(this::toHistoryResponse);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<DebugSession> getSession(
            @PathVariable String id,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        return sessionRepository.findByIdAndUserId(id, principal.getClerkId())
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteSession(
            @PathVariable String id,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        return sessionRepository.findByIdAndUserId(id, principal.getClerkId())
            .map(session -> {
                sessionRepository.delete(session);
                return ResponseEntity.ok(Map.of("message", "Session deleted"));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}/pin")
    public ResponseEntity<Map<String, Object>> togglePin(
            @PathVariable String id,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        return sessionRepository.findByIdAndUserId(id, principal.getClerkId())
            .map(session -> {
                session.setPinned(!session.isPinned());
                sessionRepository.save(session);
                return ResponseEntity.ok(Map.<String, Object>of("pinned", session.isPinned()));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/search")
    public ResponseEntity<Page<HistoryResponse>> search(
            @RequestParam String q,
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        Pageable pageable = PageRequest.of(page, 20);
        Page<DebugSession> sessions = sessionRepository
            .searchByUserIdAndKeyword(principal.getClerkId(), q, pageable);
        return ResponseEntity.ok(sessions.map(this::toHistoryResponse));
    }

    private HistoryResponse toHistoryResponse(DebugSession session) {
        String codePreview = null;
        if (session.getCode() != null && !session.getCode().isBlank()) {
            String code = session.getCode().trim();
            codePreview = code.length() > 150 ? code.substring(0, 147) + "..." : code;
        }
        return HistoryResponse.builder()
            .id(session.getId())
            .summary(session.getSummary())
            .language(session.getLanguage())
            .aiMode(session.getAiMode())
            .pinned(session.isPinned())
            .severity(session.getSeverity())
            .confidenceScore(session.getConfidenceScore())
            .codePreview(codePreview)
            .createdAt(session.getCreatedAt())
            .updatedAt(session.getUpdatedAt())
            .build();
    }
}
