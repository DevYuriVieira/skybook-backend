ALTER TABLE reservation_passengers
    ALTER COLUMN document_number TYPE VARCHAR(255);

ALTER TABLE boarding_passes
    ALTER COLUMN qr_payload TYPE VARCHAR(512);

CREATE INDEX IF NOT EXISTS idx_flights_status_route_departure
    ON flights (status, origin_airport, destination_airport, departure_utc);

CREATE INDEX IF NOT EXISTS idx_seat_inventory_held_expires
    ON flight_seat_inventory (hold_expires_at)
    WHERE status = 'HELD';

CREATE INDEX IF NOT EXISTS idx_reservations_awaiting_expires
    ON reservations (expires_at)
    WHERE status = 'AWAITING_PAYMENT';

CREATE TABLE IF NOT EXISTS outbox_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type VARCHAR(60) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ,
    CONSTRAINT chk_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED'))
);

CREATE INDEX IF NOT EXISTS idx_outbox_pending_created
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';

INSERT INTO airports (code, name, city, country, timezone) VALUES
    ('SIN', 'Singapore Changi Airport', 'Singapore', 'Singapore', 'Asia/Singapore'),
    ('FCO', 'Leonardo da Vinci-Fiumicino Airport', 'Rome', 'Italy', 'Europe/Rome'),
    ('ZRH', 'Zurich Airport', 'Zurich', 'Switzerland', 'Europe/Zurich'),
    ('SYD', 'Sydney Kingsford Smith Airport', 'Sydney', 'Australia', 'Australia/Sydney'),
    ('LIS', 'Humberto Delgado Airport', 'Lisbon', 'Portugal', 'Europe/Lisbon')
ON CONFLICT (code) DO NOTHING;

INSERT INTO flights (id, flight_number, airline_id, aircraft_id, origin_airport, destination_airport, departure_utc, arrival_utc, duration_minutes, stops, base_price, currency, status, gate) VALUES
    ('33333333-3333-3333-3333-333333333306', 'SB 612', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'DXB', 'SIN', NOW() + INTERVAL '2 days 14 hours', NOW() + INTERVAL '2 days 21 hours 30 minutes', 450, 0, 820.00, 'USD', 'SCHEDULED', 'A07'),
    ('33333333-3333-3333-3333-333333333307', 'SB 740', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'SIN', 'SYD', NOW() + INTERVAL '3 days 09 hours', NOW() + INTERVAL '3 days 17 hours 05 minutes', 485, 0, 910.00, 'USD', 'SCHEDULED', 'C14'),
    ('33333333-3333-3333-3333-333333333308', 'LV 318', '11111111-1111-1111-1111-111111111103', '22222222-2222-2222-2222-222222222201', 'CDG', 'FCO', NOW() + INTERVAL '3 days 12 hours', NOW() + INTERVAL '3 days 14 hours 10 minutes', 130, 0, 360.00, 'USD', 'SCHEDULED', 'F11'),
    ('33333333-3333-3333-3333-333333333309', 'AZ 415', '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222201', 'LHR', 'ZRH', NOW() + INTERVAL '4 days 07 hours', NOW() + INTERVAL '4 days 08 hours 50 minutes', 110, 0, 340.00, 'USD', 'SCHEDULED', 'B18'),
    ('33333333-3333-3333-3333-333333333310', 'AZ 509', '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222201', 'GRU', 'LIS', NOW() + INTERVAL '5 days 22 hours', NOW() + INTERVAL '6 days 08 hours 15 minutes', 615, 0, 960.00, 'USD', 'SCHEDULED', 'D05'),
    ('33333333-3333-3333-3333-333333333311', 'SB 216', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'LAX', 'DXB', NOW() + INTERVAL '9 days 16 hours', NOW() + INTERVAL '10 days 07 hours 40 minutes', 940, 0, 1190.00, 'USD', 'SCHEDULED', 'B21'),
    ('33333333-3333-3333-3333-333333333312', 'LV 772', '11111111-1111-1111-1111-111111111103', '22222222-2222-2222-2222-222222222201', 'HND', 'CDG', NOW() + INTERVAL '11 days 11 hours', NOW() + INTERVAL '12 days 00 hours 20 minutes', 800, 0, 1080.00, 'USD', 'SCHEDULED', 'E09')
ON CONFLICT (id) DO NOTHING;

INSERT INTO flight_seat_inventory (flight_id, seat_layout_id, status)
SELECT f.id, sl.id,
       CASE WHEN sl.seat_number IN ('4A', '5K', '11B', '15D', '16A', '17G') THEN 'BOOKED' ELSE 'AVAILABLE' END
FROM flights f
JOIN seat_layouts sl ON sl.aircraft_id = f.aircraft_id
WHERE f.id IN (
    '33333333-3333-3333-3333-333333333306',
    '33333333-3333-3333-3333-333333333307',
    '33333333-3333-3333-3333-333333333308',
    '33333333-3333-3333-3333-333333333309',
    '33333333-3333-3333-3333-333333333310',
    '33333333-3333-3333-3333-333333333311',
    '33333333-3333-3333-3333-333333333312'
)
ON CONFLICT (flight_id, seat_layout_id) DO NOTHING;
