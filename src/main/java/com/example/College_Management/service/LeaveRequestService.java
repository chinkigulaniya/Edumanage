package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Service managing formal Student leave requests, routing to Class Teacher & Admin visibility/approval. */
@Service
public class LeaveRequestService {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final LeaveRequestRepository leaveRequestRepo;
    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final CurrentUserAccessService accessService;
    private final NotificationRepository notificationRepo;

    @Autowired
    public LeaveRequestService(LeaveRequestRepository leaveRequestRepo,
                               StudentRepository studentRepo,
                               TeacherRepository teacherRepo,
                               SchoolClassRepository schoolClassRepo,
                               CurrentUserAccessService accessService,
                               @Autowired(required = false) NotificationRepository notificationRepo) {
        this.leaveRequestRepo = leaveRequestRepo;
        this.studentRepo = studentRepo;
        this.teacherRepo = teacherRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.accessService = accessService;
        this.notificationRepo = notificationRepo;
    }

    public LeaveRequestService(LeaveRequestRepository leaveRequestRepo,
                               StudentRepository studentRepo,
                               TeacherRepository teacherRepo,
                               SchoolClassRepository schoolClassRepo,
                               CurrentUserAccessService accessService) {
        this(leaveRequestRepo, studentRepo, teacherRepo, schoolClassRepo, accessService, null);
    }

    @Transactional
    public Map<String, Object> submitLeave(Map<String, Object> body) {
        if (accessService.currentRole() != Role.STUDENT) {
            throw new AccessDeniedException("Only students can submit leave requests");
        }
        Long studentId = accessService.currentStudentId();
        Student student = studentRepo.findById(studentId)
                .orElseThrow(() -> new NoSuchElementException("Student profile not found"));

        if (body == null) {
            throw new IllegalArgumentException("Leave application payload is required");
        }

        String leaveType = stringVal(body.get("leaveType"));
        if (leaveType.isEmpty()) leaveType = "Sick Leave";

        LocalDate fromDate = parseDateRequired(stringVal(body.get("fromDate")), "From date");
        String toStr = stringVal(body.get("toDate"));
        LocalDate toDate = toStr.isEmpty() ? fromDate : parseDateRequired(toStr, "To date");
        if (toDate.isBefore(fromDate)) {
            throw new IllegalArgumentException("To Date cannot be earlier than From Date");
        }

        String subjectLine = stringVal(body.get("subjectLine"));
        if (subjectLine.isEmpty()) {
            throw new IllegalArgumentException("Formal subject line is required");
        }
        String reason = stringVal(body.get("reason"));
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Please write a formal reason for your leave request");
        }

        String parentContact = stringVal(body.get("parentContact"));
        if (parentContact.isEmpty() && student.getPhone() != null) {
            parentContact = student.getPhone();
        }

        SchoolClass resolvedClass = resolveStudentClass(student);
        Teacher classTeacher = resolveClassTeacher(student, resolvedClass);

        LeaveRequest lr = new LeaveRequest();
        lr.setStudent(student);
        lr.setSchoolClass(resolvedClass);
        lr.setClassTeacher(classTeacher);
        lr.setLeaveType(leaveType);
        lr.setFromDate(fromDate);
        lr.setToDate(toDate);
        lr.setTotalDays((int) ChronoUnit.DAYS.between(fromDate, toDate) + 1);
        lr.setSubjectLine(subjectLine);
        lr.setReason(reason);
        lr.setParentContact(parentContact);
        lr.setStatus(LeaveStatus.PENDING);

