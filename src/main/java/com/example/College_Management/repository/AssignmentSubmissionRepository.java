package com.example.College_Management.repository;

import com.example.College_Management.entity.AssignmentSubmission;
import com.example.College_Management.entity.SubmissionStatus;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface AssignmentSubmissionRepository
        extends JpaRepository<AssignmentSubmission, Long> {

    long countByStudentId(Long studentId);

    long countByStudentIdAndStatus(Long studentId, SubmissionStatus status);

    long countByStudentIdAndStatusIn(Long studentId, Collection<SubmissionStatus> statuses);

    @Query("SELECT s FROM AssignmentSubmission s JOIN FETCH s.assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity LEFT JOIN FETCH a.teacher WHERE s.student.id = :studentId ORDER BY a.id DESC")
    List<AssignmentSubmission> findByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT s FROM AssignmentSubmission s JOIN FETCH s.student st JOIN FETCH s.assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity WHERE a.id = :assignmentId ORDER BY st.firstName ASC, st.lastName ASC")
    List<AssignmentSubmission> findByAssignmentId(@Param("assignmentId") Long assignmentId);

    long countByStatus(SubmissionStatus status);

    AssignmentSubmission findByStudentIdAndAssignmentId(Long studentId, Long assignmentId);

    long countByAssignment_Teacher_IdAndStatus(Long teacherId, SubmissionStatus status);

    long countByAssignment_Teacher_IdAndStatusIn(Long teacherId, Collection<SubmissionStatus> statuses);

    @Query("SELECT s.student.id, " +
           "SUM(CASE WHEN s.status IN (com.example.College_Management.entity.SubmissionStatus.SUBMITTED, com.example.College_Management.entity.SubmissionStatus.LATE) THEN 1L ELSE 0L END), " +
           "SUM(CASE WHEN s.status = com.example.College_Management.entity.SubmissionStatus.GRADED THEN 1L ELSE 0L END), " +
           "SUM(CASE WHEN s.status IN (com.example.College_Management.entity.SubmissionStatus.PENDING, com.example.College_Management.entity.SubmissionStatus.NOT_SUBMITTED) THEN 1L ELSE 0L END), " +
           "COUNT(s) " +
           "FROM AssignmentSubmission s WHERE s.student.id IN :studentIds GROUP BY s.student.id")
    List<Object[]> summarizeCountsByStudentIds(@Param("studentIds") Collection<Long> studentIds);

    @Query("SELECT s.assignment.id, " +
           "SUM(CASE WHEN s.status IN (com.example.College_Management.entity.SubmissionStatus.SUBMITTED, com.example.College_Management.entity.SubmissionStatus.LATE) THEN 1L ELSE 0L END), " +
           "SUM(CASE WHEN s.status = com.example.College_Management.entity.SubmissionStatus.GRADED THEN 1L ELSE 0L END), " +
           "SUM(CASE WHEN s.status IN (com.example.College_Management.entity.SubmissionStatus.PENDING, com.example.College_Management.entity.SubmissionStatus.NOT_SUBMITTED) THEN 1L ELSE 0L END), " +
           "COUNT(s) " +
           "FROM AssignmentSubmission s WHERE s.assignment.id IN :assignmentIds GROUP BY s.assignment.id")
    List<Object[]> summarizeCountsByAssignmentIds(@Param("assignmentIds") Collection<Long> assignmentIds);

    @Query("SELECT s.student.id, s.assignment.id FROM AssignmentSubmission s WHERE s.student.id IN :studentIds AND s.assignment.id IS NOT NULL")
    List<Object[]> findStudentAssignmentPairsByStudentIds(@Param("studentIds") Collection<Long> studentIds);

    @Query("SELECT s FROM AssignmentSubmission s JOIN FETCH s.assignment a LEFT JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subjectEntity LEFT JOIN FETCH a.teacher JOIN FETCH s.student st ORDER BY a.id DESC, st.firstName ASC")
    List<AssignmentSubmission> findAllWithRelations();

    @Modifying
    @Transactional
    void deleteByStudent_Id(Long studentId);

    @Query("""
    SELECT s.assignment.subject,
           SUM(CASE WHEN s.status IN ('SUBMITTED', 'GRADED') THEN 1 ELSE 0 END),
           COUNT(s)
    FROM AssignmentSubmission s
    WHERE s.student.id = :studentId
    GROUP BY s.assignment.subject
""")
    List<Object[]> assignmentStatusBySubject(@Param("studentId") Long studentId);
}