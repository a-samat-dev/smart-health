package kz.samat.smarthealth.doctorservice.model.dto;

import java.util.Arrays;
import java.util.UUID;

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
}
