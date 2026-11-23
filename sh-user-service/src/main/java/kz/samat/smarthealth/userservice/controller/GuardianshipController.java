package kz.samat.smarthealth.userservice.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.userservice.config.OpenApiConfig;
import kz.samat.smarthealth.userservice.model.dto.CreateGuardianshipRequest;
import kz.samat.smarthealth.userservice.model.dto.CurrentUser;
import kz.samat.smarthealth.userservice.model.dto.GuardianshipResponse;
import kz.samat.smarthealth.userservice.model.dto.UpdateGuardianshipRequest;
import kz.samat.smarthealth.userservice.model.dto.UserSummaryResponse;
import kz.samat.smarthealth.userservice.service.GuardianshipService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static kz.samat.smarthealth.userservice.controller.UserController.USER_ID_HEADER;
import static kz.samat.smarthealth.userservice.controller.UserController.USER_ROLES_HEADER;

/**
 * Guardians of patients under 18. Such a patient cannot book appointments; they find an adult, ask them to be
 * their guardian, and once the adult accepts, the guardian books for them and sees their medical history and
 * notifications.
 */
@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Guardianships", description = "Guardians of patients under 18, and their requests")
public class GuardianshipController {

    public static final String GUARDIANSHIPS_PATH = "/api/v1/guardianships";
    public static final String GUARDIAN_CANDIDATES_PATH = "/api/v1/guardian-candidates";

    private final GuardianshipService guardianshipService;

    @GetMapping(GUARDIAN_CANDIDATES_PATH)
    @Operation(summary = "Find a guardian",
            description = "For patients under 18: adults with this exact email, or whose name starts with the "
                    + "query, at least 3 characters; at most 20. Anyone else gets 403.")
    public List<UserSummaryResponse> getGuardianCandidates(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @RequestParam String query) {
        return guardianshipService.findCandidates(new CurrentUser(currentUserId, roles), query);
    }

    @PostMapping(GUARDIANSHIPS_PATH)
    @Operation(summary = "Ask someone to be your guardian",
            description = "For patients under 18, who can have at most 2 guardians, requests included. 409 when "
                    + "already asked, or when either of you has no room left; a guardian has at most 10 dependents.")
    public ResponseEntity<GuardianshipResponse> createGuardianship(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody CreateGuardianshipRequest request) {
        GuardianshipResponse guardianship =
                guardianshipService.createGuardianship(new CurrentUser(currentUserId, roles), request.getGuardianId());
        return ResponseEntity.created(URI.create(GUARDIANSHIPS_PATH + "/" + guardianship.getId())).body(guardianship);
    }

    @GetMapping(GUARDIANSHIPS_PATH)
    @Operation(summary = "List your guardianships",
            description = "Your guardians and your dependents, oldest first, with requests not answered yet.")
    public List<GuardianshipResponse> getGuardianships(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        return guardianshipService.getGuardianships(new CurrentUser(currentUserId, roles));
    }

    @PatchMapping(GUARDIANSHIPS_PATH + "/{id}")
    @Operation(summary = "Accept a guardian request",
            description = "Only the guardian asked, with status ACCEPTED; others get 403.")
    public GuardianshipResponse updateGuardianship(
            @PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody UpdateGuardianshipRequest request) {
        return guardianshipService.updateGuardianship(id, new CurrentUser(currentUserId, roles), request.getStatus());
    }

    @DeleteMapping(GUARDIANSHIPS_PATH + "/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Decline a request or end a guardianship",
            description = "The guardian declines or ends it; the dependent can only withdraw a request not "
                    + "answered yet.")
    public void deleteGuardianship(
            @PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        guardianshipService.deleteGuardianship(id, new CurrentUser(currentUserId, roles));
    }
}
