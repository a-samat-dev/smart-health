package kz.samat.smarthealth.userservice.model.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.userservice.model.entity.Language;
import kz.samat.smarthealth.userservice.model.entity.Role;
import kz.samat.smarthealth.userservice.model.entity.UserType;
import lombok.Data;

@Data
public class UserResponse {

    private UUID id;

    private String email;

    private String firstName;

    private String lastName;

    private String phoneNumber;

    private LocalDate dateOfBirth;

    /**
     * Under 18 by the date of birth, which keeps the user from booking appointments and from becoming a doctor
     * or a clinic admin; a guardian books for them. False without a date of birth.
     */
    private boolean minor;

    /** The language the apps show and notifications are written in: EN or RU. */
    private Language language;

    /** DOCTOR for users with the DOCTOR role, otherwise CLIENT. */
    private UserType type;

    /**
     * In the order PATIENT, DOCTOR, CLINIC_ADMIN, ADMIN: PATIENT or DOCTOR for everyone but an administrator,
     * who has ADMIN alone.
     */
    private List<Role> roles;

    /** Whether GET /api/v1/users/{id}/profile-picture has a picture to return. */
    private boolean hasProfilePicture;

    private Instant createdAt;

    private Instant updatedAt;
}
