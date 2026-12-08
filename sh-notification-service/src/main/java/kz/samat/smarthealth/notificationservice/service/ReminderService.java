package kz.samat.smarthealth.notificationservice.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.exception.BadRequestException;
import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.exception.NotificationNotFoundException;
import kz.samat.smarthealth.notificationservice.exception.ReminderConflictException;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationPageResponse;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.model.dto.ReminderRequest;
import kz.samat.smarthealth.notificationservice.model.dto.ReminderScope;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import kz.samat.smarthealth.notificationservice.util.ReminderSchedule;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReminderService {

    private final NotificationRepository repository;
    private final AppointmentClient appointmentClient;
    private final ModelMapper modelMapper;

    /** Reminders follow a patient's treatment; doctors and administrators are not patients. */
    public static void requirePatient(String roles) {
        List<String> names = Arrays.stream((roles == null ? "" : roles).split(",")).map(String::strip).toList();
        if (names.contains("ADMIN") || !names.contains("PATIENT")) {
            throw new ForbiddenException("Only patients can manage reminders");
        }
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse list(UUID userId, UUID appointmentId, boolean grouped, int page, int size) {
        Sort sort = Sort.by("scheduledAt", "id");
        if (grouped) sort = Sort.by("appointmentId").and(sort);
        var found = repository.findReminders(userId, appointmentId, PageRequest.of(page, size, sort));
        return new NotificationPageResponse(found.map(this::response).getContent(), page, size,
                found.getTotalElements(), found.getTotalPages(), repository.countByUserIdAndReadAtIsNull(userId));
    }

    @Transactional
    public List<NotificationResponse> create(UUID userId, ReminderRequest request) {
        var zone = ReminderSchedule.zone(request.getTimeZone());
        Instant now = Instant.now();
        requireFuture(request.getScheduledAt(), now);
        if (request.getAppointmentId() != null) {
            var appointment = appointmentClient.getAppointment(request.getAppointmentId(), userId);
            if (!appointment.clientId().equals(userId)) throw new ForbiddenException("Choose an appointment you booked as a patient");
        }
        var times = ReminderSchedule.occurrences(request.getScheduledAt(), zone, request.getRepeatUntil(), request.getRepeatEveryDays());
        UUID seriesId = times.size() > 1 ? UUID.randomUUID() : null;
        List<Notification> reminders = times.stream().map(time -> {
            Notification notification = modelMapper.map(request, Notification.class);
            notification.setUserId(userId);
            notification.setType("PATIENT_REMINDER");
            notification.setTitle(request.getTitle().strip());
            notification.setMessage(request.getMessage().strip());
            notification.setSeriesId(seriesId);
            notification.setScheduledAt(time);
            notification.setNextAttemptAt(time);
            notification.setLink(request.getAppointmentId() == null ? null : "/visits/" + request.getAppointmentId());
            return notification;
        }).toList();
        return repository.saveAllAndFlush(reminders).stream().map(this::response).toList();
    }

    @Transactional
    public List<NotificationResponse> update(UUID id, UUID userId, ReminderScope scope, ReminderRequest request) {
        var notifications = lockTargets(id, userId, scope);
        Notification selected = notifications.stream().filter(n -> n.getId().equals(id)).findFirst().orElseThrow();
        if (request.getRepeatUntil() != null) throw new BadRequestException("Edit the existing occurrences; create a new series to change its range");
        if (!Objects.equals(request.getAppointmentId(), selected.getAppointmentId())) {
            throw new BadRequestException("An existing reminder stays linked to its appointment");
        }
        var zone = ReminderSchedule.zone(request.getTimeZone());
        var selectedLocal = selected.getScheduledAt().atZone(ReminderSchedule.zone(selected.getTimeZone()));
        var newLocal = request.getScheduledAt().atZone(zone);
        long days = ChronoUnit.DAYS.between(selectedLocal.toLocalDate(), newLocal.toLocalDate());
        Instant now = Instant.now();
        // Validate every target before changing any, so a series update is atomic.
        var times = notifications.stream().map(n -> scope == ReminderScope.SERIES
                ? n.getScheduledAt().atZone(ReminderSchedule.zone(n.getTimeZone())).toLocalDate().plusDays(days)
                        .atTime(newLocal.toLocalTime()).atZone(zone).toInstant()
                : request.getScheduledAt()).toList();
        times.forEach(time -> requireFuture(time, now));
        for (int i = 0; i < notifications.size(); i++) {
            Notification notification = notifications.get(i);
            notification.setTitle(request.getTitle().strip());
            notification.setMessage(request.getMessage().strip());
            notification.setScheduledAt(times.get(i));
            notification.setNextAttemptAt(times.get(i));
            notification.setTimeZone(zone.getId());
            notification.setAttempts(0);
            notification.setReadAt(null);
            // This occurrence now has its own settings and no longer belongs to later whole-series edits.
            if (scope != ReminderScope.SERIES) notification.setSeriesId(null);
        }
        repository.flush();
        return notifications.stream().map(this::response).toList();
    }

    @Transactional
    public void delete(UUID id, UUID userId, ReminderScope scope) {
        Instant now = Instant.now();
        lockTargets(id, userId, scope).forEach(notification -> notification.setCancelledAt(now));
    }

    private List<Notification> lockTargets(UUID id, UUID userId, ReminderScope scope) {
        var found = repository.findReminderReference(id).orElseThrow(() -> new NotificationNotFoundException(id));
        if (!found.getUserId().equals(userId)) throw new ForbiddenException("You can only change your own notifications");
        if (found.getSeriesId() != null && scope == null) throw new BadRequestException("Choose ONE occurrence or the remaining SERIES");
        List<Notification> targets = scope == ReminderScope.SERIES && found.getSeriesId() != null
                ? repository.findSeriesForUpdate(userId, found.getSeriesId()).stream().filter(n -> n.getSentAt() == null).toList()
                : repository.findForUpdate(id).map(List::of).orElseThrow(() -> new NotificationNotFoundException(id));
        Notification selected = targets.stream().filter(n -> n.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ReminderConflictException("This notification has already been delivered or deleted"));
        for (Notification notification : targets) {
            if (!notification.getUserId().equals(userId) || !isReminder(notification)
                    || notification.getCancelledAt() != null || notification.getSentAt() != null) {
                throw new ReminderConflictException("Only pending reminders can be changed");
            }
        }
        // A concurrent one-occurrence edit may have detached it before the series lock was acquired.
        if (scope == ReminderScope.SERIES && !Objects.equals(found.getSeriesId(), selected.getSeriesId())) {
            throw new ReminderConflictException("This series changed; refresh and try again");
        }
        return targets;
    }

    private boolean isReminder(Notification notification) {
        return "PATIENT_REMINDER".equals(notification.getType()) || "MEDICAL_RECORD_REMINDER".equals(notification.getType());
    }

    private void requireFuture(Instant when, Instant now) {
        if (when == null || !when.isAfter(now)) throw new BadRequestException("Every reminder must be scheduled in the future");
    }

    private NotificationResponse response(Notification notification) {
        NotificationResponse response = modelMapper.map(notification, NotificationResponse.class);
        response.setRead(notification.getReadAt() != null);
        return response;
    }
}
