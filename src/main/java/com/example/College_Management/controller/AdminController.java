package com.example.College_Management.controller;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.IdGeneratorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

@Controller
@RequestMapping("/admin")
public class AdminController {

    @Autowired
    private StudentRepository studentRepo;

    @Autowired
    private TeacherRepository teacherRepo;

    @Autowired
    private IdGeneratorService idGeneratorService;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    /* =====================================================
                       DASHBOARD
       ===================================================== */

    @GetMapping("/dashboard")
    public String adminDashboard(Model model) {
        currentUserAccessService.requireAdmin();

        long totalStudents = studentRepo.count();
        long totalTeachers = teacherRepo.count();

        model.addAttribute("totalStudents", totalStudents);
        model.addAttribute("totalTeachers", totalTeachers);

        return "admin/dashboard";
    }

    /* =====================================================
                       STUDENT CRUD
       ===================================================== */

    @GetMapping("/students/list")
    public String studentList(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("students", studentRepo.findAllWithTeacher());

        model.addAttribute("isAdmin", true);   // 🔥 MOST IMPORTANT
        model.addAttribute("teacherId", null); // safety (optional)

        return "admin/student-list";
    }

    // ADD PAGE
    @GetMapping("/students/add")
    public String addStudentForm(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("student", new Student());
        return "admin/add-student";
    }

    @PostMapping("/students/save")
    @ResponseBody
    public Map<String, Object> saveStudentByAdmin(
            @ModelAttribute Student student,
            @RequestParam(required = false) List<String> subjects
    ) {
        currentUserAccessService.requireAdmin();
        student.setId(null);
        student.setTeacher(null);
        student.setSubjects(subjects);

        studentRepo.save(student);

        return Map.of(
                "status", "success",
                "message", "Student added successfully 🎉",   // 🔥 ADD THIS
                "next", "/admin/students/list"
        );
    }

    // VIEW
    @GetMapping("/students/view/{id}")
    public String viewStudent(@PathVariable Long id, Model model) {
        currentUserAccessService.requireAdmin();
        Student student = studentRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Student not found"));
        model.addAttribute("student", student);
        return "admin/student-profile";
    }

    // EDIT
    @GetMapping("/students/edit/{id}")
    public String editStudent(@PathVariable Long id,
                              @RequestParam(required = false) Long teacherId,
                              Model model) {
        currentUserAccessService.requireAdmin();

        Student student = studentRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        model.addAttribute("student", student);
        model.addAttribute("teacherId", teacherId);

        return "admin/edit-student";
    }

    // UPDATE
    @PostMapping("/students/update/{sid}")
    @ResponseBody
    public Map<String, Object> updateStudent(@PathVariable Long sid,
                                             @ModelAttribute Student student) {
        currentUserAccessService.requireAdmin();

        // 1. Database se purana student record nikalo
        Student existing = studentRepo.findById(sid)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        // 2. Sirf wahi fields update karo jo form se aayi hain
        // Student ki ID aur uska purana Teacher preserve karo
        student.setId(sid);
        student.setTeacher(existing.getTeacher()); // 🔥 YE LINE SABSE JAROORI HAI

        // Agar Student ID (STU001 type) bhi preserve karni hai
        student.setStudentId(existing.getStudentId());

        // 3. Save karo, ab teacher change nahi hoga
        studentRepo.save(student);

        return Map.of(
                "status", "success",
                "message", "Student updated successfully ✏️",
                "next", "/admin/students/list"
        );
    }

    // DELETE
    @DeleteMapping("/students/delete/{id}")
    @ResponseBody
    public Map<String, String> deleteStudent(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        studentRepo.deleteById(id);
        return Map.of("status", "success");
    }

    /* =====================================================
                   TEACHER ASSIGNMENT TO STUDENT
       ===================================================== */
    @PostMapping("/students/assign-teacher")
    @ResponseBody
    public Map<String, Object> assignTeacher(@RequestBody Map<String, Object> data) {
        currentUserAccessService.requireAdmin();

        if (data.get("studentId") == null) {
            return Map.of("status", "error", "message", "Student ID is required");
        }

        Long studentId = Long.valueOf(data.get("studentId").toString());
        Student student = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found with ID: " + studentId));

        Object rawTeacherId = data.get("teacherId");
        if (rawTeacherId == null || rawTeacherId.toString().trim().isEmpty() || "null".equalsIgnoreCase(rawTeacherId.toString().trim())) {
            // Unassign teacher
            student.setTeacher(null);
            studentRepo.save(student);
            return Map.of(
                    "status", "success",
                    "message", "Teacher unassigned successfully"
            );
        }

        Long teacherId = Long.valueOf(rawTeacherId.toString());
        Teacher teacher = teacherRepo.findById(teacherId).orElse(null);
        if (teacher == null) {
            return Map.of("status", "error", "message", "Teacher not found with ID: " + teacherId);
        }

        student.setTeacher(teacher);
        studentRepo.save(student);

        return Map.of(
                "status", "success",
                "message", "Teacher " + teacher.getFirstName() + " " + teacher.getLastName() + " assigned successfully 🎉",
                "teacherId", teacher.getTeacherId(),
                "teacherName", teacher.getFirstName() + " " + teacher.getLastName()
        );
    }

