package com.skybook.reservations.application;

import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetReservationUseCase {

    private final ReservationRepositoryPort reservationRepository;

    public GetReservationUseCase(ReservationRepositoryPort reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    @Transactional(readOnly = true)
    public List<Reservation> listForUser(UUID userId) {
        return reservationRepository.findByUserId(userId);
    }

    @Transactional(readOnly = true)
    public Reservation getOwnedById(UUID reservationId, UUID requestingUserId, boolean isAdmin) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", reservationId));

        // Return 404 on ownership mismatch to prevent resource enumeration
        if (!isAdmin && !reservation.userId().equals(requestingUserId)) {
            throw new ResourceNotFoundException("Reservation", reservationId);
        }
        return reservation;
    }
}
