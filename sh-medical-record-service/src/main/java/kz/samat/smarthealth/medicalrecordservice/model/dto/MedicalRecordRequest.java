package kz.samat.smarthealth.medicalrecordservice.model.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MedicalRecordRequest {

    /** Empty or missing clears it. */
    @Size(max = 4000)
    private String recommendation;
}
