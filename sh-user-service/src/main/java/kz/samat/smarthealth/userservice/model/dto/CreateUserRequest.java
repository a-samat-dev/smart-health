package kz.samat.smarthealth.userservice.model.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.userservice.model.entity.Language;
import kz.samat.smarthealth.userservice.model.entity.Role;
import lombok.Data;

@Data
public class CreateUserRequest {

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    /** BCrypt only uses the first 72 bytes of a password, hence the upper limit. */
    @NotBlank
    @Size(min = 8, max = 72)
    private String password;

    @NotBlank
    @Size(max = 100)
    private String firstName;

    @NotBlank
    @Size(max = 100)
    private String lastName;

    @NotBlank
    @Pattern(regexp = "^\\+?[0-9 ()-]{7,30}$", message = "must be a phone number")
    private String phoneNumber;

    /** Tells whether the user is under 18, who books through a guardian. */
    @NotNull
    @Past
    private LocalDate dateOfBirth;

    /** The language the user signed up in; RU when left out. */
    private Language language;

    /**
     * PATIENT or DOCTOR; PATIENT when left out. An account keeps it for good: a patient cannot become a doctor,
     * and a doctor does not book appointments.
     */
    private Role role;
}
