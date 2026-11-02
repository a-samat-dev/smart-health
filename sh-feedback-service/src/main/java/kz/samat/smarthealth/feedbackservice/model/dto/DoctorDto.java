package kz.samat.smarthealth.feedbackservice.model.dto;

import java.util.UUID;

/** The parts of a doctor profile from sh-doctor-service that this service uses. */
public record DoctorDto(UUID userId, String firstName, String lastName) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}
