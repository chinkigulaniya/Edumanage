package com.example.College_Management.service;

import com.example.College_Management.dto.NotificationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationRealtimeService {
    private static final Logger log = LoggerFactory.getLogger(NotificationRealtimeService.class);
    private static final Long SSE_TIMEOUT = 30 * 60 * 1000L; // 30 minutes

    // Admin emitters (all connected administrators receive admin-bound events)
    private final List<SseEmitter> adminEmitters = new CopyOnWriteArrayList<>();
    // Teacher emitters keyed by Teacher Database ID
    private final Map<Long, List<SseEmitter>> teacherEmitters = new ConcurrentHashMap<>();
    // Student emitters keyed by Student Database ID
    private final Map<Long, List<SseEmitter>> studentEmitters = new ConcurrentHashMap<>();

    public SseEmitter registerAdmin() {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        adminEmitters.add(emitter);
        emitter.onCompletion(() -> adminEmitters.remove(emitter));
        emitter.onTimeout(() -> adminEmitters.remove(emitter));
        emitter.onError(e -> adminEmitters.remove(emitter));
        sendInit(emitter);
        return emitter;
    }

    public SseEmitter registerTeacher(Long teacherId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        teacherEmitters.computeIfAbsent(teacherId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> removeTeacherEmitter(teacherId, emitter));
        emitter.onTimeout(() -> removeTeacherEmitter(teacherId, emitter));
        emitter.onError(e -> removeTeacherEmitter(teacherId, emitter));
        sendInit(emitter);
        return emitter;
    }

    public SseEmitter registerStudent(Long studentId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        studentEmitters.computeIfAbsent(studentId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> removeStudentEmitter(studentId, emitter));
        emitter.onTimeout(() -> removeStudentEmitter(studentId, emitter));
        emitter.onError(e -> removeStudentEmitter(studentId, emitter));
        sendInit(emitter);
        return emitter;
    }

    private void removeTeacherEmitter(Long teacherId, SseEmitter emitter) {
        List<SseEmitter> list = teacherEmitters.get(teacherId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                teacherEmitters.remove(teacherId);
            }
        }
    }

    private void removeStudentEmitter(Long studentId, SseEmitter emitter) {
        List<SseEmitter> list = studentEmitters.get(studentId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                studentEmitters.remove(studentId);
            }
        }
    }

    private void sendInit(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().name("init").data("connected"));
        } catch (Exception ignored) {}
    }

    public void dispatchNotificationToAdmin(NotificationResponse notification) {
        for (SseEmitter emitter : adminEmitters) {
            try {
                emitter.send(SseEmitter.event().name("notification").data(notification));
            } catch (Exception e) {
                adminEmitters.remove(emitter);
            }
        }
    }

    public void dispatchNotificationToTeacher(Long teacherId, NotificationResponse notification) {
        List<SseEmitter> list = teacherEmitters.get(teacherId);
        if (list != null) {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().name("notification").data(notification));
                } catch (Exception e) {
                    list.remove(emitter);
                }
            }
        }
    }

    public void dispatchNotificationToStudent(Long studentId, NotificationResponse notification) {
        List<SseEmitter> list = studentEmitters.get(studentId);
        if (list != null) {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().name("notification").data(notification));
                } catch (Exception e) {
                    list.remove(emitter);
                }
            }
        }
    }
}
