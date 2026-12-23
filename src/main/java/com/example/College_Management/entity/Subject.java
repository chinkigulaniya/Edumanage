package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "subjects")
@Getter
@Setter
public class Subject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subject_code", length = 40)
    private String subjectCode;

    @Column(name = "subject_name", length = 120)
    private String subjectName;

    @Column(name = "description", length = 400)
    private String description;

    @Column(name = "active", nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (subjectName != null) subjectName = subjectName.trim();
        if (subjectCode != null) subjectCode = subjectCode.trim().toUpperCase();
    }
}