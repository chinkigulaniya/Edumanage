package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(
        name = "school_classes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_school_class_name_section", columnNames = {"class_name", "section"})
        }
)
@Getter
@Setter
public class SchoolClass {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "class_name", nullable = false, length = 60)
    private String className;

    @Column(name = "section", nullable = false, length = 20)
    private String section;

    @Column(name = "class_code", length = 60)
    private String classCode;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "active", nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id")
    private Teacher classTeacher;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "school_class_subjects",
            joinColumns = @JoinColumn(name = "school_class_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id")
    )
    @OrderBy("subjectName ASC")
    private Set<Subject> subjects = new LinkedHashSet<>();

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        normalizeFields();
    }

    @PreUpdate
    void onUpdate() {
        normalizeFields();
    }

    public void normalizeFields() {
        if (className != null) className = className.trim();
        if (section != null) section = section.trim().toUpperCase();
        if ((classCode == null || classCode.isBlank()) && className != null && section != null) {
            classCode = (className + "-" + section).toUpperCase().replaceAll("\\s+", "-");
        }
    }

    @Transient
    public String getDisplayLabel() {
        String cn = className != null ? className : "";
        String sec = section != null ? section : "";
        return sec.isBlank() ? cn : (cn + " - Section " + sec);
    }
}
