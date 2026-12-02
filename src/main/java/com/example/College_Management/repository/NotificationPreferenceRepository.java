package com.example.College_Management.repository;

import com.example.College_Management.entity.NotificationPreference;
import com.example.College_Management.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {
    Optional<NotificationPreference> findByRecipientRoleAndUserId(Role recipientRole, Long userId);
}
