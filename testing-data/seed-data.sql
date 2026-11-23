-- Fills the services' schemas with testing data; run clear-data.sql first. The README describes the data.
-- It runs in one transaction, so it creates everything or nothing.

BEGIN;

-- Days and times are those of Kazakhstan, and the "random" values are the same on every run.
SET LOCAL TIME ZONE 'Asia/Almaty';
DO
$$
    BEGIN
        PERFORM setseed(0.42);
    END
$$;

-- How many test users there are, how many patients there are for each doctor, and how many clinics. The test
-- users are doctors and patients in that ratio: 1,000,000 are 9,900 doctors and 990,100 patients. Every clinic's
-- admin is one of the patients. The administrator, admin@test.com, comes on top of them.
CREATE TEMP TABLE seed_counts ON COMMIT DROP AS
SELECT users,
       clinics,
       users / (patients_per_doctor + 1)         AS doctors,
       users - users / (patients_per_doctor + 1) AS patients
FROM (VALUES (1000000, 100, 500)) AS settings (users, patients_per_doctor, clinics);

DO
$$
    DECLARE
        counts seed_counts%ROWTYPE;
    BEGIN
        -- The PATIENT role arrived with sh-user-service's migration V7, which Flyway applies when the service starts.
        IF NOT EXISTS (SELECT FROM user_service.flyway_schema_history WHERE version = '7' AND success) THEN
            RAISE EXCEPTION 'The user_service schema has no PATIENT role yet: start the current sh-user-service once, so Flyway applies migration V7';
        END IF;
        IF EXISTS (SELECT FROM user_service.users) THEN
            RAISE EXCEPTION 'There are users already: run clear-data.sql first';
        END IF;

        SELECT * INTO counts FROM seed_counts;
        IF counts.doctors < 1 OR counts.clinics < 1 OR counts.clinics > counts.patients THEN
            RAISE EXCEPTION 'Use at least one doctor, and from 1 clinic up to one per patient (% users, % doctors and % clinics give % patients)',
                counts.users, counts.doctors, counts.clinics, counts.patients;
        END IF;
    END
$$;

-- A mobile number in Kazakhstan, such as +7 701 234 56 78.
CREATE OR REPLACE FUNCTION pg_temp.random_phone() RETURNS TEXT
    LANGUAGE sql AS
$$
SELECT format('+7 7%s %s %s %s', lpad((random() * 99)::INT::TEXT, 2, '0'), lpad((random() * 999)::INT::TEXT, 3, '0'),
              lpad((random() * 99)::INT::TEXT, 2, '0'), lpad((random() * 99)::INT::TEXT, 2, '0'))
$$;

CREATE OR REPLACE FUNCTION pg_temp.random_street() RETURNS TEXT
    LANGUAGE sql AS
$$
SELECT streets[1 + floor(random() * cardinality(streets))::INT]
FROM (SELECT ARRAY ['Abay Avenue', 'Dostyk Avenue', 'Kabanbay Batyr Avenue', 'Turan Avenue', 'Respublika Avenue',
    'Seifullin Street', 'Tole Bi Street', 'Al-Farabi Avenue', 'Satpayev Street', 'Kenesary Street',
    'Mangilik El Avenue', 'Zhibek Zholy Street', 'Baitursynov Street', 'Auezov Street', 'Bogenbay Batyr Street',
    'Kunayev Street'] AS streets) AS list
$$;

-- Users ------------------------------------------------------------------------------------------------------------

-- Test user n has the id that ends in n, so test-42@test.com is 00000000-0000-0000-0000-000000000042. The first
-- ones are the doctors and the rest are patients.
CREATE TEMP TABLE seed_users ON COMMIT DROP AS
SELECT n,
       ('00000000-0000-0000-0000-' || lpad(n::TEXT, 12, '0'))::UUID AS id,
       'test-' || n                                                 AS name,
       CASE
           WHEN n <= doctors THEN 'DOCTOR'
           ELSE 'PATIENT'
           END                                                      AS role
FROM seed_counts,
     generate_series(1, users) AS n;

