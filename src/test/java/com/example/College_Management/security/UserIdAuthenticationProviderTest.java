package com.example.College_Management.security;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserIdAuthenticationProviderTest {
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
    private final UserIdAuthenticationProvider provider =
            new UserIdAuthenticationProvider(studentRepository, teacherRepository);

    @Test
    void adminUserIdADM001WithUsernameAdminAuthenticates() {
        Authentication authentication = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("ADM001", "admin"));
        assertEquals("ADM001", authentication.getName());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test
    void adminUsernameIsCaseInsensitive() {
        for (String userName : new String[]{"admin", "Admin", "ADMIN", "aDmIn"}) {
            Authentication authentication = provider.authenticate(
                    UserIdAuthenticationToken.unauthenticated("ADM001", userName));
            assertEquals("ADM001", authentication.getName());
            assertTrue(authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")));
        }
    }

    @Test
    void teacherUserIdAndUsernameAuthentication() {
        Teacher teacher = new Teacher();
        teacher.setTeacherId("TCH001");
        teacher.setFirstName("Sarah");
        teacher.setLastName("Connor");
        when(teacherRepository.findByTeacherIdIgnoreCase("TCH001")).thenReturn(Optional.of(teacher));

        Authentication authentication = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("TCH001", "Sarah Connor"));

        assertEquals("TCH001", authentication.getName());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TEACHER")));
    }

    @Test
    void teacherUsernameIsCaseInsensitive() {
        Teacher teacher = new Teacher();
        teacher.setTeacherId("TCH001");
        teacher.setFirstName("Sarah");
        teacher.setLastName("Connor");
        when(teacherRepository.findByTeacherIdIgnoreCase("tch001")).thenReturn(Optional.of(teacher));

        for (String name : new String[]{"sarah connor", "Sarah Connor", "SARAH CONNOR", "sArAh"}) {
            Authentication authentication = provider.authenticate(
                    UserIdAuthenticationToken.unauthenticated("tch001", name));
            assertEquals("TCH001", authentication.getName());
            assertTrue(authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_TEACHER")));
        }
    }

    @Test
    void studentUserIdAndUsernameAuthentication() {
        Student student = new Student();
        student.setStudentId("STU001");
        student.setFirstName("John");
        student.setLastName("Doe");
        when(studentRepository.findByStudentIdIgnoreCase("STU001")).thenReturn(Optional.of(student));

        Authentication authentication = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("STU001", "John Doe"));

        assertEquals("STU001", authentication.getName());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_STUDENT")));
    }

    @Test
    void studentUsernameIsCaseInsensitive() {
        Student student = new Student();
        student.setStudentId("STU001");
        student.setFirstName("John");
        student.setLastName("Doe");
        when(studentRepository.findByStudentIdIgnoreCase("stu001")).thenReturn(Optional.of(student));

        for (String name : new String[]{"john doe", "John Doe", "JOHN DOE", "jOhN"}) {
            Authentication authentication = provider.authenticate(
                    UserIdAuthenticationToken.unauthenticated("stu001", name));
            assertEquals("STU001", authentication.getName());
            assertTrue(authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_STUDENT")));
        }
    }

    @Test
    void wrongUserIdWithCorrectNameIsRejected() {
        when(teacherRepository.findByTeacherIdIgnoreCase("WRONG_ID")).thenReturn(Optional.empty());
        when(studentRepository.findByStudentIdIgnoreCase("WRONG_ID")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("WRONG_ID", "admin")));
    }

    @Test
    void correctUserIdWithWrongNameIsRejected() {
        Teacher teacher = new Teacher();
        teacher.setTeacherId("TCH001");
        teacher.setFirstName("Sarah");
        teacher.setLastName("Connor");
        when(teacherRepository.findByTeacherIdIgnoreCase("TCH001")).thenReturn(Optional.of(teacher));

        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("ADM001", "wrong_admin")));

        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("TCH001", "Wrong Teacher")));
    }

    @Test
    void passwordIsNotRequiredAnywhereInLogin() {
        Teacher teacher = new Teacher();
        teacher.setTeacherId("TCH002");
        teacher.setFirstName("Alice");
        when(teacherRepository.findByTeacherIdIgnoreCase("TCH002")).thenReturn(Optional.of(teacher));

        UserIdAuthenticationToken unauthToken = UserIdAuthenticationToken.unauthenticated("TCH002", "Alice");
        assertNull(unauthToken.getCredentials());

        Authentication authToken = provider.authenticate(unauthToken);
        assertEquals("TCH002", authToken.getName());
        assertNull(authToken.getCredentials());
    }

    @Test
    void emptyOrBlankFieldsAreRejected() {
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("", "admin")));
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("ADM001", "")));
        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("   ", "   ")));
    }

    @Test
    void duplicateNamesDoNotCauseConflictWhenAuthenticatingByUniqueUserId() {
        Teacher teacher1 = new Teacher();
        teacher1.setTeacherId("TCH101");
        teacher1.setFirstName("Alex");
        teacher1.setLastName("Morgan");

        Teacher teacher2 = new Teacher();
        teacher2.setTeacherId("TCH102");
        teacher2.setFirstName("Alex");
        teacher2.setLastName("Morgan");

        when(teacherRepository.findByTeacherIdIgnoreCase("TCH101")).thenReturn(Optional.of(teacher1));
        when(teacherRepository.findByTeacherIdIgnoreCase("TCH102")).thenReturn(Optional.of(teacher2));

        Authentication auth1 = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("TCH101", "Alex Morgan"));
        assertEquals("TCH101", auth1.getName());

        Authentication auth2 = provider.authenticate(
                UserIdAuthenticationToken.unauthenticated("TCH102", "Alex Morgan"));
        assertEquals("TCH102", auth2.getName());
    }

    @Test
    void wrongUserIdWithAnotherPersonsNameIsRejected() {
        Teacher teacher1 = new Teacher();
        teacher1.setTeacherId("TCH201");
        teacher1.setFirstName("Alice");
        teacher1.setLastName("Smith");

        when(teacherRepository.findByTeacherIdIgnoreCase("TCH201")).thenReturn(Optional.of(teacher1));
        when(teacherRepository.findByTeacherIdIgnoreCase("TCH999")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () ->
                provider.authenticate(UserIdAuthenticationToken.unauthenticated("TCH999", "Alice Smith")));
    }
}
