package com.miniprojects.learnandassessportal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class EmailDispatcher {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(EmailDispatcher.class);

    private final JavaMailSender mailSender;
    private final boolean smtpConfigured;
    private static volatile boolean smtpWarningLogged = false;

    @Value("${app.mail.from:no-reply@learnsphere.local}")
    private String mailFrom;

    public EmailDispatcher(JavaMailSender mailSender,
            @org.springframework.beans.factory.annotation.Value("${spring.mail.host:}") String mailHost) {
        this.mailSender = mailSender;
        this.smtpConfigured = mailHost != null && !mailHost.isBlank();
    }

    @Async
    public void sendPasswordResetLink(String to, String subject, String htmlBody) {
        if (!smtpConfigured) {
            // No SMTP server configured — password reset emails are NOT delivered.
            // Log this once so operators know the degraded state instead of the
            // flow silently pretending delivery succeeded. The request itself
            // still completes so the endpoint never leaks which emails exist.
            if (!smtpWarningLogged) {
                smtpWarningLogged = true;
                log.warn("SMTP host is not configured (spring.mail.host is empty). "
                        + "Password reset emails are NOT being delivered; "
                        + "set MAIL_HOST/MAIL_USERNAME/MAIL_PASSWORD to enable them.");
            }
            return;
        }
        try {
            jakarta.mail.internet.MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
        } catch (Exception e) {
            // Best-effort delivery: the request already succeeded. A transient
            // SMTP failure must never bubble up into the caller.
            log.error("Failed to send email to {}", to, e);
        }
    }
}