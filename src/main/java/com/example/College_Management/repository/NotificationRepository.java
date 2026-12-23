package com.example.College_Management.repository;

import com.example.College_Management.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByRecipientStudent_IdOrderByCreatedAtDesc(Long studentId);
    List<Notification> findByRecipientTeacher_IdOrderByCreatedAtDesc(Long teacherId);
    List<Notification> findByRecipientRoleOrderByCreatedAtDesc(String recipientRole);

    @Query("""
        SELECT n FROM Notification n
        WHERE n.active = true AND (
            n.recipientStudent.id = :studentId
            OR (
                n.recipientStudent IS NULL AND n.recipientTeacher IS NULL
                AND UPPER(COALESCE(n.targetRole, '')) IN ('ALL', 'STUDENT')
                AND (
                    n.targetClassName IS NULL OR TRIM(n.targetClassName) = '' OR UPPER(TRIM(n.targetClassName)) = 'ALL'
                    OR (
                        UPPER(TRIM(n.targetClassName)) = UPPER(TRIM(COALESCE(:className, '')))
                        AND (
                            n.targetSection IS NULL OR TRIM(n.targetSection) = '' OR UPPER(TRIM(n.targetSection)) = 'ALL'
                            OR UPPER(TRIM(n.targetSection)) = UPPER(TRIM(COALESCE(:section, '')))
                        )
                    )
                )
            )
        )
        ORDER BY n.createdAt DESC
    """)
    List<Notification> findActiveForStudent(@Param("studentId") Long studentId,
                                            @Param("className") String className,
                                            @Param("section") String section);

    @Query("""
        SELECT n FROM Notification n
        WHERE n.active = true
          AND n.recipientStudent IS NULL AND n.recipientTeacher IS NULL
          AND UPPER(COALESCE(n.targetRole, '')) IN ('ALL', 'STUDENT')
          AND n.targetSchoolClassId = :schoolClassId
        ORDER BY n.createdAt DESC
    """)
    List<Notification> findActiveForStudentBySchoolClassId(@Param("schoolClassId") Long schoolClassId);

    @Query("""
        SELECT n FROM Notification n
        WHERE n.active = true AND (
            n.recipientTeacher.id = :teacherId
            OR (
                n.recipientStudent IS NULL AND n.recipientTeacher IS NULL
                AND UPPER(COALESCE(n.targetRole, '')) IN ('ALL', 'TEACHER')
            )
        )
        ORDER BY n.createdAt DESC
    """)
    List<Notification> findActiveForTeacher(@Param("teacherId") Long teacherId);

    @Query("SELECT n FROM Notification n WHERE n.active = true AND (UPPER(COALESCE(n.recipientRole, '')) = 'ADMIN' OR (n.recipientRole IS NULL AND n.recipientStudent IS NULL AND n.recipientTeacher IS NULL AND n.targetRole IS NULL)) ORDER BY n.createdAt DESC")
    List<Notification> findAdminNotificationsOrderByCreatedAtDesc();

    List<Notification> findByActiveTrueOrderByCreatedAtDesc();

    List<Notification> findAllByOrderByCreatedAtDesc();

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.recipientStudent.id = :studentId AND n.read = false")
    int markAllReadForStudent(@Param("studentId") Long studentId);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.recipientTeacher.id = :teacherId AND n.read = false")
    int markAllReadForTeacher(@Param("teacherId") Long teacherId);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE (UPPER(COALESCE(n.recipientRole, '')) = 'ADMIN' OR (n.recipientRole IS NULL AND n.recipientStudent IS NULL AND n.recipientTeacher IS NULL)) AND n.read = false")
    int markAllReadForAdmin();

    @Modifying
    @jakarta.transaction.Transactional
    void deleteByRecipientStudent_Id(Long studentId);

    @Modifying
    @jakarta.transaction.Transactional
    void deleteByRecipientTeacher_Id(Long teacherId);
}
