import { useCallback } from 'react';
import { Link } from 'react-router';
import { feedbackApi } from '../api/feedbackApi';
import ErrorMessage from '../components/ErrorMessage';
import FeedbackItem from '../components/FeedbackItem';
import { usePagedList } from '../utils/usePagedList';
import { plural, t } from '../i18n';

/** All the ratings and reviews the signed-in user wrote about doctors and clinics, newest first. */
export default function MyFeedbackPage() {
  const load = useCallback((page) => feedbackApi.getMyFeedback({ page }), []);
  const list = usePagedList(load);

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h1>{t('My reviews')}</h1>
          <p className="hint-flush">
            {list.items ? plural(list.totalItems, '{count} review you left about specialists and clinics', '{count} reviews you left about specialists and clinics') : ' '}
          </p>
        </div>
        <Link to="/doctors" className="button button-secondary">{t('Find a specialist')}</Link>
      </div>
      <ErrorMessage error={list.error} />
      {!list.items && !list.error && <p className="hint">{t('Loading your feedback…')}</p>}
      {list.items?.length === 0 && (
        <div className="empty-state">
          <p>{t('You have not rated anyone yet.')}</p>
          <p className="hint-flush">{t("Open a specialist's or clinic's page after a visit to share how it went.")}</p>
        </div>
      )}
      {list.items?.length > 0 && (
        <div className="feedback-list">
          {list.items.map((feedback) => (
            <FeedbackItem key={feedback.id} feedback={feedback} showSubject onChange={list.changed} onDelete={list.removed} />
          ))}
        </div>
      )}
      {list.hasMore && (
        <div className="pager">
          <button type="button" className="button button-secondary" disabled={list.loadingMore} onClick={list.loadMore}>
            {list.loadingMore ? t('Loading…') : t('Load more')}
          </button>
        </div>
      )}
    </section>
  );
}
