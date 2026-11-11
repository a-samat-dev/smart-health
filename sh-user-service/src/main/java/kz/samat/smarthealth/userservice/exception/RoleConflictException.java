package kz.samat.smarthealth.userservice.exception;

import org.springframework.http.HttpStatus;

/**
 * An administrator cannot also be a patient, a doctor or a clinic admin, nor can a doctor or clinic admin become
 * one.
 */
public class RoleConflictException extends ApiException {

    public RoleConflictException() {
        super(HttpStatus.CONFLICT, "An administrator cannot also be a patient, a doctor or a clinic admin");
    }
}
