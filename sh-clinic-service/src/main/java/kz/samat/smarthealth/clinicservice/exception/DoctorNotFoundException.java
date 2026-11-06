package kz.samat.smarthealth.clinicservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

/** No active doctor with this id: unknown, awaiting approval or deactivated. */
public class DoctorNotFoundException extends ApiException {

    public DoctorNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Doctor " + id + " not found");
    }
}
