import { useState } from 'react';
import { documentApi } from '../api/documentApi';
import { ACCEPTED_TYPES, MAX_PAGES, movePage, pagesError } from '../utils/documents';
import { formatSize } from './DocumentItem';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

/**
 * Uploads one document of one or more pages, which the user can put in order first. With an appointmentId, the
 * document is attached to that visit.
 */
export default function DocumentUploadForm({ appointmentId, onUploaded }) {
  const [files, setFiles] = useState([]);
  const [title, setTitle] = useState('');
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState(null);

  function addFiles(event) {
    const added = [...event.target.files];
    // Lets the same file be picked again after removing it.
    event.target.value = '';
    setFiles((existing) => [...existing, ...added].slice(0, MAX_PAGES));
    setError(null);
  }

  async function upload(event) {
    event.preventDefault();
    const problem = pagesError(files);
    if (problem) {
      setError(new Error(t(problem)));
      return;
    }
    setUploading(true);
    setError(null);
    try {
      const document = await documentApi.createDocument({ files, title: title.trim(), appointmentId });
      setFiles([]);
      setTitle('');
      onUploaded(document);
    } catch (uploadError) {
      setError(uploadError);
    } finally {
      setUploading(false);
    }
  }

  return (
    <form className="form document-upload" onSubmit={upload}>
      <label className="field">
        <span className="field-label">{t('Title (optional)')}</span>
        <input className="field-input" value={title} maxLength={255} placeholder={t('Such as Blood test, November')}
               onChange={(event) => setTitle(event.target.value)} />
      </label>

      {files.length > 0 && (
        <ol className="page-list">
          {files.map((file, index) => (
            // Files have no ids; the name and position tell them apart well enough while they are reordered.
            <li key={`${index}-${file.name}`} className="page-list-item">
              <span className="page-list-name">{t('Page {number}: {name}', { number: index + 1, name: file.name })}</span>
              <span className="hint-flush">{formatSize(file.size)}</span>
              <span className="page-list-actions">
                <button type="button" className="link-button" disabled={index === 0} aria-label={t('Move up')}
                        onClick={() => setFiles(movePage(files, index, -1))}>↑</button>
                <button type="button" className="link-button" disabled={index === files.length - 1}
                        aria-label={t('Move down')} onClick={() => setFiles(movePage(files, index, 1))}>↓</button>
                <button type="button" className="link-button link-button-danger"
                        onClick={() => setFiles(files.filter((_, other) => other !== index))}>{t('Remove')}</button>
              </span>
            </li>
          ))}
        </ol>
      )}

      <ErrorMessage error={error} />
      <div className="actions">
        <label className={`button button-secondary${uploading || files.length >= MAX_PAGES ? ' button-busy' : ''}`}>
          {files.length === 0 ? t('Choose pages') : t('Add pages')}
          <input type="file" multiple className="visually-hidden" accept={ACCEPTED_TYPES.join(',')}
                 disabled={uploading || files.length >= MAX_PAGES} onChange={addFiles} />
        </label>
        <button type="submit" className="button" disabled={uploading || files.length === 0}>
          {uploading ? t('Uploading…') : t('Upload')}
        </button>
      </div>
      <p className="hint-flush">{t('PDF, JPEG or PNG: up to 20 pages, at most 10 MB each.')}</p>
    </form>
  );
}
