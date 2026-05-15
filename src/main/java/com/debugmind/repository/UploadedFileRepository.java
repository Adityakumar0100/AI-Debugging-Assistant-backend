package com.debugmind.repository;

import com.debugmind.model.UploadedFile;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * UploadedFileRepository — MongoDB CRUD for UploadedFile documents.
 */
@Repository
public interface UploadedFileRepository extends MongoRepository<UploadedFile, String> {

    /** Find files that have passed their expiry time (for cleanup scheduler) */
    List<UploadedFile> findByExpiresAtBefore(Instant now);

    /** Find all files uploaded by a specific user */
    List<UploadedFile> findByUserId(String userId);

    /** Find files associated with a debug session */
    List<UploadedFile> findBySessionId(String sessionId);
}
