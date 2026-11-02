import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { medicalRecordApi } from '../api/medicalRecordApi';
import { tokenStorage } from '../api/tokenStorage';
import DocumentItem from '../components/DocumentItem';
import ErrorMessage from '../components/ErrorMessage';
import { otherParty } from '../utils/appointments';
import { formatLongDate, formatTimeRange } from '../utils/dates';
import { doctorPath } from '../utils/doctors';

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
      : <p className="hint-flush">Dr. {appointment.doctorName} has not written a recommendation yet.</p>;
  }
  return (
    <form className="form" onSubmit={save}>
      <label className="field">
        <span className="field-label">Your recommendation for {appointment.clientName}</span>
        <textarea className="field-input feedback-textarea" value={text} maxLength={MAX_RECOMMENDATION_LENGTH}
                  placeholder="Treatment, tests to take, when to come back…"
                  onChange={(event) => {
                    setText(event.target.value);
                    setSaved(false);
                  }} />
      </label>
      <ErrorMessage error={error} />
      <div className="feedback-form-footer">
        <span className="hint-flush">{saved ? 'Saved.' : 'The patient sees it in their medical history.'}</span>
        <button type="submit" className="button" disabled={saving || text === (record?.recommendation ?? '')}>
          {saving ? 'Saving…' : 'Save'}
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
      setError(new Error('The file must be at most 10 MB.'));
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
        <p className="hint-flush">{isDoctor ? 'No documents attached yet.' : 'The doctor has not attached any documents.'}</p>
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
          {uploading ? 'Attaching…' : 'Attach a document (PDF, JPEG or PNG, at most 10 MB)'}
          <input type="file" className="visually-hidden" accept="application/pdf,image/jpeg,image/png"
                 disabled={uploading} onChange={attach} />
        </label>
      )}
    </>
  );
}

/** One visit: its details and its medical record. */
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
    return <section className="card"><ErrorMessage error={error} /><Link to="/visits">Back to your visits</Link></section>;
  }
  if (!appointment) {
    return <section className="card"><p className="hint">Loading the visit…</p></section>;
  }

  const start = new Date(appointment.startTime);
  const isPatient = appointment.clientId === userId;
  const isDoctor = appointment.doctorId === userId;
  const hasStarted = start <= new Date();
  return (
    <section className="card">
      <div className="card-header">
        <div>
          <Link to="/visits" className="hint-flush">← Medical history</Link>
          <h1>{appointment.specializationName} visit</h1>
          <p className="hint-flush">With {otherParty(appointment, userId)}</p>
        </div>
      </div>

      <dl className="details">
        <dt>When</dt>
        <dd>{formatLongDate(start)}<br />{formatTimeRange(start, new Date(appointment.endTime))}</dd>
        <dt>Doctor</dt>
        <dd>
          {isPatient
            ? <Link to={doctorPath(appointment.doctorId)}>Dr. {appointment.doctorName}</Link>
            : `Dr. ${appointment.doctorName}`}
        </dd>
        <dt>Patient</dt>
        <dd>{appointment.clientName}</dd>
        <dt>Specialization</dt>
        <dd>{appointment.specializationName}</dd>
        <dt>Patient's notes</dt>
        <dd>{appointment.notes ?? <span className="empty">None</span>}</dd>
      </dl>

      {!hasStarted && (
        <p className="hint">
          The medical record can be filled in once the visit starts.
        </p>
      )}
      {hasStarted && (
        <>
          <section className="record-section" aria-labelledby="recommendation-heading">
            <h2 id="recommendation-heading" className="record-section-title">Recommendation</h2>
            <Recommendation appointment={appointment} record={record} isDoctor={isDoctor} onSaved={setRecord} />
          </section>
          <section className="record-section" aria-labelledby="documents-heading">
            <h2 id="documents-heading" className="record-section-title">Documents</h2>
            <Documents appointment={appointment} record={record} isDoctor={isDoctor} onChange={setRecord} />
          </section>
        </>
      )}
    </section>
  );
}
