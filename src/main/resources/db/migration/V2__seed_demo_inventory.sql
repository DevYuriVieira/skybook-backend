-- V2__seed_demo_inventory.sql
-- Demo Flight Inventory Provider (persisted in PostgreSQL, explicitly isolated from real GDS)

INSERT INTO airports (code, name, city, country, timezone) VALUES
    ('DXB', 'Dubai International Airport', 'Dubai', 'United Arab Emirates', 'Asia/Dubai'),
    ('LAX', 'Los Angeles International Airport', 'Los Angeles', 'United States', 'America/Los_Angeles'),
    ('JFK', 'John F. Kennedy International Airport', 'New York', 'United States', 'America/New_York'),
    ('LHR', 'London Heathrow Airport', 'London', 'United Kingdom', 'Europe/London'),
    ('GRU', 'Sao Paulo/Guarulhos International Airport', 'Sao Paulo', 'Brazil', 'America/Sao_Paulo'),
    ('CDG', 'Charles de Gaulle Airport', 'Paris', 'France', 'Europe/Paris'),
    ('HND', 'Tokyo Haneda Airport', 'Tokyo', 'Japan', 'Asia/Tokyo');

INSERT INTO airlines (id, code, name, country) VALUES
    ('11111111-1111-1111-1111-111111111101', 'SB', 'Skybook Royal Airways', 'United Arab Emirates'),
    ('11111111-1111-1111-1111-111111111102', 'AZ', 'Aurelia Intercontinental', 'United Kingdom'),
    ('11111111-1111-1111-1111-111111111103', 'LV', 'Lumiere Aviation', 'France');

INSERT INTO aircraft (id, model, manufacturer, total_seats, has_residence_suite) VALUES
    ('22222222-2222-2222-2222-222222222201', 'A380-800 Prestige', 'Airbus', 64, TRUE),
    ('22222222-2222-2222-2222-222222222202', 'B777-300ER Sovereign', 'Boeing', 48, FALSE);

-- Seat layouts for A380-800 Prestige (64 curated seats across 4 cabins for 3D experience)
-- First Class / The Residence (Rows 1-2, 4 suites)
INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions) VALUES
    ('22222222-2222-2222-2222-222222222201', '1A', 'FIRST', 1, 'A', -1.80, 0.00, -14.00, 3200.00, 'THE_RESIDENCE,PRIVATE_SHOWER,DOUBLE_BED,WINDOW', 'ADULT_ONLY'),
    ('22222222-2222-2222-2222-222222222201', '1K', 'FIRST', 1, 'K',  1.80, 0.00, -14.00, 3200.00, 'THE_RESIDENCE,PRIVATE_SHOWER,DOUBLE_BED,WINDOW', 'ADULT_ONLY'),
    ('22222222-2222-2222-2222-222222222201', '2A', 'FIRST', 2, 'A', -1.80, 0.00, -11.00, 2600.00, 'FIRST_SUITE,LIE_FLAT,WINDOW', NULL),
    ('22222222-2222-2222-2222-222222222201', '2K', 'FIRST', 2, 'K',  1.80, 0.00, -11.00, 2600.00, 'FIRST_SUITE,LIE_FLAT,WINDOW', NULL);

-- Business Class (Rows 4-7, 1-2-1 layout = 16 seats)
INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions)
SELECT
    '22222222-2222-2222-2222-222222222201',
    r || col.letter,
    'BUSINESS',
    r,
    col.letter,
    col.px,
    0.00,
    -7.50 + ((r - 4) * 2.10),
    1250.00,
    CASE WHEN col.letter IN ('A', 'K') THEN 'LIE_FLAT,DIRECT_AISLE,WINDOW' ELSE 'LIE_FLAT,DIRECT_AISLE' END,
    NULL
FROM generate_series(4, 7) AS r
CROSS JOIN (VALUES ('A', -2.10), ('D', -0.65), ('G', 0.65), ('K', 2.10)) AS col(letter, px);

