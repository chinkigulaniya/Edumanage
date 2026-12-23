package com.example.College_Management.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "assignment_submissions",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"assignment_id", "student_id"})
        }
)
@Data
public class AssignmentSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    @ManyToOne
    @JoinColumn(name = "student_id")
    private Student student;

    private LocalDate submittedDate;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "submission_text", columnDefinition = "TEXT")
    private String submissionText;

    @Column(name = "submission_url", length = 2000)
    private String submissionUrl;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "file_path", length = 500)
    private String filePath;

    @Column(name = "file_content_type", length = 150)
    private String fileContentType;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "answers_json", columnDefinition = "TEXT")
    private String answersJson;

    @Column(name = "question_marks_json", columnDefinition = "TEXT")
    private String questionMarksJson;

    @Column(name = "question_remarks_json", columnDefinition = "TEXT")
    private String questionRemarksJson;

    @Column(name = "marks_obtained")
    private Double marksObtained;

    @Column(name = "grade", length = 16)
    private String grade;

    @Column(name = "feedback", columnDefinition = "TEXT")
    private String feedback;

    @Column(name = "graded_at")
    private LocalDateTime gradedAt;

    @Column(name = "graded_by", length = 64)
    private String gradedBy;

    @Enumerated(EnumType.STRING)
    private SubmissionStatus status = SubmissionStatus.PENDING;
}