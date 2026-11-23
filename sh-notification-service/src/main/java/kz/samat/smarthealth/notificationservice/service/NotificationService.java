package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.exception.NotificationNotFoundException;
import kz.samat.smarthealth.notificationservice.model.dto.CreateNotificationRequest;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordSavedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationPageResponse;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import kz.samat.smarthealth.notificationservice.repository.MedicalRecordNotificationStateRepository;
import kz.samat.smarthealth.notificationservice.model.entity.MedicalRecordNotificationState;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.context.MessageSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    /** The app offers to analyze the record, which it asks sh-medical-record-service for. */
    static final String MEDICAL_RECORD_SAVED = "MEDICAL_RECORD_SAVED";

    static final String MEDICAL_RECORD_ANALYZED = "MEDICAL_RECORD_ANALYZED";

    /** The length of the notifications.message column. */
    private static final int MAX_MESSAGE_LENGTH = 1000;

    private final NotificationRepository notificationRepository;
    private final ModelMapper modelMapper;
    private final MedicalRecordNotificationStateRepository stateRepository;
    private final UserClient userClient;
    private final MessageSource messageSource;

    /** For other services: stores a notification for the user. */
    @Transactional
    public NotificationResponse createNotification(CreateNotificationRequest request) {
        Notification notification = modelMapper.map(request, Notification.class);
        return toResponse(notificationRepository.saveAndFlush(notification));
    }

    /** Persists a consent prompt and cancels unsent reminders for the previous recommendation. */
    @Transactional
    public void notifyMedicalRecordSaved(MedicalRecordSavedMessage record) {
        MedicalRecordNotificationState state = lockState(record.id());
        if (state.getRecordUpdatedAt() != null && !record.updatedAt().isAfter(state.getRecordUpdatedAt())) {
            return;
        }
        state.setRecordUpdatedAt(record.updatedAt());
        state.setAnalysisRequestedAt(null);
        notificationRepository.cancelPending(record.id(), Instant.now());
        // Clearing a recommendation cancels its reminders but offers nothing to analyze.
        if (record.recommendation() == null || record.recommendation().isBlank()) return;
        Locale locale = userClient.getLocale(record.clientId());
        schedule(record.clientId(), record.id(), MEDICAL_RECORD_SAVED,
                text("notification.medical-record-saved.title", locale),
                text("notification.medical-record-saved.message", locale),
                record.appointmentId(), Instant.now());
    }

    /** Stores the analysis notification and its future reminders, once per request. */
    @Transactional
    public void notifyMedicalRecordAnalyzed(MedicalRecordAnalyzedMessage analysis) {
        MedicalRecordNotificationState state = lockState(analysis.medicalRecordId());
        if (state.getRecordUpdatedAt() != null && analysis.recordUpdatedAt().isBefore(state.getRecordUpdatedAt())) {
            return;
        }
        if (analysis.recordUpdatedAt().equals(state.getRecordUpdatedAt())
                && state.getAnalysisRequestedAt() != null
                && !analysis.requestedAt().isAfter(state.getAnalysisRequestedAt())) {
            return;
        }
        state.setRecordUpdatedAt(analysis.recordUpdatedAt());
        state.setAnalysisRequestedAt(analysis.requestedAt());
        Instant now = Instant.now();
        notificationRepository.cancelPending(analysis.medicalRecordId(), now);
        String text = analysis.recommendation().strip();
        Locale locale = userClient.getLocale(analysis.clientId());
        schedule(analysis.clientId(), analysis.medicalRecordId(), MEDICAL_RECORD_ANALYZED,
                text("notification.medical-record-analyzed.title", locale),
                text.length() <= MAX_MESSAGE_LENGTH ? text : text.substring(0, MAX_MESSAGE_LENGTH - 1) + "…",
                analysis.appointmentId(), now);
        var groups = analysis.notifications().stream().distinct().filter(reminder -> reminder.datetime().isAfter(now))
                .collect(Collectors.groupingBy(MedicalRecordAnalyzedMessage.Reminder::text));
        for (var reminders : groups.values()) {
            UUID seriesId = reminders.size() > 1 ? UUID.randomUUID() : null;
            for (var reminder : reminders) {
                Notification notification = schedule(analysis.clientId(), analysis.medicalRecordId(), "MEDICAL_RECORD_REMINDER",
                        text("notification.medical-record-reminder.title", locale), reminder.text(), analysis.appointmentId(), reminder.datetime());
                notification.setSeriesId(seriesId);
                notification.setTimeZone(analysis.timeZone() == null ? "UTC" : analysis.timeZone());
            }
        }
    }

    /** A notification text in the user's language, from messages.properties or messages_ru.properties. */
    private String text(String code, Locale locale) {
        return messageSource.getMessage(code, null, locale);
    }

    private MedicalRecordNotificationState lockState(UUID recordId) {
        stateRepository.createIfMissing(recordId);
        return stateRepository.findForUpdate(recordId).orElseThrow();
    }

    private Notification schedule(UUID userId, UUID recordId, String type, String title, String message,
                          UUID appointmentId, Instant when) {
        CreateNotificationRequest request = new CreateNotificationRequest();
        request.setUserId(userId);
        request.setType(type);
        request.setTitle(title);
        request.setMessage(message);
        request.setLink("/visits/" + appointmentId);
        Notification notification = modelMapper.map(request, Notification.class);
        notification.setMedicalRecordId(recordId);
        notification.setAppointmentId(appointmentId);
        notification.setScheduledAt(when);
        notification.setNextAttemptAt(when);
        return notificationRepository.save(notification);
    }

    /** The user's notifications, newest first, or only the unread ones. */
    @Transactional(readOnly = true)
    public NotificationPageResponse getNotifications(UUID userId, boolean unreadOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, NEWEST_FIRST);
        Page<Notification> found = unreadOnly
                ? notificationRepository.findByUserIdAndReadAtIsNull(userId, pageable)
                : notificationRepository.findByUserId(userId, pageable);
        return new NotificationPageResponse(found.map(this::toResponse).getContent(), found.getNumber(), found.getSize(),
                found.getTotalElements(), found.getTotalPages(), notificationRepository.countByUserIdAndReadAtIsNull(userId));
    }

    /** Marks one of the user's notifications read or unread. */
    @Transactional
    public NotificationResponse markRead(UUID id, UUID userId, boolean read) {
        Notification notification = notificationRepository.findById(id).orElseThrow(() -> new NotificationNotFoundException(id));
        if (!notification.getUserId().equals(userId)) {
            throw new ForbiddenException("You can only change your own notifications");
        }
        if (read != (notification.getReadAt() != null)) {
            notification.setReadAt(read ? Instant.now() : null);
        }
        return toResponse(notification);
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notificationRepository.markAllRead(userId, Instant.now());
    }

    private NotificationResponse toResponse(Notification notification) {
        NotificationResponse response = modelMapper.map(notification, NotificationResponse.class);
        response.setRead(notification.getReadAt() != null);
        return response;
    }
}
