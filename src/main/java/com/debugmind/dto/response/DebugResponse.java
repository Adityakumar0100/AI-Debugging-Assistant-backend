package com.debugmind.dto.response;

import lombok.*;
import java.time.Instant;

/**
 * DebugResponse — returned after AI analysis completes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DebugResponse {
    private String  sessionId;
    private String  response;       // Full markdown AI response
    private String  summary;        // One-line issue summary
    private String  severity;       // low | medium | high | critical
    private Integer confidence;     // 0-100
    private String  language;
    private String  aiMode;
    private String  aiProvider;     // gemini | openai
    private String  aiModel;        // gemini-1.5-flash | gpt-4-turbo-preview
    private Instant timestamp;
}
