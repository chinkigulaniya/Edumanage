package com.example.College_Management.controller;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/common/student")
public class StudentAssignmentAPIController {

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private AssignmentSubmissionRepository submissionRepo;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    // 1. Fetch all assignments for a student
    @GetMapping("/{studentId}/assignments")
    public List<Map<String, Object>> getStudentAssignments(@PathVariable Long studentId) {
        currentUserAccessService.requireStudentOrAssignedTeacherAccess(studentId);
        List<AssignmentSubmission> subs = submissionRepo.findByStudentId(studentId);
        List<Map<String, Object>> response = new ArrayList<>();

        for (AssignmentSubmission s : subs) {
            Assignment a = s.getAssignment();
            Map<String, Object> map = new HashMap<>();
            map.put("id", a.getId());
            map.put("title", a.getTitle());
            map.put("subject", a.getSubject() != null ? a.getSubject() : "N/A");
            map.put("status", s.getStatus());
            response.add(map);
        }
        return response;
    }

    // 2. Fetch questions of a specific assignment
    @GetMapping("/assignment/{id}")
    public Map<String, Object> getAssignmentForStudent(@PathVariable Long id) {
        Assignment a = assignmentRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Assignment not found"));

        // If user is student, ensure assignment is assigned to them
        Role role = currentUserAccessService.currentRole();
        if (role == Role.STUDENT) {
            Long studentId = getAuthenticatedStudentId();
            if (submissionRepo.findByStudentIdAndAssignmentId(studentId, id) == null) {
                throw new org.springframework.security.access.AccessDeniedException("Assignment is not assigned to this student");
            }
        } else if (role == Role.TEACHER) {
            Long teacherId = currentUserAccessService.currentTeacherId();
            if (a.getTeacher() == null || !a.getTeacher().getId().equals(teacherId)) {
                throw new org.springframework.security.access.AccessDeniedException("Assignment does not belong to this teacher");
            }
        } // ADMIN is allowed

        List<Map<String, Object>> questions = new ArrayList<>();
        for (Question q : a.getQuestions()) {
            Map<String, Object> qMap = new HashMap<>();
            qMap.put("id", q.getId());
            qMap.put("question", q.getQuestion());
            qMap.put("type", q.getType());
            qMap.put("optionA", q.getOptionA());
            qMap.put("optionB", q.getOptionB());
            qMap.put("optionC", q.getOptionC());
            qMap.put("optionD", q.getOptionD());
            questions.add(qMap);
        }

        Map<String, Object> res = new HashMap<>();
        res.put("id", a.getId());
        res.put("title", a.getTitle());
        res.put("questions", questions);
        return res;
    }

    // 3. Submit Assignment
    @PostMapping("/assignment/submit")
    public Map<String, String> submitAssignment(@RequestParam Long assignmentId) {
        Long studentId = getAuthenticatedStudentId();
        AssignmentSubmission sub = submissionRepo.findByStudentIdAndAssignmentId(studentId, assignmentId);
        if (sub == null) return Map.of("error", "Record not found");

        sub.setStatus(SubmissionStatus.SUBMITTED);
        sub.setSubmittedDate(java.time.LocalDate.now());
        submissionRepo.save(sub);

        return Map.of("message", "Submitted Successfully");
    }

    private Long getAuthenticatedStudentId() {
        return currentUserAccessService.currentStudentId();
    }
}
