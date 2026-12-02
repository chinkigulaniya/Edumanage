package com.example.College_Management.dto;

import com.example.College_Management.entity.NotificationAudience;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminNotificationRequest(
        @Size(max = 255) String title,
        @NotBlank @Size(max = 1000) String message,
        @NotNull NotificationAudience audience,
        Long recipientStudentId,
        Long recipientTeacherId
) {
    public AdminNotificationRequest(String message, NotificationAudience audience) {
        this(null, message, audience, null, null);
    }
}
