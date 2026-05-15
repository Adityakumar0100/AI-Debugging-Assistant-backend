package com.debugmind.service;

import com.debugmind.model.UploadedFile;
import com.debugmind.repository.UploadedFileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/**
 * FileUploadService — Handles uploaded file storage.
 *
 * Features:
 *   - Validates file type and size
 *   - Stores files with UUID names to prevent collisions
 *   - Reads text content for small files (stored in MongoDB)
 *   - Auto-deletes expired files via scheduled task
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileUploadService {

    private final UploadedFileRepository fileRepository;

    @Value("${file.upload.dir:/tmp/debugmind-uploads}")
    private String uploadDir;

    @Value("${file.upload.ttl-hours:24}")
    private int ttlHours;

    // Allowed file extensions (from application.properties)
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
        "java", "js", "ts", "jsx", "tsx", "py", "cpp", "c", "h", "cs",
        "go", "rs", "php", "kt", "swift", "sql", "html", "css",
        "txt", "log", "json", "xml", "yml", "yaml", "md"
    );

    // Max file size: 10MB
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

    @PostConstruct
    public void init() {
        // Create upload directory on startup if it doesn't exist
        try {
            Path uploadPath = Paths.get(uploadDir);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
                log.info("Created upload directory: {}", uploadDir);
            }
        } catch (IOException e) {
            log.error("Failed to create upload directory: {}", e.getMessage());
        }
    }

    /**
     * Upload and store a file.
     *
     * @param file    Incoming multipart file from HTTP request
     * @param userId  Clerk user ID (for ownership tracking)
     * @return        Saved UploadedFile document
     */
    public UploadedFile uploadFile(MultipartFile file, String userId) {
        // ── Validation ─────────────────────────────────────────────────────
        validateFile(file);

        String originalName = file.getOriginalFilename();
        String extension    = FilenameUtils.getExtension(originalName).toLowerCase();

        // Generate a UUID filename to avoid conflicts and directory traversal attacks
        String storedName = UUID.randomUUID() + "." + extension;
        Path   filePath   = Paths.get(uploadDir, storedName);

        // ── Save to disk ────────────────────────────────────────────────────
        try {
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);
            log.info("Saved file: {} → {} ({} bytes)", originalName, storedName, file.getSize());
        } catch (IOException e) {
            throw new RuntimeException("Failed to store file: " + e.getMessage(), e);
        }

        // ── Read text content (for code/text files) ─────────────────────────
        String textContent = null;
        if (isTextFile(extension) && file.getSize() < 50_000) { // Store content if < 50KB
            try {
                textContent = new String(file.getBytes());
            } catch (IOException e) {
                log.warn("Could not read file content: {}", e.getMessage());
            }
        }

        // ── Save metadata to MongoDB ─────────────────────────────────────────
        UploadedFile uploadedFile = UploadedFile.builder()
            .userId(userId)
            .originalName(originalName)
            .storedName(storedName)
            .filePath(filePath.toString())
            .contentType(file.getContentType())
            .fileSize(file.getSize())
            .extension(extension)
            .textContent(textContent)
            // Auto-expire after TTL hours
            .expiresAt(Instant.now().plusSeconds(ttlHours * 3600L))
            .build();

        return fileRepository.save(uploadedFile);
    }

    /**
     * Scheduled task: runs every hour to delete expired files.
     *
     * cron = "0 0 * * * *" means: run at the top of every hour.
     * Prevents disk from filling up with uploaded files.
     */
    @Scheduled(cron = "0 0 * * * *")
    public void deleteExpiredFiles() {
        log.info("Running scheduled file cleanup...");
        List<UploadedFile> expired = fileRepository.findByExpiresAtBefore(Instant.now());

        for (UploadedFile file : expired) {
            try {
                // Delete from disk
                Path path = Paths.get(file.getFilePath());
                Files.deleteIfExists(path);
                // Delete from MongoDB
                fileRepository.delete(file);
                log.debug("Deleted expired file: {}", file.getOriginalName());
            } catch (IOException e) {
                log.warn("Could not delete file {}: {}", file.getFilePath(), e.getMessage());
            }
        }

        if (!expired.isEmpty()) {
            log.info("Cleaned up {} expired files", expired.size());
        }
    }

    /**
     * Validate file type and size.
     * Throws RuntimeException if validation fails (triggers 400 Bad Request via exception handler).
     */
    private void validateFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File too large. Maximum size is 10MB.");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new IllegalArgumentException("File name is required");
        }

        // Prevent directory traversal attacks
        if (originalName.contains("..") || originalName.contains("/") || originalName.contains("\\")) {
            throw new IllegalArgumentException("Invalid file name");
        }

        String extension = FilenameUtils.getExtension(originalName).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                "File type '." + extension + "' is not allowed. " +
                "Allowed: " + String.join(", ", ALLOWED_EXTENSIONS)
            );
        }
    }

    /** Returns true if the file extension is a text/code file (readable as UTF-8) */
    private boolean isTextFile(String extension) {
        return Set.of("java","js","ts","jsx","tsx","py","cpp","c","h","cs","go","rs",
                       "php","kt","swift","sql","html","css","txt","log","json","xml",
                       "yml","yaml","md").contains(extension);
    }
}
