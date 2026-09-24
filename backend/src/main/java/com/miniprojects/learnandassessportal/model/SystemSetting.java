package com.miniprojects.learnandassessportal.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "system_settings")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    @Builder.Default
    private Boolean enableSelfRegistration = true;

    @Column(nullable = false)
    @Builder.Default
    private Boolean enableGoogleAuth = false;

    @Column(name = "booking_slot_cleanup_hours", nullable = false)
    @Builder.Default
    private Integer bookingSlotCleanupHours = 24;
}
