package com.example.College_Management.repository;

import com.example.College_Management.entity.Grade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GradeRepository extends JpaRepository<Grade, Long> {

    void deleteByStudent_Id(Long studentId);

    @Query("""
        SELECT g.subject.subjectName, g.marks
        FROM Grade g
        WHERE g.student.id = :studentId
    """)
    List<Object[]> gradesByStudent(Long studentId);
    @Query("SELECT AVG (g.marks) FROM Grade g WHERE g.student.id=:studentId")
    double findAverageGradeByStudent_Id(Long studentId);
}