import { useState } from 'react';
import { Link, NavLink } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import ErrorMessage from '../components/ErrorMessage';
import FormField from '../components/FormField';
import PhoneInput from '../components/PhoneInput';
import { t } from '../i18n';

// Today's local date as YYYY-MM-DD, the format date inputs use.
const today = new Date().toLocaleDateString('en-CA');

/**
 * Creates the account, with the phone number and the date of birth, which tells whether the patient is under 18.
 * The account is a patient's or a doctor's for good, so the tab picks the role. Doctors then register their license
 * and practice, which is where GuestOnly sends them after /sign-up/doctor.
 */
export default function SignUpPage({ asDoctor = false }) {
  const { signUp } = useAuth();
  const [form, setForm] = useState({ firstName: '', lastName: '', email: '', password: '', phoneNumber: '', dateOfBirth: '' });
  const [error, setError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const update = (event) => setForm({ ...form, [event.target.name]: event.target.value });

  // Sign-up also signs the user in; GuestOnly then moves them on.
  async function handleSubmit(event) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await signUp(form, asDoctor ? 'DOCTOR' : 'PATIENT');
    } catch (e) {
      setError(e);
      setSubmitting(false);
    }
  }

  return (
    <section className="card card-narrow">
      <h1>{t('Create an account')}</h1>
      <nav className="tabs" aria-label={t('Account type')}>
        <NavLink to="/sign-up" end className="tab">{t('I am a patient')}</NavLink>
        <NavLink to="/sign-up/doctor" className="tab">{t('I am a specialist')}</NavLink>
      </nav>
      <p className="hint hint-top">
        {asDoctor && `${t('After creating your account you add your license, specializations and working hours.')} `}
        {t('An account is either a patient or a specialist, and this cannot be changed later.')}
      </p>
      <form className="form" onSubmit={handleSubmit}>
        <div className="form-row">
          <FormField label={t('First name')} name="firstName" autoComplete="given-name" required maxLength={100}
                     value={form.firstName} onChange={update} />
          <FormField label={t('Last name')} name="lastName" autoComplete="family-name" required maxLength={100}
                     value={form.lastName} onChange={update} />
        </div>
        <FormField label={t('Date of birth')} name="dateOfBirth" type="date" autoComplete="bday" required max={today}
                   value={form.dateOfBirth} onChange={update} />
        <PhoneInput label={t('Phone number')} required value={form.phoneNumber}
                    onChange={(phoneNumber) => setForm((current) => ({ ...current, phoneNumber }))} />
        <FormField label={t('Email')} name="email" type="email" autoComplete="email" required
                   value={form.email} onChange={update} />
        <FormField label={t('Password (at least 8 characters)')} name="password" type="password"
                   autoComplete="new-password" required minLength={8} maxLength={72}
                   value={form.password} onChange={update} />
        <ErrorMessage error={error} />
        <button type="submit" className="button" disabled={submitting}>
          {submitting ? t('Creating account…') : asDoctor ? t('Continue') : t('Sign up')}
        </button>
      </form>
      <p className="hint">{t('Already have an account?')} <Link to="/sign-in">{t('Sign in')}</Link></p>
    </section>
  );
}
