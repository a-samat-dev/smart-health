package kz.samat.smarthealth.doctorservice.model.dto;

import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.doctorservice.model.entity.DoctorStatus;
import lombok.Data;

/** What to narrow the list of doctors to; every field is optional and they combine. */
@Data
public class DoctorFilter {

    /** Words of the doctor's name, in any order and case, such as "nurl aig" for Aigerim Nurlanova. */
    @Size(max = 100)
    private String name;

    private Integer specializationId;

    /** The country's full name, such as Kazakhstan, in any case. */
    @Size(max = 100)
    private String country;

    /** Part of the city's name, in any case. */
    @Size(max = 100)
    private String city;

    /** For administrators only, such as PENDING to find doctors waiting for approval; others always get ACTIVE. */
    private DoctorStatus status;
}
