package com.skybook.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.skybook.reservations.domain.BookingCodeGenerator;
import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.IdempotencyFilter;
import com.skybook.shared.security.PiiCryptoConverter;
import com.skybook.shared.security.RateLimitFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class HighContentionConcurrencyStressTest {

    @Test
    void enforcesRegisterAndSeatHoldQuotasUnder100VirtualThreadContention() throws Exception {
        assertQuota("/api/v1/auth/register", "198.51.100.71", 6);
        assertQuota("/api/v1/flights/33333333-3333-3333-3333-333333333301/seats/hold", "198.51.100.72", 20);
    }

    @Test
    void serializesSameKeyRequestsInIdempotencyFilterAcross100VirtualThreads() throws Exception {
        IdempotencyFilter filter = new IdempotencyFilter();
        FilterChain slowChain = mock(FilterChain.class);
        AtomicInteger executions = new AtomicInteger();
        doAnswer(inv -> {
            executions.incrementAndGet();
            Thread.sleep(40);
            HttpServletResponse res = inv.getArgument(1);
            res.setStatus(201);
            res.getWriter().write("{\"created\":true}");
            return null;
        }).when(slowChain).doFilter(any(), any());

        UUID sharedUser = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        CountDownLatch gate = new CountDownLatch(1);
        AtomicInteger createdCount = new AtomicInteger();
        AtomicInteger replayCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 100; i += 1) {
                futures.add(pool.submit(() -> {
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(
                                    new AuthenticatedUser(sharedUser, "stress@skybook.io", "CUSTOMER"), null, List.of())
                    );
                    try {
                        gate.await();
                        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/reservations");
                        req.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, "stress-key-100");
                        req.setContent("{\"flightId\":\"3301\"}".getBytes(StandardCharsets.UTF_8));
                        MockHttpServletResponse res = new MockHttpServletResponse();
                        filter.doFilter(req, res, slowChain);
                        if (res.getStatus() == 201) {
                            if ("true".equals(res.getHeader(IdempotencyFilter.IDEMPOTENCY_REPLAYED_HEADER))) {
                                replayCount.incrementAndGet();
                            } else {
                                createdCount.incrementAndGet();
                            }
                        } else if (res.getStatus() == 409) {
                            conflictCount.incrementAndGet();
                        }
                        return null;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            gate.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertThat(executions.get()).isEqualTo(1);
        assertThat(createdCount.get()).isEqualTo(1);
        assertThat(replayCount.get() + conflictCount.get()).isEqualTo(99);
    }

    @Test
    void performsThreadSafePiiCryptoAndBookingCodeGenerationOn200VirtualThreads() throws Exception {
        PiiCryptoConverter.configureKeyMaterial("skybook-concurrency-crypto-test-key-minimum-32-bytes-2026");
        PiiCryptoConverter converter = new PiiCryptoConverter();
        BookingCodeGenerator codeGen = new BookingCodeGenerator();
        Set<String> ciphertexts = ConcurrentHashMap.newKeySet();
        CountDownLatch gate = new CountDownLatch(1);

        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < 200; i += 1) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    gate.await();
                    String doc = "PASS-" + idx;
                    String encrypted = converter.convertToDatabaseColumn(doc);
                    ciphertexts.add(encrypted);
                    assertThat(converter.convertToEntityAttribute(encrypted)).isEqualTo(doc);
                    return codeGen.generate();
                }));
            }
            gate.countDown();
            for (Future<String> f : futures) {
                String code = f.get();
                assertThat(code).matches("^[A-HJ-NP-Z2-9]{6}$");
            }
        }

        assertThat(ciphertexts).hasSize(200);
    }

    private void assertQuota(String uri, String ip, int expectedAllowed) throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        FilterChain chain = mock(FilterChain.class);
        CountDownLatch gate = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger blocked = new AtomicInteger();

        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 100; i += 1) {
                futures.add(pool.submit(() -> {
                    gate.await();
                    MockHttpServletRequest req = new MockHttpServletRequest("POST", uri);
                    req.setRemoteAddr(ip);
                    MockHttpServletResponse res = new MockHttpServletResponse();
                    filter.doFilter(req, res, chain);
                    if (res.getStatus() == 200) {
                        allowed.incrementAndGet();
                    } else if (res.getStatus() == 429) {
                        blocked.incrementAndGet();
                    }
                    return null;
                }));
            }
            gate.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertThat(allowed.get()).isEqualTo(expectedAllowed);
        assertThat(blocked.get()).isEqualTo(100 - expectedAllowed);
    }
}
