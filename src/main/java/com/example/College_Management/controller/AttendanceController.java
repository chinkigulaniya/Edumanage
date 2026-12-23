package com.example.College_Management.controller;

import com.example.College_Management.entity.AttendanceStatus;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.service.AttendanceService;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@Controller
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final CurrentUserAccessService accessService;
    private final TeacherRepository teacherRepo;

    public AttendanceController(AttendanceService attendanceService,
                                CurrentUserAccessService accessService,
                                TeacherRepository teacherRepo) {
        this.attendanceService = attendanceService;
        this.accessService = accessService;
        this.teacherRepo = teacherRepo;
    }

    public record AttendanceEntryDto(Long studentId, AttendanceStatus status) {}

    public record BatchAttendanceRequest(
            Long schoolClassId,
            Long courseId,
            Long subjectId,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Integer periodNo,
            List<AttendanceEntryDto> records
    ) {}

    public record SessionLockRequest(
            Long schoolClassId,
            Long courseId,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Integer periodNo
    ) {}

    @GetMapping("/teacher/{teacherId}/attendance")
    public String teacherAttendancePage(@PathVariable Long teacherId, Model model) {
        accessService.requireCanMarkAttendance(teacherId);
        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new NoSuchElementException("Teacher not found"));

        model.addAttribute("teacher", teacher);
        model.addAttribute("teacherId", teacherId);
        model.addAttribute("schoolClasses", attendanceService.getAccessibleClasses(teacherId));
        model.addAttribute("today", LocalDate.now().toString());
        model.addAttribute("isAdmin", accessService.isAdmin());
        return "admin/teacher-attendance";
    }

    @GetMapping({"/api/attendance/classes", "/api/attendance/courses"})
    @ResponseBody
    public List<Map<String, Object>> accessibleClasses(@RequestParam(required = false) Long teacherId) {
        return attendanceService.getAccessibleClasses(teacherId);
    }

    @GetMapping("/api/attendance/grid")
    @ResponseBody
    public Map<String, Object> getPhotoGrid(
            @RequestParam(required = false) Long schoolClassId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false, defaultValue = "1") Integer periodNo
    ) {
        Long resolvedClassId = schoolClassId != null ? schoolClassId : courseId;
        if (resolvedClassId == null) {
            throw new IllegalArgumentException("schoolClassId is required");
        }
        return attendanceService.getPhotoGridData(resolvedClassId, date, periodNo);
    }

    @PostMapping("/api/attendance/submit")
    @ResponseBody
    public Map<String, Object> submitBatchAttendance(@RequestBody BatchAttendanceRequest request) {
        Long resolvedClassId = request.schoolClassId() != null ? request.schoolClassId() : request.courseId();
        if (resolvedClassId == null) {
            throw new IllegalArgumentException("schoolClassId is required");
        }
        List<AttendanceService.AttendanceMarkItem> items = request.records() == null
                ? List.of()
                : request.records().stream()
                .map(r -> new AttendanceService.AttendanceMarkItem(r.studentId(), r.status()))
                .toList();
        return attendanceService.submitBatchAttendance(
                resolvedClassId, request.date(), request.periodNo(), request.subjectId(), items
        );
    }

    @PostMapping("/api/attendance/unlock")
    @ResponseBody
    public Map<String, Object> unlockAttendance(@RequestBody SessionLockRequest request) {
        Long resolvedClassId = request.schoolClassId() != null ? request.schoolClassId() : request.courseId();
        return attendanceService.setSessionLock(resolvedClassId, request.date(), request.periodNo(), false);
    }

    @PostMapping("/api/attendance/lock")
    @ResponseBody
    public Map<String, Object> lockAttendance(@RequestBody SessionLockRequest request) {
        Long resolvedClassId = request.schoolClassId() != null ? request.schoolClassId() : request.courseId();
        return attendanceService.setSessionLock(resolvedClassId, request.date(), request.periodNo(), true);
    }

    @GetMapping("/api/attendance/student/{studentId}/monthly")
    @ResponseBody
    public Map<String, Object> getStudentMonthlyAttendance(
            @PathVariable Long studentId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        return attendanceService.getStudentMonthlyAttendance(studentId, year, month);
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
