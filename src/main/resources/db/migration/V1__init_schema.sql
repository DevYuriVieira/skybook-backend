-- V1__init_schema.sql
-- Skybook Core Relational Schema (PostgreSQL 16+)

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Users & Authentication
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(180) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(40),
    role VARCHAR(30) NOT NULL DEFAULT 'CUSTOMER',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_users_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
);

-- 2. Airports
CREATE TABLE airports (
    code CHAR(3) PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    city VARCHAR(100) NOT NULL,
    country VARCHAR(100) NOT NULL,
    timezone VARCHAR(60) NOT NULL
);

-- 3. Airlines
CREATE TABLE airlines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(10) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    country VARCHAR(80) NOT NULL
);

-- 4. Aircraft & Seat Layouts
CREATE TABLE aircraft (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model VARCHAR(80) NOT NULL UNIQUE,
    manufacturer VARCHAR(80) NOT NULL,
    total_seats INTEGER NOT NULL,
    has_residence_suite BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE seat_layouts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aircraft_id UUID NOT NULL REFERENCES aircraft(id) ON DELETE CASCADE,
    seat_number VARCHAR(8) NOT NULL,
    cabin_class VARCHAR(25) NOT NULL,
    row_number INTEGER NOT NULL,
    column_letter VARCHAR(4) NOT NULL,
    position_x NUMERIC(6, 2) NOT NULL,
    position_y NUMERIC(6, 2) NOT NULL,
    position_z NUMERIC(6, 2) NOT NULL,
    extra_fee NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    features VARCHAR(255),
    restrictions VARCHAR(255),
    CONSTRAINT uq_aircraft_seat_number UNIQUE (aircraft_id, seat_number),
    CONSTRAINT chk_seat_cabin_class CHECK (cabin_class IN ('ECONOMY', 'PREMIUM_ECONOMY', 'BUSINESS', 'FIRST'))
);

-- 5. Flights & Seat Inventory
CREATE TABLE flights (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    flight_number VARCHAR(16) NOT NULL,
    airline_id UUID NOT NULL REFERENCES airlines(id),
    aircraft_id UUID NOT NULL REFERENCES aircraft(id),
    origin_airport CHAR(3) NOT NULL REFERENCES airports(code),
    destination_airport CHAR(3) NOT NULL REFERENCES airports(code),
    departure_utc TIMESTAMPTZ NOT NULL,
    arrival_utc TIMESTAMPTZ NOT NULL,
    duration_minutes INTEGER NOT NULL,
    stops INTEGER NOT NULL DEFAULT 0,
    base_price NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'USD',
    status VARCHAR(25) NOT NULL DEFAULT 'SCHEDULED',
    gate VARCHAR(10),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_flight_airports_diff CHECK (origin_airport <> destination_airport),
    CONSTRAINT chk_flight_status CHECK (status IN ('SCHEDULED', 'BOARDING', 'DEPARTED', 'CANCELLED'))
);

CREATE INDEX idx_flights_search ON flights (origin_airport, destination_airport, departure_utc);

CREATE TABLE flight_seat_inventory (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    flight_id UUID NOT NULL REFERENCES flights(id) ON DELETE CASCADE,
    seat_layout_id UUID NOT NULL REFERENCES seat_layouts(id),
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    held_by_user_id UUID REFERENCES users(id),
    hold_expires_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_flight_seat UNIQUE (flight_id, seat_layout_id),
    CONSTRAINT chk_seat_inventory_status CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED'))
);

CREATE INDEX idx_seat_inventory_flight ON flight_seat_inventory (flight_id, status);

-- 6. Reservations & Passengers
CREATE TABLE reservations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_code VARCHAR(12) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    flight_id UUID NOT NULL REFERENCES flights(id),
    cabin_class VARCHAR(25) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_PASSENGERS',
    total_amount NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'USD',
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_reservation_status CHECK (
        status IN ('PENDING_PASSENGERS', 'AWAITING_PAYMENT', 'CONFIRMED', 'EXPIRED', 'CANCELLED')
    )
);

CREATE INDEX idx_reservations_user ON reservations (user_id, created_at DESC);

CREATE TABLE reservation_passengers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL REFERENCES reservations(id) ON DELETE CASCADE,
    seat_inventory_id UUID NOT NULL REFERENCES flight_seat_inventory(id),
    full_name VARCHAR(150) NOT NULL,
    document_number VARCHAR(50) NOT NULL,
    birth_date DATE NOT NULL,
    nationality VARCHAR(60) NOT NULL,
    email VARCHAR(180),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 7. Payments (Sandbox/Gateway-Ready with Idempotency)
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL REFERENCES reservations(id),
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    amount NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'USD',
    provider VARCHAR(40) NOT NULL DEFAULT 'SKYBOOK_SANDBOX',
    provider_reference VARCHAR(120),
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    failure_reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED'))
);

-- 8. Boarding Passes
CREATE TABLE boarding_passes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_passenger_id UUID NOT NULL UNIQUE REFERENCES reservation_passengers(id) ON DELETE CASCADE,
    pass_code VARCHAR(32) NOT NULL UNIQUE,
    gate VARCHAR(10) NOT NULL,
    boarding_group VARCHAR(20) NOT NULL,
    qr_payload VARCHAR(255) NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
