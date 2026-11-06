package kz.samat.smarthealth.clinicservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class ClinicNotFoundException extends ApiException {

    public ClinicNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Clinic " + id + " not found");
    }
}
