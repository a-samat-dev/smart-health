import { useNavigate } from 'react-router';
import { doctorApi } from '../api/doctorApi';
import DoctorForm from '../components/DoctorForm';
import { t } from '../i18n';

export default function DoctorRegistrationPage() {
  const navigate = useNavigate();

  async function register(profile, licenseFile) {
    await doctorApi.createDoctor(profile, licenseFile);
    navigate('/profile', { replace: true });
  }

  return (
    <section className="card">
      <h1>{t('Register as a specialist')}</h1>
      <p className="hint hint-top">
        {t('Patients find you by your specializations and book appointments in your working hours.')}
      </p>
      <DoctorForm submitLabel={t('Register')} submittingLabel={t('Registering…')} onSubmit={register}
                  onCancel={() => navigate('/profile')} />
    </section>
  );
}
