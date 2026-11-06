package kz.samat.smarthealth.clinicservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class MembershipNotFoundException extends ApiException {

    public MembershipNotFoundException(UUID clinicId, UUID doctorId) {
        super(HttpStatus.NOT_FOUND, "Doctor " + doctorId + " does not work at clinic " + clinicId);
    }
}
