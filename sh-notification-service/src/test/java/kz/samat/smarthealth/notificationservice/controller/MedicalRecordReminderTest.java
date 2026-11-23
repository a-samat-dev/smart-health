package kz.samat.smarthealth.notificationservice.controller;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordSavedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.UserDto;
import kz.samat.smarthealth.notificationservice.model.entity.DeviceToken;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.DeviceTokenRepository;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import kz.samat.smarthealth.notificationservice.service.NotificationScheduler;
import kz.samat.smarthealth.notificationservice.service.NotificationService;
import kz.samat.smarthealth.notificationservice.service.PushSender;
import kz.samat.smarthealth.notificationservice.service.UserClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
class MedicalRecordReminderTest {

    @Autowired private NotificationService service;
    @Autowired private NotificationRepository notifications;
    @Autowired private DeviceTokenRepository devices;
    @Autowired private NotificationScheduler scheduler;
    @MockitoBean private PushSender sender;
    @MockitoBean private UserClient userClient;

    @BeforeEach
    void patientReadsEnglish() {
        when(userClient.getLocale(any())).thenReturn(Locale.ENGLISH);
    }

    private final UUID recordId = UUID.randomUUID();
    private final UUID appointmentId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final Instant updatedAt = Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.MICROS);

    private MedicalRecordSavedMessage saved(Instant version) {
        return new MedicalRecordSavedMessage(recordId, appointmentId, UUID.randomUUID(), userId, "Walk every evening", version);
    }

    private MedicalRecordAnalyzedMessage analyzed(Instant version) {
        return new MedicalRecordAnalyzedMessage(UUID.randomUUID(), recordId, appointmentId, UUID.randomUUID(), userId,
                version, updatedAt.plusSeconds(1), "Follow the doctor's evening walk instruction.",
                List.of(new MedicalRecordAnalyzedMessage.Reminder(Instant.now().plusSeconds(3600), "Time for your evening walk.")),
                Instant.now(), "Asia/Almaty");
    }

    @Test
    void sendsTheConsentPushWithYesAndNoOnce() {
        DeviceToken device = new DeviceToken();
        device.setToken("phone-" + userId);
        device.setUserId(userId);
        device.setPlatform(DeviceToken.ANDROID);
        devices.saveAndFlush(device);
        when(sender.send(anyString(), anyMap())).thenReturn(true);

        service.notifyMedicalRecordSaved(saved(updatedAt));
        service.notifyMedicalRecordSaved(saved(updatedAt));
        assertThat(notifications.findByUserId(userId, Pageable.unpaged()).getContent()).hasSize(1);

        scheduler.sendDueNotifications();
        scheduler.sendDueNotifications();
        verify(sender, times(1)).send(eq(device.getToken()), argThat(data ->
                data.get("body").equals("You got recommendations from a doctor, do you want us to analyze it?")
                        && data.get("actions").contains("/medical-record-service/api/v1/appointments/" + appointmentId
                        + "/medical-record/analysis") && data.get("actions").contains("\"label\":\"No\"")));
    }

    @Test
    void givesTheDependentsGuardiansACopyInTheirLanguage() {
        UUID guardianId = UUID.randomUUID();
        when(userClient.getGuardians(userId)).thenReturn(List.of(new UserDto(guardianId, "Asel", "Omarova", "RU")));
        when(userClient.getUser(userId)).thenReturn(Optional.of(new UserDto(userId, "Dana", "Omarova", "EN")));

        service.notifyMedicalRecordSaved(saved(updatedAt));
        service.notifyMedicalRecordAnalyzed(analyzed(updatedAt));

        var copies = notifications.findAll().stream().filter(n -> guardianId.equals(n.getUserId())).toList();
        assertThat(copies).extracting(Notification::getType).containsExactlyInAnyOrder(
                "DEPENDENT_MEDICAL_RECORD_SAVED", "DEPENDENT_MEDICAL_RECORD_ANALYZED", "DEPENDENT_MEDICAL_RECORD_REMINDER");
        assertThat(copies).allSatisfy(n -> assertThat(n.getLink()).isEqualTo("/visits/" + appointmentId));
        Notification savedCopy = copies.stream().filter(n -> n.getType().equals("DEPENDENT_MEDICAL_RECORD_SAVED")).findFirst().orElseThrow();
        assertThat(savedCopy.getTitle()).isEqualTo("Dana Omarova: Врач обновил вашу медицинскую запись");
        assertThat(savedCopy.getMessage()).isEqualTo("Dana Omarova получил(а) рекомендации врача.");
        // The saved notification is cancelled with the record's other unsent ones once the analysis arrives.
        Notification reminderCopy = copies.stream().filter(n -> n.getType().equals("DEPENDENT_MEDICAL_RECORD_REMINDER")).findFirst().orElseThrow();
        assertThat(reminderCopy.getMessage()).isEqualTo("Time for your evening walk.");
        assertThat(reminderCopy.getTimeZone()).isEqualTo("Asia/Almaty");
    }

    @Test
    void storesRemindersButHidesThemUntilDueAndDeduplicatesTheAnalysis() {
        service.notifyMedicalRecordSaved(saved(updatedAt));
        var result = analyzed(updatedAt);
        service.notifyMedicalRecordAnalyzed(result);
        service.notifyMedicalRecordAnalyzed(result);

        var visible = notifications.findByUserId(userId, Pageable.unpaged()).getContent();
        assertThat(visible).hasSize(1);
        assertThat(visible.getFirst().getType()).isEqualTo("MEDICAL_RECORD_ANALYZED");
        assertThat(notifications.countByUserIdAndReadAtIsNull(userId)).isEqualTo(1);
        assertThat(notifications.findAll().stream().filter(n -> userId.equals(n.getUserId()))
                .filter(n -> "MEDICAL_RECORD_REMINDER".equals(n.getType())).count()).isEqualTo(1);
    }

    @Test
    void updatingTheDoctorRecommendationCancelsRemindersAndIgnoresOldResults() {
        service.notifyMedicalRecordSaved(saved(updatedAt));
        var old = analyzed(updatedAt);
        service.notifyMedicalRecordAnalyzed(old);
        service.notifyMedicalRecordSaved(saved(updatedAt.plusSeconds(10)));
        service.notifyMedicalRecordAnalyzed(old);

        assertThat(notifications.findAll().stream().filter(n -> userId.equals(n.getUserId()))
                .filter(n -> "MEDICAL_RECORD_REMINDER".equals(n.getType())))
                .allSatisfy(n -> assertThat(n.getCancelledAt()).isNotNull());
        assertThat(notifications.findByUserId(userId, Pageable.unpaged()).getContent()).hasSize(1);
    }

    @Test
    void identicalAiReminderTextCreatesAManageableSeriesWithThePatientTimeZone() {
        var result = analyzed(updatedAt);
        var second = new MedicalRecordAnalyzedMessage.Reminder(Instant.now().plusSeconds(7200), result.notifications().getFirst().text());
        service.notifyMedicalRecordAnalyzed(new MedicalRecordAnalyzedMessage(result.requestId(), recordId,
                appointmentId, result.doctorId(), userId, updatedAt, result.requestedAt(), "Walk as advised.",
                List.of(result.notifications().getFirst(), second), Instant.now(), "Asia/Almaty"));
        var reminders = notifications.findAll().stream().filter(n -> userId.equals(n.getUserId()))
                .filter(n -> "MEDICAL_RECORD_REMINDER".equals(n.getType())).toList();
        assertThat(reminders).hasSize(2);
        assertThat(reminders.getFirst().getSeriesId()).isNotNull();
        assertThat(reminders.get(1).getSeriesId()).isEqualTo(reminders.getFirst().getSeriesId());
        assertThat(reminders).allSatisfy(n -> {
            assertThat(n.getTimeZone()).isEqualTo("Asia/Almaty");
            assertThat(n.getAppointmentId()).isEqualTo(appointmentId);
        });
    }

    @Test
    void noActionableInstructionsCreateNoReminders() {
        var result = analyzed(updatedAt);
        service.notifyMedicalRecordAnalyzed(new MedicalRecordAnalyzedMessage(result.requestId(), recordId,
                appointmentId, result.doctorId(), userId, updatedAt, result.requestedAt(), "Rest.", List.of(), Instant.now(), "Asia/Almaty"));
        assertThat(notifications.findAll().stream().filter(n -> userId.equals(n.getUserId())))
                .noneSatisfy(n -> assertThat(n.getType()).isEqualTo("MEDICAL_RECORD_REMINDER"));
    }
}
