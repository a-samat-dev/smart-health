package kz.samat.smarthealth.doctorservice.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import kz.samat.smarthealth.doctorservice.config.OpenApiConfig;
import kz.samat.smarthealth.doctorservice.model.dto.LocationResponse;
import kz.samat.smarthealth.doctorservice.service.DoctorService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Locations", description = "Where doctors practise")
public class LocationController {

    private final DoctorService doctorService;

    @GetMapping("/api/v1/locations")
    @Operation(summary = "List the countries and cities that have doctors",
            description = "Sorted by country, with each country's cities sorted by name; for the doctor list's filters.")
    public List<LocationResponse> getLocations() {
        return doctorService.getLocations();
    }
}
