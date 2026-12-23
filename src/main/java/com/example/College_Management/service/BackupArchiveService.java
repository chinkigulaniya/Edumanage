package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Provides soft-delete archiving before physical Student/Teacher deletion,
 * clean foreign-key detachment, one-click restore back into active tables,
 * and full institutional JSON backup export.
 */
@Service
public class BackupArchiveService {

    private final ArchivedRecordRepository archiveRepo;
    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final SubjectRepository subjectRepo;
    private final AssignmentRepository assignmentRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final AttendanceRepository attendanceRepo;
    private final LeaveRequestRepository leaveRequestRepo;
    private final NotificationRepository notificationRepo;
    private final ExpenseRepository expenseRepo;
    private final GradeRepository gradeRepo;
    private final StudentCertificateRepository certRepo;
    private final TalentPostRepository talentPostRepo;
    private final SchoolClassService schoolClassService;
    private final IdGeneratorService idGeneratorService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private AuthAccountService authAccountService;

    @Autowired(required = false)
    private StudentMarksheetRepository marksheetRepo;

    @Autowired(required = false)
    private NotificationReadRepository notificationReadRepo;

    @Autowired
    public BackupArchiveService(ArchivedRecordRepository archiveRepo,
                                StudentRepository studentRepo,
                                TeacherRepository teacherRepo,
                                @Autowired(required = false) SchoolClassRepository schoolClassRepo,
                                @Autowired(required = false) SubjectRepository subjectRepo,
                                @Autowired(required = false) AssignmentRepository assignmentRepo,
                                @Autowired(required = false) AssignmentSubmissionRepository submissionRepo,
                                @Autowired(required = false) AttendanceRepository attendanceRepo,
                                @Autowired(required = false) LeaveRequestRepository leaveRequestRepo,
                                @Autowired(required = false) NotificationRepository notificationRepo,
                                @Autowired(required = false) ExpenseRepository expenseRepo,
                                @Autowired(required = false) GradeRepository gradeRepo,
                                @Autowired(required = false) StudentCertificateRepository certRepo,
                                @Autowired(required = false) TalentPostRepository talentPostRepo,
                                @Autowired(required = false) SchoolClassService schoolClassService,
                                @Autowired(required = false) IdGeneratorService idGeneratorService) {
        this.archiveRepo = archiveRepo;
        this.studentRepo = studentRepo;
        this.teacherRepo = teacherRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.subjectRepo = subjectRepo;
        this.assignmentRepo = assignmentRepo;
        this.submissionRepo = submissionRepo;
        this.attendanceRepo = attendanceRepo;
        this.leaveRequestRepo = leaveRequestRepo;
        this.notificationRepo = notificationRepo;
        this.expenseRepo = expenseRepo;
        this.gradeRepo = gradeRepo;
        this.certRepo = certRepo;
        this.talentPostRepo = talentPostRepo;
        this.schoolClassService = schoolClassService;
        this.idGeneratorService = idGeneratorService;
        this.objectMapper = new ObjectMapper()
                .findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    /**
     * Snapshots the student, detaches/cleans every child foreign key, and deletes the student cleanly.
     */
    @Transactional
    public ArchivedRecord archiveAndDeleteStudent(Long studentId, String deletedBy) {
        Student student = studentRepo.findByIdWithTeacher(studentId)
                .orElseGet(() -> studentRepo.findById(studentId)
                        .orElseThrow(() -> new NoSuchElementException("Student not found with ID: " + studentId)));

        Map<String, Object> snap = buildStudentSnapshot(student);
        if (attendanceRepo != null) {
            snap.put("attendanceCount", attendanceRepo.countByStudent_Id(studentId));
        }
        if (certRepo != null) {
            List<StudentCertificate> certs = certRepo.findByStudent_Id(studentId);
            List<String> certNos = new ArrayList<>();
            for (StudentCertificate cert : safeList(certs)) {
                certNos.add(cert.getCertificateNumber());
                cert.setStudent(null);
                certRepo.save(cert);
            }
            snap.put("certificateNumbers", certNos);
        }
        if (marksheetRepo != null) {
            List<StudentMarksheet> sheets = marksheetRepo.findByStudent_Id(studentId);
            List<String> sheetNos = new ArrayList<>();
            for (StudentMarksheet ms : safeList(sheets)) {
                sheetNos.add(ms.getMarksheetNumber());
                ms.setStudent(null);
                marksheetRepo.save(ms);
            }
            snap.put("marksheetNumbers", sheetNos);
        }

        ArchivedRecord archive = new ArchivedRecord();
        archive.setEntityType("STUDENT");
        archive.setOriginalId(student.getId());
        archive.setCodeId(student.getStudentId());
        archive.setDisplayName(nonBlank(student.getFullName(), "Student #" + studentId));
        archive.setSubtitle(buildSubtitle(student.getClassSectionLabel(), student.getEmail()));
        archive.setSnapshotJson(toJson(snap));
        archive.setDeletedBy(nonBlank(deletedBy, "Administrator"));
        ArchivedRecord savedArchive = archiveRepo.save(archive);

        if (talentPostRepo != null) {
            for (TalentPost post : safeList(talentPostRepo.findByAuthorStudent_IdOrderByCreatedAtDesc(studentId))) {
                post.setAuthorStudent(null);
                talentPostRepo.save(post);
            }
        }
        if (leaveRequestRepo != null) leaveRequestRepo.deleteByStudent_Id(studentId);
        if (attendanceRepo != null) attendanceRepo.deleteByStudent_Id(studentId);
        if (submissionRepo != null) submissionRepo.deleteByStudent_Id(studentId);
        if (notificationRepo != null) {
            for (Notification n : safeList(notificationRepo.findByRecipientStudent_IdOrderByCreatedAtDesc(studentId))) {
                if (notificationReadRepo != null && n.getId() != null) {
                    notificationReadRepo.deleteByNotification_Id(n.getId());
                }
            }
            notificationRepo.deleteByRecipientStudent_Id(studentId);
        }
        if (expenseRepo != null) expenseRepo.deleteByStudent_Id(studentId);
        if (gradeRepo != null) gradeRepo.deleteByStudent_Id(studentId);

        studentRepo.deleteById(studentId);
        return savedArchive;
    }

    /**
     * Snapshots the teacher, clears every child foreign key, and deletes the teacher cleanly.
     */
    @Transactional
    public ArchivedRecord archiveAndDeleteTeacher(Long teacherId, String deletedBy) {
        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new NoSuchElementException("Teacher not found with ID: " + teacherId));

        Map<String, Object> snap = buildTeacherSnapshot(teacher);
        List<String> classesTaught = new ArrayList<>();
        if (schoolClassRepo != null) {
            for (SchoolClass sc : safeList(schoolClassRepo.findByClassTeacher_Id(teacherId))) {
                classesTaught.add(sc.getDisplayLabel());
                sc.setClassTeacher(null);
                schoolClassRepo.save(sc);
            }
        }
        snap.put("classesTaught", classesTaught);

        List<String> assignedStudents = new ArrayList<>();
        for (Student st : safeList(studentRepo.findByTeacherId(teacherId))) {
            assignedStudents.add(nonBlank(st.getStudentId(), String.valueOf(st.getId())));
            st.setTeacher(null);
            studentRepo.save(st);
        }
        snap.put("assignedStudentCodes", assignedStudents);

        ArchivedRecord archive = new ArchivedRecord();
        archive.setEntityType("TEACHER");
        archive.setOriginalId(teacher.getId());
        archive.setCodeId(teacher.getTeacherId());
        archive.setDisplayName(nonBlank(teacher.getFullName(), "Teacher #" + teacherId));
        archive.setSubtitle(buildSubtitle(teacher.getDepartment(), teacher.getDesignation()));
        archive.setSnapshotJson(toJson(snap));
        archive.setDeletedBy(nonBlank(deletedBy, "Administrator"));
        ArchivedRecord savedArchive = archiveRepo.save(archive);

        if (assignmentRepo != null) {
            for (Assignment a : safeList(assignmentRepo.findByTeacher_Id(teacherId))) {
                a.setTeacher(null);
                assignmentRepo.save(a);
            }
        }
        if (expenseRepo != null) {
            for (Expense e : safeList(expenseRepo.findByTeacherId(teacherId))) {
                e.setTeacher(null);
                expenseRepo.save(e);
            }
        }
        if (notificationRepo != null) {
            for (Notification n : safeList(notificationRepo.findByRecipientTeacher_IdOrderByCreatedAtDesc(teacherId))) {
                if (notificationReadRepo != null && n.getId() != null) {
                    notificationReadRepo.deleteByNotification_Id(n.getId());
                }
            }
            notificationRepo.deleteByRecipientTeacher_Id(teacherId);
        }
        if (leaveRequestRepo != null) {
            for (LeaveRequest lr : safeList(leaveRequestRepo.findByClassTeacher_Id(teacherId))) {
                lr.setClassTeacher(null);
                leaveRequestRepo.save(lr);
            }
        }
        if (teacher.getStudents() != null) {
            teacher.getStudents().clear();
        }

        teacherRepo.delete(teacher);
        return savedArchive;
    }

