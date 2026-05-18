package com.debugmind.ai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * AiProviderRouter — Routes all AI requests to Gemini.
 *
 * Simplified to use only Gemini (free tier).
 * No OpenAI dependency — no API key needed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiProviderRouter {

    private final GeminiService geminiService;

    /**
     * Send a chat request to Gemini with retry logic.
     */
    public String chat(String systemPrompt, String userMessage, List<Map<String, String>> history) {
        int maxRetries = 3;

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                String response = geminiService.chat(systemPrompt, userMessage, history);
                if (response != null && !response.isBlank()) {
                    if (attempt > 1) log.info("Gemini succeeded on attempt {}", attempt);
                    return response;
                }
            } catch (Exception e) {
                log.warn("Gemini attempt {}/{} failed: {}", attempt, maxRetries, e.getMessage());
                if (attempt < maxRetries) {
                    try {
                        // Exponential backoff: 1s, 2s, 4s
                        Thread.sleep(1000L * (1L << (attempt - 1)));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                } else {
                    throw new RuntimeException(
                            "Gemini failed after " + maxRetries + " attempts. " +
                                    "Check your GEMINI_API_KEY in secrets.properties. " +
                                    "Get a free key at: https://aistudio.google.com/app/apikey"
                    );
                }
            }
        }
        throw new RuntimeException("Gemini returned empty response. Please try again.");
    }

    /** Single-turn request with no history */
    public String complete(String systemPrompt, String userMessage) {
        return chat(systemPrompt, userMessage, null);
    }

    public String getActiveProvider() { return "gemini"; }

    public String getActiveModel() { return geminiService.getModel(); }
}