package kz.samat.smarthealth.clinicservice.controller;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicScheduleResponse;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicSummaryResponse;
import kz.samat.smarthealth.clinicservice.service.ClinicService;
import kz.samat.smarthealth.clinicservice.service.MembershipService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * For the other services, such as sh-appointment-service booking a doctor at a clinic, which call it directly.
 * sh-api-gateway refuses these paths, so clients cannot reach them; that is also why they are left out of the
 * API docs.
 */
@Hidden
@Validated
@RestController
@RequiredArgsConstructor
public class InternalClinicController {

    private final ClinicService clinicService;
    private final MembershipService membershipService;

    /** The most ids one lookup takes, such as a page of 100 appointments. */
    static final int MAX_IDS = 200;

    /**
     * The clinics with these ids, whatever their status, in any order, leaving out unknown ones: for showing the
     * names of many clinics at once, such as in a list of appointments.
     */
    @GetMapping("/internal/v1/clinics")
    public List<ClinicSummaryResponse> getClinics(@RequestParam @Size(max = MAX_IDS) Set<UUID> ids) {
        return clinicService.getSummaries(ids);
    }

    /** Any clinic's name, status and admins, whatever its status. */
    @GetMapping("/internal/v1/clinics/{clinicId}")
    public ClinicSummaryResponse getClinic(@PathVariable UUID clinicId) {
        return clinicService.getSummary(clinicId);
    }

    /** A doctor's hours at a clinic, and whether the clinic is active; 404 when they do not work there. */
    @GetMapping("/internal/v1/clinics/{clinicId}/doctors/{doctorId}")
    public ClinicScheduleResponse getSchedule(@PathVariable UUID clinicId, @PathVariable UUID doctorId) {
        return membershipService.getSchedule(clinicId, doctorId);
    }
}