    /**
     * Reconstructs an archived Student or Teacher record back into the active database.
     */
    @Transactional
    public Map<String, Object> restoreArchive(Long archiveId) {
        ArchivedRecord archive = archiveRepo.findById(archiveId)
                .orElseThrow(() -> new NoSuchElementException("Archive record not found with ID: " + archiveId));
        if (archive.isRestored()) {
            throw new IllegalStateException("This record has already been restored.");
        }

        Map<String, Object> snap = fromJson(archive.getSnapshotJson());
        String type = archive.getEntityType() != null ? archive.getEntityType().toUpperCase(Locale.ROOT) : "";

        Map<String, Object> result;
        if ("STUDENT".equals(type)) {
            Student restored = restoreStudentFromSnapshot(snap);
            result = Map.of(
                    "status", "success",
                    "entityType", "STUDENT",
                    "restoredId", restored.getId(),
                    "restoredCode", restored.getStudentId(),
                    "message", restored.getFullName() + " restored as " + restored.getStudentId()
            );
        } else if ("TEACHER".equals(type)) {
            Teacher restored = restoreTeacherFromSnapshot(snap);
            result = Map.of(
                    "status", "success",
                    "entityType", "TEACHER",
                    "restoredId", restored.getId(),
                    "restoredCode", restored.getTeacherId(),
                    "message", restored.getFullName() + " restored as " + restored.getTeacherId()
            );
        } else {
            throw new IllegalArgumentException("Unsupported archive type: " + archive.getEntityType());
        }

        archive.setRestored(true);
        archive.setRestoredAt(LocalDateTime.now());
        archiveRepo.save(archive);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listArchives(String entityType) {
        List<ArchivedRecord> list = (entityType != null && !entityType.isBlank() && !"ALL".equalsIgnoreCase(entityType))
                ? archiveRepo.findByEntityTypeOrderByDeletedAtDesc(entityType.trim().toUpperCase(Locale.ROOT))
                : archiveRepo.findAllByOrderByDeletedAtDesc();
        List<Map<String, Object>> out = new ArrayList<>();
        for (ArchivedRecord r : safeList(list)) {
            out.add(toArchiveDto(r, false));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getArchiveDetail(Long id) {
        ArchivedRecord r = archiveRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Archive record not found with ID: " + id));
        return toArchiveDto(r, true);
    }

    @Transactional
    public void purgeArchive(Long id) {
        if (!archiveRepo.existsById(id)) {
            throw new NoSuchElementException("Archive record not found with ID: " + id);
        }
        archiveRepo.deleteById(id);
    }

    @Transactional(readOnly = true)
    public String exportFullSchoolBackupJson() {
        List<Map<String, Object>> studentMaps = new ArrayList<>();
        for (Student s : safeList(studentRepo.findAllWithTeacher())) {
            studentMaps.add(buildStudentSnapshot(s));
        }

        List<Map<String, Object>> teacherMaps = new ArrayList<>();
        for (Teacher t : safeList(teacherRepo.findAll())) {
            teacherMaps.add(buildTeacherSnapshot(t));
        }

        List<Map<String, Object>> classMaps = new ArrayList<>();
        if (schoolClassRepo != null) {
            for (SchoolClass sc : safeList(schoolClassRepo.findAllWithRelations())) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", sc.getId());
                m.put("className", sc.getClassName());
                m.put("section", sc.getSection());
                m.put("classCode", sc.getClassCode());
                m.put("active", sc.isActive());
                m.put("classTeacherCode", sc.getClassTeacher() != null ? sc.getClassTeacher().getTeacherId() : null);
                List<String> subNames = new ArrayList<>();
                if (sc.getSubjects() != null) {
                    sc.getSubjects().forEach(sub -> subNames.add(sub.getSubjectName()));
                }
                m.put("subjects", subNames);
                classMaps.add(m);
            }
        }

        List<Map<String, Object>> subjectMaps = new ArrayList<>();
        if (subjectRepo != null) {
            for (Subject sub : safeList(subjectRepo.findAll())) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", sub.getId());
                m.put("subjectCode", sub.getSubjectCode());
                m.put("subjectName", sub.getSubjectName());
                m.put("active", sub.isActive());
                subjectMaps.add(m);
            }
        }

        List<Map<String, Object>> certMaps = new ArrayList<>();
        if (certRepo != null) {
            for (StudentCertificate c : safeList(certRepo.findAllByOrderByCreatedAtDesc())) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("certificateNumber", c.getCertificateNumber());
                m.put("certificateType", c.getCertificateType() != null ? c.getCertificateType().name() : null);
                m.put("studentCode", c.getStudentCode());
                m.put("studentName", c.getStudentName());
                m.put("classSection", c.getClassSection());
                m.put("issueDate", c.getIssueDate());
                certMaps.add(m);
            }
        }

        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("platform", "EduManage Institutional ERP");
        bundle.put("exportedAt", LocalDateTime.now().toString());
        bundle.put("summary", Map.of(
                "students", studentMaps.size(),
                "teachers", teacherMaps.size(),
                "classes", classMaps.size(),
                "subjects", subjectMaps.size(),
                "certificates", certMaps.size(),
                "recycleBinCount", archiveRepo.countByRestoredFalse()
        ));
        bundle.put("students", studentMaps);
        bundle.put("teachers", teacherMaps);
        bundle.put("classes", classMaps);
        bundle.put("subjects", subjectMaps);
        bundle.put("certificates", certMaps);
        bundle.put("archives", listArchives("ALL"));
        return toJson(bundle);
    }

