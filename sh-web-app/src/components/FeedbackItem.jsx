import { useState } from 'react';
import { Link } from 'react-router';
import { feedbackApi } from '../api/feedbackApi';
import { tokenStorage } from '../api/tokenStorage';
import { doctorPath } from '../utils/doctors';
import Avatar from './Avatar';
import ErrorMessage from './ErrorMessage';

const MAX_LENGTH = 2000;

const formatDate = (iso) => new Date(iso).toLocaleDateString([], { day: 'numeric', month: 'long', year: 'numeric' });

// Saving sets updatedAt a moment after createdAt, so only a later change counts as an edit.
const wasEdited = (feedback) => new Date(feedback.updatedAt) - new Date(feedback.createdAt) > 1000;

/**
 * One feedback. On a doctor's page it shows its author; in your own list (showDoctor) the doctor it is about.
 * Its author can edit or delete it in place.
 */
export default function FeedbackItem({ feedback, showDoctor = false, onChange, onDelete }) {
  const [draft, setDraft] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const isOwn = feedback.authorId === tokenStorage.getUserId();
  const [firstName, ...lastNames] = (showDoctor ? feedback.doctorName : feedback.authorName).split(' ');

  async function run(action) {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (actionError) {
      setError(actionError);
      setBusy(false);
    }
  }

  const save = (event) => {
    event.preventDefault();
    run(async () => {
      onChange(await feedbackApi.updateFeedback(feedback.id, draft));
      setDraft(null);
      setBusy(false);
    });
  };

  const remove = () => run(async () => {
    await feedbackApi.deleteFeedback(feedback.id);
    onDelete(feedback.id);
  });

  return (
    <article className="feedback">
      <header className="feedback-header">
        <Avatar userId={showDoctor ? feedback.doctorId : feedback.authorId} firstName={firstName}
                lastName={lastNames.join(' ') || ' '} />
        <div className="feedback-who">
          {showDoctor
            ? <Link to={doctorPath(feedback.doctorId)} className="feedback-name">Dr. {feedback.doctorName}</Link>
            : <span className="feedback-name">{feedback.authorName}{isOwn && <span className="badge">You</span>}</span>}
          <span className="feedback-date">
            {formatDate(feedback.createdAt)}{wasEdited(feedback) && ' · edited'}
          </span>
        </div>
      </header>

      {draft === null
        ? <p className="feedback-text">{feedback.text}</p>
        : (
          <form className="form" onSubmit={save}>
            <label className="field">
              <span className="visually-hidden">Your feedback</span>
              <textarea className="field-input feedback-textarea" value={draft} maxLength={MAX_LENGTH} required
                        autoFocus onChange={(event) => setDraft(event.target.value)} />
            </label>
            <div className="actions">
              <button type="submit" className="button" disabled={busy || !draft.trim()}>
                {busy ? 'Saving…' : 'Save'}
              </button>
              <button type="button" className="button button-secondary" disabled={busy}
                      onClick={() => { setDraft(null); setError(null); }}>Cancel</button>
            </div>
          </form>
        )}

      <ErrorMessage error={error} />

      {isOwn && draft === null && (
        confirming
          ? (
            <div className="confirm feedback-confirm">
              <p>Delete this feedback? This cannot be undone.</p>
              <div className="actions">
                <button type="button" className="button button-danger" disabled={busy} onClick={remove}>
                  {busy ? 'Deleting…' : 'Delete'}
                </button>
                <button type="button" className="button button-secondary" disabled={busy}
                        onClick={() => setConfirming(false)}>Keep it</button>
              </div>
            </div>
          )
          : (
            <div className="feedback-actions">
              <button type="button" className="link-button" onClick={() => setDraft(feedback.text)}>Edit</button>
              <button type="button" className="link-button link-button-danger" onClick={() => setConfirming(true)}>
                Delete
              </button>
            </div>
          )
      )}
    </article>
  );
}
