package kz.samat.smarthealth.userservice.model.entity;

/**
 * Whether a user is a doctor, as other services and older clients read it. It follows the DOCTOR role; the
 * full set of roles is in UserResponse.roles.
 */
public enum UserType {

    /** Books appointments with doctors. Every user starts as a client. */
    CLIENT,

    /** Holds the DOCTOR role. */
    DOCTOR
}
