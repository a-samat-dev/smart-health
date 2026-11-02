package kz.samat.smarthealth.medicalrecordservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class DocumentNotFoundException extends ApiException {

    public DocumentNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Document " + id + " not found");
    }
}
