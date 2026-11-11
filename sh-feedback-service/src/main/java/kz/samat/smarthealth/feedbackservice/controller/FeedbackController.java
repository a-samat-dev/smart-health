package kz.samat.smarthealth.feedbackservice.controller;

import java.net.URI;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.feedbackservice.config.OpenApiConfig;
import kz.samat.smarthealth.feedbackservice.model.dto.CurrentUser;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackRequest;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.UpdateFeedbackRequest;
import kz.samat.smarthealth.feedbackservice.service.FeedbackService;
import lombok.RequiredArgsConstructor;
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
 * Writing, changing and deleting feedback. sh-api-gateway checks the access token and passes the caller's id
 * in the X-User-Id header, so this service must only be reachable through the gateway.
 */
@RestController
@RequestMapping(FeedbackController.FEEDBACKS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Feedback", description = "Ratings and reviews that users leave about doctors and clinics")
public class FeedbackController {

    public static final String FEEDBACKS_PATH = "/api/v1/feedbacks";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";

    private final FeedbackService feedbackService;

    @PostMapping
    @Operation(summary = "Rate a doctor or a clinic",
            description = "0 to 5 stars, with an optional review, about doctorId or clinicId. Needs the PATIENT or "
                    + "DOCTOR role, so administrators cannot rate. You cannot rate yourself or a clinic you manage.")
    public ResponseEntity<FeedbackResponse> createFeedback(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
            @Valid @RequestBody FeedbackRequest request) {
        FeedbackResponse feedback = feedbackService.createFeedback(new CurrentUser(currentUserId, roles), request);
        return ResponseEntity.created(URI.create(FEEDBACKS_PATH + "/" + feedback.getId())).body(feedback);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a feedback")
    public FeedbackResponse getFeedback(@PathVariable UUID id) {
        return feedbackService.getFeedback(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change a rating and review",
            description = "Your own, or any for an administrator; any other gets 403.")
    public FeedbackResponse updateFeedback(@PathVariable UUID id,
                                           @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                           @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                           @Valid @RequestBody UpdateFeedbackRequest request) {
        return feedbackService.updateFeedback(id, new CurrentUser(currentUserId, roles), request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a feedback", description = "Your own, or any for an administrator; any other gets 403.")
    public void deleteFeedback(@PathVariable UUID id,
                               @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                               @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles) {
        feedbackService.deleteFeedback(id, new CurrentUser(currentUserId, roles));
    }
}
