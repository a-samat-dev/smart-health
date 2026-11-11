package kz.samat.smarthealth.feedbackservice.controller;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.samat.smarthealth.feedbackservice.config.OpenApiConfig;
import kz.samat.smarthealth.feedbackservice.model.dto.CurrentUser;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.PageResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.RatingResponse;
import kz.samat.smarthealth.feedbackservice.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static kz.samat.smarthealth.feedbackservice.controller.FeedbackController.USER_ID_HEADER;
import static kz.samat.smarthealth.feedbackservice.controller.FeedbackController.USER_ROLES_HEADER;

/** Feedback listed by the doctor or clinic it is about, or by the user who wrote it; newest first. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Feedback lists")
public class FeedbackListController {

    private final FeedbackService feedbackService;

    @GetMapping("/api/v1/doctors/{doctorId}/feedbacks")
    @Operation(summary = "List a doctor's feedback", description = "Public: no access token needed.")
    public PageResponse<FeedbackResponse> getDoctorFeedback(@PathVariable UUID doctorId,
                                                            @RequestParam(defaultValue = "0") @Min(0) int page,
                                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return feedbackService.getDoctorFeedback(doctorId, page, size);
    }

    @GetMapping("/api/v1/doctors/{doctorId}/rating")
    @Operation(summary = "Get a doctor's average rating", description = "Public: no access token needed.")
    public RatingResponse getDoctorRating(@PathVariable UUID doctorId) {
        return feedbackService.getDoctorRating(doctorId);
    }

    @GetMapping("/api/v1/clinics/{clinicId}/feedbacks")
    @Operation(summary = "List a clinic's feedback", description = "Public: no access token needed.")
    public PageResponse<FeedbackResponse> getClinicFeedback(@PathVariable UUID clinicId,
                                                            @RequestParam(defaultValue = "0") @Min(0) int page,
                                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return feedbackService.getClinicFeedback(clinicId, page, size);
    }

    @GetMapping("/api/v1/clinics/{clinicId}/rating")
    @Operation(summary = "Get a clinic's average rating", description = "Public: no access token needed.")
    public RatingResponse getClinicRating(@PathVariable UUID clinicId) {
        return feedbackService.getClinicRating(clinicId);
    }

    @GetMapping("/api/v1/users/{userId}/feedbacks")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @Operation(summary = "List the feedback a user wrote",
            description = "Your own, or anyone's for an administrator; any other user id gets 403.")
    public PageResponse<FeedbackResponse> getAuthorFeedback(@PathVariable UUID userId,
                                                            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                                            @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, required = false) String roles,
                                                            @RequestParam(defaultValue = "0") @Min(0) int page,
                                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return feedbackService.getAuthorFeedback(userId, new CurrentUser(currentUserId, roles), page, size);
    }
}
