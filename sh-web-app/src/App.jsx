import { Navigate, Route, Routes } from 'react-router';
import { GuestOnly, RequireAuth } from './auth/RouteGuards';
import Layout from './components/Layout';
import { useLanguage } from './i18n/I18nProvider';
import AboutPage from './pages/AboutPage';
import AdminPage from './pages/AdminPage';
import AppointmentsPage from './pages/AppointmentsPage';
import AssistantPage from './pages/AssistantPage';
import BookingPage from './pages/BookingPage';
import ClinicFormPage from './pages/ClinicFormPage';
import ClinicPage from './pages/ClinicPage';
import ClinicsPage from './pages/ClinicsPage';
import DoctorEditPage from './pages/DoctorEditPage';
import DoctorPage from './pages/DoctorPage';
import DoctorRegistrationPage from './pages/DoctorRegistrationPage';
import DependentsPage from './pages/DependentsPage';
import DocumentPage from './pages/DocumentPage';
import DocumentsPage from './pages/DocumentsPage';
import DoctorsPage from './pages/DoctorsPage';
import GuardiansPage from './pages/GuardiansPage';
import HomePage from './pages/HomePage';
import MyClinicsPage from './pages/MyClinicsPage';
import MyFeedbackPage from './pages/MyFeedbackPage';
import NotificationsPage from './pages/NotificationsPage';
import ProfilePage from './pages/ProfilePage';
import SignInPage from './pages/SignInPage';
import SignUpPage from './pages/SignUpPage';
import VisitPage from './pages/VisitPage';
import VisitsPage from './pages/VisitsPage';

export default function App() {
  const { language } = useLanguage();
  // Keyed by the language, so every page starts over with the new texts.
  return (
    <Routes key={language}>
      <Route element={<Layout />}>
        <Route index element={<HomePage />} />
        <Route path="/about" element={<AboutPage />} />
        <Route path="/sign-in" element={<GuestOnly><SignInPage /></GuestOnly>} />
        <Route path="/sign-up" element={<GuestOnly><SignUpPage /></GuestOnly>} />
        <Route path="/sign-up/doctor"
               element={<GuestOnly redirectTo="/doctor-registration"><SignUpPage asDoctor /></GuestOnly>} />
        {/* Administrators reach only the pages marked allowAdmin, and the admin page; the rest send them there. */}
        <Route path="/profile" element={<RequireAuth allowAdmin><ProfilePage /></RequireAuth>} />
        {/* Only accounts that signed up as doctors register a doctor profile; patients cannot become doctors. */}
        <Route path="/doctor-registration" element={<RequireAuth role="DOCTOR"><DoctorRegistrationPage /></RequireAuth>} />
        <Route path="/doctor-profile/edit" element={<RequireAuth><DoctorEditPage /></RequireAuth>} />
        <Route path="/doctors" element={<RequireAuth allowAdmin><DoctorsPage /></RequireAuth>} />
        <Route path="/doctors/:doctorId" element={<RequireAuth allowAdmin><DoctorPage /></RequireAuth>} />
        <Route path="/doctors/:doctorId/book" element={<RequireAuth role="PATIENT"><BookingPage /></RequireAuth>} />
        <Route path="/appointments" element={<RequireAuth><AppointmentsPage /></RequireAuth>} />
        <Route path="/feedback" element={<RequireAuth role="PATIENT"><MyFeedbackPage /></RequireAuth>} />
        <Route path="/visits" element={<RequireAuth><VisitsPage /></RequireAuth>} />
        <Route path="/visits/:appointmentId" element={<RequireAuth><VisitPage /></RequireAuth>} />
        <Route path="/documents" element={<RequireAuth><DocumentsPage /></RequireAuth>} />
        <Route path="/documents/:documentId" element={<RequireAuth><DocumentPage /></RequireAuth>} />
        <Route path="/clinics" element={<RequireAuth allowAdmin><ClinicsPage /></RequireAuth>} />
        <Route path="/clinics/new" element={<RequireAuth><ClinicFormPage /></RequireAuth>} />
        <Route path="/clinics/:clinicId" element={<RequireAuth allowAdmin><ClinicPage /></RequireAuth>} />
        <Route path="/clinics/:clinicId/edit" element={<RequireAuth allowAdmin><ClinicFormPage /></RequireAuth>} />
        <Route path="/my-clinics" element={<RequireAuth><MyClinicsPage /></RequireAuth>} />
        <Route path="/assistant" element={<RequireAuth role="PATIENT"><AssistantPage /></RequireAuth>} />
        <Route path="/dependents" element={<RequireAuth role="PATIENT"><DependentsPage /></RequireAuth>} />
        <Route path="/guardians" element={<RequireAuth role="PATIENT"><GuardiansPage /></RequireAuth>} />
        <Route path="/notifications" element={<RequireAuth allowAdmin><NotificationsPage /></RequireAuth>} />
        <Route path="/admin" element={<RequireAuth role="ADMIN"><AdminPage /></RequireAuth>} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
