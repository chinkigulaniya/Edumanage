package com.example.College_Management.controller;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {

    @Autowired
    private TeacherRepository teacherRepo;

    @Autowired
    private StudentRepository studentRepo;

    // 🔐 LOGIN PAGE
    @GetMapping("/login")
    public String loginPage() {
        return "admin/login";
    }

    // 🔥 MAIN REDIRECT LOGIC (IMPORTANT)
    @GetMapping("/dashboard")
    public String redirectAfterLogin(Authentication auth) {

        String role = auth.getAuthorities().iterator().next().getAuthority();
        String userId = auth.getName(); // TCH001 / STU001

        // ✅ ADMIN
        if (role.equals("ROLE_ADMIN")) {
            return "redirect:/admin/dashboard";
        }

        // ✅ TEACHER
        if (role.equals("ROLE_TEACHER")) {

            Teacher teacher = teacherRepo.findByTeacherIdIgnoreCase(userId).orElse(null);

            if (teacher != null) {
                return "redirect:/teacher/dashboard/" + teacher.getId(); // 🔥 Long ID
            }
        }

        // ✅ STUDENT
        if (role.equals("ROLE_STUDENT")) {

            Student student = studentRepo.findByStudentIdIgnoreCase(userId).orElse(null);

            if (student != null) {
                return "redirect:/student/dashboard/" + student.getId();
            }
        }

        return "redirect:/login?error";
    }
}
