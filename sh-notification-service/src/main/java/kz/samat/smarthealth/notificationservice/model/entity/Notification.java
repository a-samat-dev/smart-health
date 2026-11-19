package kz.samat.smarthealth.notificationservice.model.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

/** Something another service told a user, which they read in the app. */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String type;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String message;

    @Column(updatable = false)
    private String link;

    /** When the user marked it read; null while unread. */
    private Instant readAt;

    private UUID medicalRecordId;

    private UUID appointmentId;

    private UUID seriesId;

    @Column(nullable = false, length = 100)
    private String timeZone = "UTC";

    /** Null for ordinary in-app notifications; future reminders are hidden until this time. */
    private Instant scheduledAt;

    private Instant sentAt;

    private Instant cancelledAt;

    private Instant nextAttemptAt;

    private int attempts;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
