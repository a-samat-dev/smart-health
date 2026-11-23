package kz.samat.smarthealth.userservice.model.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** A patient under 18 asks an adult, found with GET /api/v1/guardian-candidates, to be their guardian. */
@Data
public class CreateGuardianshipRequest {

    @NotNull
    private UUID guardianId;
}
