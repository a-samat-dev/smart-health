package kz.samat.smarthealth.notificationservice.repository;

import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query("select n from Notification n where n.userId = :userId and n.cancelledAt is null "
            + "and (n.scheduledAt is null or n.scheduledAt <= CURRENT_TIMESTAMP)")
    Page<Notification> findByUserId(UUID userId, Pageable pageable);

    @Query("select n from Notification n where n.userId = :userId and n.readAt is null and n.cancelledAt is null "
            + "and (n.scheduledAt is null or n.scheduledAt <= CURRENT_TIMESTAMP)")
    Page<Notification> findByUserIdAndReadAtIsNull(UUID userId, Pageable pageable);

    @Query("select count(n) from Notification n where n.userId = :userId and n.readAt is null "
            + "and n.cancelledAt is null and (n.scheduledAt is null or n.scheduledAt <= CURRENT_TIMESTAMP)")
    long countByUserIdAndReadAtIsNull(UUID userId);

    @Modifying
    @Query("update Notification n set n.readAt = :readAt where n.userId = :userId and n.readAt is null "
            + "and n.cancelledAt is null and (n.scheduledAt is null or n.scheduledAt <= :readAt)")
    int markAllRead(UUID userId, Instant readAt);

    @Modifying
    @Query("update Notification n set n.cancelledAt = :now where n.medicalRecordId = :recordId "
            + "and n.sentAt is null and n.cancelledAt is null")
    int cancelPending(UUID recordId, Instant now);

    @Query("select n.id from Notification n where n.scheduledAt <= :now and n.nextAttemptAt <= :now "
            + "and n.sentAt is null and n.cancelledAt is null order by n.scheduledAt, n.id")
    List<UUID> findDue(Instant now, Pageable pageable);

    boolean existsByUserIdAndAppointmentIdAndType(UUID userId, UUID appointmentId, String type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> findForUpdate(UUID id);

    interface ReminderReference {
        UUID getUserId();
        UUID getSeriesId();
    }

    // A projection avoids caching an unlocked Notification before delivery/edit locks are acquired.
    @Query("select n.userId as userId, n.seriesId as seriesId from Notification n where n.id = :id")
    Optional<ReminderReference> findReminderReference(UUID id);

    @Query("select n from Notification n where n.userId = :userId and n.cancelledAt is null "
            + "and n.sentAt is null and n.type in ('MEDICAL_RECORD_REMINDER', 'PATIENT_REMINDER') "
            + "and (:appointmentId is null or n.appointmentId = :appointmentId)")
    Page<Notification> findReminders(UUID userId, UUID appointmentId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.userId = :userId and n.seriesId = :seriesId "
            + "and n.cancelledAt is null order by n.id")
    List<Notification> findSeriesForUpdate(UUID userId, UUID seriesId);
}
