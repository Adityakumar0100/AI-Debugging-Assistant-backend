package com.debugmind.service;

import com.debugmind.ai.prompt.PromptBuilder;
import com.debugmind.ai.service.AiProviderRouter;
import com.debugmind.dto.request.DebugRequest;
import com.debugmind.dto.response.DebugResponse;
import com.debugmind.model.DebugSession;
import com.debugmind.repository.DebugSessionRepository;
import com.debugmind.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DebugService — Core AI Debugging Business Logic
 *
 * This service:
 *   1. Builds the AI prompt (via PromptBuilder)
 *   2. Calls OpenAI/Gemini (via OpenAiService)
 *   3. Parses the structured AI response
 *   4. Saves the session to MongoDB
 *   5. Updates user stats
 *   6. Returns the formatted response
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DebugService {

    private final PromptBuilder         promptBuilder;
    private final AiProviderRouter      aiProviderRouter;
    private final DebugSessionRepository sessionRepository;
    private final UserRepository        userRepository;

    // Regex patterns to extract structured data from AI response
    private static final Pattern CONFIDENCE_PATTERN = Pattern.compile("CONFIDENCE:\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEVERITY_PATTERN   = Pattern.compile("SEVERITY:\\s*(low|medium|high|critical)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SUMMARY_PATTERN    = Pattern.compile("##\\s*🔍\\s*Issue Summary\\s*\\n([^#]+)", Pattern.CASE_INSENSITIVE);

    /**
     * Main debug analysis — takes user's code/error and returns AI analysis.
     *
     * @param request   The debug request from the frontend
     * @param userId    Clerk user ID (from JWT)
     * @return          Structured debug response with AI analysis
     */
    public DebugResponse analyze(DebugRequest request, String userId) {
        log.info("🔍 Analyzing code | user={} | lang={} | mode={}",
            userId, request.getLanguage(), request.getAiMode());

        // ── Step 1: Build AI prompts ────────────────────────────────────────
        String systemPrompt = promptBuilder.buildSystemPrompt(
            request.getAiMode(),
            request.getExplainLevel()
        );

        String userPrompt = promptBuilder.buildUserPrompt(
            request.getCode(),
            request.getErrorMessage(),
            request.getLanguage(),
            request.getAiMode(),
            request.getExplainLevel(),
            request.getFileNames()
        );

        // ── Step 2: Get conversation history for follow-up messages ─────────
        List<Map<String, String>> history = new ArrayList<>();
        DebugSession existingSession = null;

        if (request.getSessionId() != null) {
            existingSession = sessionRepository
                .findByIdAndUserId(request.getSessionId(), userId)
                .orElse(null);

            if (existingSession != null) {
                // Convert MongoDB messages to OpenAI format
                for (DebugSession.Message msg : existingSession.getMessages()) {
                    Map<String, String> histMsg = new HashMap<>();
                    histMsg.put("role",    msg.getRole());
                    histMsg.put("content", msg.getContent());
                    history.add(histMsg);;
                }
            }
        }

        // ── Step 3: Call AI ─────────────────────────────────────────────────
        long startTime = System.currentTimeMillis();
        String aiResponse;

        try {
            aiResponse = aiProviderRouter.chat(systemPrompt, userPrompt, history.isEmpty() ? null : history);
        } catch (Exception e) {
            log.error("AI call failed for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("AI analysis failed: " + e.getMessage(), e);
        }

        long duration = System.currentTimeMillis() - startTime;
        log.info("✅ AI response received in {}ms for user {}", duration, userId);

        // ── Step 4: Parse structured data from AI response ──────────────────
        Integer confidence = extractConfidence(aiResponse);
        String  severity   = extractSeverity(aiResponse);
        String  summary    = extractSummary(aiResponse);

        // Clean the response: remove the metadata lines we extracted
        String cleanResponse = aiResponse
            .replaceAll("CONFIDENCE:\\s*\\d+\\s*", "")
            .replaceAll("SEVERITY:\\s*(low|medium|high|critical)\\s*", "")
            .trim();

        // ── Step 5: Save/update session in MongoDB ──────────────────────────
        DebugSession session;

        // User message to save
        DebugSession.Message userMessage = DebugSession.Message.builder()
            .role("user")
            .content(userPrompt)
            .aiMode(request.getAiMode())
            .aiProvider(aiProviderRouter.getActiveProvider())
            .aiModel(aiProviderRouter.getActiveModel())
            .build();

        // AI response message to save
        DebugSession.Message assistantMessage = DebugSession.Message.builder()
            .role("assistant")
            .content(cleanResponse)
            .aiMode(request.getAiMode())
            .aiProvider(aiProviderRouter.getActiveProvider())
            .aiModel(aiProviderRouter.getActiveModel())
            .confidence(confidence)
            .severity(severity)
            .build();

        if (existingSession != null) {
            // Add to existing session (follow-up message)
            existingSession.getMessages().add(userMessage);
            existingSession.getMessages().add(assistantMessage);
            session = sessionRepository.save(existingSession);
        } else {
            // Create new session
            List<DebugSession.Message> messages = new ArrayList<>();
            messages.add(userMessage);
            messages.add(assistantMessage);

            session = DebugSession.builder()
                .userId(userId)
                .summary(summary != null ? summary.trim() : "Debug Session — " + request.getLanguage())
                .language(request.getLanguage())
                .aiMode(request.getAiMode())
            .aiProvider(aiProviderRouter.getActiveProvider())
            .aiModel(aiProviderRouter.getActiveModel())
                .explainLevel(request.getExplainLevel())
                .code(request.getCode())
                .errorMessage(request.getErrorMessage())
                .messages(messages)
                .severity(severity)
                .confidenceScore(confidence)
                .build();

            session = sessionRepository.save(session);
        }

        // ── Step 6: Update user stats (non-blocking) ────────────────────────
        updateUserStats(userId, severity);

        // ── Step 7: Build and return response ───────────────────────────────
        return DebugResponse.builder()
            .sessionId(session.getId())
            .response(cleanResponse)
            .summary(summary)
            .severity(severity)
            .confidence(confidence)
            .language(request.getLanguage())
            .aiMode(request.getAiMode())
            .aiProvider(aiProviderRouter.getActiveProvider())
            .aiModel(aiProviderRouter.getActiveModel())
            .timestamp(Instant.now())
            .build();
    }

    /**
     * Analyze a GitHub repository URL.
     */
    public DebugResponse analyzeGithub(String githubUrl, String userId) {
        log.info("🔍 Analyzing GitHub repo: {} | user: {}", githubUrl, userId);

        String systemPrompt = promptBuilder.buildSystemPrompt("debug", "intermediate");
        String userPrompt   = promptBuilder.buildGithubPrompt(githubUrl);

        String aiResponse = aiProviderRouter.complete(systemPrompt, userPrompt);

        // Save as a session
        DebugSession session = DebugSession.builder()
            .userId(userId)
            .summary("GitHub Analysis: " + githubUrl)
            .language("multiple")
            .aiMode("debug")
            .githubUrl(githubUrl)
            .messages(List.of(
                DebugSession.Message.builder().role("assistant").content(aiResponse).build()
            ))
            .build();

        session = sessionRepository.save(session);

        return DebugResponse.builder()
            .sessionId(session.getId())
            .response(aiResponse)
            .summary("GitHub Repository Analysis")
            .timestamp(Instant.now())
            .build();
    }

    /**
     * Handle a follow-up chat message in an existing session.
     */
    public DebugResponse chat(String sessionId, String userMessage, String userId) {
        DebugSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
            .orElseThrow(() -> new RuntimeException("Session not found"));

        String systemPrompt = promptBuilder.buildSystemPrompt(session.getAiMode(), session.getExplainLevel());
        String followUp     = promptBuilder.buildFollowUpPrompt(userMessage);

        // Build history from session messages
        List<Map<String, String>> history = session.getMessages().stream()
            .map(msg -> {
                Map<String, String> m = new HashMap<>();
                m.put("role",    msg.getRole());
                m.put("content", msg.getContent());
                return m;
            }).toList();

        String aiResponse = aiProviderRouter.chat(systemPrompt, followUp, history);

        // Add messages to session
        session.getMessages().add(DebugSession.Message.builder().role("user").content(userMessage).build());
        session.getMessages().add(DebugSession.Message.builder().role("assistant").content(aiResponse).build());
        sessionRepository.save(session);

        return DebugResponse.builder()
            .sessionId(sessionId)
            .response(aiResponse)
            .timestamp(Instant.now())
            .build();
    }

    /**
     * Create a shareable link for a session.
     */
    public String shareSession(String sessionId, String userId) {
        DebugSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
            .orElseThrow(() -> new RuntimeException("Session not found"));

        if (session.getShareToken() == null) {
            session.setShareToken(UUID.randomUUID().toString().replace("-", "").substring(0, 12));
            session.setShared(true);
            sessionRepository.save(session);
        }

        return session.getShareToken();
    }

    // ── Private Helpers ────────────────────────────────────────────────────────

    /** Extract confidence score (0-100) from AI response text */
    private Integer extractConfidence(String response) {
        Matcher matcher = CONFIDENCE_PATTERN.matcher(response);
        if (matcher.find()) {
            try {
                int value = Integer.parseInt(matcher.group(1));
                return Math.max(0, Math.min(100, value)); // Clamp to 0-100
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** Extract severity level from AI response text */
    private String extractSeverity(String response) {
        Matcher matcher = SEVERITY_PATTERN.matcher(response);
        return matcher.find() ? matcher.group(1).toLowerCase() : null;
    }

    /** Extract one-line summary from the Issue Summary section */
    private String extractSummary(String response) {
        Matcher matcher = SUMMARY_PATTERN.matcher(response);
        if (matcher.find()) {
            String summary = matcher.group(1).trim();
            // Limit to first line and 150 chars
            String firstLine = summary.split("\n")[0].trim();
            return firstLine.length() > 150 ? firstLine.substring(0, 147) + "..." : firstLine;
        }
        return null;
    }

    /** Increment user's session and bug stats */
    private void updateUserStats(String userId, String severity) {
        try {
            userRepository.findByClerkId(userId).ifPresent(user -> {
                user.setTotalSessions(user.getTotalSessions() + 1);
                if (severity != null) {
                    user.setBugsFixed(user.getBugsFixed() + 1);
                }
                user.setLastActivityAt(Instant.now());
                userRepository.save(user);
            });
        } catch (Exception e) {
            // Non-critical — don't fail the request
            log.warn("Could not update user stats for {}: {}", userId, e.getMessage());
        }
    }
}
