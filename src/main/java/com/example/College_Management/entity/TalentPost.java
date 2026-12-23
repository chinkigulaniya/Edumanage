package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "talent_posts")
@Getter
@Setter
public class TalentPost {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TalentCategory category = TalentCategory.OTHER;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 20)
    private TalentMediaType mediaType = TalentMediaType.NONE;

    @Column(name = "media_url", columnDefinition = "TEXT")
    private String mediaUrl;

    @Column(name = "media_file_path", length = 500)
    private String mediaFilePath;

    @Column(name = "media_file_name", length = 255)
    private String mediaFileName;

    @Column(name = "media_content_type", length = 150)
    private String mediaContentType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student authorStudent;

    @Column(name = "author_user_id", length = 64)
    private String authorUserId;

    @Column(name = "author_name", length = 120, nullable = false)
    private String authorName;

    @Column(name = "author_role", length = 32, nullable = false)
    private String authorRole;

    @Column(name = "author_class_section", length = 80)
    private String authorClassSection;

    @Column(name = "likes_count", nullable = false, columnDefinition = "integer default 0")
    private int likesCount = 0;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (category == null) category = TalentCategory.OTHER;
        if (mediaType == null) mediaType = TalentMediaType.NONE;
    }
}
