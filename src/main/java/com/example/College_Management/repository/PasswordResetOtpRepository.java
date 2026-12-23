package com.example.College_Management.repository;

import com.example.College_Management.entity.PasswordResetOtp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for OTP password-reset verification records.
 */
@Repository
public interface PasswordResetOtpRepository extends JpaRepository<PasswordResetOtp, Long> {

    List<PasswordResetOtp> findByAccountRoleAndAccountIdAndUsedFalse(String accountRole, Long accountId);

    Optional<PasswordResetOtp> findTopByAccountRoleAndAccountIdOrderByCreatedAtDesc(String accountRole, Long accountId);

    Optional<PasswordResetOtp> findFirstByResetTokenAndUsedFalseOrderByCreatedAtDesc(String resetToken);
}
