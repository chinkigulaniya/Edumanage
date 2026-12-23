package com.example.College_Management.controller;

import com.example.College_Management.entity.Status;
import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.service.OtpDeliveryService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Controller
public class LoginController {

    @Autowired
    private TeacherRepository teacherRepo;

    @Autowired
    private StudentRepository studentRepo;

    @Autowired(required = false)
    private OtpDeliveryService otpDeliveryService;

    // ROOT REDIRECT (Prevents 403 on /)
    @GetMapping("/")
    public String root(Authentication auth) {
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            return "redirect:/dashboard";
        }
        return "redirect:/login";
    }

    public String loginPage() {
        return "admin/login";
    }

    // LOGIN PAGE
    @GetMapping("/login")
    public String loginPage(Model model) {
        model.addAttribute("emailOtpConfigured", otpDeliveryService != null && otpDeliveryService.isEmailDeliveryConfigured());
        model.addAttribute("smsOtpConfigured", otpDeliveryService != null && otpDeliveryService.isSmsDeliveryConfigured());
        model.addAttribute("devPreviewOtpEnabled", otpDeliveryService != null && otpDeliveryService.isDevPreviewEnabled());
        return loginPage();
    }

    // MAIN REDIRECT LOGIC
    @GetMapping("/dashboard")
    public String redirectAfterLogin(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return "redirect:/login";
        }

        String role = auth.getAuthorities().iterator().next().getAuthority();
        String userId = auth.getName(); // TCH001 / STU001

        // ADMIN
        if (role.equals("ROLE_ADMIN")) {
            return "redirect:/admin/dashboard";
        }

        // TEACHER
        if (role.equals("ROLE_TEACHER")) {
            Teacher teacher = teacherRepo.findByTeacherIdIgnoreCase(userId).orElse(null);
            if (teacher != null) {
                if (teacher.getStatus() == Status.INACTIVE) {
                    clearSessionIfPresent();
                    return "redirect:/login?inactive";
                }
                return "redirect:/teacher/dashboard/" + teacher.getId();
            }
        }

        // STUDENT
        if (role.equals("ROLE_STUDENT")) {
            Student student = studentRepo.findByStudentIdIgnoreCase(userId).orElse(null);
            if (student != null) {
                if (student.getStatus() == Status.INACTIVE) {
                    clearSessionIfPresent();
                    return "redirect:/login?inactive";
                }
                return "redirect:/student/dashboard/" + student.getId();
            }
        }

        return "redirect:/login?error";
    }

    private void clearSessionIfPresent() {
        SecurityContextHolder.clearContext();
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpSession session = attrs.getRequest().getSession(false);
            if (session != null) {
                session.invalidate();
            }
        }
    }
}
