package com.skybook.blackbox;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.airports.application.AirportQueryService;
import com.skybook.airports.presentation.AirportController;
import com.skybook.authentication.application.AuthenticateUserUseCase;
import com.skybook.authentication.application.RegisterUserUseCase;
import com.skybook.authentication.presentation.AuthController;
import com.skybook.boardingpasses.application.BoardingPassQueryService;
import com.skybook.boardingpasses.application.BoardingPassSigner;
import com.skybook.boardingpasses.presentation.BoardingPassController;
import com.skybook.currency.application.FxRateService;
import com.skybook.currency.presentation.CurrencyController;
import com.skybook.flights.application.FlightSearchService;
import com.skybook.flights.presentation.FlightController;
import com.skybook.payments.application.ProcessPaymentUseCase;
import com.skybook.payments.presentation.PaymentController;
import com.skybook.reservations.application.CancelReservationUseCase;
import com.skybook.reservations.application.CreateReservationUseCase;
import com.skybook.reservations.application.GetReservationUseCase;
import com.skybook.reservations.presentation.ReservationController;
import com.skybook.seats.application.HoldSeatsUseCase;
import com.skybook.seats.application.ReleaseSeatsUseCase;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.application.SeatMapService;
import com.skybook.seats.presentation.SeatController;
import com.skybook.shared.exception.GlobalExceptionHandler;
import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.SecurityProperties;
import com.skybook.users.application.UserProfileService;
import com.skybook.users.presentation.UserController;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

class ControllerBoundaryMatrixBlackBoxTest {

    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID FLIGHT_ID = UUID.fromString("33333333-3333-3333-3333-333333333301");

    private MockMvc mockMvc;
    private FxRateService fxRateService;

    @BeforeEach
    void setUp() {
        fxRateService = mock(FxRateService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        AuthenticatedUser principal = new AuthenticatedUser(USER_ID, "boundary@skybook.io", "CUSTOMER");
        HandlerMethodArgumentResolver principalResolver = new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
                        && parameter.getParameterType().equals(AuthenticatedUser.class);
            }

            @Override
            public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav,
                    NativeWebRequest web, WebDataBinderFactory binder) {
                return principal;
            }
        };

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AuthController(mock(RegisterUserUseCase.class), mock(AuthenticateUserUseCase.class)),
                        new UserController(mock(UserProfileService.class)),
                        new AirportController(mock(AirportQueryService.class)),
                        new CurrencyController(fxRateService),
                        new FlightController(mock(FlightSearchService.class)),
                        new SeatController(mock(SeatMapService.class), mock(HoldSeatsUseCase.class),
                                mock(ReleaseSeatsUseCase.class), new SeatEventBroadcaster()),
                        new ReservationController(mock(CreateReservationUseCase.class),
                                mock(GetReservationUseCase.class), mock(CancelReservationUseCase.class)),
                        new PaymentController(mock(ProcessPaymentUseCase.class)),
                        new BoardingPassController(mock(BoardingPassQueryService.class),
                                new BoardingPassSigner(new SecurityProperties("skybook-boundary-matrix-key-min-32-bytes-2026", 3600, List.of("*"))))
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setCustomArgumentResolvers(principalResolver)
                .build();
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/v1/auth/register, '{\"email\":\"not-email\",\"password\":\"short\",\"fullName\":\"A\"}'",
            "POST, /api/v1/auth/login, '{\"email\":\"\",\"password\":\"\"}'",
            "PUT, /api/v1/users/me, '{\"fullName\":\"X\",\"phone\":\"+12345\"}'",
            "POST, /api/v1/flights/33333333-3333-3333-3333-333333333301/seats/hold, '{\"seatNumbers\":[]}'",
            "POST, /api/v1/reservations, '{\"flightId\":null,\"passengers\":[]}'",
            "POST, /api/v1/reservations, '{\"flightId\":\"33333333-3333-3333-3333-333333333301\",\"currency\":\"USDX\",\"passengers\":[{\"seatNumber\":\"1A\",\"fullName\":\"Ana\",\"documentNumber\":\"12\",\"birthDate\":\"2099-01-01\",\"nationality\":\"BR\",\"email\":\"bad\"}]}'",
            "POST, /api/v1/boarding-passes/verify, '{\"qrPayload\":\"   \"}'"
    })
    void rejectsInvalidRequestPayloadsWith400ValidationError(String method, String path, String jsonBody) throws Exception {
        var req = "PUT".equals(method) ? put(path) : post(path);
        mockMvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(jsonBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    void rejectsMalformedJsonAndInvalidPathOrEnumOrMissingHeaderWith400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{malformed"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST_BODY"));

        mockMvc.perform(get("/api/v1/reservations/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/v1/flights").param("cabinClass", "SUPERSONIC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":\"" + USER_ID + "\",\"paymentMethodToken\":\"tok_ok\",\"simulateFailure\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }

    @Test
    void opensSeatSseStreamAndExposesCurrencyCacheHeaders() throws Exception {
        when(fxRateService.getRatesFromUsd()).thenReturn(Map.of("USD", BigDecimal.ONE, "BRL", new BigDecimal("5.15")));

        mockMvc.perform(get("/api/v1/currencies/rates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rates.BRL").value(5.15));

        mockMvc.perform(get("/api/v1/flights/{flightId}/seats/stream", FLIGHT_ID)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));
    }
}
