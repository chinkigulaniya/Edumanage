package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "notification_reads",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_notif_read_user", columnNames = {"notification_id", "user_role", "user_id"})
        }
)
@Getter
@Setter
public class NotificationRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false)
    private Notification notification;

    @Column(name = "user_role", nullable = false, length = 32)
    private String userRole;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "read_at", nullable = false)
    private LocalDateTime readAt;

    @PrePersist
    void onCreate() {
        if (readAt == null) readAt = LocalDateTime.now();
    }
}
