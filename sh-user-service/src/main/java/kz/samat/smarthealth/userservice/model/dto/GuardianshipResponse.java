package kz.samat.smarthealth.userservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.userservice.model.entity.GuardianshipStatus;
import lombok.Data;

@Data
public class GuardianshipResponse {

    private UUID id;

    private UserSummaryResponse guardian;

    private UserSummaryResponse dependent;

    private GuardianshipStatus status;

    private Instant createdAt;

    private Instant updatedAt;
}
