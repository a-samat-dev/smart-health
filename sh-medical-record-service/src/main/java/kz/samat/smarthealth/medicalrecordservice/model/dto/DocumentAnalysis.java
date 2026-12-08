package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.util.List;

/**
 * What sh-document-analyzer read in a document. It explains the document; it does not diagnose.
 *
 * @param documentType such as "Blood test" or "Discharge summary", in the document's language
 * @param title        the document's own heading, or a short one the analyzer made up
 * @param documentDate when the document was issued, as YYYY-MM-DD, or null if it does not say
 * @param language     the document's language, as an ISO 639-1 code such as "ru"
 * @param summary      what the document says, in plain words
 * @param findings     the measured values and other results it lists, in its order
 */
public record DocumentAnalysis(String documentType, String title, String documentDate, String language,
                               String summary, List<Finding> findings) {

    /**
     * @param flag LOW, NORMAL, HIGH or ABNORMAL as the document marks or its reference range shows, or null
     */
    public record Finding(String name, String value, String unit, String referenceRange, String flag) {
    }
}
