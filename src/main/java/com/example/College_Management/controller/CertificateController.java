package com.example.College_Management.controller;

import com.example.College_Management.service.CertificateService;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.InstitutionProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Admin endpoints for issuing, listing, previewing, and printing official
 * Student Transfer Certificates (TC) and Character Certificates (CC).
 */
@Controller
@RequestMapping("/admin/certificates")
public class CertificateController {

    private final CertificateService certificateService;
    private final CurrentUserAccessService currentUserAccessService;

    @Autowired(required = false)
    private InstitutionProfileService institutionProfileService;

    @Autowired
    public CertificateController(CertificateService certificateService,
                                 CurrentUserAccessService currentUserAccessService) {
        this.certificateService = certificateService;
        this.currentUserAccessService = currentUserAccessService;
    }

    @GetMapping
    public String certificatesPage(@RequestParam(required = false) Long studentId, Model model) {
        populateModel(studentId, model);
        return "admin/student-certificates";
    }

    @GetMapping("/fragment")
    public String certificatesFragment(@RequestParam(required = false) Long studentId, Model model) {
        populateModel(studentId, model);
        return "admin/student-certificates :: certificatesRoot";
    }

    @GetMapping("/history")
    @ResponseBody
    public List<Map<String, Object>> history(@RequestParam(required = false) Long studentId) {
        currentUserAccessService.requireAdmin();
        return certificateService.listCertificateDtos(studentId);
    }

    @PostMapping("/issue")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> issue(@RequestBody Map<String, Object> body,
                                                     Principal principal) {
        currentUserAccessService.requireAdmin();
        try {
            String issuedBy = principal != null ? principal.getName() : "Principal / Administrator";
            Map<String, Object> dto = certificateService.issueCertificate(body, issuedBy);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Certificate " + dto.get("certificateNumber") + " issued & saved!",
                    "certificate", dto
            ));
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "error",
                    "message", ex.getMessage()
            ));
        }
    }

    @DeleteMapping("/{id}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        try {
            certificateService.deleteCertificate(id);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Certificate record removed from register."
            ));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "error",
                    "message", ex.getMessage()
            ));
        }
    }

    private void populateModel(Long studentId, Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("studentsPrefill", certificateService.listStudentPrefillOptions());
        model.addAttribute("certificates", certificateService.listCertificateDtos(null));
        model.addAttribute("selectedStudentId", studentId);
        Map<String, Object> prof = institutionProfileService != null ? institutionProfileService.getProfileDto() : Map.of();
        model.addAttribute("defaultSchoolName", prof.getOrDefault("schoolName", CertificateService.DEFAULT_SCHOOL_NAME));
        model.addAttribute("defaultSchoolAffiliation", prof.getOrDefault("schoolAffiliation", CertificateService.DEFAULT_SCHOOL_AFFILIATION));
        model.addAttribute("defaultSchoolAddress", prof.getOrDefault("schoolAddress", CertificateService.DEFAULT_SCHOOL_ADDRESS));
        model.addAttribute("defaultSchoolLogoUrl", prof.getOrDefault("logoUrl", ""));
    }
}
