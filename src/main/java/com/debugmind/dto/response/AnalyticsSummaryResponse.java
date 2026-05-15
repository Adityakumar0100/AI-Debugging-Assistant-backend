package com.debugmind.dto.response;

import lombok.*;

/** AnalyticsSummaryResponse — dashboard summary stats */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class AnalyticsSummaryResponse {
    private long   totalSessions;
    private long   totalBugsFixed;
    private String avgSessionTime;
    private String favoriteLanguage;
    private int    streakDays;
    private long   totalFilesUploaded;
}
