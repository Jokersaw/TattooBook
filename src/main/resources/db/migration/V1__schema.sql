-- TattooBook | PostgreSQL 16+ | ЛР 3 | ТЗ v10, UI v6
-- Выполнять в пустой БД. Часовой пояс салона задаётся конфигурацией приложения.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE staff (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email varchar(254) NOT NULL,
    password_hash varchar(255) NOT NULL,
    role_code varchar(12) NOT NULL CHECK (role_code IN ('MASTER','ADMIN')),
    CONSTRAINT ck_staff_email CHECK (btrim(email) <> ''),
    CONSTRAINT ck_staff_hash CHECK (btrim(password_hash) <> '')
);
CREATE UNIQUE INDEX ux_staff_email ON staff (lower(email));

CREATE TABLE masters (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    staff_id bigint NOT NULL UNIQUE REFERENCES staff(id),
    full_name varchar(150) NOT NULL CHECK (btrim(full_name) <> ''),
    description text NOT NULL DEFAULT '',
    photo_url text,
    hourly_rate numeric(12,2) NOT NULL CHECK (hourly_rate > 0),
    is_active boolean NOT NULL DEFAULT true
);

CREATE TABLE styles (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(100) NOT NULL CHECK (btrim(name) <> '')
);
CREATE UNIQUE INDEX ux_styles_name ON styles (lower(name));

CREATE TABLE master_styles (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    master_id bigint NOT NULL REFERENCES masters(id),
    style_id bigint NOT NULL REFERENCES styles(id),
    UNIQUE (master_id, style_id)
);
CREATE INDEX ix_master_styles_style ON master_styles (style_id, master_id);

CREATE TABLE portfolio_photos (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    master_id bigint NOT NULL REFERENCES masters(id),
    style_id bigint REFERENCES styles(id),
    image_url text NOT NULL CHECK (btrim(image_url) <> '')
);
CREATE INDEX ix_portfolio_master ON portfolio_photos (master_id);

CREATE TABLE work_intervals (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    master_id bigint NOT NULL REFERENCES masters(id),
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    CONSTRAINT ck_work_order CHECK (ends_at > starts_at),
    CONSTRAINT ex_work_overlap EXCLUDE USING gist (
        master_id WITH =, tstzrange(starts_at, ends_at, '[)') WITH &&
    )
);
CREATE INDEX ix_work_master_start ON work_intervals (master_id, starts_at);

CREATE TABLE appointments (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    master_id bigint NOT NULL REFERENCES masters(id),
    client_name varchar(150) NOT NULL CHECK (btrim(client_name) <> ''),
    contact_channel varchar(10) NOT NULL CHECK (contact_channel IN ('PHONE','TELEGRAM')),
    contact_value varchar(100) NOT NULL CHECK (btrim(contact_value) <> ''),
    tattoo_description text NOT NULL CHECK (btrim(tattoo_description) <> ''),
    tattoo_size varchar(100) NOT NULL CHECK (btrim(tattoo_size) <> ''),
    tattoo_location varchar(150) NOT NULL CHECK (btrim(tattoo_location) <> ''),
    age_declared boolean NOT NULL CHECK (age_declared),
    data_consent boolean NOT NULL CHECK (data_consent),
    requested_start timestamptz NOT NULL,
    starts_at timestamptz,
    ends_at timestamptz,
    agreed_price numeric(12,2) CHECK (agreed_price >= 0),
    status varchar(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','CONFIRMED','REJECTED','CANCELLED','COMPLETED')),
    rejection_reason text,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_appointment_contact CHECK (
        (contact_channel = 'PHONE' AND contact_value ~ '^\+[1-9][0-9]{6,14}$') OR
        (contact_channel = 'TELEGRAM' AND contact_value ~ '^@[A-Za-z0-9_]+$')
    ),
    CONSTRAINT ck_appointment_agreement CHECK (
        (starts_at IS NULL AND ends_at IS NULL AND agreed_price IS NULL) OR
        (starts_at IS NOT NULL AND ends_at IS NOT NULL AND agreed_price IS NOT NULL
            AND extract(epoch FROM (ends_at - starts_at)) BETWEEN 1800 AND 28800
            AND mod(extract(epoch FROM (ends_at - starts_at)), 1800) = 0)
    ),
    CONSTRAINT ck_appointment_status_fields CHECK (
        (status IN ('PENDING','REJECTED') AND starts_at IS NULL) OR
        (status IN ('CONFIRMED','COMPLETED') AND starts_at IS NOT NULL) OR
        status = 'CANCELLED'
    ),
    CONSTRAINT ck_appointment_rejection CHECK (
        (status = 'REJECTED' AND rejection_reason IS NOT NULL AND btrim(rejection_reason) <> '') OR
        (status <> 'REJECTED' AND rejection_reason IS NULL)
    ),
    CONSTRAINT ex_appointment_overlap EXCLUDE USING gist (
        master_id WITH =, tstzrange(starts_at, ends_at, '[)') WITH &&
    ) WHERE (status IN ('CONFIRMED','COMPLETED'))
);
CREATE INDEX ix_appt_master_date ON appointments (master_id, (coalesce(starts_at, requested_start)));

CREATE TABLE reminders (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id bigint NOT NULL UNIQUE REFERENCES appointments(id),
    email varchar(254) NOT NULL CHECK (btrim(email) <> ''),
    lead_hours smallint NOT NULL CHECK (lead_hours IN (1,2,3,24)),
    send_at timestamptz,
    status varchar(12) NOT NULL DEFAULT 'WAITING'
        CHECK (status IN ('WAITING','SCHEDULED','SENT','FAILED','SKIPPED','CANCELLED')),
    sent_at timestamptz,
    CONSTRAINT ck_reminder_schedule CHECK (
        (status = 'WAITING' AND send_at IS NULL) OR
        (status IN ('SCHEDULED','SENT','FAILED','SKIPPED') AND send_at IS NOT NULL) OR
        status = 'CANCELLED'
    ),
    CONSTRAINT ck_reminder_sent CHECK ((status = 'SENT') = (sent_at IS NOT NULL))
);
CREATE INDEX ix_reminder_due ON reminders (send_at) WHERE status = 'SCHEDULED';

-- Межтабличные проверки выполняются в сервисных транзакциях, см. TattooBook_DB_v4_notes.md.
-- При подтверждении/переносе, изменении расписания и деактивации:
-- сначала SELECT id FROM masters WHERE id = :master_id FOR UPDATE;
-- затем проверки, изменение записи/расписания и напоминания в одной транзакции.
