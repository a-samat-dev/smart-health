package kz.samat.smarthealth.doctorservice.model.entity;

/** Whether patients can find and book the doctor. Only an ADMIN changes it. */
public enum DoctorStatus {

    /** Registered and waiting for an administrator; only the doctor and administrators see the profile. */
    PENDING,

    /** Approved: listed, bookable and visible to everyone signed in. */
    ACTIVE,

    /** Deactivated by an administrator; hidden like a pending profile. */
    INACTIVE
}
