package kz.samat.smarthealth.clinicservice.controller;

import java.net.URI;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.samat.smarthealth.clinicservice.config.OpenApiConfig;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicFilter;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicRequest;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicResponse;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicStatusRequest;
import kz.samat.smarthealth.clinicservice.model.dto.CurrentUser;
import kz.samat.smarthealth.clinicservice.model.dto.PageResponse;
import kz.samat.smarthealth.clinicservice.service.ClinicService;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Clinic profiles. sh-api-gateway checks the access token and passes the caller's id in X-User-Id and their
 * roles in X-User-Roles, so this service must only be reachable through the gateway.
 */
@RestController
@RequestMapping(ClinicController.CLINICS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Clinics", description = "Creating, finding and managing clinics")
public class ClinicController {

    public static final String CLINICS_PATH = "/api/v1/clinics";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";

    private final ClinicService clinicService;

    @PostMapping
    @Operation(summary = "Create a clinic",
            description = "You become its admin, and a CLINIC_ADMIN. It waits for an administrator's approval before "
                    + "patients see it or doctors can join. Administrators get 403.")
    public ResponseEntity<ClinicResponse> createClinic(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody ClinicRequest request) {
        ClinicResponse clinic = clinicService.createClinic(new CurrentUser(currentUserId, roles), request);
        return ResponseEntity.created(URI.create(CLINICS_PATH + "/" + clinic.getId())).body(clinic);
    }

    @GetMapping
    @Operation(summary = "List clinics",
            description = "Active clinics by name, narrowed by name, country and city. managed=true lists the clinics "
                    + "you manage, whatever their status; administrators can pass status, such as PENDING.")
    public PageResponse<ClinicResponse> getClinics(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @ParameterObject ClinicFilter filter,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return clinicService.getClinics(filter, new CurrentUser(currentUserId, roles), page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a clinic",
            description = "A clinic that is not active is 404 to all but its admins and administrators.")
    public ClinicResponse getClinic(@PathVariable UUID id,
                                    @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                    @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return clinicService.getClinic(id, new CurrentUser(currentUserId, roles));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a clinic you manage", description = "Replaces every field of the profile.")
    public ClinicResponse updateClinic(@PathVariable UUID id,
                                       @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                       @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                       @Valid @RequestBody ClinicRequest request) {
        return clinicService.updateClinic(id, new CurrentUser(currentUserId, roles), request);
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "Approve or deactivate a clinic",
            description = "Administrators only. ACTIVE approves or reactivates, INACTIVE rejects a new clinic or "
                    + "deactivates one, hiding it. Its admins get a notification.")
    public ClinicResponse updateStatus(@PathVariable UUID id,
                                       @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                       @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                       @Valid @RequestBody ClinicStatusRequest request) {
        return clinicService.updateStatus(id, new CurrentUser(currentUserId, roles), request.getStatus());
    }
}
