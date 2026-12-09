package kz.samat.smarthealth.medicalrecordservice.service;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.exception.BadRequestException;
import kz.samat.smarthealth.medicalrecordservice.exception.ConflictException;
import kz.samat.smarthealth.medicalrecordservice.exception.DocumentNotFoundException;
import kz.samat.smarthealth.medicalrecordservice.exception.ForbiddenException;
import kz.samat.smarthealth.medicalrecordservice.exception.MedicalRecordNotFoundException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.AppointmentDto;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentFile;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordDocumentResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordRequest;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordSavedMessage;
import kz.samat.smarthealth.medicalrecordservice.model.dto.VisitRecommendationRequest;
import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecord;
import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecordDocument;
import kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordDocumentRepository;
import kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordRepository;
import kz.samat.smarthealth.medicalrecordservice.util.FileUtils;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Each visit's medical record. Only the visit's doctor writes it, once the visit has started; the doctor, the
 * patient and the patient's guardians can read it.
 */
@Service
@RequiredArgsConstructor
public class MedicalRecordService {

    private final MedicalRecordRepository recordRepository;
    private final MedicalRecordDocumentRepository documentRepository;
    private final AppointmentClient appointmentClient;
    private final DocumentStorageService storageService;
    private final ModelMapper modelMapper;
    private final ApplicationEventPublisher eventPublisher;

    /** The record and whether saving it created it. */
    public record SavedRecord(MedicalRecordResponse record, boolean created) {
    }

    @Transactional(readOnly = true)
    public MedicalRecordResponse getMedicalRecord(UUID appointmentId, UUID currentUserId) {
        return toResponse(findVisibleRecord(appointmentId, currentUserId));
    }

    /** Sets the doctor's recommendation, creating the visit's record if it has none yet. */
    @Transactional
    public SavedRecord saveMedicalRecord(UUID appointmentId, UUID currentUserId, MedicalRecordRequest request) {
        MedicalRecord record = recordRepository.findByAppointmentIdForUpdate(appointmentId).orElse(null);
        boolean created = record == null;
        record = findWritableRecord(appointmentId, currentUserId, record);
        String recommendation = StringUtils.hasText(request.getRecommendation())
                ? request.getRecommendation().strip()
                : null;
        boolean changed = !Objects.equals(record.getRecommendation(), recommendation);
        record.setRecommendation(recommendation);
        if (changed) record.setAiRecommendation(null);
        MedicalRecordResponse response = toResponse(recordRepository.saveAndFlush(record));
        if (changed) eventPublisher.publishEvent(new MedicalRecordSavedMessage(response));
        return new SavedRecord(response, created);
    }

    /**
     * Sets the visit's recommendation from sh-dummy-appointment-recommender, creating the visit's record if it
     * has none yet. It is set once: a visit that has one already is a conflict.
     */
    @Transactional
    public MedicalRecordResponse setVisitRecommendation(UUID appointmentId, VisitRecommendationRequest request) {
        MedicalRecord record = recordRepository.findByAppointmentIdForUpdate(appointmentId).orElseGet(() -> {
            MedicalRecord created = new MedicalRecord();
            created.setAppointmentId(appointmentId);
            created.setDoctorId(request.doctorId());
            created.setClientId(request.clientId());
            return created;
        });
        if (record.getVisitRecommendation() != null) {
            throw new ConflictException("The visit already has a recommendation");
        }
        record.setVisitRecommendation(request.recommendation().strip());
        record.setVisitRecommendedAt(Instant.now());
        return toResponse(recordRepository.saveAndFlush(record));
    }

    /** Attaches a PDF, JPEG or PNG to the visit's record, creating the record if it has none yet. */
    @Transactional
    public MedicalRecordDocumentResponse addDocument(UUID appointmentId, UUID currentUserId, MultipartFile file) {
        String contentType = FileUtils.documentType(file)
                .orElseThrow(() -> new BadRequestException("The file must be a PDF, JPEG or PNG"));
        MedicalRecord record = recordRepository.saveAndFlush(findWritableRecord(appointmentId, currentUserId,
                recordRepository.findByAppointmentId(appointmentId).orElse(null)));

        MedicalRecordDocument document = new MedicalRecordDocument();
        document.setMedicalRecordId(record.getId());
        document.setDocumentUrl(storageService.store(record.getId().toString(), file, contentType));
        document.setFileName(FileUtils.fileName(file));
        document.setContentType(contentType);
        document.setFileSize(file.getSize());
        return toResponse(documentRepository.saveAndFlush(document));
    }

