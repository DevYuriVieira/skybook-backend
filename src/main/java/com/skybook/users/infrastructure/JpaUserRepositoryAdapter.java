package com.skybook.users.infrastructure;

import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaUserRepositoryAdapter implements UserRepositoryPort {

    private final SpringDataUserRepository repository;

    public JpaUserRepositoryAdapter(SpringDataUserRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean existsByEmailIgnoreCase(String email) {
        return repository.existsByEmailIgnoreCase(email);
    }

    @Override
    public Optional<UserAccount> findByEmailIgnoreCase(String email) {
        return repository.findByEmailIgnoreCase(email).map(UserJpaEntity::toDomain);
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        return repository.findById(id).map(UserJpaEntity::toDomain);
    }

    @Override
    public UserAccount save(UserAccount account) {
        return repository.save(UserJpaEntity.fromDomain(account)).toDomain();
    }
}
