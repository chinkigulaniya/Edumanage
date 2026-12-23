package com.example.College_Management.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path rootDir;

    public FileStorageService(@Value("${app.upload.dir:./uploads}") String uploadDir) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        initDirectory(this.rootDir);
        initDirectory(this.rootDir.resolve("assignments"));
        initDirectory(this.rootDir.resolve("talent"));
        initDirectory(this.rootDir.resolve("library"));
    }

    private void initDirectory(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload directory: " + dir, ex);
        }
    }

    public StoredFile store(MultipartFile file, String subFolder) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }
        String original = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "file");
        String safeName = original.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeName.isBlank()) safeName = "upload";

        String storedName = UUID.randomUUID() + "_" + safeName;
        Path folderPath = rootDir.resolve(subFolder).normalize();
        initDirectory(folderPath);
        Path target = folderPath.resolve(storedName).normalize();
        if (!target.startsWith(folderPath)) {
            throw new IllegalArgumentException("Invalid file path");
        }

        try {
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file: " + original, ex);
        }

        String relativePath = subFolder + "/" + storedName;
        String contentType = file.getContentType() != null && !file.getContentType().isBlank()
                ? file.getContentType()
                : "application/octet-stream";

        return new StoredFile(original, relativePath, contentType, file.getSize());
    }

    public Resource loadAsResource(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new IllegalArgumentException("File path is missing");
        }
        try {
            Path resolved = rootDir.resolve(relativePath).normalize();
            if (!resolved.startsWith(rootDir)) {
                throw new AccessDeniedException("Unsafe file path");
            }
            Resource resource = new UrlResource(resolved.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new IllegalArgumentException("File not found on disk: " + relativePath);
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new IllegalArgumentException("Invalid file URI: " + relativePath, ex);
        }
    }

    public void deleteQuietly(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) return;
        try {
            Path resolved = rootDir.resolve(relativePath).normalize();
            if (resolved.startsWith(rootDir)) {
                Files.deleteIfExists(resolved);
            }
        } catch (IOException ignored) {}
    }

    public record StoredFile(String originalFileName, String relativePath, String contentType, long size) {}
}
