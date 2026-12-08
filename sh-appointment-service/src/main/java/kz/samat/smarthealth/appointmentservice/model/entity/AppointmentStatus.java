package kz.samat.smarthealth.appointmentservice.model.entity;

import java.util.Set;

/** Where an appointment is in its life. */
public enum AppointmentStatus {

    /** Holds a slot before it is confirmed. Booking confirms at once, so nothing sets this yet. */
    RESERVED,
    /** Booked and still to come, or taking place. */
    BOOKED,
    CANCELLED_BY_PATIENT,
    CANCELLED_BY_DOCTOR,
    /** The visit took place; appointments booked before statuses existed have this too. */
    COMPLETED;

    /** The statuses of cancelled appointments, which no longer hold a slot. */
    public static final Set<AppointmentStatus> CANCELLED = Set.of(CANCELLED_BY_PATIENT, CANCELLED_BY_DOCTOR);

    /** Whether the appointment can still be moved or cancelled. */
    public boolean isActive() {
        return this == RESERVED || this == BOOKED;
    }
}
