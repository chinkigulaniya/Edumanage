package com.example.College_Management.repository;

import com.example.College_Management.entity.NotificationRead;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

public interface NotificationReadRepository extends JpaRepository<NotificationRead, Long> {

    boolean existsByNotification_IdAndUserRoleAndUserId(Long notificationId, String userRole, Long userId);

    @Query("SELECT nr.notification.id FROM NotificationRead nr WHERE nr.userRole = :userRole AND nr.userId = :userId")
    Set<Long> findReadNotificationIds(@Param("userRole") String userRole, @Param("userId") Long userId);

    List<NotificationRead> findByUserRoleAndUserId(String userRole, Long userId);

    @Modifying
    @Transactional
    void deleteByNotification_Id(Long notificationId);
}
