package com.example.College_Management.service;

import com.example.College_Management.dto.NotificationResponse;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.time.Period;
import java.util.*;

@Service
public class StudentDossierService {

    private final SchoolClassRepository schoolClassRepo;
    private final AttendanceRepository attendanceRepo;
    private final AssignmentWorkflowService assignmentWorkflowService;
    private final TalentPostRepository talentPostRepo;
    private final TalentCommentRepository talentCommentRepo;
    private final LibraryResourceRepository libraryRepo;
    private final NotificationService notificationService;

    public StudentDossierService(SchoolClassRepository schoolClassRepo,
                                 AttendanceRepository attendanceRepo,
                                 AssignmentWorkflowService assignmentWorkflowService,
                                 TalentPostRepository talentPostRepo,
                                 TalentCommentRepository talentCommentRepo,
                                 LibraryResourceRepository libraryRepo,
                                 NotificationService notificationService) {
        this.schoolClassRepo = schoolClassRepo;
        this.attendanceRepo = attendanceRepo;
        this.assignmentWorkflowService = assignmentWorkflowService;
        this.talentPostRepo = talentPostRepo;
        this.talentCommentRepo = talentCommentRepo;
        this.libraryRepo = libraryRepo;
        this.notificationService = notificationService;
    }

    @Transactional
    public void populateDossierModel(Student student, Model model) {
        if (student == null) {
            throw new NoSuchElementException("Student not found");
        }

        Integer age = null;
        if (student.getDateOfBirth() != null && !student.getDateOfBirth().isAfter(LocalDate.now())) {
            age = Period.between(student.getDateOfBirth(), LocalDate.now()).getYears();
        }

        SchoolClass resolvedClass = resolveSchoolClass(student);
        Teacher classTeacher = (resolvedClass != null && resolvedClass.getClassTeacher() != null)
                ? resolvedClass.getClassTeacher()
                : student.getTeacher();
        Teacher mentorTeacher = student.getTeacher();

        List<Map<String, String>> subjectCards = buildSubjectCards(student, resolvedClass);

        // Attendance breakdown
        List<Attendance> attRows = attendanceRepo.findByStudentIdWithSchoolClassOrderByDateDesc(student.getId());
        int presentCount = 0;
        int absentCount = 0;
        int lateCount = 0;
        List<Map<String, Object>> attendanceLogs = new ArrayList<>();
        Map<String, int[]> subjectStats = new LinkedHashMap<>();

        for (Attendance a : attRows) {
            AttendanceStatus st = a.getStatus() != null ? a.getStatus() : AttendanceStatus.PRESENT;
            if (st == AttendanceStatus.PRESENT) presentCount++;
            else if (st == AttendanceStatus.ABSENT) absentCount++;
            else if (st == AttendanceStatus.LATE) lateCount++;

            String subjName = a.getSubject() != null && a.getSubject().getSubjectName() != null
                    ? a.getSubject().getSubjectName()
                    : "General Class Period";
            int[] arr = subjectStats.computeIfAbsent(subjName, k -> new int[4]); // 0:total, 1:present, 2:absent, 3:late
            arr[0]++;
            if (st == AttendanceStatus.PRESENT) arr[1]++;
            else if (st == AttendanceStatus.ABSENT) arr[2]++;
            else if (st == AttendanceStatus.LATE) arr[3]++;

            Map<String, Object> logRow = new LinkedHashMap<>();
            logRow.put("date", a.getAttendanceDate() != null ? a.getAttendanceDate().toString() : "");
            logRow.put("periodNo", a.getPeriodNo() != null ? a.getPeriodNo() : 1);
            logRow.put("classLabel", a.getSchoolClass() != null ? a.getSchoolClass().getDisplayLabel() : student.getClassSectionLabel());
            logRow.put("subjectName", subjName);
            logRow.put("status", st.name());
            logRow.put("markedBy", a.getMarkedByName() != null && !a.getMarkedByName().isBlank()
                    ? a.getMarkedByName()
                    : (a.getMarkedBy() != null ? a.getMarkedBy() : "Staff"));
            logRow.put("locked", a.isLocked());
            attendanceLogs.add(logRow);
        }

        int totalAtt = attRows.size();
        int attPercent = totalAtt > 0
                ? (int) Math.round(((presentCount + lateCount) * 100.0) / totalAtt)
                : (student.getAttendancePercentage() != null ? student.getAttendancePercentage() : 0);
        boolean below75Warning = totalAtt > 0 ? attPercent < 75 : (attPercent > 0 && attPercent < 75);

        List<Map<String, Object>> subjectAttendance = new ArrayList<>();
        subjectStats.forEach((subj, arr) -> {
            int pct = arr[0] > 0 ? (int) Math.round(((arr[1] + arr[3]) * 100.0) / arr[0]) : 0;
            subjectAttendance.add(Map.of(
                    "subjectName", subj,
                    "total", arr[0],
                    "present", arr[1],
                    "absent", arr[2],
                    "late", arr[3],
                    "percent", pct
            ));
        });

        // Assignments, submissions, marks & feedback
        List<Map<String, Object>> assignments = List.of();
        try {
            assignments = assignmentWorkflowService.getStudentAssignments(student.getId());
        } catch (Exception ignored) {}

        int gradedCount = 0;
        int submittedCount = 0;
        int pendingCount = 0;
        double marksObtainedSum = 0.0;
        double maxMarksSum = 0.0;

        for (Map<String, Object> a : assignments) {
            String st = String.valueOf(a.getOrDefault("status", "PENDING"));
            if ("GRADED".equalsIgnoreCase(st)) {
                gradedCount++;
                submittedCount++;
                Object mo = a.get("marksObtained");
                Object mm = a.get("maxMarks");
                if (mo instanceof Number mNum && mm instanceof Number maxNum && maxNum.doubleValue() > 0) {
                    marksObtainedSum += mNum.doubleValue();
                    maxMarksSum += maxNum.doubleValue();
                }
            } else if ("SUBMITTED".equalsIgnoreCase(st)) {
                submittedCount++;
            } else {
                pendingCount++;
            }
        }
        int avgAssignmentPct = maxMarksSum > 0 ? (int) Math.round((marksObtainedSum * 100.0) / maxMarksSum) : 0;

        // Udaan Talent Showcase posts by this student
        List<Map<String, Object>> talentPosts = new ArrayList<>();
        try {
            for (TalentPost p : talentPostRepo.findByAuthorStudent_IdOrderByCreatedAtDesc(student.getId())) {
                int commentCount = talentCommentRepo.findByPost_IdOrderByCreatedAtAsc(p.getId()).size();
                Map<String, Object> tm = new LinkedHashMap<>();
                tm.put("id", p.getId());
                tm.put("title", p.getTitle());
                tm.put("description", p.getDescription());
                tm.put("category", p.getCategory() != null ? p.getCategory().name() : "OTHER");
                tm.put("mediaType", p.getMediaType() != null ? p.getMediaType().name() : "NONE");
                tm.put("mediaUrl", p.getMediaUrl() != null ? p.getMediaUrl() : "");
                tm.put("likesCount", p.getLikesCount());
                tm.put("commentCount", commentCount);
                tm.put("createdAt", p.getCreatedAt() != null ? p.getCreatedAt().toLocalDate().toString() : "");
                talentPosts.add(tm);
            }
        } catch (Exception ignored) {}

        // Visible Digital Library materials for this student's class & section
        List<Map<String, Object>> libraryResources = new ArrayList<>();
        try {
            String cn = student.getClassName() != null ? student.getClassName().trim() : "";
            String sec = student.getSection() != null ? student.getSection().trim() : "";
            List<LibraryResource> libs = cn.isEmpty()
                    ? List.of()
                    : libraryRepo.findVisibleForStudent(cn, sec.isEmpty() ? "ALL" : sec);
            for (LibraryResource lr : libs) {
                Map<String, Object> lm = new LinkedHashMap<>();
                lm.put("id", lr.getId());
                lm.put("title", lr.getTitle());
                lm.put("subject", lr.getSubject());
                lm.put("className", lr.getClassName());
                lm.put("section", lr.getSection());
                lm.put("uploadedBy", lr.getUploadedBy());
                lm.put("uploadDate", lr.getUploadDate() != null ? lr.getUploadDate().toString() : "");
                lm.put("viewUrl", "/library/file/" + lr.getId() + "?mode=inline");
                lm.put("downloadUrl", "/library/file/" + lr.getId() + "?mode=download");
                libraryResources.add(lm);
            }
        } catch (Exception ignored) {}

        // Notifications scoped to this student (only when viewer is Student or Admin; teachers cannot inspect a student inbox)
        List<NotificationResponse> studentNotices = List.of();
        if (!isCurrentUserTeacher()) {
            try {
                studentNotices = notificationService.getMine(null, student.getId());
            } catch (Exception ignored) {}
        }

        model.addAttribute("student", student);
        model.addAttribute("studentAge", age);
        model.addAttribute("schoolClass", resolvedClass);
        model.addAttribute("classTeacher", classTeacher);
        model.addAttribute("mentorTeacher", mentorTeacher);
        model.addAttribute("subjectCards", subjectCards);

        model.addAttribute("attendancePercent", attPercent);
        model.addAttribute("below75Warning", below75Warning);
        model.addAttribute("hasAttendanceRecords", totalAtt > 0);
        model.addAttribute("totalAttendanceRecords", totalAtt);
        model.addAttribute("presentCount", presentCount);
        model.addAttribute("absentCount", absentCount);
        model.addAttribute("lateCount", lateCount);
        model.addAttribute("attendanceLogs", attendanceLogs);
        model.addAttribute("subjectAttendance", subjectAttendance);

        model.addAttribute("assignments", assignments);
        model.addAttribute("totalAssignments", assignments.size());
        model.addAttribute("gradedAssignments", gradedCount);
        model.addAttribute("submittedAssignments", submittedCount);
        model.addAttribute("pendingAssignments", pendingCount);
        model.addAttribute("marksObtainedSum", marksObtainedSum);
        model.addAttribute("maxMarksSum", maxMarksSum);
        model.addAttribute("avgAssignmentPct", avgAssignmentPct);

        model.addAttribute("talentPosts", talentPosts);
        model.addAttribute("libraryResources", libraryResources);
        model.addAttribute("studentNotices", studentNotices.size() > 12 ? studentNotices.subList(0, 12) : studentNotices);
    }

