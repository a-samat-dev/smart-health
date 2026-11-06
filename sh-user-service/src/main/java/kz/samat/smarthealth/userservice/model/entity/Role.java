package kz.samat.smarthealth.userservice.model.entity;

/**
 * What a user may do besides booking appointments, which every user but an administrator can. A user can hold
 * DOCTOR and CLINIC_ADMIN together; ADMIN goes with no other role.
 */
public enum Role {

    /** Registered with sh-doctor-service, with a license and specializations, and sees patients. */
    DOCTOR,

    /** Runs one or more clinics in sh-clinic-service: their profile, doctors and join requests. */
    CLINIC_ADMIN,

    /**
     * Runs the platform: approves, deactivates and reactivates doctors and clinics. Only that: the other services
     * refuse an administrator's bookings, feedback, doctor registration and clinics.
     */
    ADMIN
}
