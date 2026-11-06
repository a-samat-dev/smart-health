package kz.samat.smarthealth.clinicservice.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A clinic's profile, to create it or to replace every field. */
@Data
public class ClinicRequest {

    @NotBlank
    @Size(max = 200)
    private String name;

    /** What the clinic offers, for patients reading its page. */
    @NotBlank
    @Size(max = 2000)
    private String description;

    @NotNull
    @Valid
    private AddressDto address;

    @NotBlank
    @Email
    @Size(max = 255)
    private String contactEmail;

    @NotBlank
    @Size(max = 30)
    private String contactPhone;

    @Size(max = 300)
    @Pattern(regexp = "https?://\\S+", message = "must be a link starting with http:// or https://")
    private String website;

    /** Such as Asia/Almaty; doctors' working hours at the clinic are in it. */
    @NotBlank
    private String timeZone;
}
