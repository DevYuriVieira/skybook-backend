package com.skybook.authentication.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.security.JwtTokenService;
import com.skybook.shared.security.SecurityProperties;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import com.skybook.users.domain.UserRole;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthUseCasesTest {

    private UserRepositoryPort userRepository;
    private PasswordEncoder passwordEncoder;
    private JwtTokenService jwtTokenService;
    private RegisterUserUseCase registerUseCase;
    private AuthenticateUserUseCase authenticateUseCase;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepositoryPort.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtTokenService = new JwtTokenService(new SecurityProperties(
                "skybook-test-secret-key-with-more-than-32-bytes-length-2026",
                3600,
                List.of("http://localhost:5173")
        ));
        registerUseCase = new RegisterUserUseCase(userRepository, passwordEncoder, jwtTokenService);
        authenticateUseCase = new AuthenticateUserUseCase(userRepository, passwordEncoder, jwtTokenService);
    }

    @Test
    void shouldRegisterUserWithHashedPasswordAndJwt() {
        when(userRepository.existsByEmailIgnoreCase("yuri@skybook.io")).thenReturn(false);
        when(userRepository.save(any())).thenAnswer(inv -> {
            UserAccount draft = inv.getArgument(0);
            return new UserAccount(
                    UUID.randomUUID(), draft.email(), draft.passwordHash(), draft.fullName(),
                    draft.phone(), draft.role(), draft.enabled(), draft.createdAt(), draft.updatedAt()
            );
        });

        AuthResult result = registerUseCase.execute("Yuri@Skybook.io", "SecurePass123!", "Yuri Silva", "+551199999999");

        assertThat(result.user().email()).isEqualTo("yuri@skybook.io");
        assertThat(passwordEncoder.matches("SecurePass123!", result.user().passwordHash())).isTrue();
        assertThat(jwtTokenService.parseToken(result.accessToken())).isPresent();
    }

    @Test
    void shouldRejectDuplicateEmailOnRegister() {
        when(userRepository.existsByEmailIgnoreCase("taken@skybook.io")).thenReturn(true);

        assertThatThrownBy(() -> registerUseCase.execute("taken@skybook.io", "SecurePass123!", "Jane", null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void shouldAuthenticateValidCredentialsAndRejectWrongPassword() {
        String hash = passwordEncoder.encode("CorrectPass99!");
        UserAccount account = new UserAccount(
                UUID.randomUUID(), "pilot@skybook.io", hash, "Pilot", null,
                UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        );
        when(userRepository.findByEmailIgnoreCase("pilot@skybook.io")).thenReturn(Optional.of(account));

        AuthResult valid = authenticateUseCase.execute("pilot@skybook.io", "CorrectPass99!");
        assertThat(valid.accessToken()).isNotBlank();

        assertThatThrownBy(() -> authenticateUseCase.execute("pilot@skybook.io", "WrongPass!"))
                .isInstanceOf(BadCredentialsException.class);
    }
}
