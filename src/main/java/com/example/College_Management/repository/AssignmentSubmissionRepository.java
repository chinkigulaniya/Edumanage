package com.example.College_Management.repository;

import com.example.College_Management.entity.AssignmentSubmission;
import com.example.College_Management.entity.SubmissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AssignmentSubmissionRepository
        extends JpaRepository<AssignmentSubmission, Long> {

    long countByStudentId( Long studentId);

    long countByStudentIdAndStatus(Long studentId, SubmissionStatus status);

    // 🔥 student ke sab assignments
    List<AssignmentSubmission> findByStudentId(Long studentId);

    // 🔥 ek assignment ke sab submissions
    List<AssignmentSubmission> findByAssignmentId(Long assignmentId);

    // 🔥 dashboard global count
    long countByStatus(SubmissionStatus status);

    AssignmentSubmission findByStudentIdAndAssignmentId(Long studentId, Long assignmentId);

    // ✅ Ye count nikaalega kitne assignments Submitted/Pending hain specific teacher ke liye
    long countByAssignment_Teacher_IdAndStatus(Long teacherId, SubmissionStatus status);


    @Query("""
    SELECT s.assignment.subject,
           SUM(CASE WHEN s.status = 'SUBMITTED' THEN 1 ELSE 0 END),
           COUNT(s)
    FROM AssignmentSubmission s
    WHERE s.student.id = :studentId
    GROUP BY s.assignment.subject
""")
    List<Object[]> assignmentStatusBySubject(Long studentId);


}