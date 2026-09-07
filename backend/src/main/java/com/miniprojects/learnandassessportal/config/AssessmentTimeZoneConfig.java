package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.time.ZoneId;

/**
 * Wires the configured authoritative business timezone into
 * {@link AssessmentSlotTimeUtil} at startup so every slot open/close and
 * assessment start/end gate respects {@code app.assessment.timezone}
 * (default: Asia/Kolkata / IST) instead of the JVM default.
 */
@Configuration
public class AssessmentTimeZoneConfig {

    private final String timezone;

    public AssessmentTimeZoneConfig(
            @Value("${app.assessment.timezone:Asia/Kolkata}") String timezone) {
        this.timezone = timezone;
    }

    @PostConstruct
    public void init() {
        AssessmentSlotTimeUtil.configure(ZoneId.of(timezone));
    }
}