package com.example.College_Management.repository;

import com.example.College_Management.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    @Query("SELECT a FROM Assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity LEFT JOIN FETCH a.teacher WHERE a.teacher.id = :teacherId ORDER BY a.id DESC")
    List<Assignment> findByTeacher_Id(@Param("teacherId") Long teacherId);

    List<Assignment> findBySchoolClass_Id(Long schoolClassId);

    @Query("SELECT a FROM Assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity LEFT JOIN FETCH a.teacher WHERE a.schoolClass.id IN :schoolClassIds ORDER BY a.id DESC")
    List<Assignment> findBySchoolClass_IdIn(@Param("schoolClassIds") Collection<Long> schoolClassIds);

    @Query("SELECT a FROM Assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity LEFT JOIN FETCH a.teacher ORDER BY a.id DESC")
    List<Assignment> findAllWithRelationsOrderByIdDesc();

    @Query("SELECT a FROM Assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity LEFT JOIN FETCH a.teacher WHERE a.id = :id")
    Optional<Assignment> findByIdWithRelations(@Param("id") Long id);
}