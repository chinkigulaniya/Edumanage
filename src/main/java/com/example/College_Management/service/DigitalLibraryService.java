package com.example.College_Management.service;

import com.example.College_Management.entity.LibraryResource;
import com.example.College_Management.entity.Role;
import com.example.College_Management.entity.Student;
import com.example.College_Management.repository.LibraryResourceRepository;
import com.example.College_Management.repository.StudentRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;

@Service
public class DigitalLibraryService {

    private final LibraryResourceRepository libraryRepo;
    private final StudentRepository studentRepo;
    private final FileStorageService fileStorageService;
    private final CurrentUserAccessService accessService;

    public DigitalLibraryService(LibraryResourceRepository libraryRepo,
                                 StudentRepository studentRepo,
                                 FileStorageService fileStorageService,
                                 CurrentUserAccessService accessService) {
        this.libraryRepo = libraryRepo;
        this.studentRepo = studentRepo;
        this.fileStorageService = fileStorageService;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listResourcesForCurrentUser(String classFilter, String subjectFilter) {
        Role role = accessService.currentRole();
        List<LibraryResource> resources;
        if (role == Role.STUDENT) {
            Long sid = accessService.currentStudentId();
            Student student = studentRepo.findById(sid)
                    .orElseThrow(() -> new NoSuchElementException("Student not found"));
            resources = libraryRepo.findVisibleForStudent(student.getClassName(), student.getSection());
        } else {
            resources = libraryRepo.findAllByOrderByUploadDateDescIdDesc();
        }

        boolean canManage = (role == Role.ADMIN || role == Role.TEACHER);
        List<Map<String, Object>> out = new ArrayList<>();
        for (LibraryResource r : resources) {
            if (role != Role.STUDENT && classFilter != null && !classFilter.isBlank()
                    && !"FILTER_ALL".equalsIgnoreCase(classFilter)
                    && !r.getClassName().equalsIgnoreCase(classFilter.trim())) {
                continue;
            }
            if (subjectFilter != null && !subjectFilter.isBlank()
                    && !"ALL".equalsIgnoreCase(subjectFilter)
                    && !r.getSubject().equalsIgnoreCase(subjectFilter.trim())) {
                continue;
            }
            out.add(toResourceMap(r, canManage));
        }
        return out;
    }

    @Transactional
    public Map<String, Object> saveResource(Long id,
                                            String title,
                                            String subject,
                                            String className,
                                            String section,
                                            String description,
                                            MultipartFile pdfFile) {
        Role role = accessService.currentRole();
        if (role != Role.ADMIN && role != Role.TEACHER) {
            throw new AccessDeniedException("Only Admin and Teachers can upload or edit library PDFs");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Book / note title is required");
        }
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("Subject is required");
        }

        LibraryResource resource;
        boolean isNew = (id == null);
        if (!isNew) {
            resource = libraryRepo.findById(id)
                    .orElseThrow(() -> new NoSuchElementException("Library resource not found"));
        } else {
            if (pdfFile == null || pdfFile.isEmpty()) {
                throw new IllegalArgumentException("Please attach a PDF file");
            }
            resource = new LibraryResource();
            resource.setUploadDate(LocalDate.now());
            resource.setUploadedBy(safeDisplayName());
            resource.setUploadedByUserId(safeUserId());
            resource.setUploadedByRole(role.name());
        }

        resource.setTitle(title.trim());
        resource.setSubject(subject.trim());
        resource.setClassName((className == null || className.isBlank()) ? "ALL" : className.trim());
        resource.setSection((section == null || section.isBlank()) ? "ALL" : section.trim().toUpperCase());
        resource.setDescription(description != null ? description.trim() : "");

        if (pdfFile != null && !pdfFile.isEmpty()) {
            validatePdf(pdfFile);
            if (!isNew && resource.getFilePath() != null) {
                fileStorageService.deleteQuietly(resource.getFilePath());
            }
            FileStorageService.StoredFile stored = fileStorageService.store(pdfFile, "library");
            resource.setFileName(stored.originalFileName());
            resource.setFilePath(stored.relativePath());
            resource.setFileSize(stored.size());
            resource.setContentType("application/pdf");
        }

        LibraryResource saved = libraryRepo.save(resource);
        return toResourceMap(saved, true);
    }

    @Transactional
    public void deleteResource(Long id) {
        Role role = accessService.currentRole();
        if (role != Role.ADMIN && role != Role.TEACHER) {
            throw new AccessDeniedException("Only Admin and Teachers can delete library resources");
        }
        LibraryResource res = libraryRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Library resource not found"));
        if (res.getFilePath() != null) {
            fileStorageService.deleteQuietly(res.getFilePath());
        }
        libraryRepo.delete(res);
    }

    @Transactional(readOnly = true)
    public LibraryResource getAccessibleResource(Long id) {
        LibraryResource res = libraryRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Library resource not found"));
        Role role = accessService.currentRole();
        if (role == Role.STUDENT) {
            Long sid = accessService.currentStudentId();
            Student student = studentRepo.findById(sid)
                    .orElseThrow(() -> new NoSuchElementException("Student not found"));
            boolean isAllClass = "ALL".equalsIgnoreCase(res.getClassName());
            boolean classMatches = student.getClassName() != null && res.getClassName().equalsIgnoreCase(student.getClassName());
            boolean sectionMatches = res.getSection() == null || res.getSection().isBlank()
                    || "ALL".equalsIgnoreCase(res.getSection())
                    || (student.getSection() != null && res.getSection().equalsIgnoreCase(student.getSection()));
            if (!isAllClass && !(classMatches && sectionMatches)) {
                throw new AccessDeniedException("This library material is not assigned to your class");
            }
        }
        return res;
    }

    private void validatePdf(MultipartFile file) {
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        String ct = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        if (!name.endsWith(".pdf") && !ct.contains("pdf")) {
            throw new IllegalArgumentException("Only PDF files (.pdf) are allowed in the Digital Library");
        }
    }

    private String safeUserId() {
        try { return accessService.userId(); } catch (Exception e) { return "USER"; }
    }

    private String safeDisplayName() {
        try {
            String n = accessService.currentDisplayName();
            return (n != null && !n.isBlank()) ? n : safeUserId();
        } catch (Exception e) { return safeUserId(); }
    }

    private Map<String, Object> toResourceMap(LibraryResource r, boolean canManage) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", r.getId());
        m.put("title", r.getTitle());
        m.put("description", r.getDescription() != null ? r.getDescription() : "");
        m.put("subject", r.getSubject());
        m.put("className", r.getClassName());
        m.put("section", r.getSection() != null ? r.getSection() : "ALL");
        m.put("fileName", r.getFileName());
        m.put("fileSize", r.getFileSize() != null ? r.getFileSize() : 0L);
        m.put("uploadedBy", r.getUploadedBy());
        m.put("uploadedByRole", r.getUploadedByRole());
        m.put("uploadDate", r.getUploadDate() != null ? r.getUploadDate().toString() : "");
        m.put("viewUrl", "/library/file/" + r.getId() + "?mode=inline");
        m.put("downloadUrl", "/library/file/" + r.getId() + "?mode=download");
        m.put("canManage", canManage);
        return m;
    }
}
