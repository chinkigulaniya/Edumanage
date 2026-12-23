package com.example.College_Management.service;

import com.example.College_Management.entity.SubmissionStatus;
import com.example.College_Management.repository.*;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class StudentDashboardService {

    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final ExpenseRepository expenseRepository;
    private final GradeRepository gradeRepository;

    public StudentDashboardService(
            AssignmentSubmissionRepository assignmentSubmissionRepository,
            ExpenseRepository expenseRepository,
            GradeRepository gradeRepository) {
        this.assignmentSubmissionRepository = assignmentSubmissionRepository;
        this.expenseRepository = expenseRepository;
        this.gradeRepository = gradeRepository;
    }

    public Map<String, Object> getStudentDashboardSummary(Long studentId) {
        Map<String, Object> map = new HashMap<>();

        long totalAssignments = assignmentSubmissionRepository.countByStudentId(studentId);
        long submittedAssignments = assignmentSubmissionRepository.countByStudentIdAndStatusIn(
                studentId, List.of(SubmissionStatus.SUBMITTED, SubmissionStatus.GRADED));
        Double totalExpense = expenseRepository.sumAmountByStudent_Id(studentId);
        Double avgGrade = null;
        try {
            avgGrade = gradeRepository.findAverageGradeByStudent_Id(studentId);
        } catch (Exception ignored) {}

        map.put("totalAssignments", totalAssignments);
        map.put("submittedAssignments", submittedAssignments);
        map.put("pendingAssignments", Math.max(0, totalAssignments - submittedAssignments));
        map.put("totalExpense", totalExpense);
        map.put("averageGrade", avgGrade);

        return map;
    }
}