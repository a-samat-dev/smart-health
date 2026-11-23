package kz.samat.smarthealth.userservice.model.entity;

public enum GuardianshipStatus {

    /** The dependent asked; the guardian has not answered yet. */
    PENDING,

    /** The guardian accepted, and now acts for the dependent. */
    ACCEPTED
}
