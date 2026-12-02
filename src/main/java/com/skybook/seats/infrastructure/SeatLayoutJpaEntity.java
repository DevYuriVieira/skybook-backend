package com.skybook.seats.infrastructure;

import com.skybook.aircraft.domain.CabinClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "seat_layouts")
public class SeatLayoutJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "aircraft_id", nullable = false)
    private UUID aircraftId;

    @Column(name = "seat_number", nullable = false, length = 8)
    private String seatNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "cabin_class", nullable = false, length = 25)
    private CabinClass cabinClass;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Column(name = "column_letter", nullable = false, length = 4)
    private String columnLetter;

    @Column(name = "position_x", nullable = false, precision = 6, scale = 2)
    private BigDecimal positionX;

    @Column(name = "position_y", nullable = false, precision = 6, scale = 2)
    private BigDecimal positionY;

    @Column(name = "position_z", nullable = false, precision = 6, scale = 2)
    private BigDecimal positionZ;

    @Column(name = "extra_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal extraFee;

    @Column(length = 255)
    private String features;

    @Column(length = 255)
    private String restrictions;

    protected SeatLayoutJpaEntity() {
    }

    public UUID getId() {
        return id;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public CabinClass getCabinClass() {
        return cabinClass;
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public String getColumnLetter() {
        return columnLetter;
    }

    public BigDecimal getPositionX() {
        return positionX;
    }

    public BigDecimal getPositionY() {
        return positionY;
    }

    public BigDecimal getPositionZ() {
        return positionZ;
    }

    public BigDecimal getExtraFee() {
        return extraFee;
    }

    public List<String> parseFeatures() {
        return splitCsv(features);
    }

    public List<String> parseRestrictions() {
        return splitCsv(restrictions);
    }

    private static List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
