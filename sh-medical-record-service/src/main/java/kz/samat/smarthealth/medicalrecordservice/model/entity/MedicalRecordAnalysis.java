package kz.samat.smarthealth.medicalrecordservice.model.entity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The latest analysis of a medical record, which the visit's patient asked for. A record has at most one. */
@Entity
@Table(name = "medical_record_analyses")
@Getter
@Setter
@NoArgsConstructor
public class MedicalRecordAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID medicalRecordId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AnalysisStatus status;

    private String riskLevel;

    private String summary;

    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> recommendations;

    @Column(nullable = false)
    private Instant requestedAt;

    private Instant analyzedAt;

    private UUID requestId;

    private Instant recordUpdatedAt;

    /** Starts it again, forgetting the previous result, as the record may have changed since. */
    public void request() {
        status = AnalysisStatus.REQUESTED;
        riskLevel = null;
        summary = null;
        recommendations = null;
        analyzedAt = null;
        requestedAt = Instant.now();
        requestId = UUID.randomUUID();
    }
}