-- The one administrator, with an id of its own after 0002 and the ADMIN role alone.
-- Every account has a phone number and a date of birth, which sign-up requires.
INSERT INTO user_service.users (id, email, password_hash, first_name, last_name, phone_number, date_of_birth,
                                created_at, updated_at)
VALUES ('00000000-0000-0000-0002-000000000001', 'admin@test.com',
        -- Test1111!, hashed with BCrypt.
        '$2a$10$NGtlBBAaYJB.cbv4JYvT5uvOCd6lYK4lAg4KQ/brChNw/zipKhO/e',
        'admin', 'admin', pg_temp.random_phone(), DATE '1985-01-01', now() - INTERVAL '700 days',
        now() - INTERVAL '700 days');

INSERT INTO user_service.user_roles (user_id, role)
VALUES ('00000000-0000-0000-0002-000000000001', 'ADMIN');

CREATE TEMP TABLE seed_patients ON COMMIT DROP AS
SELECT seed_users.*, row_number() OVER (ORDER BY n) - 1 AS position
FROM seed_users
WHERE role = 'PATIENT';

INSERT INTO user_service.users (id, email, password_hash, first_name, last_name, phone_number, date_of_birth,
                                created_at, updated_at)
SELECT id,
       name || '@test.com',
       -- Test1111!, hashed with BCrypt.
       '$2a$10$NGtlBBAaYJB.cbv4JYvT5uvOCd6lYK4lAg4KQ/brChNw/zipKhO/e',
       name,
       name,
       pg_temp.random_phone(),
       DATE '1950-01-01' + (random() * (DATE '2006-12-31' - DATE '1950-01-01'))::INT,
       joined,
       joined
FROM (SELECT *, now() - INTERVAL '400 days' - random() * INTERVAL '300 days' AS joined FROM seed_users) AS users;

-- DOCTOR (which includes everything PATIENT allows) or PATIENT.
INSERT INTO user_service.user_roles (user_id, role)
SELECT id, role
FROM seed_users;

-- Clinic c is run by patient c.
INSERT INTO user_service.user_roles (user_id, role)
SELECT seed_patients.id, 'CLINIC_ADMIN'
FROM seed_patients,
     seed_counts
WHERE position < clinics;

-- Cities -----------------------------------------------------------------------------------------------------------

-- 40% of the clinics are in Astana, 40% in Almaty and 2% in each of ten other cities: every 50 clinics take the
-- 50 places below in turn. Since 2024 all of Kazakhstan keeps UTC+5, under these zone names.
CREATE TEMP TABLE seed_cities
(
    position  INT,
    city      TEXT,
    time_zone TEXT,
    places    INT
) ON COMMIT DROP;

INSERT INTO seed_cities
VALUES (1, 'Astana', 'Asia/Almaty', 20),
       (2, 'Almaty', 'Asia/Almaty', 20),
       (3, 'Shymkent', 'Asia/Almaty', 1),
       (4, 'Karaganda', 'Asia/Almaty', 1),
       (5, 'Aktobe', 'Asia/Aqtobe', 1),
       (6, 'Taraz', 'Asia/Almaty', 1),
       (7, 'Pavlodar', 'Asia/Almaty', 1),
       (8, 'Ust-Kamenogorsk', 'Asia/Almaty', 1),
       (9, 'Semey', 'Asia/Almaty', 1),
       (10, 'Atyrau', 'Asia/Atyrau', 1),
       (11, 'Kostanay', 'Asia/Qostanay', 1),
       (12, 'Kyzylorda', 'Asia/Qyzylorda', 1);

-- Clinics ----------------------------------------------------------------------------------------------------------

-- Clinic c has the id that ends in c, after 0001, such as 00000000-0000-0000-0001-000000000017.
CREATE TEMP TABLE seed_clinics ON COMMIT DROP AS
SELECT c,
       ('00000000-0000-0000-0001-' || lpad(c::TEXT, 12, '0'))::UUID AS id,
       'Test Clinic ' || c                                          AS name,
       city.city,
       city.time_zone,
       row_number() OVER (PARTITION BY city.city ORDER BY c) - 1    AS rank_in_city,
       count(*) OVER (PARTITION BY city.city)                       AS city_clinics
