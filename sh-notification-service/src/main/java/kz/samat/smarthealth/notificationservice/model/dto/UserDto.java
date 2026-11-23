package kz.samat.smarthealth.notificationservice.model.dto;

import java.util.Locale;
import java.util.UUID;

/** The parts of a user from sh-user-service that this service uses. */
public record UserDto(UUID id, String firstName, String lastName, String language) {

    /** Russian, the default, when the user has no language. */
    public Locale locale() {
        return Locale.forLanguageTag(language == null ? "ru" : language.toLowerCase(Locale.ROOT));
    }

    public String fullName() {
        return firstName + " " + lastName;
    }
}
