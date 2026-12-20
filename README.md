# Skybook Backend API

<div align="center">

[![Java 21](https://img.shields.io/badge/Java-21%20LTS-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Virtual Threads](https://img.shields.io/badge/Virtual%20Threads-Project%20Loom-437291?logo=java&logoColor=white)](https://openjdk.org/projects/loom/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16%20Alpine-336791?logo=postgresql&logoColor=white)](#8-postgresql-16-flyway-v1v5--acid-persistence)
[![Redis 7](https://img.shields.io/badge/Redis-7%20Lua%20%26%20Streams-DC382D?logo=redis&logoColor=white)](#9-distributed-concurrency-control--deadlock-prevention)
[![CloudEvents](https://img.shields.io/badge/CloudEvents-v1.0%20CNCF-8A2BE2?logo=cloudevents&logoColor=white)](#12-cncf-cloudevents-v10--json-schema-v7-contracts)
[![Flyway](https://img.shields.io/badge/Flyway-V1--V5%20Migrations-CC0202?logo=flyway&logoColor=white)](#8-postgresql-16-flyway-v1v5--acid-persistence)
[![ArchUnit](https://img.shields.io/badge/ArchUnit-14%20Rules%20Passing-0A66C2)](#4-clean--hexagonal-architecture-and-14-archunit-rules)
[![Tests](https://img.shields.io/badge/Tests-184%20Surefire%20%7C%200%20Warnings-brightgreen?logo=junit5&logoColor=white)](#24-automated-testing-strategy-184-tests)
[![JaCoCo](https://img.shields.io/badge/JaCoCo-95.53%25%20Instr%20%7C%2082.85%25%20Branch-brightgreen)](#25-jacoco-coverage--pitest-mutation-testing-92)
[![PITest](https://img.shields.io/badge/PITest-92%25%20Mutation%20Score-brightgreen)](#25-jacoco-coverage--pitest-mutation-testing-92)
[![AES-256-GCM](https://img.shields.io/badge/PII%20Security-AES--256--GCM%20%26%20HMAC--SHA256-1E293B)](#20-pii-encryption-at-rest-aes-256-gcm--cryptographic-boarding-passes-hmac-sha256)
[![Docker](https://img.shields.io/badge/Docker-ZGC%20Non--Root%20%26%20Compose-2496ED?logo=docker&logoColor=white)](#26-containerized-environment-docker--compose)
[![Quality Gate](https://img.shields.io/badge/Distinguished%20Audit%20v5-0%20Critical%20%7C%200%20High-success)](#33-technical-review--quality-gate-distinguished-audit-v5)

**Modular Monolith Aviation Booking Engine, Distributed Seat Locking & Event-Driven Payment Saga**  
*A Clean & Hexagonal Java 21 + Spring Boot 4.1 REST API engineered for atomic widebody seat-hold concurrency, server-authoritative multi-currency pricing, AES-256-GCM PII encryption at rest, end-to-end idempotency, Transactional Outbox with CloudEvents v1.0, and multi-replica SSE cabin telemetry.*

[🇺🇸 English](#-english) &nbsp;•&nbsp; [🇧🇷 Português](#-português)

</div>

---

<a name="-english"></a>
# 🇺🇸 English

## Executive Engineering Summary

| Area | Skybook Backend Implementation |
|---|---|
| **Architectural Style** | Modular Monolith (**Clean Architecture + Hexagonal Architecture**) organized across **13 bounded domain modules**, enforced at build time by **14 ArchUnit rules** |
| **Runtime & Platform** | **Java 21 LTS** with **Project Loom Virtual Threads** (`spring.threads.virtual.enabled=true`) and **Generational ZGC** (`-XX:+UseZGC -XX:+ZGenerational`) in containers |
| **Framework & Ecosystem** | **Spring Boot 4.1.1** (Spring WebMVC, Spring Data JPA, Spring Security, Spring Data Redis, Actuator, Springdoc OpenAPI 3.2.0) |
| **Relational Persistence** | **PostgreSQL 16 Alpine** + Hibernate + **Flyway Migrations (`V1` through `V5`)** with `hibernate.ddl-auto: validate`, `spring.jpa.open-in-view: false`, and UTC JDBC timezone |
| **Seat Concurrency Control** | Deadlock-free dual-layer locking: **atomic Redis Lua locks** (lexicographically sorted seats + compensating rollback + graceful DB fallback) + **PostgreSQL `FOR UPDATE`** + optimistic `@Version` |
| **Real-Time Cabin SSE Mesh** | **Server-Sent Events** (`GET /api/v1/flights/{id}/seats/stream`) horizontally synchronized across replicas via **Redis Pub/Sub (`skybook:seat-events`)** strictly inside `afterCommit` |
| **Transactional Outbox** | Atomic domain + `outbox_events` persistence in the same ACID transaction; multi-replica polling via `LIMIT :batchSize FOR UPDATE SKIP LOCKED`, `AtomicBoolean` bulkhead, exponential backoff (up to 5 retries), DLQ (`FAILED`), and `RedisStreamOutboxSink` |
| **Event Contracts** | **CNCF CloudEvents v1.0** (`SkybookCloudEvent`) formally validated against **JSON Schema v7** (`src/main/resources/contracts/events/*.json`) |
| **Authoritative Pricing & FX** | 100% server-side calculation (`basePrice × CabinClass + seatExtras`) converted across `USD`, `BRL`, `EUR`, `GBP` (`RoundingMode.HALF_EVEN`) via `FxRateService` with Redis cache, `fx_rates` table, and deterministic local fallback |
| **3-Phase Payment Saga** | `PaymentTransactionCoordinator` keeps external payment gateway I/O strictly outside open JDBC transactions (protecting HikariCP), enforcing DB-unique idempotency and atomic post-approval issuance |
| **Write HTTP Idempotency** | `IdempotencyFilter` scoped by `Principal + Method + URI + Idempotency-Key` (max 128 chars), SHA-256 payload check (`422` on mismatch), in-flight collision guard (`409`), and `Idempotency-Replayed: true` header |
| **Cryptographic Boarding Passes** | **`SKYBOOK-V2`** QR payloads signed and constant-time verified (`MessageDigest.isEqual`) via **HMAC-SHA256** (`BoardingPassSigner`) |
| **Security, PII & Anti-IDOR** | **BCrypt** passwords, stateless **HS256** JWT (`CUSTOMER` / `ADMIN`), **AES-256-GCM PII encryption at rest** (`PiiCryptoConverter`, `enc:v1:`) with masked API output (`*****6543`), and **Anti-IDOR 404 cloaking** |
| **Runtime & Boot Defense** | `RateLimitFilter` (Redis Lua + local fallback, trusted-CIDR `X-Forwarded-For` parsing, HTTP `429` + `Retry-After`) and **production fail-fast guard** (`application-prod.yml` + `ProductionSecurityValidator`) |
| **Error Handling & Sanitization** | Centralized `GlobalExceptionHandler` mapping validation (`400`), malformed JSON (`400`), bad params (`400`), missing headers (`400`), conflicts (`409`), business rules (`422`), and sanitized `500` with `traceId` and **zero SQL/stacktrace leakage** |
| **Tracing & Observability** | **W3C `traceparent`** propagation (`TraceCorrelationFilter` + MDC + `X-Trace-Id`), `/api/v1/health/{live,ready,dependencies}` probes, Micrometer/Prometheus metrics, and **4 versioned SRE alert rules** |
| **Automated Testing** | **184 Surefire tests** (`183` passing, `0` failures, `0` errors, `1` Docker-only Testcontainers skip) · **14 ArchUnit rules** · **0 compiler warnings** (`136` main + `41` test Java sources) |
| **JaCoCo Coverage (Gate &ge; 80%)** | **`95.53%` instructions (`7,526/7,878`) · `82.85%` branches (`459/554`) · `95.40%` lines (`1,598/1,675`)** across `100` classes (including `Jpa*Adapter*` and `*Specifications*`) |
| **PITest Mutation (Gate &ge; 80%)** | **`92%` mutants killed (`235/255`) · `96%` line coverage (`415/434`) · `94%` test strength (`577` runs)** across **15 critical classes** |
| **Containerization & CI/CD** | Non-root Alpine multi-stage Dockerfile (`dev` + `prod` `skybook`), modular `docker-compose.yml` + `docker-compose.dev.yml` (Bind Mount/Watch), and GitHub Actions (`ci.yml`, `cd.yml` with **Trivy OCI image scan** before GHCR push, `performance.yml`) |
| **Technical Governance & SRE** | **4 formal ADRs**, **3 SRE Runbooks** for incident remediation, and **3 reproducible k6 load profiles** |

---

## Table of Contents

<details open>
<summary><b>Click to expand / collapse full table of contents (36 sections)</b></summary>

### Part I: Architecture, Domain & Invariants
- [1. Overview](#1-overview)
- [2. Core Domain Capabilities (13 Modules)](#2-core-domain-capabilities-13-modules)
- [3. System Architecture](#3-system-architecture)
- [4. Clean & Hexagonal Architecture and 14 ArchUnit Rules](#4-clean--hexagonal-architecture-and-14-archunit-rules)
- [5. Domain Model (Aggregates & Value Models)](#5-domain-model-aggregates--value-models)
- [6. Domain State Machines](#6-domain-state-machines)
- [7. Business Rules, Fare Formulas & Dual-Tier Consistency](#7-business-rules-fare-formulas--dual-tier-consistency)

### Part II: Persistence, Concurrency, FX, Outbox & SSE Mesh
- [8. PostgreSQL 16, Flyway V1–V5 & ACID Persistence](#8-postgresql-16-flyway-v1v5--acid-persistence)
- [9. Distributed Concurrency Control & Deadlock Prevention](#9-distributed-concurrency-control--deadlock-prevention)
- [10. Authoritative Multi-Currency FX Engine & Cache Resilience](#10-authoritative-multi-currency-fx-engine--cache-resilience)
- [11. Transactional Outbox, Bulkhead & Delivery Semantics](#11-transactional-outbox-bulkhead--delivery-semantics)
- [12. CNCF CloudEvents v1.0 & JSON Schema v7 Contracts](#12-cncf-cloudevents-v10--json-schema-v7-contracts)
- [13. Real-Time Cabin SSE Mesh (Redis Pub/Sub & Post-Commit)](#13-real-time-cabin-sse-mesh-redis-pubsub--post-commit)
- [14. End-to-End Booking Flow & 3-Phase Payment Saga](#14-end-to-end-booking-flow--3-phase-payment-saga)

### Part III: Idempotency, REST Contracts, Security & Observability
- [15. HTTP Idempotency & Payment Deduplication](#15-http-idempotency--payment-deduplication)
- [16. Failure Scenarios Matrix & Observed Guarantees](#16-failure-scenarios-matrix--observed-guarantees)
- [17. Complete REST API Endpoints Inventory & JSON Examples](#17-complete-rest-api-endpoints-inventory--json-examples)
- [18. Centralized Error Handling & Zero-Leak Sanitization](#18-centralized-error-handling--zero-leak-sanitization)
- [19. Stateless Auth (JWT), RBAC & Anti-IDOR Cloaking](#19-stateless-auth-jwt-rbac--anti-idor-cloaking)
- [20. PII Encryption at Rest (AES-256-GCM) & Cryptographic Boarding Passes (HMAC-SHA256)](#20-pii-encryption-at-rest-aes-256-gcm--cryptographic-boarding-passes-hmac-sha256)
- [21. Runtime Defense: CIDR Rate Limiting & Production Fail-Fast](#21-runtime-defense-cidr-rate-limiting--production-fail-fast)
- [22. W3C Trace Propagation (traceparent), Health Probes, Prometheus Alerts & SLOs](#22-w3c-trace-propagation-traceparent-health-probes-prometheus-alerts--slos)

### Part IV: Quality Gates, Containers, Operations & Technical Appendices
- [23. Repository Structure](#23-repository-structure)
- [24. Automated Testing Strategy (184 Tests)](#24-automated-testing-strategy-184-tests)
- [25. JaCoCo Coverage & PITest Mutation Testing (92%)](#25-jacoco-coverage--pitest-mutation-testing-92)
- [26. Containerized Environment (Docker & Compose)](#26-containerized-environment-docker--compose)
- [27. Complete Technology Stack](#27-complete-technology-stack)
- [28. Getting Started & Local Verification](#28-getting-started--local-verification)
- [29. Configuration & Environment Variables](#29-configuration--environment-variables)
- [30. Architecture Decision Records (ADRs)](#30-architecture-decision-records-adrs)
- [31. SRE Incident Runbooks & Reproducible k6 Profiles](#31-sre-incident-runbooks--reproducible-k6-profiles)
- [32. Architectural Decisions & Deliberate Scope (Anti-Overengineering)](#32-architectural-decisions--deliberate-scope-anti-overengineering)
- [33. Technical Review & Quality Gate (Distinguished Audit v5)](#33-technical-review--quality-gate-distinguished-audit-v5)
- [34. Roadmap & Author](#34-roadmap--author)
- [35. Technical Appendix A — Relational DDL, Indexes & End-to-End cURL Walkthrough](#35-technical-appendix-a--relational-ddl-indexes--end-to-end-curl-walkthrough)
- [36. Technical Appendix B — JSON Schema v7, PromQL Alerts, 15-Class PITest Matrix & JVM Tuning](#36-technical-appendix-b--json-schema-v7-promql-alerts-15-class-pitest-matrix--jvm-tuning)

</details>

---

## 1. Overview

**Skybook Backend API** is the transactional engine behind an international flight discovery, interactive 3D/2D widebody cabin reservation, and cryptographic digital boarding pass platform spanning **16 global hubs** (`HND`, `CDG`, `DXB`, `LHR`, `JFK`, `LAX`, `GRU`, `SIN`, `FCO`, `ZRH`, `SYD`, `LIS`, `DOH`, `RUH`, `AKL`, `OOL`) and two flagship long-haul widebody aircraft: **Airbus A380-800 Prestige** and **Boeing 777-300ER Sovereign**.

Aviation seat inventory and financial checkout flows are among the least forgiving domains in distributed systems engineering. Modeling an airline booking backend as a naive CRUD application fails catastrophically under real concurrency and partial network faults:

1. **Double-Booking Risk Under Premium Seat Contention:** When dozens of travelers click seat `12A` in the same millisecond (or select overlapping pairs like `[12A, 12B]` vs. `[12B, 12A]`), unordered optimistic reads cause both double-booking and relational deadlocks. Skybook eliminates both failure modes through deterministic lexicographical seat sorting, atomic Redis Lua locks (with compensating rollback on partial failure), and PostgreSQL `SELECT ... FOR UPDATE` + optimistic `@Version` protection.
2. **Client-Side Fare & FX Tampering:** No client-submitted price is ever trusted. `CreateReservationUseCase` authoritatively recomputes every reservation total server-side from base fare, `CabinClass` multiplier, seat extra fees, and live/cached `FxRateService` conversion using banker's rounding (`RoundingMode.HALF_EVEN`).
3. **Duplicate Charges & Dual-Write Event Loss:** Automatic network retries or double-clicks at checkout are absorbed by dual idempotency (`IdempotencyFilter` + database `UNIQUE (idempotency_key)`). External payment gateway calls never hold open JDBC transactions (preventing HikariCP pool starvation), while final confirmation commits payment, reservation, booked seats, `SKYBOOK-V2` boarding passes, and the Outbox event inside a single ACID transaction.
4. **PII Exposure & Resource ID Enumeration (IDOR):** Passenger document/passport numbers never hit disk in plaintext: `PiiCryptoConverter` encrypts every record with **AES-256-GCM** and a random 96-bit IV (`enc:v1:`), while all API responses return masked output (`*****6543`). Cross-account access attempts return a uniform `404 Not Found` (Anti-IDOR cloaking), preventing valid UUID enumeration.

---

## 2. Core Domain Capabilities (13 Modules)

| Module | Key Components | Ecosystem Responsibility |
|---|---|---|
| **`authentication`** | `RegisterUserUseCase`, `AuthenticateUserUseCase`, `AuthController` | BCrypt registration, email uniqueness validation, credential verification, and HS256 JWT issuance |
| **`users`** | `UserAccount`, `UserProfileService`, `JpaUserRepositoryAdapter`, `UserController` | Authenticated traveler profile reads and updates (`GET/PUT /api/v1/users/me`) |
| **`airports`** | `Airport`, `AirportQueryService`, `JpaAirportRepositoryAdapter`, `AirportController` | 16 global hubs catalog with fuzzy IATA/city/country search and 5-minute public HTTP cache |
| **`airlines`** | `Airline`, `AirlineJpaEntity` | Operating carrier metadata (IATA code, brand name, and carrier identity) |
| **`aircraft`** | `Aircraft`, `CabinClass`, `AircraftJpaEntity` | Widebody fleet specs (A380-800 / B777-300ER) and cabin fare multipliers (`1.00`, `1.45`, `2.60`, `4.50`) |
| **`flights`** | `FlightInfo`, `FlightSearchService`, `FlightSpecifications`, `JpaFlightRepositoryAdapter`, `FlightController` | Dynamic search by `origin`, `destination`, `date`, `maxPrice`, `maxStops`, `airlineCode`, whitelisted sorting, and pagination |
| **`seats`** | `FlightSeat`, `HoldSeatsUseCase`, `ReleaseSeatsUseCase`, `SeatHoldExpirationScheduler`, `RedisSeatLockAdapter`, `SeatEventBroadcaster`, `SeatController` | 3D/2D cabin map, atomic seat holds with configurable TTL (600s), batch expiration (`SKIP LOCKED`), and multi-replica SSE stream |
| **`reservations`** | `Reservation`, `BookingCodeGenerator`, `CreateReservationUseCase`, `CancelReservationUseCase`, `ReservationExpirationScheduler`, `ReservationController` | Authoritative pricing, onboard preferences (`mealPreference`, `groundPrivilege`), PNR generation (`bookingCode`), cancellation with lock release, and expiration sweeper |
| **`passengers`** | `PassengerAssignment`, `ReservationPassengerJpaEntity` | 1–6 passenger manifest bound to a reservation with transparent AES-256-GCM document encryption |
| **`payments`** | `PaymentRecord`, `ProcessPaymentUseCase`, `PaymentTransactionCoordinator`, `SandboxPaymentGatewayAdapter`, `PaymentController` | 3-phase idempotent payment saga isolating initial lock, external gateway call, and atomic commit |
| **`boardingpasses`** | `BoardingPass`, `IssueBoardingPassesUseCase`, `BoardingPassSigner`, `BoardingPassController` | Deterministic boarding group assignment, `SKYBOOK-V2` HMAC-SHA256 signing, and constant-time verification |
| **`currency`** | `FxRate`, `FxRateService`, `CurrencyController` | Multi-currency conversion (`USD`, `BRL`, `EUR`, `GBP`) with Redis cache, `fx_rates` table, and resilient local fallback |
| **`notifications`** | `NotificationPort`, `LoggingNotificationAdapter` | Hexagonal notification port decoupled from core booking transitions |
| **`shared`** | `TraceCorrelationFilter`, `RateLimitFilter`, `JwtAuthenticationFilter`, `IdempotencyFilter`, `PiiCryptoConverter`, `ProductionSecurityValidator`, `OutboxRelayScheduler`, `RedisStreamOutboxSink`, `SkybookCloudEvent`, `GlobalExceptionHandler`, `HealthController` | Security pipeline, W3C tracing, Outbox Relay, CloudEvents v1.0, health probes, and sanitized error handling |

---

## 3. System Architecture

```mermaid
flowchart TD
    subgraph Ingress ["HTTP Ingress & Security Filter Chain (OncePerRequestFilter)"]
        Client["React 19 SPA / API Client"]
        Trace["TraceCorrelationFilter (W3C traceparent + MDC)"]
        Rate["RateLimitFilter (Redis Lua + Local Fallback + CIDR)"]
        Jwt["JwtAuthenticationFilter (Stateless HS256)"]
        Idem["IdempotencyFilter (Idempotency-Key + SHA-256)"]
    end

    subgraph Core ["Skybook Modular Monolith (13 Hexagonal Modules)"]
        Airports["AirportQueryService + FxRateService"]
        Flights["FlightSearchService + FlightSpecifications"]
        Seats["HoldSeatsUseCase + ReleaseSeatsUseCase"]
        Res["CreateReservationUseCase + CancelReservationUseCase"]
        Pay["ProcessPaymentUseCase + PaymentTransactionCoordinator"]
        Passes["IssueBoardingPassesUseCase + BoardingPassSigner"]
    end

    subgraph Fabric ["ACID Persistence, Locking & Distributed Events"]
        PG[("PostgreSQL 16 (Flyway V1-V5, FOR UPDATE SKIP LOCKED, AES-GCM PII)")]
        RedisLock[("Redis 7 (Lua Seat Locks, Rate Limit & FX Cache)")]
        SseMesh["Redis Pub/Sub (skybook:seat-events) -> SeatEventBroadcaster (SSE)"]
        Outbox["OutboxRelayScheduler (Bulkhead) -> RedisStreamOutboxSink (CloudEvents v1.0)"]
        GW["SandboxPaymentGatewayAdapter (PaymentGatewayPort)"]
    end

    Client -->|"1. HTTP / SSE"| Trace
    Trace -->|"2. X-Trace-Id"| Rate
    Rate -->|"3. Quota OK"| Jwt
    Jwt -->|"4. SecurityContext"| Idem
    Idem -->|"5a. Catalog / FX"| Airports
    Idem -->|"5b. Flight Search"| Flights
    Idem -->|"5c. Hold / Release"| Seats
    Idem -->|"5d. Create / Cancel"| Res
    Idem -->|"5e. Payment Saga"| Pay
    Res -->|"6. Authoritative FX"| Airports
    Pay -->|"7a. Charge Outside Tx"| GW
    Pay -->|"7b. Issue SKYBOOK-V2"| Passes
    Flights -->|"8a. JPA Spec"| PG
    Seats -->|"8b. Lua Lock"| RedisLock
    Seats -->|"8c. FOR UPDATE"| PG
    Seats -->|"8d. afterCommit"| SseMesh
    Res -->|"8e. ACID + PII Enc"| PG
    Pay -->|"8f. ACID + Outbox"| PG
    PG -->|"9. SKIP LOCKED Polling"| Outbox
```

---

## 4. Clean & Hexagonal Architecture and 14 ArchUnit Rules

Architectural purity is enforced as an **executable build invariant** on every `mvn test` run via **14 ArchUnit rules** in [`ArchitectureRulesTest.java`](src/test/java/com/skybook/architecture/ArchitectureRulesTest.java):

```text
  ┌─────────────────────────────────────────────────────────────────────────┐
  │  presentation (*Controller, *Request, *Response)                        │
  │  - HTTP contracts, Bean Validation (@Valid), OpenAPI 3 annotations      │
  │  - Forbidden from accessing ..infrastructure.. directly                 │
  └───────────────────────────────────┬─────────────────────────────────────┘
                                      │ invokes
                                      ▼
  ┌─────────────────────────────────────────────────────────────────────────┐
  │  application (*UseCase, *Service, *Coordinator, *Scheduler)             │
  │  - Use-case orchestration, transaction boundaries, custom metrics       │
  │  - Forbidden from importing ..presentation.. DTOs/Controllers           │
  └───────────────────────────────────┬─────────────────────────────────────┘
                                      │ operates on
                                      ▼
  ┌─────────────────────────────────────────────────────────────────────────┐
  │  domain (Immutable Java Records, Enums, Repository/Gateway Ports)       │
  │  - ZERO Spring, Jakarta Persistence, or Jakarta Servlet dependencies    │
  │  - 100% unit-testable in milliseconds without containers or frameworks  │
  └───────────────────────────────────▲─────────────────────────────────────┘
                                      │ implements Ports
  ┌───────────────────────────────────┴─────────────────────────────────────┐
  │  infrastructure (Jpa*Adapter, SpringData*Repository, *JpaEntity,        │
  │                  RedisSeatLockAdapter, SandboxPaymentGatewayAdapter)    │
  └─────────────────────────────────────────────────────────────────────────┘
```

| # | Architectural Rule | Governance Objective |
|---|---|---|
| **1** | `domain` does not access `org.springframework..` | Preserves a pure domain free from framework coupling |
| **2** | `domain` does not access `jakarta.persistence..` | Prevents JPA/Hibernate annotations from leaking into domain records |
| **3** | `domain` does not access `jakarta.servlet..` | Keeps HTTP transport types out of business logic |
| **4** | `domain` does not depend on `infrastructure` | Guarantees Ports & Adapters dependency inversion |
| **5** | `domain` does not depend on `presentation` | Prevents circular references from domain back to REST |
| **6** | `application` does not depend on `presentation` | Keeps use cases reusable across HTTP, schedulers, and CLI |
| **7** | `presentation` does not access `infrastructure` | Forces all controllers through application use cases/services |
| **8** | `*Controller` classes reside in `..presentation..` | Standardizes HTTP surface discovery |
| **9** | `*JpaEntity` classes reside in `..infrastructure..` | Isolates mutable ORM entities from immutable domain records |
| **10** | `*UseCase` classes reside in `..application..` | Disciplines naming and placement of domain commands |
| **11** | `*Filter` classes extend `OncePerRequestFilter` | Guarantees deterministic single execution per servlet request |
| **12** | `shared.events` does not access `jakarta.persistence..` | Keeps CloudEvents contracts portable without ORM coupling |
| **13** | `shared.events` does not access `jakarta.servlet..` | Prevents web context coupling in asynchronous event envelopes |
| **14** | No field injection (`@Autowired` on fields) | Mandates explicit constructor injection for immutability & testability |

---

## 5. Domain Model (Aggregates & Value Models)

```mermaid
classDiagram
    class FlightInfo {
        +UUID id
        +String flightNumber
        +String airlineCode
        +String aircraftModel
        +String originCode
        +String destinationCode
        +Instant departureTime
        +Instant arrivalTime
        +BigDecimal basePrice
        +String currency
        +int stops
        +FlightStatus status
        +priceForCabin(CabinClass) BigDecimal
    }

    class CabinClass {
        <<enumeration>>
        ECONOMY
        PREMIUM_ECONOMY
        BUSINESS
        FIRST
        +priceMultiplier() BigDecimal
        +boardingGroup() String
    }

    class FlightSeat {
        +UUID id
        +UUID flightId
        +String seatNumber
        +CabinClass cabinClass
        +SeatStatus status
        +UUID heldByUserId
        +Instant holdExpiresAt
        +BigDecimal extraPrice
        +effectiveStatus(Instant) SeatStatus
        +canBeHeldBy(UUID, Instant) boolean
    }

    class Reservation {
        +UUID id
        +String bookingCode
        +UUID userId
        +UUID flightId
        +ReservationStatus status
        +BigDecimal totalAmount
        +String currency
        +String mealPreference
        +String groundPrivilege
        +Instant expiresAt
        +isExpiredAt(Instant) boolean
        +canBeCancelled() boolean
    }

    class PassengerAssignment {
        +UUID id
        +String seatNumber
        +String fullName
        +String documentNumber
        +LocalDate birthDate
        +String nationality
    }

    class PaymentRecord {
        +UUID id
        +UUID reservationId
        +String idempotencyKey
        +BigDecimal amount
        +String currency
        +PaymentStatus status
        +String providerReference
        +Instant createdAt
    }

    class BoardingPass {
        +UUID id
        +UUID reservationId
        +String bookingCode
        +String passengerName
        +String seatNumber
        +String boardingGroup
        +String gate
        +String qrPayload
    }

    FlightInfo "1" --> "many" FlightSeat : cabin inventory
    FlightSeat --> CabinClass : classifies fare
    FlightInfo "1" --> "many" Reservation : reservations
    Reservation "1" *-- "1..6" PassengerAssignment : manifest
    Reservation "1" --> "0..many" PaymentRecord : idempotent attempts
    Reservation "1" --> "0..6" BoardingPass : issues SKYBOOK-V2
```

---

## 6. Domain State Machines

### Seat Inventory Lifecycle (`FlightSeat`)
```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD : HoldSeatsUseCase (Redis Lua + FOR UPDATE)
    HELD --> HELD : Renewal by same owner
    HELD --> AVAILABLE : ReleaseSeatsUseCase or TTL expiry (600s)
    HELD --> BOOKED : PaymentTransactionCoordinator Phase 3 (ACID)
    BOOKED --> AVAILABLE : CancelReservationUseCase (atomic release)
```

### Reservation Lifecycle (`Reservation`)
```mermaid
stateDiagram-v2
    [*] --> AWAITING_PAYMENT : CreateReservationUseCase (authoritative fare + AES-GCM PII)
    AWAITING_PAYMENT --> CONFIRMED : Payment SUCCEEDED (issues SKYBOOK-V2 + Outbox)
    AWAITING_PAYMENT --> EXPIRED : ReservationExpirationScheduler (TTL elapsed)
    AWAITING_PAYMENT --> CANCELLED : CancelReservationUseCase (pre-payment cancel)
    CONFIRMED --> CANCELLED : CancelReservationUseCase (releases seats + Outbox)
    EXPIRED --> [*]
    CANCELLED --> [*]
```

---

## 7. Business Rules, Fare Formulas & Dual-Tier Consistency

```text
  Tier 1 — Application & Domain Layer (Fail-Fast / Rich Semantics)
  ├── HoldSeatsUseCase: normalizes, deduplicates & sorts seats; verifies effectiveStatus(now) & ownership
  ├── CreateReservationUseCase: requires 1..6 passengers, caller-owned active holds, authoritative fare + FX
  ├── CancelReservationUseCase: enforces Anti-IDOR (owner or ADMIN) & cancellable status before lock release
  └── PaymentTransactionCoordinator: prevents duplicate charges & blocks expired/cancelled reservations pre-gateway
                                       │
                                       ▼
  Tier 2 — PostgreSQL 16 & Redis 7 (Physical ACID Guarantees)
  ├── Atomic Redis Lua SET NX EX per seat (skybook:seat-lock:{flightId}:{seatNumber})
  ├── SELECT ... FOR UPDATE on flight_seat_inventory & reservations + optimistic @Version
  ├── UNIQUE constraints on users.email, reservations.booking_code, (flight_id, seat_number), payments.idempotency_key
  └── Single ACID commit unifying Payment + Reservation + Seats + BoardingPasses + OutboxEvent
```

$$\text{Total}_{C} = \text{round}_{\text{HALF\_EVEN}}\!\left(\left(\sum_{i=1}^{n} \left(P_{\text{base}} \cdot M_i + E_i\right)\right) \cdot R_{\text{USD}\to C},\; 2\right)$$

- **`CabinClass` Multipliers:** `ECONOMY = 1.00`, `PREMIUM_ECONOMY = 1.45`, `BUSINESS = 2.60`, `FIRST = 4.50`.
- **Deterministic Boarding Groups:** `FIRST` &rarr; Group 1, `BUSINESS` &rarr; Group 2, `PREMIUM_ECONOMY` &rarr; Group 3, `ECONOMY` &rarr; Group 4.
- **Post-Creation Price Lock:** Once stored as `AWAITING_PAYMENT`, `totalAmount` and `currency` remain immutable so mid-checkout FX fluctuations never alter the charged total.

---

## 8. PostgreSQL 16, Flyway V1–V5 & ACID Persistence

| Migration | File | Relational Scope & Indexes |
|---|---|---|
| **V1** | `V1__init_schema.sql` | Core ACID tables (`users`, `airports`, `airlines`, `aircraft`, `seat_layouts`, `flights`, `flight_seat_inventory`, `reservations`, `reservation_passengers`, `payments`, `boarding_passes`), UUID PKs, FKs, and `UNIQUE` constraints |
| **V2** | `V2__seed_demo_inventory.sql` | Initial scheduled flights and Airbus A380-800 Prestige cabin maps |
| **V3** | `V3__staff_scale_catalog_and_outbox.sql` | `outbox_events` table (`status`, `retry_count`, `next_attempt_at`, `payload`, `traceparent`), polling indexes, and route expansion |
| **V4** | `V4__expand_global_hubs_and_b777_inventory.sql` | Expansion to **16 global hubs** (`DOH`, `RUH`, `AKL`, `OOL`, etc.) and full **Boeing 777-300ER Sovereign** cabin inventory |
| **V5** | `V5__preferences_fx_and_principal_scale.sql` | `fx_rates` table, `meal_preference` / `ground_privilege` columns on reservations, and selective batch sweeper indexes |

```sql
SELECT *
FROM outbox_events
WHERE status = 'PENDING'
  AND next_attempt_at <= :now
ORDER BY created_at ASC
LIMIT :batchSize
FOR UPDATE SKIP LOCKED;
```

In addition, `JpaFlightRepositoryAdapter.searchScheduled` applies the cross-driver `toUuid(Object raw)` helper (`UUID`, `byte[16]`, `String`) so native projections work identically on PostgreSQL 16 and H2 (`MODE=PostgreSQL`).

---

## 9. Distributed Concurrency Control & Deadlock Prevention

1. **Lexicographical Anti-Deadlock Ordering:** Requests such as `["12B", "12A"]` and `["12A", "12B"]` are normalized, deduplicated, and sorted lexicographically to `["12A", "12B"]` before acquiring any lock — eliminating circular wait deadlocks in both Redis and PostgreSQL.
2. **Atomic Lua Locking (`RedisSeatLockAdapter`):** Key `skybook:seat-lock:{flightId}:{seatNumber}` stores `{userId}` with TTL `600s`:

```lua
local current = redis.call('GET', KEYS[1])
if not current or current == ARGV[1] then
  redis.call('SET', KEYS[1], ARGV[1], 'EX', tonumber(ARGV[2]))
  return 1
end
return 0
```

3. **Compensating Rollback & Graceful DB Fallback:** Any partial acquisition failure releases previously locked seats via ownership-checked Lua `DEL`. If Redis is unreachable, `skybook.seat_lock.redis_fallback` increments and PostgreSQL `SELECT ... FOR UPDATE` + `@Version` enforces strict zero double-booking.

---

## 10. Authoritative Multi-Currency FX Engine & Cache Resilience

`FxRateService` powers both `GET /api/v1/currencies/rates` and authoritative reservation pricing across `USD`, `BRL`, `EUR`, and `GBP`:
- **Tier 1 (Redis 7):** Sub-millisecond cached lookup.
- **Tier 2 (PostgreSQL `fx_rates`):** Durable persisted rate table seeded in `V5`.
- **Tier 3 (Deterministic Local Fallback):** Keeps checkout resilient during cache degradation without cascading failures.
- **Financial Precision:** 100% `BigDecimal` arithmetic with `RoundingMode.HALF_EVEN` (zero `double`/`float`).

---

## 11. Transactional Outbox, Bulkhead & Delivery Semantics

```text
❌ ANTI-PATTERN (Dual-Write Hazard):
   1. COMMIT reservation CONFIRMED in PostgreSQL
   2. XADD to Redis Streams -> CRASH / NETWORK TIMEOUT
   Result: Reservation committed, downstream consumers permanently miss the event!

✅ IMPLEMENTED PATTERN (Atomic Transactional Outbox):
   1. BEGIN TRANSACTION (PostgreSQL 16)
      - UPDATE reservations SET status = 'CONFIRMED'
      - UPDATE flight_seat_inventory SET status = 'BOOKED'
      - INSERT INTO boarding_passes (...)
      - INSERT INTO outbox_events (id, event_type, payload, traceparent, status = 'PENDING', retry_count = 0)
      COMMIT  <-- Strict ACID atomicity
   2. OutboxRelayScheduler (AtomicBoolean Bulkhead + LIMIT 50 FOR UPDATE SKIP LOCKED)
      - Publishes CloudEvent v1.0 via OutboxEventSink (RedisStreamOutboxSink)
      - Success -> UPDATE status = 'PUBLISHED', published_at = NOW()
      - Failure -> retry_count++, exponential backoff; after 5 attempts -> status = 'FAILED' (DLQ)
```

`OutboxRelayScheduler` guards each replica with a non-blocking `AtomicBoolean` bulkhead and records `skybook.outbox.{published,retried,dead_lettered}` counters.

---

## 12. CNCF CloudEvents v1.0 & JSON Schema v7 Contracts

All Outbox events wrap `SkybookCloudEvent` validated continuously against `src/main/resources/contracts/events/`:
- `reservation-confirmed-v1.json` (`com.skybook.reservation.confirmed.v1`)
- `reservation-cancelled-v1.json` (`com.skybook.reservation.cancelled.v1`)
- `seat-status-changed-v1.json` (`com.skybook.seat.status.changed.v1`)

```json
{
  "id": "e6f4a8c0-9b1e-4b3a-8d7c-21f9e3a4b5c6",
  "source": "/skybook/reservations",
  "type": "com.skybook.reservation.confirmed.v1",
  "specversion": "1.0",
  "time": "2026-11-22T18:30:12.410Z",
  "correlationId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
  "data": {
    "reservationId": "7d9c2a10-4b23-4d91-9e12-1a2b3c4d5e6f",
    "bookingCode": "SKB9X4K2",
    "flightId": "11111111-2222-3333-4444-555555555555",
    "currency": "BRL",
    "totalAmount": 6840.50,
    "confirmedAt": "2026-11-22T18:30:12.405Z"
  }
}
```

---

## 13. Real-Time Cabin SSE Mesh (Redis Pub/Sub & Post-Commit)

```mermaid
flowchart LR
    Tx["ACID Transaction (Hold / Book / Cancel on Replica A)"] -->|"afterCommit()"| Sync["TransactionSynchronizationManager"]
    Sync -->|"PUBLISH skybook:seat-events"| PubSub[("Redis 7 Pub/Sub")]
    PubSub -->|"Instant Fan-out"| PodA["Replica A: SeatEventBroadcaster"]
    PubSub -->|"Instant Fan-out"| PodB["Replica B: SeatEventBroadcaster"]
    PodA -->|"SSE text/event-stream"| BrowserA["Connected Travelers (Pod A)"]
    PodB -->|"SSE text/event-stream"| BrowserB["Connected Travelers (Pod B)"]
```

- Events are emitted strictly inside `TransactionSynchronization.afterCommit()`, preventing phantom seat updates on transaction rollback.
- Disconnected `SseEmitter` instances are evicted automatically and tracked via `skybook.sse.active_subscribers`.

---

## 14. End-to-End Booking Flow & 3-Phase Payment Saga

`PaymentTransactionCoordinator` never holds a JDBC transaction open during external gateway HTTP I/O, protecting HikariCP from thread starvation under downstream latency:

```mermaid
sequenceDiagram
    autonumber
    actor Traveler as Traveler
    participant API as Skybook API
    participant Redis as Redis 7 (Locks & Pub/Sub)
    participant PG as PostgreSQL 16
    participant GW as SandboxPaymentGatewayAdapter
    participant Outbox as OutboxRelayScheduler

    Traveler->>API: POST /api/v1/flights/{id}/seats/hold (Idempotency-Key)
    API->>Redis: Atomic Lua lock (sorted seats, TTL 600s)
    API->>PG: SELECT ... FOR UPDATE & mark HELD
    API->>Redis: Publish HELD event (afterCommit)
    API-->>Traveler: 200 OK (holdExpiresAt)

    Traveler->>API: POST /api/v1/reservations (currency=BRL, preferences, passengers)
    API->>PG: Authoritative fare + FX + AES-GCM enc:v1: PII + save AWAITING_PAYMENT
    API-->>Traveler: 201 Created (bookingCode, masked PII)

    Traveler->>API: POST /api/v1/payments (Required Idempotency-Key)
    Note over API,PG: Phase 1 (Short JDBC Tx): lock reservation, check idempotency_key, insert Payment PENDING
    API->>PG: BEGIN -> Lock Reservation + INSERT Payment(PENDING) -> COMMIT
    Note over API,GW: Phase 2 (Outside JDBC Tx): External I/O without holding HikariCP connection
    API->>GW: charge(amount, currency, simulateOutcome)
    alt Payment Approved
        GW-->>API: APPROVED (providerReference)
        Note over API,PG: Phase 3 (Atomic Tx): confirm everything + Outbox
        API->>PG: BEGIN -> Payment SUCCEEDED + Reservation CONFIRMED + Seats BOOKED + BoardingPasses SKYBOOK-V2 + Outbox PENDING -> COMMIT
        API->>Redis: Publish BOOKED event (afterCommit)
        API-->>Traveler: 200 OK (status: SUCCEEDED)
    else Payment Declined
        GW-->>API: DECLINED
        API->>PG: BEGIN -> Payment FAILED (preserves hold for retry) -> COMMIT
        API-->>Traveler: 200 OK (status: FAILED)
    end

    Outbox->>PG: SELECT ... LIMIT 50 FOR UPDATE SKIP LOCKED
    Outbox->>Redis: XADD CloudEvent v1.0 to Redis Stream
    Outbox->>PG: UPDATE outbox_events SET status = 'PUBLISHED'
```

---

## 15. HTTP Idempotency & Payment Deduplication

```mermaid
flowchart TD
    Req["Mutating Request (POST / PUT / PATCH / DELETE)"] --> IsPay{"URI is /api/v1/payments?"}
    IsPay -->|"Yes"| DbIdem["Delegate to PaymentTransactionCoordinator (PostgreSQL UNIQUE idempotency_key)"]
    IsPay -->|"No"| HasKey{"Idempotency-Key Header Present?"}
    HasKey -->|"No"| Pass["Execute handler normally"]
    HasKey -->|"Yes"| ValidKey{"Length between 1 and 128 chars?"}
    ValidKey -->|"No"| Err400["400 BAD_REQUEST (INVALID_IDEMPOTENCY_KEY)"]
    ValidKey -->|"Yes"| Lookup["Composite Key: Principal + Method + URI + Key"]
    Lookup --> State{"Cache State?"}
    State -->|"In-Flight (Concurrent)"| Err409["409 CONFLICT (IDEMPOTENCY_IN_PROGRESS)"]
    State -->|"Completed & SHA-256 Body Mismatch"| Err422["422 UNPROCESSABLE_CONTENT (IDEMPOTENCY_PAYLOAD_MISMATCH)"]
    State -->|"Completed & Matching SHA-256"| Replay["Replay Original Status/Body + Header Idempotency-Replayed: true"]
    State -->|"New"| Exec["Execute Handler -> Store if status < 500; release slot on 5xx/exception"]
```

- **Safe Transient Error Recovery:** If the server returns `5xx` or throws an unexpected exception during handling, the idempotency slot is immediately released so the client can safely retry with the same `Idempotency-Key`.
- **Cross-User Isolation:** Because the authenticated `Principal` is embedded in the composite key, one traveler can never replay another traveler's cached response even if they guess the key.

---

## 16. Failure Scenarios Matrix & Observed Guarantees

| # | Failure Scenario | Expected Behavior | Proven Skybook Guarantee |
|---|---|---|---|
| **1** | **PostgreSQL unavailable** | `/api/v1/health/live` stays `200`; `/api/v1/health/ready` returns `503`; writes fail sanitized | Zero SQL/credential leaks; orchestrator removes pod from traffic without crash-looping |
| **2** | **Redis unavailable during Seat Hold** | Graceful degradation without halting bookings | `RedisSeatLockAdapter` increments `skybook.seat_lock.redis_fallback` and delegates exclusion to PostgreSQL `FOR UPDATE` |
| **3** | **Redis unavailable during FX lookup** | Pricing continues uninterrupted | `FxRateService` seamlessly falls back to `fx_rates` table / deterministic local rates |
| **4** | **100–200 travelers click the same seat simultaneously** | Strictly 1 winner; all others receive `409 Conflict` | Proven by `HighContentionConcurrencyStressTest` and `ConcurrentSeatBookingIntegrationTest` |
| **5** | **Reversed seat pair (`[12A,12B]` vs `[12B,12A]`)** | Zero distributed or relational deadlock | Lexicographical seat sorting before acquiring any Redis or PostgreSQL lock |
| **6** | **Retry of `POST /api/v1/payments` with same `Idempotency-Key`** | No duplicate gateway charge | `PaymentTransactionCoordinator` returns original record without duplicating passes or Outbox events |
| **7** | **Reuse of `Idempotency-Key` with modified body** | Explicit semantic conflict rejection | `IdempotencyFilter` checks SHA-256 body hash and returns HTTP `422` (`IDEMPOTENCY_PAYLOAD_MISMATCH`) |
| **8** | **Continuous `RedisStreamOutboxSink` failure** | Reservation remains intact; zero event loss | Exponential backoff up to 5 attempts followed by auditable `FAILED` (DLQ) transition + Prometheus alert |
| **9** | **Malformed JSON, invalid path UUID, or missing header** | Client error `400 Bad Request` (never `500`) | `GlobalExceptionHandler` maps `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, and `MissingRequestHeaderException` |
| **10** | **Cross-account access to another traveler's reservation/pass (IDOR)** | Blocked without revealing ID existence | Uniform HTTP `404 Not Found` (Anti-IDOR cloaking), verified by `MultiUserSecurityGateIntegrationTest` |
| **11** | **Tampered `SKYBOOK-V2` QR code or JWT token** | Immediate cryptographic rejection | Constant-time HMAC-SHA256 verification (`BoardingPassSigner`) and HS256 validation (`JwtTokenService`) |
| **12** | **Production deploy (`prod` profile) without strong `JWT_SECRET`** | Immediate boot abort (*fail-fast*) | `ProductionSecurityValidator` (`@Profile("prod")`) fails if secret is blank, `< 32` bytes, or contains `change-me` |

---

## 17. Complete REST API Endpoints Inventory & JSON Examples

### Authentication & Profile
| Method | Route | Auth / Role | Idempotency | Description | Status |
|---|---|---|:---:|---|:---:|
| `POST` | `/api/v1/auth/register` | Public | Optional | Register traveler (BCrypt) and issue HS256 JWT | `201` |
| `POST` | `/api/v1/auth/login` | Public | Optional | Authenticate credentials and return access token | `200` |
| `GET` | `/api/v1/users/me` | JWT | Safe | Retrieve authenticated traveler profile | `200` |
| `PUT` | `/api/v1/users/me` | JWT | Optional | Update authenticated traveler profile | `200` |

### Catalog, FX & Flights
| Method | Route | Auth / Role | Idempotency | Description | Status |
|---|---|---|:---:|---|:---:|
| `GET` | `/api/v1/airports?q=` | Public | Safe | List or search 16 global hubs (`Cache-Control` 5m) | `200` |
| `GET` | `/api/v1/currencies/rates` | Public | Safe | FX rates from USD (`USD`, `BRL`, `EUR`, `GBP`) | `200` |
| `GET` | `/api/v1/flights` | Public | Safe | Dynamic search (`origin`, `destination`, `date`, `maxPrice`, `maxStops`, `airlineCode`, `sort`, pagination) | `200` |
| `GET` | `/api/v1/flights/{flightId}` | Public | Safe | Full flight details, aircraft spec, and cabin fares | `200` |

### Seats & SSE Mesh
| Method | Route | Auth / Role | Idempotency | Description | Status |
|---|---|---|:---:|---|:---:|
| `GET` | `/api/v1/flights/{flightId}/seats` | Public / JWT | Safe | Live 3D/2D cabin seat map (A380-800 / B777-300ER) | `200` |
| `GET` | `/api/v1/flights/{flightId}/seats/stream` | Public | Safe | Real-time `text/event-stream` (SSE) cabin updates | `200` |
| `POST` | `/api/v1/flights/{flightId}/seats/hold` | JWT | Optional | Acquire atomic temporary hold on 1–6 seats | `200` |
| `DELETE` | `/api/v1/flights/{flightId}/seats/hold` | JWT | Safe | Release active holds owned by authenticated user | `204` |

### Reservations, Payments & Boarding Passes
| Method | Route | Auth / Role | Idempotency | Description | Status |
|---|---|---|:---:|---|:---:|
| `POST` | `/api/v1/reservations` | JWT | Optional | Create server-priced `AWAITING_PAYMENT` reservation with encrypted PII | `201` |
| `GET` | `/api/v1/reservations` | JWT | Safe | List authenticated traveler's reservations | `200` |
| `GET` | `/api/v1/reservations/{reservationId}` | JWT | Safe | Retrieve reservation (Anti-IDOR `404` for third parties; `ADMIN` override) | `200` |
| `POST` | `/api/v1/reservations/{reservationId}/cancel` | JWT | Optional | Cancel reservation, release seats/locks, and enqueue Outbox event | `200` |
| `POST` | `/api/v1/payments` | JWT | **Required** | Execute 3-phase idempotent sandbox payment saga | `200` |
| `GET` | `/api/v1/boarding-passes` | JWT | Safe | List traveler's issued digital boarding passes | `200` |
| `GET` | `/api/v1/boarding-passes/reservation/{id}` | JWT | Safe | List boarding passes for a specific reservation | `200` |
| `POST` | `/api/v1/boarding-passes/verify` | JWT | Optional | Verify `SKYBOOK-V2` HMAC-SHA256 QR signature | `200` |

### Health, Telemetry & OpenAPI
| Method | Route | Access | Description |
|---|---|---|---|
| `GET` | `/api/v1/health/live` | Public | Lightweight JVM liveness probe |
| `GET` | `/api/v1/health/ready` | Public | PostgreSQL readiness probe |
| `GET` | `/api/v1/health/dependencies` | Public | Granular PostgreSQL + Redis diagnostics (`UP` / `DEGRADED`) |
| `GET` | `/actuator/prometheus` | Operational | Prometheus metrics endpoint |
| `GET` | `/swagger-ui.html` & `/v3/api-docs` | Dev (Disabled in `prod`) | Interactive OpenAPI 3 documentation |

### Concrete HTTP Payload Examples
```json
{
  "flightId": "11111111-2222-3333-4444-555555555555",
  "currency": "BRL",
  "mealPreference": "KAISEN_TASTING",
  "groundPrivilege": "CHAUFFEUR_TRANSFER",
  "passengers": [
    {
      "seatNumber": "12A",
      "fullName": "Elena Rostova",
      "documentNumber": "BR987654321",
      "birthDate": "1992-06-14",
      "nationality": "BR"
    }
  ]
}
```

```json
{
  "id": "9f8e7d6c-5b4a-3210-fedc-ba9876543210",
  "reservationId": "7d9c2a10-4b23-4d91-9e12-1a2b3c4d5e6f",
  "status": "SUCCEEDED",
  "amount": 6840.50,
  "currency": "BRL",
  "providerReference": "sbx_pay_8a7b6c5d4e3f"
}
```

---

## 18. Centralized Error Handling & Zero-Leak Sanitization

[`GlobalExceptionHandler.java`](src/main/java/com/skybook/shared/exception/GlobalExceptionHandler.java) normalizes every exception into a deterministic JSON envelope (`timestamp`, `status`, `code`, `message`, `traceId`, `fieldErrors`):

| Exception | HTTP Status | Error Code | Behavior |
|---|:---:|---|---|
| `MethodArgumentNotValidException` / `ConstraintViolationException` | `400` | `VALIDATION_ERROR` | Structured field-level constraint violations |
| `HttpMessageNotReadableException` | `400` | `INVALID_REQUEST_BODY` | Rejects malformed JSON without firing 5xx alerts |
| `MethodArgumentTypeMismatchException` | `400` | `INVALID_PARAMETER` | Rejects invalid UUID, enum, or typed path/query param |
| `MissingRequestHeaderException` | `400` | `MISSING_HEADER` | Identifies missing mandatory HTTP header |
| `UnauthorizedException` / `BadCredentialsException` | `401` | `UNAUTHORIZED` | Invalid credentials or expired/tampered JWT |
| `AccessDeniedException` | `403` | `FORBIDDEN` | Insufficient role for administrative action |
| `ResourceNotFoundException` | `404` | `NOT_FOUND` | Missing resource or Anti-IDOR cloaked record |
| `ConflictException` / `ObjectOptimisticLockingFailureException` | `409` | `CONFLICT` | Seat collision, duplicate email, or optimistic lock clash |
| `BusinessRuleException` | `422` | `BUSINESS_RULE_VIOLATION` | Domain invariant violation |
| `Exception` (fallback) | `500` | `INTERNAL_ERROR` | Opaque message with `traceId` for server log correlation |

```json
{
  "timestamp": "2026-11-22T18:35:00.114Z",
  "status": 400,
  "code": "INVALID_PARAMETER",
  "message": "Invalid value for parameter 'flightId'",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "fieldErrors": []
}
```

> [!IMPORTANT]
> **Zero-Leak Sanitization Policy:** No HTTP response ever exposes Java stack traces, JDBC/PostgreSQL messages, table names, passwords, or key material. Deep investigation relies solely on correlating `traceId` in structured MDC logs.

---

## 19. Stateless Auth (JWT), RBAC & Anti-IDOR Cloaking

```mermaid
sequenceDiagram
    autonumber
    actor Alice as Traveler Alice (CUSTOMER)
    actor Mallory as Traveler Mallory (CUSTOMER)
    participant API as Skybook API (Security + Anti-IDOR)
    participant DB as PostgreSQL 16

    Alice->>API: POST /api/v1/auth/login
    API->>DB: Verify BCrypt password hash
    API-->>Alice: 200 OK (HS256 JWT, role=CUSTOMER)

    Alice->>API: GET /api/v1/reservations/{aliceResId} (Bearer Alice)
    API->>DB: Fetch reservation & verify owner == Alice
    API-->>Alice: 200 OK (Masked PII: *****6543)

    Mallory->>API: GET /api/v1/reservations/{aliceResId} (Bearer Mallory)
    API->>DB: Fetch reservation -> owner != Mallory and role != ADMIN
    API-->>Mallory: 404 Not Found (Anti-IDOR cloaking: hides UUID existence)
```

---

## 20. PII Encryption at Rest (AES-256-GCM) & Cryptographic Boarding Passes (HMAC-SHA256)

- **Transparent PII Encryption at Rest (`PiiCryptoConverter`):** `AES/GCM/NoPadding` with 256-bit key, 128-bit auth tag, and unique random 96-bit `SecureRandom` IV per write (`enc:v1:<Base64>`). All API responses return masked values (`*****4321`).
- **Cryptographic Boarding Passes (`BoardingPassSigner`):** `SKYBOOK-V2|<bookingCode>|<seatNumber>|<flightNumber>|<hmacSha256Hex>` verified in constant time via `MessageDigest.isEqual`.

---

## 21. Runtime Defense: CIDR Rate Limiting & Production Fail-Fast

| Protected Route | Limit | Window | Exceeded Response |
|---|:---:|:---:|---|
| `POST /api/v1/auth/login` | `10 req` | `60s` | `429 Too Many Requests` + `Retry-After: 60` + `X-RateLimit-*` |
| `POST /api/v1/auth/register` | `6 req` | `60s` | `429 Too Many Requests` + `Retry-After: 60` + `X-RateLimit-*` |
| `POST /api/v1/flights/*/seats/hold` | `20 req` | `60s` | `429 Too Many Requests` + `Retry-After: 60` + `X-RateLimit-*` |

- `RateLimitFilter` honors `X-Forwarded-For` strictly from trusted proxy CIDRs and falls back cleanly to local in-memory windows if Redis is unreachable.
- Activating `--spring.profiles.active=prod` loads `application-prod.yml` (disabling Swagger/OpenAPI and default secrets) and runs `ProductionSecurityValidator`, aborting startup immediately if `JWT_SECRET` is blank, `< 32` bytes, or contains `change-me`.

---

## 22. W3C Trace Propagation (`traceparent`), Health Probes, Prometheus Alerts & SLOs

```mermaid
sequenceDiagram
    autonumber
    actor SPA as React 19 Frontend
    participant Filter as TraceCorrelationFilter
    participant UseCase as PaymentTransactionCoordinator
    participant DB as PostgreSQL (outbox_events)
    participant Relay as OutboxRelayScheduler
    participant Stream as Redis Streams

    SPA->>Filter: POST /api/v1/payments (traceparent: 00-<traceId>-<spanId>-01)
    Filter->>Filter: Parse W3C traceparent -> MDC.put("traceId", ...)
    Filter->>UseCase: Execute saga with traceId in context
    UseCase->>DB: Persist OutboxEvent with traceparent
    Filter-->>SPA: 200 OK (Header X-Trace-Id: <traceId>)
    Relay->>DB: Poll PENDING batch (SKIP LOCKED)
    Relay->>Stream: Publish SkybookCloudEvent with identical traceparent
```

| Alert | Severity | PromQL Expression | SRE Action |
|---|:---:|---|---|
| `SkybookOutboxDeadLettersDetected` | `critical` | `increase(skybook_outbox_dead_lettered_total[5m]) > 0` | Execute `outbox-dead-letter-triage.md` |
| `SkybookHigh5xxErrorRate` | `critical` | `SERVER_ERROR` ratio > `1%` over 5m for 2m | Inspect `traceId` & PostgreSQL health |
| `SkybookApiLatencyP95Breach` | `warning` | `histogram_quantile(0.95, ...)` > `250ms` for 5m | Check lock contention & FX cache hit ratio |
| `SkybookSseSubscriberSpike` | `warning` | `skybook_sse_active_subscribers > 5000` for 3m | Scale out backend replicas behind Nginx |

| Service / Flow | SLI | 30-Day SLO Target | Monthly Error Budget |
|---|---|---|---|
| **Synchronous API Availability** | Non-`5xx` response ratio | &ge; 99.9% | 0.10% (~43.2 min/month) |
| **Search & Seat Hold Latency** | P95 on `/api/v1/flights/**` | &le; 250 ms | 5% of samples > 250 ms |
| **Outbox Relay Lag** | `created_at` &rarr; `published_at` | &le; 5.0 s (P95) | 0 untriaged DLQ events |

---

## 23. Repository Structure

```text
skybook-backend/
├── .github/workflows/          # ci.yml, cd.yml (GHCR), performance.yml
├── docs/
│   ├── adr/                    # ADR-001 through ADR-004
│   ├── alerts/                 # prometheus-skybook-alerts.yml (4 SRE alerts)
│   └── runbooks/               # 3 SRE operational runbooks
├── load-tests/                 # 3 k6 profiles (baseline, ratelimit-burst, seat-contention)
├── monitoring/                 # prometheus.yml
├── src/
│   ├── main/java/com/skybook/  # 136 Java 21 sources (13 modules + shared)
│   ├── main/resources/
│   │   ├── application.yml
│   │   ├── application-prod.yml
│   │   ├── contracts/events/   # 3 JSON Schemas v7 (CloudEvents v1.0)
│   │   └── db/migration/       # Flyway V1__ through V5__
│   └── test/java/com/skybook/  # 41 test suites (184 tests + 14 ArchUnit rules)
├── .dockerignore               # Excludes target/, .git/, .env and logs from Docker context
├── .env.example
├── Dockerfile                  # Multi-stage Java 21 (dev + prod ZGC non-root skybook)
├── docker-compose.yml          # PG16 + Redis7 + fullstack & observability profiles
├── docker-compose.dev.yml      # Full-stack dev override (Bind Mount + Hot Reload + Compose Watch)
├── pom.xml                     # Spring Boot 4.1.1, JaCoCo >= 80%, PITest >= 80%
└── README.md
```

---

## 24. Automated Testing Strategy (184 Tests)

```text
Verified Results (Maven Surefire + ArchUnit + javac Java 21):
  javac Compilation:           136 main + 41 test sources -> 0 WARNINGS
  ArchUnit:                    14 / 14 architectural rules PASSING
  Full Surefire Suite:         Tests run: 184, Failures: 0, Errors: 0, Skipped: 1*
  Status:                      BUILD SUCCESS (100% of runnable tests passing)
```

*\*Transparency on `Skipped: 1`: [`ConcurrentSeatBookingIntegrationTest.java`](src/test/java/com/skybook/integration/ConcurrentSeatBookingIntegrationTest.java) runs real PostgreSQL 16 + Redis 7 contention via Testcontainers — it automatically skips locally when Docker is stopped and executes in full in CI.*

| Test Category | Representative Suites | Guarantees Verified |
|---|---|---|
| **Architecture (ArchUnit)** | `ArchitectureRulesTest` | 14 hexagonal isolation, layer placement, and domain purity rules |
| **CloudEvents v1.0 Contracts** | `CloudEventContractTest` | Strict envelope conformance against all 3 JSON Schema v7 files |
| **Full-Context E2E (`@SpringBootTest` + MockMvc)** | `FullBookingLifecycleE2EIntegrationTest`, `SkybookApplicationContextIntegrationTest` | Complete H2 (`MODE=PostgreSQL`) journey: Register &rarr; Login &rarr; Search &rarr; Hold &rarr; Reserve &rarr; Idempotent Pay &rarr; Verify `SKYBOOK-V2` &rarr; Cancel |
| **JPA Persistence & Specifications** | `JpaPersistenceAndSpecificationsIntegrationTest` | Real SQL (`LIMIT ... FOR UPDATE SKIP LOCKED`), `FlightSpecifications`, portable `toUuid`, and `PiiCryptoConverter` |
| **Multi-User Security & Anti-IDOR** | `MultiUserSecurityGateIntegrationTest`, `ProductionSecurityValidatorTest` | Cross-user 404 cloaking, `ADMIN` override, invalid JWT rejection, and `prod` fail-fast guard |
| **Crypto Fuzzing & White-Box** | `PiiAndCryptoFuzzWhiteBoxTest`, `AllDomainModelsWhiteBoxTest`, `BookingUseCasesDeepWhiteBoxTest`, `IdempotencyFilterWhiteBoxTest` | AES-256-GCM (random IVs, tamper detection), HMAC-SHA256, domain invariants, and HTTP idempotency filter |
| **HTTP Black-Box & Boundaries** | `ControllerBoundaryMatrixBlackBoxTest`, `GlobalExceptionHandlerTest` | Malformed JSON (`400`), bad UUID/enum (`400`), missing headers (`400`), sanitized `401`/`403`/`404`/`409`/`422`/`500` |
| **Virtual Threads Concurrency & Chaos** | `HighContentionConcurrencyStressTest`, `ChaosAndFailureInjectionSuiteTest`, `ConcurrentSeatBookingIntegrationTest` | 100–200 Virtual Threads racing on one seat/key, injected Redis/Sink/Gateway failures, retries, and Outbox DLQ |

---

## 25. JaCoCo Coverage & PITest Mutation Testing (92%)

| JaCoCo Counter (`100` classes analyzed, adapters included) | Covered / Total | Verified Ratio | Gate |
|---|---|:---:|:---:|
| **Instructions** | `7,526 / 7,878` | **`95.53%`** | &ge; 80% PASS |
| **Branches** | `459 / 554` | **`82.85%`** | &ge; 80% PASS |
| **Lines** | `1,598 / 1,675` | **`95.40%`** | &ge; 80% PASS |

```text
Verified PITest Results (15 Critical Classes):
  Mutated Line Coverage:       96% (415 / 434 lines)
  Mutation Coverage:           92% (235 / 255 mutants killed)   [Gate >= 80%: PASS]
  Test Strength:               94% (235 / 249 covered killed)
  Test Executions:             577 runs (2.26 tests per mutation)
```

---

## 26. Containerized Environment (Docker & Compose)

```mermaid
graph TD
    subgraph DockerHost ["Docker Compose Network (Skybook Stack)"]
        FE["frontend (:3000 -> :80) [profile: fullstack]"]
        BE["backend (:8080 -> :8080, ZGC, non-root skybook) [profile: fullstack]"]
        PG[("postgres:16-alpine (:5432)")]
        RD[("redis:7-alpine AOF (:6379)")]
        PROM["prometheus:v2.55.1 (:9090) [profile: observability]"]
    end

    FE -->|"/api/* proxy + SSE buffering off"| BE
    BE -->|"depends_on: service_healthy"| PG
    BE -->|"depends_on: service_healthy"| RD
    PROM -->|"scrape /actuator/prometheus"| BE
    PG --- VolPG[("Volume: skybook_pgdata")]
    RD --- VolRD[("Volume: skybook_redisdata")]
```

---

## 27. Complete Technology Stack

| Component | Project Version | Ecosystem Purpose |
|---|---|---|
| **Language & JVM** | Java 21 LTS (Virtual Threads + ZGC) | Lightweight Project Loom concurrency, immutable records, sub-ms GC |
| **HTTP & DI Framework** | Spring Boot 4.1.1 | WebMVC, Data JPA, Security, Data Redis, Validation, Actuator |
| **Relational Database** | PostgreSQL 16-alpine | ACID persistence, `FOR UPDATE SKIP LOCKED`, constraints, indexes |
| **Schema Migrations** | Flyway (`V1`–`V5`) | Deterministic, auditable schema evolution (`ddl-auto: validate`) |
| **Cache, Locks & Streams** | Redis 7-alpine (`--appendonly yes`) | Atomic Lua locks, rate limiting, FX cache, SSE Pub/Sub, Redis Streams |
| **JWT Authentication** | JJWT 0.12.6 | Stateless HS256 signing & verification |
| **API Documentation** | Springdoc OpenAPI 3.2.0 | OpenAPI 3 spec (`/v3/api-docs`) & Swagger UI (disabled in `prod`) |
| **Metrics & Alerting** | Micrometer + Prometheus 2.55.1 | JVM, HikariCP, HTTP, and custom Skybook operational meters |
| **Testing & Architecture** | JUnit 5, Mockito, Testcontainers, H2, ArchUnit 1.4.0 | 184 multi-layer tests and 14 architectural rules |
| **Coverage & Mutation** | JaCoCo 0.8.12 & PITest 1.16.1 | Automated coverage (`95.53%`) and mutation (`92%`) quality gates |

---

## 28. Getting Started & Local Verification

```bash
# 1. Start local PostgreSQL 16 and Redis 7
docker compose up -d

# 2. Run API locally (Flyway runs V1..V5 automatically)
mvn spring-boot:run

# 3. Run full quality pipeline: compile + 184 tests + 14 ArchUnit + JaCoCo >= 80%
mvn clean verify

# 4. Run PITest mutation testing across 15 critical classes (gate >= 80%)
mvn test-compile -Pmutation "-Djacoco.skip=true" org.pitest:pitest-maven:mutationCoverage

# 5. Start full containerized stack (Backend + Frontend + Prometheus)
docker compose --profile fullstack --profile observability up --build

# 6. Start full-stack dev stack with Bind Mount + Hot Reload (Vite HMR + Spring Boot + Compose Watch)
docker compose --profile fullstack -f docker-compose.yml -f docker-compose.dev.yml up --build
# Or with Compose Watch (auto sync+restart on Java src/ & instant Vite HMR on React src/):
docker compose --profile fullstack -f docker-compose.yml -f docker-compose.dev.yml watch
```

---

## 29. Configuration & Environment Variables

| Variable | Local Default (`application.yml`) | `prod` Profile (`application-prod.yml`) | Description |
|---|---|---|---|
| `SERVER_PORT` | `8080` | `8080` | HTTP listener port |
| `POSTGRES_HOST` / `PORT` / `DB` | `localhost` / `5432` / `skybook` | Required | PostgreSQL 16 target |
| `POSTGRES_USER` / `PASSWORD` | `skybook` / `skybook_dev_password` | Required | PostgreSQL credentials |
| `REDIS_HOST` / `PORT` | `localhost` / `6379` | Required | Redis 7 host and port |
| `JWT_SECRET` | Dev placeholder | **Required (&ge; 32 bytes, fail-fast)** | Key material for HS256 JWT, HMAC QR, and AES-GCM PII |
| `JWT_EXPIRATION_SECONDS` | `3600` | Configurable | Access token TTL in seconds |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | **Required** | Allowed frontend origins |
| `SKYBOOK_SEAT_HOLD_TTL_SECONDS` | `600` | Configurable | Temporary seat hold TTL (10 min default) |

> [!CAUTION]
> Credentials in `.env.example` and `application.yml` are strictly for local development. In production, activate `SPRING_PROFILES_ACTIVE=prod` and inject secrets via a managed vault; `ProductionSecurityValidator` aborts JVM startup immediately on weak or placeholder secrets.

---

## 30. Architecture Decision Records (ADRs)

| ADR | Title | Status | Architectural Guarantee |
|---|---|---:|---|
| [ADR-001](docs/adr/ADR-001-modular-monolith-and-archunit.md) | Modular Monolith & ArchUnit | Accepted | Strict 13-module isolation with zero inter-service RPC overhead |
| [ADR-002](docs/adr/ADR-002-distributed-seat-locking-and-sse-mesh.md) | Distributed Seat Locking & SSE Mesh | Accepted | Sorted Lua locks + DB fallback + post-commit Pub/Sub |
| [ADR-003](docs/adr/ADR-003-multi-currency-fx-resilience.md) | Multi-Currency FX Resilience | Accepted | Authoritative server-side FX with Redis cache and local fallback |
| [ADR-004](docs/adr/ADR-004-transactional-outbox-and-bulkhead.md) | Transactional Outbox & Bulkhead | Accepted | Zero dual-write, `SKIP LOCKED`, bulkhead, and DLQ |

---

## 31. SRE Incident Runbooks & Reproducible k6 Profiles

| Runbook | Trigger / Symptom | Primary Remediation |
|---|---|---|
| [`outbox-dead-letter-triage.md`](docs/runbooks/outbox-dead-letter-triage.md) | `SkybookOutboxDeadLettersDetected` (`FAILED`) | Inspect CloudEvent payload, verify Redis Streams sink, and replay safely |
| [`redis-outage.md`](docs/runbooks/redis-outage.md) | `/health/dependencies` `DEGRADED` or `redis_fallback` spikes | Confirm DB lock/FX continuity, restore Redis, and verify SSE Pub/Sub recovery |
| [`seat-lock-contention.md`](docs/runbooks/seat-lock-contention.md) | `409 Conflict` spikes or elevated P95 on `/seats/hold` | Inspect per-flight contention, tune hold TTL, and monitor HikariCP saturation |

Reproducible k6 scripts under `load-tests/`: [`k6-skybook-baseline.js`](load-tests/k6-skybook-baseline.js) · [`k6-skybook-ratelimit-burst.js`](load-tests/k6-skybook-ratelimit-burst.js) · [`k6-skybook-seat-contention.js`](load-tests/k6-skybook-seat-contention.js). *(Honesty note: k6 scripts are provided for live execution; no synthetic RPS numbers are fabricated in this README.)*

---

## 32. Architectural Decisions & Deliberate Scope (Anti-Overengineering)

- **Why Modular Monolith instead of Microservices?** All 13 modules have compile/test-verified boundaries via 14 ArchUnit rules, local ACID transactions, and zero internal RPC latency.
- **Why Outbox + Redis Streams instead of Kafka?** Delivers atomic persistence, decoupled event delivery, and CNCF CloudEvents v1.0 JSON Schema v7 contracts without operating a multi-broker Kafka cluster.
- **Why Spring MVC + Virtual Threads (Project Loom) instead of WebFlux?** Clean imperative code, readable stacktraces, full JPA/Flyway compatibility, and high I/O concurrency without reactive complexity.
- **Why Sandbox Gateway & Seeded Inventory?** `PaymentGatewayPort` and `FlightRepositoryPort` are clean hexagonal ports ready for real Stripe/GDS adapters while keeping demo environments deterministic and PCI-free.

---

## 33. Technical Review & Quality Gate (Distinguished Audit v5)

```text
==================================================================
          SKYBOOK BACKEND — DISTINGUISHED AUDIT v5 GATE
==================================================================
  COMPILER WARNINGS:    0 (136 main + 41 test Java 21 sources)
  ARCHUNIT RULES:       14 / 14 PASSING
  SUREFIRE TESTS:       184 RUN (183 PASSED, 0 FAILED, 1 DOCKER SKIP)
  JACOCO COVERAGE:      95.53% INSTR | 82.85% BRANCH | 95.40% LINES
  PITEST MUTATION:      92% KILLED (235/255) | 94% TEST STRENGTH
  CRITICAL / HIGH:      0 / 0
  STATUS:               VERIFIED / PRODUCTION-READY ARCHITECTURE
==================================================================
```

### Real Production Bugs Discovered & Eliminated in Audit v5
1. **Native SQL Clause Order (`FOR UPDATE SKIP LOCKED LIMIT N`):** Fixed to `LIMIT :batchSize FOR UPDATE SKIP LOCKED` across `SpringDataOutboxRepository`, `SpringDataReservationRepository`, and `SpringDataSeatInventoryRepository`.
2. **Cross-Driver UUID Projection Cast (`ClassCastException: [B`):** Replaced raw cast with portable `toUuid(Object raw)` in `JpaFlightRepositoryAdapter` supporting `UUID`, `byte[16]`, and `String`.
3. **HTTP `400` Mapping for Malformed Inputs & Zero Spring 7 Warnings:** Added explicit handlers in `GlobalExceptionHandler` and updated `IdempotencyFilter` to `HttpStatus.UNPROCESSABLE_CONTENT`.

---

## 34. Roadmap & Author

- [x] Hexagonal Modular Monolith (13 modules) enforced by 14 ArchUnit rules.
- [x] Distributed Redis Lua locks + PostgreSQL `FOR UPDATE` fallback + post-commit SSE Pub/Sub mesh.
- [x] Transactional Outbox (`LIMIT ... FOR UPDATE SKIP LOCKED`), bulkhead, DLQ, and CloudEvents v1.0 JSON Schema v7.
- [x] AES-256-GCM PII encryption, `SKYBOOK-V2` HMAC-SHA256 signing, Anti-IDOR 404, and `ProductionSecurityValidator`.
- [x] Verified Quality Gates: 184 Surefire tests, JaCoCo 95.53% (adapters included), PITest 92% across 15 critical classes.
- [ ] Native OTLP span export to Jaeger/Tempo for multi-service topologies.
- [ ] Optional production Stripe PaymentIntents and GDS (Amadeus/Sabre) adapters behind existing hexagonal ports.

**Author:** Yuri Vieira  
**GitHub:** [https://github.com/DevYuriVieira](https://github.com/DevYuriVieira)

---

## 35. Technical Appendix A — Relational DDL, Indexes & End-to-End cURL Walkthrough

### 35.1 Core Physical Schema Excerpts (PostgreSQL 16)

```sql
CREATE TABLE flight_seat_inventory (
    id                UUID PRIMARY KEY,
    flight_id         UUID NOT NULL REFERENCES flights(id),
    seat_number       VARCHAR(8) NOT NULL,
    cabin_class       VARCHAR(32) NOT NULL,
    status            VARCHAR(16) NOT NULL, -- AVAILABLE | HELD | BOOKED
    held_by_user_id   UUID REFERENCES users(id),
    hold_expires_at   TIMESTAMPTZ,
    extra_price       NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    version           BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_flight_seat UNIQUE (flight_id, seat_number)
);

CREATE INDEX idx_seat_inventory_hold_expiry
    ON flight_seat_inventory (status, hold_expires_at)
    WHERE status = 'HELD';

CREATE TABLE payments (
    id                 UUID PRIMARY KEY,
    reservation_id     UUID NOT NULL REFERENCES reservations(id),
    idempotency_key    VARCHAR(128) NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    currency           VARCHAR(3) NOT NULL,
    status             VARCHAR(16) NOT NULL, -- PENDING | SUCCEEDED | FAILED
    provider_reference VARCHAR(128),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payments_idempotency UNIQUE (idempotency_key)
);

CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY,
    aggregate_type  VARCHAR(64) NOT NULL,
    aggregate_id    UUID NOT NULL,
    event_type      VARCHAR(128) NOT NULL,
    payload         TEXT NOT NULL,
    traceparent     VARCHAR(128),
    status          VARCHAR(16) NOT NULL, -- PENDING | PUBLISHED | FAILED
    retry_count     INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ
);

CREATE INDEX idx_outbox_pending_poll
    ON outbox_events (status, next_attempt_at, created_at)
    WHERE status = 'PENDING';
```

### 35.2 Complete `curl` Walkthrough (Registration to `SKYBOOK-V2` Verification)

```bash
# 1. Register traveler and capture HS256 JWT
curl -s -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Elena Rostova","email":"elena@skybook.aero","password":"StrongPassword!2026"}'

# 2. Search scheduled flights (Sao Paulo GRU -> Tokyo HND)
curl -s "http://localhost:8080/api/v1/flights?origin=GRU&destination=HND&sort=priceAsc&page=0&size=10"

# 3. Inspect cabin seat map
curl -s "http://localhost:8080/api/v1/flights/<FLIGHT_ID>/seats"

# 4. Acquire atomic seat hold with Idempotency-Key and W3C traceparent
curl -s -X POST "http://localhost:8080/api/v1/flights/<FLIGHT_ID>/seats/hold" \
  -H "Authorization: Bearer <JWT>" \
  -H "Idempotency-Key: hold-elena-12A-001" \
  -H "traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01" \
  -H "Content-Type: application/json" \
  -d '{"seatNumbers":["12A"]}'

# 5. Create reservation with authoritative BRL pricing and onboard preferences
curl -s -X POST http://localhost:8080/api/v1/reservations \
  -H "Authorization: Bearer <JWT>" \
  -H "Idempotency-Key: res-elena-12A-001" \
  -H "Content-Type: application/json" \
  -d '{
    "flightId":"<FLIGHT_ID>",
    "currency":"BRL",
    "mealPreference":"KAISEN_TASTING",
    "groundPrivilege":"CHAUFFEUR_TRANSFER",
    "passengers":[{"seatNumber":"12A","fullName":"Elena Rostova","documentNumber":"BR987654321","birthDate":"1992-06-14","nationality":"BR"}]
  }'

# 6. Execute 3-phase idempotent payment saga
curl -s -X POST http://localhost:8080/api/v1/payments \
  -H "Authorization: Bearer <JWT>" \
  -H "Content-Type: application/json" \
  -d '{"reservationId":"<RESERVATION_ID>","idempotencyKey":"pay-elena-12A-001","simulateOutcome":"APPROVE"}'

# 7. Verify SKYBOOK-V2 HMAC-SHA256 signature & inspect dependency health
curl -s -X POST http://localhost:8080/api/v1/boarding-passes/verify \
  -H "Authorization: Bearer <JWT>" \
  -H "Content-Type: application/json" \
  -d '{"qrPayload":"SKYBOOK-V2|SKB9X4K2|12A|SB801|<HMAC_HEX>"}'

curl -s http://localhost:8080/api/v1/health/dependencies
```

---

## 36. Technical Appendix B — JSON Schema v7, PromQL Alerts, 15-Class PITest Matrix & JVM Tuning

### 36.1 CNCF CloudEvents v1.0 JSON Schema (`reservation-confirmed-v1.json`)
```json
{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "title": "SkybookReservationConfirmedV1",
  "type": "object",
  "required": ["id", "source", "type", "specversion", "time", "data"],
  "properties": {
    "id": { "type": "string" },
    "source": { "type": "string" },
    "type": { "type": "string", "const": "com.skybook.reservation.confirmed.v1" },
    "specversion": { "type": "string", "const": "1.0" },
    "time": { "type": "string" },
    "correlationId": { "type": ["string", "null"] },
    "traceparent": { "type": ["string", "null"] },
    "data": {
      "type": "object",
      "required": ["reservationId", "bookingCode", "flightId", "currency", "totalAmount", "confirmedAt"],
      "properties": {
        "reservationId": { "type": "string" },
        "bookingCode": { "type": "string" },
        "flightId": { "type": "string" },
        "currency": { "type": "string" },
        "totalAmount": { "type": "number" },
        "confirmedAt": { "type": "string" }
      }
    }
  }
}
```

### 36.2 Versioned Prometheus Rules (`docs/alerts/prometheus-skybook-alerts.yml`)
```yaml
groups:
  - name: skybook-sre-alerts
    rules:
      - alert: SkybookOutboxDeadLettersDetected
        expr: increase(skybook_outbox_dead_lettered_total[5m]) > 0
        for: 1m
        labels: { severity: critical, service: skybook-backend }
      - alert: SkybookHigh5xxErrorRate
        expr: >
          (sum(rate(http_server_requests_seconds_count{application="skybook-backend",outcome="SERVER_ERROR"}[5m]))
          / clamp_min(sum(rate(http_server_requests_seconds_count{application="skybook-backend"}[5m])), 0.001)) > 0.01
        for: 2m
        labels: { severity: critical, service: skybook-backend }
      - alert: SkybookApiLatencyP95Breach
        expr: histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{application="skybook-backend"}[5m])) by (le)) > 0.25
        for: 5m
        labels: { severity: warning, service: skybook-backend }
      - alert: SkybookSseSubscriberSpike
        expr: skybook_sse_active_subscribers{application="skybook-backend"} > 5000
        for: 3m
        labels: { severity: warning, service: skybook-backend }
```

### 36.3 Complete 15-Class PITest Mutation Matrix (`92%` Mutants Killed)
| # | Target Class (`-Pmutation`) | Hardened Logic | Critical Mutants Eliminated |
|---:|---|---|---|
| 1 | `FxRateService` | Multi-currency FX, Redis cache & fallback | Multiplication/division, `HALF_EVEN` rounding, null fallback |
| 2 | `BoardingPassSigner` | `SKYBOOK-V2` HMAC-SHA256 signing & verify | 1-bit tamper, delimiters, constant-time equality |
| 3 | `FlightInfo` | `priceForCabin(CabinClass)` calculation | Decimal scale, base fare multiplication |
| 4 | `FlightSeat` | `effectiveStatus(now)` & `canBeHeldBy(user, now)` | Exact expiration boundaries (`<=` vs `<`), ownership |
| 5 | `CabinClass` | Multipliers & boarding groups | Exact mapping across 4 cabins (`1.00`, `1.45`, `2.60`, `4.50`) |
| 6 | `Reservation` | `isExpiredAt(now)` & `canBeCancelled()` | Legal vs illegal state transitions |
| 7 | `BookingCodeGenerator` | PNR code generation | Length, unambiguous alphabet, non-null output |
| 8 | `OutboxRelayScheduler` | `AtomicBoolean` bulkhead, retries & DLQ (`FAILED`) | DLQ transition strictly on 5th retry, custom metrics |
| 9 | `TraceCorrelationFilter` | W3C `traceparent` parsing, MDC & `X-Trace-Id` | Trace fallback generation, `MDC.clear()` in `finally` |
| 10 | `PiiCryptoConverter` | AES-256-GCM (`enc:v1:`) round-trip encryption | Unique random IVs, GCM auth-tag tamper rejection |
| 11 | `JwtTokenService` | HS256 JWT issuance & parsing | Expiration, subject/role claims, tampered signatures |
| 12 | `RateLimitFilter` | Per-route quotas, trusted CIDR & HTTP `429` | 10/6/20 req/min thresholds, `Retry-After`, local fallback |
| 13 | `IdempotencyFilter` | Principal-scoped cache, SHA-256, `409`/`422`/replay | `/payments` bypass, `5xx` slot release, `Idempotency-Replayed` |
| 14 | `SkybookCloudEvent` | CNCF CloudEvents v1.0 envelope factory | Mandatory `specversion`, `type`, `source`, `traceparent` |
| 15 | `SandboxPaymentGatewayAdapter` | Deterministic approve/decline simulator | Exact `APPROVE` vs `DECLINE` mapping & provider reference |

### 36.4 JVM Runtime Tuning, HikariCP & CI/CD Pipeline
```mermaid
flowchart LR
    PR["Push / Pull Request"] --> CI_SVC["CI Services: PostgreSQL 16 + Redis 7"]
    CI_SVC --> MVN["mvn clean verify (184 Tests + 14 ArchUnit + JaCoCo >= 80%)"]
    MVN --> TRIVY["Trivy Security Scan (FS & Dependencies)"]
    TRIVY --> CD["cd.yml: Multi-Stage Docker Build (Java 21 ZGC) -> GHCR"]
    CD --> PERF["performance.yml: Reproducible k6 Profiles"]
```

- **Project Loom Virtual Threads (`spring.threads.virtual.enabled=true`):** Supports thousands of concurrent SSE connections and I/O-bound requests with minimal per-thread memory footprint.
- **Generational ZGC (`-XX:+UseZGC -XX:+ZGenerational`):** Enabled in `Dockerfile` `ENTRYPOINT` for sub-millisecond GC pauses.
- **HikariCP (`maximum-pool-size: 20`, `minimum-idle: 5`, `connection-timeout: 5000`):** Paired with `open-in-view: false` and the 3-Phase Payment Saga so JDBC connections are never held during external HTTP I/O.

---

<a name="-português"></a>
# 🇧🇷 Português

## Resumo Executivo de Engenharia

| Área | Implementação no Skybook Backend |
|---|---|
| **Estilo Arquitetural** | Monólito Modular (**Clean Architecture + Arquitetura Hexagonal**) estruturado em **13 módulos de domínio**, blindado em tempo de build por **14 regras ArchUnit** |
| **Runtime & Plataforma** | **Java 21 LTS** com **Project Loom Virtual Threads** (`spring.threads.virtual.enabled=true`) e **Generational ZGC** (`-XX:+UseZGC -XX:+ZGenerational`) em produção containerizada |
| **Framework & Ecossistema** | **Spring Boot 4.1.1** (Spring WebMVC, Spring Data JPA, Spring Security, Spring Data Redis, Actuator, Springdoc OpenAPI 3.2.0) |
| **Persistência Relacional** | **PostgreSQL 16 Alpine** + Hibernate + **Migrações Flyway (`V1` a `V5`)** com `hibernate.ddl-auto: validate`, `spring.jpa.open-in-view: false` e timezone JDBC `UTC` |
| **Controle de Concorrência de Assentos** | Travamento em duas camadas livre de deadlocks: **locks atômicos Lua no Redis** (assentos ordenados lexicograficamente + rollback compensatório + fallback gracioso para DB) + **PostgreSQL `FOR UPDATE`** + `@Version` otimista |
| **Malha SSE em Tempo Real** | **Server-Sent Events** (`GET /api/v1/flights/{id}/seats/stream`) sincronizados horizontalmente entre múltiplas réplicas via **Redis Pub/Sub (`skybook:seat-events`)** disparado estritamente em `afterCommit` |
| **Transactional Outbox** | Persistência atômica de domínio + tabela `outbox_events` na mesma transação ACID; varredura multi-réplica com `LIMIT :batchSize FOR UPDATE SKIP LOCKED`, bulkhead `AtomicBoolean`, backoff exponencial (até 5 tentativas), DLQ (`FAILED`) e `RedisStreamOutboxSink` |
| **Contratos de Eventos** | **CNCF CloudEvents v1.0** (`SkybookCloudEvent`) validados automaticamente contra **JSON Schema v7** (`src/main/resources/contracts/events/*.json`) |
| **Precificação & Câmbio Autoritativo** | Cálculo 100% server-side (`basePrice × CabinClass + seatExtras`) com conversão multi-moeda (`USD`, `BRL`, `EUR`, `GBP`, arredondamento `RoundingMode.HALF_EVEN`) via `FxRateService` com cache Redis, tabela `fx_rates` e fallback determinístico local |
| **Saga de Pagamento em 3 Fases** | `PaymentTransactionCoordinator` isola I/O do gateway externo fora de transações JDBC abertas (protegendo HikariCP), garantindo idempotência por chave única no banco e emissão atômica pós-aprovação |
| **Idempotência HTTP de Escrita** | `IdempotencyFilter` com escopo `Principal + Method + URI + Idempotency-Key` (máx. 128 chars), hash SHA-256 do payload (`422` em divergência), proteção contra concorrência em voo (`409`) e cabeçalho `Idempotency-Replayed: true` |
| **Cartões de Embarque Criptográficos** | Payloads QR **`SKYBOOK-V2`** assinados e verificados em tempo constante (`MessageDigest.isEqual`) via **HMAC-SHA256** (`BoardingPassSigner`) |
| **Segurança, PII & Anti-IDOR** | Senhas **BCrypt**, JWT **HS256** stateless (`CUSTOMER` / `ADMIN`), **criptografia AES-256-GCM em repouso** (`PiiCryptoConverter`, prefixo `enc:v1:`) com mascaramento na API (`*****6543`) e **Anti-IDOR 404 cloaking** |
| **Defesa de Runtime & Boot** | `RateLimitFilter` (Redis Lua + fallback local, parsing seguro de `X-Forwarded-For` por CIDR, HTTP `429` + `Retry-After`) e **fail-fast de produção** (`application-prod.yml` + `ProductionSecurityValidator`) |
| **Tratamento de Erros & Sanitização** | `GlobalExceptionHandler` mapeando validação (`400`), JSON malformado (`400`), parâmetros inválidos (`400`), headers ausentes (`400`), conflitos (`409`), regras de negócio (`422`) e `500` sanitizado com `traceId` e **zero vazamento de SQL/stacktrace** |
| **Rastreamento & Observabilidade** | Propagação **W3C `traceparent`** (`TraceCorrelationFilter` + MDC + `X-Trace-Id`), sondas `/api/v1/health/{live,ready,dependencies}`, métricas Micrometer/Prometheus e **4 regras de alerta SRE** versionadas |
| **Testes Automatizados** | **184 testes Surefire** (`183` aprovados, `0` falhas, `0` erros, `1` skip Docker-only Testcontainers) · **14 regras ArchUnit** · **0 warnings de compilação** (`136` fontes main + `41` suítes de teste) |
| **Cobertura JaCoCo (Gate &ge; 80%)** | **`95.53%` instruções (`7.526/7.878`) · `82.85%` branches (`459/554`) · `95.40%` linhas (`1.598/1.675`)** sobre `100` classes (incluindo `Jpa*Adapter*` e `*Specifications*`) |
| **Mutação PITest (Gate &ge; 80%)** | **`92%` mutantes mortos (`235/255`) · `96%` cobertura nas mutadas (`415/434`) · `94%` test strength (`577` runs)** sobre **15 classes críticas** |
| **Containerização & CI/CD** | Dockerfile multi-stage Alpine não-root (`dev` + `prod` `skybook`), `docker-compose.yml` + `docker-compose.dev.yml` (Bind Mount/Watch) e pipelines GitHub Actions (`ci.yml`, `cd.yml` com **scan Trivy na imagem OCI** antes do push no GHCR, `performance.yml`) |
| **Governança Técnica & SRE** | **4 ADRs formais**, **3 Runbooks SRE** de resposta a incidentes e **3 perfis de carga k6** reprodutíveis |

---

## Índice Geral de Conteúdos

<details open>
<summary><b>Clique para expandir / recolher o índice completo (36 seções)</b></summary>

### Parte I: Arquitetura, Domínio e Invariantes
- [1. Visão Geral](#1-visão-geral)
- [2. Capacidades Centrais de Domínio (13 Módulos)](#2-capacidades-centrais-de-domínio-13-módulos)
- [3. Arquitetura Geral do Sistema](#3-arquitetura-geral-do-sistema)
- [4. Clean & Hexagonal Architecture e 14 Regras ArchUnit](#4-clean--hexagonal-architecture-e-14-regras-archunit)
- [5. Modelo de Domínio (Agregados e Value Models)](#5-modelo-de-domínio-agregados-e-value-models)
- [6. Máquinas de Estado do Domínio](#6-máquinas-de-estado-do-domínio)
- [7. Regras de Negócio, Fórmulas Tarifárias e Consistência em Duas Camadas](#7-regras-de-negócio-fórmulas-tarifárias-e-consistência-em-duas-camadas)

### Parte II: Persistência, Concorrência, Câmbio, Outbox e Malha SSE
- [8. PostgreSQL 16, Flyway V1–V5 e Persistência ACID](#8-postgresql-16-flyway-v1v5-e-persistência-acid)
- [9. Controle de Concorrência Distribuído e Prevenção de Deadlocks](#9-controle-de-concorrência-distribuído-e-prevenção-de-deadlocks)
- [10. Motor Autoritativo Multi-Moeda (FX) e Resiliência de Cache](#10-motor-autoritativo-multi-moeda-fx-e-resiliência-de-cache)
- [11. Transactional Outbox, Bulkhead e Semântica de Entrega](#11-transactional-outbox-bulkhead-e-semântica-de-entrega)
- [12. Contratos CNCF CloudEvents v1.0 e JSON Schema v7](#12-contratos-cncf-cloudevents-v10-e-json-schema-v7)
- [13. Malha SSE em Tempo Real (Redis Pub/Sub & Pós-Commit)](#13-malha-sse-em-tempo-real-redis-pubsub--pós-commit)
- [14. Fluxo Ponta a Ponta de Reserva e Saga de Pagamento em 3 Fases](#14-fluxo-ponta-a-ponta-de-reserva-e-saga-de-pagamento-em-3-fases)

### Parte III: Idempotência, Contratos REST, Segurança e Observabilidade
- [15. Idempotência HTTP & Deduplicação de Pagamentos](#15-idempotência-http--deduplicação-de-pagamentos)
- [16. Matriz de Cenários de Falha e Garantias Observadas](#16-matriz-de-cenários-de-falha-e-garantias-observadas)
- [17. Inventário Completo de Endpoints REST e Exemplos JSON](#17-inventário-completo-de-endpoints-rest-e-exemplos-json)
- [18. Tratamento Centralizado de Erros e Sanitização Zero-Leak](#18-tratamento-centralizado-de-erros-e-sanitização-zero-leak)
- [19. Autenticação Stateless (JWT), RBAC e Anti-IDOR Cloaking](#19-autenticação-stateless-jwt-rbac-e-anti-idor-cloaking)
- [20. Criptografia de PII (AES-256-GCM) e Cartões de Embarque (HMAC-SHA256)](#20-criptografia-de-pii-aes-256-gcm-e-cartões-de-embarque-hmac-sha256)
- [21. Defesa de Runtime: Rate Limiting CIDR e Fail-Fast de Produção](#21-defesa-de-runtime-rate-limiting-cidr-e-fail-fast-de-produção)
- [22. Rastreamento W3C (traceparent), Sondas de Saúde, Alertas Prometheus e SLOs](#22-rastreamento-w3c-traceparent-sondas-de-saúde-alertas-prometheus-e-slos)

### Parte IV: Qualidade, Containers, Operações e Apêndices Técnicos
- [23. Estrutura do Repositório](#23-estrutura-do-repositório)
- [24. Estratégia de Testes Automatizados (184 Testes)](#24-estratégia-de-testes-automatizados-184-testes)
- [25. Cobertura JaCoCo e Teste de Mutação PITest (92%)](#25-cobertura-jacoco-e-teste-de-mutação-pitest-92)
- [26. Ambiente Containerizado (Docker & Compose)](#26-ambiente-containerizado-docker--compose)
- [27. Pilha Tecnológica Completa](#27-pilha-tecnológica-completa)
- [28. Instruções de Execução e Verificação Local](#28-instruções-de-execução-e-verificação-local)
- [29. Configurações e Variáveis de Ambiente](#29-configurações-e-variáveis-de-ambiente)
- [30. Architecture Decision Records (ADRs)](#30-architecture-decision-records-adrs)
- [31. Cadernos Operacionais (SRE Runbooks) e Perfis k6](#31-cadernos-operacionais-sre-runbooks-e-perfis-k6)
- [32. Decisões Arquiteturais e Escopo Deliberado (Anti-Overengineering)](#32-decisões-arquiteturais-e-escopo-deliberado-anti-overengineering)
- [33. Revisão Técnica e Quality Gate (Distinguished Audit v5)](#33-revisão-técnica-e-quality-gate-distinguished-audit-v5)
- [34. Roadmap e Autor](#34-roadmap-e-autor)
- [35. Apêndice Técnico A — DDL Relacional, Índices e Fluxo cURL Ponta a Ponta](#35-apêndice-técnico-a--ddl-relacional-índices-e-fluxo-curl-ponta-a-ponta)
- [36. Apêndice Técnico B — Contratos JSON Schema v7, Alertas PromQL, Matriz PITest e Tuning JVM](#36-apêndice-técnico-b--contratos-json-schema-v7-alertas-promql-matriz-pitest-e-tuning-jvm)

</details>

---

## 1. Visão Geral

O **Skybook Backend API** é o núcleo transacional de uma plataforma internacional de descoberta de voos, seleção interativa de assentos em cabines widebody 3D/2D e emissão criptográfica de cartões de embarque operando sobre **16 hubs globais** (`HND`, `CDG`, `DXB`, `LHR`, `JFK`, `LAX`, `GRU`, `SIN`, `FCO`, `ZRH`, `SYD`, `LIS`, `DOH`, `RUH`, `AKL`, `OOL`) e duas aeronaves flagship de longo curso: **Airbus A380-800 Prestige** e **Boeing 777-300ER Sovereign**.

1. **Risco de Double-Booking em Assentos Premium:** Quando dezenas de viajantes clicam simultaneamente no assento `12A` (ou em pares invertidos como `[12A, 12B]` vs. `[12B, 12A]`), leituras sem lock ordenado geram vendas duplicadas e deadlocks. O Skybook elimina ambas as falhas via ordenação lexicográfica determinística, travamento atômico Lua no Redis (com rollback compensatório) e `SELECT ... FOR UPDATE` + `@Version` no PostgreSQL 16.
2. **Adulteração de Tarifas e Câmbio no Cliente:** Nenhum preço enviado pelo navegador é aceito como verdade. `CreateReservationUseCase` recalcula integralmente a tarifa no servidor a partir do preço base, `CabinClass`, extras de assento e `FxRateService` com arredondamento `RoundingMode.HALF_EVEN`.
3. **Cobrança Duplicada e Perda Silenciosa de Eventos:** Retentativas de rede são absorvidas por idempotência dupla (`IdempotencyFilter` + `UNIQUE (idempotency_key)` no banco); chamadas externas ao gateway nunca retêm conexão JDBC aberta; e a confirmação efetiva grava pagamento, reserva, assentos, cartões `SKYBOOK-V2` e evento Outbox em uma única transação ACID.
4. **Exposição de PII e Enumeração de IDs (IDOR):** Documentos/passaportes são cifrados em repouso com **AES-256-GCM** (`enc:v1:`), mascarados na API (`*****6543`) e blindados contra enumeração cruzada por **Anti-IDOR 404 cloaking**.

---

## 2. Capacidades Centrais de Domínio (13 Módulos)

| Módulo | Componentes Principais | Responsabilidade no Ecossistema |
|---|---|---|
| **`authentication`** | `RegisterUserUseCase`, `AuthenticateUserUseCase`, `AuthController` | Registro BCrypt, unicidade de e-mail, verificação de credenciais e emissão de JWT HS256 |
| **`users`** | `UserAccount`, `UserProfileService`, `JpaUserRepositoryAdapter`, `UserController` | Consulta e atualização do perfil autenticado (`GET/PUT /api/v1/users/me`) |
| **`airports`** | `Airport`, `AirportQueryService`, `JpaAirportRepositoryAdapter`, `AirportController` | Catálogo dos 16 hubs globais com busca textual e cache HTTP público (5 min) |
| **`airlines`** | `Airline`, `AirlineJpaEntity` | Metadados das companhias operadoras |
| **`aircraft`** | `Aircraft`, `CabinClass`, `AircraftJpaEntity` | Especificações widebody (A380-800 / B777-300ER) e multiplicadores tarifários (`1.00`, `1.45`, `2.60`, `4.50`) |
| **`flights`** | `FlightInfo`, `FlightSearchService`, `FlightSpecifications`, `JpaFlightRepositoryAdapter`, `FlightController` | Busca dinâmica por `origin`, `destination`, `date`, `maxPrice`, `maxStops`, `airlineCode`, ordenação segura e paginação |
| **`seats`** | `FlightSeat`, `HoldSeatsUseCase`, `ReleaseSeatsUseCase`, `SeatHoldExpirationScheduler`, `RedisSeatLockAdapter`, `SeatEventBroadcaster`, `SeatController` | Mapa de cabine 3D/2D, holds atômicos (600s), expiração em lote (`SKIP LOCKED`) e stream SSE multi-réplica |
| **`reservations`** | `Reservation`, `BookingCodeGenerator`, `CreateReservationUseCase`, `CancelReservationUseCase`, `ReservationExpirationScheduler`, `ReservationController` | Precificação autoritativa, preferências de bordo (`mealPreference`, `groundPrivilege`), PNR, cancelamento e sweeper |
| **`passengers`** | `PassengerAssignment`, `ReservationPassengerJpaEntity` | Manifesto de 1 a 6 passageiros com criptografia transparente AES-256-GCM de documentos |
| **`payments`** | `PaymentRecord`, `ProcessPaymentUseCase`, `PaymentTransactionCoordinator`, `SandboxPaymentGatewayAdapter`, `PaymentController` | Saga de pagamento idempotente em 3 fases isolando I/O do gateway fora de transações JDBC |
| **`boardingpasses`** | `BoardingPass`, `IssueBoardingPassesUseCase`, `BoardingPassSigner`, `BoardingPassController` | Grupo de embarque determinístico, assinatura HMAC-SHA256 `SKYBOOK-V2` e verificação em tempo constante |
| **`currency`** | `FxRate`, `FxRateService`, `CurrencyController` | Conversão multi-moeda (`USD`, `BRL`, `EUR`, `GBP`) com cache Redis, tabela `fx_rates` e fallback resiliente |
| **`notifications`** | `NotificationPort`, `LoggingNotificationAdapter` | Porta hexagonal de notificação desacoplada do núcleo transacional |
| **`shared`** | `TraceCorrelationFilter`, `RateLimitFilter`, `JwtAuthenticationFilter`, `IdempotencyFilter`, `PiiCryptoConverter`, `ProductionSecurityValidator`, `OutboxRelayScheduler`, `RedisStreamOutboxSink`, `SkybookCloudEvent`, `GlobalExceptionHandler`, `HealthController` | Segurança, tracing W3C, Outbox Relay, CloudEvents v1.0, sondas de saúde e tratamento padronizado de falhas |

---

## 3. Arquitetura Geral do Sistema

```mermaid
flowchart TD
    subgraph Ingress ["HTTP Ingress & Cadeia de Filtros (OncePerRequestFilter)"]
        Client["SPA React 19 / Cliente API"]
        Trace["TraceCorrelationFilter (W3C traceparent + MDC)"]
        Rate["RateLimitFilter (Redis Lua + Fallback Local + CIDR)"]
        Jwt["JwtAuthenticationFilter (Stateless HS256)"]
        Idem["IdempotencyFilter (Idempotency-Key + SHA-256)"]
    end

    subgraph Core ["Monólito Modular Skybook (13 Módulos Hexagonais)"]
        Airports["AirportQueryService + FxRateService"]
        Flights["FlightSearchService + FlightSpecifications"]
        Seats["HoldSeatsUseCase + ReleaseSeatsUseCase"]
        Res["CreateReservationUseCase + CancelReservationUseCase"]
        Pay["ProcessPaymentUseCase + PaymentTransactionCoordinator"]
        Passes["IssueBoardingPassesUseCase + BoardingPassSigner"]
    end

    subgraph Fabric ["Persistência ACID, Locking & Eventos Distribuídos"]
        PG[("PostgreSQL 16 (Flyway V1-V5, FOR UPDATE SKIP LOCKED, AES-GCM PII)")]
        RedisLock[("Redis 7 (Lua Seat Locks, Rate Limit & FX Cache)")]
        SseMesh["Redis Pub/Sub (skybook:seat-events) -> SeatEventBroadcaster (SSE)"]
        Outbox["OutboxRelayScheduler (Bulkhead) -> RedisStreamOutboxSink (CloudEvents v1.0)"]
        GW["SandboxPaymentGatewayAdapter (PaymentGatewayPort)"]
    end

    Client -->|"1. HTTP / SSE"| Trace
    Trace -->|"2. X-Trace-Id"| Rate
    Rate -->|"3. Quota OK"| Jwt
    Jwt -->|"4. SecurityContext"| Idem
    Idem -->|"5a. Catálogo / FX"| Airports
    Idem -->|"5b. Busca Voos"| Flights
    Idem -->|"5c. Hold / Release"| Seats
    Idem -->|"5d. Criar / Cancelar"| Res
    Idem -->|"5e. Saga Pagamento"| Pay
    Res -->|"6. Câmbio Autoritativo"| Airports
    Pay -->|"7a. Cobrança Fora Tx"| GW
    Pay -->|"7b. Emissão SKYBOOK-V2"| Passes
    Flights -->|"8a. JPA Spec"| PG
    Seats -->|"8b. Lua Lock"| RedisLock
    Seats -->|"8c. FOR UPDATE"| PG
    Seats -->|"8d. afterCommit"| SseMesh
    Res -->|"8e. ACID + PII Enc"| PG
    Pay -->|"8f. ACID + Outbox"| PG
    PG -->|"9. SKIP LOCKED Polling"| Outbox
```

---

## 4. Clean & Hexagonal Architecture e 14 Regras ArchUnit

Validada continuamente por **14 regras ArchUnit** em [`ArchitectureRulesTest.java`](src/test/java/com/skybook/architecture/ArchitectureRulesTest.java):

```text
  presentation (*Controller, *Request, *Response) -> application (*UseCase, *Service, *Coordinator)
                                                               │
                                                               ▼
  infrastructure (Jpa*Adapter, *JpaEntity, Redis*) ──▶ domain (Records imutáveis, Enums, Ports) [Zero Spring/JPA]
```

| # | Regra Arquitetural | Objetivo de Blindagem |
|---|---|---|
| **1** | `domain` não acessa `org.springframework..` | Preserva domínio puro livre de acoplamento com framework |
| **2** | `domain` não acessa `jakarta.persistence..` | Impede vazamento de anotações JPA/Hibernate para records |
| **3** | `domain` não acessa `jakarta.servlet..` | Mantém tipos web fora da lógica de negócio |
| **4** | `domain` não depende de `infrastructure` | Garante inversão de dependência (Ports & Adapters) |
| **5** | `domain` não depende de `presentation` | Bloqueia dependências circulares para REST |
| **6** | `application` não depende de `presentation` | Mantém casos de uso reutilizáveis fora de controllers |
| **7** | `presentation` não acessa `infrastructure` | Obriga passagem por casos de uso/serviços |
| **8** | `*Controller` residem em `..presentation..` | Padroniza descoberta de superfícies HTTP |
| **9** | `*JpaEntity` residem em `..infrastructure..` | Isola entidades mutáveis ORM do núcleo imutável |
| **10** | `*UseCase` residem em `..application..` | Disciplina nomenclatura e localização de comandos |
| **11** | `*Filter` estendem `OncePerRequestFilter` | Garante execução única determinística por requisição |
| **12** | `shared.events` não acessa `jakarta.persistence..` | Mantém CloudEvents portáveis sem acoplamento relacional |
| **13** | `shared.events` não acessa `jakarta.servlet..` | Evita acoplamento web em envelopes assíncronos |
| **14** | Proibido `@Autowired` em campos (field injection) | Impõe injeção explícita por construtor |

---

## 5. Modelo de Domínio (Agregados e Value Models)

```mermaid
classDiagram
    class FlightInfo {
        +UUID id
        +String flightNumber
        +String originCode
        +String destinationCode
        +BigDecimal basePrice
        +String currency
        +FlightStatus status
        +priceForCabin(CabinClass) BigDecimal
    }
    class FlightSeat {
        +UUID id
        +UUID flightId
        +String seatNumber
        +CabinClass cabinClass
        +SeatStatus status
        +UUID heldByUserId
        +Instant holdExpiresAt
        +BigDecimal extraPrice
        +effectiveStatus(Instant) SeatStatus
        +canBeHeldBy(UUID, Instant) boolean
    }
    class Reservation {
        +UUID id
        +String bookingCode
        +UUID userId
        +UUID flightId
        +ReservationStatus status
        +BigDecimal totalAmount
        +String currency
        +String mealPreference
        +String groundPrivilege
        +Instant expiresAt
        +isExpiredAt(Instant) boolean
        +canBeCancelled() boolean
    }
    class PassengerAssignment {
        +UUID id
        +String seatNumber
        +String fullName
        +String documentNumber
        +LocalDate birthDate
        +String nationality
    }
    class PaymentRecord {
        +UUID id
        +UUID reservationId
        +String idempotencyKey
        +BigDecimal amount
        +String currency
        +PaymentStatus status
        +String providerReference
    }
    class BoardingPass {
        +UUID id
        +UUID reservationId
        +String bookingCode
        +String passengerName
        +String seatNumber
        +String boardingGroup
        +String qrPayload
    }
    FlightInfo "1" --> "many" FlightSeat : inventario
    FlightInfo "1" --> "many" Reservation : reservas
    Reservation "1" *-- "1..6" PassengerAssignment : manifesto
    Reservation "1" --> "0..many" PaymentRecord : pagamentos
    Reservation "1" --> "0..6" BoardingPass : emite SKYBOOK-V2
```

---

## 6. Máquinas de Estado do Domínio

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD : HoldSeatsUseCase (Redis Lua + FOR UPDATE)
    HELD --> HELD : Renovação pelo mesmo titular
    HELD --> AVAILABLE : ReleaseSeatsUseCase ou TTL expirado (600s)
    HELD --> BOOKED : PaymentTransactionCoordinator Fase 3 (ACID)
    BOOKED --> AVAILABLE : CancelReservationUseCase
```

```mermaid
stateDiagram-v2
    [*] --> AWAITING_PAYMENT : CreateReservationUseCase
    AWAITING_PAYMENT --> CONFIRMED : Pagamento SUCCEEDED (+ SKYBOOK-V2 + Outbox)
    AWAITING_PAYMENT --> EXPIRED : ReservationExpirationScheduler
    AWAITING_PAYMENT --> CANCELLED : CancelReservationUseCase
    CONFIRMED --> CANCELLED : CancelReservationUseCase (libera assentos)
    EXPIRED --> [*]
    CANCELLED --> [*]
```

---

## 7. Regras de Negócio, Fórmulas Tarifárias e Consistência em Duas Camadas

$$\text{Total}_{C} = \text{round}_{\text{HALF\_EVEN}}\!\left(\left(\sum_{i=1}^{n} \left(P_{\text{base}} \cdot M_i + E_i\right)\right) \cdot R_{\text{USD}\to C},\; 2\right)$$

- **Camada 1 (Domínio/Aplicação):** Validações de ownership, limites de 1–6 passageiros, ordenação de assentos e cálculo autoritativo com `CabinClass` (`1.00`, `1.45`, `2.60`, `4.50`).
- **Camada 2 (PostgreSQL 16 + Redis 7):** Locks Lua por assento, `SELECT ... FOR UPDATE`, `@Version` otimista e constraints `UNIQUE` (`booking_code`, `(flight_id, seat_number)`, `payments.idempotency_key`, `users.email`).

---

## 8. PostgreSQL 16, Flyway V1–V5 e Persistência ACID

| Migração | Arquivo | Escopo Relacional |
|---|---|---|
| **V1** | `V1__init_schema.sql` | Schema núcleo ACID (`users`, `airports`, `airlines`, `aircraft`, `seat_layouts`, `flights`, `flight_seat_inventory`, `reservations`, `reservation_passengers`, `payments`, `boarding_passes`) |
| **V2** | `V2__seed_demo_inventory.sql` | Voos iniciais e mapas de cabine Airbus A380-800 |
| **V3** | `V3__staff_scale_catalog_and_outbox.sql` | Tabela `outbox_events`, índices de polling e expansão da malha |
| **V4** | `V4__expand_global_hubs_and_b777_inventory.sql` | **16 hubs globais** e inventário **Boeing 777-300ER Sovereign** |
| **V5** | `V5__preferences_fx_and_principal_scale.sql` | Tabela `fx_rates`, preferências de bordo e índices para varreduras em lote |

Todas as queries nativas dos schedulers usam `LIMIT :batchSize FOR UPDATE SKIP LOCKED`, e `JpaFlightRepositoryAdapter` usa o conversor portável `toUuid(Object raw)` (`UUID`, `byte[16]`, `String`).

---

## 9. Controle de Concorrência Distribuído e Prevenção de Deadlocks

1. **Ordenação Lexicográfica Anti-Deadlock:** Normaliza, deduplica e ordena assentos (`["12B","12A"]` &rarr; `["12A","12B"]`) antes de adquirir qualquer lock.
2. **Script Lua Atômico (`RedisSeatLockAdapter`):** Chave `skybook:seat-lock:{flightId}:{seatNumber}` com TTL `600s` e rollback compensatório caso qualquer assento do lote falhe.
3. **Degradação Graciosa sem Redis:** Incrementa `skybook.seat_lock.redis_fallback` e delega exclusividade ao PostgreSQL `SELECT ... FOR UPDATE` + `@Version`.

---

## 10. Motor Autoritativo Multi-Moeda (FX) e Resiliência de Cache

`FxRateService` converte `USD`, `BRL`, `EUR` e `GBP` em 3 camadas: (1) Cache **Redis 7**, (2) Tabela **`fx_rates`** no PostgreSQL e (3) **Fallback determinístico local**, sempre usando `BigDecimal` com `RoundingMode.HALF_EVEN`.

---

## 11. Transactional Outbox, Bulkhead e Semântica de Entrega

```text
❌ Dual-Write Hazard: COMMIT DB -> Publish Broker falha -> Perda permanente de evento.
✅ Transactional Outbox:
   1. Transação ACID grava Reservation + Seats + BoardingPasses + outbox_events (PENDING).
   2. OutboxRelayScheduler (AtomicBoolean Bulkhead + LIMIT 50 FOR UPDATE SKIP LOCKED) publica em RedisStreamOutboxSink.
   3. Falhas aplicam backoff exponencial até 5 tentativas e transicionam para FAILED (DLQ) + alerta Prometheus.
```

---

## 12. Contratos CNCF CloudEvents v1.0 e JSON Schema v7

Todos os eventos são encapsulados em `SkybookCloudEvent` (`specversion: "1.0"`, `traceparent`, `data`) e validados por `CloudEventContractTest` contra `reservation-confirmed-v1.json`, `reservation-cancelled-v1.json` e `seat-status-changed-v1.json`.

---

## 13. Malha SSE em Tempo Real (Redis Pub/Sub & Pós-Commit)

```mermaid
flowchart LR
    Tx["Transação ACID (Réplica A)"] -->|"afterCommit()"| Sync["TransactionSynchronizationManager"]
    Sync -->|"PUBLISH skybook:seat-events"| PubSub[("Redis 7 Pub/Sub")]
    PubSub --> PodA["Réplica A: SeatEventBroadcaster"]
    PubSub --> PodB["Réplica B: SeatEventBroadcaster"]
    PodA -->|"SSE"| BrowserA["Viajantes (Pod A)"]
    PodB -->|"SSE"| BrowserB["Viajantes (Pod B)"]
```

---

## 14. Fluxo Ponta a Ponta de Reserva e Saga de Pagamento em 3 Fases

```mermaid
sequenceDiagram
    autonumber
    actor Traveler as Viajante
    participant API as Skybook API
    participant Redis as Redis 7
    participant PG as PostgreSQL 16
    participant GW as SandboxPaymentGatewayAdapter
    participant Outbox as OutboxRelayScheduler

    Traveler->>API: POST /seats/hold (Idempotency-Key)
    API->>Redis: Lua atomic lock (assentos ordenados, 600s)
    API->>PG: SELECT ... FOR UPDATE & HELD
    API-->>Traveler: 200 OK (holdExpiresAt)

    Traveler->>API: POST /reservations (currency=BRL)
    API->>PG: Preço autoritativo + FX + AES-GCM PII -> AWAITING_PAYMENT
    API-->>Traveler: 201 Created (PII mascarado)

    Traveler->>API: POST /payments (Idempotency-Key)
    API->>PG: Fase 1 (Tx curta): Lock + INSERT Payment(PENDING)
    API->>GW: Fase 2 (Fora da Tx JDBC): charge()
    API->>PG: Fase 3 (Tx atômica): SUCCEEDED + CONFIRMED + BOOKED + SKYBOOK-V2 + Outbox
    API-->>Traveler: 200 OK (SUCCEEDED)

    Outbox->>PG: LIMIT 50 FOR UPDATE SKIP LOCKED
    Outbox->>Redis: XADD CloudEvent v1.0
```

---

## 15. Idempotência HTTP & Deduplicação de Pagamentos

```mermaid
flowchart TD
    Req["Requisição Mutável (POST / PUT / PATCH / DELETE)"] --> IsPay{"URI é /api/v1/payments?"}
    IsPay -->|"Sim"| DbIdem["Delega para PaymentTransactionCoordinator (PostgreSQL UNIQUE idempotency_key)"]
    IsPay -->|"Não"| HasKey{"Header Idempotency-Key presente?"}
    HasKey -->|"Não"| Pass["Executa handler normalmente"]
    HasKey -->|"Sim"| ValidKey{"Tamanho entre 1 e 128 chars?"}
    ValidKey -->|"Não"| Err400["400 BAD_REQUEST (INVALID_IDEMPOTENCY_KEY)"]
    ValidKey -->|"Sim"| Lookup["Chave composta: Principal + Method + URI + Key"]
    Lookup --> State{"Estado no Cache?"}
    State -->|"In-Flight (Concorrente)"| Err409["409 CONFLICT (IDEMPOTENCY_IN_PROGRESS)"]
    State -->|"Completo & Hash SHA-256 Divergente"| Err422["422 UNPROCESSABLE_CONTENT (IDEMPOTENCY_PAYLOAD_MISMATCH)"]
    State -->|"Completo & Mesmo Hash SHA-256"| Replay["Replay do Status/Body Original + Header Idempotency-Replayed: true"]
    State -->|"Novo"| Exec["Executa Handler -> Armazena se status < 500; libera slot em 5xx/exceção"]
```

- **Recuperação Segura em Erro Transitório:** Se o servidor responder `5xx` ou lançar exceção inesperada, o slot da chave é imediatamente liberado permitindo nova tentativa segura com a mesma `Idempotency-Key`.
- **Isolamento entre Usuários:** O `Principal` autenticado integra a chave composta, impedindo que um viajante receba replay de outro mesmo adivinhando a chave.

---

## 16. Matriz de Cenários de Falha e Garantias Observadas

| # | Cenário de Falha | Comportamento Esperado | Garantia Comprovada no Skybook |
|---|---|---|---|
| **1** | **PostgreSQL indisponível** | `/api/v1/health/live` permanece `200`; `/api/v1/health/ready` retorna `503`; escritas falham sanitizadas | Zero vazamento de SQL/credenciais; orquestrador remove pod sem crash-loop |
| **2** | **Redis indisponível durante Seat Hold** | Degradação graciosa sem bloquear reservas | `RedisSeatLockAdapter` incrementa `skybook.seat_lock.redis_fallback` e delega exclusividade ao PostgreSQL `FOR UPDATE` |
| **3** | **Redis indisponível durante consulta FX** | Precificação segue ininterrupta | `FxRateService` consulta tabela `fx_rates` / fallback determinístico local |
| **4** | **100–200 usuários clicam no mesmo assento simultaneamente** | Exatamente 1 vencedor; demais recebem `409 Conflict` | Comprovado por `HighContentionConcurrencyStressTest` e `ConcurrentSeatBookingIntegrationTest` |
| **5** | **Par de assentos invertido (`[12A,12B]` vs `[12B,12A]`)** | Zero deadlock distribuído ou relacional | Ordenação lexicográfica estrita antes de adquirir qualquer lock |
| **6** | **Retry de `POST /api/v1/payments` com mesma `Idempotency-Key`** | Nenhuma segunda cobrança ao gateway | `PaymentTransactionCoordinator` devolve registro original sem duplicar passes ou Outbox |
| **7** | **Reutilização de `Idempotency-Key` com corpo alterado** | Rejeição semântica explícita | `IdempotencyFilter` valida SHA-256 do body e retorna HTTP `422` (`IDEMPOTENCY_PAYLOAD_MISMATCH`) |
| **8** | **Falha contínua do `RedisStreamOutboxSink`** | Reserva permanece íntegra; zero perda de evento | Backoff exponencial até 5 tentativas &rarr; transição para `FAILED` (DLQ) + alerta Prometheus |
| **9** | **JSON quebrado, UUID inválido no path ou header ausente** | Erro do cliente `400 Bad Request` (nunca `500`) | `GlobalExceptionHandler` mapeia `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException` e `MissingRequestHeaderException` |
| **10** | **Acesso cruzado a reserva/pagamento/pass de outro usuário (IDOR)** | Bloqueio sem revelar existência do UUID | Resposta uniforme HTTP `404 Not Found` (Anti-IDOR cloaking) |
| **11** | **Adulteração de QR Code `SKYBOOK-V2` ou token JWT** | Rejeição criptográfica imediata | Verificação HMAC-SHA256 em tempo constante (`BoardingPassSigner`) e HS256 (`JwtTokenService`) |
| **12** | **Deploy em profile `prod` sem `JWT_SECRET` forte** | Abortamento imediato no boot (*fail-fast*) | `ProductionSecurityValidator` (`@Profile("prod")`) rejeita segredo vazio, `< 32` bytes ou com `change-me` |

---

## 17. Inventário Completo de Endpoints REST e Exemplos JSON

### Autenticação & Perfil
| Método | Rota | Auth / Role | Idempotência | Descrição | Status |
|---|---|---|:---:|---|:---:|
| `POST` | `/api/v1/auth/register` | Público | Opcional | Registra viajante (BCrypt) e emite JWT HS256 | `201` |
| `POST` | `/api/v1/auth/login` | Público | Opcional | Autentica credenciais e retorna access token | `200` |
| `GET` | `/api/v1/users/me` | JWT | Segura | Retorna perfil do viajante autenticado | `200` |
| `PUT` | `/api/v1/users/me` | JWT | Opcional | Atualiza perfil do viajante autenticado | `200` |

### Catálogo, Câmbio & Voos
| Método | Rota | Auth / Role | Idempotência | Descrição | Status |
|---|---|---|:---:|---|:---:|
| `GET` | `/api/v1/airports?q=` | Público | Segura | Lista ou pesquisa 16 hubs globais (`Cache-Control` 5m) | `200` |
| `GET` | `/api/v1/currencies/rates` | Público | Segura | Cotações FX a partir de USD (`USD`, `BRL`, `EUR`, `GBP`) | `200` |
| `GET` | `/api/v1/flights` | Público | Segura | Busca dinâmica (`origin`, `destination`, `date`, `maxPrice`, `maxStops`, `airlineCode`, `sort`, paginação) | `200` |
| `GET` | `/api/v1/flights/{flightId}` | Público | Segura | Detalhes completos do voo, aeronave e tarifas por cabine | `200` |

### Assentos & Malha SSE
| Método | Rota | Auth / Role | Idempotência | Descrição | Status |
|---|---|---|:---:|---|:---:|
| `GET` | `/api/v1/flights/{flightId}/seats` | Público / JWT | Segura | Mapa ao vivo de assentos da cabine (A380-800 / B777-300ER) | `200` |
| `GET` | `/api/v1/flights/{flightId}/seats/stream` | Público | Segura | Stream `text/event-stream` (SSE) de mudanças de assento | `200` |
| `POST` | `/api/v1/flights/{flightId}/seats/hold` | JWT | Opcional | Adquire hold atômico temporário de 1 a 6 assentos | `200` |
| `DELETE` | `/api/v1/flights/{flightId}/seats/hold` | JWT | Segura | Libera holds ativos do usuário autenticado | `204` |

### Reservas, Pagamentos & Cartões de Embarque
| Método | Rota | Auth / Role | Idempotência | Descrição | Status |
|---|---|---|:---:|---|:---:|
| `POST` | `/api/v1/reservations` | JWT | Opcional | Cria reserva `AWAITING_PAYMENT` com tarifa autoritativa e PII cifrado | `201` |
| `GET` | `/api/v1/reservations` | JWT | Segura | Lista reservas do viajante autenticado | `200` |
| `GET` | `/api/v1/reservations/{reservationId}` | JWT | Segura | Detalha reserva (Anti-IDOR `404` para terceiros; override `ADMIN`) | `200` |
| `POST` | `/api/v1/reservations/{reservationId}/cancel` | JWT | Opcional | Cancela reserva, libera assentos/locks e grava evento Outbox | `200` |
| `POST` | `/api/v1/payments` | JWT | **Obrigatória** | Executa saga de pagamento sandbox em 3 fases | `200` |
| `GET` | `/api/v1/boarding-passes` | JWT | Segura | Lista cartões de embarque emitidos do viajante | `200` |
| `GET` | `/api/v1/boarding-passes/reservation/{id}` | JWT | Segura | Lista cartões de embarque vinculados à reserva | `200` |
| `POST` | `/api/v1/boarding-passes/verify` | JWT | Opcional | Verifica assinatura HMAC-SHA256 `SKYBOOK-V2` | `200` |

### Saúde, Telemetria & OpenAPI
| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| `GET` | `/api/v1/health/live` | Público | Sonda leve de liveness da JVM |
| `GET` | `/api/v1/health/ready` | Público | Sonda de readiness (PostgreSQL) |
| `GET` | `/api/v1/health/dependencies` | Público | Diagnóstico detalhado PostgreSQL + Redis (`UP` / `DEGRADED`) |
| `GET` | `/actuator/prometheus` | Operacional | Exposição de métricas Prometheus |
| `GET` | `/swagger-ui.html` & `/v3/api-docs` | Dev (`prod` desativa) | Documentação interativa OpenAPI 3 |

### Exemplos Concretos de Payloads HTTP
```json
{
  "flightId": "11111111-2222-3333-4444-555555555555",
  "currency": "BRL",
  "mealPreference": "KAISEN_TASTING",
  "groundPrivilege": "CHAUFFEUR_TRANSFER",
  "passengers": [
    {
      "seatNumber": "12A",
      "fullName": "Elena Rostova",
      "documentNumber": "BR987654321",
      "birthDate": "1992-06-14",
      "nationality": "BR"
    }
  ]
}
```

```json
{
  "id": "9f8e7d6c-5b4a-3210-fedc-ba9876543210",
  "reservationId": "7d9c2a10-4b23-4d91-9e12-1a2b3c4d5e6f",
  "status": "SUCCEEDED",
  "amount": 6840.50,
  "currency": "BRL",
  "providerReference": "sbx_pay_8a7b6c5d4e3f"
}
```

---

## 18. Tratamento Centralizado de Erros e Sanitização Zero-Leak

[`GlobalExceptionHandler.java`](src/main/java/com/skybook/shared/exception/GlobalExceptionHandler.java) padroniza toda exceção em um envelope JSON determinístico (`timestamp`, `status`, `code`, `message`, `traceId`, `fieldErrors`):

| Exceção | HTTP Status | Código de Erro | Comportamento |
|---|:---:|---|---|
| `MethodArgumentNotValidException` / `ConstraintViolationException` | `400` | `VALIDATION_ERROR` | Lista estruturada de violações por campo |
| `HttpMessageNotReadableException` | `400` | `INVALID_REQUEST_BODY` | Rejeita JSON sintaticamente quebrado sem disparar alertas 5xx |
| `MethodArgumentTypeMismatchException` | `400` | `INVALID_PARAMETER` | Rejeita UUID, enum ou parâmetro de tipo inválido |
| `MissingRequestHeaderException` | `400` | `MISSING_HEADER` | Informa claramente o header obrigatório ausente |
| `UnauthorizedException` / `BadCredentialsException` | `401` | `UNAUTHORIZED` | Credenciais incorretas ou JWT expirado/adulterado |
| `AccessDeniedException` | `403` | `FORBIDDEN` | Papel insuficiente para operação administrativa |
| `ResourceNotFoundException` | `404` | `NOT_FOUND` | Recurso inexistente ou ocultado por política Anti-IDOR |
| `ConflictException` / `ObjectOptimisticLockingFailureException` | `409` | `CONFLICT` | Colisão de assento, e-mail duplicado ou conflito otimista |
| `BusinessRuleException` | `422` | `BUSINESS_RULE_VIOLATION` | Violação explícita de invariante de domínio |
| `Exception` (fallback) | `500` | `INTERNAL_ERROR` | Mensagem opaca com `traceId` para correlação em logs |

```json
{
  "timestamp": "2026-11-22T18:35:00.114Z",
  "status": 400,
  "code": "INVALID_PARAMETER",
  "message": "Invalid value for parameter 'flightId'",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "fieldErrors": []
}
```

> [!IMPORTANT]
> **Política Zero-Leak:** Nenhuma resposta HTTP expõe stack traces Java, queries SQL, nomes de tabelas, senhas ou chaves criptográficas. Toda diagnose profunda ocorre exclusivamente via `traceId` no log MDC.

---

## 19. Autenticação Stateless (JWT), RBAC e Anti-IDOR Cloaking

```mermaid
sequenceDiagram
    autonumber
    actor Alice as Viajante Alice (CUSTOMER)
    actor Mallory as Viajante Mallory (CUSTOMER)
    participant API as Skybook API (Security + Anti-IDOR)
    participant DB as PostgreSQL 16

    Alice->>API: POST /api/v1/auth/login
    API->>DB: Verifica hash BCrypt
    API-->>Alice: 200 OK (JWT HS256, role=CUSTOMER)

    Alice->>API: GET /api/v1/reservations/{aliceResId} (Bearer Alice)
    API->>DB: Busca reserva & confirma owner == Alice
    API-->>Alice: 200 OK (PII mascarado: *****6543)

    Mallory->>API: GET /api/v1/reservations/{aliceResId} (Bearer Mallory)
    API->>DB: Busca reserva -> owner != Mallory e role != ADMIN
    API-->>Mallory: 404 Not Found (Anti-IDOR cloaking: não revela existência do UUID)
```

---

## 20. Criptografia de PII (AES-256-GCM) e Cartões de Embarque (HMAC-SHA256)

- **Criptografia em Repouso (`PiiCryptoConverter`):** `AES/GCM/NoPadding` com chave de 256 bits, tag de autenticação de 128 bits e IV aleatório (`SecureRandom`) de 96 bits por registro (`enc:v1:<Base64>`), com saída mascarada na API (`*****4321`).
- **Cartões de Embarque (`BoardingPassSigner`):** Payloads QR `SKYBOOK-V2|<bookingCode>|<seatNumber>|<flightNumber>|<hmacSha256Hex>` verificados em tempo constante via `MessageDigest.isEqual`.

---

## 21. Defesa de Runtime: Rate Limiting CIDR e Fail-Fast de Produção

| Endpoint Protegido | Limite | Janela | Resposta ao Exceder |
|---|:---:|:---:|---|
| `POST /api/v1/auth/login` | `10 req` | `60s` | `429 Too Many Requests` + `Retry-After: 60` + `X-RateLimit-*` |
| `POST /api/v1/auth/register` | `6 req` | `60s` | `429 Too Many Requests` + `Retry-After: 60` + `X-RateLimit-*` |
| `POST /api/v1/flights/*/seats/hold` | `20 req` | `60s` | `429 Too Many Requests` + `Retry-After: 60` + `X-RateLimit-*` |

- `RateLimitFilter` respeita `X-Forwarded-For` exclusivamente para CIDRs de proxies confiáveis e realiza fallback automático para janelas locais em memória caso o Redis fique inacessível.
- Ativar `--spring.profiles.active=prod` carrega `application-prod.yml` (desligando Swagger/OpenAPI e segredos default) e executa `ProductionSecurityValidator`, abortando a inicialização se `JWT_SECRET` for vazio, `< 32` bytes ou contiver `change-me`.

---

## 22. Rastreamento W3C (`traceparent`), Sondas de Saúde, Alertas Prometheus e SLOs

```mermaid
sequenceDiagram
    autonumber
    actor SPA as Frontend React 19
    participant Filter as TraceCorrelationFilter
    participant UseCase as PaymentTransactionCoordinator
    participant DB as PostgreSQL (outbox_events)
    participant Relay as OutboxRelayScheduler
    participant Stream as Redis Streams

    SPA->>Filter: POST /api/v1/payments (traceparent: 00-<traceId>-<spanId>-01)
    Filter->>Filter: Valida W3C traceparent -> MDC.put("traceId", ...)
    Filter->>UseCase: Executa saga com traceId no contexto
    UseCase->>DB: Grava OutboxEvent com traceparent
    Filter-->>SPA: 200 OK (Header X-Trace-Id: <traceId>)
    Relay->>DB: Lê lote PENDING (SKIP LOCKED)
    Relay->>Stream: Publica SkybookCloudEvent com mesmo traceparent
```

| Alerta | Severidade | Expressão PromQL | Ação SRE |
|---|:---:|---|---|
| `SkybookOutboxDeadLettersDetected` | `critical` | `increase(skybook_outbox_dead_lettered_total[5m]) > 0` | Executar `outbox-dead-letter-triage.md` |
| `SkybookHigh5xxErrorRate` | `critical` | Taxa `SERVER_ERROR` > `1%` em 5m por 2m | Investigar `traceId` e saúde PostgreSQL |
| `SkybookApiLatencyP95Breach` | `warning` | `histogram_quantile(0.95, ...)` > `250ms` por 5m | Checar contenção de locks e cache FX |
| `SkybookSseSubscriberSpike` | `warning` | `skybook_sse_active_subscribers > 5000` por 3m | Escalar réplicas atrás do Nginx |

| Serviço / Fluxo | SLI | Meta SLO (30 Dias) | Error Budget Mensal |
|---|---|---|---|
| **Disponibilidade Síncrona API** | Taxa de respostas não-`5xx` | &ge; 99.9% | 0.10% (~43.2 min/mês) |
| **Latência de Busca & Hold** | P95 em `/api/v1/flights/**` | &le; 250 ms | 5% das amostras > 250 ms |
| **Latência de Relay do Outbox** | `created_at` &rarr; `published_at` | &le; 5.0 s (P95) | 0 eventos em DLQ sem triagem |

---

## 23. Estrutura do Repositório

```text
skybook-backend/
├── .github/workflows/          # ci.yml, cd.yml (GHCR), performance.yml
├── docs/
│   ├── adr/                    # ADR-001 a ADR-004
│   ├── alerts/                 # prometheus-skybook-alerts.yml (4 alertas SRE)
│   └── runbooks/               # 3 runbooks operacionais SRE
├── load-tests/                 # 3 perfis k6 (baseline, ratelimit-burst, seat-contention)
├── monitoring/                 # prometheus.yml
├── src/
│   ├── main/java/com/skybook/  # 136 fontes Java 21 (13 módulos + shared)
│   ├── main/resources/
│   │   ├── application.yml
│   │   ├── application-prod.yml
│   │   ├── contracts/events/   # 3 JSON Schemas v7 (CloudEvents v1.0)
│   │   └── db/migration/       # Flyway V1__ a V5__
│   └── test/java/com/skybook/  # 41 suítes de teste (184 testes + 14 regras ArchUnit)
├── .dockerignore               # Exclui target/, .git/, .env e logs do contexto Docker
├── .env.example
├── Dockerfile                  # Multi-stage Java 21 (dev + prod ZGC non-root skybook)
├── docker-compose.yml          # PG16 + Redis7 + perfis fullstack & observability
├── docker-compose.dev.yml      # Override dev full-stack (Bind Mount + Hot Reload + Compose Watch)
├── pom.xml                     # Spring Boot 4.1.1, JaCoCo >= 80%, PITest >= 80%
└── README.md
```

---

## 24. Estratégia de Testes Automatizados (184 Testes)

```text
Resultados Verificados (Maven Surefire + ArchUnit + javac Java 21):
  Compilação javac:            136 main + 41 test sources -> 0 WARNINGS
  ArchUnit:                    14 / 14 regras arquiteturais APROVADAS
  Surefire Suite Completa:     Tests run: 184, Failures: 0, Errors: 0, Skipped: 1*
  Status:                      BUILD SUCCESS (100% dos testes executáveis aprovados)
```

*\*Transparência sobre `Skipped: 1`: [`ConcurrentSeatBookingIntegrationTest.java`](src/test/java/com/skybook/integration/ConcurrentSeatBookingIntegrationTest.java) usa Testcontainers (PostgreSQL 16 + Redis 7 reais) — pula automaticamente quando o daemon Docker local está parado e executa integralmente no CI.*

| Categoria | Suítes Representativas | Garantias Verificadas |
|---|---|---|
| **Arquitetura (ArchUnit)** | `ArchitectureRulesTest` | 14 regras de isolamento hexagonal, camadas e pureza de domínio |
| **Contratos CloudEvents v1.0** | `CloudEventContractTest` | Conformidade rigorosa contra os 3 arquivos JSON Schema v7 |
| **E2E Full-Context (`@SpringBootTest` + MockMvc)** | `FullBookingLifecycleE2EIntegrationTest`, `SkybookApplicationContextIntegrationTest` | Jornada completa em H2 (`MODE=PostgreSQL`): Register &rarr; Login &rarr; Search &rarr; Hold &rarr; Reserve &rarr; Idempotent Pay &rarr; Verify `SKYBOOK-V2` &rarr; Cancel |
| **Persistência JPA & Specifications** | `JpaPersistenceAndSpecificationsIntegrationTest` | SQL real (`LIMIT ... FOR UPDATE SKIP LOCKED`), `FlightSpecifications`, `toUuid` e `PiiCryptoConverter` |
| **Segurança Multi-Usuário & Anti-IDOR** | `MultiUserSecurityGateIntegrationTest`, `ProductionSecurityValidatorTest` | Cloaking 404 entre contas, override `ADMIN`, rejeição de JWT inválido e fail-fast `prod` |
| **Fuzzing Criptográfico & Caixa Branca** | `PiiAndCryptoFuzzWhiteBoxTest`, `AllDomainModelsWhiteBoxTest`, `BookingUseCasesDeepWhiteBoxTest`, `IdempotencyFilterWhiteBoxTest` | AES-256-GCM (IVs aleatórios, detecção de adulteração), HMAC-SHA256, domínio e filtro HTTP |
| **Caixa Preta HTTP & Fronteiras** | `ControllerBoundaryMatrixBlackBoxTest`, `GlobalExceptionHandlerTest` | JSON quebrado (`400`), UUID/enum inválidos (`400`), headers ausentes (`400`), `401`/`403`/`404`/`409`/`422`/`500` |
| **Concorrência Virtual Threads & Caos** | `HighContentionConcurrencyStressTest`, `ChaosAndFailureInjectionSuiteTest`, `ConcurrentSeatBookingIntegrationTest` | 100–200 Virtual Threads disputando assento/chave, falhas de Redis/Sink/Gateway, retries e DLQ |

---

## 25. Cobertura JaCoCo e Teste de Mutação PITest (92%)

| Métrica JaCoCo (`100` classes, adapters incluídos) | Coberto / Total | Percentual Verificado | Gate |
|---|---|:---:|:---:|
| **Instructions** | `7.526 / 7.878` | **`95.53%`** | &ge; 80% PASS |
| **Branches** | `459 / 554` | **`82.85%`** | &ge; 80% PASS |
| **Lines** | `1.598 / 1.675` | **`95.40%`** | &ge; 80% PASS |

```text
Resultado Verificado PITest (15 Classes Críticas):
  Cobertura de Linhas Mutadas: 96% (415 / 434 linhas)
  Mutation Coverage:           92% (235 / 255 mutantes mortos)  [Gate >= 80%: PASS]
  Test Strength:               94% (235 / 249 cobertos mortos)
  Execuções de Teste:          577 runs (2.26 testes por mutação)
```

---

## 26. Ambiente Containerizado (Docker & Compose)

```mermaid
graph TD
    subgraph DockerHost ["Docker Compose Network (Skybook Stack)"]
        FE["frontend (:3000 -> :80) [profile: fullstack]"]
        BE["backend (:8080 -> :8080, ZGC, non-root skybook) [profile: fullstack]"]
        PG[("postgres:16-alpine (:5432)")]
        RD[("redis:7-alpine AOF (:6379)")]
        PROM["prometheus:v2.55.1 (:9090) [profile: observability]"]
    end

    FE -->|"/api/* proxy + SSE buffering off"| BE
    BE -->|"depends_on: service_healthy"| PG
    BE -->|"depends_on: service_healthy"| RD
    PROM -->|"scrape /actuator/prometheus"| BE
    PG --- VolPG[("Volume: skybook_pgdata")]
    RD --- VolRD[("Volume: skybook_redisdata")]
```

---

## 27. Pilha Tecnológica Completa

| Componente | Versão Real no Projeto | Finalidade no Ecossistema |
|---|---|---|
| **Linguagem & JVM** | Java 21 LTS (Virtual Threads + ZGC) | Concorrência leve Project Loom, records imutáveis e GC sub-ms |
| **Framework HTTP & DI** | Spring Boot 4.1.1 | WebMVC, Data JPA, Security, Data Redis, Validation, Actuator |
| **Banco Relacional** | PostgreSQL 16-alpine | Armazenamento ACID, `FOR UPDATE SKIP LOCKED`, constraints e índices |
| **Migrações de Schema** | Flyway (`V1`–`V5`) | Evolução determinística de schema (`ddl-auto: validate`) |
| **Cache, Locks & Streams** | Redis 7-alpine (`--appendonly yes`) | Locks Lua, rate limiting, cache FX, SSE Pub/Sub e Redis Streams |
| **Autenticação JWT** | JJWT 0.12.6 | Assinatura e validação stateless HS256 |
| **Documentação API** | Springdoc OpenAPI 3.2.0 | OpenAPI 3 (`/v3/api-docs`) e Swagger UI (desativado em `prod`) |
| **Métricas & Alertas** | Micrometer + Prometheus 2.55.1 | Métricas JVM, HikariCP, HTTP e instrumentos customizados Skybook |
| **Testes & Arquitetura** | JUnit 5, Mockito, Testcontainers, H2, ArchUnit 1.4.0 | 184 testes em múltiplos níveis e 14 regras arquiteturais |
| **Cobertura & Mutação** | JaCoCo 0.8.12 & PITest 1.16.1 | Gates automatizados de cobertura (`95.53%`) e mutação (`92%`) |

---

## 28. Instruções de Execução e Verificação Local

```bash
# 1. Subir PostgreSQL 16 e Redis 7 locais
docker compose up -d

# 2. Executar a API localmente (Flyway aplica V1..V5 automaticamente)
mvn spring-boot:run

# 3. Pipeline completo: compilação + 184 testes + 14 ArchUnit + JaCoCo >= 80%
mvn clean verify

# 4. Teste de mutação PITest nas 15 classes críticas (gate >= 80%)
mvn test-compile -Pmutation "-Djacoco.skip=true" org.pitest:pitest-maven:mutationCoverage

# 5. Subir stack completa containerizada (Backend + Frontend + Prometheus)
docker compose --profile fullstack --profile observability up --build

# 6. Subir stack full-stack em modo Dev com Bind Mount + Hot Reload (Vite HMR + Spring Boot + Compose Watch)
docker compose --profile fullstack -f docker-compose.yml -f docker-compose.dev.yml up --build
# Ou com Compose Watch (sync+restart automático em src/ Java + HMR instantâneo no React):
docker compose --profile fullstack -f docker-compose.yml -f docker-compose.dev.yml watch
```

---

## 29. Configurações e Variáveis de Ambiente

| Variável | Padrão Local (`application.yml`) | Perfil `prod` (`application-prod.yml`) | Descrição |
|---|---|---|---|
| `SERVER_PORT` | `8080` | `8080` | Porta HTTP da API |
| `POSTGRES_HOST` / `PORT` / `DB` | `localhost` / `5432` / `skybook` | Obrigatório | Destino PostgreSQL 16 |
| `POSTGRES_USER` / `PASSWORD` | `skybook` / `skybook_dev_password` | Obrigatório | Credenciais PostgreSQL |
| `REDIS_HOST` / `PORT` | `localhost` / `6379` | Obrigatório | Host e porta Redis 7 |
| `JWT_SECRET` | Placeholder dev | **Obrigatório (&ge; 32 bytes, fail-fast)** | Material de chave para JWT HS256, HMAC QR e AES-GCM PII |
| `JWT_EXPIRATION_SECONDS` | `3600` | Configurável | TTL do access token em segundos |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | **Obrigatório** | Origens frontend autorizadas |
| `SKYBOOK_SEAT_HOLD_TTL_SECONDS` | `600` | Configurável | Duração do hold temporário de assento (10 min padrão) |

> [!CAUTION]
> As credenciais em `.env.example` e `application.yml` destinam-se estritamente ao desenvolvimento local. Em produção, ative `SPRING_PROFILES_ACTIVE=prod` e injete segredos via cofre gerenciado; o `ProductionSecurityValidator` aborta o boot imediatamente se detectar chave fraca ou placeholder.

---

## 30. Architecture Decision Records (ADRs)

| ADR | Título | Status | Garantia Arquitetural |
|---|---|---:|---|
| [ADR-001](docs/adr/ADR-001-modular-monolith-and-archunit.md) | Modular Monolith & ArchUnit | Accepted | Isolamento estrito de 13 módulos sem sobrecarga RPC |
| [ADR-002](docs/adr/ADR-002-distributed-seat-locking-and-sse-mesh.md) | Distributed Seat Locking & SSE Mesh | Accepted | Locks Lua ordenados + fallback DB + Pub/Sub pós-commit |
| [ADR-003](docs/adr/ADR-003-multi-currency-fx-resilience.md) | Multi-Currency FX Resilience | Accepted | Precificação autoritativa com cache Redis e fallback local |
| [ADR-004](docs/adr/ADR-004-transactional-outbox-and-bulkhead.md) | Transactional Outbox & Bulkhead | Accepted | Zero dual-write, `SKIP LOCKED`, bulkhead e DLQ |

---

## 31. Cadernos Operacionais (SRE Runbooks) e Perfis k6

| Runbook | Gatilho / Sintoma | Ação Operacional Primária |
|---|---|---|
| [`outbox-dead-letter-triage.md`](docs/runbooks/outbox-dead-letter-triage.md) | `SkybookOutboxDeadLettersDetected` (`FAILED`) | Inspecionar CloudEvent, diagnosticar sink Redis Streams e reprocessar com segurança |
| [`redis-outage.md`](docs/runbooks/redis-outage.md) | `/health/dependencies` `DEGRADED` ou picos `redis_fallback` | Confirmar continuidade via DB locks/FX, restaurar Redis e validar retomada SSE |
| [`seat-lock-contention.md`](docs/runbooks/seat-lock-contention.md) | Picos de `409 Conflict` ou P95 elevado em `/seats/hold` | Avaliar contenção por voo, ajustar TTL de hold e monitorar saturação do HikariCP |

Perfis k6 reprodutíveis em `load-tests/`: [`k6-skybook-baseline.js`](load-tests/k6-skybook-baseline.js) · [`k6-skybook-ratelimit-burst.js`](load-tests/k6-skybook-ratelimit-burst.js) · [`k6-skybook-seat-contention.js`](load-tests/k6-skybook-seat-contention.js). *(Nota de honestidade: nenhum número artificial de RPS é fabricado neste documento.)*

---

## 32. Decisões Arquiteturais e Escopo Deliberado (Anti-Overengineering)

- **Por que Monólito Modular em vez de Microsserviços?** Os 13 módulos já possuem limites garantidos por 14 regras ArchUnit, transações ACID locais e zero latência de rede interna.
- **Por que Outbox + Redis Streams em vez de Apache Kafka?** Entrega persistência atômica, desacoplamento e contratos CNCF CloudEvents v1.0 JSON Schema v7 sem operar cluster Kafka.
- **Por que Spring MVC + Virtual Threads em vez de WebFlux?** Código imperativo simples, stacktraces diretos, compatibilidade total com JPA/Flyway e alta concorrência de I/O.
- **Por que Gateway Sandbox & Inventário Seeded?** Portas hexagonais (`PaymentGatewayPort`, `FlightRepositoryPort`) prontas para Stripe/GDS mantendo demonstrações PCI-free.

---

## 33. Revisão Técnica e Quality Gate (Distinguished Audit v5)

```text
==================================================================
          SKYBOOK BACKEND — DISTINGUISHED AUDIT v5 GATE
==================================================================
  COMPILER WARNINGS:    0 (136 main + 41 test Java 21 sources)
  ARCHUNIT RULES:       14 / 14 PASSING
  SUREFIRE TESTS:       184 RUN (183 PASSED, 0 FAILED, 1 DOCKER SKIP)
  JACOCO COVERAGE:      95.53% INSTR | 82.85% BRANCH | 95.40% LINES
  PITEST MUTATION:      92% KILLED (235/255) | 94% TEST STRENGTH
  CRITICAL / HIGH:      0 / 0
  STATUS:               VERIFIED / PRODUCTION-READY ARCHITECTURE
==================================================================
```

Bugs reais de produção eliminados na auditoria v5:
1. **Ordem SQL Nativa (`FOR UPDATE SKIP LOCKED LIMIT N`):** Corrigida para `LIMIT :batchSize FOR UPDATE SKIP LOCKED` em `SpringDataOutboxRepository`, `SpringDataReservationRepository` e `SpringDataSeatInventoryRepository`.
2. **Cast JDBC de UUID (`ClassCastException: [B`):** Substituído pelo helper portável `toUuid(Object raw)` em `JpaFlightRepositoryAdapter`.
3. **HTTP `400` para Entradas Malformadas e Zero Warnings Spring 7:** Adicionados handlers explícitos em `GlobalExceptionHandler` e atualizado `IdempotencyFilter` para `HttpStatus.UNPROCESSABLE_CONTENT`.

---

## 34. Roadmap e Autor

- [x] Monólito Modular Hexagonal (13 módulos) blindado por 14 regras ArchUnit.
- [x] Locks distribuídos Lua no Redis + fallback ACID PostgreSQL `FOR UPDATE` + malha SSE Pub/Sub pós-commit.
- [x] Transactional Outbox (`LIMIT ... FOR UPDATE SKIP LOCKED`), bulkhead, DLQ e CloudEvents v1.0 JSON Schema v7.
- [x] Criptografia AES-256-GCM de PII, assinatura HMAC-SHA256 `SKYBOOK-V2`, Anti-IDOR 404 e `ProductionSecurityValidator`.
- [x] Quality Gates verificados: 184 testes Surefire, JaCoCo 95.53% (adapters incluídos) e PITest 92% em 15 classes.
- [ ] Exportação OTLP nativa para Jaeger/Tempo em topologias multi-serviço.
- [ ] Adaptadores produtivos opcionais para Stripe PaymentIntents e GDS (Amadeus/Sabre) sobre as portas hexagonais existentes.

**Autor:** Yuri Vieira  
**GitHub:** [https://github.com/DevYuriVieira](https://github.com/DevYuriVieira)

---

## 35. Apêndice Técnico A — DDL Relacional, Índices e Fluxo cURL Ponta a Ponta

### 35.1 Núcleo do Schema Físico (PostgreSQL 16)
```sql
CREATE TABLE flight_seat_inventory (
    id                UUID PRIMARY KEY,
    flight_id         UUID NOT NULL REFERENCES flights(id),
    seat_number       VARCHAR(8) NOT NULL,
    cabin_class       VARCHAR(32) NOT NULL,
    status            VARCHAR(16) NOT NULL, -- AVAILABLE | HELD | BOOKED
    held_by_user_id   UUID REFERENCES users(id),
    hold_expires_at   TIMESTAMPTZ,
    extra_price       NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    version           BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_flight_seat UNIQUE (flight_id, seat_number)
);

CREATE INDEX idx_seat_inventory_hold_expiry
    ON flight_seat_inventory (status, hold_expires_at)
    WHERE status = 'HELD';

CREATE TABLE payments (
    id                 UUID PRIMARY KEY,
    reservation_id     UUID NOT NULL REFERENCES reservations(id),
    idempotency_key    VARCHAR(128) NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    currency           VARCHAR(3) NOT NULL,
    status             VARCHAR(16) NOT NULL, -- PENDING | SUCCEEDED | FAILED
    provider_reference VARCHAR(128),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payments_idempotency UNIQUE (idempotency_key)
);

CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY,
    aggregate_type  VARCHAR(64) NOT NULL,
    aggregate_id    UUID NOT NULL,
    event_type      VARCHAR(128) NOT NULL,
    payload         TEXT NOT NULL,
    traceparent     VARCHAR(128),
    status          VARCHAR(16) NOT NULL, -- PENDING | PUBLISHED | FAILED
    retry_count     INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ
);

CREATE INDEX idx_outbox_pending_poll
    ON outbox_events (status, next_attempt_at, created_at)
    WHERE status = 'PENDING';
```

### 35.2 Walkthrough Completo via `curl` (Registro até Verificação `SKYBOOK-V2`)
```bash
# 1. Registrar viajante e obter JWT HS256
curl -s -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Elena Rostova","email":"elena@skybook.aero","password":"StrongPassword!2026"}'

# 2. Pesquisar voos programados (São Paulo GRU -> Tóquio HND)
curl -s "http://localhost:8080/api/v1/flights?origin=GRU&destination=HND&sort=priceAsc&page=0&size=10"

# 3. Consultar mapa de assentos
curl -s "http://localhost:8080/api/v1/flights/<FLIGHT_ID>/seats"

# 4. Adquirir hold atômico com Idempotency-Key e W3C traceparent
curl -s -X POST "http://localhost:8080/api/v1/flights/<FLIGHT_ID>/seats/hold" \
  -H "Authorization: Bearer <JWT>" \
  -H "Idempotency-Key: hold-elena-12A-001" \
  -H "traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01" \
  -H "Content-Type: application/json" \
  -d '{"seatNumbers":["12A"]}'

# 5. Criar reserva autoritativa em BRL com preferências de bordo
curl -s -X POST http://localhost:8080/api/v1/reservations \
  -H "Authorization: Bearer <JWT>" \
  -H "Idempotency-Key: res-elena-12A-001" \
  -H "Content-Type: application/json" \
  -d '{
    "flightId":"<FLIGHT_ID>",
    "currency":"BRL",
    "mealPreference":"KAISEN_TASTING",
    "groundPrivilege":"CHAUFFEUR_TRANSFER",
    "passengers":[{"seatNumber":"12A","fullName":"Elena Rostova","documentNumber":"BR987654321","birthDate":"1992-06-14","nationality":"BR"}]
  }'

# 6. Executar saga de pagamento idempotente em 3 fases
curl -s -X POST http://localhost:8080/api/v1/payments \
  -H "Authorization: Bearer <JWT>" \
  -H "Content-Type: application/json" \
  -d '{"reservationId":"<RESERVATION_ID>","idempotencyKey":"pay-elena-12A-001","simulateOutcome":"APPROVE"}'

# 7. Verificar assinatura SKYBOOK-V2 e consultar saúde das dependências
curl -s -X POST http://localhost:8080/api/v1/boarding-passes/verify \
  -H "Authorization: Bearer <JWT>" \
  -H "Content-Type: application/json" \
  -d '{"qrPayload":"SKYBOOK-V2|SKB9X4K2|12A|SB801|<HMAC_HEX>"}'

curl -s http://localhost:8080/api/v1/health/dependencies
```

---

## 36. Apêndice Técnico B — Contratos JSON Schema v7, Alertas PromQL, Matriz PITest e Tuning JVM

### 36.1 Schema CNCF CloudEvents v1.0 (`reservation-confirmed-v1.json`)
```json
{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "title": "SkybookReservationConfirmedV1",
  "type": "object",
  "required": ["id", "source", "type", "specversion", "time", "data"],
  "properties": {
    "id": { "type": "string" },
    "source": { "type": "string" },
    "type": { "type": "string", "const": "com.skybook.reservation.confirmed.v1" },
    "specversion": { "type": "string", "const": "1.0" },
    "time": { "type": "string" },
    "correlationId": { "type": ["string", "null"] },
    "traceparent": { "type": ["string", "null"] },
    "data": {
      "type": "object",
      "required": ["reservationId", "bookingCode", "flightId", "currency", "totalAmount", "confirmedAt"],
      "properties": {
        "reservationId": { "type": "string" },
        "bookingCode": { "type": "string" },
        "flightId": { "type": "string" },
        "currency": { "type": "string" },
        "totalAmount": { "type": "number" },
        "confirmedAt": { "type": "string" }
      }
    }
  }
}
```

### 36.2 Regras Prometheus Versionadas (`docs/alerts/prometheus-skybook-alerts.yml`)
```yaml
groups:
  - name: skybook-sre-alerts
    rules:
      - alert: SkybookOutboxDeadLettersDetected
        expr: increase(skybook_outbox_dead_lettered_total[5m]) > 0
        for: 1m
        labels: { severity: critical, service: skybook-backend }
      - alert: SkybookHigh5xxErrorRate
        expr: >
          (sum(rate(http_server_requests_seconds_count{application="skybook-backend",outcome="SERVER_ERROR"}[5m]))
          / clamp_min(sum(rate(http_server_requests_seconds_count{application="skybook-backend"}[5m])), 0.001)) > 0.01
        for: 2m
        labels: { severity: critical, service: skybook-backend }
      - alert: SkybookApiLatencyP95Breach
        expr: histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{application="skybook-backend"}[5m])) by (le)) > 0.25
        for: 5m
        labels: { severity: warning, service: skybook-backend }
      - alert: SkybookSseSubscriberSpike
        expr: skybook_sse_active_subscribers{application="skybook-backend"} > 5000
        for: 3m
        labels: { severity: warning, service: skybook-backend }
```

### 36.3 Matriz Completa das 15 Classes Blindadas pelo PITest (`92%` Mutantes Mortos)
| # | Classe Alvo (`-Pmutation`) | Lógica Blindada | Mutantes Eliminados |
|---:|---|---|---|
| 1 | `FxRateService` | Câmbio multi-moeda, cache Redis e fallback | Multiplicação/divisão, `HALF_EVEN`, fallback |
| 2 | `BoardingPassSigner` | Assinatura e verificação HMAC-SHA256 `SKYBOOK-V2` | Tamper de 1 bit, comparação em tempo constante |
| 3 | `FlightInfo` | Cálculo `priceForCabin(CabinClass)` | Escala decimal e tarifa base |
| 4 | `FlightSeat` | `effectiveStatus(now)` e `canBeHeldBy(user, now)` | Fronteiras exatas de expiração e ownership |
| 5 | `CabinClass` | Multiplicadores e grupos de embarque | Mapeamento das 4 cabines (`1.00` a `4.50`) |
| 6 | `Reservation` | `isExpiredAt(now)` e `canBeCancelled()` | Transições válidas e inválidas de estado |
| 7 | `BookingCodeGenerator` | Geração de PNR | Comprimento, alfabeto seguro, não-nulo |
| 8 | `OutboxRelayScheduler` | Bulkhead `AtomicBoolean`, retries e DLQ | Transição para `FAILED` na 5ª tentativa e métricas |
| 9 | `TraceCorrelationFilter` | W3C `traceparent`, MDC e `X-Trace-Id` | Fallback de trace e limpeza `MDC.clear()` |
| 10 | `PiiCryptoConverter` | AES-256-GCM (`enc:v1:`) | IV aleatório único e integridade GCM |
| 11 | `JwtTokenService` | Emissão e validação HS256 | Expiração, claims e assinatura adulterada |
| 12 | `RateLimitFilter` | Quotas por rota, CIDR e HTTP `429` | Limites 10/6/20 req/min, `Retry-After`, fallback |
| 13 | `IdempotencyFilter` | Cache por principal, SHA-256, `409`/`422`/replay | Bypass `/payments`, liberação em `5xx` |
| 14 | `SkybookCloudEvent` | Fábrica CNCF CloudEvents v1.0 | `specversion`, `type`, `source`, `traceparent` |
| 15 | `SandboxPaymentGatewayAdapter` | Simulação determinística | `APPROVE` vs `DECLINE` e referência de provedor |

### 36.4 Tuning JVM, HikariCP & Pipeline CI/CD
```mermaid
flowchart LR
    PR["Push / Pull Request"] --> CI_SVC["Serviços CI: PostgreSQL 16 + Redis 7"]
    CI_SVC --> MVN["mvn clean verify (184 Testes + 14 ArchUnit + JaCoCo >= 80%)"]
    MVN --> TRIVY["Trivy Security Scan (FS & Dependências)"]
    TRIVY --> CD["cd.yml: Multi-Stage Docker Build (Java 21 ZGC) -> GHCR"]
    CD --> PERF["performance.yml: Perfis k6 Reprodutíveis"]
```

- **Virtual Threads (`spring.threads.virtual.enabled=true`):** Suporta milhares de conexões SSE e I/O concorrente com pegada mínima de memória.
- **Generational ZGC (`-XX:+UseZGC -XX:+ZGenerational`):** Pausas de GC sub-milissegundo no container Alpine.
- **HikariCP (`maximum-pool-size: 20`, `minimum-idle: 5`, `connection-timeout: 5000`):** Combinado com `open-in-view: false` e a Saga em 3 Fases.
