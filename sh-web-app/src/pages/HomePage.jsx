import { Link, Navigate } from 'react-router';
import doctorIllustration from '../assets/doctor.jpeg';
import { useAuth } from '../auth/AuthContext';
import { t } from '../i18n';

const FEATURES = [
  {
    icon: '🔎',
    title: 'Find the right specialist',
    text: 'Browse specialists by specialization and see their practice, working hours and medical license.',
  },
  {
    icon: '🗓️',
    title: 'Book in a few clicks',
    text: 'Pick a free slot from the specialist\'s week, then move or cancel it whenever plans change.',
  },
  {
    icon: '🏥',
    title: 'Visit trusted clinics',
    text: 'See the clinics on Smart Health, their specialists and hours, and book a specialist at the clinic that suits you.',
    link: ['/clinics', 'Browse clinics'],
  },
  {
    icon: '⭐',
    title: 'Read honest reviews',
    text: 'Patients rate specialists and clinics from 0 to 5 stars and share how their visits went.',
  },
];

/**
 * The landing page: open to everyone, with next steps for guests and for signed-in users. Administrators, who do
 * not book care, start at the activation requests instead.
 */
export default function HomePage() {
  const { isAuthenticated, hasRole } = useAuth();

  if (hasRole('ADMIN')) {
    return <Navigate to="/admin" replace />;
  }
  return (
    <div className="home">
      <section className="hero">
        <div className="hero-text">
          <span className="eyebrow">Smart Health</span>
          <h1 className="hero-title">{t('Care from trusted specialists,')} <span className="hero-accent">{t('on your schedule')}</span></h1>
          <p className="hero-lead">
            {t('Find a specialist who fits your needs, check their credentials and what other patients say, and book a visit in minutes.')}
          </p>
          <div className="actions hero-actions">
            {isAuthenticated
              ? (
                <>
                  <Link to="/doctors" className="button button-large">{t('Find a specialist')}</Link>
                  <Link to="/clinics" className="button button-secondary button-large">{t('Browse clinics')}</Link>
                  <Link to="/appointments" className="button button-secondary button-large">{t('My appointments')}</Link>
                </>
              )
              : (
                <>
                  <Link to="/sign-up" className="button button-large">{t('Get started')}</Link>
                  <Link to="/sign-in" className="button button-secondary button-large">{t('Sign in')}</Link>
                </>
              )}
          </div>
        </div>
        <div className="hero-art">
          <img src={doctorIllustration} alt={t("A specialist listening to a patient's heart with a stethoscope")}
               className="hero-image" width="678" height="452" />
        </div>
      </section>

      <section className="features" aria-label={t('What you can do')}>
        {FEATURES.map((feature) => (
          <article key={feature.title} className="feature">
            <span className="feature-icon" aria-hidden="true">{feature.icon}</span>
            <h2 className="feature-title">{t(feature.title)}</h2>
            <p className="feature-text">{t(feature.text)}</p>
            {feature.link && <Link to={feature.link[0]} className="button button-secondary">{t(feature.link[1])}</Link>}
          </article>
        ))}
      </section>

      {!isAuthenticated && (
        <section className="cta-band">
          <div>
            <h2 className="cta-title">{t('Are you a specialist?')}</h2>
            <p className="hint-flush">{t('Add your license and working hours, and patients can book with you.')}</p>
          </div>
          <Link to="/sign-up/doctor" className="button">{t('Join as a specialist')}</Link>
        </section>
      )}

      <section className="cta-band">
        <div>
          <h2 className="cta-title">{t('Run a clinic?')}</h2>
          <p className="hint-flush">{t('Register it, invite your specialists, and patients can book them at your clinic.')}</p>
        </div>
        <Link to={isAuthenticated ? '/clinics/new' : '/sign-up'} className="button">{t('Register a clinic')}</Link>
      </section>
    </div>
  );
}
