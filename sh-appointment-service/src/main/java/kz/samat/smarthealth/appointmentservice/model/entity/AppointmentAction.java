package kz.samat.smarthealth.appointmentservice.model.entity;

/** What a change in an appointment's history did. */
public enum AppointmentAction {
    CREATED,
    RESCHEDULED,
    CANCELLED,
    RECOMMENDATION_ADDED,
    /** The appointment existed before its history was kept; the row holds its state then. */
    MIGRATED
}
