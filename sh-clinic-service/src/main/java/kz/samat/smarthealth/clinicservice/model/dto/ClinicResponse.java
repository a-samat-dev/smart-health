package kz.samat.smarthealth.clinicservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;
import lombok.Data;

@Data
public class ClinicResponse {

    private UUID id;

    private String name;

    private String description;

    private AddressDto address;

    private String contactEmail;

    private String contactPhone;

    private String website;

    private String timeZone;

    /** PENDING until an administrator approves the clinic; only ACTIVE clinics are listed. */
    private ClinicStatus status;

    /** The user ids of those who manage the clinic. */
    private List<UUID> adminIds;

    private long doctorCount;

    private Instant createdAt;

    private Instant updatedAt;
}
