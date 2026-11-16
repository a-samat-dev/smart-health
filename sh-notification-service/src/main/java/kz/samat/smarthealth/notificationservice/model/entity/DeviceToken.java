package kz.samat.smarthealth.notificationservice.model.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

/** A patient's phone that push notifications are sent to, by its Firebase Cloud Messaging token. */
@Entity
@Table(name = "device_tokens")
@Getter
@Setter
@NoArgsConstructor
public class DeviceToken {

    public static final String ANDROID = "ANDROID";

    @Id
    private String token;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String platform;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
