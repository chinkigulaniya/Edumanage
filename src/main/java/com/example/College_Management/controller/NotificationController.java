package com.example.College_Management.controller;

import com.example.College_Management.dto.*;
import com.example.College_Management.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping(value = "/stream", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream(
            @RequestParam(required = false) Long teacherId,
            @RequestParam(required = false) Long studentId) {
        return notificationService.subscribeStream(teacherId, studentId);
    }

    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream() {
        return notificationService.subscribeStream();
    }

    @PostMapping("/admin/send-all")
    public Map<String, Object> sendAll(@Valid @RequestBody AdminNotificationRequest request) {
        int sent = notificationService.sendByAdmin(request);
        return Map.of(
                "success", true,
                "status", "success",
                "sent", sent,
                "sentCount", sent,
                "timestamp", java.time.LocalDateTime.now().toString()
        );
    }

    @PostMapping("/admin/send")
    public Map<String, Object> sendByAdmin(@Valid @RequestBody AdminNotificationRequest request) {
        int sent = notificationService.sendByAdmin(request);
        return Map.of(
                "success", true,
                "status", "success",
                "sent", sent,
                "sentCount", sent,
                "timestamp", java.time.LocalDateTime.now().toString()
        );
    }

    @PostMapping("/teacher/send")
    public Map<String, Object> sendToStudents(@Valid @RequestBody TeacherNotificationRequest request) {
        int sent = notificationService.sendByTeacher(request);
        return Map.of(
                "success", true,
                "status", "success",
                "sent", sent,
                "sentCount", sent,
                "timestamp", java.time.LocalDateTime.now().toString()
        );
    }

    @GetMapping("/teacher/recipients")
    public List<Map<String, Object>> teacherRecipients(@RequestParam(required = false) Long teacherId) {
        if (teacherId != null) {
            return notificationService.teacherRecipients(teacherId);
        }
        return notificationService.teacherRecipients();
    }

    public List<Map<String, Object>> teacherRecipients() {
        return notificationService.teacherRecipients();
    }

    @GetMapping("/teacher/info")
    public Map<String, Object> teacherInfo(@RequestParam(required = false) Long teacherId) {
        if (teacherId != null) {
            return notificationService.getTeacherNotificationInfo(teacherId);
        }
        return notificationService.getTeacherNotificationInfo();
    }

    public Map<String, Object> teacherInfo() {
        return notificationService.getTeacherNotificationInfo();
    }

    @GetMapping("/admin/sent")
    public List<NotificationResponse> adminSentHistory() {
        return notificationService.getSentByAdminHistory();
    }

    @GetMapping("/mine")
    public List<NotificationResponse> mine(@RequestParam(required = false) Long teacherId,
                                           @RequestParam(required = false) Long studentId) {
        return notificationService.getMine(teacherId, studentId);
    }

    public List<NotificationResponse> mine() {
        return notificationService.getMine();
    }

    @RequestMapping(value = "/{id}/read", method = {RequestMethod.PATCH, RequestMethod.POST})
    public NotificationResponse markRead(@PathVariable Long id,
                                         @RequestParam(required = false) Long teacherId,
                                         @RequestParam(required = false) Long studentId) {
        return notificationService.markRead(id, teacherId, studentId);
    }

    public NotificationResponse markRead(Long id) {
        return notificationService.markRead(id);
    }

    @PostMapping("/mark-all-read")
    public Map<String, Object> markAllRead(@RequestParam(required = false) Long teacherId,
                                           @RequestParam(required = false) Long studentId) {
        int updated = notificationService.markAllRead(teacherId, studentId);
        return Map.of("status", "success", "updated", updated);
    }

    public Map<String, Object> markAllRead() {
        int updated = notificationService.markAllRead();
        return Map.of("status", "success", "updated", updated);
    }

    @GetMapping("/preference")
    public Map<String, Boolean> preference() {
        return Map.of("soundEnabled", notificationService.soundEnabled());
    }

    @PutMapping("/preference")
    public ResponseEntity<Map<String, Boolean>> updatePreference(@RequestBody NotificationPreferenceRequest request) {
        return ResponseEntity.ok(Map.of("soundEnabled", notificationService.setSoundEnabled(request.soundEnabled())));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "You are not authorized to perform this action."
        ));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Resource not found"
        ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Invalid request data"
        ));
    }
}
