package com.debugmind.repository;

import com.debugmind.model.DebugSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * DebugSessionRepository — MongoDB CRUD for DebugSession documents.
 *
 * Spring Data MongoDB auto-implements all these methods.
 * No SQL needed — just method name conventions or @Query for custom queries.
 */
@Repository
public interface DebugSessionRepository extends MongoRepository<DebugSession, String> {

    /** Get all sessions for a user, newest first, with pagination */
    Page<DebugSession> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    /** Find a session by ID and user (security: ensures user can only access their own data) */
    Optional<DebugSession> findByIdAndUserId(String id, String userId);

    /** Get pinned sessions for a user */
    List<DebugSession> findByUserIdAndPinnedTrueOrderByCreatedAtDesc(String userId);

    /** Count sessions by user */
    long countByUserId(String userId);

    /** Count sessions by user and AI mode */
    long countByUserIdAndAiMode(String userId, String aiMode);

    /** Full-text search across summary and error message */
    @Query("{ 'userId': ?0, $or: [ " +
           "{ 'summary': { $regex: ?1, $options: 'i' } }, " +
           "{ 'errorMessage': { $regex: ?1, $options: 'i' } } " +
           "] }")
    Page<DebugSession> searchByUserIdAndKeyword(String userId, String keyword, Pageable pageable);

    /** Find session by share token (for public share links) */
    Optional<DebugSession> findByShareToken(String shareToken);

    /** Get language usage stats for a user (for analytics) */
    @Query(value = "{ 'userId': ?0 }", fields = "{ 'language': 1 }")
    List<DebugSession> findLanguagesByUserId(String userId);
}
