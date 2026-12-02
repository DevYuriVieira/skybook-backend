package com.skybook.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.skybook.authentication.application.RegisterUserUseCase;
import com.skybook.seats.application.HoldSeatsUseCase;
import com.skybook.shared.exception.ConflictException;
import com.skybook.support.TestDataSeeder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "skybook.redis.mesh-enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class ConcurrentSeatBookingIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private RegisterUserUseCase registerUserUseCase;

    @Autowired
    private HoldSeatsUseCase holdSeatsUseCase;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    @AfterEach
    void clearRedisLocks() {
        TestDataSeeder.clearRedisTestKeys(redisTemplate);
    }

    @Test
    void shouldAllowOnlyOneOfTwentyUsersToHoldSeat12AConcurrently() throws Exception {
        int contenderCount = 20;
        UUID seededFlightId = UUID.fromString("33333333-3333-3333-3333-333333333301");
        List<UUID> users = new ArrayList<>();
        for (int i = 0; i < contenderCount; i += 1) {
            UUID id = registerUserUseCase.execute(
                    "contender-" + i + "-" + UUID.randomUUID() + "@skybook.io",
                    "Password123!",
                    "Contender " + i,
                    null
            ).user().id();
            users.add(id);
        }

        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(contenderCount)) {
            List<Future<?>> futures = new ArrayList<>();
            for (UUID userId : users) {
                futures.add(pool.submit(() -> attemptHold(startGate, seededFlightId, userId, successes, conflicts)));
            }
            startGate.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(contenderCount - 1);
    }

    private void attemptHold(
            CountDownLatch gate, UUID flightId, UUID userId, AtomicInteger successes, AtomicInteger conflicts
    ) {
        try {
            gate.await();
            holdSeatsUseCase.execute(flightId, userId, List.of("12A"));
            successes.incrementAndGet();
        } catch (ConflictException ex) {
            conflicts.incrementAndGet();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
