package com.skybook.airports.infrastructure;

import com.skybook.airports.domain.Airport;
import com.skybook.airports.domain.AirportRepositoryPort;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

@Repository
public class JpaAirportRepositoryAdapter implements AirportRepositoryPort {

    private final SpringDataAirportRepository repository;

    public JpaAirportRepositoryAdapter(SpringDataAirportRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Airport> findAll() {
        return repository.findAll(Sort.by("code")).stream()
                .map(AirportJpaEntity::toDomain)
                .toList();
    }

    @Override
    public List<Airport> search(String query) {
        return repository.search(query.trim()).stream()
                .map(AirportJpaEntity::toDomain)
                .toList();
    }

    @Override
    public Optional<Airport> findByCode(String code) {
        return repository.findById(code.trim().toUpperCase(Locale.ROOT)).map(AirportJpaEntity::toDomain);
    }
}
