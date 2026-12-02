package com.skybook.users.application;

import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private final UserRepositoryPort userRepository;

    public UserProfileService(UserRepositoryPort userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserAccount getProfile(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    @Transactional
    public UserAccount updateProfile(UUID userId, String fullName, String phone) {
        UserAccount existing = getProfile(userId);
        UserAccount updated = existing.withProfile(fullName.trim(), phone == null ? null : phone.trim(), Instant.now());
        return userRepository.save(updated);
    }
}
