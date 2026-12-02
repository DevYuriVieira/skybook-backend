package com.skybook.boardingpasses.infrastructure;

import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

@Repository
public class JpaBoardingPassRepositoryAdapter implements BoardingPassRepositoryPort {

    private final SpringDataBoardingPassRepository boardingPassRepository;
    private final ReservationRepositoryPort reservationRepository;
    private final FlightRepositoryPort flightRepository;

    public JpaBoardingPassRepositoryAdapter(
            SpringDataBoardingPassRepository boardingPassRepository,
            ReservationRepositoryPort reservationRepository,
            FlightRepositoryPort flightRepository
    ) {
        this.boardingPassRepository = boardingPassRepository;
        this.reservationRepository = reservationRepository;
        this.flightRepository = flightRepository;
    }

    @Override
    public BoardingPass save(BoardingPass boardingPass) {
        BoardingPassJpaEntity saved = boardingPassRepository.save(
                BoardingPassJpaEntity.create(
                        boardingPass.reservationPassengerId(),
                        boardingPass.passCode(),
                        boardingPass.gate(),
                        boardingPass.boardingGroup(),
                        boardingPass.qrPayload(),
                        boardingPass.issuedAt()
                )
        );
        return new BoardingPass(
                saved.getId(),
                boardingPass.reservationId(),
                saved.getReservationPassengerId(),
                saved.getPassCode(),
                boardingPass.bookingCode(),
                boardingPass.passengerName(),
                boardingPass.flightNumber(),
                boardingPass.originCode(),
                boardingPass.destinationCode(),
                boardingPass.departureUtc(),
                boardingPass.seatNumber(),
                boardingPass.cabinClass(),
                saved.getGate(),
                saved.getBoardingGroup(),
                saved.getQrPayload(),
                saved.getIssuedAt()
        );
    }

    @Override
    public List<BoardingPass> findByReservationId(UUID reservationId) {
        Reservation reservation = reservationRepository.findById(reservationId).orElse(null);
        if (reservation == null) {
            return List.of();
        }
        FlightInfo flight = flightRepository.findById(reservation.flightId()).orElse(null);
        if (flight == null) {
            return List.of();
        }
        Map<UUID, PassengerAssignment> byPassengerId = reservation.passengers().stream()
                .collect(Collectors.toMap(PassengerAssignment::id, Function.identity()));

        return boardingPassRepository.findByReservationId(reservationId).stream()
                .map(bp -> enrich(bp, reservation, flight, byPassengerId.get(bp.getReservationPassengerId())))
                .filter(bp -> bp != null)
                .toList();
    }

    @Override
    public List<BoardingPass> findByUserId(UUID userId) {
        List<BoardingPass> result = new ArrayList<>();
        for (Reservation reservation : reservationRepository.findByUserId(userId)) {
            result.addAll(findByReservationId(reservation.id()));
        }
        return result;
    }

    private BoardingPass enrich(
            BoardingPassJpaEntity bp,
            Reservation reservation,
            FlightInfo flight,
            PassengerAssignment passenger
    ) {
        if (passenger == null) {
            return null;
        }
        return new BoardingPass(
                bp.getId(),
                reservation.id(),
                bp.getReservationPassengerId(),
                bp.getPassCode(),
                reservation.bookingCode(),
                passenger.fullName(),
                flight.flightNumber(),
                flight.origin().code(),
                flight.destination().code(),
                flight.departureUtc(),
                passenger.seatNumber(),
                passenger.cabinClass(),
                bp.getGate(),
                bp.getBoardingGroup(),
                bp.getQrPayload(),
                bp.getIssuedAt()
        );
    }
}
