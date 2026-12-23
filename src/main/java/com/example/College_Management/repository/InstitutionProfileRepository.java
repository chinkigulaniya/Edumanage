package com.example.College_Management.repository;

import com.example.College_Management.entity.InstitutionProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for institutional branding and uploaded school/college logo settings.
 */
@Repository
public interface InstitutionProfileRepository extends JpaRepository<InstitutionProfile, Long> {
}
