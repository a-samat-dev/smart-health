package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import lombok.Data;

@Data
public class MedicalRecordResponse {

    private UUID id;

    private UUID appointmentId;

    private UUID doctorId;

    private UUID clientId;

    private String recommendation;

    private String aiRecommendation;

    /** Advice for the patient after the visit, from sh-dummy-appointment-recommender; null until it writes one. */
    private String visitRecommendation;

    private Instant visitRecommendedAt;

    /** Oldest first. */
    private List<MedicalRecordDocumentResponse> documents;

    private Instant createdAt;

    private Instant updatedAt;
}
