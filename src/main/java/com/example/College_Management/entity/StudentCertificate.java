package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Persisted institutional Transfer Certificate (TC) or Character Certificate (CC)
 * containing an immutable snapshot of student and academic particulars at issue time.
 */
@Entity
@Table(name = "student_certificates")
@Getter
@Setter
public class StudentCertificate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "certificate_number", nullable = false, unique = true, length = 60)
    private String certificateNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "certificate_type", nullable = false, length = 40)
    private CertificateType certificateType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @Column(name = "student_code", length = 60)
    private String studentCode;

    @Column(name = "student_name", nullable = false, length = 160)
    private String studentName;

    @Column(name = "father_name", length = 140)
    private String fatherName;

    @Column(name = "mother_name", length = 140)
    private String motherName;

    @Column(name = "gender", length = 30)
    private String gender;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "class_section", length = 80)
    private String classSection;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "admission_date")
    private LocalDate admissionDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "leaving_date")
    private LocalDate leavingDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "school_name", nullable = false, length = 200)
    private String schoolName;

    @Column(name = "school_affiliation", length = 200)
    private String schoolAffiliation;

    @Column(name = "school_address", length = 300)
    private String schoolAddress;

    @Column(name = "school_logo_url", columnDefinition = "TEXT")
    private String schoolLogoUrl;

    @Column(name = "reason_for_leaving", length = 300)
    private String reasonForLeaving;

    @Column(name = "conduct", length = 120)
    private String conduct;

    @Column(name = "promoted_to", length = 160)
    private String promotedTo;

    @Column(name = "attendance_summary", length = 160)
    private String attendanceSummary;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "issued_by", length = 120)
    private String issuedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (issueDate == null) issueDate = LocalDate.now();
    }
}
