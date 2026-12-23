package com.example.College_Management.repository;

import com.example.College_Management.entity.LibraryResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LibraryResourceRepository extends JpaRepository<LibraryResource, Long> {

    List<LibraryResource> findAllByOrderByUploadDateDescIdDesc();

    @Query("""
        SELECT r FROM LibraryResource r
        WHERE UPPER(TRIM(r.className)) = 'ALL'
           OR (
               UPPER(TRIM(r.className)) = UPPER(TRIM(COALESCE(:className, '')))
               AND (
                   r.section IS NULL OR TRIM(r.section) = '' OR UPPER(TRIM(r.section)) = 'ALL'
                   OR UPPER(TRIM(r.section)) = UPPER(TRIM(COALESCE(:section, '')))
               )
           )
        ORDER BY r.uploadDate DESC, r.id DESC
    """)
    List<LibraryResource> findVisibleForStudent(@Param("className") String className,
                                                @Param("section") String section);
}
