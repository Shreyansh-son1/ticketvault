CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(255) NOT NULL,
    role          VARCHAR(32)  NOT NULL
);

CREATE TABLE events (
    id        BIGSERIAL PRIMARY KEY,
    name      VARCHAR(255) NOT NULL,
    venue     VARCHAR(255) NOT NULL,
    starts_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE bookings (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users(id),
    event_id     BIGINT      NOT NULL REFERENCES events(id),
    status       VARCHAR(16) NOT NULL,
    total_cents  INTEGER     NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    expires_at   TIMESTAMPTZ
);
CREATE INDEX idx_bookings_user ON bookings(user_id);

CREATE TABLE seats (
    id              BIGSERIAL PRIMARY KEY,
    event_id        BIGINT      NOT NULL REFERENCES events(id),
    label           VARCHAR(16) NOT NULL,
    price_cents     INTEGER     NOT NULL,
    status          VARCHAR(16) NOT NULL,
    booking_id      BIGINT      REFERENCES bookings(id),
    hold_expires_at TIMESTAMPTZ,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_seat_event_label UNIQUE (event_id, label)
);
CREATE INDEX idx_seats_event   ON seats(event_id);
CREATE INDEX idx_seats_booking ON seats(booking_id);
CREATE INDEX idx_seats_expiry  ON seats(status, hold_expires_at);

CREATE TABLE idempotency_records (
    key        VARCHAR(80) PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users(id),
    booking_id BIGINT      NOT NULL REFERENCES bookings(id),
    created_at TIMESTAMPTZ NOT NULL
);

-- demo data
INSERT INTO events (name, venue, starts_at)
VALUES ('Coldplay - Music of the Spheres', 'DY Patil Stadium, Mumbai',
        NOW() + INTERVAL '30 days');

INSERT INTO seats (event_id, label, price_cents, status)
SELECT 1, 'A-' || g, 250000, 'AVAILABLE' FROM generate_series(1, 50) g;
