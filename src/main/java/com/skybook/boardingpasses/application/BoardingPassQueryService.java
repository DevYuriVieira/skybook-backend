package com.skybook.boardingpasses.application;

import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.reservations.application.GetReservationUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BoardingPassQueryService {

    private final BoardingPassRepositoryPort boardingPassRepository;
    private final GetReservationUseCase getReservationUseCase;

    public BoardingPassQueryService(
            BoardingPassRepositoryPort boardingPassRepository,
            GetReservationUseCase getReservationUseCase
    ) {
        this.boardingPassRepository = boardingPassRepository;
        this.getReservationUseCase = getReservationUseCase;
    }

    @Transactional(readOnly = true)
    public List<BoardingPass> listForUser(UUID userId) {
        return boardingPassRepository.findByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<BoardingPass> listForReservation(UUID reservationId, UUID userId, boolean isAdmin) {
        getReservationUseCase.getOwnedById(reservationId, userId, isAdmin);
        return boardingPassRepository.findByReservationId(reservationId);
    }
}
