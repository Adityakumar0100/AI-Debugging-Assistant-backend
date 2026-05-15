package com.debugmind;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * DebugMindApplicationTests — Basic Spring Boot context load test.
 *
 * Verifies that the application context starts up correctly.
 * Uses @ActiveProfiles("test") to load test-specific config.
 */
@SpringBootTest
@ActiveProfiles("test")
class DebugMindApplicationTests {

    @Test
    void contextLoads() {
        // If this test passes, the Spring context started successfully
        // — all beans were created, all configs are valid
    }
}
