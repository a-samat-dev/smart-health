import { useEffect, useState } from 'react';
import { medicalRecordApi } from '../api/medicalRecordApi';
import ErrorMessage from './ErrorMessage';

const formatSize = (bytes) => (bytes < 1024 * 1024 ? `${Math.ceil(bytes / 1024)} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`);

/** The file, shown in the page, with links to open it in a tab or download it. */
function DocumentPreview({ appointmentId, document }) {
  const [url, setUrl] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    let objectUrl = null;
    medicalRecordApi.getDocumentFile(appointmentId, document.id)
      .then((file) => {
        if (current) {
          objectUrl = URL.createObjectURL(file);
          setUrl(objectUrl);
        }
      })
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
      if (objectUrl) {
        URL.revokeObjectURL(objectUrl);
      }
    };
  }, [appointmentId, document.id]);

  return (
    <div className="document-preview">
      <ErrorMessage error={error} />
      {!url && !error && <p className="hint">Loading the file…</p>}
      {url && (
        <>
          {document.contentType === 'application/pdf'
            ? (
              <object data={url} type="application/pdf" className="certificate-frame" aria-label={document.fileName}>
                {/* Shown by browsers that cannot display a PDF inside a page, such as most phones. */}
                <p className="hint certificate-fallback">This browser cannot show the file here.</p>
              </object>
            )
            : <img src={url} alt={document.fileName} className="document-image" />}
          <div className="actions">
            <a href={url} target="_blank" rel="noopener" className="button button-secondary">Open</a>
            <a href={url} download={document.fileName} className="button button-secondary">Download</a>
          </div>
        </>
      )}
    </div>
  );
}

/** A document in a visit's medical record, such as a blood test. Its doctor can remove it. */
export default function DocumentItem({ appointmentId, document, canDelete, onDelete }) {
  const [viewing, setViewing] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState(null);

  async function remove() {
    setDeleting(true);
    setError(null);
    try {
      await medicalRecordApi.deleteDocument(appointmentId, document.id);
      onDelete(document.id);
    } catch (deleteError) {
      setError(deleteError);
      setDeleting(false);
    }
  }

  return (
    <article className="document">
      <header className="document-header">
        <div>
          <h3 className="document-title">{document.fileName}</h3>
          <span className="feedback-date">
            {formatSize(document.fileSize)}, added{' '}
            {new Date(document.createdAt).toLocaleDateString([], { day: 'numeric', month: 'long', year: 'numeric' })}
          </span>
        </div>
      </header>

      {viewing && <DocumentPreview appointmentId={appointmentId} document={document} />}
      <ErrorMessage error={error} />

      {confirming
        ? (
          <div className="confirm feedback-confirm">
            <p>Remove this document from the medical record?</p>
            <div className="actions">
              <button type="button" className="button button-danger" disabled={deleting} onClick={remove}>
                {deleting ? 'Removing…' : 'Remove'}
              </button>
              <button type="button" className="button button-secondary" disabled={deleting}
                      onClick={() => setConfirming(false)}>Keep it</button>
            </div>
          </div>
        )
        : (
          <div className="feedback-actions">
            <button type="button" className="link-button" aria-expanded={viewing} onClick={() => setViewing(!viewing)}>
              {viewing ? 'Hide' : 'View'}
            </button>
            {canDelete && (
              <button type="button" className="link-button link-button-danger" onClick={() => setConfirming(true)}>
                Remove
              </button>
            )}
          </div>
        )}
    </article>
  );
}
