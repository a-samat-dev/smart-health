-- Patients and doctors are now separate accounts: an email is used with one of the two roles only, chosen at
-- sign-up, and a patient cannot become a doctor. A user who held both stays a doctor.
DELETE
FROM user_roles patient
WHERE patient.role = 'PATIENT'
  AND EXISTS (SELECT 1
              FROM user_roles doctor
              WHERE doctor.user_id = patient.user_id
                AND doctor.role = 'DOCTOR');

-- At most one of PATIENT and DOCTOR per user.
CREATE UNIQUE INDEX uq_user_roles_patient_or_doctor ON user_roles (user_id) WHERE role IN ('PATIENT', 'DOCTOR');
