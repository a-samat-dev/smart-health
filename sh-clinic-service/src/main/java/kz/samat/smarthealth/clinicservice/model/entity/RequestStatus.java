package kz.samat.smarthealth.clinicservice.model.entity;

public enum RequestStatus {

    PENDING,

    /** The doctor joined the clinic. */
    ACCEPTED,

    DECLINED,

    /** Withdrawn by whoever sent it, before an answer. */
    CANCELLED
}
