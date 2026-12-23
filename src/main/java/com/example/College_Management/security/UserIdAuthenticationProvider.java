package com.example.College_Management.security;

import com.example.College_Management.entity.AdminAccount;
import com.example.College_Management.entity.Status;
import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.AdminAccountRepository;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Authenticates Admin, Teacher, and Student users using Email + Password.
 * Existing or newly added users whose BCrypt password hash is not yet set authenticate
 * initially with their institutional ID (e.g. ADM001, TEAC001, STU001), which is lazily encoded.
 */
@Component
public class UserIdAuthenticationProvider implements AuthenticationProvider {

    public static final String DEFAULT_ADMIN_ID = "ADM001";
    public static final String DEFAULT_ADMIN_EMAIL = "admin@edumanage.edu";

    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public UserIdAuthenticationProvider(StudentRepository studentRepository,
                                        TeacherRepository teacherRepository) {
        this(studentRepository, teacherRepository, null, new BCryptPasswordEncoder());
    }

    @Autowired
    public UserIdAuthenticationProvider(StudentRepository studentRepository,
                                        TeacherRepository teacherRepository,
                                        @Autowired(required = false) AdminAccountRepository adminAccountRepository,
                                        @Autowired(required = false) PasswordEncoder passwordEncoder) {
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder != null ? passwordEncoder : new BCryptPasswordEncoder();
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String email = "";
        String rawPassword = "";

        if (authentication instanceof UserIdAuthenticationToken token) {
            email = token.getEmail() == null ? "" : token.getEmail().trim();
            rawPassword = token.getPassword() == null ? "" : token.getPassword();
        } else if (authentication != null) {
            email = authentication.getName() == null ? "" : authentication.getName().trim();
            rawPassword = authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();
        }

        if (email.isEmpty() || rawPassword.isBlank()) {
            throw new BadCredentialsException("Email and password are required");
        }

        // 1. Check AdminAccount repository (or default bootstrap Admin if unseeded)
        Authentication adminAuth = tryAuthenticateAdmin(email, rawPassword);
        if (adminAuth != null) {
            return adminAuth;
        }

        // 2. Check Teacher repository by email
        Authentication teacherAuth = tryAuthenticateTeacher(email, rawPassword);
        if (teacherAuth != null) {
            return teacherAuth;
        }

        // 3. Check Student repository by email
        Authentication studentAuth = tryAuthenticateStudent(email, rawPassword);
        if (studentAuth != null) {
            return studentAuth;
        }

        throw new BadCredentialsException("Invalid email or password");
    }

    private Authentication tryAuthenticateAdmin(String email, String rawPassword) {
        if (adminAccountRepository != null) {
            AdminAccount admin = adminAccountRepository.findFirstByEmailIgnoreCase(email).orElse(null);
            if (admin != null) {
                if (!matchesPassword(rawPassword, admin.getPasswordHash(), admin.getAdminId())) {
                    return null;
                }
                if (admin.getStatus() == Status.INACTIVE) {
                    throw new DisabledException("Your account has been deactivated by Administration.");
                }
                if (admin.getPasswordHash() == null || admin.getPasswordHash().isBlank()) {
                    admin.setPasswordHash(passwordEncoder.encode(admin.getAdminId()));
                    adminAccountRepository.save(admin);
                }
                return authenticated(admin.getAdminId(), "ROLE_ADMIN");
            }
            if (adminAccountRepository.count() == 0
                    && DEFAULT_ADMIN_EMAIL.equalsIgnoreCase(email)
                    && DEFAULT_ADMIN_ID.equals(rawPassword.trim())) {
                return authenticated(DEFAULT_ADMIN_ID, "ROLE_ADMIN");
            }
            return null;
        }
        if (DEFAULT_ADMIN_EMAIL.equalsIgnoreCase(email) && DEFAULT_ADMIN_ID.equals(rawPassword.trim())) {
            return authenticated(DEFAULT_ADMIN_ID, "ROLE_ADMIN");
        }
        return null;
    }

    private Authentication tryAuthenticateTeacher(String email, String rawPassword) {
        List<Teacher> candidates = teacherRepository.findByEmailIgnoreCase(email);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        for (Teacher teacher : candidates) {
            if (matchesPassword(rawPassword, teacher.getPasswordHash(), teacher.getTeacherId())) {
                if (teacher.getStatus() == Status.INACTIVE) {
                    throw new DisabledException("Your account has been deactivated by Administration.");
                }
                if ((teacher.getPasswordHash() == null || teacher.getPasswordHash().isBlank())
                        && teacher.getTeacherId() != null) {
                    teacher.setPasswordHash(passwordEncoder.encode(teacher.getTeacherId()));
                    teacherRepository.save(teacher);
                }
                return authenticated(teacher.getTeacherId(), "ROLE_TEACHER");
            }
        }
        return null;
    }

    private Authentication tryAuthenticateStudent(String email, String rawPassword) {
        Student student = studentRepository.findFirstByEmailIgnoreCase(email).orElse(null);
        if (student == null) {
            return null;
        }
        if (!matchesPassword(rawPassword, student.getPasswordHash(), student.getStudentId())) {
            return null;
        }
        if (student.getStatus() == Status.INACTIVE) {
            throw new DisabledException("Your account has been deactivated by Administration.");
        }
        if ((student.getPasswordHash() == null || student.getPasswordHash().isBlank())
                && student.getStudentId() != null) {
            student.setPasswordHash(passwordEncoder.encode(student.getStudentId()));
            studentRepository.save(student);
        }
        return authenticated(student.getStudentId(), "ROLE_STUDENT");
    }

    private boolean matchesPassword(String rawPassword, String passwordHash, String initialIdPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            return false;
        }
        if (passwordHash != null && !passwordHash.isBlank()) {
            return passwordEncoder.matches(rawPassword, passwordHash);
        }
        return initialIdPassword != null && !initialIdPassword.isBlank()
                && initialIdPassword.equals(rawPassword.trim());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UserIdAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private Authentication authenticated(String userId, String role) {
        return UserIdAuthenticationToken.authenticated(userId, AuthorityUtils.createAuthorityList(role));
    }
}
