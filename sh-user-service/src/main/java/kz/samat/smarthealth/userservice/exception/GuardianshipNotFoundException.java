package kz.samat.smarthealth.userservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class GuardianshipNotFoundException extends ApiException {

    public GuardianshipNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Guardianship " + id + " not found");
    }
}
