# Runbook: Outbox Dead-Letter Triage

## Trigger
- Alert `SkybookOutboxDeadLettersDetected` fires (`increase(skybook_outbox_dead_lettered_total[5m]) > 0`).

## Investigation
1. Query failed outbox events in PostgreSQL:
   ```sql
   SELECT id, aggregate_type, aggregate_id, event_type, retry_count, created_at
   FROM outbox_events
   WHERE status = 'FAILED'
   ORDER BY created_at DESC;
   ```
2. Correlate `aggregate_id` with logs filtering `[OUTBOX_FALLBACK]` or `"moved to DEAD LETTER"`.

## Remediation
1. Verify downstream `NotificationPort` / Redis Stream health.
2. After resolving root cause, requeue recoverable events atomically:
   ```sql
   UPDATE outbox_events
   SET status = 'PENDING', retry_count = 0
   WHERE id = '<event-uuid>' AND status = 'FAILED';
   ```
3. Confirm `skybook.outbox.published` increments cleanly on the next 10s poll window.
