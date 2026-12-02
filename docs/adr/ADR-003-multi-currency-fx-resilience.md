# ADR-003: Multi-Currency FX Resilience & Server-Side Settlement

## Context
Displaying localized prices in `USD`, `BRL`, `EUR`, and `GBP` without server-side validation risks currency mismatch, float rounding drift, and client-side double conversion.

## Decision
1. Persist authoritative FX rates from `USD` in PostgreSQL (`V5__preferences_fx_and_principal_scale.sql`, table `fx_rates`).
2. Resolve conversion rates in three tiers inside `FxRateService`: Redis (`skybook:fx:rates`, TTL `15m`) -> PostgreSQL (`SpringDataFxRateRepository`) -> process `ConcurrentHashMap` fallback (`localFallbackCache`).
3. Perform all financial conversions with `BigDecimal` using `RoundingMode.HALF_EVEN` and persist exact settled `totalAmount` + `currency` on each `Reservation`.
4. Reject unsupported currencies explicitly with HTTP `400` (`UNSUPPORTED_CURRENCY`).

## Consequences
- Checkout and profile views render settled amounts verbatim via `formatExactCurrency` rather than re-converting already-settled totals.
- Reads and checkouts survive temporary Redis or PostgreSQL lookup failures using warm fallback rates.
