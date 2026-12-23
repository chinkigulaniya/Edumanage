package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Snapshot of a deleted Student or Teacher record stored safely before physical deletion
 * so Admin can inspect deleted data, export backups, or restore records with one click.
 */
@Entity
@Table(name = "archived_records")
@Getter
@Setter
public class ArchivedRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entity_type", nullable = false, length = 30)
    private String entityType;

    @Column(name = "original_id")
    private Long originalId;

    @Column(name = "code_id", length = 60)
    private String codeId;

    @Column(name = "display_name", nullable = false, length = 180)
    private String displayName;

    @Column(name = "subtitle", length = 260)
    private String subtitle;

    @Column(name = "snapshot_json", columnDefinition = "TEXT", nullable = false)
    private String snapshotJson;

    @Column(name = "deleted_by", length = 120)
    private String deletedBy;

    @Column(name = "deleted_at", nullable = false)
    private LocalDateTime deletedAt;

    @Column(name = "restored", nullable = false, columnDefinition = "boolean default false")
    private boolean restored = false;

    @Column(name = "restored_at")
    private LocalDateTime restoredAt;

    @PrePersist
    void onCreate() {
        if (deletedAt == null) deletedAt = LocalDateTime.now();
    }
}