    private Student restoreStudentFromSnapshot(Map<String, Object> snap) {
        String email = str(snap.get("email"));
        if (!email.isEmpty() && studentRepo.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("Cannot restore: another active student already uses email " + email);
        }

        String requestedCode = str(snap.get("studentId"));
        String finalCode = (!requestedCode.isEmpty() && studentRepo.findByStudentIdIgnoreCase(requestedCode).isEmpty())
                ? requestedCode
                : generateUniqueStudentCode();

        Student s = new Student();
        s.setStudentId(finalCode);
        s.setFirstName(nonBlank(str(snap.get("firstName")), "Restored"));
        s.setLastName(nonBlank(str(snap.get("lastName")), "Student"));
        s.setGender(emptyToNull(str(snap.get("gender"))));
        s.setFatherName(emptyToNull(str(snap.get("fatherName"))));
        s.setMotherName(emptyToNull(str(snap.get("motherName"))));
        s.setDateOfBirth(parseLocalDate(snap.get("dateOfBirth")));
        s.setEmail(emptyToNull(email));
        s.setPhone(emptyToNull(str(snap.get("phone"))));
        s.setClassName(emptyToNull(str(snap.get("className"))));
        s.setSection(emptyToNull(str(snap.get("section"))));
        s.setAdmissionDate(parseLocalDate(snap.get("admissionDate")));
        s.setAttendancePercentage(parseInt(snap.get("attendancePercentage"), 0));
        s.setTotalAssignment(parseInt(snap.get("totalAssignment"), 0));
        s.setPendingAssignments(parseInt(snap.get("pendingAssignments"), 0));
        s.setSubmitAssignment(parseInt(snap.get("submitAssignment"), 0));
        s.setTotalExpenses(parseInt(snap.get("totalExpenses"), 0));
        s.setPendingPay(parseInt(snap.get("pendingPay"), 0));
        s.setPayed(parseInt(snap.get("payed"), 0));
        s.setPerformanceGrade(emptyToNull(str(snap.get("performanceGrade"))));
        s.setAddress(emptyToNull(str(snap.get("address"))));
        s.setPhotoUrl(emptyToNull(str(snap.get("photoUrl"))));
        s.setStatus(Status.ACTIVE);
        s.setRole(Role.STUDENT);

        Object subjectsRaw = snap.get("subjects");
        if (subjectsRaw instanceof List<?> list) {
            List<String> restoredSubjects = new ArrayList<>();
            for (Object o : list) {
                if (o != null && !o.toString().isBlank()) restoredSubjects.add(o.toString());
            }
            s.setSubjects(restoredSubjects);
        }

        Long classId = parseLong(snap.get("schoolClassId"));
        if (classId != null && schoolClassRepo != null) {
            schoolClassRepo.findById(classId).ifPresent(s::setSchoolClass);
        }
        Long mentorId = parseLong(snap.get("mentorTeacherId"));
        if (mentorId != null) {
            teacherRepo.findById(mentorId).ifPresent(s::setTeacher);
        }

        if (schoolClassService != null) {
            schoolClassService.syncStudentFromSchoolClass(s);
        }
        if (authAccountService != null) {
            authAccountService.initializeStudentPassword(s);
        }
        return studentRepo.save(s);
    }

