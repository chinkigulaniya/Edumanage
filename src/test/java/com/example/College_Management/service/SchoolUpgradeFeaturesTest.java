package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ConcurrentModel;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchoolUpgradeFeaturesTest {

    @TempDir
    Path tempDir;

    @Mock private StudentRepository studentRepo;
    @Mock private TeacherRepository teacherRepo;
    @Mock private SchoolClassRepository schoolClassRepo;
    @Mock private SubjectRepository subjectRepo;
    @Mock private AttendanceRepository attendanceRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private AssignmentSubmissionRepository submissionRepo;
    @Mock private LeaveRequestRepository leaveRequestRepo;
    @Mock private NotificationRepository notificationRepo;
    @Mock private NotificationReadRepository notificationReadRepo;
    @Mock private NotificationPreferenceRepository preferenceRepo;
    @Mock private ExpenseRepository expenseRepo;
    @Mock private GradeRepository gradeRepo;
    @Mock private StudentCertificateRepository certRepo;
    @Mock private ArchivedRecordRepository archiveRepo;
    @Mock private TalentPostRepository talentPostRepo;
    @Mock private TalentLikeRepository talentLikeRepo;
    @Mock private TalentCommentRepository talentCommentRepo;
    @Mock private LibraryResourceRepository libraryRepo;
    @Mock private IdGeneratorService idGeneratorService;
    @Mock private AdminAccountRepository adminAccountRepo;
    @Mock private PasswordResetOtpRepository otpRepo;
    @Mock private InstitutionProfileRepository institutionProfileRepo;
    @Mock private StudentMarksheetRepository marksheetRepo;

    private CurrentUserAccessService accessService;
    private SchoolClassService schoolClassService;
    private AssignmentWorkflowService assignmentWorkflowService;
    private NotificationService notificationService;
    private StudentDossierService studentDossierService;
    private TeacherDossierService teacherDossierService;
    private CertificateService certificateService;
    private BackupArchiveService backupArchiveService;
    private TalentShowcaseService talentShowcaseService;
    private AuthAccountService authAccountService;
    private InstitutionProfileService institutionProfileService;
    private MarksheetService marksheetService;
    private PasswordEncoder passwordEncoder;

    private Teacher teacher;
    private SchoolClass class10A;
    private Subject math;
    private Student student;

    @BeforeEach
    void setUp() {
        accessService = new CurrentUserAccessService(studentRepo, teacherRepo);
        FileStorageService fileStorageService = new FileStorageService(tempDir.toString());

        schoolClassService = new SchoolClassService(
                schoolClassRepo, subjectRepo, teacherRepo, studentRepo,
                attendanceRepo, assignmentRepo, submissionRepo, accessService
        );
        ReflectionTestUtils.setField(schoolClassService, "leaveRequestRepo", leaveRequestRepo);

        assignmentWorkflowService = new AssignmentWorkflowService(
                assignmentRepo, submissionRepo, studentRepo, teacherRepo,
                schoolClassRepo, subjectRepo, schoolClassService, accessService, fileStorageService
        );
        notificationService = new NotificationService(
                notificationRepo, preferenceRepo, studentRepo, teacherRepo,
                accessService, new NotificationRealtimeService(),
                schoolClassRepo, schoolClassService, notificationReadRepo
        );
        studentDossierService = new StudentDossierService(
                schoolClassRepo, attendanceRepo, assignmentWorkflowService,
                talentPostRepo, talentCommentRepo, libraryRepo, notificationService
        );
        teacherDossierService = new TeacherDossierService(
                studentRepo, schoolClassRepo, assignmentRepo, submissionRepo, leaveRequestRepo
        );
        certificateService = new CertificateService(certRepo, studentRepo);
        backupArchiveService = new BackupArchiveService(
                archiveRepo, studentRepo, teacherRepo, schoolClassRepo, subjectRepo,
                assignmentRepo, submissionRepo, attendanceRepo, leaveRequestRepo,
                notificationRepo, expenseRepo, gradeRepo, certRepo, talentPostRepo,
                schoolClassService, idGeneratorService
        );
        talentShowcaseService = new TalentShowcaseService(
                talentPostRepo, talentLikeRepo, talentCommentRepo, studentRepo,
                fileStorageService, accessService
        );
        ReflectionTestUtils.setField(backupArchiveService, "marksheetRepo", marksheetRepo);
        ReflectionTestUtils.setField(backupArchiveService, "notificationReadRepo", notificationReadRepo);
        passwordEncoder = new BCryptPasswordEncoder();
        OtpDeliveryService otpDeliveryService = new OtpDeliveryService(true, "", "");
        authAccountService = new AuthAccountService(
                adminAccountRepo, teacherRepo, studentRepo, otpRepo, passwordEncoder, otpDeliveryService,
                "ADM001", "admin@edumanage.edu", "+919999999999", "ADM001"
        );
        institutionProfileService = new InstitutionProfileService(institutionProfileRepo);
        marksheetService = new MarksheetService(
                marksheetRepo, studentRepo, schoolClassRepo, submissionRepo, gradeRepo, accessService, institutionProfileService
        );

        teacher = new Teacher();
        teacher.setId(10L);
        teacher.setTeacherId("TEAC010");
        teacher.setFirstName("Meera");
        teacher.setLastName("Iyer");
        teacher.setEmail("meera@school.edu");
        teacher.setDepartment("Mathematics");
        teacher.setDesignation("Senior Teacher");
        teacher.setQualification("M.Sc, B.Ed");
        teacher.setExperience(8);
        teacher.setStatus(Status.ACTIVE);
        teacher.setCanMarkAttendance(true);
        teacher.setCanGradeAssignments(true);
        teacher.setCanPostNotices(true);
        teacher.setCanManageCourseStudents(true);

        math = new Subject();
        math.setId(5L);
        math.setSubjectCode("MATH");
        math.setSubjectName("Mathematics");
        math.setActive(true);

        class10A = new SchoolClass();
        class10A.setId(1L);
        class10A.setClassName("10th");
        class10A.setSection("A");
        class10A.setClassCode("10TH-A");
        class10A.setClassTeacher(teacher);
        class10A.setSubjects(new LinkedHashSet<>(List.of(math)));
        class10A.setActive(true);

        student = new Student();
        student.setId(101L);
        student.setStudentId("STU101");
        student.setFirstName("Rohan");
        student.setLastName("Verma");
        student.setFatherName("Suresh Verma");
        student.setMotherName("Kavita Verma");
        student.setEmail("rohan@school.edu");
        student.setClassName("10th");
        student.setSection("A");
        student.setSchoolClass(class10A);
        student.setTeacher(null); // Only linked via SchoolClass.classTeacher!
        student.setDateOfBirth(LocalDate.of(2010, 4, 15));
        student.setAdmissionDate(LocalDate.of(2024, 4, 1));
        student.setAttendancePercentage(92);
        student.setSubjects(new ArrayList<>(List.of("Mathematics")));
        student.setStatus(Status.ACTIVE);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String username, String role) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                username, "pw", AuthorityUtils.createAuthorityList(role)
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void deleteSchoolClassDetachesLeaveRequestsBeforeDeleting() {
        authenticate("ADM001", "ROLE_ADMIN");
        LeaveRequest lr = new LeaveRequest();
        lr.setId(50L);
        lr.setSchoolClass(class10A);
        lr.setStudent(student);

        when(schoolClassRepo.findById(1L)).thenReturn(Optional.of(class10A));
        when(studentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(student));
        when(assignmentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of());
        when(leaveRequestRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(lr));

        schoolClassService.deleteSchoolClass(1L);

        assertNull(lr.getSchoolClass());
        assertNull(student.getSchoolClass());
        verify(leaveRequestRepo).save(lr);
        verify(schoolClassRepo).delete(class10A);
    }

    @Test
    void teacherCanOpenStudentDossierViaClassTeacherWithoutNotificationRollback() {
        authenticate("TEAC010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TEAC010")).thenReturn(Optional.of(teacher));
        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(student));
        when(schoolClassRepo.findByClassNameAndSectionIgnoreCase("10th", "A")).thenReturn(Optional.of(class10A));
        when(attendanceRepo.findByStudentIdWithSchoolClassOrderByDateDesc(101L)).thenReturn(List.of());
        when(assignmentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of());
        when(submissionRepo.findByStudentId(101L)).thenReturn(List.of());
        when(talentPostRepo.findByAuthorStudent_IdOrderByCreatedAtDesc(101L)).thenReturn(List.of());
        when(libraryRepo.findVisibleForStudent("10th", "A")).thenReturn(List.of());

        NotificationService spyNotif = spy(notificationService);
        StudentDossierService spyDossier = new StudentDossierService(
                schoolClassRepo, attendanceRepo, assignmentWorkflowService,
                talentPostRepo, talentCommentRepo, libraryRepo, spyNotif
        );

        ConcurrentModel model = new ConcurrentModel();
        spyDossier.populateDossierModel(student, model);

        assertEquals(student, model.getAttribute("student"));
        verify(submissionRepo).findByStudentId(101L);
        verify(spyNotif, never()).getMine(any(), any());
    }

    @Test
    void inactiveStudentOrTeacherBlockedFromAuthenticatedAccess() {
        student.setStatus(Status.INACTIVE);
        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(student));

        assertThrows(AccessDeniedException.class, () -> accessService.currentStudentId());

        teacher.setStatus(Status.INACTIVE);
        authenticate("TEAC010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TEAC010")).thenReturn(Optional.of(teacher));

        assertThrows(AccessDeniedException.class, () -> accessService.currentTeacherId());
    }

    @Test
    void talentShowcaseRejectsJavascriptMediaUrl() {
        authenticate("ADM001", "ROLE_ADMIN");
        assertThrows(IllegalArgumentException.class, () ->
                talentShowcaseService.createPost(
                        "Art Showcase",
                        "Sketch work",
                        "DRAWING",
                        "javascript:alert(1)",
                        null
                ));
    }

    @Test
    void teacherDossierPopulatesClassesRosterAssignmentsAndLeaves() {
        Assignment a = new Assignment();
        a.setId(30L);
        a.setTitle("Algebra Worksheet");
        a.setSubject("Mathematics");
        a.setSchoolClass(class10A);
        a.setTeacher(teacher);
        a.setMaxMarks(50.0);

        AssignmentSubmission graded = new AssignmentSubmission();
        graded.setStatus(SubmissionStatus.GRADED);

        LeaveRequest lr = new LeaveRequest();
        lr.setId(88L);
        lr.setStudent(student);
        lr.setLeaveType("Sick Leave");
        lr.setSubjectLine("Fever");
        lr.setStatus(LeaveStatus.PENDING);

        when(schoolClassRepo.findByClassTeacherIdWithRelations(10L)).thenReturn(List.of(class10A));
        when(studentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(student));
        when(studentRepo.findByTeacherId(10L)).thenReturn(List.of());
        when(assignmentRepo.findByTeacher_Id(10L)).thenReturn(List.of(a));
        when(submissionRepo.findByAssignmentId(30L)).thenReturn(List.of(graded));
        when(leaveRequestRepo.findVisibleForTeacher(10L)).thenReturn(List.of(lr));

        ConcurrentModel model = new ConcurrentModel();
        teacherDossierService.populateDossierModel(teacher, model);

        assertEquals(1, model.getAttribute("classCount"));
        assertEquals(1, model.getAttribute("uniqueSubjectCount"));
        assertEquals(1, model.getAttribute("studentCount"));
        assertEquals(1, model.getAttribute("assignmentCount"));
        assertEquals(1L, model.getAttribute("pendingLeaveCount"));
    }

    @Test
    void certificateServiceGeneratesOfficialTcAndCcSerialNumbers() {
        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(student));
        when(certRepo.countByCertificateType(CertificateType.TRANSFER_CERTIFICATE)).thenReturn(4L);
        when(certRepo.existsByCertificateNumber(any())).thenReturn(false);
        when(certRepo.save(any(StudentCertificate.class))).thenAnswer(inv -> {
            StudentCertificate c = inv.getArgument(0);
            c.setId(1L);
            return c;
        });

        Map<String, Object> tc = certificateService.issueCertificate(Map.of(
                "studentId", 101L,
                "certificateType", "TRANSFER_CERTIFICATE",
                "conduct", "Excellent",
                "reasonForLeaving", "Family Relocation"
        ), "ADM001");

        String certNo = String.valueOf(tc.get("certificateNumber"));
        assertTrue(certNo.matches("TC-\\d{4}-0005"), "Unexpected TC serial: " + certNo);
        assertEquals("Rohan Verma", tc.get("studentName"));
        assertEquals("Suresh Verma", tc.get("fatherName"));
        assertEquals("Excellent", tc.get("conduct"));
    }

    @Test
    void backupArchiveSnapshotsCleansFksRestoresStudentAndExportsJson() throws Exception {
        StudentCertificate cert = new StudentCertificate();
        cert.setId(9L);
        cert.setCertificateNumber("CC-2026-0001");
        cert.setStudent(student);

        TalentPost post = new TalentPost();
        post.setId(12L);
        post.setAuthorStudent(student);

        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(student));
        when(attendanceRepo.countByStudent_Id(101L)).thenReturn(14L);
        when(certRepo.findByStudent_Id(101L)).thenReturn(List.of(cert));
        when(talentPostRepo.findByAuthorStudent_IdOrderByCreatedAtDesc(101L)).thenReturn(List.of(post));
        when(archiveRepo.save(any(ArchivedRecord.class))).thenAnswer(inv -> {
            ArchivedRecord r = inv.getArgument(0);
            if (r.getId() == null) r.setId(77L);
            return r;
        });

        ArchivedRecord archived = backupArchiveService.archiveAndDeleteStudent(101L, "ADM001");

        assertEquals("STUDENT", archived.getEntityType());
        assertEquals("STU101", archived.getCodeId());
        assertNull(cert.getStudent());
        assertNull(post.getAuthorStudent());
        verify(expenseRepo).deleteByStudent_Id(101L);
        verify(gradeRepo).deleteByStudent_Id(101L);
        verify(attendanceRepo).deleteByStudent_Id(101L);
        verify(submissionRepo).deleteByStudent_Id(101L);
        verify(leaveRequestRepo).deleteByStudent_Id(101L);
        verify(studentRepo).deleteById(101L);

        // Now restore from that exact snapshot JSON
        when(archiveRepo.findById(77L)).thenReturn(Optional.of(archived));
        when(studentRepo.existsByEmailIgnoreCase("rohan@school.edu")).thenReturn(false);
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.empty());
        when(schoolClassRepo.findById(1L)).thenReturn(Optional.of(class10A));
        when(schoolClassRepo.findByClassNameAndSectionIgnoreCase("10th", "A")).thenReturn(Optional.of(class10A));
        when(studentRepo.save(any(Student.class))).thenAnswer(inv -> {
            Student saved = inv.getArgument(0);
            saved.setId(202L);
            return saved;
        });

        Map<String, Object> restored = backupArchiveService.restoreArchive(77L);
        assertEquals("success", restored.get("status"));
        assertEquals("STU101", restored.get("restoredCode"));
        assertTrue(archived.isRestored());

        // Verify export JSON is well-formed
        when(studentRepo.findAllWithTeacher()).thenReturn(List.of(student));
        when(teacherRepo.findAll()).thenReturn(List.of(teacher));
        when(schoolClassRepo.findAllWithRelations()).thenReturn(List.of(class10A));
        when(subjectRepo.findAll()).thenReturn(List.of(math));
        when(certRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(archiveRepo.findAllByOrderByDeletedAtDesc()).thenReturn(List.of(archived));
        String json = backupArchiveService.exportFullSchoolBackupJson();
        Map<?, ?> parsed = new ObjectMapper().readValue(json, Map.class);
        assertEquals("EduManage Institutional ERP", parsed.get("platform"));
    }

    @Test
    void backupArchiveSnapshotsAndRestoresTeacherSafely() {
        Notification directNotif = new Notification();
        directNotif.setId(61L);
        directNotif.setRecipientTeacher(teacher);
        student.setTeacher(teacher);
        teacher.setStudents(new ArrayList<>(List.of(student)));

        when(teacherRepo.findById(10L)).thenReturn(Optional.of(teacher));
        when(schoolClassRepo.findByClassTeacher_Id(10L)).thenReturn(List.of(class10A));
        when(studentRepo.findByTeacherId(10L)).thenReturn(List.of(student));
        when(assignmentRepo.findByTeacher_Id(10L)).thenReturn(List.of());
        when(expenseRepo.findByTeacherId(10L)).thenReturn(List.of());
        when(notificationRepo.findByRecipientTeacher_IdOrderByCreatedAtDesc(10L)).thenReturn(List.of(directNotif));
        when(leaveRequestRepo.findByClassTeacher_Id(10L)).thenReturn(List.of());
        when(archiveRepo.save(any(ArchivedRecord.class))).thenAnswer(inv -> {
            ArchivedRecord r = inv.getArgument(0);
            r.setId(88L);
            return r;
        });

        ArchivedRecord archived = backupArchiveService.archiveAndDeleteTeacher(10L, "ADM001");
        assertEquals("TEACHER", archived.getEntityType());
        assertNull(class10A.getClassTeacher());
        assertNull(student.getTeacher());
        assertTrue(teacher.getStudents().isEmpty());
        verify(notificationReadRepo).deleteByNotification_Id(61L);
        verify(notificationRepo).deleteByRecipientTeacher_Id(10L);
        verify(teacherRepo).delete(teacher);

        when(archiveRepo.findById(88L)).thenReturn(Optional.of(archived));
        when(teacherRepo.existsByEmailIgnoreCase("meera@school.edu")).thenReturn(false);
        when(teacherRepo.findByTeacherIdIgnoreCase("TEAC010")).thenReturn(Optional.empty());
        ArgumentCaptor<Teacher> captor = ArgumentCaptor.forClass(Teacher.class);
        when(teacherRepo.save(captor.capture())).thenAnswer(inv -> {
            Teacher saved = inv.getArgument(0);
            saved.setId(11L);
            return saved;
        });

        Map<String, Object> restored = backupArchiveService.restoreArchive(88L);
        assertEquals("TEAC010", restored.get("restoredCode"));
        assertTrue(captor.getValue().isCanManageCourseStudents());
        assertEquals(Status.ACTIVE, captor.getValue().getStatus());
    }

    @Test
    void authAccountServiceSeedsInitialPasswordsChangesPasswordAndResetsViaEmailAndPhoneOtp() {
        AdminAccount admin = new AdminAccount();
        admin.setId(1L);
        admin.setAdminId("ADM001");
        admin.setFullName("Principal");
        admin.setEmail("admin@edumanage.edu");
        admin.setPhone("+91 9876543210");
        admin.setPasswordHash(passwordEncoder.encode("ADM001"));
        admin.setStatus(Status.ACTIVE);

        // 1. Logged-in password change
        authenticate("ADM001", "ROLE_ADMIN");
        when(adminAccountRepo.findFirstByAdminIdIgnoreCase("ADM001")).thenReturn(Optional.of(admin));
        when(adminAccountRepo.findById(1L)).thenReturn(Optional.of(admin));

        Map<String, Object> changed = authAccountService.changePasswordForCurrentUser(
                "ADM001", "NewAdmin#2026", "NewAdmin#2026", "admin@edumanage.edu", "+919876543210"
        );
        assertEquals("success", changed.get("status"));
        assertTrue(admin.isPasswordChanged());
        assertTrue(passwordEncoder.matches("NewAdmin#2026", admin.getPasswordHash()));

        // 2. Forgot password via normalized Phone OTP
        SecurityContextHolder.clearContext();
        student.setPhone("+91 9123456789");
        student.setPasswordHash(passwordEncoder.encode("STU101"));
        when(adminAccountRepo.findAll()).thenReturn(List.of(admin));
        when(teacherRepo.findAll()).thenReturn(List.of(teacher));
        when(studentRepo.findAll()).thenReturn(List.of(student));
        when(otpRepo.save(any(PasswordResetOtp.class))).thenAnswer(inv -> {
            PasswordResetOtp r = inv.getArgument(0);
            if (r.getId() == null) r.setId(555L);
            return r;
        });

        Map<String, Object> otpRes = authAccountService.requestForgotPasswordOtp("PHONE", "9123456789");
        assertEquals("PHONE", otpRes.get("channel"));
        String previewOtp = String.valueOf(otpRes.get("devPreviewOtp"));
        assertEquals(6, previewOtp.length());

        PasswordResetOtp storedOtp = new PasswordResetOtp();
        storedOtp.setId(555L);
        storedOtp.setAccountRole("STUDENT");
        storedOtp.setAccountId(101L);
        storedOtp.setAccountCode("STU101");
        storedOtp.setChannel("PHONE");
        storedOtp.setDestination("+91 9123456789");
        storedOtp.setOtpHash(passwordEncoder.encode(previewOtp));
        storedOtp.setExpiresAt(java.time.LocalDateTime.now().plusMinutes(10));

        when(otpRepo.findById(555L)).thenReturn(Optional.of(storedOtp));
        assertThrows(IllegalArgumentException.class, () ->
                authAccountService.verifyForgotPasswordOtp(555L, "000000"));
        assertEquals(1, storedOtp.getAttemptCount());

        Map<String, Object> verified = authAccountService.verifyForgotPasswordOtp(555L, previewOtp);
        String resetToken = String.valueOf(verified.get("resetToken"));
        assertNotNull(resetToken);

        when(otpRepo.findFirstByResetTokenAndUsedFalseOrderByCreatedAtDesc(resetToken))
                .thenReturn(Optional.of(storedOtp));
        when(studentRepo.findById(101L)).thenReturn(Optional.of(student));
        Map<String, Object> resetRes = authAccountService.resetPasswordWithToken(
                resetToken, "RohanNew#99", "RohanNew#99"
        );
        assertEquals("success", resetRes.get("status"));
        assertTrue(passwordEncoder.matches("RohanNew#99", student.getPasswordHash()));
        assertTrue(student.isPasswordChanged());
        assertTrue(storedOtp.isUsed());
    }

    @Test
    void marksheetServiceAndInstitutionProfileSupportTeacherAndAdmin() {
        // Institution logo validation & save
        assertThrows(IllegalArgumentException.class, () ->
                institutionProfileService.saveProfile(Map.of("logoUrl", "javascript:alert(1)"), "ADM001"));

        InstitutionProfile profileEntity = new InstitutionProfile();
        profileEntity.setSchoolName("Little Angels Academy");
        profileEntity.setLogoUrl("data:image/png;base64,iVBORw0KGgo=");
        when(institutionProfileRepo.findAll()).thenReturn(List.of(profileEntity));

        // Teacher generates marksheet for Class-Teacher student
        authenticate("TEAC010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TEAC010")).thenReturn(Optional.of(teacher));
        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(student));
        when(marksheetRepo.count()).thenReturn(2L);
        when(marksheetRepo.existsByMarksheetNumber(any())).thenReturn(false);
        when(marksheetRepo.save(any(StudentMarksheet.class))).thenAnswer(inv -> {
            StudentMarksheet m = inv.getArgument(0);
            m.setId(44L);
            return m;
        });

        Map<String, Object> issued = marksheetService.issueMarksheet(Map.of(
                "studentId", 101L,
                "examTitle", "Annual Exam 2026",
                "subjects", List.of(
                        Map.of("subjectName", "Mathematics", "maxMarks", 100, "obtainedMarks", 92),
                        Map.of("subjectName", "Science", "maxMarks", 100, "obtainedMarks", 84)
                )
        ), "TEAC010");

        assertTrue(String.valueOf(issued.get("marksheetNumber")).matches("MS-\\d{4}-0003"));
        assertEquals(88.0, ((Number) issued.get("overallPercentage")).doubleValue());
        assertEquals("A", issued.get("overallGrade"));
        assertEquals("PASSED WITH DISTINCTION", issued.get("resultStatus"));
        assertEquals("data:image/png;base64,iVBORw0KGgo=", issued.get("schoolLogoUrl"));
    }

    @Test
    void perStudentSummaryCountsPartialSubmittedAndPendingWithoutNPlusOne() {
        when(submissionRepo.summarizeCountsByStudentIds(anyCollection())).thenReturn(Arrays.asList(
                new Object[]{101L, 1L, 1L, 1L, 3L},
                new Object[]{102L, 0L, 0L, 2L, 2L}
        ));

        Map<Long, Map<String, Long>> summary = assignmentWorkflowService.getStudentAssignmentSummaryMap(List.of(101L, 102L, 103L));
        assertEquals(2L, summary.get(101L).get("submitted"));
        assertEquals(1L, summary.get(101L).get("awaiting"));
        assertEquals(1L, summary.get(101L).get("graded"));
        assertEquals(1L, summary.get(101L).get("pending"));
        assertEquals(3L, summary.get(101L).get("total"));

        assertEquals(0L, summary.get(102L).get("submitted"));
        assertEquals(2L, summary.get(102L).get("pending"));
        assertEquals(0L, summary.get(103L).get("total"));

        authenticate("TEAC010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TEAC010")).thenReturn(Optional.of(teacher));
        Assignment a = new Assignment();
        a.setId(500L);
        a.setTitle("Algebra Worksheet");
        a.setTeacher(teacher);
        a.setSchoolClass(class10A);
        a.setMaxMarks(50.0);
        when(assignmentRepo.findByTeacher_Id(10L)).thenReturn(List.of(a));
        when(submissionRepo.summarizeCountsByAssignmentIds(List.of(500L))).thenReturn(
                Collections.singletonList(new Object[]{500L, 1L, 1L, 1L, 3L})
        );

        List<Map<String, Object>> list = assignmentWorkflowService.getTeacherAssignments(10L);
        assertEquals(1, list.size());
        assertEquals(2L, list.get(0).get("submitted"));
        assertEquals(1L, list.get(0).get("awaitingGrading"));
        assertEquals(1L, list.get(0).get("graded"));
        assertEquals(1L, list.get(0).get("pending"));
        verify(submissionRepo, never()).findByAssignmentId(500L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void teacherReviewsAndAutoSumsPerQuestionMarksAndStudentSeesAnswersAndGrades() {
        Assignment assignment = new Assignment();
        assignment.setId(500L);
        assignment.setTitle("Data Structures Quiz");
        assignment.setTeacher(teacher);
        assignment.setSchoolClass(class10A);
        assignment.setMaxMarks(50.0);

        Question q1 = new Question();
        ReflectionTestUtils.setField(q1, "id", 701L);
        q1.setQuestion("Time complexity of Binary Search?");
        q1.setType("MCQ");
        q1.setOptionA("O(n)");
        q1.setOptionB("O(log n)");
        q1.setOptionC("O(n^2)");
        q1.setOptionD("O(1)");
        q1.setCorrectAnswer("B");
        q1.setMaxMarks(20.0);
        q1.setAssignment(assignment);

        Question q2 = new Question();
        ReflectionTestUtils.setField(q2, "id", 702L);
        q2.setQuestion("Explain why sorted input is needed.");
        q2.setType("LONG");
        q2.setCorrectAnswer("Halves search space via middle element comparison");
        q2.setMaxMarks(30.0);
        q2.setAssignment(assignment);

        assignment.setQuestions(new ArrayList<>(List.of(q1, q2)));

        AssignmentSubmission sub = new AssignmentSubmission();
        sub.setId(900L);
        sub.setAssignment(assignment);
        sub.setStudent(student);
        sub.setStatus(SubmissionStatus.SUBMITTED);
        sub.setAnswersJson("{\"q701\":\"B\",\"q702\":\"Comparison with middle element\"}");

        when(assignmentRepo.findByIdWithRelations(500L)).thenReturn(Optional.of(assignment));
        when(submissionRepo.findByAssignmentId(500L)).thenReturn(List.of(sub));
        when(studentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(student));
        when(studentRepo.findByClassNameAndSectionIgnoreCase("10th", "A")).thenReturn(List.of(student));
        when(submissionRepo.summarizeCountsByStudentIds(anyCollection())).thenReturn(
                Collections.singletonList(new Object[]{101L, 1L, 0L, 0L, 1L})
        );

        authenticate("TEAC010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TEAC010")).thenReturn(Optional.of(teacher));

        Map<String, Object> teacherView = assignmentWorkflowService.getAssignmentDetailsForTeacher(500L);
        List<Map<String, Object>> subs = (List<Map<String, Object>>) teacherView.get("submissions");
        assertEquals(1, subs.size());
        List<Map<String, Object>> tReviews = (List<Map<String, Object>>) subs.get(0).get("questionReviews");
        assertEquals(2, tReviews.size());
        assertEquals("B", tReviews.get(0).get("studentAnswer"));
        assertEquals(Boolean.TRUE, tReviews.get(0).get("autoMatch"));
        assertEquals("Comparison with middle element", tReviews.get(1).get("studentAnswer"));

        // Student view before grading: submitted answers visible, correctAnswer hidden
        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(student));
        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(student));
        when(assignmentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(assignment));
        when(submissionRepo.findByStudentId(101L)).thenReturn(List.of(sub));
        when(submissionRepo.findByStudentIdAndAssignmentId(101L, 500L)).thenReturn(sub);

        Map<String, Object> beforeGradeStudentView = assignmentWorkflowService.getAssignmentDetailForStudent(500L);
        List<Map<String, Object>> sReviewsBefore = (List<Map<String, Object>>) beforeGradeStudentView.get("questionReviews");
        assertEquals("B", sReviewsBefore.get(0).get("studentAnswer"));
        assertFalse(sReviewsBefore.get(0).containsKey("correctAnswer"));

        // Teacher grades per question with auto-sum marksObtained == null -> 20 + 24.5 = 44.5 (89%, Grade A)
        authenticate("TEAC010", "ROLE_TEACHER");
        when(teacherRepo.findById(10L)).thenReturn(Optional.of(teacher));
        when(submissionRepo.findById(900L)).thenReturn(Optional.of(sub));
        when(submissionRepo.summarizeCountsByStudentIds(anyCollection())).thenReturn(
                Collections.singletonList(new Object[]{101L, 0L, 1L, 0L, 1L})
        );

        Map<String, Object> gradedRes = assignmentWorkflowService.gradeSubmission(
                10L, 900L, null, null, "Well solved",
                Map.of("q701", 20.0, "q702", 24.5),
                Map.of("q702", "Strong explanation")
        );
        assertEquals(44.5, gradedRes.get("marksObtained"));
        assertEquals(89.0, gradedRes.get("percentage"));
        assertEquals("A", gradedRes.get("grade"));
        assertEquals(SubmissionStatus.GRADED, sub.getStatus());

        // Student view after grading: reveals awardedMarks, remark, grade, percentage & correctAnswer
        authenticate("STU101", "ROLE_STUDENT");
        Map<String, Object> afterGradeStudentView = assignmentWorkflowService.getAssignmentDetailForStudent(500L);
        assertEquals(44.5, afterGradeStudentView.get("marksObtained"));
        assertEquals(89.0, afterGradeStudentView.get("percentage"));
        assertEquals("A", afterGradeStudentView.get("grade"));
        List<Map<String, Object>> sReviewsAfter = (List<Map<String, Object>>) afterGradeStudentView.get("questionReviews");
        assertEquals(20.0, sReviewsAfter.get(0).get("awardedMarks"));
        assertEquals("B", sReviewsAfter.get(0).get("correctAnswer"));
        assertEquals("Strong explanation", sReviewsAfter.get(1).get("comment"));
    }

    @Test
    void gmailSmtpDeliverySendsRealOtpWithoutDummyPreviewAndFailsClosedWhenUnconfigured() {
        jakarta.mail.Session mailSession = jakarta.mail.Session.getInstance(new Properties());
        jakarta.mail.internet.MimeMessage mimeMessage = new jakarta.mail.internet.MimeMessage(mailSession);
        org.springframework.mail.javamail.JavaMailSender mailSender = mock(org.springframework.mail.javamail.JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        OtpDeliveryService smtpDelivery = new OtpDeliveryService(
                false, "", "", mailSender,
                "school@gmail.com", "apppassword12345", "school@gmail.com", "EduManage Academy"
        );
        assertTrue(smtpDelivery.isEmailDeliveryConfigured());
        assertFalse(smtpDelivery.isSmsDeliveryConfigured());
        assertFalse(smtpDelivery.isDevPreviewEnabled());

        AuthAccountService liveAuthService = new AuthAccountService(
                adminAccountRepo, teacherRepo, studentRepo, otpRepo, passwordEncoder, smtpDelivery,
                "ADM001", "admin@edumanage.edu", "+919999999999", "ADM001"
        );

        when(studentRepo.findFirstByEmailIgnoreCase("rohan@school.edu")).thenReturn(Optional.of(student));
        when(otpRepo.save(any(PasswordResetOtp.class))).thenAnswer(inv -> {
            PasswordResetOtp r = inv.getArgument(0);
            if (r.getId() == null) r.setId(777L);
            return r;
        });

        Map<String, Object> emailRes = liveAuthService.requestForgotPasswordOtp("EMAIL", "rohan@school.edu");
        assertEquals("success", emailRes.get("status"));
        assertEquals(Boolean.TRUE, emailRes.get("gatewayDispatched"));
        assertFalse(emailRes.containsKey("devPreviewOtp"));
        verify(mailSender, times(1)).send(mimeMessage);

        // Phone SMS without gateway fails closed when devPreview=false
        when(studentRepo.findAll()).thenReturn(List.of(student));
        student.setPhone("9123456789");
        IllegalStateException smsEx = assertThrows(IllegalStateException.class, () ->
                liveAuthService.requestForgotPasswordOtp("PHONE", "9123456789"));
        assertTrue(smsEx.getMessage().contains("Email OTP"));

        // Unconfigured SMTP fails closed instead of issuing fake OTP
        OtpDeliveryService unconfigured = new OtpDeliveryService(false, "", "");
        AuthAccountService unconfiguredAuth = new AuthAccountService(
                adminAccountRepo, teacherRepo, studentRepo, otpRepo, passwordEncoder, unconfigured,
                "ADM001", "admin@edumanage.edu", "+919999999999", "ADM001"
        );
        assertThrows(IllegalStateException.class, () ->
                unconfiguredAuth.requestForgotPasswordOtp("EMAIL", "rohan@school.edu"));

        // Gmail 16-char App Password copied with spaces is automatically normalized on JavaMailSenderImpl
        org.springframework.mail.javamail.JavaMailSenderImpl impl = new org.springframework.mail.javamail.JavaMailSenderImpl();
        impl.setHost("smtp.gmail.com");
        impl.setPassword("abcd efgh ijkl mnop");
        new OtpDeliveryService(false, "", "", impl, "demo@gmail.com", "abcd efgh ijkl mnop", "", "EduManage");
        assertEquals("abcdefghijklmnop", impl.getPassword());
    }

    @Test
    void schoolSchemaMigrationSurvivesFreshDatabaseSqlErrorsWithoutCrashing() {
        org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        doThrow(new org.springframework.jdbc.BadSqlGrammarException("ddl", "ALTER", new java.sql.SQLException("column does not exist")))
                .when(jdbc).execute(anyString());
        when(jdbc.queryForList(anyString())).thenReturn(List.of(
                Map.of("table_name", "attendance", "constraint_name", "fk_legacy_course")
        ));
        when(jdbc.update(anyString(), any(Object[].class)))
                .thenThrow(new org.springframework.jdbc.BadSqlGrammarException("update", "UPDATE", new java.sql.SQLException("column does not exist")));

        when(subjectRepo.count()).thenReturn(0L);
        when(subjectRepo.save(any(Subject.class))).thenAnswer(inv -> inv.getArgument(0));
        when(schoolClassRepo.findByClassNameAndSectionIgnoreCase("Test Class", "A")).thenReturn(Optional.empty());
        when(teacherRepo.findAll()).thenReturn(List.of(teacher));
        when(subjectRepo.findByActiveTrueOrderBySubjectNameAsc()).thenReturn(List.of(math));
        when(schoolClassRepo.save(any(SchoolClass.class))).thenAnswer(inv -> {
            SchoolClass sc = inv.getArgument(0);
            sc.setId(99L);
            return sc;
        });
        when(schoolClassRepo.findByIdWithRelations(99L)).thenReturn(Optional.of(class10A));
        when(studentRepo.findAll()).thenReturn(List.of(student));

        SchoolSchemaMigrationService migrationService = new SchoolSchemaMigrationService(
                jdbc, subjectRepo, schoolClassRepo, studentRepo, teacherRepo
        );
        assertDoesNotThrow(() -> migrationService.run(new org.springframework.boot.DefaultApplicationArguments()));

        verify(jdbc, atLeast(14)).execute(anyString());
        verify(subjectRepo, times(5)).save(any(Subject.class));
        verify(schoolClassRepo, times(1)).save(any(SchoolClass.class));
        verify(jdbc, times(2)).update(anyString(), eq(99L));
    }
}
