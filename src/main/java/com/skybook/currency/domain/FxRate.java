package com.skybook.currency.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record FxRate(String currencyCode, BigDecimal rateFromUsd, Instant updatedAt) {
}
