package com.example.College_Management.controller;

import com.example.College_Management.service.CertificateService;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.InstitutionProfileService;
import com.example.College_Management.service.MarksheetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Shared Admin and Teacher studio for pre-filling, editing, saving, and
 * printing single-page A4 Student Marksheets (Report Cards).
 */
@Controller
@RequestMapping("/marksheets")
public class MarksheetController {

    private final MarksheetService marksheetService;
    private final CurrentUserAccessService accessService;
    private final InstitutionProfileService institutionProfileService;

    @Autowired
    public MarksheetController(MarksheetService marksheetService,
                               CurrentUserAccessService accessService,
                               @Autowired(required = false) InstitutionProfileService institutionProfileService) {
        this.marksheetService = marksheetService;
        this.accessService = accessService;
        this.institutionProfileService = institutionProfileService;
    }

    @GetMapping
    public String marksheetsPage(@RequestParam(required = false) Long studentId, Model model) {
        populateModel(studentId, model);
        return "admin/student-marksheets";
    }

    @GetMapping("/fragment")
    public String marksheetsFragment(@RequestParam(required = false) Long studentId, Model model) {
        populateModel(studentId, model);
        return "admin/student-marksheets :: marksheetsRoot";
    }

    @GetMapping("/prefill/{studentId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> prefillStudent(@PathVariable Long studentId) {
        try {
            return ResponseEntity.ok(marksheetService.getStudentPrefill(studentId));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error(ex.getMessage()));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error(ex.getMessage()));
        }
    }

    @PostMapping("/issue")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> issue(@RequestBody Map<String, Object> body, Principal principal) {
        try {
            String actor = principal != null ? principal.getName() : "Staff";
            Map<String, Object> dto = marksheetService.issueMarksheet(body, actor);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Marksheet " + dto.get("marksheetNumber") + " generated & saved!",
                    "marksheet", dto
            ));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error(ex.getMessage()));
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(error(ex.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        try {
            marksheetService.deleteMarksheet(id);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Marksheet removed from register."
            ));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error(ex.getMessage()));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(error(ex.getMessage()));
        }
    }

    private void populateModel(Long studentId, Model model) {
        if (!accessService.isAdmin() && !accessService.isTeacher()) {
            throw new AccessDeniedException("Only Admin or Faculty can open the Marksheet Studio.");
        }
        model.addAttribute("studentsList", marksheetService.listAccessibleStudents());
        model.addAttribute("marksheets", marksheetService.listAccessibleMarksheets());
        model.addAttribute("selectedStudentId", studentId);
        model.addAttribute("viewerRole", accessService.isAdmin() ? "ADMIN" : "TEACHER");

        Map<String, Object> prof = institutionProfileService != null ? institutionProfileService.getProfileDto() : Map.of();
        model.addAttribute("defaultSchoolName", prof.getOrDefault("schoolName", CertificateService.DEFAULT_SCHOOL_NAME));
        model.addAttribute("defaultSchoolAffiliation", prof.getOrDefault("schoolAffiliation", CertificateService.DEFAULT_SCHOOL_AFFILIATION));
        model.addAttribute("defaultSchoolAddress", prof.getOrDefault("schoolAddress", CertificateService.DEFAULT_SCHOOL_ADDRESS));
        model.addAttribute("defaultSchoolLogoUrl", prof.getOrDefault("logoUrl", ""));
    }

    private static Map<String, Object> error(String msg) {
        return Map.of("status", "error", "message", msg != null ? msg : "Operation failed");
    }
}
