package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Manages initial ID-based BCrypt password seeding, logged-in password changes,
 * and email/phone OTP verification for Forgot Password recovery.
 */
@Service
public class AuthAccountService {

    public static final int OTP_EXPIRY_MINUTES = 10;
    public static final int OTP_MAX_ATTEMPTS = 5;
    public static final int OTP_COOLDOWN_SECONDS = 30;
    public static final int MIN_PASSWORD_LENGTH = 6;

    private final AdminAccountRepository adminRepo;
    private final TeacherRepository teacherRepo;
    private final StudentRepository studentRepo;
    private final PasswordResetOtpRepository otpRepo;
    private final PasswordEncoder passwordEncoder;
    private final OtpDeliveryService otpDeliveryService;
    private final SecureRandom secureRandom = new SecureRandom();

    private String defaultAdminId = "ADM001";
    private String defaultAdminEmail = "admin@edumanage.edu";
    private String defaultAdminPhone = "+919999999999";
    private String defaultAdminPassword = "ADM001";

    @Autowired
    public AuthAccountService(AdminAccountRepository adminRepo,
                              TeacherRepository teacherRepo,
                              StudentRepository studentRepo,
                              PasswordResetOtpRepository otpRepo,
                              PasswordEncoder passwordEncoder,
                              OtpDeliveryService otpDeliveryService,
                              @Value("${app.admin.id:ADM001}") String defaultAdminId,
                              @Value("${app.admin.email:admin@edumanage.edu}") String defaultAdminEmail,
                              @Value("${app.admin.phone:+919999999999}") String defaultAdminPhone,
                              @Value("${app.admin.initial-password:ADM001}") String defaultAdminPassword) {
        this.adminRepo = adminRepo;
        this.teacherRepo = teacherRepo;
        this.studentRepo = studentRepo;
        this.otpRepo = otpRepo;
        this.passwordEncoder = passwordEncoder;
        this.otpDeliveryService = otpDeliveryService;
        this.defaultAdminId = nonBlank(defaultAdminId, "ADM001");
        this.defaultAdminEmail = nonBlank(defaultAdminEmail, "admin@edumanage.edu");
        this.defaultAdminPhone = nonBlank(defaultAdminPhone, "+919999999999");
        this.defaultAdminPassword = nonBlank(defaultAdminPassword, "ADM001");
    }

    /**
     * Ensures Admin exists with an encoded initial ID password and backfills
     * any existing Student/Teacher accounts missing a hashed password.
     */
    @Transactional
    public void seedDefaultsAndBackfillPasswords() {
        if (adminRepo != null && adminRepo.findFirstByAdminIdIgnoreCase(defaultAdminId).isEmpty()) {
            AdminAccount admin = new AdminAccount();
            admin.setAdminId(defaultAdminId);
            admin.setFullName("Principal / Administrator");
            admin.setEmail(defaultAdminEmail);
            admin.setPhone(defaultAdminPhone);
            admin.setPasswordHash(passwordEncoder.encode(defaultAdminPassword));
            admin.setPasswordChanged(false);
            admin.setStatus(Status.ACTIVE);
            adminRepo.save(admin);
        }

        if (teacherRepo != null) {
            for (Teacher t : safeList(teacherRepo.findAll())) {
                if (t.getPasswordHash() == null || t.getPasswordHash().isBlank()) {
                    initializeTeacherPassword(t);
                    teacherRepo.save(t);
                }
            }
        }

        if (studentRepo != null) {
            for (Student s : safeList(studentRepo.findAll())) {
                if (s.getPasswordHash() == null || s.getPasswordHash().isBlank()) {
                    initializeStudentPassword(s);
                    studentRepo.save(s);
                }
            }
        }
    }

    public void initializeStudentPassword(Student student) {
        if (student == null || (student.getPasswordHash() != null && !student.getPasswordHash().isBlank())) {
            return;
        }
        String code = student.getStudentId();
        if (code != null && !code.isBlank()) {
            student.setPasswordHash(passwordEncoder.encode(code.trim()));
            student.setPasswordChanged(false);
        }
    }

