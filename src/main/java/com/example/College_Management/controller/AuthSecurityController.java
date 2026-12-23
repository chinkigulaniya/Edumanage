package com.example.College_Management.controller;

import com.example.College_Management.service.AuthAccountService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Endpoints for logged-in password changes and unauthenticated email/phone OTP
 * password recovery on the login screen.
 */
@RestController
@RequestMapping("/auth")
public class AuthSecurityController {

    private final AuthAccountService authAccountService;

    @Autowired
    public AuthSecurityController(AuthAccountService authAccountService) {
        this.authAccountService = authAccountService;
    }

    @GetMapping("/security-profile")
    public ResponseEntity<Map<String, Object>> securityProfile() {
        return ResponseEntity.ok(authAccountService.getCurrentUserSecurityProfile());
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(@RequestBody Map<String, Object> body) {
        try {
            String currentPassword = str(body != null ? body.get("currentPassword") : null);
            String newPassword = str(body != null ? body.get("newPassword") : null);
            String confirmPassword = str(body != null ? body.get("confirmPassword") : null);
            String email = str(body != null ? body.get("email") : null);
            String phone = str(body != null ? body.get("phone") : null);
            return ResponseEntity.ok(authAccountService.changePasswordForCurrentUser(
                    currentPassword, newPassword, confirmPassword, email, phone));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error(ex.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(error(ex.getMessage()));
        }
    }

    @PostMapping("/forgot-password/request-otp")
    public ResponseEntity<Map<String, Object>> requestOtp(@RequestBody Map<String, Object> body) {
        try {
            String channel = str(body != null ? body.get("channel") : null);
            String identifier = str(body != null ? body.get("identifier") : null);
            return ResponseEntity.ok(authAccountService.requestForgotPasswordOtp(channel, identifier));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error(ex.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(error(ex.getMessage()));
        }
    }

    @PostMapping("/forgot-password/verify-otp")
    public ResponseEntity<Map<String, Object>> verifyOtp(@RequestBody Map<String, Object> body) {
        try {
            Long otpId = parseLong(body != null ? body.get("otpId") : null);
            String otp = str(body != null ? body.get("otp") : null);
            return ResponseEntity.ok(authAccountService.verifyForgotPasswordOtp(otpId, otp));
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(error(ex.getMessage()));
        }
    }

    @PostMapping("/forgot-password/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@RequestBody Map<String, Object> body) {
        try {
            String resetToken = str(body != null ? body.get("resetToken") : null);
            String newPassword = str(body != null ? body.get("newPassword") : null);
            String confirmPassword = str(body != null ? body.get("confirmPassword") : null);
            return ResponseEntity.ok(authAccountService.resetPasswordWithToken(
                    resetToken, newPassword, confirmPassword));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error(ex.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(error(ex.getMessage()));
        }
    }

    private static Map<String, Object> error(String msg) {
        return Map.of("status", "error", "message", msg != null ? msg : "Operation failed");
    }

    private static String str(Object raw) {
        return raw == null ? "" : raw.toString().trim();
    }

    private static Long parseLong(Object raw) {
        try {
            return raw == null ? null : Long.parseLong(raw.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
