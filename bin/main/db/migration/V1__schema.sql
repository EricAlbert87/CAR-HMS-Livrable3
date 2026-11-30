CREATE TABLE IF NOT EXISTS members (
 id UUID PRIMARY KEY, email VARCHAR(320) NOT NULL UNIQUE, full_name TEXT NOT NULL,
 telephone TEXT NOT NULL, address TEXT NOT NULL, birth_date DATE NOT NULL,
 emergency_name TEXT NOT NULL, emergency_phone TEXT NOT NULL,
 skill_level VARCHAR(30) NOT NULL, membership VARCHAR(30) NOT NULL,
 certificate_number TEXT, certificate_issued DATE, certificate_expires DATE,
 certificate_difficulty VARCHAR(30)
);
CREATE TABLE IF NOT EXISTS user_credentials (
 member_id UUID PRIMARY KEY REFERENCES members(id), password_hash TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS member_roles (
 member_id UUID NOT NULL REFERENCES members(id), role VARCHAR(30) NOT NULL,
 PRIMARY KEY(member_id,role)
);
CREATE TABLE IF NOT EXISTS invitation_codes (
 code VARCHAR(100) PRIMARY KEY, used_at TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS trails (
 id VARCHAR(100) PRIMARY KEY, name TEXT NOT NULL, difficulty VARCHAR(30) NOT NULL,
 hiking_allowed BOOLEAN NOT NULL, season VARCHAR(30) NOT NULL,
 meeting_point TEXT NOT NULL, lat DOUBLE PRECISION, lon DOUBLE PRECISION,
 geojson TEXT, source VARCHAR(40) NOT NULL DEFAULT 'NCC', synced_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS hikes (
 id UUID PRIMARY KEY, organizer_id UUID NOT NULL REFERENCES members(id),
 title TEXT NOT NULL, description TEXT NOT NULL,
 trail_id VARCHAR(100) NOT NULL REFERENCES trails(id),
 starts_at TIMESTAMPTZ NOT NULL, duration_minutes INTEGER NOT NULL,
 deadline TIMESTAMPTZ NOT NULL, capacity INTEGER NOT NULL,
 status VARCHAR(30) NOT NULL, cancellation_reason TEXT,
 meeting_lat DOUBLE PRECISION, meeting_lon DOUBLE PRECISION
);
CREATE INDEX IF NOT EXISTS ix_hikes_start ON hikes(starts_at);
CREATE TABLE IF NOT EXISTS registrations (
 id UUID PRIMARY KEY, hiker_id UUID NOT NULL REFERENCES members(id),
 hike_id UUID NOT NULL REFERENCES hikes(id), registered_at TIMESTAMPTZ NOT NULL,
 status VARCHAR(30) NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_active_registration ON registrations(hiker_id,hike_id) WHERE status <> 'CANCELLED';
CREATE INDEX IF NOT EXISTS ix_registrations_hike ON registrations(hike_id,registered_at);
CREATE TABLE IF NOT EXISTS event_log (
 id BIGSERIAL PRIMARY KEY, aggregate_id UUID NOT NULL, event_type TEXT NOT NULL,
 actor_id TEXT NOT NULL, occurred_at TIMESTAMPTZ NOT NULL, payload TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS notification_outbox (
 id BIGSERIAL PRIMARY KEY, recipient TEXT NOT NULL, subject TEXT NOT NULL,
 body TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 sent_at TIMESTAMPTZ, attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT
);
CREATE TABLE IF NOT EXISTS reminder_runs (
 hike_id UUID PRIMARY KEY REFERENCES hikes(id), sent_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
