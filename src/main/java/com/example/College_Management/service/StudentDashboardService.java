package com.example.College_Management.service;

import com.example.College_Management.entity.AttendanceStatus;
import com.example.College_Management.entity.SubmissionStatus;
import com.example.College_Management.repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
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


        long totalAssignments =
                assignmentSubmissionRepository.countByStudentId(studentId);

        long submittedAssignments =
                assignmentSubmissionRepository.countByStudentIdAndStatus(
                        studentId, SubmissionStatus.SUBMITTED);

        Double totalExpense =
                expenseRepository.sumAmountByStudent_Id(studentId);

        Double avgGrade =
                gradeRepository.findAverageGradeByStudent_Id(studentId);


        map.put("totalAssignments", totalAssignments);
        map.put("submittedAssignments", submittedAssignments);
        map.put("pendingAssignments",
                totalAssignments - submittedAssignments);
        map.put("totalExpense", totalExpense);
        map.put("averageGrade", avgGrade);

        return map;
    }
}