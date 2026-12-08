package kz.samat.smarthealth.doctorservice.model.dto;

import java.util.UUID;

/**
 * The parts of a user from sh-user-service that this service uses.
 *
 * @param type  DOCTOR for an account that signed up as a doctor, CLIENT for a patient
 * @param minor under 18, which rules out registering as a doctor
 */
public record UserDto(UUID id, String firstName, String lastName, String type, boolean minor) {

    public boolean isDoctor() {
        return "DOCTOR".equals(type);
    }
}
