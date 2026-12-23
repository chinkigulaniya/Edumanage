package com.example.College_Management.repository;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {

    @Query("SELECT s FROM Student s LEFT JOIN FETCH s.teacher LEFT JOIN FETCH s.schoolClass WHERE s.id = :id")
    Optional<Student> findByIdWithTeacher(@Param("id") Long id);

    Optional<Student> findByStudentIdIgnoreCase(String studentId);

    Optional<Student> findFirstByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<Student> findByTeacher(Teacher teacher);

    List<Student> findByTeacherId(Long teacherId);

    @Query("SELECT s FROM Student s LEFT JOIN FETCH s.teacher LEFT JOIN FETCH s.schoolClass WHERE UPPER(s.className) = UPPER(:className) AND UPPER(s.section) = UPPER(:section) ORDER BY s.firstName ASC, s.lastName ASC")
    List<Student> findByClassNameAndSectionIgnoreCase(@Param("className") String className,
                                                      @Param("section") String section);

    List<Student> findByClassNameIgnoreCase(String className);

    List<Student> findBySchoolClass_Id(Long schoolClassId);

    List<Student> findBySchoolClass_IdIn(Collection<Long> schoolClassIds);

    @Query("SELECT MAX(s.id) FROM Student s")
    Long findMaxId();

    @Query("SELECT DISTINCT s FROM Student s LEFT JOIN FETCH s.teacher LEFT JOIN FETCH s.schoolClass ORDER BY s.id ASC")
    List<Student> findAllWithTeacher();

    @Modifying
    @Transactional
    @Query("DELETE FROM Student s WHERE s.id = :studentId")
    int deleteByAdmin(@Param("studentId") Long studentId);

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
