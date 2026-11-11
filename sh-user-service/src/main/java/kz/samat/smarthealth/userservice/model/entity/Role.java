package kz.samat.smarthealth.userservice.model.entity;

/**
 * What a user may do. Every user but an administrator is a patient: they hold PATIENT, or DOCTOR, which takes
 * its place because a doctor can do everything a patient can. CLINIC_ADMIN goes with either; ADMIN goes with no
 * other role.
 */
public enum Role {

    /** Books appointments, keeps a medical history and rates doctors and clinics. Everyone gets it at sign-up. */
    PATIENT,

    /**
     * Registered with sh-doctor-service, with a license and specializations, and sees patients. Includes
     * everything PATIENT allows, so a doctor holds DOCTOR instead of PATIENT.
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
