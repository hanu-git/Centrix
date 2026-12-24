package com.goodspace.api.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.goodspace.api.user.AccountType;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.UserRole;
import java.time.Instant;

public record AuthResponse(
        /** Sent only in the HttpOnly session cookie, never in the response body. */
        @JsonIgnore String token,
        String name,
        String email,
        AccountType accountType,
        String propertyName,
        String propertyAddress,
        Instant createdAt,
        Instant updatedAt,
        Instant lastLoginAt,
        UserRole role,
        AccountStatus accountStatus,
        String phoneNumber) {
}
