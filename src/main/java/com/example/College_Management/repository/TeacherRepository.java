package com.example.College_Management.repository;

import com.example.College_Management.entity.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TeacherRepository extends JpaRepository<Teacher, Long> {

    Optional<Teacher> findByTeacherIdIgnoreCase(String teacherId);

    List<Teacher> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);
    // 🔥 Ye line add karein

    @Query("SELECT COALESCE (MAX(t.id),0) FROM Teacher t")
    Long findMaxId();
}
