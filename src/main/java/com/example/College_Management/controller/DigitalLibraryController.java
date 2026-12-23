package com.example.College_Management.controller;

import com.example.College_Management.entity.LibraryResource;
import com.example.College_Management.entity.Role;
import com.example.College_Management.entity.Student;
import com.example.College_Management.repository.StudentRepository;
import com.example.College_Management.service.CurrentUserAccessService;
import com.example.College_Management.service.DigitalLibraryService;
import com.example.College_Management.service.FileStorageService;
import com.example.College_Management.service.SchoolClassService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Controller
@RequestMapping("/library")
public class DigitalLibraryController {

    private final DigitalLibraryService libraryService;
    private final FileStorageService fileStorageService;
    private final SchoolClassService schoolClassService;
    private final StudentRepository studentRepo;
    private final CurrentUserAccessService accessService;

    public DigitalLibraryController(DigitalLibraryService libraryService,
                                    FileStorageService fileStorageService,
                                    SchoolClassService schoolClassService,
                                    StudentRepository studentRepo,
                                    CurrentUserAccessService accessService) {
        this.libraryService = libraryService;
        this.fileStorageService = fileStorageService;
        this.schoolClassService = schoolClassService;
        this.studentRepo = studentRepo;
        this.accessService = accessService;
    }

    @GetMapping({"", "/"})
    public String libraryPage(@RequestParam(required = false) String backUrl, Model model) {
        populateModel(backUrl, model);
        model.addAttribute("standalone", true);
        return "admin/digital-library";
    }

    @GetMapping("/fragment")
    public String libraryFragment(@RequestParam(required = false) String backUrl, Model model) {
        populateModel(backUrl, model);
        model.addAttribute("standalone", false);
        return "admin/digital-library :: digitalLibraryRoot";
    }

    private void populateModel(String backUrl, Model model) {
        Role role = accessService.currentRole();
        boolean canManage = (role == Role.ADMIN || role == Role.TEACHER);
        model.addAttribute("backUrl", (backUrl != null && !backUrl.isBlank()) ? backUrl : "/dashboard");
        model.addAttribute("userRole", role.name());
        model.addAttribute("canManage", canManage);
        model.addAttribute("classOptions", schoolClassService.getStandardClassOptions());
        model.addAttribute("sectionOptions", schoolClassService.getStandardSectionOptions());
        model.addAttribute("subjects", schoolClassService.listAllSubjects());
        if (role == Role.STUDENT) {
            Long sid = accessService.currentStudentId();
            Student s = studentRepo.findById(sid).orElse(null);
            model.addAttribute("studentClassLabel", s != null ? s.getClassSectionLabel() : "");
            model.addAttribute("studentSubjects", s != null && s.getSubjects() != null ? s.getSubjects() : List.of());
        } else {
            model.addAttribute("studentClassLabel", "");
            model.addAttribute("studentSubjects", List.of());
        }
    }

    @GetMapping("/resources")
    @ResponseBody
    public List<Map<String, Object>> listResources(
            @RequestParam(required = false) String className,
            @RequestParam(required = false) String subject
    ) {
        return libraryService.listResourcesForCurrentUser(className, subject);
    }

    @PostMapping(value = "/resources", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public Map<String, Object> saveResource(
            @RequestParam(required = false) Long id,
            @RequestParam String title,
            @RequestParam String subject,
            @RequestParam(required = false, defaultValue = "ALL") String className,
            @RequestParam(required = false, defaultValue = "ALL") String section,
            @RequestParam(required = false) String description,
            @RequestParam(value = "pdfFile", required = false) MultipartFile pdfFile
    ) {
        Map<String, Object> saved = libraryService.saveResource(id, title, subject, className, section, description, pdfFile);
        return Map.of("status", "success", "resource", saved, "message", "Library resource saved");
    }

    @DeleteMapping("/resources/{id}")
    @ResponseBody
    public Map<String, Object> deleteResource(@PathVariable Long id) {
        libraryService.deleteResource(id);
        return Map.of("status", "success", "message", "Library resource deleted");
    }

    @GetMapping("/file/{id}")
    public ResponseEntity<Resource> servePdf(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "inline") String mode
    ) {
        LibraryResource res = libraryService.getAccessibleResource(id);
        Resource file = fileStorageService.loadAsResource(res.getFilePath());
        String disposition = "download".equalsIgnoreCase(mode) ? "attachment" : "inline";
        String safeName = (res.getFileName() != null ? res.getFileName() : "document.pdf").replace("\"", "_");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + safeName + "\"")
                .body(file);
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Access denied"
        ));
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleBadRequest(RuntimeException ex) {
        HttpStatus status = ex instanceof NoSuchElementException ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of(
                "status", "error",
                "message", ex.getMessage() != null ? ex.getMessage() : "Invalid request"
        ));
    }
}
