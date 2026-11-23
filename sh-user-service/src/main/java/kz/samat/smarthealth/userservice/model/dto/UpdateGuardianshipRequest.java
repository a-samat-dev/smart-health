package kz.samat.smarthealth.userservice.model.dto;

import jakarta.validation.constraints.NotNull;
import kz.samat.smarthealth.userservice.model.entity.GuardianshipStatus;
import lombok.Data;

/** The guardian accepts a request by setting its status to ACCEPTED; declining one deletes it. */
@Data
public class UpdateGuardianshipRequest {

    @NotNull
    private GuardianshipStatus status;
}
