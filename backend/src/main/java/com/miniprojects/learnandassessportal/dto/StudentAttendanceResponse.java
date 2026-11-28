package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.model.AssessmentAttendance;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * The student's own attendance state for their booked slot.
 *
 * <p>Carries exactly the seven details the pre-exam waiting screen is allowed to show —
 * photo, name, registration number, department, academic year, booked slot start/end and
 * assigned venue — plus {@code canLaunch}, the single flag the client uses to decide
 * whether the "Launch Assessment" control may appear.</p>
 *
 * <p>{@code canLaunch} is a convenience mirror of {@code status == PRESENT} so the client
 * never has to re-derive the rule. It is NOT a substitute for the server-side check: the
 * backend re-validates attendance on every launch and content request, so editing this
 * field in the browser grants nothing.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentAttendanceResponse {

    private Long attendanceId;
    private Long bookingId;
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
    private String assessmentTitle;
    private String status;
    private Boolean canLaunch;
    private LocalDateTime markedAt;

    private String studentPhotoUrl;
    private String studentName;
    private String registrationNumber;
    private String department;
    private String academicYear;

    private LocalDateTime slotStart;
    private LocalDateTime slotEnd;
    private String venueName;

    public static StudentAttendanceResponse from(AssessmentAttendance attendance) {
        var student = attendance.getStudent();
        var booking = attendance.getBooking();
        var slot = attendance.getSlot() != null
                ? attendance.getSlot()
                : (booking != null ? booking.getSlot() : null);
        var assessment = attendance.getAssessment();

        String venue = null;
        if (booking != null && booking.getAllocatedVenueName() != null
                && !booking.getAllocatedVenueName().isBlank()) {
            venue = booking.getAllocatedVenueName();
        }

        return StudentAttendanceResponse.builder()
                .attendanceId(attendance.getAttendanceId())
                .bookingId(booking != null ? booking.getBookingId() : null)
                .assessmentId(assessment != null ? assessment.getAssessmentId() : null)
                .assessmentTitle(assessment != null ? assessment.getTitle() : null)
                .status(attendance.getStatus() != null ? attendance.getStatus().name() : "ABSENT")
                .canLaunch(attendance.isPresent())
                .markedAt(attendance.getMarkedAt())
                .studentPhotoUrl(student != null ? student.getAvatarUrl() : null)
                .studentName(student != null ? student.getFullName() : null)
                .registrationNumber(student != null ? student.getRollNumber() : null)
                .department(student != null ? student.getDepartment() : null)
                .academicYear(formatAcademicYear(student))
                .slotStart(slot != null ? slot.getStartDateTime() : null)
                .slotEnd(slot != null ? slot.getEndDateTime() : null)
                .venueName(venue)
                .build();
    }

    /** "3 Year • Semester 5", degrading gracefully when either half is unset. */
    private static String formatAcademicYear(com.miniprojects.learnandassessportal.model.User student) {
        if (student == null) return null;
        String year = parseInt(student.getYear()) == null ? null
                : ordinal(parseInt(student.getYear())) + " Year";
        String sem = parseInt(student.getSemester()) == null ? null
                : "Semester " + parseInt(student.getSemester());
        if (year == null && sem == null) return null;
        if (year == null) return sem;
        if (sem == null) return year;
        return year + " • " + sem;
    }

    private static Integer parseInt(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String ordinal(int value) {
        if (value <= 0) return String.valueOf(value);
        int mod100 = value % 100;
        if (mod100 >= 11 && mod100 <= 13) return value + "th";
        return switch (value % 10) {
            case 1 -> value + "st";
            case 2 -> value + "nd";
            case 3 -> value + "rd";
            default -> value + "th";
        };
    }
}