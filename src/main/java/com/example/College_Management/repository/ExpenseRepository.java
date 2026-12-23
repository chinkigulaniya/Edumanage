package com.example.College_Management.repository;

import com.example.College_Management.entity.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, Long>{
   List<Expense>findByTeacherId(Long teacherId);

   void deleteByStudent_Id(Long studentId);

    @Query("""
        SELECT e.category, SUM(e.amount)
        FROM Expense e
        WHERE e.student.id = :studentId
        GROUP BY e.category
    """)
    List<Object[]> expenseSummary(Long studentId);

    @Query("""
        SELECT  COALESCE(SUM(e.amount),0)
        FROM Expense e
        WHERE e.student.id = :studentId
    """)
    Double sumAmountByStudent_Id(Long studentId);
}