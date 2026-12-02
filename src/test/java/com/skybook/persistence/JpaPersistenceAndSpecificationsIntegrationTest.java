package com.skybook.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airports.domain.AirportRepositoryPort;
import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentRepositoryPort;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.shared.outbox.OutboxEventJpaEntity;
import com.skybook.shared.outbox.OutboxEventPublisher;
import com.skybook.shared.outbox.SpringDataOutboxRepository;
import com.skybook.shared.presentation.PagedResponse;
import com.skybook.support.TestDataSeeder;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import com.skybook.users.domain.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
class JpaPersistenceAndSpecificationsIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FlightRepositoryPort flightRepository;

    @Autowired
    private AirportRepositoryPort airportRepository;

    @Autowired
    private UserRepositoryPort userRepository;

    @Autowired
    private SeatInventoryRepositoryPort seatInventoryRepository;

    @Autowired
    private ReservationRepositoryPort reservationRepository;

    @Autowired
    private PaymentRepositoryPort paymentRepository;

    @Autowired
    private BoardingPassRepositoryPort boardingPassRepository;

    @Autowired
    private OutboxEventPublisher outboxEventPublisher;

    @Autowired
    private SpringDataOutboxRepository outboxRepository;

    @BeforeEach
    void setUp() {
        TestDataSeeder.resetAndSeedCatalog(jdbcTemplate);
    }

    @Test
    void flightRepositoryAppliesAllSpecificationsAndSortingOptionsAccurately() {
        LocalDate depDate = flightRepository.findById(TestDataSeeder.FLIGHT_DXB_LAX_ID)
                .orElseThrow()
                .departureUtc()
                .atZone(ZoneOffset.UTC)
                .toLocalDate();

        PagedResponse<FlightInfo> filtered = flightRepository.searchScheduled(new FlightSearchCriteria(
                "dxb", "lax", depDate, CabinClass.BUSINESS, 1,
                new BigDecimal("3000.00"), 1000, "sb", 0, "price_asc", 0, 10
        ));
        assertThat(filtered.items()).hasSize(1);
        assertThat(filtered.items().getFirst().availableSeats()).isEqualTo(3L);

        assertThat(flightRepository.searchScheduled(new FlightSearchCriteria(
                null, null, null, CabinClass.ECONOMY, 1, null, null, null, null, "price_desc", 0, 10
        )).items()).extracting(FlightInfo::flightNumber).containsExactly("SB 880", "SB 215");

        assertThat(flightRepository.searchScheduled(new FlightSearchCriteria(
                null, null, null, CabinClass.ECONOMY, 1, null, null, null, null, "duration_asc", 0, 10
        )).items()).extracting(FlightInfo::flightNumber).containsExactly("SB 880", "SB 215");

        assertThat(flightRepository.searchScheduled(new FlightSearchCriteria(
                null, null, null, CabinClass.ECONOMY, 1, null, null, null, null, null, 0, 10
        )).items()).hasSize(2);

        assertThat(flightRepository.searchScheduled(new FlightSearchCriteria(
                "JFK", null, null, CabinClass.ECONOMY, 1, null, null, null, null, "departure_asc", 0, 10
        )).items()).isEmpty();
    }

    @Test
    @Transactional
    void exercisesFullPersistenceAdaptersIncludingPessimisticLocksEncryptionAndOutboxSkipLocked() {
        assertThat(airportRepository.findAll()).hasSize(4);
        assertThat(airportRepository.search("qatar")).extracting("code").containsExactly("DOH");
        assertThat(airportRepository.findByCode("akl")).isPresent();

        UserAccount savedUser = userRepository.save(new UserAccount(
                null, "jpa.user@skybook.io", "hash", "JPA Traveler", "+1234",
                UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        ));
        assertThat(userRepository.existsByEmailIgnoreCase("JPA.USER@SKYBOOK.IO")).isTrue();
        assertThat(userRepository.findByEmailIgnoreCase("jpa.user@skybook.io")).isPresent();
        assertThat(userRepository.findById(savedUser.id())).isPresent();

        List<FlightSeat> seats = seatInventoryRepository.findByFlightId(TestDataSeeder.FLIGHT_DXB_LAX_ID);
        assertThat(seats).hasSize(3);

        List<FlightSeat> locked = seatInventoryRepository.findAndLockByFlightIdAndSeatNumbers(
                TestDataSeeder.FLIGHT_DXB_LAX_ID, List.of("12A")
        );
        UUID seat12AId = locked.getFirst().inventoryId();
        seatInventoryRepository.markHeld(List.of(seat12AId), savedUser.id(), Instant.now().plusSeconds(300));

        // Different user cannot release owner's held seat
        seatInventoryRepository.releaseHeldByUser(TestDataSeeder.FLIGHT_DXB_LAX_ID, UUID.randomUUID(), List.of("12A"));
        assertThat(seatInventoryRepository.findAndLockByIds(List.of(seat12AId)).getFirst().status()).isEqualTo(SeatStatus.HELD);

        Reservation res = reservationRepository.save(new Reservation(
                null, "SBJP01", savedUser.id(), TestDataSeeder.FLIGHT_DXB_LAX_ID,
                CabinClass.BUSINESS, ReservationStatus.AWAITING_PAYMENT,
                new BigDecimal("19827.50"), "BRL", "HALAL_ARABIAN", "FAST_TRACK",
                Instant.now().plusSeconds(300), Instant.now(), Instant.now(),
                List.of(new PassengerAssignment(
                        null, seat12AId, "12A", "BUSINESS", "JPA Passenger",
                        "PASS999111", LocalDate.of(1988, 6, 1), "UAE", "jpa@skybook.io"
                ))
        ));
        assertThat(reservationRepository.findById(res.id())).isPresent();
        assertThat(reservationRepository.findAndLockById(res.id())).isPresent();
        assertThat(reservationRepository.findByUserId(savedUser.id())).hasSize(1);

        reservationRepository.updateStatus(res.id(), ReservationStatus.CONFIRMED, Instant.now());
        reservationRepository.updateStatusBulk(List.of(), ReservationStatus.EXPIRED, Instant.now());

        Reservation missingSeatRes = new Reservation(
                null, "SBMISS", savedUser.id(), TestDataSeeder.FLIGHT_DXB_LAX_ID,
                CabinClass.BUSINESS, ReservationStatus.AWAITING_PAYMENT, BigDecimal.TEN, "USD",
                Instant.now().plusSeconds(300), Instant.now(), Instant.now(),
                List.of(new PassengerAssignment(
                        null, UUID.randomUUID(), "99Z", "BUSINESS", "Ghost", "111", LocalDate.of(1990, 1, 1), "US", null
                ))
        );
        assertThatThrownBy(() -> reservationRepository.save(missingSeatRes))
                .isInstanceOf(ResourceNotFoundException.class);

        PaymentRecord pay = paymentRepository.save(new PaymentRecord(
                null, res.id(), "idem-jpa-1", new BigDecimal("19827.50"), "BRL",
                "SKYBOOK_SANDBOX", "ref-1", PaymentStatus.SUCCEEDED, null, Instant.now(), Instant.now()
        ));
        assertThat(paymentRepository.findByIdempotencyKey("idem-jpa-1")).contains(pay);
        assertThat(paymentRepository.findLatestByReservationId(res.id())).contains(pay);

        seatInventoryRepository.markBooked(List.of(seat12AId));

        UUID passengerId = reservationRepository.findById(res.id()).orElseThrow().passengers().getFirst().id();
        BoardingPass bp = boardingPassRepository.save(new BoardingPass(
                null, res.id(), passengerId, "BP-SBJP01-12A", "SBJP01",
                "JPA Passenger", "SB 215", "DXB", "LAX", Instant.now(),
                "12A", "BUSINESS", "A12", "GROUP 2 - BUSINESS", "QR-DATA", Instant.now()
        ));
        assertThat(bp.id()).isNotNull();
        assertThat(boardingPassRepository.findByReservationId(res.id())).hasSize(1);
        assertThat(boardingPassRepository.findByUserId(savedUser.id())).hasSize(1);
        assertThat(boardingPassRepository.findByReservationId(UUID.randomUUID())).isEmpty();

        seatInventoryRepository.releaseHeldByUser(TestDataSeeder.FLIGHT_DXB_LAX_ID, savedUser.id(), List.of("12A"));
        seatInventoryRepository.releaseSeats(List.of(seat12AId));

        outboxEventPublisher.enqueue("RESERVATION", res.id(), "RESERVATION_CONFIRMED", "SBJP01");
        List<OutboxEventJpaEntity> claimed = outboxRepository.claimPendingBatch(10);
        assertThat(claimed).hasSize(1);
        assertThat(claimed.getFirst().getPayload()).isEqualTo("SBJP01");
    }
}
