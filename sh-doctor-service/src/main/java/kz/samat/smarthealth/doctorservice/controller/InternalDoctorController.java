package kz.samat.smarthealth.doctorservice.controller;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorNameRequest;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorResponse;
import kz.samat.smarthealth.doctorservice.service.DoctorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * For the other services, which call it directly. sh-api-gateway refuses these paths, so clients cannot reach
 * them; that is also why they are left out of the API docs.
 */
@Hidden
@Validated
@RestController
@RequestMapping(InternalDoctorController.INTERNAL_DOCTORS_PATH)
@RequiredArgsConstructor
public class InternalDoctorController {

    public static final String INTERNAL_DOCTORS_PATH = "/internal/v1/doctors";

    /** The most ids one lookup takes, such as a page of 100 appointments. */
    static final int MAX_IDS = 200;

    private final DoctorService doctorService;

    /**
     * The doctors with these ids, whatever their status, in any order, leaving out unknown ones: for showing the
     * names of many doctors at once, such as in a list of appointments.
     */
    @GetMapping
    public List<DoctorResponse> getDoctors(@RequestParam @Size(max = MAX_IDS) Set<UUID> ids) {
        return doctorService.getAnyDoctors(ids);
    }

    /** sh-user-service sends a doctor's new name, which this service keeps to search and sort doctors by. */
    @PutMapping("/{userId}/name")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateName(@PathVariable UUID userId, @Valid @RequestBody DoctorNameRequest request) {
        doctorService.updateName(userId, request);
    }
}