    private boolean isCurrentUserTeacher() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) return false;
        boolean hasTeacher = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_TEACHER".equalsIgnoreCase(a.getAuthority()));
        boolean hasAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority()));
        return hasTeacher && !hasAdmin;
    }

    private SchoolClass resolveSchoolClass(Student student) {
        if (student.getSchoolClass() != null && student.getSchoolClass().getId() != null) {
            Optional<SchoolClass> byId = schoolClassRepo.findByIdWithRelations(student.getSchoolClass().getId());
            if (byId.isPresent()) return byId.get();
        }
        if (student.getClassName() != null && !student.getClassName().isBlank()) {
            String sec = (student.getSection() != null && !student.getSection().isBlank()) ? student.getSection().trim() : "A";
            return schoolClassRepo.findByClassNameAndSectionIgnoreCase(student.getClassName().trim(), sec).orElse(null);
        }
        return null;
    }

    private List<Map<String, String>> buildSubjectCards(Student student, SchoolClass resolvedClass) {
        Map<String, Map<String, String>> ordered = new LinkedHashMap<>();
        if (resolvedClass != null && resolvedClass.getSubjects() != null) {
            for (Subject s : resolvedClass.getSubjects()) {
                if (s == null || s.getSubjectName() == null) continue;
                String key = s.getSubjectName().trim().toLowerCase();
                ordered.putIfAbsent(key, Map.of(
                        "code", s.getSubjectCode() != null ? s.getSubjectCode() : "",
                        "name", s.getSubjectName(),
                        "description", s.getDescription() != null ? s.getDescription() : ""
                ));
            }
        }
        if (student.getSubjects() != null) {
            for (String subj : student.getSubjects()) {
                if (subj == null || subj.isBlank()) continue;
                String trimmed = subj.trim();
                String key = trimmed.toLowerCase();
                ordered.putIfAbsent(key, Map.of(
                        "code", "",
                        "name", trimmed,
                        "description", "Inherited class curriculum subject"
                ));
            }
        }
        return new ArrayList<>(ordered.values());
    }
}
