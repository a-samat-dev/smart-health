package kz.samat.smarthealth.medicalrecordservice.service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.exception.BadRequestException;
import kz.samat.smarthealth.medicalrecordservice.exception.ConflictException;
import kz.samat.smarthealth.medicalrecordservice.exception.DocumentNotFoundException;
import kz.samat.smarthealth.medicalrecordservice.exception.ForbiddenException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentAnalysis;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentAnalysisRequestedEvent;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentFile;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentResponse;
import kz.samat.smarthealth.medicalrecordservice.model.entity.Document;
import kz.samat.smarthealth.medicalrecordservice.model.entity.DocumentAnalysisStatus;
import kz.samat.smarthealth.medicalrecordservice.model.entity.DocumentPage;
import kz.samat.smarthealth.medicalrecordservice.repository.DocumentRepository;
import kz.samat.smarthealth.medicalrecordservice.util.FileUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Documents users upload, of one or more pages, on their own or attached to one of their visits. The owner reads,
 * analyzes and deletes them; when attached, the visit's people, whom sh-appointment-service lets see it, read them
 * too.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    public static final int MAX_PAGES = 20;
    private static final int MAX_TITLE_LENGTH = 255;
    /** An analysis still running after this long was lost, such as in a restart, and may be asked for again. */
    private static final Duration ANALYSIS_TIMEOUT = Duration.ofMinutes(10);

    private final DocumentRepository documentRepository;
    private final AppointmentClient appointmentClient;
    private final DocumentStorageService storageService;
    private final ModelMapper modelMapper;
    private final JsonMapper jsonMapper;
    private final ApplicationEventPublisher eventPublisher;

    /** The user's own documents, newest first. */
    @Transactional(readOnly = true)
    public List<DocumentResponse> getMyDocuments(UUID currentUserId) {
        List<DocumentResponse> documents = documentRepository.findByOwnerIdOrderByCreatedAtDesc(currentUserId).stream()
                .map(this::toResponse)
                .toList();
        log.debug("User {} listed their {} documents", currentUserId, documents.size());
        return documents;
    }

    /** The documents attached to a visit the user can see, newest first. */
    @Transactional(readOnly = true)
    public List<DocumentResponse> getAppointmentDocuments(UUID appointmentId, UUID currentUserId) {
        appointmentClient.getAppointment(appointmentId, currentUserId);
        List<DocumentResponse> documents = documentRepository.findByAppointmentIdOrderByCreatedAtDesc(appointmentId)
                .stream()
                .map(this::toResponse)
                .toList();
        log.debug("User {} listed the {} documents of appointment {}", currentUserId, documents.size(), appointmentId);
        return documents;
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocument(UUID id, UUID currentUserId) {
        return toResponse(findVisibleDocument(id, currentUserId));
    }

    /**
     * Stores the files as the pages of one document, in the order given. With an appointment id, the user must be
     * able to see that visit.
     */
    @Transactional
    public DocumentResponse createDocument(UUID currentUserId, List<MultipartFile> files, UUID appointmentId,
                                           String title) {
        if (files == null || files.isEmpty()) {
            log.info("User {} sent a document without files", currentUserId);
            throw new BadRequestException("Add at least one file");
        }
        if (files.size() > MAX_PAGES) {
            log.info("User {} sent a document of {} files, more than {}", currentUserId, files.size(), MAX_PAGES);
            throw new BadRequestException("A document can have at most " + MAX_PAGES + " pages");
        }
        List<String> contentTypes = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            int pageNumber = i + 1;
            contentTypes.add(FileUtils.documentType(file).orElseThrow(() -> {
                // The declared type only; the content was not a PDF, JPEG or PNG.
                log.info("User {} sent page {} of a document as {} ({} bytes), which is not a PDF, JPEG or PNG",
                        currentUserId, pageNumber, file.getContentType(), file.getSize());
                return new BadRequestException("Each file must be a PDF, JPEG or PNG");
            }));
        }
        long totalBytes = files.stream().mapToLong(MultipartFile::getSize).sum();
        log.debug("User {} uploads a document of {} pages, {} bytes, types {}{}", currentUserId, files.size(),
                totalBytes, contentTypes, appointmentId == null ? "" : ", for appointment " + appointmentId);
        if (appointmentId != null) {
            appointmentClient.getAppointment(appointmentId, currentUserId);
        }

        Document document = new Document();
        document.setOwnerId(currentUserId);
        document.setAppointmentId(appointmentId);
        document.setTitle(StringUtils.hasText(title)
                ? title.strip().substring(0, Math.min(title.strip().length(), MAX_TITLE_LENGTH))
                : FileUtils.fileName(files.getFirst()));
        document = documentRepository.saveAndFlush(document);
        UUID documentId = document.getId();

        List<String> stored = new ArrayList<>();
        try {
            for (int i = 0; i < files.size(); i++) {
                MultipartFile file = files.get(i);
                String storageKey = storageService.store("documents/" + document.getId(), file, contentTypes.get(i));
                stored.add(storageKey);
                DocumentPage page = new DocumentPage();
                page.setPageNumber(i + 1);
                page.setStorageKey(storageKey);
                page.setFileName(FileUtils.fileName(file));
                page.setContentType(contentTypes.get(i));
                page.setFileSize(file.getSize());
                document.getPages().add(page);
            }
            DocumentResponse response = toResponse(documentRepository.saveAndFlush(document));
            log.info("User {} uploaded document {} of {} pages, {} bytes{}", currentUserId, documentId, files.size(),
                    totalBytes, appointmentId == null ? "" : ", attached to appointment " + appointmentId);
            return response;
        } catch (RuntimeException e) {
            // The document is rolled back, so the files stored so far would belong to nothing.
            log.warn("Upload of document {} by user {} failed after storing {} of {} pages, removing them: {}",
                    documentId, currentUserId, stored.size(), files.size(), e.toString());
            stored.forEach(this::deleteFileQuietly);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public DocumentFile getPageFile(UUID id, int pageNumber, UUID currentUserId) {
        DocumentPage page = findVisibleDocument(id, currentUserId).getPages().stream()
                .filter(candidate -> candidate.getPageNumber() == pageNumber)
                .findFirst()
                .orElseThrow(() -> {
                    log.info("User {} asked for page {} of document {}, which has no such page", currentUserId,
                            pageNumber, id);
                    return new DocumentNotFoundException(id, pageNumber);
                });
        log.debug("User {} downloads page {} of document {}", currentUserId, pageNumber, id);
        return new DocumentFile(page.getFileName(), page.getContentType(), storageService.read(page.getStorageKey()));
    }

    /** Only the owner deletes a document, with all its pages. */
    @Transactional
    public void deleteDocument(UUID id, UUID currentUserId) {
        Document document = findOwnedDocument(id, currentUserId);
        List<String> storageKeys = document.getPages().stream().map(DocumentPage::getStorageKey).toList();
        documentRepository.delete(document);
        documentRepository.flush();
        // A file that fails to go stays behind unused, rather than leaving a document with missing pages.
        storageKeys.forEach(this::deleteFileQuietly);
        log.info("User {} deleted document {} with its {} pages", currentUserId, id, storageKeys.size());
    }

    /**
     * Marks the document as being analyzed and, once that is committed, has sh-document-analyzer analyze it in the
     * background. Asking again after an analysis ended analyzes it anew.
     */
    @Transactional
    public DocumentResponse requestAnalysis(UUID id, UUID currentUserId) {
        Document document = documentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> notFound(id, currentUserId));
        checkOwner(document, currentUserId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        DocumentAnalysisStatus previousStatus = document.getAnalysisStatus();
        if (previousStatus == DocumentAnalysisStatus.ANALYZING) {
            if (document.getAnalysisRequestedAt().plus(ANALYSIS_TIMEOUT).isAfter(now)) {
                log.info("User {} asked again for the analysis of document {}, still running since {}",
                        currentUserId, id, document.getAnalysisRequestedAt());
                throw new ConflictException("The document is already being analyzed");
            }
            log.warn("Analysis of document {} requested at {} never finished within {}; starting it again",
                    id, document.getAnalysisRequestedAt(), ANALYSIS_TIMEOUT);
        }
        document.setAnalysisStatus(DocumentAnalysisStatus.ANALYZING);
        document.setAnalysisRequestedAt(now);
        DocumentResponse response = toResponse(documentRepository.saveAndFlush(document));
        eventPublisher.publishEvent(new DocumentAnalysisRequestedEvent(id, now));
        log.info("User {} requested analysis of document {} ({} pages, previous status {}), request {}",
                currentUserId, id, document.getPages().size(), previousStatus, now);
        return response;
    }

    /** The pages of a document to analyze, in order, or empty if it was deleted meanwhile. */
    @Transactional(readOnly = true)
    public List<DocumentFile> getPagesForAnalysis(UUID id) {
        List<DocumentFile> pages = documentRepository.findById(id)
                .map(document -> document.getPages().stream()
                        .map(page -> new DocumentFile(page.getFileName(), page.getContentType(),
                                storageService.read(page.getStorageKey())))
                        .toList())
                .orElse(List.of());
        log.debug("Read {} pages of document {} from storage for analysis, {} bytes", pages.size(), id,
                pages.stream().mapToLong(page -> page.content().length).sum());
        return pages;
    }

    /**
     * Stores the analysis as the document's metadata, unless the document was deleted or asked to be analyzed
     * again meanwhile.
     */
    @Transactional
    public void completeAnalysis(UUID id, Instant requestedAt, String analysisJson) {
        // Parsed first, so only an analysis this service can show is stored.
        DocumentAnalysis analysis = jsonMapper.readValue(analysisJson, DocumentAnalysis.class);
        documentRepository.findByIdForUpdate(id)
                .filter(document -> isCurrentRequest(document, id, requestedAt, "result"))
                .ifPresent(document -> {
                    Instant now = Instant.now();
                    document.setMetadata(analysisJson);
                    document.setAnalysisStatus(DocumentAnalysisStatus.COMPLETED);
                    document.setAnalyzedAt(now);
                    log.info("Stored the analysis of document {}: {} findings, {} out of range, language {}, "
                                    + "{} s after it was requested", id, findingCount(analysis),
                            outOfRangeCount(analysis), analysis.language(),
                            Duration.between(requestedAt, now).toSeconds());
                });
    }

    /** Marks the current analysis as failed, so the owner can ask again; the last completed one stays. */
    @Transactional
    public void failAnalysis(UUID id, Instant requestedAt) {
        documentRepository.findByIdForUpdate(id)
                .filter(document -> isCurrentRequest(document, id, requestedAt, "failure"))
                .ifPresent(document -> {
                    document.setAnalysisStatus(DocumentAnalysisStatus.FAILED);
                    log.info("Marked the analysis of document {} as FAILED, {} s after it was requested", id,
                            Duration.between(requestedAt, Instant.now()).toSeconds());
                });
    }

    /** Whether the analysis is still the one requested at requestedAt; logs why an outdated outcome is dropped. */
    private static boolean isCurrentRequest(Document document, UUID id, Instant requestedAt, String outcome) {
        boolean current = document.getAnalysisStatus() == DocumentAnalysisStatus.ANALYZING
                && requestedAt.equals(document.getAnalysisRequestedAt());
        if (!current) {
            log.info("Dropped the {} of document {} requested at {}: it is now {} from a request at {}", outcome, id,
                    requestedAt, document.getAnalysisStatus(), document.getAnalysisRequestedAt());
        }
        return current;
    }

    private static int findingCount(DocumentAnalysis analysis) {
        return analysis.findings() == null ? 0 : analysis.findings().size();
    }

    private static long outOfRangeCount(DocumentAnalysis analysis) {
        return analysis.findings() == null ? 0 : analysis.findings().stream()
                .filter(finding -> finding.flag() != null && !"NORMAL".equals(finding.flag()))
                .count();
    }

    private static DocumentNotFoundException notFound(UUID id, UUID currentUserId) {
        log.info("User {} asked for document {}, which does not exist", currentUserId, id);
        return new DocumentNotFoundException(id);
    }

    /** The owner sees their document; anyone else only if it is attached to a visit they can see. */
    private Document findVisibleDocument(UUID id, UUID currentUserId) {
        Document document = documentRepository.findById(id).orElseThrow(() -> notFound(id, currentUserId));
        if (!document.getOwnerId().equals(currentUserId)) {
            if (document.getAppointmentId() == null) {
                log.warn("User {} was denied document {} of user {}, which is not attached to a visit",
                        currentUserId, id, document.getOwnerId());
                throw new ForbiddenException("You can only access your own documents");
            }
            try {
                appointmentClient.getAppointment(document.getAppointmentId(), currentUserId);
            } catch (ForbiddenException e) {
                log.warn("User {} was denied document {} of user {}: they cannot see appointment {}",
                        currentUserId, id, document.getOwnerId(), document.getAppointmentId());
                throw new ForbiddenException("You can only access your own documents and those of your visits");
            }
            log.debug("User {} reads document {} of user {} through appointment {}", currentUserId, id,
                    document.getOwnerId(), document.getAppointmentId());
        }
        return document;
    }

    private Document findOwnedDocument(UUID id, UUID currentUserId) {
        Document document = documentRepository.findById(id).orElseThrow(() -> notFound(id, currentUserId));
        checkOwner(document, currentUserId);
        return document;
    }

    private static void checkOwner(Document document, UUID currentUserId) {
        if (!document.getOwnerId().equals(currentUserId)) {
            log.warn("User {} tried to change document {} of user {}", currentUserId, document.getId(),
                    document.getOwnerId());
            throw new ForbiddenException("Only the person who uploaded the document can do this");
        }
    }

    private void deleteFileQuietly(String storageKey) {
        try {
            storageService.delete(storageKey);
        } catch (RuntimeException e) {
            log.warn("Could not delete file {} from storage: {}", storageKey, e.toString());
        }
    }

    private DocumentResponse toResponse(Document document) {
        DocumentResponse response = modelMapper.map(document, DocumentResponse.class);
        if (document.getMetadata() != null) {
            try {
                response.setAnalysis(jsonMapper.readValue(document.getMetadata(), DocumentAnalysis.class));
            } catch (JacksonException e) {
                log.warn("Document {} has unreadable metadata: {}", document.getId(), e.toString());
            }
        }
        return response;
    }
}
