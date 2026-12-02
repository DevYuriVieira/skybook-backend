package com.skybook.reservations.presentation;

import com.skybook.reservations.application.CancelReservationUseCase;
import com.skybook.reservations.application.CreateReservationUseCase;
import com.skybook.reservations.application.CreateReservationUseCase.PassengerInput;
import com.skybook.reservations.application.GetReservationUseCase;
import com.skybook.shared.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reservations")
public class ReservationController {

    private final CreateReservationUseCase createReservationUseCase;
    private final GetReservationUseCase getReservationUseCase;
    private final CancelReservationUseCase cancelReservationUseCase;

    public ReservationController(
            CreateReservationUseCase createReservationUseCase,
            GetReservationUseCase getReservationUseCase,
            CancelReservationUseCase cancelReservationUseCase
    ) {
        this.createReservationUseCase = createReservationUseCase;
        this.getReservationUseCase = getReservationUseCase;
        this.cancelReservationUseCase = cancelReservationUseCase;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse createReservation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateReservationRequest request
    ) {
        List<PassengerInput> inputs = request.passengers().stream()
                .map(p -> new PassengerInput(
                        p.seatNumber(), p.fullName(), p.documentNumber(),
                        p.birthDate(), p.nationality(), p.email()
                ))
                .toList();
        return ReservationResponse.from(
                createReservationUseCase.execute(
                        user.userId(),
                        request.flightId(),
                        inputs,
                        request.currency(),
                        request.mealPreference(),
                        request.groundPrivilege()
                )
        );
    }

    @GetMapping
    public List<ReservationResponse> listMyReservations(@AuthenticationPrincipal AuthenticatedUser user) {
        return getReservationUseCase.listForUser(user.userId()).stream()
                .map(ReservationResponse::from)
                .toList();
    }

    @GetMapping("/{reservationId}")
    public ReservationResponse getReservation(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        boolean isAdmin = "ADMIN".equals(user.role());
        return ReservationResponse.from(
                getReservationUseCase.getOwnedById(reservationId, user.userId(), isAdmin)
        );
    }

    @PostMapping("/{reservationId}/cancel")
    public ReservationResponse cancelReservation(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        boolean isAdmin = "ADMIN".equals(user.role());
        return ReservationResponse.from(
                cancelReservationUseCase.execute(reservationId, user.userId(), isAdmin)
        );
    }
}
