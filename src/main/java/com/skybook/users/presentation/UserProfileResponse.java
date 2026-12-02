package com.skybook.users.presentation;

import com.skybook.users.domain.UserAccount;
import java.time.Instant;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        String role,
        Instant createdAt
) {
    public static UserProfileResponse from(UserAccount account) {
        return new UserProfileResponse(
                account.id(),
                account.email(),
                account.fullName(),
                account.phone(),
                account.role().name(),
                account.createdAt()
        );
    }
}
