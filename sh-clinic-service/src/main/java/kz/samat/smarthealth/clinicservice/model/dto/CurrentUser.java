package kz.samat.smarthealth.clinicservice.model.dto;

import java.util.Arrays;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.Clinic;

/**
 * Who is calling, from the X-User-Id and X-User-Roles headers sh-api-gateway sets. Both are missing when
 * another service calls directly.
 */
public record CurrentUser(UUID id, String roles) {

    public boolean isAdmin() {
        return roles != null && Arrays.asList(roles.split(",")).contains("ADMIN");
    }

    public boolean is(UUID userId) {
        return userId.equals(id);
    }

    /**
     * Whether the user may act for the clinic: they are one of its admins, or an administrator, who manages every
     * clinic. A clinic admin cannot manage other clinics.
     */
    public boolean manages(Clinic clinic) {
        return clinic.isAdministeredBy(id) || isAdmin();
    }
}
