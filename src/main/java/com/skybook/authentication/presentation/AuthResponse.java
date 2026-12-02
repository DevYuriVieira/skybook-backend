package com.skybook.authentication.presentation;

import com.skybook.authentication.application.AuthResult;
import com.skybook.users.presentation.UserProfileResponse;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserProfileResponse user
) {
    public static AuthResponse from(AuthResult result) {
        return new AuthResponse(
                result.accessToken(),
                "Bearer",
                result.expiresInSeconds(),
                UserProfileResponse.from(result.user())
        );
    }
}
