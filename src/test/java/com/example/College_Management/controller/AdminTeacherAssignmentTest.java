package com.example.College_Management.controller;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.IdGeneratorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminTeacherAssignmentTest {

    private final StudentRepository studentRepo = mock(StudentRepository.class);
    private final TeacherRepository teacherRepo = mock(TeacherRepository.class);
    private final IdGeneratorService idGen = mock(IdGeneratorService.class);
    private final CurrentUserAccessService accessService = mock(CurrentUserAccessService.class);

    private final AdminController controller = new AdminController();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "studentRepo", studentRepo);
        ReflectionTestUtils.setField(controller, "teacherRepo", teacherRepo);
        ReflectionTestUtils.setField(controller, "idGeneratorService", idGen);
        ReflectionTestUtils.setField(controller, "currentUserAccessService", accessService);
    }

    @Test
    void adminCanAssignExistingTeacherToStudent() {
        Student student = new Student();
        student.setId(100L);

        Teacher teacher = new Teacher();
        teacher.setId(200L);
        teacher.setTeacherId("TEAC200");
        teacher.setFirstName("Dr.");
        teacher.setLastName("Watson");

        when(studentRepo.findById(100L)).thenReturn(Optional.of(student));
        when(teacherRepo.findById(200L)).thenReturn(Optional.of(teacher));

        Map<String, Object> result = controller.assignTeacher(Map.of("studentId", 100L, "teacherId", 200L));

        assertEquals("success", result.get("status"));
        assertEquals("TEAC200", result.get("teacherId"));
        assertSame(teacher, student.getTeacher());
        verify(studentRepo).save(student);
    }

    @Test
    void adminCanUnassignTeacherFromStudent() {
        Student student = new Student();
        student.setId(100L);
        Teacher currentTeacher = new Teacher();
        currentTeacher.setId(200L);
        student.setTeacher(currentTeacher);

        when(studentRepo.findById(100L)).thenReturn(Optional.of(student));

        java.util.HashMap<String, Object> payload = new java.util.HashMap<>();
        payload.put("studentId", 100L);
        payload.put("teacherId", null);
        Map<String, Object> result = controller.assignTeacher(payload);

        assertEquals("success", result.get("status"));
        assertNull(student.getTeacher());
        verify(studentRepo).save(student);
    }

    @Test
    void invalidTeacherIdFailsAssignment() {
        Student student = new Student();
        student.setId(100L);

        when(studentRepo.findById(100L)).thenReturn(Optional.of(student));
        when(teacherRepo.findById(999L)).thenReturn(Optional.empty());

        Map<String, Object> result = controller.assignTeacher(Map.of("studentId", 100L, "teacherId", 999L));

        assertEquals("error", result.get("status"));
        verify(studentRepo, never()).save(any());
    }

    @Test
    void adminCanToggleTeacherBroadcastPermission() {
        Teacher teacher = new Teacher();
        teacher.setId(200L);
        teacher.setTeacherId("TEAC200");
        teacher.setCanBroadcastToAllStudents(false);

        when(teacherRepo.findById(200L)).thenReturn(Optional.of(teacher));

        Map<String, Object> result = controller.toggleBroadcastPermission(200L, Map.of("canBroadcast", true));

        assertEquals("success", result.get("status"));
        assertTrue(teacher.isCanBroadcastToAllStudents());
        verify(teacherRepo).save(teacher);
    }
}
