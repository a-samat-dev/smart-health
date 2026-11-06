package kz.samat.smarthealth.clinicservice.model.dto;

import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;
import lombok.Data;

/** What to narrow the list of clinics to; every field is optional and they combine. */
@Data
public class ClinicFilter {

    /** Part of the clinic's name, in any case. */
    @Size(max = 100)
    private String name;

    /** The country's full name, in any case. */
    @Size(max = 100)
    private String country;

    /** Part of the city's name, in any case. */
    @Size(max = 100)
    private String city;

    /** For administrators only, such as PENDING to find clinics waiting for approval; others get ACTIVE. */
    private ClinicStatus status;

    /** Only the clinics the caller manages, whatever their status. */
    private boolean managed;
}
