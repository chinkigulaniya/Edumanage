package com.example.College_Management.controller;


import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.SubmissionStatus;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.AssignmentSubmissionRepository;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final CurrentUserAccessService currentUserAccessService;

    // ✅ Sahi Constructor
    public TeacherController(StudentRepository studentRepo,
                             TeacherRepository teacherRepo,
                             AssignmentSubmissionRepository submissionRepo,
                             CurrentUserAccessService currentUserAccessService) {
        this.studentRepo = studentRepo;
        this.teacherRepo = teacherRepo;
        this.submissionRepo = submissionRepo;
        this.currentUserAccessService = currentUserAccessService;
    }

    @GetMapping("/dashboard/{teacherId}")
    public String dashboard(@PathVariable Long teacherId, Model model) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));

        List<Student> students = studentRepo.findByTeacherId(teacherId);

        // ✅ Sahi Method Call (submissionRepo small letters mein)
        long submittedCount = submissionRepo.countByAssignment_Teacher_IdAndStatus(teacherId, SubmissionStatus.SUBMITTED);
        long pendingCount = submissionRepo.countByAssignment_Teacher_IdAndStatus(teacherId, SubmissionStatus.PENDING);

        long lowAttendanceCount = students.stream()
                .filter(s -> s.getAttendancePercentage() != null && s.getAttendancePercentage() < 75)
                .count();

        model.addAttribute("teacher", teacher);
        model.addAttribute("students", students);
        model.addAttribute("totalStudents", students.size());
        model.addAttribute("lowAttendanceCount", lowAttendanceCount);
        model.addAttribute("assignmentSubmittedCount", submittedCount);
        model.addAttribute("assignmentPendingCount", pendingCount);
        model.addAttribute("isAdmin", false);

        return "admin/teacher-dashboard";
    }

    @GetMapping("/{teacherId}/stats")
    @ResponseBody
    public Map<String, Object> getStats(@PathVariable Long teacherId) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        List<Student> students = studentRepo.findByTeacherId(teacherId);

        long submitted = submissionRepo.countByAssignment_Teacher_IdAndStatus(teacherId, SubmissionStatus.SUBMITTED);
        long pending = submissionRepo.countByAssignment_Teacher_IdAndStatus(teacherId, SubmissionStatus.PENDING);

        return Map.of(
                "total", students.size(),
                "lowAttendance", students.stream().filter(s -> s.getAttendancePercentage() != null && s.getAttendancePercentage() < 75).count(),
                "submitted", submitted,
                "pending", pending
        );
    }


    /* ===================== ADD STUDENT FORM ===================== */
    @GetMapping("/{teacherId}/students/add")
    public String addStudentForm(@PathVariable Long teacherId, Model model) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        model.addAttribute("student", new Student());
        model.addAttribute("teacherId", teacherId);

        return "admin/add-student";
    }

    /* ===================== SAVE STUDENT (AJAX) ===================== */
    @PostMapping("/{teacherId}/students/save")
    @ResponseBody
    public Map<String, Object> saveStudentByTeacher(
            @PathVariable Long teacherId,
            @ModelAttribute Student student,
            @RequestParam(required = false) List<String> subjects
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        if (subjects == null || subjects.size() < 3) {
            return Map.of(
                    "status", "error",
                    "message", "Minimum 3 subjects required"
            );
        }

        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));

        student.setId(null);
        student.setTeacher(teacher);
        student.setSubjects(subjects);

        studentRepo.save(student);

        return Map.of(
                "status", "success",
                "message", student.getFirstName() + " added successfully 🎉",
                "next", "/teacher/dashboard/" + teacherId
        );
    }
    @GetMapping("/{teacherId}/students/list")
    public String studentList(@PathVariable Long teacherId, Model model) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        List<Student> students =
                studentRepo.findByTeacherId(teacherId);

        model.addAttribute("students", students);

        return "admin/teacher-dashboard::tbody";
    }
    /* ===================== VIEW STUDENT ===================== */
    @GetMapping("/{teacherId}/students/view/{studentId}")
    public String viewStudent(@PathVariable Long teacherId,
                              @PathVariable Long studentId,
                              Model model) {

        currentUserAccessService.requireTeacherAccess(teacherId);
        Student student = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        if (student.getTeacher() == null || !student.getTeacher().getId().equals(teacherId)) {
            throw new AccessDeniedException("Unauthorized view of another teacher's student");
        }

        model.addAttribute("student", student);
        model.addAttribute("teacherId", teacherId);

        return "admin/student-profile";
    }

    /* ===================== EDIT STUDENT ===================== */
    @GetMapping("/{tid}/students/edit/{sid}")
    public String editStudentByTeacher(
            @PathVariable Long tid,
            @PathVariable Long sid,
            Model model
    ) {
        currentUserAccessService.requireTeacherAccess(tid);
        Student student = studentRepo.findById(sid)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        // security check
        if (student.getTeacher() == null || !student.getTeacher().getId().equals(tid)) {
            throw new AccessDeniedException("Unauthorized edit of another teacher's student");
        }

        model.addAttribute("student", student);
        model.addAttribute("teacherId", tid);

        return "admin/edit-student :: editStudentForm";
    }
    /* ===================== UPDATE STUDENT ===================== */
    @PostMapping("/{teacherId}/students/update/{studentId}")
    @ResponseBody
    public Map<String, Object> updateStudent(
            @PathVariable Long teacherId,
            @PathVariable Long studentId,
            @ModelAttribute Student formStudent
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        Student existing = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        // 🔐 Security check
        if (existing.getTeacher() == null || !existing.getTeacher().getId().equals(teacherId)) {
            throw new AccessDeniedException("Unauthorized update of another teacher's student");
        }

        // 🔄 UPDATE FIELDS
        existing.setFirstName(formStudent.getFirstName());
        existing.setLastName(formStudent.getLastName());
        existing.setGender(formStudent.getGender());
        existing.setDateOfBirth(formStudent.getDateOfBirth());
        existing.setEmail(formStudent.getEmail());
        existing.setPhone(formStudent.getPhone());
        existing.setCourse(formStudent.getCourse());
        existing.setSemester(formStudent.getSemester());
        existing.setAdmissionDate(formStudent.getAdmissionDate());
        existing.setStatus(formStudent.getStatus());
        existing.setAddress(formStudent.getAddress());

        studentRepo.save(existing);

        return Map.of(
                "status", "success",
                "teacherId", teacherId,
                "studentName", existing.getFirstName() + " " + existing.getLastName()
        );
    }

    /* ===================== DELETE STUDENT ===================== */
    @DeleteMapping("/{teacherId}/students/delete/{studentId}")
    @ResponseBody
    public Map<String, Object> deleteStudentByTeacher(
            @PathVariable Long teacherId,
            @PathVariable Long studentId
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        Student student = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        // 🔐 Security check (FIXED)
        if (student.getTeacher() == null ||
                !student.getTeacher().getId().equals(teacherId)) {
            throw new AccessDeniedException("Unauthorized delete of another teacher's student");
        }

        String studentName = student.getFirstName() + " " + student.getLastName();

        studentRepo.delete(student);

        return Map.of(
                "status", "success",
                "studentName", studentName
        );
    }
}
