import { Link } from 'react-router';

const VALUES = [
  ['Trusted doctors', 'Every doctor shows their license, and an administrator approves them before patients can book.'],
  ['Clinics and practices', 'Doctors see patients at their own practice and at the clinics they work at, each with its own hours.'],
  ['Your history in one place', 'Recommendations and documents from every visit stay in your medical history.'],
  ['Honest reviews', 'Patients rate doctors and clinics from 0 to 5 stars and say how their visits went.'],
];

/** What Smart Health is, and how to get help. Open to everyone. */
export default function AboutPage() {
  return (
    <div className="about">
      <section className="about-hero">
        <span className="eyebrow">About us</span>
        <h1>Care from trusted doctors, on your schedule</h1>
        <p className="hero-lead">
          Smart Health connects patients with doctors and clinics: find the right specialist, check their credentials
          and reviews, book a visit in minutes, and keep the record of every visit.
        </p>
        <div className="actions">
          <Link to="/doctors" className="button">Find a doctor</Link>
          <Link to="/clinics" className="button button-secondary">Browse clinics</Link>
        </div>
      </section>

      <section className="about-grid" aria-label="What we offer">
        {VALUES.map(([title, text]) => (
          <article key={title} className="feature">
            <h2 className="feature-title">{title}</h2>
            <p className="feature-text">{text}</p>
          </article>
        ))}
      </section>

      <section className="card" id="contact" aria-labelledby="contact-heading">
        <h2 id="contact-heading">Help &amp; Support</h2>
        <dl className="details">
          <dt>Patients</dt>
          <dd>Questions about a booking: open it under Appointments, or contact the doctor or clinic from their page.</dd>
          <dt>Doctors</dt>
          <dd>Register from your profile; an administrator checks your license and approves you, usually within a day.</dd>
          <dt>Clinics</dt>
          <dd>Register a clinic from the Clinics page; once approved, invite doctors or accept their requests to join.</dd>
          <dt>Email</dt>
          <dd><a href="mailto:support@smarthealth.example">support@smarthealth.example</a></dd>
        </dl>
      </section>
    </div>
  );
}
