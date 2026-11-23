import { useState } from 'react';
import { Link } from 'react-router';
import { feedbackApi } from '../api/feedbackApi';
import { tokenStorage } from '../api/tokenStorage';
import { formatDate } from '../utils/dates';
import { doctorPath } from '../utils/doctors';
import Avatar from './Avatar';
import ErrorMessage from './ErrorMessage';
import { StarInput, Stars } from './StarRating';
import { t } from '../i18n';

const MAX_LENGTH = 2000;

// Saving sets updatedAt a moment after createdAt, so only a later change counts as an edit.
const wasEdited = (feedback) => new Date(feedback.updatedAt) - new Date(feedback.createdAt) > 1000;

/**
 * One rating and review. On a doctor's or clinic's page it shows its author; in your own list (showSubject) the
 * doctor or clinic it is about. Its author can edit or delete it in place; with canModerate, an administrator can
 * delete anyone's.
 */
export default function FeedbackItem({ feedback, showSubject = false, canModerate = false, onChange, onDelete }) {
  const [draft, setDraft] = useState(null);
  const [draftStars, setDraftStars] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const isOwn = feedback.authorId === tokenStorage.getUserId();
  const isClinic = Boolean(feedback.clinicId);
  const subjectName = isClinic ? feedback.clinicName : feedback.doctorName;
  const [firstName, ...lastNames] = (showSubject ? subjectName : feedback.authorName).split(' ');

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
      onChange(await feedbackApi.updateFeedback(feedback.id, draftStars, draft));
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
        {showSubject && isClinic
          ? <span className="clinic-mark" aria-hidden="true">{subjectName.charAt(0)}</span>
          : (
            <Avatar userId={showSubject ? feedback.doctorId : feedback.authorId} firstName={firstName}
                    lastName={lastNames.join(' ') || ' '} />
          )}
        <div className="feedback-who">
          {showSubject
            ? (
              <Link to={isClinic ? `/clinics/${feedback.clinicId}` : doctorPath(feedback.doctorId)} className="feedback-name">
                {isClinic ? subjectName : t('Dr. {name}', { name: subjectName })}
              </Link>
            )
            : <span className="feedback-name">{feedback.authorName}{isOwn && <span className="badge">{t('You')}</span>}</span>}
          <span className="feedback-date">
            {formatDate(feedback.createdAt)}{wasEdited(feedback) && ` · ${t('edited')}`}
          </span>
        </div>
        {feedback.rating !== null && draft === null && <Stars value={feedback.rating} />}
      </header>

      {draft === null
        ? feedback.text && <p className="feedback-text">{feedback.text}</p>
        : (
          <form className="form" onSubmit={save}>
            <StarInput value={draftStars} onChange={setDraftStars} />
            <label className="field">
              <span className="visually-hidden">{t('Your feedback')}</span>
              <textarea className="field-input feedback-textarea" value={draft} maxLength={MAX_LENGTH}
                        autoFocus onChange={(event) => setDraft(event.target.value)} />
            </label>
            <div className="actions">
              <button type="submit" className="button" disabled={busy || draftStars === null}>
                {busy ? t('Saving…') : t('Save')}
              </button>
              <button type="button" className="button button-secondary" disabled={busy}
                      onClick={() => { setDraft(null); setError(null); }}>{t('Cancel')}</button>
            </div>
          </form>
        )}

      <ErrorMessage error={error} />

      {(isOwn || canModerate) && draft === null && (
        confirming
          ? (
            <div className="confirm feedback-confirm">
              <p>{t('Delete this feedback? This cannot be undone.')}</p>
              <div className="actions">
                <button type="button" className="button button-danger" disabled={busy} onClick={remove}>
                  {busy ? t('Deleting…') : t('Delete')}
                </button>
                <button type="button" className="button button-secondary" disabled={busy}
                        onClick={() => setConfirming(false)}>{t('Keep it')}</button>
              </div>
            </div>
          )
          : (
            <div className="feedback-actions">
              {isOwn && (
                <button type="button" className="link-button" onClick={() => {
                  setDraft(feedback.text ?? '');
                  setDraftStars(feedback.rating);
                }}>{t('Edit')}</button>
              )}
              <button type="button" className="link-button link-button-danger" onClick={() => setConfirming(true)}>
                {t('Delete')}
              </button>
            </div>
          )
      )}
    </article>
  );
}
