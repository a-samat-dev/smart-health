package kz.samat.smarthealth.userservice.model.entity;

/**
 * What a user may do. Every user but an administrator is either a patient or a doctor, chosen at sign-up and kept
 * for good: one email, one of the two roles. CLINIC_ADMIN goes with either; ADMIN goes with no other role.
 */
public enum Role {

    /** Books appointments, keeps a medical history and rates doctors and clinics. */
    PATIENT,

    /**
     * Signed up as a doctor, registers with sh-doctor-service, with a license and specializations, and sees
     * patients. Does not book appointments, rate doctors or act as a guardian: that is for patients.
     */
    DOCTOR,

    /** Runs one or more clinics in sh-clinic-service: their profile, doctors and join requests. */
    CLINIC_ADMIN,

    /**
     * Runs the platform and manages everything in it: users, doctors, every clinic and its doctors, appointments
     * and feedback. Not a patient, so the other services refuse an administrator's bookings, feedback, doctor
     * registration and clinics.
     */
    ADMIN
}
