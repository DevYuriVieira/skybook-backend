# ADR-001: Modular Monolith & ArchUnit Fitness Functions

## Context
Skybook separates bounded contexts (`aircraft`, `airlines`, `airports`, `authentication`, `boardingpasses`, `currency`, `flights`, `notifications`, `passengers`, `payments`, `reservations`, `seats`, `users`, `shared`) inside a single deployable JVM service running on Java 21 Virtual Threads.

## Decision
Enforce strict inward architectural boundaries using automated ArchUnit JUnit 5 tests (`com.skybook.architecture.ArchitectureRulesTest`) executed on every `mvn verify`:
- `..domain..` remains pure Java records/enums/services with zero Spring Web, Jakarta Persistence, `..infrastructure..`, or `..presentation..` dependencies.
- `..presentation..` controllers never invoke `..infrastructure..` directly and never carry `@Transactional`.
- Domain aggregates expose zero public setters.
- Production classes prohibit `@Autowired` field injection and direct `System.out`/`System.err` streams.

## Consequences
- Preserves low operational overhead while keeping each bounded context extractable into an independent service if scaling demands diverge.
- Any architectural drift fails the build before code review.
