package com.example.College_Management.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notification_student", columnList = "recipient_student_id, created_at"),
        @Index(name = "idx_notification_teacher", columnList = "recipient_teacher_id, created_at"),
        @Index(name = "idx_notification_role", columnList = "recipient_role, created_at"),
        @Index(name = "idx_notification_target", columnList = "target_role, target_class_name, target_section, is_active")
})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 255)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_student_id")
    private Student recipientStudent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_teacher_id")
    private Teacher recipientTeacher;

    @Column(name = "recipient_role", length = 32)
    private String recipientRole;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(length = 100)
    private String senderName;

    @Column(length = 50)
    private String senderRole;

    @Column(name = "sender_id", length = 50)
    private String senderId;

    @Column(nullable = false, name = "created_at")
    private LocalDateTime createdAt;

    @Column(nullable = false, name = "is_read")
    private boolean read;

    @Column(name = "target_audience", length = 32)
    private String targetAudience;

    @Column(name = "target_role", length = 32)
    private String targetRole;

    @Column(name = "target_class_name", length = 60)
    private String targetClassName;

    @Column(name = "target_section", length = 20)
    private String targetSection;

    @Column(name = "target_school_class_id")
    private Long targetSchoolClassId;

    @Column(name = "target_course_id")
    private Long targetCourseId;

    @Column(name = "is_active", nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;

    @PrePersist
    void initialize() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Student getRecipientStudent() { return recipientStudent; }
    public void setRecipientStudent(Student recipientStudent) { this.recipientStudent = recipientStudent; }
    public Teacher getRecipientTeacher() { return recipientTeacher; }
    public void setRecipientTeacher(Teacher recipientTeacher) { this.recipientTeacher = recipientTeacher; }
    public Role getRecipientRole() {
        if (recipientRole == null || recipientRole.isBlank()) return null;
        try {
            return Role.valueOf(recipientRole.trim().toUpperCase());
        } catch (Exception e) {
            if (recipientRole.trim().equalsIgnoreCase("TEACHERS")) return Role.TEACHER;
            if (recipientRole.trim().equalsIgnoreCase("STUDENTS")) return Role.STUDENT;
            return Role.ADMIN;
        }
    }
    public String getRecipientRoleString() { return recipientRole; }
    public void setRecipientRole(Role recipientRole) {
        this.recipientRole = recipientRole != null ? recipientRole.name() : null;
    }
    public void setRecipientRole(String recipientRole) {
        this.recipientRole = recipientRole;
    }
    public Role getEffectiveRecipientRole() {
        Role parsed = getRecipientRole();
        if (parsed != null) return parsed;
        if (recipientStudent != null) return Role.STUDENT;
        if (recipientTeacher != null) return Role.TEACHER;
        return Role.ADMIN;
    }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }
    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
    public String getTargetAudience() { return targetAudience; }
    public void setTargetAudience(String targetAudience) { this.targetAudience = targetAudience; }
    public String getTargetRole() { return targetRole; }
    public void setTargetRole(String targetRole) { this.targetRole = targetRole; }
    public String getTargetClassName() { return targetClassName; }
    public void setTargetClassName(String targetClassName) { this.targetClassName = targetClassName; }
    public String getTargetSection() { return targetSection; }
    public void setTargetSection(String targetSection) { this.targetSection = targetSection; }
    public Long getTargetSchoolClassId() { return targetSchoolClassId; }
    public void setTargetSchoolClassId(Long targetSchoolClassId) { this.targetSchoolClassId = targetSchoolClassId; }
    public Long getTargetCourseId() { return targetCourseId; }
    public void setTargetCourseId(Long targetCourseId) { this.targetCourseId = targetCourseId; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
