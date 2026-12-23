package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.*;

/**
 * Aggregates complete academic, roster, assignment, leave, and permission
 * information for a {@link Teacher} so Admin can inspect or print a full faculty dossier.
 */
@Service
public class TeacherDossierService {

    private final StudentRepository studentRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final AssignmentRepository assignmentRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final LeaveRequestRepository leaveRequestRepo;

    @Autowired
    public TeacherDossierService(StudentRepository studentRepo,
                                 SchoolClassRepository schoolClassRepo,
                                 AssignmentRepository assignmentRepo,
                                 AssignmentSubmissionRepository submissionRepo,
                                 LeaveRequestRepository leaveRequestRepo) {
        this.studentRepo = studentRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.assignmentRepo = assignmentRepo;
        this.submissionRepo = submissionRepo;
        this.leaveRequestRepo = leaveRequestRepo;
    }

    /**
     * Populates all attributes required by {@code admin/teacher-details.html}.
     * Uses read/write transaction propagation only when necessary; safe across all callers.
     */
    @Transactional(readOnly = true)
    public void populateDossierModel(Teacher teacher, Model model) {
        Objects.requireNonNull(teacher, "teacher must not be null");
        Long teacherId = teacher.getId();

        List<SchoolClass> classes = fetchAssignedClasses(teacherId);
        Map<Long, List<Student>> studentsByClassId = new LinkedHashMap<>();
        Set<String> uniqueSubjectNames = new LinkedHashSet<>();
        List<Map<String, Object>> classCards = buildClassCards(classes, studentsByClassId, uniqueSubjectNames);

        List<Student> rosterStudents = collectUniqueRosterStudents(teacherId, studentsByClassId);
        List<Map<String, Object>> assignmentCards = buildAssignmentCards(teacherId);
        List<LeaveRequest> leaveRequests = fetchVisibleLeaves(teacherId);

        long totalSubmitted = assignmentCards.stream()
                .mapToLong(a -> ((Number) a.get("submittedOrGradedCount")).longValue())
                .sum();
        long pendingGrading = assignmentCards.stream()
                .mapToLong(a -> ((Number) a.get("needsGradingCount")).longValue())
                .sum();

        long activeStudents = rosterStudents.stream()
                .filter(s -> s.getStatus() == null || s.getStatus() == Status.ACTIVE)
                .count();
        long lowAttendanceCount = rosterStudents.stream()
                .filter(s -> s.getAttendancePercentage() != null && s.getAttendancePercentage() < 75.0)
                .count();

        long pendingLeaves = countLeavesByStatus(leaveRequests, LeaveStatus.PENDING);
        long approvedLeaves = countLeavesByStatus(leaveRequests, LeaveStatus.APPROVED);
        long disapprovedLeaves = countLeavesByStatus(leaveRequests, LeaveStatus.DISAPPROVED);

        model.addAttribute("teacher", teacher);
        model.addAttribute("teacherInitials", computeInitials(teacher));
        model.addAttribute("teacherAge", computeAge(teacher.getDateOfBirth()));
        model.addAttribute("assignedClasses", classCards);
        model.addAttribute("uniqueSubjects", new ArrayList<>(uniqueSubjectNames));
        model.addAttribute("rosterStudents", rosterStudents);
        model.addAttribute("assignmentCards", assignmentCards);
        model.addAttribute("leaveRequests", leaveRequests);

        model.addAttribute("classCount", classCards.size());
        model.addAttribute("uniqueSubjectCount", uniqueSubjectNames.size());
        model.addAttribute("studentCount", rosterStudents.size());
        model.addAttribute("activeStudentCount", activeStudents);
        model.addAttribute("lowAttendanceStudentCount", lowAttendanceCount);
        model.addAttribute("assignmentCount", assignmentCards.size());
        model.addAttribute("totalSubmittedCount", totalSubmitted);
        model.addAttribute("pendingGradingCount", pendingGrading);
        model.addAttribute("pendingLeaveCount", pendingLeaves);
        model.addAttribute("approvedLeaveCount", approvedLeaves);
        model.addAttribute("disapprovedLeaveCount", disapprovedLeaves);
        model.addAttribute("generatedAt", LocalDateTime.now());
    }

    private List<SchoolClass> fetchAssignedClasses(Long teacherId) {
        if (teacherId == null || schoolClassRepo == null) {
            return Collections.emptyList();
        }
        List<SchoolClass> list = schoolClassRepo.findByClassTeacherIdWithRelations(teacherId);
        return list != null ? list : Collections.emptyList();
    }

