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
import kz.samat.smarthealth.clinicservice.model.dto.CreateMembershipRequest;
import kz.samat.smarthealth.clinicservice.model.dto.CurrentUser;
import kz.samat.smarthealth.clinicservice.model.dto.MembershipDecisionRequest;
import kz.samat.smarthealth.clinicservice.model.dto.MembershipRequestResponse;
import kz.samat.smarthealth.clinicservice.model.dto.PageResponse;
import kz.samat.smarthealth.clinicservice.model.entity.RequestStatus;
import kz.samat.smarthealth.clinicservice.service.MembershipService;
import lombok.RequiredArgsConstructor;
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

import static kz.samat.smarthealth.clinicservice.controller.ClinicController.USER_ID_HEADER;
import static kz.samat.smarthealth.clinicservice.controller.ClinicController.USER_ROLES_HEADER;

/** Clinics inviting doctors, and doctors asking to join clinics. */
@RestController
@RequestMapping(MembershipRequestController.REQUESTS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Membership requests", description = "Invitations to doctors and requests to join clinics")
public class MembershipRequestController {

    public static final String REQUESTS_PATH = "/api/v1/membership-requests";

    private final MembershipService membershipService;

    @PostMapping
    @Operation(summary = "Invite a doctor, or ask to join a clinic",
            description = "From a clinic's admin it invites the doctor; from the doctor it asks to join the clinic. "
                    + "Both must be active; 409 when the doctor works there already or a request is pending.")
    public ResponseEntity<MembershipRequestResponse> createRequest(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody CreateMembershipRequest request) {
        MembershipRequestResponse created = membershipService.createRequest(request, new CurrentUser(currentUserId, roles));
        return ResponseEntity.created(URI.create(REQUESTS_PATH + "/" + created.getId())).body(created);
    }

    @GetMapping
    @Operation(summary = "List requests",
            description = "Give clinicId for a clinic you manage, or doctorId for yourself. Both directions, newest "
                    + "first, optionally of one status such as PENDING.")
    public PageResponse<MembershipRequestResponse> getRequests(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @RequestParam(required = false) UUID clinicId,
            @RequestParam(required = false) UUID doctorId,
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return membershipService.getRequests(clinicId, doctorId, status, new CurrentUser(currentUserId, roles), page, size);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Answer or cancel a request",
            description = "ACCEPTED or DECLINED by the side that was asked, CANCELLED by the side that asked. Accepting "
                    + "adds the doctor to the clinic with their usual hours.")
    public MembershipRequestResponse decide(
            @PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody MembershipDecisionRequest request) {
        return membershipService.decide(id, request.getStatus(), new CurrentUser(currentUserId, roles));
    }
}
