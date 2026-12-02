package com.skybook.airports.domain;

import java.util.List;
import java.util.Optional;

public interface AirportRepositoryPort {

    List<Airport> findAll();

    List<Airport> search(String query);

    Optional<Airport> findByCode(String code);
}
