import { Link, Navigate } from 'react-router';
import doctorIllustration from '../assets/doctor.jpeg';
import { useAuth } from '../auth/AuthContext';

const FEATURES = [
  {
    icon: '🔎',
    title: 'Find the right specialist',
    text: 'Browse doctors by specialization and see their practice, working hours and medical license.',
  },
  {
    icon: '🗓️',
    title: 'Book in a few clicks',
    text: 'Pick a free slot from the doctor\'s week, then move or cancel it whenever plans change.',
  },
  {
    icon: '🏥',
    title: 'Visit trusted clinics',
    text: 'See the clinics on Smart Health, their doctors and hours, and book a doctor at the clinic that suits you.',
    link: ['/clinics', 'Browse clinics'],
  },
  {
    icon: '⭐',
    title: 'Read honest reviews',
    text: 'Patients rate doctors and clinics from 0 to 5 stars and share how their visits went.',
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
          <h1 className="hero-title">Care from trusted doctors, <span className="hero-accent">on your schedule</span></h1>
          <p className="hero-lead">
            Find a doctor who fits your needs, check their credentials and what other patients say, and book a
            visit in minutes.
          </p>
          <div className="actions hero-actions">
            {isAuthenticated
              ? (
                <>
                  <Link to="/doctors" className="button button-large">Find a doctor</Link>
                  <Link to="/clinics" className="button button-secondary button-large">Browse clinics</Link>
                  <Link to="/appointments" className="button button-secondary button-large">My appointments</Link>
                </>
              )
              : (
                <>
                  <Link to="/sign-up" className="button button-large">Get started</Link>
                  <Link to="/sign-in" className="button button-secondary button-large">Sign in</Link>
                </>
              )}
          </div>
        </div>
        <div className="hero-art">
          <img src={doctorIllustration} alt="A doctor listening to a patient's heart with a stethoscope"
               className="hero-image" width="678" height="452" />
        </div>
      </section>

      <section className="features" aria-label="What you can do">
        {FEATURES.map((feature) => (
          <article key={feature.title} className="feature">
            <span className="feature-icon" aria-hidden="true">{feature.icon}</span>
            <h2 className="feature-title">{feature.title}</h2>
            <p className="feature-text">{feature.text}</p>
            {feature.link && <Link to={feature.link[0]} className="button button-secondary">{feature.link[1]}</Link>}
          </article>
        ))}
      </section>

      {!isAuthenticated && (
        <section className="cta-band">
          <div>
            <h2 className="cta-title">Are you a doctor?</h2>
            <p className="hint-flush">Add your license and working hours, and patients can book with you.</p>
          </div>
          <Link to="/sign-up/doctor" className="button">Join as a doctor</Link>
        </section>
      )}

      <section className="cta-band">
        <div>
          <h2 className="cta-title">Run a clinic?</h2>
          <p className="hint-flush">Register it, invite your doctors, and patients can book them at your clinic.</p>
        </div>
        <Link to={isAuthenticated ? '/clinics/new' : '/sign-up'} className="button">Register a clinic</Link>
      </section>
    </div>
  );
}
