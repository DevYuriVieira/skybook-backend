package com.skybook.aircraft.domain;

import java.math.BigDecimal;

public enum CabinClass {
    ECONOMY(BigDecimal.ONE),
    PREMIUM_ECONOMY(new BigDecimal("1.45")),
    BUSINESS(new BigDecimal("2.60")),
    FIRST(new BigDecimal("4.50"));

    private final BigDecimal fareMultiplier;

    CabinClass(BigDecimal fareMultiplier) {
        this.fareMultiplier = fareMultiplier;
    }

    public BigDecimal fareMultiplier() {
        return fareMultiplier;
    }
}
