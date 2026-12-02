package com.example.College_Management.controller;

import com.example.College_Management.entity.Expense;
import com.example.College_Management.entity.Teacher;
import com.example.College_Management.repository.ExpenseRepository;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/teacher/expense")
public class ExpenseController {

    @Autowired
    private ExpenseRepository repo;

    @Autowired
    private StudentRepository studentRepo;

    @Autowired
    private CurrentUserAccessService currentUserAccessService;

    @PostMapping("/add/{teacherId}")
    public String addExpense(@PathVariable Long teacherId, Expense expense){
        currentUserAccessService.requireTeacherAccess(teacherId);
        if (expense.getStudent() == null || expense.getStudent().getId() == null) {
            throw new org.springframework.security.access.AccessDeniedException("A student is required for an expense");
        }
        currentUserAccessService.requireStudentBelongsToTeacher(
                studentRepo.findById(expense.getStudent().getId()).orElseThrow(), teacherId);
        Teacher t = new Teacher();
        t.setId(teacherId);
        expense.setTeacher(t);
        repo.save(expense);
        return "redirect:/teacher/dashboard/" + teacherId;
    }
}
