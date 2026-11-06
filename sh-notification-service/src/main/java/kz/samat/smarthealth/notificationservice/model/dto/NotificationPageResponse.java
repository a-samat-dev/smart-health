package kz.samat.smarthealth.notificationservice.model.dto;

import java.util.List;

/** One page of a user's notifications, newest first, with how many of all of them are unread. */
public record NotificationPageResponse(List<NotificationResponse> items, int page, int size, long totalItems,
                                       int totalPages, long unreadCount) {
}
