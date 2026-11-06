package kz.samat.smarthealth.clinicservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.RequestDirection;
import kz.samat.smarthealth.clinicservice.model.entity.RequestStatus;
import lombok.Data;

@Data
public class MembershipRequestResponse {

    private UUID id;

    private UUID clinicId;

    private String clinicName;

    private UUID doctorId;

    private String doctorName;

    /** INVITATION when the clinic asked, APPLICATION when the doctor did. */
    private RequestDirection direction;

    private RequestStatus status;

    private String message;

    private UUID createdBy;

    private Instant createdAt;

    private Instant decidedAt;
}
