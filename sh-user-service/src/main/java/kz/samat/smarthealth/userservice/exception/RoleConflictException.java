package kz.samat.smarthealth.userservice.exception;

import org.springframework.http.HttpStatus;

/**
 * A role the user cannot hold with their others: an administrator holds no other role, and a user is a patient or
 * a doctor for good, never both.
 */
public class RoleConflictException extends ApiException {

    public static final String ADMIN_ONLY = "An administrator cannot also be a patient, a doctor or a clinic admin";
    public static final String PATIENT_OR_DOCTOR =
            "An account is either a patient or a doctor, chosen at sign-up, and cannot change";

    public RoleConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