-- Premium Economy (Rows 10-12, 2-2-2 layout = 18 seats; includes iconic Seat 12A)
INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions)
SELECT
    '22222222-2222-2222-2222-222222222201',
    r || col.letter,
    'PREMIUM_ECONOMY',
    r,
    col.letter,
    col.px,
    0.00,
    2.00 + ((r - 10) * 1.45),
    420.00,
    CASE WHEN col.letter IN ('A', 'K') THEN 'EXTRA_LEGROOM,RECLINE,WINDOW' ELSE 'EXTRA_LEGROOM,RECLINE' END,
    CASE WHEN r = 10 THEN 'BULKHEAD' ELSE NULL END
FROM generate_series(10, 12) AS r
CROSS JOIN (VALUES ('A', -2.35), ('B', -1.55), ('D', -0.45), ('G', 0.45), ('J', 1.55), ('K', 2.35)) AS col(letter, px);

-- Economy Class (Rows 15-18, 2-3-2 layout = 28 seats)
INSERT INTO seat_layouts (aircraft_id, seat_number, cabin_class, row_number, column_letter, position_x, position_y, position_z, extra_fee, features, restrictions)
SELECT
    '22222222-2222-2222-2222-222222222201',
    r || col.letter,
    'ECONOMY',
    r,
    col.letter,
    col.px,
    0.00,
    7.50 + ((r - 15) * 1.15),
    CASE WHEN col.letter IN ('A', 'K') THEN 45.00 ELSE 0.00 END,
    CASE WHEN col.letter IN ('A', 'K') THEN 'WINDOW' WHEN col.letter IN ('B', 'D', 'G', 'J') THEN 'AISLE' ELSE 'STANDARD' END,
    CASE WHEN r = 15 THEN 'EXIT_ROW' ELSE NULL END
FROM generate_series(15, 18) AS r
CROSS JOIN (VALUES ('A', -2.45), ('B', -1.75), ('D', -0.75), ('E', 0.00), ('G', 0.75), ('J', 1.75), ('K', 2.45)) AS col(letter, px);

-- Scheduled Demo Flights (relative to current timestamp so they stay bookable)
INSERT INTO flights (id, flight_number, airline_id, aircraft_id, origin_airport, destination_airport, departure_utc, arrival_utc, duration_minutes, stops, base_price, currency, status, gate) VALUES
    ('33333333-3333-3333-3333-333333333301', 'SB 215', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'DXB', 'LAX', NOW() + INTERVAL '2 days 08 hours', NOW() + INTERVAL '2 days 23 hours 50 minutes', 950, 0, 1180.00, 'USD', 'SCHEDULED', 'A12'),
    ('33333333-3333-3333-3333-333333333302', 'SB 408', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'DXB', 'LHR', NOW() + INTERVAL '3 days 10 hours', NOW() + INTERVAL '3 days 17 hours 25 minutes', 445, 0, 740.00, 'USD', 'SCHEDULED', 'B04'),
    ('33333333-3333-3333-3333-333333333303', 'AZ 102', '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222201', 'LHR', 'JFK', NOW() + INTERVAL '4 days 11 hours', NOW() + INTERVAL '4 days 18 hours 50 minutes', 470, 0, 690.00, 'USD', 'SCHEDULED', 'T5-19'),
    ('33333333-3333-3333-3333-333333333304', 'SB 890', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'GRU', 'DXB', NOW() + INTERVAL '5 days 01 hours', NOW() + INTERVAL '5 days 15 hours 30 minutes', 870, 0, 1290.00, 'USD', 'SCHEDULED', 'C08'),
    ('33333333-3333-3333-3333-333333333305', 'LV 771', '11111111-1111-1111-1111-111111111103', '22222222-2222-2222-2222-222222222201', 'CDG', 'HND', NOW() + INTERVAL '6 days 13 hours', NOW() + INTERVAL '7 days 02 hours 15 minutes', 765, 0, 1050.00, 'USD', 'SCHEDULED', 'E22');

-- Populate flight_seat_inventory for all seeded flights
INSERT INTO flight_seat_inventory (flight_id, seat_layout_id, status)
SELECT f.id, sl.id,
       CASE WHEN sl.seat_number IN ('4A', '5K', '11B', '15D', '16A', '17G') THEN 'BOOKED' ELSE 'AVAILABLE' END
FROM flights f
JOIN seat_layouts sl ON sl.aircraft_id = f.aircraft_id;
