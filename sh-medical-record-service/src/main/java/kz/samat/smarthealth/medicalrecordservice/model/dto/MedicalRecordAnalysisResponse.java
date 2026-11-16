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

    /** Legacy mock field; OpenAI analyses leave it null. */
    private String riskLevel;

    /** Kept for existing clients; mirrors recommendation. */
    private String summary;

    /** Legacy mock field; OpenAI analyses leave it null. */
    private List<String> recommendations;

    /** When the patient last asked for it. */
    private Instant requestedAt;

    private Instant analyzedAt;

    private String recommendation;
}
