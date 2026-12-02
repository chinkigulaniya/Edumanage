package com.example.College_Management.service;

import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.repository.TeacherRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class IdGeneratorService {

    @Autowired
    private StudentRepository studentRepo;

    @Autowired
    private TeacherRepository teacherRepo;

    public String generateStudentId() {
        Long maxId = studentRepo.findMaxId();
        long next = (maxId == null) ? 1 : maxId + 1;
        return "STU" + String.format("%03d", next);
    }

    public String generateTeacherId() {
        Long maxId = teacherRepo.findMaxId();
        long next = (maxId == null) ? 1 : maxId + 1;
        return "TEAC" + String.format("%03d", next);
    }
}
