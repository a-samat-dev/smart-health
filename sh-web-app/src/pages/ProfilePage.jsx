import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { userApi } from '../api/userApi';
import { useAuth } from '../auth/AuthContext';
import DoctorClinics from '../components/DoctorClinics';
import DoctorDetails from '../components/DoctorDetails';
import ErrorMessage from '../components/ErrorMessage';
import FormField from '../components/FormField';
import PhoneInput from '../components/PhoneInput';
import ProfilePictureEditor from '../components/ProfilePictureEditor';
import { formatDate, formatDatePart } from '../utils/dates';
import { t } from '../i18n';

// Today's local date as YYYY-MM-DD, the format date inputs use.
const today = new Date().toLocaleDateString('en-CA');

// Dates of birth have no time zone; parsing "1995-04-12" as local midnight keeps the day unchanged.
const formatBirthDate = (isoDate) => formatDatePart(new Date(`${isoDate}T00:00:00`), { day: 'numeric', month: 'long', year: 'numeric' });

function accountType(profile) {
  if (profile.roles?.includes('ADMIN')) {
    return t('Administrator');
  }
  return [profile.type === 'DOCTOR' ? t('Doctor') : t('Patient'),
    profile.roles?.includes('CLINIC_ADMIN') && t('Clinic admin')].filter(Boolean).join(', ');
}

function toForm(profile) {
  return {
    firstName: profile.firstName,
    lastName: profile.lastName,
    phoneNumber: profile.phoneNumber ?? '',
    dateOfBirth: profile.dateOfBirth ?? '',
  };
}

export default function ProfilePage() {
  const { reloadProfile } = useAuth();
  const { hash } = useLocation();
  const [profile, setProfile] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [form, setForm] = useState(null);
  const [saveError, setSaveError] = useState(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let current = true;
    userApi.getProfile()
      .then((loaded) => current && setProfile(loaded))
      .catch((error) => current && setLoadError(error));
    return () => {
      current = false;
    };
  }, []);

  // Links such as /profile#clinics, from a notification, point at a section that appears once the profile loads.
  // The sections around it load after that and move it, so it is followed until the page settles.
  useEffect(() => {
    const target = profile && hash && document.getElementById(hash.slice(1));
    if (!target) {
      return undefined;
    }
    let top = null;
    const follow = setInterval(() => {
      if (target.offsetTop !== top) {
        top = target.offsetTop;
        target.scrollIntoView();
      }
    }, 100);
    const settled = setTimeout(() => clearInterval(follow), 1500);
    return () => {
      clearInterval(follow);
      clearTimeout(settled);
    };
  }, [profile, hash]);

  const update = (event) => setForm({ ...form, [event.target.name]: event.target.value });

  async function handleSubmit(event) {
    event.preventDefault();
    setSaving(true);
    setSaveError(null);
    try {
      // The API replaces every editable field; the phone number and the date of birth are required.
      const updated = await userApi.updateProfile({
        firstName: form.firstName,
        lastName: form.lastName,
        phoneNumber: form.phoneNumber.trim(),
        dateOfBirth: form.dateOfBirth,
      });
      setProfile(updated);
      setForm(null);
      // The menu shows the name too.
      reloadProfile();
    } catch (error) {
      setSaveError(error);
    } finally {
      setSaving(false);
    }
  }

  if (loadError) {
    return <section className="card"><ErrorMessage error={loadError} /></section>;
  }
  if (!profile) {
    return <section className="card"><p className="hint">{t('Loading your profile…')}</p></section>;
  }

  if (form) {
    return (
      <section className="card">
        <h1>{t('Edit profile')}</h1>
        <form className="form" onSubmit={handleSubmit}>
          <div className="form-row">
            <FormField label={t('First name')} name="firstName" required maxLength={100}
                       value={form.firstName} onChange={update} />
            <FormField label={t('Last name')} name="lastName" required maxLength={100}
                       value={form.lastName} onChange={update} />
          </div>
          <PhoneInput label={t('Phone number')} required value={form.phoneNumber}
                      onChange={(phoneNumber) => setForm((current) => ({ ...current, phoneNumber }))} />
          <FormField label={t('Date of birth')} name="dateOfBirth" type="date" required max={today}
                     value={form.dateOfBirth} onChange={update} />
          <ErrorMessage error={saveError} />
          <div className="actions">
            <button type="submit" className="button" disabled={saving}>{saving ? t('Saving…') : t('Save')}</button>
            <button type="button" className="button button-secondary" disabled={saving}
                    onClick={() => { setForm(null); setSaveError(null); }}>
              {t('Cancel')}
            </button>
          </div>
        </form>
      </section>
    );
  }

  return (
    <div className="stack">
      <section className="card">
        <div className="profile-header">
          <ProfilePictureEditor profile={profile} onChange={(changed) => { setProfile(changed); reloadProfile(); }}>
            <h1 className="profile-name">{profile.firstName} {profile.lastName}</h1>
            <p className="profile-meta">
              <span className="badge">{accountType(profile)}</span>
              <span>{t('Member since')} {formatDate(profile.createdAt)}</span>
            </p>
          </ProfilePictureEditor>
          <button type="button" className="button button-secondary" onClick={() => setForm(toForm(profile))}>
            {t('Edit profile')}
          </button>
        </div>
        {/* Accounts made before both were required add them on their next save. */}
        {(!profile.phoneNumber || !profile.dateOfBirth) && (
          <div className="notice" role="status">
            <p>{t('Add your phone number and date of birth: they are required now.')}</p>
            <button type="button" className="button" onClick={() => setForm(toForm(profile))}>{t('Edit profile')}</button>
          </div>
        )}
        <h2 className="profile-section-title">{t('Personal details')}</h2>
        <dl className="details">
          <dt>{t('Email')}</dt>
          <dd>{profile.email}</dd>
          <dt>{t('Phone number')}</dt>
          <dd>{profile.phoneNumber ?? <span className="empty">{t('Not set')}</span>}</dd>
          <dt>{t('Date of birth')}</dt>
          <dd>{profile.dateOfBirth ? formatBirthDate(profile.dateOfBirth) : <span className="empty">{t('Not set')}</span>}</dd>
        </dl>
      </section>
      <section className="card">
        {profile.roles?.includes('ADMIN') && (
          // Administrators are not patients, so they cannot register as doctors.
          <div className="card-header">
            <div>
              <h2>{t('You are an administrator')}</h2>
              <p className="hint hint-flush">
                {t('You manage the platform: you activate and deactivate doctors and clinics, manage any clinic and its doctors, and remove reviews.')}
              </p>
            </div>
            <Link to="/admin" className="button">{t('Activation requests')}</Link>
          </div>
        )}
        {!profile.roles?.includes('ADMIN') && !profile.minor && (profile.type === 'DOCTOR' ? <DoctorDetails userId={profile.id} /> : (
          <div className="card-header">
            <div>
              <h2>{t('Are you a doctor?')}</h2>
              <p className="hint hint-flush">{t('Add your license and working hours so patients can book appointments with you.')}</p>
            </div>
            <Link to="/doctor-registration" className="button">{t('Register as a doctor')}</Link>
          </div>
        ))}
      </section>
      {profile.type === 'DOCTOR' && (
        <section className="card" id="clinics">
          <DoctorClinics />
        </section>
      )}
    </div>
  );
}
