package com.skybook.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.reservations.domain.BookingCodeGenerator;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.outbox.OutboxEventJpaEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DomainInvariantsWhiteBoxTest {

    @Nested
    class CabinPricingBoundaryTests {

        @ParameterizedTest
        @CsvSource({
                "ECONOMY, 1000.00, 1000.00",
                "PREMIUM_ECONOMY, 1000.00, 1450.00",
                "BUSINESS, 1000.00, 2600.00",
                "FIRST, 1000.00, 4500.00",
                "PREMIUM_ECONOMY, 100.03, 145.04",
                "BUSINESS, 100.05, 260.13",
                "ECONOMY, 0.00, 0.00"
        })
        void computesCabinFareWithHalfUpScaleTwo(
                CabinClass cabinClass,
                String basePrice,
                String expectedFare
        ) {
            FlightInfo flight = new FlightInfo(
                    UUID.randomUUID(),
                    "SB 215",
                    new Airline(UUID.randomUUID(), "SB", "Skybook Royal", "UAE"),
                    new Aircraft(UUID.randomUUID(), "A380-800 Prestige", "Airbus", 64, true),
                    new Airport("DXB", "Dubai Intl", "Dubai", "UAE", "Asia/Dubai"),
                    new Airport("LAX", "Los Angeles Intl", "Los Angeles", "USA", "America/Los_Angeles"),
                    Instant.now().plusSeconds(3600),
                    Instant.now().plusSeconds(57600),
                    900,
                    0,
                    new BigDecimal(basePrice),
                    "USD",
                    FlightStatus.SCHEDULED,
                    "A12",
                    48
            );

            assertThat(flight.priceForCabin(cabinClass)).isEqualByComparingTo(new BigDecimal(expectedFare));
        }
    }

    @Nested
    class SeatHoldStateMachineTests {

        private final UUID ownerId = UUID.randomUUID();
        private final UUID intruderId = UUID.randomUUID();
        private final Instant now = Instant.parse("2026-11-22T12:00:00Z");

        private FlightSeat seat(SeatStatus status, UUID heldBy, Instant expiresAt) {
            return new FlightSeat(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "12A",
                    CabinClass.BUSINESS,
                    12,
                    "A",
                    -2.0,
                    0.0,
                    1.0,
                    new BigDecimal("250.00"),
                    List.of("LIE_FLAT", "WINDOW"),
                    List.of(),
                    status,
                    heldBy,
                    expiresAt,
                    1L
            );
        }

        @Test
        void availableSeatIsAlwaysAvailableAndHoldable() {
            FlightSeat s = seat(SeatStatus.AVAILABLE, null, null);
            assertThat(s.effectiveStatus(now)).isEqualTo(SeatStatus.AVAILABLE);
            assertThat(s.canBeHeldBy(ownerId, now)).isTrue();
            assertThat(s.isActivelyHeldBy(ownerId, now)).isFalse();
        }

        @Test
        void bookedSeatIsNeverHoldableByAnyone() {
            FlightSeat s = seat(SeatStatus.BOOKED, ownerId, now.plusSeconds(600));
            assertThat(s.effectiveStatus(now)).isEqualTo(SeatStatus.BOOKED);
            assertThat(s.canBeHeldBy(ownerId, now)).isFalse();
            assertThat(s.canBeHeldBy(intruderId, now)).isFalse();
            assertThat(s.isActivelyHeldBy(ownerId, now)).isFalse();
        }

        @Test
        void heldSeatWithNullOrExactOrPastExpiryCollapsesToAvailable() {
            FlightSeat nullExpiry = seat(SeatStatus.HELD, ownerId, null);
            FlightSeat exactBoundary = seat(SeatStatus.HELD, ownerId, now);
            FlightSeat pastExpiry = seat(SeatStatus.HELD, ownerId, now.minusSeconds(1));

            for (FlightSeat expired : List.of(nullExpiry, exactBoundary, pastExpiry)) {
                assertThat(expired.effectiveStatus(now)).isEqualTo(SeatStatus.AVAILABLE);
                assertThat(expired.canBeHeldBy(intruderId, now)).isTrue();
                assertThat(expired.isActivelyHeldBy(ownerId, now)).isFalse();
            }
        }

        @Test
        void heldSeatInFutureAllowsIdempotentOwnerAndBlocksIntruder() {
            FlightSeat active = seat(SeatStatus.HELD, ownerId, now.plusSeconds(300));
            assertThat(active.effectiveStatus(now)).isEqualTo(SeatStatus.HELD);
            assertThat(active.canBeHeldBy(ownerId, now)).isTrue();
            assertThat(active.canBeHeldBy(intruderId, now)).isFalse();
            assertThat(active.isActivelyHeldBy(ownerId, now)).isTrue();
            assertThat(active.isActivelyHeldBy(intruderId, now)).isFalse();
        }
    }

    @Nested
    class BookingCodeAndOutboxEntityTests {

        @Test
        void generatesSafeSixCharacterUnambiguousBookingCodes() {
            BookingCodeGenerator generator = new BookingCodeGenerator();
            Set<String> generated = new HashSet<>();
            for (int i = 0; i < 500; i += 1) {
                String code = generator.generate();
                assertThat(code)
                        .hasSize(6)
                        .matches("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$");
                generated.add(code);
            }
            assertThat(generated.size()).isGreaterThan(490);
        }

        @Test
        void outboxEntityTransitionsPendingToFailedOnlyOnMaxRetries() {
            OutboxEventJpaEntity entity = OutboxEventJpaEntity.pending(
                    "RESERVATION",
                    UUID.randomUUID(),
                    "RESERVATION_CONFIRMED",
                    "SB9988",
                    Instant.now()
            );

            assertThat(entity.getStatus()).isEqualTo("PENDING");
            assertThat(entity.getRetryCount()).isZero();

            for (int attempt = 1; attempt <= 4; attempt += 1) {
                entity.recordFailure(5);
                assertThat(entity.getRetryCount()).isEqualTo(attempt);
                assertThat(entity.getStatus()).isEqualTo("PENDING");
            }

            entity.recordFailure(5);
            assertThat(entity.getRetryCount()).isEqualTo(5);
            assertThat(entity.getStatus()).isEqualTo("FAILED");

            OutboxEventJpaEntity published = OutboxEventJpaEntity.pending(
                    "RESERVATION",
                    UUID.randomUUID(),
                    "RESERVATION_CANCELLED",
                    "SB7744",
                    Instant.now()
            );
            published.markPublished(Instant.now());
            assertThat(published.getStatus()).isEqualTo("PUBLISHED");
        }
    }
}
