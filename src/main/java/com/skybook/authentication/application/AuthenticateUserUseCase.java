package com.skybook.authentication.application;

import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.JwtTokenService;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticateUserUseCase {

    private static final String DUMMY_BCRYPT_HASH =
            "$2a$12$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthenticateUserUseCase(
            UserRepositoryPort userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional(readOnly = true)
    public AuthResult execute(String rawEmail, String rawPassword) {
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        Optional<UserAccount> candidate = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(UserAccount::enabled);

        if (candidate.isEmpty()) {
            // Execute BCrypt against dummy hash to prevent timing-based account enumeration
            passwordEncoder.matches(rawPassword, DUMMY_BCRYPT_HASH);
            throw new BadCredentialsException("Invalid credentials");
        }

        UserAccount user = candidate.get();
        if (!passwordEncoder.matches(rawPassword, user.passwordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }

        String token = jwtTokenService.generateToken(
                new AuthenticatedUser(user.id(), user.email(), user.role().name())
        );
        return new AuthResult(user, token, jwtTokenService.getExpirationSeconds());
    }
}
