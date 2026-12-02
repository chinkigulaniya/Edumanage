package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Data;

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
    private LocalDate dateOfBirth;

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

    private LocalDate joiningDate;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Enumerated(EnumType.STRING)
    private Role role = Role.TEACHER;

    @Column(name = "can_broadcast_to_all_students", columnDefinition = "boolean default false")
    private boolean canBroadcastToAllStudents = false;

    @Column(name = "can_broadcast_to_all_teachers", columnDefinition = "boolean default false")
    private boolean canBroadcastToAllTeachers = false;


    @OneToMany(mappedBy = "teacher", cascade = CascadeType.ALL)
    private List<Student> students = new ArrayList<>();

}
