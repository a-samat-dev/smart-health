import { Link } from 'react-router';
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
    icon: '💬',
    title: 'Read honest feedback',
    text: 'Patients share how their visits went, so you know what to expect before you book.',
  },
];

/** The landing page: open to everyone, with next steps for guests and for signed-in users. */
export default function HomePage() {
  const { isAuthenticated } = useAuth();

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
    </div>
  );
}
