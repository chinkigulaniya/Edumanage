package com.example.College_Management.entity;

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

    @DateTimeFormat(pattern="yyyy-MM-dd")
    private LocalDate dateOfBirth;

    // Contact Info
    @Column(unique = true)
    private String email;

    private String phone;

    // Academic Info
    private String course;
    private String semester;

    @DateTimeFormat(pattern="yyyy-MM-dd")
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
        this.subjects = subjects;
    }
    private Integer attendancePercentage =0;
    private Integer totalAssignment=0;
    private Integer pendingAssignments=0;
    private Integer submitAssignment=0;
    private Integer totalExpenses=0;
    private Integer pendingPay=0;
    private Integer payed=0;

    private String performanceGrade;
    private String Address;
    // Status
    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;

    @Enumerated(EnumType.STRING)
    private Role role = Role.STUDENT;

    // Auto Student ID Logic
    @PrePersist
    public void generateStudentId() {
        this.studentId = "STU" + System.currentTimeMillis();
    }

    @ManyToOne (fetch = FetchType.LAZY,optional = true)
    @JoinColumn(name="teacher_id", nullable = true)
    private Teacher teacher;

    // Student.java mein
    @OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AssignmentSubmission> assignmentSubmissions;
}
