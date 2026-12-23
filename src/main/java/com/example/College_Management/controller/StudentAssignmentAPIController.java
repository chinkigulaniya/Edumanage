package com.example.College_Management.controller;

import com.example.College_Management.service.AssignmentWorkflowService;
import com.example.College_Management.service.SchoolClassService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api")
public class StudentAssignmentAPIController {

    @Autowired
    private AssignmentWorkflowService workflowService;

    @Autowired(required = false)
    private SchoolClassService schoolClassService;

    // Lookup mapped subjects when Class & Section are chosen in Add/Edit Student UI
    @GetMapping({"/school-classes/lookup", "/courses/lookup"})
    public Map<String, Object> lookupClassSubjects(
            @RequestParam String className,
            @RequestParam(required = false, defaultValue = "A") String section
    ) {
        return schoolClassService != null
                ? schoolClassService.lookupClassAndSubjects(className, section)
                : Map.of("found", false, "subjects", List.of());
    }

    // 1. Fetch all assignments for a student
    @GetMapping("/common/student/{studentId}/assignments")
    public List<Map<String, Object>> getStudentAssignments(@PathVariable Long studentId) {
        return workflowService.getStudentAssignments(studentId);
    }

    // 2. Fetch details, questions, submission, file link, and grade/feedback of a specific assignment
    @GetMapping("/common/student/assignment/{id}")
    public Map<String, Object> getAssignmentForStudent(@PathVariable Long id) {
        return workflowService.getAssignmentDetailForStudent(id);
    }

    // 3a. Submit Assignment via multipart/form-data OR application/x-www-form-urlencoded
    @PostMapping(
            value = "/common/student/assignment/submit",
            consumes = {MediaType.MULTIPART_FORM_DATA_VALUE, MediaType.APPLICATION_FORM_URLENCODED_VALUE}
    )
    public Map<String, String> submitAssignmentMultipartOrForm(
            @RequestParam Long assignmentId,
            @RequestParam(required = false) String submissionText,
            @RequestParam(required = false) String submissionUrl,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(required = false) Map<String, String> allParams
    ) {
        return workflowService.submitStudentAssignment(assignmentId, submissionText, submissionUrl, file, allParams);
    }

    // 3b. Submit Assignment via application/json
    @PostMapping(value = "/common/student/assignment/submit", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> submitAssignmentJson(
            @RequestParam(required = false) Long assignmentId,
            @RequestBody Map<String, Object> jsonBody
    ) {
        Long resolvedAssignmentId = assignmentId;
        if (resolvedAssignmentId == null && jsonBody.get("assignmentId") != null) {
            resolvedAssignmentId = Long.valueOf(jsonBody.get("assignmentId").toString());
        }
        if (resolvedAssignmentId == null) {
            throw new IllegalArgumentException("assignmentId is required");
        }
        String text = jsonBody.get("submissionText") != null ? jsonBody.get("submissionText").toString() : null;
        String url = jsonBody.get("submissionUrl") != null ? jsonBody.get("submissionUrl").toString() : null;
        return workflowService.submitStudentAssignment(resolvedAssignmentId, text, url, null, Map.of());
    }

    // 4. Download/View uploaded assignment file
    @GetMapping("/common/assignments/submission/{submissionId}/file")
    public ResponseEntity<Resource> downloadSubmissionFile(
            @PathVariable Long submissionId,
            @RequestParam(required = false, defaultValue = "attachment") String mode
    ) {
        AssignmentWorkflowService.SubmissionFilePayload payload = workflowService.getSubmissionFile(submissionId);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(payload.contentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        String disposition = "inline".equalsIgnoreCase(mode) ? "inline" : "attachment";
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + payload.fileName().replace("\"", "_") + "\"")
                .body(payload.resource());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Access denied"
        ));
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class})
    public ResponseEntity<Map<String, Object>> handleBadRequest(RuntimeException ex) {
        HttpStatus status = ex instanceof NoSuchElementException ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Invalid request"
        ));
    }
}
