import { useCallback, useState } from 'react';
import { feedbackApi } from '../api/feedbackApi';
import { usePagedList } from '../utils/usePagedList';
import ErrorMessage from './ErrorMessage';
import FeedbackItem from './FeedbackItem';

const MAX_LENGTH = 2000;

/** Everyone's feedback about the doctor, newest first, with a form to add yours unless it is your page. */
export default function DoctorFeedback({ doctor, isYou }) {
  const load = useCallback((page) => feedbackApi.getDoctorFeedback(doctor.userId, { page }), [doctor.userId]);
  const list = usePagedList(load);
  const [text, setText] = useState('');
  const [posting, setPosting] = useState(false);
  const [postError, setPostError] = useState(null);

  async function post(event) {
    event.preventDefault();
    setPosting(true);
    setPostError(null);
    try {
      list.added(await feedbackApi.createFeedback(doctor.userId, text));
      setText('');
    } catch (error) {
      setPostError(error);
    } finally {
      setPosting(false);
    }
  }

  return (
    <section className="panel feedback-section" aria-labelledby="feedback-heading">
      <div className="panel-header">
        <h2 id="feedback-heading" className="panel-title">
          Patient feedback {list.items && <span className="count">{list.totalItems}</span>}
        </h2>
      </div>

      {!isYou && (
        <form className="feedback-form" onSubmit={post}>
          <label className="field">
            <span className="field-label">Share your experience with Dr. {doctor.lastName}</span>
            <textarea className="field-input feedback-textarea" value={text} maxLength={MAX_LENGTH} required
                      placeholder="How was your visit? What went well, what could be better?"
                      onChange={(event) => setText(event.target.value)} />
          </label>
          <div className="feedback-form-footer">
            <span className="hint-flush">{text.length} / {MAX_LENGTH}</span>
            <button type="submit" className="button" disabled={posting || !text.trim()}>
              {posting ? 'Posting…' : 'Post feedback'}
            </button>
          </div>
          <ErrorMessage error={postError} />
        </form>
      )}

      <ErrorMessage error={list.error} />
      {!list.items && !list.error && <p className="hint">Loading feedback…</p>}
      {list.items?.length === 0 && (
        <p className="empty-state">{isYou ? 'No feedback about you yet.' : 'No feedback yet. Be the first to share yours.'}</p>
      )}
      {list.items?.length > 0 && (
        <div className="feedback-list">
          {list.items.map((feedback) => (
            <FeedbackItem key={feedback.id} feedback={feedback} onChange={list.changed} onDelete={list.removed} />
          ))}
        </div>
      )}
      {list.hasMore && (
        <div className="pager">
          <button type="button" className="button button-secondary" disabled={list.loadingMore} onClick={list.loadMore}>
            {list.loadingMore ? 'Loading…' : 'Load more'}
          </button>
        </div>
      )}
    </section>
  );
}
