package com.example.College_Management.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "notification_preferences", uniqueConstraints =
        @UniqueConstraint(columnNames = {"recipient_role", "user_id"}))
public class NotificationPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, name = "recipient_role")
    private Role recipientRole;

    @Column(nullable = false, name = "user_id")
    private Long userId;

    @Column(nullable = false, name = "sound_enabled")
    private boolean soundEnabled;

    public Role getRecipientRole() { return recipientRole; }
    public void setRecipientRole(Role recipientRole) { this.recipientRole = recipientRole; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public boolean isSoundEnabled() { return soundEnabled; }
    public void setSoundEnabled(boolean soundEnabled) { this.soundEnabled = soundEnabled; }
}
