package com.example.College_Management.service;

import com.example.College_Management.entity.CertificateType;
import com.example.College_Management.entity.Student;
import com.example.College_Management.entity.StudentCertificate;
import com.example.College_Management.repository.StudentCertificateRepository;
import com.example.College_Management.repository.StudentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Year;
import java.util.*;

/**
 * Generates, snapshots, lists, and deletes official Student Transfer Certificates (TC)
 * and Character Certificates (CC).
 */
@Service
public class CertificateService {

    public static final String DEFAULT_SCHOOL_NAME = "EduManage Senior Secondary Academy";
    public static final String DEFAULT_SCHOOL_AFFILIATION = "Affiliated to Board of Secondary & Higher Education · Code: EDU-2026";
    public static final String DEFAULT_SCHOOL_ADDRESS = "Main Academic Campus, Vidya Vihar";

    private final StudentCertificateRepository certRepo;
    private final StudentRepository studentRepo;

    @Autowired
    public CertificateService(StudentCertificateRepository certRepo,
                              StudentRepository studentRepo) {
        this.certRepo = certRepo;
        this.studentRepo = studentRepo;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCertificateDtos(Long studentId) {
        List<StudentCertificate> rows = studentId != null
                ? certRepo.findByStudent_IdOrderByCreatedAtDesc(studentId)
                : certRepo.findAllByOrderByCreatedAtDesc();
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows != null) {
            for (StudentCertificate c : rows) {
                result.add(toDto(c));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStudentPrefillOptions() {
        List<Student> students = studentRepo.findAllWithTeacher();
        List<Map<String, Object>> out = new ArrayList<>();
        if (students == null) return out;
        for (Student s : students) {
            out.add(toStudentPrefillDto(s));
        }
        return out;
    }

    @Transactional
    public Map<String, Object> issueCertificate(Map<String, Object> req, String issuedBy) {
        if (req == null || req.get("studentId") == null) {
            throw new IllegalArgumentException("Please select a student before issuing a certificate.");
        }
        Long studentId = parseLong(req.get("studentId"));
        if (studentId == null) {
            throw new IllegalArgumentException("Invalid student identifier.");
        }
        Student student = studentRepo.findByIdWithTeacher(studentId)
                .orElseThrow(() -> new NoSuchElementException("Student not found with ID: " + studentId));

        CertificateType type = parseType(str(req.get("certificateType")));
        String certNumber = generateUniqueNumber(type);

        StudentCertificate cert = new StudentCertificate();
        cert.setCertificateNumber(certNumber);
        cert.setCertificateType(type);
        cert.setStudent(student);
        cert.setStudentCode(nonBlank(student.getStudentId(), "STU-" + student.getId()));
        cert.setStudentName(nonBlank(student.getFullName(), "Student"));
        cert.setFatherName(nonBlank(str(req.get("fatherName")), nonBlank(student.getFatherName(), "Not Recorded")));
        cert.setMotherName(nonBlank(str(req.get("motherName")), nonBlank(student.getMotherName(), "Not Recorded")));
        cert.setGender(nonBlank(student.getGender(), "—"));
        cert.setDateOfBirth(student.getDateOfBirth());
        cert.setClassSection(nonBlank(str(req.get("classSection")), nonBlank(student.getClassSectionLabel(), "Unassigned")));
        cert.setAdmissionDate(parseDate(req.get("admissionDate"), student.getAdmissionDate()));
        cert.setLeavingDate(parseDate(req.get("leavingDate"), LocalDate.now()));
        cert.setIssueDate(parseDate(req.get("issueDate"), LocalDate.now()));

        cert.setSchoolName(nonBlank(str(req.get("schoolName")), DEFAULT_SCHOOL_NAME));
        cert.setSchoolAffiliation(nonBlank(str(req.get("schoolAffiliation")), DEFAULT_SCHOOL_AFFILIATION));
        cert.setSchoolAddress(nonBlank(str(req.get("schoolAddress")), DEFAULT_SCHOOL_ADDRESS));
        cert.setSchoolLogoUrl(str(req.get("schoolLogoUrl")));
        cert.setConduct(nonBlank(str(req.get("conduct")), "Good / Exemplary"));
        cert.setReasonForLeaving(nonBlank(str(req.get("reasonForLeaving")),
                type == CertificateType.TRANSFER_CERTIFICATE ? "Completed Academic Session / Parent Request" : "Good Moral Character Verification"));
        cert.setPromotedTo(nonBlank(str(req.get("promotedTo")), "Eligible for Higher Class / Next Academic Term"));

        String defaultAttendance = formatAttendanceSummary(student.getAttendancePercentage());
        cert.setAttendanceSummary(nonBlank(str(req.get("attendanceSummary")), defaultAttendance));
        cert.setRemarks(str(req.get("remarks")));
        cert.setIssuedBy(nonBlank(issuedBy, "Principal / Administrator"));

        StudentCertificate saved = certRepo.save(cert);
        return toDto(saved);
    }

    @Transactional
    public void deleteCertificate(Long id) {
        if (!certRepo.existsById(id)) {
            throw new NoSuchElementException("Certificate not found with ID: " + id);
        }
        certRepo.deleteById(id);
    }

    public String generateUniqueNumber(CertificateType type) {
        String prefix = type == CertificateType.CHARACTER_CERTIFICATE ? "CC" : "TC";
        int year = Year.now().getValue();
        long seq = certRepo.countByCertificateType(type) + 1;
        String candidate = formatSerial(prefix, year, seq);
        while (certRepo.existsByCertificateNumber(candidate)) {
            seq++;
            candidate = formatSerial(prefix, year, seq);
        }
        return candidate;
    }

    private String formatSerial(String prefix, int year, long seq) {
        return String.format(Locale.US, "%s-%d-%04d", prefix, year, seq);
    }

    public Map<String, Object> toStudentPrefillDto(Student s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("studentId", nonBlank(s.getStudentId(), "STU-" + s.getId()));
        m.put("fullName", nonBlank(s.getFullName(), "Student"));
        m.put("fatherName", nonBlank(s.getFatherName(), ""));
        m.put("motherName", nonBlank(s.getMotherName(), ""));
        m.put("gender", nonBlank(s.getGender(), ""));
        m.put("dateOfBirth", s.getDateOfBirth() != null ? s.getDateOfBirth().toString() : "");
        m.put("classSection", nonBlank(s.getClassSectionLabel(), ""));
        m.put("admissionDate", s.getAdmissionDate() != null ? s.getAdmissionDate().toString() : "");
        m.put("attendanceSummary", formatAttendanceSummary(s.getAttendancePercentage()));
        m.put("performanceGrade", nonBlank(s.getPerformanceGrade(), ""));
        m.put("status", s.getStatus() != null ? s.getStatus().name() : "ACTIVE");
        return m;
    }

    public Map<String, Object> toDto(StudentCertificate c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("certificateNumber", c.getCertificateNumber());
        m.put("certificateType", c.getCertificateType() != null ? c.getCertificateType().name() : "TRANSFER_CERTIFICATE");
        m.put("certificateTypeLabel", c.getCertificateType() != null ? c.getCertificateType().getLabel() : "Transfer Certificate (TC)");
        m.put("studentId", c.getStudent() != null ? c.getStudent().getId() : null);
        m.put("studentCode", c.getStudentCode());
        m.put("studentName", c.getStudentName());
        m.put("fatherName", c.getFatherName());
        m.put("motherName", c.getMotherName());
        m.put("gender", c.getGender());
        m.put("dateOfBirth", c.getDateOfBirth() != null ? c.getDateOfBirth().toString() : "");
        m.put("classSection", c.getClassSection());
        m.put("admissionDate", c.getAdmissionDate() != null ? c.getAdmissionDate().toString() : "");
        m.put("leavingDate", c.getLeavingDate() != null ? c.getLeavingDate().toString() : "");
        m.put("issueDate", c.getIssueDate() != null ? c.getIssueDate().toString() : "");
        m.put("schoolName", c.getSchoolName());
        m.put("schoolAffiliation", c.getSchoolAffiliation());
        m.put("schoolAddress", c.getSchoolAddress());
        m.put("schoolLogoUrl", c.getSchoolLogoUrl() != null ? c.getSchoolLogoUrl() : "");
        m.put("reasonForLeaving", c.getReasonForLeaving());
        m.put("conduct", c.getConduct());
        m.put("promotedTo", c.getPromotedTo());
        m.put("attendanceSummary", c.getAttendanceSummary());
        m.put("remarks", c.getRemarks() != null ? c.getRemarks() : "");
        m.put("issuedBy", c.getIssuedBy());
        m.put("createdAt", c.getCreatedAt() != null ? c.getCreatedAt().toString() : "");
        return m;
    }

    private static CertificateType parseType(String raw) {
        if (raw != null && raw.trim().equalsIgnoreCase("CHARACTER_CERTIFICATE")) {
            return CertificateType.CHARACTER_CERTIFICATE;
        }
        return CertificateType.TRANSFER_CERTIFICATE;
    }

    private static LocalDate parseDate(Object raw, LocalDate fallback) {
        String s = str(raw);
        if (s.isEmpty()) return fallback;
        try {
            return LocalDate.parse(s);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static Long parseLong(Object raw) {
        try {
            return raw == null ? null : Long.parseLong(raw.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String str(Object raw) {
        return raw == null ? "" : raw.toString().trim();
    }

    private static String formatAttendanceSummary(Integer pct) {
        return pct != null ? (pct + "% Overall Attendance") : "Satisfactory Attendance Record";
    }

    private static String nonBlank(String val, String fallback) {
        return (val != null && !val.trim().isEmpty()) ? val.trim() : fallback;
    }
}
