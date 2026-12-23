package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final SubjectRepository subjectRepo;
    private final SchoolClassService schoolClassService;
    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;
    private final CurrentUserAccessService accessService;

    public AttendanceService(AttendanceRepository attendanceRepo,
                             SchoolClassRepository schoolClassRepo,
                             SubjectRepository subjectRepo,
                             SchoolClassService schoolClassService,
                             StudentRepository studentRepo,
                             TeacherRepository teacherRepo,
                             CurrentUserAccessService accessService) {
        this.attendanceRepo = attendanceRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.subjectRepo = subjectRepo;
        this.schoolClassService = schoolClassService;
        this.studentRepo = studentRepo;
        this.teacherRepo = teacherRepo;
        this.accessService = accessService;
    }

    public record AttendanceMarkItem(Long studentId, AttendanceStatus status) {}

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAccessibleClasses(Long requestedTeacherId) {
        List<SchoolClass> classes;
        if (accessService.isAdmin() && requestedTeacherId == null) {
            classes = schoolClassRepo.findAllWithRelations();
        } else {
            Long tid = accessService.isAdmin() ? requestedTeacherId : accessService.currentTeacherId();
            accessService.requireCanMarkAttendance(tid);
            classes = schoolClassRepo.findByClassTeacherIdWithRelations(tid);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (SchoolClass sc : classes) {
            if (!sc.isActive()) continue;
            int enrolledCount = schoolClassService.resolveStudentsOfClass(sc).size();
            Map<String, Object> m = new HashMap<>();
            m.put("id", sc.getId());
            m.put("className", sc.getClassName());
            m.put("section", sc.getSection());
            m.put("classCode", sc.getClassCode() != null ? sc.getClassCode() : "");
            m.put("displayLabel", sc.getDisplayLabel());
            m.put("enrolledCount", enrolledCount);
            m.put("teacherName", sc.getClassTeacher() != null ? sc.getClassTeacher().getFullName() : "Unassigned");
            m.put("subjects", sc.getSubjects().stream().map(s -> Map.of("id", s.getId(), "subjectName", s.getSubjectName())).toList());
            out.add(m);
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPhotoGridData(Long schoolClassId, LocalDate date, Integer periodNo) {
        int period = (periodNo == null || periodNo < 1) ? 1 : periodNo;
        LocalDate targetDate = date != null ? date : LocalDate.now();
        SchoolClass sc = schoolClassRepo.findByIdWithRelations(schoolClassId)
                .orElseThrow(() -> new NoSuchElementException("Class not found"));

        assertCanAccessClassAttendance(sc);

        List<Student> students = schoolClassService.resolveStudentsOfClass(sc);
        List<Attendance> existing = attendanceRepo.findBySchoolClassDatePeriodWithStudent(schoolClassId, targetDate, period);

        Map<Long, Attendance> existingByStudentId = new HashMap<>();
        boolean locked = false;
        String markedBy = null;
        String markedByName = null;
        for (Attendance a : existing) {
            existingByStudentId.put(a.getStudent().getId(), a);
            if (a.isLocked()) locked = true;
            if (markedBy == null && a.getMarkedBy() != null) markedBy = a.getMarkedBy();
            if (markedByName == null && a.getMarkedByName() != null) markedByName = a.getMarkedByName();
        }

        List<Map<String, Object>> cards = new ArrayList<>();
        int presentCount = 0;
        int absentCount = 0;
        int lateCount = 0;

        for (Student s : students) {
            Attendance rec = existingByStudentId.get(s.getId());
            AttendanceStatus status = rec != null ? rec.getStatus() : AttendanceStatus.PRESENT;
            if (status == AttendanceStatus.PRESENT) presentCount++;
            else if (status == AttendanceStatus.ABSENT) absentCount++;
            else if (status == AttendanceStatus.LATE) lateCount++;

            Map<String, Object> card = new HashMap<>();
            card.put("studentId", s.getId());
            card.put("studentUniqueId", s.getStudentId() != null ? s.getStudentId() : ("STU-" + s.getId()));
            card.put("fullName", s.getFullName());
            card.put("photoUrl", s.getPhotoUrl() != null ? s.getPhotoUrl() : "");
            card.put("status", status.name());
            cards.add(card);
        }

        boolean isAdmin = accessService.isAdmin();
        boolean alreadySubmitted = !existing.isEmpty();

        Map<String, Object> res = new HashMap<>();
        res.put("schoolClassId", sc.getId());
        res.put("className", sc.getClassName());
        res.put("section", sc.getSection());
        res.put("displayLabel", sc.getDisplayLabel());
        res.put("date", targetDate.toString());
        res.put("periodNo", period);
        res.put("alreadySubmitted", alreadySubmitted);
        res.put("locked", locked);
        res.put("canEdit", isAdmin || !locked);
        res.put("isAdmin", isAdmin);
        res.put("markedBy", markedBy);
        res.put("markedByName", markedByName != null ? markedByName : markedBy);
        res.put("students", cards);
        res.put("summary", Map.of(
                "total", cards.size(),
                "present", presentCount,
                "absent", absentCount,
                "late", lateCount
        ));
        return res;
    }

    @Transactional
    public Map<String, Object> submitBatchAttendance(Long schoolClassId,
                                                     LocalDate date,
                                                     Integer periodNo,
                                                     Long subjectId,
                                                     List<AttendanceMarkItem> items) {
        int period = (periodNo == null || periodNo < 1) ? 1 : periodNo;
        LocalDate targetDate = date != null ? date : LocalDate.now();
        SchoolClass sc = schoolClassRepo.findByIdWithRelations(schoolClassId)
                .orElseThrow(() -> new NoSuchElementException("Class not found"));

        assertCanAccessClassAttendance(sc);

        boolean isAdmin = accessService.isAdmin();
        List<Attendance> existing = attendanceRepo.findBySchoolClassDatePeriodWithStudent(schoolClassId, targetDate, period);
        boolean isLocked = existing.stream().anyMatch(Attendance::isLocked);
        if (isLocked && !isAdmin) {
            throw new AccessDeniedException("Attendance for this date and period is locked. Only Admin can unlock or edit.");
        }

        List<Student> classStudents = schoolClassService.resolveStudentsOfClass(sc);
        if (classStudents.isEmpty()) {
            throw new IllegalArgumentException("No students are assigned to " + sc.getDisplayLabel());
        }

        Subject subject = (subjectId != null && subjectRepo != null)
                ? subjectRepo.findById(subjectId).orElse(null)
                : null;

        Map<Long, AttendanceStatus> requestedStatus = new HashMap<>();
        if (items != null) {
            for (AttendanceMarkItem item : items) {
                if (item.studentId() != null) {
                    requestedStatus.put(item.studentId(), item.status() != null ? item.status() : AttendanceStatus.PRESENT);
                }
            }
        }

        Map<Long, Attendance> existingByStudent = new HashMap<>();
        for (Attendance a : existing) {
            existingByStudent.put(a.getStudent().getId(), a);
        }

        String actorId = safeActorId();
        String actorName = safeActorName();
        List<Attendance> toSave = new ArrayList<>();
        Set<Student> affectedStudents = new LinkedHashSet<>();

        int presentCount = 0;
        int absentCount = 0;
        int lateCount = 0;

        for (Student s : classStudents) {
            AttendanceStatus status = requestedStatus.getOrDefault(s.getId(), AttendanceStatus.PRESENT);
            if (status == AttendanceStatus.PRESENT) presentCount++;
            else if (status == AttendanceStatus.ABSENT) absentCount++;
            else if (status == AttendanceStatus.LATE) lateCount++;

            Attendance rec = existingByStudent.getOrDefault(s.getId(), new Attendance());
            rec.setStudent(s);
            rec.setSchoolClass(sc);
            rec.setSubject(subject);
            rec.setAttendanceDate(targetDate);
            rec.setPeriodNo(period);
            rec.setStatus(status);
            rec.setMarkedBy(actorId);
            rec.setMarkedByName(actorName);
            rec.setLocked(true);
            toSave.add(rec);
            affectedStudents.add(s);
        }

        attendanceRepo.saveAll(toSave);
        attendanceRepo.flush();

        for (Student s : affectedStudents) {
            recalculateStudentPercentage(s);
        }

        Map<String, Object> res = new HashMap<>();
        res.put("status", "success");
        res.put("message", "Attendance submitted and locked for " + sc.getDisplayLabel() + " (" + targetDate + ", Period " + period + ")");
        res.put("locked", true);
        res.put("summary", Map.of(
                "total", toSave.size(),
                "present", presentCount,
                "absent", absentCount,
                "late", lateCount
        ));
        return res;
    }

    @Transactional
    public Map<String, Object> setSessionLock(Long schoolClassId, LocalDate date, Integer periodNo, boolean locked) {
        accessService.requireAdmin();
        int period = (periodNo == null || periodNo < 1) ? 1 : periodNo;
        if (date == null) {
            throw new IllegalArgumentException("Date is required");
        }
        int updated = attendanceRepo.updateLockStatus(schoolClassId, date, period, locked);
        return Map.of(
                "status", "success",
                "locked", locked,
                "updatedRecords", updated,
                "message", locked ? "Attendance session locked" : "Attendance session unlocked for teacher editing"
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentMonthlyAttendance(Long studentId, Integer year, Integer month) {
        Student student = studentRepo.findByIdWithTeacher(studentId)
                .orElseThrow(() -> new NoSuchElementException("Student not found"));

        Role role = accessService.currentRole();
        if (role == Role.STUDENT) {
            accessService.requireStudentAccess(studentId);
        } else if (role == Role.TEACHER) {
            Long tid = accessService.currentTeacherId();
            boolean ownsStudent = student.getTeacher() != null && student.getTeacher().getId().equals(tid);
            boolean isClassTeacher = student.getSchoolClass() != null
                    && student.getSchoolClass().getClassTeacher() != null
                    && student.getSchoolClass().getClassTeacher().getId().equals(tid);
            if (!ownsStudent && !isClassTeacher) {
                throw new AccessDeniedException("Teacher is not authorized to view this student's attendance");
            }
        }

        YearMonth ym = (year != null && month != null)
                ? YearMonth.of(year, month)
                : YearMonth.now();
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        long totalAll = attendanceRepo.countByStudent_Id(studentId);
        long presentAll = attendanceRepo.countByStudent_IdAndStatus(studentId, AttendanceStatus.PRESENT);
        long lateAll = attendanceRepo.countByStudent_IdAndStatus(studentId, AttendanceStatus.LATE);
        long absentAll = attendanceRepo.countByStudent_IdAndStatus(studentId, AttendanceStatus.ABSENT);

        int overallPercent;
        boolean hasRecords = totalAll > 0;
        if (hasRecords) {
            overallPercent = (int) Math.round(((presentAll + lateAll) * 100.0) / totalAll);
        } else {
            overallPercent = student.getAttendancePercentage() != null ? student.getAttendancePercentage() : 0;
        }
        boolean below75 = (hasRecords && overallPercent < 75)
                || (!hasRecords && student.getAttendancePercentage() != null && student.getAttendancePercentage() > 0 && student.getAttendancePercentage() < 75);

        List<Attendance> monthRecords = attendanceRepo.findStudentAttendanceBetween(studentId, start, end);
        Map<LocalDate, List<Attendance>> byDay = new LinkedHashMap<>();
        int monthPresent = 0;
        int monthLate = 0;
        int monthAbsent = 0;

        for (Attendance a : monthRecords) {
            byDay.computeIfAbsent(a.getAttendanceDate(), k -> new ArrayList<>()).add(a);
            if (a.getStatus() == AttendanceStatus.PRESENT) monthPresent++;
            else if (a.getStatus() == AttendanceStatus.LATE) monthLate++;
            else if (a.getStatus() == AttendanceStatus.ABSENT) monthAbsent++;
        }

        List<Map<String, Object>> days = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Attendance>> entry : byDay.entrySet()) {
            List<Attendance> list = entry.getValue();
            boolean hasPresent = list.stream().anyMatch(a -> a.getStatus() == AttendanceStatus.PRESENT);
            boolean hasAbsent = list.stream().anyMatch(a -> a.getStatus() == AttendanceStatus.ABSENT);
            boolean hasLate = list.stream().anyMatch(a -> a.getStatus() == AttendanceStatus.LATE);
            String dayStatus;
            if (hasAbsent && !hasPresent && !hasLate) dayStatus = "ABSENT";
            else if (hasLate && !hasAbsent) dayStatus = "LATE";
            else if (hasPresent && !hasAbsent && !hasLate) dayStatus = "PRESENT";
            else dayStatus = "MIXED";

            List<Map<String, Object>> periods = list.stream().map(a -> Map.<String, Object>of(
                    "className", a.getSchoolClass().getDisplayLabel(),
                    "courseCode", a.getSchoolClass().getClassCode() != null ? a.getSchoolClass().getClassCode() : a.getSchoolClass().getDisplayLabel(),
                    "courseName", a.getSchoolClass().getDisplayLabel(),
                    "subjectName", a.getSubject() != null ? a.getSubject().getSubjectName() : "",
                    "periodNo", a.getPeriodNo(),
                    "status", a.getStatus().name()
            )).toList();

            days.add(Map.of(
                    "date", entry.getKey().toString(),
                    "day", entry.getKey().getDayOfMonth(),
                    "dayStatus", dayStatus,
                    "periods", periods
            ));
        }

        int monthTotal = monthRecords.size();
        int monthPercent = monthTotal > 0 ? (int) Math.round(((monthPresent + monthLate) * 100.0) / monthTotal) : 0;

        Map<String, Object> res = new HashMap<>();
        res.put("studentId", studentId);
        res.put("studentName", student.getFullName());
        res.put("year", ym.getYear());
        res.put("month", ym.getMonthValue());
        res.put("monthName", ym.getMonth().name());
        res.put("daysInMonth", ym.lengthOfMonth());
        res.put("firstDayOfWeek", start.getDayOfWeek().getValue());
        res.put("hasRecords", hasRecords);
        res.put("overallPercentage", overallPercent);
        res.put("below75", below75);
        res.put("overall", Map.of(
                "total", totalAll,
                "present", presentAll,
                "late", lateAll,
                "absent", absentAll
        ));
        res.put("monthly", Map.of(
                "total", monthTotal,
                "present", monthPresent,
                "late", monthLate,
                "absent", monthAbsent,
                "percentage", monthPercent
        ));
        res.put("days", days);
        return res;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAdminAttendanceReport(Long schoolClassId, LocalDate startDate, LocalDate endDate) {
        accessService.requireAdmin();
        List<Attendance> allRecords = (schoolClassId != null)
                ? attendanceRepo.findBySchoolClassIdWithRelationsOrderByDateDesc(schoolClassId)
                : attendanceRepo.findAllWithRelationsOrderByDateDesc();

        if (startDate != null || endDate != null) {
            allRecords = allRecords.stream()
                    .filter(a -> (startDate == null || !a.getAttendanceDate().isBefore(startDate))
                            && (endDate == null || !a.getAttendanceDate().isAfter(endDate)))
                    .toList();
        }

        List<SchoolClass> classes = schoolClassRepo.findAllWithRelations();
        Map<Long, List<Attendance>> byClass = new LinkedHashMap<>();
        for (Attendance a : allRecords) {
            byClass.computeIfAbsent(a.getSchoolClass().getId(), k -> new ArrayList<>()).add(a);
        }

        List<Map<String, Object>> classReports = new ArrayList<>();
        for (SchoolClass sc : classes) {
            if (schoolClassId != null && !sc.getId().equals(schoolClassId)) continue;
            List<Attendance> recs = byClass.getOrDefault(sc.getId(), Collections.emptyList());
            long present = recs.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
            long late = recs.stream().filter(a -> a.getStatus() == AttendanceStatus.LATE).count();
            long absent = recs.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();
            long total = recs.size();
            int rate = total > 0 ? (int) Math.round(((present + late) * 100.0) / total) : 0;

            Map<String, Object> cm = new HashMap<>();
            cm.put("schoolClassId", sc.getId());
            cm.put("classCode", sc.getClassCode() != null ? sc.getClassCode() : sc.getDisplayLabel());
            cm.put("displayLabel", sc.getDisplayLabel());
            cm.put("teacherName", sc.getClassTeacher() != null ? sc.getClassTeacher().getFullName() : "Unassigned");
            cm.put("enrolledCount", schoolClassService.resolveStudentsOfClass(sc).size());
            cm.put("totalRecords", total);
            cm.put("present", present);
            cm.put("late", late);
            cm.put("absent", absent);
            cm.put("attendanceRate", rate);
            classReports.add(cm);
        }

        Map<String, List<Attendance>> sessionMap = new LinkedHashMap<>();
        for (Attendance a : allRecords) {
            String key = a.getSchoolClass().getId() + "|" + a.getAttendanceDate() + "|" + a.getPeriodNo();
            sessionMap.computeIfAbsent(key, k -> new ArrayList<>()).add(a);
        }

        List<Map<String, Object>> sessions = new ArrayList<>();
        for (List<Attendance> list : sessionMap.values()) {
            Attendance first = list.get(0);
            long present = list.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
            long late = list.stream().filter(a -> a.getStatus() == AttendanceStatus.LATE).count();
            long absent = list.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();
            boolean locked = list.stream().anyMatch(Attendance::isLocked);

            Map<String, Object> sm = new HashMap<>();
            sm.put("schoolClassId", first.getSchoolClass().getId());
            sm.put("classCode", first.getSchoolClass().getClassCode());
            sm.put("displayLabel", first.getSchoolClass().getDisplayLabel());
            sm.put("date", first.getAttendanceDate().toString());
            sm.put("periodNo", first.getPeriodNo());
            sm.put("markedBy", first.getMarkedBy() != null ? first.getMarkedBy() : "");
            sm.put("markedByName", first.getMarkedByName() != null ? first.getMarkedByName() : (first.getMarkedBy() != null ? first.getMarkedBy() : ""));
            sm.put("present", present);
            sm.put("late", late);
            sm.put("absent", absent);
            sm.put("total", list.size());
            sm.put("locked", locked);
            sessions.add(sm);
        }

        Map<Long, List<Attendance>> byStudent = new LinkedHashMap<>();
        for (Attendance a : allRecords) {
            byStudent.computeIfAbsent(a.getStudent().getId(), k -> new ArrayList<>()).add(a);
        }
        List<Map<String, Object>> lowAttendanceStudents = new ArrayList<>();
        for (List<Attendance> recs : byStudent.values()) {
            Student s = recs.get(0).getStudent();
            long present = recs.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
            long late = recs.stream().filter(a -> a.getStatus() == AttendanceStatus.LATE).count();
            long total = recs.size();
            int pct = total > 0 ? (int) Math.round(((present + late) * 100.0) / total) : 0;
            if (total > 0 && pct < 75) {
                lowAttendanceStudents.add(Map.of(
                        "id", s.getId(),
                        "studentId", s.getStudentId() != null ? s.getStudentId() : "",
                        "fullName", s.getFullName(),
                        "classSection", s.getClassSectionLabel(),
                        "percentage", pct,
                        "attended", present + late,
                        "total", total
                ));
            }
        }

        long overallPresent = allRecords.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
        long overallLate = allRecords.stream().filter(a -> a.getStatus() == AttendanceStatus.LATE).count();
        int overallRate = allRecords.isEmpty() ? 0 : (int) Math.round(((overallPresent + overallLate) * 100.0) / allRecords.size());

        return Map.of(
                "overallRate", overallRate,
                "totalRecords", allRecords.size(),
                "classReports", classReports,
                "sessions", sessions,
                "lowAttendanceStudents", lowAttendanceStudents
        );
    }

    public void recalculateStudentPercentage(Student student) {
        long total = attendanceRepo.countByStudent_Id(student.getId());
        if (total == 0) return;
        long present = attendanceRepo.countByStudent_IdAndStatus(student.getId(), AttendanceStatus.PRESENT);
        long late = attendanceRepo.countByStudent_IdAndStatus(student.getId(), AttendanceStatus.LATE);
        int pct = (int) Math.round(((present + late) * 100.0) / total);
        student.setAttendancePercentage(pct);
        studentRepo.save(student);
    }

    private void assertCanAccessClassAttendance(SchoolClass sc) {
        if (accessService.isAdmin()) return;
        Long tid = accessService.currentTeacherId();
        accessService.requireCanMarkAttendance(tid);
        if (sc.getClassTeacher() == null || !sc.getClassTeacher().getId().equals(tid)) {
            throw new AccessDeniedException("Teachers may mark attendance only for their assigned classes");
        }
    }

    private String safeActorId() {
        try { return accessService.userId(); } catch (Exception e) { return "ADM001"; }
    }

    private String safeActorName() {
        try {
            if (accessService.isAdmin()) return "Administration";
            Long tid = accessService.currentTeacherId();
            return teacherRepo.findById(tid).map(Teacher::getFullName).filter(n -> !n.isBlank()).orElse("Teacher");
        } catch (Exception e) {
            return "Teacher";
        }
    }
}
