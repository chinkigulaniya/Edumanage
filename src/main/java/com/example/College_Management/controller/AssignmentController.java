package com.example.College_Management.controller;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.example.College_Management.service.AssignmentWorkflowService;
import com.example.College_Management.service.CurrentUserAccessService;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Controller
@RequestMapping("/teacher")
public class AssignmentController {

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private AssignmentSubmissionRepository submissionRepo;

    @Autowired
    private TeacherRepository teacherRepo;

    @Autowired
    private SchoolClassRepository schoolClassRepo;

    @Autowired
    private SubjectRepository subjectRepo;

    @Autowired
    private AssignmentWorkflowService workflowService;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    @GetMapping("/{tid}/assignment-assistant")
    public String openAssistant(@PathVariable Long tid, Model model) {
        currentUserAccessService.requireTeacherAccess(tid);
        Teacher teacher = teacherRepo.findById(tid)
                .orElseThrow(() -> new NoSuchElementException("Teacher not found"));
        List<SchoolClass> classes = currentUserAccessService.isAdmin()
                ? schoolClassRepo.findAllWithRelations()
                : schoolClassRepo.findByClassTeacherIdWithRelations(tid);

        model.addAttribute("teacherId", tid);
        model.addAttribute("teacher", teacher);
        model.addAttribute("schoolClasses", classes);
        model.addAttribute("subjects", subjectRepo.findByActiveTrueOrderBySubjectNameAsc());
        model.addAttribute("canGradeAssignments", currentUserAccessService.isAdmin() || teacher.isCanGradeAssignments());
        return "admin/teacher-assignment-assistant";
    }

    @PostMapping("/{teacherId}/assignments/save")
    @ResponseBody
    public Map<String, Object> saveAssignment(
            @PathVariable Long teacherId,
            @RequestParam Map<String, String> params
    ) {
        Assignment saved = workflowService.saveAssignment(teacherId, params);
        return Map.of(
                "status", "success",
                "message", "SAVED",
                "id", saved.getId()
        );
    }

    @GetMapping("/{teacherId}/assignments")
    @ResponseBody
    public List<Map<String, Object>> getAssignments(@PathVariable Long teacherId) {
        return workflowService.getTeacherAssignments(teacherId);
    }

    @GetMapping("/assignment/details/{id}")
    @ResponseBody
    public Map<String, Object> getDetails(@PathVariable Long id) {
        return workflowService.getAssignmentDetailsForTeacher(id);
    }

    @PostMapping("/{teacherId}/assignments/submission/{submissionId}/grade")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> gradeSubmission(
            @PathVariable Long teacherId,
            @PathVariable Long submissionId,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) Double marksObtained,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) String feedback
    ) {
        Double resolvedMarks = marksObtained;
        String resolvedGrade = grade;
        String resolvedFeedback = feedback;
        Map<String, Object> questionMarks = null;
        Map<String, Object> questionRemarks = null;
        if (body != null) {
            if (resolvedMarks == null && body.get("marksObtained") != null && !body.get("marksObtained").toString().isBlank()) {
                resolvedMarks = Double.parseDouble(body.get("marksObtained").toString());
            }
            if (resolvedGrade == null && body.get("grade") != null) {
                resolvedGrade = body.get("grade").toString();
            }
            if (resolvedFeedback == null && body.get("feedback") != null) {
                resolvedFeedback = body.get("feedback").toString();
            }
            if (body.get("questionMarks") instanceof Map<?, ?> qmRaw) {
                questionMarks = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : qmRaw.entrySet()) {
                    if (entry.getKey() != null) questionMarks.put(entry.getKey().toString(), entry.getValue());
                }
            }
            if (body.get("questionRemarks") instanceof Map<?, ?> qrRaw) {
                questionRemarks = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : qrRaw.entrySet()) {
                    if (entry.getKey() != null) questionRemarks.put(entry.getKey().toString(), entry.getValue());
                }
            }
        }
        return ResponseEntity.ok(workflowService.gradeSubmission(
                teacherId, submissionId, resolvedMarks, resolvedGrade, resolvedFeedback, questionMarks, questionRemarks));
    }

    @DeleteMapping("/{teacherId}/assignments/delete/{id}")
    @ResponseBody
    @Transactional
    public Map<String, String> deleteAssignment(@PathVariable Long teacherId, @PathVariable Long id) {
        try {
            Assignment assignment = assignmentRepo.findById(id)
                    .orElseThrow(() -> new RuntimeException("Assignment not found"));
            currentUserAccessService.requireTeacherAccess(teacherId);
            if (!currentUserAccessService.isAdmin() && assignment.getTeacher() != null
                    && !assignment.getTeacher().getId().equals(teacherId)) {
                throw new AccessDeniedException("Unauthorized delete of another teacher's assignment");
            }

            List<AssignmentSubmission> subs = submissionRepo.findByAssignmentId(id);
            List<Long> affectedStudentIds = new ArrayList<>();
            for (AssignmentSubmission sub : subs) {
                if (sub.getStudent() != null && sub.getStudent().getId() != null) {
                    affectedStudentIds.add(sub.getStudent().getId());
                }
            }
            if (!subs.isEmpty()) {
                submissionRepo.deleteAll(subs);
            }
            assignmentRepo.delete(assignment);
            workflowService.syncStudentCountersByIds(affectedStudentIds);
            return Map.of("status", "success");
        } catch (AccessDeniedException ade) {
            throw ade;
        } catch (Exception e) {
            return Map.of(
                    "status", "error",
                    "message", "Delete failed: " + e.getMessage()
            );
        }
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
