package com.skybook.support;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

public final class TestDataSeeder {

    public static final UUID AIRLINE_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");
    public static final UUID AIRCRAFT_A380_ID = UUID.fromString("22222222-2222-2222-2222-222222222201");
    public static final UUID AIRCRAFT_B777_ID = UUID.fromString("22222222-2222-2222-2222-222222222202");
    public static final UUID FLIGHT_DXB_LAX_ID = UUID.fromString("33333333-3333-3333-3333-333333333301");
    public static final UUID FLIGHT_DOH_AKL_ID = UUID.fromString("33333333-3333-3333-3333-333333333302");

    private TestDataSeeder() {
    }

    public static void clearRedisTestKeys(StringRedisTemplate redisTemplate) {
        if (redisTemplate == null) {
            return;
        }
        try {
            Set<String> keys = redisTemplate.keys("skybook:*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (RuntimeException ignored) {
            // Redis may be offline during local H2-only test runs
        }
    }

    public static void resetAndSeedCatalog(JdbcTemplate jdbc) {
        jdbc.update("DELETE FROM outbox_events");
        jdbc.update("DELETE FROM boarding_passes");
        jdbc.update("DELETE FROM payments");
        jdbc.update("DELETE FROM reservation_passengers");
        jdbc.update("DELETE FROM reservations");
        jdbc.update("DELETE FROM flight_seat_inventory");
        jdbc.update("DELETE FROM seat_layouts");
        jdbc.update("DELETE FROM flights");
        jdbc.update("DELETE FROM aircraft");
        jdbc.update("DELETE FROM airlines");
        jdbc.update("DELETE FROM airports");
        jdbc.update("DELETE FROM users");
        jdbc.update("DELETE FROM fx_rates");

        jdbc.update("INSERT INTO fx_rates (currency_code, rate_from_usd, updated_at) VALUES (?, ?, ?)",
                "USD", new BigDecimal("1.000000"), Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO fx_rates (currency_code, rate_from_usd, updated_at) VALUES (?, ?, ?)",
                "BRL", new BigDecimal("5.150000"), Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO fx_rates (currency_code, rate_from_usd, updated_at) VALUES (?, ?, ?)",
                "EUR", new BigDecimal("0.920000"), Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO fx_rates (currency_code, rate_from_usd, updated_at) VALUES (?, ?, ?)",
                "GBP", new BigDecimal("0.790000"), Timestamp.from(Instant.now()));

        jdbc.update("INSERT INTO airports (code, name, city, country, timezone) VALUES (?, ?, ?, ?, ?)",
                "DXB", "Dubai International", "Dubai", "United Arab Emirates", "Asia/Dubai");
        jdbc.update("INSERT INTO airports (code, name, city, country, timezone) VALUES (?, ?, ?, ?, ?)",
                "LAX", "Los Angeles International", "Los Angeles", "United States", "America/Los_Angeles");
        jdbc.update("INSERT INTO airports (code, name, city, country, timezone) VALUES (?, ?, ?, ?, ?)",
                "DOH", "Hamad International", "Doha", "Qatar", "Asia/Qatar");
        jdbc.update("INSERT INTO airports (code, name, city, country, timezone) VALUES (?, ?, ?, ?, ?)",
                "AKL", "Auckland Airport", "Auckland", "New Zealand", "Pacific/Auckland");

        jdbc.update("INSERT INTO airlines (id, code, name, country) VALUES (?, ?, ?, ?)",
                AIRLINE_ID, "SB", "Skybook Royal Airways", "United Arab Emirates");

        jdbc.update("INSERT INTO aircraft (id, model, manufacturer, total_seats, has_residence_suite) VALUES (?, ?, ?, ?, ?)",
                AIRCRAFT_A380_ID, "A380-800 Prestige", "Airbus", 64, true);
        jdbc.update("INSERT INTO aircraft (id, model, manufacturer, total_seats, has_residence_suite) VALUES (?, ?, ?, ?, ?)",
                AIRCRAFT_B777_ID, "B777-300ER Sovereign", "Boeing", 48, false);

        UUID layout1A = UUID.fromString("44444444-4444-4444-4444-444444444401");
        UUID layout12A = UUID.fromString("44444444-4444-4444-4444-444444444402");
        UUID layout15A = UUID.fromString("44444444-4444-4444-4444-444444444403");
        UUID layoutB777_4A = UUID.fromString("44444444-4444-4444-4444-444444444404");

        insertLayout(jdbc, layout1A, AIRCRAFT_A380_ID, "1A", "FIRST", 1, "A", new BigDecimal("3200.00"), "WINDOW,THE_RESIDENCE");
        insertLayout(jdbc, layout12A, AIRCRAFT_A380_ID, "12A", "BUSINESS", 12, "A", new BigDecimal("1250.00"), "WINDOW,LIE_FLAT");
        insertLayout(jdbc, layout15A, AIRCRAFT_A380_ID, "15A", "ECONOMY", 15, "A", BigDecimal.ZERO, "WINDOW");
        insertLayout(jdbc, layoutB777_4A, AIRCRAFT_B777_ID, "4A", "BUSINESS", 4, "A", new BigDecimal("1150.00"), "WINDOW,LIE_FLAT");

        Instant dep1 = Instant.now().plus(2, ChronoUnit.DAYS);
        Instant arr1 = dep1.plus(950, ChronoUnit.MINUTES);
        Instant dep2 = Instant.now().plus(4, ChronoUnit.DAYS);
        Instant arr2 = dep2.plus(820, ChronoUnit.MINUTES);

        jdbc.update("""
                        INSERT INTO flights (id, flight_number, airline_id, aircraft_id, origin_airport, destination_airport,
                                             departure_utc, arrival_utc, duration_minutes, stops, base_price, currency, status, gate)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                FLIGHT_DXB_LAX_ID, "SB 215", AIRLINE_ID, AIRCRAFT_A380_ID, "DXB", "LAX",
                Timestamp.from(dep1), Timestamp.from(arr1), 950, 0,
                new BigDecimal("1000.00"), "USD", "SCHEDULED", "A12");

        jdbc.update("""
                        INSERT INTO flights (id, flight_number, airline_id, aircraft_id, origin_airport, destination_airport,
                                             departure_utc, arrival_utc, duration_minutes, stops, base_price, currency, status, gate)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                FLIGHT_DOH_AKL_ID, "SB 880", AIRLINE_ID, AIRCRAFT_B777_ID, "DOH", "AKL",
                Timestamp.from(dep2), Timestamp.from(arr2), 820, 1,
                new BigDecimal("1500.00"), "USD", "SCHEDULED", "B04");

        insertInventory(jdbc, UUID.fromString("55555555-5555-5555-5555-555555555501"), FLIGHT_DXB_LAX_ID, layout1A);
        insertInventory(jdbc, UUID.fromString("55555555-5555-5555-5555-555555555502"), FLIGHT_DXB_LAX_ID, layout12A);
        insertInventory(jdbc, UUID.fromString("55555555-5555-5555-5555-555555555503"), FLIGHT_DXB_LAX_ID, layout15A);
        insertInventory(jdbc, UUID.fromString("55555555-5555-5555-5555-555555555504"), FLIGHT_DOH_AKL_ID, layoutB777_4A);
    }

    private static void insertLayout(
            JdbcTemplate jdbc,
            UUID id,
            UUID aircraftId,
            String seatNumber,
            String cabinClass,
            int rowNumber,
            String colLetter,
            BigDecimal extraFee,
            String features
    ) {
        jdbc.update("""
                        INSERT INTO seat_layouts (id, aircraft_id, seat_number, cabin_class, row_number, column_letter,
                                                  position_x, position_y, position_z, extra_fee, features, restrictions)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, aircraftId, seatNumber, cabinClass, rowNumber, colLetter,
                BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.TEN, extraFee, features, null);
    }

    private static void insertInventory(JdbcTemplate jdbc, UUID id, UUID flightId, UUID layoutId) {
        jdbc.update("""
                        INSERT INTO flight_seat_inventory (id, flight_id, seat_layout_id, status, held_by_user_id, hold_expires_at, version, updated_at)
                        VALUES (?, ?, ?, 'AVAILABLE', NULL, NULL, 0, ?)
                        """,
                id, flightId, layoutId, Timestamp.from(Instant.now()));
    }
}
