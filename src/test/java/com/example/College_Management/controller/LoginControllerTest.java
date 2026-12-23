package com.example.College_Management.controller;

import com.example.College_Management.entity.Status;
import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import com.example.College_Management.security.UserIdAuthenticationToken;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginControllerTest {

    private final TeacherRepository teacherRepo = mock(TeacherRepository.class);
    private final StudentRepository studentRepo = mock(StudentRepository.class);
    private final LoginController loginController = new LoginController();

    public LoginControllerTest() {
        ReflectionTestUtils.setField(loginController, "teacherRepo", teacherRepo);
        ReflectionTestUtils.setField(loginController, "studentRepo", studentRepo);
    }

    @Test
    void loginPageReturnsAdminLoginView() {
        assertEquals("admin/login", loginController.loginPage());

        org.springframework.ui.ConcurrentModel model = new org.springframework.ui.ConcurrentModel();
        assertEquals("admin/login", loginController.loginPage(model));
        assertEquals(false, model.getAttribute("emailOtpConfigured"));
        assertEquals(false, model.getAttribute("smsOtpConfigured"));
    }

    @Test
    void successfulAdminLoginOpensAdminDashboard() {
        UserIdAuthenticationToken adminAuth = UserIdAuthenticationToken.authenticated(
                "ADM001", AuthorityUtils.createAuthorityList("ROLE_ADMIN"));

        String view = loginController.redirectAfterLogin(adminAuth);
        assertEquals("redirect:/admin/dashboard", view);
    }

    @Test
    void successfulTeacherLoginOpensTeacherDashboard() {
        Teacher teacher = new Teacher();
        teacher.setId(42L);
        teacher.setTeacherId("TCH001");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH001")).thenReturn(Optional.of(teacher));

        UserIdAuthenticationToken teacherAuth = UserIdAuthenticationToken.authenticated(
                "TCH001", AuthorityUtils.createAuthorityList("ROLE_TEACHER"));

        String view = loginController.redirectAfterLogin(teacherAuth);
        assertEquals("redirect:/teacher/dashboard/42", view);
    }

    @Test
    void successfulStudentLoginOpensStudentDashboard() {
        Student student = new Student();
        student.setId(99L);
        student.setStudentId("STU001");
        when(studentRepo.findByStudentIdIgnoreCase("STU001")).thenReturn(Optional.of(student));

        UserIdAuthenticationToken studentAuth = UserIdAuthenticationToken.authenticated(
                "STU001", AuthorityUtils.createAuthorityList("ROLE_STUDENT"));

        String view = loginController.redirectAfterLogin(studentAuth);
        assertEquals("redirect:/student/dashboard/99", view);
    }

    @Test
    void inactiveTeacherAndStudentRedirectToInactiveLoginError() {
        Teacher teacher = new Teacher();
        teacher.setId(42L);
        teacher.setTeacherId("TCH001");
        teacher.setStatus(Status.INACTIVE);
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH001")).thenReturn(Optional.of(teacher));

        Student student = new Student();
        student.setId(99L);
        student.setStudentId("STU001");
        student.setStatus(Status.INACTIVE);
        when(studentRepo.findByStudentIdIgnoreCase("STU001")).thenReturn(Optional.of(student));

        UserIdAuthenticationToken teacherAuth = UserIdAuthenticationToken.authenticated(
                "TCH001", AuthorityUtils.createAuthorityList("ROLE_TEACHER"));
        UserIdAuthenticationToken studentAuth = UserIdAuthenticationToken.authenticated(
                "STU001", AuthorityUtils.createAuthorityList("ROLE_STUDENT"));

        assertEquals("redirect:/login?inactive", loginController.redirectAfterLogin(teacherAuth));
        assertEquals("redirect:/login?inactive", loginController.redirectAfterLogin(studentAuth));
    }
}
