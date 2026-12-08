package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.UUID;

/** Published when the owner asks for a document to be analyzed; sent to sh-document-analyzer once committed. */
public record DocumentAnalysisRequestedEvent(UUID documentId, Instant requestedAt) {
}
