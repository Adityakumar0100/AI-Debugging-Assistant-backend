package com.debugmind.controller;

import com.debugmind.dto.request.UserSyncRequest;
import com.debugmind.model.User;
import com.debugmind.repository.UserRepository;
import com.debugmind.security.ClerkUserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * UserController — User profile and settings API.
 *
 * POST /api/users/sync        — Sync Clerk user to our DB (called after login)
 * GET  /api/users/profile     — Get user profile
 * PUT  /api/users/settings    — Update user settings
 */
@Slf4j
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;

    /**
     * POST /api/users/sync
     * Creates or updates the user in MongoDB based on Clerk data.
     * Called by ClerkTokenSetter.jsx after every login.
     */
    @PostMapping("/sync")
    public ResponseEntity<Map<String, Object>> syncUser(
            @RequestBody UserSyncRequest request,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        // Security: ensure the clerkId in request matches the authenticated user
        if (!principal.getClerkId().equals(request.getClerkId())) {
            return ResponseEntity.status(403).body(Map.of("error", "Forbidden"));
        }

        // Find existing user or create new
        User user = userRepository.findByClerkId(request.getClerkId())
            .orElse(User.builder().clerkId(request.getClerkId()).build());

        // Update fields from Clerk data
        user.setEmail(request.getEmail());
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setImageUrl(request.getImageUrl());

        user = userRepository.save(user);

        log.info("User synced: {} ({})", user.getClerkId(), user.getEmail());

        return ResponseEntity.ok(Map.of(
            "userId", user.getId(),
            "plan",   user.getPlan(),
            "synced", true
        ));
    }

    @GetMapping("/profile")
    public ResponseEntity<User> getProfile(
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        return userRepository.findByClerkId(principal.getClerkId())
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/settings")
    public ResponseEntity<Map<String, String>> updateSettings(
            @RequestBody User.UserSettings settings,
            @AuthenticationPrincipal ClerkUserPrincipal principal
    ) {
        userRepository.findByClerkId(principal.getClerkId()).ifPresent(user -> {
            user.setSettings(settings);
            userRepository.save(user);
        });
        return ResponseEntity.ok(Map.of("message", "Settings updated"));
    }
}
