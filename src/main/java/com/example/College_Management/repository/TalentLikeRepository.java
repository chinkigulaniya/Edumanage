package com.example.College_Management.repository;

import com.example.College_Management.entity.TalentLike;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Set;

@Repository
public interface TalentLikeRepository extends JpaRepository<TalentLike, Long> {

    Optional<TalentLike> findByPost_IdAndUserId(Long postId, String userId);

    boolean existsByPost_IdAndUserId(Long postId, String userId);

    long countByPost_Id(Long postId);

    @Query("SELECT tl.post.id FROM TalentLike tl WHERE tl.userId = :userId")
    Set<Long> findLikedPostIdsByUserId(@Param("userId") String userId);

    @Modifying
    @Transactional
    void deleteByPost_Id(Long postId);
}
