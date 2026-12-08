import { useEffect, useState } from 'react';
import { documentApi } from '../api/documentApi';
import DocumentRow from '../components/DocumentRow';
import DocumentUploadForm from '../components/DocumentUploadForm';
import ErrorMessage from '../components/ErrorMessage';
import { t } from '../i18n';

/** The user's documents, newest first, and a form to upload one; those attached to a visit link to it. */
export default function DocumentsPage() {
  const [documents, setDocuments] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    documentApi.getMyDocuments()
      .then((loaded) => current && setDocuments(loaded))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, []);

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h1>{t('My documents')}</h1>
          <p className="hint-flush">{t('Test results and other medical documents you uploaded, newest first.')}</p>
        </div>
      </div>

      <section className="record-section" aria-labelledby="upload-heading">
        <h2 id="upload-heading" className="record-section-title">{t('Upload a document')}</h2>
        <DocumentUploadForm onUploaded={(document) => setDocuments((existing) => [document, ...(existing ?? [])])} />
      </section>

      <section className="record-section" aria-labelledby="documents-heading">
        <h2 id="documents-heading" className="record-section-title">{t('Documents')}</h2>
        <ErrorMessage error={error} />
        {!documents && !error && <p className="hint">{t('Loading your documents…')}</p>}
        {documents?.length === 0 && (
          <div className="empty-state">
            <p>{t('You have no documents yet.')}</p>
            <p className="hint-flush">{t('Upload one above, or attach one to a visit from its page.')}</p>
          </div>
        )}
        {documents?.length > 0 && (
          <ul className="document-list document-rows">
            {documents.map((document) => <DocumentRow key={document.id} document={document} />)}
          </ul>
        )}
      </section>
    </section>
  );
}