    private Teacher restoreTeacherFromSnapshot(Map<String, Object> snap) {
        String email = str(snap.get("email"));
        if (!email.isEmpty() && teacherRepo.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("Cannot restore: another active teacher already uses email " + email);
        }

        String requestedCode = str(snap.get("teacherId"));
        String finalCode = (!requestedCode.isEmpty() && teacherRepo.findByTeacherIdIgnoreCase(requestedCode).isEmpty())
                ? requestedCode
                : generateUniqueTeacherCode();

        Teacher t = new Teacher();
        t.setTeacherId(finalCode);
        t.setFirstName(nonBlank(str(snap.get("firstName")), "Restored"));
        t.setLastName(nonBlank(str(snap.get("lastName")), "Faculty"));
        t.setGender(emptyToNull(str(snap.get("gender"))));
        t.setDateOfBirth(parseLocalDate(snap.get("dateOfBirth")));
        t.setEmail(emptyToNull(email));
        t.setPhone(emptyToNull(str(snap.get("phone"))));
        t.setDepartment(emptyToNull(str(snap.get("department"))));
        t.setDesignation(emptyToNull(str(snap.get("designation"))));
        t.setQualification(emptyToNull(str(snap.get("qualification"))));
        t.setExperience(parseInt(snap.get("experience"), 0));
        t.setAddress(emptyToNull(str(snap.get("address"))));
        t.setJoiningDate(parseLocalDate(snap.get("joiningDate")));
        t.setPhotoUrl(emptyToNull(str(snap.get("photoUrl"))));
        t.setStatus(Status.ACTIVE);
        t.setRole(Role.TEACHER);
        t.setCanBroadcastToAllStudents(parseBool(snap.get("canBroadcastToAllStudents"), false));
        t.setCanBroadcastToAllTeachers(parseBool(snap.get("canBroadcastToAllTeachers"), false));
        t.setCanMarkAttendance(parseBool(snap.get("canMarkAttendance"), true));
        t.setCanGradeAssignments(parseBool(snap.get("canGradeAssignments"), true));
        t.setCanPostNotices(parseBool(snap.get("canPostNotices"), true));
        t.setCanManageCourseStudents(parseBool(snap.get("canManageCourseStudents"), true));
        if (authAccountService != null) {
            authAccountService.initializeTeacherPassword(t);
        }
        return teacherRepo.save(t);
    }

