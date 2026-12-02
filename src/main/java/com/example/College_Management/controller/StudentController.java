package com.example.College_Management.controller;

import com.example.College_Management.entity.Student;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class StudentController {

    @Autowired
    private StudentRepository studentRepo;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    // Dashboard, Profile aur Attendance filhaal ek hi page (student-profile.html) par bhej rahe hain
    @GetMapping({"/student/dashboard/{id}", "/student/profile/{id}", "/student/attendance/{id}"})
    public String handleStudentPages(@PathVariable Long id, Model model) {
        currentUserAccessService.requireStudentAccess(id);
        Student student = studentRepo.findById(id).orElse(null);
        if (student == null) return "redirect:/login";

        model.addAttribute("student", student);
        return "admin/student-profile";
    }
}
