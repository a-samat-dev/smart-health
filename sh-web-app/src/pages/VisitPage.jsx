import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { medicalRecordApi } from '../api/medicalRecordApi';
import { tokenStorage } from '../api/tokenStorage';
import { documentApi } from '../api/documentApi';
import DocumentItem from '../components/DocumentItem';
import DocumentRow from '../components/DocumentRow';
import DocumentUploadForm from '../components/DocumentUploadForm';
import ErrorMessage from '../components/ErrorMessage';
import { otherParty } from '../utils/appointments';
import { formatLongDate, formatTimeRange } from '../utils/dates';
import { doctorPath } from '../utils/doctors';
import { t } from '../i18n';

const MAX_RECOMMENDATION_LENGTH = 4000;
const MAX_FILE_SIZE = 10 * 1024 * 1024;

/** The doctor writes it; the patient reads it. */
function Recommendation({ appointment, record, isDoctor, onSaved }) {
  const [text, setText] = useState(record?.recommendation ?? '');
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState(null);

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setSaved(false);
    setError(null);
    try {
      onSaved(await medicalRecordApi.saveRecommendation(appointment.id, text));
      setSaved(true);
    } catch (saveError) {
      setError(saveError);
    } finally {
      setSaving(false);
    }
  }

  if (!isDoctor) {
    return record?.recommendation
      ? <p className="recommendation-text">{record.recommendation}</p>
      : <p className="hint-flush">{t('Dr. {name} has not written a recommendation yet.', { name: appointment.doctorName })}</p>;
  }
  return (
    <form className="form" onSubmit={save}>
      <label className="field">
        <span className="field-label">{t('Your recommendation for {name}', { name: appointment.clientName })}</span>
        <textarea className="field-input feedback-textarea" value={text} maxLength={MAX_RECOMMENDATION_LENGTH}
                  placeholder={t('Treatment, tests to take, when to come back…')}
                  onChange={(event) => {
                    setText(event.target.value);
                    setSaved(false);
                  }} />
      </label>
      <ErrorMessage error={error} />
      <div className="feedback-form-footer">
        <span className="hint-flush">{saved ? t('Saved.') : t('The patient sees it in their medical history.')}</span>
        <button type="submit" className="button" disabled={saving || text === (record?.recommendation ?? '')}>
          {saving ? t('Saving…') : t('Save')}
        </button>
      </div>
    </form>
  );
}

/** Blood tests, scans and other files. The doctor attaches and removes them. */
function Documents({ appointment, record, isDoctor, onChange }) {
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState(null);
  const documents = record?.documents ?? [];

  async function attach(event) {
    const file = event.target.files[0];
    // Lets the same file be picked again after an error.
    event.target.value = '';
    if (!file) {
      return;
    }
    if (file.size > MAX_FILE_SIZE) {
      setError(new Error(t('The file must be at most 10 MB.')));
      return;
    }
    setUploading(true);
    setError(null);
    try {
      await medicalRecordApi.addDocument(appointment.id, file);
      // The first document creates the record, so the whole record is loaded again.
      onChange(await medicalRecordApi.getMedicalRecord(appointment.id));
    } catch (uploadError) {
      setError(uploadError);
    } finally {
      setUploading(false);
    }
  }

  const removed = (id) => onChange({ ...record, documents: documents.filter((document) => document.id !== id) });

  return (
    <>
      {documents.length === 0 && (
        <p className="hint-flush">{isDoctor ? t('No documents attached yet.') : t('The specialist has not attached any documents.')}</p>
      )}
      {documents.length > 0 && (
        <div className="document-list">
          {documents.map((document) => (
            <DocumentItem key={document.id} appointmentId={appointment.id} document={document} canDelete={isDoctor}
                          onDelete={removed} />
          ))}
        </div>
      )}
      <ErrorMessage error={error} />
      {isDoctor && (
        <label className={`button button-secondary${uploading ? ' button-busy' : ''}`}>
          {uploading ? t('Attaching…') : t('Attach a document (PDF, JPEG or PNG, at most 10 MB)')}
          <input type="file" className="visually-hidden" accept="application/pdf,image/jpeg,image/png"
                 disabled={uploading} onChange={attach} />
        </label>
      )}
    </>
  );
}

