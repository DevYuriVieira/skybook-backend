package com.skybook.currency.infrastructure;

import com.skybook.currency.domain.FxRate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "fx_rates")
public class FxRateJpaEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", length = 3)
    private String currencyCode;

    @Column(name = "rate_from_usd", nullable = false, precision = 12, scale = 6)
    private BigDecimal rateFromUsd;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FxRateJpaEntity() {
    }

    public FxRate toDomain() {
        return new FxRate(currencyCode, rateFromUsd, updatedAt);
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public BigDecimal getRateFromUsd() {
        return rateFromUsd;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
