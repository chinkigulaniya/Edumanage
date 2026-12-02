package com.example.College_Management.controller;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import com.example.College_Management.service.CurrentUserAccessService;

import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.util.*;

@Controller
@RequestMapping("/teacher")
public class AssignmentController {

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private AssignmentSubmissionRepository submissionRepo;

    @Autowired
    private StudentRepository studentRepo;

    @Autowired
    private TeacherRepository teacherRepo;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    // ==============================
    // ✅ 1. OPEN PAGE
    // ==============================
    @GetMapping("/{tid}/assignment-assistant")
    public String openAssistant(@PathVariable Long tid, Model model) {
        currentUserAccessService.requireTeacherAccess(tid);
        model.addAttribute("teacherId", tid);
        return "admin/teacher-assignment-assistant";
    }

    // ==============================
    // ✅ 2. SAVE ASSIGNMENT (FIXED)
    @PostMapping("/{teacherId}/assignments/save")
    @ResponseBody
    public Map<String, String> saveAssignment(
            @PathVariable Long teacherId,
            @RequestParam Map<String, String> params
    ) {
        currentUserAccessService.requireTeacherAccess(teacherId);
        System.out.println("🔥 RAW PARAMS: " + params);

        String id = params.get("assignmentId");
        Assignment assignment;

        if (id != null && !id.isEmpty()) {
            assignment = assignmentRepo.findById(Long.parseLong(id))
                    .orElseThrow(() -> new RuntimeException("Assignment not found"));
            currentUserAccessService.requireTeacherAccess(teacherId);

            // 1. Sirf clear karo, reference mat todo
            assignment.getQuestions().clear();
        } else {
            assignment = new Assignment();
        }

        assignment.setTitle(params.get("title"));
        assignment.setSubject(params.get("subject"));

        if (params.get("issueDate") != null && !params.get("issueDate").isEmpty()) {
            assignment.setIssueDate(LocalDate.parse(params.get("issueDate")));
        }
        if (params.get("dueDate") != null && !params.get("dueDate").isEmpty()) {
            assignment.setDueDate(LocalDate.parse(params.get("dueDate")));
        }

        // 2. Naye questions ko ek temporary list mein jama karo
        List<Question> tempQuestions = new ArrayList<>();
        int i = 0;
        while (true) {
            String qText = params.get("questions[" + i + "].question");
            if (qText == null) break;

            if (qText.trim().isEmpty()) { i++; continue; }

            Question q = new Question();
            q.setQuestion(qText.trim());
            q.setType(params.get("questions[" + i + "].type") != null ? params.get("questions[" + i + "].type") : "MCQ");

            if ("MCQ".equals(q.getType())) {
                q.setOptionA(params.get("questions[" + i + "].optionA"));
                q.setOptionB(params.get("questions[" + i + "].optionB"));
                q.setOptionC(params.get("questions[" + i + "].optionC"));
                q.setOptionD(params.get("questions[" + i + "].optionD"));
            }
            q.setCorrectAnswer(params.get("questions[" + i + "].correctAnswer"));

            // Link with assignment
            q.setAssignment(assignment);
            tempQuestions.add(q);
            i++;
        }

        // 3. 🔥 ASLI FIX: setQuestions() ki jagah addAll() use karo
        // Isse purana proxy reference bana rahta hai aur Hibernate khush rahta hai
        assignment.getQuestions().addAll(tempQuestions);

        Teacher teacher = teacherRepo.findById(teacherId).orElseThrow();
        assignment.setTeacher(teacher);

        assignmentRepo.save(assignment);

        // Submissions logic (Only for new assignments)
        if (id == null || id.isEmpty()) {
            List<Student> students = studentRepo.findByTeacherId(teacherId);
            List<AssignmentSubmission> submissionList = new ArrayList<>();
            for (Student s : students) {
                AssignmentSubmission sub = new AssignmentSubmission();
                sub.setAssignment(assignment);
                sub.setStudent(s);
                sub.setStatus(SubmissionStatus.PENDING);
                submissionList.add(sub);
            }
            submissionRepo.saveAll(submissionList);
        }

        return Map.of("message", "SAVED");
    }
    // ==============================
    // ✅ 3. GET LIST
    // ==============================
    @GetMapping("/{teacherId}/assignments")
    @ResponseBody
    public List<Map<String, Object>> getAssignments(@PathVariable Long teacherId) {
        currentUserAccessService.requireTeacherAccess(teacherId);

        List<Assignment> list = assignmentRepo.findByTeacher_Id(teacherId);
        List<Map<String, Object>> response = new ArrayList<>();

        for (Assignment a : list) {

            List<AssignmentSubmission> subs =
                    submissionRepo.findByAssignmentId(a.getId());

            long submitted = subs.stream()
                    .filter(s -> s.getStatus() == SubmissionStatus.SUBMITTED)
                    .count();

            Map<String, Object> map = new HashMap<>();

            map.put("id", a.getId());
            map.put("title", a.getTitle());
            map.put("subject", a.getSubject() != null ? a.getSubject() : "N/A");
            map.put("issueDate", a.getIssueDate());
            map.put("dueDate", a.getDueDate());
            map.put("submitted", submitted);
            map.put("total", subs.size());

            response.add(map);
        }

        return response;
    }
    // ==============================
    // ✅ 4. DETAILS (VIEW)
    // ==============================
    @GetMapping("/assignment/details/{id}")
    @ResponseBody
    public Map<String, Object> getDetails(@PathVariable Long id) {

        Assignment assignment = assignmentRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Assignment not found"));
        currentUserAccessService.requireTeacherAccess(assignment.getTeacher().getId());

        List<AssignmentSubmission> submissions =
                submissionRepo.findByAssignmentId(id);

        List<Map<String, Object>> submitted = new ArrayList<>();
        List<String> pending = new ArrayList<>();

        for (AssignmentSubmission s : submissions) {

            String name = (s.getStudent() != null && s.getStudent().getFirstName() != null)
                    ? s.getStudent().getFirstName()
                    : "Unknown";

            if (s.getStatus() == SubmissionStatus.SUBMITTED) {

                boolean late = false;
                if (s.getSubmittedDate() != null && assignment.getDueDate() != null) {
                    late = s.getSubmittedDate().isAfter(assignment.getDueDate());
                }

                Map<String, Object> subMap = new HashMap<>();
                subMap.put("name", name);
                subMap.put("late", late);

                submitted.add(subMap);

            } else {
                pending.add(name);
            }
        }

        List<Map<String, Object>> questions = new ArrayList<>();

        if (assignment.getQuestions() != null) {
            for (Question q : assignment.getQuestions()) {

                Map<String, Object> qMap = new HashMap<>();

                qMap.put("id", q.getId());
                qMap.put("question", q.getQuestion() != null ? q.getQuestion() : "");
                qMap.put("type", q.getType());
                qMap.put("optionA", q.getOptionA());
                qMap.put("optionB", q.getOptionB());
                qMap.put("optionC", q.getOptionC());
                qMap.put("optionD", q.getOptionD());
                qMap.put("correctAnswer", q.getCorrectAnswer());

                questions.add(qMap);
            }
        }

        Map<String, Object> response = new HashMap<>();

        response.put("id", assignment.getId());
        response.put("title", assignment.getTitle());
        response.put("subject", assignment.getSubject() != null
                ? assignment.getSubject()
                : "N/A");
        response.put("issueDate", assignment.getIssueDate());
        response.put("dueDate", assignment.getDueDate());
        response.put("questions", questions);
        response.put("submitted", submitted);
        response.put("pending", pending);

        return response;
    }
    // ==============================
    // ✅ 5. DELETE
    // ==============================
    // AssignmentController.java mein

    @DeleteMapping("/{teacherId}/assignments/delete/{id}")
    @ResponseBody
    @Transactional // 🔥 Ye zaroori hai taaki database clean rahe
    public Map<String, String> deleteAssignment(@PathVariable Long teacherId, @PathVariable Long id) { // Return type String kar do
        try {
            // 1. Check karo assignment exist karta hai
            Assignment assignment = assignmentRepo.findById(id)
                    .orElseThrow(() -> new RuntimeException("Assignment nahi mila!"));
            currentUserAccessService.requireTeacherAccess(teacherId);

            // 2. Pehle submissions delete karo (ForeignKey Error se bachne ke liye)
            List<AssignmentSubmission> subs = submissionRepo.findByAssignmentId(id);
            if (!subs.isEmpty()) {
                submissionRepo.deleteAll(subs);
            }

            // 3. Ab assignment delete karo
            assignmentRepo.delete(assignment);

            return Map.of("status", "success");

        } catch (Exception e) {
            e.printStackTrace();
            return Map.of(
                    "status", "error",
                    "message", "Delete fail: " + e.getMessage()
            );
        }
    }
          //STUDEEENTTTTTTTTTTTTTTTTTT HANDLEEEEEEEEEEEE
}
