package com.example.College_Management.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TeacherNotificationRequest(
        Long teacherId,
        @Size(max = 255) String title,
        @NotBlank @Size(max = 1000) String message,
        List<Long> studentIds,
        Boolean sendToAllStudents,
        Boolean sendToAllTeachers
) {
    public TeacherNotificationRequest(Long teacherId, String title, String message, List<Long> studentIds, Boolean sendToAllStudents) {
        this(teacherId, title, message, studentIds, sendToAllStudents, false);
    }

    public TeacherNotificationRequest(String title, String message, List<Long> studentIds, Boolean sendToAllStudents, Boolean sendToAllTeachers) {
        this(null, title, message, studentIds, sendToAllStudents, sendToAllTeachers);
    }

    public TeacherNotificationRequest(String title, String message, List<Long> studentIds, Boolean sendToAllStudents) {
        this(null, title, message, studentIds, sendToAllStudents, false);
    }

    public TeacherNotificationRequest(String message, List<Long> studentIds) {
        this(null, null, message, studentIds, false, false);
    }
}


