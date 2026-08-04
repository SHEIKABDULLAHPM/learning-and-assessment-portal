package com.miniprojects.learnandassessportal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class EmailDispatcher {

    private final JavaMailSender mailSender;

    @Value("${app.mail.from:no-reply@learnsphere.local}")
    private String mailFrom;

    public EmailDispatcher(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Async
    public void sendPasswordResetLink(String to, String subject, String htmlBody) {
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
            org.slf4j.LoggerFactory.getLogger(EmailDispatcher.class)
                    .error("Failed to send email to {}", to, e);
        }
    }
}