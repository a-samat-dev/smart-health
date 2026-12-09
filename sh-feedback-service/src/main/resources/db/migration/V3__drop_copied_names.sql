-- Names belong to the services that own them: authors' to sh-user-service, doctors' to sh-doctor-service and
-- clinics' to sh-clinic-service. This service now asks them when it shows feedback, so they are no longer copied
-- here, and a renamed doctor or clinic shows its new name on old feedback too.
ALTER TABLE feedbacks
    DROP COLUMN author_name,
    DROP COLUMN doctor_name,
    DROP COLUMN clinic_name;
