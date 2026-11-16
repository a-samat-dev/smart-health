package kz.samat.smarthealth.notificationservice.model.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "medical_record_notification_states")
@Getter
@Setter
@NoArgsConstructor
public class MedicalRecordNotificationState {

    @Id
    private UUID medicalRecordId;

    private Instant recordUpdatedAt;

    private Instant analysisRequestedAt;
}