    @Transactional(readOnly = true)
    public DocumentFile getDocumentFile(UUID appointmentId, UUID documentId, UUID currentUserId) {
        MedicalRecordDocument document = findDocument(findVisibleRecord(appointmentId, currentUserId), documentId);
        return new DocumentFile(document.getFileName(), document.getContentType(),
                storageService.read(document.getDocumentUrl()));
    }

    /** Only the visit's doctor removes a document, such as one attached by mistake. */
    @Transactional
    public void deleteDocument(UUID appointmentId, UUID documentId, UUID currentUserId) {
        MedicalRecord record = findVisibleRecord(appointmentId, currentUserId);
        if (!record.getDoctorId().equals(currentUserId)) {
            throw new ForbiddenException("Only the doctor of this visit can change its medical record");
        }
        MedicalRecordDocument document = findDocument(record, documentId);
        documentRepository.delete(document);
        // Last, so a storage failure rolls the delete back and the document stays whole.
        documentRepository.flush();
        storageService.delete(document.getDocumentUrl());
    }

    /**
     * The record knows the visit's doctor and patient, so they read it without a call to sh-appointment-service.
     * Anyone else asks it, which lets the patient's guardians see the visit and refuses everyone else.
     */
    MedicalRecord findVisibleRecord(UUID appointmentId, UUID currentUserId) {
        MedicalRecord record = recordRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> new MedicalRecordNotFoundException(appointmentId));
        if (!record.hasParticipant(currentUserId)) {
            try {
                appointmentClient.getAppointment(appointmentId, currentUserId);
            } catch (ForbiddenException e) {
                throw new ForbiddenException("You can only access the medical records of your own visits");
            }
        }
        return record;
    }

    /**
     * The visit's record, or a new one, if the user is its doctor and the visit has started. A record only
     * exists for a visit that has started, so only a new one needs sh-appointment-service.
     */
    private MedicalRecord findWritableRecord(UUID appointmentId, UUID currentUserId, MedicalRecord existing) {
        if (existing != null) {
            if (!existing.getDoctorId().equals(currentUserId)) {
                throw new ForbiddenException("Only the doctor of this visit can change its medical record");
            }
            return existing;
        }
        AppointmentDto appointment = appointmentClient.getAppointment(appointmentId, currentUserId);
        if (!appointment.doctorId().equals(currentUserId)) {
            throw new ForbiddenException("Only the doctor of this visit can change its medical record");
        }
        if (appointment.isCancelled()) {
            throw new BadRequestException("This visit was cancelled, so it has no medical record");
        }
        if (Instant.now().isBefore(appointment.startTime())) {
            throw new BadRequestException("You can fill in the medical record once the visit has started");
        }
        MedicalRecord record = new MedicalRecord();
        record.setAppointmentId(appointment.id());
        record.setDoctorId(appointment.doctorId());
        record.setClientId(appointment.clientId());
        return record;
    }

    private MedicalRecordDocument findDocument(MedicalRecord record, UUID documentId) {
        return documentRepository.findByIdAndMedicalRecordId(documentId, record.getId())
                .orElseThrow(() -> new DocumentNotFoundException(documentId));
    }

    MedicalRecordResponse toResponse(MedicalRecord record) {
        MedicalRecordResponse response = modelMapper.map(record, MedicalRecordResponse.class);
        response.setDocuments(documentRepository.findByMedicalRecordIdOrderByCreatedAt(record.getId()).stream()
                .map(this::toResponse)
                .toList());
        return response;
    }

    private MedicalRecordDocumentResponse toResponse(MedicalRecordDocument document) {
        return modelMapper.map(document, MedicalRecordDocumentResponse.class);
    }
}
