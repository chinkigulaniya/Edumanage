package com.example.College_Management.repository;

import com.example.College_Management.entity.TalentCategory;
import com.example.College_Management.entity.TalentPost;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TalentPostRepository extends JpaRepository<TalentPost, Long> {

    List<TalentPost> findAllByOrderByCreatedAtDesc();

    List<TalentPost> findByCategoryOrderByCreatedAtDesc(TalentCategory category);

    List<TalentPost> findByAuthorStudent_IdOrderByCreatedAtDesc(Long studentId);
}
