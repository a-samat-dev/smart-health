package kz.samat.smarthealth.doctorservice.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A doctor's new name, as sh-user-service sends it when the doctor changes theirs. */
public record DoctorNameRequest(@NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName) {
}
