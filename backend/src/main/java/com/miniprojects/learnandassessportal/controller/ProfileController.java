package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.ChangePasswordRequest;
import com.miniprojects.learnandassessportal.dto.ProfileResponse;
import com.miniprojects.learnandassessportal.dto.ProfileUpdateRequest;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import com.miniprojects.learnandassessportal.service.CodingProfileService;
import com.miniprojects.learnandassessportal.service.RefreshTokenService;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ProfileController {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final CodingProfileService codingProfileService;
    private final StudentBookingRepository studentBookingRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final ActiveSessionRegistry activeSessionRegistry;
    private final RefreshTokenService refreshTokenService;

    @Value("${app.upload-dir:uploads}")
    private String uploadDir;

    @Value("${jwt.access-minutes:15}")
    private long accessMinutes;

    @Value("${jwt.refresh-days:14}")
    private long refreshDays;

    @Value("${security.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${security.cookie.same-site:Lax}")
    private String cookieSameSite;

    @Value("${security.cookie.domain:}")
    private String cookieDomain;

    private User authenticate(HttpServletRequest request) {
        String token = extractBearerToken(request);
        if (token == null) {
            token = extractTokenFromCookies(request);
        }
        if (token == null || !jwtUtils.validateToken(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        Integer userId = jwtUtils.getUserIdFromToken(token);
        Long sessionEpoch = jwtUtils.getSessionEpochFromToken(token);
        if (!activeSessionRegistry.isValid(userId.longValue(), sessionEpoch)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session invalidated by a newer login or logout");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getAccountStatus() != User.AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is inactive or suspended");
        }
        return user;
    }

    private String extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String raw = header.substring(7).trim();
            return raw.isEmpty() ? null : raw;
        }
        return null;
    }

    private Cookie buildAccessCookie(String token) {
        Cookie cookie = new Cookie("access_token", token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/");
        cookie.setMaxAge((int) (accessMinutes * 60));
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            cookie.setDomain(cookieDomain);
        }
        cookie.setAttribute("SameSite", cookieSameSite);
        return cookie;
    }

    private Cookie buildRefreshCookie(String token) {
        Cookie cookie = new Cookie("refresh_token", token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/assessment/api/auth");
        cookie.setMaxAge((int) (refreshDays * 24 * 60 * 60));
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            cookie.setDomain(cookieDomain);
        }
        cookie.setAttribute("SameSite", cookieSameSite);
        return cookie;
    }

    @GetMapping("/me")
    public ResponseEntity<ProfileResponse> getProfile(HttpServletRequest request) {
        User user = authenticate(request);
        ProfileResponse response = ProfileResponse.fromUser(user);

        switch (user.getRole()) {
            case STUDENT:
                response.setEnrolledCoursesCount((long) enrollmentRepository.findByStudent_UserId(user.getUserId()).size());
                response.setCompletedAssessmentsCount((long) assessmentResultRepository.findByStudent_UserIdOrderByCompletedAtDesc(user.getUserId()).size());
                response.setQuizAttemptsCount((long) quizAttemptRepository.findByStudent_UserIdOrderByAttemptDateDesc(user.getUserId()).size());
                break;
            case INSTRUCTOR:
                response.setCoursesTaughtCount((long) courseRepository.findByInstructor_Email(user.getEmail()).size());
                response.setAssessmentsCreatedCount((long) assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(user.getEmail()).size());
                break;
            case ADMIN:
                response.setTotalUsersCount(userRepository.count());
                response.setTotalCoursesCount(courseRepository.count());
                response.setTotalAssessmentsCount(assessmentRepository.count());
                break;
        }

        return ResponseEntity.ok(response);
    }

    @PutMapping("/me")
    public ResponseEntity<ProfileResponse> updateProfile(@RequestBody ProfileUpdateRequest request,
                                                          HttpServletRequest httpRequest) {
        User user = authenticate(httpRequest);

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            user.setFullName(request.getFullName().trim());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone().trim());
        }
        if (request.getBio() != null) {
            user.setBio(request.getBio().trim());
        }
        if (request.getDepartment() != null) {
            user.setDepartment(request.getDepartment().trim());
        }
        if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(request.getAvatarUrl().trim());
        }
        if (request.getRollNumber() != null) {
            user.setRollNumber(request.getRollNumber().trim());
        }
        if (request.getEmployeeId() != null) {
            user.setEmployeeId(request.getEmployeeId().trim());
        }
        if (request.getProgram() != null) {
            user.setProgram(request.getProgram().trim());
        }
        if (request.getYear() != null) {
            user.setYear(request.getYear().trim());
        }
        if (request.getSemester() != null) {
            user.setSemester(request.getSemester().trim());
        }
        if (request.getDesignation() != null) {
            user.setDesignation(request.getDesignation().trim());
        }
        if (request.getEmailNotifications() != null) {
            user.setEmailNotifications(request.getEmailNotifications());
        }
        if (request.getAssessmentReminders() != null) {
            user.setAssessmentReminders(request.getAssessmentReminders());
        }
        if (request.getCourseUpdates() != null) {
            user.setCourseUpdates(request.getCourseUpdates());
        }

        user = userRepository.save(user);
        ProfileResponse response = ProfileResponse.fromUser(user);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/me/password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest request,
                                            HttpServletRequest httpRequest,
                                            HttpServletResponse httpResponse) {
        if (request.getCurrentPassword() == null || request.getCurrentPassword().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Current password is required"));
        }
        if (request.getNewPassword() == null || request.getNewPassword().length() < 8 ||
                !request.getNewPassword().matches(".*[A-Z].*") || !request.getNewPassword().matches(".*\\d.*")) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    "New password must be at least 8 characters with at least one uppercase letter and one digit"));
        }

        User user = authenticate(httpRequest);

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Current password is incorrect"));
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Invalidate all prior refresh tokens & active JWT sessions, then mint a fresh session for this caller.
        refreshTokenService.revokeAllSessions(user.getUserId());
        long newEpoch = activeSessionRegistry.mint(user.getUserId().longValue());
        String newAccessToken = jwtUtils.generateAccessToken(user, newEpoch);
        String clientIp = httpRequest.getHeader("X-Forwarded-For");
        if (clientIp == null || clientIp.isBlank()) {
            clientIp = httpRequest.getRemoteAddr();
        }
        String newRefreshToken = refreshTokenService.issueRefreshToken(
                user, clientIp, httpRequest.getHeader("User-Agent"));
        httpResponse.addCookie(buildAccessCookie(newAccessToken));
        httpResponse.addCookie(buildRefreshCookie(newRefreshToken));

        return ResponseEntity.ok(Map.of("message", "Password changed successfully"));
    }

    @GetMapping("/stats")
    public ResponseEntity<?> getStats(HttpServletRequest request) {
        User user = authenticate(request);

        switch (user.getRole()) {
            case STUDENT:
                return ResponseEntity.ok(Map.of(
                        "enrolledCourses", enrollmentRepository.findByStudent_UserId(user.getUserId()).size(),
                        "completedAssessments", assessmentResultRepository.findByStudent_UserIdOrderByCompletedAtDesc(user.getUserId()).size(),
                        "quizAttempts", quizAttemptRepository.findByStudent_UserIdOrderByAttemptDateDesc(user.getUserId()).size()
                ));
            case INSTRUCTOR:
                return ResponseEntity.ok(Map.of(
                        "coursesTaught", courseRepository.findByInstructor_Email(user.getEmail()).size(),
                        "assessmentsCreated", assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(user.getEmail()).size()
                ));
            case ADMIN:
                return ResponseEntity.ok(Map.of(
                        "totalUsers", userRepository.count(),
                        "totalCourses", courseRepository.count(),
                        "totalAssessments", assessmentRepository.count()
                ));
            default:
                return ResponseEntity.ok(Map.of());
        }
    }

    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;

    /**
     * Detect a safe raster image type from its magic bytes. We deliberately reject
     * SVG and anything that can carry embedded HTML/scripts (stored-XSS when served
     * under the permitAll /uploads/** path).
     */
    private String detectImageExtension(byte[] magic) {
        if (magic.length >= 3 && (magic[0] & 0xff) == 0xFF && (magic[1] & 0xff) == 0xD8 && (magic[2] & 0xff) == 0xFF) {
            return ".jpg";
        }
        if (magic.length >= 8 && (magic[0] & 0xff) == 0x89 && magic[1] == 'P' && magic[2] == 'N' && magic[3] == 'G'
                && (magic[4] & 0xff) == 0x0D && (magic[5] & 0xff) == 0x0A && (magic[6] & 0xff) == 0x1A && (magic[7] & 0xff) == 0x0A) {
            return ".png";
        }
        if (magic.length >= 6 && magic[0] == 'G' && magic[1] == 'I' && magic[2] == 'F'
                && (magic[3] & 0xff) >= '0' && (magic[3] & 0xff) <= '9') {
            return ".gif";
        }
        if (magic.length >= 12 && magic[0] == 'R' && magic[1] == 'I' && magic[2] == 'F' && magic[3] == 'F'
                && magic[8] == 'W' && magic[9] == 'E' && magic[10] == 'B' && magic[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    @PostMapping("/me/avatar")
    public ResponseEntity<?> uploadAvatar(@RequestParam("file") MultipartFile file,
                                           HttpServletRequest request) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "File is required"));
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            return ResponseEntity.badRequest().body(Map.of("message", "Image must be 2 MB or smaller"));
        }

        // Never trust the client-reported content type or filename for security
        // decisions — verify the actual bytes.
        byte[] magic;
        try (InputStream in = file.getInputStream()) {
            magic = in.readNBytes(16);
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(Map.of("message", "Could not read the file"));
        }
        String extension = detectImageExtension(magic);
        if (extension == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Unsupported image type. Allowed: JPEG, PNG, GIF, WebP."));
        }

        try {
            User user = authenticate(request);
            Path uploadPath = Paths.get(uploadDir, "avatars");
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            String filename = "avatar_" + user.getUserId() + "_" + UUID.randomUUID() + extension;
            Path filePath = uploadPath.resolve(filename);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, filePath, StandardCopyOption.REPLACE_EXISTING);
            }

            String avatarUrl = "/uploads/avatars/" + filename;
            user.setAvatarUrl(avatarUrl);
            userRepository.save(user);

            return ResponseEntity.ok(Map.of("avatarUrl", avatarUrl));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Failed to upload avatar"));
        }
    }

    @DeleteMapping("/me/avatar")
    public ResponseEntity<?> removeAvatar(HttpServletRequest request) {
        User user = authenticate(request);
        String currentUrl = user.getAvatarUrl();
        if (currentUrl == null || currentUrl.isBlank()) {
            return ResponseEntity.ok(Map.of("message", "No avatar to remove"));
        }
        try {
            String filename = currentUrl.substring(currentUrl.lastIndexOf("/") + 1);
            Path filePath = Paths.get(uploadDir, "avatars", filename);
            Files.deleteIfExists(filePath);
        } catch (IOException ignored) {}
        user.setAvatarUrl(null);
        userRepository.save(user);
        return ResponseEntity.ok(Map.of("message", "Avatar removed"));
    }

    // ─── Coding Profiles ─────────────────────────────────────────

    @GetMapping("/coding")
    public ResponseEntity<?> getCodingProfile(HttpServletRequest request) {
        User user = authenticate(request);
        CodingProfile cp = codingProfileService.getOrCreate(user);
        Map<String, Object> resp = new HashMap<>();
        resp.put("leetcodeUsername", cp.getLeetcodeUsername());
        resp.put("leetcodeRating", cp.getLeetcodeRating());
        resp.put("leetcodeGlobalRank", cp.getLeetcodeGlobalRank());
        resp.put("leetcodeProblemsSolved", cp.getLeetcodeProblemsSolved());
        resp.put("leetcodeEasySolved", cp.getLeetcodeEasySolved());
        resp.put("leetcodeMediumSolved", cp.getLeetcodeMediumSolved());
        resp.put("leetcodeHardSolved", cp.getLeetcodeHardSolved());
        resp.put("leetcodeContestRating", cp.getLeetcodeContestRating());
        resp.put("leetcodeLastFetched", cp.getLeetcodeLastFetched());
        resp.put("githubUsername", cp.getGithubUsername());
        resp.put("githubPublicRepos", cp.getGithubPublicRepos());
        resp.put("githubFollowers", cp.getGithubFollowers());
        resp.put("githubFollowing", cp.getGithubFollowing());
        resp.put("githubContributions", cp.getGithubContributions());
        resp.put("githubTotalStars", cp.getGithubTotalStars());
        resp.put("githubTotalForks", cp.getGithubTotalForks());
        resp.put("githubPinnedRepos", cp.getGithubPinnedRepos());
        resp.put("githubLastFetched", cp.getGithubLastFetched());
        resp.put("linkedinUrl", cp.getLinkedinUrl());
        resp.put("leetcodeTotalSubmissions", cp.getLeetcodeTotalSubmissions());
        resp.put("leetcodeAcceptedSubmissions", cp.getLeetcodeAcceptedSubmissions());
        resp.put("leetcodeContestHistory", cp.getLeetcodeContestHistory());
        resp.put("leetcodeSubmissionCalendar", cp.getLeetcodeSubmissionCalendar());
        resp.put("githubLanguages", cp.getGithubLanguages());
        resp.put("githubRecentActivity", cp.getGithubRecentActivity());
        return ResponseEntity.ok(resp);
    }

    @PutMapping("/coding")
    public ResponseEntity<?> updateCodingProfile(@RequestBody Map<String, String> body,
                                                  HttpServletRequest request) {
        User user = authenticate(request);
        String leetcode = body.get("leetcodeUsername");
        String github = body.get("githubUsername");
        String linkedin = body.get("linkedinUrl");
        codingProfileService.updateUsernames(user, leetcode, github, linkedin);
        return ResponseEntity.ok(Map.of("message", "Coding profiles updated"));
    }

    @PostMapping("/coding/leetcode/refresh")
    public ResponseEntity<?> refreshLeetCode(HttpServletRequest request) {
        User user = authenticate(request);
        try {
            codingProfileService.refreshLeetCode(user);
            return ResponseEntity.ok(Map.of("message", "LeetCode data refreshed"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", "Unable to refresh LeetCode data"));
        } catch (Exception e) {
            log.warn("LeetCode refresh failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Failed to refresh LeetCode data"));
        }
    }

    @PostMapping("/coding/github/refresh")
    public ResponseEntity<?> refreshGitHub(HttpServletRequest request) {
        User user = authenticate(request);
        try {
            codingProfileService.refreshGitHub(user);
            return ResponseEntity.ok(Map.of("message", "GitHub data refreshed"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", "Unable to refresh GitHub data"));
        } catch (Exception e) {
            log.warn("GitHub refresh failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Failed to refresh GitHub data"));
        }
    }

    // ─── Learning Dashboard (Student) ────────────────────────────

    @GetMapping("/dashboard/learning")
    public ResponseEntity<?> getLearningDashboard(HttpServletRequest request) {
        User user = authenticate(request);
        if (user.getRole() != User.Role.STUDENT) {
            return ResponseEntity.ok(Map.of("message", "Not available for this role"));
        }

        List<CourseEnrollment> enrollments = enrollmentRepository.findByStudent_UserId(user.getUserId());
        long enrolled = enrollments.size();
        long completed = enrollments.stream().filter(ce -> Boolean.TRUE.equals(ce.getCompleted())).count();
        double progress = enrolled > 0 ? (completed * 100.0 / enrolled) : 0;

        List<QuizAttempt> quizAttempts = quizAttemptRepository.findByStudent_UserIdOrderByAttemptDateDesc(user.getUserId());
        int practiceSessions = (int) quizAttempts.stream()
                .map(qa -> qa.getAttemptDate())
                .distinct()
                .count();

        return ResponseEntity.ok(Map.of(
                "coursesEnrolled", enrolled,
                "coursesCompleted", completed,
                "learningProgress", Math.round(progress * 10.0) / 10.0,
                "practiceSessions", practiceSessions,
                "certificatesEarned", 0L
        ));
    }

    // ─── Assessment Dashboard (Student) ──────────────────────────

    @GetMapping("/dashboard/assessment")
    public ResponseEntity<?> getAssessmentDashboard(HttpServletRequest request) {
        User user = authenticate(request);
        if (user.getRole() != User.Role.STUDENT) {
            return ResponseEntity.ok(Map.of("message", "Not available for this role"));
        }

        List<AssessmentResult> results = assessmentResultRepository.findByStudent_UserIdOrderByCompletedAtDesc(user.getUserId());
        long totalTaken = results.size();
        double avgScore = results.stream().mapToDouble(r -> r.getPercentage()).average().orElse(0);
        double highestScore = results.stream().mapToDouble(r -> r.getPercentage()).max().orElse(0);
        // Each assessment defines its own passMarks; pass = score >= that assessment's passMarks.
        long passed = results.stream()
                .filter(r -> r.getAssessment() != null
                        && r.getPercentage() != null
                        && r.getPercentage() >= r.getAssessment().getPassMarks()
                                .doubleValue())
                .count();
        double passRate = totalTaken > 0 ? (passed * 100.0 / totalTaken) : 0;
        int totalAttempts = results.stream().mapToInt(r -> r.getAttemptNumber()).sum();

        List<StudentBooking> upcomingBookings = studentBookingRepository.findByStudent_UserIdAndStatusIn(
                user.getUserId(), java.util.Set.of(StudentBooking.BookingStatus.BOOKED, StudentBooking.BookingStatus.CONFIRMED))
                .stream()
                .filter(b -> b.getSlot() != null && b.getSlot().getStartDateTime() != null 
                        && b.getSlot().getStartDateTime().toLocalDate().isAfter(AssessmentSlotTimeUtil.today()))
                .collect(Collectors.toList());

        return ResponseEntity.ok(Map.of(
                "assessmentsTaken", totalTaken,
                "upcomingAssessments", (long) upcomingBookings.size(),
                "averageScore", Math.round(avgScore * 10.0) / 10.0,
                "highestScore", Math.round(highestScore * 10.0) / 10.0,
                "passRate", Math.round(passRate * 10.0) / 10.0,
                "totalAttempts", totalAttempts
        ));
    }

    // ─── AI Proctoring Dashboard (Student) ───────────────────────

    @GetMapping("/dashboard/proctoring")
    public ResponseEntity<?> getProctoringDashboard(HttpServletRequest request) {
        User user = authenticate(request);
        if (user.getRole() != User.Role.STUDENT) {
            return ResponseEntity.ok(Map.of("message", "Not available for this role"));
        }

        List<ProctoringSession> sessions = proctoringSessionRepository.findByStudent_UserIdOrderByStartedAtDesc(user.getUserId());
        long totalProctored = sessions.size();

        if (totalProctored == 0) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("totalProctored", 0L);
            empty.put("cleanAssessments", 0L);
            empty.put("violationsDetected", 0L);
            empty.put("suspiciousAssessments", 0L);
            empty.put("lastProctored", null);
            empty.put("complianceScore", 100.0);
            return ResponseEntity.ok(empty);
        }

        long cleanSessions = sessions.stream().filter(s -> s.getTotalViolations() == null || s.getTotalViolations() == 0).count();
        long suspiciousSessions = sessions.stream().filter(s -> s.getFlagged()).count();
        int totalViolations = sessions.stream().mapToInt(s -> s.getTotalViolations() != null ? s.getTotalViolations() : 0).sum();

        double totalRisk = sessions.stream().mapToDouble(s -> s.getRiskScore() != null ? s.getRiskScore() : 0).sum();
        double complianceScore = totalProctored > 0 ? Math.max(0, 100 - (totalRisk / totalProctored)) : 100;

        String lastProctored = sessions.stream()
                .filter(s -> s.getEndedAt() != null)
                .max(Comparator.comparing(s -> s.getEndedAt()))
                .map(s -> s.getEndedAt().toString())
                .orElse(null);

        Map<String, Object> result = new HashMap<>();
        result.put("totalProctored", totalProctored);
        result.put("cleanAssessments", cleanSessions);
        result.put("violationsDetected", (long) totalViolations);
        result.put("suspiciousAssessments", suspiciousSessions);
        result.put("lastProctored", lastProctored);
        result.put("complianceScore", Math.round(complianceScore * 10.0) / 10.0);
        return ResponseEntity.ok(result);
    }

    // ─── Achievements (Student) ──────────────────────────────────

    @GetMapping("/dashboard/achievements")
    public ResponseEntity<?> getAchievements(HttpServletRequest request) {
        User user = authenticate(request);
        if (user.getRole() != User.Role.STUDENT) {
            return ResponseEntity.ok(Map.of("message", "Not available for this role"));
        }

        List<CourseEnrollment> enrollments = enrollmentRepository.findByStudent_UserId(user.getUserId());
        long completedCourses = enrollments.stream().filter(ce -> ce.getCompleted()).count();

        List<QuizAttempt> quizAttempts = quizAttemptRepository.findByStudent_UserIdOrderByAttemptDateDesc(user.getUserId());
        // Canonical quiz pass threshold — must match QuizService (percentage >= 50).
        long passingQuizAttempts = quizAttempts.stream()
                .filter(a -> a.getPercentage() != null && a.getPercentage() >= 50).count();

        Set<String> completedDates = quizAttempts.stream()
                .filter(a -> a.getAttemptDate() != null)
                .map(a -> a.getAttemptDate().toLocalDate().toString())
                .collect(Collectors.toSet());

        int streak = 0;
        LocalDate check = AssessmentSlotTimeUtil.today();
        while (completedDates.contains(check.toString())) {
            streak++;
            check = check.minusDays(1);
        }

        List<Map<String, Object>> badges = new ArrayList<>();

        if (completedCourses >= 1) {
            badges.add(Map.of("name", "First Course Completed", "icon", "graduation", "earned", true));
        }
        if (completedCourses >= 3) {
            badges.add(Map.of("name", "Course Champion", "icon", "trophy", "earned", true));
        }
        if (completedCourses >= 5) {
            badges.add(Map.of("name", "Academic Excellence", "icon", "star", "earned", true));
        }
        if (passingQuizAttempts >= 5) {
            badges.add(Map.of("name", "Quiz Master", "icon", "brain", "earned", true));
        }
        if (passingQuizAttempts >= 10) {
            badges.add(Map.of("name", "Knowledge Seeker", "icon", "book", "earned", true));
        }
        if (streak >= 7) {
            badges.add(Map.of("name", "7-Day Streak", "icon", "flame", "earned", true));
        }
        if (streak >= 30) {
            badges.add(Map.of("name", "Monthly Warrior", "icon", "zap", "earned", true));
        }

        badges.add(Map.of("name", "First Assessment", "icon", "shield", "earned", !quizAttempts.isEmpty()));
        badges.add(Map.of("name", "Perfect Score", "icon", "award", "earned",
                quizAttempts.stream().anyMatch(a -> a.getPercentage() != null && a.getPercentage() >= 100)));

        return ResponseEntity.ok(Map.of(
                "badges", badges,
                "learningStreak", streak,
                "completedCourses", completedCourses,
                "totalQuizzes", (long) quizAttempts.size()
        ));
    }

    private String extractTokenFromCookies(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (jakarta.servlet.http.Cookie c : request.getCookies()) {
            if ("access_token".equals(c.getName())) return c.getValue();
        }
        for (jakarta.servlet.http.Cookie c : request.getCookies()) {
            if ("jwt".equals(c.getName())) return c.getValue();
        }
        return null;
    }
}
