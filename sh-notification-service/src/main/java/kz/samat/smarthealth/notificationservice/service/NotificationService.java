package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.exception.NotificationNotFoundException;
import kz.samat.smarthealth.notificationservice.model.dto.AppointmentRecommendationSavedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.CreateNotificationRequest;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordSavedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationPageResponse;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.model.dto.UserDto;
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

    /** A recommendation written for a visit, kept on its medical record and shown with the visit. */
    static final String APPOINTMENT_RECOMMENDATION = "APPOINTMENT_RECOMMENDATION";

    /** A guardian's copy of a dependent's notification has the dependent's type with this in front. */
    static final String DEPENDENT_PREFIX = "DEPENDENT_";

    private static final String REMINDER = "MEDICAL_RECORD_REMINDER";

    /** The lengths of the notifications.title and notifications.message columns. */
    private static final int MAX_TITLE_LENGTH = 200;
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
        Instant now = Instant.now();
        schedule(record.clientId(), record.id(), MEDICAL_RECORD_SAVED,
                text("notification.medical-record-saved.title", locale),
                text("notification.medical-record-saved.message", locale),
                record.appointmentId(), now);
        Guardians guardians = guardians(record.clientId());
        scheduleForGuardians(guardians, record.id(), MEDICAL_RECORD_SAVED, "notification.medical-record-saved.title",
                guardianLocale -> text("notification.dependent.medical-record-saved.message", guardianLocale,
                        guardians.dependentName()),
                record.appointmentId(), now, "UTC");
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
        String text = truncate(analysis.recommendation().strip(), MAX_MESSAGE_LENGTH);
        Locale locale = userClient.getLocale(analysis.clientId());
        schedule(analysis.clientId(), analysis.medicalRecordId(), MEDICAL_RECORD_ANALYZED,
                text("notification.medical-record-analyzed.title", locale), text, analysis.appointmentId(), now);
        Guardians guardians = guardians(analysis.clientId());
        scheduleForGuardians(guardians, analysis.medicalRecordId(), MEDICAL_RECORD_ANALYZED,
                "notification.medical-record-analyzed.title", guardianLocale -> text, analysis.appointmentId(), now, "UTC");
        String timeZone = analysis.timeZone() == null ? "UTC" : analysis.timeZone();
        var groups = analysis.notifications().stream().distinct().filter(reminder -> reminder.datetime().isAfter(now))
                .collect(Collectors.groupingBy(MedicalRecordAnalyzedMessage.Reminder::text));
        for (var reminders : groups.values()) {
            UUID seriesId = reminders.size() > 1 ? UUID.randomUUID() : null;
            for (var reminder : reminders) {
                Notification notification = schedule(analysis.clientId(), analysis.medicalRecordId(), REMINDER,
                        text("notification.medical-record-reminder.title", locale), reminder.text(), analysis.appointmentId(), reminder.datetime());
                notification.setSeriesId(seriesId);
                notification.setTimeZone(timeZone);
                scheduleForGuardians(guardians, analysis.medicalRecordId(), REMINDER, "notification.medical-record-reminder.title",
                        guardianLocale -> reminder.text(), analysis.appointmentId(), reminder.datetime(), timeZone);
            }
        }
    }

    /**
     * Tells the patient, and their guardians, the recommendation written onto their appointment. An appointment
     * gets a recommendation once, so a message delivered again, which the patient already has, is ignored.
     */
    @Transactional
    public void notifyAppointmentRecommendation(AppointmentRecommendationSavedMessage appointment) {
        if (notificationRepository.existsByUserIdAndAppointmentIdAndType(appointment.clientId(), appointment.id(),
                APPOINTMENT_RECOMMENDATION)) {
            return;
        }
        String text = truncate(appointment.recommendation().strip(), MAX_MESSAGE_LENGTH);
        Locale locale = userClient.getLocale(appointment.clientId());
        Instant now = Instant.now();
        schedule(appointment.clientId(), null, APPOINTMENT_RECOMMENDATION,
                text("notification.appointment-recommendation.title", locale), text, appointment.id(), now);
        scheduleForGuardians(guardians(appointment.clientId()), null, APPOINTMENT_RECOMMENDATION,
                "notification.appointment-recommendation.title", guardianLocale -> text, appointment.id(), now, "UTC");
    }

    /** The dependent's guardians, if they have any, and the dependent's name, which their copies show. */
    private record Guardians(List<UserDto> users, String dependentName) {
    }

    private Guardians guardians(UUID dependentId) {
        List<UserDto> users = userClient.getGuardians(dependentId);
        if (users.isEmpty()) {
            return new Guardians(List.of(), null);
        }
        return new Guardians(users, userClient.getUser(dependentId).map(UserDto::fullName).orElse(""));
    }

    /**
     * Gives each guardian a copy of the dependent's notification, in the guardian's language and titled with the
     * dependent's name. The copies have their own type, so the apps do not offer what only the dependent can do,
     * such as asking for an analysis, and they go with the record's other notifications when it changes.
     */
    private void scheduleForGuardians(Guardians guardians, UUID recordId, String type, String titleCode,
                                      Function<Locale, String> message, UUID appointmentId, Instant when, String timeZone) {
        for (UserDto guardian : guardians.users()) {
            Locale locale = guardian.locale();
            String title = text("notification.dependent.title", locale, guardians.dependentName(), text(titleCode, locale));
            Notification notification = schedule(guardian.id(), recordId, DEPENDENT_PREFIX + type,
                    truncate(title, MAX_TITLE_LENGTH), truncate(message.apply(locale), MAX_MESSAGE_LENGTH), appointmentId, when);
            notification.setTimeZone(timeZone);
        }
    }

    private static String truncate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength - 1) + "…";
    }

    /** A notification text in the user's language, from messages.properties or messages_ru.properties. */
    private String text(String code, Locale locale, Object... args) {
        return messageSource.getMessage(code, args, locale);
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
