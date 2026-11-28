package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * An instructor's roll-call sheet for one assessment: every booked student with the
 * attendance status currently on record (ABSENT unless someone marked them PRESENT).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstructorAttendanceResponse {

    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }

    private String assessmentTitle;

    /**
     * Course context. The roll-call lives under Live Monitoring, where an instructor moves
     * between many papers, so the sheet has to say which course it belongs to on its own —
     * the page cannot rely on the surrounding navigation to imply it.
     */
    private Integer courseId;

    @JsonProperty("encryptedCourseId")
    public String getEncryptedCourseId() {
        return UrlEncryptionService.encryptCourseStatic(this.courseId);
    }
    private String courseTitle;

    /** Totals so the instructor sees "3 of 20 present" without counting rows. */
    private Summary summary;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {
        private long total;
        private long present;
        private long absent;
    }

    private List<Row> rows;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Row {
        private Long attendanceId;
        private Long bookingId;
        private Long slotId;
        private String slotStart;
        private String slotEnd;
        private String bookingStatus;

        /**
         * Course and assessment identity on every row.
         *
         * <p>Carried per row rather than only on the enclosing sheet because the same row
         * shape is reused by the cross-course overview, where several courses and papers
         * are listed together and a row has to say which one it belongs to.</p>
         */
        private Integer courseId;
        private String courseTitle;
        private Long assessmentId;
        private String assessmentTitle;

        /**
         * Level identity, paired with the course above. The roll-call sits under Live
         * Monitoring next to views that are filtered by course AND level, so a row has to
         * say which level it belongs to or the two sheets cannot be reconciled.
         */
        private Long levelId;
        private Integer levelNumber;
        private String levelTitle;

        private Integer studentId;
        private String studentName;
        private String studentEmail;
        private String studentPhotoUrl;
        private String registrationNumber;
        private String department;
        private String academicYear;
        private String venueName;

        private String status;
        private String markedByName;
        private String markedAt;

        /** True once the student has actually started, so a PRESENT mark is no longer late. */
        private Boolean sessionStarted;

        /**
         * What is happening to this seat right now, derived on the server from the
         * booking, the slot and the proctoring session: {@code SCHEDULED},
         * {@code AWAITING_ATTENDANCE}, {@code READY_TO_START}, {@code IN_PROGRESS},
         * {@code TEMPORARILY_DISCONNECTED}, {@code RECONNECTED}, {@code EXITED},
         * {@code TERMINATED}, {@code COMPLETED}, {@code ENDED}, {@code EXPIRED}.
         *
         * <p>Exactly the same derivation the Live Streams panel uses, so the roll-call
         * and the monitor can never disagree about a student.</p>
         */
        private String sessionState;

        /** CONNECTED / DISCONNECTED / ENDED for a live session, null when none exists. */
        private String connectionState;
    }
}