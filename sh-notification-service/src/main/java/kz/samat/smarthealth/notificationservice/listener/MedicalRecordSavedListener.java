package kz.samat.smarthealth.notificationservice.listener;

import kz.samat.smarthealth.notificationservice.config.RabbitMqConfig;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordSavedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Like a controller, but for RabbitMQ: tells the patient each time the doctor saves their medical record, offering
 * to analyze it. If storing the notification fails, such as while the database is down, the listener retries with
 * exponential backoff and then moves the message to the dead-letter queue (see RabbitMqConfig).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MedicalRecordSavedListener {

    private final NotificationService notificationService;

    @RabbitListener(queues = RabbitMqConfig.MEDICAL_RECORD_SAVED_QUEUE)
    public void onMedicalRecordSaved(MedicalRecordSavedMessage message) {
        if (!message.isComplete()) {
            // Retrying cannot fix it, but the dead-letter queue keeps it to look at.
            throw new AmqpRejectAndDontRequeueException("Incomplete medical record: " + message);
        }
        log.info("Received saved medical record {} of appointment {}", message.id(), message.appointmentId());
        NotificationResponse notification = notificationService.notifyMedicalRecordSaved(message);
        log.info("Asked user {} whether to analyze medical record {} in notification {}", message.clientId(),
                message.id(), notification.getId());
    }
}
