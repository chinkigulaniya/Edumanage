package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Tracks expiring one-time passcodes (OTP) sent via email or phone for forgot-password verification.
 */
@Entity
@Table(name = "password_reset_otps")
@Getter
@Setter
public class PasswordResetOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_role", nullable = false, length = 30)
    private String accountRole;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "account_code", nullable = false, length = 60)
    private String accountCode;

    @Column(name = "channel", nullable = false, length = 20)
    private String channel;

    @Column(name = "destination", nullable = false, length = 180)
    private String destination;

    @Column(name = "otp_hash", nullable = false, length = 120)
    private String otpHash;

    @Column(name = "reset_token", length = 100)
    private String resetToken;

    @Column(name = "attempt_count", nullable = false, columnDefinition = "integer default 0")
    private int attemptCount = 0;

    @Column(name = "verified", nullable = false, columnDefinition = "boolean default false")
    private boolean verified = false;

    @Column(name = "used", nullable = false, columnDefinition = "boolean default false")
    private boolean used = false;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
