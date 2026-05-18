package com.debugmind;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * DebugMindApplication — Spring Boot Entry Point
 *
 * Annotations:
 *   @SpringBootApplication  — enables component scan, auto-config, properties
 *   @EnableMongoAuditing    — enables @CreatedDate, @LastModifiedDate on MongoDB docs
 *   @EnableAsync            — enables @Async for non-blocking AI calls
 *   @EnableScheduling       — enables @Scheduled for cleanup tasks (delete old files)
 */
@SpringBootApplication
@EnableMongoAuditing
@EnableAsync
@EnableScheduling
public class DebugMindApplication {

    public static void main(String[] args) {

        SpringApplication.run(DebugMindApplication.class, args);
        System.out.println("Server Running...");
    }
}
