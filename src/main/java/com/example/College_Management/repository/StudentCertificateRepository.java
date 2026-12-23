package com.example.College_Management.repository;

import com.example.College_Management.entity.CertificateType;
import com.example.College_Management.entity.StudentCertificate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Persistence gateway for official student Transfer and Character Certificates.
 */
@Repository
public interface StudentCertificateRepository extends JpaRepository<StudentCertificate, Long> {

    List<StudentCertificate> findAllByOrderByCreatedAtDesc();

    List<StudentCertificate> findByStudent_Id(Long studentId);

    List<StudentCertificate> findByStudent_IdOrderByCreatedAtDesc(Long studentId);

    long countByCertificateType(CertificateType certificateType);

    boolean existsByCertificateNumber(String certificateNumber);
}
