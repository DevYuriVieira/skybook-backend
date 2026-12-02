package com.skybook.flights.infrastructure;

import com.skybook.aircraft.infrastructure.AircraftJpaEntity;
import com.skybook.airlines.infrastructure.AirlineJpaEntity;
import com.skybook.airports.infrastructure.AirportJpaEntity;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "flights")
public class FlightJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "flight_number", nullable = false, length = 16)
    private String flightNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "airline_id")
    private AirlineJpaEntity airline;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aircraft_id")
    private AircraftJpaEntity aircraft;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "origin_airport")
    private AirportJpaEntity origin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_airport")
    private AirportJpaEntity destination;

    @Column(name = "departure_utc", nullable = false)
    private Instant departureUtc;

    @Column(name = "arrival_utc", nullable = false)
    private Instant arrivalUtc;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(nullable = false)
    private int stops;

    @Column(name = "base_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal basePrice;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private FlightStatus status;

    @Column(length = 10)
    private String gate;

    protected FlightJpaEntity() {
    }

    public FlightInfo toDomain(long availableSeats) {
        return new FlightInfo(
                id,
                flightNumber,
                airline.toDomain(),
                aircraft.toDomain(),
                origin.toDomain(),
                destination.toDomain(),
                departureUtc,
                arrivalUtc,
                durationMinutes,
                stops,
                basePrice,
                currency,
                status,
                gate,
                availableSeats
        );
    }

    public UUID getId() {
        return id;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public String getCurrency() {
        return currency;
    }

    public String getGate() {
        return gate;
    }
}
