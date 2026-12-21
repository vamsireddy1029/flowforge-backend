package com.flowforge.dto.response;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DailyExecutionStats {
    /** ISO date (yyyy-MM-dd). */
    private String date;
    private long total;
    private long completed;
    private long failed;
}
