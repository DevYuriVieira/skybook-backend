package com.skybook.authentication.application;

import com.skybook.users.domain.UserAccount;

public record AuthResult(
        UserAccount user,
        String accessToken,
        long expiresInSeconds
) {
}
