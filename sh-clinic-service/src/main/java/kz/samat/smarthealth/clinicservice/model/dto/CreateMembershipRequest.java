package kz.samat.smarthealth.clinicservice.model.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * A clinic's admin inviting a doctor, or a doctor asking to join a clinic: which one depends on who sends it.
 */
@Data
public class CreateMembershipRequest {

    @NotNull
    private UUID clinicId;

    @NotNull
    private UUID doctorId;

    /** A note for the other side, such as why the doctor would like to join. */
    @Size(max = 500)
    private String message;
}
