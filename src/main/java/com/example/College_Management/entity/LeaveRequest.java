package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** Formal leave application submitted by a student to their Class Teacher and visible to Admin. */
@Entity
@Table(name = "leave_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LeaveRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_class_id")
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_teacher_id")
    private Teacher classTeacher;

    @Column(name = "leave_type", nullable = false, length = 50)
    private String leaveType;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    @Column(name = "total_days", nullable = false)
    private Integer totalDays = 1;

    @Column(name = "subject_line", nullable = false, length = 180)
    private String subjectLine;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String reason;

    @Column(name = "parent_contact", length = 80)
    private String parentContact;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LeaveStatus status = LeaveStatus.PENDING;

    @Column(name = "reviewer_name", length = 120)
    private String reviewerName;

    @Column(name = "reviewer_role", length = 30)
    private String reviewerRole;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Column(name = "review_remarks", columnDefinition = "TEXT")
    private String reviewRemarks;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.status == null) {
            this.status = LeaveStatus.PENDING;
        }
        if (this.fromDate != null && this.toDate != null && !this.toDate.isBefore(this.fromDate)) {
            this.totalDays = (int) ChronoUnit.DAYS.between(this.fromDate, this.toDate) + 1;
        } else if (this.totalDays == null || this.totalDays < 1) {
            this.totalDays = 1;
        }
    }
}
