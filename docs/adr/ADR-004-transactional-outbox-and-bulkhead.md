# ADR-004: Transactional Outbox Relay, Bulkhead & Dead-Letter Containment

## Context
Reservation confirmations (`RESERVATION_CONFIRMED`) and cancellations (`RESERVATION_CANCELLED`) must survive downstream notification or broker failures without losing events or causing overlapping scheduler execution.

## Decision
1. Write domain events to PostgreSQL `outbox_events` inside the same ACID transaction as reservation/payment state changes.
2. Relay batches of `50` pending events using `FOR UPDATE SKIP LOCKED` in `OutboxRelayScheduler`.
3. Guard `publishPendingEvents()` with an in-process `AtomicBoolean` bulkhead (`relayBusy`) to prevent overlapping timer invocations.
4. Dispatch via `OutboxEventSink` (`RedisStreamOutboxSink` pushing to `skybook:domain-events` + invoking `NotificationPort`).
5. Retry transient failures up to `MAX_RETRIES = 5` before transitioning poisoned events to `FAILED` (dead-lettered), tracking `skybook.outbox.published`, `skybook.outbox.retried`, and `skybook.outbox.dead_lettered` Micrometer counters.

## Consequences
- Prevents dual-write inconsistencies and overlapping batch processing under GC pauses or broker slowness.
