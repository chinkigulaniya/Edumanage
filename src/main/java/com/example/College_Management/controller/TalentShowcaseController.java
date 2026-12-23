package com.example.College_Management.controller;

import com.example.College_Management.entity.Role;
import com.example.College_Management.entity.TalentCategory;
import com.example.College_Management.entity.TalentPost;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.FileStorageService;
import com.example.College_Management.service.TalentShowcaseService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Controller
@RequestMapping("/talent")
public class TalentShowcaseController {

    private final TalentShowcaseService talentService;
    private final FileStorageService fileStorageService;
    private final CurrentUserAccessService accessService;

    public TalentShowcaseController(TalentShowcaseService talentService,
                                    FileStorageService fileStorageService,
                                    CurrentUserAccessService accessService) {
        this.talentService = talentService;
        this.fileStorageService = fileStorageService;
        this.accessService = accessService;
    }

    @GetMapping({"", "/"})
    public String talentPage(@RequestParam(required = false) String backUrl, Model model) {
        populateModel(backUrl, model);
        model.addAttribute("standalone", true);
        return "admin/talent-showcase";
    }

    @GetMapping("/fragment")
    public String talentFragment(@RequestParam(required = false) String backUrl, Model model) {
        populateModel(backUrl, model);
        model.addAttribute("standalone", false);
        return "admin/talent-showcase :: talentShowcaseRoot";
    }

    private void populateModel(String backUrl, Model model) {
        Role role = accessService.currentRole();
        String defaultBack = "/dashboard";
        if (backUrl != null && !backUrl.isBlank()) {
            defaultBack = backUrl;
        }
        model.addAttribute("backUrl", defaultBack);
        model.addAttribute("userRole", role.name());
        model.addAttribute("isAdmin", role == Role.ADMIN);
        model.addAttribute("isStudent", role == Role.STUDENT);
        model.addAttribute("canModerate", role == Role.ADMIN || role == Role.TEACHER);
        model.addAttribute("categories", TalentCategory.values());
    }

    @GetMapping("/posts")
    @ResponseBody
    public List<Map<String, Object>> listPosts(@RequestParam(required = false) String category) {
        return talentService.listFeed(category);
    }

    @PostMapping(value = "/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public Map<String, Object> createPost(
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam(required = false, defaultValue = "OTHER") String category,
            @RequestParam(required = false) String mediaUrl,
            @RequestParam(value = "mediaFile", required = false) MultipartFile mediaFile
    ) {
        Map<String, Object> post = talentService.createPost(title, description, category, mediaUrl, mediaFile);
        return Map.of("status", "success", "post", post, "message", "Your talent post is live!");
    }

    @PostMapping("/posts/{id}/like")
    @ResponseBody
    public Map<String, Object> toggleLike(@PathVariable Long id) {
        return talentService.toggleLike(id);
    }

    @PostMapping("/posts/{id}/comments")
    @ResponseBody
    public Map<String, Object> addComment(@PathVariable Long id,
                                          @RequestBody(required = false) Map<String, String> body,
                                          @RequestParam(required = false) String commentText) {
        String text = commentText;
        if (text == null && body != null) {
            text = body.get("commentText");
        }
        Map<String, Object> comment = talentService.addComment(id, text);
        return Map.of("status", "success", "comment", comment);
    }

    @DeleteMapping("/posts/{id}")
    @ResponseBody
    public Map<String, Object> deletePost(@PathVariable Long id) {
        talentService.deletePost(id);
        return Map.of("status", "success", "message", "Post removed");
    }

    @GetMapping("/media/{id}")
    public ResponseEntity<Resource> streamMedia(@PathVariable Long id) {
        TalentPost post = talentService.getPostOrThrow(id);
        if (post.getMediaFilePath() == null || post.getMediaFilePath().isBlank()) {
            throw new NoSuchElementException("No local media file for post");
        }
        Resource resource = fileStorageService.loadAsResource(post.getMediaFilePath());
        MediaType mt;
        try {
            mt = MediaType.parseMediaType(post.getMediaContentType());
        } catch (Exception e) {
            mt = MediaType.APPLICATION_OCTET_STREAM;
        }
        String fileName = post.getMediaFileName() != null ? post.getMediaFileName().replace("\"", "_") : "media";
        return ResponseEntity.ok()
                .contentType(mt)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileName + "\"")
                .body(resource);
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Access denied"
        ));
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleBadRequest(RuntimeException ex) {
        HttpStatus status = ex instanceof NoSuchElementException ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Invalid request"
        ));
    }
}
