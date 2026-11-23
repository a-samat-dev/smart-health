package kz.samat.smarthealth.medicalrecordservice.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.medicalrecordservice.config.OpenApiConfig;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentFile;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordDocumentResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordRequest;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordResponse;
import kz.samat.smarthealth.medicalrecordservice.service.MedicalRecordService;
import kz.samat.smarthealth.medicalrecordservice.service.MedicalRecordService.SavedRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * A visit's medical record, under the visit's appointment id. sh-api-gateway checks the access token and passes
 * the caller's id in the X-User-Id header, so this service must only be reachable through the gateway.
 */
@RestController
@RequestMapping(MedicalRecordController.MEDICAL_RECORD_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Medical records", description = "What the doctor recommended at a visit, and documents such as blood tests")
public class MedicalRecordController {

    public static final String MEDICAL_RECORD_PATH = "/api/v1/appointments/{appointmentId}/medical-record";
    public static final String USER_ID_HEADER = "X-User-Id";

    private final MedicalRecordService medicalRecordService;

    @GetMapping
    @Operation(summary = "Get a visit's medical record",
            description = "For the visit's patient, the patient's guardians and the doctor; others get 403. 404 "
                    + "until the doctor writes something.")
    public MedicalRecordResponse getMedicalRecord(@PathVariable UUID appointmentId,
                                                  @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        return medicalRecordService.getMedicalRecord(appointmentId, currentUserId);
    }

    @PutMapping
    @Operation(summary = "Write the recommendation",
            description = "Only the visit's doctor, once the visit has started. Creates the record (201) or "
                    + "replaces its recommendation (200).")
    public ResponseEntity<MedicalRecordResponse> saveMedicalRecord(
            @PathVariable UUID appointmentId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @Valid @RequestBody MedicalRecordRequest request) {
        SavedRecord saved = medicalRecordService.saveMedicalRecord(appointmentId, currentUserId, request);
        return saved.created()
                ? ResponseEntity.created(recordUri(appointmentId)).body(saved.record())
                : ResponseEntity.ok(saved.record());
    }

    @PostMapping(path = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Attach a document, such as a blood test",
            description = "Only the visit's doctor, once the visit has started. A PDF, JPEG or PNG, at most 10 MB, "
                    + "in the \"file\" part. Creates the record if the visit has none yet.")
    public ResponseEntity<MedicalRecordDocumentResponse> addDocument(
            @PathVariable UUID appointmentId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @RequestPart("file") MultipartFile file) {
        MedicalRecordDocumentResponse document = medicalRecordService.addDocument(appointmentId, currentUserId, file);
        return ResponseEntity.created(URI.create(recordUri(appointmentId) + "/documents/" + document.getId()))
                .body(document);
    }

    @GetMapping("/documents/{documentId}")
    @Operation(summary = "Download a document", description = "For the visit's patient and doctor; others get 403.")
    public ResponseEntity<byte[]> getDocumentFile(@PathVariable UUID appointmentId, @PathVariable UUID documentId,
                                                  @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        DocumentFile file = medicalRecordService.getDocumentFile(appointmentId, documentId, currentUserId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                // Medical documents must not stay in shared caches or on shared computers.
                .cacheControl(CacheControl.noStore())
                .body(file.content());
    }

    @DeleteMapping("/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a document", description = "Only the visit's doctor.")
    public void deleteDocument(@PathVariable UUID appointmentId, @PathVariable UUID documentId,
                               @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        medicalRecordService.deleteDocument(appointmentId, documentId, currentUserId);
    }

    private static URI recordUri(UUID appointmentId) {
        return URI.create(MEDICAL_RECORD_PATH.replace("{appointmentId}", appointmentId.toString()));
    }
}
