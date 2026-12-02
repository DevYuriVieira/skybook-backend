package com.skybook.authentication.application;

import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.JwtTokenService;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import com.skybook.users.domain.UserRole;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegisterUserUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public RegisterUserUseCase(
            UserRepositoryPort userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public AuthResult execute(String rawEmail, String rawPassword, String fullName, String phone) {
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists");
        }

        Instant now = Instant.now();
        UserAccount newUser = new UserAccount(
                null,
                normalizedEmail,
                passwordEncoder.encode(rawPassword),
                fullName.trim(),
                phone == null ? null : phone.trim(),
                UserRole.CUSTOMER,
                true,
                now,
                now
        );

        UserAccount saved = userRepository.save(newUser);
        String token = jwtTokenService.generateToken(
                new AuthenticatedUser(saved.id(), saved.email(), saved.role().name())
        );
        return new AuthResult(saved, token, jwtTokenService.getExpirationSeconds());
    }
}
