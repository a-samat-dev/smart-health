package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.time.Duration;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.exception.DeviceNotFoundException;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Delivers each due push under a row lock; failures stay in the database for a later attempt. */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationDeliveryService {

    private final NotificationRepository notificationRepository;
    private final PushNotificationService pushNotificationService;

    @Transactional
    public void deliver(UUID id, Instant now) {
        Notification notification = notificationRepository.findForUpdate(id).orElse(null);
        if (notification == null || notification.getSentAt() != null || notification.getCancelledAt() != null
                || notification.getScheduledAt() == null || notification.getScheduledAt().isAfter(now)
                || notification.getNextAttemptAt().isAfter(now)) return;
        try {
            pushNotificationService.sendNotification(notification);
            notification.setSentAt(now);
        } catch (DeviceNotFoundException ex) {
            // There is no phone to send to. The due notification remains visible in the app.
            notification.setSentAt(now);
        } catch (RuntimeException ex) {
            notification.setAttempts(notification.getAttempts() + 1);
            long delayMinutes = 1L << Math.min(notification.getAttempts() - 1, 6);
            notification.setNextAttemptAt(now.plus(Duration.ofMinutes(Math.min(delayMinutes, 60))));
            log.warn("Could not send notification {}; will retry at {}: {}", id,
                    notification.getNextAttemptAt(), ex.toString());
        }
    }
}
