-- Doctors' names and specializations belong to sh-doctor-service, which the service now asks for them when it
-- shows a clinic's doctors or its requests, so they are no longer copied here.
ALTER TABLE clinic_doctors
    DROP COLUMN doctor_name,
    DROP COLUMN specializations;

ALTER TABLE membership_requests
    DROP COLUMN doctor_name;
