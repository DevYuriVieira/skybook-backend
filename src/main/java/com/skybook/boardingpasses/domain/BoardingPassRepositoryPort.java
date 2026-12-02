package com.skybook.boardingpasses.domain;

import java.util.List;
import java.util.UUID;

public interface BoardingPassRepositoryPort {

    BoardingPass save(BoardingPass boardingPass);

    List<BoardingPass> findByReservationId(UUID reservationId);

    List<BoardingPass> findByUserId(UUID userId);
}
