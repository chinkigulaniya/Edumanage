package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "attendance",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_attendance_student_class_date_period",
                        columnNames = {"student_id", "school_class_id", "attendance_date", "period_no"}
                )
        },
        indexes = {
                @Index(name = "idx_attendance_class_date_period", columnList = "school_class_id, attendance_date, period_no"),
                @Index(name = "idx_attendance_student_date", columnList = "student_id, attendance_date")
        }
)
@Data
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_class_id", nullable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id")
    private Subject subject;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Column(name = "period_no", nullable = false, columnDefinition = "integer default 1")
    private Integer periodNo = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceStatus status = AttendanceStatus.PRESENT;

    @Column(name = "marked_by", length = 64)
    private String markedBy;

    @Column(name = "marked_by_name", length = 120)
    private String markedByName;

    @Column(name = "locked", nullable = false, columnDefinition = "boolean default true")
    private boolean locked = true;

    @Column(name = "marked_at")
    private LocalDateTime markedAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (periodNo == null) periodNo = 1;
        if (status == null) status = AttendanceStatus.PRESENT;
        if (markedAt == null) markedAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
