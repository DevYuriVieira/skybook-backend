package com.skybook.currency.application;

import com.skybook.currency.infrastructure.FxRateJpaEntity;
import com.skybook.currency.infrastructure.SpringDataFxRateRepository;
import com.skybook.shared.exception.DomainException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class FxRateService {

    private static final Logger log = LoggerFactory.getLogger(FxRateService.class);
    private static final String REDIS_FX_KEY = "skybook:fx:rates";
    private static final Duration REDIS_TTL = Duration.ofMinutes(15);
    private static final Set<String> SUPPORTED = Set.of("USD", "BRL", "EUR", "GBP");
    private static final Map<String, BigDecimal> DEFAULT_RATES = Map.of(
            "USD", new BigDecimal("1.000000"),
            "BRL", new BigDecimal("5.150000"),
            "EUR", new BigDecimal("0.920000"),
            "GBP", new BigDecimal("0.790000")
    );

    private final SpringDataFxRateRepository repository;
    private final Optional<StringRedisTemplate> redisTemplate;
    private final Map<String, BigDecimal> localFallbackCache = new ConcurrentHashMap<>(DEFAULT_RATES);

    public FxRateService(
            SpringDataFxRateRepository repository,
            Optional<StringRedisTemplate> redisTemplate
    ) {
        this.repository = repository;
        this.redisTemplate = redisTemplate;
    }

    public String normalizeCurrency(String rawCurrency) {
        if (rawCurrency == null || rawCurrency.isBlank()) {
            return "USD";
        }
        String normalized = rawCurrency.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED.contains(normalized)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_CURRENCY",
                    "Currency " + normalized + " is not supported");
        }
        return normalized;
    }

    public Map<String, BigDecimal> getRatesFromUsd() {
        Map<String, BigDecimal> fromRedis = readFromRedis();
        if (!fromRedis.isEmpty()) {
            return fromRedis;
        }

        Map<String, BigDecimal> resolved = new LinkedHashMap<>(DEFAULT_RATES);
        try {
            List<FxRateJpaEntity> rows = repository.findAll();
            for (FxRateJpaEntity row : rows) {
                if (row.getCurrencyCode() != null && row.getRateFromUsd() != null) {
                    resolved.put(row.getCurrencyCode().trim().toUpperCase(Locale.ROOT), row.getRateFromUsd());
                }
            }
            localFallbackCache.putAll(resolved);
            writeToRedis(resolved);
            return resolved;
        } catch (RuntimeException ex) {
            log.warn("FX database lookup failed, using in-memory rates fallback", ex);
            return Map.copyOf(localFallbackCache);
        }
    }

    public BigDecimal convertFromUsd(BigDecimal amountUsd, String targetCurrency) {
        String target = normalizeCurrency(targetCurrency);
        if ("USD".equals(target)) {
            return amountUsd.setScale(2, RoundingMode.HALF_EVEN);
        }
        BigDecimal rate = getRatesFromUsd().getOrDefault(target, DEFAULT_RATES.get(target));
        return amountUsd.multiply(rate).setScale(2, RoundingMode.HALF_EVEN);
    }

    private Map<String, BigDecimal> readFromRedis() {
        if (redisTemplate.isEmpty()) {
            return Map.of();
        }
        try {
            String raw = redisTemplate.get().opsForValue().get(REDIS_FX_KEY);
            if (raw == null || raw.isBlank()) {
                return Map.of();
            }
            Map<String, BigDecimal> parsed = new LinkedHashMap<>();
            for (String entry : raw.split(";")) {
                String[] kv = entry.split("=");
                if (kv.length == 2) {
                    parsed.put(kv[0], new BigDecimal(kv[1]));
                }
            }
            return parsed.isEmpty() ? Map.of() : parsed;
        } catch (RuntimeException ex) {
            log.debug("Redis FX cache read skipped: {}", ex.getMessage());
            return Map.of();
        }
    }

    private void writeToRedis(Map<String, BigDecimal> rates) {
        if (redisTemplate.isEmpty()) {
            return;
        }
        try {
            String encoded = rates.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue().toPlainString())
                    .reduce((a, b) -> a + ";" + b)
                    .orElse("");
            if (!encoded.isEmpty()) {
                redisTemplate.get().opsForValue().set(REDIS_FX_KEY, encoded, REDIS_TTL);
            }
        } catch (RuntimeException ex) {
            log.debug("Redis FX cache write skipped: {}", ex.getMessage());
        }
    }
}
