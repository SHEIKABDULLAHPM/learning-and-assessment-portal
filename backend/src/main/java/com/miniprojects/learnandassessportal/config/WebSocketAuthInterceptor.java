package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final JwtUtils jwtUtils;
    private final ProctoringSessionRepository sessionRepository;
    private final AssessmentRepository assessmentRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        if (accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String token = resolveToken(accessor);
            if (token == null || !jwtUtils.validateToken(token)) {
                throw new AccessDeniedException("Invalid access token");
            }
            String email = jwtUtils.getEmailFromToken(token);
            String role = jwtUtils.getRoleFromToken(token);
            var auth = new UsernamePasswordAuthenticationToken(
                    email,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role)));
            accessor.setUser(auth);
            accessor.getSessionAttributes().put("role", role);
            accessor.getSessionAttributes().put("email", email);
        }

        // The broker is used exclusively for server-push (heartbeats, proctoring
        // alerts, warnings). There are no @MessageMapping handlers anywhere in the
        // app, so any client->server SEND frame is by definition unexpected.
        // Rejecting it closes a channel-privilege-escalation surface (an
        // authenticated subscriber sending arbitrary commands to /app/**).
        if (StompCommand.SEND.equals(accessor.getCommand())) {
            throw new AccessDeniedException("Client-to-server messages are not supported");
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String destination = accessor.getDestination();
            if (destination == null) {
                return message;
            }
            String role = (String) accessor.getSessionAttributes().get("role");
            String email = (String) accessor.getSessionAttributes().get("email");

            if (destination.startsWith("/topic/proctoring/assessment/")) {
                if (!hasFacultyAccess(role)) {
                    throw new AccessDeniedException("Instructor or admin access required");
                }
                Long assessmentId = parseAssessmentId(destination);
                if (assessmentId != null && "INSTRUCTOR".equals(role)) {
                    assertFacultyOwnsAssessment(assessmentId, email);
                }
            }

            if (destination.startsWith("/topic/proctoring/session/")) {
                String sessionId = parseSessionId(destination);
                if (sessionId != null && "STUDENT".equals(role)) {
                    ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                            .orElseThrow(() -> new AccessDeniedException("Session not found"));
                    if (!session.getStudent().getEmail().equalsIgnoreCase(email)) {
                        throw new AccessDeniedException("Not allowed to subscribe to this session");
                    }
                } else if (sessionId != null && "INSTRUCTOR".equals(role)) {
                    ProctoringSession session = sessionRepository.findBySessionId(sessionId)
                            .orElseThrow(() -> new AccessDeniedException("Session not found"));
                    assertFacultyOwnsAssessment(session.getAssessment().getAssessmentId(), email);
                }
            }
        }
        return message;
    }

    private boolean hasFacultyAccess(String role) {
        return "INSTRUCTOR".equals(role) || "ADMIN".equals(role);
    }

    private String parseSessionId(String destination) {
        // /topic/proctoring/session/{sessionId}/status
        String[] parts = destination.split("/");
        if (parts.length >= 5) {
            return parts[4];
        }
        return null;
    }

    private Long parseAssessmentId(String destination) {
        // /topic/proctoring/assessment/{assessmentId}/...
        String[] parts = destination.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            if ("assessment".equals(parts[i])) {
                try {
                    return Long.parseLong(parts[i + 1]);
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private void assertFacultyOwnsAssessment(Long assessmentId, String email) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new AccessDeniedException("Assessment not found"));
        if (assessment.getInstructor() == null
                || !assessment.getInstructor().getEmail().equalsIgnoreCase(email)) {
            throw new AccessDeniedException("Not allowed to subscribe to this assessment");
        }
    }

    private String resolveToken(StompHeaderAccessor accessor) {
        String auth = accessor.getFirstNativeHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7);
        }
        String token = accessor.getFirstNativeHeader("X-Access-Token");
        if (token != null && !token.isBlank()) {
            return token;
        }
        Object cookieToken = accessor.getSessionAttributes().get("access_token");
        if (cookieToken instanceof String s) {
            return s;
        }
        Object legacyToken = accessor.getSessionAttributes().get("jwt");
        if (legacyToken instanceof String s) {
            return s;
        }
        return null;
    }
}
