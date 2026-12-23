package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Shared institutional branding settings (school/college name, affiliation, address, and logo)
 * applied automatically across official TC, CC, and Student Marksheet PDF documents.
 */
@Entity
@Table(name = "institution_profiles")
@Getter
@Setter
public class InstitutionProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "school_name", nullable = false, length = 200)
    private String schoolName;

    @Column(name = "school_affiliation", length = 220)
    private String schoolAffiliation;

    @Column(name = "school_address", length = 300)
    private String schoolAddress;

    @Column(name = "logo_url", columnDefinition = "TEXT")
    private String logoUrl;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void onSave() {
        updatedAt = LocalDateTime.now();
    }
}
