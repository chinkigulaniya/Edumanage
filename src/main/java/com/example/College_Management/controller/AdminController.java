package com.example.College_Management.controller;

import com.example.College_Management.dto.AdminNotificationRequest;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.example.College_Management.service.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.*;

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

    @Autowired(required = false)
    private SchoolClassService schoolClassService;

    @Autowired(required = false)
    private AttendanceService attendanceService;

    @Autowired(required = false)
    private NotificationService notificationService;

    @Autowired(required = false)
    private AssignmentWorkflowService assignmentWorkflowService;

    @Autowired(required = false)
    private SchoolClassRepository schoolClassRepo;

    @Autowired(required = false)
    private AttendanceRepository attendanceRepo;

    @Autowired(required = false)
    private AssignmentRepository assignmentRepo;

    @Autowired(required = false)
    private AssignmentSubmissionRepository submissionRepo;

    @Autowired(required = false)
    private NotificationRepository notificationRepo;

    @Autowired(required = false)
    private StudentDossierService studentDossierService;

    @Autowired(required = false)
    private LeaveRequestRepository leaveRequestRepo;

    @Autowired(required = false)
    private TeacherDossierService teacherDossierService;

    @Autowired(required = false)
    private BackupArchiveService backupArchiveService;

    @Autowired(required = false)
    private AuthAccountService authAccountService;

    /* =====================================================
                       DASHBOARD
       ===================================================== */

    @GetMapping("/dashboard")
    public String adminDashboard(Model model) {
        currentUserAccessService.requireAdmin();

        long totalStudents = studentRepo.count();
        long totalTeachers = teacherRepo.count();
        long activeClasses = schoolClassRepo != null ? schoolClassRepo.countByActiveTrue() : 0L;

        model.addAttribute("totalStudents", totalStudents);
        model.addAttribute("totalTeachers", totalTeachers);
        model.addAttribute("activeCourses", activeClasses);
        model.addAttribute("activeClasses", activeClasses);
        if (schoolClassService != null) {
            model.addAttribute("schoolClasses", schoolClassService.listAllSchoolClasses());
            model.addAttribute("classOptions", schoolClassService.getStandardClassOptions());
            model.addAttribute("sectionOptions", schoolClassService.getStandardSectionOptions());
        } else {
            model.addAttribute("schoolClasses", List.of());
            model.addAttribute("classOptions", List.of());
            model.addAttribute("sectionOptions", List.of());
        }

        return "admin/dashboard";
    }

    @GetMapping("/dashboard/stats")
    @ResponseBody
    public Map<String, Object> adminDashboardStats() {
        currentUserAccessService.requireAdmin();

        long totalStudents = studentRepo.count();
        long totalTeachers = teacherRepo.count();
        long activeClasses = schoolClassRepo != null ? schoolClassRepo.countByActiveTrue() : 0L;

        Integer attendanceRate = null;
        List<Map<String, Object>> weeklyAttendance = new ArrayList<>();
        if (attendanceRepo != null) {
            LocalDate today = LocalDate.now();
            LocalDate weekStart = today.minusDays(6);
            List<Attendance> recentAtt = attendanceRepo.findByAttendanceDateBetween(weekStart, today);

            long totalPresent = recentAtt.stream()
                    .filter(a -> a.getStatus() == AttendanceStatus.PRESENT || a.getStatus() == AttendanceStatus.LATE)
                    .count();
            if (!recentAtt.isEmpty()) {
                attendanceRate = (int) Math.round((totalPresent * 100.0) / recentAtt.size());
            }

            for (int i = 6; i >= 0; i--) {
                LocalDate d = today.minusDays(i);
                List<Attendance> dayRows = recentAtt.stream()
                        .filter(a -> d.equals(a.getAttendanceDate()))
                        .toList();
                int pct = 0;
                if (!dayRows.isEmpty()) {
                    long p = dayRows.stream()
                            .filter(a -> a.getStatus() == AttendanceStatus.PRESENT || a.getStatus() == AttendanceStatus.LATE)
                            .count();
                    pct = (int) Math.round((p * 100.0) / dayRows.size());
                }
                String dayLabel = d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
                weeklyAttendance.add(Map.of("day", dayLabel, "percent", pct));
            }
        }

        List<Map<String, Object>> recent = new ArrayList<>();
        long unreadNotifications = 0;
        if (notificationRepo != null) {
            List<Notification> adminNotifs = notificationRepo.findAdminNotificationsOrderByCreatedAtDesc();
            unreadNotifications = adminNotifs.stream().filter(n -> !n.isRead()).count();
            adminNotifs.stream().limit(5).forEach(n -> recent.add(Map.of(
                    "text", (n.getSenderName() != null ? n.getSenderName() : "System") + ": " + (n.getTitle() != null ? n.getTitle() : n.getMessage()),
                    "time", n.getCreatedAt() != null ? n.getCreatedAt().toLocalDate().toString() : "",
                    "type", "notice"
            )));
        }

        Map<String, Object> res = new HashMap<>();
        res.put("totalStudents", totalStudents);
        res.put("totalTeachers", totalTeachers);
        res.put("activeCourses", activeClasses);
        res.put("activeClasses", activeClasses);
        res.put("attendanceRate", attendanceRate);
        res.put("weeklyAttendance", weeklyAttendance);
        res.put("recent", recent);
        res.put("unreadNotifications", unreadNotifications);
        return res;
    }

    /* =====================================================
                       STUDENT CRUD (CLASS & SECTION)
       ===================================================== */

    @GetMapping("/students/list")
    public String studentList(Model model) {
        currentUserAccessService.requireAdmin();
        List<Student> students = studentRepo.findAllWithTeacher();
        Map<Long, Map<String, Long>> assignStats = Map.of();
        if (assignmentWorkflowService != null && !students.isEmpty()) {
            List<Long> ids = students.stream().map(Student::getId).filter(Objects::nonNull).toList();
            assignStats = assignmentWorkflowService.getStudentAssignmentSummaryMap(ids);
        }
        model.addAttribute("students", students);
        model.addAttribute("studentAssignStats", assignStats);
        model.addAttribute("isAdmin", true);
        model.addAttribute("teacherId", null);
        return "admin/student-list";
    }

    @GetMapping("/students/add")
    public String addStudentForm(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("student", new Student());
        populateClassModelAttributes(model);
        return "admin/add-student";
    }

    @PostMapping("/students/save")
    @ResponseBody
    @Transactional
    public Map<String, Object> saveStudentByAdmin(
            @ModelAttribute Student student,
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) List<String> subjects
    ) {
        currentUserAccessService.requireAdmin();
        student.setId(null);
        if ((student.getStudentId() == null || student.getStudentId().isBlank()) && idGeneratorService != null) {
            student.setStudentId(idGeneratorService.generateStudentId());
        }
        student.setTeacher(null);
        if (schoolClassId != null && schoolClassRepo != null) {
            schoolClassRepo.findById(schoolClassId).ifPresent(student::setSchoolClass);
        }
        if (schoolClassService != null) {
            schoolClassService.syncStudentFromSchoolClass(student);
        }
        if ((student.getSubjects() == null || student.getSubjects().isEmpty()) && subjects != null && !subjects.isEmpty()) {
            student.setSubjects(subjects);
        }

        if (authAccountService != null) {
            authAccountService.initializeStudentPassword(student);
        }

        Student saved = studentRepo.save(student);
        if (assignmentWorkflowService != null) {
            assignmentWorkflowService.syncStudentClassAssignments(saved.getId());
        }

        return Map.of(
                "status", "success",
                "message", "Student added successfully (Initial password: " + saved.getStudentId() + ")",
                "next", "/admin/students/list"
        );
    }

    @GetMapping("/students/view/{id}")
    public String viewStudent(@PathVariable Long id,
                              @RequestParam(required = false, defaultValue = "false") boolean fragment,
                              Model model) {
        currentUserAccessService.requireAdmin();
        Student student = studentRepo.findByIdWithTeacher(id)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        if (studentDossierService != null) {
            studentDossierService.populateDossierModel(student, model);
        } else {
            model.addAttribute("student", student);
        }
        model.addAttribute("viewerRole", "ADMIN");
        model.addAttribute("standalone", !fragment);
        model.addAttribute("backUrl", "/admin/students/list");
        model.addAttribute("editUrl", "/admin/students/edit/" + id);
        model.addAttribute("teacherId", null);
        return fragment ? "admin/student-details :: studentDetailsRoot" : "admin/student-details";
    }

    @GetMapping("/students/edit/{id}")
    public String editStudent(@PathVariable Long id,
                              @RequestParam(required = false) Long teacherId,
                              Model model) {
        currentUserAccessService.requireAdmin();

        Student student = studentRepo.findByIdWithTeacher(id)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        model.addAttribute("student", student);
        model.addAttribute("teacherId", teacherId);
        model.addAttribute("isAdmin", true);
        populateClassModelAttributes(model);

        return "admin/edit-student";
    }

    @PostMapping("/students/update/{sid}")
    @ResponseBody
    @Transactional
    public Map<String, Object> updateStudent(@PathVariable Long sid,
                                             @ModelAttribute Student formStudent,
                                             @RequestParam(required = false) Long schoolClassId,
                                             @RequestParam(required = false) List<String> subjects) {
        currentUserAccessService.requireAdmin();

        Student existing = studentRepo.findById(sid)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        existing.setFirstName(formStudent.getFirstName());
        existing.setLastName(formStudent.getLastName());
        existing.setFatherName(formStudent.getFatherName());
        existing.setMotherName(formStudent.getMotherName());
        existing.setGender(formStudent.getGender());
        existing.setDateOfBirth(formStudent.getDateOfBirth());
        existing.setEmail(formStudent.getEmail());
        existing.setPhone(formStudent.getPhone());
        existing.setClassName(formStudent.getClassName());
        existing.setSection(formStudent.getSection());
        existing.setAdmissionDate(formStudent.getAdmissionDate());
        existing.setStatus(formStudent.getStatus() != null ? formStudent.getStatus() : existing.getStatus());
        existing.setAddress(formStudent.getAddress());
        if (formStudent.getPhotoUrl() != null) {
            existing.setPhotoUrl(formStudent.getPhotoUrl().trim());
        }
        if (schoolClassId != null && schoolClassRepo != null) {
            schoolClassRepo.findById(schoolClassId).ifPresent(existing::setSchoolClass);
        } else {
            existing.setSchoolClass(null);
        }

        if (schoolClassService != null) {
            schoolClassService.syncStudentFromSchoolClass(existing);
        }
        if ((existing.getSubjects() == null || existing.getSubjects().isEmpty()) && subjects != null && !subjects.isEmpty()) {
            existing.setSubjects(subjects);
        }

        Student saved = studentRepo.save(existing);
        if (assignmentWorkflowService != null) {
            assignmentWorkflowService.syncStudentClassAssignments(saved.getId());
        }

        return Map.of(
                "status", "success",
                "message", "Student updated successfully ✏️",
                "next", "/admin/students/list"
        );
    }

    @PostMapping("/students/{id}/toggle-status")
    @ResponseBody
    @Transactional
    public Map<String, Object> toggleStudentStatus(@PathVariable Long id,
                                                   @RequestBody(required = false) Map<String, String> body) {
        currentUserAccessService.requireAdmin();
        Student student = studentRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Student not found with ID: " + id));
        Status target = resolveToggledStatus(student.getStatus(), body != null ? body.get("status") : null);
        student.setStatus(target);
        studentRepo.save(student);
        return Map.of(
                "status", "success",
                "accountStatus", target.name(),
                "message", student.getFullName() + " marked as " + target.name()
        );
    }

    private Status resolveToggledStatus(Status current, String requested) {
        if (requested != null && !requested.isBlank()) {
            try {
                return Status.valueOf(requested.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {}
        }
        return current == Status.INACTIVE ? Status.ACTIVE : Status.INACTIVE;
    }

    @DeleteMapping("/students/delete/{id}")
    @ResponseBody
    @Transactional
    public Map<String, String> deleteStudent(@PathVariable Long id, Principal principal) {
        currentUserAccessService.requireAdmin();
        if (backupArchiveService != null) {
            String actor = principal != null ? principal.getName() : "Administrator";
            backupArchiveService.archiveAndDeleteStudent(id, actor);
            return Map.of("status", "success", "message", "Student backed up to Recycle Bin and deleted.");
        }
        if (leaveRequestRepo != null) leaveRequestRepo.deleteByStudent_Id(id);
        if (attendanceRepo != null) attendanceRepo.deleteByStudent_Id(id);
        if (submissionRepo != null) submissionRepo.deleteByStudent_Id(id);
        if (notificationRepo != null) notificationRepo.deleteByRecipientStudent_Id(id);
        studentRepo.deleteById(id);
        return Map.of("status", "success");
    }

    private void populateClassModelAttributes(Model model) {
        if (schoolClassService != null) {
            model.addAttribute("schoolClasses", schoolClassService.listAllSchoolClasses());
            model.addAttribute("classOptions", schoolClassService.getStandardClassOptions());
            model.addAttribute("sectionOptions", schoolClassService.getStandardSectionOptions());
            model.addAttribute("allSubjects", schoolClassService.listAllSubjects());
        } else {
            model.addAttribute("schoolClasses", List.of());
            model.addAttribute("classOptions", List.of());
            model.addAttribute("sectionOptions", List.of("A", "B", "C", "D"));
            model.addAttribute("allSubjects", List.of());
        }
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
            m.put("name", t.getFullName());
            m.put("firstName", t.getFirstName());
            m.put("lastName", t.getLastName());
            m.put("department", t.getDepartment());
            m.put("designation", t.getDesignation());
            m.put("canBroadcastToAllStudents", t.isCanBroadcastToAllStudents());
            m.put("canBroadcastToAllTeachers", t.isCanBroadcastToAllTeachers());
            m.put("canMarkAttendance", t.isCanMarkAttendance());
            m.put("canGradeAssignments", t.isCanGradeAssignments());
            m.put("canPostNotices", t.isCanPostNotices());
            m.put("canManageCourseStudents", t.isCanManageCourseStudents());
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
            m.put("name", s.getFullName());
            m.put("className", s.getClassName() != null ? s.getClassName() : "");
            m.put("section", s.getSection() != null ? s.getSection() : "");
            m.put("classSection", s.getClassSectionLabel());
            m.put("photoUrl", s.getPhotoUrl() != null ? s.getPhotoUrl() : "");
            return m;
        }).toList();
    }

    /* =====================================================
                   TEACHER PERMISSIONS & DELEGATION
       ===================================================== */
    @PostMapping("/teachers/{id}/permissions")
    @ResponseBody
    public Map<String, Object> updateTeacherPermissions(@PathVariable Long id,
                                                        @RequestBody Map<String, Object> body) {
        currentUserAccessService.requireAdmin();
        Teacher teacher = teacherRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Teacher not found with ID: " + id));

        if (body != null) {
            if (body.containsKey("canMarkAttendance") && body.get("canMarkAttendance") != null) {
                teacher.setCanMarkAttendance(Boolean.parseBoolean(body.get("canMarkAttendance").toString()));
            }
            if (body.containsKey("canGradeAssignments") && body.get("canGradeAssignments") != null) {
                teacher.setCanGradeAssignments(Boolean.parseBoolean(body.get("canGradeAssignments").toString()));
            }
            if (body.containsKey("canPostNotices") && body.get("canPostNotices") != null) {
                teacher.setCanPostNotices(Boolean.parseBoolean(body.get("canPostNotices").toString()));
            }
            if (body.containsKey("canManageCourseStudents") && body.get("canManageCourseStudents") != null) {
                teacher.setCanManageCourseStudents(Boolean.parseBoolean(body.get("canManageCourseStudents").toString()));
            }
            if (body.containsKey("canBroadcastToAllStudents") && body.get("canBroadcastToAllStudents") != null) {
                teacher.setCanBroadcastToAllStudents(Boolean.parseBoolean(body.get("canBroadcastToAllStudents").toString()));
            }
            if (body.containsKey("canBroadcastToAllTeachers") && body.get("canBroadcastToAllTeachers") != null) {
                teacher.setCanBroadcastToAllTeachers(Boolean.parseBoolean(body.get("canBroadcastToAllTeachers").toString()));
            }
        }

        teacherRepo.save(teacher);

        Map<String, Object> res = new HashMap<>();
        res.put("status", "success");
        res.put("teacherId", teacher.getTeacherId());
        res.put("canMarkAttendance", teacher.isCanMarkAttendance());
        res.put("canGradeAssignments", teacher.isCanGradeAssignments());
        res.put("canPostNotices", teacher.isCanPostNotices());
        res.put("canManageCourseStudents", teacher.isCanManageCourseStudents());
        res.put("canBroadcastToAllStudents", teacher.isCanBroadcastToAllStudents());
        res.put("canBroadcastToAllTeachers", teacher.isCanBroadcastToAllTeachers());
        res.put("message", "Permissions updated for " + teacher.getFullName());
        return res;
    }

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
                   TEACHER CRUD
       ===================================================== */

    @GetMapping("/teachers/list")
    public String teacherList(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("teachers", teacherRepo.findAll());
        return "admin/teacher-list";
    }

    @GetMapping("/teachers/add")
    public String addTeacherForm(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("teacher", new Teacher());
        return "admin/add-teacher";
    }

    @PostMapping("/teachers/save")
    @ResponseBody
    public Map<String, Object> saveTeacher(@ModelAttribute Teacher teacher) {
        currentUserAccessService.requireAdmin();

        if (teacher.getId() == null && (teacher.getTeacherId() == null || teacher.getTeacherId().isBlank())) {
            teacher.setTeacherId(idGeneratorService.generateTeacherId());
        }
        if (authAccountService != null) {
            authAccountService.initializeTeacherPassword(teacher);
        }

        Teacher savedTeacher = teacherRepo.save(teacher);

        return Map.of(
                "status", "success",
                "message", savedTeacher.getFirstName() + " added successfully (Initial password: " + savedTeacher.getTeacherId() + ")",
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
        long lowAttendanceCount = students.stream()
                .filter(s -> s.getAttendancePercentage() != null && s.getAttendancePercentage() < 75)
                .count();
        long assignmentSubmittedCount = students.stream()
                .filter(s -> s.getSubmitAssignment() != null && s.getSubmitAssignment() > 0)
                .count();
        long assignmentPendingCount = students.stream()
                .filter(s -> s.getPendingAssignments() != null && s.getPendingAssignments() > 0)
                .count();

        model.addAttribute("teacher", teacher);
        model.addAttribute("students", students);
        model.addAttribute("teacherId", teacherId);
        model.addAttribute("totalStudents", totalStudents);
        model.addAttribute("lowAttendanceCount", lowAttendanceCount);
        model.addAttribute("assignmentSubmittedCount", assignmentSubmittedCount);
        model.addAttribute("assignmentPendingCount", assignmentPendingCount);
        model.addAttribute("isAdmin", true);
        model.addAttribute("canMarkAttendance", true);
        model.addAttribute("canGradeAssignments", true);
        model.addAttribute("canPostNotices", true);
        model.addAttribute("canManageCourseStudents", true);
        if (schoolClassService != null) {
            model.addAttribute("teacherCourses", schoolClassService.listClassesForTeacherOrAdmin(teacherId));
            model.addAttribute("allSubjects", schoolClassService.listAllSubjects());
            model.addAttribute("classOptions", schoolClassService.getStandardClassOptions());
            model.addAttribute("sectionOptions", schoolClassService.getStandardSectionOptions());
        }

        return "admin/teacher-dashboard";
    }

    @GetMapping("/teachers/view/{id}")
    public String viewTeacher(@PathVariable Long id,
                              @RequestParam(required = false, defaultValue = "false") boolean fragment,
                              Model model) {
        currentUserAccessService.requireAdmin();
        Teacher teacher = teacherRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));
        if (teacherDossierService != null) {
            teacherDossierService.populateDossierModel(teacher, model);
        } else {
            model.addAttribute("teacher", teacher);
        }
        model.addAttribute("viewerRole", "ADMIN");
        model.addAttribute("backUrl", "/admin/teachers/list-fragment");
        model.addAttribute("editUrl", "/admin/teachers/edit/" + id);
        return fragment ? "admin/teacher-details :: teacherDetailsRoot" : "admin/teacher-details";
    }

    @GetMapping("/teachers/edit/{id}")
    public String editTeacher(@PathVariable Long id, Model model) {
        currentUserAccessService.requireAdmin();
        Teacher teacher = teacherRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));
        model.addAttribute("teacher", teacher);
        return "admin/edit-teacher";
    }

    @PostMapping("/teachers/update")
    @ResponseBody
    public Map<String, Object> updateTeacher(@ModelAttribute Teacher formTeacher) {
        currentUserAccessService.requireAdmin();

        Teacher existing = teacherRepo.findById(formTeacher.getId())
                .orElseThrow(() -> new RuntimeException("Teacher not found"));

        existing.setFirstName(formTeacher.getFirstName());
        existing.setLastName(formTeacher.getLastName());
        existing.setGender(formTeacher.getGender());
        existing.setDateOfBirth(formTeacher.getDateOfBirth());
        existing.setEmail(formTeacher.getEmail());
        existing.setPhone(formTeacher.getPhone());
        existing.setDepartment(formTeacher.getDepartment());
        existing.setDesignation(formTeacher.getDesignation());
        existing.setQualification(formTeacher.getQualification());
        existing.setExperience(formTeacher.getExperience());
        existing.setAddress(formTeacher.getAddress());
        existing.setJoiningDate(formTeacher.getJoiningDate());
        if (formTeacher.getPhotoUrl() != null) {
            existing.setPhotoUrl(formTeacher.getPhotoUrl().trim());
        }
        if (formTeacher.getStatus() != null) {
            existing.setStatus(formTeacher.getStatus());
        }

        teacherRepo.save(existing);

        return Map.of(
                "status", "success",
                "message", "Teacher updated successfully ✏️",
                "next", "/admin/teachers/list"
        );
    }

    @PostMapping("/teachers/{id}/toggle-status")
    @ResponseBody
    @Transactional
    public Map<String, Object> toggleTeacherStatus(@PathVariable Long id,
                                                   @RequestBody(required = false) Map<String, String> body) {
        currentUserAccessService.requireAdmin();
        Teacher teacher = teacherRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Teacher not found with ID: " + id));
        Status target = resolveToggledStatus(teacher.getStatus(), body != null ? body.get("status") : null);
        teacher.setStatus(target);
        teacherRepo.save(teacher);
        return Map.of(
                "status", "success",
                "accountStatus", target.name(),
                "message", teacher.getFullName() + " marked as " + target.name()
        );
    }

    @DeleteMapping("/teachers/delete/{id}")
    @ResponseBody
    @Transactional
    public Map<String, String> deleteTeacher(@PathVariable Long id, Principal principal) {
        currentUserAccessService.requireAdmin();
        if (backupArchiveService != null) {
            String actor = principal != null ? principal.getName() : "Administrator";
            backupArchiveService.archiveAndDeleteTeacher(id, actor);
            return Map.of("status", "success", "message", "Teacher backed up to Recycle Bin and deleted.");
        }
        if (schoolClassRepo != null) {
            for (SchoolClass sc : schoolClassRepo.findByClassTeacher_Id(id)) {
                sc.setClassTeacher(null);
                schoolClassRepo.save(sc);
            }
        }
        for (Student st : studentRepo.findByTeacherId(id)) {
            st.setTeacher(null);
            studentRepo.save(st);
        }
        if (assignmentRepo != null) {
            for (Assignment a : assignmentRepo.findByTeacher_Id(id)) {
                a.setTeacher(null);
                assignmentRepo.save(a);
            }
        }
        if (notificationRepo != null) notificationRepo.deleteByRecipientTeacher_Id(id);
        if (leaveRequestRepo != null) {
            for (LeaveRequest lr : leaveRequestRepo.findByClassTeacher_Id(id)) {
                lr.setClassTeacher(null);
                leaveRequestRepo.save(lr);
            }
        }

        teacherRepo.deleteById(id);

        Map<String, String> res = new HashMap<>();
        res.put("status", "success");
        res.put("message", "Teacher deleted successfully");
        return res;
    }

    /* =====================================================
                   CLASS, SECTION & SUBJECT MASTER MANAGEMENT
       ===================================================== */

    @GetMapping({"/classes", "/courses"})
    public String classesAndSubjectsPage(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("schoolClasses", schoolClassService.listAllSchoolClasses());
        model.addAttribute("subjects", schoolClassService.listAllSubjects());
        model.addAttribute("teachers", teacherRepo.findAll());
        model.addAttribute("classOptions", schoolClassService.getStandardClassOptions());
        model.addAttribute("sectionOptions", schoolClassService.getStandardSectionOptions());
        model.addAttribute("isAdmin", true);
        return "admin/courses-manage";
    }

    @GetMapping({"/classes/list-json", "/courses/list-json"})
    @ResponseBody
    public List<Map<String, Object>> listSchoolClassesJson() {
        currentUserAccessService.requireAdmin();
        return schoolClassService.listAllSchoolClasses();
    }

    @PostMapping({"/classes/save", "/courses/save"})
    @ResponseBody
    public Map<String, Object> saveSchoolClass(@RequestBody Map<String, Object> body) {
        Long id = parseLong(body.get("id"));
        String className = str(body.get("className"));
        String section = str(body.get("section"));
        String description = str(body.get("description"));
        Long teacherId = parseLong(body.get("teacherId"));
        Boolean active = body.get("active") == null ? Boolean.TRUE : Boolean.valueOf(body.get("active").toString());
        List<Long> subjectIds = parseLongList(body.get("subjectIds"));

        Map<String, Object> saved = schoolClassService.saveSchoolClass(id, className, section, description, teacherId, subjectIds, active);
        return Map.of("status", "success", "schoolClass", saved, "message", "Class & subjects saved successfully");
    }

    @DeleteMapping({"/classes/delete/{id}", "/courses/delete/{id}"})
    @ResponseBody
    public Map<String, Object> deleteSchoolClass(@PathVariable Long id) {
        schoolClassService.deleteSchoolClass(id);
        return Map.of("status", "success", "message", "Class deleted successfully");
    }

    @GetMapping({"/classes/{id}/enrollments", "/courses/{id}/enrollments"})
    @ResponseBody
    public Map<String, Object> getClassRoster(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        return schoolClassService.getClassRoster(id);
    }

    @PostMapping({"/classes/{id}/enrollments", "/courses/{id}/enrollments"})
    @ResponseBody
    public Map<String, Object> saveClassRoster(@PathVariable Long id, @RequestBody Map<String, List<Long>> body) {
        currentUserAccessService.requireAdmin();
        List<Long> studentIds = body != null ? body.get("studentIds") : List.of();
        return schoolClassService.saveClassRoster(id, studentIds);
    }

    @GetMapping("/subjects/list-json")
    @ResponseBody
    public List<Map<String, Object>> listSubjectsJson() {
        return schoolClassService.listAllSubjects();
    }

    @PostMapping("/subjects/save")
    @ResponseBody
    public Map<String, Object> saveSubject(@RequestBody Map<String, Object> body) {
        Long id = parseLong(body.get("id"));
        String subjectCode = str(body.get("subjectCode"));
        String subjectName = str(body.get("subjectName"));
        String description = str(body.get("description"));
        Boolean active = body.get("active") == null ? Boolean.TRUE : Boolean.valueOf(body.get("active").toString());

        Map<String, Object> saved = schoolClassService.saveSubject(id, subjectCode, subjectName, description, active);
        return Map.of("status", "success", "subject", saved, "message", "Subject saved successfully");
    }

    @DeleteMapping("/subjects/delete/{id}")
    @ResponseBody
    public Map<String, Object> deleteSubject(@PathVariable Long id) {
        schoolClassService.deleteSubject(id);
        return Map.of("status", "success", "message", "Subject deleted successfully");
    }

    /* =====================================================
                   ADMIN ATTENDANCE REPORTS & LOCKS
       ===================================================== */

    @GetMapping("/attendance")
    public String adminAttendancePage(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("schoolClasses", schoolClassService != null ? schoolClassService.listAllSchoolClasses() : List.of());
        model.addAttribute("today", LocalDate.now().toString());
        return "admin/admin-attendance";
    }

    @GetMapping("/attendance/report")
    @ResponseBody
    public Map<String, Object> adminAttendanceReport(
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        Long resolvedId = schoolClassId != null ? schoolClassId : courseId;
        return attendanceService.getAdminAttendanceReport(resolvedId, startDate, endDate);
    }

    @PostMapping("/attendance/unlock")
    @ResponseBody
    public Map<String, Object> unlockAttendance(@RequestBody Map<String, Object> body) {
        Long classId = parseLong(body.get("schoolClassId") != null ? body.get("schoolClassId") : body.get("courseId"));
        LocalDate date = LocalDate.parse(str(body.get("date")));
        Integer periodNo = body.get("periodNo") != null ? Integer.valueOf(body.get("periodNo").toString()) : 1;
        return attendanceService.setSessionLock(classId, date, periodNo, false);
    }

    @PostMapping("/attendance/lock")
    @ResponseBody
    public Map<String, Object> lockAttendance(@RequestBody Map<String, Object> body) {
        Long classId = parseLong(body.get("schoolClassId") != null ? body.get("schoolClassId") : body.get("courseId"));
        LocalDate date = LocalDate.parse(str(body.get("date")));
        Integer periodNo = body.get("periodNo") != null ? Integer.valueOf(body.get("periodNo").toString()) : 1;
        return attendanceService.setSessionLock(classId, date, periodNo, true);
    }

    /* =====================================================
                   ADMIN MASTER GRADEBOOK (READ-ONLY)
       ===================================================== */

    @GetMapping("/gradebook")
    public String adminGradebookPage(Model model) {
        currentUserAccessService.requireAdmin();
        model.addAttribute("schoolClasses", schoolClassService != null ? schoolClassService.listAllSchoolClasses() : List.of());
        model.addAttribute("students", studentRepo.findAll());
        return "admin/admin-gradebook";
    }

    @GetMapping("/gradebook/data")
    @ResponseBody
    public List<Map<String, Object>> adminGradebookData(
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) String status
    ) {
        Long resolvedClassId = schoolClassId != null ? schoolClassId : courseId;
        return assignmentWorkflowService.getAdminMasterGradebook(resolvedClassId, studentId, status);
    }

    /* =====================================================
                   NOTIFICATIONS (POST + INBOX)
       ===================================================== */

    @GetMapping("/notifications")
    public String notificationsPage() {
        currentUserAccessService.requireAdmin();
        return "admin/notifications-page";
    }

    @GetMapping("/notifications/post")
    public String postNotificationPage() {
        currentUserAccessService.requireAdmin();
        return "admin/notifications-page :: postNoticeView";
    }

    @GetMapping("/notifications/inbox")
    public String notificationsInboxPage() {
        currentUserAccessService.requireAdmin();
        return "admin/notifications-page :: notificationsInboxView";
    }

    @PostMapping(value = "/notifications/send", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> sendAdminNotificationJson(@RequestBody AdminNotificationRequest request) {
        currentUserAccessService.requireAdmin();
        int sent = notificationService.sendByAdmin(request);
        return Map.of(
                "success", true,
                "status", "success",
                "sent", sent,
                "sentCount", sent,
                "message", "Notification dispatched to " + sent + " recipient(s)!"
        );
    }

    @PostMapping(value = "/notifications/send", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    @ResponseBody
    public Map<String, Object> sendAdminNotificationForm(
            @RequestParam(required = false) String title,
            @RequestParam String message,
            @RequestParam NotificationAudience audience,
            @RequestParam(required = false) Long recipientStudentId,
            @RequestParam(required = false) Long recipientTeacherId,
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) String className,
            @RequestParam(required = false) String section
    ) {
        currentUserAccessService.requireAdmin();
        AdminNotificationRequest req = new AdminNotificationRequest(
                title, message, audience, recipientStudentId, recipientTeacherId, schoolClassId, className, section);
        int sent = notificationService.sendByAdmin(req);
        return Map.of(
                "success", true,
                "status", "success",
                "sent", sent,
                "sentCount", sent,
                "message", "Notification dispatched to " + sent + " recipient(s)!"
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Access denied"
        ));
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleBadRequest(RuntimeException ex) {
        HttpStatus status = ex instanceof NoSuchElementException ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Invalid request"
        ));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(org.springframework.dao.DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "status", "error",
                "message", "This record is linked to existing school data and could not be changed directly."
        ));
    }

    private Long parseLong(Object val) {
        if (val == null) return null;
        String s = val.toString().trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return Long.valueOf(s);
    }

    private String str(Object val) {
        return val != null ? val.toString().trim() : null;
    }

    @SuppressWarnings("unchecked")
    private List<Long> parseLongList(Object raw) {
        if (raw == null) return List.of();
        if (raw instanceof Collection<?> col) {
            List<Long> out = new ArrayList<>();
            for (Object item : col) {
                Long v = parseLong(item);
                if (v != null) out.add(v);
            }
            return out;
        }
        return List.of();
    }
}
