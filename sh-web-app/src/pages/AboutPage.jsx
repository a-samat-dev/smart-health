import { Link } from 'react-router';
import { t } from '../i18n';

const VALUES = [
  ['Trusted specialists', 'Every specialist shows their license, and an administrator approves them before patients can book.'],
  ['Clinics and practices', 'Specialists see patients at their own practice and at the clinics they work at, each with its own hours.'],
  ['Your history in one place', 'Recommendations and documents from every visit stay in your medical history.'],
  ['Honest reviews', 'Patients rate specialists and clinics from 0 to 5 stars and say how their visits went.'],
];

/** What Smart Health is, and how to get help. Open to everyone. */
export default function AboutPage() {
  return (
    <div className="about">
      <section className="about-hero">
        <span className="eyebrow">{t('About us')}</span>
        <h1>{t('Care from trusted specialists, on your schedule')}</h1>
        <p className="hero-lead">
          {t('Smart Health connects patients with specialists and clinics: find the right specialist, check their credentials and reviews, book a visit in minutes, and keep the record of every visit.')}
        </p>
        <div className="actions">
          <Link to="/doctors" className="button">{t('Find a specialist')}</Link>
          <Link to="/clinics" className="button button-secondary">{t('Browse clinics')}</Link>
        </div>
      </section>

      <section className="about-grid" aria-label={t('What we offer')}>
        {VALUES.map(([title, text]) => (
          <article key={title} className="feature">
            <h2 className="feature-title">{t(title)}</h2>
            <p className="feature-text">{t(text)}</p>
          </article>
        ))}
      </section>

      <section className="card" id="contact" aria-labelledby="contact-heading">
        <h2 id="contact-heading">{t('Help & Support')}</h2>
        <dl className="details">
          <dt>{t('Patients')}</dt>
          <dd>{t('Questions about a booking: open it under Appointments, or contact the specialist or clinic from their page.')}</dd>
          <dt>{t('Specialists')}</dt>
          <dd>{t('Register from your profile; an administrator checks your license and approves you, usually within a day.')}</dd>
          <dt>{t('Clinics')}</dt>
          <dd>{t('Register a clinic from the Clinics page; once approved, invite specialists or accept their requests to join.')}</dd>
          <dt>{t('Email')}</dt>
          <dd><a href="mailto:support@smarthealth.example">support@smarthealth.example</a></dd>
        </dl>
      </section>
    </div>
  );
}
