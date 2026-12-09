import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { tokenStorage } from '../api/tokenStorage';
import { useAuth } from '../auth/AuthContext';
import { saveTheme, storedTheme, systemTheme } from '../utils/theme';
import { t } from '../i18n';
import Avatar from './Avatar';
import LanguageSwitch from './LanguageSwitch';

/** A menu item's icon: a simple line drawing in the text color. */
function Icon({ path }) {
  return (
    <svg className="menu-icon" viewBox="0 0 24 24" aria-hidden="true">
      <path d={path} />
    </svg>
  );
}

const ICONS = {
  profile: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm-7 8a7 7 0 0 1 14 0',
  calendar: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  history: 'M6 3h9l4 4v14H6zM14 3v5h5M9 13h7M9 17h7',
  documents: 'M8 7V3h9l4 4v12h-4M3 7h9l4 4v10H3zM11 7v5h5',
  feedback: 'M4 5h16v11H9l-5 4z',
  clinic: 'M4 21V7l8-4 8 4v14M10 21v-5h4v5M12 8v4M10 10h4',
  admin: 'M12 3l7 3v6c0 4-3 7.5-7 9-4-1.5-7-5-7-9V6z',
  globe: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM3 12h18M12 3c2.5 2.5 3.5 5.5 3.5 9s-1 6.5-3.5 9c-2.5-2.5-3.5-5.5-3.5-9s1-6.5 3.5-9Z',
  moon: 'M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5Z',
  help: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Zm-2.5-11a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .8-1 1.5V15M12 18h.01',
  logout: 'M15 4h4v16h-4M10 8l-4 4 4 4M6 12h10',
  assistant: 'M4 5h16v11H9l-5 4zM8 9h8M8 12h5',
  family: 'M8 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6Zm8 2a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5ZM2 20a6 6 0 0 1 12 0M13 20a4.5 4.5 0 0 1 9 0',
};

/**
 * The signed-in user's avatar and name, opening a menu of their pages, dark mode, language, help and signing out. Closes
 * on a click outside, on Escape, and when a page opens.
 */
export default function ProfileMenu() {
  const { profile, hasRole, isPatient, isMinor, signOut } = useAuth();
  const [open, setOpen] = useState(false);
  const [theme, setTheme] = useState(() => storedTheme() ?? systemTheme());
  const menuRef = useRef(null);
  const buttonRef = useRef(null);
  const { pathname } = useLocation();

  useEffect(() => setOpen(false), [pathname]);

  useEffect(() => {
    if (!open) return undefined;
    const close = (event) => {
      if (!menuRef.current?.contains(event.target)) setOpen(false);
    };
    const escape = (event) => {
      if (event.key === 'Escape') {
        setOpen(false);
        buttonRef.current?.focus();
      }
    };
    document.addEventListener('mousedown', close);
    document.addEventListener('keydown', escape);
    return () => {
      document.removeEventListener('mousedown', close);
      document.removeEventListener('keydown', escape);
    };
  }, [open]);

  function toggleTheme() {
    const next = theme === 'dark' ? 'light' : 'dark';
    saveTheme(next);
    setTheme(next);
  }

  const firstName = profile?.firstName ?? '';
  const lastName = profile?.lastName ?? '';
  const userId = tokenStorage.getUserId();
  return (
    <div className="profile-menu" ref={menuRef}>
      <button ref={buttonRef} type="button" className="profile-menu-button" aria-haspopup="menu" aria-expanded={open}
              onClick={() => setOpen(!open)}>
        {profile ? <Avatar userId={userId} firstName={firstName} lastName={lastName || ' '} /> : <span className="avatar" />}
        <span className="profile-menu-name">{firstName || t('Account')}</span>
        <svg className="profile-menu-chevron" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 15l6-6 6 6" /></svg>
      </button>
      {open && (
        <div className="profile-menu-popup" role="menu" aria-label={t('Account')}>
          <div className="profile-menu-header">
            {profile && <Avatar userId={userId} firstName={firstName} lastName={lastName || ' '} large />}
            <div>
              <div className="profile-menu-fullname">{firstName} {lastName}</div>
              <div className="profile-menu-email">{profile?.email}</div>
            </div>
          </div>
          <div className="menu-separator" />
          <Link role="menuitem" to="/profile" className="menu-item"><Icon path={ICONS.profile} />{t('My profile')}</Link>
          {/* Administrators are not patients: no appointments, medical history, reviews or clinics of their own. */}
          {hasRole('ADMIN')
            ? <Link role="menuitem" to="/admin" className="menu-item"><Icon path={ICONS.admin} />{t('Activation requests')}</Link>
            : (
              <>
                <Link role="menuitem" to="/appointments" className="menu-item"><Icon path={ICONS.calendar} />{t('Appointments')}</Link>
                <Link role="menuitem" to="/visits" className="menu-item"><Icon path={ICONS.history} />{t('Medical history')}</Link>
                {/* The assistant, documents, reviews and guardianship are a patient's; doctors are not patients. */}
                {isPatient && (
                  <>
                    <Link role="menuitem" to="/assistant" className="menu-item"><Icon path={ICONS.assistant} />{t('Assistant')}</Link>
                    <Link role="menuitem" to="/documents" className="menu-item"><Icon path={ICONS.documents} />{t('My documents')}</Link>
                    <Link role="menuitem" to="/feedback" className="menu-item"><Icon path={ICONS.feedback} />{t('My reviews')}</Link>
                    {/* Patients under 18 ask for guardians; adults manage the dependents they are guardians of. */}
                    {isMinor
                      ? <Link role="menuitem" to="/guardians" className="menu-item"><Icon path={ICONS.family} />{t('My guardians')}</Link>
                      : <Link role="menuitem" to="/dependents" className="menu-item"><Icon path={ICONS.family} />{t('Dependents')}</Link>}
                  </>
                )}
                {/* The clinics you manage; patients register one from the clinics page. */}
                {hasRole('CLINIC_ADMIN') && (
                  <Link role="menuitem" to="/my-clinics" className="menu-item"><Icon path={ICONS.clinic} />{t('My clinics')}</Link>
                )}
              </>
            )}
          <button type="button" role="menuitemcheckbox" aria-checked={theme === 'dark'} className="menu-item" onClick={toggleTheme}>
            <Icon path={ICONS.moon} />{t('Dark mode')}
            <span className={`switch${theme === 'dark' ? ' is-on' : ''}`} aria-hidden="true" />
          </button>
          <div className="menu-item menu-row">
            <Icon path={ICONS.globe} />{t('Language')}
            <LanguageSwitch />
          </div>
          <div className="menu-separator" />
          <Link role="menuitem" to="/about#contact" className="menu-item"><Icon path={ICONS.help} />{t('Help & Support')}</Link>
          <button type="button" role="menuitem" className="menu-item menu-item-danger" onClick={signOut}>
            <Icon path={ICONS.logout} />{t('Log out')}
          </button>
        </div>
      )}
    </div>
  );
}
