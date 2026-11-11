package kz.samat.smarthealth.feedbackservice.model.dto;

import java.util.Arrays;
import java.util.UUID;

/** Who is calling, from the X-User-Id and X-User-Roles headers sh-api-gateway sets. */
public record CurrentUser(UUID id, String roles) {

    public boolean isAdmin() {
        return hasRole("ADMIN");
    }

    /** Patients rate doctors and clinics, and so do doctors, who can do everything a patient can. */
    public boolean isPatient() {
        return hasRole("PATIENT") || hasRole("DOCTOR");
    }

    private boolean hasRole(String role) {
        return roles != null && Arrays.asList(roles.split(",")).contains(role);
    }
}
