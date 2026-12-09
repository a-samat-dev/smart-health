import { useEffect } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { t } from '../i18n';
import { tokenStorage } from '../api/tokenStorage';
import { AssistantProvider } from './AssistantChat';
import AssistantWidget from './AssistantWidget';
import LanguageSwitch from './LanguageSwitch';
import NotificationBell from './NotificationBell';
import ProfileMenu from './ProfileMenu';

export default function Layout() {
  const { isAuthenticated, isPatient, hasRole } = useAuth();
  const { pathname, hash } = useLocation();
  // Administrators manage the platform rather than find care: they get the activation requests, and the clinic
  // and doctor searches to reach any of them.
  const isAdmin = hasRole('ADMIN');

  // A new page starts at its top rather than where the previous page was scrolled to, or at the part the
  // link names, such as /about#contact.
  useEffect(() => {
    if (hash) {
      document.getElementById(hash.slice(1))?.scrollIntoView();
    } else {
      window.scrollTo(0, 0);
    }
  }, [pathname, hash]);

  // The assistant's chat is shared by its page and its panel, and starts afresh for another user.
  return (
    <AssistantProvider key={tokenStorage.getUserId() ?? 'guest'}>
      <header className="header">
        <div className="header-left">
          <Link to="/" className="brand">
            <span className="brand-mark" aria-hidden="true">+</span>
            Smart Health
          </Link>
          <nav className="nav" aria-label={t('Main')}>
            {isAdmin
              ? <NavLink to="/admin" className="nav-link">{t('Activation requests')}</NavLink>
              : <NavLink to="/" end className="nav-link">{t('Home')}</NavLink>}
            <NavLink to="/clinics" className="nav-link">{t('Clinics')}</NavLink>
            <NavLink to="/doctors" className="nav-link">{t('Specialists')}</NavLink>
            {isPatient && <NavLink to="/assistant" className="nav-link">{t('Assistant')}</NavLink>}
            <NavLink to="/about" className="nav-link">{t('About us')}</NavLink>
          </nav>
        </div>
        {isAuthenticated
          ? (
            <div className="header-right">
              <NotificationBell />
              <ProfileMenu />
            </div>
          )
          : (
            <div className="actions">
              <Link to="/sign-in" className="button button-ghost">{t('Sign in')}</Link>
              <Link to="/sign-up" className="button">{t('Sign up')}</Link>
            </div>
          )}
      </header>
      <main className={pathname === '/' || pathname === '/about' ? 'main main-wide' : 'main'}>
        <Outlet />
      </main>
      <footer className="footer">
        <span>© {new Date().getFullYear()} Smart Health</span>
        <span className="footer-links">
          <Link to="/about">{t('About us')}</Link> · <Link to="/about#contact">{t('Help & Support')}</Link>
          {/* Signed-in users also have it in the profile menu; guests choose it here. */}
          {!isAuthenticated && <LanguageSwitch />}
        </span>
      </footer>
      {/* Patients have the assistant's button on every page but its own. */}
      {isAuthenticated && isPatient && pathname !== '/assistant' && <AssistantWidget />}
    </AssistantProvider>
  );
}
