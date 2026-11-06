package kz.samat.smarthealth.notificationservice.model.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** What another service wants to tell a user. */
@Data
public class CreateNotificationRequest {

    @NotNull
    private UUID userId;

    /** Such as CLINIC_INVITATION, in capitals and underscores. */
    @NotBlank
    @Pattern(regexp = "[A-Z_]{1,50}", message = "must be capital letters and underscores, at most 50")
    private String type;

    @NotBlank
    @Size(max = 200)
    private String title;

    @NotBlank
    @Size(max = 1000)
    private String message;

    /** A path in the web app, such as /clinics/{id}. */
    @Size(max = 300)
    @Pattern(regexp = "/.*", message = "must be a path starting with /")
    private String link;
}
