package com.skybook.boardingpasses.presentation;

import com.skybook.boardingpasses.application.BoardingPassQueryService;
import com.skybook.boardingpasses.application.BoardingPassSigner;
import com.skybook.boardingpasses.application.BoardingPassSigner.VerificationResult;
import com.skybook.shared.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/boarding-passes")
public class BoardingPassController {

    private final BoardingPassQueryService queryService;
    private final BoardingPassSigner boardingPassSigner;

    public BoardingPassController(
            BoardingPassQueryService queryService,
            BoardingPassSigner boardingPassSigner
    ) {
        this.queryService = queryService;
        this.boardingPassSigner = boardingPassSigner;
    }

    @GetMapping
    public List<BoardingPassResponse> listMyBoardingPasses(@AuthenticationPrincipal AuthenticatedUser user) {
        return queryService.listForUser(user.userId()).stream()
                .map(BoardingPassResponse::from)
                .toList();
    }

    @GetMapping("/reservation/{reservationId}")
    public List<BoardingPassResponse> listByReservation(
            @PathVariable UUID reservationId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        boolean isAdmin = "ADMIN".equals(user.role());
        return queryService.listForReservation(reservationId, user.userId(), isAdmin).stream()
                .map(BoardingPassResponse::from)
                .toList();
    }

    @PostMapping("/verify")
    public VerificationResult verifyQrPayload(@Valid @RequestBody VerifyBoardingPassRequest request) {
        return boardingPassSigner.verify(request.qrPayload());
    }

    public record VerifyBoardingPassRequest(@NotBlank String qrPayload) {
    }
}
