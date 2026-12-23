package com.example.College_Management.controller;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.SubmissionStatus;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.AssignmentSubmissionRepository;
import com.example.College_Management.repository.SchoolClassRepository;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.service.AssignmentWorkflowService;
import com.example.College_Management.service.AttendanceService;
import com.example.College_Management.service.AuthAccountService;
import com.example.College_Management.service.BackupArchiveService;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.IdGeneratorService;
import com.example.College_Management.service.SchoolClassService;
import com.example.College_Management.service.StudentDossierService;
import com.example.College_Management.service.TeacherDossierService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final CurrentUserAccessService currentUserAccessService;

    @Autowired(required = false)
    private SchoolClassService schoolClassService;

    @Autowired(required = false)
    private SchoolClassRepository schoolClassRepo;

    @Autowired(required = false)
    private AttendanceService attendanceService;

    @Autowired(required = false)
    private AssignmentWorkflowService assignmentWorkflowService;

    @Autowired(required = false)
    private IdGeneratorService idGeneratorService;

    @Autowired(required = false)
    private StudentDossierService studentDossierService;

    @Autowired(required = false)
    private BackupArchiveService backupArchiveService;

    @Autowired(required = false)
    private AuthAccountService authAccountService;

    @Autowired(required = false)
    private TeacherDossierService teacherDossierService;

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

        List<Student> students = resolveStudentsForTeacher(teacherId);
        Map<Long, Map<String, Long>> assignStats = resolveStudentAssignmentStats(students, true);

        long submittedCount = assignStats.values().stream()
                .mapToLong(m -> m.getOrDefault("submitted", 0L))
                .sum();
        long pendingCount = assignStats.values().stream()
                .mapToLong(m -> m.getOrDefault("pending", 0L))
                .sum();

        long lowAttendanceCount = students.stream()
                .filter(s -> s.getAttendancePercentage() != null && s.getAttendancePercentage() < 75)
                .count();

        boolean isAdminView = currentUserAccessService.isAdmin();

        model.addAttribute("teacher", teacher);
        model.addAttribute("teacherId", teacherId);
        model.addAttribute("students", students);
        model.addAttribute("studentAssignStats", assignStats);
        model.addAttribute("totalStudents", students.size());
        model.addAttribute("lowAttendanceCount", lowAttendanceCount);
        model.addAttribute("assignmentSubmittedCount", submittedCount);
        model.addAttribute("assignmentPendingCount", pendingCount);
        model.addAttribute("isAdmin", isAdminView);

        model.addAttribute("canMarkAttendance", isAdminView || teacher.isCanMarkAttendance());
        model.addAttribute("canGradeAssignments", isAdminView || teacher.isCanGradeAssignments());
        model.addAttribute("canPostNotices", isAdminView || teacher.isCanPostNotices());
        model.addAttribute("canManageCourseStudents", isAdminView || teacher.isCanManageCourseStudents());

        if (schoolClassService != null) {
            model.addAttribute("teacherCourses", schoolClassService.listClassesForTeacherOrAdmin(teacherId));
            model.addAttribute("allSubjects", schoolClassService.listAllSubjects());
            model.addAttribute("classOptions", schoolClassService.getStandardClassOptions());
            model.addAttribute("sectionOptions", schoolClassService.getStandardSectionOptions());
        } else {
            model.addAttribute("teacherCourses", List.of());
            model.addAttribute("allSubjects", List.of());
            model.addAttribute("classOptions", List.of());
            model.addAttribute("sectionOptions", List.of("A", "B", "C", "D"));
        }

        return "admin/teacher-dashboard";
    }

    /* ===================== TEACHER FULL PROFILE / DOSSIER ===================== */
    @GetMapping({"/profile", "/profile/fragment"})
    public String myFullProfile(@RequestParam(required = false, defaultValue = "false") boolean fragment,
                                jakarta.servlet.http.HttpServletRequest request,
                                Model model) {
        Long teacherId = currentUserAccessService.currentTeacherId();
        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));
        if (teacherDossierService != null) {
            teacherDossierService.populateDossierModel(teacher, model);
        } else {
            model.addAttribute("teacher", teacher);
        }
        model.addAttribute("viewerRole", "TEACHER");
        model.addAttribute("backUrl", "/teacher/dashboard/" + teacherId);
        model.addAttribute("editUrl", "");
        boolean isFrag = fragment || (request != null && request.getRequestURI().endsWith("/fragment"));
        return isFrag ? "admin/teacher-details :: teacherDetailsRoot" : "admin/teacher-details";
    }

    @GetMapping("/{teacherId}/stats")
    @ResponseBody
    public Map<String, Object> getStats(@PathVariable Long teacherId) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        List<Student> students = resolveStudentsForTeacher(teacherId);
        Map<Long, Map<String, Long>> assignStats = resolveStudentAssignmentStats(students, false);

        long submitted = assignStats.values().stream()
                .mapToLong(m -> m.getOrDefault("submitted", 0L))
                .sum();
        long pending = assignStats.values().stream()
                .mapToLong(m -> m.getOrDefault("pending", 0L))
                .sum();

        return Map.of(
                "total", students.size(),
                "lowAttendance", students.stream().filter(s -> s.getAttendancePercentage() != null && s.getAttendancePercentage() < 75).count(),
                "submitted", submitted,
                "pending", pending
        );
    }

    private List<Student> resolveStudentsForTeacher(Long teacherId) {
        Map<Long, Student> byId = new LinkedHashMap<>();
        for (Student s : studentRepo.findByTeacherId(teacherId)) {
            if (s != null && s.getId() != null) byId.put(s.getId(), s);
        }
        if (schoolClassRepo != null) {
            List<com.example.College_Management.entity.SchoolClass> classes = schoolClassRepo.findByClassTeacher_Id(teacherId);
            if (classes != null && !classes.isEmpty()) {
                List<Long> classIds = classes.stream()
                        .map(com.example.College_Management.entity.SchoolClass::getId)
                        .filter(Objects::nonNull)
                        .toList();
                if (!classIds.isEmpty()) {
                    for (Student s : studentRepo.findBySchoolClass_IdIn(classIds)) {
                        if (s != null && s.getId() != null) byId.putIfAbsent(s.getId(), s);
                    }
                }
            }
        }
        return new ArrayList<>(byId.values());
    }

    private Map<Long, Map<String, Long>> resolveStudentAssignmentStats(List<Student> students, boolean syncMissing) {
        if (students == null || students.isEmpty() || assignmentWorkflowService == null) {
            return Collections.emptyMap();
        }
        if (syncMissing) {
            assignmentWorkflowService.syncMissingSubmissionsForStudents(students);
        }
        List<Long> ids = students.stream()
                .map(Student::getId)
                .filter(Objects::nonNull)
                .toList();
        return assignmentWorkflowService.getStudentAssignmentSummaryMap(ids);
    }

    /* ===================== CLASS, SECTION & SUBJECT DELEGATED MANAGEMENT ===================== */

    @GetMapping({"/{teacherId}/classes/list-json", "/{teacherId}/courses/list-json"})
    @ResponseBody
    public List<Map<String, Object>> getTeacherClasses(@PathVariable Long teacherId) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        return schoolClassService != null
                ? schoolClassService.listClassesForTeacherOrAdmin(teacherId)
                : List.of();
    }

    @GetMapping("/{teacherId}/subjects/list-json")
    @ResponseBody
    public List<Map<String, Object>> getSubjectsForTeacher(@PathVariable Long teacherId) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        return schoolClassService != null ? schoolClassService.listAllSubjects() : List.of();
    }

    @PostMapping("/{teacherId}/classes/save")
    @ResponseBody
    public Map<String, Object> saveClassByPoweredTeacher(@PathVariable Long teacherId,
                                                         @RequestBody Map<String, Object> body) {
        currentUserAccessService.requireCanManageCourseStudents(teacherId);
        Long id = body.get("id") != null && !body.get("id").toString().isBlank() ? Long.valueOf(body.get("id").toString()) : null;
        String className = body.get("className") != null ? body.get("className").toString().trim() : null;
        String section = body.get("section") != null ? body.get("section").toString().trim() : null;
        String description = body.get("description") != null ? body.get("description").toString().trim() : null;
        Long assignedTeacherId = teacherId;
        if (currentUserAccessService.isAdmin() && body.get("teacherId") != null && !body.get("teacherId").toString().isBlank()) {
            assignedTeacherId = Long.valueOf(body.get("teacherId").toString());
        }
        List<Long> subjectIds = new ArrayList<>();
        if (body.get("subjectIds") instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null && !item.toString().isBlank()) {
                    subjectIds.add(Long.valueOf(item.toString()));
                }
            }
        }
        Map<String, Object> saved = schoolClassService.saveSchoolClass(id, className, section, description, assignedTeacherId, subjectIds, true);
        return Map.of("status", "success", "schoolClass", saved, "message", "Class & subjects saved");
    }

    @GetMapping({"/{teacherId}/classes/{classId}/enrollments", "/{teacherId}/courses/{classId}/enrollments"})
    @ResponseBody
    public Map<String, Object> getTeacherClassRoster(@PathVariable Long teacherId, @PathVariable Long classId) {
        currentUserAccessService.requireCanManageCourseStudents(teacherId);
        return schoolClassService.getClassRoster(classId);
    }

    @PostMapping({"/{teacherId}/classes/{classId}/enrollments", "/{teacherId}/courses/{classId}/enrollments"})
    @ResponseBody
    public Map<String, Object> saveTeacherClassRoster(@PathVariable Long teacherId,
                                                      @PathVariable Long classId,
                                                      @RequestBody Map<String, List<Long>> body) {
        currentUserAccessService.requireCanManageCourseStudents(teacherId);
        List<Long> studentIds = body != null ? body.get("studentIds") : List.of();
        return schoolClassService.saveClassRoster(classId, studentIds);
    }

    /* ===================== ADD STUDENT FORM (CLASS & SECTION) ===================== */
    @GetMapping("/{teacherId}/students/add")
    public String addStudentForm(@PathVariable Long teacherId, Model model) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        model.addAttribute("student", new Student());
        model.addAttribute("teacherId", teacherId);
        populateClassAttributes(model);

        return "admin/add-student";
    }

    /* ===================== SAVE STUDENT (AUTO-INHERIT SUBJECTS) ===================== */
    @PostMapping("/{teacherId}/students/save")
    @ResponseBody
    @Transactional
    public Map<String, Object> saveStudentByTeacher(
            @PathVariable Long teacherId,
            @ModelAttribute Student student,
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) List<String> subjects
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new RuntimeException("Teacher not found"));

        student.setId(null);
        if ((student.getStudentId() == null || student.getStudentId().isBlank()) && idGeneratorService != null) {
            student.setStudentId(idGeneratorService.generateStudentId());
        }
        student.setTeacher(teacher);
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
                "message", student.getFirstName() + " added successfully (Initial password: " + saved.getStudentId() + ")",
                "next", "/teacher/dashboard/" + teacherId
        );
    }

    @GetMapping("/{teacherId}/students/list")
    public String studentList(@PathVariable Long teacherId, Model model) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        List<Student> students = resolveStudentsForTeacher(teacherId);
        Map<Long, Map<String, Long>> assignStats = resolveStudentAssignmentStats(students, true);
        model.addAttribute("students", students);
        model.addAttribute("studentAssignStats", assignStats);
        model.addAttribute("teacherId", teacherId);

        return "admin/teacher-dashboard::tbody";
    }

    /* ===================== VIEW STUDENT ===================== */
    @GetMapping("/{teacherId}/students/view/{studentId}")
    public String viewStudent(@PathVariable Long teacherId,
                              @PathVariable Long studentId,
                              @RequestParam(required = false, defaultValue = "false") boolean fragment,
                              Model model) {

        currentUserAccessService.requireTeacherAccess(teacherId);
        Student student = studentRepo.findByIdWithTeacher(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        if (!isStudentAccessibleToTeacher(student, teacherId)) {
            throw new AccessDeniedException("Unauthorized view of another teacher's student");
        }

        if (studentDossierService != null) {
            studentDossierService.populateDossierModel(student, model);
        } else {
            model.addAttribute("student", student);
        }
        model.addAttribute("viewerRole", "TEACHER");
        model.addAttribute("standalone", !fragment);
        model.addAttribute("teacherId", teacherId);
        model.addAttribute("backUrl", "/teacher/dashboard/" + teacherId);
        model.addAttribute("editUrl", "/teacher/" + teacherId + "/students/edit/" + studentId);

        return fragment ? "admin/student-details :: studentDetailsRoot" : "admin/student-details";
    }

    /* ===================== EDIT STUDENT ===================== */
    @GetMapping("/{tid}/students/edit/{sid}")
    public String editStudentByTeacher(
            @PathVariable Long tid,
            @PathVariable Long sid,
            Model model
    ) {
        currentUserAccessService.requireTeacherAccess(tid);
        Student student = studentRepo.findByIdWithTeacher(sid)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        if (!isStudentAccessibleToTeacher(student, tid)) {
            throw new AccessDeniedException("Unauthorized edit of another teacher's student");
        }

        model.addAttribute("student", student);
        model.addAttribute("teacherId", tid);
        populateClassAttributes(model);

        return "admin/edit-student :: editStudentForm";
    }

    /* ===================== UPDATE STUDENT ===================== */
    @PostMapping("/{teacherId}/students/update/{studentId}")
    @ResponseBody
    @Transactional
    public Map<String, Object> updateStudent(
            @PathVariable Long teacherId,
            @PathVariable Long studentId,
            @ModelAttribute Student formStudent,
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) List<String> subjects
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        Student existing = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        if (!isStudentAccessibleToTeacher(existing, teacherId)) {
            throw new AccessDeniedException("Unauthorized update of another teacher's student");
        }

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
        existing.setStatus(formStudent.getStatus());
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
                "teacherId", teacherId,
                "studentName", existing.getFirstName() + " " + existing.getLastName()
        );
    }

    /* ===================== DELETE STUDENT ===================== */
    @DeleteMapping("/{teacherId}/students/delete/{studentId}")
    @ResponseBody
    @Transactional
    public Map<String, Object> deleteStudentByTeacher(
            @PathVariable Long teacherId,
            @PathVariable Long studentId
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        Student student = studentRepo.findById(studentId)
                .orElseThrow(() -> new RuntimeException("Student not found"));

        if (!isStudentAccessibleToTeacher(student, teacherId)) {
            throw new AccessDeniedException("Unauthorized delete of another teacher's student");
        }

        String studentName = student.getFirstName() + " " + student.getLastName();
        if (backupArchiveService != null) {
            backupArchiveService.archiveAndDeleteStudent(studentId, "TEACHER#" + teacherId);
        } else {
            studentRepo.delete(student);
        }

        return Map.of(
                "status", "success",
                "studentName", studentName,
                "message", studentName + " backed up to Recycle Bin and removed."
        );
    }

    private boolean isStudentAccessibleToTeacher(Student student, Long teacherId) {
        if (currentUserAccessService.isAdmin()) return true;
        if (student == null || teacherId == null) return false;
        boolean directAssigned = student.getTeacher() != null && teacherId.equals(student.getTeacher().getId());
        boolean classAssigned = student.getSchoolClass() != null
                && student.getSchoolClass().getClassTeacher() != null
                && teacherId.equals(student.getSchoolClass().getClassTeacher().getId());
        return directAssigned || classAssigned;
    }

    private void populateClassAttributes(Model model) {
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
}
