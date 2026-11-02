package kz.samat.smarthealth.medicalrecordservice.model.dto;

/** An uploaded document's content, ready to send to the client. */
public record DocumentFile(String fileName, String contentType, byte[] content) {
}
