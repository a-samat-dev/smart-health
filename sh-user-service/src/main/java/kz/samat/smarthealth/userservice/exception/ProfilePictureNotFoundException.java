package kz.samat.smarthealth.userservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class ProfilePictureNotFoundException extends ApiException {

    public ProfilePictureNotFoundException(UUID userId) {
        super(HttpStatus.NOT_FOUND, "User " + userId + " has no profile picture");
    }
}
