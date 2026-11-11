import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { authApi } from '../api/authApi';
import { tokenStorage } from '../api/tokenStorage';
import { userApi } from '../api/userApi';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [isAuthenticated, setAuthenticated] = useState(tokenStorage.hasTokens);
  // The signed-in user's account, for the menu and for what their roles let them do; null while it loads.
  const [profile, setProfile] = useState(null);
  // Whether the user logged out on purpose, rather than their session running out.
  const [signedOut, setSignedOut] = useState(false);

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
      setProfile(await userApi.getProfile());
    } catch {
      // The menu falls back to what it can show without the profile.
    }
  }, []);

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
    // Patients book and review; so do doctors, who can do everything a patient can. Administrators cannot.
    isPatient: Boolean(profile?.roles?.some((role) => role === 'PATIENT' || role === 'DOCTOR')),

    // Creates the account, then signs in with it.
    signUp: async (account) => {
      await authApi.createUser(account);
      tokenStorage.save(await authApi.createSession({ email: account.email, password: account.password }));
      setSignedOut(false);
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
  }), [isAuthenticated, signedOut, profile, reloadProfile]);

  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth() {
  return useContext(AuthContext);
}
