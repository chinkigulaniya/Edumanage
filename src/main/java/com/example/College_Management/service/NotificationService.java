package com.example.College_Management.service;

import com.example.College_Management.dto.AdminNotificationRequest;
import com.example.College_Management.dto.NotificationResponse;
import com.example.College_Management.dto.TeacherNotificationRequest;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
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

    @org.springframework.beans.factory.annotation.Autowired
    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferenceRepository,
                               StudentRepository studentRepository,
                               TeacherRepository teacherRepository,
                               CurrentUserAccessService accessService,
                               NotificationRealtimeService realtimeService) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.accessService = accessService;
        this.realtimeService = realtimeService;
    }

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferenceRepository,
                               StudentRepository studentRepository,
                               TeacherRepository teacherRepository,
                               CurrentUserAccessService accessService) {
        this(notificationRepository, preferenceRepository, studentRepository, teacherRepository, accessService, new NotificationRealtimeService());
    }

    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter subscribeStream() {
        Role role = accessService.currentRole();
        if (role == Role.ADMIN) {
            return realtimeService.registerAdmin();
        } else if (role == Role.TEACHER) {
            Long teacherId = accessService.currentTeacherId();
            return realtimeService.registerTeacher(teacherId);
        } else if (role == Role.STUDENT) {
            Long studentId = accessService.currentStudentId();
            return realtimeService.registerStudent(studentId);
        }
        throw new AccessDeniedException("Unauthorized to subscribe to notification stream");
    }

    @Transactional
    public int sendToAllByAdmin(String message, NotificationAudience audience) {
        return sendByAdmin(new AdminNotificationRequest(null, message, audience, null, null));
    }

    @Transactional
    public int sendByAdmin(AdminNotificationRequest request) {
        accessService.requireAdmin();
        String title = request.title() != null && !request.title().isBlank() ? request.title().trim() : "Announcement";
        String message = request.message().trim();
        NotificationAudience audience = request.audience();
        List<Notification> notifications = new ArrayList<>();

        String senderName = "Admin";
        try {
            String name = accessService.currentDisplayName();
            if (name != null && !name.isBlank()) senderName = name;
        } catch (Exception ignored) {}

        String senderId = "ADM001";
        try {
            String uid = accessService.userId();
            if (uid != null && !uid.isBlank()) senderId = uid;
        } catch (Exception ignored) {}

        switch (audience) {
            case ALL -> {
                for (Student student : studentRepository.findAll()) {
                    notifications.add(createNotification(student, null, Role.STUDENT, title, message, senderName, "ADMIN", senderId));
                }
                for (Teacher teacher : teacherRepository.findAll()) {
                    notifications.add(createNotification(null, teacher, Role.TEACHER, title, message, senderName, "ADMIN", senderId));
                }
            }
            case STUDENTS -> {
                for (Student student : studentRepository.findAll()) {
                    notifications.add(createNotification(student, null, Role.STUDENT, title, message, senderName, "ADMIN", senderId));
                }
            }
            case TEACHERS -> {
                for (Teacher teacher : teacherRepository.findAll()) {
                    notifications.add(createNotification(null, teacher, Role.TEACHER, title, message, senderName, "ADMIN", senderId));
                }
            }
            case SPECIFIC_STUDENT -> {
                if (request.recipientStudentId() == null) {
                    throw new IllegalArgumentException("recipientStudentId is required for SPECIFIC_STUDENT audience");
                }
                Student student = studentRepository.findById(request.recipientStudentId())
                        .orElseThrow(() -> new NoSuchElementException("Student not found"));
                notifications.add(createNotification(student, null, Role.STUDENT, title, message, senderName, "ADMIN", senderId));
            }
            case SPECIFIC_TEACHER -> {
                if (request.recipientTeacherId() == null) {
                    throw new IllegalArgumentException("recipientTeacherId is required for SPECIFIC_TEACHER audience");
                }
                Teacher teacher = teacherRepository.findById(request.recipientTeacherId())
                        .orElseThrow(() -> new NoSuchElementException("Teacher not found"));
                notifications.add(createNotification(null, teacher, Role.TEACHER, title, message, senderName, "ADMIN", senderId));
            }
        }

        notificationRepository.saveAll(notifications);
        dispatchRealtime(notifications);
        return notifications.size();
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
        }



        String senderName = currentTeacher.getFirstName() + " " + currentTeacher.getLastName();
        String senderId = currentTeacher.getTeacherId();
        String title = request.title() != null && !request.title().isBlank() ? request.title().trim() : "Teacher Notice";
        String message = request.message().trim();

        List<Notification> notifications = new ArrayList<>();
        int recipientCount = 0;

        if (Boolean.TRUE.equals(request.sendToAllTeachers())) {
            // Requirement C: Verify permission to broadcast to all teachers
            if (role != Role.ADMIN && !currentTeacher.isCanBroadcastToAllTeachers()) {
                throw new AccessDeniedException("You do not have permission to send notifications to all teachers");
            }
            List<Teacher> allTeachers = teacherRepository.findAll();
            for (Teacher teacher : allTeachers) {
                notifications.add(createNotification(null, teacher, Role.TEACHER, title, message, senderName, "TEACHER", senderId));
            }
            recipientCount = allTeachers.size();
        } else if (Boolean.TRUE.equals(request.sendToAllStudents())) {
            // Verify permission
            if (role != Role.ADMIN && !currentTeacher.isCanBroadcastToAllStudents()) {
                throw new AccessDeniedException("You do not have permission to send notifications to all students");
            }
            List<Student> allStudents = studentRepository.findAll();
            for (Student student : allStudents) {
                notifications.add(createNotification(student, null, Role.STUDENT, title, message, senderName, "TEACHER", senderId));
            }
            recipientCount = allStudents.size();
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
                if (student.getTeacher() == null || !teacherId.equals(student.getTeacher().getId())) {
                    throw new AccessDeniedException("Teachers may notify only their assigned students");
                }
                notifications.add(createNotification(student, null, Role.STUDENT, title, message, senderName, "TEACHER", senderId));
            }
            recipientCount = students.size();
        }

        // Requirement 3: Whenever a Teacher sends a notification, Admin must also receive a notification.
        Notification adminNotification = createNotification(null, null, Role.ADMIN, title, message, senderName, "TEACHER", senderId);
        notifications.add(adminNotification);

        List<Notification> saved = notificationRepository.saveAll(notifications);
        dispatchRealtime(saved);
        return recipientCount;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getMine() {
        Role role = accessService.currentRole();
        return notificationsForCurrentUser().stream().map(n -> toResponseForRecipient(n, role)).toList();
    }

    @Transactional
    public NotificationResponse markRead(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NoSuchElementException("Notification not found"));
        assertCurrentUserOwns(notification);
        notification.setRead(true);
        Role role = accessService.currentRole();
        return toResponseForRecipient(notificationRepository.save(notification), role);
    }

    @Transactional
    public int markAllRead() {
        Role role = accessService.currentRole();
        if (role == Role.ADMIN) {
            return notificationRepository.markAllReadForAdmin();
        }
        UserKey user = currentRecipient();
        if (user.role() == Role.STUDENT) {
            return notificationRepository.markAllReadForStudent(user.id());
        } else {
            return notificationRepository.markAllReadForTeacher(user.id());
        }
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
                                "name", (student.getFirstName() != null ? student.getFirstName() : "") + " " + (student.getLastName() != null ? student.getLastName() : "")))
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
                                "name", (student.getFirstName() != null ? student.getFirstName() : "") + " " + (student.getLastName() != null ? student.getLastName() : "")))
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
                        "teacherName", "Admin",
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
        String name = ((teacher.getFirstName() != null ? teacher.getFirstName() : "") + " " +
                       (teacher.getLastName() != null ? teacher.getLastName() : "")).trim();
        return Map.of(
                "teacherId", teacher.getTeacherId() != null ? teacher.getTeacherId() : "TEACHER",
                "teacherName", !name.isEmpty() ? name : "Teacher",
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
                realtimeService.dispatchNotificationToAdmin(
                        toResponseForRecipient(n, Role.ADMIN)
                );
            }
        }
    }

    private List<Notification> notificationsForCurrentUser() {
        Role role = accessService.currentRole();
        if (role == Role.ADMIN) {
            return notificationRepository.findAdminNotificationsOrderByCreatedAtDesc();
        }
        UserKey user = currentRecipient();
        return user.role() == Role.STUDENT
                ? notificationRepository.findByRecipientStudent_IdOrderByCreatedAtDesc(user.id())
                : notificationRepository.findByRecipientTeacher_IdOrderByCreatedAtDesc(user.id());
    }

    private void assertCurrentUserOwns(Notification notification) {
        Role role = accessService.currentRole();
        if (role == Role.ADMIN) {
            boolean owns = notification.getEffectiveRecipientRole() == Role.ADMIN
                    || (notification.getRecipientStudent() == null && notification.getRecipientTeacher() == null);
            if (!owns) {
                throw new AccessDeniedException("Notification does not belong to the administrator");
            }
            return;
        }
        UserKey user = currentRecipient();
        boolean owns = user.role() == Role.STUDENT
                ? notification.getRecipientStudent() != null && user.id().equals(notification.getRecipientStudent().getId())
                : notification.getRecipientTeacher() != null && user.id().equals(notification.getRecipientTeacher().getId());
        if (!owns) throw new AccessDeniedException("Notification does not belong to the current user");
    }

    private UserKey currentRecipient() {
        Role role = accessService.currentRole();
        return switch (role) {
            case STUDENT -> new UserKey(role, accessService.currentStudentId());
            case TEACHER -> new UserKey(role, accessService.currentTeacherId());
            default -> throw new AccessDeniedException("Administrators do not have a personal notification recipient key");
        };
    }

    private Notification createNotification(Student student, Teacher teacher, Role recipientRole, String title, String message, String senderName, String senderRole, String senderId) {
        Notification notification = new Notification();
        notification.setRecipientStudent(student);
        notification.setRecipientTeacher(teacher);
        notification.setRecipientRole(recipientRole);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setSenderName(senderName);
        notification.setSenderRole(senderRole);
        notification.setSenderId(senderId);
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
        String senderName = notification.getSenderName() != null && !notification.getSenderName().isBlank()
                ? notification.getSenderName()
                : (notification.getSenderRole() != null ? notification.getSenderRole() : "Admin");
        String senderRole = notification.getSenderRole() != null && !notification.getSenderRole().isBlank()
                ? notification.getSenderRole()
                : "ADMIN";

        // CRITICAL REQUIREMENT 2: Student MUST NOT see Teacher ID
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
                notification.isRead()
        );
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
