-- V5__preferences_fx_and_principal_scale.sql
-- Persists curated onboard dining/ground preferences on reservations and adds FX rates table.

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS meal_preference VARCHAR(40) NOT NULL DEFAULT 'SEASONAL_TASTING',
    ADD COLUMN IF NOT EXISTS ground_privilege VARCHAR(40) NOT NULL DEFAULT 'LOUNGE_ACCESS';

CREATE TABLE IF NOT EXISTS fx_rates (
    currency_code CHAR(3) PRIMARY KEY,
    rate_from_usd NUMERIC(12, 6) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO fx_rates (currency_code, rate_from_usd) VALUES
    ('USD', 1.000000),
    ('BRL', 5.150000),
    ('EUR', 0.920000),
    ('GBP', 0.790000)
ON CONFLICT (currency_code) DO NOTHING;
