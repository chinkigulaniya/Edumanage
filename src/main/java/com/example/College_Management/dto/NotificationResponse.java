package com.example.College_Management.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String title,
        String message,
        String senderName,
        String senderRole,
        String senderId,
        LocalDateTime createdAt,
        String formattedTime,
        boolean read,
        String targetRole,
        String targetClassName,
        String targetSection
) {
    @JsonProperty("senderDisplay")
    public String senderDisplay() {
        String name = (senderName != null && !senderName.isBlank()) ? senderName : "Administration";
        if (senderRole != null && senderRole.equalsIgnoreCase("TEACHER")) {
            return name + " (Teacher)";
        }
        if (senderRole != null && senderRole.equalsIgnoreCase("ADMIN")) {
            return name + " (Admin)";
        }
        return name;
    }

    // Backward-compatible 9-arg constructor
    public NotificationResponse(Long id, String title, String message, String senderName, String senderRole,
                                String senderId, LocalDateTime createdAt, String formattedTime, boolean read) {
        this(id, title, message, senderName, senderRole, senderId, createdAt, formattedTime, read, null, null, null);
    }

    // Backward-compatible constructor with senderId (8 args)
    public NotificationResponse(Long id, String title, String message, String senderName, String senderRole, String senderId, LocalDateTime createdAt, boolean read) {
        this(id, title, message, senderName, senderRole, senderId, createdAt, null, read, null, null, null);
    }

    // Backward-compatible constructor (7 args)
    public NotificationResponse(Long id, String title, String message, String senderName, String senderRole, LocalDateTime createdAt, boolean read) {
        this(id, title, message, senderName, senderRole, null, createdAt, null, read, null, null, null);
    }

    // Backward-compatible constructor for existing tests/usages (4 args)
    public NotificationResponse(Long id, String message, LocalDateTime createdAt, boolean read) {
        this(id, null, message, null, null, null, createdAt, null, read, null, null, null);
    }
}
