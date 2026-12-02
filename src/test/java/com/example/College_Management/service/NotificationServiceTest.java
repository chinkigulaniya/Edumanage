package com.example.College_Management.service;

import com.example.College_Management.dto.AdminNotificationRequest;
import com.example.College_Management.dto.NotificationResponse;
import com.example.College_Management.dto.TeacherNotificationRequest;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationServiceTest {
    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final NotificationPreferenceRepository preferenceRepository = mock(NotificationPreferenceRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
    private final CurrentUserAccessService accessService = mock(CurrentUserAccessService.class);
    private final NotificationService service = new NotificationService(notificationRepository, preferenceRepository,
            studentRepository, teacherRepository, accessService);

    // 1. Admin -> all teachers
    @Test
    void adminCanNotifyAllTeachers() {
        Teacher teacher1 = teacher(2L, "TEAC001", "John", "Doe");
        Teacher teacher2 = teacher(3L, "TEAC002", "Jane", "Smith");
        when(teacherRepository.findAll()).thenReturn(List.of(teacher1, teacher2));
        when(accessService.userId()).thenReturn("ADM001");
        when(accessService.currentDisplayName()).thenReturn("Administrator");

        AdminNotificationRequest request = new AdminNotificationRequest(
                "Faculty Meeting", "Meeting at 10 AM", NotificationAudience.TEACHERS, null, null
        );
        int sent = service.sendByAdmin(request);

        assertEquals(2, sent);
        verify(accessService).requireAdmin();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        List<Notification> saved = captor.getValue();
        assertEquals(2, saved.size());
        for (Notification n : saved) {
            assertEquals("Faculty Meeting", n.getTitle());
            assertEquals("Meeting at 10 AM", n.getMessage());
            assertEquals("Administrator", n.getSenderName());
            assertEquals("ADMIN", n.getSenderRole());
            assertEquals("ADM001", n.getSenderId());
            assertEquals(Role.TEACHER, n.getRecipientRole());
            assertNotNull(n.getCreatedAt());
            assertFalse(n.isRead());
        }
    }

    // 2. Admin -> all students
    @Test
    void adminCanNotifyAllStudents() {
        Student s1 = student(1L, "STU001", null);
        Student s2 = student(2L, "STU002", null);
        when(studentRepository.findAll()).thenReturn(List.of(s1, s2));
        when(accessService.userId()).thenReturn("ADM001");
        when(accessService.currentDisplayName()).thenReturn("Admin");

        AdminNotificationRequest request = new AdminNotificationRequest(
                "Fee Notice", "Submit before due date", NotificationAudience.STUDENTS, null, null
        );
        int sent = service.sendByAdmin(request);

        assertEquals(2, sent);
        verify(accessService).requireAdmin();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        List<Notification> saved = captor.getValue();
        assertEquals(2, saved.size());
        for (Notification n : saved) {
            assertEquals("Fee Notice", n.getTitle());
            assertEquals("Submit before due date", n.getMessage());
            assertEquals("Admin", n.getSenderName());
            assertEquals("ADMIN", n.getSenderRole());
            assertEquals("ADM001", n.getSenderId());
            assertEquals(Role.STUDENT, n.getRecipientRole());
            assertNotNull(n.getCreatedAt());
            assertFalse(n.isRead());
        }
    }

    // 3. Admin -> teachers + students
    @Test
    void adminCanNotifyAllTeachersAndStudents() {
        Student student = student(1L, "STU001", null);
        Teacher teacher = teacher(2L, "TEAC001", "Prof", "Smith");
        when(studentRepository.findAll()).thenReturn(List.of(student));
        when(teacherRepository.findAll()).thenReturn(List.of(teacher));

        int sent = service.sendToAllByAdmin("Campus closed tomorrow", NotificationAudience.ALL);

        assertEquals(2, sent);
        verify(accessService).requireAdmin();
        verify(notificationRepository).saveAll(argThat(items -> {
            int count = 0;
            for (Notification ignored : items) count++;
            return count == 2;
        }));
    }

    @Test
    void adminCanNotifySpecificStudent() {
        Student student = student(1L, "STU001", null);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));

        AdminNotificationRequest request = new AdminNotificationRequest(
                "Fee Reminder", "Please submit fees", NotificationAudience.SPECIFIC_STUDENT, 1L, null
        );
        int sent = service.sendByAdmin(request);

        assertEquals(1, sent);
        verify(accessService).requireAdmin();
        verify(notificationRepository).saveAll(any());
    }

    @Test
    void adminCanNotifySpecificTeacher() {
        Teacher teacher = teacher(5L, "TEAC005", "Alan", "Turing");
        when(teacherRepository.findById(5L)).thenReturn(Optional.of(teacher));

        AdminNotificationRequest request = new AdminNotificationRequest(
                "Staff Meeting", "Meeting at 4 PM", NotificationAudience.SPECIFIC_TEACHER, null, 5L
        );
        int sent = service.sendByAdmin(request);

        assertEquals(1, sent);
        verify(accessService).requireAdmin();
        verify(notificationRepository).saveAll(any());
    }

    // 4. Teacher -> own student
    @Test
    void teacherCanNotifyOwnStudents() {
        Teacher teacher = teacher(10L, "TEAC003", "Rahul", "Sharma");
        Student student = student(11L, "STU011", teacher);
        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAllById(any())).thenReturn(List.of(student));

        int sent = service.sendToStudentsByTeacher("Class starts at 9", List.of(11L));

        assertEquals(1, sent);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        List<Notification> saved = captor.getValue();
        // 1 student notification + 1 admin notification
        assertEquals(2, saved.size());

        Notification studentNotif = saved.stream().filter(n -> n.getRecipientStudent() != null).findFirst().orElseThrow();
        assertEquals("Rahul Sharma", studentNotif.getSenderName());
        assertEquals("TEACHER", studentNotif.getSenderRole());
        assertEquals("TEAC003", studentNotif.getSenderId());
        assertEquals(Role.STUDENT, studentNotif.getRecipientRole());
        assertEquals("Class starts at 9", studentNotif.getMessage());
        assertNotNull(studentNotif.getCreatedAt());
        assertFalse(studentNotif.isRead());
    }

    // 5. Teacher -> Admin (Admin automatically notified when teacher sends notification)
    @Test
    void teacherSendingNotificationAlsoNotifiesAdmin() {
        Teacher teacher = teacher(10L, "TEAC003", "Rahul", "Sharma");
        Student student = student(11L, "STU011", teacher);
        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAllById(any())).thenReturn(List.of(student));

        TeacherNotificationRequest request = new TeacherNotificationRequest(
                "Assignment Update", "Please submit your assignment before Friday.", List.of(11L), false
        );
        service.sendByTeacher(request);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        List<Notification> saved = captor.getValue();

        Notification adminNotif = saved.stream()
                .filter(n -> n.getRecipientRole() == Role.ADMIN)
                .findFirst()
                .orElse(null);

        assertNotNull(adminNotif, "Admin copy must be created when teacher sends notification");
        assertEquals("Rahul Sharma", adminNotif.getSenderName());
        assertEquals("TEAC003", adminNotif.getSenderId());
        assertEquals("TEACHER", adminNotif.getSenderRole());
        assertEquals("Assignment Update", adminNotif.getTitle());
        assertEquals("Please submit your assignment before Friday.", adminNotif.getMessage());
        assertNotNull(adminNotif.getCreatedAt());
        assertFalse(adminNotif.isRead());
    }

    // 6. Teacher -> all students when permission ON
    @Test
    void teacherBroadcastAllowedWhenPermissionGranted() {
        Teacher teacher = teacher(10L, "TEAC003", "Rahul", "Sharma");
        teacher.setCanBroadcastToAllStudents(true);
        Student s1 = student(1L, "STU001", null);
        Student s2 = student(2L, "STU002", null);

        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAll()).thenReturn(List.of(s1, s2));

        TeacherNotificationRequest request = new TeacherNotificationRequest(
                "Notice", "Tomorrow is holiday", null, true
        );
        int sent = service.sendByTeacher(request);

        assertEquals(2, sent);
        // Saved list has s1, s2 and admin copy
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        assertEquals(3, captor.getValue().size());
    }

    // 7. Teacher -> all students when permission OFF -> must throw AccessDeniedException (403)
    @Test
    void teacherBroadcastDeniedWhenPermissionNotGranted() {
        Teacher teacher = teacher(10L, "TEAC003", "Rahul", "Sharma");
        teacher.setCanBroadcastToAllStudents(false);

        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(teacher));

        TeacherNotificationRequest request = new TeacherNotificationRequest(
                "Notice", "Tomorrow is holiday", null, true
        );
        assertThrows(AccessDeniedException.class, () -> service.sendByTeacher(request));
        verify(notificationRepository, never()).saveAll(any());
    }

    // 7b. Teacher -> all teachers when permission ON
    @Test
    void teacherBroadcastToAllTeachersAllowedWhenPermissionGranted() {
        Teacher sender = teacher(10L, "TEAC003", "Rahul", "Sharma");
        sender.setCanBroadcastToAllTeachers(true);
        Teacher t2 = teacher(20L, "TEAC020", "Anita", "Roy");
        Teacher t3 = teacher(30L, "TEAC030", "Suresh", "Patel");

        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(sender));
        when(teacherRepository.findAll()).thenReturn(List.of(sender, t2, t3));

        TeacherNotificationRequest request = new TeacherNotificationRequest(
                "Staff Meeting", "Meeting in Room 101", null, false, true
        );
        int sent = service.sendByTeacher(request);

        assertEquals(3, sent);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        // 3 teachers + 1 admin copy = 4 notifications
        assertEquals(4, captor.getValue().size());
        assertTrue(captor.getValue().stream().anyMatch(n -> n.getRecipientRole() == Role.ADMIN));
    }

    // 7c. Teacher -> all teachers when permission OFF -> must throw AccessDeniedException (403)
    @Test
    void teacherBroadcastToAllTeachersDeniedWhenPermissionNotGranted() {
        Teacher sender = teacher(10L, "TEAC003", "Rahul", "Sharma");
        sender.setCanBroadcastToAllTeachers(false);

        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(sender));

        TeacherNotificationRequest request = new TeacherNotificationRequest(
                "Staff Meeting", "Meeting in Room 101", null, false, true
        );
        assertThrows(AccessDeniedException.class, () -> service.sendByTeacher(request));
        verify(notificationRepository, never()).saveAll(any());
    }

    // 8. Teacher cannot notify another teacher's student
    @Test
    void teacherCannotNotifyAnotherTeachersStudents() {
        Teacher teacher = teacher(10L, "TEAC003", "Rahul", "Sharma");
        Student otherTeachersStudent = student(11L, "STU011", teacher(20L, "TEAC020", "Other", "Teacher"));
        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAllById(any())).thenReturn(List.of(otherTeachersStudent));

        assertThrows(AccessDeniedException.class,
                () -> service.sendToStudentsByTeacher("Private message", List.of(11L)));
        verify(notificationRepository, never()).saveAll(any());
    }

    @Test
    void notificationAuthorizationUsesUserIdsAndRejectsUnassignedStudents() {
        Teacher teacher = teacher(10L, "TEAC003", "Rahul", "Sharma");
        when(accessService.currentTeacherId()).thenReturn(10L);
        when(teacherRepository.findById(10L)).thenReturn(Optional.of(teacher));

        Student unassignedStudent = student(50L, "STU050", null);
        when(studentRepository.findAllById(any())).thenReturn(List.of(unassignedStudent));

        assertThrows(AccessDeniedException.class,
                () -> service.sendToStudentsByTeacher("Assignment reminder", List.of(50L)));
        verify(notificationRepository, never()).saveAll(any());
    }

    @Test
    void unauthorizedUsersCannotSendNotifications() {
        doThrow(new AccessDeniedException("Admin role required")).when(accessService).requireAdmin();

        assertThrows(AccessDeniedException.class,
                () -> service.sendToAllByAdmin("Unauthorized", NotificationAudience.ALL));
        verify(notificationRepository, never()).saveAll(any());
    }

    // 9. Student can only see own notifications
    @Test
    void studentCanOnlySeeOwnNotifications() {
        Student student = student(1L, "STU001", null);
        Notification myNotif = new Notification();
        myNotif.setId(101L);
        myNotif.setRecipientStudent(student);
        myNotif.setTitle("My Notice");
        myNotif.setMessage("For me only");
        myNotif.setCreatedAt(LocalDateTime.now());

        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(1L);
        when(notificationRepository.findByRecipientStudent_IdOrderByCreatedAtDesc(1L)).thenReturn(List.of(myNotif));

        List<NotificationResponse> result = service.getMine();

        assertEquals(1, result.size());
        assertEquals("My Notice", result.get(0).title());
        verify(notificationRepository).findByRecipientStudent_IdOrderByCreatedAtDesc(1L);
        verify(notificationRepository, never()).findAdminNotificationsOrderByCreatedAtDesc();
    }

    // 10. Timestamp is persisted and not overwritten on read
    @Test
    void timestampIsPersistedAndNotOverwrittenOnRead() {
        LocalDateTime originalTime = LocalDateTime.of(2026, 9, 30, 19, 45, 32);
        Student student = student(1L, "STU001", null);
        Notification notification = new Notification();
        notification.setRecipientStudent(student);
        notification.setMessage("New notice");
        notification.setCreatedAt(originalTime);

        when(notificationRepository.findById(99L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(1L);

        NotificationResponse response = service.markRead(99L);

        assertTrue(response.read());
        assertEquals(originalTime, response.createdAt(), "Timestamp must not be altered when marking as read");
        assertEquals(originalTime, notification.getCreatedAt(), "Entity createdAt must be preserved");
    }

    // 11. Read/unread state is recipient-specific
    @Test
    void notificationReadStateChangesOnlyForItsRecipient() {
        Student student = student(1L, "STU001", null);
        Notification notification = new Notification();
        notification.setRecipientStudent(student);
        notification.setMessage("New notice");
        when(notificationRepository.findById(99L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(1L);

        assertFalse(notification.isRead());
        service.markRead(99L);

        assertTrue(notification.isRead());
        verify(notificationRepository).save(notification);

        // When another student tries to mark it as read, AccessDeniedException is thrown
        when(accessService.currentStudentId()).thenReturn(2L);
        assertThrows(AccessDeniedException.class, () -> service.markRead(99L));
    }

    // 12. Mark all read works per recipient role
    @Test
    void markAllReadWorksPerRecipient() {
        // Admin
        when(accessService.currentRole()).thenReturn(Role.ADMIN);
        when(notificationRepository.markAllReadForAdmin()).thenReturn(5);
        int adminUpdated = service.markAllRead();
        assertEquals(5, adminUpdated);
        verify(notificationRepository).markAllReadForAdmin();

        // Student
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(42L);
        when(notificationRepository.markAllReadForStudent(42L)).thenReturn(3);
        int studentUpdated = service.markAllRead();
        assertEquals(3, studentUpdated);
        verify(notificationRepository).markAllReadForStudent(42L);

        // Teacher
        when(accessService.currentRole()).thenReturn(Role.TEACHER);
        when(accessService.currentTeacherId()).thenReturn(12L);
        when(notificationRepository.markAllReadForTeacher(12L)).thenReturn(2);
        int teacherUpdated = service.markAllRead();
        assertEquals(2, teacherUpdated);
        verify(notificationRepository).markAllReadForTeacher(12L);
    }

    private Student student(Long id, String studentId, Teacher teacher) {
        Student student = new Student();
        student.setId(id);
        student.setStudentId(studentId);
        student.setTeacher(teacher);
        student.setFirstName("Student");
        student.setLastName("One");
        return student;
    }

    private Teacher teacher(Long id, String teacherId, String firstName, String lastName) {
        Teacher teacher = new Teacher();
        teacher.setId(id);
        teacher.setTeacherId(teacherId);
        teacher.setFirstName(firstName);
        teacher.setLastName(lastName);
        return teacher;
    }
}
