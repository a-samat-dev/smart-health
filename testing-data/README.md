# Testing data

Two SQL files that clear the data of all services and fill them with testing data, for trying the apps with
realistic numbers of users, clinics and appointments.

| File             | What it does                                                        |
|------------------|---------------------------------------------------------------------|
| `clear-data.sql` | Deletes all data of all services: every row in their schemas        |
| `seed-data.sql`  | Creates the testing data below in the empty schemas                 |

## Running

Run `clear-data.sql`, then `seed-data.sql`, against the `smart_health` database, in any SQL client such as
IntelliJ's database console or psql. sh-user-service must have started once since its migration V7, which added
the `PATIENT` role; `seed-data.sql` checks that, and that `clear-data.sql` ran first. It takes under a minute,
runs in one transaction and ends by showing what it created.

Clearing keeps the schemas, Flyway's history and the list of specializations, so the services keep running.
Signed-in users are signed out: their sessions are gone. The files in RustFS are not touched.

`seed_counts` at the top of `seed-data.sql` holds the number of test users, how many patients there are for each
doctor and the number of clinics.

Each test doctor's license points at `doctor-licenses/{doctor id}/license.pdf` in RustFS. SQL cannot create
files, so opening a test doctor's license works only when a PDF has been uploaded there; otherwise
sh-doctor-service answers 503.

## The data

| What            | How many  | Details                                                                    |
|-----------------|-----------|----------------------------------------------------------------------------|
| Test users      | 1,000,000 | `test-{n}@test.com`, first and last name `test-{n}`, for n from 1 to 1,000,000; doctors and patients only; random phone numbers and birthdays, all of them adults |
| Doctors         | 9,900     | `test-1` to `test-9900`, with the `DOCTOR` role, active                    |
| Patients        | 990,100   | `test-9901` to `test-1000000`, with the `PATIENT` role: 100 for every doctor |
| Clinic admins   | 500       | `test-9901` to `test-10400`, among the patients: `test-{9900 + c}` also has `CLINIC_ADMIN` and runs Test Clinic c |
| Administrator   | 1         | `admin@test.com`, first and last name `admin`, with the `ADMIN` role alone; not one of the test users |
| Clinics         | 500       | `Test Clinic 1` to `Test Clinic 500`, active, in Kazakhstan                |
| Appointments    | 2,472,821 | 990,100 coming up, one per patient, and 1,482,721 that took place, by half of the patients |
| Medical records | 1,186,088 | A doctor's recommendation, after 4 in 5 of the visits that took place      |
| Feedback        | 246,576   | 0 to 50 ratings for each doctor, most with a review                        |

Every user's password is `Test1111!`, the administrator's too. Test user n's id ends in n, so `test-42@test.com`
is `00000000-0000-0000-0000-000000000042`; the administrator's is `00000000-0000-0000-0002-000000000001`, and
clinic c's ends in c after `0001`, such as `00000000-0000-0000-0001-000000000017`. The random values are the same
on every run.

How it is spread:

- **Clinics by city**: 40% in Astana, 40% in Almaty, and 2% in each of Shymkent, Karaganda, Aktobe, Taraz,
  Pavlodar, Ust-Kamenogorsk, Semey, Atyrau, Kostanay and Kyzylorda: 200, 200 and 10 each.
- **Doctors among clinics**: each city has doctors in proportion to its clinics (3,960 in Astana and in Almaty,
  198 in each other city), and each doctor works at one clinic of their city, so every clinic has 19 or 20
  doctors, Monday to Friday from 09:00 to 18:00, as at their own practice.
- **Doctors among specializations**: doctors take the 24 specializations in turn, so each has 412 or 413 doctors.
- **Patients among clinics, doctors and specializations**: each patient has a doctor, at the clinics in turn and
  then at each clinic's doctors in turn, so every clinic has 1,980 or 1,981 patients and every doctor 99 to 105
  (more at the clinics with 19 doctors), and cities and specializations get the same shares as the clinics and
  doctors. No clinic admin is a patient of their own clinic.
- **Visits**: every patient has a visit with their doctor coming up, in the 20 working days after the day of
  seeding. Half of the patients, chosen at random, have also been to their doctor 1 to 5 times, as many patients
  each number, in the 40 working days before it. No doctor or patient has two visits at once.
- **Medical records**: after about 4 in 5 of the visits that took place, the doctor wrote a recommendation, within
  a day of the visit.
- **Feedback**: each doctor has from 0 to 50 ratings, a number chosen at random, from 0 to 5 stars and mostly 4
  or 5, 7 in 10 with a review. They come from the doctor's patients, one each: first the ones who have been to
  them, then, for the doctors with fewer of those, ones with a visit coming up.

With other numbers in `seed_counts`, the doctors still come first and then the patients, and there can be at
most one clinic per patient. With fewer doctors than clinics, every clinic has one doctor and each doctor works at
several clinics of their city.

## Roles

| Role           | What it allows                                                                          |
|----------------|-----------------------------------------------------------------------------------------|
| `PATIENT`      | Booking appointments, a medical history, rating doctors and clinics                     |
| `DOCTOR`       | Everything `PATIENT` allows, and seeing patients; a doctor holds it in place of `PATIENT` |
| `CLINIC_ADMIN` | Managing their own clinics and their doctors; not other clinics                         |
| `ADMIN`        | Managing everything: users, doctors, every clinic and its doctors, appointments and feedback |
