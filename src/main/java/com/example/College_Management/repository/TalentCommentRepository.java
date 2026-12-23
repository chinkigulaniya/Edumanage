package com.example.College_Management.repository;

import com.example.College_Management.entity.TalentComment;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import java.util.List;

public interface TalentCommentRepository extends JpaRepository<TalentComment, Long> {

    List<TalentComment> findByPost_IdOrderByCreatedAtAsc(Long postId);

    List<TalentComment> findAllByOrderByCreatedAtAsc();

    @Modifying
    @Transactional
    void deleteByPost_Id(Long postId);
}
