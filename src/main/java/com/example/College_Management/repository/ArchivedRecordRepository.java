package com.example.College_Management.repository;

import com.example.College_Management.entity.ArchivedRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository for soft-deleted Student and Teacher snapshots (Recycle Bin & Backups).
 */
@Repository
public interface ArchivedRecordRepository extends JpaRepository<ArchivedRecord, Long> {

    List<ArchivedRecord> findAllByOrderByDeletedAtDesc();

    List<ArchivedRecord> findByEntityTypeOrderByDeletedAtDesc(String entityType);

    long countByRestoredFalse();
}
