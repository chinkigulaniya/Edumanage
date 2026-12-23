package com.example.College_Management;

import com.example.College_Management.controller.LoginController;
import com.example.College_Management.dto.AdminNotificationRequest;
import com.example.College_Management.dto.NotificationResponse;
import com.example.College_Management.dto.TeacherNotificationRequest;
import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.example.College_Management.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ConcurrentModel;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EdumanageModulesTest {

    @TempDir
    Path tempUploadDir;

    @Mock private StudentRepository studentRepo;
    @Mock private TeacherRepository teacherRepo;
    @Mock private SchoolClassRepository schoolClassRepo;
    @Mock private SubjectRepository subjectRepo;
    @Mock private AttendanceRepository attendanceRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private AssignmentSubmissionRepository submissionRepo;
    @Mock private NotificationRepository notificationRepo;
    @Mock private NotificationReadRepository notificationReadRepo;
    @Mock private NotificationPreferenceRepository preferenceRepo;
    @Mock private TalentPostRepository talentPostRepo;
    @Mock private TalentLikeRepository talentLikeRepo;
    @Mock private TalentCommentRepository talentCommentRepo;
    @Mock private LibraryResourceRepository libraryRepo;
    @Mock private LeaveRequestRepository leaveRequestRepo;

    private CurrentUserAccessService accessService;
    private FileStorageService fileStorageService;
    private SchoolClassService schoolClassService;
    private AttendanceService attendanceService;
    private AssignmentWorkflowService assignmentWorkflowService;
    private NotificationService notificationService;
    private TalentShowcaseService talentShowcaseService;
    private DigitalLibraryService digitalLibraryService;
    private StudentDossierService studentDossierService;
    private LeaveRequestService leaveRequestService;

    private Teacher profSharma;
    private Student studentA;
    private Student studentB;
    private Subject mathSubject;
    private SchoolClass class10A;

    @BeforeEach
    void setUp() {
        accessService = new CurrentUserAccessService(studentRepo, teacherRepo);
        fileStorageService = new FileStorageService(tempUploadDir.toString());
        schoolClassService = new SchoolClassService(
                schoolClassRepo, subjectRepo, teacherRepo, studentRepo,
                attendanceRepo, assignmentRepo, submissionRepo, accessService
        );
        attendanceService = new AttendanceService(
                attendanceRepo, schoolClassRepo, subjectRepo, schoolClassService,
                studentRepo, teacherRepo, accessService
        );
        assignmentWorkflowService = new AssignmentWorkflowService(
                assignmentRepo, submissionRepo, studentRepo, teacherRepo,
                schoolClassRepo, subjectRepo, schoolClassService, accessService, fileStorageService
        );
        notificationService = new NotificationService(
                notificationRepo, preferenceRepo, studentRepo, teacherRepo,
                accessService, new NotificationRealtimeService(),
                schoolClassRepo, schoolClassService, notificationReadRepo
        );
        talentShowcaseService = new TalentShowcaseService(
                talentPostRepo, talentLikeRepo, talentCommentRepo, studentRepo,
                fileStorageService, accessService
        );
        digitalLibraryService = new DigitalLibraryService(
                libraryRepo, studentRepo, fileStorageService, accessService
        );
        studentDossierService = new StudentDossierService(
                schoolClassRepo, attendanceRepo, assignmentWorkflowService,
                talentPostRepo, talentCommentRepo, libraryRepo, notificationService
        );
        leaveRequestService = new LeaveRequestService(
                leaveRequestRepo, studentRepo, teacherRepo, schoolClassRepo, accessService, notificationRepo
        );

        profSharma = new Teacher();
        profSharma.setId(10L);
        profSharma.setTeacherId("TCH010");
        profSharma.setFirstName("Rakesh");
        profSharma.setLastName("Sharma");
        profSharma.setCanMarkAttendance(true);
        profSharma.setCanGradeAssignments(true);
        profSharma.setCanPostNotices(true);
        profSharma.setCanManageCourseStudents(false);

        mathSubject = new Subject();
        mathSubject.setId(5L);
        mathSubject.setSubjectCode("MATH");
        mathSubject.setSubjectName("Mathematics");
        mathSubject.setActive(true);

        class10A = new SchoolClass();
        class10A.setId(1L);
        class10A.setClassName("10th");
        class10A.setSection("A");
        class10A.setClassCode("10TH-A");
        class10A.setClassTeacher(profSharma);
        class10A.setSubjects(new LinkedHashSet<>(List.of(mathSubject)));
        class10A.setActive(true);

        studentA = new Student();
        studentA.setId(101L);
        studentA.setStudentId("STU101");
        studentA.setFirstName("Aarav");
        studentA.setLastName("Patel");
        studentA.setPhotoUrl("data:image/png;base64,AAA");
        studentA.setTeacher(profSharma);
        studentA.setClassName("10th");
        studentA.setSection("A");
        studentA.setSchoolClass(class10A);
        studentA.setSubjects(List.of("Mathematics"));

        studentB = new Student();
        studentB.setId(102L);
        studentB.setStudentId("STU102");
        studentB.setFirstName("Diya");
        studentB.setLastName("Verma");
        studentB.setTeacher(profSharma);
        studentB.setClassName("10th");
        studentB.setSection("A");
        studentB.setSchoolClass(class10A);
        studentB.setSubjects(List.of("Mathematics"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String principal, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, "N/A", AuthorityUtils.createAuthorityList(role))
        );
    }

    /* ================= 1. ROOT REDIRECT ================= */

    @Test
    void rootUrlRedirectsUnauthenticatedAndAnonymousToLogin_andAuthenticatedToDashboard() {
        LoginController controller = new LoginController();
        ReflectionTestUtils.setField(controller, "teacherRepo", teacherRepo);
        ReflectionTestUtils.setField(controller, "studentRepo", studentRepo);

        assertEquals("redirect:/login", controller.root(null));

        Authentication anon = new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        assertEquals("redirect:/login", controller.root(anon));

        Authentication teacherAuth = new UsernamePasswordAuthenticationToken(
                "TCH010", "N/A", AuthorityUtils.createAuthorityList("ROLE_TEACHER"));
        assertEquals("redirect:/dashboard", controller.root(teacherAuth));
    }

    /* ================= 2. VISUAL PHOTO-GRID ATTENDANCE ================= */

    @Test
    @SuppressWarnings("unchecked")
    void photoGridDefaultsToPresent_submitsAndLocks_andBlocksNonAdminReEdit() {
        authenticate("TCH010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH010")).thenReturn(Optional.of(profSharma));
        when(teacherRepo.findById(10L)).thenReturn(Optional.of(profSharma));
        when(schoolClassRepo.findByIdWithRelations(1L)).thenReturn(Optional.of(class10A));
        when(studentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(studentA, studentB));
        when(studentRepo.findByClassNameAndSectionIgnoreCase("10th", "A")).thenReturn(List.of());

        LocalDate today = LocalDate.of(2026, 5, 12);
        when(attendanceRepo.findBySchoolClassDatePeriodWithStudent(1L, today, 1)).thenReturn(List.of());

        Map<String, Object> grid = attendanceService.getPhotoGridData(1L, today, 1);
        List<Map<String, Object>> cards = (List<Map<String, Object>>) grid.get("students");
        assertEquals(2, cards.size());
        assertEquals("PRESENT", cards.get(0).get("status"));
        assertEquals("PRESENT", cards.get(1).get("status"));
        assertFalse((Boolean) grid.get("locked"));

        when(attendanceRepo.countByStudent_Id(101L)).thenReturn(1L);
        when(attendanceRepo.countByStudent_IdAndStatus(101L, AttendanceStatus.PRESENT)).thenReturn(1L);
        when(attendanceRepo.countByStudent_IdAndStatus(101L, AttendanceStatus.LATE)).thenReturn(0L);
        when(attendanceRepo.countByStudent_Id(102L)).thenReturn(1L);
        when(attendanceRepo.countByStudent_IdAndStatus(102L, AttendanceStatus.PRESENT)).thenReturn(0L);
        when(attendanceRepo.countByStudent_IdAndStatus(102L, AttendanceStatus.LATE)).thenReturn(0L);

        Map<String, Object> submitted = attendanceService.submitBatchAttendance(
                1L, today, 1, null,
                List.of(
                        new AttendanceService.AttendanceMarkItem(101L, AttendanceStatus.PRESENT),
                        new AttendanceService.AttendanceMarkItem(102L, AttendanceStatus.ABSENT)
                )
        );
        assertEquals(true, submitted.get("locked"));
        assertEquals(100, studentA.getAttendancePercentage());
        assertEquals(0, studentB.getAttendancePercentage());

        Attendance lockedRow = new Attendance();
        lockedRow.setStudent(studentA);
        lockedRow.setSchoolClass(class10A);
        lockedRow.setLocked(true);
        when(attendanceRepo.findBySchoolClassDatePeriodWithStudent(1L, today, 1)).thenReturn(List.of(lockedRow));

        assertThrows(AccessDeniedException.class, () -> attendanceService.submitBatchAttendance(
                1L, today, 1, null, List.of(new AttendanceService.AttendanceMarkItem(101L, AttendanceStatus.LATE))
        ));

        authenticate("ADM001", "ROLE_ADMIN");
        when(attendanceRepo.updateLockStatus(1L, today, 1, false)).thenReturn(2);
        Map<String, Object> unlocked = attendanceService.setSessionLock(1L, today, 1, false);
        assertEquals(false, unlocked.get("locked"));
    }

    @Test
    void studentMonthlyAttendanceFlagsBelow75Warning() {
        authenticate("STU102", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU102")).thenReturn(Optional.of(studentB));
        when(studentRepo.findByIdWithTeacher(102L)).thenReturn(Optional.of(studentB));
        when(attendanceRepo.countByStudent_Id(102L)).thenReturn(4L);
        when(attendanceRepo.countByStudent_IdAndStatus(102L, AttendanceStatus.PRESENT)).thenReturn(2L);
        when(attendanceRepo.countByStudent_IdAndStatus(102L, AttendanceStatus.LATE)).thenReturn(0L);
        when(attendanceRepo.countByStudent_IdAndStatus(102L, AttendanceStatus.ABSENT)).thenReturn(2L);

        Attendance rec = new Attendance();
        rec.setSchoolClass(class10A);
        rec.setStudent(studentB);
        rec.setAttendanceDate(LocalDate.of(2026, 5, 4));
        rec.setPeriodNo(1);
        rec.setStatus(AttendanceStatus.ABSENT);
        when(attendanceRepo.findStudentAttendanceBetween(eq(102L), any(), any())).thenReturn(List.of(rec));

        Map<String, Object> report = attendanceService.getStudentMonthlyAttendance(102L, 2026, 5);
        assertEquals(50, report.get("overallPercentage"));
        assertEquals(true, report.get("below75"));
    }

    /* ================= 3. CLASS, SECTION & SUBJECT INHERITANCE + DELEGATION ================= */

    @Test
    void teacherPermissionsEnforced_andClassRosterInheritsSubjectsAutomatically() {
        profSharma.setCanMarkAttendance(false);
        profSharma.setCanGradeAssignments(false);
        profSharma.setCanPostNotices(false);
        profSharma.setCanManageCourseStudents(false);

        authenticate("TCH010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH010")).thenReturn(Optional.of(profSharma));
        lenient().when(teacherRepo.findById(10L)).thenReturn(Optional.of(profSharma));
        lenient().when(schoolClassRepo.findByIdWithRelations(1L)).thenReturn(Optional.of(class10A));

        assertThrows(AccessDeniedException.class, () -> accessService.requireCanMarkAttendance(10L));
        assertThrows(AccessDeniedException.class, () -> accessService.requireCanGradeAssignments(10L));
        assertThrows(AccessDeniedException.class, () -> accessService.requireCanPostNotices(10L));
        assertThrows(AccessDeniedException.class, () -> schoolClassService.saveClassRoster(1L, List.of(101L)));

        // Grant delegation flag and confirm powered teacher inherits subjects onto assigned students
        profSharma.setCanManageCourseStudents(true);
        Student freshStudent = new Student();
        freshStudent.setId(103L);
        freshStudent.setStudentId("STU103");
        freshStudent.setFirstName("Kabir");
        freshStudent.setLastName("Rao");

        when(studentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of());
        when(studentRepo.findByClassNameAndSectionIgnoreCase("10th", "A")).thenReturn(List.of());
        when(studentRepo.findAllById(Set.of(103L))).thenReturn(List.of(freshStudent));

        Map<String, Object> result = schoolClassService.saveClassRoster(1L, List.of(103L));
        assertEquals("success", result.get("status"));
        assertEquals("10th", freshStudent.getClassName());
        assertEquals("A", freshStudent.getSection());
        assertEquals(class10A, freshStudent.getSchoolClass());
        assertEquals(profSharma, freshStudent.getTeacher());
        assertEquals(List.of("Mathematics"), freshStudent.getSubjects());
    }

    /* ================= 4. NOTIFICATIONS CLASS FILTER & SENDER FIXES ================= */

    @Test
    @SuppressWarnings("unchecked")
    void adminAndTeacherClassNotificationsStoreRoleClassSectionAndSenderName() {
        authenticate("ADM001", "ROLE_ADMIN");
        when(schoolClassRepo.findByIdWithRelations(1L)).thenReturn(Optional.of(class10A));
        when(studentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(studentA));
        when(studentRepo.findByClassNameAndSectionIgnoreCase("10th", "A")).thenReturn(List.of());

        int sentByAdmin = notificationService.sendByAdmin(new AdminNotificationRequest(
                "Exam Schedule", "10th-A exam on Monday", NotificationAudience.CLASS_SECTION, null, null, 1L
        ));
        assertEquals(1, sentByAdmin);

        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepo).saveAll(captor.capture());
        Notification adminNotif = captor.getValue().get(0);
        assertEquals("Administration", adminNotif.getSenderName());
        assertEquals("ADMIN", adminNotif.getSenderRole());
        assertEquals("CLASS_SECTION", adminNotif.getTargetAudience());
        assertEquals("STUDENT", adminNotif.getTargetRole());
        assertEquals("10th", adminNotif.getTargetClassName());
        assertEquals("A", adminNotif.getTargetSection());
        assertTrue(adminNotif.isActive());

        authenticate("TCH010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH010")).thenReturn(Optional.of(profSharma));
        when(teacherRepo.findById(10L)).thenReturn(Optional.of(profSharma));

        int sentByTeacher = notificationService.sendByTeacher(new TeacherNotificationRequest(
                10L, "Lab Update", "Bring geometry box", null, false, false, 1L, false
        ));
        assertEquals(1, sentByTeacher);

        verify(notificationRepo, times(2)).saveAll(captor.capture());
        Notification teacherNotif = captor.getValue().get(0);
        assertEquals("Rakesh Sharma", teacherNotif.getSenderName());
        assertEquals("TEACHER", teacherNotif.getSenderRole());
        assertNotEquals("TCH010", teacherNotif.getSenderName());
    }

    /* ================= 5. MULTIPART ASSIGNMENT SUBMISSION & GRADING ================= */

    @Test
    void studentSubmitsMultipartFileAndTeacherGradesWithSharedVisibility() {
        Assignment a = new Assignment();
        a.setId(55L);
        a.setTitle("Algebra Worksheet");
        a.setDescription("Upload solved PDF");
        a.setSubject("Mathematics");
        a.setSchoolClass(class10A);
        a.setTeacher(profSharma);
        a.setMaxMarks(100.0);

        AssignmentSubmission sub = new AssignmentSubmission();
        sub.setId(500L);
        sub.setAssignment(a);
        sub.setStudent(studentA);
        sub.setStatus(SubmissionStatus.PENDING);

        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(studentA));
        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(studentA));
        when(assignmentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(a));
        when(submissionRepo.findByStudentId(101L)).thenReturn(List.of(sub));
        when(submissionRepo.findByStudentIdAndAssignmentId(101L, 55L)).thenReturn(sub);

        MockMultipartFile pdfFile = new MockMultipartFile(
                "file", "algebra_solution.pdf", "application/pdf", "%PDF-1.4\n1 0 obj\n%%EOF".getBytes()
        );

        Map<String, String> subResp = assignmentWorkflowService.submitStudentAssignment(
                55L, "Solved all 10 problems", "https://github.com/student/algebra", pdfFile, Map.of()
        );
        assertEquals("SUBMITTED", subResp.get("status"));
        assertEquals("algebra_solution.pdf", subResp.get("fileName"));
        assertEquals(SubmissionStatus.SUBMITTED, sub.getStatus());
        assertNotNull(sub.getSubmittedAt());
        assertNotNull(sub.getFilePath());

        authenticate("TCH010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH010")).thenReturn(Optional.of(profSharma));
        when(teacherRepo.findById(10L)).thenReturn(Optional.of(profSharma));
        when(submissionRepo.findById(500L)).thenReturn(Optional.of(sub));

        Map<String, Object> gradedResp = assignmentWorkflowService.gradeSubmission(
                10L, 500L, 94.0, "A+", "Clear steps and neat diagrams."
        );
        assertEquals("GRADED", gradedResp.get("submissionStatus"));
        assertEquals(94.0, gradedResp.get("marksObtained"));
        assertEquals("A+", gradedResp.get("grade"));
        assertEquals(SubmissionStatus.GRADED, sub.getStatus());
        assertEquals("Rakesh Sharma", sub.getGradedBy());
        assertNotNull(sub.getGradedAt());
    }

    /* ================= 6. UDAAN TALENT SHOWCASE ================= */

    @Test
    void talentShowcasePreventsDuplicateLikes_allowsComments_andModeratesPosts() {
        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(studentA));
        when(studentRepo.findById(101L)).thenReturn(Optional.of(studentA));
        when(talentPostRepo.save(any(TalentPost.class))).thenAnswer(inv -> {
            TalentPost p = inv.getArgument(0);
            p.setId(88L);
            return p;
        });

        Map<String, Object> created = talentShowcaseService.createPost(
                "Watercolor Landscape", "Painted nature scenery for Annual Art Day",
                "DRAWING", "https://example.com/art.jpg", null
        );
        assertEquals(88L, created.get("id"));
        assertEquals("Aarav Patel", created.get("authorName"));
        assertEquals("10th (A)", created.get("authorClassSection"));

        TalentPost savedPost = new TalentPost();
        savedPost.setId(88L);
        savedPost.setAuthorUserId("STU101");
        when(talentPostRepo.findById(88L)).thenReturn(Optional.of(savedPost));

        // First click likes the post
        when(talentLikeRepo.findByPost_IdAndUserId(88L, "STU101")).thenReturn(Optional.empty());
        when(talentLikeRepo.countByPost_Id(88L)).thenReturn(1L);
        Map<String, Object> liked = talentShowcaseService.toggleLike(88L);
        assertEquals(true, liked.get("liked"));
        assertEquals(1, liked.get("likesCount"));

        // Clicking again toggles off instead of duplicating
        TalentLike existingLike = new TalentLike();
        existingLike.setPost(savedPost);
        existingLike.setUserId("STU101");
        when(talentLikeRepo.findByPost_IdAndUserId(88L, "STU101")).thenReturn(Optional.of(existingLike));
        when(talentLikeRepo.countByPost_Id(88L)).thenReturn(0L);
        Map<String, Object> unliked = talentShowcaseService.toggleLike(88L);
        assertEquals(false, unliked.get("liked"));
        assertEquals(0, unliked.get("likesCount"));

        // Non-owner student cannot delete someone else's post
        authenticate("STU102", "ROLE_STUDENT");
        assertThrows(AccessDeniedException.class, () -> talentShowcaseService.deletePost(88L));

        // Teacher can moderate/delete
        authenticate("TCH010", "ROLE_TEACHER");
        talentShowcaseService.deletePost(88L);
        verify(talentPostRepo).delete(savedPost);
    }

    /* ================= 7. DIGITAL LIBRARY ================= */

    @Test
    void digitalLibraryUploadsPdfAndFiltersByStudentClass() {
        authenticate("TCH010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH010")).thenReturn(Optional.of(profSharma));
        when(libraryRepo.save(any(LibraryResource.class))).thenAnswer(inv -> {
            LibraryResource r = inv.getArgument(0);
            r.setId(77L);
            return r;
        });

        MockMultipartFile pdf = new MockMultipartFile(
                "file", "trigonometry_notes.pdf", "application/pdf", "%PDF-1.4\n%%EOF".getBytes()
        );
        Map<String, Object> saved = digitalLibraryService.saveResource(
                null, "Trigonometry Formula Sheet", "Mathematics", "10th", "ALL", "Board exam revision notes", pdf
        );
        assertEquals(77L, saved.get("id"));
        assertEquals("10th", saved.get("className"));
        assertEquals("trigonometry_notes.pdf", saved.get("fileName"));

        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(studentA));
        when(studentRepo.findById(101L)).thenReturn(Optional.of(studentA));

        LibraryResource classPdf = new LibraryResource();
        classPdf.setId(77L);
        classPdf.setTitle("Trigonometry Formula Sheet");
        classPdf.setSubject("Mathematics");
        classPdf.setClassName("10th");
        classPdf.setSection("ALL");
        classPdf.setFileName("trigonometry_notes.pdf");
        when(libraryRepo.findVisibleForStudent("10th", "A")).thenReturn(List.of(classPdf));

        List<Map<String, Object>> studentBooks = digitalLibraryService.listResourcesForCurrentUser(null, null);
        assertEquals(1, studentBooks.size());
        assertEquals("Trigonometry Formula Sheet", studentBooks.get(0).get("title"));
    }

    @Test
    void adminPreviewNotificationsReturnTargetTeacherOrStudentAndBlockCrossUserSpoofing() {
        Notification adminNoticeForTeacher = new Notification();
        adminNoticeForTeacher.setId(901L);
        adminNoticeForTeacher.setTitle("Staff Brief");
        adminNoticeForTeacher.setMessage("Meeting at 2 PM");
        adminNoticeForTeacher.setSenderName("Administration");
        adminNoticeForTeacher.setSenderRole("ADMIN");
        adminNoticeForTeacher.setRecipientTeacher(profSharma);
        adminNoticeForTeacher.setActive(true);

        Notification adminNoticeForClass = new Notification();
        adminNoticeForClass.setId(902L);
        adminNoticeForClass.setTitle("10A Circular");
        adminNoticeForClass.setMessage("Bring science practical file");
        adminNoticeForClass.setSenderName("Administration");
        adminNoticeForClass.setSenderRole("ADMIN");
        adminNoticeForClass.setTargetRole("STUDENT");
        adminNoticeForClass.setTargetClassName("10th");
        adminNoticeForClass.setTargetSection("A");
        adminNoticeForClass.setTargetSchoolClassId(1L);
        adminNoticeForClass.setActive(true);

        authenticate("ADM001", "ROLE_ADMIN");
        when(notificationRepo.findByRecipientTeacher_IdOrderByCreatedAtDesc(10L))
                .thenReturn(List.of(adminNoticeForTeacher));
        when(notificationRepo.findActiveForTeacher(10L)).thenReturn(List.of());
        when(notificationReadRepo.findReadNotificationIds("TEACHER", 10L)).thenReturn(Set.of());

        List<NotificationResponse> previewTeacher = notificationService.getMine(10L, null);
        assertEquals(1, previewTeacher.size());
        assertEquals("Staff Brief", previewTeacher.get(0).title());
        assertEquals("ADMIN", previewTeacher.get(0).senderRole());

        when(studentRepo.findById(101L)).thenReturn(Optional.of(studentA));
        when(notificationRepo.findByRecipientStudent_IdOrderByCreatedAtDesc(101L)).thenReturn(List.of());
        when(notificationRepo.findActiveForStudent(101L, "10th", "A")).thenReturn(List.of());
        when(notificationRepo.findActiveForStudentBySchoolClassId(1L)).thenReturn(List.of(adminNoticeForClass));
        when(notificationReadRepo.findReadNotificationIds("STUDENT", 101L)).thenReturn(Set.of());

        List<NotificationResponse> previewStudent = notificationService.getMine(null, 101L);
        assertEquals(1, previewStudent.size());
        assertEquals("10A Circular", previewStudent.get(0).title());

        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(studentA));
        assertThrows(AccessDeniedException.class, () -> notificationService.getMine(10L, null));
        assertThrows(AccessDeniedException.class, () -> notificationService.getMine(null, 102L));
    }

    @Test
    void studentDossierPopulatesCompletePersonalAcademicAttendanceGradesAndCampusData() {
        studentA.setDateOfBirth(LocalDate.of(2010, 5, 14));
        studentA.setEmail("aarav@school.edu");
        studentA.setPhone("9876543210");
        studentA.setAddress("21 Civil Lines, Meerut");
        studentA.setTotalExpenses(12000);
        studentA.setPayed(9000);
        studentA.setPendingPay(3000);
        studentA.setSubjects(List.of("Mathematics", "Science"));

        Attendance attP = new Attendance();
        attP.setStudent(studentA);
        attP.setSchoolClass(class10A);
        attP.setSubject(mathSubject);
        attP.setAttendanceDate(LocalDate.now());
        attP.setPeriodNo(1);
        attP.setStatus(AttendanceStatus.PRESENT);
        attP.setMarkedByName("Rakesh Sharma");

        Attendance attA = new Attendance();
        attA.setStudent(studentA);
        attA.setSchoolClass(class10A);
        attA.setSubject(mathSubject);
        attA.setAttendanceDate(LocalDate.now().minusDays(1));
        attA.setPeriodNo(1);
        attA.setStatus(AttendanceStatus.ABSENT);
        attA.setMarkedByName("Rakesh Sharma");

        Assignment mathHw = new Assignment();
        mathHw.setId(91L);
        mathHw.setTitle("Trigonometry Sheet");
        mathHw.setSubject("Mathematics");
        mathHw.setSchoolClass(class10A);
        mathHw.setTeacher(profSharma);
        mathHw.setMaxMarks(50.0);

        AssignmentSubmission gradedSub = new AssignmentSubmission();
        gradedSub.setId(910L);
        gradedSub.setAssignment(mathHw);
        gradedSub.setStudent(studentA);
        gradedSub.setStatus(SubmissionStatus.GRADED);
        gradedSub.setMarksObtained(45.0);
        gradedSub.setGrade("A+");
        gradedSub.setFeedback("Excellent solution");

        TalentPost tp = new TalentPost();
        tp.setId(31L);
        tp.setTitle("Science Model");
        tp.setDescription("Solar irrigation prototype");
        tp.setCategory(TalentCategory.ACHIEVEMENT);
        tp.setLikesCount(7);

        LibraryResource lr = new LibraryResource();
        lr.setId(41L);
        lr.setTitle("NCERT Maths Notes");
        lr.setSubject("Mathematics");
        lr.setClassName("10th");
        lr.setSection("ALL");
        lr.setUploadedBy("Rakesh Sharma");

        authenticate("ADM001", "ROLE_ADMIN");
        when(schoolClassRepo.findByIdWithRelations(1L)).thenReturn(Optional.of(class10A));
        when(attendanceRepo.findByStudentIdWithSchoolClassOrderByDateDesc(101L)).thenReturn(List.of(attP, attA));
        when(studentRepo.findByIdWithTeacher(101L)).thenReturn(Optional.of(studentA));
        when(assignmentRepo.findBySchoolClass_Id(1L)).thenReturn(List.of(mathHw));
        when(submissionRepo.findByStudentId(101L)).thenReturn(List.of(gradedSub));
        when(talentPostRepo.findByAuthorStudent_IdOrderByCreatedAtDesc(101L)).thenReturn(List.of(tp));
        when(talentCommentRepo.findByPost_IdOrderByCreatedAtAsc(31L)).thenReturn(List.of());
        when(libraryRepo.findVisibleForStudent("10th", "A")).thenReturn(List.of(lr));
        when(studentRepo.findById(101L)).thenReturn(Optional.of(studentA));
        when(notificationRepo.findByRecipientStudent_IdOrderByCreatedAtDesc(101L)).thenReturn(List.of());
        when(notificationRepo.findActiveForStudent(101L, "10th", "A")).thenReturn(List.of());
        when(notificationRepo.findActiveForStudentBySchoolClassId(1L)).thenReturn(List.of());

        ConcurrentModel model = new ConcurrentModel();
        studentDossierService.populateDossierModel(studentA, model);

        assertEquals(studentA, model.getAttribute("student"));
        assertNotNull(model.getAttribute("studentAge"));
        assertEquals(profSharma, model.getAttribute("classTeacher"));
        assertEquals(50, model.getAttribute("attendancePercent"));
        assertEquals(true, model.getAttribute("below75Warning"));
        assertEquals(1, model.getAttribute("presentCount"));
        assertEquals(1, model.getAttribute("absentCount"));
        assertEquals(1, model.getAttribute("gradedAssignments"));
        assertEquals(90, model.getAttribute("avgAssignmentPct"));
        assertEquals(1, ((List<?>) model.getAttribute("talentPosts")).size());
        assertEquals(1, ((List<?>) model.getAttribute("libraryResources")).size());
        assertTrue(((List<?>) model.getAttribute("subjectCards")).size() >= 2);
    }

    /* ================= 9. TALENT SHOWCASE ADMIN-ONLY METADATA PRIVACY ================= */

    @Test
    void talentFeedHidesAuthorDateAndThemeFromStudentsAndTeachers_butShowsToAdmin() {
        TalentPost p = new TalentPost();
        p.setId(501L);
        p.setTitle("Origami Crane Collection");
        p.setDescription("Paper folding showcase for art week.");
        p.setCategory(TalentCategory.DRAWING);
        p.setMediaType(TalentMediaType.IMAGE);
        p.setMediaUrl("https://example.com/crane.jpg");
        p.setAuthorUserId("STU101");
        p.setAuthorName("Aarav Patel");
        p.setAuthorRole("STUDENT");
        p.setAuthorClassSection("10th (A)");
        p.setCreatedAt(java.time.LocalDateTime.of(2026, 4, 15, 10, 30));

        when(talentPostRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(p));
        when(talentCommentRepo.findAllByOrderByCreatedAtAsc()).thenReturn(List.of());

        // Student sees Reel content without author, date/time, or theme
        authenticate("STU102", "ROLE_STUDENT");
        when(talentLikeRepo.findLikedPostIdsByUserId("STU102")).thenReturn(Set.of());
        List<Map<String, Object>> studentFeed = talentShowcaseService.listFeed("DRAWING");
        assertEquals(1, studentFeed.size());
        assertEquals(false, studentFeed.get(0).get("showMeta"));
        assertEquals("", studentFeed.get(0).get("authorName"));
        assertEquals("", studentFeed.get(0).get("authorClassSection"));
        assertEquals("", studentFeed.get(0).get("category"));
        assertEquals("", studentFeed.get(0).get("createdAt"));

        // Teacher sees Reel content without author, date/time, or theme
        authenticate("TCH010", "ROLE_TEACHER");
        when(talentLikeRepo.findLikedPostIdsByUserId("TCH010")).thenReturn(Set.of());
        List<Map<String, Object>> teacherFeed = talentShowcaseService.listFeed("ALL");
        assertEquals(false, teacherFeed.get(0).get("showMeta"));
        assertEquals("", teacherFeed.get(0).get("authorName"));
        assertEquals("", teacherFeed.get(0).get("category"));
        assertEquals("", teacherFeed.get(0).get("createdAt"));

        // Admin sees full creator identity, theme, and timestamp
        authenticate("ADM001", "ROLE_ADMIN");
        when(talentLikeRepo.findLikedPostIdsByUserId("ADM001")).thenReturn(Set.of());
        List<Map<String, Object>> adminFeed = talentShowcaseService.listFeed("ALL");
        assertEquals(true, adminFeed.get(0).get("showMeta"));
        assertEquals("Aarav Patel", adminFeed.get(0).get("authorName"));
        assertEquals("10th (A)", adminFeed.get(0).get("authorClassSection"));
        assertEquals("DRAWING", adminFeed.get(0).get("category"));
        assertFalse(String.valueOf(adminFeed.get(0).get("createdAt")).isBlank());
    }

    /* ================= 10. FORMAL STUDENT LEAVE REQUESTS & FATHER/MOTHER NAMES ================= */

    @Test
    void leaveRequestRoutesToClassTeacherAndAdmin_andEnforcesApprovalWorkflow() {
        studentA.setFatherName("Rajesh Patel");
        studentA.setMotherName("Kavita Patel");
        assertEquals("Rajesh Patel", studentA.getFatherName());
        assertEquals("Kavita Patel", studentA.getMotherName());

        authenticate("STU101", "ROLE_STUDENT");
        when(studentRepo.findByStudentIdIgnoreCase("STU101")).thenReturn(Optional.of(studentA));
        when(studentRepo.findById(101L)).thenReturn(Optional.of(studentA));
        when(leaveRequestRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> {
            LeaveRequest lr = inv.getArgument(0);
            if (lr.getId() == null) lr.setId(900L);
            return lr;
        });

        Map<String, Object> submitted = leaveRequestService.submitLeave(Map.of(
                "leaveType", "Sick Leave",
                "fromDate", "2026-05-01",
                "toDate", "2026-05-02",
                "subjectLine", "Application for 2 Days Sick Leave",
                "reason", "Suffering from mild fever and advised two days bed rest."
        ));
        assertEquals("PENDING", submitted.get("status"));
        assertEquals(2, submitted.get("totalDays"));
        assertEquals("Rakesh Sharma", submitted.get("classTeacherName"));

        LeaveRequest persisted = new LeaveRequest();
        persisted.setId(900L);
        persisted.setStudent(studentA);
        persisted.setSchoolClass(class10A);
        persisted.setClassTeacher(profSharma);
        persisted.setLeaveType("Sick Leave");
        persisted.setFromDate(LocalDate.of(2026, 5, 1));
        persisted.setToDate(LocalDate.of(2026, 5, 2));
        persisted.setTotalDays(2);
        persisted.setSubjectLine("Application for 2 Days Sick Leave");
        persisted.setReason("Suffering from mild fever");
        persisted.setStatus(LeaveStatus.PENDING);

        // Admin sees school-wide leave requests
        authenticate("ADM001", "ROLE_ADMIN");
        when(leaveRequestRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(persisted));
        assertEquals(1, leaveRequestService.listLeavesForCurrentUser().size());

        // Student cannot approve or disapprove own request
        authenticate("STU101", "ROLE_STUDENT");
        assertThrows(AccessDeniedException.class, () ->
                leaveRequestService.decideLeave(900L, LeaveStatus.APPROVED, "Self"));

        // Unrelated teacher cannot review another class's student leave request
        authenticate("TCH099", "ROLE_TEACHER");
        Teacher otherTeacher = new Teacher();
        otherTeacher.setId(99L);
        otherTeacher.setTeacherId("TCH099");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH099")).thenReturn(Optional.of(otherTeacher));
        when(leaveRequestRepo.findById(900L)).thenReturn(Optional.of(persisted));
        assertThrows(AccessDeniedException.class, () ->
                leaveRequestService.decideLeave(900L, LeaveStatus.DISAPPROVED, "Not my student"));

        // Assigned Class Teacher approves leave cleanly
        authenticate("TCH010", "ROLE_TEACHER");
        when(teacherRepo.findByTeacherIdIgnoreCase("TCH010")).thenReturn(Optional.of(profSharma));
        when(teacherRepo.findById(10L)).thenReturn(Optional.of(profSharma));
        Map<String, Object> approved = leaveRequestService.decideLeave(900L, LeaveStatus.APPROVED, "Get well soon.");
        assertEquals("APPROVED", approved.get("status"));
        assertEquals("Rakesh Sharma", approved.get("reviewerName"));
        assertEquals("TEACHER", approved.get("reviewerRole"));

        // Class Teacher can also mark DISAPPROVED when appropriate
        Map<String, Object> disapproved = leaveRequestService.decideLeave(900L, LeaveStatus.DISAPPROVED, "Exam scheduled.");
        assertEquals("DISAPPROVED", disapproved.get("status"));
    }
}
