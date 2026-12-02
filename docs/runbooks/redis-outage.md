# Runbook: Redis Outage / Degraded Dependency Mode

## Trigger
- `GET /api/v1/health/dependencies` returns HTTP `200 OK` with `"status": "DEGRADED"` and `"dependencies.redis": "UNHEALTHY"`.
- Or logs contain `"Redis Pub/Sub seat broadcast unavailable, delivering locally"` / `"Redis stream unavailable for outbox event"`.

## Impact
- **Writes remain available**: PostgreSQL row locks enforce seat mutual exclusion, `FxRateService` uses PostgreSQL + `localFallbackCache`, and `RateLimitFilter` falls back to process-local sliding counters.
- **Degraded behavior**: Cross-replica SSE push (`skybook:seat-events`) only reaches clients connected to the mutating replica until Redis recovers.

## Remediation
1. Verify Redis container/pod health and connectivity (`redis-cli ping`).
2. Inspect memory pressure and connection pool saturation (`CONFIG GET maxmemory`, `INFO clients`).
3. Restart/failover Redis and re-check `GET /api/v1/health/dependencies` until `"status": "HEALTHY"`.
