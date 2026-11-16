package kz.samat.smarthealth.medicalrecordservice.controller;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import kz.samat.smarthealth.medicalrecordservice.config.OpenApiConfig;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalysisResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalysisRequest;
import kz.samat.smarthealth.medicalrecordservice.service.MedicalRecordAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static kz.samat.smarthealth.medicalrecordservice.controller.MedicalRecordController.USER_ID_HEADER;

/** The analysis of a visit's medical record, which the patient asks for after the doctor saves the record. */
@RestController
@RequestMapping(MedicalRecordAnalysisController.ANALYSIS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Medical record analysis", description = "An automatic analysis of a visit's medical record")
public class MedicalRecordAnalysisController {

    public static final String ANALYSIS_PATH = MedicalRecordController.MEDICAL_RECORD_PATH + "/analysis";

    private final MedicalRecordAnalysisService analysisService;

    @PostMapping
    @Operation(summary = "Ask for the medical record to be analyzed",
            description = "Only the visit's patient. Answers 202 at once with status REQUESTED; the analysis "
                    + "follows, and the patient gets a notification. Asking again analyzes the record anew.")
    public ResponseEntity<MedicalRecordAnalysisResponse> requestAnalysis(
            @PathVariable UUID appointmentId,
            @Valid @RequestBody(required = false) MedicalRecordAnalysisRequest request,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        MedicalRecordAnalysisResponse analysis = analysisService.requestAnalysis(appointmentId, currentUserId,
                request == null ? "UTC" : request.getTimeZone());
        return ResponseEntity.accepted()
                .location(URI.create(ANALYSIS_PATH.replace("{appointmentId}", appointmentId.toString())))
                .body(analysis);
    }

    @GetMapping
    @Operation(summary = "Get the analysis of the medical record",
            description = "For the visit's patient and doctor; others get 403. 404 until the patient asks for it.")
    public MedicalRecordAnalysisResponse getAnalysis(
            @PathVariable UUID appointmentId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        return analysisService.getAnalysis(appointmentId, currentUserId);
    }
}
