package com.example.College_Management.repository;


import com.example.College_Management.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssignmentRepository
        extends JpaRepository<Assignment, Long> {

    List<Assignment> findByTeacher_Id(Long teacherId);




}