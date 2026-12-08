package kz.samat.smarthealth.doctorservice.controller;

import java.net.URI;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.samat.smarthealth.doctorservice.config.OpenApiConfig;
import kz.samat.smarthealth.doctorservice.model.dto.CurrentUser;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorFilter;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorRequest;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorResponse;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorStatusRequest;
import kz.samat.smarthealth.doctorservice.model.dto.PageResponse;
import kz.samat.smarthealth.doctorservice.service.DoctorService;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Doctor profiles, identified by the doctor's user id. sh-api-gateway checks the access token and passes the
 * caller's id in the X-User-Id header, so this service must only be reachable through the gateway.
 */
@RestController
@RequestMapping(DoctorController.DOCTORS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Doctors", description = "Registering as a doctor, and doctor profiles")
public class DoctorController {

    public static final String DOCTORS_PATH = "/api/v1/doctors";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";

    private final DoctorService doctorService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Register as a doctor",
            description = "Multipart: the profile as JSON in the \"doctor\" part and the license PDF, at most 10 MB, "
                    + "in the \"licenseFile\" part. Only for accounts that signed up as doctors: patients and "
                    + "administrators get 403, as a patient cannot become a doctor.")
    public ResponseEntity<DoctorResponse> createDoctor(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestPart("doctor") DoctorRequest request,
            @RequestPart("licenseFile") MultipartFile licenseFile) {
        DoctorResponse doctor = doctorService.createDoctor(new CurrentUser(currentUserId, roles), request, licenseFile);
        return ResponseEntity.created(URI.create(DOCTORS_PATH + "/" + doctor.getUserId())).body(doctor);
    }

    @GetMapping
    @Operation(summary = "List doctors",
            description = "Active doctors sorted by name. Optionally only those whose name has every word of name, "
                    + "with the specialization, in the country, or in a city whose name contains city; these "
                    + "combine. Administrators can pass status, such as PENDING, to list doctors awaiting approval.")
    public PageResponse<DoctorResponse> getDoctors(
            @Parameter(hidden = true) @RequestHeader(value = USER_ID_HEADER, required = false) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @ParameterObject DoctorFilter filter,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return doctorService.getDoctors(filter, new CurrentUser(currentUserId, roles), page, size);
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Get a doctor's profile",
            description = "A doctor who is not active yet, or was deactivated, is 404 to all but themselves and administrators.")
    public DoctorResponse getDoctor(@PathVariable UUID userId,
                                    @Parameter(hidden = true) @RequestHeader(value = USER_ID_HEADER, required = false) UUID currentUserId,
                                    @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return doctorService.getDoctor(userId, new CurrentUser(currentUserId, roles));
    }

    @PutMapping("/{userId}/status")
    @Operation(summary = "Approve or deactivate a doctor",
            description = "Administrators only. ACTIVE approves a new doctor or reactivates one; INACTIVE rejects a new "
                    + "doctor or deactivates one, hiding them. The doctor gets a notification.")
    public DoctorResponse updateStatus(@PathVariable UUID userId,
                                       @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                       @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                       @Valid @RequestBody DoctorStatusRequest request) {
        return doctorService.updateStatus(userId, new CurrentUser(currentUserId, roles), request.getStatus());
    }

    @PutMapping("/{userId}")
    @Operation(summary = "Update a doctor profile",
            description = "Replaces every field of the profile: your own, or any doctor's for an administrator; any "
                    + "other id gets 403.")
    public DoctorResponse updateDoctor(@PathVariable UUID userId,
                                       @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                       @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                       @Valid @RequestBody DoctorRequest request) {
        return doctorService.updateDoctor(userId, new CurrentUser(currentUserId, roles), request);
    }

    @GetMapping(value = "/{userId}/license-file", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Download a doctor's license file",
            description = "Anyone signed in can view an active doctor's, so patients can check their credentials; "
                    + "administrators also see those of doctors awaiting approval.")
    public ResponseEntity<byte[]> getLicenseFile(@PathVariable UUID userId,
                                                 @Parameter(hidden = true) @RequestHeader(value = USER_ID_HEADER, required = false) UUID currentUserId,
                                                 @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("license.pdf").build().toString())
                .body(doctorService.getLicenseFile(userId, new CurrentUser(currentUserId, roles)));
    }

    @PutMapping(value = "/{userId}/license-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Replace a license file",
            description = "Multipart with the PDF, at most 10 MB, in the \"licenseFile\" part. Your own, or any "
                    + "doctor's for an administrator.")
    public void updateLicenseFile(@PathVariable UUID userId,
                                  @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                  @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                  @RequestPart("licenseFile") MultipartFile licenseFile) {
        doctorService.updateLicenseFile(userId, new CurrentUser(currentUserId, roles), licenseFile);
    }
}
