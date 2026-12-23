package com.example.College_Management.service;

import com.example.College_Management.dto.AdminNotificationRequest;
import com.example.College_Management.dto.NotificationResponse;
import com.example.College_Management.dto.TeacherNotificationRequest;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class NotificationService {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a");

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final CurrentUserAccessService accessService;
    private final NotificationRealtimeService realtimeService;
    private final SchoolClassRepository schoolClassRepository;
    private final SchoolClassService schoolClassService;
    private final NotificationReadRepository notificationReadRepository;

    @Autowired
    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferenceRepository,
                               StudentRepository studentRepository,
                               TeacherRepository teacherRepository,
                               CurrentUserAccessService accessService,
                               NotificationRealtimeService realtimeService,
                               SchoolClassRepository schoolClassRepository,
                               SchoolClassService schoolClassService,
                               NotificationReadRepository notificationReadRepository) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.accessService = accessService;
        this.realtimeService = realtimeService;
        this.schoolClassRepository = schoolClassRepository;
        this.schoolClassService = schoolClassService;
        this.notificationReadRepository = notificationReadRepository;
    }

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferenceRepository,
                               StudentRepository studentRepository,
                               TeacherRepository teacherRepository,
                               CurrentUserAccessService accessService,
                               NotificationRealtimeService realtimeService) {
        this(notificationRepository, preferenceRepository, studentRepository, teacherRepository, accessService,
                realtimeService, null, null, null);
    }

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferenceRepository,
                               StudentRepository studentRepository,
                               TeacherRepository teacherRepository,
                               CurrentUserAccessService accessService) {
        this(notificationRepository, preferenceRepository, studentRepository, teacherRepository, accessService,
                new NotificationRealtimeService(), null, null, null);
    }

    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter subscribeStream() {
        return subscribeStream(null, null);
    }

    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter subscribeStream(Long requestedTeacherId,
                                                                                             Long requestedStudentId) {
        EffectiveScope scope = resolveEffectiveScope(requestedTeacherId, requestedStudentId);
        if (scope.role() == Role.ADMIN) {
            return realtimeService.registerAdmin();
        } else if (scope.role() == Role.TEACHER) {
            return realtimeService.registerTeacher(scope.userId());
        } else if (scope.role() == Role.STUDENT) {
            return realtimeService.registerStudent(scope.userId());
        }
        throw new AccessDeniedException("Unauthorized to subscribe to notification stream");
    }

    @Transactional
    public int sendToAllByAdmin(String message, NotificationAudience audience) {
        return sendByAdmin(new AdminNotificationRequest(null, message, audience, null, null, null, null, null));
    }

    @Transactional
    public int sendByAdmin(AdminNotificationRequest request) {
        accessService.requireAdmin();
        String title = request.title() != null && !request.title().isBlank() ? request.title().trim() : "Announcement";
        String message = request.message().trim();
        NotificationAudience audience = request.audience();
        List<Notification> notifications = new ArrayList<>();

        String senderName = "Administration";
        try {
            String name = accessService.currentDisplayName();
            if (name != null && !name.isBlank()) senderName = name.trim();
        } catch (Exception ignored) {}

        String senderId = "ADM001";
        try {
            String uid = accessService.userId();
            if (uid != null && !uid.isBlank()) senderId = uid;
        } catch (Exception ignored) {}

        int dispatchedCount = 0;

        switch (audience) {
            case ALL -> {
                List<Student> allStudents = studentRepository.findAll();
                List<Teacher> allTeachers = teacherRepository.findAll();
                if (!allStudents.isEmpty() || !allTeachers.isEmpty()) {
                    for (Student student : allStudents) {
                        notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                                senderName, "ADMIN", senderId, "ALL", "ALL", null, null, null));
                    }
                    for (Teacher teacher : allTeachers) {
                        notifications.add(createNotification(null, teacher, Role.TEACHER, title, message,
                                senderName, "ADMIN", senderId, "ALL", "ALL", null, null, null));
                    }
                    dispatchedCount = notifications.size();
                } else {
                    // Store broadcast row so future Teachers/Students immediately see it
                    notifications.add(createNotification(null, null, (Role) null, title, message,
                            senderName, "ADMIN", senderId, "ALL", "ALL", null, null, null));
                    dispatchedCount = 1;
                }
            }
            case STUDENTS, ALL_STUDENTS -> {
                List<Student> allStudents = studentRepository.findAll();
                if (!allStudents.isEmpty()) {
                    for (Student student : allStudents) {
                        notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                                senderName, "ADMIN", senderId, "ALL_STUDENTS", "STUDENT", null, null, null));
                    }
                    dispatchedCount = allStudents.size();
                } else {
                    notifications.add(createNotification(null, null, Role.STUDENT, title, message,
                            senderName, "ADMIN", senderId, "ALL_STUDENTS", "STUDENT", null, null, null));
                    dispatchedCount = 1;
                }
            }
            case TEACHERS, ALL_TEACHERS -> {
                List<Teacher> allTeachers = teacherRepository.findAll();
                if (!allTeachers.isEmpty()) {
                    for (Teacher teacher : allTeachers) {
                        notifications.add(createNotification(null, teacher, Role.TEACHER, title, message,
                                senderName, "ADMIN", senderId, "ALL_TEACHERS", "TEACHER", null, null, null));
                    }
                    dispatchedCount = allTeachers.size();
                } else {
                    notifications.add(createNotification(null, null, Role.TEACHER, title, message,
                            senderName, "ADMIN", senderId, "ALL_TEACHERS", "TEACHER", null, null, null));
                    dispatchedCount = 1;
                }
            }
            case CLASS_SECTION, COURSE -> {
                SchoolClass sc = null;
                String targetClassName = request.className() != null ? request.className().trim() : null;
                String targetSection = request.section() != null && !request.section().isBlank()
                        ? request.section().trim().toUpperCase()
                        : "ALL";

                if (request.schoolClassId() != null && schoolClassRepository != null) {
                    sc = schoolClassRepository.findByIdWithRelations(request.schoolClassId())
                            .orElseThrow(() -> new NoSuchElementException("Class not found"));
                    targetClassName = sc.getClassName();
                    targetSection = sc.getSection();
                }
                if (targetClassName == null || targetClassName.isBlank()) {
                    throw new IllegalArgumentException("Class & Section selection is required");
                }

                // Store shared class-targeted notification row (filtered dynamically by active, targetRole, className, section)
                Notification sharedClassNotice = createNotification(
                        null, null, Role.STUDENT, title, message,
                        senderName, "ADMIN", senderId,
                        "CLASS_SECTION", "STUDENT", targetClassName, targetSection, sc != null ? sc.getId() : null
                );
                notifications.add(sharedClassNotice);

                // Count & push SSE realtime to matching students
                List<Student> classStudents = resolveTargetStudents(sc, targetClassName, targetSection);
                dispatchedCount = Math.max(classStudents.size(), 1);
            }
            case SPECIFIC_STUDENT -> {
                if (request.recipientStudentId() == null) {
                    throw new IllegalArgumentException("recipientStudentId is required for SPECIFIC_STUDENT audience");
                }
                Student student = studentRepository.findById(request.recipientStudentId())
                        .orElseThrow(() -> new NoSuchElementException("Student not found"));
                notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                        senderName, "ADMIN", senderId, "SPECIFIC_STUDENT", "STUDENT",
                        student.getClassName(), student.getSection(),
                        student.getSchoolClass() != null ? student.getSchoolClass().getId() : null));
                dispatchedCount = 1;
            }
            case SPECIFIC_TEACHER -> {
                if (request.recipientTeacherId() == null) {
                    throw new IllegalArgumentException("recipientTeacherId is required for SPECIFIC_TEACHER audience");
                }
                Teacher teacher = teacherRepository.findById(request.recipientTeacherId())
                        .orElseThrow(() -> new NoSuchElementException("Teacher not found"));
                notifications.add(createNotification(null, teacher, Role.TEACHER, title, message,
                        senderName, "ADMIN", senderId, "SPECIFIC_TEACHER", "TEACHER", null, null, null));
                dispatchedCount = 1;
            }
        }

        List<Notification> saved = notificationRepository.saveAll(notifications);
        dispatchRealtime(saved);
        return dispatchedCount;
    }

    @Transactional
    public int sendToStudentsByTeacher(String message, List<Long> requestedStudentIds) {
        return sendByTeacher(new TeacherNotificationRequest(null, message, requestedStudentIds, false));
    }

    @Transactional
    public int sendByTeacher(TeacherNotificationRequest request) {
        Role role = accessService.currentRole();
        Long teacherId;
        Teacher currentTeacher;

        if (role == Role.ADMIN) {
            if (request.teacherId() != null) {
                teacherId = request.teacherId();
            } else {
                try {
                    teacherId = accessService.currentTeacherId();
                } catch (Exception e) {
                    teacherId = null;
                }
            }
            if (teacherId == null) {
                throw new AccessDeniedException("Teacher ID is required when sending notification from teacher dashboard");
            }
            currentTeacher = teacherRepository.findById(teacherId)
                    .orElseThrow(() -> new AccessDeniedException("Teacher not found"));
        } else {
            teacherId = accessService.currentTeacherId();
            if (request.teacherId() != null && !request.teacherId().equals(teacherId)) {
                throw new AccessDeniedException("Teachers may only send notifications on their own behalf");
            }
            currentTeacher = teacherRepository.findById(teacherId)
                    .orElseThrow(() -> new AccessDeniedException("Authenticated teacher was not found"));
            if (!currentTeacher.isCanPostNotices()) {
                throw new AccessDeniedException("You do not have permission to post notices");
            }
        }

        String senderName = buildTeacherDisplayName(currentTeacher);
        String senderId = currentTeacher.getTeacherId();
        String title = request.title() != null && !request.title().isBlank() ? request.title().trim() : "Teacher Notice";
        String message = request.message().trim();

        List<Notification> notifications = new ArrayList<>();
        int recipientCount = 0;
        String targetAudience = "MY_STUDENTS";
        String targetRole = "STUDENT";
        String targetClassName = null;
        String targetSection = null;
        Long targetClassId = null;

        if (Boolean.TRUE.equals(request.sendToAll())) {
            if (role != Role.ADMIN && (!currentTeacher.isCanBroadcastToAllStudents() || !currentTeacher.isCanBroadcastToAllTeachers())) {
                throw new AccessDeniedException("You do not have permission to send notifications to everyone");
            }
            targetAudience = "ALL";
            targetRole = "ALL";
            List<Student> allStudents = studentRepository.findAll();
            for (Student student : allStudents) {
                notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                        senderName, "TEACHER", senderId, targetAudience, targetRole, null, null, null));
            }
            List<Teacher> allTeachers = teacherRepository.findAll();
            for (Teacher teacher : allTeachers) {
                notifications.add(createNotification(null, teacher, Role.TEACHER, title, message,
                        senderName, "TEACHER", senderId, targetAudience, targetRole, null, null, null));
            }
            recipientCount = allStudents.size() + allTeachers.size();
        } else if (Boolean.TRUE.equals(request.sendToAllTeachers())) {
            if (role != Role.ADMIN && !currentTeacher.isCanBroadcastToAllTeachers()) {
                throw new AccessDeniedException("You do not have permission to send notifications to all teachers");
            }
            targetAudience = "ALL_TEACHERS";
            targetRole = "TEACHER";
            List<Teacher> allTeachers = teacherRepository.findAll();
            for (Teacher teacher : allTeachers) {
                notifications.add(createNotification(null, teacher, Role.TEACHER, title, message,
                        senderName, "TEACHER", senderId, targetAudience, targetRole, null, null, null));
            }
            recipientCount = allTeachers.size();
        } else if (Boolean.TRUE.equals(request.sendToAllStudents())) {
            if (role != Role.ADMIN && !currentTeacher.isCanBroadcastToAllStudents()) {
                throw new AccessDeniedException("You do not have permission to send notifications to all students");
            }
            targetAudience = "ALL_STUDENTS";
            targetRole = "STUDENT";
            List<Student> allStudents = studentRepository.findAll();
            for (Student student : allStudents) {
                notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                        senderName, "TEACHER", senderId, targetAudience, targetRole, null, null, null));
            }
            recipientCount = allStudents.size();
        } else if (request.courseId() != null) {
            targetAudience = "CLASS_SECTION";
            targetRole = "STUDENT";
            targetClassId = request.courseId();
            if (schoolClassRepository == null || schoolClassService == null) {
                throw new IllegalStateException("SchoolClass services are not configured");
            }
            SchoolClass sc = schoolClassRepository.findByIdWithRelations(targetClassId)
                    .orElseThrow(() -> new NoSuchElementException("Class not found"));
            if (role != Role.ADMIN && (sc.getClassTeacher() == null || !teacherId.equals(sc.getClassTeacher().getId()))) {
                throw new AccessDeniedException("Teachers may notify only students in their assigned classes");
            }
            targetClassName = sc.getClassName();
            targetSection = sc.getSection();
            List<Student> classStudents = schoolClassService.resolveStudentsOfClass(sc);
            if (classStudents.isEmpty()) {
                throw new IllegalArgumentException("No students are assigned to " + sc.getDisplayLabel());
            }
            for (Student student : classStudents) {
                notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                        senderName, "TEACHER", senderId, targetAudience, targetRole, targetClassName, targetSection, targetClassId));
            }
            recipientCount = classStudents.size();
        } else {
            if (request.studentIds() == null || request.studentIds().isEmpty()) {
                throw new IllegalArgumentException("No recipient students specified");
            }
            Set<Long> uniqueIds = new HashSet<>(request.studentIds());
            List<Student> students = studentRepository.findAllById(uniqueIds);
            if (students.size() != uniqueIds.size()) {
                throw new AccessDeniedException("One or more students do not exist");
            }
            for (Student student : students) {
                boolean directAssigned = student.getTeacher() != null && teacherId.equals(student.getTeacher().getId());
                boolean classAssigned = student.getSchoolClass() != null && student.getSchoolClass().getClassTeacher() != null
                        && teacherId.equals(student.getSchoolClass().getClassTeacher().getId());
                if (!directAssigned && !classAssigned) {
                    throw new AccessDeniedException("Teachers may notify only their assigned students");
                }
                notifications.add(createNotification(student, null, Role.STUDENT, title, message,
                        senderName, "TEACHER", senderId, targetAudience, targetRole,
                        student.getClassName(), student.getSection(),
                        student.getSchoolClass() != null ? student.getSchoolClass().getId() : null));
            }
            recipientCount = students.size();
        }

        // Whenever a Teacher sends a notification, Admin also receives an alert copy
        Notification adminNotification = createNotification(null, null, Role.ADMIN, title, message,
                senderName, "TEACHER", senderId, targetAudience, "ADMIN", targetClassName, targetSection, targetClassId);
        notifications.add(adminNotification);

        List<Notification> saved = notificationRepository.saveAll(notifications);
        dispatchRealtime(saved);
        return recipientCount;
    }

    private List<Student> resolveTargetStudents(SchoolClass sc, String className, String section) {
        if (sc != null && schoolClassService != null) {
            return schoolClassService.resolveStudentsOfClass(sc);
        }
        if (className == null || className.isBlank()) return List.of();
        if (section == null || section.isBlank() || "ALL".equalsIgnoreCase(section)) {
            return studentRepository.findByClassNameIgnoreCase(className.trim());
        }
        return studentRepository.findByClassNameAndSectionIgnoreCase(className.trim(), section.trim());
    }

    private String buildTeacherDisplayName(Teacher teacher) {
        if (teacher == null) return "Teacher";
        String fn = teacher.getFirstName() != null ? teacher.getFirstName().trim() : "";
        String ln = teacher.getLastName() != null ? teacher.getLastName().trim() : "";
        String full = (fn + " " + ln).trim();
        return !full.isEmpty() ? full : "Teacher";
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getMine() {
        return getMine(null, null);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getMine(Long requestedTeacherId, Long requestedStudentId) {
        EffectiveScope scope = resolveEffectiveScope(requestedTeacherId, requestedStudentId);
        List<Notification> list = notificationsForScope(scope);

        Set<Long> sharedReadIds = Collections.emptySet();
        if (scope.role() != Role.ADMIN && notificationReadRepository != null) {
            sharedReadIds = notificationReadRepository.findReadNotificationIds(scope.role().name(), scope.userId());
        }

        final Set<Long> readIds = sharedReadIds;
        return list.stream().map(n -> {
            NotificationResponse base = toResponseForRecipient(n, scope.role());
            boolean isShared = n.getRecipientStudent() == null && n.getRecipientTeacher() == null && scope.role() != Role.ADMIN;
            boolean effectiveRead = isShared ? (n.getId() != null && readIds.contains(n.getId())) : base.read();
            return new NotificationResponse(
                    base.id(), base.title(), base.message(), base.senderName(), base.senderRole(),
                    base.senderId(), base.createdAt(), base.formattedTime(), effectiveRead,
                    n.getTargetRole(), n.getTargetClassName(), n.getTargetSection()
            );
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getSentByAdminHistory() {
        accessService.requireAdmin();
        List<Notification> all = notificationRepository.findByActiveTrueOrderByCreatedAtDesc();
        Map<String, Notification> deduped = new LinkedHashMap<>();
        for (Notification n : all) {
            if (!"ADMIN".equalsIgnoreCase(n.getSenderRole())) continue;
            String key = (n.getTitle() + "|" + n.getMessage() + "|" + n.getTargetAudience() + "|"
                    + n.getTargetRole() + "|" + n.getTargetClassName() + "|" + n.getTargetSection()
                    + "|" + (n.getCreatedAt() != null ? n.getCreatedAt().withNano(0) : ""));
            deduped.putIfAbsent(key, n);
        }
        return deduped.values().stream()
                .map(n -> toResponseForRecipient(n, Role.ADMIN))
                .toList();
    }

    @Transactional
    public NotificationResponse markRead(Long notificationId) {
        return markRead(notificationId, null, null);
    }

    @Transactional
    public NotificationResponse markRead(Long notificationId, Long requestedTeacherId, Long requestedStudentId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NoSuchElementException("Notification not found"));
        EffectiveScope scope = resolveEffectiveScope(requestedTeacherId, requestedStudentId);
        assertScopeOwns(scope, notification);

        boolean isShared = scope.role() != Role.ADMIN
                && notification.getRecipientStudent() == null
                && notification.getRecipientTeacher() == null;

        if (isShared) {
            if (notificationReadRepository != null
                    && !notificationReadRepository.existsByNotification_IdAndUserRoleAndUserId(notificationId, scope.role().name(), scope.userId())) {
                NotificationRead nr = new NotificationRead();
                nr.setNotification(notification);
                nr.setUserRole(scope.role().name());
                nr.setUserId(scope.userId());
                notificationReadRepository.save(nr);
            }
            NotificationResponse base = toResponseForRecipient(notification, scope.role());
            return new NotificationResponse(
                    base.id(), base.title(), base.message(), base.senderName(), base.senderRole(),
                    base.senderId(), base.createdAt(), base.formattedTime(), true,
                    notification.getTargetRole(), notification.getTargetClassName(), notification.getTargetSection()
            );
        }

        notification.setRead(true);
        return toResponseForRecipient(notificationRepository.save(notification), scope.role());
    }

    @Transactional
    public int markAllRead() {
        return markAllRead(null, null);
    }

    @Transactional
    public int markAllRead(Long requestedTeacherId, Long requestedStudentId) {
        EffectiveScope scope = resolveEffectiveScope(requestedTeacherId, requestedStudentId);
        if (scope.role() == Role.ADMIN) {
            return notificationRepository.markAllReadForAdmin();
        }
        int updated = (scope.role() == Role.STUDENT)
                ? notificationRepository.markAllReadForStudent(scope.userId())
                : notificationRepository.markAllReadForTeacher(scope.userId());

        if (notificationReadRepository != null) {
            Set<Long> alreadyRead = notificationReadRepository.findReadNotificationIds(scope.role().name(), scope.userId());
            List<NotificationRead> toSave = new ArrayList<>();
            for (Notification n : notificationsForScope(scope)) {
                if (n.getRecipientStudent() == null && n.getRecipientTeacher() == null
                        && n.getId() != null && !alreadyRead.contains(n.getId())) {
                    NotificationRead nr = new NotificationRead();
                    nr.setNotification(n);
                    nr.setUserRole(scope.role().name());
                    nr.setUserId(scope.userId());
                    toSave.add(nr);
                }
            }
            if (!toSave.isEmpty()) {
                notificationReadRepository.saveAll(toSave);
                updated += toSave.size();
            }
        }
        return updated;
    }

    @Transactional(readOnly = true)
    public boolean soundEnabled() {
        Role role = accessService.currentRole();
        if (role == Role.ADMIN) {
            return preferenceRepository.findByRecipientRoleAndUserId(Role.ADMIN, 0L)
                    .map(NotificationPreference::isSoundEnabled).orElse(false);
        }
        UserKey user = currentRecipient();
        return preferenceRepository.findByRecipientRoleAndUserId(user.role(), user.id())
                .map(NotificationPreference::isSoundEnabled).orElse(false);
    }

    @Transactional
    public boolean setSoundEnabled(boolean enabled) {
        Role role = accessService.currentRole();
        Long uid = (role == Role.ADMIN) ? 0L : currentRecipient().id();
        NotificationPreference preference = preferenceRepository
                .findByRecipientRoleAndUserId(role, uid)
                .orElseGet(NotificationPreference::new);
        preference.setRecipientRole(role);
        preference.setUserId(uid);
        preference.setSoundEnabled(enabled);
        return preferenceRepository.save(preference).isSoundEnabled();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> teacherRecipients() {
        return teacherRecipients(null);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> teacherRecipients(Long requestedTeacherId) {
        Role role = accessService.currentRole();
        Long teacherId;
        if (role == Role.ADMIN) {
            if (requestedTeacherId != null) {
                teacherId = requestedTeacherId;
            } else {
                return studentRepository.findAll().stream()
                        .map(student -> Map.<String, Object>of(
                                "id", student.getId(),
                                "studentId", student.getStudentId() != null ? student.getStudentId() : "",
                                "name", student.getFullName()))
                        .toList();
            }
        } else {
            teacherId = accessService.currentTeacherId();
            if (requestedTeacherId != null && !requestedTeacherId.equals(teacherId)) {
                throw new AccessDeniedException("Unauthorized to view recipients for another teacher");
            }
        }
        return studentRepository.findByTeacherId(teacherId).stream()
                .map(student -> Map.<String, Object>of(
                        "id", student.getId(),
                        "studentId", student.getStudentId() != null ? student.getStudentId() : "",
                        "name", student.getFullName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTeacherNotificationInfo() {
        return getTeacherNotificationInfo(null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTeacherNotificationInfo(Long requestedTeacherId) {
        Role role = accessService.currentRole();
        Long teacherId;
        if (role == Role.ADMIN) {
            if (requestedTeacherId != null) {
                teacherId = requestedTeacherId;
            } else {
                return Map.of(
                        "teacherId", "ADM001",
                        "teacherName", "Administration",
                        "canPostNotices", true,
                        "canBroadcast", true,
                        "canBroadcastToAllStudents", true,
                        "canBroadcastToAllTeachers", true
                );
            }
        } else {
            teacherId = accessService.currentTeacherId();
            if (requestedTeacherId != null && !requestedTeacherId.equals(teacherId)) {
                throw new AccessDeniedException("Unauthorized to view info for another teacher");
            }
        }
        Teacher teacher = teacherRepository.findById(teacherId)
                .orElseThrow(() -> new AccessDeniedException("Teacher not found"));
        String name = buildTeacherDisplayName(teacher);
        return Map.of(
                "teacherId", teacher.getTeacherId() != null ? teacher.getTeacherId() : "TEACHER",
                "teacherName", name,
                "canPostNotices", teacher.isCanPostNotices(),
                "canBroadcast", teacher.isCanBroadcastToAllStudents(),
                "canBroadcastToAllStudents", teacher.isCanBroadcastToAllStudents(),
                "canBroadcastToAllTeachers", teacher.isCanBroadcastToAllTeachers()
        );
    }

    private void dispatchRealtime(List<Notification> notifications) {
        if (realtimeService == null || notifications == null) return;
        for (Notification n : notifications) {
            if (n.getRecipientStudent() != null) {
                realtimeService.dispatchNotificationToStudent(
                        n.getRecipientStudent().getId(),
                        toResponseForRecipient(n, Role.STUDENT)
                );
            } else if (n.getRecipientTeacher() != null) {
                realtimeService.dispatchNotificationToTeacher(
                        n.getRecipientTeacher().getId(),
                        toResponseForRecipient(n, Role.TEACHER)
                );
            } else if (n.getRecipientRole() == Role.ADMIN || n.getEffectiveRecipientRole() == Role.ADMIN) {
                if ("ADMIN".equalsIgnoreCase(n.getRecipientRoleString())) {
                    realtimeService.dispatchNotificationToAdmin(toResponseForRecipient(n, Role.ADMIN));
                }
            } else if (n.getTargetRole() != null) {
                if ("ALL".equalsIgnoreCase(n.getTargetRole()) || "STUDENT".equalsIgnoreCase(n.getTargetRole())) {
                    SchoolClass sc = (n.getTargetSchoolClassId() != null && schoolClassRepository != null)
                            ? schoolClassRepository.findByIdWithRelations(n.getTargetSchoolClassId()).orElse(null)
                            : null;
                    List<Student> targets = (n.getTargetClassName() == null || n.getTargetClassName().isBlank())
                            ? studentRepository.findAll()
                            : resolveTargetStudents(sc, n.getTargetClassName(), n.getTargetSection());
                    for (Student st : targets) {
                        realtimeService.dispatchNotificationToStudent(st.getId(), toResponseForRecipient(n, Role.STUDENT));
                    }
                }
                if ("ALL".equalsIgnoreCase(n.getTargetRole()) || "TEACHER".equalsIgnoreCase(n.getTargetRole())) {
                    for (Teacher t : teacherRepository.findAll()) {
                        realtimeService.dispatchNotificationToTeacher(t.getId(), toResponseForRecipient(n, Role.TEACHER));
                    }
                }
            }
        }
    }

    private List<Notification> notificationsForScope(EffectiveScope scope) {
        if (scope.role() == Role.ADMIN) {
            return notificationRepository.findAdminNotificationsOrderByCreatedAtDesc();
        }
        if (scope.role() == Role.STUDENT) {
            Map<Long, Notification> merged = new LinkedHashMap<>();
            List<Notification> direct = notificationRepository.findByRecipientStudent_IdOrderByCreatedAtDesc(scope.userId());
            if (direct != null) {
                for (Notification n : direct) {
                    if (n.isActive()) merged.put(n.getId(), n);
                }
            }
            Student student = studentRepository.findById(scope.userId()).orElse(null);
            String cn = student != null ? student.getClassName() : null;
            String sec = student != null ? student.getSection() : null;
            List<Notification> scoped = notificationRepository.findActiveForStudent(scope.userId(), cn, sec);
            if (scoped != null) {
                for (Notification n : scoped) {
                    merged.putIfAbsent(n.getId(), n);
                }
            }
            if (student != null && student.getSchoolClass() != null && student.getSchoolClass().getId() != null) {
                List<Notification> byClass = notificationRepository.findActiveForStudentBySchoolClassId(student.getSchoolClass().getId());
                if (byClass != null) {
                    for (Notification n : byClass) {
                        merged.putIfAbsent(n.getId(), n);
                    }
                }
            }
            return merged.values().stream()
                    .sorted(Comparator.comparing(Notification::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        } else {
            Map<Long, Notification> merged = new LinkedHashMap<>();
            List<Notification> direct = notificationRepository.findByRecipientTeacher_IdOrderByCreatedAtDesc(scope.userId());
            if (direct != null) {
                for (Notification n : direct) {
                    if (n.isActive()) merged.put(n.getId(), n);
                }
            }
            List<Notification> scoped = notificationRepository.findActiveForTeacher(scope.userId());
            if (scoped != null) {
                for (Notification n : scoped) {
                    merged.putIfAbsent(n.getId(), n);
                }
            }
            return merged.values().stream()
                    .sorted(Comparator.comparing(Notification::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        }
    }

    private void assertScopeOwns(EffectiveScope scope, Notification notification) {
        if (scope.role() == Role.ADMIN) {
            boolean owns = notification.getEffectiveRecipientRole() == Role.ADMIN
                    || (notification.getRecipientStudent() == null && notification.getRecipientTeacher() == null);
            if (!owns) {
                throw new AccessDeniedException("Notification does not belong to the administrator");
            }
            return;
        }
        if (notification.getRecipientStudent() != null || notification.getRecipientTeacher() != null) {
            boolean owns = scope.role() == Role.STUDENT
                    ? notification.getRecipientStudent() != null && scope.userId().equals(notification.getRecipientStudent().getId())
                    : notification.getRecipientTeacher() != null && scope.userId().equals(notification.getRecipientTeacher().getId());
            if (!owns) throw new AccessDeniedException("Notification does not belong to the current user");
            return;
        }

        // Broadcast / class-section notification check
        String tr = notification.getTargetRole() != null ? notification.getTargetRole().toUpperCase() : "";
        if ("ALL".equals(tr)) return;
        if (scope.role() == Role.TEACHER && "TEACHER".equals(tr)) return;
        if (scope.role() == Role.STUDENT && "STUDENT".equals(tr)) {
            if (notification.getTargetClassName() == null || notification.getTargetClassName().isBlank()) return;
            Student s = studentRepository.findById(scope.userId()).orElse(null);
            if (s != null) {
                if (notification.getTargetSchoolClassId() != null && s.getSchoolClass() != null
                        && notification.getTargetSchoolClassId().equals(s.getSchoolClass().getId())) {
                    return;
                }
                if (s.getClassName() != null
                        && s.getClassName().equalsIgnoreCase(notification.getTargetClassName())) {
                    String tSec = notification.getTargetSection();
                    if (tSec == null || tSec.isBlank() || "ALL".equalsIgnoreCase(tSec)
                            || (s.getSection() != null && s.getSection().equalsIgnoreCase(tSec))) {
                        return;
                    }
                }
            }
        }
        throw new AccessDeniedException("Notification does not belong to the current user");
    }

    private EffectiveScope resolveEffectiveScope(Long requestedTeacherId, Long requestedStudentId) {
        Role role = accessService.currentRole();
        if (role == Role.ADMIN) {
            if (requestedTeacherId != null) {
                return new EffectiveScope(Role.TEACHER, requestedTeacherId);
            }
            if (requestedStudentId != null) {
                return new EffectiveScope(Role.STUDENT, requestedStudentId);
            }
            return new EffectiveScope(Role.ADMIN, 0L);
        }
        if (role == Role.TEACHER) {
            Long currentTid = accessService.currentTeacherId();
            if (requestedStudentId != null) {
                throw new AccessDeniedException("Teachers cannot inspect a student's notification inbox directly");
            }
            if (requestedTeacherId != null && !requestedTeacherId.equals(currentTid)) {
                throw new AccessDeniedException("Teachers may access only their own notifications");
            }
            return new EffectiveScope(Role.TEACHER, currentTid);
        }
        if (role == Role.STUDENT) {
            Long currentSid = accessService.currentStudentId();
            if (requestedTeacherId != null) {
                throw new AccessDeniedException("Students cannot inspect a teacher's notification inbox");
            }
            if (requestedStudentId != null && !requestedStudentId.equals(currentSid)) {
                throw new AccessDeniedException("Students may access only their own notifications");
            }
            return new EffectiveScope(Role.STUDENT, currentSid);
        }
        throw new AccessDeniedException("A supported role is required");
    }

    private UserKey currentRecipient() {
        Role role = accessService.currentRole();
        return switch (role) {
            case STUDENT -> new UserKey(role, accessService.currentStudentId());
            case TEACHER -> new UserKey(role, accessService.currentTeacherId());
            default -> throw new AccessDeniedException("Administrators do not have a personal notification recipient key");
        };
    }

    private record EffectiveScope(Role role, Long userId) { }

    private Notification createNotification(Student student, Teacher teacher, Role recipientRole, String title, String message,
                                            String senderName, String senderRole, String senderId,
                                            String targetAudience, String targetRole,
                                            String targetClassName, String targetSection, Long targetSchoolClassId) {
        Notification notification = new Notification();
        notification.setRecipientStudent(student);
        notification.setRecipientTeacher(teacher);
        notification.setRecipientRole(recipientRole);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setSenderName(senderName);
        notification.setSenderRole(senderRole);
        notification.setSenderId(senderId);
        notification.setTargetAudience(targetAudience);
        notification.setTargetRole(targetRole);
        notification.setTargetClassName(targetClassName);
        notification.setTargetSection(targetSection);
        notification.setTargetSchoolClassId(targetSchoolClassId);
        notification.setActive(true);
        notification.setCreatedAt(LocalDateTime.now());
        notification.setRead(false);
        return notification;
    }

    public NotificationResponse toResponseForRecipient(Notification notification, Role recipientRole) {
        String formattedTime = notification.getCreatedAt() != null
                ? notification.getCreatedAt().format(TIME_FORMATTER)
                : "";
        String title = notification.getTitle() != null && !notification.getTitle().isBlank()
                ? notification.getTitle()
                : "Notification";

        String senderRole = notification.getSenderRole() != null && !notification.getSenderRole().isBlank()
                ? notification.getSenderRole()
                : "ADMIN";

        String senderName = resolveSenderName(notification, senderRole);
        String senderId = (recipientRole == Role.STUDENT) ? null : notification.getSenderId();

        return new NotificationResponse(
                notification.getId(),
                title,
                notification.getMessage() != null ? notification.getMessage() : "",
                senderName,
                senderRole,
                senderId,
                notification.getCreatedAt(),
                formattedTime,
                notification.isRead(),
                notification.getTargetRole(),
                notification.getTargetClassName(),
                notification.getTargetSection()
        );
    }

    private String resolveSenderName(Notification notification, String senderRole) {
        String raw = notification.getSenderName() != null ? notification.getSenderName().trim() : "";
        String sid = notification.getSenderId() != null ? notification.getSenderId().trim() : "";
        boolean looksLikeRawId = raw.isEmpty()
                || (!sid.isEmpty() && raw.equalsIgnoreCase(sid))
                || raw.matches("(?i)^(TEAC|TCH|ADM|STU)\\d+$")
                || raw.equalsIgnoreCase("null")
                || raw.contains(" null");

        if (!looksLikeRawId) {
            return raw;
        }
        if ("TEACHER".equalsIgnoreCase(senderRole) && !sid.isEmpty()) {
            Optional<Teacher> teacherOpt = teacherRepository.findByTeacherIdIgnoreCase(sid);
            if (teacherOpt.isPresent()) {
                return buildTeacherDisplayName(teacherOpt.get());
            }
            return "Teacher";
        }
        return "Administration";
    }

    public NotificationResponse toResponse(Notification notification) {
        Role role = null;
        try {
            role = accessService.currentRole();
        } catch (Exception ignored) {}
        return toResponseForRecipient(notification, role);
    }

    private record UserKey(Role role, Long id) { }
}
