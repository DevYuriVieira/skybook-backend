package com.skybook.boardingpasses.application;

import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IssueBoardingPassesUseCase {

    private final BoardingPassRepositoryPort boardingPassRepository;
    private final FlightRepositoryPort flightRepository;
    private final BoardingPassSigner boardingPassSigner;

    public IssueBoardingPassesUseCase(
            BoardingPassRepositoryPort boardingPassRepository,
            FlightRepositoryPort flightRepository,
            BoardingPassSigner boardingPassSigner
    ) {
        this.boardingPassRepository = boardingPassRepository;
        this.flightRepository = flightRepository;
        this.boardingPassSigner = boardingPassSigner;
    }

    @Transactional
    public List<BoardingPass> issueForReservation(Reservation reservation) {
        List<BoardingPass> existing = boardingPassRepository.findByReservationId(reservation.id());
        if (!existing.isEmpty()) {
            return existing;
        }

        FlightInfo flight = flightRepository.findById(reservation.flightId())
                .orElseThrow(() -> new ResourceNotFoundException("Flight", reservation.flightId()));

        String gate = flight.gate() == null ? "A01" : flight.gate();
        String route = flight.origin().code() + "-" + flight.destination().code();
        Instant now = Instant.now();
        List<BoardingPass> issued = new ArrayList<>();

        for (PassengerAssignment passenger : reservation.passengers()) {
            String passCode = "BP-" + reservation.bookingCode() + "-" + passenger.seatNumber();
            String boardingGroup = resolveBoardingGroup(passenger.cabinClass());
            String qrPayload = boardingPassSigner.signPayload(
                    reservation.bookingCode(),
                    flight.flightNumber(),
                    route,
                    passenger.seatNumber(),
                    passCode
            );

            BoardingPass draft = new BoardingPass(
                    null,
                    reservation.id(),
                    passenger.id(),
                    passCode,
                    reservation.bookingCode(),
                    passenger.fullName(),
                    flight.flightNumber(),
                    flight.origin().code(),
                    flight.destination().code(),
                    flight.departureUtc(),
                    passenger.seatNumber(),
                    passenger.cabinClass(),
                    gate,
                    boardingGroup,
                    qrPayload,
                    now
            );
            issued.add(boardingPassRepository.save(draft));
        }

        return issued;
    }

    private String resolveBoardingGroup(String cabinClass) {
        return switch (cabinClass) {
            case "FIRST" -> "GROUP 1 - FIRST";
            case "BUSINESS" -> "GROUP 2 - BUSINESS";
            case "PREMIUM_ECONOMY" -> "GROUP 3 - PREMIUM";
            default -> "GROUP 4 - ECONOMY";
        };
    }
}
