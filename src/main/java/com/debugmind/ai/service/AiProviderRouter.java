package com.debugmind.ai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * AiProviderRouter — Routes AI requests to Gemini (primary) or OpenAI (fallback).
 *
 * DEFAULT PROVIDER: Gemini (free tier with gemini-1.5-flash)
 *
 * Change via AI_PROVIDER in secrets.properties:
 *   AI_PROVIDER=gemini   ← default (free)
 *   AI_PROVIDER=openai   ← paid ($0.01-0.05 per session)
 *
 * Automatic fallback: if Gemini fails after retries, tries OpenAI (if configured).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiProviderRouter {

    private final GeminiService geminiService;
    private final OpenAiService openAiService;

    // Defaults to "gemini" — override in secrets.properties
    @Value("${ai.provider:gemini}")
    private String activeProvider;

    @Value("${ai.max-retries:3}")
    private int maxRetries;

    /**
     * Route a chat request to the configured AI provider.
     * Retries with exponential backoff, then falls back to the other provider.
     */
    public String chat(String systemPrompt, String userMessage, List<Map<String, String>> history) {
        log.debug("AI request | provider={} | model={}", activeProvider, getActiveModel());

        // Try primary provider with retries
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                String response = callPrimary(systemPrompt, userMessage, history);
                if (response != null && !response.isBlank()) {
                    if (attempt > 1) log.info("AI succeeded on attempt {}", attempt);
                    return response;
                }
            } catch (Exception e) {
                log.warn("AI attempt {}/{} failed ({}): {}", attempt, maxRetries, activeProvider, e.getMessage());
                if (attempt < maxRetries) {
                    try {
                        // Exponential backoff: 1s, 2s, 4s
                        Thread.sleep(1000L * (1L << (attempt - 1)));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }

        // Primary failed — try fallback provider
        log.warn("Primary provider '{}' failed after {} attempts. Trying fallback...", activeProvider, maxRetries);
        try {
            return callFallback(systemPrompt, userMessage, history);
        } catch (Exception e) {
            log.error("Both AI providers failed: {}", e.getMessage());
            throw new RuntimeException(
                "AI service unavailable. " +
                (activeProvider.equals("gemini")
                    ? "Check your GEMINI_API_KEY in secrets.properties."
                    : "Check your OPENAI_API_KEY in secrets.properties.")
            );
        }
    }

    /** Single-turn request with no history */
    public String complete(String systemPrompt, String userMessage) {
        return chat(systemPrompt, userMessage, null);
    }

    /** Name of active provider */
    public String getActiveProvider() { return activeProvider; }

    /** Model name of active provider */
    public String getActiveModel() {
        return activeProvider.equals("gemini")
            ? geminiService.getModel()
            : "gpt-4-turbo-preview";
    }

    // ── Private ──────────────────────────────────────────────────────────────

    private String callPrimary(String system, String user, List<Map<String, String>> history) {
        return switch (activeProvider.toLowerCase()) {
            case "gemini" -> geminiService.chat(system, user, history);
            case "openai" -> openAiService.chat(system, user, history);
            default       -> throw new IllegalArgumentException("Unknown AI provider: " + activeProvider);
        };
    }

    private String callFallback(String system, String user, List<Map<String, String>> history) {
        // Use whichever provider is NOT the primary
        if (activeProvider.equals("gemini")) {
            log.info("Falling back to OpenAI...");
            return openAiService.chat(system, user, history);
        } else {
            log.info("Falling back to Gemini...");
            return geminiService.chat(system, user, history);
        }
    }
}
