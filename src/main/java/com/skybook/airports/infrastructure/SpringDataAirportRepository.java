package com.skybook.airports.infrastructure;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataAirportRepository extends JpaRepository<AirportJpaEntity, String> {

    @Query("""
            SELECT a FROM AirportJpaEntity a
            WHERE LOWER(a.code) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(a.city) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(a.name) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(a.country) LIKE LOWER(CONCAT('%', :q, '%'))
            ORDER BY a.code ASC
            """)
    List<AirportJpaEntity> search(@Param("q") String query);
}
