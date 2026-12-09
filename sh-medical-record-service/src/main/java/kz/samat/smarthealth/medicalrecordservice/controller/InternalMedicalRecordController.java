package kz.samat.smarthealth.medicalrecordservice.controller;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.VisitRecommendationRequest;
import kz.samat.smarthealth.medicalrecordservice.service.MedicalRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * For other services only: sh-api-gateway does not route /internal paths, so users never reach these.
 */
@Hidden
@RestController
@RequiredArgsConstructor
public class InternalMedicalRecordController {

    private final MedicalRecordService medicalRecordService;

    /**
     * For sh-dummy-appointment-recommender: sets a visit's recommendation once, creating the visit's record if it
     * has none yet. 201 when set, 409 when the visit already has one, so a retry never overwrites it.
     */
    @PutMapping("/internal/v1/appointments/{appointmentId}/medical-record/visit-recommendation")
    @ResponseStatus(HttpStatus.CREATED)
    public MedicalRecordResponse setVisitRecommendation(@PathVariable UUID appointmentId,
                                                        @Valid @RequestBody VisitRecommendationRequest request) {
        return medicalRecordService.setVisitRecommendation(appointmentId, request);
    }
}
