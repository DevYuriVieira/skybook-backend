package com.skybook.shared.presentation;

import java.sql.Connection;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final Optional<DataSource> dataSource;
    private final Optional<RedisConnectionFactory> redisConnectionFactory;

    public HealthController() {
        this(Optional.empty(), Optional.empty());
    }

    @Autowired
    public HealthController(
            Optional<DataSource> dataSource,
            Optional<RedisConnectionFactory> redisConnectionFactory
    ) {
        this.dataSource = dataSource;
        this.redisConnectionFactory = redisConnectionFactory;
    }

    @GetMapping({"", "/live"})
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "skybook-backend",
                "timestamp", Instant.now().toString()
        ));
    }

    @GetMapping("/ready")
    public ResponseEntity<Map<String, Object>> readiness() {
        boolean dbHealthy = isDatabaseHealthy();
        Map<String, Object> body = Map.of(
                "status", dbHealthy ? "UP" : "DOWN",
                "database", dbHealthy ? "CONNECTED" : "DISCONNECTED",
                "timestamp", Instant.now().toString()
        );
        return dbHealthy
                ? ResponseEntity.ok(body)
                : ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @GetMapping("/dependencies")
    public ResponseEntity<Map<String, Object>> dependencies() {
        boolean dbHealthy = isDatabaseHealthy();
        boolean redisHealthy = isRedisHealthy();

        Map<String, String> deps = new LinkedHashMap<>();
        deps.put("database", dbHealthy ? "HEALTHY" : "UNHEALTHY");
        deps.put("redis", redisHealthy ? "HEALTHY" : "UNHEALTHY");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "skybook-backend");
        body.put("dependencies", deps);
        body.put("timestamp", Instant.now().toString());

        if (!dbHealthy) {
            body.put("status", "UNHEALTHY");
            body.put("detail", "Primary PostgreSQL datasource is unavailable");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        }

        if (!redisHealthy) {
            body.put("status", "DEGRADED");
            body.put("detail", "Redis unavailable; falling back to PostgreSQL locks, local SSE delivery, and in-memory FX cache");
            return ResponseEntity.ok(body);
        }

        body.put("status", "HEALTHY");
        return ResponseEntity.ok(body);
    }

    private boolean isDatabaseHealthy() {
        if (dataSource.isEmpty()) {
            return false;
        }
        try (Connection conn = dataSource.get().getConnection()) {
            return conn.isValid(2);
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isRedisHealthy() {
        if (redisConnectionFactory.isEmpty()) {
            return false;
        }
        try (var conn = redisConnectionFactory.get().getConnection()) {
            String pong = conn.ping();
            return pong != null && !pong.isBlank();
        } catch (Exception ex) {
            return false;
        }
    }
}
