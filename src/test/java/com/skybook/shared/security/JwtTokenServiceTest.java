package com.skybook.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

    private final JwtTokenService jwtTokenService = new JwtTokenService(
            new SecurityProperties(
                    "skybook-test-secret-key-with-more-than-32-bytes-length-2026",
                    3600,
                    List.of("http://localhost:5173")
            )
    );

    @Test
    void shouldGenerateAndParseValidJwtToken() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser original = new AuthenticatedUser(userId, "passenger@skybook.io", "CUSTOMER");

        String token = jwtTokenService.generateToken(original);
        Optional<AuthenticatedUser> parsed = jwtTokenService.parseToken(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(userId);
        assertThat(parsed.get().email()).isEqualTo("passenger@skybook.io");
        assertThat(parsed.get().role()).isEqualTo("CUSTOMER");
    }

    @Test
    void shouldReturnEmptyForTamperedToken() {
        Optional<AuthenticatedUser> parsed = jwtTokenService.parseToken("invalid.jwt.token");
        assertThat(parsed).isEmpty();
    }
}
