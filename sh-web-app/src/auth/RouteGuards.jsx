import { Navigate, useLocation } from 'react-router';
import { useAuth } from './AuthContext';

/**
 * Sends signed-out visitors to the sign-in page, remembering where they wanted to go, unless they just
 * logged out: whoever signs in next starts afresh. With a role, users without it go home instead; nothing
 * shows while their profile loads. Administrators are not patients, so pages for patients, doctors and clinic
 * admins send them to the activation requests, unless allowAdmin says the page is for them too, such as the
 * clinic and doctor pages they manage.
 */
export function RequireAuth({ children, role, allowAdmin = false }) {
  const { isAuthenticated, signedOut, profile, hasRole } = useAuth();
  const location = useLocation();

  if (!isAuthenticated) {
    return <Navigate to="/sign-in" replace state={signedOut ? null : { from: location.pathname }} />;
  }
  if (role && !profile) {
    return null;
  }
  if (role && !hasRole(role)) {
    return <Navigate to="/" replace />;
  }
  if (!role && !allowAdmin && hasRole('ADMIN')) {
    return <Navigate to="/admin" replace />;
  }
  return children;
}

/**
 * For the sign-in and sign-up pages: once the user is signed in, moves them on to where they wanted to go,
 * or else to redirectTo.
 */
export function GuestOnly({ children, redirectTo = '/appointments' }) {
  const { isAuthenticated } = useAuth();
  const location = useLocation();

  if (isAuthenticated) {
    return <Navigate to={location.state?.from ?? redirectTo} replace />;
  }
  return children;
}
