package com.example.College_Management.entity;

import jakarta.persistence.*;

@Entity
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String question;

    // MCQ / ONE_WORD / LONG
    private String type;

    // MCQ options
    private String optionA;
    private String optionB;
    private String optionC;
    private String optionD;

    // correct answer (sab ke liye use hoga)
    private String correctAnswer;

    @Column(name = "max_marks")
    private Double maxMarks;

    @ManyToOne
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    // ===== GETTERS =====

    // ===== GETTERS =====
    public Long getId() { return id; }
    public String getQuestion() { return question; }
    public String getType() { return type; }
    public String getOptionA() { return optionA; }
    public String getOptionB() { return optionB; }
    public String getOptionC() { return optionC; }
    public String getOptionD() { return optionD; }
    public String getCorrectAnswer() { return correctAnswer; }
    public Double getMaxMarks() { return maxMarks; }
    public Assignment getAssignment() { return assignment; }
    // ===== SETTERS =====

    public void setQuestion(String question) { this.question = question; }
    public void setType(String type) { this.type = type; }
    public void setOptionA(String optionA) { this.optionA = optionA; }
    public void setOptionB(String optionB) { this.optionB = optionB; }
    public void setOptionC(String optionC) { this.optionC = optionC; }
    public void setOptionD(String optionD) { this.optionD = optionD; }
    public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }
    public void setMaxMarks(Double maxMarks) { this.maxMarks = maxMarks; }
    public void setAssignment(Assignment assignment) { this.assignment = assignment; }
}