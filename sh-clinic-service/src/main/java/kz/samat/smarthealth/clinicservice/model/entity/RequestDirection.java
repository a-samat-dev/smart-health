package kz.samat.smarthealth.clinicservice.model.entity;

/** Who asked: the clinic or the doctor. The other side accepts or declines. */
public enum RequestDirection {

    /** The clinic invites a doctor; the doctor answers. */
    INVITATION,

    /** A doctor asks to join a clinic; the clinic's admins answer. */
    APPLICATION
}
