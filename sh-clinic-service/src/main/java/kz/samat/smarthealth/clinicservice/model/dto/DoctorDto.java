package kz.samat.smarthealth.clinicservice.model.dto;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** The parts of a doctor profile from sh-doctor-service that this service uses. */
public record DoctorDto(UUID userId, String firstName, String lastName, List<Specialization> specializations,
                        WorkingHoursDto workingHours, Set<DayOfWeek> daysOff) {

    public record Specialization(Integer id, String name) {
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    /** Such as "Cardiologist, Dermatologist". */
    public String specializationNames() {
        return specializations.stream().map(Specialization::name).sorted().collect(Collectors.joining(", "));
    }
}
