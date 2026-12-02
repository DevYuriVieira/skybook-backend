package com.skybook.authentication.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.shared.security.JwtTokenService;
import com.skybook.shared.security.SecurityProperties;
import com.skybook.users.domain.UserRepositoryPort;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

class SecurityHardeningTest {

    @Test
    void shouldRunPasswordHashComparisonEvenWhenEmailDoesNotExist() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        JwtTokenService jwtTokenService = new JwtTokenService(new SecurityProperties(
                "skybook-test-secret-key-with-more-than-32-bytes-length-2026",
                3600,
                List.of("http://localhost:5173")
        ));

        when(userRepository.findByEmailIgnoreCase("ghost@skybook.io")).thenReturn(Optional.empty());
        AuthenticateUserUseCase useCase = new AuthenticateUserUseCase(userRepository, passwordEncoder, jwtTokenService);

        assertThatThrownBy(() -> useCase.execute("ghost@skybook.io", "SomePass123!"))
                .isInstanceOf(BadCredentialsException.class);

        verify(passwordEncoder).matches(eq("SomePass123!"), anyString());
    }

    @Test
    void shouldRejectDefaultDevSecretInProductionProfile() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        SecurityProperties defaultProps = new SecurityProperties(
                "skybook-dev-super-secret-signing-key-change-me-in-production-2026",
                3600,
                List.of("https://skybook.io")
        );

        assertThatThrownBy(() -> new JwtTokenService(defaultProps, prodEnv))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Production profile");
    }
}
