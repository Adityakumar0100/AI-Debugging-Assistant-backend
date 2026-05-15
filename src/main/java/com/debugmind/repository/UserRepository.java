package com.debugmind.repository;

import com.debugmind.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

/**
 * UserRepository — MongoDB CRUD for User documents.
 */
@Repository
public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByClerkId(String clerkId);
    Optional<User> findByEmail(String email);
    boolean existsByClerkId(String clerkId);
}