    private String generateUniqueStudentCode() {
        if (idGeneratorService != null) {
            return idGeneratorService.generateStudentId();
        }
        return "STU" + (System.currentTimeMillis() % 100000);
    }

    private String generateUniqueTeacherCode() {
        if (idGeneratorService != null) {
            return idGeneratorService.generateTeacherId();
        }
        return "TEAC" + (System.currentTimeMillis() % 100000);
    }

    private Map<String, Object> buildStudentSnapshot(Student s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("originalId", s.getId());
        m.put("studentId", s.getStudentId());
        m.put("firstName", s.getFirstName());
        m.put("lastName", s.getLastName());
        m.put("gender", s.getGender());
        m.put("fatherName", s.getFatherName());
        m.put("motherName", s.getMotherName());
        m.put("dateOfBirth", s.getDateOfBirth());
        m.put("email", s.getEmail());
        m.put("phone", s.getPhone());
        m.put("className", s.getClassName());
        m.put("section", s.getSection());
        m.put("schoolClassId", s.getSchoolClass() != null ? s.getSchoolClass().getId() : null);
        m.put("schoolClassLabel", s.getClassSectionLabel());
        m.put("admissionDate", s.getAdmissionDate());
        m.put("subjects", s.getSubjects() != null ? new ArrayList<>(s.getSubjects()) : List.of());
        m.put("attendancePercentage", s.getAttendancePercentage());
        m.put("totalAssignment", s.getTotalAssignment());
        m.put("pendingAssignments", s.getPendingAssignments());
        m.put("submitAssignment", s.getSubmitAssignment());
        m.put("totalExpenses", s.getTotalExpenses());
        m.put("pendingPay", s.getPendingPay());
        m.put("payed", s.getPayed());
        m.put("performanceGrade", s.getPerformanceGrade());
        m.put("address", s.getAddress());
        m.put("photoUrl", s.getPhotoUrl());
        m.put("status", s.getStatus() != null ? s.getStatus().name() : "ACTIVE");
        m.put("mentorTeacherId", s.getTeacher() != null ? s.getTeacher().getId() : null);
        m.put("mentorTeacherCode", s.getTeacher() != null ? s.getTeacher().getTeacherId() : null);
        return m;
    }

