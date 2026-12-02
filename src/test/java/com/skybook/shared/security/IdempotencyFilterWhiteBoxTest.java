package com.skybook.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class IdempotencyFilterWhiteBoxTest {

    private IdempotencyFilter filter;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        filter = new IdempotencyFilter();
        chain = mock(FilterChain.class);
        setPrincipal(UUID.fromString("aaaaaaaa-1111-1111-1111-111111111111"), "a@skybook.io");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bypassesFilterWhenIdempotencyHeaderMissingOrOnSafeMethodsAndPayments() throws Exception {
        MockHttpServletRequest noHeaderPost = new MockHttpServletRequest("POST", "/api/v1/reservations");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(noHeaderPost, res1, chain);
        assertThat(res1.getHeader(IdempotencyFilter.IDEMPOTENCY_REPLAYED_HEADER)).isNull();

        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/api/v1/reservations");
        getReq.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, "key-get-1");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(getReq, res2, chain);

        MockHttpServletRequest deleteReq = new MockHttpServletRequest("DELETE", "/api/v1/flights/1/seats/hold");
        deleteReq.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, "key-del-1");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        filter.doFilter(deleteReq, res3, chain);

        MockHttpServletRequest paymentsReq = new MockHttpServletRequest("POST", "/api/v1/payments");
        paymentsReq.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, "key-pay-1");
        MockHttpServletResponse res4 = new MockHttpServletResponse();
        filter.doFilter(paymentsReq, res4, chain);

        verify(chain, times(4)).doFilter(any(), any());
    }

    @Test
    void rejectsOversizedIdempotencyKeyWith400() throws Exception {
        MockHttpServletRequest req = postJson("/api/v1/reservations", "{\"flightId\":\"1\"}", "x".repeat(129));
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(res.getContentAsString()).contains("INVALID_IDEMPOTENCY_KEY");
        verify(chain, times(0)).doFilter(any(), any());
    }

    @Test
    void cachesSuccessfulWriteResponseAndReplaysVerbatimOnMatchingSecondRequest() throws Exception {
        doAnswer(inv -> {
            HttpServletResponse response = inv.getArgument(1);
            response.setStatus(HttpStatus.CREATED.value());
            response.setContentType("application/json");
            response.getWriter().write("{\"bookingCode\":\"SB777K\"}");
            return null;
        }).when(chain).doFilter(any(), any());

        MockHttpServletRequest first = postJson("/api/v1/reservations", "{\"flightId\":\"3301\"}", "idem-res-01");
        MockHttpServletResponse firstRes = new MockHttpServletResponse();
        filter.doFilter(first, firstRes, chain);

        assertThat(firstRes.getStatus()).isEqualTo(HttpStatus.CREATED.value());
        assertThat(firstRes.getHeader(IdempotencyFilter.IDEMPOTENCY_REPLAYED_HEADER)).isEqualTo("false");
        assertThat(firstRes.getContentAsString()).contains("SB777K");

        MockHttpServletRequest replay = postJson("/api/v1/reservations", "{\"flightId\":\"3301\"}", "idem-res-01");
        MockHttpServletResponse replayRes = new MockHttpServletResponse();
        filter.doFilter(replay, replayRes, chain);

        assertThat(replayRes.getStatus()).isEqualTo(HttpStatus.CREATED.value());
        assertThat(replayRes.getHeader(IdempotencyFilter.IDEMPOTENCY_REPLAYED_HEADER)).isEqualTo("true");
        assertThat(replayRes.getContentAsString()).isEqualTo("{\"bookingCode\":\"SB777K\"}");
        verify(chain, times(1)).doFilter(any(), any());
    }

    @Test
    void returns422OnSameKeyWithDifferentPayload() throws Exception {
        doAnswer(inv -> {
            HttpServletResponse response = inv.getArgument(1);
            response.setStatus(HttpStatus.CREATED.value());
            response.getWriter().write("{\"ok\":true}");
            return null;
        }).when(chain).doFilter(any(), any());

        filter.doFilter(postJson("/api/v1/reservations", "{\"flightId\":\"A\"}", "idem-mismatch"),
                new MockHttpServletResponse(), chain);

        MockHttpServletResponse mismatchRes = new MockHttpServletResponse();
        filter.doFilter(postJson("/api/v1/reservations", "{\"flightId\":\"B\"}", "idem-mismatch"),
                mismatchRes, chain);

        assertThat(mismatchRes.getStatus()).isEqualTo(422);
        assertThat(mismatchRes.getContentAsString()).contains("IDEMPOTENCY_PAYLOAD_MISMATCH");
    }

    @Test
    void returns409WhenConcurrentInFlightRequestUsesSameKey() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(inv -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            HttpServletResponse response = inv.getArgument(1);
            response.setStatus(201);
            response.getWriter().write("{\"done\":true}");
            return null;
        }).when(chain).doFilter(any(), any());

        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> inFlight = pool.submit(() -> {
                setPrincipal(UUID.fromString("aaaaaaaa-1111-1111-1111-111111111111"), "a@skybook.io");
                filter.doFilter(postJson("/api/v1/reservations", "{\"flightId\":\"Z\"}", "idem-inflight"),
                        new MockHttpServletResponse(), chain);
                return null;
            });

            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();

            MockHttpServletResponse conflictRes = new MockHttpServletResponse();
            filter.doFilter(postJson("/api/v1/reservations", "{\"flightId\":\"Z\"}", "idem-inflight"),
                    conflictRes, chain);

            assertThat(conflictRes.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
            assertThat(conflictRes.getContentAsString()).contains("IDEMPOTENCY_IN_PROGRESS");

            release.countDown();
            inFlight.get(3, TimeUnit.SECONDS);
        }
    }

    @Test
    void doesNotCacheServerErrorsOrExceptionsAndIsolatesDifferentPrincipals() throws Exception {
        doAnswer(inv -> {
            throw new IllegalStateException("downstream failure");
        }).doAnswer(inv -> {
            HttpServletResponse response = inv.getArgument(1);
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            response.getWriter().write("{\"status\":503}");
            return null;
        }).doAnswer(inv -> {
            HttpServletResponse response = inv.getArgument(1);
            response.setStatus(HttpStatus.OK.value());
            response.getWriter().write("{\"ok\":true}");
            return null;
        }).when(chain).doFilter(any(), any());

        MockHttpServletRequest failReq = postJson("/api/v1/reservations", "{\"a\":1}", "idem-retry");
        assertThatThrownBy(() -> filter.doFilter(failReq, new MockHttpServletResponse(), chain))
                .isInstanceOf(IllegalStateException.class);

        MockHttpServletResponse res503 = new MockHttpServletResponse();
        filter.doFilter(postJson("/api/v1/reservations", "{\"a\":1}", "idem-retry"), res503, chain);
        assertThat(res503.getStatus()).isEqualTo(503);

        MockHttpServletResponse res200 = new MockHttpServletResponse();
        filter.doFilter(postJson("/api/v1/reservations", "{\"a\":1}", "idem-retry"), res200, chain);
        assertThat(res200.getStatus()).isEqualTo(200);
        assertThat(res200.getHeader(IdempotencyFilter.IDEMPOTENCY_REPLAYED_HEADER)).isEqualTo("false");

        setPrincipal(UUID.fromString("bbbbbbbb-2222-2222-2222-222222222222"), "b@skybook.io");
        doAnswer(inv -> {
            HttpServletResponse response = inv.getArgument(1);
            response.setStatus(HttpStatus.OK.value());
            response.getWriter().write("{\"principal\":\"B\"}");
            return null;
        }).when(chain).doFilter(any(), any());

        MockHttpServletResponse otherUserRes = new MockHttpServletResponse();
        filter.doFilter(postJson("/api/v1/reservations", "{\"a\":1}", "idem-retry"), otherUserRes, chain);
        assertThat(otherUserRes.getHeader(IdempotencyFilter.IDEMPOTENCY_REPLAYED_HEADER)).isEqualTo("false");
        assertThat(otherUserRes.getContentAsString()).contains("principal\":\"B");
        verify(chain, times(4)).doFilter(any(), any());
    }

    private MockHttpServletRequest postJson(String uri, String body, String key) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        request.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, key);
        return request;
    }

    private void setPrincipal(UUID id, String email) {
        AuthenticatedUser principal = new AuthenticatedUser(id, email, "CUSTOMER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }
}
