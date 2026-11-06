package kz.samat.smarthealth.clinicservice.model.dto;

import jakarta.validation.constraints.NotNull;
import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;
import lombok.Data;

@Data
public class ClinicStatusRequest {

    /** ACTIVE to approve or reactivate, INACTIVE to deactivate. */
    @NotNull
    private ClinicStatus status;
}