FROM seed_counts
         CROSS JOIN generate_series(1, seed_counts.clinics) AS c
         JOIN (SELECT *, sum(places) OVER (ORDER BY position) - places AS first_place FROM seed_cities) AS city
              ON (c - 1) % 50 >= city.first_place AND (c - 1) % 50 < city.first_place + city.places;

INSERT INTO clinic_service.clinics (id, name, description, country, city, street, house_number, contact_email,
                                    contact_phone, website, time_zone, status, created_at, updated_at)
SELECT id,
       name,
       'A test clinic in ' || city || ': general practice, specialists and diagnostics.',
       'Kazakhstan',
       city,
       pg_temp.random_street(),
       (1 + floor(random() * 200))::TEXT,
       'clinic-' || c || '@test.com',
       pg_temp.random_phone(),
       NULL,
       time_zone,
       'ACTIVE',
       opened,
       opened
FROM (SELECT *, now() - INTERVAL '90 days' - random() * INTERVAL '300 days' AS opened FROM seed_clinics) AS clinics;

INSERT INTO clinic_service.clinic_admins (clinic_id, user_id)
SELECT seed_clinics.id, seed_patients.id
FROM seed_clinics
         JOIN seed_patients ON seed_patients.position = seed_clinics.c - 1;

-- Doctors ----------------------------------------------------------------------------------------------------------

-- Each city gets doctors in proportion to its clinics (largest remainders round them), so every clinic has one.
CREATE TEMP TABLE seed_city_doctors ON COMMIT DROP AS
WITH quotas AS (SELECT city.position,
                       city.city,
                       city.time_zone,
                       count(*) * counts.doctors::NUMERIC / counts.clinics AS exact
                FROM seed_clinics
                         JOIN seed_cities AS city USING (city)
                         CROSS JOIN seed_counts AS counts
                GROUP BY city.position, city.city, city.time_zone, counts.doctors, counts.clinics),
     rounded AS (SELECT *,
                        floor(exact)::INT                                                AS whole,
                        row_number() OVER (ORDER BY exact - floor(exact) DESC, position) AS remainder_rank
                 FROM quotas)
SELECT position,
       city,
       time_zone,
       whole + CASE
                   WHEN remainder_rank <= (SELECT doctors FROM seed_counts) - (SELECT sum(whole) FROM rounded) THEN 1
                   ELSE 0 END AS doctors
FROM rounded;

ALTER TABLE seed_city_doctors
    ADD COLUMN first_doctor INT;
UPDATE seed_city_doctors
SET first_doctor = offsets.first_doctor
FROM (SELECT city, sum(doctors) OVER (ORDER BY position) - doctors AS first_doctor FROM seed_city_doctors) AS offsets
WHERE offsets.city = seed_city_doctors.city;

CREATE TEMP TABLE seed_specializations ON COMMIT DROP AS
SELECT row_number() OVER (ORDER BY id) - 1 AS position, id, name
FROM doctor_service.specializations;

-- Doctor d is test user d + 1. Doctors take the specializations in turn, so each has as many doctors as the others,
-- give or take one.
CREATE TEMP TABLE seed_doctors ON COMMIT DROP AS
SELECT d,
       seed_users.id,
       seed_users.name,
       city.city,
       city.time_zone,
       d - city.first_doctor AS rank_in_city,
       specialization.id     AS specialization_id,
       specialization.name   AS specialization_name
FROM seed_counts
         CROSS JOIN generate_series(0, seed_counts.doctors - 1) AS d
         JOIN seed_city_doctors AS city ON d >= city.first_doctor AND d < city.first_doctor + city.doctors
         JOIN seed_users ON seed_users.n = d + 1
         JOIN seed_specializations AS specialization
              ON specialization.position = d % (SELECT count(*) FROM seed_specializations);

INSERT INTO doctor_service.doctors (user_id, first_name, last_name, license_number, license_file_url, country, city,
                                    street, house_number, contact_email, contact_phone, work_start, work_end,
                                    time_zone, status, created_at, updated_at)
