-- V4__expand_global_hubs_and_b777_inventory.sql
-- Adds Doha (DOH), Riyadh & AlUla (RUH), Auckland (AKL), Gold Coast (OOL),
-- seeds B777-300ER Sovereign 48-seat layout, and populates 8 bidirectional flights.

INSERT INTO airports (code, name, city, country, timezone) VALUES
    ('DOH', 'Hamad International Airport', 'Doha', 'Qatar', 'Asia/Qatar'),
    ('RUH', 'King Khalid International Airport', 'Riyadh', 'Saudi Arabia', 'Asia/Riyadh'),
    ('AKL', 'Auckland Airport', 'Auckland', 'New Zealand', 'Pacific/Auckland'),
    ('OOL', 'Gold Coast Airport', 'Gold Coast', 'Australia', 'Australia/Brisbane')
ON CONFLICT (code) DO NOTHING;

-- B777-300ER Sovereign: 48 curated seats across Business (12), Premium Economy (12), Economy (24)
INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions)
SELECT
    '22222222-2222-2222-2222-222222222202',
    r || col.letter,
    'BUSINESS',
    r,
    col.letter,
    col.px,
    0.00,
    -7.20 + ((r - 4) * 2.10),
    1150.00,
    CASE WHEN col.letter IN ('A', 'K') THEN 'LIE_FLAT,DIRECT_AISLE,WINDOW' ELSE 'LIE_FLAT,DIRECT_AISLE' END,
    NULL
FROM generate_series(4, 6) AS r
CROSS JOIN (VALUES ('A', -2.05), ('D', -0.65), ('G', 0.65), ('K', 2.05)) AS col(letter, px)
ON CONFLICT (aircraft_id, seat_number) DO NOTHING;

INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions)
SELECT
    '22222222-2222-2222-2222-222222222202',
    r || col.letter,
    'PREMIUM_ECONOMY',
    r,
    col.letter,
    col.px,
    0.00,
    1.60 + ((r - 10) * 1.45),
    390.00,
    CASE WHEN col.letter IN ('A', 'K') THEN 'EXTRA_LEGROOM,RECLINE,WINDOW' ELSE 'EXTRA_LEGROOM,RECLINE' END,
    CASE WHEN r = 10 THEN 'BULKHEAD' ELSE NULL END
FROM generate_series(10, 11) AS r
CROSS JOIN (VALUES ('A', -2.30), ('B', -1.50), ('D', -0.45), ('G', 0.45), ('J', 1.50), ('K', 2.30)) AS col(letter, px)
ON CONFLICT (aircraft_id, seat_number) DO NOTHING;

INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions)
SELECT
    '22222222-2222-2222-2222-222222222202',
    r || col.letter,
    'ECONOMY',
    r,
    col.letter,
    col.px,
    0.00,
    6.60 + ((r - 15) * 1.15),
    CASE WHEN col.letter IN ('A', 'K') THEN 45.00 ELSE 0.00 END,
    CASE WHEN col.letter IN ('A', 'K') THEN 'WINDOW' WHEN col.letter IN ('B', 'D', 'G', 'J') THEN 'AISLE' ELSE 'STANDARD' END,
    CASE WHEN r = 15 THEN 'EXIT_ROW' ELSE NULL END
FROM generate_series(15, 17) AS r
CROSS JOIN (VALUES ('A', -2.40), ('B', -1.70), ('D', -0.72), ('E', 0.00), ('G', 0.72), ('J', 1.70), ('K', 2.40)) AS col(letter, px)
ON CONFLICT (aircraft_id, seat_number) DO NOTHING;

INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions) VALUES
    ('22222222-2222-2222-2222-222222222202', '18A', 'ECONOMY', 18, 'A', -2.40, 0.00, 10.05, 45.00, 'WINDOW', NULL),
    ('22222222-2222-2222-2222-222222222202', '18B', 'ECONOMY', 18, 'B', -1.70, 0.00, 10.05, 0.00, 'AISLE', NULL),
    ('22222222-2222-2222-2222-222222222202', '18K', 'ECONOMY', 18, 'K',  2.40, 0.00, 10.05, 45.00, 'WINDOW', NULL)
