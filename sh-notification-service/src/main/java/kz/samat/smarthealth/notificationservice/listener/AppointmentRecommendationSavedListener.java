package kz.samat.smarthealth.notificationservice.listener;

import kz.samat.smarthealth.notificationservice.config.RabbitMqConfig;
import kz.samat.smarthealth.notificationservice.model.dto.AppointmentRecommendationSavedMessage;
import kz.samat.smarthealth.notificationservice.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Tells the patient, and their guardians, when a recommendation is written onto their appointment. If storing the
 * notification fails, such as while the database is down, the listener retries with exponential backoff and then
 * moves the message to the dead-letter queue (see RabbitMqConfig).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentRecommendationSavedListener {

    private final NotificationService notificationService;

    @RabbitListener(queues = RabbitMqConfig.APPOINTMENT_RECOMMENDATION_SAVED_QUEUE)
    public void onRecommendationSaved(AppointmentRecommendationSavedMessage message) {
        if (!message.isComplete()) {
            // Retrying cannot fix it, but the dead-letter queue keeps it to look at.
            throw new AmqpRejectAndDontRequeueException("Incomplete appointment recommendation: " + message);
        }
        log.info("Received recommendation for appointment {}", message.id());
        notificationService.notifyAppointmentRecommendation(message);
    }
}
