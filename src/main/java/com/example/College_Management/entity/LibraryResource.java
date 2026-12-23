package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "library_resources", indexes = {
        @Index(name = "idx_library_class_section", columnList = "class_name, section"),
        @Index(name = "idx_library_subject", columnList = "subject_name")
})
@Getter
@Setter
public class LibraryResource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(name = "subject_name", nullable = false, length = 120)
    private String subject;

    @Column(name = "class_name", nullable = false, length = 60)
    private String className = "ALL";

    @Column(name = "section", length = 20)
    private String section = "ALL";

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "file_path", nullable = false, length = 500)
    private String filePath;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "content_type", length = 150)
    private String contentType = "application/pdf";

    @Column(name = "uploaded_by", nullable = false, length = 120)
    private String uploadedBy;

    @Column(name = "uploaded_by_user_id", length = 64)
    private String uploadedByUserId;

    @Column(name = "uploaded_by_role", length = 32)
    private String uploadedByRole;

    @Column(name = "upload_date", nullable = false)
    private LocalDate uploadDate;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (uploadDate == null) uploadDate = LocalDate.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        normalizeClassSection();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
        normalizeClassSection();
    }

    public void normalizeClassSection() {
        className = (className == null || className.isBlank()) ? "ALL" : className.trim();
        section = (section == null || section.isBlank()) ? "ALL" : section.trim().toUpperCase();
    }
}
