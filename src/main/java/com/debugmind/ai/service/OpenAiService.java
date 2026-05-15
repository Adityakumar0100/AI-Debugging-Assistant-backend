package com.debugmind.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * OpenAiService — Sends requests to OpenAI's Chat Completions API.
 *
 * Model: GPT-4 Turbo (configurable via OPENAI_MODEL env var)
 * API docs: https://platform.openai.com/docs/api-reference/chat
 *
 * Why OkHttp instead of Spring AI?
 *   - Direct control over request/response
 *   - Easier streaming implementation
 *   - No extra dependencies or abstraction layers
 *   - Easier to switch to Gemini with same pattern
 */
@Slf4j
@Service
public class OpenAiService {

    private static final String OPENAI_API_URL = "https://api.openai.com/v1/chat/completions";

    @Value("${OPENAI_API_KEY}")
    private String apiKey;

    @Value("${ai.openai.model:gpt-4-turbo-preview}")
    private String model;

    @Value("${ai.openai.max-tokens:4096}")
    private int maxTokens;

    @Value("${ai.openai.temperature:0.3}")
    private double temperature;

    @Value("${ai.timeout-seconds:60}")
    private int timeoutSeconds;

    private OkHttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void init() {
        // Build OkHttpClient with custom timeouts
        // AI responses can be slow (10-30 seconds for GPT-4)
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(30))
            .readTimeout(Duration.ofSeconds(timeoutSeconds))
            .writeTimeout(Duration.ofSeconds(30))
            .build();

        log.info("✅ OpenAI Service initialized with model: {}", model);
    }

    /**
     * Sends a chat completion request to OpenAI.
     *
     * @param systemPrompt  The AI's "personality" and instructions
     * @param userMessage   The actual code/error to analyze
     * @param history       Previous messages for context (for follow-ups)
     * @return              The AI's response text
     */
    public String chat(String systemPrompt, String userMessage, List<Map<String, String>> history) {
        try {
            // ── Build request body ─────────────────────────────────────
            ObjectNode requestBody = objectMapper.createObjectNode();
            requestBody.put("model",       model);
            requestBody.put("max_tokens",  maxTokens);
            requestBody.put("temperature", temperature);

            // Messages array: system + history + current user message
            ArrayNode messages = requestBody.putArray("messages");

            // 1. System message (AI persona/instructions)
            ObjectNode systemMsg = messages.addObject();
            systemMsg.put("role",    "system");
            systemMsg.put("content", systemPrompt);

            // 2. Conversation history (for follow-up messages)
            if (history != null) {
                for (Map<String, String> msg : history) {
                    ObjectNode histMsg = messages.addObject();
                    histMsg.put("role",    msg.get("role"));
                    histMsg.put("content", msg.get("content"));
                }
            }

            // 3. Current user message
            ObjectNode userMsg = messages.addObject();
            userMsg.put("role",    "user");
            userMsg.put("content", userMessage);

            String requestJson = objectMapper.writeValueAsString(requestBody);
            log.debug("Sending request to OpenAI: model={}, messages={}", model, messages.size());

            // ── Build HTTP request ────────────────────────────────────
            Request request = new Request.Builder()
                .url(OPENAI_API_URL)
                .post(RequestBody.create(requestJson, MediaType.parse("application/json")))
                .addHeader("Authorization",  "Bearer " + apiKey)
                .addHeader("Content-Type",   "application/json")
                .addHeader("User-Agent",     "DebugMind-AI/1.0")
                .build();

            // ── Execute request ───────────────────────────────────────
            try (Response response = httpClient.newCall(request).execute()) {
                String responseBody = response.body() != null ? response.body().string() : "";

                if (!response.isSuccessful()) {
                    log.error("OpenAI API error: status={}, body={}", response.code(), responseBody);
                    return handleApiError(response.code(), responseBody);
                }

                // ── Parse response ────────────────────────────────────
                JsonNode jsonResponse = objectMapper.readTree(responseBody);

                // Extract the AI's response text from choices[0].message.content
                JsonNode choices = jsonResponse.get("choices");
                if (choices == null || choices.isEmpty()) {
                    log.error("OpenAI returned empty choices: {}", responseBody);
                    return "❌ AI returned an empty response. Please try again.";
                }

                String content = choices.get(0)
                    .path("message")
                    .path("content")
                    .asText();

                // Log token usage for monitoring
                JsonNode usage = jsonResponse.get("usage");
                if (usage != null) {
                    log.info("OpenAI tokens used: prompt={}, completion={}, total={}",
                        usage.path("prompt_tokens").asInt(),
                        usage.path("completion_tokens").asInt(),
                        usage.path("total_tokens").asInt()
                    );
                }

                return content;
            }

        } catch (IOException e) {
            log.error("Network error calling OpenAI: {}", e.getMessage());
            throw new RuntimeException("Failed to connect to AI service: " + e.getMessage(), e);
        }
    }

    /**
     * Simple single-turn request (no conversation history).
     * Used for quick analyses.
     */
    public String complete(String systemPrompt, String userMessage) {
        return chat(systemPrompt, userMessage, null);
    }

    /**
     * Handle different OpenAI error codes with user-friendly messages.
     */
    private String handleApiError(int statusCode, String responseBody) {
        return switch (statusCode) {
            case 401 -> "❌ OpenAI API key is invalid. Please check your OPENAI_API_KEY in secrets.properties.";
            case 429 -> "⏳ AI rate limit reached. Please wait a moment and try again.";
            case 500 -> "❌ OpenAI server error. This is temporary — please try again in a few seconds.";
            case 503 -> "⚠️ OpenAI is temporarily unavailable. Please try again in a few minutes.";
            default  -> "❌ AI service error (" + statusCode + "). Please try again.";
        };
    }
}
