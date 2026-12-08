package kz.samat.smarthealth.appointmentservice.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.appointmentservice.config.OpenApiConfig;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentFilter;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentHistoryResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentPageResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.CreateAppointmentRequest;
import kz.samat.smarthealth.appointmentservice.model.dto.CurrentUser;
import kz.samat.smarthealth.appointmentservice.model.dto.UpdateAppointmentRequest;
import kz.samat.smarthealth.appointmentservice.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's appointments, as patient and as doctor. sh-api-gateway checks the access token and passes the
 * caller's id in the X-User-Id header, so this service must only be reachable through the gateway.
 */
@RestController
@RequestMapping(AppointmentController.APPOINTMENTS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Appointments", description = "Booking, listing, rescheduling and cancelling appointments")
public class AppointmentController {

    public static final String APPOINTMENTS_PATH = "/api/v1/appointments";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";

    private final AppointmentService appointmentService;

    @PostMapping
    @Operation(summary = "Book an appointment",
            description = "Books one of the doctor's free slots, from GET /api/v1/slots, for you or, with patientId, "
                    + "for a dependent of yours. Needs the PATIENT role; anyone else, such as a doctor or an "
                    + "administrator, gets 403, and so do patients under 18, whose guardian books for them.")
    public ResponseEntity<AppointmentResponse> createAppointment(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody CreateAppointmentRequest request) {
        AppointmentResponse appointment = appointmentService.createAppointment(new CurrentUser(currentUserId, roles), request);
        return ResponseEntity.created(URI.create(APPOINTMENTS_PATH + "/" + appointment.getId())).body(appointment);
    }

    @GetMapping
    @Operation(summary = "List your appointments",
            description = "Appointments you booked and, if you are a doctor, those booked with you; with patientId, "
                    + "only those of that patient: you or a dependent of yours. One page at a time: pass the "
                    + "response's nextCursor as cursor to get the next one.")
    public AppointmentPageResponse getAppointments(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Valid @ParameterObject AppointmentFilter filter) {
        return appointmentService.getAppointments(currentUserId, filter);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an appointment", description = "Your own or your dependent's, or any for an "
            + "administrator; any other id gets 403.")
    public AppointmentResponse getAppointment(@PathVariable UUID id,
                                              @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                              @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return appointmentService.getAppointment(id, new CurrentUser(currentUserId, roles));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get an appointment's history",
            description = "Every change to it, oldest first: who made it (null for the system), what it did, and "
                    + "the appointment's status, time, notes and recommendation after it. For whoever may see the "
                    + "appointment.")
    public List<AppointmentHistoryResponse> getHistory(@PathVariable UUID id,
                                                       @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                                       @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return appointmentService.getHistory(id, new CurrentUser(currentUserId, roles));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Reschedule an appointment",
            description = "Moves it to another free slot of the same doctor and replaces the notes. Your own, or any "
                    + "for an administrator, and only a booked one before it starts. Guardians reschedule their dependents' "
                    + "appointments; patients under 18 cannot.")
    public AppointmentResponse updateAppointment(@PathVariable UUID id,
                                                 @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                                 @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                                 @Valid @RequestBody UpdateAppointmentRequest request) {
        return appointmentService.updateAppointment(id, new CurrentUser(currentUserId, roles), request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel an appointment",
            description = "Frees its slot. The appointment stays, as CANCELLED_BY_DOCTOR when its doctor cancels "
                    + "and CANCELLED_BY_PATIENT otherwise. Your own or your dependent's, or any for an "
                    + "administrator, and only a booked one before it starts.")
    public void deleteAppointment(@PathVariable UUID id,
                                  @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                  @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        appointmentService.cancelAppointment(id, new CurrentUser(currentUserId, roles));
    }
}
