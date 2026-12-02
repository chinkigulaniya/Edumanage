package com.example.College_Management.service;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import com.example.College_Management.security.UserIdAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CurrentUserAccessServiceTest {

    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
    private final CurrentUserAccessService accessService =
            new CurrentUserAccessService(studentRepository, teacherRepository);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void studentCannotAccessAnotherStudentsData() {
        Student student = new Student();
        student.setId(1L);
        when(studentRepository.findByStudentIdIgnoreCase("STU001")).thenReturn(Optional.of(student));
        authenticate("STU001", "ROLE_STUDENT");

        assertThrows(AccessDeniedException.class, () -> accessService.requireStudentAccess(2L));
    }

    @Test
    void teacherCannotAccessAnotherTeachersData() {
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        when(teacherRepository.findByTeacherIdIgnoreCase("TEAC001")).thenReturn(Optional.of(teacher));
        authenticate("TEAC001", "ROLE_TEACHER");

        assertThrows(AccessDeniedException.class, () -> accessService.requireTeacherAccess(2L));
    }

    @Test
    void ownerCanAccessTheirOwnData() {
        Student student = new Student();
        student.setId(1L);
        when(studentRepository.findByStudentIdIgnoreCase("STU001")).thenReturn(Optional.of(student));
        authenticate("STU001", "ROLE_STUDENT");

        assertDoesNotThrow(() -> accessService.requireStudentAccess(1L));
    }

    @Test
    void duplicateNamesDoNotAffectIdentityOrStudentOwnership() {
        Student firstStudent = new Student();
        firstStudent.setId(1L);
        firstStudent.setFirstName("Alex");
        Student sameNamedStudent = new Student();
        sameNamedStudent.setId(2L);
        sameNamedStudent.setFirstName("Alex");
        when(studentRepository.findByStudentIdIgnoreCase("stu001")).thenReturn(Optional.of(firstStudent));
        authenticate("stu001", "ROLE_STUDENT");

        assertDoesNotThrow(() -> accessService.requireStudentAccess(firstStudent.getId()));
        assertThrows(AccessDeniedException.class, () -> accessService.requireStudentAccess(sameNamedStudent.getId()));
    }

    @Test
    void teacherCannotAccessAnotherTeachersStudentEvenWhenNamesMatch() {
        Teacher signedInTeacher = new Teacher();
        signedInTeacher.setId(10L);
        signedInTeacher.setFirstName("Alex");
        Teacher otherTeacher = new Teacher();
        otherTeacher.setId(20L);
        otherTeacher.setFirstName("Alex");
        Student otherTeachersStudent = new Student();
        otherTeachersStudent.setId(99L);
        otherTeachersStudent.setTeacher(otherTeacher);
        when(teacherRepository.findByTeacherIdIgnoreCase("tch010")).thenReturn(Optional.of(signedInTeacher));
        authenticate("tch010", "ROLE_TEACHER");

        assertThrows(AccessDeniedException.class,
                () -> accessService.requireStudentBelongsToTeacher(otherTeachersStudent, signedInTeacher.getId()));
    }

    private void authenticate(String username, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UserIdAuthenticationToken.authenticated(username, AuthorityUtils.createAuthorityList(role)));
    }
}
