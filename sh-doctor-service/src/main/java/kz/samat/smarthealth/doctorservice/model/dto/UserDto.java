package kz.samat.smarthealth.doctorservice.model.dto;

import java.util.UUID;

/**
 * The parts of a user from sh-user-service that this service uses.
 *
 * @param minor under 18, which rules out registering as a doctor
 */
public record UserDto(UUID id, String firstName, String lastName, boolean minor) {
}
