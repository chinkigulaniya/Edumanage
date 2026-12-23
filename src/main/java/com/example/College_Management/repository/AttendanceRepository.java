package com.example.College_Management.repository;

import com.example.College_Management.entity.Attendance;
import com.example.College_Management.entity.AttendanceStatus;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    @Query("SELECT a FROM Attendance a JOIN FETCH a.student WHERE a.schoolClass.id = :schoolClassId AND a.attendanceDate = :date AND a.periodNo = :periodNo")
    List<Attendance> findBySchoolClassDatePeriodWithStudent(@Param("schoolClassId") Long schoolClassId,
                                                            @Param("date") LocalDate date,
                                                            @Param("periodNo") Integer periodNo);

    Optional<Attendance> findByStudent_IdAndSchoolClass_IdAndAttendanceDateAndPeriodNo(Long studentId,
                                                                                         Long schoolClassId,
                                                                                         LocalDate attendanceDate,
                                                                                         Integer periodNo);

    @Query("SELECT a FROM Attendance a JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subject WHERE a.student.id = :studentId AND a.attendanceDate BETWEEN :start AND :end ORDER BY a.attendanceDate ASC, a.periodNo ASC")
    List<Attendance> findStudentAttendanceBetween(@Param("studentId") Long studentId,
                                                  @Param("start") LocalDate start,
                                                  @Param("end") LocalDate end);

    @Query("SELECT a FROM Attendance a JOIN FETCH a.schoolClass LEFT JOIN FETCH a.subject WHERE a.student.id = :studentId ORDER BY a.attendanceDate DESC, a.periodNo DESC")
    List<Attendance> findByStudentIdWithSchoolClassOrderByDateDesc(@Param("studentId") Long studentId);

    long countByStudent_Id(Long studentId);

    long countByStudent_IdAndStatus(Long studentId, AttendanceStatus status);

    @Query("SELECT a FROM Attendance a JOIN FETCH a.student JOIN FETCH a.schoolClass sc LEFT JOIN FETCH sc.classTeacher LEFT JOIN FETCH a.subject ORDER BY a.attendanceDate DESC, a.periodNo DESC")
    List<Attendance> findAllWithRelationsOrderByDateDesc();

    @Query("SELECT a FROM Attendance a JOIN FETCH a.student JOIN FETCH a.schoolClass sc LEFT JOIN FETCH sc.classTeacher LEFT JOIN FETCH a.subject WHERE sc.id = :schoolClassId ORDER BY a.attendanceDate DESC, a.periodNo DESC")
    List<Attendance> findBySchoolClassIdWithRelationsOrderByDateDesc(@Param("schoolClassId") Long schoolClassId);

    List<Attendance> findByAttendanceDateBetween(LocalDate start, LocalDate end);

    @Modifying
    @Transactional
    @Query("UPDATE Attendance a SET a.locked = :locked WHERE a.schoolClass.id = :schoolClassId AND a.attendanceDate = :date AND a.periodNo = :periodNo")
    int updateLockStatus(@Param("schoolClassId") Long schoolClassId,
                         @Param("date") LocalDate date,
                         @Param("periodNo") Integer periodNo,
                         @Param("locked") boolean locked);

    @Modifying
    @Transactional
    void deleteBySchoolClass_Id(Long schoolClassId);

    @Modifying
    @Transactional
    void deleteByStudent_Id(Long studentId);
}
