-- Empties every table of every service, keeping the schemas: Flyway's history, so the services start as before,
-- and the specializations sh-doctor-service's migrations created. Tables a later migration adds are emptied too.
-- The files in RustFS stay, but no row points to them any more.
DO
$$
    DECLARE
        tables TEXT;
    BEGIN
        SELECT string_agg(format('%I.%I', schemaname, tablename), ', ')
        INTO tables
        FROM pg_tables
        WHERE schemaname IN ('user_service', 'doctor_service', 'clinic_service', 'appointment_service',
                             'feedback_service', 'medical_record_service', 'notification_service')
          AND tablename <> 'flyway_schema_history'
          AND (schemaname, tablename) <> ('doctor_service', 'specializations');

        IF tables IS NOT NULL THEN
            -- One statement, so the foreign keys between the tables do not get in the way.
            EXECUTE 'TRUNCATE ' || tables;
        END IF;
    END
$$;
