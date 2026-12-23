package com.example.College_Management.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "students")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Auto Generated -> STU001
    @Column(unique = true, updatable = false)
    private String studentId;

    // Personal Info
    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    private String gender;

    @Column(name = "father_name", length = 120)
    private String fatherName;

    @Column(name = "mother_name", length = 120)
    private String motherName;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate dateOfBirth;

    // Contact Info
    @Column(unique = true)
    private String email;

    private String phone;

    // School Academic Info (Class & Section replace Course & Semester)
    @Column(name = "class_name", length = 60)
    private String className;

    @Column(name = "section", length = 20)
    private String section;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_class_id")
    private SchoolClass schoolClass;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate admissionDate;

    @ElementCollection
    @CollectionTable(
            name = "student_subjects",
            joinColumns = @JoinColumn(name = "student_id")
    )
    @Column(name = "subject")
    private List<String> subjects = new ArrayList<>();

    public List<String> getSubjects() {
        return subjects;
    }

    public void setSubjects(List<String> subjects) {
        this.subjects = subjects != null ? new ArrayList<>(subjects) : new ArrayList<>();
    }

    private Integer attendancePercentage = 0;
    private Integer totalAssignment = 0;
    private Integer pendingAssignments = 0;
    private Integer submitAssignment = 0;
    private Integer totalExpenses = 0;
    private Integer pendingPay = 0;
    private Integer payed = 0;

    private String performanceGrade;
    private String Address;

    @Column(name = "photo_url", columnDefinition = "TEXT")
    private String photoUrl;

    // Status
    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;

    @Enumerated(EnumType.STRING)
    private Role role = Role.STUDENT;

    @JsonIgnore
    @Column(name = "password_hash", length = 120)
    private String passwordHash;

    @Column(name = "password_changed", nullable = false, columnDefinition = "boolean default false")
    private boolean passwordChanged = false;

    @PrePersist
    public void generateStudentId() {
        if (this.studentId == null || this.studentId.isBlank()) {
            this.studentId = "STU" + System.currentTimeMillis();
        }
    }

    @Transient
    public String getFullName() {
        String fn = firstName != null ? firstName.trim() : "";
        String ln = lastName != null ? lastName.trim() : "";
        return (fn + " " + ln).trim();
    }

    @Transient
    public String getClassSectionLabel() {
        String cn = className != null ? className.trim() : "";
        String sec = section != null ? section.trim() : "";
        if (cn.isEmpty()) return "Unassigned";
        return sec.isEmpty() ? cn : (cn + " (" + sec + ")");
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "teacher_id", nullable = true)
    private Teacher teacher;

    @OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AssignmentSubmission> assignmentSubmissions;
}
