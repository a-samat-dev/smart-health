package kz.samat.smarthealth.medicalrecordservice.model.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A document a user uploaded, such as a test result, optionally attached to one of their visits. */
@Entity
@Table(name = "documents")
@Getter
@Setter
@NoArgsConstructor
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Who uploaded it, the only one who analyzes or deletes it. */
    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    /** The visit it is attached to, whose people can read it too; null for a document of its own. */
    @Column(updatable = false)
    private UUID appointmentId;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentAnalysisStatus analysisStatus = DocumentAnalysisStatus.NOT_ANALYZED;

    /** The latest completed analysis, as JSON from sh-document-analyzer. */
    @JdbcTypeCode(SqlTypes.JSON)
    private String metadata;

    private Instant analysisRequestedAt;

    private Instant analyzedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "document_id", nullable = false, updatable = false)
    @OrderBy("pageNumber")
    private List<DocumentPage> pages = new ArrayList<>();
}
