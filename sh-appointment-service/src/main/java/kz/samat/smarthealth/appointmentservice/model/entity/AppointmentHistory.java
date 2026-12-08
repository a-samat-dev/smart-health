package kz.samat.smarthealth.appointmentservice.model.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One change to an appointment: who made it, and the appointment's state after it. The previous row holds the
 * state before, so a cancellation or a new time shows as the difference between the two.
 */
@Entity
@Table(name = "appointment_history")
@Getter
@Setter
@NoArgsConstructor
public class AppointmentHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID appointmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AppointmentAction action;

    /** The user who made the change; null when the system made it, such as a recommendation. */
    @Column(updatable = false)
    private UUID changedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AppointmentStatus status;

    @Column(nullable = false, updatable = false)
    private Instant startTime;

    @Column(nullable = false, updatable = false)
    private Instant endTime;

    @Column(updatable = false)
    private String notes;

    @Column(updatable = false)
    private String recommendation;

    @Column(nullable = false, updatable = false)
    private Instant changedAt;

    /** The appointment's state after the change. */
    public static AppointmentHistory of(Appointment appointment, AppointmentAction action, UUID changedBy) {
        AppointmentHistory history = new AppointmentHistory();
        history.setAppointmentId(appointment.getId());
        history.setAction(action);
        history.setChangedBy(changedBy);
        history.setStatus(appointment.getStatus());
        history.setStartTime(appointment.getStartTime());
        history.setEndTime(appointment.getEndTime());
        history.setNotes(appointment.getNotes());
        history.setRecommendation(appointment.getRecommendation());
        history.setChangedAt(Instant.now());
        return history;
    }
}
