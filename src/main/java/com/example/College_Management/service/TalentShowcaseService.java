package com.example.College_Management.service;

import com.example.College_Management.entity.Role;
import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.TalentCategory;
import com.example.College_Management.entity.TalentComment;
import com.example.College_Management.entity.TalentLike;
import com.example.College_Management.entity.TalentMediaType;
import com.example.College_Management.entity.TalentPost;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TalentCommentRepository;
import com.example.College_Management.repository.TalentLikeRepository;
import com.example.College_Management.repository.TalentPostRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

@Service
public class TalentShowcaseService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final TalentPostRepository postRepo;
    private final TalentLikeRepository likeRepo;
    private final TalentCommentRepository commentRepo;
    private final StudentRepository studentRepo;
    private final FileStorageService fileStorageService;
    private final CurrentUserAccessService accessService;

    public TalentShowcaseService(TalentPostRepository postRepo,
                                 TalentLikeRepository likeRepo,
                                 TalentCommentRepository commentRepo,
                                 StudentRepository studentRepo,
                                 FileStorageService fileStorageService,
                                 CurrentUserAccessService accessService) {
        this.postRepo = postRepo;
        this.likeRepo = likeRepo;
        this.commentRepo = commentRepo;
        this.studentRepo = studentRepo;
        this.fileStorageService = fileStorageService;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFeed(String categoryFilter) {
        Role role = accessService.currentRole();
        boolean isAdmin = (role == Role.ADMIN);
        boolean canModerate = (role == Role.ADMIN || role == Role.TEACHER);

        List<TalentPost> posts;
        if (isAdmin && categoryFilter != null && !categoryFilter.isBlank() && !"ALL".equalsIgnoreCase(categoryFilter)) {
            TalentCategory cat = TalentCategory.valueOf(categoryFilter.trim().toUpperCase());
            posts = postRepo.findByCategoryOrderByCreatedAtDesc(cat);
        } else {
            posts = postRepo.findAllByOrderByCreatedAtDesc();
        }

        String currentUserId = safeUserId();
        Set<Long> likedIds = likeRepo.findLikedPostIdsByUserId(currentUserId);

        List<TalentComment> allComments = commentRepo.findAllByOrderByCreatedAtAsc();
        Map<Long, List<Map<String, Object>>> commentsByPost = new HashMap<>();
        for (TalentComment c : allComments) {
            commentsByPost.computeIfAbsent(c.getPost().getId(), k -> new ArrayList<>())
                    .add(toCommentMap(c, isAdmin));
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (TalentPost p : posts) {
            Map<String, Object> m = toPostMap(p, likedIds.contains(p.getId()), canModerate, currentUserId,
                    commentsByPost.getOrDefault(p.getId(), List.of()), isAdmin);
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> createPost(String title,
                                          String description,
                                          String categoryStr,
                                          String mediaUrl,
                                          MultipartFile mediaFile) {
        Role role = accessService.currentRole();
        if (role != Role.STUDENT && role != Role.ADMIN && role != Role.TEACHER) {
            throw new AccessDeniedException("Authentication required to create a post");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Post title is required");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }

        TalentPost post = new TalentPost();
        post.setTitle(title.trim());
        post.setDescription(description.trim());
        post.setCategory(parseCategory(categoryStr));

        String userId = safeUserId();
        post.setAuthorUserId(userId);
        post.setAuthorRole(role.name());
        post.setAuthorName(safeDisplayName());

        if (role == Role.STUDENT) {
            Long sid = accessService.currentStudentId();
            Student student = studentRepo.findById(sid).orElse(null);
            if (student != null) {
                post.setAuthorStudent(student);
                post.setAuthorName(student.getFullName());
                post.setAuthorClassSection(student.getClassSectionLabel());
            }
        } else if (role == Role.TEACHER) {
            post.setAuthorClassSection("Teacher");
        } else {
            post.setAuthorClassSection("School Administration");
        }

        if (mediaFile != null && !mediaFile.isEmpty()) {
            String ct = mediaFile.getContentType() != null ? mediaFile.getContentType().toLowerCase() : "";
            String fn = mediaFile.getOriginalFilename() != null ? mediaFile.getOriginalFilename().toLowerCase() : "";
            TalentMediaType mediaType;
            if (ct.startsWith("video/") || fn.endsWith(".mp4") || fn.endsWith(".webm") || fn.endsWith(".mov")) {
                mediaType = TalentMediaType.VIDEO;
            } else if (ct.startsWith("image/") || fn.endsWith(".png") || fn.endsWith(".jpg") || fn.endsWith(".jpeg") || fn.endsWith(".gif") || fn.endsWith(".webp")) {
                mediaType = TalentMediaType.IMAGE;
            } else {
                throw new IllegalArgumentException("Only image or video files are supported for Talent Showcase");
            }
            FileStorageService.StoredFile stored = fileStorageService.store(mediaFile, "talent");
            post.setMediaType(mediaType);
            post.setMediaFilePath(stored.relativePath());
            post.setMediaFileName(stored.originalFileName());
            post.setMediaContentType(stored.contentType());
        } else if (mediaUrl != null && !mediaUrl.isBlank()) {
            String trimmedUrl = mediaUrl.trim();
            String lower = trimmedUrl.toLowerCase();
            if (!lower.startsWith("https://") && !lower.startsWith("http://") && !lower.startsWith("/talent/")) {
                throw new IllegalArgumentException("Media URL must start with http:// or https://");
            }
            post.setMediaUrl(trimmedUrl);
            if (lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.contains("youtube.com") || lower.contains("youtu.be")) {
                post.setMediaType(TalentMediaType.VIDEO);
            } else {
                post.setMediaType(TalentMediaType.IMAGE);
            }
        } else {
            post.setMediaType(TalentMediaType.NONE);
        }

        TalentPost saved = postRepo.save(post);
        if (saved.getMediaFilePath() != null) {
            saved.setMediaUrl("/talent/media/" + saved.getId());
            saved = postRepo.save(saved);
        }

        boolean canModerate = (role == Role.ADMIN || role == Role.TEACHER);
        return toPostMap(saved, false, canModerate, userId, List.of(), true);
    }

    @Transactional
    public Map<String, Object> toggleLike(Long postId) {
        TalentPost post = postRepo.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found"));
        String userId = safeUserId();
        Role role = accessService.currentRole();

        Optional<TalentLike> existing = likeRepo.findByPost_IdAndUserId(postId, userId);
        boolean likedNow;
        if (existing.isPresent()) {
            likeRepo.delete(existing.get());
            likedNow = false;
        } else {
            TalentLike like = new TalentLike();
            like.setPost(post);
            like.setUserId(userId);
            like.setUserRole(role.name());
            likeRepo.save(like);
            likedNow = true;
        }
        int totalLikes = (int) likeRepo.countByPost_Id(postId);
        post.setLikesCount(totalLikes);
        postRepo.save(post);

        return Map.of(
                "status", "success",
                "postId", postId,
                "liked", likedNow,
                "likesCount", totalLikes
        );
    }

    @Transactional
    public Map<String, Object> addComment(Long postId, String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Comment cannot be empty");
        }
        TalentPost post = postRepo.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found"));

        Role role = accessService.currentRole();
        TalentComment comment = new TalentComment();
        comment.setPost(post);
        comment.setCommenterUserId(safeUserId());
        comment.setCommenterRole(role.name());
        comment.setCommenterName(safeDisplayName());
        comment.setCommentText(text.trim());

        TalentComment saved = commentRepo.save(comment);
        return toCommentMap(saved, role == Role.ADMIN);
    }

    @Transactional
    public void deletePost(Long postId) {
        TalentPost post = postRepo.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found"));

        Role role = accessService.currentRole();
        String userId = safeUserId();
        boolean isModerator = (role == Role.ADMIN || role == Role.TEACHER);
        boolean isOwner = post.getAuthorUserId() != null && post.getAuthorUserId().equalsIgnoreCase(userId);

        if (!isModerator && !isOwner) {
            throw new AccessDeniedException("Only Admin, Teachers, or the post author can remove this post");
        }

        commentRepo.deleteByPost_Id(postId);
        likeRepo.deleteByPost_Id(postId);
        if (post.getMediaFilePath() != null) {
            fileStorageService.deleteQuietly(post.getMediaFilePath());
        }
        postRepo.delete(post);
    }

    @Transactional(readOnly = true)
    public TalentPost getPostOrThrow(Long postId) {
        return postRepo.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found"));
    }

    private TalentCategory parseCategory(String raw) {
        if (raw == null || raw.isBlank()) return TalentCategory.OTHER;
        try {
            return TalentCategory.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return TalentCategory.OTHER;
        }
    }

    private String safeUserId() {
        try {
            return accessService.userId();
        } catch (Exception e) {
            return "UNKNOWN";
        }
    }

    private String safeDisplayName() {
        try {
            String name = accessService.currentDisplayName();
            return (name != null && !name.isBlank()) ? name : safeUserId();
        } catch (Exception e) {
            return safeUserId();
        }
    }

    private Map<String, Object> toPostMap(TalentPost p,
                                          boolean likedByMe,
                                          boolean canModerate,
                                          String currentUserId,
                                          List<Map<String, Object>> comments,
                                          boolean includeMetadata) {
        boolean isOwner = p.getAuthorUserId() != null && p.getAuthorUserId().equalsIgnoreCase(currentUserId);
        Map<String, Object> m = new HashMap<>();
        m.put("id", p.getId());
        m.put("title", p.getTitle());
        m.put("description", p.getDescription());
        m.put("showMeta", includeMetadata);
        m.put("category", includeMetadata && p.getCategory() != null ? p.getCategory().name() : "");
        m.put("mediaType", p.getMediaType() != null ? p.getMediaType().name() : TalentMediaType.NONE.name());
        m.put("mediaUrl", p.getMediaUrl() != null ? p.getMediaUrl() : "");
        m.put("authorName", includeMetadata ? (p.getAuthorName() != null ? p.getAuthorName() : "") : "");
        m.put("authorRole", includeMetadata ? (p.getAuthorRole() != null ? p.getAuthorRole() : "") : "");
        m.put("authorClassSection", includeMetadata && p.getAuthorClassSection() != null ? p.getAuthorClassSection() : "");
        m.put("likesCount", p.getLikesCount());
        m.put("likedByMe", likedByMe);
        m.put("canDelete", canModerate || isOwner);
        m.put("canModerate", canModerate);
        m.put("createdAt", includeMetadata && p.getCreatedAt() != null ? p.getCreatedAt().format(TIME_FMT) : "");
        m.put("comments", comments);
        return m;
    }

    private Map<String, Object> toCommentMap(TalentComment c, boolean includeMetadata) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", c.getId());
        m.put("commenterName", c.getCommenterName());
        m.put("commenterRole", c.getCommenterRole());
        m.put("commentText", c.getCommentText());
        m.put("createdAt", includeMetadata && c.getCreatedAt() != null ? c.getCreatedAt().format(TIME_FMT) : "");
        return m;
    }
}
