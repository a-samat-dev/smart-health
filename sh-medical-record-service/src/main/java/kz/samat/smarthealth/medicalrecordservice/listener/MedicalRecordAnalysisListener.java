package kz.samat.smarthealth.medicalrecordservice.listener;

import kz.samat.smarthealth.medicalrecordservice.config.RabbitMqConfig;
import kz.samat.smarthealth.medicalrecordservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.medicalrecordservice.service.MedicalRecordAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Like a controller, but for RabbitMQ: stores each analysis that sh-medical-record-analyzer sends. If storing it
 * fails, such as while the database is down, the listener retries with exponential backoff and then moves the
 * message to the dead-letter queue (see RabbitMqConfig).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MedicalRecordAnalysisListener {

    private final MedicalRecordAnalysisService analysisService;

    @RabbitListener(queues = RabbitMqConfig.MEDICAL_RECORD_ANALYZED_QUEUE)
    public void onMedicalRecordAnalyzed(MedicalRecordAnalyzedMessage message) {
        // Retrying cannot fix these, but the dead-letter queue keeps them to look at.
        if (!message.isComplete()) {
            throw new AmqpRejectAndDontRequeueException("Incomplete medical record analysis: " + message);
        }
        log.info("Received the analysis of medical record {}", message.medicalRecordId());
        if (analysisService.saveResult(message).isEmpty()) {
            log.info("Ignored duplicate or outdated analysis of medical record {}", message.medicalRecordId());
            return;
        }
        log.info("Stored the analysis of medical record {}", message.medicalRecordId());
    }
}