SELECT id,
       name,
       name,
       'KZ-TEST-' || lpad((d + 1)::TEXT, 7, '0'),
       -- Where sh-doctor-service keeps a license file; it reads only the path, /{bucket}/{doctor id}/license.pdf.
       'http://localhost:9000/doctor-licenses/' || id || '/license.pdf',
       'Kazakhstan',
       city,
       pg_temp.random_street(),
       (1 + floor(random() * 200))::TEXT,
       name || '@test.com',
       pg_temp.random_phone(),
       TIME '09:00',
       TIME '18:00',
       time_zone,
       'ACTIVE',
       registered,
       registered
FROM (SELECT *, now() - INTERVAL '90 days' - random() * INTERVAL '300 days' AS registered FROM seed_doctors) AS doctors;

INSERT INTO doctor_service.doctor_specializations (doctor_id, specialization_id)
SELECT id, specialization_id
FROM seed_doctors;

INSERT INTO doctor_service.doctor_days_off (doctor_id, day_of_week)
SELECT id, day_of_week
FROM seed_doctors,
     unnest(ARRAY ['SATURDAY', 'SUNDAY']) AS day_of_week;

-- Clinics take the doctors of their city in turn. With more doctors than clinics, each doctor works at one clinic
-- and each clinic has as many doctors as the others, give or take one; with fewer, each clinic has one doctor and
-- each doctor works at as many clinics as the others, give or take one.
CREATE TEMP TABLE seed_clinic_doctors ON COMMIT DROP AS
SELECT gen_random_uuid()                                              AS id,
       clinic.c,
       clinic.id                                                      AS clinic_id,
       clinic.name                                                    AS clinic_name,
       clinic.time_zone,
       doctor.d,
       doctor.id                                                      AS doctor_id,
       doctor.name || ' ' || doctor.name                              AS doctor_name,
       doctor.specialization_id,
       doctor.specialization_name,
       row_number() OVER (PARTITION BY clinic.c ORDER BY doctor.d) - 1 AS rank_in_clinic,
       count(*) OVER (PARTITION BY clinic.c)                          AS clinic_doctors
FROM seed_clinics AS clinic
         JOIN seed_city_doctors AS city ON city.city = clinic.city AND city.doctors > 0
         JOIN seed_doctors AS doctor
              ON doctor.city = clinic.city
                  AND (doctor.rank_in_city % clinic.city_clinics = clinic.rank_in_city
                      OR clinic.rank_in_city % city.doctors = doctor.rank_in_city);

INSERT INTO clinic_service.clinic_doctors (id, clinic_id, doctor_id, doctor_name, specializations, work_start,
                                           work_end, created_at, updated_at)
SELECT id,
       clinic_id,
       doctor_id,
       doctor_name,
       specialization_name,
       TIME '09:00',
       TIME '18:00',
       -- Before the first visits, which start some 28 days ago and were booked up to two weeks earlier.
       now() - INTERVAL '60 days',
       now() - INTERVAL '60 days'
FROM seed_clinic_doctors;

INSERT INTO clinic_service.clinic_doctor_days_off (clinic_doctor_id, day_of_week)
SELECT id, day_of_week
FROM seed_clinic_doctors,
     unnest(ARRAY ['SATURDAY', 'SUNDAY']) AS day_of_week;

-- Appointments -----------------------------------------------------------------------------------------------------

-- The 40 working days before today, for the visits that took place, and the 20 after it, for the ones coming up.
CREATE TEMP TABLE seed_days ON COMMIT DROP AS
SELECT TRUE AS past, row_number() OVER (ORDER BY day DESC) - 1 AS position, day
FROM (SELECT day::DATE
      FROM generate_series(current_date - 70, current_date - 1, INTERVAL '1 day') AS day
      WHERE extract(ISODOW FROM day) < 6
      ORDER BY day DESC
      LIMIT 40) AS days
UNION ALL
SELECT FALSE, row_number() OVER (ORDER BY day) - 1, day
FROM (SELECT day::DATE
      FROM generate_series(current_date + 1, current_date + 40, INTERVAL '1 day') AS day
      WHERE extract(ISODOW FROM day) < 6
      ORDER BY day
      LIMIT 20) AS days;

