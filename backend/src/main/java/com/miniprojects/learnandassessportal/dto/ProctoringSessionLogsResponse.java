<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringSessionLogsResponse {
    private String sessionId;
    private Long assessmentId;
    private Integer studentId;
    private String status;
    private Integer totalViolations;
    private Integer totalWarnings;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private List<ProctoringViolationDto> logs;
}
=======
package com.miniprojects.learnandassessportal.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProctoringSessionLogsResponse {
    private String sessionId;
    private Long assessmentId;
    private Integer studentId;
    private String status;
    private Integer totalViolations;
    private Integer totalWarnings;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private List<ProctoringViolationDto> logs;
}
>>>>>>> Stashed changes
