package com.example.College_Management.repository;

import com.example.College_Management.entity.LeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for formal student leave requests. */
@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    List<LeaveRequest> findByStudent_IdOrderByCreatedAtDesc(Long studentId);

    List<LeaveRequest> findAllByOrderByCreatedAtDesc();

    List<LeaveRequest> findByClassTeacher_Id(Long teacherId);

    List<LeaveRequest> findBySchoolClass_Id(Long schoolClassId);

    void deleteByStudent_Id(Long studentId);

    @Query("SELECT lr FROM LeaveRequest lr " +
           "WHERE (lr.classTeacher IS NOT NULL AND lr.classTeacher.id = :teacherId) " +
           "OR (lr.schoolClass IS NOT NULL AND lr.schoolClass.classTeacher IS NOT NULL AND lr.schoolClass.classTeacher.id = :teacherId) " +
           "OR (lr.student IS NOT NULL AND lr.student.teacher IS NOT NULL AND lr.student.teacher.id = :teacherId) " +
           "ORDER BY lr.createdAt DESC")
    List<LeaveRequest> findVisibleForTeacher(@Param("teacherId") Long teacherId);
}
