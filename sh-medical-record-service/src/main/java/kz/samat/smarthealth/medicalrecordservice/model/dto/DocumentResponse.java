package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.model.entity.DocumentAnalysisStatus;
import lombok.Data;

/** A document a user uploaded, with its pages and its latest analysis. */
@Data
public class DocumentResponse {

    private UUID id;

    private UUID ownerId;

    /** The visit it is attached to, or null. */
    private UUID appointmentId;

    private String title;

    private List<DocumentPageResponse> pages;

    private DocumentAnalysisStatus analysisStatus;

    /** The latest completed analysis, or null. */
    private DocumentAnalysis analysis;

    private Instant analysisRequestedAt;

    private Instant analyzedAt;

    private Instant createdAt;
}
