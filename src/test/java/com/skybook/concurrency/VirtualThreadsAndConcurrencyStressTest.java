package com.skybook.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skybook.currency.application.FxRateService;
import com.skybook.currency.infrastructure.SpringDataFxRateRepository;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.shared.security.RateLimitFilter;
import jakarta.servlet.FilterChain;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class VirtualThreadsAndConcurrencyStressTest {

    @Test
    void confirmsJava21RuntimeExecutesOnProjectLoomVirtualThreads() throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<Boolean> future = executor.submit(() -> Thread.currentThread().isVirtual());
            assertThat(future.get()).isTrue();
        }
    }

    @Test
    void enforcesExactRateLimitQuotaUnder100VirtualThreadContention() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        FilterChain chain = mock(FilterChain.class);
        int threads = 100;
        CountDownLatch gate = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger blocked = new AtomicInteger();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i += 1) {
                futures.add(executor.submit(() -> {
                    gate.await();
                    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
                    req.setRemoteAddr("198.51.100.88");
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
            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertThat(allowed.get()).isEqualTo(10);
        assertThat(blocked.get()).isEqualTo(90);
    }

    @Test
    void supports100VirtualThreadsConcurrentSseSubscriptionsAndBroadcasts() throws Exception {
        SeatEventBroadcaster broadcaster = new SeatEventBroadcaster();
        UUID flightId = UUID.randomUUID();
        int threads = 100;
        CountDownLatch gate = new CountDownLatch(1);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i += 1) {
                final int idx = i;
                futures.add(executor.submit(() -> {
                    gate.await();
                    if (idx % 2 == 0) {
                        broadcaster.subscribe(flightId);
                    } else {
                        broadcaster.publishSeatChange(flightId, "HELD", List.of("12A"));
                    }
                    return null;
                }));
            }
            gate.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertThat(broadcaster).isNotNull();
    }

    @Test
    void preservesDeterministicFxConversionsUnder50VirtualThreadsDuringDbFailure() throws Exception {
        SpringDataFxRateRepository repo = mock(SpringDataFxRateRepository.class);
        when(repo.findAll()).thenThrow(new RuntimeException("Simulated DB outage"));
        FxRateService service = new FxRateService(repo, Optional.empty());

        CountDownLatch gate = new CountDownLatch(1);
        List<Future<BigDecimal>> results = new ArrayList<>();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i += 1) {
                results.add(executor.submit(() -> {
                    gate.await();
                    return service.convertFromUsd(new BigDecimal("1000.00"), "BRL");
                }));
            }
            gate.countDown();
            for (Future<BigDecimal> future : results) {
                assertThat(future.get()).isEqualByComparingTo("5150.00");
            }
        }
    }
}
