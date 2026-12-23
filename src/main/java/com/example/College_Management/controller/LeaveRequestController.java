package com.example.College_Management.controller;

import com.example.College_Management.entity.LeaveStatus;
import com.example.College_Management.entity.Role;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.LeaveRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;

/** Controller for Formal Student Leave Applications across Student, Class Teacher, and Admin portals. */
@Controller
@RequestMapping("/leaves")
public class LeaveRequestController {

    private final LeaveRequestService leaveService;
    private final CurrentUserAccessService accessService;

    public LeaveRequestController(LeaveRequestService leaveService,
                                  CurrentUserAccessService accessService) {
        this.leaveService = leaveService;
        this.accessService = accessService;
    }

    @GetMapping({"", "/"})
    public String leavePage(@RequestParam(required = false) String backUrl, Model model) {
        populateModel(backUrl, model);
        model.addAttribute("standalone", true);
        return "admin/leave-requests";
    }

    @GetMapping("/fragment")
    public String leaveFragment(@RequestParam(required = false) String backUrl, Model model) {
        populateModel(backUrl, model);
        model.addAttribute("standalone", false);
        return "admin/leave-requests :: leaveRequestsRoot";
    }

    private void populateModel(String backUrl, Model model) {
        Role role = accessService.currentRole();
        model.addAttribute("backUrl", (backUrl != null && !backUrl.isBlank()) ? backUrl : "/dashboard");
        model.addAttribute("userRole", role.name());
        model.addAttribute("isStudent", role == Role.STUDENT);
        model.addAttribute("canReview", role == Role.ADMIN || role == Role.TEACHER);
        model.addAttribute("studentContext", leaveService.getStudentFormContext());
    }

    @GetMapping("/list")
    @ResponseBody
    public Map<String, Object> listLeaves() {
        return leaveService.buildSummaryForCurrentUser();
    }

    @PostMapping("/apply")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> applyLeave(@RequestBody Map<String, Object> body) {
        try {
            Map<String, Object> created = leaveService.submitLeave(body);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "leave", created,
                    "message", "Formal leave application submitted to your Class Teacher & Admin."
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(403).body(Map.of("status", "error", "message", ex.getMessage()));
        }
    }

    @PostMapping("/{id}/approve")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> approveLeave(@PathVariable Long id,
                                                            @RequestBody(required = false) Map<String, String> body) {
        return handleDecision(id, LeaveStatus.APPROVED, body != null ? body.get("remarks") : null);
    }

    @PostMapping("/{id}/disapprove")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> disapproveLeave(@PathVariable Long id,
                                                               @RequestBody(required = false) Map<String, String> body) {
        return handleDecision(id, LeaveStatus.DISAPPROVED, body != null ? body.get("remarks") : null);
    }

    @PostMapping("/{id}/decision")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> decideLeave(@PathVariable Long id,
                                                           @RequestBody Map<String, String> body) {
        String rawDecision = body != null ? body.get("decision") : null;
        if (rawDecision == null || rawDecision.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", "Decision is required"));
        }
        LeaveStatus decision;
        try {
            String norm = rawDecision.trim().toUpperCase();
            if ("REJECT".equals(norm) || "REJECTED".equals(norm)) norm = "DISAPPROVED";
            if ("APPROVE".equals(norm)) norm = "APPROVED";
            decision = LeaveStatus.valueOf(norm);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", "Invalid leave decision"));
        }
        return handleDecision(id, decision, body != null ? body.get("remarks") : null);
    }

    private ResponseEntity<Map<String, Object>> handleDecision(Long id, LeaveStatus decision, String remarks) {
        try {
            Map<String, Object> updated = leaveService.decideLeave(id, decision, remarks);
            String label = decision == LeaveStatus.APPROVED ? "approved" : "disapproved";
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "leave", updated,
                    "message", "Leave application " + label + "."
            ));
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", ex.getMessage()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(403).body(Map.of("status", "error", "message", ex.getMessage()));
        }
    }
}
