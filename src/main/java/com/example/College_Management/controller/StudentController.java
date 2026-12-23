package com.example.College_Management.controller;

import com.example.College_Management.entity.Student;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.service.AttendanceService;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.LocalDate;
import java.util.Map;

@Controller
public class StudentController {

    @Autowired
    private StudentRepository studentRepo;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    @Autowired(required = false)
    private AttendanceService attendanceService;

    @GetMapping({"/student/dashboard/{id}", "/student/profile/{id}", "/student/attendance/{id}"})
    public String handleStudentPages(@PathVariable Long id, Model model) {
        currentUserAccessService.requireStudentAccess(id);
        Student student = studentRepo.findById(id).orElse(null);
        if (student == null) return "redirect:/login";

        int attendancePercent = student.getAttendancePercentage() != null ? student.getAttendancePercentage() : 0;
        boolean below75 = attendancePercent > 0 && attendancePercent < 75;
        boolean hasAttendanceRecords = false;

        if (attendanceService != null) {
            try {
                LocalDate now = LocalDate.now();
                Map<String, Object> attData = attendanceService.getStudentMonthlyAttendance(id, now.getYear(), now.getMonthValue());
                if (attData.get("overallPercentage") instanceof Number n) {
                    attendancePercent = n.intValue();
                }
                below75 = Boolean.TRUE.equals(attData.get("below75"));
                hasAttendanceRecords = Boolean.TRUE.equals(attData.get("hasRecords"));
            } catch (Exception ignored) {}
        }

        model.addAttribute("student", student);
        model.addAttribute("attendancePercent", attendancePercent);
        model.addAttribute("below75Warning", below75);
        model.addAttribute("hasAttendanceRecords", hasAttendanceRecords);
        return "admin/student-profile";
    }
}
