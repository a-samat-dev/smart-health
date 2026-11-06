-- Clinics wait for an administrator's approval before patients see them.
CREATE TABLE clinics
(
    id            UUID PRIMARY KEY,
    name          VARCHAR(200)  NOT NULL,
    description   VARCHAR(2000) NOT NULL,
    country       VARCHAR(100)  NOT NULL,
    city          VARCHAR(100)  NOT NULL,
    street        VARCHAR(200)  NOT NULL,
    house_number  VARCHAR(20)   NOT NULL,
    contact_email VARCHAR(255)  NOT NULL,
    contact_phone VARCHAR(30)   NOT NULL,
    website       VARCHAR(300),
    -- Doctors' working hours at the clinic are in this time zone.
    time_zone     VARCHAR(50)   NOT NULL,
    status        VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'INACTIVE')),
    created_at    TIMESTAMPTZ   NOT NULL,
    updated_at    TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_clinics_status_name ON clinics (status, name);

-- The users who manage a clinic; whoever creates it is the first.
CREATE TABLE clinic_admins
(
    clinic_id UUID NOT NULL REFERENCES clinics (id) ON DELETE CASCADE,
    user_id   UUID NOT NULL,
    PRIMARY KEY (clinic_id, user_id)
);

CREATE INDEX idx_clinic_admins_user_id ON clinic_admins (user_id);

-- A doctor working at a clinic, with their hours there. The doctor's name and specializations are copied from
-- sh-doctor-service when they join, so a clinic's page needs no other service.
CREATE TABLE clinic_doctors
(
    id              UUID PRIMARY KEY,
    clinic_id       UUID         NOT NULL REFERENCES clinics (id) ON DELETE CASCADE,
    doctor_id       UUID         NOT NULL,
    doctor_name     VARCHAR(201) NOT NULL,
    specializations VARCHAR(500) NOT NULL,
    work_start      TIME         NOT NULL,
    work_end        TIME         NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    UNIQUE (clinic_id, doctor_id),
    CHECK (work_end > work_start)
);

CREATE INDEX idx_clinic_doctors_doctor_id ON clinic_doctors (doctor_id);

CREATE TABLE clinic_doctor_days_off
(
    clinic_doctor_id UUID        NOT NULL REFERENCES clinic_doctors (id) ON DELETE CASCADE,
    day_of_week      VARCHAR(10) NOT NULL,
    PRIMARY KEY (clinic_doctor_id, day_of_week)
);

-- A clinic inviting a doctor, or a doctor asking to join a clinic. At most one is pending per pair.
CREATE TABLE membership_requests
(
    id          UUID PRIMARY KEY,
    clinic_id   UUID         NOT NULL REFERENCES clinics (id) ON DELETE CASCADE,
    doctor_id   UUID         NOT NULL,
    doctor_name VARCHAR(201) NOT NULL,
    direction   VARCHAR(20)  NOT NULL CHECK (direction IN ('INVITATION', 'APPLICATION')),
    status      VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED')),
    message     VARCHAR(500),
    created_by  UUID         NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    decided_at  TIMESTAMPTZ
);

CREATE UNIQUE INDEX idx_membership_requests_pending ON membership_requests (clinic_id, doctor_id) WHERE status = 'PENDING';
CREATE INDEX idx_membership_requests_doctor_id ON membership_requests (doctor_id, created_at DESC);
CREATE INDEX idx_membership_requests_clinic_id ON membership_requests (clinic_id, created_at DESC);
