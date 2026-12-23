package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Year;
import java.util.*;

/**
 * Computes subject-wise marksheet prefill from class subjects, graded submissions,
 * and legacy grades, and persists official Admin/Teacher-generated marksheets.
 */
@Service
public class MarksheetService {

    private final StudentMarksheetRepository marksheetRepo;
    private final StudentRepository studentRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final GradeRepository gradeRepo;
    private final CurrentUserAccessService accessService;
    private final InstitutionProfileService institutionProfileService;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Autowired
    public MarksheetService(StudentMarksheetRepository marksheetRepo,
                            StudentRepository studentRepo,
                            @Autowired(required = false) SchoolClassRepository schoolClassRepo,
                            @Autowired(required = false) AssignmentSubmissionRepository submissionRepo,
                            @Autowired(required = false) GradeRepository gradeRepo,
                            CurrentUserAccessService accessService,
                            @Autowired(required = false) InstitutionProfileService institutionProfileService) {
        this.marksheetRepo = marksheetRepo;
        this.studentRepo = studentRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.submissionRepo = submissionRepo;
        this.gradeRepo = gradeRepo;
        this.accessService = accessService;
        this.institutionProfileService = institutionProfileService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAccessibleStudents() {
        List<Student> students = resolveAccessibleStudentEntities();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Student s : students) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("studentId", nonBlank(s.getStudentId(), "STU-" + s.getId()));
            m.put("fullName", nonBlank(s.getFullName(), "Student"));
            m.put("fatherName", nonBlank(s.getFatherName(), ""));
            m.put("motherName", nonBlank(s.getMotherName(), ""));
            m.put("dateOfBirth", s.getDateOfBirth() != null ? s.getDateOfBirth().toString() : "");
            m.put("classSection", nonBlank(s.getClassSectionLabel(), "Unassigned"));
            m.put("attendancePercentage", s.getAttendancePercentage() != null ? s.getAttendancePercentage() : 0);
            out.add(m);
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentPrefill(Long studentId) {
        accessService.requireStudentOrAssignedTeacherAccess(studentId);
        Student s = studentRepo.findByIdWithTeacher(studentId)
                .orElseThrow(() -> new NoSuchElementException("Student not found with ID: " + studentId));

        Map<String, double[]> marksAccumulator = collectSubjectAverages(s);
        Set<String> subjectNames = collectSubjectOrder(s, marksAccumulator);

        List<Map<String, Object>> subjectRows = new ArrayList<>();
        for (String name : subjectNames) {
            double[] stat = marksAccumulator.get(name.toLowerCase(Locale.ROOT));
            double maxMarks = (stat != null && stat[1] > 0) ? Math.round(stat[1]) : 100.0;
            Double obtained = (stat != null && stat[2] > 0) ? Math.round(stat[0] * 10.0) / 10.0 : null;
            double pct = (obtained != null && maxMarks > 0) ? Math.round((obtained * 1000.0) / maxMarks) / 10.0 : 0.0;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("subjectName", name);
            row.put("maxMarks", maxMarks);
            row.put("obtainedMarks", obtained != null ? obtained : "");
            row.put("percentage", obtained != null ? pct : "");
            row.put("grade", obtained != null ? computeGrade(pct) : "");
            row.put("remarks", obtained != null ? (pct >= 40 ? "Pass" : "Needs Improvement") : "");
            subjectRows.add(row);
        }

        if (subjectRows.isEmpty()) {
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("subjectName", "General Studies");
            fallback.put("maxMarks", 100.0);
            fallback.put("obtainedMarks", "");
            fallback.put("percentage", "");
            fallback.put("grade", "");
            fallback.put("remarks", "");
            subjectRows.add(fallback);
        }

        Map<String, Object> prefill = new LinkedHashMap<>();
        prefill.put("id", s.getId());
        prefill.put("studentId", nonBlank(s.getStudentId(), "STU-" + s.getId()));
        prefill.put("fullName", nonBlank(s.getFullName(), "Student"));
        prefill.put("fatherName", nonBlank(s.getFatherName(), ""));
        prefill.put("motherName", nonBlank(s.getMotherName(), ""));
        prefill.put("dateOfBirth", s.getDateOfBirth() != null ? s.getDateOfBirth().toString() : "");
        prefill.put("classSection", nonBlank(s.getClassSectionLabel(), "Unassigned"));
        prefill.put("attendancePercentage", s.getAttendancePercentage() != null ? s.getAttendancePercentage() : 0);
        prefill.put("subjects", subjectRows);
        return prefill;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> issueMarksheet(Map<String, Object> req, String generatedBy) {
        if (req == null || req.get("studentId") == null) {
            throw new IllegalArgumentException("Please select a student before saving the marksheet.");
        }
        Long studentId = parseLong(req.get("studentId"));
        if (studentId == null) {
            throw new IllegalArgumentException("Invalid student ID.");
        }
        accessService.requireStudentOrAssignedTeacherAccess(studentId);
        if (!accessService.isAdmin() && !accessService.isTeacher()) {
            throw new AccessDeniedException("Only Admin or Faculty can generate marksheets.");
        }

        Student student = studentRepo.findByIdWithTeacher(studentId)
                .orElseThrow(() -> new NoSuchElementException("Student not found with ID: " + studentId));

        Object rawSubjects = req.get("subjects");
        if (!(rawSubjects instanceof List<?> rawList) || rawList.isEmpty()) {
            throw new IllegalArgumentException("Add at least one subject row with marks.");
        }

        List<Map<String, Object>> normalizedSubjects = new ArrayList<>();
        double totalMax = 0.0;
        double totalObtained = 0.0;
        boolean anySubjectFailed = false;

        for (Object item : rawList) {
            if (!(item instanceof Map<?, ?> rowMap)) continue;
            String subjName = str(rowMap.get("subjectName"));
            if (subjName.isEmpty()) continue;

            double maxM = parseDouble(rowMap.get("maxMarks"), 100.0);
            if (maxM <= 0) throw new IllegalArgumentException("Max marks must be greater than 0 for " + subjName);
            double obtM = parseDouble(rowMap.get("obtainedMarks"), -1.0);
            if (obtM < 0 || obtM > maxM) {
                throw new IllegalArgumentException("Obtained marks for " + subjName + " must be between 0 and " + maxM);
            }

            double pct = Math.round((obtM * 1000.0) / maxM) / 10.0;
            if (pct < 33.0) anySubjectFailed = true;
            String grade = computeGrade(pct);
            totalMax += maxM;
            totalObtained += obtM;

            Map<String, Object> norm = new LinkedHashMap<>();
            norm.put("subjectName", subjName);
            norm.put("maxMarks", round1(maxM));
            norm.put("obtainedMarks", round1(obtM));
            norm.put("percentage", pct);
            norm.put("grade", grade);
            norm.put("remarks", nonBlank(str(rowMap.get("remarks")), pct >= 33 ? "Pass" : "Fail"));
            normalizedSubjects.add(norm);
        }

        if (normalizedSubjects.isEmpty()) {
            throw new IllegalArgumentException("Please enter at least one valid subject row.");
        }

        double overallPct = totalMax > 0 ? Math.round((totalObtained * 1000.0) / totalMax) / 10.0 : 0.0;
        String overallGrade = computeGrade(overallPct);
        String resultStatus = computeResultStatus(overallPct, anySubjectFailed);

        Map<String, Object> brandDefaults = institutionProfileService != null
                ? institutionProfileService.getProfileDto()
                : Map.of();

        StudentMarksheet ms = new StudentMarksheet();
        ms.setMarksheetNumber(generateUniqueNumber());
        ms.setStudent(student);
        ms.setStudentCode(nonBlank(student.getStudentId(), "STU-" + student.getId()));
        ms.setStudentName(nonBlank(student.getFullName(), "Student"));
        ms.setFatherName(nonBlank(str(req.get("fatherName")), nonBlank(student.getFatherName(), "Not Recorded")));
        ms.setMotherName(nonBlank(str(req.get("motherName")), nonBlank(student.getMotherName(), "Not Recorded")));
        ms.setDateOfBirth(student.getDateOfBirth());
        ms.setClassSection(nonBlank(str(req.get("classSection")), nonBlank(student.getClassSectionLabel(), "Unassigned")));
        ms.setExamTitle(nonBlank(str(req.get("examTitle")), "Annual Term Examination"));
        ms.setAcademicSession(nonBlank(str(req.get("academicSession")), Year.now().getValue() + "-" + (Year.now().getValue() + 1)));
        ms.setIssueDate(parseDate(req.get("issueDate"), LocalDate.now()));
        ms.setSchoolName(nonBlank(str(req.get("schoolName")), str(brandDefaults.getOrDefault("schoolName", CertificateService.DEFAULT_SCHOOL_NAME))));
        ms.setSchoolAffiliation(nonBlank(str(req.get("schoolAffiliation")), str(brandDefaults.getOrDefault("schoolAffiliation", CertificateService.DEFAULT_SCHOOL_AFFILIATION))));
        ms.setSchoolAddress(nonBlank(str(req.get("schoolAddress")), str(brandDefaults.getOrDefault("schoolAddress", CertificateService.DEFAULT_SCHOOL_ADDRESS))));
        ms.setSchoolLogoUrl(nonBlank(str(req.get("schoolLogoUrl")), str(brandDefaults.getOrDefault("logoUrl", ""))));
        ms.setSubjectsJson(toJson(normalizedSubjects));
        ms.setTotalMaxMarks(round1(totalMax));
        ms.setTotalObtainedMarks(round1(totalObtained));
        ms.setOverallPercentage(overallPct);
        ms.setOverallGrade(overallGrade);
        ms.setResultStatus(resultStatus);
        ms.setAttendancePercentage(parseDouble(req.get("attendancePercentage"),
                student.getAttendancePercentage() != null ? student.getAttendancePercentage().doubleValue() : 0.0));
        ms.setTeacherRemarks(nonBlank(str(req.get("teacherRemarks")), defaultResultRemark(resultStatus)));
        ms.setGeneratedBy(nonBlank(generatedBy, accessService.isAdmin() ? "Administrator" : "Faculty"));
        ms.setGeneratedByRole(accessService.isAdmin() ? "ADMIN" : "TEACHER");

        StudentMarksheet saved = marksheetRepo.save(ms);
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAccessibleMarksheets() {
        List<StudentMarksheet> rows;
        if (accessService.isAdmin()) {
            rows = marksheetRepo.findAllByOrderByCreatedAtDesc();
        } else {
            List<Student> accessible = resolveAccessibleStudentEntities();
            if (accessible.isEmpty()) {
                rows = Collections.emptyList();
            } else {
                List<Long> ids = accessible.stream().map(Student::getId).toList();
                rows = marksheetRepo.findByStudent_IdInOrderByCreatedAtDesc(ids);
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (StudentMarksheet m : safeList(rows)) {
            out.add(toDto(m));
        }
        return out;
    }

    @Transactional
    public void deleteMarksheet(Long id) {
        StudentMarksheet ms = marksheetRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Marksheet not found with ID: " + id));
        if (!accessService.isAdmin()) {
            if (ms.getStudent() != null) {
                accessService.requireStudentOrAssignedTeacherAccess(ms.getStudent().getId());
            } else {
                throw new AccessDeniedException("Only Admin can delete unlinked historical marksheets.");
            }
        }
        marksheetRepo.delete(ms);
    }

    public String generateUniqueNumber() {
        int year = Year.now().getValue();
        long seq = marksheetRepo.count() + 1;
        String candidate = String.format(Locale.US, "MS-%d-%04d", year, seq);
        while (marksheetRepo.existsByMarksheetNumber(candidate)) {
            seq++;
            candidate = String.format(Locale.US, "MS-%d-%04d", year, seq);
        }
        return candidate;
    }

    public Map<String, Object> toDto(StudentMarksheet ms) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", ms.getId());
        m.put("marksheetNumber", ms.getMarksheetNumber());
        m.put("studentId", ms.getStudent() != null ? ms.getStudent().getId() : null);
        m.put("studentCode", ms.getStudentCode());
        m.put("studentName", ms.getStudentName());
        m.put("fatherName", ms.getFatherName());
        m.put("motherName", ms.getMotherName());
        m.put("dateOfBirth", ms.getDateOfBirth() != null ? ms.getDateOfBirth().toString() : "");
        m.put("classSection", ms.getClassSection());
        m.put("examTitle", ms.getExamTitle());
        m.put("academicSession", ms.getAcademicSession());
        m.put("issueDate", ms.getIssueDate() != null ? ms.getIssueDate().toString() : "");
        m.put("schoolName", ms.getSchoolName());
        m.put("schoolAffiliation", ms.getSchoolAffiliation());
        m.put("schoolAddress", ms.getSchoolAddress());
        m.put("schoolLogoUrl", ms.getSchoolLogoUrl() != null ? ms.getSchoolLogoUrl() : "");
        m.put("subjects", parseSubjects(ms.getSubjectsJson()));
        m.put("totalMaxMarks", ms.getTotalMaxMarks());
        m.put("totalObtainedMarks", ms.getTotalObtainedMarks());
        m.put("overallPercentage", ms.getOverallPercentage());
        m.put("overallGrade", ms.getOverallGrade());
        m.put("resultStatus", ms.getResultStatus());
        m.put("attendancePercentage", ms.getAttendancePercentage());
        m.put("teacherRemarks", ms.getTeacherRemarks() != null ? ms.getTeacherRemarks() : "");
        m.put("generatedBy", ms.getGeneratedBy());
        m.put("generatedByRole", ms.getGeneratedByRole());
        m.put("createdAt", ms.getCreatedAt() != null ? ms.getCreatedAt().toString() : "");
        return m;
    }

    private List<Student> resolveAccessibleStudentEntities() {
        if (accessService.isAdmin()) {
            return safeList(studentRepo.findAllWithTeacher());
        }
        Long teacherId = accessService.currentTeacherId();
        Map<Long, Student> dedup = new LinkedHashMap<>();
        for (Student s : safeList(studentRepo.findByTeacherId(teacherId))) {
            dedup.putIfAbsent(s.getId(), s);
        }
        if (schoolClassRepo != null) {
            List<SchoolClass> classes = safeList(schoolClassRepo.findByClassTeacherIdWithRelations(teacherId));
            List<Long> classIds = classes.stream().map(SchoolClass::getId).filter(Objects::nonNull).toList();
            if (!classIds.isEmpty()) {
                for (Student s : safeList(studentRepo.findBySchoolClass_IdIn(classIds))) {
                    dedup.putIfAbsent(s.getId(), s);
                }
            }
        }
        List<Student> list = new ArrayList<>(dedup.values());
        list.sort(Comparator.comparing((Student s) -> nonBlank(s.getFullName(), "")));
        return list;
    }

    private Map<String, double[]> collectSubjectAverages(Student s) {
        Map<String, double[]> map = new LinkedHashMap<>(); // key -> [obtainedSum, maxSum, count]
        if (gradeRepo != null) {
            for (Object[] row : safeList(gradeRepo.gradesByStudent(s.getId()))) {
                if (row == null || row.length < 2 || row[0] == null || row[1] == null) continue;
                String subj = row[0].toString().trim();
                double marks = ((Number) row[1]).doubleValue();
                accumulate(map, subj, marks, 100.0);
            }
        }
        if (submissionRepo != null) {
            for (AssignmentSubmission sub : safeList(submissionRepo.findByStudentId(s.getId()))) {
                if (sub.getStatus() != SubmissionStatus.GRADED || sub.getMarksObtained() == null) continue;
                Assignment a = sub.getAssignment();
                if (a == null) continue;
                String subj = a.getSubjectEntity() != null ? a.getSubjectEntity().getSubjectName() : a.getSubject();
                if (subj == null || subj.isBlank()) continue;
                double maxM = a.getMaxMarks() != null && a.getMaxMarks() > 0 ? a.getMaxMarks() : 100.0;
                accumulate(map, subj.trim(), sub.getMarksObtained(), maxM);
            }
        }
        // Normalize sums into percentage-scaled 100-max scores if multiple entries exist
        Map<String, double[]> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, double[]> entry : map.entrySet()) {
            double[] arr = entry.getValue();
            double avgScaled100 = arr[1] > 0 ? (arr[0] * 100.0) / arr[1] : 0.0;
            normalized.put(entry.getKey(), new double[]{avgScaled100, 100.0, arr[2]});
        }
        return normalized;
    }

    private void accumulate(Map<String, double[]> map, String subject, double obtained, double max) {
        String key = subject.toLowerCase(Locale.ROOT);
        double[] slot = map.computeIfAbsent(key, k -> new double[]{0.0, 0.0, 0.0});
        slot[0] += obtained;
        slot[1] += max;
        slot[2] += 1.0;
    }

    private Set<String> collectSubjectOrder(Student s, Map<String, double[]> marksAccumulator) {
        Set<String> names = new LinkedHashSet<>();
        if (s.getSubjects() != null) {
            for (String sub : s.getSubjects()) {
                if (sub != null && !sub.isBlank()) names.add(sub.trim());
            }
        }
        if (s.getSchoolClass() != null && s.getSchoolClass().getSubjects() != null) {
            for (Subject sub : s.getSchoolClass().getSubjects()) {
                if (sub != null && sub.getSubjectName() != null && !sub.getSubjectName().isBlank()) {
                    names.add(sub.getSubjectName().trim());
                }
            }
        }
        for (String key : marksAccumulator.keySet()) {
            boolean already = names.stream().anyMatch(n -> n.equalsIgnoreCase(key));
            if (!already) names.add(capitalizeWords(key));
        }
        return names;
    }

    public static String computeGrade(double pct) {
        if (pct >= 90) return "A+";
        if (pct >= 80) return "A";
        if (pct >= 70) return "B+";
        if (pct >= 60) return "B";
        if (pct >= 50) return "C";
        if (pct >= 40) return "D";
        return "F";
    }

    private static String computeResultStatus(double overallPct, boolean anySubjectFailed) {
        if (anySubjectFailed || overallPct < 33.0) return "NEEDS IMPROVEMENT";
        if (overallPct >= 75.0) return "PASSED WITH DISTINCTION";
        if (overallPct >= 60.0) return "FIRST DIVISION";
        if (overallPct >= 50.0) return "SECOND DIVISION";
        return "PASSED";
    }

    private static String defaultResultRemark(String status) {
        if ("PASSED WITH DISTINCTION".equals(status)) return "Outstanding academic performance!";
        if ("FIRST DIVISION".equals(status)) return "Very good academic performance.";
        if ("NEEDS IMPROVEMENT".equals(status)) return "Needs focused revision in weak subjects.";
        return "Satisfactory academic performance.";
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not encode subjects JSON", ex);
        }
    }

    private List<Map<String, Object>> parseSubjects(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static String capitalizeWords(String s) {
        if (s == null || s.isBlank()) return "";
        String[] parts = s.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static LocalDate parseDate(Object raw, LocalDate fallback) {
        String s = str(raw);
        if (s.isEmpty()) return fallback;
        try {
            return LocalDate.parse(s);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static Long parseLong(Object raw) {
        try {
            return raw == null ? null : Long.parseLong(raw.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static double parseDouble(Object raw, double fallback) {
        if (raw == null) return fallback;
        String s = raw.toString().trim();
        if (s.isEmpty()) return fallback;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String str(Object raw) {
        return raw == null ? "" : raw.toString().trim();
    }

    private static String nonBlank(String val, String fallback) {
        return (val != null && !val.trim().isEmpty()) ? val.trim() : fallback;
    }

    private static <T> List<T> safeList(List<T> input) {
        return input == null ? Collections.emptyList() : input;
    }
}
