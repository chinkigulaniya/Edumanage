package com.example.College_Management.repository;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {

    @Query("SELECT s FROM Student s LEFT JOIN FETCH s.teacher WHERE s.id = :id")
    Optional<Student> findByIdWithTeacher(@Param("id") Long id);

    Optional<Student> findByStudentIdIgnoreCase(String studentId);

    List<Student> findByTeacher(Teacher teacher);

    List<Student> findByTeacherId(Long teacherId);

    // 🔥 Ye line add karein

    @Query("SELECT MAX(s.id) FROM Student s")
    Long findMaxId();

    @Query("SELECT s FROM Student s LEFT JOIN FETCH s.teacher")
    List<Student> findAllWithTeacher();

    /* =====================================================
       ✅ ADMIN DELETE (no restriction)
       ===================================================== */
    @Modifying
    @Transactional
    @Query("DELETE FROM Student s WHERE s.id = :studentId")
    int deleteByAdmin(@Param("studentId") Long studentId);

    /* =====================================================
       ✅ TEACHER DELETE (only own students)
       ===================================================== */
    @Modifying
    @Transactional
    @Query("""
        DELETE FROM Student s
        WHERE s.id = :studentId
        AND s.teacher.id = :teacherId
    """)
    int deleteByTeacher(
            @Param("studentId") Long studentId,
            @Param("teacherId") Long teacherId
    );
}
