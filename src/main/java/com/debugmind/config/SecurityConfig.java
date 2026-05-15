package com.debugmind.config;

import com.debugmind.security.ClerkJwtFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * SecurityConfig — Spring Security Configuration
 *
 * Configures:
 *   1. CORS — allows frontend to call backend
 *   2. CSRF — disabled (using JWT, not sessions)
 *   3. Session — STATELESS (JWT-based, no server sessions)
 *   4. Route security — public vs protected routes
 *   5. JWT filter — validates Clerk tokens on every request
 *   6. Security headers — X-Frame-Options, HSTS, etc.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity          // enables @PreAuthorize, @Secured on methods
@RequiredArgsConstructor
public class SecurityConfig {

    private final ClerkJwtFilter clerkJwtFilter;

    // Load allowed origins from application.properties
    @Value("${cors.allowed-origins}")
    private String allowedOrigins;

    /**
     * Main security filter chain — defines all security rules.
     * This is where we decide which routes need auth and which are public.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // ── Disable CSRF ────────────────────────────────────────────────
            // CSRF is a session-based attack. Since we use JWT (stateless),
            // CSRF protection is not needed and would break API calls.
            .csrf(AbstractHttpConfigurer::disable)

            // ── CORS Configuration ──────────────────────────────────────────
            // Use our CORS bean below to allow frontend origin
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))

            // ── Session Management ──────────────────────────────────────────
            // STATELESS: No server-side sessions. Every request must send JWT.
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // ── Route Authorization Rules ───────────────────────────────────
            .authorizeHttpRequests(auth -> auth
                // PUBLIC routes — no auth required
                .requestMatchers(HttpMethod.GET,  "/")              .permitAll()
                .requestMatchers(HttpMethod.GET,  "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET,  "/actuator/info") .permitAll()
                .requestMatchers(HttpMethod.GET,  "/api/public/**") .permitAll()

                // Allow OPTIONS (CORS preflight) without auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                // PROTECTED routes — must have valid Clerk JWT
                .requestMatchers("/api/debug/**")    .authenticated()
                .requestMatchers("/api/history/**")  .authenticated()
                .requestMatchers("/api/analytics/**").authenticated()
                .requestMatchers("/api/users/**")    .authenticated()

                // Everything else requires auth by default
                .anyRequest().authenticated()
            )

            // ── Security Headers ────────────────────────────────────────────
            .headers(headers -> headers
                // Prevent clickjacking
                .frameOptions(frame -> frame.deny())
                // Force HTTPS in browsers
                .httpStrictTransportSecurity(hsts -> hsts
                    .includeSubDomains(true)
                    .maxAgeInSeconds(31536000)
                )
            )

            // ── JWT Filter ──────────────────────────────────────────────────
            // Our custom Clerk JWT filter runs BEFORE Spring's default auth filter.
            // It extracts the user from the Clerk token and sets the SecurityContext.
            .addFilterBefore(clerkJwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * CORS Configuration Bean
     *
     * Allows the React frontend (running on a different port/domain) to call our API.
     * Without this, browsers would block all API requests due to same-origin policy.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        // Allow specific origins from our config property
        // In dev: http://localhost:5173 | In prod: your Netlify URL
        List<String> origins = Arrays.asList(allowedOrigins.split(","));
        config.setAllowedOrigins(origins.stream()
            .map(String::trim)
            .toList());

        // Allow all standard HTTP methods
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

        // Allow these headers in requests
        config.setAllowedHeaders(List.of(
            "Authorization",      // JWT token
            "Content-Type",       // JSON or multipart
            "X-Requested-With",   // AJAX identification
            "Accept",
            "Origin",
            "Access-Control-Request-Method",
            "Access-Control-Request-Headers"
        ));

        // Allow browser to read these response headers
        config.setExposedHeaders(List.of("Authorization", "Content-Disposition"));

        // Allow cookies/auth headers in cross-origin requests
        config.setAllowCredentials(true);

        // Cache preflight (OPTIONS) response for 1 hour
        config.setMaxAge(3600L);

        // Apply this CORS config to ALL routes
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
