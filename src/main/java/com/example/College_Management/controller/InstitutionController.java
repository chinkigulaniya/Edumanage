package com.example.College_Management.controller;

import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.InstitutionProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

/**
 * Shared institutional branding and uploaded logo API for certificates and marksheets.
 */
@RestController
@RequestMapping("/api/institution")
public class InstitutionController {

    private final InstitutionProfileService profileService;
    private final CurrentUserAccessService accessService;

    @Autowired
    public InstitutionController(InstitutionProfileService profileService,
                                 CurrentUserAccessService accessService) {
        this.profileService = profileService;
        this.accessService = accessService;
    }

    @GetMapping("/profile")
    public Map<String, Object> getProfile() {
        return profileService.getProfileDto();
    }

    @PostMapping("/profile")
    public ResponseEntity<Map<String, Object>> saveProfile(@RequestBody Map<String, Object> body,
                                                           Principal principal) {
        if (!accessService.isAdmin() && !accessService.isTeacher()) {
            return ResponseEntity.status(403).body(Map.of(
                    "status", "error",
                    "message", "Only Admin or Faculty can update institution branding."
            ));
        }
        try {
            String actor = principal != null ? principal.getName() : "Staff";
            Map<String, Object> saved = profileService.saveProfile(body, actor);
            saved.put("status", "success");
            saved.put("message", "School/College branding & logo saved!");
            return ResponseEntity.ok(saved);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "error",
                    "message", ex.getMessage()
            ));
        }
    }
}
