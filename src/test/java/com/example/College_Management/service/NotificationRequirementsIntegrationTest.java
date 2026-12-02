package com.example.College_Management.service;

import com.example.College_Management.dto.*;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class NotificationRequirementsIntegrationTest {

    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final NotificationPreferenceRepository preferenceRepository = mock(NotificationPreferenceRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
    private final CurrentUserAccessService accessService = mock(CurrentUserAccessService.class);

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                notificationRepository, preferenceRepository, studentRepository, teacherRepository, accessService
        );
    }

    // Requirement 1: Admin -> All Teachers
    @Test
    @DisplayName("1. Admin -> All Teachers notification dispatch")
    void test1_AdminToAllTeachers() {
        Teacher t1 = new Teacher();
        t1.setId(10L);
        t1.setTeacherId("TEAC001");
        t1.setFirstName("John");
        t1.setLastName("Doe");

        when(teacherRepository.findAll()).thenReturn(List.of(t1));
        when(accessService.userId()).thenReturn("ADM001");
        when(accessService.currentDisplayName()).thenReturn("Admin");

        AdminNotificationRequest req = new AdminNotificationRequest(
                "Important Announcement", "Tomorrow meeting at 10 AM", NotificationAudience.TEACHERS, null, null
        );
        int count = notificationService.sendByAdmin(req);

        assertEquals(1, count);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        Notification n = captor.getValue().get(0);
        assertEquals("Important Announcement", n.getTitle());
        assertEquals("Tomorrow meeting at 10 AM", n.getMessage());
        assertEquals("Admin", n.getSenderName());
        assertEquals("ADMIN", n.getSenderRole());
        assertEquals("ADM001", n.getSenderId());
        assertEquals(Role.TEACHER, n.getRecipientRole());
        assertSame(t1, n.getRecipientTeacher());
        assertNotNull(n.getCreatedAt());
        assertFalse(n.isRead());
    }

    // Requirement 2: Admin -> All Students
    @Test
    @DisplayName("2. Admin -> All Students notification dispatch")
    void test2_AdminToAllStudents() {
        Student s1 = new Student();
        s1.setId(20L);
        s1.setStudentId("STU001");
        s1.setFirstName("Alice");
        s1.setLastName("Brown");

        when(studentRepository.findAll()).thenReturn(List.of(s1));
        when(accessService.userId()).thenReturn("ADM001");
        when(accessService.currentDisplayName()).thenReturn("Admin");

        AdminNotificationRequest req = new AdminNotificationRequest(
                "Holiday Notice", "College closed tomorrow", NotificationAudience.STUDENTS, null, null
        );
        int count = notificationService.sendByAdmin(req);

        assertEquals(1, count);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        Notification n = captor.getValue().get(0);
        assertEquals("Holiday Notice", n.getTitle());
        assertEquals("College closed tomorrow", n.getMessage());
        assertEquals("Admin", n.getSenderName());
        assertEquals("ADMIN", n.getSenderRole());
        assertEquals("ADM001", n.getSenderId());
        assertEquals(Role.STUDENT, n.getRecipientRole());
        assertSame(s1, n.getRecipientStudent());
        assertNotNull(n.getCreatedAt());
        assertFalse(n.isRead());
    }

    // Requirement 3: Admin -> Teachers + Students
    @Test
    @DisplayName("3. Admin -> Teachers + Students (Both) notification dispatch")
    void test3_AdminToBothTeachersAndStudents() {
        Student s1 = new Student();
        s1.setId(20L);
        Teacher t1 = new Teacher();
        t1.setId(10L);

        when(studentRepository.findAll()).thenReturn(List.of(s1));
        when(teacherRepository.findAll()).thenReturn(List.of(t1));
        when(accessService.userId()).thenReturn("ADM001");
        when(accessService.currentDisplayName()).thenReturn("Admin");

        AdminNotificationRequest req = new AdminNotificationRequest(
                "Campus Notice", "Annual sports day", NotificationAudience.ALL, null, null
        );
        int count = notificationService.sendByAdmin(req);

        assertEquals(2, count);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        List<Notification> list = captor.getValue();
        assertEquals(2, list.size());
        assertTrue(list.stream().anyMatch(n -> n.getRecipientRole() == Role.STUDENT));
        assertTrue(list.stream().anyMatch(n -> n.getRecipientRole() == Role.TEACHER));
    }

    // Requirement 4: Teacher -> Own Assigned Students
    @Test
    @DisplayName("4. Teacher -> Own Student notification dispatch")
    void test4_TeacherToOwnStudent() {
        Teacher teacher = new Teacher();
        teacher.setId(100L);
        teacher.setTeacherId("TEAC003");
        teacher.setFirstName("Rahul");
        teacher.setLastName("Sharma");

        Student student = new Student();
        student.setId(200L);
        student.setStudentId("STU200");
        student.setTeacher(teacher);

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAllById(any())).thenReturn(List.of(student));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Assignment Update", "Please submit your assignment before Friday.", List.of(200L), false
        );
        int count = notificationService.sendByTeacher(req);

        assertEquals(1, count);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        Notification sNotif = captor.getValue().stream()
                .filter(n -> n.getRecipientStudent() != null).findFirst().orElseThrow();
        assertEquals("Rahul Sharma", sNotif.getSenderName());
        assertEquals("TEAC003", sNotif.getSenderId());
        assertEquals("TEACHER", sNotif.getSenderRole());
        assertEquals("Assignment Update", sNotif.getTitle());
        assertEquals("Please submit your assignment before Friday.", sNotif.getMessage());
        assertNotNull(sNotif.getCreatedAt());
        assertFalse(sNotif.isRead());
    }

    // Requirement 5: Teacher -> Admin (Admin automatically notified)
    @Test
    @DisplayName("5. Teacher sending notification also dispatches copy to Admin")
    void test5_TeacherNotifiesAdminAutomatically() {
        Teacher teacher = new Teacher();
        teacher.setId(100L);
        teacher.setTeacherId("TEAC003");
        teacher.setFirstName("Rahul");
        teacher.setLastName("Sharma");

        Student student = new Student();
        student.setId(200L);
        student.setTeacher(teacher);

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAllById(any())).thenReturn(List.of(student));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Assignment Update", "Please submit your assignment.", List.of(200L), false
        );
        notificationService.sendByTeacher(req);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        Notification adminNotif = captor.getValue().stream()
                .filter(n -> n.getRecipientRole() == Role.ADMIN)
                .findFirst().orElse(null);

        assertNotNull(adminNotif, "Admin copy must be created when teacher sends notification");
        assertEquals("Rahul Sharma", adminNotif.getSenderName());
        assertEquals("TEAC003", adminNotif.getSenderId());
        assertEquals("TEACHER", adminNotif.getSenderRole());
        assertEquals("Assignment Update", adminNotif.getTitle());
        assertEquals("Please submit your assignment.", adminNotif.getMessage());
        assertNotNull(adminNotif.getCreatedAt());
        assertFalse(adminNotif.isRead());
    }

    // Requirement 6: Teacher -> All Students when permission ON
    @Test
    @DisplayName("6. Teacher -> All Students when permission is ON")
    void test6_TeacherBroadcastWhenPermissionOn() {
        Teacher teacher = new Teacher();
        teacher.setId(100L);
        teacher.setTeacherId("TEAC003");
        teacher.setFirstName("Rahul");
        teacher.setLastName("Sharma");
        teacher.setCanBroadcastToAllStudents(true);

        Student s1 = new Student();
        s1.setId(1L);
        Student s2 = new Student();
        s2.setId(2L);

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(teacher));
        when(studentRepository.findAll()).thenReturn(List.of(s1, s2));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Broadcast Title", "Message for all students", null, true
        );
        int studentCount = notificationService.sendByTeacher(req);

        assertEquals(2, studentCount);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        // 2 students + 1 admin copy = 3
        assertEquals(3, captor.getValue().size());
    }

    // Requirement 7: Teacher -> All Students when permission OFF (Must throw AccessDeniedException / 403)
    @Test
    @DisplayName("7. Teacher -> All Students when permission is OFF returns 403 Forbidden")
    void test7_TeacherBroadcastDeniedWhenPermissionOff() {
        Teacher teacher = new Teacher();
        teacher.setId(100L);
        teacher.setTeacherId("TEAC003");
        teacher.setCanBroadcastToAllStudents(false);

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(teacher));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Unauthorized Broadcast", "Message", null, true
        );
        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> notificationService.sendByTeacher(req));
        assertTrue(ex.getMessage().contains("permission"));
        verify(notificationRepository, never()).saveAll(any());
    }

    // Requirement 7b: Teacher -> All Teachers when permission ON
    @Test
    @DisplayName("7b. Teacher -> All Teachers when permission is ON")
    void test7b_TeacherBroadcastToAllTeachersWhenPermissionOn() {
        Teacher sender = new Teacher();
        sender.setId(100L);
        sender.setTeacherId("TEAC003");
        sender.setFirstName("Rahul");
        sender.setLastName("Sharma");
        sender.setCanBroadcastToAllTeachers(true);

        Teacher otherTeacher = new Teacher();
        otherTeacher.setId(200L);
        otherTeacher.setTeacherId("TEAC004");
        otherTeacher.setFirstName("Sunita");
        otherTeacher.setLastName("Verma");

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(sender));
        when(teacherRepository.findAll()).thenReturn(List.of(sender, otherTeacher));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Department Meeting", "Meeting at 3 PM in Room 204", null, false, true
        );
        int teacherCount = notificationService.sendByTeacher(req);

        assertEquals(2, teacherCount);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        // 2 teachers + 1 admin copy = 3
        assertEquals(3, captor.getValue().size());
        assertTrue(captor.getValue().stream().anyMatch(n -> n.getRecipientRole() == Role.ADMIN));
    }

    // Requirement 7c: Teacher -> All Teachers when permission OFF
    @Test
    @DisplayName("7c. Teacher -> All Teachers when permission is OFF returns 403 Forbidden")
    void test7c_TeacherBroadcastToAllTeachersDeniedWhenPermissionOff() {
        Teacher sender = new Teacher();
        sender.setId(100L);
        sender.setTeacherId("TEAC003");
        sender.setCanBroadcastToAllTeachers(false);

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(sender));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Department Meeting", "Meeting at 3 PM", null, false, true
        );
        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> notificationService.sendByTeacher(req));
        assertTrue(ex.getMessage().contains("permission"));
        verify(notificationRepository, never()).saveAll(any());
    }

    // Requirement 8: Teacher cannot notify another teacher's student
    @Test
    @DisplayName("8. Teacher cannot notify another teacher's student")
    void test8_TeacherCannotNotifyOtherTeachersStudent() {
        Teacher teacher1 = new Teacher();
        teacher1.setId(100L);

        Teacher teacher2 = new Teacher();
        teacher2.setId(200L);

        Student otherStudent = new Student();
        otherStudent.setId(300L);
        otherStudent.setTeacher(teacher2);

        when(accessService.currentTeacherId()).thenReturn(100L);
        when(teacherRepository.findById(100L)).thenReturn(Optional.of(teacher1));
        when(studentRepository.findAllById(any())).thenReturn(List.of(otherStudent));

        TeacherNotificationRequest req = new TeacherNotificationRequest(
                "Private", "Message", List.of(300L), false
        );
        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> notificationService.sendByTeacher(req));
        assertTrue(ex.getMessage().contains("assigned"));
        verify(notificationRepository, never()).saveAll(any());
    }

    // Requirement 9: Student can only see own notifications
    @Test
    @DisplayName("9. Student can only see their own notifications")
    void test9_StudentCanOnlySeeOwnNotifications() {
        Notification studentNotif = new Notification();
        studentNotif.setId(1L);
        studentNotif.setRecipientRole(Role.STUDENT);
        studentNotif.setTitle("Personal Notice");

        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(50L);
        when(notificationRepository.findByRecipientStudent_IdOrderByCreatedAtDesc(50L)).thenReturn(List.of(studentNotif));

        List<NotificationResponse> result = notificationService.getMine();

        assertEquals(1, result.size());
        assertEquals("Personal Notice", result.get(0).title());
        verify(notificationRepository).findByRecipientStudent_IdOrderByCreatedAtDesc(50L);
        verify(notificationRepository, never()).findAllByOrderByCreatedAtDesc();
    }

    // Requirement 10: Timestamp is persisted in database and not overwritten on read
    @Test
    @DisplayName("10. Timestamp is persisted and not overwritten on read")
    void test10_TimestampIsPersistedAndPreservedOnRead() {
        LocalDateTime sentTime = LocalDateTime.of(2026, 9, 30, 19, 45, 32);
        Student student = new Student();
        student.setId(50L);

        Notification notification = new Notification();
        notification.setId(10L);
        notification.setRecipientStudent(student);
        notification.setRecipientRole(Role.STUDENT);
        notification.setCreatedAt(sentTime);
        notification.setRead(false);

        when(notificationRepository.findById(10L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(50L);

        NotificationResponse resp = notificationService.markRead(10L);

        assertTrue(resp.read());
        assertEquals(sentTime, resp.createdAt());
        assertEquals(sentTime, notification.getCreatedAt());
        assertNotNull(resp.formattedTime());
        assertTrue(resp.formattedTime().contains("30 Sep 2026"));
    }

    // Requirement 11: Read/unread state is recipient-specific
    @Test
    @DisplayName("11. Read/unread state is recipient-specific")
    void test11_ReadUnreadStateRecipientSpecific() {
        Student student1 = new Student();
        student1.setId(1L);

        Notification n1 = new Notification();
        n1.setId(101L);
        n1.setRecipientStudent(student1);
        n1.setRead(false);

        Student student2 = new Student();
        student2.setId(2L);

        Notification n2 = new Notification();
        n2.setId(102L);
        n2.setRecipientStudent(student2);
        n2.setRead(false);

        // Student 1 reads n1
        when(notificationRepository.findById(101L)).thenReturn(Optional.of(n1));
        when(notificationRepository.save(n1)).thenReturn(n1);
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(1L);

        notificationService.markRead(101L);

        assertTrue(n1.isRead(), "Student 1 copy should be marked read");
        assertFalse(n2.isRead(), "Student 2 copy must remain unread");

        // Student 1 cannot read Student 2's notification
        when(notificationRepository.findById(102L)).thenReturn(Optional.of(n2));
        assertThrows(AccessDeniedException.class, () -> notificationService.markRead(102L));
    }

    // Requirement 12: Mark all read works recipient-specifically
    @Test
    @DisplayName("12. Mark all read operates only on current recipient scope")
    void test12_MarkAllReadRecipientSpecific() {
        // When Admin calls markAllRead
        when(accessService.currentRole()).thenReturn(Role.ADMIN);
        when(notificationRepository.markAllReadForAdmin()).thenReturn(7);
        assertEquals(7, notificationService.markAllRead());
        verify(notificationRepository).markAllReadForAdmin();

        // When Student calls markAllRead
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(99L);
        when(notificationRepository.markAllReadForStudent(99L)).thenReturn(4);
        assertEquals(4, notificationService.markAllRead());
        verify(notificationRepository).markAllReadForStudent(99L);

        // When Teacher calls markAllRead
        when(accessService.currentRole()).thenReturn(Role.TEACHER);
        when(accessService.currentTeacherId()).thenReturn(88L);
        when(notificationRepository.markAllReadForTeacher(88L)).thenReturn(3);
        assertEquals(3, notificationService.markAllRead());
        verify(notificationRepository).markAllReadForTeacher(88L);
    }

    // Requirement 15: Student MUST NOT see Teacher ID in notification response
    @Test
    @DisplayName("15. Student MUST NOT see Teacher ID, while Admin sees both Name and ID")
    void test15_StudentMustNotSeeTeacherId() {
        Teacher teacher = new Teacher();
        teacher.setId(10L);
        teacher.setTeacherId("TEAC018");
        teacher.setFirstName("Rahul");
        teacher.setLastName("Sharma");

        Student student = new Student();
        student.setId(20L);
        student.setStudentId("STU020");

        Notification notification = new Notification();
        notification.setId(1L);
        notification.setTitle("Assignment Update");
        notification.setMessage("Assignment submission deadline is tomorrow.");
        notification.setSenderName("Rahul Sharma");
        notification.setSenderRole("TEACHER");
        notification.setSenderId("TEAC018");
        notification.setRecipientStudent(student);
        notification.setCreatedAt(LocalDateTime.now());

        // When viewed by Student:
        NotificationResponse studentView = notificationService.toResponseForRecipient(notification, Role.STUDENT);
        assertEquals("Rahul Sharma", studentView.senderName());
        assertNull(studentView.senderId(), "Teacher ID must be null for Student recipient");

        // When viewed by Admin:
        NotificationResponse adminView = notificationService.toResponseForRecipient(notification, Role.ADMIN);
        assertEquals("Rahul Sharma", adminView.senderName());
        assertEquals("TEAC018", adminView.senderId(), "Admin must see Teacher ID");

        // When viewed by Teacher:
        NotificationResponse teacherView = notificationService.toResponseForRecipient(notification, Role.TEACHER);
        assertEquals("Rahul Sharma", teacherView.senderName());
        assertEquals("TEAC018", teacherView.senderId(), "Teacher must see Teacher ID");
    }

    // Requirement 16: SSE Stream subscription by authenticated role
    @Test
    @DisplayName("16. SSE stream subscription returns active SseEmitter for authenticated users")
    void test16_SseStreamSubscription() {
        // Admin
        when(accessService.currentRole()).thenReturn(Role.ADMIN);
        assertNotNull(notificationService.subscribeStream());

        // Teacher
        when(accessService.currentRole()).thenReturn(Role.TEACHER);
        when(accessService.currentTeacherId()).thenReturn(10L);
        assertNotNull(notificationService.subscribeStream());

        // Student
        when(accessService.currentRole()).thenReturn(Role.STUDENT);
        when(accessService.currentStudentId()).thenReturn(20L);
        assertNotNull(notificationService.subscribeStream());
    }

    // Requirement 13 & 14: Spring Boot port 8080 used, no port 63342
    @Test
    @DisplayName("13 & 14. Verify application runs on port 8080 and no 63342 hardcoding")
    void test13_14_PortVerification() throws Exception {
        // Check application.properties has server.port=8080
        File appProps = new File("src/main/resources/application.properties");
        assertTrue(appProps.exists());
        String propsContent = Files.readString(appProps.toPath());
        assertTrue(propsContent.contains("server.port=8080"));

        // Check templates for any hardcoded port 63342
        File templateDir = new File("src/main/resources/templates");
        assertFalse(containsPattern(templateDir, "63342"), "No template file should contain port 63342");

        // Check source files for any hardcoded port 63342
        File javaDir = new File("src/main/java");
        assertFalse(containsPattern(javaDir, "63342"), "No java file should contain port 63342");
    }

    private boolean containsPattern(File dir, String pattern) throws Exception {
        if (!dir.exists()) return false;
        File[] files = dir.listFiles();
        if (files == null) return false;
        for (File f : files) {
            if (f.isDirectory()) {
                if (containsPattern(f, pattern)) return true;
            } else if (f.isFile()) {
                String content = Files.readString(f.toPath());
                if (content.contains(pattern)) {
                    // Check if it's the guard avoiding 63342
                    if (content.contains("port === '63342'")) {
                        // This is the safety redirect guard, which is allowed
                        continue;
                    }
                    return true;
                }
            }
        }
        return false;
    }
}
