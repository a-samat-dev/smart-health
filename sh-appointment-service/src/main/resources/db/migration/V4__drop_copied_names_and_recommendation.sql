-- Names belong to the services that own them: doctors' and specializations' to sh-doctor-service, patients' to
-- sh-user-service and clinics' to sh-clinic-service. This service now asks them when it shows appointments, so
-- they are no longer copied here.
ALTER TABLE appointments
    DROP COLUMN doctor_name,
    DROP COLUMN client_name,
    DROP COLUMN specialization_name,
    DROP COLUMN clinic_name;

-- A visit's recommendation belongs to its medical record, which sh-medical-record-service keeps. The
-- recommendations written here so far came from sh-dummy-appointment-recommender and are not kept.
ALTER TABLE appointments
    DROP COLUMN recommendation,
    DROP COLUMN recommended_at;

ALTER TABLE appointment_history
    DROP COLUMN recommendation;
