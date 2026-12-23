package com.example.College_Management.repository;

import com.example.College_Management.entity.SchoolClass;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SchoolClassRepository extends JpaRepository<SchoolClass, Long> {

    @Query("SELECT DISTINCT sc FROM SchoolClass sc LEFT JOIN FETCH sc.classTeacher LEFT JOIN FETCH sc.subjects ORDER BY sc.className ASC, sc.section ASC")
    List<SchoolClass> findAllWithRelations();

    @Query("SELECT sc FROM SchoolClass sc LEFT JOIN FETCH sc.classTeacher LEFT JOIN FETCH sc.subjects WHERE sc.id = :id")
    Optional<SchoolClass> findByIdWithRelations(@Param("id") Long id);

    @Query("SELECT sc FROM SchoolClass sc LEFT JOIN FETCH sc.classTeacher LEFT JOIN FETCH sc.subjects WHERE UPPER(sc.className) = UPPER(:className) AND UPPER(sc.section) = UPPER(:section)")
    Optional<SchoolClass> findByClassNameAndSectionIgnoreCase(@Param("className") String className,
                                                               @Param("section") String section);

    @Query("SELECT DISTINCT sc FROM SchoolClass sc LEFT JOIN FETCH sc.classTeacher LEFT JOIN FETCH sc.subjects WHERE sc.classTeacher.id = :teacherId ORDER BY sc.className ASC, sc.section ASC")
    List<SchoolClass> findByClassTeacherIdWithRelations(@Param("teacherId") Long teacherId);

    List<SchoolClass> findByClassTeacher_Id(Long teacherId);

    List<SchoolClass> findBySubjects_Id(Long subjectId);

    long countByActiveTrue();
}