/**
 * Documents the patient, a guardian or the doctor attached to the visit, such as earlier test results. Anyone who
 * sees the visit sees them and can attach more; each person deletes their own on the document's page.
 */
function AttachedDocuments({ appointmentId }) {
  const [documents, setDocuments] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    documentApi.getAppointmentDocuments(appointmentId)
      .then((loaded) => current && setDocuments(loaded))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [appointmentId]);

  return (
    <>
      <ErrorMessage error={error} />
      {documents?.length === 0 && <p className="hint-flush">{t('No documents attached to this visit yet.')}</p>}
      {documents?.length > 0 && (
        <ul className="document-list document-rows">
          {documents.map((document) => <DocumentRow key={document.id} document={document} showVisit={false} />)}
        </ul>
      )}
      <DocumentUploadForm appointmentId={appointmentId}
                          onUploaded={(document) => setDocuments((existing) => [document, ...(existing ?? [])])} />
    </>
  );
}

/** One visit: its details, its medical record, and the documents attached to it. */
export default function VisitPage() {
  const { appointmentId } = useParams();
  const userId = tokenStorage.getUserId();
  const [appointment, setAppointment] = useState(null);
  const [record, setRecord] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    setAppointment(null);
    setError(null);
    Promise.all([appointmentApi.getAppointment(appointmentId), medicalRecordApi.getMedicalRecord(appointmentId)])
      .then(([loadedAppointment, loadedRecord]) => {
        if (current) {
          setAppointment(loadedAppointment);
          setRecord(loadedRecord);
        }
      })
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [appointmentId]);

  if (error) {
    return <section className="card"><ErrorMessage error={error} /><Link to="/visits">{t('Back to your visits')}</Link></section>;
  }
  if (!appointment) {
    return <section className="card"><p className="hint">{t('Loading the visit…')}</p></section>;
  }

  const start = new Date(appointment.startTime);
  const isPatient = appointment.clientId === userId;
  const isDoctor = appointment.doctorId === userId;
  const hasStarted = start <= new Date();
  // A guardian goes back to their dependent's history.
  const historyPath = isPatient || isDoctor ? '/visits' : `/visits?patient=${appointment.clientId}`;
  return (
    <section className="card">
      <div className="card-header">
        <div>
          <Link to={historyPath} className="hint-flush">← {t('Medical history')}</Link>
          <h1>{t('{specialization} visit', { specialization: t(appointment.specializationName) })}</h1>
          <p className="hint-flush">{t('With {name}', { name: otherParty(appointment, userId) })}</p>
        </div>
      </div>

      <dl className="details">
        <dt>{t('When')}</dt>
        <dd>{formatLongDate(start)}<br />{formatTimeRange(start, new Date(appointment.endTime))}</dd>
        <dt>{t('Specialist')}</dt>
        <dd>
          {!isDoctor
            ? <Link to={doctorPath(appointment.doctorId)}>{t('Dr. {name}', { name: appointment.doctorName })}</Link>
            : t('Dr. {name}', { name: appointment.doctorName })}
        </dd>
        <dt>{t('Patient')}</dt>
        <dd>{appointment.clientName}</dd>
        <dt>{t('Specialization')}</dt>
        <dd>{t(appointment.specializationName)}</dd>
        <dt>{t("Patient's notes")}</dt>
        <dd>{appointment.notes ?? <span className="empty">{t('None')}</span>}</dd>
      </dl>

      {!hasStarted && (
        <p className="hint">
          {t('The medical record can be filled in once the visit starts.')}
        </p>
      )}
      {hasStarted && (
        <>
          <section className="record-section" aria-labelledby="recommendation-heading">
            <h2 id="recommendation-heading" className="record-section-title">{t('Recommendation')}</h2>
            <Recommendation appointment={appointment} record={record} isDoctor={isDoctor} onSaved={setRecord} />
          </section>
          <section className="record-section" aria-labelledby="documents-heading">
            <h2 id="documents-heading" className="record-section-title">{t('Documents')}</h2>
            <Documents appointment={appointment} record={record} isDoctor={isDoctor} onChange={setRecord} />
          </section>
        </>
      )}
      <section className="record-section" aria-labelledby="attached-heading">
        <h2 id="attached-heading" className="record-section-title">{t('Attached documents')}</h2>
        <AttachedDocuments appointmentId={appointment.id} />
      </section>
    </section>
  );
}
