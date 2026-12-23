package com.example.College_Management.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "teachers")
@Data
public class Teacher {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String teacherId;   // TEAC001

    // Personal Info
    private String firstName;
    private String lastName;
    private String gender;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate dateOfBirth;

    @Column(name = "photo_url", columnDefinition = "TEXT")
    private String photoUrl;

    // Contact Info
    private String email;
    private String phone;

    // Professional Info
    private String department;
    private String designation;
    private String qualification;
    private int experience;

    // Address
    private String address;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate joiningDate;

    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;

    @Enumerated(EnumType.STRING)
    private Role role = Role.TEACHER;

    @JsonIgnore
    @Column(name = "password_hash", length = 120)
    private String passwordHash;

    @Column(name = "password_changed", nullable = false, columnDefinition = "boolean default false")
    private boolean passwordChanged = false;

    @Column(name = "can_broadcast_to_all_students", columnDefinition = "boolean default false")
    private boolean canBroadcastToAllStudents = false;

    @Column(name = "can_broadcast_to_all_teachers", columnDefinition = "boolean default false")
    private boolean canBroadcastToAllTeachers = false;

    @Column(name = "can_mark_attendance", nullable = false, columnDefinition = "boolean default true")
    private boolean canMarkAttendance = true;

    @Column(name = "can_grade_assignments", nullable = false, columnDefinition = "boolean default true")
    private boolean canGradeAssignments = true;

    @Column(name = "can_post_notices", nullable = false, columnDefinition = "boolean default true")
    private boolean canPostNotices = true;

    @Column(name = "can_manage_course_students", nullable = false, columnDefinition = "boolean default false")
    private boolean canManageCourseStudents = false;

    @Transient
    public String getFullName() {
        String fn = firstName != null ? firstName.trim() : "";
        String ln = lastName != null ? lastName.trim() : "";
        return (fn + " " + ln).trim();
    }

    @OneToMany(mappedBy = "teacher")
    private List<Student> students = new ArrayList<>();

}
