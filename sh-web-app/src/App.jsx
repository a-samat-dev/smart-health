import { Navigate, Route, Routes } from 'react-router';
import { GuestOnly, RequireAuth } from './auth/RouteGuards';
import Layout from './components/Layout';
import AppointmentsPage from './pages/AppointmentsPage';
import BookingPage from './pages/BookingPage';
import DoctorEditPage from './pages/DoctorEditPage';
import DoctorPage from './pages/DoctorPage';
import DoctorRegistrationPage from './pages/DoctorRegistrationPage';
import DoctorsPage from './pages/DoctorsPage';
import HomePage from './pages/HomePage';
import MyFeedbackPage from './pages/MyFeedbackPage';
import ProfilePage from './pages/ProfilePage';
import SignInPage from './pages/SignInPage';
import SignUpPage from './pages/SignUpPage';
import VisitPage from './pages/VisitPage';
import VisitsPage from './pages/VisitsPage';

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<HomePage />} />
        <Route path="/sign-in" element={<GuestOnly><SignInPage /></GuestOnly>} />
        <Route path="/sign-up" element={<GuestOnly><SignUpPage /></GuestOnly>} />
        <Route path="/sign-up/doctor"
               element={<GuestOnly redirectTo="/doctor-registration"><SignUpPage asDoctor /></GuestOnly>} />
        <Route path="/profile" element={<RequireAuth><ProfilePage /></RequireAuth>} />
        <Route path="/doctor-registration" element={<RequireAuth><DoctorRegistrationPage /></RequireAuth>} />
        <Route path="/doctor-profile/edit" element={<RequireAuth><DoctorEditPage /></RequireAuth>} />
        <Route path="/doctors" element={<RequireAuth><DoctorsPage /></RequireAuth>} />
        <Route path="/doctors/:doctorId" element={<RequireAuth><DoctorPage /></RequireAuth>} />
        <Route path="/doctors/:doctorId/book" element={<RequireAuth><BookingPage /></RequireAuth>} />
        <Route path="/appointments" element={<RequireAuth><AppointmentsPage /></RequireAuth>} />
        <Route path="/feedback" element={<RequireAuth><MyFeedbackPage /></RequireAuth>} />
        <Route path="/visits" element={<RequireAuth><VisitsPage /></RequireAuth>} />
        <Route path="/visits/:appointmentId" element={<RequireAuth><VisitPage /></RequireAuth>} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
