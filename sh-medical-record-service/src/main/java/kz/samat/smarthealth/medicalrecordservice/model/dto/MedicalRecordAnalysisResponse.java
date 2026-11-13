package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.model.entity.AnalysisStatus;
import lombok.Data;

@Data
public class MedicalRecordAnalysisResponse {

    private UUID medicalRecordId;

    /** REQUESTED until sh-medical-record-analyzer answers, then COMPLETED. */
    private AnalysisStatus status;

    /** LOW, MEDIUM or HIGH; null until COMPLETED, as are summary, recommendations and analyzedAt. */
    private String riskLevel;

    private String summary;

    private List<String> recommendations;

    /** When the patient last asked for it. */
    private Instant requestedAt;

    private Instant analyzedAt;
}
