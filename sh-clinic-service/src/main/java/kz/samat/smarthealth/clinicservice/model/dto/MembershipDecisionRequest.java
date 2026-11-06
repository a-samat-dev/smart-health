package kz.samat.smarthealth.clinicservice.model.dto;

import jakarta.validation.constraints.NotNull;
import kz.samat.smarthealth.clinicservice.model.entity.RequestStatus;
import lombok.Data;

@Data
public class MembershipDecisionRequest {

    /** ACCEPTED or DECLINED by the side that was asked; CANCELLED by the side that asked. */
    @NotNull
    private RequestStatus status;
}
