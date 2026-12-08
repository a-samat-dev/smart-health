package kz.samat.smarthealth.medicalrecordservice.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import kz.samat.smarthealth.medicalrecordservice.config.OpenApiConfig;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentFile;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentResponse;
import kz.samat.smarthealth.medicalrecordservice.service.DocumentService;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static kz.samat.smarthealth.medicalrecordservice.controller.MedicalRecordController.USER_ID_HEADER;

/**
 * Documents users upload themselves, such as test results, each of one or more pages, on their own or attached to
 * one of their visits, and their analysis by sh-document-analyzer.
 */
@RestController
@RequestMapping(DocumentController.DOCUMENTS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Documents", description = "Documents users upload, such as test results, and their AI analysis")
public class DocumentController {

    public static final String DOCUMENTS_PATH = "/api/v1/documents";

    private final DocumentService documentService;

    @GetMapping
    @Operation(summary = "List documents, newest first",
            description = "Your own documents; with appointmentId, the documents attached to that visit, for its "
                    + "patient, doctor and the patient's guardians.")
    public List<DocumentResponse> getDocuments(
            @RequestParam(required = false) UUID appointmentId,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        return appointmentId == null
                ? documentService.getMyDocuments(currentUserId)
                : documentService.getAppointmentDocuments(appointmentId, currentUserId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a document",
            description = "Its pages, in order, as \"files\" parts: 1 to 20 PDFs, JPEGs or PNGs, each at most 10 MB "
                    + "and 50 MB in all. With appointmentId, attaches it to that visit, which must be one you can "
                    + "see. The title is the first file's name unless given.")
    public ResponseEntity<DocumentResponse> createDocument(
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(required = false) UUID appointmentId,
            @RequestParam(required = false) @Size(max = 255) String title,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        DocumentResponse document = documentService.createDocument(currentUserId, files, appointmentId, title);
        return ResponseEntity.created(documentUri(document.getId())).body(document);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a document, with its pages and analysis",
            description = "For its owner, and, if it is attached to a visit, the people who can see the visit.")
    public DocumentResponse getDocument(@PathVariable UUID id,
                                        @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        return documentService.getDocument(id, currentUserId);
    }

    @GetMapping("/{id}/pages/{pageNumber}")
    @Operation(summary = "Download a page", description = "Pages are numbered from 1. Same access as the document.")
    public ResponseEntity<byte[]> getPageFile(@PathVariable UUID id, @PathVariable int pageNumber,
                                              @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        DocumentFile file = documentService.getPageFile(id, pageNumber, currentUserId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                // Medical documents must not stay in shared caches or on shared computers.
                .cacheControl(CacheControl.noStore())
                .body(file.content());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a document with all its pages", description = "Only its owner.")
    public void deleteDocument(@PathVariable UUID id,
                               @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        documentService.deleteDocument(id, currentUserId);
    }

    @PostMapping("/{id}/analysis")
    @Operation(summary = "Analyze the document with AI",
            description = "Only its owner. Answers 202 at once with analysisStatus ANALYZING; sh-document-analyzer "
                    + "reads every page in the background, and the document becomes COMPLETED, with its analysis, "
                    + "or FAILED. 409 while an analysis is running. Asking again afterwards analyzes it anew.")
    public ResponseEntity<DocumentResponse> requestAnalysis(
            @PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        return ResponseEntity.accepted()
                .location(documentUri(id))
                .body(documentService.requestAnalysis(id, currentUserId));
    }

    private static URI documentUri(UUID id) {
        return URI.create(DOCUMENTS_PATH + "/" + id);
    }
}
