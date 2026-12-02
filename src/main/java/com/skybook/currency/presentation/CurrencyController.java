package com.skybook.currency.presentation;

import com.skybook.currency.application.FxRateService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/currencies")
public class CurrencyController {

    private final FxRateService fxRateService;

    public CurrencyController(FxRateService fxRateService) {
        this.fxRateService = fxRateService;
    }

    @GetMapping("/rates")
    public ResponseEntity<CurrencyRatesResponse> getRates() {
        CurrencyRatesResponse body = new CurrencyRatesResponse("USD", fxRateService.getRatesFromUsd(), Instant.now());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(body);
    }

    public record CurrencyRatesResponse(String baseCurrency, Map<String, BigDecimal> rates, Instant updatedAt) {
    }
}
