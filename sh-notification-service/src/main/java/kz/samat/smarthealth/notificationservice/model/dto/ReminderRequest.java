package kz.samat.smarthealth.notificationservice.model.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A single reminder, or occurrences at the same local time from scheduledAt through repeatUntil inclusive. */
@Data
public class ReminderRequest {

    @NotBlank @Size(max = 200)
    private String title;

    @NotBlank @Size(max = 1000)
    private String message;

    @NotNull
    private Instant scheduledAt;

    @NotBlank @Size(max = 100)
    private String timeZone = "UTC";

    private UUID appointmentId;

    private LocalDate repeatUntil;

    @Min(1) @Max(365)
    private int repeatEveryDays = 1;
}
