package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "talent_comments")
@Getter
@Setter
public class TalentComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false)
    private TalentPost post;

    @Column(name = "commenter_user_id", nullable = false, length = 64)
    private String commenterUserId;

    @Column(name = "commenter_name", nullable = false, length = 120)
    private String commenterName;

    @Column(name = "commenter_role", nullable = false, length = 32)
    private String commenterRole;

    @Column(name = "comment_text", columnDefinition = "TEXT", nullable = false)
    private String commentText;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
