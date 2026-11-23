package kz.samat.smarthealth.appointmentservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateAppointmentRequest {

    /** A dependent of yours to book for, who is the appointment's patient; leave out to book for yourself. */
    private UUID patientId;

    /** The doctor's user id. */
    @NotNull
    private UUID doctorId;

    /** A clinic the doctor works at, to be seen there; leave out for the doctor's own practice. */
    private UUID clinicId;

    /** One of the doctor's specializations. */
    @NotNull
    private Integer specializationId;

    /** The start of one of the doctor's free slots at that place, from GET /api/v1/slots. */
    @NotNull
    private Instant startTime;

    /** What the patient wants the doctor to know, such as their symptoms. */
    @Size(max = 1000)
    private String notes;
}
