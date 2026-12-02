package com.skybook.shared.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.skybook.shared.security.TraceCorrelationFilter;
import java.lang.reflect.Method;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

class GlobalExceptionHandlerWhiteBoxTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
        request = new MockHttpServletRequest("POST", "/api/v1/reservations");
        MDC.put(TraceCorrelationFilter.MDC_TRACE_ID, "trace-global-err-99");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void translatesDomainConflictForbiddenAndNotFoundExceptions() {
        ResponseEntity<ApiErrorResponse> conflict = handler.handleDomainException(
                new ConflictException("SEAT_CONFLICT", "Seat already taken"), request
        );
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().code()).isEqualTo("SEAT_CONFLICT");
        assertThat(conflict.getBody().traceId()).isEqualTo("trace-global-err-99");

        ResponseEntity<ApiErrorResponse> forbidden = handler.handleDomainException(
                new ForbiddenOperationException("Reservation does not belong to user"), request
        );
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forbidden.getBody().code()).isEqualTo("FORBIDDEN");

        ResponseEntity<ApiErrorResponse> notFound = handler.handleDomainException(
                new ResourceNotFoundException("Flight", "SB-999"), request
        );
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody().code()).isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    void extractsValidationFieldErrorsCleanly() throws Exception {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "email", "Email must be valid"));
        bindingResult.addError(new FieldError("request", "password", "Password too short"));
        Method dummyMethod = GlobalExceptionHandlerWhiteBoxTest.class.getDeclaredMethod("dummyValidationTarget", String.class);
        MethodParameter parameter = new MethodParameter(dummyMethod, 0);

        ResponseEntity<ApiErrorResponse> res = handler.handleValidation(
                new MethodArgumentNotValidException(parameter, bindingResult), request
        );

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().code()).isEqualTo("VALIDATION_ERROR");
        assertThat(res.getBody().fieldErrors())
                .containsEntry("email", "Email must be valid")
                .containsEntry("password", "Password too short");
    }

    @Test
    void sanitizesDatabaseConstraintAndUnexpectedExceptionsWithoutSqlLeakage() {
        ResponseEntity<ApiErrorResponse> badCreds = handler.handleBadCredentials(request);
        assertThat(badCreds.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(badCreds.getBody().code()).isEqualTo("INVALID_CREDENTIALS");

        ResponseEntity<ApiErrorResponse> denied = handler.handleAccessDenied(request);
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(denied.getBody().code()).isEqualTo("ACCESS_DENIED");

        ResponseEntity<ApiErrorResponse> conflict = handler.handleDataIntegrity(request);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().code()).isEqualTo("DATA_CONFLICT");

        ResponseEntity<ApiErrorResponse> unexpected = handler.handleUnexpected(
                new RuntimeException("FATAL: SQL error on table secret_users constraint uk_secret_email"), request
        );
        assertThat(unexpected.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(unexpected.getBody().code()).isEqualTo("INTERNAL_ERROR");
        assertThat(unexpected.getBody().message())
                .doesNotContain("secret_users")
                .doesNotContain("uk_secret_email")
                .doesNotContain("SQL");
        assertThat(unexpected.getBody().traceId()).isEqualTo("trace-global-err-99");
    }

    @SuppressWarnings("unused")
    private void dummyValidationTarget(String input) {
    }
}
