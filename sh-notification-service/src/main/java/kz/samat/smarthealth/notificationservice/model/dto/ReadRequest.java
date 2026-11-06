package kz.samat.smarthealth.notificationservice.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReadRequest {

    /** true marks read, false unread again. */
    @NotNull
    private Boolean read;
}
