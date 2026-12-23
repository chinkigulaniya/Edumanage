package com.example.College_Management.repository;

import com.example.College_Management.entity.Subject;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubjectRepository extends JpaRepository<Subject, Long> {

    List<Subject> findAllByOrderBySubjectNameAsc();

    List<Subject> findByActiveTrueOrderBySubjectNameAsc();

    Optional<Subject> findBySubjectCodeIgnoreCase(String subjectCode);

    Optional<Subject> findBySubjectNameIgnoreCase(String subjectName);
}
