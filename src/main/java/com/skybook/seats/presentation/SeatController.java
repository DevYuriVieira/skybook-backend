package com.skybook.seats.presentation;

import com.skybook.seats.application.HoldSeatsUseCase;
import com.skybook.seats.application.ReleaseSeatsUseCase;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.application.SeatMapService;
import com.skybook.shared.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/flights/{flightId}/seats")
public class SeatController {

    private final SeatMapService seatMapService;
    private final HoldSeatsUseCase holdSeatsUseCase;
    private final ReleaseSeatsUseCase releaseSeatsUseCase;
    private final SeatEventBroadcaster seatEventBroadcaster;

    public SeatController(
            SeatMapService seatMapService,
            HoldSeatsUseCase holdSeatsUseCase,
            ReleaseSeatsUseCase releaseSeatsUseCase,
            SeatEventBroadcaster seatEventBroadcaster
    ) {
        this.seatMapService = seatMapService;
        this.holdSeatsUseCase = holdSeatsUseCase;
        this.releaseSeatsUseCase = releaseSeatsUseCase;
        this.seatEventBroadcaster = seatEventBroadcaster;
    }

    @GetMapping
    public List<SeatResponse> getSeatMap(
            @PathVariable UUID flightId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        UUID userId = user == null ? null : user.userId();
        Instant now = Instant.now();
        return seatMapService.getSeatMap(flightId).stream()
                .map(seat -> SeatResponse.from(seat, userId, now))
                .toList();
    }

    @PostMapping("/hold")
    public HoldSeatsResponse holdSeats(
            @PathVariable UUID flightId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody HoldSeatsRequest request
    ) {
        return HoldSeatsResponse.from(
                holdSeatsUseCase.execute(flightId, user.userId(), request.seatNumbers())
        );
    }

    @DeleteMapping("/hold")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void releaseSeats(
            @PathVariable UUID flightId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody HoldSeatsRequest request
    ) {
        releaseSeatsUseCase.execute(flightId, user.userId(), request.seatNumbers());
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamSeatUpdates(@PathVariable UUID flightId) {
        return seatEventBroadcaster.subscribe(flightId);
    }
}
