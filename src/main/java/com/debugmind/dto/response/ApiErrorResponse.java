package com.debugmind.dto.response;

import lombok.*;
import java.time.Instant;
import java.util.List;

/** ApiErrorResponse — standard JSON error structure for all API errors */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ApiErrorResponse {
    private int          status;
    private String       error;
    private String       message;
    private String       path;
    private Instant      timestamp;
    private List<String> validationErrors;
}
