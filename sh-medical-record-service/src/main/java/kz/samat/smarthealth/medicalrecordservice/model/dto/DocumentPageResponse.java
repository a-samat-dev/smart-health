package kz.samat.smarthealth.medicalrecordservice.model.dto;

import lombok.Data;

/** A page's details; its file is at /api/v1/documents/{id}/pages/{pageNumber}. */
@Data
public class DocumentPageResponse {

    private Integer pageNumber;

    private String fileName;

    private String contentType;

    private Long fileSize;
}
