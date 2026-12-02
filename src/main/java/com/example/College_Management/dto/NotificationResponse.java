package com.example.College_Management.dto;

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
        boolean read
) {
    // Backward-compatible constructor with senderId (8 args)
    public NotificationResponse(Long id, String title, String message, String senderName, String senderRole, String senderId, LocalDateTime createdAt, boolean read) {
        this(id, title, message, senderName, senderRole, senderId, createdAt, null, read);
    }

    // Backward-compatible constructor (7 args)
    public NotificationResponse(Long id, String title, String message, String senderName, String senderRole, LocalDateTime createdAt, boolean read) {
        this(id, title, message, senderName, senderRole, null, createdAt, null, read);
    }

    // Backward-compatible constructor for existing tests/usages (4 args)
    public NotificationResponse(Long id, String message, LocalDateTime createdAt, boolean read) {
        this(id, null, message, null, null, null, createdAt, null, read);
    }
}
