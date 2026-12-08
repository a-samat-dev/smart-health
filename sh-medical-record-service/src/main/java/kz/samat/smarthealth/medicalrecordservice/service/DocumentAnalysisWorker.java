package kz.samat.smarthealth.medicalrecordservice.service;

import java.util.List;

import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentAnalysisRequestedEvent;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentFile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends a document to sh-document-analyzer once the request for its analysis is committed, in the background, and
 * stores the result as the document's metadata. A failure marks the analysis FAILED, so the owner can ask again.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentAnalysisWorker {

    private final DocumentService documentService;
    private final DocumentAnalyzerClient analyzerClient;

    @Async
    @TransactionalEventListener
    public void analyze(DocumentAnalysisRequestedEvent event) {
        long started = System.nanoTime();
        log.info("Analyzing document {}, request {}", event.documentId(), event.requestedAt());
        try {
            List<DocumentFile> pages = documentService.getPagesForAnalysis(event.documentId());
            if (pages.isEmpty()) {
                log.info("Document {} was deleted before it was analyzed", event.documentId());
                return;
            }
            String analysis = analyzerClient.analyze(pages);
            documentService.completeAnalysis(event.documentId(), event.requestedAt(), analysis);
            log.info("Analyzed document {} of {} pages in {} ms", event.documentId(), pages.size(),
                    elapsedMillis(started));
        } catch (RuntimeException e) {
            log.warn("Could not analyze document {} after {} ms: {}", event.documentId(), elapsedMillis(started),
                    e.toString());
            documentService.failAnalysis(event.documentId(), event.requestedAt());
        }
    }

    private static long elapsedMillis(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
