package com.skybook.seats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HoldSeatsUseCaseTest {

    private SeatInventoryRepositoryPort seatRepository;
    private SeatLockPort seatLockPort;
    private SeatEventBroadcaster seatEventBroadcaster;
    private HoldSeatsUseCase useCase;

    @BeforeEach
    void setUp() {
        seatRepository = mock(SeatInventoryRepositoryPort.class);
        seatLockPort = mock(SeatLockPort.class);
        seatEventBroadcaster = mock(SeatEventBroadcaster.class);
        useCase = new HoldSeatsUseCase(
                seatRepository, seatLockPort, new ReservationProperties(600), seatEventBroadcaster
        );
    }

    @Test
    void shouldHoldAvailableSeatSuccessfully() {
        UUID flightId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID inventoryId = UUID.randomUUID();

        when(seatLockPort.tryAcquire(eq(flightId), eq("12A"), eq(userId), any())).thenReturn(true);
        when(seatRepository.findAndLockByFlightIdAndSeatNumbers(flightId, List.of("12A")))
                .thenReturn(List.of(buildSeat(inventoryId, flightId, "12A", SeatStatus.AVAILABLE, null, null)));

        var result = useCase.execute(flightId, userId, List.of("12a"));

        assertThat(result.seatNumbers()).containsExactly("12A");
        assertThat(result.expiresAt()).isAfter(Instant.now());
        verify(seatRepository).markHeld(eq(List.of(inventoryId)), eq(userId), any());
    }

    @Test
    void shouldRejectSeatWhenLockedByAnotherUser() {
        UUID flightId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(seatLockPort.tryAcquire(eq(flightId), eq("12A"), eq(userId), any())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(flightId, userId, List.of("12A")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("held by another passenger");
    }

    @Test
    void shouldReclaimExpiredSeatHoldAndReleaseLockOnBookedConflict() {
        UUID flightId = UUID.randomUUID();
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        UUID inventoryId = UUID.randomUUID();

        when(seatLockPort.tryAcquire(eq(flightId), eq("12A"), eq(userB), any())).thenReturn(true);
        FlightSeat expiredHold = buildSeat(
                inventoryId, flightId, "12A", SeatStatus.HELD, userA, Instant.now().minusSeconds(60)
        );
        when(seatRepository.findAndLockByFlightIdAndSeatNumbers(flightId, List.of("12A")))
                .thenReturn(List.of(expiredHold));

        var result = useCase.execute(flightId, userB, List.of("12A"));
        assertThat(result.seatNumbers()).containsExactly("12A");

        when(seatLockPort.tryAcquire(eq(flightId), eq("1A"), eq(userB), any())).thenReturn(true);
        FlightSeat bookedSeat = buildSeat(UUID.randomUUID(), flightId, "1A", SeatStatus.BOOKED, userA, null);
        when(seatRepository.findAndLockByFlightIdAndSeatNumbers(flightId, List.of("1A")))
                .thenReturn(List.of(bookedSeat));

        assertThatThrownBy(() -> useCase.execute(flightId, userB, List.of("1A")))
                .isInstanceOf(ConflictException.class);
        verify(seatLockPort).release(flightId, "1A", userB);
    }

    private FlightSeat buildSeat(
            UUID inventoryId, UUID flightId, String number, SeatStatus status, UUID heldBy, Instant expiresAt
    ) {
        return new FlightSeat(
                inventoryId, flightId, UUID.randomUUID(), number, CabinClass.PREMIUM_ECONOMY,
                12, "A", -2.35, 0.0, 4.9, new BigDecimal("420.00"),
                List.of("WINDOW"), List.of(), status, heldBy, expiresAt, 0L
        );
    }
}
