package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.exception.DeviceNotFoundException;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class NotificationDeliveryServiceTest {

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final PushNotificationService pushes = mock(PushNotificationService.class);
    private final NotificationDeliveryService service = new NotificationDeliveryService(repository, pushes);
    private final Instant now = Instant.parse("2026-11-14T10:00:00Z");
    private final Notification notification = new Notification();

    @BeforeEach
    void dueNotification() {
        notification.setId(UUID.randomUUID());
        notification.setUserId(UUID.randomUUID());
        notification.setScheduledAt(now.minusSeconds(60));
        notification.setNextAttemptAt(now.minusSeconds(60));
        when(repository.findForUpdate(notification.getId())).thenReturn(Optional.of(notification));
    }

    @Test
    void sendsADueNotificationOnce() {
        service.deliver(notification.getId(), now);
        service.deliver(notification.getId(), now.plusSeconds(60));
        verify(pushes, times(1)).sendNotification(notification);
        assertThat(notification.getSentAt()).isEqualTo(now);
    }

    @Test
    void retriesFailuresWithExponentialBackoff() {
        doThrow(new IllegalStateException("Firebase unavailable")).when(pushes).sendNotification(notification);
        service.deliver(notification.getId(), now);
        assertThat(notification.getAttempts()).isEqualTo(1);
        assertThat(notification.getSentAt()).isNull();
        assertThat(notification.getNextAttemptAt()).isEqualTo(now.plusSeconds(60));
        service.deliver(notification.getId(), now.plusSeconds(60));
        assertThat(notification.getAttempts()).isEqualTo(2);
        assertThat(notification.getNextAttemptAt()).isEqualTo(now.plusSeconds(180));
    }

    @Test
    void doesNotSendFutureOrCancelledReminders() {
        notification.setScheduledAt(now.plus(Duration.ofHours(1)));
        service.deliver(notification.getId(), now);
        notification.setScheduledAt(now);
        notification.setCancelledAt(now);
        service.deliver(notification.getId(), now);
        verifyNoInteractions(pushes);
    }

    @Test
    void noRegisteredPhoneLeavesTheInAppNotificationWithoutEndlessRetries() {
        doThrow(new DeviceNotFoundException(notification.getUserId())).when(pushes).sendNotification(notification);
        service.deliver(notification.getId(), now);
        assertThat(notification.getSentAt()).isEqualTo(now);
        assertThat(notification.getAttempts()).isZero();
    }
}
