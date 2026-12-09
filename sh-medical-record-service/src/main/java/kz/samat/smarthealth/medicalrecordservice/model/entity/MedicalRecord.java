package kz.samat.smarthealth.medicalrecordservice.model.entity;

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
import org.hibernate.annotations.UpdateTimestamp;

/** What happened at one visit: the doctor's recommendation, and the documents in medical_record_documents. */
@Entity
@Table(name = "medical_records")
@Getter
@Setter
@NoArgsConstructor
public class MedicalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The visit, in sh-appointment-service. A visit has at most one record. */
    @Column(nullable = false, updatable = false)
    private UUID appointmentId;

    /** The visit's doctor, the only one who writes the record. */
    @Column(nullable = false, updatable = false)
    private UUID doctorId;

    /** The visit's patient, whose medical history the record is part of. */
    @Column(nullable = false, updatable = false)
    private UUID clientId;

    private String recommendation;

    @Column(length = 4000)
    private String aiRecommendation;

    /** Advice for the patient after the visit, from sh-dummy-appointment-recommender; set once. */
    @Column(length = 4000)
    private String visitRecommendation;

    private Instant visitRecommendedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Whether the user is the visit's doctor or patient. */
    public boolean hasParticipant(UUID userId) {
        return doctorId.equals(userId) || clientId.equals(userId);
    }
}
