package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.exception.BadRequestException;
import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.model.dto.ReminderRequest;
import kz.samat.smarthealth.notificationservice.model.dto.ReminderScope;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReminderServiceTest {

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final ReminderService service = new ReminderService(repository, mock(AppointmentClient.class), new ModelMapper());
    private final UUID userId = UUID.randomUUID();
    private final UUID seriesId = UUID.randomUUID();
    private final Notification first = reminder(Instant.parse("2032-01-01T10:00:00Z"));
    private final Notification second = reminder(Instant.parse("2032-01-02T10:00:00Z"));

    private Notification reminder(Instant when) {
        Notification notification = new Notification();
        notification.setId(UUID.randomUUID());
        notification.setUserId(userId);
        notification.setSeriesId(seriesId);
        notification.setType("PATIENT_REMINDER");
        notification.setTitle("Walk");
        notification.setMessage("Evening walk");
        notification.setScheduledAt(when);
        notification.setNextAttemptAt(when);
        return notification;
    }

    @BeforeEach
    void storedSeries() {
        var reference = mock(NotificationRepository.ReminderReference.class);
        when(reference.getUserId()).thenReturn(userId);
        when(reference.getSeriesId()).thenReturn(seriesId);
        when(repository.findReminderReference(first.getId())).thenReturn(Optional.of(reference));
        when(repository.findForUpdate(first.getId())).thenReturn(Optional.of(first));
        when(repository.findSeriesForUpdate(userId, seriesId)).thenReturn(List.of(first, second));
    }

    private ReminderRequest changes() {
        ReminderRequest request = new ReminderRequest();
        request.setTitle("Updated walk");
        request.setMessage("Walk outside");
        request.setScheduledAt(Instant.parse("2032-01-01T12:00:00Z"));
        return request;
    }

    @Test
    void oneOccurrenceDetachesFromTheSeriesWithoutChangingItsSiblings() {
        service.update(first.getId(), userId, ReminderScope.ONE, changes());
        assertThat(first.getTitle()).isEqualTo("Updated walk");
        assertThat(first.getSeriesId()).isNull();
        assertThat(second.getTitle()).isEqualTo("Walk");
        assertThat(second.getScheduledAt()).isEqualTo(Instant.parse("2032-01-02T10:00:00Z"));
    }

    @Test
    void aSeriesChangePreservesDatesAndUpdatesAllRemainingTimesAndText() {
        service.update(first.getId(), userId, ReminderScope.SERIES, changes());
        assertThat(second.getTitle()).isEqualTo("Updated walk");
        assertThat(second.getScheduledAt()).isEqualTo(Instant.parse("2032-01-02T12:00:00Z"));
        assertThat(first.getSeriesId()).isEqualTo(seriesId);
    }

    @Test
    void seriesChangesRequireAnExplicitChoiceAndOwnership() {
        assertThatThrownBy(() -> service.update(first.getId(), userId, null, changes())).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.delete(first.getId(), UUID.randomUUID(), ReminderScope.SERIES))
                .isInstanceOf(ForbiddenException.class);
        assertThat(first.getTitle()).isEqualTo("Walk");
    }

    @Test
    void deletionCancelsDeliveryAndLeavesDeliveredHistoryAlone() {
        second.setSentAt(Instant.now());
        service.delete(first.getId(), userId, ReminderScope.SERIES);
        assertThat(first.getCancelledAt()).isNotNull();
        assertThat(second.getCancelledAt()).isNull();
    }

    @Test
    void onlyPatientRolesManageReminders() {
        ReminderService.requirePatient("PATIENT,CLINIC_ADMIN");
        assertThatThrownBy(() -> ReminderService.requirePatient("DOCTOR,CLINIC_ADMIN")).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> ReminderService.requirePatient("ADMIN")).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> ReminderService.requirePatient(null)).isInstanceOf(ForbiddenException.class);
    }
}
