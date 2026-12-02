package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;

@Entity
@Table(name = "expenses")
@Data
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Student student;

    private String category; // Tuition, Books, Hostel
    private Double amount;
    private LocalDate expenseDate;

    @ManyToOne

    private Teacher teacher;
}
