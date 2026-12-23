package com.example.College_Management.repository;

import com.example.College_Management.entity.AdminAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for institutional administrator credentials and recovery contact info.
 */
@Repository
public interface AdminAccountRepository extends JpaRepository<AdminAccount, Long> {

    Optional<AdminAccount> findFirstByAdminIdIgnoreCase(String adminId);

    Optional<AdminAccount> findFirstByEmailIgnoreCase(String email);

    Optional<AdminAccount> findFirstByPhone(String phone);
}