    public void initializeTeacherPassword(Teacher teacher) {
        if (teacher == null || (teacher.getPasswordHash() != null && !teacher.getPasswordHash().isBlank())) {
            return;
        }
        String code = teacher.getTeacherId();
        if (code != null && !code.isBlank()) {
            teacher.setPasswordHash(passwordEncoder.encode(code.trim()));
            teacher.setPasswordChanged(false);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentUserSecurityProfile() {
        AccountRef account = resolveAuthenticatedAccount();
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("role", account.role());
        profile.put("userCode", account.code());
        profile.put("fullName", account.fullName());
        profile.put("email", account.email());
        profile.put("phone", account.phone());
        profile.put("passwordChanged", account.passwordChanged());
        return profile;
    }

    @Transactional
    public Map<String, Object> changePasswordForCurrentUser(String currentPassword,
                                                            String newPassword,
                                                            String confirmPassword,
                                                            String updatedEmail,
                                                            String updatedPhone) {
        AccountRef account = resolveAuthenticatedAccount();

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException("Please enter your current password.");
        }
        if (!matchesCurrentPassword(currentPassword, account.passwordHash(), account.code())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }

        validateNewPassword(newPassword, confirmPassword);
        if (matchesCurrentPassword(newPassword, account.passwordHash(), account.code())) {
            throw new IllegalArgumentException("New password must be different from your current password.");
        }

        String encoded = passwordEncoder.encode(newPassword);
        applyUpdatedCredentials(account, encoded, updatedEmail, updatedPhone);

        return Map.of(
                "status", "success",
                "passwordChanged", true,
                "message", "Password updated successfully! Use your new password next time you sign in."
        );
    }

    @Transactional
    public Map<String, Object> requestForgotPasswordOtp(String channelRaw, String identifierRaw) {
        String identifier = identifierRaw == null ? "" : identifierRaw.trim();
        if (identifier.isEmpty()) {
            throw new IllegalArgumentException("Please enter your registered email address or phone number.");
        }

        String channel = resolveChannel(channelRaw, identifier);
        AccountRef account = findAccountForRecovery(channel, identifier)
                .orElseThrow(() -> new NoSuchElementException(
                        "No active account found matching that " + ("PHONE".equals(channel) ? "phone number." : "email address.")));

        if (account.status() == Status.INACTIVE) {
            throw new AccessDeniedException("Your account is deactivated by Administration. Password reset is disabled.");
        }

        // Cooldown guard
        otpRepo.findTopByAccountRoleAndAccountIdOrderByCreatedAtDesc(account.role(), account.id())
                .ifPresent(prev -> {
                    if (!prev.isUsed() && prev.getCreatedAt() != null) {
                        long elapsed = Duration.between(prev.getCreatedAt(), LocalDateTime.now()).getSeconds();
                        if (elapsed < OTP_COOLDOWN_SECONDS) {
                            throw new IllegalStateException("Please wait " + (OTP_COOLDOWN_SECONDS - elapsed)
                                    + " seconds before requesting a new OTP.");
                        }
                    }
                });

        // Invalidate previous un-used OTPs for this account
        for (PasswordResetOtp existing : safeList(otpRepo.findByAccountRoleAndAccountIdAndUsedFalse(account.role(), account.id()))) {
            existing.setUsed(true);
            otpRepo.save(existing);
        }

        String destination = "PHONE".equals(channel) ? account.phone() : account.email();
        String otpCode = generateSixDigitOtp();

        PasswordResetOtp record = new PasswordResetOtp();
        record.setAccountRole(account.role());
        record.setAccountId(account.id());
        record.setAccountCode(account.code());
        record.setChannel(channel);
        record.setDestination(destination);
        record.setOtpHash(passwordEncoder.encode(otpCode));
        record.setExpiresAt(LocalDateTime.now().plusMinutes(OTP_EXPIRY_MINUTES));
        PasswordResetOtp saved = otpRepo.save(record);

        OtpDeliveryService.DeliveryResult delivery = otpDeliveryService.sendOtp(
                channel, destination, account.fullName(), otpCode, OTP_EXPIRY_MINUTES);

        if (!delivery.gatewayDispatched() && delivery.devPreviewOtp() == null) {
            String err = (delivery.failureReason() != null && !delivery.failureReason().isBlank())
                    ? delivery.failureReason()
                    : "Unable to dispatch OTP right now. Please try again later.";
            throw new IllegalStateException(err);
        }

        String masked = OtpDeliveryService.maskDestination(channel, destination);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "success");
        res.put("otpId", saved.getId());
        res.put("channel", channel);
        res.put("maskedDestination", masked);
        res.put("expiresInMinutes", OTP_EXPIRY_MINUTES);
        res.put("gatewayDispatched", delivery.gatewayDispatched());
        if (delivery.devPreviewOtp() != null) {
            res.put("devPreviewOtp", delivery.devPreviewOtp());
        }
        res.put("message", delivery.gatewayDispatched()
                ? "6-digit OTP sent to " + masked + " (valid for " + OTP_EXPIRY_MINUTES + " minutes)."
                : "Dev OTP generated for " + masked + " (valid for " + OTP_EXPIRY_MINUTES + " minutes).");
        return res;
    }

