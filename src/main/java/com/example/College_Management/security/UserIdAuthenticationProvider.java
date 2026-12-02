package com.example.College_Management.security;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.stereotype.Component;

/** Authenticates by unique User ID and verifying User Name. No password credential is read or stored. */
@Component
public class UserIdAuthenticationProvider implements AuthenticationProvider {
    private static final String ADMIN_ID = "ADM001";
    private static final String ADMIN_USER_NAME = "admin";
    private static final String ADMIN_PRINCIPAL = "ADM001";

    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;

    public UserIdAuthenticationProvider(StudentRepository studentRepository, TeacherRepository teacherRepository) {
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String suppliedId = "";
        String suppliedName = "";

        if (authentication instanceof UserIdAuthenticationToken token) {
            suppliedId = token.getUserId() == null ? "" : token.getUserId().trim();
            suppliedName = token.getUserName() == null ? "" : token.getUserName().trim();
        } else if (authentication != null) {
            suppliedId = authentication.getName() == null ? "" : authentication.getName().trim();
        }

        if (suppliedId.isEmpty() || suppliedName.isEmpty()) {
            throw new BadCredentialsException("User ID and User Name are required");
        }

        // 1. Admin login: User ID ADM001 (or admin), User Name admin (case-insensitive)
        if (ADMIN_ID.equalsIgnoreCase(suppliedId) || "admin".equalsIgnoreCase(suppliedId)) {
            if (ADMIN_USER_NAME.equalsIgnoreCase(suppliedName)) {
                return authenticated(ADMIN_PRINCIPAL, "ROLE_ADMIN");
            } else {
                throw new BadCredentialsException("User Name does not match Admin identifier");
            }
        }

        // 2. Teacher login: unique Teacher User ID + case-insensitive Teacher User Name
        Teacher teacher = teacherRepository.findByTeacherIdIgnoreCase(suppliedId).orElse(null);
        if (teacher != null) {
            if (matchesName(suppliedName, teacher.getFirstName(), teacher.getLastName())) {
                return authenticated(teacher.getTeacherId(), "ROLE_TEACHER");
            } else {
                throw new BadCredentialsException("User Name does not match Teacher record");
            }
        }

        // 3. Student login: unique Student User ID + case-insensitive Student User Name
        Student student = studentRepository.findByStudentIdIgnoreCase(suppliedId).orElse(null);
        if (student != null) {
            if (matchesName(suppliedName, student.getFirstName(), student.getLastName())) {
                return authenticated(student.getStudentId(), "ROLE_STUDENT");
            } else {
                throw new BadCredentialsException("User Name does not match Student record");
            }
        }

        throw new BadCredentialsException("Unknown User ID");
    }

    private boolean matchesName(String suppliedName, String firstName, String lastName) {
        if (suppliedName == null || suppliedName.isBlank()) return false;
        String cleanSupplied = suppliedName.trim();
        if (firstName != null && firstName.trim().equalsIgnoreCase(cleanSupplied)) {
            return true;
        }
        if (lastName != null && lastName.trim().equalsIgnoreCase(cleanSupplied)) {
            return true;
        }
        String fullName = ((firstName == null ? "" : firstName.trim()) + " " +
                           (lastName == null ? "" : lastName.trim())).trim();
        return !fullName.isEmpty() && fullName.equalsIgnoreCase(cleanSupplied);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UserIdAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private Authentication authenticated(String userId, String role) {
        return UserIdAuthenticationToken.authenticated(userId, AuthorityUtils.createAuthorityList(role));
    }
}
