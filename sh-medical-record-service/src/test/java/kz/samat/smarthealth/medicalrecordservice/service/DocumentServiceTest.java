package kz.samat.smarthealth.medicalrecordservice.service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.DocumentAnalyzerStub;
import kz.samat.smarthealth.medicalrecordservice.exception.ConflictException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentAnalysisRequestedEvent;
import kz.samat.smarthealth.medicalrecordservice.model.entity.Document;
import kz.samat.smarthealth.medicalrecordservice.model.entity.DocumentAnalysisStatus;
import kz.samat.smarthealth.medicalrecordservice.repository.DocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentServiceTest {

    private final UUID ownerId = UUID.randomUUID();
    private final DocumentRepository repository = mock(DocumentRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final DocumentService service = new DocumentService(repository, mock(AppointmentClient.class),
            mock(DocumentStorageService.class), new ModelMapper(), JsonMapper.builder().build(), eventPublisher);
    private Document document;

    @BeforeEach
    void setUp() {
        document = new Document();
        document.setId(UUID.randomUUID());
        document.setOwnerId(ownerId);
        document.setTitle("Blood test");
        when(repository.findByIdForUpdate(document.getId())).thenReturn(Optional.of(document));
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void analyzing(Instant requestedAt) {
        document.setAnalysisStatus(DocumentAnalysisStatus.ANALYZING);
        document.setAnalysisRequestedAt(requestedAt);
    }

    @Test
    void requestingAnAnalysisPublishesItForTheWorker() {
        service.requestAnalysis(document.getId(), ownerId);

        assertThat(document.getAnalysisStatus()).isEqualTo(DocumentAnalysisStatus.ANALYZING);
        verify(eventPublisher).publishEvent(new DocumentAnalysisRequestedEvent(document.getId(),
                document.getAnalysisRequestedAt()));
    }

    @Test
    void refusesASecondRequestWhileOneIsRunning() {
        analyzing(Instant.now().minus(Duration.ofMinutes(1)));

        assertThatThrownBy(() -> service.requestAnalysis(document.getId(), ownerId))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void allowsANewRequestWhenTheRunningOneWasLost() {
        analyzing(Instant.now().minus(Duration.ofMinutes(11)));

        service.requestAnalysis(document.getId(), ownerId);

        assertThat(document.getAnalysisRequestedAt()).isAfter(Instant.now().minus(Duration.ofMinutes(1)));
    }

    @Test
    void storesTheResultOfTheCurrentRequestAsMetadata() {
        Instant requestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        analyzing(requestedAt);

        service.completeAnalysis(document.getId(), requestedAt, DocumentAnalyzerStub.ANALYSIS);

        assertThat(document.getAnalysisStatus()).isEqualTo(DocumentAnalysisStatus.COMPLETED);
        assertThat(document.getMetadata()).isEqualTo(DocumentAnalyzerStub.ANALYSIS);
        assertThat(document.getAnalyzedAt()).isNotNull();
    }

    @Test
    void ignoresTheResultOfAnOlderRequest() {
        Instant requestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        analyzing(requestedAt);

        service.completeAnalysis(document.getId(), requestedAt.minusSeconds(60), DocumentAnalyzerStub.ANALYSIS);
        service.failAnalysis(document.getId(), requestedAt.minusSeconds(60));

        assertThat(document.getAnalysisStatus()).isEqualTo(DocumentAnalysisStatus.ANALYZING);
        assertThat(document.getMetadata()).isNull();
    }
}
