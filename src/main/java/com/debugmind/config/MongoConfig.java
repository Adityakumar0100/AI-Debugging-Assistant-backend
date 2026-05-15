package com.debugmind.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * MongoConfig — MongoDB configuration.
 *
 * @EnableMongoAuditing enables:
 *   - @CreatedDate  → auto-set when document is first saved
 *   - @LastModifiedDate → auto-updated on every save
 *
 * @EnableMongoRepositories tells Spring where to find our repository interfaces.
 */
@Configuration
@EnableMongoAuditing
@EnableMongoRepositories(basePackages = "com.debugmind.repository")
public class MongoConfig {
    // Spring Boot auto-configures the MongoClient from spring.data.mongodb.uri
    // This class just enables auditing and repository scanning
}
