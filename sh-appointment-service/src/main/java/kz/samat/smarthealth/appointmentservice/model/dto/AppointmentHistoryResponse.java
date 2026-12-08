package kz.samat.smarthealth.appointmentservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentAction;
import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentStatus;
import lombok.Data;

/** One change to an appointment, and the appointment's state after it. */
@Data
public class AppointmentHistoryResponse {

    private AppointmentAction action;

    /** Who made the change; null when the system made it. */
    private UUID changedBy;

    private AppointmentStatus status;

    private Instant startTime;

    private Instant endTime;

    private String notes;

    private String recommendation;

    private Instant changedAt;
}
