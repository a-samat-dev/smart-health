package kz.samat.smarthealth.appointmentservice.model.dto;

import java.util.UUID;

/**
 * The parts of a user from sh-user-service that this service uses.
 *
 * @param minor under 18: such a patient cannot book or reschedule, and a guardian does it for them
 */
public record UserDto(UUID id, String firstName, String lastName, boolean minor) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}
