package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "assignments")
@Data
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    @Column(length = 1000)
    private String description;   // 🔥 NEW

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate issueDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate dueDate;

   private String subject;

    @OneToMany(mappedBy = "assignment", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Question> questions = new ArrayList<>();



    @ManyToOne
    @JoinColumn(name = "teacher_id")
    private Teacher teacher;




    public void setQuestions(List<Question> questions) {
        this.questions = questions;

        if (questions != null) {
            for (Question q : questions) {
                q.setAssignment(this); // 🔥 MOST IMPORTANT LINE
            }
        }
    }
}