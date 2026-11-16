package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryService deliveryService;

    @Scheduled(cron = "${push.delivery-cron:0 * * * * *}")
    public void sendDueNotifications() {
        Instant now = Instant.now();
        for (UUID id : notificationRepository.findDue(now, PageRequest.of(0, 100))) {
            try {
                deliveryService.deliver(id, now);
            } catch (RuntimeException ex) {
                log.error("Could not process notification {}: {}", id, ex.toString());
            }
        }
    }
}