    @GetMapping("/students/{id}/assignment-info")
    @ResponseBody
    public Map<String, Object> getStudentAssignmentInfo(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        Student student = studentRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        Map<String, Object> res = new HashMap<>();
        res.put("studentId", student.getId());
        res.put("studentUniqueId", student.getStudentId());
        res.put("studentName", student.getFirstName() + " " + student.getLastName());
        if (student.getTeacher() != null) {
            res.put("assignedTeacherId", student.getTeacher().getId());
            res.put("assignedTeacherUniqueId", student.getTeacher().getTeacherId());
            res.put("assignedTeacherName", student.getTeacher().getFirstName() + " " + student.getTeacher().getLastName());
            res.put("assignedTeacherDepartment", student.getTeacher().getDepartment());
            res.put("assignedTeacherDesignation", student.getTeacher().getDesignation());
        } else {
            res.put("assignedTeacherId", null);
        }
        return res;
    }

    @GetMapping("/teachers/list-json")
    @ResponseBody
    public List<Map<String, Object>> getAllTeachers() {
        currentUserAccessService.requireAdmin();
        return teacherRepo.findAll().stream().map(t -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", t.getId());
            m.put("teacherId", t.getTeacherId());
            m.put("name", t.getFirstName() + " " + t.getLastName());
            m.put("firstName", t.getFirstName());
            m.put("lastName", t.getLastName());
            m.put("department", t.getDepartment());
            m.put("designation", t.getDesignation());
            m.put("canBroadcastToAllStudents", t.isCanBroadcastToAllStudents());
            return m;
        }).toList();
    }

    @GetMapping("/students/list-json")
    @ResponseBody
    public List<Map<String, Object>> getAllStudentsJson() {
        currentUserAccessService.requireAdmin();
        return studentRepo.findAll().stream().map(s -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", s.getId());
            m.put("studentId", s.getStudentId());
            m.put("name", s.getFirstName() + " " + s.getLastName());
            m.put("course", s.getCourse());
            m.put("semester", s.getSemester());
            return m;
        }).toList();
    }

    /* =====================================================
                   TEACHER BROADCAST PERMISSION
       ===================================================== */
    @PostMapping("/teachers/{id}/toggle-broadcast")
    @ResponseBody
    public Map<String, Object> toggleBroadcastPermission(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        currentUserAccessService.requireAdmin();
        Teacher teacher = teacherRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Teacher not found with ID: " + id));

        String target = "students";
        if (body != null && body.containsKey("target")) {
            target = String.valueOf(body.get("target")).toLowerCase();
        }

        if ("teachers".equals(target) || (body != null && body.containsKey("canBroadcastToAllTeachers"))) {
            boolean newPermission;
            if (body != null && body.containsKey("canBroadcastToAllTeachers")) {
                newPermission = Boolean.TRUE.equals(body.get("canBroadcastToAllTeachers"));
            } else if (body != null && body.containsKey("canBroadcast")) {
                newPermission = Boolean.TRUE.equals(body.get("canBroadcast"));
            } else {
                newPermission = !teacher.isCanBroadcastToAllTeachers();
            }
            teacher.setCanBroadcastToAllTeachers(newPermission);
            teacherRepo.save(teacher);
            return Map.of(
                    "status", "success",
                    "teacherId", teacher.getTeacherId(),
                    "target", "teachers",
                    "canBroadcastToAllTeachers", teacher.isCanBroadcastToAllTeachers(),
                    "canBroadcast", teacher.isCanBroadcastToAllTeachers(),
                    "message", "Broadcast to all teachers permission updated to " + (newPermission ? "ENABLED" : "DISABLED")
            );
        } else {
            boolean newPermission;
            if (body != null && body.containsKey("canBroadcastToAllStudents")) {
                newPermission = Boolean.TRUE.equals(body.get("canBroadcastToAllStudents"));
            } else if (body != null && body.containsKey("canBroadcast")) {
                newPermission = Boolean.TRUE.equals(body.get("canBroadcast"));
            } else {
                newPermission = !teacher.isCanBroadcastToAllStudents();
            }
            teacher.setCanBroadcastToAllStudents(newPermission);
            teacherRepo.save(teacher);
            return Map.of(
                    "status", "success",
                    "teacherId", teacher.getTeacherId(),
                    "target", "students",
                    "canBroadcastToAllStudents", teacher.isCanBroadcastToAllStudents(),
                    "canBroadcast", teacher.isCanBroadcastToAllStudents(),
                    "message", "Broadcast to all students permission updated to " + (newPermission ? "ENABLED" : "DISABLED")
            );
        }
    }

    /* =====================================================
                   TEACHER CRUD (FIXED)
       ===================================================== */

    // LIST
    @GetMapping("/teachers/list")
    public String teacherList(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("teachers", teacherRepo.findAll());
        return "admin/teacher-list";
    }

    // ADD PAGE
    @GetMapping("/teachers/add")
    public String addTeacherForm(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("teacher", new Teacher());
        return "admin/add-teacher";
    }

    // SAVE
    @PostMapping("/teachers/save")
    @ResponseBody
    public Map<String, Object> saveTeacher(@ModelAttribute Teacher teacher) {
        currentUserAccessService.requireAdmin();

        if (teacher.getId() == null) {
            teacher.setTeacherId(
                    idGeneratorService.generateTeacherId()
            );
        }

        teacherRepo.save(teacher);

        return Map.of(
                "status", "success",
                "message", teacher.getFirstName() + " added successfully 🎉",
                "next", "/admin/teachers/list"
        );
    }

    @GetMapping("/teachers/dashboard/{teacherId}")
    public String viewTeacherDashboard(@PathVariable Long teacherId, Model model) {
        currentUserAccessService.requireAdmin();

        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));

        List<Student> students = studentRepo.findByTeacher(teacher);
        long totalStudents = students.size();
        long lowAttendanceCount =
                students.stream()
                        .filter(s -> s.getAttendancePercentage() != null
                                && s.getAttendancePercentage() < 75)
                        .count();
        long assignmentSubmittedCount =
                students.stream()
                        .filter(s -> s.getSubmitAssignment() != null
                                && s.getSubmitAssignment() > 0)
                        .count();

        long assignmentPendingCount =
                students.stream()
                        .filter(s -> s.getPendingAssignments() != null
                                && s.getPendingAssignments() > 0)
                        .count();
        model.addAttribute("teacher", teacher);
        model.addAttribute("students", students);

        model.addAttribute("teacherId", teacherId);
        model.addAttribute("totalStudents", totalStudents);
        model.addAttribute("lowAttendanceCount", lowAttendanceCount);
        model.addAttribute("assignmentSubmittedCount", assignmentSubmittedCount);
        model.addAttribute("assignmentPendingCount", assignmentPendingCount);
        model.addAttribute("isAdmin", true); // 👈 ADMIN

        return "admin/teacher-dashboard";
    }

    // EDIT
    @GetMapping("/teachers/edit/{id}")
    public String editTeacher(@PathVariable Long id, Model model) {
        currentUserAccessService.requireAdmin();
        Teacher teacher = teacherRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));
        model.addAttribute("teacher", teacher);
        return "admin/edit-teacher";
    }

    // UPDATE
    @PostMapping("/teachers/update")
    @ResponseBody
    public Map<String, Object> updateTeacher(@ModelAttribute Teacher teacher) {
        currentUserAccessService.requireAdmin();

        Teacher existingTeacher =
                teacherRepo.findById(teacher.getId())
                        .orElseThrow(() -> new RuntimeException("Teacher not found"));

        teacher.setTeacherId(existingTeacher.getTeacherId());
        // Preserve broadcast permission if not passed in form
        teacherRepo.save(teacher);

        return Map.of(
                "status", "success",
                "message", "Teacher updated successfully ✏️",
                "next", "/admin/teachers/list"
        );
    }

    // DELETE
    @DeleteMapping("/teachers/delete/{id}")
    @ResponseBody
    public Map<String, String> deleteTeacher(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        teacherRepo.deleteById(id);

        Map<String, String> res = new HashMap<>();
        res.put("status", "success");
        res.put("message", "Teacher deleted successfully");
        return res;
    }

    @GetMapping("/notifications")
    public String notificationsPage() {
        currentUserAccessService.requireAdmin();
        return "admin/notifications-page";
    }
}
