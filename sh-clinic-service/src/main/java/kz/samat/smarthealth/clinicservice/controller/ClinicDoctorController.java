package kz.samat.smarthealth.clinicservice.controller;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.clinicservice.config.OpenApiConfig;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicDoctorResponse;
import kz.samat.smarthealth.clinicservice.model.dto.CurrentUser;
import kz.samat.smarthealth.clinicservice.model.dto.WorkingHoursRequest;
import kz.samat.smarthealth.clinicservice.service.MembershipService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static kz.samat.smarthealth.clinicservice.controller.ClinicController.USER_ID_HEADER;
import static kz.samat.smarthealth.clinicservice.controller.ClinicController.USER_ROLES_HEADER;

/** Which doctors work at a clinic, and at which clinics a doctor works, with their hours there. */
@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Clinic doctors", description = "Doctors at clinics, their hours there, and leaving or removing them")
public class ClinicDoctorController {

    private final MembershipService membershipService;

    @GetMapping("/api/v1/clinics/{clinicId}/doctors")
    @Operation(summary = "List a clinic's doctors", description = "By name, with their hours at the clinic.")
    public List<ClinicDoctorResponse> getClinicDoctors(
            @PathVariable UUID clinicId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return membershipService.getClinicDoctors(clinicId, new CurrentUser(currentUserId, roles));
    }

    @GetMapping("/api/v1/doctors/{doctorId}/clinics")
    @Operation(summary = "List a doctor's clinics",
            description = "By clinic name, with the doctor's hours at each. Others see active clinics only.")
    public List<ClinicDoctorResponse> getDoctorClinics(
            @PathVariable UUID doctorId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return membershipService.getDoctorClinics(doctorId, new CurrentUser(currentUserId, roles));
    }

    @PutMapping("/api/v1/clinics/{clinicId}/doctors/{doctorId}")
    @Operation(summary = "Set a doctor's hours at a clinic",
            description = "The doctor or the clinic's admins; in the clinic's time zone. The other side is told.")
    public ClinicDoctorResponse updateWorkingHours(
            @PathVariable UUID clinicId, @PathVariable UUID doctorId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody WorkingHoursRequest request) {
        return membershipService.updateWorkingHours(clinicId, doctorId, new CurrentUser(currentUserId, roles), request);
    }

    @DeleteMapping("/api/v1/clinics/{clinicId}/doctors/{doctorId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Leave a clinic, or remove a doctor from it",
            description = "The doctor leaves, or one of the clinic's admins removes them. The other side is told.")
    public void removeDoctor(@PathVariable UUID clinicId, @PathVariable UUID doctorId,
                             @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                             @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        membershipService.removeDoctor(clinicId, doctorId, new CurrentUser(currentUserId, roles));
    }
}
