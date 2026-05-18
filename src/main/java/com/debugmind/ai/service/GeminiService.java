package com.debugmind.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * GeminiService — Google Gemini AI integration (PRIMARY provider).
 *
 * Model: gemini-1.5-flash (FREE tier)
 *   - 15 requests/minute free
 *   - 1,500 requests/day free
 *   - 1M tokens/minute free
 *
 * Get a FREE API key: https://aistudio.google.com/app/apikey
 *
 * Supports:
 *   - System instructions (AI persona)
 *   - Multi-turn conversation history
 *   - Safety setting overrides for dev use cases
 */
@Slf4j
@Service
public class GeminiService {

    private static final String GEMINI_API_BASE =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    @Value("${GEMINI_API_KEY:}")
    private String apiKey;

    @Value("${ai.gemini.model:gemini-2.0-flash}")
    private String model;

    @Value("${ai.timeout-seconds:60}")
    private int timeoutSeconds;

    @Value("${ai.gemini.max-tokens:4096}")
    private int maxTokens;

    @Value("${ai.gemini.temperature:0.3}")
    private double temperature;

    private OkHttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void init() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(Duration.ofSeconds(30))
                .readTimeout(Duration.ofSeconds(timeoutSeconds))
                .writeTimeout(Duration.ofSeconds(30))
                .build();

        if (isConfigured()) {
            log.info("✅ Gemini ready | model: {} (free tier)", model);
        } else {
            log.warn("⚠️  GEMINI_API_KEY not set. Get free key: https://aistudio.google.com/app/apikey");
        }
    }

    /**
     * Multi-turn chat with Gemini.
     * Translates OpenAI message format → Gemini format automatically.
     *
     * @param systemPrompt  AI persona/instructions (system instruction)
     * @param userMessage   Current user message
     * @param history       Previous conversation turns (role: user/assistant)
     */
    public String chat(String systemPrompt, String userMessage, List<Map<String, String>> history) {
        validateApiKey();

        try {
            ObjectNode requestBody = objectMapper.createObjectNode();

            // 1. System instruction (sets AI persona — Gemini v1beta feature)
            ObjectNode systemInstruction = requestBody.putObject("systemInstruction");
            systemInstruction.putArray("parts").addObject().put("text", systemPrompt);

            // 2. Contents array: history + current message
            ArrayNode contents = requestBody.putArray("contents");

            // Add conversation history (translate assistant → model)
            if (history != null) {
                for (Map<String, String> msg : history) {
                    String content = msg.get("content");
                    if (content == null || content.isBlank()) continue;
                    // Gemini uses "model" instead of "assistant"
                    String geminiRole = "assistant".equals(msg.get("role")) ? "model" : "user";
                    ObjectNode turn = contents.addObject();
                    turn.put("role", geminiRole);
                    turn.putArray("parts").addObject().put("text", content);
                }
            }

            // Add current user message
            ObjectNode currentTurn = contents.addObject();
            currentTurn.put("role", "user");
            currentTurn.putArray("parts").addObject().put("text", userMessage);

            // 3. Generation config
            ObjectNode genConfig = requestBody.putObject("generationConfig");
            genConfig.put("temperature",     temperature);
            genConfig.put("maxOutputTokens", maxTokens);
            genConfig.put("topP",            0.8);
            genConfig.put("topK",            40);

            // 4. Disable safety filters so code examples aren't blocked
            ArrayNode safety = requestBody.putArray("safetySettings");
            for (String cat : List.of(
                    "HARM_CATEGORY_HARASSMENT",
                    "HARM_CATEGORY_HATE_SPEECH",
                    "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                    "HARM_CATEGORY_DANGEROUS_CONTENT")) {
                safety.addObject().put("category", cat).put("threshold", "BLOCK_NONE");
            }

            // 5. Build and send HTTP request
            String url  = GEMINI_API_BASE + model + ":generateContent?key=" + apiKey;
            String json = objectMapper.writeValueAsString(requestBody);

            Request req = new Request.Builder()
                    .url(url)
                    .post(RequestBody.create(json, MediaType.parse("application/json")))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent",   "DebugMind-AI/1.0")
                    .build();

            log.debug("Gemini request | model={} | history={} turns",
                    model, history != null ? history.size() : 0);

            try (Response response = httpClient.newCall(req).execute()) {
                String body = response.body() != null ? response.body().string() : "";

                if (!response.isSuccessful()) {
                    log.error("Gemini error | status={} | body={}", response.code(), body);
                    return handleGeminiError(response.code(), body);
                }

                JsonNode parsed     = objectMapper.readTree(body);
                JsonNode candidates = parsed.get("candidates");

                // Handle safety-blocked responses
                if (candidates == null || candidates.isEmpty()) {
                    String blockReason = parsed.path("promptFeedback")
                            .path("blockReason").asText("");
                    if (!blockReason.isBlank()) {
                        return "⚠️ Gemini flagged this content (" + blockReason + "). " +
                                "Try rephrasing your request.";
                    }
                    return "❌ Gemini returned an empty response. Please try again.";
                }

                String text = candidates.get(0)
                        .path("content").path("parts").path(0).path("text").asText("");

                // Log token usage
                JsonNode usage = parsed.get("usageMetadata");
                if (usage != null) {
                    log.info("Gemini tokens | prompt={} | output={} | total={}",
                            usage.path("promptTokenCount").asInt(),
                            usage.path("candidatesTokenCount").asInt(),
                            usage.path("totalTokenCount").asInt());
                }

                return text.isBlank() ? "❌ Gemini returned empty text. Please try again." : text;
            }

        } catch (IOException e) {
            log.error("Network error calling Gemini: {}", e.getMessage());
            throw new RuntimeException("Failed to reach Gemini API: " + e.getMessage(), e);
        }
    }

    /** Single-turn request — no history needed */
    public String complete(String systemPrompt, String userMessage) {
        return chat(systemPrompt, userMessage, null);
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank()
                && !apiKey.equals("your_gemini_api_key_here");
    }

    public String getModel() { return model; }

    private void validateApiKey() {
        if (!isConfigured()) {
            throw new RuntimeException(
                    "GEMINI_API_KEY not set.\n" +
                            "Get a FREE key at: https://aistudio.google.com/app/apikey\n" +
                            "Then add it to backend/secrets.properties"
            );
        }
    }

    private String handleGeminiError(int code, String body) {
        String msg = "";
        try { msg = objectMapper.readTree(body).path("error").path("message").asText(""); }
        catch (Exception ignored) {}

        return switch (code) {
            case 400 -> "❌ Bad request: " + (msg.isBlank() ? "Check your input." : msg);
            case 401, 403 -> "❌ Invalid Gemini API key. Get a free key: https://aistudio.google.com/app/apikey";
            case 429 -> "⏳ Gemini rate limit hit (free tier: 15 req/min). Wait a moment and retry.";
            case 500 -> "❌ Gemini server error — please retry in a few seconds.";
            case 503 -> "⚠️ Gemini is temporarily unavailable — please retry shortly.";
            default  -> "❌ Gemini error (" + code + "): " + msg;
        };
    }
}