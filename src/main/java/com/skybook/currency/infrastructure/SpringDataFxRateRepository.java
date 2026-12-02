package com.skybook.currency.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataFxRateRepository extends JpaRepository<FxRateJpaEntity, String> {
}