    @Transactional
    public Map<String, Object> verifyForgotPasswordOtp(Long otpId, String otpRaw) {
        if (otpId == null) {
            throw new IllegalArgumentException("OTP reference is missing. Request a fresh OTP.");
        }
        String otp = otpRaw == null ? "" : otpRaw.trim();
        if (otp.length() != 6) {
            throw new IllegalArgumentException("Please enter the 6-digit OTP.");
        }

        PasswordResetOtp record = otpRepo.findById(otpId)
                .orElseThrow(() -> new NoSuchElementException("OTP session not found. Please request a new OTP."));

        if (record.isUsed()) {
            throw new IllegalStateException("This OTP has already been used or superseded. Request a new OTP.");
        }
        if (record.getExpiresAt().isBefore(LocalDateTime.now())) {
            record.setUsed(true);
            otpRepo.save(record);
            throw new IllegalStateException("OTP has expired. Please request a new OTP.");
        }
        if (record.getAttemptCount() >= OTP_MAX_ATTEMPTS) {
            record.setUsed(true);
            otpRepo.save(record);
            throw new IllegalStateException("Too many incorrect OTP attempts. Request a new OTP.");
        }

        if (!passwordEncoder.matches(otp, record.getOtpHash())) {
            record.setAttemptCount(record.getAttemptCount() + 1);
            if (record.getAttemptCount() >= OTP_MAX_ATTEMPTS) {
                record.setUsed(true);
            }
            otpRepo.save(record);
            int left = Math.max(0, OTP_MAX_ATTEMPTS - record.getAttemptCount());
            throw new IllegalArgumentException(left > 0
                    ? "Incorrect OTP. " + left + " attempt(s) remaining."
                    : "Incorrect OTP. Maximum attempts reached; please request a new OTP.");
        }

        String token = UUID.randomUUID().toString();
        record.setVerified(true);
        record.setResetToken(token);
        otpRepo.save(record);

        return Map.of(
                "status", "success",
                "resetToken", token,
                "accountRole", record.getAccountRole(),
                "maskedDestination", OtpDeliveryService.maskDestination(record.getChannel(), record.getDestination()),
                "message", "OTP verified! Set or generate your new password below."
        );
    }

