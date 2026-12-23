package com.example.College_Management.security;

import com.example.College_Management.entity.AdminAccount;
import com.example.College_Management.entity.Status;
import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.AdminAccountRepository;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserIdAuthenticationProviderTest {

    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
    private final AdminAccountRepository adminAccountRepository = mock(AdminAccountRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final UserIdAuthenticationProvider provider = new UserIdAuthenticationProvider(
            studentRepository, teacherRepository, adminAccountRepository, passwordEncoder);

    @Test
    void adminAuthenticatesWithEmailAndInitialOrChangedPassword() {
        AdminAccount admin = new AdminAccount();
        admin.setId(1L);
        admin.setAdminId("ADM001");
        admin.setEmail("admin@edumanage.edu");
        admin.setPasswordHash(passwordEncoder.encode("ADM001"));
        admin.setStatus(Status.ACTIVE);
        when(adminAccountRepository.findFirstByEmailIgnoreCase("Admin@EduManage.edu")).thenReturn(Optional.of(admin));
        when(adminAccountRepository.findFirstByEmailIgnoreCase("admin@edumanage.edu")).thenReturn(Optional.of(admin));

        Authentication auth = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("Admin@EduManage.edu", "ADM001"));

        assertEquals("ADM001", auth.getName());
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));

        // Custom changed password works cleanly
        admin.setPasswordHash(passwordEncoder.encode("StrongAdmin#99"));
        Authentication updatedAuth = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("admin@edumanage.edu", "StrongAdmin#99"));
        assertEquals("ADM001", updatedAuth.getName());
    }

    @Test
    void teacherAuthenticatesWithEmailAndInitialIdPasswordAndBackfillsHash() {
        Teacher teacher = new Teacher();
        teacher.setId(10L);
        teacher.setTeacherId("TCH001");
        teacher.setEmail("sarah@school.edu");
        teacher.setFirstName("Sarah");
        teacher.setLastName("Connor");
        teacher.setPasswordHash(null); // legacy account before password backfill
        when(adminAccountRepository.findFirstByEmailIgnoreCase("sarah@school.edu")).thenReturn(Optional.empty());
        when(teacherRepository.findByEmailIgnoreCase("sarah@school.edu")).thenReturn(List.of(teacher));

        Authentication auth = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("sarah@school.edu", "TCH001"));

        assertEquals("TCH001", auth.getName());
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_TEACHER")));
        assertNotNull(teacher.getPasswordHash());
        assertTrue(passwordEncoder.matches("TCH001", teacher.getPasswordHash()));
        verify(teacherRepository).save(teacher);
    }

    @Test
    void studentAuthenticatesWithEmailAndPasswordAndRejectsOldNameLogin() {
        Student student = new Student();
        student.setId(20L);
        student.setStudentId("STU001");
        student.setEmail("john@school.edu");
        student.setFirstName("John");
        student.setLastName("Doe");
        student.setPasswordHash(passwordEncoder.encode("SecretPass#1"));
        when(adminAccountRepository.findFirstByEmailIgnoreCase("john@school.edu")).thenReturn(Optional.empty());
        when(teacherRepository.findByEmailIgnoreCase("john@school.edu")).thenReturn(List.of());
        when(studentRepository.findFirstByEmailIgnoreCase("john@school.edu")).thenReturn(Optional.of(student));

        // Name-only login must fail
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("john@school.edu", "John Doe")));

        // Wrong password must fail
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("john@school.edu", "STU001")));

        // Exact email + password succeeds
        Authentication auth = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("john@school.edu", "SecretPass#1"));
        assertEquals("STU001", auth.getName());
        assertTrue(auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_STUDENT")));
    }

    @Test
    void emptyEmailOrPasswordRejected() {
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("", "ADM001")));
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("admin@edumanage.edu", "")));
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("   ", "   ")));
    }

    @Test
    void inactiveTeacherAndStudentBlockedEvenWithValidPassword() {
        Teacher inactiveTeacher = new Teacher();
        inactiveTeacher.setTeacherId("TCH300");
        inactiveTeacher.setEmail("meera@school.edu");
        inactiveTeacher.setStatus(Status.INACTIVE);
        when(teacherRepository.findByEmailIgnoreCase("meera@school.edu")).thenReturn(List.of(inactiveTeacher));

        Student inactiveStudent = new Student();
        inactiveStudent.setStudentId("STU300");
        inactiveStudent.setEmail("rohan@school.edu");
        inactiveStudent.setStatus(Status.INACTIVE);
        when(studentRepository.findFirstByEmailIgnoreCase("rohan@school.edu")).thenReturn(Optional.of(inactiveStudent));

        assertThrows(DisabledException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("meera@school.edu", "TCH300")));
        assertThrows(DisabledException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("rohan@school.edu", "STU300")));
    }
}