ON CONFLICT (aircraft_id, seat_number) DO NOTHING;

-- Bidirectional routes serving DOH, RUH, AKL, and OOL
INSERT INTO flights (id, flight_number, airline_id, aircraft_id, origin_airport, destination_airport, departure_utc, arrival_utc, duration_minutes, stops, base_price, currency, status, gate) VALUES
    ('33333333-3333-3333-3333-333333333313', 'SB 502', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'LHR', 'DOH', NOW() + INTERVAL '2 days 06 hours', NOW() + INTERVAL '2 days 13 hours', 420, 0, 860.00, 'USD', 'SCHEDULED', 'B14'),
    ('33333333-3333-3333-3333-333333333314', 'SB 503', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'DOH', 'LHR', NOW() + INTERVAL '7 days 08 hours', NOW() + INTERVAL '7 days 15 hours 15 minutes', 435, 0, 880.00, 'USD', 'SCHEDULED', 'C02'),
    ('33333333-3333-3333-3333-333333333315', 'SB 518', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'CDG', 'RUH', NOW() + INTERVAL '3 days 07 hours', NOW() + INTERVAL '3 days 13 hours 30 minutes', 390, 0, 820.00, 'USD', 'SCHEDULED', 'E12'),
    ('33333333-3333-3333-3333-333333333316', 'SB 519', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'RUH', 'CDG', NOW() + INTERVAL '8 days 10 hours', NOW() + INTERVAL '8 days 16 hours 45 minutes', 405, 0, 835.00, 'USD', 'SCHEDULED', 'A18'),
    ('33333333-3333-3333-3333-333333333317', 'SB 842', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'SIN', 'AKL', NOW() + INTERVAL '4 days 08 hours', NOW() + INTERVAL '4 days 18 hours', 600, 0, 1090.00, 'USD', 'SCHEDULED', 'D22'),
    ('33333333-3333-3333-3333-333333333318', 'SB 843', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'AKL', 'SIN', NOW() + INTERVAL '9 days 09 hours', NOW() + INTERVAL '9 days 19 hours 15 minutes', 615, 0, 1110.00, 'USD', 'SCHEDULED', 'B09'),
    ('33333333-3333-3333-3333-333333333319', 'AZ 708', '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222202', 'SYD', 'OOL', NOW() + INTERVAL '5 days 03 hours', NOW() + INTERVAL '5 days 04 hours 30 minutes', 90, 0, 280.00, 'USD', 'SCHEDULED', 'C04'),
    ('33333333-3333-3333-3333-333333333320', 'AZ 709', '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222202', 'OOL', 'SYD', NOW() + INTERVAL '10 days 06 hours', NOW() + INTERVAL '10 days 07 hours 30 minutes', 90, 0, 285.00, 'USD', 'SCHEDULED', 'A03')
ON CONFLICT (id) DO NOTHING;

INSERT INTO flight_seat_inventory (flight_id, seat_layout_id, status)
SELECT f.id, sl.id,
       CASE WHEN sl.seat_number IN ('4A', '5K', '11B', '15D', '16A', '17G') THEN 'BOOKED' ELSE 'AVAILABLE' END
FROM flights f
JOIN seat_layouts sl ON sl.aircraft_id = f.aircraft_id
WHERE f.id IN (
    '33333333-3333-3333-3333-333333333313',
    '33333333-3333-3333-3333-333333333314',
    '33333333-3333-3333-3333-333333333315',
    '33333333-3333-3333-3333-333333333316',
    '33333333-3333-3333-3333-333333333317',
    '33333333-3333-3333-3333-333333333318',
    '33333333-3333-3333-3333-333333333319',
    '33333333-3333-3333-3333-333333333320'
)
ON CONFLICT (flight_id, seat_layout_id) DO NOTHING;
