package com.example.College_Management.controller;

import com.example.College_Management.dto.*;
import com.example.College_Management.entity.NotificationAudience;
import com.example.College_Management.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationControllerTest {

    private final NotificationService notificationService = mock(NotificationService.class);
    private final NotificationController controller = new NotificationController(notificationService);

    @Test
    void adminSendDispatchesSuccessfully() {
        AdminNotificationRequest request = new AdminNotificationRequest(
                "Holiday", "Tomorrow is holiday", NotificationAudience.ALL, null, null
        );
        when(notificationService.sendByAdmin(request)).thenReturn(10);

        Map<String, Object> response = controller.sendByAdmin(request);

        assertEquals("success", response.get("status"));
        assertEquals(10, response.get("sent"));
        verify(notificationService).sendByAdmin(request);
    }

    @Test
    void teacherSendDispatchesSuccessfully() {
        TeacherNotificationRequest request = new TeacherNotificationRequest(
                "HW", "Complete chapter 4", List.of(1L, 2L), false
        );
        when(notificationService.sendByTeacher(request)).thenReturn(2);

        Map<String, Object> response = controller.sendToStudents(request);

        assertEquals("success", response.get("status"));
        assertEquals(2, response.get("sent"));
        verify(notificationService).sendByTeacher(request);
    }

    @Test
    void teacherSendWithoutPermissionReturns403ViaExceptionHandler() {
        AccessDeniedException ex = new AccessDeniedException("You do not have permission to send notifications to all students");
        ResponseEntity<Map<String, Object>> response = controller.handleAccessDenied(ex);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("error", response.getBody().get("status"));
        assertEquals("You do not have permission to send notifications to all students", response.getBody().get("message"));
    }

    @Test
    void notFoundReturns404ViaExceptionHandler() {
        NoSuchElementException ex = new NoSuchElementException("Notification not found");
        ResponseEntity<Map<String, Object>> response = controller.handleNotFound(ex);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("error", response.getBody().get("status"));
        assertEquals("Notification not found", response.getBody().get("message"));
    }

    @Test
    void illegalArgumentReturns400ViaExceptionHandler() {
        IllegalArgumentException ex = new IllegalArgumentException("No recipient students specified");
        ResponseEntity<Map<String, Object>> response = controller.handleBadRequest(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("error", response.getBody().get("status"));
        assertEquals("No recipient students specified", response.getBody().get("message"));
    }

    @Test
    void getMineReturnsNotificationsForCurrentUser() {
        NotificationResponse r1 = new NotificationResponse(
                1L, "Notice", "Content", "Admin", "ADMIN", "ADM001", LocalDateTime.now(), "02 Oct 2026, 07:00:00 PM", false
        );
        when(notificationService.getMine()).thenReturn(List.of(r1));

        List<NotificationResponse> list = controller.mine();

        assertEquals(1, list.size());
        assertEquals("Notice", list.get(0).title());
        assertEquals("ADM001", list.get(0).senderId());
    }

    @Test
    void markReadUpdatesNotification() {
        NotificationResponse response = new NotificationResponse(
                1L, "Notice", "Content", "Admin", "ADMIN", "ADM001", LocalDateTime.now(), "02 Oct 2026, 07:00:00 PM", true
        );
        when(notificationService.markRead(1L)).thenReturn(response);

        NotificationResponse result = controller.markRead(1L);

        assertTrue(result.read());
        verify(notificationService).markRead(1L);
    }

    @Test
    void markAllReadReturnsCount() {
        when(notificationService.markAllRead()).thenReturn(4);

        Map<String, Object> result = controller.markAllRead();

        assertEquals("success", result.get("status"));
        assertEquals(4, result.get("updated"));
        verify(notificationService).markAllRead();
    }

    @Test
    void teacherRecipientsReturnsStudentList() {
        when(notificationService.teacherRecipients()).thenReturn(List.of(Map.of("id", 1L, "name", "John")));

        List<Map<String, Object>> recipients = controller.teacherRecipients();

        assertEquals(1, recipients.size());
        assertEquals("John", recipients.get(0).get("name"));
    }

    @Test
    void teacherInfoReturnsBroadCastStatus() {
        when(notificationService.getTeacherNotificationInfo()).thenReturn(Map.of("teacherId", "TEAC003", "canBroadcast", true));

        Map<String, Object> info = controller.teacherInfo();

        assertEquals("TEAC003", info.get("teacherId"));
        assertEquals(true, info.get("canBroadcast"));
    }

    @Test
    void preferenceGetAndPutWorks() {
        when(notificationService.soundEnabled()).thenReturn(true);
        when(notificationService.setSoundEnabled(false)).thenReturn(false);

        Map<String, Boolean> getPref = controller.preference();
        assertTrue(getPref.get("soundEnabled"));

        ResponseEntity<Map<String, Boolean>> putPref = controller.updatePreference(new NotificationPreferenceRequest(false));
        assertEquals(HttpStatus.OK, putPref.getStatusCode());
        assertFalse(putPref.getBody().get("soundEnabled"));
    }

    @Test
    void streamReturnsSseEmitterFromService() {
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter emitter = new org.springframework.web.servlet.mvc.method.annotation.SseEmitter();
        when(notificationService.subscribeStream()).thenReturn(emitter);

        org.springframework.web.servlet.mvc.method.annotation.SseEmitter result = controller.stream();

        assertSame(emitter, result);
        verify(notificationService).subscribeStream();
    }
}
