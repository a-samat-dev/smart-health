package kz.samat.smarthealth.clinicservice.model.dto;

import java.time.DayOfWeek;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A doctor's hours at one clinic. */
@Data
public class WorkingHoursRequest {

    @NotNull
    @Valid
    private WorkingHoursDto workingHours;

    @NotNull
    @Size(max = 6, message = "must leave at least one working day")
    private Set<DayOfWeek> daysOff;
}
