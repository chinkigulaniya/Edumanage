package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class SchoolClassService {

    private static final List<String> STANDARD_CLASSES = List.of(
            "Nursery", "LKG", "UKG",
            "1st", "2nd", "3rd", "4th", "5th", "6th",
            "7th", "8th", "9th", "10th", "11th", "12th",
            "Test Class"
    );

    private static final List<String> STANDARD_SECTIONS = List.of("A", "B", "C", "D");

    private final SchoolClassRepository schoolClassRepo;
    private final SubjectRepository subjectRepo;
    private final TeacherRepository teacherRepo;
    private final StudentRepository studentRepo;
    private final AttendanceRepository attendanceRepo;
    private final AssignmentRepository assignmentRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final CurrentUserAccessService accessService;
    @Autowired(required = false)
    private LeaveRequestRepository leaveRequestRepo;

    @Autowired
    public SchoolClassService(SchoolClassRepository schoolClassRepo,
                              SubjectRepository subjectRepo,
                              TeacherRepository teacherRepo,
                              StudentRepository studentRepo,
                              AttendanceRepository attendanceRepo,
                              AssignmentRepository assignmentRepo,
                              AssignmentSubmissionRepository submissionRepo,
                              CurrentUserAccessService accessService,
                              @Autowired(required = false) LeaveRequestRepository leaveRequestRepo) {
        this.schoolClassRepo = schoolClassRepo;
        this.subjectRepo = subjectRepo;
        this.teacherRepo = teacherRepo;
        this.studentRepo = studentRepo;
        this.attendanceRepo = attendanceRepo;
        this.assignmentRepo = assignmentRepo;
        this.submissionRepo = submissionRepo;
        this.accessService = accessService;
        this.leaveRequestRepo = leaveRequestRepo;
    }

    public SchoolClassService(SchoolClassRepository schoolClassRepo,
                              SubjectRepository subjectRepo,
                              TeacherRepository teacherRepo,
                              StudentRepository studentRepo,
                              AttendanceRepository attendanceRepo,
                              AssignmentRepository assignmentRepo,
                              AssignmentSubmissionRepository submissionRepo,
                              CurrentUserAccessService accessService) {
        this(schoolClassRepo, subjectRepo, teacherRepo, studentRepo, attendanceRepo, assignmentRepo, submissionRepo, accessService, null);
    }

    public List<String> getStandardClassOptions() {
        LinkedHashSet<String> set = new LinkedHashSet<>(STANDARD_CLASSES);
        for (SchoolClass sc : schoolClassRepo.findAllWithRelations()) {
            if (sc.getClassName() != null && !sc.getClassName().isBlank()) {
                set.add(sc.getClassName().trim());
            }
        }
        return new ArrayList<>(set);
    }

    public List<String> getStandardSectionOptions() {
        LinkedHashSet<String> set = new LinkedHashSet<>(STANDARD_SECTIONS);
        for (SchoolClass sc : schoolClassRepo.findAllWithRelations()) {
            if (sc.getSection() != null && !sc.getSection().isBlank()) {
                set.add(sc.getSection().trim().toUpperCase());
            }
        }
        return new ArrayList<>(set);
    }

    /* ================= SUBJECT MASTER (STANDALONE) ================= */

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAllSubjects() {
        return subjectRepo.findAllByOrderBySubjectNameAsc().stream()
                .map(this::toSubjectMap)
                .toList();
    }

    @Transactional
    public Map<String, Object> saveSubject(Long id, String subjectCode, String subjectName, String description, Boolean active) {
        accessService.requireAdmin();
        if (subjectName == null || subjectName.isBlank()) {
            throw new IllegalArgumentException("Subject name is required");
        }
        String cleanName = subjectName.trim();
        Optional<Subject> byName = subjectRepo.findBySubjectNameIgnoreCase(cleanName);
        if (byName.isPresent() && (id == null || !byName.get().getId().equals(id))) {
            throw new IllegalArgumentException("Subject already exists: " + cleanName);
        }

        String normalizedCode = (subjectCode != null && !subjectCode.isBlank())
                ? subjectCode.trim().toUpperCase()
                : generateSubjectCode(cleanName);

        Optional<Subject> byCode = subjectRepo.findBySubjectCodeIgnoreCase(normalizedCode);
        if (byCode.isPresent() && (id == null || !byCode.get().getId().equals(id))) {
            throw new IllegalArgumentException("Subject code already exists: " + normalizedCode);
        }

        Subject subject = (id != null)
                ? subjectRepo.findById(id).orElseThrow(() -> new NoSuchElementException("Subject not found"))
                : new Subject();

        subject.setSubjectCode(normalizedCode);
        subject.setSubjectName(cleanName);
        subject.setDescription(description != null ? description.trim() : null);
        subject.setActive(active == null || active);

        Subject saved = subjectRepo.save(subject);

        // Refresh student inherited subject strings for classes linked to this subject
        for (SchoolClass sc : schoolClassRepo.findBySubjects_Id(saved.getId())) {
            syncStudentsInSchoolClass(sc);
        }

        return toSubjectMap(saved);
    }

    @Transactional
    public void deleteSubject(Long id) {
        accessService.requireAdmin();
        Subject subject = subjectRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Subject not found"));
        List<SchoolClass> affected = schoolClassRepo.findBySubjects_Id(id);
        for (SchoolClass sc : affected) {
            sc.getSubjects().removeIf(s -> s.getId().equals(id));
            schoolClassRepo.save(sc);
            syncStudentsInSchoolClass(sc);
        }
        subjectRepo.delete(subject);
    }

    /* ================= SCHOOL CLASS & SECTION MANAGEMENT ================= */

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAllSchoolClasses() {
        List<SchoolClass> classes = schoolClassRepo.findAllWithRelations();
        List<Map<String, Object>> out = new ArrayList<>();
        for (SchoolClass sc : classes) {
            long studentCount = countStudentsInClass(sc);
            out.add(toSchoolClassMap(sc, studentCount));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listClassesForTeacherOrAdmin(Long requestedTeacherId) {
        if (accessService.isAdmin() && requestedTeacherId == null) {
            return listAllSchoolClasses();
        }
        Long tid = accessService.isAdmin() ? requestedTeacherId : accessService.currentTeacherId();
        accessService.requireTeacherAccess(tid);
        List<SchoolClass> classes = schoolClassRepo.findByClassTeacherIdWithRelations(tid);
        List<Map<String, Object>> out = new ArrayList<>();
        for (SchoolClass sc : classes) {
            out.add(toSchoolClassMap(sc, countStudentsInClass(sc)));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> lookupClassAndSubjects(String className, String section) {
        if (className == null || className.isBlank()) {
            return Map.of("found", false, "subjects", List.of());
        }
        String cn = className.trim();
        String sec = (section == null || section.isBlank()) ? "A" : section.trim().toUpperCase();
        Optional<SchoolClass> opt = schoolClassRepo.findByClassNameAndSectionIgnoreCase(cn, sec);
        if (opt.isEmpty()) {
            return Map.of("found", false, "className", cn, "section", sec, "subjects", List.of());
        }
        SchoolClass sc = opt.get();
        List<Map<String, Object>> subjectList = sc.getSubjects().stream().map(this::toSubjectMap).toList();
        Map<String, Object> res = new HashMap<>();
        res.put("found", true);
        res.put("schoolClassId", sc.getId());
        res.put("className", sc.getClassName());
        res.put("section", sc.getSection());
        res.put("displayLabel", sc.getDisplayLabel());
        res.put("teacherId", sc.getClassTeacher() != null ? sc.getClassTeacher().getId() : null);
        res.put("teacherName", sc.getClassTeacher() != null ? sc.getClassTeacher().getFullName() : "Unassigned");
        res.put("subjects", subjectList);
        return res;
    }

    @Transactional
    public Map<String, Object> saveSchoolClass(Long id,
                                               String className,
                                               String section,
                                               String description,
                                               Long teacherId,
                                               List<Long> subjectIds,
                                               Boolean active) {
        boolean isAdmin = accessService.isAdmin();
        if (!isAdmin) {
            Long currentTid = accessService.currentTeacherId();
            accessService.requireCanManageCourseStudents(currentTid);
            if (teacherId == null) {
                teacherId = currentTid;
            }
        }

        if (className == null || className.isBlank()) {
            throw new IllegalArgumentException("Class name is required");
        }
        if (section == null || section.isBlank()) {
            throw new IllegalArgumentException("Section is required");
        }

        String cleanClass = className.trim();
        String cleanSection = section.trim().toUpperCase();

        Optional<SchoolClass> duplicate = schoolClassRepo.findByClassNameAndSectionIgnoreCase(cleanClass, cleanSection);
        if (duplicate.isPresent() && (id == null || !duplicate.get().getId().equals(id))) {
            throw new IllegalArgumentException("Class already exists: " + cleanClass + " - Section " + cleanSection);
        }

        SchoolClass sc;
        if (id != null) {
            sc = schoolClassRepo.findByIdWithRelations(id)
                    .orElseThrow(() -> new NoSuchElementException("Class not found"));
            if (!isAdmin) {
                Long currentTid = accessService.currentTeacherId();
                if (sc.getClassTeacher() != null && !sc.getClassTeacher().getId().equals(currentTid)) {
                    throw new AccessDeniedException("Powered teachers can edit only their assigned classes");
                }
            }
        } else {
            sc = new SchoolClass();
        }

        sc.setClassName(cleanClass);
        sc.setSection(cleanSection);
        sc.setClassCode((cleanClass + "-" + cleanSection).toUpperCase().replaceAll("\\s+", "-"));
        sc.setDescription(description != null ? description.trim() : null);
        sc.setActive(active == null || active);

        if (teacherId != null) {
            Teacher teacher = teacherRepo.findById(teacherId)
                    .orElseThrow(() -> new NoSuchElementException("Teacher not found"));
            sc.setClassTeacher(teacher);
        } else {
            sc.setClassTeacher(null);
        }

        if (subjectIds != null) {
            Set<Subject> mapped = new LinkedHashSet<>(subjectRepo.findAllById(subjectIds));
            sc.setSubjects(mapped);
        } else if (sc.getSubjects() == null) {
            sc.setSubjects(new LinkedHashSet<>());
        }

        SchoolClass saved = schoolClassRepo.save(sc);
        syncStudentsInSchoolClass(saved);

        return toSchoolClassMap(saved, countStudentsInClass(saved));
    }

    @Transactional
    public void deleteSchoolClass(Long id) {
        accessService.requireAdmin();
        SchoolClass sc = schoolClassRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Class not found"));

        for (Student s : studentRepo.findBySchoolClass_Id(id)) {
            s.setSchoolClass(null);
            studentRepo.save(s);
        }
        if (leaveRequestRepo != null) {
            for (LeaveRequest lr : leaveRequestRepo.findBySchoolClass_Id(id)) {
                lr.setSchoolClass(null);
                leaveRequestRepo.save(lr);
            }
        }
        attendanceRepo.deleteBySchoolClass_Id(id);
        for (Assignment a : assignmentRepo.findBySchoolClass_Id(id)) {
            List<AssignmentSubmission> subs = submissionRepo.findByAssignmentId(a.getId());
            if (!subs.isEmpty()) submissionRepo.deleteAll(subs);
            assignmentRepo.delete(a);
        }
        schoolClassRepo.delete(sc);
    }

    /* ================= STUDENT ROSTER & AUTO-SUBJECT INHERITANCE ================= */

    @Transactional
    public void syncStudentFromSchoolClass(Student student) {
        if (student == null) return;
        String cn = student.getClassName() != null ? student.getClassName().trim() : "";
        String sec = student.getSection() != null && !student.getSection().isBlank()
                ? student.getSection().trim().toUpperCase()
                : "A";
        student.setClassName(cn.isEmpty() ? null : cn);
        student.setSection(cn.isEmpty() ? null : sec);

        SchoolClass matched = null;
        if (student.getSchoolClass() != null && student.getSchoolClass().getId() != null) {
            matched = schoolClassRepo.findByIdWithRelations(student.getSchoolClass().getId()).orElse(null);
            if (matched != null) {
                student.setClassName(matched.getClassName());
                student.setSection(matched.getSection());
            }
        }
        if (matched == null && !cn.isEmpty()) {
            matched = schoolClassRepo.findByClassNameAndSectionIgnoreCase(cn, sec).orElse(null);
        }

        student.setSchoolClass(matched);
        if (matched != null) {
            if (matched.getClassTeacher() != null) {
                if (student.getTeacher() == null || accessService.isAdmin()) {
                    student.setTeacher(matched.getClassTeacher());
                }
            }
            List<String> inherited = matched.getSubjects().stream()
                    .map(Subject::getSubjectName)
                    .filter(Objects::nonNull)
                    .toList();
            student.setSubjects(new ArrayList<>(inherited));
        }
    }

    @Transactional
    public void syncStudentsInSchoolClass(SchoolClass sc) {
        if (sc == null || sc.getClassName() == null || sc.getSection() == null) return;
        List<String> inheritedSubjects = sc.getSubjects().stream()
                .map(Subject::getSubjectName)
                .filter(Objects::nonNull)
                .toList();

        Set<Student> students = new LinkedHashSet<>();
        students.addAll(studentRepo.findBySchoolClass_Id(sc.getId()));
        students.addAll(studentRepo.findByClassNameAndSectionIgnoreCase(sc.getClassName(), sc.getSection()));

        for (Student st : students) {
            st.setSchoolClass(sc);
            st.setClassName(sc.getClassName());
            st.setSection(sc.getSection());
            if (sc.getClassTeacher() != null && st.getTeacher() == null) {
                st.setTeacher(sc.getClassTeacher());
            }
            st.setSubjects(new ArrayList<>(inheritedSubjects));
            studentRepo.save(st);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getClassRoster(Long schoolClassId) {
        SchoolClass sc = schoolClassRepo.findByIdWithRelations(schoolClassId)
                .orElseThrow(() -> new NoSuchElementException("Class not found"));
        assertCanManageClass(sc);

        Set<Long> enrolledIds = new LinkedHashSet<>();
        List<Map<String, Object>> enrolledStudents = new ArrayList<>();
        for (Student s : resolveStudentsOfClass(sc)) {
            enrolledIds.add(s.getId());
            enrolledStudents.add(toStudentSummary(s));
        }

        List<Map<String, Object>> availableStudents = studentRepo.findAll().stream()
                .filter(s -> !enrolledIds.contains(s.getId()))
                .sorted(Comparator.comparing(Student::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toStudentSummary)
                .toList();

        Map<String, Object> res = new HashMap<>();
        res.put("schoolClass", toSchoolClassMap(sc, enrolledStudents.size()));
        res.put("enrolledStudents", enrolledStudents);
        res.put("availableStudents", availableStudents);
        res.put("enrolledIds", enrolledIds);
        return res;
    }

    @Transactional
    public Map<String, Object> saveClassRoster(Long schoolClassId, List<Long> studentIds) {
        SchoolClass sc = schoolClassRepo.findByIdWithRelations(schoolClassId)
                .orElseThrow(() -> new NoSuchElementException("Class not found"));
        assertCanManageClass(sc);

        Set<Long> targetIds = studentIds != null ? new LinkedHashSet<>(studentIds) : Collections.emptySet();
        for (Student existing : resolveStudentsOfClass(sc)) {
            if (!targetIds.contains(existing.getId())) {
                existing.setSchoolClass(null);
                studentRepo.save(existing);
            }
        }

        List<String> inheritedSubjects = sc.getSubjects().stream()
                .map(Subject::getSubjectName)
                .filter(Objects::nonNull)
                .toList();

        if (!targetIds.isEmpty()) {
            for (Student s : studentRepo.findAllById(targetIds)) {
                s.setSchoolClass(sc);
                s.setClassName(sc.getClassName());
                s.setSection(sc.getSection());
                if (sc.getClassTeacher() != null) {
                    s.setTeacher(sc.getClassTeacher());
                }
                s.setSubjects(new ArrayList<>(inheritedSubjects));
                studentRepo.save(s);
            }
        }

        long count = countStudentsInClass(sc);
        return Map.of(
                "status", "success",
                "schoolClassId", schoolClassId,
                "enrolledCount", count,
                "message", "Class students updated (" + count + " students in " + sc.getDisplayLabel() + ")"
        );
    }

    @Transactional(readOnly = true)
    public List<Student> resolveStudentsOfClass(SchoolClass sc) {
        if (sc == null) return List.of();
        Map<Long, Student> byId = new LinkedHashMap<>();
        for (Student s : studentRepo.findBySchoolClass_Id(sc.getId())) {
            byId.put(s.getId(), s);
        }
        if (sc.getClassName() != null && sc.getSection() != null) {
            for (Student s : studentRepo.findByClassNameAndSectionIgnoreCase(sc.getClassName(), sc.getSection())) {
                byId.put(s.getId(), s);
            }
        }
        return byId.values().stream()
                .sorted(Comparator.comparing(Student::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private long countStudentsInClass(SchoolClass sc) {
        return resolveStudentsOfClass(sc).size();
    }

    private void assertCanManageClass(SchoolClass sc) {
        if (accessService.isAdmin()) return;
        Long currentTid = accessService.currentTeacherId();
        accessService.requireCanManageCourseStudents(currentTid);
        if (sc.getClassTeacher() == null || !sc.getClassTeacher().getId().equals(currentTid)) {
            throw new AccessDeniedException("Teachers may manage students only in their assigned classes");
        }
    }

    private String generateSubjectCode(String name) {
        String prefix = name.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        if (prefix.length() > 6) prefix = prefix.substring(0, 6);
        if (prefix.isBlank()) prefix = "SUB";
        return prefix + (100 + new Random().nextInt(900));
    }

    private Map<String, Object> toSchoolClassMap(SchoolClass sc, long studentCount) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", sc.getId());
        m.put("className", sc.getClassName());
        m.put("section", sc.getSection());
        m.put("classCode", sc.getClassCode() != null ? sc.getClassCode() : "");
        m.put("displayLabel", sc.getDisplayLabel());
        m.put("description", sc.getDescription() != null ? sc.getDescription() : "");
        m.put("active", sc.isActive());
        m.put("teacherId", sc.getClassTeacher() != null ? sc.getClassTeacher().getId() : null);
        m.put("teacherUniqueId", sc.getClassTeacher() != null ? sc.getClassTeacher().getTeacherId() : "");
        m.put("teacherName", sc.getClassTeacher() != null ? sc.getClassTeacher().getFullName() : "Unassigned");
        List<Long> subjectIds = sc.getSubjects().stream().map(Subject::getId).toList();
        List<String> subjectNames = sc.getSubjects().stream().map(Subject::getSubjectName).toList();
        m.put("subjectIds", subjectIds);
        m.put("subjectNames", subjectNames);
        m.put("subjectCount", subjectIds.size());
        m.put("enrolledCount", studentCount);
        m.put("studentCount", studentCount);
        return m;
    }

    private Map<String, Object> toSubjectMap(Subject s) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", s.getId());
        m.put("subjectCode", s.getSubjectCode() != null ? s.getSubjectCode() : "");
        m.put("subjectName", s.getSubjectName() != null ? s.getSubjectName() : "");
        m.put("description", s.getDescription() != null ? s.getDescription() : "");
        m.put("active", s.isActive());
        return m;
    }

    private Map<String, Object> toStudentSummary(Student s) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", s.getId());
        m.put("studentId", s.getStudentId());
        m.put("studentUniqueId", s.getStudentId());
        m.put("fullName", s.getFullName());
        m.put("className", s.getClassName() != null ? s.getClassName() : "");
        m.put("section", s.getSection() != null ? s.getSection() : "");
        m.put("photoUrl", s.getPhotoUrl() != null ? s.getPhotoUrl() : "");
        return m;
    }
}
