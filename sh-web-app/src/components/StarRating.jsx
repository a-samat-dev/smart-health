import { useState } from 'react';
import { plural, t } from '../i18n';

const STARS = [1, 2, 3, 4, 5];

/** Read-only stars for a rating from 0 to 5, such as an average of 4.3, with the number beside them. */
export function Stars({ value, count, size = 'normal' }) {
  if (value === null || value === undefined) {
    return <span className="stars-empty">{t('No ratings yet')}</span>;
  }
  return (
    <span className={`stars stars-${size}`} role="img" aria-label={count !== undefined ? t('Rated {value} out of 5 by {count}', { value, count }) : t('Rated {value} out of 5', { value })}>
      <span className="stars-track" aria-hidden="true">
        ★★★★★
        <span className="stars-fill" style={{ width: `${(value / 5) * 100}%` }}>★★★★★</span>
      </span>
      <span className="stars-value">{Number(value).toFixed(1)}</span>
      {count !== undefined && <span className="stars-count">({count})</span>}
    </span>
  );
}

/** Choosing 0 to 5 stars: a click on a star picks it, and "0" clears them. */
export function StarInput({ value, onChange, label = t('Your rating') }) {
  const [hovered, setHovered] = useState(null);
  const shown = hovered ?? value ?? 0;
  return (
    <div className="star-input" role="radiogroup" aria-label={label}>
      <button type="button" className="star-zero" role="radio" aria-checked={value === 0} onClick={() => onChange(0)}>
        0
      </button>
      {STARS.map((star) => (
        <button key={star} type="button" role="radio" aria-checked={value === star}
                aria-label={plural(star, '{count} star', '{count} stars')}
                className={`star${star <= shown ? ' is-on' : ''}`}
                onMouseEnter={() => setHovered(star)} onMouseLeave={() => setHovered(null)}
                onClick={() => onChange(star)}>
          ★
        </button>
      ))}
      <span className="hint-flush">{value === null || value === undefined ? t('Choose 0 to 5 stars') : t('{value} of 5', { value })}</span>
    </div>
  );
}