-- Each patient has a doctor at a clinic: the clinics take the patients in turn, and each clinic's doctors take its
-- patients in turn, so every clinic and doctor, and with them every city and specialization, has its share of
-- patients. The offset keeps a clinic admin from visiting their own clinic.
CREATE TEMP TABLE seed_patient_doctors ON COMMIT DROP AS
SELECT patient.id                          AS client_id,
       patient.name || ' ' || patient.name AS client_name,
       clinic_doctor.*
FROM seed_patients AS patient
         CROSS JOIN seed_counts AS counts
         JOIN seed_clinic_doctors AS clinic_doctor
              ON clinic_doctor.c = (patient.position + counts.clinics / 2) % counts.clinics + 1
                  AND clinic_doctor.rank_in_clinic = patient.position / counts.clinics % clinic_doctor.clinic_doctors;

-- Half of the patients, chosen at random, have been to their doctor 1 to 5 times.
CREATE TEMP TABLE seed_visitors ON COMMIT DROP AS
SELECT client_id, 1 + floor(random() * 5)::INT AS visits
FROM (SELECT client_id, row_number() OVER (ORDER BY random()) AS draw FROM seed_patient_doctors) AS drawn,
     seed_counts
WHERE draw <= patients / 2;

-- Every patient also has a visit coming up with their doctor. A doctor's k-th visit on one side of today is on day
-- k % (that side's days), at a slot of 30 minutes between 09:00 and 18:00 that no other visit of theirs that day
-- has: up to 720 visits that took place and 360 coming up a doctor.
CREATE TEMP TABLE seed_appointments ON COMMIT DROP AS
SELECT visit.*,
       (day.day + TIME '09:00'
           + ((visit.k / days.days * 7 + visit.d * 5 + day.position * 3) % 18) * INTERVAL '30 minutes')
           AT TIME ZONE visit.time_zone AS start_time
FROM (SELECT gen_random_uuid()                                                          AS appointment_id,
             visits.*,
             row_number() OVER (PARTITION BY visits.doctor_id, visits.past ORDER BY random()) - 1 AS k
      FROM (SELECT patient_doctor.*, FALSE AS past
            FROM seed_patient_doctors AS patient_doctor
            UNION ALL
            SELECT patient_doctor.*, TRUE
            FROM seed_patient_doctors AS patient_doctor
                     JOIN seed_visitors AS visitor USING (client_id)
                     CROSS JOIN generate_series(1, visitor.visits)) AS visits) AS visit
         JOIN (SELECT past, count(*) AS days FROM seed_days GROUP BY past) AS days USING (past)
         JOIN seed_days AS day ON day.past = visit.past AND day.position = visit.k % days.days;

INSERT INTO appointment_service.appointments (id, doctor_id, doctor_name, client_id, client_name, specialization_id,
                                              specialization_name, start_time, end_time, notes, created_at,
                                              updated_at, clinic_id, clinic_name)
SELECT appointment_id,
       doctor_id,
       doctor_name,
       client_id,
       client_name,
       specialization_id,
       specialization_name,
       start_time,
       start_time + INTERVAL '30 minutes',
       (ARRAY ['Headache for a week', 'Annual check-up', 'Follow-up after tests', 'Back pain',
           'Cough and fever', NULL, NULL])[1 + floor(random() * 7)::INT],
       booked,
       booked,
       clinic_id,
       clinic_name
FROM (SELECT *,
             CASE
                 WHEN past THEN start_time - (1 + random() * 13) * INTERVAL '1 day'
                 ELSE now() - random() * INTERVAL '14 days'
                 END AS booked
      FROM seed_appointments) AS appointments;

-- Medical records --------------------------------------------------------------------------------------------------

-- After about 4 in 5 of the visits that took place, the doctor wrote a recommendation, within a day.
INSERT INTO medical_record_service.medical_records (id, appointment_id, doctor_id, client_id, recommendation,
                                                   created_at, updated_at)
SELECT gen_random_uuid(),
       appointment_id,
       doctor_id,
       client_id,
       (ARRAY ['Drink more water and rest for three days.',
           'Take ibuprofen 400 mg after meals when the pain comes back, no more than three times a day.',
           'Do a complete blood count and come back with the results.',
           'Walk for 30 minutes every day and cut down on salt.',
           'Back exercises twice a day; avoid lifting anything heavy for two weeks.',
           'Sleep at least 7 hours and limit screens before bed.',
           'Keep a diary of your blood pressure, mornings and evenings, for two weeks.',
           'Everything looks fine; see you at the next annual check-up.',
           'Gargle with warm salt water and take paracetamol for the fever.',
           'Get an ultrasound and book a follow-up visit in a month.'])[1 + floor(random() * 10)::INT],
       written,
       written
FROM (SELECT *, least(start_time + INTERVAL '30 minutes' + random() * INTERVAL '1 day', now()) AS written
      FROM seed_appointments
      WHERE past) AS visits
WHERE random() < 0.8;

-- Feedback ---------------------------------------------------------------------------------------------------------

-- Each doctor is rated by 0 to 50 of their patients, a number chosen at random: first the ones who have been to
-- them, then the ones with a visit coming up. Most ratings are good, and most come with a review.
CREATE TEMP TABLE seed_feedbacks ON COMMIT DROP AS
SELECT patient.*, (ARRAY [5, 5, 5, 5, 4, 4, 4, 3, 3, 2, 1, 0])[1 + floor(random() * 12)::INT] AS rating
FROM (SELECT id AS doctor_id, floor(random() * 51)::INT AS feedbacks FROM seed_doctors) AS doctor
         JOIN (SELECT doctor_id,
                      doctor_name,
                      client_id,
                      client_name,
                      max(start_time) FILTER (WHERE past) + INTERVAL '30 minutes'                  AS visited,
                      row_number() OVER (PARTITION BY doctor_id ORDER BY bool_or(past) DESC, random()) AS draw
               FROM seed_appointments
               GROUP BY doctor_id, doctor_name, client_id, client_name) AS patient USING (doctor_id)
WHERE patient.draw <= doctor.feedbacks;

INSERT INTO feedback_service.feedbacks (id, author_id, author_name, doctor_id, doctor_name, text, rating,
                                        created_at, updated_at)
SELECT gen_random_uuid(),
       client_id,
       client_name,
       doctor_id,
       doctor_name,
       CASE
           WHEN random() < 0.3 THEN NULL
           WHEN rating >= 4 THEN (ARRAY ['Very attentive doctor, explained everything clearly.',
               'Helped me quickly, I feel much better now.', 'Polite, punctual and professional.',
               'The best doctor I have been to, highly recommend.'])[1 + floor(random() * 4)::INT]
           WHEN rating = 3 THEN (ARRAY ['Good doctor, but I waited 20 minutes past my time.',
               'Fine overall, though the visit felt rushed.'])[1 + floor(random() * 2)::INT]
           ELSE (ARRAY ['Did not listen to my complaints.', 'Late and in a hurry, the treatment did not help.',
               'I had to explain everything twice.'])[1 + floor(random() * 3)::INT]
           END,
       rating,
       written,
       written
FROM (SELECT *,
             CASE
                 WHEN visited IS NOT NULL THEN visited + random() * (now() - visited)
                 ELSE now() - random() * INTERVAL '30 days'
                 END AS written
      FROM seed_feedbacks) AS feedbacks;

COMMIT;

-- What was created.
SELECT (SELECT count(*) FROM user_service.users)                                       AS users,
       (SELECT count(*) FROM user_service.user_roles WHERE role = 'ADMIN')             AS admins,
       (SELECT count(*) FROM user_service.user_roles WHERE role = 'DOCTOR')            AS doctors,
       (SELECT count(*) FROM user_service.user_roles WHERE role = 'PATIENT')           AS patients,
       (SELECT count(*) FROM user_service.user_roles WHERE role = 'CLINIC_ADMIN')      AS clinic_admins,
       (SELECT count(*) FROM clinic_service.clinics)                                   AS clinics,
       (SELECT count(*) FROM appointment_service.appointments)                         AS appointments,
       (SELECT count(*) FROM medical_record_service.medical_records)                   AS medical_records,
       (SELECT count(*) FROM feedback_service.feedbacks)                               AS feedbacks;
