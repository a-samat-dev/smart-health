package kz.samat.smarthealth.userservice.model.dto;

/** A profile picture's bytes and their content type, such as image/png. */
public record ProfilePicture(byte[] content, String contentType) {
}
