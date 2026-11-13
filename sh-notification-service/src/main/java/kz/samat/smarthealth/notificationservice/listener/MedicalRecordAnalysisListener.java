package kz.samat.smarthealth.notificationservice.listener;

import kz.samat.smarthealth.notificationservice.config.RabbitMqConfig;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Like a controller, but for RabbitMQ: turns each medical record analysis from sh-medical-record-analyzer into a
 * notification for the visit's patient. If storing it fails, such as while the database is down, the listener
 * retries with exponential backoff and then moves the message to the dead-letter queue (see RabbitMqConfig).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MedicalRecordAnalysisListener {

    private final NotificationService notificationService;

    @RabbitListener(queues = RabbitMqConfig.MEDICAL_RECORD_ANALYZED_QUEUE)
    public void onMedicalRecordAnalyzed(MedicalRecordAnalyzedMessage message) {
        if (!message.isComplete()) {
            // Retrying cannot fix it, but the dead-letter queue keeps it to look at.
            throw new AmqpRejectAndDontRequeueException("Incomplete medical record analysis: " + message);
        }
        log.info("Received the analysis of medical record {} of appointment {}", message.medicalRecordId(),
                message.appointmentId());
        NotificationResponse notification = notificationService.notifyMedicalRecordAnalyzed(message);
        log.info("Told user {} about the analysis of medical record {} in notification {}", message.clientId(),
                message.medicalRecordId(), notification.getId());
    }
}
