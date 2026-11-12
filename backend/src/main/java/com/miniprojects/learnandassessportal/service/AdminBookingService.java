package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminBookingService {

    private final StudentBookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final BookingEngine bookingEngine;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(Long assessmentId, Long slotId, Integer studentId, String status) {
        StudentBooking.BookingStatus parsedStatus = parseStatus(status);
        return bookingRepository.findForAdmin(assessmentId, slotId, studentId, parsedStatus)
                .stream()
                .map(this::toMap)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long bookingId) {
        return toMap(bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found")));
    }

    @Transactional
    public Map<String, Object> create(Long assessmentId, Long slotId, Integer studentId, String studentEmail,
                                      String adminEmail) {
        Integer targetId = studentId;
        if (targetId == null && studentEmail != null && !studentEmail.isBlank()) {
            targetId = userRepository.findByEmail(studentEmail.trim())
                    .map(User::getUserId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        }
        if (targetId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "studentId or studentEmail is required");
        }
        return bookingEngine.createBookingForStudentByStaff(assessmentId, targetId, slotId, adminEmail);
    }

    @Transactional
    public Map<String, Object> cancel(Long bookingId, String adminEmail) {
        StudentBooking booking = require(bookingId);
        return bookingEngine.cancelBookingByStaff(
                booking.getAssessment().getAssessmentId(), bookingId, adminEmail);
    }

    @Transactional
    public Map<String, Object> remove(Long bookingId, String adminEmail) {
        StudentBooking booking = require(bookingId);
        return bookingEngine.removeBookingByStaff(
                booking.getAssessment().getAssessmentId(), bookingId, adminEmail);
    }

    @Transactional
    public Map<String, Object> move(Long bookingId, Long slotId, String adminEmail) {
        if (slotId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "slotId is required");
        }
        StudentBooking booking = require(bookingId);
        return bookingEngine.rescheduleBookingByStaff(
                booking.getAssessment().getAssessmentId(), bookingId, slotId, adminEmail);
    }

    private StudentBooking require(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private StudentBooking.BookingStatus parseStatus(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return StudentBooking.BookingStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid booking status");
        }
    }

    private Map<String, Object> toMap(StudentBooking booking) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getBookingId());
        data.put("status", booking.getStatus() == null ? null : booking.getStatus().name());
        data.put("bookedAt", booking.getBookedAt());
        data.put("updatedAt", booking.getUpdatedAt());
        data.put("studentId", booking.getStudent() == null ? null : booking.getStudent().getUserId());
        data.put("studentName", booking.getStudent() == null ? null : booking.getStudent().getFullName());
        data.put("studentEmail", booking.getStudent() == null ? null : booking.getStudent().getEmail());
        data.put("assessmentId", booking.getAssessment() == null ? null : booking.getAssessment().getAssessmentId());
        data.put("assessmentTitle", booking.getAssessment() == null ? null : booking.getAssessment().getTitle());
        data.put("courseId", booking.getCourse() == null ? null : booking.getCourse().getCourseId());
        data.put("courseTitle", booking.getCourse() == null ? null : booking.getCourse().getTitle());
        data.put("levelId", booking.getLevel() == null ? null : booking.getLevel().getLevelId());
        data.put("levelNumber", booking.getLevel() == null ? null : booking.getLevel().getLevelNumber());
        if (booking.getSlot() != null) {
            data.put("slotId", booking.getSlot().getSlotId());
            data.put("slotStartDateTime", booking.getSlot().getStartDateTime());
            data.put("slotEndDateTime", booking.getSlot().getEndDateTime());
            data.put("slotDurationMinutes", booking.getSlot().getDurationMinutes());
            data.put("venueName", booking.getAllocatedVenueName());
        }
        return data;
    }
}
