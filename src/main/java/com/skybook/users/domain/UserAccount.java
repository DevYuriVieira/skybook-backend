package com.skybook.users.domain;

import java.time.Instant;
import java.util.UUID;

public record UserAccount(
        UUID id,
        String email,
        String passwordHash,
        String fullName,
        String phone,
        UserRole role,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt
) {
    public UserAccount withProfile(String newFullName, String newPhone, Instant now) {
        return new UserAccount(
                id, email, passwordHash, newFullName, newPhone, role, enabled, createdAt, now
        );
    }
}
