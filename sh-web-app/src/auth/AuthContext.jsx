import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { authApi } from '../api/authApi';
import { tokenStorage } from '../api/tokenStorage';
import { userApi } from '../api/userApi';
import { currentLanguage, fromApiLanguage, toApiLanguage } from '../i18n';
import { useLanguage } from '../i18n/I18nProvider';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [isAuthenticated, setAuthenticated] = useState(tokenStorage.hasTokens);
  // The signed-in user's account, for the menu and for what their roles let them do; null while it loads.
  const [profile, setProfile] = useState(null);
  // Whether the user logged out on purpose, rather than their session running out.
  const [signedOut, setSignedOut] = useState(false);
  const { setLanguage } = useLanguage();

  useEffect(() => {
    const update = () => setAuthenticated(tokenStorage.hasTokens());
    const unsubscribe = tokenStorage.subscribe(update);
    // Signing in or out in another tab changes localStorage there; follow it here.
    window.addEventListener('storage', update);
    return () => {
      unsubscribe();
      window.removeEventListener('storage', update);
    };
  }, []);

  const reloadProfile = useCallback(async () => {
    try {
      const loaded = await userApi.getProfile();
      setProfile(loaded);
      // The account's language wins over this device's, so it follows the user to every device.
      if (loaded.language) setLanguage(fromApiLanguage(loaded.language));
    } catch {
      // The menu falls back to what it can show without the profile.
    }
  }, [setLanguage]);

  useEffect(() => {
    setProfile(null);
    if (isAuthenticated) {
      reloadProfile();
    }
  }, [isAuthenticated, reloadProfile]);

  const value = useMemo(() => ({
    isAuthenticated,
    signedOut,
    profile,
    reloadProfile,
    // Roles change on the server, such as becoming a clinic admin, so they are read from the profile.
    hasRole: (role) => Boolean(profile?.roles?.includes(role)),
    // Only patients book, review and act as guardians. An account is a patient or a doctor, chosen at sign-up, for good.
    isPatient: Boolean(profile?.roles?.includes('PATIENT')),
    // Under 18: books, and becomes a doctor or a clinic admin, through nobody; a guardian books for them.
    isMinor: Boolean(profile?.minor),

    // Creates the account as a PATIENT or a DOCTOR, then signs in with it.
    signUp: async (account, role) => {
      await authApi.createUser({ ...account, role, language: toApiLanguage(currentLanguage()) });
      tokenStorage.save(await authApi.createSession({ email: account.email, password: account.password }));
      setSignedOut(false);
    },

    // Shows the app in the language and, when signed in, keeps it on the account.
    changeLanguage: async (language) => {
      setLanguage(language);
      if (tokenStorage.hasTokens()) {
        setProfile(await userApi.updateLanguage(toApiLanguage(language)));
      }
    },

    signIn: async (credentials) => {
      tokenStorage.save(await authApi.createSession(credentials));
      setSignedOut(false);
    },

    signOut: async () => {
      // Ending the session on the server needs the access token, so it happens before the tokens are
      // cleared. It is best effort: this device is signed out either way.
      const sessionId = tokenStorage.getSessionId();
      if (sessionId) {
        await authApi.deleteSession(sessionId).catch(() => {});
      }
      setSignedOut(true);
      tokenStorage.clear();
    },
  }), [isAuthenticated, signedOut, profile, reloadProfile, setLanguage]);

  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth() {
  return useContext(AuthContext);
}
