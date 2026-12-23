package com.example.College_Management.repository;

import com.example.College_Management.entity.StudentMarksheet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Persistence repository for official Student Marksheets.
 */
@Repository
public interface StudentMarksheetRepository extends JpaRepository<StudentMarksheet, Long> {

    List<StudentMarksheet> findAllByOrderByCreatedAtDesc();

    List<StudentMarksheet> findByStudent_Id(Long studentId);

    List<StudentMarksheet> findByStudent_IdInOrderByCreatedAtDesc(Collection<Long> studentIds);

    boolean existsByMarksheetNumber(String marksheetNumber);
}
