package com.example.College_Management.service;

import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.entity.Role;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CurrentUserAccessService {
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;

    public CurrentUserAccessService(StudentRepository studentRepository, TeacherRepository teacherRepository) {
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
    }

    public void requireStudentAccess(Long studentId) {
        if (hasRole("ROLE_ADMIN")) return;
        if (!currentStudentId().equals(studentId)) {
            throw new AccessDeniedException("Students may access only their own data");
        }
    }

    public void requireStudentOrAssignedTeacherAccess(Long studentId) {
        if (hasRole("ROLE_ADMIN")) return;
        Role role = currentRole();
        if (role == Role.STUDENT) {
            if (!currentStudentId().equals(studentId)) {
                throw new AccessDeniedException("Students may access only their own data");
            }
            return;
        }
        if (role == Role.TEACHER) {
            Long teacherId = currentTeacherId();
            Student student = studentRepository.findByIdWithTeacher(studentId)
                    .orElseThrow(() -> new AccessDeniedException("Student not found"));
            requireStudentBelongsToTeacher(student, teacherId);
            return;
        }
        throw new AccessDeniedException("Access denied for current user");
    }

    public Long currentStudentId() {
        String uid = userId();
        if (uid == null || uid.isBlank()) {
            throw new AccessDeniedException("Authenticated student ID is missing");
        }
        Optional<Student> studentOpt = studentRepository.findByStudentIdIgnoreCase(uid.trim());
        if (studentOpt.isPresent()) {
            return studentOpt.get().getId();
        }
        try {
            Long numericId = Long.parseLong(uid.trim());
            Optional<Student> byId = studentRepository.findById(numericId);
            if (byId.isPresent()) {
                return byId.get().getId();
            }
        } catch (NumberFormatException ignored) {}

        Optional<Student> byEmail = studentRepository.findAll().stream()
                .filter(s -> s.getEmail() != null && s.getEmail().equalsIgnoreCase(uid.trim()))
                .findFirst();
        if (byEmail.isPresent()) {
            return byEmail.get().getId();
        }
        throw new AccessDeniedException("Authenticated student was not found for user: " + uid);
    }

    public Long currentTeacherId() {
        String uid = userId();
        if (uid == null || uid.isBlank()) {
            throw new AccessDeniedException("Authenticated teacher ID is missing");
        }
        Optional<Teacher> teacherOpt = teacherRepository.findByTeacherIdIgnoreCase(uid.trim());
        if (teacherOpt.isPresent()) {
            return teacherOpt.get().getId();
        }
        try {
            Long numericId = Long.parseLong(uid.trim());
            Optional<Teacher> byId = teacherRepository.findById(numericId);
            if (byId.isPresent()) {
                return byId.get().getId();
            }
        } catch (NumberFormatException ignored) {}

        Optional<Teacher> byEmail = teacherRepository.findAll().stream()
                .filter(t -> t.getEmail() != null && t.getEmail().equalsIgnoreCase(uid.trim()))
                .findFirst();
        if (byEmail.isPresent()) {
            return byEmail.get().getId();
        }
        throw new AccessDeniedException("Authenticated teacher was not found for user: " + uid);
    }

    public Role currentRole() {
        if (hasRole("ROLE_ADMIN") || hasRole("ADMIN")) return Role.ADMIN;
        if (hasRole("ROLE_TEACHER") || hasRole("TEACHER")) return Role.TEACHER;
        if (hasRole("ROLE_STUDENT") || hasRole("STUDENT")) return Role.STUDENT;
        throw new AccessDeniedException("A supported role is required");
    }

    public void requireAdmin() {
        requireRole(Role.ADMIN);
    }

    public void requireTeacherAccess(Long teacherId) {
        if (hasRole("ROLE_ADMIN") || hasRole("ADMIN")) return;
        Long currentId = currentTeacherId();
        if (!currentId.equals(teacherId)) {
            throw new AccessDeniedException("Teachers may access only their own data");
        }
    }

    public void requireStudentBelongsToTeacher(Student student, Long teacherId) {
        requireTeacherAccess(teacherId);
        if (student == null || student.getTeacher() == null || !student.getTeacher().getId().equals(teacherId)) {
            throw new AccessDeniedException("Student is not assigned to this teacher");
        }
    }

    public boolean hasRole(String role) {
        if (role == null) return false;
        String rawRole = role.startsWith("ROLE_") ? role.substring(5) : role;
        String prefixedRole = "ROLE_" + rawRole;
        return authentication().getAuthorities().stream().anyMatch(authority -> {
            String auth = authority.getAuthority();
            return auth != null && (auth.equalsIgnoreCase(rawRole) || auth.equalsIgnoreCase(prefixedRole));
        });
    }

    private void requireRole(Role role) {
        if (currentRole() != role) {
            throw new AccessDeniedException("This action requires the " + role + " role");
        }
    }

    /** The principal is always the canonical teacher/student User ID, never a name. */
    public String userId() { return authentication().getName(); }

    public String currentDisplayName() {
        try {
            Role role = currentRole();
            if (role == Role.ADMIN) return "Admin";
            if (role == Role.TEACHER) {
                Long tid = currentTeacherId();
                return teacherRepository.findById(tid)
                        .map(t -> t.getFirstName() + " " + t.getLastName())
                        .orElse("Teacher");
            }
            if (role == Role.STUDENT) {
                Long sid = currentStudentId();
                return studentRepository.findById(sid)
                        .map(s -> s.getFirstName() + " " + s.getLastName())
                        .orElse("Student");
            }
        } catch (Exception ignored) {}
        return userId();
    }

    private Authentication authentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication is required");
        }
        return authentication;
    }
}
