package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class AssignmentWorkflowService {

    private final AssignmentRepository assignmentRepo;
    private final AssignmentSubmissionRepository submissionRepo;
    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final SubjectRepository subjectRepo;
    private final SchoolClassService schoolClassService;
    private final CurrentUserAccessService accessService;
    private final FileStorageService fileStorageService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public AssignmentWorkflowService(AssignmentRepository assignmentRepo,
                                     AssignmentSubmissionRepository submissionRepo,
                                     StudentRepository studentRepo,
                                     TeacherRepository teacherRepo,
                                     SchoolClassRepository schoolClassRepo,
                                     SubjectRepository subjectRepo,
                                     SchoolClassService schoolClassService,
                                     CurrentUserAccessService accessService,
                                     FileStorageService fileStorageService) {
        this.assignmentRepo = assignmentRepo;
        this.submissionRepo = submissionRepo;
        this.studentRepo = studentRepo;
        this.teacherRepo = teacherRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.subjectRepo = subjectRepo;
        this.schoolClassService = schoolClassService;
        this.accessService = accessService;
        this.fileStorageService = fileStorageService;
    }

    @Transactional
    public Assignment saveAssignment(Long teacherId, Map<String, String> params) {
        accessService.requireTeacherAccess(teacherId);
        Teacher teacher = teacherRepo.findById(teacherId)
                .orElseThrow(() -> new NoSuchElementException("Teacher not found"));

        String id = params.get("assignmentId");
        boolean isNew = (id == null || id.isBlank());
        Assignment assignment;
        if (!isNew) {
            assignment = assignmentRepo.findById(Long.parseLong(id))
                    .orElseThrow(() -> new NoSuchElementException("Assignment not found"));
            if (assignment.getTeacher() != null && !assignment.getTeacher().getId().equals(teacherId) && !accessService.isAdmin()) {
                throw new AccessDeniedException("Assignment does not belong to this teacher");
            }
            assignment.getQuestions().clear();
        } else {
            assignment = new Assignment();
        }

        assignment.setTitle(params.get("title") != null ? params.get("title").trim() : "Untitled Assignment");
        assignment.setDescription(params.get("description") != null ? params.get("description").trim() : "");

        String schoolClassIdStr = params.get("schoolClassId");
        if (schoolClassIdStr == null || schoolClassIdStr.isBlank()) {
            schoolClassIdStr = params.get("courseId");
        }
        SchoolClass sc = null;
        if (schoolClassIdStr != null && !schoolClassIdStr.isBlank()) {
            sc = schoolClassRepo.findByIdWithRelations(Long.parseLong(schoolClassIdStr))
                    .orElseThrow(() -> new NoSuchElementException("Class not found"));
            if (!accessService.isAdmin() && (sc.getClassTeacher() == null || !sc.getClassTeacher().getId().equals(teacherId))) {
                throw new AccessDeniedException("Teachers may post assignments only to their assigned classes");
            }
            assignment.setSchoolClass(sc);
        } else {
            assignment.setSchoolClass(null);
        }

        String subjectIdStr = params.get("subjectId");
        Subject subjEntity = (subjectIdStr != null && !subjectIdStr.isBlank())
                ? subjectRepo.findById(Long.parseLong(subjectIdStr)).orElse(null)
                : null;
        assignment.setSubjectEntity(subjEntity);

        String subject = params.get("subject");
        if ((subject == null || subject.isBlank()) && subjEntity != null) {
            subject = subjEntity.getSubjectName();
        } else if ((subject == null || subject.isBlank()) && sc != null) {
            subject = sc.getDisplayLabel();
        }
        assignment.setSubject(subject != null ? subject.trim() : "General");

        String maxMarksStr = params.get("maxMarks");
        Double explicitMaxMarks = null;
        if (maxMarksStr != null && !maxMarksStr.isBlank()) {
            double mm = Double.parseDouble(maxMarksStr.trim());
            if (mm <= 0) throw new IllegalArgumentException("Max marks must be greater than 0");
            explicitMaxMarks = mm;
            assignment.setMaxMarks(mm);
        }

        List<Question> tempQuestions = new ArrayList<>();
        double questionMaxSum = 0.0;
        boolean hasExplicitQuestionMarks = false;
        int i = 0;
        while (true) {
            String qText = params.get("questions[" + i + "].question");
            if (qText == null) break;
            if (qText.trim().isEmpty()) {
                i++;
                continue;
            }
            Question q = new Question();
            q.setQuestion(qText.trim());
            String type = params.get("questions[" + i + "].type");
            q.setType(type != null && !type.isBlank() ? type : "MCQ");
            q.setOptionA(params.get("questions[" + i + "].optionA"));
            q.setOptionB(params.get("questions[" + i + "].optionB"));
            q.setOptionC(params.get("questions[" + i + "].optionC"));
            q.setOptionD(params.get("questions[" + i + "].optionD"));
            q.setCorrectAnswer(params.get("questions[" + i + "].correctAnswer"));
            String qMaxStr = params.get("questions[" + i + "].maxMarks");
            if (qMaxStr != null && !qMaxStr.isBlank()) {
                double qMax = Double.parseDouble(qMaxStr.trim());
                if (qMax < 0) throw new IllegalArgumentException("Question max marks cannot be negative");
                q.setMaxMarks(qMax);
                questionMaxSum += qMax;
                hasExplicitQuestionMarks = true;
            }
            q.setAssignment(assignment);
            tempQuestions.add(q);
            i++;
        }

        if (explicitMaxMarks == null) {
            if (hasExplicitQuestionMarks && questionMaxSum > 0 && isNew) {
                assignment.setMaxMarks(round2(questionMaxSum));
            } else if (assignment.getMaxMarks() == null) {
                assignment.setMaxMarks(100.0);
            }
        }

        if (params.get("issueDate") != null && !params.get("issueDate").isBlank()) {
            assignment.setIssueDate(LocalDate.parse(params.get("issueDate")));
        } else if (assignment.getIssueDate() == null) {
            assignment.setIssueDate(LocalDate.now());
        }

        if (params.get("dueDate") != null && !params.get("dueDate").isBlank()) {
            assignment.setDueDate(LocalDate.parse(params.get("dueDate")));
        }

        assignment.getQuestions().addAll(tempQuestions);
        assignment.setTeacher(teacher);
        Assignment saved = assignmentRepo.save(assignment);

        syncSubmissionsForAssignment(saved);
        return saved;
    }

    @Transactional
    public void syncSubmissionsForAssignment(Assignment assignment) {
        if (assignment == null || assignment.getId() == null) return;
        List<Student> targetStudents;
        if (assignment.getSchoolClass() != null) {
            targetStudents = schoolClassService.resolveStudentsOfClass(assignment.getSchoolClass());
        } else if (assignment.getTeacher() != null) {
            targetStudents = studentRepo.findByTeacherId(assignment.getTeacher().getId());
        } else {
            targetStudents = Collections.emptyList();
        }

        if (targetStudents.isEmpty()) return;

        List<AssignmentSubmission> existing = submissionRepo.findByAssignmentId(assignment.getId());
        Set<Long> existingStudentIds = new HashSet<>();
        for (AssignmentSubmission s : existing) {
            if (s.getStudent() != null) existingStudentIds.add(s.getStudent().getId());
        }

        List<AssignmentSubmission> toCreate = new ArrayList<>();
        for (Student st : targetStudents) {
            if (!existingStudentIds.contains(st.getId())) {
                AssignmentSubmission sub = new AssignmentSubmission();
                sub.setAssignment(assignment);
                sub.setStudent(st);
                sub.setStatus(SubmissionStatus.PENDING);
                toCreate.add(sub);
            }
        }
        if (!toCreate.isEmpty()) {
            submissionRepo.saveAll(toCreate);
        }
        syncStudentCountersForStudents(targetStudents);
    }

    @Transactional
    public void syncStudentClassAssignments(Long studentId) {
        Student student = studentRepo.findByIdWithTeacher(studentId).orElse(null);
        if (student == null) return;

        if (student.getSchoolClass() != null) {
            List<Assignment> classAssignments = assignmentRepo.findBySchoolClass_Id(student.getSchoolClass().getId());
            if (!classAssignments.isEmpty()) {
                Set<Long> existingAssignIds = new HashSet<>();
                for (AssignmentSubmission sub : submissionRepo.findByStudentId(studentId)) {
                    if (sub.getAssignment() != null) existingAssignIds.add(sub.getAssignment().getId());
                }

                List<AssignmentSubmission> toCreate = new ArrayList<>();
                for (Assignment a : classAssignments) {
                    if (!existingAssignIds.contains(a.getId())) {
                        AssignmentSubmission sub = new AssignmentSubmission();
                        sub.setAssignment(a);
                        sub.setStudent(student);
                        sub.setStatus(SubmissionStatus.PENDING);
                        toCreate.add(sub);
                    }
                }
                if (!toCreate.isEmpty()) {
                    submissionRepo.saveAll(toCreate);
                }
            }
        }
        syncStudentCountersForStudents(Collections.singletonList(student));
    }

    @Transactional
    public void syncMissingSubmissionsForStudents(Collection<Student> students) {
        if (students == null || students.isEmpty()) return;

        List<Student> validStudents = new ArrayList<>();
        Set<Long> studentIds = new LinkedHashSet<>();
        Set<Long> classIds = new LinkedHashSet<>();
        for (Student st : students) {
            if (st != null && st.getId() != null) {
                validStudents.add(st);
                studentIds.add(st.getId());
                if (st.getSchoolClass() != null && st.getSchoolClass().getId() != null) {
                    classIds.add(st.getSchoolClass().getId());
                }
            }
        }
        if (validStudents.isEmpty()) return;

        if (!classIds.isEmpty()) {
            List<Assignment> classAssignments = assignmentRepo.findBySchoolClass_IdIn(classIds);
            if (!classAssignments.isEmpty()) {
                Map<Long, List<Assignment>> assignmentsByClass = new HashMap<>();
                for (Assignment a : classAssignments) {
                    if (a.getSchoolClass() != null && a.getSchoolClass().getId() != null) {
                        assignmentsByClass
                                .computeIfAbsent(a.getSchoolClass().getId(), k -> new ArrayList<>())
                                .add(a);
                    }
                }

                Map<Long, Set<Long>> existingByStudent = new HashMap<>();
                for (Object[] pair : submissionRepo.findStudentAssignmentPairsByStudentIds(studentIds)) {
                    Long sid = toLong(pair[0]);
                    Long aid = toLong(pair[1]);
                    if (sid > 0 && aid > 0) {
                        existingByStudent.computeIfAbsent(sid, k -> new HashSet<>()).add(aid);
                    }
                }

                List<AssignmentSubmission> toCreate = new ArrayList<>();
                for (Student st : validStudents) {
                    if (st.getSchoolClass() == null || st.getSchoolClass().getId() == null) continue;
                    List<Assignment> assignedList = assignmentsByClass.get(st.getSchoolClass().getId());
                    if (assignedList == null || assignedList.isEmpty()) continue;
                    Set<Long> existingIds = existingByStudent.getOrDefault(st.getId(), Collections.emptySet());
                    for (Assignment a : assignedList) {
                        if (!existingIds.contains(a.getId())) {
                            AssignmentSubmission sub = new AssignmentSubmission();
                            sub.setAssignment(a);
                            sub.setStudent(st);
                            sub.setStatus(SubmissionStatus.PENDING);
                            toCreate.add(sub);
                            existingByStudent.computeIfAbsent(st.getId(), k -> new HashSet<>()).add(a.getId());
                        }
                    }
                }
                if (!toCreate.isEmpty()) {
                    submissionRepo.saveAll(toCreate);
                }
            }
        }

        syncStudentCountersForStudents(validStudents);
    }

    @Transactional(readOnly = true)
    public Map<Long, Map<String, Long>> getStudentAssignmentSummaryMap(Collection<Long> studentIds) {
        Map<Long, Map<String, Long>> out = new LinkedHashMap<>();
        if (studentIds == null || studentIds.isEmpty()) return out;

        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Long id : studentIds) {
            if (id != null) {
                uniqueIds.add(id);
                out.put(id, zeroSummaryMap());
            }
        }
        if (uniqueIds.isEmpty()) return out;

        for (Object[] row : submissionRepo.summarizeCountsByStudentIds(uniqueIds)) {
            if (row == null || row.length < 5 || row[0] == null) continue;
            Long sid = toLong(row[0]);
            long awaiting = toLong(row[1]);
            long graded = toLong(row[2]);
            long pending = toLong(row[3]);
            long total = toLong(row[4]);

            Map<String, Long> m = new LinkedHashMap<>();
            m.put("awaiting", awaiting);
            m.put("graded", graded);
            m.put("submitted", awaiting + graded);
            m.put("pending", pending);
            m.put("total", total);
            out.put(sid, m);
        }
        return out;
    }

    @Transactional
    public void syncStudentCountersByIds(Collection<Long> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) return;
        List<Student> students = studentRepo.findAllById(studentIds);
        syncStudentCountersForStudents(students);
    }

    @Transactional
    public void syncStudentCountersForStudents(Collection<Student> students) {
        if (students == null || students.isEmpty()) return;
        Set<Long> ids = new LinkedHashSet<>();
        Map<Long, Student> byId = new LinkedHashMap<>();
        for (Student st : students) {
            if (st != null && st.getId() != null) {
                ids.add(st.getId());
                byId.put(st.getId(), st);
            }
        }
        if (ids.isEmpty()) return;

        Map<Long, Map<String, Long>> summaryMap = getStudentAssignmentSummaryMap(ids);
        List<Student> dirty = new ArrayList<>();
        for (Map.Entry<Long, Student> entry : byId.entrySet()) {
            Student st = entry.getValue();
            Map<String, Long> counts = summaryMap.getOrDefault(entry.getKey(), zeroSummaryMap());
            int total = counts.getOrDefault("total", 0L).intValue();
            int submitted = counts.getOrDefault("submitted", 0L).intValue();
            int pending = counts.getOrDefault("pending", 0L).intValue();
            if (!Objects.equals(st.getTotalAssignment(), total)
                    || !Objects.equals(st.getSubmitAssignment(), submitted)
                    || !Objects.equals(st.getPendingAssignments(), pending)) {
                st.setTotalAssignment(total);
                st.setSubmitAssignment(submitted);
                st.setPendingAssignments(pending);
                dirty.add(st);
            }
        }
        if (!dirty.isEmpty()) {
            studentRepo.saveAll(dirty);
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTeacherAssignments(Long teacherId) {
        accessService.requireTeacherAccess(teacherId);
        List<Assignment> list = assignmentRepo.findByTeacher_Id(teacherId);
        if (list.isEmpty()) return Collections.emptyList();

        List<Long> assignmentIds = new ArrayList<>(list.size());
        for (Assignment a : list) {
            if (a.getId() != null) assignmentIds.add(a.getId());
        }

        Map<Long, long[]> statsByAssignment = new HashMap<>();
        if (!assignmentIds.isEmpty()) {
            for (Object[] row : submissionRepo.summarizeCountsByAssignmentIds(assignmentIds)) {
                if (row == null || row.length < 5 || row[0] == null) continue;
                statsByAssignment.put(toLong(row[0]), new long[]{
                        toLong(row[1]),
                        toLong(row[2]),
                        toLong(row[3]),
                        toLong(row[4])
                });
            }
        }

        List<Map<String, Object>> response = new ArrayList<>(list.size());
        for (Assignment a : list) {
            long[] counts = statsByAssignment.getOrDefault(a.getId(), new long[]{0L, 0L, 0L, 0L});
            long awaiting = counts[0];
            long graded = counts[1];
            long pending = counts[2];
            long total = counts[3];

            Map<String, Object> map = new HashMap<>();
            map.put("id", a.getId());
            map.put("title", a.getTitle());
            map.put("description", a.getDescription() != null ? a.getDescription() : "");
            map.put("subject", a.getSubject() != null ? a.getSubject() : "General");
            map.put("subjectId", a.getSubjectEntity() != null ? a.getSubjectEntity().getId() : null);
            map.put("schoolClassId", a.getSchoolClass() != null ? a.getSchoolClass().getId() : null);
            map.put("className", a.getSchoolClass() != null ? a.getSchoolClass().getDisplayLabel() : "Assigned Students");
            map.put("maxMarks", a.getMaxMarks() != null ? a.getMaxMarks() : 100.0);
            map.put("issueDate", a.getIssueDate());
            map.put("dueDate", a.getDueDate());
            map.put("submitted", awaiting + graded);
            map.put("awaitingGrading", awaiting);
            map.put("graded", graded);
            map.put("pending", pending);
            map.put("total", total);
            response.add(map);
        }
        return response;
    }

    @Transactional
    public Map<String, Object> getAssignmentDetailsForTeacher(Long assignmentId) {
        Assignment assignment = assignmentRepo.findByIdWithRelations(assignmentId)
                .orElseThrow(() -> new NoSuchElementException("Assignment not found"));
        Long ownerTeacherId = assignment.getTeacher() != null ? assignment.getTeacher().getId() : null;
        if (ownerTeacherId != null) {
            accessService.requireTeacherAccess(ownerTeacherId);
        } else {
            accessService.requireAdmin();
        }

        syncSubmissionsForAssignment(assignment);
        List<AssignmentSubmission> submissions = submissionRepo.findByAssignmentId(assignmentId);

        List<Map<String, Object>> submitted = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        List<Map<String, Object>> matrix = new ArrayList<>();

        List<Question> qList = assignment.getQuestions() != null ? assignment.getQuestions() : Collections.emptyList();
        double assignmentMaxMarks = assignment.getMaxMarks() != null ? assignment.getMaxMarks() : 100.0;

        for (AssignmentSubmission s : submissions) {
            Student st = s.getStudent();
            String name = st != null ? st.getFullName() : "Unknown";
            String roll = st != null && st.getStudentId() != null ? st.getStudentId() : "";

            boolean late = false;
            LocalDate subDate = s.getSubmittedAt() != null ? s.getSubmittedAt().toLocalDate() : s.getSubmittedDate();
            if (subDate != null && assignment.getDueDate() != null) {
                late = subDate.isAfter(assignment.getDueDate());
            }

            if (s.getStatus() == SubmissionStatus.SUBMITTED
                    || s.getStatus() == SubmissionStatus.GRADED
                    || s.getStatus() == SubmissionStatus.LATE) {
                Map<String, Object> subMap = new HashMap<>();
                subMap.put("name", name);
                subMap.put("late", late);
                subMap.put("status", s.getStatus().name());
                submitted.add(subMap);
            } else {
                pending.add(name);
            }

            Double percentage = (s.getMarksObtained() != null && assignmentMaxMarks > 0)
                    ? round1((s.getMarksObtained() * 100.0) / assignmentMaxMarks)
                    : null;

            Map<String, Object> row = new HashMap<>();
            row.put("submissionId", s.getId());
            row.put("studentId", st != null ? st.getId() : null);
            row.put("studentUniqueId", roll);
            row.put("studentName", name);
            row.put("photoUrl", st != null && st.getPhotoUrl() != null ? st.getPhotoUrl() : "");
            row.put("status", s.getStatus() != null ? s.getStatus().name() : "PENDING");
            row.put("late", late);
            row.put("submissionText", s.getSubmissionText() != null ? s.getSubmissionText() : "");
            row.put("submissionUrl", s.getSubmissionUrl() != null ? s.getSubmissionUrl() : "");
            row.put("fileName", s.getFileName() != null ? s.getFileName() : "");
            row.put("fileDownloadUrl", s.getFilePath() != null ? ("/api/common/assignments/submission/" + s.getId() + "/file") : "");
            row.put("answersJson", s.getAnswersJson() != null ? s.getAnswersJson() : "");
            row.put("questionMarksJson", s.getQuestionMarksJson() != null ? s.getQuestionMarksJson() : "");
            row.put("questionRemarksJson", s.getQuestionRemarksJson() != null ? s.getQuestionRemarksJson() : "");
            row.put("questionReviews", buildQuestionReviews(qList, assignmentMaxMarks, s, true));
            row.put("submittedAt", s.getSubmittedAt() != null ? s.getSubmittedAt().toString() : (s.getSubmittedDate() != null ? s.getSubmittedDate().toString() : ""));
            row.put("marksObtained", s.getMarksObtained());
            row.put("percentage", percentage);
            row.put("grade", s.getGrade() != null ? s.getGrade() : "");
            row.put("feedback", s.getFeedback() != null ? s.getFeedback() : "");
            row.put("gradedAt", s.getGradedAt() != null ? s.getGradedAt().toString() : "");
            row.put("gradedBy", s.getGradedBy() != null ? s.getGradedBy() : "");
            matrix.add(row);
        }

        List<Map<String, Object>> questions = new ArrayList<>();
        for (Question q : qList) {
            Map<String, Object> qMap = new HashMap<>();
            qMap.put("id", q.getId());
            qMap.put("question", q.getQuestion() != null ? q.getQuestion() : "");
            qMap.put("type", q.getType());
            qMap.put("optionA", q.getOptionA());
            qMap.put("optionB", q.getOptionB());
            qMap.put("optionC", q.getOptionC());
            qMap.put("optionD", q.getOptionD());
            qMap.put("correctAnswer", q.getCorrectAnswer());
            qMap.put("maxMarks", resolveQuestionMaxMark(q, qList, assignmentMaxMarks));
            questions.add(qMap);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("id", assignment.getId());
        response.put("title", assignment.getTitle());
        response.put("description", assignment.getDescription() != null ? assignment.getDescription() : "");
        response.put("subject", assignment.getSubject() != null ? assignment.getSubject() : "General");
        response.put("subjectId", assignment.getSubjectEntity() != null ? assignment.getSubjectEntity().getId() : null);
        response.put("schoolClassId", assignment.getSchoolClass() != null ? assignment.getSchoolClass().getId() : null);
        response.put("className", assignment.getSchoolClass() != null ? assignment.getSchoolClass().getDisplayLabel() : "Assigned Students");
        response.put("maxMarks", assignment.getMaxMarks() != null ? assignment.getMaxMarks() : 100.0);
        response.put("issueDate", assignment.getIssueDate());
        response.put("dueDate", assignment.getDueDate());
        response.put("questions", questions);
        response.put("submitted", submitted);
        response.put("pending", pending);
        response.put("submissions", matrix);
        return response;
    }

    @Transactional
    public Map<String, Object> gradeSubmission(Long teacherId, Long submissionId, Double marksObtained,
                                               String grade, String feedback) {
        return gradeSubmission(teacherId, submissionId, marksObtained, grade, feedback, null, null);
    }

    @Transactional
    public Map<String, Object> gradeSubmission(Long teacherId, Long submissionId, Double marksObtained,
                                               String grade, String feedback,
                                               Map<String, Object> questionMarks,
                                               Map<String, Object> questionRemarks) {
        accessService.requireCanGradeAssignments(teacherId);

        AssignmentSubmission sub = submissionRepo.findById(submissionId)
                .orElseThrow(() -> new NoSuchElementException("Submission not found"));

        Assignment assignment = sub.getAssignment();
        if (!accessService.isAdmin() && (assignment.getTeacher() == null || !assignment.getTeacher().getId().equals(teacherId))) {
            throw new AccessDeniedException("Teachers may grade only their own assignments");
        }

        double maxMarks = assignment.getMaxMarks() != null ? assignment.getMaxMarks() : 100.0;

        Map<String, Double> normalizedQMarks = null;
        double qSum = 0.0;
        if (questionMarks != null) {
            normalizedQMarks = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : questionMarks.entrySet()) {
                String k = normalizeQuestionKey(entry.getKey());
                if (k == null || entry.getValue() == null) continue;
                String raw = entry.getValue().toString().trim();
                if (raw.isEmpty()) continue;
                double val;
                try {
                    val = Double.parseDouble(raw);
                } catch (NumberFormatException nfe) {
                    throw new IllegalArgumentException("Invalid mark value for " + k);
                }
                if (val < 0) {
                    throw new IllegalArgumentException("Question marks cannot be negative");
                }
                double rounded = round2(val);
                normalizedQMarks.put(k, rounded);
                qSum += rounded;
            }
            if (marksObtained == null && !normalizedQMarks.isEmpty()) {
                marksObtained = round2(qSum);
            }
            try {
                sub.setQuestionMarksJson(normalizedQMarks.isEmpty() ? null : objectMapper.writeValueAsString(normalizedQMarks));
            } catch (Exception ignored) {}
        }

        Map<String, String> normalizedQRemarks = null;
        if (questionRemarks != null) {
            normalizedQRemarks = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : questionRemarks.entrySet()) {
                String k = normalizeQuestionKey(entry.getKey());
                if (k == null || entry.getValue() == null) continue;
                String txt = entry.getValue().toString().trim();
                if (!txt.isEmpty()) {
                    normalizedQRemarks.put(k, txt);
                }
            }
            try {
                sub.setQuestionRemarksJson(normalizedQRemarks.isEmpty() ? null : objectMapper.writeValueAsString(normalizedQRemarks));
            } catch (Exception ignored) {}
        }

        if (marksObtained == null) {
            throw new IllegalArgumentException("Marks obtained is required");
        }
        if (marksObtained < 0 || marksObtained > maxMarks) {
            throw new IllegalArgumentException("Marks must be between 0 and " + maxMarks);
        }

        double finalMarks = round2(marksObtained);
        String resolvedGrade = (grade != null && !grade.isBlank()) ? grade.trim().toUpperCase() : computeGrade(finalMarks, maxMarks);
        sub.setMarksObtained(finalMarks);
        sub.setGrade(resolvedGrade);
        sub.setFeedback(feedback != null ? feedback.trim() : "");
        sub.setStatus(SubmissionStatus.GRADED);
        sub.setGradedAt(LocalDateTime.now());
        try {
            sub.setGradedBy(accessService.currentDisplayName());
        } catch (Exception e) {
            sub.setGradedBy("Teacher");
        }

        submissionRepo.save(sub);
        if (sub.getStudent() != null) {
            syncStudentCountersForStudents(Collections.singletonList(sub.getStudent()));
        }

        Double percentage = maxMarks > 0 ? round1((finalMarks * 100.0) / maxMarks) : null;

        Map<String, Object> res = new HashMap<>();
        res.put("status", "success");
        res.put("submissionId", sub.getId());
        res.put("submissionStatus", sub.getStatus().name());
        res.put("marksObtained", sub.getMarksObtained());
        res.put("maxMarks", maxMarks);
        res.put("percentage", percentage);
        res.put("grade", sub.getGrade());
        res.put("feedback", sub.getFeedback());
        if (normalizedQMarks != null) res.put("questionMarks", normalizedQMarks);
        if (normalizedQRemarks != null) res.put("questionRemarks", normalizedQRemarks);
        res.put("gradedAt", sub.getGradedAt().toString());
        res.put("message", "Submission graded successfully");
        return res;
    }

    @Transactional
    public List<Map<String, Object>> getStudentAssignments(Long studentId) {
        accessService.requireStudentOrAssignedTeacherAccess(studentId);
        syncStudentClassAssignments(studentId);

        List<AssignmentSubmission> subs = submissionRepo.findByStudentId(studentId);
        List<Map<String, Object>> response = new ArrayList<>();
        for (AssignmentSubmission s : subs) {
            Assignment a = s.getAssignment();
            Map<String, Object> map = new HashMap<>();
            map.put("id", a.getId());
            map.put("submissionId", s.getId());
            map.put("title", a.getTitle());
            map.put("description", a.getDescription() != null ? a.getDescription() : "");
            map.put("subject", a.getSubject() != null ? a.getSubject() : "General");
            map.put("schoolClassId", a.getSchoolClass() != null ? a.getSchoolClass().getId() : null);
            map.put("className", a.getSchoolClass() != null ? a.getSchoolClass().getDisplayLabel() : "General");
            double maxMarksVal = a.getMaxMarks() != null ? a.getMaxMarks() : 100.0;
            Double pctVal = (s.getMarksObtained() != null && maxMarksVal > 0)
                    ? round1((s.getMarksObtained() * 100.0) / maxMarksVal)
                    : null;
            map.put("maxMarks", maxMarksVal);
            map.put("issueDate", a.getIssueDate());
            map.put("dueDate", a.getDueDate());
            map.put("status", s.getStatus() != null ? s.getStatus().name() : "PENDING");
            map.put("submittedAt", s.getSubmittedAt() != null ? s.getSubmittedAt().toString() : (s.getSubmittedDate() != null ? s.getSubmittedDate().toString() : ""));
            map.put("submissionText", s.getSubmissionText() != null ? s.getSubmissionText() : "");
            map.put("submissionUrl", s.getSubmissionUrl() != null ? s.getSubmissionUrl() : "");
            map.put("fileName", s.getFileName() != null ? s.getFileName() : "");
            map.put("fileDownloadUrl", s.getFilePath() != null ? ("/api/common/assignments/submission/" + s.getId() + "/file") : "");
            map.put("marksObtained", s.getMarksObtained());
            map.put("percentage", pctVal);
            map.put("grade", s.getGrade() != null ? s.getGrade() : "");
            map.put("feedback", s.getFeedback() != null ? s.getFeedback() : "");
            map.put("gradedAt", s.getGradedAt() != null ? s.getGradedAt().toString() : "");
            map.put("gradedBy", s.getGradedBy() != null ? s.getGradedBy() : "");
            response.add(map);
        }
        return response;
    }

    @Transactional
    public Map<String, Object> getAssignmentDetailForStudent(Long assignmentId) {
        Assignment a = assignmentRepo.findByIdWithRelations(assignmentId)
                .orElseThrow(() -> new NoSuchElementException("Assignment not found"));

        Role role = accessService.currentRole();
        AssignmentSubmission studentSub = null;
        if (role == Role.STUDENT) {
            Long studentId = accessService.currentStudentId();
            syncStudentClassAssignments(studentId);
            studentSub = submissionRepo.findByStudentIdAndAssignmentId(studentId, assignmentId);
            if (studentSub == null) {
                throw new AccessDeniedException("Assignment is not assigned to this student");
            }
        } else if (role == Role.TEACHER) {
            Long teacherId = accessService.currentTeacherId();
            if (a.getTeacher() == null || !a.getTeacher().getId().equals(teacherId)) {
                throw new AccessDeniedException("Assignment does not belong to this teacher");
            }
        }

        List<Question> qList = a.getQuestions() != null ? a.getQuestions() : Collections.emptyList();
        double aMaxMarks = a.getMaxMarks() != null ? a.getMaxMarks() : 100.0;
        boolean canSeeCorrectAnswers = (role == Role.TEACHER || role == Role.ADMIN)
                || (studentSub != null && studentSub.getStatus() == SubmissionStatus.GRADED);

        List<Map<String, Object>> questions = new ArrayList<>();
        for (Question q : qList) {
            Map<String, Object> qMap = new HashMap<>();
            qMap.put("id", q.getId());
            qMap.put("question", q.getQuestion());
            qMap.put("type", q.getType());
            qMap.put("optionA", q.getOptionA());
            qMap.put("optionB", q.getOptionB());
            qMap.put("optionC", q.getOptionC());
            qMap.put("optionD", q.getOptionD());
            qMap.put("maxMarks", resolveQuestionMaxMark(q, qList, aMaxMarks));
            if (canSeeCorrectAnswers) {
                qMap.put("correctAnswer", q.getCorrectAnswer());
            }
            questions.add(qMap);
        }

        Map<String, Object> res = new HashMap<>();
        res.put("id", a.getId());
        res.put("title", a.getTitle());
        res.put("description", a.getDescription() != null ? a.getDescription() : "");
        res.put("subject", a.getSubject() != null ? a.getSubject() : "General");
        res.put("className", a.getSchoolClass() != null ? a.getSchoolClass().getDisplayLabel() : (a.getSubject() != null ? a.getSubject() : "General"));
        res.put("maxMarks", aMaxMarks);
        res.put("dueDate", a.getDueDate());
        res.put("questions", questions);

        if (studentSub != null) {
            Double pct = (studentSub.getMarksObtained() != null && aMaxMarks > 0)
                    ? round1((studentSub.getMarksObtained() * 100.0) / aMaxMarks)
                    : null;
            res.put("submissionId", studentSub.getId());
            res.put("status", studentSub.getStatus() != null ? studentSub.getStatus().name() : "PENDING");
            res.put("submissionText", studentSub.getSubmissionText() != null ? studentSub.getSubmissionText() : "");
            res.put("submissionUrl", studentSub.getSubmissionUrl() != null ? studentSub.getSubmissionUrl() : "");
            res.put("fileName", studentSub.getFileName() != null ? studentSub.getFileName() : "");
            res.put("fileDownloadUrl", studentSub.getFilePath() != null ? ("/api/common/assignments/submission/" + studentSub.getId() + "/file") : "");
            res.put("answersJson", studentSub.getAnswersJson() != null ? studentSub.getAnswersJson() : "");
            res.put("questionMarksJson", studentSub.getQuestionMarksJson() != null ? studentSub.getQuestionMarksJson() : "");
            res.put("questionRemarksJson", studentSub.getQuestionRemarksJson() != null ? studentSub.getQuestionRemarksJson() : "");
            res.put("questionReviews", buildQuestionReviews(qList, aMaxMarks, studentSub, canSeeCorrectAnswers));
            res.put("submittedAt", studentSub.getSubmittedAt() != null ? studentSub.getSubmittedAt().toString() : (studentSub.getSubmittedDate() != null ? studentSub.getSubmittedDate().toString() : ""));
            res.put("marksObtained", studentSub.getMarksObtained());
            res.put("percentage", pct);
            res.put("grade", studentSub.getGrade() != null ? studentSub.getGrade() : "");
            res.put("feedback", studentSub.getFeedback() != null ? studentSub.getFeedback() : "");
            res.put("gradedAt", studentSub.getGradedAt() != null ? studentSub.getGradedAt().toString() : "");
            res.put("gradedBy", studentSub.getGradedBy() != null ? studentSub.getGradedBy() : "");
        }
        return res;
    }

    @Transactional
    public Map<String, String> submitStudentAssignment(Long assignmentId,
                                                       String submissionText,
                                                       String submissionUrl,
                                                       MultipartFile file,
                                                       Map<String, String> allParams) {
        Long studentId = accessService.currentStudentId();
        syncStudentClassAssignments(studentId);
        AssignmentSubmission sub = submissionRepo.findByStudentIdAndAssignmentId(studentId, assignmentId);
        if (sub == null) {
            Assignment assignment = assignmentRepo.findByIdWithRelations(assignmentId)
                    .orElseThrow(() -> new NoSuchElementException("Assignment not found"));
            Student student = studentRepo.findByIdWithTeacher(studentId)
                    .orElseThrow(() -> new NoSuchElementException("Student not found"));
            boolean eligible = (assignment.getSchoolClass() != null && student.getSchoolClass() != null
                    && assignment.getSchoolClass().getId().equals(student.getSchoolClass().getId()))
                    || (assignment.getTeacher() != null && student.getTeacher() != null
                    && assignment.getTeacher().getId().equals(student.getTeacher().getId()));
            if (!eligible) {
                throw new AccessDeniedException("Assignment is not assigned to this student");
            }
            sub = new AssignmentSubmission();
            sub.setAssignment(assignment);
            sub.setStudent(student);
        }

        if (sub.getStatus() == SubmissionStatus.GRADED) {
            throw new AccessDeniedException("This assignment has already been graded and cannot be resubmitted.");
        }

        Map<String, String> answers = new LinkedHashMap<>();
        if (allParams != null) {
            allParams.forEach((k, v) -> {
                if (k != null && k.startsWith("q") && v != null && !v.isBlank()) {
                    answers.put(k, v);
                }
            });
        }

        if (file != null && !file.isEmpty()) {
            FileStorageService.StoredFile stored = fileStorageService.store(file, "assignments");
            if (sub.getFilePath() != null) {
                fileStorageService.deleteQuietly(sub.getFilePath());
            }
            sub.setFileName(stored.originalFileName());
            sub.setFilePath(stored.relativePath());
            sub.setFileContentType(stored.contentType());
            sub.setFileSize(stored.size());
        }

        if (submissionText != null && !submissionText.isBlank()) {
            sub.setSubmissionText(submissionText.trim());
        }
        if (submissionUrl != null && !submissionUrl.isBlank()) {
            sub.setSubmissionUrl(submissionUrl.trim());
        }
        if (!answers.isEmpty()) {
            try {
                sub.setAnswersJson(objectMapper.writeValueAsString(answers));
            } catch (Exception ignored) {}
        }

        boolean hasFile = sub.getFilePath() != null && !sub.getFilePath().isBlank();
        boolean hasText = sub.getSubmissionText() != null && !sub.getSubmissionText().isBlank();
        boolean hasUrl = sub.getSubmissionUrl() != null && !sub.getSubmissionUrl().isBlank();
        boolean hasAnswers = !answers.isEmpty() || (sub.getAnswersJson() != null && !sub.getAnswersJson().isBlank());
        if (!hasFile && !hasText && !hasUrl && !hasAnswers) {
            throw new IllegalArgumentException("Please upload a file, enter a text response, or provide a link before submitting");
        }

        LocalDateTime now = LocalDateTime.now();
        sub.setStatus(SubmissionStatus.SUBMITTED);
        sub.setSubmittedAt(now);
        sub.setSubmittedDate(now.toLocalDate());
        submissionRepo.save(sub);
        if (sub.getStudent() != null) {
            syncStudentCountersForStudents(Collections.singletonList(sub.getStudent()));
        }

        Map<String, String> out = new HashMap<>();
        out.put("message", "Submitted Successfully");
        out.put("status", "SUBMITTED");
        out.put("submittedAt", now.toString());
        if (sub.getFileName() != null) out.put("fileName", sub.getFileName());
        return out;
    }

    @Transactional(readOnly = true)
    public SubmissionFilePayload getSubmissionFile(Long submissionId) {
        AssignmentSubmission sub = submissionRepo.findById(submissionId)
                .orElseThrow(() -> new NoSuchElementException("Submission not found"));

        Role role = accessService.currentRole();
        if (role == Role.STUDENT) {
            Long currentStudentId = accessService.currentStudentId();
            if (sub.getStudent() == null || !sub.getStudent().getId().equals(currentStudentId)) {
                throw new AccessDeniedException("Students may download only their own submissions");
            }
        } else if (role == Role.TEACHER) {
            Long tid = accessService.currentTeacherId();
            Assignment a = sub.getAssignment();
            boolean ownsAssignment = a != null && a.getTeacher() != null && a.getTeacher().getId().equals(tid);
            boolean teachesClass = a != null && a.getSchoolClass() != null && a.getSchoolClass().getClassTeacher() != null
                    && a.getSchoolClass().getClassTeacher().getId().equals(tid);
            if (!ownsAssignment && !teachesClass) {
                throw new AccessDeniedException("Teacher is not authorized to access this submission file");
            }
        }

        if (sub.getFilePath() == null || sub.getFilePath().isBlank()) {
            throw new NoSuchElementException("No uploaded file attached to this submission");
        }
        Resource resource = fileStorageService.loadAsResource(sub.getFilePath());
        return new SubmissionFilePayload(
                resource,
                sub.getFileName() != null ? sub.getFileName() : "submission",
                sub.getFileContentType() != null ? sub.getFileContentType() : "application/octet-stream"
        );
    }

    public record SubmissionFilePayload(Resource resource, String fileName, String contentType) {}

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAdminMasterGradebook(Long schoolClassId, Long studentId, String status) {
        accessService.requireAdmin();
        List<AssignmentSubmission> all = submissionRepo.findAllWithRelations();
        List<Map<String, Object>> out = new ArrayList<>();

        for (AssignmentSubmission s : all) {
            Assignment a = s.getAssignment();
            Student st = s.getStudent();
            if (a == null || st == null) continue;
            if (schoolClassId != null && (a.getSchoolClass() == null || !a.getSchoolClass().getId().equals(schoolClassId))) continue;
            if (studentId != null && !st.getId().equals(studentId)) continue;
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)
                    && (s.getStatus() == null || !s.getStatus().name().equalsIgnoreCase(status))) continue;

            double maxMarksVal = a.getMaxMarks() != null ? a.getMaxMarks() : 100.0;
            Double obtainedVal = s.getMarksObtained();
            Double pctVal = (obtainedVal != null && maxMarksVal > 0) ? Math.round((obtainedVal * 1000.0) / maxMarksVal) / 10.0 : null;

            Map<String, Object> m = new HashMap<>();
            m.put("submissionId", s.getId());
            m.put("assignmentId", a.getId());
            m.put("assignmentTitle", a.getTitle());
            m.put("schoolClassId", a.getSchoolClass() != null ? a.getSchoolClass().getId() : null);
            m.put("className", a.getSchoolClass() != null ? a.getSchoolClass().getDisplayLabel() : (st.getClassSectionLabel() != null ? st.getClassSectionLabel() : "General"));
            m.put("classTeacherName", (a.getSchoolClass() != null && a.getSchoolClass().getClassTeacher() != null) ? a.getSchoolClass().getClassTeacher().getFullName() : "Not Assigned");
            m.put("subject", a.getSubject() != null ? a.getSubject() : "General");
            m.put("teacherName", a.getTeacher() != null ? a.getTeacher().getFullName() : "N/A");
            m.put("studentId", st.getId());
            m.put("studentUniqueId", st.getStudentId() != null ? st.getStudentId() : "");
            m.put("studentName", st.getFullName());
            m.put("maxMarks", maxMarksVal);
            m.put("percentage", pctVal);
            m.put("dueDate", a.getDueDate() != null ? a.getDueDate().toString() : "");
            m.put("status", s.getStatus() != null ? s.getStatus().name() : "PENDING");
            m.put("fileName", s.getFileName() != null ? s.getFileName() : "");
            m.put("submittedAt", s.getSubmittedAt() != null ? s.getSubmittedAt().toString() : (s.getSubmittedDate() != null ? s.getSubmittedDate().toString() : ""));
            m.put("marksObtained", s.getMarksObtained());
            m.put("grade", s.getGrade() != null ? s.getGrade() : "");
            m.put("feedback", s.getFeedback() != null ? s.getFeedback() : "");
            m.put("gradedAt", s.getGradedAt() != null ? s.getGradedAt().toString() : "");
            m.put("gradedBy", s.getGradedBy() != null ? s.getGradedBy() : "");
            out.add(m);
        }
        return out;
    }

    private List<Map<String, Object>> buildQuestionReviews(List<Question> questions,
                                                             double assignmentMaxMarks,
                                                             AssignmentSubmission sub,
                                                             boolean includeCorrectAnswer) {
        if (questions == null || questions.isEmpty()) return Collections.emptyList();
        Map<String, String> ansMap = parseStringMap(sub != null ? sub.getAnswersJson() : null);
        Map<String, Double> marksMap = parseDoubleMap(sub != null ? sub.getQuestionMarksJson() : null);
        Map<String, String> remarksMap = parseStringMap(sub != null ? sub.getQuestionRemarksJson() : null);

        List<Map<String, Object>> list = new ArrayList<>(questions.size());
        int idx = 1;
        for (Question q : questions) {
            String key = q.getId() != null ? ("q" + q.getId()) : ("idx" + idx);
            String studentAns = ansMap.getOrDefault(key, "");
            double qMax = resolveQuestionMaxMark(q, questions, assignmentMaxMarks);
            Double awarded = marksMap.get(key);
            String comment = remarksMap.getOrDefault(key, "");

            Boolean autoMatch = null;
            if ("MCQ".equalsIgnoreCase(q.getType()) && q.getCorrectAnswer() != null && !q.getCorrectAnswer().isBlank()) {
                autoMatch = isMcqAnswerMatch(q, studentAns);
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("questionId", q.getId());
            item.put("order", idx++);
            item.put("question", q.getQuestion() != null ? q.getQuestion() : "");
            item.put("type", q.getType() != null ? q.getType() : "MCQ");
            item.put("optionA", q.getOptionA());
            item.put("optionB", q.getOptionB());
            item.put("optionC", q.getOptionC());
            item.put("optionD", q.getOptionD());
            item.put("studentAnswer", studentAns);
            item.put("studentAnswerLabel", resolveStudentAnswerLabel(q, studentAns));
            if (includeCorrectAnswer) {
                item.put("correctAnswer", q.getCorrectAnswer() != null ? q.getCorrectAnswer() : "");
                item.put("correctAnswerLabel", resolveStudentAnswerLabel(q, q.getCorrectAnswer()));
                item.put("autoMatch", autoMatch);
            }
            item.put("maxMarks", qMax);
            item.put("awardedMarks", awarded);
            item.put("comment", comment);
            list.add(item);
        }
        return list;
    }

    private double resolveQuestionMaxMark(Question q, List<Question> allQuestions, double assignmentMaxMarks) {
        if (q != null && q.getMaxMarks() != null && q.getMaxMarks() >= 0) {
            return round2(q.getMaxMarks());
        }
        if (allQuestions != null && !allQuestions.isEmpty() && assignmentMaxMarks > 0) {
            return round2(assignmentMaxMarks / allQuestions.size());
        }
        return 10.0;
    }

    private boolean isMcqAnswerMatch(Question q, String studentAnswer) {
        if (studentAnswer == null || studentAnswer.isBlank() || q.getCorrectAnswer() == null) return false;
        String sa = studentAnswer.trim();
        String ca = q.getCorrectAnswer().trim();
        if (sa.equalsIgnoreCase(ca)) return true;
        String chosenText = switch (sa.toUpperCase()) {
            case "A" -> q.getOptionA();
            case "B" -> q.getOptionB();
            case "C" -> q.getOptionC();
            case "D" -> q.getOptionD();
            default -> null;
        };
        return chosenText != null && chosenText.trim().equalsIgnoreCase(ca);
    }

    private String resolveStudentAnswerLabel(Question q, String answer) {
        if (answer == null || answer.isBlank()) return "";
        String trimmed = answer.trim();
        if (q != null && "MCQ".equalsIgnoreCase(q.getType())) {
            String optText = switch (trimmed.toUpperCase()) {
                case "A" -> q.getOptionA();
                case "B" -> q.getOptionB();
                case "C" -> q.getOptionC();
                case "D" -> q.getOptionD();
                default -> null;
            };
            if (optText != null && !optText.isBlank()) {
                return trimmed.toUpperCase() + ". " + optText;
            }
        }
        return trimmed;
    }

    private Map<String, String> parseStringMap(String json) {
        if (json == null || json.isBlank()) return Collections.emptyMap();
        try {
            Map<String, Object> raw = objectMapper.readValue(json, new TypeReference<>() {});
            Map<String, String> out = new LinkedHashMap<>();
            if (raw != null) {
                raw.forEach((k, v) -> {
                    String nk = normalizeQuestionKey(k);
                    if (nk != null && v != null) out.put(nk, v.toString());
                });
            }
            return out;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private Map<String, Double> parseDoubleMap(String json) {
        if (json == null || json.isBlank()) return Collections.emptyMap();
        try {
            Map<String, Object> raw = objectMapper.readValue(json, new TypeReference<>() {});
            Map<String, Double> out = new LinkedHashMap<>();
            if (raw != null) {
                raw.forEach((k, v) -> {
                    String nk = normalizeQuestionKey(k);
                    if (nk != null && v != null && !v.toString().isBlank()) {
                        try {
                            out.put(nk, round2(Double.parseDouble(v.toString().trim())));
                        } catch (NumberFormatException ignored) {}
                    }
                });
            }
            return out;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private String normalizeQuestionKey(String key) {
        if (key == null || key.isBlank()) return null;
        String t = key.trim();
        if (t.startsWith("q") || t.startsWith("Q")) {
            return "q" + t.substring(1).trim();
        }
        return "q" + t;
    }

    private Map<String, Long> zeroSummaryMap() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("awaiting", 0L);
        m.put("graded", 0L);
        m.put("submitted", 0L);
        m.put("pending", 0L);
        m.put("total", 0L);
        return m;
    }

    private long toLong(Object val) {
        return (val instanceof Number n) ? n.longValue() : 0L;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private String computeGrade(double marks, double maxMarks) {
        double pct = maxMarks > 0 ? (marks * 100.0 / maxMarks) : 0;
        if (pct >= 90) return "A+";
        if (pct >= 80) return "A";
        if (pct >= 70) return "B+";
        if (pct >= 60) return "B";
        if (pct >= 50) return "C";
        if (pct >= 40) return "D";
        return "F";
    }
}
