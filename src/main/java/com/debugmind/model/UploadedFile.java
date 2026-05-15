package com.debugmind.model;

import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * UploadedFile — MongoDB document tracking uploaded files.
 *
 * Files are stored on disk temporarily. This document tracks:
 *   - Which user uploaded the file
 *   - Where it's stored on disk (filePath)
 *   - When it should be auto-deleted (expiresAt)
 *
 * Collection: uploaded_files
 */
@Document(collection = "uploaded_files")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UploadedFile {

    @Id
    private String id;

    @Indexed
    private String userId;

    private String originalName;
    private String storedName;     // UUID-based name on disk
    private String filePath;       // Full path on server
    private String contentType;
    private long   fileSize;       // In bytes
    private String extension;

    /** File content as text (for small text files, stored in DB) */
    private String textContent;

    /** Session this file is associated with */
    private String sessionId;

    /** Auto-delete after 24 hours */
    private Instant expiresAt;

    @CreatedDate
    private Instant createdAt;
}
