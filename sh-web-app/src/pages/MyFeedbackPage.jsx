import { useCallback } from 'react';
import { Link } from 'react-router';
import { feedbackApi } from '../api/feedbackApi';
import ErrorMessage from '../components/ErrorMessage';
import FeedbackItem from '../components/FeedbackItem';
import { usePagedList } from '../utils/usePagedList';

/** All the feedback the signed-in user wrote, newest first, to read again, edit or delete. */
export default function MyFeedbackPage() {
  const load = useCallback((page) => feedbackApi.getMyFeedback({ page }), []);
  const list = usePagedList(load);

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h1>My feedback</h1>
          <p className="hint-flush">
            {list.items ? `${list.totalItems} ${list.totalItems === 1 ? 'feedback' : 'feedbacks'} you left about doctors` : ' '}
          </p>
        </div>
        <Link to="/doctors" className="button button-secondary">Find a doctor</Link>
      </div>
      <ErrorMessage error={list.error} />
      {!list.items && !list.error && <p className="hint">Loading your feedback…</p>}
      {list.items?.length === 0 && (
        <div className="empty-state">
          <p>You have not left any feedback yet.</p>
          <p className="hint-flush">Open a doctor's page after a visit to share how it went.</p>
        </div>
      )}
      {list.items?.length > 0 && (
        <div className="feedback-list">
          {list.items.map((feedback) => (
            <FeedbackItem key={feedback.id} feedback={feedback} showDoctor onChange={list.changed} onDelete={list.removed} />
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
