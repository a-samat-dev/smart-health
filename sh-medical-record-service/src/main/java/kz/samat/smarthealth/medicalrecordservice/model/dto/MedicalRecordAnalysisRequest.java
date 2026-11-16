package kz.samat.smarthealth.medicalrecordservice.model.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** The patient's IANA time zone, so daily instructions become reminders at local times. */
@Data
public class MedicalRecordAnalysisRequest {

    @Size(max = 100)
    private String timeZone = "UTC";
}
