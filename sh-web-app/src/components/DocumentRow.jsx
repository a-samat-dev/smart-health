import { Link } from 'react-router';
import { formatDate } from '../utils/dates';
import { plural, t } from '../i18n';

/** A document in a list: its title, when it was added, its pages, and the visit it is attached to. */
export default function DocumentRow({ document, showVisit = true }) {
  return (
    <li className="document document-row">
      <div className="document-header">
        <div>
          <h3 className="document-title"><Link to={`/documents/${document.id}`}>{document.title}</Link></h3>
          <span className="feedback-date">
            {t('Added {date}', { date: formatDate(document.createdAt) })}
            {' · '}
            {plural(document.pages.length, '{count} page', '{count} pages')}
          </span>
        </div>
        {document.analysisStatus === 'COMPLETED' && <span className="badge">{t('AI analysis')}</span>}
      </div>
      {showVisit && document.appointmentId && (
        <Link to={`/visits/${document.appointmentId}`} className="document-visit-link">{t('Attached to a visit')} →</Link>
      )}
    </li>
  );
}
