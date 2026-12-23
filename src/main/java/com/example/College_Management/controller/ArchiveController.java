package com.example.College_Management.controller;

import com.example.College_Management.service.BackupArchiveService;
import com.example.College_Management.service.CurrentUserAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Admin controller for inspecting deleted Student/Teacher snapshots,
 * restoring archived accounts, purging recycle bin items, and downloading
 * a complete institutional JSON backup.
 */
@Controller
@RequestMapping("/admin/archives")
public class ArchiveController {

    private final BackupArchiveService backupArchiveService;
    private final CurrentUserAccessService currentUserAccessService;

    @Autowired
    public ArchiveController(BackupArchiveService backupArchiveService,
                             CurrentUserAccessService currentUserAccessService) {
        this.backupArchiveService = backupArchiveService;
        this.currentUserAccessService = currentUserAccessService;
    }

    @GetMapping
    public String archivesPage(@RequestParam(required = false, defaultValue = "ALL") String type, Model model) {
        populateModel(type, model);
        return "admin/backup-archive";
    }

    @GetMapping("/fragment")
    public String archivesFragment(@RequestParam(required = false, defaultValue = "ALL") String type, Model model) {
        populateModel(type, model);
        return "admin/backup-archive :: archivesRoot";
    }

    @GetMapping("/list")
    @ResponseBody
    public List<Map<String, Object>> list(@RequestParam(required = false, defaultValue = "ALL") String type) {
        currentUserAccessService.requireAdmin();
        return backupArchiveService.listArchives(type);
    }

    @GetMapping("/{id}/snapshot")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> snapshot(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        try {
            return ResponseEntity.ok(backupArchiveService.getArchiveDetail(id));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/{id}/restore")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> restore(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        try {
            return ResponseEntity.ok(backupArchiveService.restoreArchive(id));
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "error",
                    "message", ex.getMessage()
            ));
        }
    }

    @DeleteMapping("/{id}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> purge(@PathVariable Long id) {
        currentUserAccessService.requireAdmin();
        try {
            backupArchiveService.purgeArchive(id);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Archived backup permanently removed."
            ));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "error",
                    "message", ex.getMessage()
            ));
        }
    }

    @GetMapping("/export-full")
    public ResponseEntity<byte[]> exportFullBackup() {
        currentUserAccessService.requireAdmin();
        String json = backupArchiveService.exportFullSchoolBackupJson();
        String filename = "edumanage-school-backup-" + LocalDate.now() + ".json";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(json.getBytes(StandardCharsets.UTF_8));
    }

    private void populateModel(String type, Model model) {
        currentUserAccessService.requireAdmin();
        List<Map<String, Object>> archives = backupArchiveService.listArchives(type);
        long pendingRestoreCount = archives.stream()
                .filter(a -> !Boolean.TRUE.equals(a.get("restored")))
                .count();
        model.addAttribute("archives", archives);
        model.addAttribute("activeType", type);
        model.addAttribute("pendingRestoreCount", pendingRestoreCount);
    }
}
