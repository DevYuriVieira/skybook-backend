package com.skybook.reservations.application;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.currency.application.FxRateService;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.BookingCodeGenerator;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.application.ReservationProperties;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.DomainException;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateReservationUseCase {

    private static final Set<String> VALID_MEALS = Set.of(
            "SEASONAL_TASTING", "PLANT_BASED", "HALAL_ARABIAN", "JAPANESE_KAISEKI", "MEDITERRANEAN"
    );
    private static final Set<String> VALID_GROUND = Set.of(
            "LOUNGE_ACCESS", "CHAUFFEUR_TRANSFER", "FAST_TRACK"
    );

    private final FlightRepositoryPort flightRepository;
    private final SeatInventoryRepositoryPort seatInventoryRepository;
    private final SeatLockPort seatLockPort;
    private final ReservationRepositoryPort reservationRepository;
    private final BookingCodeGenerator bookingCodeGenerator;
    private final ReservationProperties reservationProperties;
    private final Optional<FxRateService> fxRateService;

    public CreateReservationUseCase(
            FlightRepositoryPort flightRepository,
            SeatInventoryRepositoryPort seatInventoryRepository,
            SeatLockPort seatLockPort,
            ReservationRepositoryPort reservationRepository,
            BookingCodeGenerator bookingCodeGenerator,
            ReservationProperties reservationProperties
    ) {
        this(
                flightRepository,
                seatInventoryRepository,
                seatLockPort,
                reservationRepository,
                bookingCodeGenerator,
                reservationProperties,
                Optional.empty()
        );
    }

    @Autowired
    public CreateReservationUseCase(
            FlightRepositoryPort flightRepository,
            SeatInventoryRepositoryPort seatInventoryRepository,
            SeatLockPort seatLockPort,
            ReservationRepositoryPort reservationRepository,
            BookingCodeGenerator bookingCodeGenerator,
            ReservationProperties reservationProperties,
            Optional<FxRateService> fxRateService
    ) {
        this.flightRepository = flightRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.seatLockPort = seatLockPort;
        this.reservationRepository = reservationRepository;
        this.bookingCodeGenerator = bookingCodeGenerator;
        this.reservationProperties = reservationProperties;
        this.fxRateService = fxRateService;
    }

    @Transactional
    public Reservation execute(UUID userId, UUID flightId, List<PassengerInput> passengers) {
        return execute(userId, flightId, passengers, null, null, null);
    }

    @Transactional
    public Reservation execute(
            UUID userId,
            UUID flightId,
            List<PassengerInput> passengers,
            String requestedCurrency,
            String requestedMeal,
            String requestedGround
    ) {
        if (passengers == null || passengers.isEmpty() || passengers.size() > 6) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_PASSENGERS",
                    "Reservation must include between 1 and 6 passengers");
        }

        FlightInfo flight = flightRepository.findById(flightId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight", flightId));

        String settlementCurrency = fxRateService
                .map(svc -> svc.normalizeCurrency(requestedCurrency))
                .orElseGet(() -> requestedCurrency == null || requestedCurrency.isBlank()
                        ? flight.currency()
                        : requestedCurrency.trim().toUpperCase(Locale.ROOT));
        String mealPreference = normalizeEnumChoice(requestedMeal, VALID_MEALS, "SEASONAL_TASTING");
        String groundPrivilege = normalizeEnumChoice(requestedGround, VALID_GROUND, "LOUNGE_ACCESS");

        List<String> seatNumbers = extractUniqueSeatNumbers(passengers);
        Duration ttl = Duration.ofSeconds(reservationProperties.seatHoldTtlSeconds());
        List<String> acquiredLocks = new ArrayList<>();

        try {
            for (String seatNumber : seatNumbers) {
                if (!seatLockPort.tryAcquire(flightId, seatNumber, userId, ttl)) {
                    throw new ConflictException("SEAT_HELD_BY_ANOTHER_USER",
                            "Seat " + seatNumber + " is held by another passenger");
                }
                acquiredLocks.add(seatNumber);
            }

            List<FlightSeat> lockedSeats = seatInventoryRepository.findAndLockByFlightIdAndSeatNumbers(
                    flightId, seatNumbers
            );
            if (lockedSeats.size() != seatNumbers.size()) {
                throw new ResourceNotFoundException("Seat", String.join(",", seatNumbers));
            }

            Instant now = Instant.now();
            Map<String, FlightSeat> seatsByNumber = lockedSeats.stream()
                    .collect(Collectors.toMap(FlightSeat::seatNumber, Function.identity()));

            for (FlightSeat seat : lockedSeats) {
                if (!seat.canBeHeldBy(userId, now)) {
                    throw new ConflictException("SEAT_UNAVAILABLE",
                            "Seat " + seat.seatNumber() + " is not available for reservation");
                }
            }

            Instant expiresAt = now.plus(ttl);
            seatInventoryRepository.markHeld(
                    lockedSeats.stream().map(FlightSeat::inventoryId).toList(), userId, expiresAt
            );

            BigDecimal totalAmountUsd = BigDecimal.ZERO;
            CabinClass primaryCabin = lockedSeats.getFirst().cabinClass();
            List<PassengerAssignment> assignments = new ArrayList<>();

            for (PassengerInput input : passengers) {
                String normalizedSeat = input.seatNumber().trim().toUpperCase(Locale.ROOT);
                FlightSeat seat = seatsByNumber.get(normalizedSeat);
                BigDecimal seatTotal = flight.priceForCabin(seat.cabinClass()).add(seat.extraFee());
                totalAmountUsd = totalAmountUsd.add(seatTotal);

                assignments.add(new PassengerAssignment(
                        null,
                        seat.inventoryId(),
                        seat.seatNumber(),
                        seat.cabinClass().name(),
                        input.fullName().trim(),
                        input.documentNumber().trim().toUpperCase(Locale.ROOT),
                        input.birthDate(),
                        input.nationality().trim(),
                        input.email() == null ? null : input.email().trim().toLowerCase(Locale.ROOT)
                ));
            }

            BigDecimal settledAmount = fxRateService.isPresent()
                    ? fxRateService.get().convertFromUsd(totalAmountUsd, settlementCurrency)
                    : totalAmountUsd;

            return persistWithPnrCollisionRetry(
                    userId,
                    flightId,
                    primaryCabin,
                    settledAmount,
                    settlementCurrency,
                    mealPreference,
                    groundPrivilege,
                    expiresAt,
                    now,
                    assignments
            );
        } catch (RuntimeException ex) {
            acquiredLocks.forEach(seat -> seatLockPort.release(flightId, seat, userId));
            throw ex;
        }
    }

    private Reservation persistWithPnrCollisionRetry(
            UUID userId,
            UUID flightId,
            CabinClass primaryCabin,
            BigDecimal totalAmount,
            String currency,
            String mealPreference,
            String groundPrivilege,
            Instant expiresAt,
            Instant now,
            List<PassengerAssignment> assignments
    ) {
        DataIntegrityViolationException lastCollision = null;
        for (int attempt = 0; attempt < 3; attempt += 1) {
            Reservation draft = new Reservation(
                    null,
                    bookingCodeGenerator.generate(),
                    userId,
                    flightId,
                    primaryCabin,
                    ReservationStatus.AWAITING_PAYMENT,
                    totalAmount,
                    currency,
                    mealPreference,
                    groundPrivilege,
                    expiresAt,
                    now,
                    now,
                    assignments
            );
            try {
                return reservationRepository.save(draft);
            } catch (DataIntegrityViolationException ex) {
                lastCollision = ex;
            }
        }
        throw lastCollision;
    }

    private String normalizeEnumChoice(String raw, Set<String> allowed, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_PREFERENCE",
                    "Unsupported preference value: " + normalized);
        }
        return normalized;
    }

    private List<String> extractUniqueSeatNumbers(List<PassengerInput> passengers) {
        Set<String> seen = new HashSet<>();
        List<String> sorted = new ArrayList<>();
        for (PassengerInput p : passengers) {
            String normalized = p.seatNumber().trim().toUpperCase(Locale.ROOT);
            if (!seen.add(normalized)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "DUPLICATE_SEAT_IN_REQUEST",
                        "Seat " + normalized + " was assigned to more than one passenger");
            }
            sorted.add(normalized);
        }
        sorted.sort(String::compareTo);
        return sorted;
    }

    public record PassengerInput(
            String seatNumber,
            String fullName,
            String documentNumber,
            LocalDate birthDate,
            String nationality,
            String email
    ) {
    }
}
