package kz.samat.smarthealth.medicalrecordservice.service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.exception.ForbiddenException;
import kz.samat.smarthealth.medicalrecordservice.exception.BadRequestException;
import kz.samat.smarthealth.medicalrecordservice.exception.MedicalRecordNotFoundException;
import kz.samat.smarthealth.medicalrecordservice.exception.MedicalRecordAnalysisNotFoundException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalysisRequestedMessage;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalysisResponse;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.medicalrecordservice.model.entity.AnalysisStatus;
import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecord;
import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecordAnalysis;
import kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordAnalysisRepository;
import kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The analysis of a visit's medical record. The visit's patient asks for it; the record is sent to
 * sh-medical-record-analyzer through RabbitMQ, and its answer comes back the same way. The doctor and the patient
 * can read it.
 */
@Service
@RequiredArgsConstructor
public class MedicalRecordAnalysisService {

    private final MedicalRecordService medicalRecordService;
    private final MedicalRecordRepository recordRepository;
    private final MedicalRecordAnalysisRepository analysisRepository;
    private final ModelMapper modelMapper;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Sends the record, as it is now, to be analyzed. Asking again, such as after the doctor changed the record,
     * analyzes it again and replaces the previous result.
     */
    @Transactional
    public MedicalRecordAnalysisResponse requestAnalysis(UUID appointmentId, UUID currentUserId, String timeZone) {
        MedicalRecord record = recordRepository.findByAppointmentIdForUpdate(appointmentId)
                .orElseThrow(() -> new MedicalRecordNotFoundException(appointmentId));
        if (!record.getClientId().equals(currentUserId)) {
            throw new ForbiddenException("Only the patient of this visit can ask for its medical record to be analyzed");
        }
        if (record.getRecommendation() == null || record.getRecommendation().isBlank()) {
            throw new BadRequestException("The doctor has not written a recommendation yet");
        }
        // Match Python's ZoneInfo: require an IANA name rather than a Java-only fixed-offset alias.
        if (!ZoneId.getAvailableZoneIds().contains(timeZone == null ? "UTC" : timeZone)) {
            throw new BadRequestException("Unknown time zone");
        }
        MedicalRecordAnalysis analysis = analysisRepository.findByMedicalRecordId(record.getId())
                .orElseGet(() -> newAnalysis(record.getId()));
        analysis.request();
        analysis.setRecordUpdatedAt(record.getUpdatedAt());
        MedicalRecordAnalysisResponse response = toResponse(analysisRepository.saveAndFlush(analysis));
        // MedicalRecordEventPublisher sends the whole record to RabbitMQ once the transaction commits.
        eventPublisher.publishEvent(new MedicalRecordAnalysisRequestedMessage(medicalRecordService.toResponse(record),
                analysis.getRequestId(), analysis.getRequestedAt(), timeZone == null ? "UTC" : timeZone));
        return response;
    }

    @Transactional(readOnly = true)
    public MedicalRecordAnalysisResponse getAnalysis(UUID appointmentId, UUID currentUserId) {
        MedicalRecord record = medicalRecordService.findVisibleRecord(appointmentId, currentUserId);
        return analysisRepository.findByMedicalRecordId(record.getId())
                .filter(analysis -> analysis.getStatus() == AnalysisStatus.COMPLETED
                        ? record.getAiRecommendation() != null
                        : record.getUpdatedAt().equals(analysis.getRecordUpdatedAt()))
                .map(this::toResponse)
                .orElseThrow(() -> new MedicalRecordAnalysisNotFoundException(appointmentId));
    }

    /** Stores the current request's result; empty for unknown records, duplicate or outdated results. */
    @Transactional
    public Optional<MedicalRecordAnalysisResponse> saveResult(MedicalRecordAnalyzedMessage result) {
        MedicalRecord record = recordRepository.findByIdForUpdate(result.medicalRecordId()).orElse(null);
        if (record == null) {
            return Optional.empty();
        }
        MedicalRecordAnalysis analysis = analysisRepository.findByMedicalRecordId(result.medicalRecordId())
                .orElse(null);
        // RabbitMQ can redeliver, and an older request can finish after the doctor changes the record.
        if (analysis == null || !result.requestId().equals(analysis.getRequestId())
                || !record.getAppointmentId().equals(result.appointmentId())
                || !record.getClientId().equals(result.clientId()) || !record.getDoctorId().equals(result.doctorId())
                || analysis.getStatus() == AnalysisStatus.COMPLETED
                || !record.getUpdatedAt().equals(result.recordUpdatedAt())) {
            return Optional.empty();
        }
        record.setAiRecommendation(result.recommendation().strip());
        recordRepository.saveAndFlush(record);
        analysis.setStatus(AnalysisStatus.COMPLETED);
        analysis.setSummary(result.recommendation().strip());
        analysis.setAnalyzedAt(result.analyzedAt() != null ? result.analyzedAt() : Instant.now());
        return Optional.of(toResponse(analysisRepository.saveAndFlush(analysis)));
    }

    private static MedicalRecordAnalysis newAnalysis(UUID medicalRecordId) {
        MedicalRecordAnalysis analysis = new MedicalRecordAnalysis();
        analysis.setMedicalRecordId(medicalRecordId);
        analysis.setRequestedAt(Instant.now());
        return analysis;
    }

    private MedicalRecordAnalysisResponse toResponse(MedicalRecordAnalysis analysis) {
        MedicalRecordAnalysisResponse response = modelMapper.map(analysis, MedicalRecordAnalysisResponse.class);
        response.setRecommendation(analysis.getSummary());
        return response;
    }
}
