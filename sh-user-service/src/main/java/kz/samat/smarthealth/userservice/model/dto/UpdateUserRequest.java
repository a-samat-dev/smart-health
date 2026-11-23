package kz.samat.smarthealth.userservice.model.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Replaces every editable profile field. The phone number and the date of birth are required, as at sign-up; an
 * account made before they were has to add them on its next update. The email cannot be changed here.
 */
@Data
public class UpdateUserRequest {

    @NotBlank
    @Size(max = 100)
    private String firstName;

    @NotBlank
    @Size(max = 100)
    private String lastName;

    @NotBlank
    @Pattern(regexp = "^\\+?[0-9 ()-]{7,30}$", message = "must be a phone number")
    private String phoneNumber;

    @NotNull
    @Past
    private LocalDate dateOfBirth;
}
