import { useCallback, useEffect, useState } from 'react';
import { feedbackApi } from '../api/feedbackApi';
import { usePagedList } from '../utils/usePagedList';
import ErrorMessage from './ErrorMessage';
import FeedbackItem from './FeedbackItem';
import { StarInput, Stars } from './StarRating';

const MAX_LENGTH = 2000;

/**
 * Everyone's ratings and reviews of a doctor ({ doctorId }) or a clinic ({ clinicId }), newest first, with the
 * average, and a form to add yours unless canReview is false, such as on your own page. onRating gets the
 * average each time it loads, for the page to show it too.
 */
export default function Reviews({ about, name, canReview, canModerate = false, onRating }) {
  const isClinic = Boolean(about.clinicId);
  const id = about.clinicId ?? about.doctorId;
  const load = useCallback((page) => (isClinic
    ? feedbackApi.getClinicFeedback(id, { page })
    : feedbackApi.getDoctorFeedback(id, { page })), [isClinic, id]);
  const list = usePagedList(load);
  const [rating, setRating] = useState(null);
  const [stars, setStars] = useState(null);
  const [text, setText] = useState('');
  const [posting, setPosting] = useState(false);
  const [postError, setPostError] = useState(null);
  // Changes after a review is added, changed or deleted, so the average loads again.
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let current = true;
    (isClinic ? feedbackApi.getClinicRating(id) : feedbackApi.getDoctorRating(id))
      .then((loaded) => {
        if (current) {
          setRating(loaded);
          onRating?.(loaded);
        }
      })
      .catch(() => {});
    return () => {
      current = false;
    };
    // onRating is left out: a new function from each render of the page should not load the average again.
  }, [isClinic, id, version]);

  const refreshRating = () => setVersion((value) => value + 1);

  async function post(event) {
    event.preventDefault();
    setPosting(true);
    setPostError(null);
    try {
      list.added(await feedbackApi.createFeedback(about, stars, text));
      setText('');
      setStars(null);
      refreshRating();
    } catch (error) {
      setPostError(error);
    } finally {
      setPosting(false);
    }
  }

  return (
    <section className="panel feedback-section" aria-labelledby="reviews-heading">
      <div className="panel-header">
        <h2 id="reviews-heading" className="panel-title">
          Ratings and reviews {list.items && <span className="count">{list.totalItems}</span>}
        </h2>
        {rating && <Stars value={rating.average} count={rating.count} size="large" />}
      </div>

      {canReview && (
        <form className="feedback-form" onSubmit={post}>
          <StarInput value={stars} onChange={setStars} label={`Your rating of ${name}`} />
          <label className="field">
            <span className="field-label">Your review of {name} (optional)</span>
            <textarea className="field-input feedback-textarea" value={text} maxLength={MAX_LENGTH}
                      placeholder="How was your visit? What went well, what could be better?"
                      onChange={(event) => setText(event.target.value)} />
          </label>
          <div className="feedback-form-footer">
            <span className="hint-flush">{text.length} / {MAX_LENGTH}</span>
            <button type="submit" className="button" disabled={posting || stars === null}>
              {posting ? 'Posting…' : 'Post review'}
            </button>
          </div>
          <ErrorMessage error={postError} />
        </form>
      )}

      <ErrorMessage error={list.error} />
      {!list.items && !list.error && <p className="hint">Loading reviews…</p>}
      {list.items?.length === 0 && (
        <p className="empty-state">{canReview ? 'No reviews yet. Be the first to rate.' : 'No reviews yet.'}</p>
      )}
      {list.items?.length > 0 && (
        <div className="feedback-list">
          {list.items.map((feedback) => (
            <FeedbackItem key={feedback.id} feedback={feedback} canModerate={canModerate}
                          onChange={(changed) => { list.changed(changed); refreshRating(); }}
                          onDelete={(removedId) => { list.removed(removedId); refreshRating(); }} />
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
