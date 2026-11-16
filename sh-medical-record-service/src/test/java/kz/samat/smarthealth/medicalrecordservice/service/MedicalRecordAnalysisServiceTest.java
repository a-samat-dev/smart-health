package kz.samat.smarthealth.medicalrecordservice.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.exception.BadRequestException;
import kz.samat.smarthealth.medicalrecordservice.exception.ForbiddenException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalysisRequestedMessage;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordResponse;
import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecord;
import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecordAnalysis;
import kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordAnalysisRepository;
import kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MedicalRecordAnalysisServiceTest {

    private final MedicalRecordService records = mock(MedicalRecordService.class);
    private final MedicalRecordRepository recordRepository = mock(MedicalRecordRepository.class);
    private final MedicalRecordAnalysisRepository analyses = mock(MedicalRecordAnalysisRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ModelMapper mapper = new ModelMapper();
    private final MedicalRecordAnalysisService service = new MedicalRecordAnalysisService(records, recordRepository,
            analyses, mapper, events);
    private final MedicalRecord record = new MedicalRecord();
    private final MedicalRecordAnalysis analysis = new MedicalRecordAnalysis();

    @BeforeEach
    void storedRecord() {
        record.setId(UUID.randomUUID());
        record.setAppointmentId(UUID.randomUUID());
        record.setDoctorId(UUID.randomUUID());
        record.setClientId(UUID.randomUUID());
        record.setRecommendation("Walk every evening.");
        record.setUpdatedAt(Instant.parse("2026-11-14T10:00:00Z"));
        analysis.setMedicalRecordId(record.getId());
        analysis.request();
        analysis.setRecordUpdatedAt(record.getUpdatedAt());
        when(recordRepository.findByAppointmentIdForUpdate(record.getAppointmentId())).thenReturn(Optional.of(record));
        when(recordRepository.findByIdForUpdate(record.getId())).thenReturn(Optional.of(record));
        when(analyses.findByMedicalRecordId(record.getId())).thenReturn(Optional.of(analysis));
        when(analyses.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(records.toResponse(record)).thenReturn(mapper.map(record, MedicalRecordResponse.class));
    }

    private MedicalRecordAnalyzedMessage result() {
        return new MedicalRecordAnalyzedMessage(analysis.getRequestId(), record.getId(), record.getAppointmentId(),
                record.getDoctorId(), record.getClientId(), analysis.getRecordUpdatedAt(), analysis.getRequestedAt(),
                "Follow the prescribed evening walk instruction.", List.of(), Instant.now());
    }

    @Test
    void consentSendsTheStoredRecordAndPatientTimeZone() {
        service.requestAnalysis(record.getAppointmentId(), record.getClientId(), "Asia/Almaty");
        verify(events).publishEvent(argThat((Object event) -> event instanceof MedicalRecordAnalysisRequestedMessage sent
                && sent.medicalRecord().getRecommendation().equals("Walk every evening.")
                && sent.timeZone().equals("Asia/Almaty") && sent.requestId().equals(analysis.getRequestId())));
    }

    @Test
    void refusesMissingRecommendationsAndNonIanaTimeZones() {
        assertThatThrownBy(() -> service.requestAnalysis(record.getAppointmentId(), record.getClientId(), "+05:00"))
                .isInstanceOf(BadRequestException.class);
        record.setRecommendation(" ");
        assertThatThrownBy(() -> service.requestAnalysis(record.getAppointmentId(), record.getClientId(), "UTC"))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(events);
    }

    @Test
    void onlyThePatientCanConsent() {
        when(records.findVisibleRecord(record.getAppointmentId(), record.getDoctorId())).thenReturn(record);
        assertThatThrownBy(() -> service.requestAnalysis(record.getAppointmentId(), record.getDoctorId(), "UTC"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(events);
    }

    @Test
    void storesAiTextOnTheRecordAndIgnoresDuplicateResults() {
        var result = result();
        assertThat(service.saveResult(result)).isPresent();
        assertThat(record.getAiRecommendation()).isEqualTo(result.recommendation());
        assertThat(service.saveResult(result)).isEmpty();
        verify(recordRepository, times(1)).saveAndFlush(record);
    }

    @Test
    void oldRequestsAndChangedRecommendationsCannotOverwriteTheAiText() {
        var oldRequest = result();
        analysis.request();
        assertThat(service.saveResult(oldRequest)).isEmpty();
        var oldRecord = result();
        record.setUpdatedAt(record.getUpdatedAt().plusSeconds(1));
        assertThat(service.saveResult(oldRecord)).isEmpty();
        assertThat(record.getAiRecommendation()).isNull();
        verify(recordRepository, never()).saveAndFlush(any());
    }
}
