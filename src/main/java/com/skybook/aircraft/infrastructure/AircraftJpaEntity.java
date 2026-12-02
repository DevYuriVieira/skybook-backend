package com.skybook.aircraft.infrastructure;

import com.skybook.aircraft.domain.Aircraft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "aircraft")
public class AircraftJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 80)
    private String model;

    @Column(nullable = false, length = 80)
    private String manufacturer;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    @Column(name = "has_residence_suite", nullable = false)
    private boolean hasResidenceSuite;

    protected AircraftJpaEntity() {
    }

    public Aircraft toDomain() {
        return new Aircraft(id, model, manufacturer, totalSeats, hasResidenceSuite);
    }

    public UUID getId() {
        return id;
    }

    public String getModel() {
        return model;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public boolean isHasResidenceSuite() {
        return hasResidenceSuite;
    }
}
