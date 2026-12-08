package kz.samat.smarthealth.medicalrecordservice.model.entity;

public enum DocumentAnalysisStatus {
    /** Nobody has asked for an analysis yet. */
    NOT_ANALYZED,
    /** The owner asked for it; sh-document-analyzer is working on it. */
    ANALYZING,
    COMPLETED,
    /** sh-document-analyzer could not analyze it; the owner can ask again. */
    FAILED
}
