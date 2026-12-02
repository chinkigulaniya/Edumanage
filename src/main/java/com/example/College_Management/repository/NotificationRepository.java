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

    @Query("SELECT n FROM Notification n WHERE UPPER(COALESCE(n.recipientRole, '')) = 'ADMIN' OR (n.recipientRole IS NULL AND n.recipientStudent IS NULL AND n.recipientTeacher IS NULL) ORDER BY n.createdAt DESC")
    List<Notification> findAdminNotificationsOrderByCreatedAtDesc();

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
}
