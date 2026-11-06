package kz.samat.smarthealth.clinicservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class RequestNotFoundException extends ApiException {

    public RequestNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Membership request " + id + " not found");
    }
}