    private List<Map<String, Object>> buildClassCards(List<SchoolClass> classes,
                                                      Map<Long, List<Student>> studentsByClassId,
                                                      Set<String> uniqueSubjectNames) {
        List<Map<String, Object>> cards = new ArrayList<>();
        for (SchoolClass sc : classes) {
            List<Student> classStudents = (studentRepo != null && sc.getId() != null)
                    ? safeList(studentRepo.findBySchoolClass_Id(sc.getId()))
                    : Collections.emptyList();
            if (sc.getId() != null) {
                studentsByClassId.put(sc.getId(), classStudents);
            }

            List<String> subjectLabels = new ArrayList<>();
            if (sc.getSubjects() != null) {
                for (Subject subj : sc.getSubjects()) {
                    if (subj == null || subj.getSubjectName() == null) continue;
                    String name = subj.getSubjectName().trim();
                    if (!name.isEmpty()) {
                        uniqueSubjectNames.add(name);
                        String code = subj.getSubjectCode();
                        subjectLabels.add(code != null && !code.isBlank() ? name + " (" + code + ")" : name);
                    }
                }
            }

            Map<String, Object> card = new LinkedHashMap<>();
            card.put("id", sc.getId());
            card.put("displayLabel", sc.getDisplayLabel());
            card.put("className", sc.getClassName());
            card.put("section", sc.getSection());
            card.put("classCode", sc.getClassCode());
            card.put("description", sc.getDescription());
            card.put("active", sc.isActive());
            card.put("studentCount", classStudents.size());
            card.put("subjects", subjectLabels);
            cards.add(card);
        }
        return cards;
    }

    private List<Student> collectUniqueRosterStudents(Long teacherId,
                                                      Map<Long, List<Student>> studentsByClassId) {
        Map<Long, Student> dedup = new LinkedHashMap<>();
        if (studentRepo != null && teacherId != null) {
            for (Student s : safeList(studentRepo.findByTeacherId(teacherId))) {
                if (s != null && s.getId() != null) {
                    dedup.putIfAbsent(s.getId(), s);
                }
            }
        }
        for (List<Student> list : studentsByClassId.values()) {
            for (Student s : safeList(list)) {
                if (s != null && s.getId() != null) {
                    dedup.putIfAbsent(s.getId(), s);
                }
            }
        }
        List<Student> roster = new ArrayList<>(dedup.values());
        roster.sort(Comparator
                .comparing((Student s) -> safeLower(s.getClassName()))
                .thenComparing(s -> safeLower(s.getSection()))
                .thenComparing(s -> safeLower(s.getFirstName()))
                .thenComparing(s -> safeLower(s.getLastName())));
        return roster;
    }

    private List<Map<String, Object>> buildAssignmentCards(Long teacherId) {
        if (teacherId == null || assignmentRepo == null) {
            return Collections.emptyList();
        }
        List<Assignment> assignments = safeList(assignmentRepo.findByTeacher_Id(teacherId));
        List<Map<String, Object>> cards = new ArrayList<>();
        for (Assignment a : assignments) {
            List<AssignmentSubmission> subs = (submissionRepo != null && a.getId() != null)
                    ? safeList(submissionRepo.findByAssignmentId(a.getId()))
                    : Collections.emptyList();

            long submittedOnly = 0;
            long graded = 0;
            long pending = 0;
            for (AssignmentSubmission sub : subs) {
                SubmissionStatus st = sub.getStatus();
                if (st == SubmissionStatus.GRADED) {
                    graded++;
                } else if (st == SubmissionStatus.SUBMITTED || st == SubmissionStatus.LATE) {
                    submittedOnly++;
                } else {
                    pending++;
                }
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", a.getId());
            row.put("title", a.getTitle());
            row.put("subject", a.getSubjectEntity() != null ? a.getSubjectEntity().getSubjectName() : a.getSubject());
            row.put("classLabel", a.getSchoolClass() != null ? a.getSchoolClass().getDisplayLabel() : "Direct Students");
            row.put("issueDate", a.getIssueDate());
            row.put("dueDate", a.getDueDate());
            row.put("maxMarks", a.getMaxMarks() != null ? a.getMaxMarks() : 100.0);
            row.put("totalCount", subs.size());
            row.put("gradedCount", graded);
            row.put("needsGradingCount", submittedOnly);
            row.put("pendingCount", pending);
            row.put("submittedOrGradedCount", submittedOnly + graded);
            cards.add(row);
        }
        return cards;
    }

    private List<LeaveRequest> fetchVisibleLeaves(Long teacherId) {
        if (teacherId == null || leaveRequestRepo == null) {
            return Collections.emptyList();
        }
        return safeList(leaveRequestRepo.findVisibleForTeacher(teacherId));
    }

    private long countLeavesByStatus(List<LeaveRequest> leaves, LeaveStatus status) {
        return leaves.stream().filter(lr -> lr.getStatus() == status).count();
    }

    private Integer computeAge(LocalDate dob) {
        if (dob == null || dob.isAfter(LocalDate.now())) {
            return null;
        }
        return Period.between(dob, LocalDate.now()).getYears();
    }

    private String computeInitials(Teacher t) {
        String f = t.getFirstName() != null && !t.getFirstName().isBlank()
                ? t.getFirstName().trim().substring(0, 1).toUpperCase() : "";
        String l = t.getLastName() != null && !t.getLastName().isBlank()
                ? t.getLastName().trim().substring(0, 1).toUpperCase() : "";
        String combined = f + l;
        return combined.isBlank() ? "FC" : combined;
    }

    private static String safeLower(String val) {
        return val == null ? "" : val.trim().toLowerCase(Locale.ROOT);
    }

    private static <T> List<T> safeList(List<T> input) {
        return input == null ? Collections.emptyList() : input;
    }
}
