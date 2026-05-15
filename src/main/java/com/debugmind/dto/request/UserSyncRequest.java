package com.debugmind.dto.request;

import lombok.Data;

/**
 * UserSyncRequest — Body for POST /api/users/sync
 *
 * Sent from frontend after login to create/update the user
 * record in our MongoDB (syncing from Clerk).
 */
@Data
public class UserSyncRequest {
    private String clerkId;
    private String email;
    private String firstName;
    private String lastName;
    private String imageUrl;
}
