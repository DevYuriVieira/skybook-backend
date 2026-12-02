# Runbook: High Seat Lock Contention or 429/409 Spikes

## Trigger
- Sudden spike in HTTP `409` (`SEAT_HELD_BY_ANOTHER_USER` / `SEAT_UNAVAILABLE`) or HTTP `429` (`RATE_LIMIT_EXCEEDED`) on `POST /api/v1/flights/{flightId}/seats/hold`, or `SkybookApiLatencyP95Breach`.

## Investigation
1. Verify client traffic source (`X-Forwarded-For` vs direct IP in ingress logs) to distinguish legitimate flash demand from abuse/bot scraping.
2. Check PostgreSQL lock waits on `flight_seat_inventory` and expired-hold cleanup lag:
   ```sql
   SELECT COUNT(*) FROM flight_seat_inventory WHERE status = 'HELD' AND hold_expires_at < NOW();
   ```
3. Inspect Prometheus metric `skybook_sse_active_subscribers` to check active watchers per flight.

## Remediation
- If expired holds are accumulating, verify `SeatHoldExpirationScheduler` and `ReservationExpirationScheduler` 30s cadence.
- If legitimate flash sale traffic is hitting ingress, adjust `SKYBOOK_SEAT_HOLD_TTL_SECONDS` or scale backend replicas behind Nginx (`proxy_buffering off`).
