package kz.samat.smarthealth.medicalrecordservice.model.entity;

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

/** One file of a document: a PDF, which may itself have several pages, or a photo or scan of one page. */
@Entity
@Table(name = "document_pages")
@Getter
@Setter
@NoArgsConstructor
public class DocumentPage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** 1 for the first page, in the order the user uploaded them. */
    @Column(nullable = false, updatable = false)
    private Integer pageNumber;

    /** Where the file is in RustFS. */
    @Column(nullable = false, updatable = false)
    private String storageKey;

    @Column(nullable = false, updatable = false)
    private String fileName;

    @Column(nullable = false, updatable = false)
    private String contentType;

    @Column(nullable = false, updatable = false)
    private Long fileSize;
}
