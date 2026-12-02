# ADR-002: Distributed Seat Locking & Redis Pub/Sub SSE Mesh

## Context
Holding an aircraft seat (`POST /api/v1/flights/{flightId}/seats/hold`) must prevent double-booking under high concurrent contention while updating cabin seat maps in real time across multiple stateless API replicas behind Nginx.

## Decision
1. **Two-tier seat lock**: Acquire short-lived Redis lease locks per seat via `SeatLockPort`, followed inside `@Transactional` by pessimistic database row locking (`findAndLockByFlightIdAndSeatNumbers`) and expiration verification (`FlightSeat.canBeHeldBy`).
2. **Post-commit SSE mesh**: `SeatEventBroadcaster` defers publication via `TransactionSynchronizationManager.afterCommit()` and broadcasts compact events (`flightId|action|seats|occurredAt`) to Redis Pub/Sub channel `skybook:seat-events`.
3. **Graceful degradation**: If Redis is unreachable, seat correctness falls back cleanly to PostgreSQL row locks (`SELECT FOR UPDATE`), and SSE notifications fall back to local replica emitters while `/api/v1/health/dependencies` reports `DEGRADED`.

## Consequences
- Eliminates phantom seat broadcasts on transaction rollback.
- Allows horizontal pod scaling without sticky SSE sessions.
