package com.skybook.blackbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.boardingpasses.application.BoardingPassQueryService;
import com.skybook.boardingpasses.application.BoardingPassSigner;
import com.skybook.boardingpasses.presentation.BoardingPassController;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.application.ProcessPaymentUseCase;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.payments.presentation.PaymentController;
import com.skybook.reservations.application.CancelReservationUseCase;
import com.skybook.reservations.application.CreateReservationUseCase;
import com.skybook.reservations.application.GetReservationUseCase;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.reservations.presentation.ReservationController;
import com.skybook.seats.application.HoldSeatsUseCase;
import com.skybook.seats.application.HoldSeatsUseCase.HoldResult;
import com.skybook.seats.application.ReleaseSeatsUseCase;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.application.SeatMapService;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.seats.presentation.SeatController;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.ForbiddenOperationException;
import com.skybook.shared.exception.GlobalExceptionHandler;
import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.SecurityProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class BookingFlowApiBlackBoxTest {

    private final UUID userId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private final UUID flightId = UUID.fromString("33333333-3333-3333-3333-333333333301");
    private final UUID reservationId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    private SeatMapService seatMapService;
    private HoldSeatsUseCase holdSeatsUseCase;
    private ReleaseSeatsUseCase releaseSeatsUseCase;
    private CreateReservationUseCase createReservationUseCase;
    private GetReservationUseCase getReservationUseCase;
    private CancelReservationUseCase cancelReservationUseCase;
    private ProcessPaymentUseCase processPaymentUseCase;
    private BoardingPassQueryService boardingPassQueryService;
    private BoardingPassSigner boardingPassSigner;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        seatMapService = mock(SeatMapService.class);
        holdSeatsUseCase = mock(HoldSeatsUseCase.class);
        releaseSeatsUseCase = mock(ReleaseSeatsUseCase.class);
        createReservationUseCase = mock(CreateReservationUseCase.class);
        getReservationUseCase = mock(GetReservationUseCase.class);
        cancelReservationUseCase = mock(CancelReservationUseCase.class);
        processPaymentUseCase = mock(ProcessPaymentUseCase.class);
        boardingPassQueryService = mock(BoardingPassQueryService.class);
        boardingPassSigner = new BoardingPassSigner(new SecurityProperties(
                "skybook-blackbox-test-secret-key-min-32-bytes-long-2026",
                3600,
                List.of("http://localhost:5173")
        ));

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        AuthenticatedUser principal = new AuthenticatedUser(userId, "traveler@skybook.io", "CUSTOMER");
        HandlerMethodArgumentResolver principalResolver = new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
                        && parameter.getParameterType().equals(AuthenticatedUser.class);
            }

            @Override
            public Object resolveArgument(
                    MethodParameter parameter,
                    ModelAndViewContainer mavContainer,
                    NativeWebRequest webRequest,
                    WebDataBinderFactory binderFactory
            ) {
                return principal;
            }
        };

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new SeatController(seatMapService, holdSeatsUseCase, releaseSeatsUseCase, new SeatEventBroadcaster()),
                        new ReservationController(createReservationUseCase, getReservationUseCase, cancelReservationUseCase),
                        new PaymentController(processPaymentUseCase),
                        new BoardingPassController(boardingPassQueryService, boardingPassSigner)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setCustomArgumentResolvers(principalResolver)
                .build();
    }

    @Test
    void seatMapHoldValidationConflictAndReleaseContracts() throws Exception {
        FlightSeat seat = new FlightSeat(
                UUID.randomUUID(), flightId, UUID.randomUUID(), "12A", CabinClass.BUSINESS,
                12, "A", -2.1, 0.0, 2.0, new BigDecimal("250.00"),
                List.of("WINDOW", "LIE_FLAT"), List.of(), SeatStatus.AVAILABLE, null, null, 0L
        );
        when(seatMapService.getSeatMap(flightId)).thenReturn(List.of(seat));

        mockMvc.perform(get("/api/v1/flights/{id}/seats", flightId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].seatNumber").value("12A"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));

        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"1A\",\"1K\",\"2A\",\"2K\",\"4A\",\"4K\",\"5A\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.seatNumbers").exists());

        when(holdSeatsUseCase.execute(flightId, userId, List.of("12A")))
                .thenReturn(new HoldResult(flightId, List.of("12A"), Instant.now().plusSeconds(600)));

        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"12A\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seatNumbers[0]").value("12A"));

        when(holdSeatsUseCase.execute(flightId, userId, List.of("12K")))
                .thenThrow(new ConflictException("SEAT_HELD_BY_ANOTHER_USER", "Already held"));

        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"12K\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEAT_HELD_BY_ANOTHER_USER"));

        mockMvc.perform(delete("/api/v1/flights/{id}/seats/hold", flightId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"12A\"]}"))
                .andExpect(status().isNoContent());
        verify(releaseSeatsUseCase).execute(flightId, userId, List.of("12A"));
    }

    @Test
    void reservationCreationPaymentIdempotencyAndBoardingPassQrVerification() throws Exception {
        Reservation created = new Reservation(
                reservationId,
                "SB9K2A",
                userId,
                flightId,
                CabinClass.BUSINESS,
                ReservationStatus.AWAITING_PAYMENT,
                new BigDecimal("19827.50"),
                "BRL",
                "JAPANESE_KAISEKI",
                "CHAUFFEUR_TRANSFER",
                Instant.now().plusSeconds(600),
                Instant.now(),
                Instant.now(),
                List.of(new PassengerAssignment(
                        UUID.randomUUID(), UUID.randomUUID(), "12A", "BUSINESS",
                        "Yuri Vieira", "AB123456", LocalDate.of(1992, 5, 14),
                        "Brazil", "yuri@skybook.io"
                ))
        );
        when(createReservationUseCase.execute(
                eq(userId), eq(flightId), any(), eq("BRL"), eq("JAPANESE_KAISEKI"), eq("CHAUFFEUR_TRANSFER")
        )).thenReturn(created);

        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "flightId": "33333333-3333-3333-3333-333333333301",
                                  "currency": "BRL",
                                  "mealPreference": "JAPANESE_KAISEKI",
                                  "groundPrivilege": "CHAUFFEUR_TRANSFER",
                                  "passengers": [
                                    {
                                      "seatNumber": "12A",
                                      "fullName": "Yuri Vieira",
                                      "documentNumber": "AB123456",
                                      "birthDate": "1992-05-14",
                                      "nationality": "Brazil",
                                      "email": "yuri@skybook.io"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingCode").value("SB9K2A"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.mealPreference").value("JAPANESE_KAISEKI"))
                .andExpect(jsonPath("$.passengers[0].documentNumber").value("****3456"));

        UUID otherReservationId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        when(getReservationUseCase.getOwnedById(otherReservationId, userId, false))
                .thenThrow(new ForbiddenOperationException("Forbidden reservation access"));

        mockMvc.perform(get("/api/v1/reservations/{id}", otherReservationId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        PaymentRecord paid = new PaymentRecord(
                UUID.randomUUID(), reservationId, "idem-pay-01", new BigDecimal("19827.50"), "BRL",
                "SKYBOOK_SANDBOX", "sbx_ch_9911", PaymentStatus.SUCCEEDED, null, Instant.now(), Instant.now()
        );
        when(processPaymentUseCase.execute(userId, false, reservationId, "idem-pay-01", "tok_visa", false))
                .thenReturn(paid);

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-pay-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reservationId": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                                  "paymentMethodToken": "tok_visa",
                                  "simulateFailure": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.sandboxMode").value(true));

        mockMvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reservationId": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                                  "paymentMethodToken": "tok_visa",
                                  "simulateFailure": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));

        String validQr = boardingPassSigner.signPayload("SB9K2A", "SB 215", "DXB-LAX", "12A", "BP-01");
        mockMvc.perform(post("/api/v1/boarding-passes/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + validQr + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.bookingCode").value("SB9K2A"));

        mockMvc.perform(post("/api/v1/boarding-passes/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + validQr.replace("12A", "1A") + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));
    }
}
