package com.debugmind.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * MongoConfig — MongoDB configuration.
 *
 * NOTE: @EnableMongoAuditing is declared in DebugMindApplication.java.
 * Declaring it in two places causes BeanDefinitionOverrideException.
 *
 * @EnableMongoRepositories tells Spring where to find repository interfaces.
 */
@Configuration
@EnableMongoRepositories(basePackages = "com.debugmind.repository")
public class MongoConfig {
    // Spring Boot auto-configures MongoClient from spring.data.mongodb.uri
}