    @Transactional
    public Map<String, Object> resetPasswordWithToken(String resetTokenRaw,
                                                      String newPassword,
                                                      String confirmPassword) {
        String resetToken = resetTokenRaw == null ? "" : resetTokenRaw.trim();
        if (resetToken.isEmpty()) {
            throw new IllegalArgumentException("Missing verification token. Verify your OTP first.");
        }

        validateNewPassword(newPassword, confirmPassword);

        PasswordResetOtp record = otpRepo.findFirstByResetTokenAndUsedFalseOrderByCreatedAtDesc(resetToken)
                .orElseThrow(() -> new IllegalStateException("Invalid or expired password reset session."));

        if (!record.isVerified() || record.isUsed() || record.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Verification session has expired. Please verify a fresh OTP.");
        }

        AccountRef account = loadAccountByRoleAndId(record.getAccountRole(), record.getAccountId())
                .orElseThrow(() -> new NoSuchElementException("Target user account could not be found."));

        if (account.status() == Status.INACTIVE) {
            throw new AccessDeniedException("This account is deactivated by Administration.");
        }

        String encoded = passwordEncoder.encode(newPassword);
        applyUpdatedCredentials(account, encoded, null, null);

        record.setUsed(true);
        otpRepo.save(record);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "success");
        res.put("loginEmail", account.email());
        res.put("message", "New password saved! Sign in using " + account.email() + " and your new password.");
        return res;
    }

    private Optional<AccountRef> findAccountForRecovery(String channel, String identifier) {
        if ("PHONE".equals(channel)) {
            return findByNormalizedPhone(identifier);
        }
        return findByEmailIgnoreCase(identifier);
    }

    private Optional<AccountRef> findByEmailIgnoreCase(String email) {
        if (adminRepo != null) {
            Optional<AdminAccount> admin = adminRepo.findFirstByEmailIgnoreCase(email);
            if (admin.isPresent()) {
                return Optional.of(fromAdmin(admin.get()));
            }
        }
        if (teacherRepo != null) {
            List<Teacher> teachers = safeList(teacherRepo.findByEmailIgnoreCase(email));
            if (!teachers.isEmpty()) {
                return Optional.of(fromTeacher(teachers.get(0)));
            }
        }
        if (studentRepo != null) {
            Optional<Student> student = studentRepo.findFirstByEmailIgnoreCase(email);
            if (student.isPresent()) {
                return Optional.of(fromStudent(student.get()));
            }
        }
        return Optional.empty();
    }

    private Optional<AccountRef> findByNormalizedPhone(String inputPhone) {
        String normalizedInput = normalizeDigits(inputPhone);
        if (normalizedInput.length() < 6) {
            throw new IllegalArgumentException("Please enter a valid phone number.");
        }

        if (adminRepo != null) {
            for (AdminAccount a : safeList(adminRepo.findAll())) {
                if (phoneMatches(a.getPhone(), inputPhone, normalizedInput)) {
                    return Optional.of(fromAdmin(a));
                }
            }
        }
        if (teacherRepo != null) {
            for (Teacher t : safeList(teacherRepo.findAll())) {
                if (phoneMatches(t.getPhone(), inputPhone, normalizedInput)) {
                    return Optional.of(fromTeacher(t));
                }
            }
        }
        if (studentRepo != null) {
            for (Student s : safeList(studentRepo.findAll())) {
                if (phoneMatches(s.getPhone(), inputPhone, normalizedInput)) {
                    return Optional.of(fromStudent(s));
                }
            }
        }
        return Optional.empty();
    }

    private AccountRef resolveAuthenticatedAccount() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authentication required");
        }
        String code = auth.getName();
        boolean isAdmin = hasRole(auth, "ROLE_ADMIN");
        boolean isTeacher = hasRole(auth, "ROLE_TEACHER");
        boolean isStudent = hasRole(auth, "ROLE_STUDENT");

        if (isAdmin && adminRepo != null) {
            AdminAccount a = adminRepo.findFirstByAdminIdIgnoreCase(code)
                    .orElseGet(() -> adminRepo.findAll().stream().findFirst().orElse(null));
            if (a != null) return fromAdmin(a);
        }
        if (isTeacher && teacherRepo != null) {
            return teacherRepo.findByTeacherIdIgnoreCase(code)
                    .map(this::fromTeacher)
                    .orElseThrow(() -> new NoSuchElementException("Teacher account not found"));
        }
        if (isStudent && studentRepo != null) {
            return studentRepo.findByStudentIdIgnoreCase(code)
                    .map(this::fromStudent)
                    .orElseThrow(() -> new NoSuchElementException("Student account not found"));
        }
        throw new AccessDeniedException("Account cannot be resolved for current session");
    }

    private Optional<AccountRef> loadAccountByRoleAndId(String role, Long id) {
        if ("ADMIN".equalsIgnoreCase(role) && adminRepo != null) {
            return adminRepo.findById(id).map(this::fromAdmin);
        }
        if ("TEACHER".equalsIgnoreCase(role) && teacherRepo != null) {
            return teacherRepo.findById(id).map(this::fromTeacher);
        }
        if ("STUDENT".equalsIgnoreCase(role) && studentRepo != null) {
            return studentRepo.findById(id).map(this::fromStudent);
        }
        return Optional.empty();
    }

    private void applyUpdatedCredentials(AccountRef account,
                                         String encodedPassword,
                                         String newEmail,
                                         String newPhone) {
        if ("ADMIN".equals(account.role())) {
            AdminAccount a = adminRepo.findById(account.id())
                    .orElseThrow(() -> new NoSuchElementException("Admin account not found"));
            a.setPasswordHash(encodedPassword);
            a.setPasswordChanged(true);
            if (newEmail != null && !newEmail.isBlank()) a.setEmail(newEmail.trim());
            if (newPhone != null && !newPhone.isBlank()) a.setPhone(newPhone.trim());
            adminRepo.save(a);
        } else if ("TEACHER".equals(account.role())) {
            Teacher t = teacherRepo.findById(account.id())
                    .orElseThrow(() -> new NoSuchElementException("Teacher account not found"));
            t.setPasswordHash(encodedPassword);
            t.setPasswordChanged(true);
            teacherRepo.save(t);
        } else if ("STUDENT".equals(account.role())) {
            Student s = studentRepo.findById(account.id())
                    .orElseThrow(() -> new NoSuchElementException("Student account not found"));
            s.setPasswordHash(encodedPassword);
            s.setPasswordChanged(true);
            studentRepo.save(s);
        }
    }

    private void validateNewPassword(String newPassword, String confirmPassword) {
        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException("New password is required.");
        }
        if (newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("New password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (newPassword.length() > 100) {
            throw new IllegalArgumentException("New password is too long.");
        }
        if (!Objects.equals(newPassword, confirmPassword)) {
            throw new IllegalArgumentException("New password and confirmation do not match.");
        }
    }

    private boolean matchesCurrentPassword(String rawPassword, String passwordHash, String fallbackCode) {
        if (passwordHash != null && !passwordHash.isBlank()) {
            return passwordEncoder.matches(rawPassword, passwordHash);
        }
        return fallbackCode != null && fallbackCode.equals(rawPassword.trim());
    }

    private String resolveChannel(String channelRaw, String identifier) {
        if ("PHONE".equalsIgnoreCase(channelRaw)) return "PHONE";
        if ("EMAIL".equalsIgnoreCase(channelRaw)) return "EMAIL";
        return identifier.contains("@") ? "EMAIL" : "PHONE";
    }

    private String generateSixDigitOtp() {
        int code = 100000 + secureRandom.nextInt(900000);
        return String.valueOf(code);
    }

    private boolean phoneMatches(String storedPhone, String rawInput, String normalizedInput) {
        if (storedPhone == null || storedPhone.isBlank()) return false;
        if (storedPhone.trim().equalsIgnoreCase(rawInput.trim())) return true;
        String storedDigits = normalizeDigits(storedPhone);
        if (storedDigits.isEmpty()) return false;
        if (storedDigits.equals(normalizedInput)) return true;
        if (storedDigits.length() >= 10 && normalizedInput.length() >= 10) {
            return storedDigits.substring(storedDigits.length() - 10)
                    .equals(normalizedInput.substring(normalizedInput.length() - 10));
        }
        return false;
    }

    private static String normalizeDigits(String val) {
        return val == null ? "" : val.replaceAll("[^0-9]", "");
    }

    private AccountRef fromAdmin(AdminAccount a) {
        return new AccountRef("ADMIN", a.getId(), a.getAdminId(), a.getFullName(),
                a.getEmail(), a.getPhone(), a.getPasswordHash(), a.isPasswordChanged(), a.getStatus());
    }

    private AccountRef fromTeacher(Teacher t) {
        return new AccountRef("TEACHER", t.getId(), t.getTeacherId(), t.getFullName(),
                t.getEmail(), t.getPhone(), t.getPasswordHash(), t.isPasswordChanged(), t.getStatus());
    }

    private AccountRef fromStudent(Student s) {
        return new AccountRef("STUDENT", s.getId(), s.getStudentId(), s.getFullName(),
                s.getEmail(), s.getPhone(), s.getPasswordHash(), s.isPasswordChanged(), s.getStatus());
    }

    private record AccountRef(String role, Long id, String code, String fullName,
                              String email, String phone, String passwordHash,
                              boolean passwordChanged, Status status) {}

    private static boolean hasRole(Authentication auth, String role) {
        return auth.getAuthorities() != null
                && auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }

    private static String nonBlank(String value, String fallback) {
        return (value != null && !value.trim().isEmpty()) ? value.trim() : fallback;
    }

    private static <T> List<T> safeList(List<T> input) {
        return input == null ? Collections.emptyList() : input;
    }
}
