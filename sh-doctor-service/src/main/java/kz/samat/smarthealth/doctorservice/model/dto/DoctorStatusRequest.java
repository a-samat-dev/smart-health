package kz.samat.smarthealth.doctorservice.model.dto;

import jakarta.validation.constraints.NotNull;
import kz.samat.smarthealth.doctorservice.model.entity.DoctorStatus;
import lombok.Data;

@Data
public class DoctorStatusRequest {

    /** ACTIVE to approve or reactivate, INACTIVE to deactivate. */
    @NotNull
    private DoctorStatus status;
}
