package kz.samat.smarthealth.clinicservice.model.entity;

/** Whether patients can find the clinic and book its doctors there. Only an ADMIN changes it. */
public enum ClinicStatus {

    /** Created and waiting for an administrator; only its admins and administrators see it. */
    PENDING,

    /** Approved: listed, and its doctors can be booked there. */
    ACTIVE,

    /** Deactivated by an administrator; hidden like a pending clinic. */
    INACTIVE
}