        LeaveRequest saved = leaveRequestRepo.save(lr);
        notifyTeacherOnLeaveSubmitted(saved);
        return toMap(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listLeavesForCurrentUser() {
        Role role = accessService.currentRole();
        List<LeaveRequest> list;
        if (role == Role.ADMIN) {
            list = leaveRequestRepo.findAllByOrderByCreatedAtDesc();
        } else if (role == Role.TEACHER) {
            list = leaveRequestRepo.findVisibleForTeacher(accessService.currentTeacherId());
        } else {
            list = leaveRequestRepo.findByStudent_IdOrderByCreatedAtDesc(accessService.currentStudentId());
        }
        return list.stream().map(this::toMap).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> buildSummaryForCurrentUser() {
        List<Map<String, Object>> items = listLeavesForCurrentUser();
        long pending = items.stream().filter(i -> "PENDING".equals(i.get("status"))).count();
        long approved = items.stream().filter(i -> "APPROVED".equals(i.get("status"))).count();
        long disapproved = items.stream().filter(i -> "DISAPPROVED".equals(i.get("status"))).count();
        return Map.of(
                "items", items,
                "total", items.size(),
                "pending", pending,
                "approved", approved,
                "disapproved", disapproved
        );
    }

    @Transactional
    public Map<String, Object> decideLeave(Long id, LeaveStatus decision, String remarks) {
        if (decision != LeaveStatus.APPROVED && decision != LeaveStatus.DISAPPROVED) {
            throw new IllegalArgumentException("Leave decision must be APPROVED or DISAPPROVED");
        }
        Role role = accessService.currentRole();
        if (role == Role.STUDENT) {
            throw new AccessDeniedException("Students cannot approve or disapprove leave requests");
        }

        LeaveRequest lr = leaveRequestRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Leave application not found"));

        if (role == Role.TEACHER) {
            Long teacherId = accessService.currentTeacherId();
            if (!isTeacherAuthorized(teacherId, lr)) {
                throw new AccessDeniedException("You can only review leave requests for your assigned class/students");
            }
            Teacher teacher = teacherRepo.findById(teacherId)
                    .orElseThrow(() -> new AccessDeniedException("Teacher profile not found"));
            lr.setReviewerId(teacher.getId());
            lr.setReviewerName(teacher.getFullName());
            lr.setReviewerRole("TEACHER");
        } else {
            lr.setReviewerId(null);
            lr.setReviewerName("Administration");
            lr.setReviewerRole("ADMIN");
        }

        lr.setStatus(decision);
        lr.setReviewRemarks(remarks != null ? remarks.trim() : "");
        lr.setReviewedAt(LocalDateTime.now());
        LeaveRequest saved = leaveRequestRepo.save(lr);

        notifyStudentOnDecision(saved);
        return toMap(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentFormContext() {
        Map<String, Object> ctx = new LinkedHashMap<>();
        if (accessService.currentRole() != Role.STUDENT) {
            return ctx;
        }
        Long sid = accessService.currentStudentId();
        Student s = studentRepo.findById(sid).orElse(null);
        if (s == null) return ctx;
        SchoolClass sc = resolveStudentClass(s);
        Teacher ct = resolveClassTeacher(s, sc);

        ctx.put("studentName", s.getFullName());
        ctx.put("studentIdCode", s.getStudentId());
        ctx.put("fatherName", s.getFatherName() != null ? s.getFatherName() : "");
        ctx.put("classSection", s.getClassSectionLabel());
        ctx.put("phone", s.getPhone() != null ? s.getPhone() : "");
        ctx.put("classTeacherName", ct != null ? ct.getFullName() : "Class Teacher / Principal");
        ctx.put("classTeacherCode", ct != null && ct.getTeacherId() != null ? ct.getTeacherId() : "");
        ctx.put("todayIso", LocalDate.now().toString());
        return ctx;
    }

    private boolean isTeacherAuthorized(Long teacherId, LeaveRequest lr) {
        if (teacherId == null || lr == null) return false;
        if (lr.getClassTeacher() != null && teacherId.equals(lr.getClassTeacher().getId())) return true;
        if (lr.getSchoolClass() != null && lr.getSchoolClass().getClassTeacher() != null
                && teacherId.equals(lr.getSchoolClass().getClassTeacher().getId())) return true;
        Student s = lr.getStudent();
        return s != null && s.getTeacher() != null && teacherId.equals(s.getTeacher().getId());
    }

    private SchoolClass resolveStudentClass(Student s) {
        if (s.getSchoolClass() != null) return s.getSchoolClass();
        if (schoolClassRepo != null && s.getClassName() != null && !s.getClassName().isBlank()) {
            String sec = s.getSection() != null && !s.getSection().isBlank() ? s.getSection().trim() : "A";
            return schoolClassRepo.findByClassNameAndSectionIgnoreCase(s.getClassName().trim(), sec)
                    .orElse(null);
        }
        return null;
    }

    private Teacher resolveClassTeacher(Student s, SchoolClass sc) {
        if (sc != null && sc.getClassTeacher() != null) return sc.getClassTeacher();
        return s.getTeacher();
    }

    private void notifyTeacherOnLeaveSubmitted(LeaveRequest lr) {
        if (notificationRepo == null || lr.getClassTeacher() == null || lr.getStudent() == null) return;
        try {
            Notification n = new Notification();
            n.setRecipientTeacher(lr.getClassTeacher());
            n.setRecipientRole(Role.TEACHER);
            n.setTargetRole("TEACHER");
            n.setTargetAudience("SPECIFIC_TEACHER");
            n.setActive(true);
            n.setRead(false);
            n.setTitle("Leave Request: " + lr.getStudent().getFullName());
            n.setMessage(lr.getLeaveType() + " (" + lr.getTotalDays() + " day(s): "
                    + formatShortDate(lr.getFromDate()) + " to " + formatShortDate(lr.getToDate()) + ") — "
                    + lr.getSubjectLine());
            n.setSenderName(lr.getStudent().getFullName());
            n.setSenderRole("STUDENT");
            n.setSenderId(lr.getStudent().getStudentId());
            notificationRepo.save(n);
        } catch (Exception ignored) {}
    }

    private void notifyStudentOnDecision(LeaveRequest lr) {
        if (notificationRepo == null || lr.getStudent() == null) return;
        try {
            Notification n = new Notification();
            n.setRecipientStudent(lr.getStudent());
            n.setRecipientRole(Role.STUDENT);
            n.setTargetRole("STUDENT");
            n.setTargetAudience("SPECIFIC_STUDENT");
            n.setActive(true);
            n.setRead(false);
            String verdict = lr.getStatus() == LeaveStatus.APPROVED ? "Approved" : "Disapproved";
            n.setTitle("Leave Application " + verdict);
            String msg = "Your " + lr.getLeaveType() + " request (" + formatShortDate(lr.getFromDate())
                    + " to " + formatShortDate(lr.getToDate()) + ") was " + verdict.toLowerCase()
                    + " by " + (lr.getReviewerName() != null ? lr.getReviewerName() : "Administration") + ".";
            if (lr.getReviewRemarks() != null && !lr.getReviewRemarks().isBlank()) {
                msg += " Remarks: " + lr.getReviewRemarks();
            }
            n.setMessage(msg);
            n.setSenderName(lr.getReviewerName() != null ? lr.getReviewerName() : "Administration");
            n.setSenderRole(lr.getReviewerRole() != null ? lr.getReviewerRole() : "ADMIN");
            notificationRepo.save(n);
        } catch (Exception ignored) {}
    }

    private Map<String, Object> toMap(LeaveRequest lr) {
        Student s = lr.getStudent();
        Teacher ct = lr.getClassTeacher();
        if (ct == null && lr.getSchoolClass() != null) {
            ct = lr.getSchoolClass().getClassTeacher();
        }
        if (ct == null && s != null) {
            ct = s.getTeacher();
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", lr.getId());
        m.put("studentDbId", s != null ? s.getId() : null);
        m.put("studentId", s != null ? s.getStudentId() : "");
        m.put("studentName", s != null ? s.getFullName() : "Student");
        m.put("fatherName", s != null && s.getFatherName() != null ? s.getFatherName() : "");
        m.put("classSection", s != null ? s.getClassSectionLabel() : "");
        m.put("classTeacherName", ct != null ? ct.getFullName() : "Administration / Unassigned");
        m.put("classTeacherCode", ct != null && ct.getTeacherId() != null ? ct.getTeacherId() : "");
        m.put("leaveType", lr.getLeaveType());
        m.put("fromDate", lr.getFromDate() != null ? lr.getFromDate().toString() : "");
        m.put("toDate", lr.getToDate() != null ? lr.getToDate().toString() : "");
        m.put("dateRangeLabel", formatShortDate(lr.getFromDate()) + " – " + formatShortDate(lr.getToDate()));
        m.put("totalDays", lr.getTotalDays() != null ? lr.getTotalDays() : 1);
        m.put("subjectLine", lr.getSubjectLine());
        m.put("reason", lr.getReason());
        m.put("parentContact", lr.getParentContact() != null ? lr.getParentContact() : "");
        m.put("status", lr.getStatus().name());
        m.put("reviewerName", lr.getReviewerName() != null ? lr.getReviewerName() : "");
        m.put("reviewerRole", lr.getReviewerRole() != null ? lr.getReviewerRole() : "");
        m.put("reviewRemarks", lr.getReviewRemarks() != null ? lr.getReviewRemarks() : "");
        m.put("reviewedAt", lr.getReviewedAt() != null ? lr.getReviewedAt().format(DATE_TIME_FMT) : "");
        m.put("createdAt", lr.getCreatedAt() != null ? lr.getCreatedAt().format(DATE_TIME_FMT) : "");
        return m;
    }

    private LocalDate parseDateRequired(String raw, String fieldLabel) {
        if (raw.isEmpty()) {
            throw new IllegalArgumentException(fieldLabel + " is required");
        }
        try {
            return LocalDate.parse(raw);
        } catch (Exception ex) {
            throw new IllegalArgumentException(fieldLabel + " must be a valid YYYY-MM-DD date");
        }
    }

    private String formatShortDate(LocalDate d) {
        return d != null ? d.format(DATE_FMT) : "";
    }

    private String stringVal(Object v) {
        return v != null ? String.valueOf(v).trim() : "";
    }
}
