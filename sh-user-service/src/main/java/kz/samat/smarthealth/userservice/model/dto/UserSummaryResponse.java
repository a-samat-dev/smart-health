package kz.samat.smarthealth.userservice.model.dto;

import java.time.LocalDate;
import java.util.UUID;

import lombok.Data;

/** Another user as a guardian or a dependent sees them: no email, phone or roles. */
@Data
public class UserSummaryResponse {

    private UUID id;

    private String firstName;

    private String lastName;

    /** Only for a dependent, whose guardian needs it, such as for a doctor; null for a guardian. */
    private LocalDate dateOfBirth;

    private boolean hasProfilePicture;
}