    private Map<String, Object> buildTeacherSnapshot(Teacher t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("originalId", t.getId());
        m.put("teacherId", t.getTeacherId());
        m.put("firstName", t.getFirstName());
        m.put("lastName", t.getLastName());
        m.put("gender", t.getGender());
        m.put("dateOfBirth", t.getDateOfBirth());
        m.put("email", t.getEmail());
        m.put("phone", t.getPhone());
        m.put("department", t.getDepartment());
        m.put("designation", t.getDesignation());
        m.put("qualification", t.getQualification());
        m.put("experience", t.getExperience());
        m.put("address", t.getAddress());
        m.put("joiningDate", t.getJoiningDate());
        m.put("photoUrl", t.getPhotoUrl());
        m.put("status", t.getStatus() != null ? t.getStatus().name() : "ACTIVE");
        m.put("canBroadcastToAllStudents", t.isCanBroadcastToAllStudents());
        m.put("canBroadcastToAllTeachers", t.isCanBroadcastToAllTeachers());
        m.put("canMarkAttendance", t.isCanMarkAttendance());
        m.put("canGradeAssignments", t.isCanGradeAssignments());
        m.put("canPostNotices", t.isCanPostNotices());
        m.put("canManageCourseStudents", t.isCanManageCourseStudents());
        return m;
    }

    private Map<String, Object> toArchiveDto(ArchivedRecord r, boolean includeSnapshot) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("entityType", r.getEntityType());
        m.put("originalId", r.getOriginalId());
        m.put("codeId", r.getCodeId());
        m.put("displayName", r.getDisplayName());
        m.put("subtitle", r.getSubtitle());
        m.put("deletedBy", r.getDeletedBy());
        m.put("deletedAt", r.getDeletedAt() != null ? r.getDeletedAt().toString() : "");
        m.put("restored", r.isRestored());
        m.put("restoredAt", r.getRestoredAt() != null ? r.getRestoredAt().toString() : "");
        if (includeSnapshot) {
            m.put("snapshotJson", r.getSnapshotJson());
        }
        return m;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize backup JSON", ex);
        }
    }

    private Map<String, Object> fromJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            throw new IllegalStateException("Archived snapshot JSON is unreadable", ex);
        }
    }

    private static String buildSubtitle(String a, String b) {
        String s1 = nonBlank(a, "");
        String s2 = nonBlank(b, "");
        if (!s1.isEmpty() && !s2.isEmpty()) return s1 + " · " + s2;
        return !s1.isEmpty() ? s1 : s2;
    }

    private static LocalDate parseLocalDate(Object raw) {
        String s = str(raw);
        if (s.isEmpty()) return null;
        try {
            return LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s);
        } catch (Exception ex) {
            return null;
        }
    }

    private static Long parseLong(Object raw) {
        try {
            return raw == null ? null : Long.parseLong(raw.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer parseInt(Object raw, int fallback) {
        try {
            return raw == null ? fallback : Integer.parseInt(raw.toString().trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static boolean parseBool(Object raw, boolean fallback) {
        return raw == null ? fallback : Boolean.parseBoolean(raw.toString());
    }

    private static String str(Object raw) {
        return raw == null ? "" : raw.toString().trim();
    }

    private static String emptyToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    private static String nonBlank(String val, String fallback) {
        return (val != null && !val.trim().isEmpty()) ? val.trim() : fallback;
    }

    private static <T> List<T> safeList(List<T> input) {
        return input == null ? Collections.emptyList() : input;
    }
}
