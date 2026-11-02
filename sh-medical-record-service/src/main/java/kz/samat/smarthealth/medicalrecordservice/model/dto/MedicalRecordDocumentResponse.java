package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Data;

/** A document's details; its file is at .../medical-record/documents/{id}. */
@Data
public class MedicalRecordDocumentResponse {

    private UUID id;

    private String fileName;

    private String contentType;

    private Long fileSize;

    private Instant createdAt;
}
