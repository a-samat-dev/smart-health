package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.exception.NotificationNotFoundException;
import kz.samat.smarthealth.notificationservice.model.dto.CreateNotificationRequest;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordAnalyzedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.MedicalRecordSavedMessage;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationPageResponse;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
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

    /** For other services: stores a notification for the user. */
    @Transactional
    public NotificationResponse createNotification(CreateNotificationRequest request) {
        Notification notification = modelMapper.map(request, Notification.class);
        return toResponse(notificationRepository.saveAndFlush(notification));
    }

    /** Tells the visit's patient that the doctor saved their medical record, and offers to analyze it. */
    @Transactional
    public NotificationResponse notifyMedicalRecordSaved(MedicalRecordSavedMessage record) {
        CreateNotificationRequest request = new CreateNotificationRequest();
        request.setUserId(record.clientId());
        request.setType(MEDICAL_RECORD_SAVED);
        request.setTitle("Your doctor has updated your medical record");
        request.setMessage("Would you like your medical record analyzed?");
        request.setLink("/visits/" + record.appointmentId());
        return createNotification(request);
    }

    /** Tells the visit's patient what the analysis of their medical record found, linking to the visit. */
    @Transactional
    public NotificationResponse notifyMedicalRecordAnalyzed(MedicalRecordAnalyzedMessage analysis) {
        CreateNotificationRequest request = new CreateNotificationRequest();
        request.setUserId(analysis.clientId());
        request.setType(MEDICAL_RECORD_ANALYZED);
        request.setTitle("Your medical record has been analyzed");
        String summary = analysis.summary().strip();
        request.setMessage(summary.length() <= MAX_MESSAGE_LENGTH
                ? summary
                : summary.substring(0, MAX_MESSAGE_LENGTH - 1) + "…");
        request.setLink("/visits/" + analysis.appointmentId());
        return createNotification(request);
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
