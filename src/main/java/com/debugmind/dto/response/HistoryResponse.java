package com.debugmind.dto.response;

import lombok.*;
import java.time.Instant;

/** HistoryResponse — summary of a debug session for history list */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class HistoryResponse {
    private String  id;
    private String  summary;
    private String  language;
    private String  aiMode;
    private boolean pinned;
    private String  severity;
    private Integer confidenceScore;
    private String  codePreview;
    private Instant createdAt;
    private Instant updatedAt;
}
