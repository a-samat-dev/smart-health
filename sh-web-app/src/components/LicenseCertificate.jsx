import { useEffect, useState } from 'react';
import { doctorApi } from '../api/doctorApi';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

/** The doctor's license PDF, shown in the page, with links to open it in a tab or download it. */
export default function LicenseCertificate({ doctor }) {
  const [url, setUrl] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    let objectUrl = null;
    setUrl(null);
    setError(null);
    doctorApi.getLicenseFile(doctor.userId)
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
  }, [doctor.userId]);

  const fileName = `license-${doctor.licenseNumber.replace(/[^A-Za-z0-9_-]/g, '-')}.pdf`;

  return (
    <section className="panel certificate" aria-labelledby="certificate-heading">
      <div className="panel-header">
        <div>
          <h2 id="certificate-heading" className="panel-title">{t('Medical license')}</h2>
          <p className="hint-flush">{t('License number {number}', { number: doctor.licenseNumber })}</p>
        </div>
        {url && (
          <div className="actions">
            <a href={url} target="_blank" rel="noopener" className="button button-secondary">{t('Open')}</a>
            <a href={url} download={fileName} className="button button-secondary">{t('Download')}</a>
          </div>
        )}
      </div>
      <ErrorMessage error={error} />
      {!url && !error && <p className="hint">{t('Loading the license…')}</p>}
      {url && (
        <object data={url} type="application/pdf" className="certificate-frame"
                aria-label={t('Medical license of Dr. {name}', { name: `${doctor.firstName} ${doctor.lastName}` })}>
          {/* Shown by browsers that cannot display a PDF inside a page, such as most phones. */}
          <p className="hint certificate-fallback">
            {t('This browser cannot show the license here.')} <a href={url} target="_blank" rel="noopener">{t('Open it in a new tab')}</a>
          </p>
        </object>
      )}
    </section>
  );
}
