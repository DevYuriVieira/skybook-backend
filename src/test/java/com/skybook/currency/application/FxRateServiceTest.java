package com.skybook.currency.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.currency.infrastructure.FxRateJpaEntity;
import com.skybook.currency.infrastructure.SpringDataFxRateRepository;
import com.skybook.shared.exception.DomainException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class FxRateServiceTest {

    @Test
    void usesRedisHitWithoutDbCallsAndRoundsUsdWithHalfEven() {
        SpringDataFxRateRepository repository = mock(SpringDataFxRateRepository.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("skybook:fx:rates")).thenReturn("USD=1.000000;BRL=5.400000;EUR=0.920000");

        FxRateService service = new FxRateService(repository, Optional.of(redisTemplate));

        Map<String, BigDecimal> rates = service.getRatesFromUsd();
        assertThat(rates).containsEntry("BRL", new BigDecimal("5.400000"));
        verify(repository, never()).findAll();

        assertThat(service.convertFromUsd(new BigDecimal("1000.00"), "brl")).isEqualByComparingTo("5400.00");
        assertThat(service.convertFromUsd(new BigDecimal("1000.00"), "EUR")).isEqualByComparingTo("920.00");
        assertThat(service.convertFromUsd(new BigDecimal("123.455"), "USD")).isEqualByComparingTo("123.46");
        assertThat(service.normalizeCurrency(null)).isEqualTo("USD");
        assertThat(service.normalizeCurrency("   ")).isEqualTo("USD");
    }

    @Test
    void loadsFromPostgresOnRedisMissOrMalformedPayloadWarmsCacheAndWritesRedis() {
        SpringDataFxRateRepository repository = mock(SpringDataFxRateRepository.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("skybook:fx:rates"))
                .thenReturn(null)
                .thenReturn("   ")
                .thenReturn("MALFORMED_TOKEN");

        FxRateJpaEntity brlRow = mock(FxRateJpaEntity.class);
        when(brlRow.getCurrencyCode()).thenReturn("brl");
        when(brlRow.getRateFromUsd()).thenReturn(new BigDecimal("5.600000"));

        FxRateJpaEntity nullCodeRow = mock(FxRateJpaEntity.class);
        when(nullCodeRow.getCurrencyCode()).thenReturn(null);
        when(nullCodeRow.getRateFromUsd()).thenReturn(new BigDecimal("1.000000"));

        FxRateJpaEntity nullRateRow = mock(FxRateJpaEntity.class);
        when(nullRateRow.getCurrencyCode()).thenReturn("EUR");
        when(nullRateRow.getRateFromUsd()).thenReturn(null);

        when(repository.findAll())
                .thenReturn(List.of(brlRow, nullCodeRow, nullRateRow))
                .thenReturn(List.of(brlRow))
                .thenThrow(new RuntimeException("Transient DB failure"));

        FxRateService service = new FxRateService(repository, Optional.of(redisTemplate));

        Map<String, BigDecimal> first = service.getRatesFromUsd();
        assertThat(first).containsEntry("BRL", new BigDecimal("5.600000"));
        verify(valueOps).set(
                eq("skybook:fx:rates"),
                argThat(encoded -> encoded.contains("BRL=5.600000") && encoded.contains(";")),
                eq(Duration.ofMinutes(15))
        );

        Map<String, BigDecimal> second = service.getRatesFromUsd();
        assertThat(second).containsEntry("BRL", new BigDecimal("5.600000"));

        Map<String, BigDecimal> warmFallback = service.getRatesFromUsd();
        assertThat(warmFallback).containsEntry("BRL", new BigDecimal("5.600000"));
    }

    @Test
    void loadsDbWhenRedisAbsentAndFallsBackOnDbErrorWhileRejectingUnsupportedCurrency() {
        SpringDataFxRateRepository repository = mock(SpringDataFxRateRepository.class);
        FxRateJpaEntity brlRow = mock(FxRateJpaEntity.class);
        when(brlRow.getCurrencyCode()).thenReturn("BRL");
        when(brlRow.getRateFromUsd()).thenReturn(new BigDecimal("5.300000"));

        when(repository.findAll())
                .thenReturn(List.of(brlRow))
                .thenThrow(new RuntimeException("DB offline"));

        FxRateService service = new FxRateService(repository, Optional.empty());
        assertThat(service.getRatesFromUsd()).containsEntry("BRL", new BigDecimal("5.300000"));

        Map<String, BigDecimal> cached = service.getRatesFromUsd();
        assertThat(cached).containsEntry("BRL", new BigDecimal("5.300000"));

        assertThat(service.convertFromUsd(new BigDecimal("100.00"), "BRL")).isEqualByComparingTo("530.00");
        assertThatThrownBy(() -> service.normalizeCurrency("XYZ"))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("not supported");
    }
}
