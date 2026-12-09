package kz.samat.smarthealth.appointmentservice.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import kz.samat.smarthealth.appointmentservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.ClinicDto;
import kz.samat.smarthealth.appointmentservice.model.dto.DoctorDto;
import kz.samat.smarthealth.appointmentservice.model.dto.SpecializationDto;
import kz.samat.smarthealth.appointmentservice.model.dto.UserDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Fills in the names of appointments' doctors, patients, specializations and clinics, which the services that
 * own them keep: this service stores only their ids. A page of appointments takes one lookup per service. A name
 * that cannot be looked up, such as while its service is down, stays null and the rest of the page is shown.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentNames {

    private final UserClient userClient;
    private final DoctorClient doctorClient;
    private final ClinicClient clinicClient;

    /** The specializations seen so far, by id. They are seeded data that hardly change, so they are kept. */
    private volatile Map<Integer, String> specializations = Map.of();

    public List<AppointmentResponse> fill(List<AppointmentResponse> appointments) {
        Map<UUID, UserDto> clients = userClient.getUsers(ids(appointments, AppointmentResponse::getClientId));
        Map<UUID, DoctorDto> doctors = doctorClient.getDoctors(ids(appointments, AppointmentResponse::getDoctorId));
        Map<UUID, ClinicDto> clinics = clinicClient.getClinics(ids(appointments, AppointmentResponse::getClinicId));
        Map<Integer, String> specializationNames = specializationNames(
                ids(appointments, AppointmentResponse::getSpecializationId));
        for (AppointmentResponse appointment : appointments) {
            UserDto client = clients.get(appointment.getClientId());
            DoctorDto doctor = doctors.get(appointment.getDoctorId());
            ClinicDto clinic = appointment.getClinicId() == null ? null : clinics.get(appointment.getClinicId());
            appointment.setClientName(client == null ? null : client.fullName());
            appointment.setDoctorName(doctor == null ? null : doctor.fullName());
            appointment.setClinicName(clinic == null ? null : clinic.name());
            appointment.setSpecializationName(specializationNames.get(appointment.getSpecializationId()));
        }
        return appointments;
    }

    /** The ids of the specializations whose name contains the text, ignoring case; a 503 if they cannot be read. */
    public Set<Integer> specializationIdsContaining(String text) {
        String lowerText = text.toLowerCase(Locale.ROOT);
        return refreshSpecializations().entrySet().stream()
                .filter(specialization -> specialization.getValue().toLowerCase(Locale.ROOT).contains(lowerText))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /** The names of these specializations, fetched again when one is not known yet; best effort. */
    private Map<Integer, String> specializationNames(Set<Integer> ids) {
        if (specializations.keySet().containsAll(ids)) {
            return specializations;
        }
        try {
            return refreshSpecializations();
        } catch (ServiceUnavailableException e) {
            log.warn("Could not look up specialization names: {}", e.getMessage());
            return specializations;
        }
    }

    private Map<Integer, String> refreshSpecializations() {
        specializations = doctorClient.getSpecializations().stream()
                .collect(Collectors.toUnmodifiableMap(SpecializationDto::id, SpecializationDto::name));
        return specializations;
    }

    private static <T> Set<T> ids(List<AppointmentResponse> appointments, Function<AppointmentResponse, T> id) {
        return appointments.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }
}
