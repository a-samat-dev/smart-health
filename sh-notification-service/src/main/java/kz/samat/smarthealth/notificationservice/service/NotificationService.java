package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.exception.NotificationNotFoundException;
import kz.samat.smarthealth.notificationservice.model.dto.CreateNotificationRequest;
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

    private final NotificationRepository notificationRepository;
    private final ModelMapper modelMapper;

    /** For other services: stores a notification for the user. */
    @Transactional
    public NotificationResponse createNotification(CreateNotificationRequest request) {
        Notification notification = modelMapper.map(request, Notification.class);
        return toResponse(notificationRepository.saveAndFlush(notification));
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
