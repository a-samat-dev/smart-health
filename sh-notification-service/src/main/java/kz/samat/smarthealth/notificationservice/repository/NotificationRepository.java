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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> findForUpdate(UUID id);
}
